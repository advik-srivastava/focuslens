package com.crazifiedstudios.focuslens.data

import com.crazifiedstudios.focuslens.system.SHORTS
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import androidx.core.content.FileProvider
import com.crazifiedstudios.focuslens.domain.Day
import com.crazifiedstudios.focuslens.domain.Kind
import com.crazifiedstudios.focuslens.domain.YOUTUBE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Makes files on the phone. They leave it only if a person shares them. */
class Export(private val context: Context) {
    private fun file(report: Report, ext: String): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val (a, b) = report.days.first().date to report.days.last().date
        return File(dir, "FocusLens $a${if (a == b) "" else " to $b"}.$ext")
    }

    suspend fun csv(report: Report, names: Names, fmt: Fmt): File = withContext(Dispatchers.IO) {
        file(report, "csv").apply { writeText("\uFEFF" + csvText(report.days, names, fmt)) }
    }

    suspend fun pdf(report: Report, fmt: Fmt): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val w = 595
        val h = 842
        val left = 48f
        val right = w - left
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val grey = Paint(body).apply { color = 0xFF5F5F64.toInt(); textSize = 10f }
        val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD; textSize = 13f }
        val big = Paint(bold).apply { textSize = 26f }
        val line = Paint().apply { color = 0xFFD1D1D6.toInt() }
        var number = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun next() {
            page?.let(doc::finishPage)
            number++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, number).create()).also { it.canvas.drawText("FocusLens · page $number", left, h - 28f, grey) }
            y = 56f
        }
        fun room(need: Float) { if (y + need > h - 48) next() }
        fun wrap(text: String, p: Paint, indent: Float = left) {
            var rest = text
            while (rest.isNotEmpty()) {
                var count = p.breakText(rest, true, right - indent, null)
                if (count < rest.length) rest.lastIndexOf(' ', count).let { if (it > 0) count = it }
                room(16f)
                page!!.canvas.drawText(rest.take(count), indent, y, p)
                y += p.textSize + 5
                rest = rest.drop(count).trimStart()
            }
        }
        next()
        wrap("Screen time, ${report.title}", bold)
        y += 18
        wrap(fmt.dur(report.total), big)
        if (report.sub.isNotEmpty()) wrap(report.sub, grey)
        y += 6
        report.facts.forEach { wrap("• $it", body) }
        for (s in report.sections) {
            room(60f)
            y += 14
            if (s.title.isNotEmpty()) { wrap(s.title, bold); y += 2 }
            for (l in s.lines) {
                room(24f)
                page!!.canvas.drawText(l.value, right - body.measureText(l.value), y, grey.apply { textSize = 11f })
                page!!.canvas.drawText(l.label, left, y, body)
                grey.textSize = 10f
                y += 7
                if (l.sub.isNotEmpty()) { y += 7; wrap(l.sub, grey); y -= 8 }
                page!!.canvas.drawLine(left, y, right, y, line)
                y += 14
            }
            if (s.note.isNotEmpty()) wrap(s.note, grey)
        }
        y += 10
        wrap("Time is how long an app was open on screen." + if (SHORTS) " Shorts counts (≈) are estimates of swipes." else "", grey)
        doc.finishPage(page)
        file(report, "pdf").also { f -> f.outputStream().use(doc::writeTo); doc.close() }
    }

    fun share(file: File, type: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(file.name, uri)
        return Intent.createChooser(send, file.name)
    }

    /** Reads watch-history.json from Google Takeout. Returns how many new videos were added. */
    suspend fun importYouTube(uri: Uri, dao: UsageDao): Int = withContext(Dispatchers.IO) {
        val rows = try {
            (context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open the file")).use(::watched)
        } catch (e: IllegalStateException) {
            throw IOException("Not a watch history file", e)
        }
        if (rows.isEmpty()) throw IOException("No videos in this file")
        val added = rows.chunked(500).sumOf { c -> dao.addWatched(c).count { it > 0 } }
        dao.addImport(ImportRow(source = "youtube", at = System.currentTimeMillis(), earliest = rows.minOf { it.time }, latest = rows.maxOf { it.time }, records = added))
        added
    }

    companion object {
        /** One row per session, or per app for days where Android kept only totals. */
        fun csvText(days: List<Day>, names: Names, fmt: Fmt): String = buildString {
            val time = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            fun at(ms: Long) = time.format(Instant.ofEpochMilli(ms / 1000 * 1000).atZone(fmt.zone))
            append("date,app,package,category,start,end,seconds,session_end,shorts_estimate,source\r\n")
            fun row(vararg v: Any?) = append(v.joinToString(",") { cell(it?.toString() ?: "") }).append("\r\n")
            for (d in days) when (d.kind) {
                Kind.NONE -> row(d.date, "", "", "", "", "", "", "", "", "no record")
                Kind.TOTALS -> d.totals.entries.sortedByDescending { it.value }
                    .forEach { (p, ms) -> row(d.date, names.label(p), p, names.category(p).label, "", "", ms / 1000, "", "", "daily total") }
                else -> {
                    if (d.segs.isEmpty()) row(d.date, "", "", "", "", "", 0, "", "", "recorded, no use")
                    for (s in d.segs) {
                        val shorts = if (s.pkg == YOUTUBE) d.shortsIn(listOf(s.range))?.swipes ?: "not available" else ""
                        row(d.date, names.label(s.pkg), s.pkg, names.category(s.pkg).label, at(s.start), at(s.end), (s.end - s.start) / 1000, s.full.state.name.lowercase(), shorts, d.kind.name.lowercase())
                    }
                }
            }
        }

        /** Quotes a value, and stops a spreadsheet from running an app's name as a formula. */
        private fun cell(v: String): String {
            val safe = if (v.isNotEmpty() && v[0] in "=+-@\t\r") "'$v" else v
            return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
        }

        fun watched(input: InputStream): List<WatchedRow> {
            val out = ArrayList<WatchedRow>()
            JsonReader(input.reader()).use { r ->
                r.beginArray()
                while (r.hasNext()) {
                    var title = ""
                    var url = ""
                    var time = ""
                    var channel: String? = null
                    r.beginObject()
                    while (r.hasNext()) {
                        val name = r.nextName()
                        val text = r.peek() == JsonToken.STRING
                        when {
                            name == "title" && text -> title = r.nextString()
                            name == "titleUrl" && text -> url = r.nextString()
                            name == "time" && text -> time = r.nextString()
                            name == "subtitles" && r.peek() == JsonToken.BEGIN_ARRAY -> {
                                r.beginArray()
                                while (r.hasNext()) {
                                    r.beginObject()
                                    while (r.hasNext()) if (r.nextName() == "name" && channel == null) channel = r.nextString() else r.skipValue()
                                    r.endObject()
                                }
                                r.endArray()
                            }
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                    val at = try { Instant.parse(time).toEpochMilli() } catch (_: DateTimeParseException) { continue }
                    if (url.startsWith("https://www.youtube.com/")) out += WatchedRow(time = at, title = title.removePrefix("Watched "), channel = channel, url = url)
                }
                r.endArray()
            }
            return out
        }
    }
}
