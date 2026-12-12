package com.crazifiedstudios.focuslens.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

const val YOUTUBE = "com.google.android.youtube"

enum class Kind {
    /** FocusLens knows nothing about this day. Never the same as zero use. */
    NONE,

    /** Android only kept a total per app. */
    TOTALS,

    /** Detailed records Android already held when FocusLens was set up. */
    IMPORTED,

    /** Collected after setup. */
    MEASURED,
}

/** The part of a session that falls on one day. [full] is the whole session, which may cross midnight. */
data class Seg(val pkg: String, val start: Long, val end: Long, val full: Session) {
    val range get() = start..end
    val startsBefore get() = full.start < start
    val endsAfter get() = full.end > end
}

data class ShortsSpan(val start: Long, val end: Long, val swipes: Int)

data class ScreenEvent(val time: Long, val type: Int)

/** [swipes] counts moves to another Short. It is an estimate and does not mean a video was watched. */
data class Shorts(val swipes: Int, val feedMs: Long, val unclassifiedMs: Long) {
    operator fun plus(o: Shorts) = Shorts(swipes + o.swipes, feedMs + o.feedMs, unclassifiedMs + o.unclassifiedMs)
}

data class Day(
    val date: LocalDate,
    val start: Long,
    val end: Long,
    val kind: Kind,
    val segs: List<Seg> = emptyList(),
    val totals: Map<String, Long> = emptyMap(),
    val shorts: List<ShortsSpan> = emptyList(),
    /** When Shorts counting was running. YouTube time outside these spans cannot be classified. */
    val shortsCover: List<LongRange> = emptyList(),
    val screen: List<ScreenEvent> = emptyList(),
    val gaps: List<LongRange> = emptyList(),
    val unlocksKnown: Boolean = true,
) {
    val known get() = kind != Kind.NONE
    val detailed get() = kind == Kind.IMPORTED || kind == Kind.MEASURED
    val packages: Set<String> get() = if (detailed) segs.mapTo(LinkedHashSet()) { it.pkg } else totals.keys

    fun of(match: (String) -> Boolean) = segs.filter { match(it.pkg) }

    /** Time for the matching apps. Overlapping minutes count once. */
    fun ms(until: Long = Long.MAX_VALUE, match: (String) -> Boolean = { true }): Long =
        if (detailed) unionMs(of(match).mapNotNull { clip(it.range, start..minOf(until, end)) })
        else totals.filterKeys(match).values.sum()

    fun msWithin(window: List<LongRange>, match: (String) -> Boolean = { true }) = overlapMs(of(match).map { it.range }, window)

    val unlocks: Int? get() = if (detailed && unlocksKnown) screen.count { it.type == Ev.UNLOCKED } else null

    /** Null when counting never ran while YouTube was open. */
    fun shortsIn(spans: List<LongRange> = of { it == YOUTUBE }.map { it.range }): Shorts? {
        val total = unionMs(spans)
        val covered = overlapMs(spans, shortsCover)
        if (!detailed || shortsCover.isEmpty() || (covered == 0L && total > 0)) return null
        val feed = overlapMs(spans, shorts.map { it.start..it.end })
        val swipes = shorts.filter { s -> s.start in start until end && spans.any { s.start in it } }.sumOf { it.swipes }
        return Shorts(swipes, feed, total - covered)
    }

    companion object {
        fun bounds(date: LocalDate, zone: ZoneId) =
            date.atStartOfDay(zone).toInstant().toEpochMilli() to date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

/** Splits sessions at midnight. Each part keeps a link to the original session. */
fun split(sessions: List<Session>, start: Long, end: Long): List<Seg> =
    sessions.mapNotNull { s -> clip(s.start..s.end, start..end)?.let { Seg(s.pkg, it.first, it.last, s) } }.sortedBy { it.start }

data class AppTotal(val pkg: String, val ms: Long, val opens: Int?, val last: Long)

class Period(val days: List<Day>) {
    val known = days.filter { it.known }
    val detailed get() = known.isNotEmpty() && known.all { it.detailed }
    val hasGap get() = known.any { it.gaps.isNotEmpty() }

    fun ms(match: (String) -> Boolean = { true }) = known.sumOf { it.ms(match = match) }
    fun average(match: (String) -> Boolean = { true }) = if (known.isEmpty()) 0L else ms(match) / known.size

    /** A session that crosses midnight inside the period counts once. */
    fun sessions(match: (String) -> Boolean = { true }): Int? =
        if (!detailed) null else known.flatMap { it.of(match) }.distinctBy { it.full }.size

    fun longest(match: (String) -> Boolean = { true }): Session? =
        if (!detailed) null else known.flatMap { it.of(match) }.maxByOrNull { it.full.duration }?.full

    val shorts: Shorts? get() = known.mapNotNull { it.shortsIn() }.reduceOrNull(Shorts::plus)

    /** YouTube time that cannot be split into Shorts and other videos. */
    val unclassifiedMs get() = known.sumOf { d -> d.shortsIn()?.unclassifiedMs ?: d.ms { it == YOUTUBE } }

    fun apps(match: (String) -> Boolean = { true }): List<AppTotal> =
        known.flatMapTo(LinkedHashSet()) { it.packages }.filter(match).map { p ->
            AppTotal(p, ms { it == p }, sessions { it == p }, known.flatMap { d -> d.of { it == p } }.maxOfOrNull { it.end } ?: 0)
        }.filter { it.ms > 0 }.sortedByDescending { it.ms }
}

data class Switches(val count: Int, val top: Pair<String, String>?, val topCount: Int)

/** Direct moves from one app to another, without the screen going off in between. */
fun switches(day: Day, withinMs: Long = 60_000): Switches {
    val pairs = day.segs.zipWithNext().filter { (a, b) ->
        a.pkg != b.pkg && b.start - a.end <= withinMs && day.screen.none { it.type == Ev.SCREEN_OFF && it.time in a.end..b.start }
    }.map { it.first.pkg to it.second.pkg }
    val top = pairs.groupingBy { it }.eachCount().maxByOrNull { it.value }
    return Switches(pairs.size, top?.key, top?.value ?: 0)
}

/** A daily window in minutes after midnight. One that ends before it starts covers both ends of the day. */
fun window(day: Day, from: Int, to: Int, zone: ZoneId): List<LongRange> {
    fun at(min: Int) = day.date.atStartOfDay().plusMinutes(min.toLong()).atZone(zone).toInstant().toEpochMilli()
    return when {
        from < to -> listOf(at(from)..at(to))
        from == to -> emptyList()
        else -> listOf(day.start..at(to), at(from)..day.end)
    }
}

fun weekStart(d: LocalDate, first: DayOfWeek): LocalDate = d.minusDays(((d.dayOfWeek.value - first.value + 7) % 7).toLong())

sealed interface Change {
    data object Unknown : Change
    data object Same : Change
    data class By(val percent: Int, val more: Boolean) : Change
}

fun change(now: Long, before: Long?): Change {
    if (before == null || before == 0L) return Change.Unknown
    val p = ((now - before) * 100.0 / before).roundToInt()
    return if (p == 0) Change.Same else Change.By(abs(p), p > 0)
}
