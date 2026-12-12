package com.crazifiedstudios.focuslens.ui

import com.crazifiedstudios.focuslens.system.SHORTS
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crazifiedstudios.focuslens.domain.Day
import com.crazifiedstudios.focuslens.domain.YOUTUBE
import com.crazifiedstudios.focuslens.domain.unionMs
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import kotlin.math.ceil

/** One piece of a bar. */
data class Part(val ms: Long, val color: Color, val hatched: Boolean = false)

/** Bar tops are whole steps, so the middle line is always a round number. */
private fun scale(maxMs: Long): Int {
    val h = ceil(maxMs / 3_600_000.0).toInt()
    return listOf(1, 2, 4, 6, 8, 12, 16, 24).first { it >= h.coerceIn(1, 24) }
}

@Composable
fun WeekChart(days: List<Day>, r: Ready, selected: LocalDate? = null, parts: (Day) -> List<Part>, onDay: (LocalDate) -> Unit) {
    val data = days.map { if (it.known && it.date <= r.today) parts(it) else null }
    val top = scale(data.maxOfOrNull { p -> p?.sumOf { it.ms } ?: 0 } ?: 0)
    val c = colors
    Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(194.dp)) {
        Column(Modifier.fillMaxWidth().height(168.dp), Arrangement.SpaceBetween) {
            listOf(if (top == 1) "1h" else "${top}h", if (top == 1) "30m" else "${top / 2}h", "0").forEach {
                Box(Modifier.fillMaxWidth().height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    if (it != "0") Words(it, Modifier.align(Alignment.TopEnd).padding(top = 2.dp).clearAndSetSemantics { }, Type.tiny)
                }
            }
        }
        Row(Modifier.fillMaxSize().padding(end = 34.dp)) {
            days.forEachIndexed { i, d ->
                val p = data[i]
                val future = d.date > r.today
                val on = d.date == selected
                val say = "${r.fmt.long(d.date)}: " + if (future) "not yet" else if (p == null) "no record" else r.fmt.dur(p.sumOf { it.ms })
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).clickable(p != null, role = Role.Button) { onDay(d.date) }
                        .clearAndSetSemantics { contentDescription = say; this.selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.width(24.dp).height(168.dp).alpha(if (selected != null && !on) 0.5f else 1f)) {
                        if (p == null) {
                            if (!future) hatch(c.hatch, Offset.Zero, size)
                        } else if (p.sumOf { it.ms } == 0L) {
                            drawRect(c.secondary, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
                        } else {
                            val full = top * 3_600_000f
                            val h = (p.sumOf { it.ms } / full * size.height).coerceIn(3.dp.toPx(), size.height)
                            val round = CornerRadius(5.dp.toPx())
                            val shape = Path().apply { addRoundRect(RoundRect(Rect(0f, size.height - h, size.width, size.height), round, round)) }
                            clipPath(shape) {
                                var y = size.height
                                for (x in p) {
                                    val ph = x.ms / full * size.height
                                    if (ph <= 0) continue
                                    if (x.hatched) hatch(x.color, Offset(0f, y - ph), Size(size.width, ph)) else drawRect(x.color, Offset(0f, y - ph), Size(size.width, ph))
                                    y -= ph
                                    drawRect(c.bg, Offset(0f, y), Size(size.width, 2.dp.toPx()))
                                }
                            }
                        }
                    }
                    Box(Modifier.height(26.dp), Alignment.Center) {
                        Text(
                            d.date.dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.ENGLISH),
                            Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) c.ink else Color.Transparent).padding(horizontal = 3.dp),
                            if (on) c.bg else c.secondary, style = Type.tiny, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, Type.tiny.fontSize),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun groupColor(pkg: String, r: Ready) = if (pkg == YOUTUBE) colors.youtube else if (r.names.isGame(pkg)) colors.game else colors.other

/** YouTube, games and everything else, drawn from the bottom up. */
@Composable
fun allParts(r: Ready): (Day) -> List<Part> {
    val c = colors
    return { d ->
        val yt = d.ms { it == YOUTUBE }
        val total = d.ms()
        val game = d.ms(match = r.names::isGame).coerceAtMost(total - yt)
        listOf(Part(yt, c.youtube), Part(game, c.game), Part(total - yt - game, c.other))
    }
}

@Composable
fun groupLegend(extra: Boolean = false) =
    listOf(Key("YouTube", colors.youtube), Key("Games", colors.game), Key("Other apps", colors.other)) + if (extra) listOf(Key("No record", colors.hatch, true)) else emptyList()

/** Midnight to midnight, showing when the phone was used. */
@Composable
fun DayStrip(d: Day, r: Ready) {
    if (!d.detailed) {
        Words("Android kept only a daily total for this date, so the times of use are not known.", Modifier.padding(top = 12.dp))
        return
    }
    val c = colors
    val tint = d.packages.associateWith { groupColor(it, r) }
    Canvas(
        Modifier.padding(top = 16.dp).fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp)).background(c.fill)
            .semantics { contentDescription = "When the phone was used, midnight to midnight" },
    ) {
        fun x(t: Long) = (t - d.start).toFloat() / (d.end - d.start) * size.width
        d.segs.forEach { drawRect(tint.getValue(it.pkg), Offset(x(it.start), 0f), Size((x(it.end) - x(it.start)).coerceAtLeast(1.5.dp.toPx()), size.height)) }
        d.gaps.forEach { hatch(c.hatch, Offset(x(it.first), 0f), Size(x(it.last) - x(it.first), size.height)) }
        if (d.date == r.today) drawRect(c.ink, Offset(x(r.now), 0f), Size(2.dp.toPx(), size.height))
    }
    Row(Modifier.fillMaxWidth().padding(top = 5.dp).clearAndSetSemantics { }, Arrangement.SpaceBetween) {
        (if (r.fmt.h24) listOf("00", "06", "12", "18", "24") else listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")).forEach { Words(it, style = Type.tiny) }
    }
    Legend(groupLegend(d.gaps.isNotEmpty()))
}

/** Darker days had more screen time. Striped days have no record. */
@Composable
fun MonthGrid(days: List<Day>, r: Ready, onDay: (LocalDate) -> Unit) {
    val first = r.settings.weekFirst
    val max = days.filter { it.known }.maxOfOrNull { it.ms() }?.coerceAtLeast(1) ?: 1
    val c = colors
    val cells: List<Day?> = List((days.first().date.dayOfWeek.value - first.value + 7) % 7) { null } + days
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0L..6L).forEach { Words(first.plus(it).getDisplayName(DayStyle.SHORT, Locale.ENGLISH).take(2), Modifier.weight(1f).clearAndSetSemantics { }, Type.tiny, align = TextAlign.Center) }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { d ->
                    if (d == null) return@forEach Spacer(Modifier.weight(1f))
                    val share = if (d.known) 0.12f + 0.68f * d.ms() / max else 0f
                    val fill = lerp(c.surface, c.accent, share)
                    val say = "${r.fmt.long(d.date)}: " + if (d.known) r.fmt.dur(d.ms()) else if (d.date > r.today) "not yet" else "no record"
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (d.known) fill else Color.Transparent)
                            .clickable(d.known, role = Role.Button) { onDay(d.date) }.clearAndSetSemantics { contentDescription = say },
                        Alignment.Center,
                    ) {
                        if (!d.known && d.date < r.today) Canvas(Modifier.matchParentSize()) { hatch(c.line, Offset.Zero, size) }
                        Text("${d.date.dayOfMonth}", color = if (!d.known) c.secondary else if (fill.luminance() > 0.179f) Color.Black else Color.White, style = Type.body, fontWeight = if (d.date == r.today) FontWeight.Bold else null)
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Note("Darker means more screen time. Striped days have no record. Tap a day to open it.")
}

/** YouTube split into Shorts and the rest, with time that can't be classified kept separate. */
@Composable
fun youtubeParts(): (Day) -> List<Part> {
    val c = colors
    return { d ->
        val total = d.ms { it == YOUTUBE }
        val s = d.shortsIn()
        if (!SHORTS) listOf(Part(total, c.youtube))
        else if (s == null) listOf(Part(total, c.hatch, true))
        else listOf(Part(s.feedMs, c.youtube), Part(total - s.feedMs - s.unclassifiedMs, c.youtubeOther), Part(s.unclassifiedMs, c.hatch, true))
    }
}
