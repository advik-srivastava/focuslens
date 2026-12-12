package com.crazifiedstudios.focuslens.ui

import com.crazifiedstudios.focuslens.system.SHORTS
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crazifiedstudios.focuslens.R
import com.crazifiedstudios.focuslens.system.Access
import com.crazifiedstudios.focuslens.system.Opener.open
import com.crazifiedstudios.focuslens.system.Protect
import java.time.LocalDate

private class Step(val title: String, val about: String, val how: List<String>, val need: String, val on: (Access) -> Boolean, val intents: () -> List<android.content.Intent>, val more: Pair<String, () -> List<android.content.Intent>>? = null)

private val lead = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)

@Composable
private fun Frame(bottom: @Composable ColumnScope.() -> Unit, top: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxSize().background(colors.bg).safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).fillMaxWidth().padding(vertical = if (top) 12.dp else 20.dp), Arrangement.spacedBy(14.dp, if (top) Alignment.Top else Alignment.CenterVertically), content = content)
            Column(Modifier.padding(bottom = 16.dp), content = bottom)
        }
    }

@Composable
fun Setup(m: Model) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val access = m.access.collectAsStateWithLifecycle().value ?: Access(false, false)
    when (step) {
        0 -> Frame({ Button("Get started") { step = 1 }; Credit() }) {
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.res.colorResource(R.color.brand)), Alignment.Center) {
                Image(painterResource(R.drawable.logo), null, Modifier.fillMaxSize().scale(1.35f))
            }
            Title("FocusLens")
            Words("Every minute, accounted for.", style = TextStyle(fontSize = 18.sp, lineHeight = 25.sp))
        }
        1 -> Frame({ Button("Continue") { step = 2 } }) {
            Title("Set this up together")
            Words("FocusLens shows how this phone is used. Whoever uses it should know it’s here.", style = lead)
            Words("It never reads messages, searches or passwords. Usage records stay on this phone.", style = lead)
        }
        2 -> { BackHandler { step = 1 }; NewPin(m, null) { step = 3 } }
        3 -> {
            // Made once. If this screen is recreated, the code on it is the one that works.
            var code by rememberSaveable { mutableStateOf("") }
            LaunchedEffect(Unit) { if (code.isEmpty()) code = m.app.pin.newCode() }
            Frame({ Button("I’ve written it down", enabled = code.isNotEmpty()) { step = 4 } }) {
                Title("Save this code")
                Words("It’s the only way back in if you forget the PIN. Write it down and keep it private.", style = lead)
                if (code.isNotEmpty()) Code(code)
            }
        }
        4 -> Permissions(m, access, context) { step = 5 }
        else -> Importing(m, access)
    }
}

@Composable
private fun Permissions(m: Model, access: Access, context: android.content.Context, onNext: () -> Unit) {
    val phone = m.app.phone
    var open by rememberSaveable { mutableIntStateOf(-1) }
    val steps = remember {
        listOfNotNull(
            Step("Usage Access", "Lets FocusLens read which app was open, and when.", listOf("Find FocusLens in the list", "Turn on Permit usage access"), "Required", { it.usage }, phone::usageIntents),
            Step("Run in background", "Stops the phone from closing FocusLens to save battery.", listOf("Tap Allow when Android asks"), "Required", { it.background }, phone::batteryIntents, "Open this phone’s battery settings" to phone::autostartIntents),
            Step(
                "Shorts counting", "Estimates how many Shorts were swiped. It looks only at YouTube, never at titles, searches or typing.",
                listOf("Tap Installed apps or Downloaded apps", "Tap FocusLens and turn it on", "If Android says “Restricted setting”, use the second button, tap ⋮, then Allow restricted settings"),
                "Recommended", { it.shorts }, phone::shortsIntents, "Open App info" to phone::appInfoIntents,
            ).takeIf { SHORTS },
            Step("Uninstall warning", "Android warns before FocusLens can be removed. A full PIN lock can be added later in Settings.", listOf("Tap Activate on the next screen"), "Recommended", { it.protect != Protect.OFF }, phone::adminIntents),
        )
    }
    val s = steps.getOrNull(open)
    if (s != null) {
        BackHandler { open = -1 }
        // Go back to the list as soon as the switch is on.
        LaunchedEffect(s.on(access)) { if (s.on(access)) open = -1 }
        Frame({
            Button("Open Android settings") { context.open(s.intents()) }
            s.more?.let { (label, to) -> Button(label, quiet = true) { context.open(to()) } }
        }, top = true) {
            BackButton({ open = -1 }, Modifier.offset(x = (-12).dp))
            Title(s.title)
            Words(s.about, style = lead)
            s.how.forEachIndexed { i, t ->
                Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(colors.fill), Alignment.Center) { Text("${i + 1}", color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    Text(t, Modifier.weight(1f), colors.ink, style = lead)
                }
            }
        }
        return
    }
    Frame({ Button("Continue", enabled = access.usage && access.background, onClick = onNext) }, top = true) {
        Title("Turn these on", Modifier.padding(top = 24.dp))
        Words("FocusLens takes you to each one.", style = lead)
        Group {
            steps.forEachIndexed { i, x ->
                val on = x.on(access)
                row(x.title, sub = if (on) "On" else x.need, lead = { Tick(on) }) { if (!on) open = i }
            }
        }
        if (access.usage && !access.background) Words("Some phones have no setting for running in background. If yours doesn’t, you can skip it, but records may arrive late.")
        if (access.usage && !access.background) TextAction("Skip it", onClick = onNext)
    }
}

@Composable
private fun Tick(on: Boolean) = Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) colors.good else colors.fill), Alignment.Center) {
    if (on) Icon(Icons.check, null, Modifier.size(16.dp), colors.bg)
}

@Composable
private fun Importing(m: Model, access: Access) {
    var done by rememberSaveable { mutableStateOf(false) }
    var first by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { if (!done) { first = m.finishSetup()?.toEpochDay(); done = true } }
    if (!done) return Frame({}) {
        Title("Reading this phone’s history")
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.fill)
    }
    Frame({ Button("See screen time") { m.set { it.copy(ready = true) } } }) {
        Title("You’re all set")
        val from = first?.let { com.crazifiedstudios.focuslens.data.Fmt(false, m.repo.zone()).short(LocalDate.ofEpochDay(it)) }
        Words((if (from != null) "Android had records going back to $from." else "Android had no earlier records. Counting starts now.") + if (access.shorts) " Shorts are counted from now on." else "", style = lead)
    }
}
