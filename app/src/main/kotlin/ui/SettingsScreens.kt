package com.crazifiedstudios.focuslens.ui

import com.crazifiedstudios.focuslens.system.SHORTS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crazifiedstudios.focuslens.BuildConfig
import com.crazifiedstudios.focuslens.data.Category
import com.crazifiedstudios.focuslens.data.Collector
import com.crazifiedstudios.focuslens.system.Access
import com.crazifiedstudios.focuslens.system.Opener.open
import com.crazifiedstudios.focuslens.system.Protect
import com.crazifiedstudios.focuslens.system.ShortsService
import kotlinx.coroutines.launch
import java.time.DayOfWeek

/** Pages that need the PIN before they open. */
val LOCKED = setOf("access", "background", "protect", "study", "bed", "categories", "weekstart", "time", "keep", "delete", "import")

@Composable
fun Credit() = Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val context = LocalContext.current
    Words("Made with ❤️ by Crazified Studios", Modifier.semantics { contentDescription = "Made with love by Crazified Studios" }, Type.tiny)
    TextAction("crazifiedstudios.com") { context.open(listOf(android.content.Intent(android.content.Intent.ACTION_VIEW, "https://crazifiedstudios.com".toUri()))) }
}

private fun protectText(p: Protect) = when (p) { Protect.OFF -> "Off"; Protect.WARN -> "Warn first"; Protect.PIN -> "PIN required" }

@Composable
fun SettingsHome(m: Model, r: Ready, go: Go) {
    val access = m.access.collectAsStateWithLifecycle().value ?: Access()
    val release by m.release.collectAsStateWithLifecycle()
    val s = r.settings
    val f = r.fmt
    fun open(page: String): () -> Unit = { if (page in LOCKED) m.guard { go.page(page) } else go.page(page) }
    Page {
        TabHead("Settings")
        Heading("Parents", Modifier.offset(y = (-16).dp).padding(bottom = 0.dp))
        Group(Modifier.offset(y = (-16).dp)) {
            row("Change PIN") { m.guard { m.changingPin = true } }
            row("Uninstall protection", protectText(access.protect), onClick = open("protect"))
        }
        Note(if (m.unlocked) "Unlocked until you leave Settings." else "Changes to settings need the parent PIN.")
        Heading("Tracking")
        Group {
            row("Tracking health", if (!access.usage) "Access off" else if ((SHORTS && !access.shorts) || !access.background) "Limited" else "Good", onClick = open("health"))
            row("Usage Access", if (access.usage) "On" else "Off", onClick = open("access"))
            if (SHORTS) row("Shorts counting", if (access.shorts) "On, estimated" else "Off", onClick = open("shorts"))
            row("Run in background", if (access.background) "On" else "Off", onClick = open("background"))
            row("Import history", onClick = open("import"))
            row("Refresh now", if (r.now > 0) f.time(r.now) else "", tint = Tokens::accent) { m.refresh(tell = true) }
        }
        Heading("Activity preferences")
        Group {
            row("Study hours", if (s.studyOn) "${f.clock(s.studyFrom)} – ${f.clock(s.studyTo)}" else "Off", onClick = open("study"))
            row("Bedtime hours", "${f.clock(s.bedFrom)} – ${f.clock(s.bedTo)}", onClick = open("bed"))
            row("App categories", onClick = open("categories"))
            row("Week starts on", if (s.weekFirst == DayOfWeek.MONDAY) "Monday" else "Sunday", onClick = open("weekstart"))
        }
        Heading("Data")
        Group {
            row("Keep records for", KEEP.getValue(s.keepDays), onClick = open("keep"))
            row("Storage used", onClick = open("storage"))
            row("Delete records", onClick = open("delete"))
        }
        Heading("Appearance")
        Group {
            row("Light or dark", "Follows phone")
            row("Time format", when (s.h24) { null -> "Follows phone"; true -> "24-hour"; false -> "12-hour" }, onClick = open("time"))
            row("Text size", "Follows phone")
        }
        Heading("About")
        Group {
            row("Software update", if (release != null) "1 available" else "", onClick = open("update"))
            row("Version", BuildConfig.VERSION_NAME)
            row("Privacy", onClick = open("privacy"))
            row("What FocusLens can’t measure", onClick = open("limits"))
            row("Open-source licenses", onClick = open("licenses"))
        }
        Credit()
    }
}

private val KEEP = linkedMapOf(90 to "90 days", 180 to "180 days", 365 to "365 days", 730 to "2 years")

@Composable
fun SettingsPage(page: String, m: Model, r: Ready, go: Go) {
    val access = m.access.collectAsStateWithLifecycle().value ?: Access()
    val context = LocalContext.current
    val phone = m.app.phone
    val s = r.settings
    when (page) {
        "health" -> Health(m, r, go, access)
        "access" -> SubPage("Usage Access", go.back) {
            Group { switch("Allow FocusLens to read app usage", access.usage) { context.open(phone.usageIntents()) } }
            Note("This opens Android’s own Usage Access page. FocusLens uses it to read which app was on screen and when. Turning it off stops new records and keeps old ones.")
        }
        "background" -> SubPage("Run in background", go.back) {
            Group {
                switch("Keep FocusLens running", access.background) { context.open(if (access.background) phone.appInfoIntents() else phone.batteryIntents()) }
                row("Open this phone’s settings") { context.open(phone.autostartIntents()) }
            }
            Note("Stops the phone from closing FocusLens to save battery. If this is off, records may arrive late.")
            Heading("On this phone")
            Bullets(*phone.brand.steps.toTypedArray())
            Note("The wording can differ between phones.")
        }
        "shorts" -> SubPage("Shorts counting", go.back) {
            Group {
                switch("Count Shorts", access.shorts, "Uses Android’s Accessibility permission") { m.guard { context.open(phone.shortsIntents()) } }
                if (!access.shorts) row("Android says “Restricted setting”?", sub = "Open App info, tap ⋮, then Allow restricted settings") { m.guard { context.open(phone.appInfoIntents()) } }
            }
            Note("Android has no official Shorts counter. With your permission, FocusLens can notice when YouTube’s Shorts player is on screen and when it moves to another Short.")
            Heading("What it looks at")
            Bullets("Only the YouTube app. Android is told to send nothing from other apps.", "Whether the Shorts player is open, and when it changes page.", "Never titles, comments, searches, accounts or typing.")
            Heading("How accurate it is")
            Bullets(
                "Every count is an estimate, marked with ≈.",
                "Counts begin once FocusLens has recognised Shorts in this version of YouTube.",
                "A YouTube update can stop it working. FocusLens then shows “Not available”, never zero.",
                "It cannot count Shorts from before it was turned on.",
                "Switching or signing out of accounts does not reset it.",
            )
            Note("Turning this off does not affect YouTube time or anything else.")
        }
        "import" -> Import(m, r, go)
        "study" -> SubPage("Study hours", go.back) {
            Group {
                switch("Report on study hours", s.studyOn) { on -> m.set { it.copy(studyOn = on) } }
                if (s.studyOn) {
                    add { TimeRow("Starts", s.studyFrom, r) { t -> m.set { it.copy(studyFrom = t) } } }
                    add { TimeRow("Ends", s.studyTo, r) { t -> m.set { it.copy(studyTo = t) } } }
                    row("Days", "Monday – Friday")
                }
            }
            Note("Daily reports show what was open during these hours. Nothing is blocked.")
        }
        "bed" -> SubPage("Bedtime hours", go.back) {
            Group {
                add { TimeRow("Starts", s.bedFrom, r) { t -> m.set { it.copy(bedFrom = t) } } }
                add { TimeRow("Ends", s.bedTo, r) { t -> m.set { it.copy(bedTo = t) } } }
            }
            Note("Daily reports show phone use in this window. Nothing is blocked.")
        }
        "categories" -> SubPage("App categories", go.back) {
            var editing by remember { mutableStateOf<String?>(null) }
            val apps = r.names.rows.values.sortedBy { it.label.lowercase() }
            if (apps.isEmpty()) Nothing("No apps yet", "Apps appear here once they have been used.")
            else Group(inset = 66.dp) { apps.forEach { a -> row(a.label, r.names.category(a.pkg).label, lead = { AppIcon(a.pkg, a.label) }) { editing = a.pkg } } }
            Note("Anything marked Game counts towards Gaming, including past records.")
            editing?.let { p ->
                Sheet(r.names.label(p), { editing = null }) { Group { Category.entries.forEach { c -> choice(c.label, r.names.category(p) == c) { m.category(p, c); editing = null } } } }
            }
        }
        "weekstart" -> SubPage("Week starts on", go.back) {
            Group { listOf(DayOfWeek.MONDAY to "Monday", DayOfWeek.SUNDAY to "Sunday").forEach { (d, l) -> choice(l, s.weekFirst == d) { m.set { it.copy(weekFirst = d) } } } }
        }
        "time" -> SubPage("Time format", go.back) {
            Group { listOf(null to "Follow phone", false to "12-hour", true to "24-hour").forEach { (v, l) -> choice(l, s.h24 == v) { m.set { it.copy(h24 = v) } } } }
        }
        "keep" -> SubPage("Keep records for", go.back) {
            var ask by remember { mutableStateOf<Int?>(null) }
            Group { KEEP.forEach { (d, l) -> choice(l, s.keepDays == d) { if (d < s.keepDays) ask = d else m.set { it.copy(keepDays = d) } } } }
            Note("Older records are deleted from this phone automatically.")
            ask?.let { d ->
                Confirm("Keep records for ${KEEP[d]}?", "Any records older than that will be removed from this phone. This can’t be undone.", "Delete older records", { ask = null }) {
                    m.set { it.copy(keepDays = d) }.invokeOnCompletion { m.refresh() }
                }
            }
        }
        "storage" -> SubPage("Storage used", go.back) {
            fun size(files: List<java.io.File>) = android.text.format.Formatter.formatShortFileSize(context, files.sumOf { it.length() })
            val db = context.getDatabasePath("focuslens.db")
            Group {
                row("Usage records", size(listOf(db, java.io.File(db.path + "-wal"))))
                row("Last exported report", size(java.io.File(context.cacheDir, "reports").listFiles().orEmpty().toList()))
            }
            Note("Everything is stored on this phone.")
        }
        "delete" -> SubPage("Delete records", go.back) {
            var ask by remember { mutableStateOf<String?>(null) }
            Group {
                row("Older than 30 days", tint = Tokens::bad) { ask = "old" }
                if (SHORTS) row("Shorts counts only", tint = Tokens::bad) { ask = "shorts" }
                row("All records", tint = Tokens::bad) { ask = "all" }
            }
            Note("Deleted records cannot be recovered. Export a copy first if you may need them.")
            ask?.let { k ->
                val what = when (k) { "old" -> "Records more than 30 days old"; "shorts" -> "All Shorts counts"; else -> "Every usage record" }
                Confirm("Delete these records?", "$what will be removed from this phone. This can’t be undone.", "Delete records", { ask = null }) { m.delete(k) }
            }
        }
        "protect" -> Protection(m, go, access)
        "pinlock" -> SubPage("Require the PIN", go.back) {
            Words("Android only lets an app block its own removal when it manages the phone. A parent sets this up once, with a USB cable and a computer.", Modifier.padding(horizontal = 4.dp), Type.body)
            Heading("Steps")
            Bullets(
                "Remove every account from the phone in Android’s settings. They go back on afterwards.",
                "Turn on USB debugging in Developer options, and connect the phone to the computer.",
                "Run this on the computer, then return here and choose Require the PIN again.",
            )
            SelectionContainer(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(14.dp)) {
                Text("adb shell dpm set-device-owner ${BuildConfig.APPLICATION_ID}/.system.Admin", color = colors.ink, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            }
            Note("Android will show that the phone is managed. Some brands may not allow it. A parent can turn it off in FocusLens at any time. Turn USB debugging off again afterwards.")
        }
        "update" -> Update(m, r, go)
        "privacy" -> SubPage("Privacy", go.back) {
            Text("What is recorded", Modifier.padding(start = 4.dp, bottom = 8.dp), colors.ink, style = Type.section)
            Bullets("Which app was on screen, and when.", "When the screen turned on or off, was locked or unlocked, and when the phone restarted.", *(if (SHORTS) arrayOf("Shorts swipes, only if you turn that on.") else emptyArray()))
            Heading("What is never recorded")
            Bullets("Messages, passwords, searches or typing.", "Camera, microphone, location or screenshots.", "Google account details.")
            Heading("Where it stays")
            Words(
                "On this phone only. FocusLens goes online only to check GitHub for app updates and download them, and never sends usage records. You can turn those checks off. " +
                    "Records are left out of Android’s cloud backup, so they don’t move to a new phone. To stop tracking, turn off Usage Access or uninstall the app.",
                Modifier.padding(horizontal = 4.dp), Type.body, colors.ink,
            )
        }
        "limits" -> SubPage("What FocusLens can’t measure", go.back) {
            Bullets(
                "Whether someone was actually watching, studying or playing. It records which app was open.",
                "YouTube in a browser. That time counts as the browser.",
                "Other devices, other Android users, or a private space.",
                "Whether a YouTube video was educational.",
                if (SHORTS) "The full Shorts count. Swipes are estimated." else "How many Shorts were watched. This edition counts all YouTube time together.",
                "Video playing in a small floating window, or sound playing with the screen off.",
            )
            Heading("How time is counted")
            Words("When two apps share the screen, each app gets its own time but total screen time counts those minutes once. Time in FocusLens is not counted.", Modifier.padding(horizontal = 4.dp), Type.body, colors.ink)
        }
        "licenses" -> SubPage("Open-source licenses", go.back) {
            Group { listOf("Kotlin and Coroutines", "Jetpack Compose", "AndroidX (Room, WorkManager, DataStore, Navigation)").forEach { row(it, "Apache 2.0") } }
            Note("The Apache License 2.0 is at apache.org/licenses/LICENSE-2.0.")
        }
    }
}

@Composable
private fun Confirm(title: String, text: String, action: String, onClose: () -> Unit, onYes: () -> Unit) = Sheet(title, onClose) {
    Words(text, Modifier.padding(horizontal = 4.dp))
    Button(action, danger = true) { onClose(); onYes() }
    Button("Cancel", quiet = true, onClick = onClose)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, value: Int, r: Ready, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), colors.ink, style = Type.body)
        Words(r.fmt.clock(value), style = Type.body)
        Chevron()
    }
    if (open) {
        val state = rememberTimePickerState(value / 60, value % 60, r.fmt.h24)
        AlertDialog({ open = false }, { TextButton({ onChange(state.hour * 60 + state.minute); open = false }) { Text("Done") } }, dismissButton = { TextButton({ open = false }) { Text("Cancel") } }, text = { TimePicker(state) })
    }
}

@Composable
private fun Health(m: Model, r: Ready, go: Go, a: Access) = SubPage("Tracking health", go.back) {
    class Info(val sessions: Int, val totalsFrom: Long?, val sessionsFrom: Long?, val shortsFrom: Long?, val gaps: List<com.crazifiedstudios.focuslens.data.GapRow>, val off: List<com.crazifiedstudios.focuslens.data.HealthRow>)
    val i = m.loaded(a) {
        val d = m.repo.dao
        Info(d.sessionCount(), d.firstTotal(), d.firstSession(), d.cover(0, Long.MAX_VALUE).firstOrNull()?.start, d.gaps(0, Long.MAX_VALUE), d.health())
    } ?: return@SubPage
    val f = r.fmt
    val good = colors.good
    val warn = colors.warn
    val bad = colors.bad
    fun at(t: Long) = m.repo.dateOf(t).let { if (it == r.today) "Today, ${f.time(t)}" else "${f.short(it)}, ${f.time(t)}" }
    val late = System.currentTimeMillis() - r.now > 6 * Collector.HOUR
    Group {
        listOfNotNull(
            Triple("Usage Access", if (a.usage) "On" else "Off", if (a.usage) good else bad),
            Triple("Records on this phone", if (i.sessions > 0) "Good" else "Empty", if (i.sessions > 0) good else warn),
            Triple("Last collection", if (r.now > 0) at(r.now) else "Not yet", if (!a.usage) bad else if (late) warn else good),
            Triple("Run in background", if (a.background) "Allowed" else "May be delayed", if (a.background) good else warn),
            Triple("Shorts counting", if (!a.shorts) "Off" else if (ShortsService.proven) "On, estimated" else "Waiting to see a Short", warn).takeIf { SHORTS },
        ).forEach { (l, v, c) -> row(l, v, lead = { Dot(c) }) }
    }
    AccessBanner(m, r)
    if (i.sessions > 0) {
        Heading("Records")
        Group {
            i.totalsFrom?.let { row("Daily totals from", f.short(java.time.LocalDate.ofEpochDay(it))) }
            i.sessionsFrom?.let { row("Sessions from", f.short(m.repo.dateOf(it))) }
            if (SHORTS) row("Shorts counts from", i.shortsFrom?.let { f.short(m.repo.dateOf(it)) } ?: "Not available")
        }
    }
    Heading("Known gaps")
    Group {
        if (i.gaps.isEmpty()) row("None")
        i.gaps.forEach { row("${at(it.start)} – ${at(it.end)}", sub = "Android had already deleted these events") }
    }
    if (i.off.isNotEmpty()) {
        Heading("Switched off")
        Group {
            i.off.forEach { h -> row(if (h.component == Collector.ACCESS) "Usage Access" else "Shorts counting", sub = "Last seen on ${at(h.since)}. " + (h.until?.let { "Back on by ${at(it)}." } ?: "Still off.")) }
        }
    }
    Note("A late background collection is not a gap. Android holds recent events, and FocusLens picks them up the next time it runs.")
}

@Composable
private fun Import(m: Model, r: Ready, go: Go) = SubPage("Import history", go.back) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) m.importYouTube(uri) }
    val data = m.loaded { m.repo.dao.imports() to m.repo.dao.watched(100) }
    val phone = data?.first?.lastOrNull { it.source == "android" }
    Text("From this phone", Modifier.padding(start = 4.dp, bottom = 10.dp), colors.ink, style = Type.section)
    Group {
        row("App usage", if (phone?.earliest != null) "Imported" else "Nothing to import")
        phone?.earliest?.let { row("Going back to", r.fmt.short(m.repo.dateOf(it))) }
        if (SHORTS) row("Earlier Shorts counts", "Unavailable")
    }
    Heading("From YouTube")
    Words(
        "You can add a watch history file from Google Takeout to see video titles and channels. It stays separate from phone usage because it may include other devices. It has no watch times. " +
            "In Takeout, choose JSON as the history format, then pick watch-history.json here.",
        Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
    )
    Group { row("Choose history file", tint = Tokens::accent) { pick.launch(arrayOf("application/json", "application/octet-stream", "text/*")) } }
    val videos = data?.second.orEmpty()
    if (videos.isNotEmpty()) {
        Heading("Latest videos")
        Group { videos.forEach { v -> row(v.title, sub = listOfNotNull(v.channel, "${r.fmt.short(m.repo.dateOf(v.time))}, ${r.fmt.time(v.time)}").joinToString(" · ")) } }
    }
}

@Composable
private fun Protection(m: Model, go: Go, a: Access) = SubPage("Uninstall protection", go.back) {
    val context = LocalContext.current
    var code by remember { mutableStateOf<String?>(null) }
    var replace by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Group {
        choice("Require the PIN", a.protect == Protect.PIN, "Can’t be removed without a parent. Set up once from a computer.") { if (!m.protect(Protect.PIN)) go.page("pinlock") }
        choice("Warn first", a.protect == Protect.WARN, "Android shows a warning, but it can still be removed.") { if (!m.protect(Protect.WARN)) context.open(m.app.phone.adminIntents()) }
        choice("Off", a.protect == Protect.OFF, "Can be removed like any app.") { m.protect(Protect.OFF) }
    }
    Note("Permissions can still be switched off in Android’s own settings. FocusLens notes when that happens and shows it in Tracking health.")
    Heading("Recovery code")
    Group { row("Create a new recovery code", sub = "The old one stops working") { replace = true } }
    if (replace) Sheet("Create a new recovery code?", { replace = false }) {
        Words("The code you wrote down before will stop working.", Modifier.padding(horizontal = 4.dp))
        Button("Create code") { replace = false; scope.launch { code = m.app.pin.newCode() } }
        Button("Cancel", quiet = true) { replace = false }
    }
    code?.let { Sheet("Recovery code", { code = null }) { Words("Use this if you forget the PIN. Write it down and keep it somewhere private. It won’t be shown again."); Code(it) } }
}

@Composable
fun Code(code: String) = Box(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(vertical = 26.dp, horizontal = 10.dp), Alignment.Center) {
    Text("${code.take(4)}-${code.drop(4)}", color = colors.ink, style = Type.number, textAlign = TextAlign.Center)
}

@Composable
private fun Update(m: Model, r: Ready, go: Go) = SubPage("Software update", go.back) {
    val context = LocalContext.current
    val state by m.update.collectAsStateWithLifecycle()
    val release by m.release.collectAsStateWithLifecycle()
    val found = release
    if (found != null) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(14.dp), Arrangement.spacedBy(6.dp)) {
            Text("FocusLens ${found.version}", color = colors.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
            Words(found.notes.ifEmpty { "No notes for this version." })
        }
        val busy = state == UpdateState.Downloading
        Button(if (busy) "Downloading…" else "Download and install", enabled = !busy) {
            m.guard {
                if (m.app.updates.canInstall()) m.installUpdate()
                else { m.message.value = "Allow FocusLens to install apps, then try again."; context.open(m.app.phone.installIntents()) }
            }
        }
    } else Group {
        row("FocusLens ${BuildConfig.VERSION_NAME}", when (state) { UpdateState.Checking -> "Checking…"; UpdateState.Current -> "Up to date"; else -> "Installed" })
        row("Check for updates", tint = Tokens::accent) { if (state != UpdateState.Checking) m.checkUpdate() }
    }
    (state as? UpdateState.Failed)?.let { Words(it.why, Modifier.padding(start = 4.dp, top = 10.dp), color = colors.bad) }
    Heading("Automatic checks")
    Group { switch("Check once a day", r.settings.autoUpdate) { on -> m.guard { m.set { it.copy(autoUpdate = on) } } } }
    Note("Updates come from the FocusLens page on GitHub. FocusLens only asks for the latest version and never sends usage records. Installing needs the parent PIN, and saved records are kept.")
}
