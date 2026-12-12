package com.crazifiedstudios.focuslens.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings")

data class Settings(
    val ready: Boolean = false,
    val setupAt: Long = 0,
    /** When records were last read. Written only by [Prefs.collected]. */
    val lastCollect: Long = 0,
    /** Nothing before this time is read again, so deleted records stay deleted. */
    val floor: Long = 0,
    val keepDays: Int = 365,
    val weekFirst: DayOfWeek = DayOfWeek.MONDAY,
    /** Null follows the phone. */
    val h24: Boolean? = null,
    val studyOn: Boolean = false,
    val studyFrom: Int = 17 * 60,
    val studyTo: Int = 19 * 60,
    val bedFrom: Int = 22 * 60,
    val bedTo: Int = 6 * 60,
    val autoUpdate: Boolean = true,
)

class Prefs(private val context: Context) {
    private object K {
        val ready = booleanPreferencesKey("ready")
        val setupAt = longPreferencesKey("setup_at")
        val lastCollect = longPreferencesKey("last_collect")
        val floor = longPreferencesKey("floor")
        val keep = intPreferencesKey("keep_days")
        val week = intPreferencesKey("week_first")
        val h24 = booleanPreferencesKey("h24")
        val studyOn = booleanPreferencesKey("study_on")
        val studyFrom = intPreferencesKey("study_from")
        val studyTo = intPreferencesKey("study_to")
        val bedFrom = intPreferencesKey("bed_from")
        val bedTo = intPreferencesKey("bed_to")
        val autoUpdate = booleanPreferencesKey("auto_update")
    }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            p[K.ready] ?: d.ready, p[K.setupAt] ?: 0, p[K.lastCollect] ?: 0, p[K.floor] ?: 0, p[K.keep] ?: d.keepDays,
            DayOfWeek.of(p[K.week] ?: 1), p[K.h24], p[K.studyOn] ?: d.studyOn, p[K.studyFrom] ?: d.studyFrom,
            p[K.studyTo] ?: d.studyTo, p[K.bedFrom] ?: d.bedFrom, p[K.bedTo] ?: d.bedTo, p[K.autoUpdate] ?: d.autoUpdate,
        )
    }

    val flow: Flow<Settings> = context.store.data.map(::read)

    suspend fun get() = flow.first()

    suspend fun update(change: (Settings) -> Settings) {
        context.store.edit { p ->
            val s = change(read(p))
            p[K.ready] = s.ready
            p[K.setupAt] = s.setupAt
            p[K.floor] = s.floor
            p[K.keep] = s.keepDays
            p[K.week] = s.weekFirst.value
            if (s.h24 == null) p.remove(K.h24) else p[K.h24] = s.h24
            p[K.studyOn] = s.studyOn
            p[K.studyFrom] = s.studyFrom
            p[K.studyTo] = s.studyTo
            p[K.bedFrom] = s.bedFrom
            p[K.bedTo] = s.bedTo
            p[K.autoUpdate] = s.autoUpdate
        }
    }

    suspend fun collected(at: Long) {
        context.store.edit { it[K.lastCollect] = at }
    }

    suspend fun text(key: String): String? = context.store.data.first()[stringPreferencesKey(key)]

    suspend fun setText(vararg values: Pair<String, String?>) {
        context.store.edit { p ->
            for ((key, value) in values) stringPreferencesKey(key).let { if (value == null) p.remove(it) else p[it] = value }
        }
    }
}
