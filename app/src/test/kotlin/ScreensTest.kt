package com.crazifiedstudios.focuslens

import com.crazifiedstudios.focuslens.system.SHORTS
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crazifiedstudios.focuslens.data.*
import com.crazifiedstudios.focuslens.domain.*
import com.crazifiedstudios.focuslens.ui.Model
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Opens every real screen with generated records, checks it, and saves a picture to build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi", application = App::class)
class ScreensTest {
    private val rule = createAndroidComposeRule<MainActivity>()

    // Records must exist before the activity starts.
    private val seed = TestRule { base, d -> object : org.junit.runners.model.Statement() {
        override fun evaluate() {
            val app = RuntimeEnvironment.getApplication() as App
            androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(app)
            // Settings outlive a test because DataStore is shared by the process.
            runBlocking { if (d.methodName.startsWith("setup")) app.prefs.update { Settings() } else seed(app) }
            base.evaluate()
        }
    } }

    @get:Rule val chain: RuleChain = RuleChain.outerRule(seed).around(rule)

    private suspend fun seed(app: App) {
        val z = ZoneId.systemDefault()
        val today = LocalDate.now(z)
        val now = System.currentTimeMillis()
        val r = Random(7)
        val m = 60_000L
        val names = listOf(YOUTUBE to "YouTube", "com.ea.gp.fifamobile" to "FC Mobile", "com.roblox.client" to "Roblox", "com.android.chrome" to "Chrome", "com.whatsapp" to "WhatsApp")
        val dao = app.repo.dao
        for (back in 12 downTo 0) {
            val start = Day.bounds(today.minusDays(back.toLong()), z).first
            var t = start + if (back == 3) 0L else 30 * m
            val end = if (back == 0) now - 2 * m else start + 1380 * m
            while (true) {
                val (pkg, _) = names[r.nextInt(5)]
                val stop = t + (3 + r.nextInt(40)) * m
                if (stop > end) break
                dao.addSessions(listOf(SessionRow(pkg = pkg, start = t, end = stop, state = "COMPLETE")))
                if (pkg == YOUTUBE && back < 5) dao.saveShorts(ShortsRow(t + m, t + (stop - t) / 2 + m, r.nextInt(5, 30)))
                dao.addScreen(listOf(ScreenRow(stop, Ev.SCREEN_OFF), ScreenRow(stop + 60 * m, Ev.UNLOCKED)))
                t = stop + (60 + r.nextInt(60)) * m
            }
        }
        dao.saveCover(CoverRow(now - 5 * Collector.DAY, now))
        (13L..18L).forEach { dao.addTotals(listOf(TotalRow(today.minusDays(it).toEpochDay(), YOUTUBE, 70 * m), TotalRow(today.minusDays(it).toEpochDay(), "com.roblox.client", 30 * m))) }
        dao.upsertApps(names.map { (p, l) -> AppRow(p, l, when (l) { "YouTube" -> "VIDEO"; "Chrome" -> "BROWSER"; "WhatsApp" -> "SOCIAL"; else -> "GAME" }, null, now - 18 * Collector.DAY, now) })
        val y = Day.bounds(today.minusDays(1), z).first
        dao.addGap(GapRow(y + 600 * m, y + 640 * m, "expired"))
        dao.addImport(ImportRow(source = "android", at = now - 4 * Collector.DAY, earliest = now - 18 * Collector.DAY, latest = now, records = 90))
        app.prefs.update { it.copy(ready = true, setupAt = now - 5 * Collector.DAY, studyOn = true) }
        app.prefs.collected(now)
    }

    private fun settle() {
        repeat(6) {
            rule.waitForIdle()
            Thread.sleep(80)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        settle()
        val dir = File(System.getProperty("focuslens.screens") ?: "build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(text: String) {
        await(hasText(text) and hasClickAction())
        val n = rule.onAllNodes(hasText(text) and hasClickAction()).onLast()
        if (runCatching { n.performScrollTo() }.isFailure) n.assertExists()
        n.performClick()
        settle()
    }

    private fun tab(t: String) { await(hasText(t) and isSelectable()); rule.onNode(hasText(t) and isSelectable()).performClick(); settle() }
    private fun back() { rule.onNodeWithContentDescription("Back").performClick(); settle() }
    /** Waits for records to load in the background. */
    private fun await(what: SemanticsMatcher) {
        val end = System.currentTimeMillis() + 10_000
        while (rule.onAllNodes(what).fetchSemanticsNodes().isEmpty() && System.currentTimeMillis() < end) settle()
        if (rule.onAllNodes(what).fetchSemanticsNodes().isEmpty()) {
            val m = ViewModelProvider(rule.activity)[Model::class.java]
            throw AssertionError("Missing: ${what.description}. Ready: ${m.ready.value?.first}..${m.ready.value?.today}\n" + rule.onAllNodes(isRoot()).onLast().printToString(40))
        }
    }

    private fun earlier() { rule.onNodeWithContentDescription("Earlier").performScrollTo().performClick(); settle() }
    private fun see(text: String) = await(hasText(text, substring = true))
    private fun scrollTo(text: String) { see(text); rule.onAllNodesWithText(text, substring = true).onFirst().performScrollTo(); settle() }

    /** Every control is at least 48dp high or wide enough to hit. */
    private fun checkTargets(where: String) {
        val px = 47.5f * rule.activity.resources.displayMetrics.density
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
            val s = n.size
            assertTrue("$where: ${n.config} is ${s.width}x${s.height}", s.height >= px)
        }
    }

    @Test fun mainScreens() {
        see("Total screen time")
        shot("01-overview"); checkTargets("overview")
        scrollTo("Last updated"); shot("02-overview-apps")
        tap("Most used"); shot("03-sort"); tap("Most opened")
        tab("Week"); shot("04-week")
        tab("Overview"); tap("YouTube"); see(if (SHORTS) "How Shorts" else "Sessions"); shot("05-youtube"); checkTargets("youtube")
        scrollTo(if (SHORTS) "How Shorts" else "Last used"); shot("06-youtube-sessions"); back()
        tap("Gaming"); see("Games played"); shot("07-gaming")
        scrollTo("Sessions"); back()
        tab("Activity"); shot("08-activity"); checkTargets("activity")
        earlier()
        see("No record"); tab("Games"); see("session")
        tab("All"); rule.onAllNodes(hasText("YouTube") and hasClickAction() and !isSelectable()).onFirst().performScrollTo().performClick()
        see("Recorded times"); shot("09-session")
    }

    @Test fun reports() {
        tab("Reports"); see("Compared with"); shot("10-report-day"); checkTargets("reports")
        scrollTo("Bedtime"); shot("11-report-day-2"); see("Data coverage")
        earlier(); see("missing")
        tab("Week"); see("High and low"); shot("12-report-week")
        tab("Month"); see("Week by week"); shot("13-report-month"); checkTargets("month")
        tab("Custom"); see("recorded day"); shot("14-report-custom")
        rule.onNodeWithContentDescription("Export report").performClick(); see("PDF report"); shot("15-export")
    }

    @Test fun settingsAndPin() {
        val model = ViewModelProvider(rule.activity)[Model::class.java]
        // Android's view model factory is shared by the process, so the model may hold an earlier test's App.
        val app = model.app
        tab("Settings"); see("Crazified Studios"); shot("16-settings"); checkTargets("settings")
        scrollTo("crazifiedstudios.com"); shot("17-settings-about")
        tap("Study hours"); see("Parent PIN"); shot("18-pin")
        rule.onNodeWithText("Cancel").performClick(); settle()
        // The Keystore behind the real PIN isn't available here, so unlock directly. PinTest covers the rest.
        rule.runOnUiThread { model.unlocked = true }
        listOf(
            "Study hours" to "Nothing is blocked", "Bedtime hours" to "Nothing is blocked", "App categories" to "counts towards Gaming", "Week starts on" to "Sunday",
            "Uninstall protection" to "Warn first", "Usage Access" to "Usage Access page", "Run in background" to "save battery", "Import history" to "Takeout",
            "Keep records for" to "deleted from this phone", "Storage used" to "stored on this phone", "Delete records" to "cannot be recovered", "Time format" to "24-hour",
            "Tracking health" to "Known gaps", "Shorts counting" to "official Shorts counter", "Software update" to "Check for updates", "Privacy" to "never sends usage records",
            "What FocusLens can’t measure" to "floating window", "Open-source licenses" to "Apache",
        ).filter { SHORTS || it.first != "Shorts counting" }.forEachIndexed { i, (page, text) ->
            tap(page); see(text); checkTargets(page); shot("2${('a' + i)}-${page.filter(Char::isLetter)}"); back()
        }
        tap("App categories"); tap("Roblox"); tap("Education"); see("Education")
        back()
        tap("Delete records"); tap("All records"); see("can’t be undone"); shot("3-delete")
        tap("Delete records"); settle()
        see("Records deleted")
        runBlocking { app.repo.dao.sessions(0, Long.MAX_VALUE) }.let { assertTrue("Left: ${it.size} ${it.take(3)} now ${System.currentTimeMillis()}", it.isEmpty()) }
        assertTrue("Chosen categories stay", runBlocking { app.repo.dao.apps() }.single().override == "EDUCATION")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi", fontScale = 1.6f) fun darkSmallLargeText() {
        see("All Apps"); shot("40-dark-overview"); checkTargets("overview")
        tap("YouTube"); shot("41-dark-youtube"); back()
        tab("Activity"); shot("42-dark-activity")
        tab("Reports"); shot("43-dark-report"); tab("Month"); shot("44-dark-month")
        tab("Settings"); shot("45-dark-settings"); tap("Change PIN"); shot("46-dark-pin")
    }

    @Test fun setupStartsAtTheBeginning() {
        see("Every minute, accounted for."); shot("50-setup")
        tap("Get started"); see("Set this up together"); shot("51-together")
        tap("Continue"); see("Create a parent PIN"); shot("52-newpin")
        "1234".forEach { c -> rule.onNodeWithText("$c").performClick() }; settle(); see("Enter it again")
        "1243".forEach { c -> rule.onNodeWithText("$c").performClick() }; settle(); see("didn’t match")
    }
}
