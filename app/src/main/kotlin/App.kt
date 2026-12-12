package com.crazifiedstudios.focuslens

import com.crazifiedstudios.focuslens.system.SHORTS
import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.crazifiedstudios.focuslens.data.AndroidUsageSource
import com.crazifiedstudios.focuslens.data.Apps
import com.crazifiedstudios.focuslens.data.Collector
import com.crazifiedstudios.focuslens.data.Db
import com.crazifiedstudios.focuslens.data.HealthRow
import com.crazifiedstudios.focuslens.data.Prefs
import com.crazifiedstudios.focuslens.data.Repo
import com.crazifiedstudios.focuslens.system.Phone
import com.crazifiedstudios.focuslens.system.Pin
import com.crazifiedstudios.focuslens.system.ShortsService
import com.crazifiedstudios.focuslens.system.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Owns everything that lives as long as the process. There is little enough of it to wire by hand. */
class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val prefs by lazy { Prefs(this) }
    val apps by lazy { Apps(this) }
    val repo by lazy { Repo(Db.open(this), prefs) }
    private val source by lazy { AndroidUsageSource(this) }
    val collector by lazy { Collector(repo.dao, prefs, source, apps) }
    val phone by lazy { Phone(this, source) }
    val pin by lazy { Pin(this, prefs) }
    val updates by lazy { Updates(this) }

    /** Reads new records. False when Usage Access is off. */
    suspend fun collect(): Boolean {
        if (SHORTS) ShortsService.touch()
        val ok = collector.collect()
        if (SHORTS) noteShorts()
        return ok
    }

    /** Remembers when Shorts counting was switched off, so the missing counts are explained. */
    private suspend fun noteShorts() {
        val now = System.currentTimeMillis()
        if (phone.access().shorts) {
            repo.dao.closeHealth(Collector.SHORTS, now)
            prefs.setText(SHORTS_SEEN to "1")
        } else if (prefs.text(SHORTS_SEEN) != null && repo.dao.openHealth(Collector.SHORTS) == null) {
            repo.dao.addHealth(HealthRow(component = Collector.SHORTS, since = repo.dao.lastCover() ?: now))
        }
    }

    /** Safe to call on every start. Existing schedules are kept, and Android restores them after a restart. */
    fun schedule() {
        val work = WorkManager.getInstance(this)
        // Android keeps events for days, so a late or skipped run loses nothing.
        work.enqueueUniquePeriodicWork("collect", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<CollectWorker>(1, TimeUnit.HOURS).build())
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
        work.enqueueUniquePeriodicWork("update", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setConstraints(online).build())
    }

    private companion object {
        const val SHORTS_SEEN = "shorts_seen"
    }
}

class CollectWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as App).collect()
        return Result.success()
    }
}

/** Asks GitHub for the latest version. Nothing is downloaded until a parent chooses to. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as App
        if (!app.prefs.get().autoUpdate) return Result.success()
        return try {
            app.updates.check()
            Result.success()
        } catch (_: IOException) {
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
