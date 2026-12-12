package com.crazifiedstudios.focuslens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.crazifiedstudios.focuslens.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val model: Model by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    model.refresh()
                    delay(60_000)
                }
            }
        }
        lifecycleScope.launch { if (model.app.prefs.get().ready) model.app.schedule() }
        setContent { FocusTheme { Root(model) } }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            model.unlocked = false
            model.pending = null
            model.changingPin = false
        }
    }
}

private val TABS = listOf(
    Triple("overview", "Overview", Icons.overview), Triple("activity", "Activity", Icons.activity),
    Triple("reports", "Reports", Icons.reports), Triple("settings", "Settings", Icons.settings),
)

@Composable
fun Root(m: Model) {
    val settings = m.settings.collectAsStateWithLifecycle().value
    val ready = m.ready.collectAsStateWithLifecycle().value
    Box(Modifier.fillMaxSize().background(colors.bg)) {
        if (settings == null) return@Box
        if (!settings.ready) return@Box Setup(m)
        if (ready == null) return@Box
        Main(m, ready)
        PinGate(m)
        Toast(m)
    }
}

@Composable
private fun Main(m: Model, latest: Ready) {
    // Read through state inside each page. Capturing the value here would rebuild the whole graph on every refresh.
    val state = rememberUpdatedState(latest)
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val go = remember(nav) { Go({ nav.navigate(it) { launchSingleTop = true } }, { nav.popBackStack() }) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("overview") }
    LaunchedEffect(entry) { entry?.destination?.route?.let { x -> if (TABS.any { it.first == x }) tab = x } }
    Column(Modifier.fillMaxSize()) {
        NavHost(nav, "overview", Modifier.weight(1f)) {
            composable("overview") { Overview(m, state.value, go) }
            composable("activity") { Activity(m, state.value) }
            composable("reports") { ReportsScreen(m, state.value, go) }
            composable("settings") { SettingsHome(m, state.value, go) }
            composable("usage/{what}/{day}/{week}") {
                val a = it.arguments!!
                UsageScreen(m, state.value, go, a.getString("what")!!, LocalDate.ofEpochDay(a.getString("day")!!.toLong()), a.getString("week") == "true")
            }
            composable("page/{page}") { SettingsPage(it.arguments!!.getString("page")!!, m, state.value, go) }
        }
        val line = colors.line
        Row(
            Modifier.fillMaxWidth().background(colors.surface).drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                .navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp).selectableGroup(),
        ) {
            TABS.forEach { (route, label, icon) ->
                val on = tab == route
                val tint = if (on) colors.accent else colors.secondary
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).selectable(on, role = Role.Tab) {
                        if (route != "settings") m.unlocked = false
                        // Tapping the tab you're on goes back to its first page.
                        nav.navigate(route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = !on }
                            launchSingleTop = true
                            restoreState = !on
                        }
                        tab = route
                    }.heightIn(min = 52.dp).padding(vertical = 4.dp),
                    Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, Modifier.size(25.dp), tint)
                    Text(label, color = tint, style = Type.tiny.copy(fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.Toast(m: Model) {
    val text = m.message.collectAsStateWithLifecycle().value ?: return
    LaunchedEffect(text) {
        delay(3500)
        m.message.value = null
    }
    Box(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 84.dp).widthIn(max = 600.dp).fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)).background(colors.ink).padding(horizontal = 16.dp, vertical = 13.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) { Text(text, color = colors.bg, style = Type.small) }
}
