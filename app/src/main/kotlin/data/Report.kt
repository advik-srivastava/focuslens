package com.crazifiedstudios.focuslens.data

import com.crazifiedstudios.focuslens.system.SHORTS
import com.crazifiedstudios.focuslens.domain.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Names and categories for the apps in the records. */
class Names(rows: List<AppRow>) {
    val rows = rows.associateBy { it.pkg }
    fun label(pkg: String) = rows[pkg]?.label ?: pkg
    fun category(pkg: String) = Category.of(rows[pkg]?.let { it.override ?: it.category })
    fun isGame(pkg: String) = category(pkg) == Category.GAME
    fun isOther(pkg: String) = pkg != YOUTUBE && !isGame(pkg)
}

/** One place for how times, dates and durations are written, on screen and in exports. */
class Fmt(val h24: Boolean, val zone: ZoneId) {
    private val timeF = DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.ENGLISH)
    fun time(ms: Long): String = timeF.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun clock(min: Int): String = timeF.format(java.time.LocalTime.of(min / 60 % 24, min % 60))

    fun dur(ms: Long): String {
        val m = (ms / 60_000.0).roundToLong()
        return when {
            ms in 1 until 30_000 -> "<1m"
            m < 60 -> "${m}m"
            else -> "${m / 60}h ${(m % 60).toString().padStart(2, '0')}m"
        }
    }

    fun long(d: LocalDate): String = LONG.format(d)
    fun short(d: LocalDate): String = SHORT.format(d)
    fun range(a: LocalDate, b: LocalDate) = "${short(a)} – ${short(b)}"
    fun month(m: YearMonth): String = MONTH.format(m)
    fun weekday(d: LocalDate): String = DAY.format(d)

    private companion object {
        val LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
        val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    }
}

fun plural(n: Int?, word: String) = if (n == null) "Sessions not available" else "$n $word${if (n == 1) "" else "s"}"

/** Everything a comparison needs. [now] is when records were last read, because use after that isn't known yet. */
class Compare(val names: Names, val fmt: Fmt, val today: LocalDate, val now: Long) {
    private fun words(c: Change, than: String) = when (c) {
        Change.Unknown -> "No earlier record to compare"
        Change.Same -> "About the same as $than"
        is Change.By -> "${c.percent}% ${if (c.more) "more" else "less"} than $than"
    }

    /** The same point in an earlier day, so an unfinished today is compared fairly. */
    private fun until(d: Day, cur: Day) = if (cur.date == today) d.start + (now - cur.start) else Long.MAX_VALUE

    /** Null when the earlier day has no times of use, so it can't be cut off at the same point. */
    fun msSoFar(d: Day?, cur: Day, match: (String) -> Boolean = { true }): Long? =
        if (d == null || !d.known || (cur.date == today && !d.detailed)) null else d.ms(until(d, cur), match)

    fun day(cur: Day, before: Day?, match: (String) -> Boolean = { true }): String =
        words(change(cur.ms(match = match), msSoFar(before, cur, match)), if (cur.date == today) "yesterday by ${fmt.time(now)}" else "the day before")

    fun week(cur: List<Day>, before: List<Day>, match: (String) -> Boolean = { true }): String {
        val pairs = cur.zip(before).filter { it.first.date <= today }
        val old = pairs.map { (c, b) -> if (!c.known) null else msSoFar(b, c, match) }
        if (pairs.isEmpty() || old.any { it == null }) return "No complete earlier week to compare"
        return words(change(pairs.sumOf { it.first.ms(match = match) }, old.sumOf { it!! }), if (cur.any { it.date == today }) "the same point last week" else "the week before")
    }
}

/** [open] is where tapping the line leads: a package, or "gaming". */
data class Line(val label: String, val value: String = "", val sub: String = "", val open: String? = null, val icon: String? = null)

data class Section(val title: String, val lines: List<Line>, val note: String = "")

data class Report(
    val title: String,
    val days: List<Day>,
    val total: Long,
    val sub: String = "",
    val facts: List<String> = emptyList(),
    val sections: List<Section> = emptyList(),
) {
    val empty get() = days.none { it.known }
}

/** Builds reports from stored records. The screen, the PDF and the CSV all use the same result. */
class Reports(private val repo: Repo, private val c: Compare, private val settings: Settings) {
    private val f = c.fmt
    private val n = c.names
    private val yt = { p: String -> p == YOUTUBE }
    private val any = { _: String -> true }

    fun dayName(d: LocalDate) = when (d) {
        c.today -> "Today"
        c.today.minusDays(1) -> "Yesterday"
        else -> f.long(d)
    }

    private fun shortsText(p: Period) = p.shorts?.let { "≈${it.swipes} · ${f.dur(it.feedMs)}" } ?: "Not available"

    private fun split(p: Period) = Section(
        "", listOfNotNull(
            Line("YouTube", f.dur(p.ms(yt)), open = YOUTUBE),
            Line("Shorts", shortsText(p), if (p.shorts != null && p.unclassifiedMs > 0) "Only while Shorts counting was on" else "").takeIf { SHORTS },
            Line("Gaming", f.dur(p.ms(n::isGame)), open = "gaming"),
            Line("Other apps", f.dur(p.ms(n::isOther))),
        ),
        // Minutes with two apps on screen belong to both, so the parts can add up to more than the total.
        if (p.ms(yt) + p.ms(n::isGame) + p.ms(n::isOther) > p.ms() + 60_000) "Some apps shared the screen, so these add up to more than the total." else "",
    )

    private fun top(p: Period) = Section("Most used apps", p.apps().take(5).map { Line(n.label(it.pkg), f.dur(it.ms), open = it.pkg, icon = it.pkg) })

    private fun coverage(p: Period, until: LocalDate): Section {
        val due = p.days.count { it.date <= until }
        val missing = p.known.sumOf { unionMs(it.gaps) }
        return Section("Data coverage", listOf(Line("${p.known.size} of ${plural(due, "day")} recorded", if (missing > 0) "${f.dur(missing)} missing" else "No known gaps")))
    }

    suspend fun day(date: LocalDate): Report {
        val all = repo.days(date.minusDays(7), date)
        val d = all.last()
        val p = Period(listOf(d))
        val title = dayName(date)
        if (!d.known) return Report(title, listOf(d), 0)
        val total = d.ms()
        val yesterday = all[6]
        val longest = p.longest()
        val facts = buildList {
            if (d.ms(match = yt) > 0 && yesterday.known) add("YouTube: ${c.day(d, yesterday, yt).replace("No earlier record to compare", "nothing to compare with the day before")}.")
            if (total > 0) add("Gaming was ${(d.ms(match = n::isGame) * 100.0 / total).roundToInt()}% of recorded use.")
            if (longest != null) add("The longest session was ${f.dur(longest.duration)} on ${n.label(longest.pkg)}.")
            if (d.gaps.isNotEmpty()) add("Records are missing for part of this day.")
        }
        val s = mutableListOf(split(p))
        val isToday = date == c.today
        val by = if (isToday) " by ${f.time(c.now)}" else ""
        val week = all.dropLast(1)
        s += Section(
            "Compared with", listOf(
                Line(if (isToday) "Yesterday$by" else "The day before", c.msSoFar(yesterday, d)?.let(f::dur) ?: "No record"),
                Line("Last ${f.weekday(date)}$by", c.msSoFar(all[0], d)?.let(f::dur) ?: "No record"),
                Line("Average of the 7 days before", if (week.all { it.known }) f.dur(Period(week).average()) else "Not enough records"),
            ),
        )
        if (!d.detailed) {
            s += Section("", emptyList(), "Android kept only a daily total for this date. Sessions, unlocks and times are not available.")
        } else {
            if (d.segs.isNotEmpty()) {
                val sw = switches(d)
                val opened = d.segs.groupingBy { it.pkg }.eachCount().maxBy { it.value }
                s += Section(
                    "The day in detail", listOf(
                        Line("First used", f.time(d.segs.first().start)),
                        Line("Last used", d.segs.maxOf { it.end }.let { if (it == d.end) "Midnight" else f.time(it) }),
                        Line("Sessions", "${p.sessions()}"),
                        Line("Unlocks", d.unlocks?.toString() ?: "Not available"),
                        Line("App switches", "${sw.count}", sw.top?.takeIf { sw.topCount > 1 }?.let { "Most often ${n.label(it.first)} to ${n.label(it.second)}" } ?: ""),
                        Line("Most opened", "${n.label(opened.key)}, ${opened.value}×"),
                    ),
                )
            }
            val bed = window(d, settings.bedFrom, settings.bedTo, f.zone)
            s += Section(
                "Bedtime, ${f.clock(settings.bedFrom)} – ${f.clock(settings.bedTo)}",
                if (d.msWithin(bed) == 0L) listOf(Line("Phone use", "None recorded")) else listOf(
                    Line("Phone use", f.dur(d.msWithin(bed))), Line("YouTube", f.dur(d.msWithin(bed, yt))), Line("Gaming", f.dur(d.msWithin(bed, n::isGame))),
                ),
            )
            if (settings.studyOn) {
                val w = window(d, settings.studyFrom, settings.studyTo, f.zone)
                val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
                s += Section(
                    "Study hours, ${f.clock(settings.studyFrom)} – ${f.clock(settings.studyTo)}",
                    if (weekend) listOf(Line("Not scheduled on weekends")) else listOf(
                        Line("Phone use", f.dur(d.msWithin(w))), Line("YouTube", f.dur(d.msWithin(w, yt))), Line("Gaming", f.dur(d.msWithin(w, n::isGame))),
                        Line("Education apps", f.dur(d.msWithin(w) { n.category(it) == Category.EDUCATION })),
                    ),
                    if (weekend) "" else "This shows what was open, not whether studying took place.",
                )
            }
        }
        val first = repo.firstDate()
        val new = n.rows.values.filter { date > first && repo.dateOf(it.firstSeen) == date && it.pkg in d.packages }
        if (new.isNotEmpty()) s += Section("New in the records", new.map { Line(it.label, "", "First use recorded this day", it.pkg, it.pkg) })
        s += Section(
            "Data coverage", listOf(
                Line(
                    when (d.kind) { Kind.MEASURED -> "Measured by FocusLens"; Kind.IMPORTED -> "Imported from Android"; else -> "Daily total from Android" },
                    if (d.gaps.isNotEmpty()) "${f.dur(unionMs(d.gaps))} missing" else if (isToday) "Day in progress" else "Complete",
                ),
            ),
        )
        return Report(title, listOf(d), total, if (yesterday.known) c.day(d, yesterday) else "", facts, s)
    }

    suspend fun week(date: LocalDate): Report {
        val start = weekStart(date, settings.weekFirst)
        val all = repo.days(start.minusDays(7), start.plusDays(6))
        val (before, cur) = all.take(7) to all.drop(7)
        val p = Period(cur)
        val title = f.range(start, start.plusDays(6))
        if (p.known.isEmpty()) return Report(title, cur, 0)
        val done = p.known.filter { it.date < c.today }.sortedByDescending { it.ms() }
        val s = listOfNotNull(
            split(p),
            Section(
                "High and low", listOf(Line("Daily average", f.dur(p.average()))) + if (done.size < 2) emptyList() else listOf(
                    Line("Highest day", "${f.weekday(done.first().date)}, ${f.dur(done.first().ms())}"),
                    Line("Lowest day", "${f.weekday(done.last().date)}, ${f.dur(done.last().ms())}"),
                ),
                if (done.size < 2) "" else "High and low use finished days only.",
            ),
            Section("Change from the week before", listOf(Line("YouTube", sub = c.week(cur, before, yt)), Line("Gaming", sub = c.week(cur, before, n::isGame)))),
            top(p),
            coverage(p, c.today),
        )
        return Report(title, cur, p.ms(), c.week(cur, before), sections = s)
    }

    suspend fun month(m: YearMonth): Report {
        val a = m.atDay(1)
        val all = repo.days(a.minusMonths(1), m.atEndOfMonth())
        val (before, cur) = all.partition { it.date < a }
        val p = Period(cur)
        if (p.known.isEmpty()) return Report(f.month(m), cur, 0)
        val weeks = p.known.groupBy { weekStart(it.date, settings.weekFirst) }.map { (_, d) -> Line(f.range(d.first().date, d.last().date), "${f.dur(Period(d).average())} a day") }
        val full = cur.all { it.known } && before.all { it.known }
        val s = listOf(
            split(p),
            Section("Week by week", weeks),
            Section(
                "Change from the month before",
                if (!full) emptyList() else listOf(Line("Average a day", "${f.dur(Period(before).average())} before")),
                if (full) "" else "This appears when every day of both months is recorded, so a partial month can’t mislead.",
            ),
            top(p),
            coverage(p, c.today),
        )
        return Report(f.month(m), cur, p.ms(), "${f.dur(p.average())} a day on average, from ${plural(p.known.size, "recorded day")}", sections = s)
    }

    suspend fun range(a: LocalDate, b: LocalDate): Report {
        val days = if (ChronoUnit.DAYS.between(a, b) in 0..800) repo.days(a, b) else emptyList()
        val p = Period(days)
        if (p.known.isEmpty()) return Report(f.range(a, b), days, 0)
        return Report(f.range(a, b), days, p.ms(), "${f.dur(p.average())} a day across ${plural(p.known.size, "recorded day")}", sections = listOf(split(p), top(p), coverage(p, c.today)))
    }
}
