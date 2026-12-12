package com.crazifiedstudios.focuslens.ui

import com.crazifiedstudios.focuslens.system.SHORTS
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.crazifiedstudios.focuslens.App
import com.crazifiedstudios.focuslens.data.*
import com.crazifiedstudios.focuslens.domain.Day
import com.crazifiedstudios.focuslens.system.Access
import com.crazifiedstudios.focuslens.system.Protect
import com.crazifiedstudios.focuslens.system.Release
import com.crazifiedstudios.focuslens.system.ShortsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

/** Everything screens need to turn records into words. Rebuilt when records or settings change. */
class Ready(val settings: Settings, val names: Names, val fmt: Fmt, val today: LocalDate, val first: LocalDate) {
    val now get() = settings.lastCollect
    val compare = Compare(names, fmt, today, settings.lastCollect)
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Current : UpdateState
    data object Downloading : UpdateState
    data class Failed(val why: String) : UpdateState
}

@OptIn(ExperimentalCoroutinesApi::class)
class Model(application: Application) : AndroidViewModel(application) {
    val app = application as App
    val repo = app.repo
    private val systemH24 = MutableStateFlow(android.text.format.DateFormat.is24HourFormat(app))

    val settings = app.prefs.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val access = MutableStateFlow<Access?>(null)
    val ready = combine(repo.changes, app.prefs.flow, systemH24) { _, s, h -> s to h }
        .mapLatest { (s, h) -> Ready(s, Names(repo.dao.apps()), Fmt(s.h24 ?: h, repo.zone()), repo.today(), repo.firstDate()) }
        .flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A short message shown at the bottom of the screen. */
    val message = MutableStateFlow<String?>(null)
    val update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val release: MutableStateFlow<Release?> get() = app.updates.found

    /** Set after the PIN is entered, until the person leaves Settings or the app. */
    var unlocked by mutableStateOf(false)

    /** What to do once the PIN has been entered. The PIN screen shows while this is set. */
    var pending by mutableStateOf<(() -> Unit)?>(null)
    var changingPin by mutableStateOf(false)

    fun guard(action: () -> Unit) = if (unlocked) action() else pending = action

    fun days(from: LocalDate, to: LocalDate): Flow<List<Day>> = ready.filterNotNull().mapLatest { repo.days(from, to) }.flowOn(Dispatchers.IO)
    fun <T> load(block: suspend (Ready) -> T): Flow<T> = ready.filterNotNull().mapLatest { block(it) }.flowOn(Dispatchers.IO)
    fun reports(r: Ready) = Reports(repo, r.compare, r.settings)

    /** Called whenever the app comes to the front, and every minute while it stays there. */
    fun refresh(tell: Boolean = false) = viewModelScope.launch {
        systemH24.value = android.text.format.DateFormat.is24HourFormat(app)
        access.value = app.phone.access()
        if (settings.value?.ready != true && app.prefs.get().ready.not()) return@launch
        val ok = app.collect()
        if (tell) message.value = if (ok) "Up to date" else "Usage Access is off, so there is nothing new to read."
    }

    fun checkAccess() { access.value = app.phone.access() }
    fun set(change: (Settings) -> Settings) = viewModelScope.launch { app.prefs.update(change) }
    fun category(pkg: String, c: Category) = viewModelScope.launch { repo.dao.setCategory(pkg, c.name) }

    fun protect(to: Protect): Boolean = app.phone.protect(to).also { checkAccess() }

    /** First import, at the end of setup. */
    suspend fun finishSetup(): LocalDate? {
        app.prefs.update { it.copy(setupAt = System.currentTimeMillis()) }
        app.collect()
        app.schedule()
        return if (repo.dao.imports().firstOrNull()?.earliest == null) null else repo.firstDate()
    }

    fun delete(what: String) = viewModelScope.launch {
        when (what) {
            "old" -> repo.today().minusDays(30).let { d ->
                app.collector.exclusively { repo.dao.deleteBefore(Day.bounds(d, repo.zone()).first, d.toEpochDay()) }
            }
            "shorts" -> {
                if (SHORTS) ShortsService.forget()
                repo.dao.clearShorts()
                repo.dao.clearCover()
            }
            else -> {
                if (SHORTS) ShortsService.forget()
                app.collector.exclusively { repo.deleteAll() }
            }
        }
        message.value = "Records deleted"
    }

    fun export(report: Report, pdf: Boolean, open: (Intent) -> Unit) = viewModelScope.launch {
        val r = ready.value ?: return@launch
        val x = Export(app)
        try {
            open(if (pdf) x.share(x.pdf(report, r.fmt), "application/pdf") else x.share(x.csv(report, r.names, r.fmt), "text/csv"))
        } catch (_: IOException) {
            message.value = "The report couldn’t be saved. Check the phone’s free space."
        }
    }

    fun importYouTube(uri: Uri) = viewModelScope.launch {
        message.value = try {
            val n = Export(app).importYouTube(uri, repo.dao)
            if (n == 0) "These videos were already added" else "$n videos added"
        } catch (_: IOException) {
            "This isn’t a YouTube history file. Choose watch-history.json."
        }
    }

    fun checkUpdate() = viewModelScope.launch {
        update.value = UpdateState.Checking
        update.value = try {
            if (app.updates.check() == null) UpdateState.Current else UpdateState.Idle
        } catch (_: IOException) {
            UpdateState.Failed("Couldn’t reach GitHub. Check the internet connection.")
        }
    }

    fun installUpdate() = viewModelScope.launch {
        val r = release.value ?: return@launch
        update.value = UpdateState.Downloading
        update.value = try {
            app.updates.install(app.updates.download(r))
            UpdateState.Idle
        } catch (_: IOException) {
            UpdateState.Failed("The update couldn’t be downloaded or checked. Nothing was installed.")
        }
    }
}
