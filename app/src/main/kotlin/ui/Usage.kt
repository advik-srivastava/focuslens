package com.crazifiedstudios.focuslens.ui

import com.crazifiedstudios.focuslens.system.SHORTS
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crazifiedstudios.focuslens.data.plural
import com.crazifiedstudios.focuslens.domain.*
import com.crazifiedstudios.focuslens.system.Opener.open
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

const val GAMING = "gaming"

/** Where screens can go. */
class Go(val to: (String) -> Unit, val back: () -> Unit) {
    fun page(name: String) = to("page/$name")
    fun usage(what: String, date: LocalDate, wholeWeek: Boolean = false) = to("usage/$what/${date.toEpochDay()}/$wholeWeek")
}

@Composable
fun <T> Model.loaded(vararg keys: Any?, block: suspend (Ready) -> T): T? =
    remember(*keys) { load(block) }.collectAsStateWithLifecycle(null).value

@Composable
fun dayLabel(d: LocalDate, r: Ready, plainToday: Boolean = false) =
    if (d == r.today && !plainToday) "Today" else if (d == r.today.minusDays(1)) "Yesterday" else r.fmt.long(d)

fun weekLabel(d: LocalDate, r: Ready): String {
    val a = weekStart(d, r.settings.weekFirst)
    return (if (r.today in a..a.plusDays(6)) "This week, " else "") + r.fmt.range(a, a.plusDays(6))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(current: LocalDate, r: Ready, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = r.first.year..r.today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() in r.first..r.today
        },
    )
    DatePickerDialog(onClose, {
        TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onClose() }) { Text("Done") }
    }, dismissButton = { TextButton(onClose) { Text("Cancel") } }) { DatePicker(state, showModeToggle = false) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, containerColor = colors.bg, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp).navigationBarsPadding().then(Modifier.fillMaxWidth())) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, colors.ink, style = Type.section)
                TextAction("Done", onClick = onClose)
            }
            content()
        }
    }

@Composable
fun AccessBanner(m: Model, r: Ready) {
    val a by m.access.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    if (a?.usage == false) Banner(
        "Usage Access is off", if (r.now > 0) "New activity can’t be read. Everything saved before ${r.fmt.time(r.now)} is still here." else "FocusLens can’t read activity until it is turned on.",
        "Turn Usage Access back on",
    ) { context.open(m.app.phone.usageIntents()) }
}

@Composable
fun Overview(m: Model, r: Ready, go: Go) {
    var week by rememberSaveable { mutableStateOf(false) }
    var day by rememberSaveable { mutableLongStateOf(r.today.toEpochDay()) }
    var sort by rememberSaveable { mutableStateOf("used") }
    var sorting by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    // Follow the date past midnight if today was showing.
    var seenToday by rememberSaveable { mutableLongStateOf(r.today.toEpochDay()) }
    LaunchedEffect(r.today) { if (day == seenToday) day = r.today.toEpochDay(); seenToday = r.today.toEpochDay() }
    val date = LocalDate.ofEpochDay(day)
    val start = if (week) weekStart(date, r.settings.weekFirst) else date
    val length = if (week) 7L else 1L
    val all = m.loaded(start, week) { m.repo.days(start.minusDays(length), start.plusDays(length - 1)) }
    val access by m.access.collectAsStateWithLifecycle()

    Page {
        TabHead("Screen Time") {
            val (text, tone) = when {
                access?.usage == false -> "Access off" to colors.bad
                (SHORTS && access?.shorts == false) || access?.background == false -> "Limited" to colors.warn
                else -> "Tracking on" to colors.good
            }
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { go.page("health") }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
            ) { Dot(tone); Text(text, color = colors.ink, style = Type.small, fontWeight = FontWeight.Medium) }
        }
        Segments(listOf(false to if (date == r.today || week) "Today" else "Day", true to "Week"), week) { if (week && !it) day = r.today.toEpochDay(); week = it }
        DateBar(
            if (week) weekLabel(date, r) else dayLabel(date, r, plainToday = true), start > r.first, start.plusDays(length) <= r.today,
            { day = maxOf(start.minusDays(length), r.first).toEpochDay() }, { day = start.plusDays(length).toEpochDay() }, { picking = true },
        )
        AccessBanner(m, r)
        if (all == null || all.size != 2 * length.toInt()) return@Page
        val cur = all.takeLast(length.toInt())
        val before = all.take(length.toInt())
        val p = Period(cur)
        if (p.known.isEmpty()) {
            Nothing("Nothing recorded yet", "FocusLens has no usage records for this ${if (week) "week" else "date"}. Use the phone as normal and check back later.")
            return@Page
        }
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
            Words("Total screen time")
            Text(r.fmt.dur(p.ms()), Modifier.padding(top = 2.dp, bottom = 6.dp), colors.ink, style = Type.big)
            Words(if (week) r.compare.week(cur, before) else r.compare.day(cur[0], before[0]))
            if (week) {
                WeekChart(cur, r, parts = allParts(r)) { day = it.toEpochDay(); week = false }
                Legend(groupLegend())
            } else DayStrip(cur[0], r)
            val gap = p.known.sumOf { unionMs(it.gaps) }
            if (gap > 0) Words("Records are missing for ${r.fmt.dur(gap)}, so the total may be low.", Modifier.padding(top = 8.dp))
        }
        val yt: @Composable (Modifier) -> Unit = { mod ->
            val s = p.shorts
            Card("YouTube", r.fmt.dur(p.ms { it == YOUTUBE }), if (!SHORTS) "${plural(p.sessions { it == YOUTUBE }, "session")}\n${p.longest { it == YOUTUBE }?.let { r.fmt.dur(it.duration) } ?: "Unknown"} longest" else if (s == null) "Shorts count\nnot available" else "≈${s.swipes} Shorts\n${r.fmt.dur(s.feedMs)} in Shorts", mod, { AppIcon(YOUTUBE, "YouTube", 32.dp) }) {
                go.usage(YOUTUBE, date, week)
            }
        }
        val games: @Composable (Modifier) -> Unit = { mod ->
            Card("Gaming", r.fmt.dur(p.ms(r.names::isGame)), "${plural(p.apps(r.names::isGame).size, "game")}\n${plural(p.sessions(r.names::isGame), "session")}", mod, { GameIcon(32.dp) }) {
                go.usage(GAMING, date, week)
            }
        }
        Spacer(Modifier.height(20.dp))
        if (largeText) { yt(Modifier); Spacer(Modifier.height(12.dp)); games(Modifier) }
        else Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) { yt(Modifier.weight(1f).fillMaxHeight()); games(Modifier.weight(1f).fillMaxHeight()) }

        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("All Apps", Modifier.padding(horizontal = 4.dp).semantics { heading() }, colors.ink, style = Type.section)
            TextAction(SORTS.getValue(sort)) { sorting = true }
        }
        val apps = p.apps().let { a ->
            when (sort) {
                "recent" -> a.sortedByDescending { it.last }
                "opened" -> a.sortedByDescending { it.opens ?: 0 }
                "az" -> a.sortedBy { r.names.label(it.pkg).lowercase() }
                else -> a
            }
        }
        val max = apps.maxOfOrNull { it.ms } ?: 1
        if (apps.isEmpty()) Group { row("0 minutes", "Recorded, no use") }
        else Group(inset = 66.dp) {
            apps.forEach { a ->
                add {
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { go.usage(a.pkg, date, week) }.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        val name = r.names.label(a.pkg)
                        AppIcon(a.pkg, name)
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text(name, Modifier.weight(1f), colors.ink, style = Type.body)
                                Words((if (sort == "opened" && a.opens != null) "${a.opens}× · " else "") + r.fmt.dur(a.ms), style = Type.body)
                            }
                            Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.fill)) {
                                Box(Modifier.fillMaxWidth(a.ms.toFloat() / max).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(groupColor(a.pkg, r)))
                            }
                        }
                        Chevron()
                    }
                }
            }
        }
        Note("Last updated ${r.fmt.time(r.now)}. Time is how long an app was open on screen. It does not prove someone was watching or playing throughout.")
    }
    if (picking) PickDate(date, r, { picking = false }) { day = it.toEpochDay() }
    if (sorting) Sheet("Sort apps", { sorting = false }) { Group { SORTS.forEach { (k, v) -> choice(v, sort == k) { sort = k; sorting = false } } } }
}

private val SORTS = linkedMapOf("used" to "Most used", "recent" to "Recently used", "opened" to "Most opened", "az" to "A to Z")

@Composable
private fun Card(title: String, number: String, text: String, modifier: Modifier, icon: @Composable () -> Unit, onClick: () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface).clickable(role = Role.Button, onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            icon()
            Text(title, Modifier.weight(1f), colors.ink, style = Type.bodyMedium, maxLines = 1)
            Chevron()
        }
        Text(number, Modifier.padding(top = 14.dp, bottom = 6.dp), colors.ink, style = Type.number)
        Words(text)
    }

/** One app, YouTube or all games, a week at a time. */
@Composable
fun UsageScreen(m: Model, r: Ready, go: Go, what: String, from: LocalDate, wholeWeek: Boolean) {
    var day by rememberSaveable { mutableLongStateOf(from.toEpochDay()) }
    var chosen by rememberSaveable { mutableStateOf(!wholeWeek) }
    var picking by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<Pair<Day, Seg>?>(null) }
    val date = LocalDate.ofEpochDay(day)
    val start = weekStart(date, r.settings.weekFirst)
    val isYt = what == YOUTUBE
    val isGames = what == GAMING
    val match: (String) -> Boolean = if (isGames) r.names::isGame else { p -> p == what }
    val month = r.today.withDayOfMonth(1)
    val data = m.loaded(start) { m.repo.days(start.minusDays(7), start.plusDays(6)) to m.repo.days(month, it.today) }

    Page(go.back) {
        Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val name = r.names.label(what)
            if (isGames) GameIcon() else AppIcon(what, name)
            Column(Modifier.weight(1f)) {
                Text(if (isGames) "Gaming" else name, Modifier.semantics { heading() }, colors.ink, style = Type.number)
                if (!isYt && !isGames) Words(r.names.category(what).label)
            }
        }
        DateBar(
            weekLabel(date, r), start > r.first, start.plusDays(7) <= r.today,
            { day = start.minusDays(1).toEpochDay(); chosen = false }, { day = start.plusDays(7).toEpochDay(); chosen = false }, { picking = true },
        )
        val (all, monthDays) = data ?: return@Page
        if (all.size != 14 || all[7].date != start) return@Page
        val cur = all.drop(7)
        val p = Period(cur)
        if (p.known.isEmpty()) {
            Nothing("Nothing recorded yet", "There are no usage records for this week.")
            return@Page
        }
        val f = r.fmt
        val sel = (if (chosen) cur.firstOrNull { it.date == date && it.known } else null) ?: p.known.last()
        val shorts = isYt && SHORTS
        val s = if (shorts) p.shorts else null
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 16.dp)) {
            Text(f.dur(p.ms(match)), Modifier.padding(top = 2.dp, bottom = 6.dp), colors.ink, style = Type.big)
            Words(r.compare.week(cur, all.take(7), match))
            val tint = if (isGames) colors.game else groupColor(what, r)
            WeekChart(cur, r, sel.date, if (isYt) youtubeParts() else { d -> listOf(Part(d.ms(match = match), tint)) }) { day = it.toEpochDay(); chosen = true }
            if (shorts) Legend(buildList {
                if (s != null) { add(Key("Shorts feed", colors.youtube)); add(Key("Other YouTube", colors.youtubeOther)) }
                if (p.unclassifiedMs > 0) add(Key("Not classified", colors.hatch, true))
            })
        }
        val na = "Not available"
        Facts(buildList {
            add("Daily average" to f.dur(p.average(match)))
            add("Sessions" to (p.sessions(match)?.toString() ?: na))
            if (shorts) {
                add("Shorts this week" to (s?.let { "≈${it.swipes}" } ?: na))
                add("Time in Shorts" to (s?.let { f.dur(it.feedMs) } ?: na))
                add("Other YouTube" to (s?.let { f.dur(p.ms(match) - it.feedMs - p.unclassifiedMs) } ?: na))
                add("Not classified" to f.dur(p.unclassifiedMs))
            }
            add("Longest session" to (if (p.detailed) f.dur(p.longest(match)?.duration ?: 0) else na))
            if (isGames) add("Games played" to "${p.apps(match).size}")
            if (!isYt && !isGames) {
                add("Today" to (monthDays.lastOrNull()?.takeIf { it.known }?.let { f.dur(it.ms(match = match)) } ?: "No record"))
                add("This month" to f.dur(Period(monthDays).ms(match)))
            }
        })
        if (isGames) {
            Heading("Games played")
            val games = p.apps(match)
            Group(inset = 66.dp) {
                if (games.isEmpty()) row("No games this week")
                games.forEach { g -> row(r.names.label(g.pkg), sub = "${f.dur(g.ms)} · ${plural(g.opens, "session")}", lead = { AppIcon(g.pkg, r.names.label(g.pkg)) }) { go.usage(g.pkg, date, !chosen) } }
            }
        }
        Heading(dayLabel(sel.date, r))
        val segs = sel.of(match)
        val total = sel.ms(match = match)
        if (total == 0L) Group { row("0 minutes", "Recorded, no use") }
        else if (!sel.detailed) {
            Facts(listOf("Total" to f.dur(total)))
            Note("Android kept only a daily total for this date. Individual sessions are not available.")
        } else {
            val ds = if (shorts) sel.shortsIn() else null
            val last = segs.maxOf { it.end }
            Facts(buildList {
                add("Total" to f.dur(total))
                add("Sessions" to "${segs.size}")
                if (shorts) {
                    add("Shorts" to (ds?.let { "≈${it.swipes}" } ?: na))
                    add("Time in Shorts" to (ds?.let { f.dur(it.feedMs) } ?: na))
                }
                add("First used" to f.time(segs.first().start))
                add("Last used" to if (last == sel.end) "Midnight" else f.time(last))
            })
            Heading("Sessions")
            Group {
                segs.forEach { g ->
                    val sub = if (shorts) sel.shortsIn(listOf(g.range))?.let { "≈${it.swipes} Shorts" } ?: "Shorts not available" else stateText(g)
                    row(
                        if (isGames) r.names.label(g.pkg) else span(g, sel, r), f.dur(g.end - g.start), if (isGames) "${span(g, sel, r)} · $sub" else sub, bold = isGames,
                    ) { session = sel to g }
                }
            }
        }
        if (shorts) {
            Note("Shorts are counted as swipes to another Short, so a replay adds nothing and a swipe does not mean the video was watched.")
            Button("How Shorts counting works", quiet = true) { go.page("shorts") }
        }
    }
    if (picking) PickDate(date, r, { picking = false }) { day = it.toEpochDay(); chosen = true }
    session?.let { (d, g) -> SessionSheet(d, g, r) { session = null } }
}

fun span(g: Seg, d: Day, r: Ready) = "${r.fmt.time(g.start)} – ${if (g.end == d.end) "midnight" else r.fmt.time(g.end)}"

fun stateText(g: Seg) = if (g.startsBefore || g.endsAfter) "Crosses midnight" else when (g.full.state) {
    EndState.COMPLETE -> "Complete session"
    EndState.RECONSTRUCTED -> "End estimated"
    EndState.INCOMPLETE -> "End not recorded"
    EndState.ONGOING -> "Open when last read"
}

@Composable
fun SessionSheet(d: Day, g: Seg, r: Ready, onClose: () -> Unit) = Sheet(r.names.label(g.pkg), onClose) {
    val f = r.fmt
    Words(f.long(d.date), Modifier.padding(start = 4.dp, bottom = 12.dp))
    Facts(listOf("Duration" to f.dur(g.end - g.start), "Recorded times" to span(g, d, r)))
    Spacer(Modifier.height(12.dp))
    Group {
        if (SHORTS && g.pkg == YOUTUBE) {
            val s = d.shortsIn(listOf(g.range))
            val na = "Not available"
            row("Shorts", s?.let { "≈${it.swipes}" } ?: na)
            row("Time in Shorts", s?.let { f.dur(it.feedMs) } ?: na)
            row("Other YouTube", s?.let { f.dur(g.end - g.start - it.feedMs - it.unclassifiedMs) } ?: na)
            row("Not classified", f.dur(s?.unclassifiedMs ?: (g.end - g.start)))
            if (s != null) row("Shorts accuracy", "Estimated")
        }
        row("Source", if (d.kind == Kind.IMPORTED) "Imported from Android" else "Android usage events")
        row(
            "Start and end", when (g.full.state) {
                EndState.COMPLETE -> "Both recorded"
                EndState.RECONSTRUCTED -> "Start recorded"
                EndState.INCOMPLETE -> "Start recorded"
                EndState.ONGOING -> "Still open"
            },
            when (g.full.state) {
                EndState.RECONSTRUCTED -> "Android recorded no end, so this ends when the next app opened."
                EndState.INCOMPLETE -> "The phone stopped before an end was recorded. This shows the last recorded moment."
                else -> ""
            },
        )
    }
    if (g.endsAfter) Note("This session ran until ${f.time(g.full.end)}. The last ${f.dur(g.full.end - g.end)} count towards the next day.")
    if (g.startsBefore) Note("This session began at ${f.time(g.full.start)} the day before. Those ${f.dur(g.start - g.full.start)} count towards that day.")
}

private sealed class Moment(val at: Long) {
    class Use(val g: Seg) : Moment(g.start)
    class Event(at: Long, val title: String, val text: String, val missing: Boolean = false) : Moment(at)
}

private fun moments(d: Day, r: Ready): List<Moment> = buildList {
    d.segs.forEach { add(Moment.Use(it)) }
    d.gaps.forEach { add(Moment.Event(it.first, "No record", "Until ${r.fmt.time(it.last)}. Any use in this time is not known.", true)) }
    d.screen.filter { it.type == Ev.STARTUP }.forEach { add(Moment.Event(it.time, "Phone restarted", "")) }
    // Screen off lasts until the phone is unlocked, so a glance at the lock screen doesn't split it. Android 8 only says when the screen came on.
    val wake = if (d.unlocksKnown) Ev.UNLOCKED else Ev.SCREEN_ON
    val ends = (d.screen.filter { it.type == wake || it.type == Ev.STARTUP }.map { it.time } + d.segs.map { it.start }).sorted()
    var until = 0L
    d.screen.filter { it.type == Ev.SCREEN_OFF }.forEach { e ->
        if (e.time < until) return@forEach
        until = ends.firstOrNull { it >= e.time } ?: return@forEach
        if (until - e.time >= 60_000) add(Moment.Event(e.time, "Screen off", "Until ${r.fmt.time(until)} · ${r.fmt.dur(until - e.time)}"))
    }
}.sortedBy { it.at }

@Composable
fun Activity(m: Model, r: Ready) {
    var day by rememberSaveable { mutableLongStateOf(r.today.toEpochDay()) }
    var latest by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("all") }
    var picking by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<Seg?>(null) }
    val date = LocalDate.ofEpochDay(day)
    val d = m.loaded(date) { m.repo.days(date, date).single() }

    Page {
        TabHead("Activity") { TextAction(if (latest) "Latest first" else "Earliest first") { latest = !latest } }
        DateBar(dayLabel(date, r), date > r.first, date < r.today, { day-- }, { day++ }, { picking = true })
        AccessBanner(m, r)
        if (d == null || d.date != date) return@Page
        if (!d.known) return@Page Nothing("Nothing recorded yet", "There is no activity for this date.")
        if (!d.detailed) return@Page Nothing("No timeline for this date", "Android kept only a daily total of ${r.fmt.dur(d.ms())}. FocusLens does not guess when it happened.")
        val match: (String) -> Boolean = when (filter) {
            "all" -> { _ -> true }
            "yt" -> { p -> p == YOUTUBE }
            "gm" -> r.names::isGame
            "ot" -> r.names::isOther
            else -> { p -> p == filter }
        }
        Row(Modifier.padding(top = 10.dp, bottom = 14.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            listOf("all" to "All", "yt" to "YouTube", "gm" to "Games", "ot" to "Other").forEach { (k, v) -> Chip(v, filter == k) { filter = k } }
            val one = filter.contains('.')
            Chip(if (one) r.names.label(filter) else "One app…", one) { choosing = true }
        }
        val list = moments(d, r).filter { if (it is Moment.Use) match(it.g.pkg) else filter == "all" }.let { if (latest) it.reversed() else it }
        if (list.isEmpty()) Nothing(if (filter == "all") "0 minutes" else "No matches", if (filter == "all") "Recorded, no use." else "Nothing recorded for this filter.")
        else Group(inset = if (largeText) 14.dp else 114.dp) {
            list.forEach { x ->
                add {
                    val use = (x as? Moment.Use)?.g
                    Row(
                        Modifier.fillMaxWidth().then(if (use != null) Modifier.clickable(role = Role.Button) { session = use } else Modifier.semantics(mergeDescendants = true) {})
                            .heightIn(min = 56.dp).height(IntrinsicSize.Min).padding(horizontal = 14.dp, vertical = 12.dp),
                        Arrangement.spacedBy(12.dp),
                    ) {
                        Words(r.fmt.time(x.at), Modifier.widthIn(min = 70.dp).padding(top = 2.dp), color = if (use != null) colors.ink else colors.secondary)
                        val tint = if (use != null) groupColor(use.pkg, r) else colors.fill
                        val hat = colors.hatch
                        androidx.compose.foundation.Canvas(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp))) {
                            if (x is Moment.Event && x.missing) hatch(hat, androidx.compose.ui.geometry.Offset.Zero, size) else drawRect(tint)
                        }
                        Column(Modifier.weight(1f)) {
                            if (use != null) {
                                Text(r.names.label(use.pkg), color = colors.ink, style = Type.bodyMedium)
                                Words("Until ${if (use.end == d.end) "midnight" else r.fmt.time(use.end)} · ${r.fmt.dur(use.end - use.start)}", style = Type.tiny)
                            } else if (x is Moment.Event) {
                                Words(x.title)
                                if (x.text.isNotEmpty()) Words(x.text, style = Type.tiny)
                            }
                        }
                        if (use != null) Box(Modifier.align(Alignment.CenterVertically)) { Chevron() }
                    }
                }
            }
        }
        Words(
            if (filter == "all") "${d.unlocks?.let { plural(it, "unlock") } ?: "Unlocks not available"} · ${plural(switches(d).count, "app switch").replace("switchs", "switches")}"
            else "${plural(d.of(match).size, "session")} · ${r.fmt.dur(d.ms(match = match))}",
            Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        )
    }
    if (picking) PickDate(date, r, { picking = false }) { day = it.toEpochDay() }
    if (choosing && d != null) Sheet("Show one app", { choosing = false }) {
        Group { d.packages.sortedBy { r.names.label(it).lowercase() }.forEach { p -> choice(r.names.label(p), filter == p) { filter = p; choosing = false } } }
    }
    session?.let { g -> d?.let { SessionSheet(it, g, r) { session = null } } }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(24.dp)).background(if (on) colors.ink else colors.surface).selectable(on, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 15.dp),
    Alignment.Center,
) { Text(text, color = if (on) colors.bg else colors.ink, style = Type.small, fontWeight = FontWeight.Medium) }
