package com.crazifiedstudios.focuslens.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.crazifiedstudios.focuslens.data.Report
import com.crazifiedstudios.focuslens.domain.weekStart
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ReportsScreen(m: Model, r: Ready, go: Go) {
    var kind by rememberSaveable { mutableStateOf("day") }
    var day by rememberSaveable { mutableLongStateOf(r.today.toEpochDay()) }
    var from by rememberSaveable { mutableLongStateOf(maxOf(r.first, r.today.minusDays(6)).toEpochDay()) }
    var to by rememberSaveable { mutableLongStateOf(r.today.toEpochDay()) }
    var picking by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val date = LocalDate.ofEpochDay(day)
    val month = YearMonth.from(date)
    val a = LocalDate.ofEpochDay(from)
    val b = LocalDate.ofEpochDay(to)
    val start = weekStart(date, r.settings.weekFirst)
    val key = if (kind == "custom") "$from-$to" else "$kind-$day"
    val loaded: Pair<String, Report>? = m.loaded(key) {
        val x = m.reports(it)
        key to when (kind) {
            "day" -> x.day(date)
            "week" -> x.week(date)
            "month" -> x.month(month)
            else -> x.range(a, b)
        }
    }
    val report = loaded?.takeIf { it.first == key }?.second

    Page {
        TabHead("Reports") { RoundIcon(Icons.share, "Export report", enabled = report?.empty == false) { exporting = true } }
        Segments(listOf("day" to "Day", "week" to "Week", "month" to "Month", "custom" to "Custom"), kind) { kind = it }
        fun clamp(d: LocalDate) = d.coerceIn(r.first, r.today).toEpochDay()
        when (kind) {
            "day" -> DateBar(dayLabel(date, r), date > r.first, date < r.today, { day-- }, { day++ }, { picking = "day" })
            "week" -> DateBar(weekLabel(date, r), start > r.first, start.plusDays(7) <= r.today, { day = clamp(start.minusDays(7)) }, { day = clamp(start.plusDays(7)) }, { picking = "day" })
            "month" -> DateBar(r.fmt.month(month), month > YearMonth.from(r.first), month < YearMonth.from(r.today), { day = clamp(month.minusMonths(1).atDay(1)) }, { day = clamp(month.plusMonths(1).atDay(1)) })
            else -> Group(Modifier.padding(top = 12.dp)) {
                row("From", r.fmt.long(a)) { picking = "from" }
                row("To", r.fmt.long(b)) { picking = "to" }
            }
        }
        if (kind == "custom" && a > b) return@Page Nothing("Check the dates", "The start date needs to be on or before the end date.")
        if (report == null) return@Page
        if (report.empty) return@Page Nothing("Nothing to report yet", "There are no records for ${if (kind == "custom") "these dates" else "this ${if (kind == "day") "date" else kind}"}.")
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
            Words("Total screen time")
            Text(r.fmt.dur(report.total), Modifier.padding(top = 2.dp, bottom = 6.dp), colors.ink, style = Type.big)
            if (report.sub.isNotEmpty() && kind != "day") Words(report.sub)
            if (kind == "week") {
                WeekChart(report.days, r, parts = allParts(r)) { day = it.toEpochDay(); kind = "day" }
                Legend(groupLegend())
            }
        }
        if (kind == "month") MonthGrid(report.days, r) { day = it.toEpochDay(); kind = "day" }
        if (report.facts.isNotEmpty()) Bullets(*report.facts.toTypedArray())
        Spacer(Modifier.height(16.dp))
        report.sections.forEach { s ->
            if (s.title.isNotEmpty()) Heading(s.title)
            if (s.lines.isNotEmpty()) Group(inset = if (s.lines.any { it.icon != null }) 66.dp else 14.dp) {
                s.lines.forEach { l ->
                    row(l.label, l.value, l.sub, lead = l.icon?.let { { AppIcon(it, l.label) } }, onClick = l.open?.let { { go.usage(it, if (kind == "custom") b else date, kind != "day") } })
                }
            }
            if (s.note.isNotEmpty()) Note(s.note)
        }
    }
    when (picking) {
        "day" -> PickDate(date, r, { picking = "" }) { day = it.toEpochDay() }
        "from" -> PickDate(a, r, { picking = "" }) { from = it.toEpochDay() }
        "to" -> PickDate(b, r, { picking = "" }) { to = it.toEpochDay() }
    }
    if (exporting && report != null) Sheet("Export report", { exporting = false }) {
        Group {
            row("PDF report", sub = "To read or print") { exporting = false; m.export(report, true, context::startActivity) }
            row("CSV file", sub = "To open in a spreadsheet") { exporting = false; m.export(report, false, context::startActivity) }
        }
        Note("Made on this phone. Nothing is sent unless you choose where to share it.")
    }
}
