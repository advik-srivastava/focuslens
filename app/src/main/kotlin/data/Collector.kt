package com.crazifiedstudios.focuslens.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.crazifiedstudios.focuslens.domain.Ev
import com.crazifiedstudios.focuslens.domain.RawEvent
import com.crazifiedstudios.focuslens.domain.SessionEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Where raw records come from. Tests supply their own. */
interface UsageSource {
    data class Bucket(val pkg: String, val start: Long, val end: Long, val ms: Long)

    fun allowed(): Boolean
    fun events(from: Long, to: Long): List<RawEvent>
    fun dailyTotals(from: Long, to: Long): List<Bucket>
}

class AndroidUsageSource(private val context: Context) : UsageSource {
    private val usm = context.getSystemService(UsageStatsManager::class.java)

    @Suppress("DEPRECATION")
    override fun allowed(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
        else ops.checkOpNoThrow(op, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED || mode == AppOpsManager.MODE_DEFAULT &&
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
    }

    override fun events(from: Long, to: Long): List<RawEvent> {
        val out = ArrayList<RawEvent>()
        val q = usm.queryEvents(from, to) ?: return out
        val e = UsageEvents.Event()
        while (q.hasNextEvent()) {
            q.getNextEvent(e)
            when (e.eventType) {
                in Ev.device -> out += RawEvent(e.timeStamp, e.eventType)
                in Ev.all -> out += RawEvent(e.timeStamp, e.eventType, e.packageName.orEmpty(), e.className.orEmpty())
            }
        }
        return out
    }

    override fun dailyTotals(from: Long, to: Long) = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, from, to).orEmpty()
        .filter { it.totalTimeInForeground > 0 }
        .map { UsageSource.Bucket(it.packageName, it.firstTimeStamp, it.lastTimeStamp, it.totalTimeInForeground) }
}

/** Reads new system records, stores them once, and rebuilds recent sessions from them. */
class Collector(
    private val dao: UsageDao,
    private val prefs: Prefs,
    private val source: UsageSource,
    private val apps: Apps,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    /** False when FocusLens is not allowed to read usage. */
    suspend fun collect(): Boolean = withContext(Dispatchers.IO) { lock.withLock { read() } }

    /** Runs [block] while no collection is in progress. */
    suspend fun <T> exclusively(block: suspend () -> T): T = lock.withLock { block() }

    private suspend fun read(): Boolean {
        val now = clock()
        val s = prefs.get()
        if (!source.allowed()) {
            if (s.lastCollect > 0 && dao.openHealth(ACCESS) == null) dao.addHealth(HealthRow(component = ACCESS, since = s.lastCollect))
            return false
        }
        dao.closeHealth(ACCESS, now)

        val first = s.lastCollect == 0L
        // Overlap the previous read, because Android writes events late. The unique index drops repeats.
        // If the clock was moved back, lastCollect is in the future, so start from now.
        val from = if (first) s.floor else maxOf(minOf(s.lastCollect, now) - OVERLAP, s.floor)
        if (!first && now - s.lastCollect > GAP_CHECK) {
            val oldest = source.events(0, now).firstOrNull()?.time
            if (oldest != null && oldest > s.lastCollect) dao.addGap(GapRow(s.lastCollect, oldest, "expired"))
        }
        val ignored = apps.ignored()
        // Opening the home screen always pauses the app first, so dropping launcher events loses nothing.
        val fresh = source.events(from, now).filter { it.time >= s.floor && it.pkg !in ignored }
        fresh.chunked(500).forEach { c -> dao.addEvents(c.map { EventRow(time = it.time, type = it.type, pkg = it.pkg, cls = it.cls) }) }
        fresh.filter { it.type in Ev.device }.chunked(500).forEach { c -> dao.addScreen(c.map { ScreenRow(it.time, it.type) }) }

        rebuild(now)
        if (first) importTotals(now, ignored)
        noteApps(now)
        prune(now, s.keepDays)
        prefs.collected(now)
        return true
    }

    private suspend fun rebuild(now: Long) {
        val events = dao.events()
        if (events.isEmpty()) return
        val sessions = SessionEngine.build(events.map { RawEvent(it.time, it.type, it.pkg, it.cls) }, now)
        dao.replaceSessions(events.first().time, sessions.map { SessionRow(pkg = it.pkg, start = it.start, end = it.end, state = it.state.name) })
    }

    private fun date(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zone()).toLocalDate()
    private fun millis(d: LocalDate) = d.atStartOfDay(zone()).toInstant().toEpochMilli()

    /** Daily totals for days before detailed events begin. They are never turned into sessions. */
    private suspend fun importTotals(now: Long, ignored: Set<String>) {
        val earliest = dao.events().firstOrNull()?.time
        // The first day with events is usually only partly covered, so its total is more complete.
        val lastDay = minOf(earliest?.let(::date) ?: date(now), date(now).minusDays(1))
        val rows = source.dailyTotals(now - 400 * DAY, now)
            .filter { it.pkg !in ignored && it.end - it.start in 1..(DAY + 2 * HOUR) && it.ms <= DAY }
            // Buckets rarely start exactly at midnight, so each belongs to the day that holds its middle.
            .groupBy { date((it.start + it.end) / 2) to it.pkg }
            .filterKeys { it.first <= lastDay }
            .map { (k, v) -> TotalRow(k.first.toEpochDay(), k.second, v.maxOf { it.ms }) }
        dao.addTotals(rows)
        val start = rows.minOfOrNull { it.day }?.let { millis(LocalDate.ofEpochDay(it)) } ?: earliest
        dao.addImport(ImportRow(source = "android", at = now, earliest = start, latest = now, records = dao.sessionCount() + rows.size))
    }

    private suspend fun noteApps(now: Long) {
        val have = dao.apps().associateBy { it.pkg }
        val seen = HashMap<String, LongRange>()
        fun see(pkg: String, from: Long, to: Long) {
            seen[pkg] = seen[pkg]?.let { minOf(it.first, from)..maxOf(it.last, to) } ?: (from..to)
        }
        dao.sessions(if (have.isEmpty()) 0 else now - 15 * DAY, Long.MAX_VALUE).forEach { see(it.pkg, it.start, it.end) }
        if (have.isEmpty()) dao.totals(0, Long.MAX_VALUE).forEach { t -> millis(LocalDate.ofEpochDay(t.day)).let { see(t.pkg, it, it) } }
        dao.upsertApps(seen.map { (pkg, r) ->
            val old = have[pkg]
            // After an uninstall the phone no longer knows these, so keep what was saved earlier.
            val label = apps.label(pkg)
            AppRow(
                pkg, label ?: old?.label ?: pkg, if (label == null && old != null) old.category else apps.category(pkg).name, old?.override,
                minOf(r.first, old?.firstSeen ?: Long.MAX_VALUE), maxOf(r.last, old?.lastSeen ?: 0), apps.installedAt(pkg) ?: old?.installedAt,
            )
        })
    }

    private suspend fun prune(now: Long, keepDays: Int) {
        // Cut raw events only where the screen was off, so no session is ever cut in half.
        dao.lastScreenOff(now - RAW_DAYS * DAY)?.let { dao.dropEventsBefore(it) }
        val before = date(now).minusDays(keepDays.toLong())
        dao.deleteBefore(millis(before), before.toEpochDay())
    }

    companion object {
        const val ACCESS = "access"
        const val SHORTS = "shorts"
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val OVERLAP = 2 * HOUR
        const val GAP_CHECK = 2 * DAY
        const val RAW_DAYS = 10
    }
}
