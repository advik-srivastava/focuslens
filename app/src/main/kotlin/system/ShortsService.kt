package com.crazifiedstudios.focuslens.system

import com.crazifiedstudios.focuslens.BuildConfig
import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import com.crazifiedstudios.focuslens.App
import com.crazifiedstudios.focuslens.data.CoverRow
import com.crazifiedstudios.focuslens.data.ShortsRow
import com.crazifiedstudios.focuslens.domain.ShortsCounter
import com.crazifiedstudios.focuslens.domain.YOUTUBE
import kotlinx.coroutines.launch

/** True in the edition that can count Shorts. The standard edition has no accessibility service at all. */
const val SHORTS = BuildConfig.SHORTS

/**
 * Estimates Shorts swipes. Android only sends this service events from YouTube (see res/xml/shorts_service.xml).
 * It asks two things: is the Shorts player on screen, and which page is it on. It never reads text.
 */
class ShortsService : AccessibilityService() {
    private val counter = ShortsCounter()
    private val handler = Handler(Looper.getMainLooper())
    private val app get() = application as App
    private var since = 0L
    private var lastLook = 0L
    private var lastSave = 0L
    private var youtubeVersion = 0L
    private var verified = false

    private val tick = object : Runnable {
        override fun run() {
            look(System.currentTimeMillis())
            if (counter.inFeed) handler.postDelayed(this, TICK)
        }
    }

    override fun onServiceConnected() {
        running = this
        restart()
    }

    private fun restart() {
        counter.leave()
        handler.removeCallbacks(tick)
        since = System.currentTimeMillis()
        lastSave = 0
        checkVersion()
    }

    /**
     * Detection depends on how YouTube is built, so each YouTube version must prove itself: until
     * Shorts have been recognised once in this version, FocusLens does not claim that counting works.
     */
    private fun checkVersion() {
        val v = try { packageManager.getPackageInfo(YOUTUBE, 0).longVersion } catch (_: PackageManager.NameNotFoundException) { 0L }
        if (v == youtubeVersion) return
        if (youtubeVersion != 0L) since = System.currentTimeMillis()
        youtubeVersion = v
        verified = false
        app.scope.launch {
            if (app.prefs.text(VERIFIED) == "$v") handler.post { if (youtubeVersion == v) verified = true }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName != YOUTUBE) return
        val now = System.currentTimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && counter.inFeed && event.source?.viewIdResourceName == PAGER) {
            counter.scrolled(now, event.fromIndex, event.toIndex)
        }
        if (now - lastLook >= LOOK_EVERY || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) look(now)
    }

    private fun look(now: Long) {
        lastLook = now
        val was = counter.inFeed
        val done = counter.check(now, feedVisible())
        if (done != null) save(done)
        if (!was && counter.inFeed) {
            checkVersion()
            if (!verified) {
                verified = true
                val v = youtubeVersion
                app.scope.launch { app.prefs.setText(VERIFIED to "$v") }
            }
            handler.removeCallbacks(tick)
            handler.postDelayed(tick, TICK)
        }
        if (done != null || now - lastSave >= SAVE_EVERY) {
            counter.current?.let(::save)
            saveCover(now)
        }
    }

    private fun feedVisible(): Boolean {
        if (!getSystemService(PowerManager::class.java).isInteractive) return false
        val root = rootInActiveWindow ?: return false
        if (root.packageName != YOUTUBE) return false
        return root.findAccessibilityNodeInfosByViewId(PAGER).any { it.isVisibleToUser }
    }

    private fun save(s: ShortsCounter.Span) {
        if (s.end > s.start) app.scope.launch { app.repo.dao.saveShorts(ShortsRow(s.start, s.end, s.swipes)) }
    }

    private fun saveCover(now: Long) {
        lastSave = now
        val from = since
        if (verified && now > from) app.scope.launch { app.repo.dao.saveCover(CoverRow(from, now)) }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        counter.leave()?.let(::save)
        saveCover(System.currentTimeMillis())
        if (running === this) running = null
        super.onDestroy()
    }

    companion object {
        /** YouTube's Shorts pager. Not an official name, so a YouTube update can change it. */
        const val PAGER = "$YOUTUBE:id/reel_recycler"
        const val VERIFIED = "shorts_verified_version"
        private const val TICK = 1_000L
        private const val LOOK_EVERY = 400L
        private const val SAVE_EVERY = 10_000L

        // Cleared in onDestroy, and only ever used on the main thread.
        @Suppress("StaticFieldLeak")
        private var running: ShortsService? = null

        /** True once Shorts were recognised in the installed YouTube version. */
        val proven get() = running?.verified == true

        /** Records that counting is still running, even if YouTube was not opened. */
        fun touch() = onMain {
            it.checkVersion()
            it.saveCover(System.currentTimeMillis())
        }

        /** Call after deleting Shorts records, so the old period is not written again. */
        fun forget() = onMain { it.restart() }

        private fun onMain(block: (ShortsService) -> Unit) {
            Handler(Looper.getMainLooper()).post { running?.let(block) }
        }
    }
}

@Suppress("DEPRECATION")
val PackageInfo.longVersion: Long get() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
