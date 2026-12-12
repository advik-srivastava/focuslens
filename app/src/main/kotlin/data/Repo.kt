package com.crazifiedstudios.focuslens.data

import android.os.Build
import com.crazifiedstudios.focuslens.domain.Day
import com.crazifiedstudios.focuslens.domain.EndState
import com.crazifiedstudios.focuslens.domain.Kind
import com.crazifiedstudios.focuslens.domain.ScreenEvent
import com.crazifiedstudios.focuslens.domain.Session
import com.crazifiedstudios.focuslens.domain.ShortsSpan
import com.crazifiedstudios.focuslens.domain.clip
import com.crazifiedstudios.focuslens.domain.split
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reads stored records as days. Every total shown in the app comes from here. */
class Repo(
    private val db: Db,
    private val prefs: Prefs,
    val zone: () -> ZoneId = ZoneId::systemDefault,
    val clock: () -> Long = System::currentTimeMillis,
) {
    val dao = db.dao()

    /** Emits at once, then whenever a record changes. */
    val changes: Flow<Unit> = db.invalidationTracker
        .createFlow("sessions", "shorts", "shorts_cover", "apps", "daily_totals", "gaps", "health", "imports", "watched")
        .map { }

    fun dateOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(zone()).toLocalDate()
    fun today(): LocalDate = dateOf(clock())

    suspend fun days(from: LocalDate, to: LocalDate): List<Day> = withContext(Dispatchers.IO) {
        if (to < from) return@withContext emptyList()
        val z = zone()
        val a = Day.bounds(from, z).first
        val b = Day.bounds(to, z).second
        val sessions = dao.sessions(a, b).map { Session(it.pkg, it.start, it.end, EndState.valueOf(it.state)) }
        val totals = dao.totals(from.toEpochDay(), to.toEpochDay()).groupBy { it.day }
        val screen = dao.screen(a, b)
        val shorts = dao.shorts(a, b)
        val cover = dao.cover(a, b)
        val gaps = dao.gaps(a, b)
        val s = prefs.get()
        // After deleting everything, the record starts again at the moment of deletion.
        val firstRecord = dao.firstSession() ?: s.floor.takeIf { it > 0 }
        generateSequence(from) { d -> d.plusDays(1).takeIf { it <= to } }.map { d ->
            val (start, end) = Day.bounds(d, z)
            val dayGaps = gaps.mapNotNull { clip(it.start..it.end, start..end) }
            val total = totals[d.toEpochDay()]
            when {
                total != null -> Day(d, start, end, Kind.TOTALS, totals = total.associate { it.pkg to it.ms })
                firstRecord == null || end <= firstRecord || start >= s.lastCollect -> Day(d, start, end, Kind.NONE)
                dayGaps.any { it.first <= start && it.last >= end } -> Day(d, start, end, Kind.NONE, gaps = dayGaps)
                else -> Day(
                    d, start, end,
                    if (end <= s.setupAt) Kind.IMPORTED else Kind.MEASURED,
                    split(sessions, start, end),
                    shorts = shorts.filter { it.start < end && it.end >= start }.map { ShortsSpan(it.start, it.end, it.swipes) },
                    shortsCover = cover.mapNotNull { clip(it.start..it.end, start..end) },
                    screen = screen.filter { it.time in start until end }.map { ScreenEvent(it.time, it.type) },
                    gaps = dayGaps,
                    // Android 8 does not record unlocks.
                    unlocksKnown = Build.VERSION.SDK_INT >= 28,
                )
            }
        }.toList()
    }

    /** The first date with any record, or today. */
    suspend fun firstDate(): LocalDate = withContext(Dispatchers.IO) {
        listOfNotNull(dao.firstTotal()?.let(LocalDate::ofEpochDay), dao.firstSession()?.let(::dateOf)).minOrNull() ?: today()
    }

    /** Deletes every usage record. Chosen categories stay, because they are settings. */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        val now = clock()
        prefs.update { it.copy(floor = now) }
        val chosen = dao.apps().filter { it.override != null }
        db.clearAllTables()
        dao.upsertApps(chosen.map { it.copy(firstSeen = now, lastSeen = now) })
        prefs.collected(now)
    }
}
