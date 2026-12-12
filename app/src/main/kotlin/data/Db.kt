package com.crazifiedstudios.focuslens.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

@Entity(tableName = "apps")
data class AppRow(
    @PrimaryKey val pkg: String,
    val label: String,
    val category: String,
    /** Set by a parent. Wins over [category]. */
    val override: String? = null,
    val firstSeen: Long,
    val lastSeen: Long,
    val installedAt: Long? = null,
)

/** Raw system events, kept only as long as needed to rebuild recent sessions. */
@Entity(tableName = "events", indices = [Index(value = ["time", "type", "pkg", "cls"], unique = true)])
data class EventRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val time: Long, val type: Int, val pkg: String, val cls: String)

@Entity(tableName = "sessions", indices = [Index(value = ["pkg", "start"], unique = true), Index("start"), Index("end")])
data class SessionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val start: Long,
    val end: Long,
    val state: String,
)

/** Screen, lock and restart events, kept as long as sessions. */
@Entity(tableName = "screen", primaryKeys = ["time", "type"])
data class ScreenRow(val time: Long, val type: Int)

/** One visit to the Shorts feed. */
@Entity(tableName = "shorts")
data class ShortsRow(@PrimaryKey val start: Long, val end: Long, val swipes: Int)

/** When Shorts counting was running. */
@Entity(tableName = "shorts_cover")
data class CoverRow(@PrimaryKey val start: Long, val end: Long)

/** Per-app totals for days older than Android's detailed events. [day] is an epoch day. */
@Entity(tableName = "daily_totals", primaryKeys = ["day", "pkg"])
data class TotalRow(val day: Long, val pkg: String, val ms: Long)

@Entity(tableName = "gaps")
data class GapRow(@PrimaryKey val start: Long, val end: Long, val reason: String)

/** Interruptions shown in Tracking health. [until] is null while it lasts. */
@Entity(tableName = "health", indices = [Index("since")])
data class HealthRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val component: String, val since: Long, val until: Long? = null)

@Entity(tableName = "imports")
data class ImportRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val at: Long,
    val earliest: Long?,
    val latest: Long?,
    val records: Int,
)

/** From a YouTube history file. Never mixed with phone usage. */
@Entity(tableName = "watched", indices = [Index(value = ["time", "url"], unique = true)])
data class WatchedRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val title: String,
    val channel: String?,
    val url: String,
)

@Dao
interface UsageDao {
    @Query("SELECT * FROM apps") suspend fun apps(): List<AppRow>
    @Upsert suspend fun upsertApps(rows: List<AppRow>)
    @Query("UPDATE apps SET override = :category WHERE pkg = :pkg") suspend fun setCategory(pkg: String, category: String?)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addEvents(rows: List<EventRow>)
    @Query("SELECT * FROM events ORDER BY time, id") suspend fun events(): List<EventRow>
    @Query("SELECT COUNT(*) FROM events") suspend fun eventCount(): Int
    @Query("SELECT MAX(time) FROM events WHERE type = 16 AND time <= :before") suspend fun lastScreenOff(before: Long): Long?
    @Query("DELETE FROM events WHERE time < :before") suspend fun dropEventsBefore(before: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addSessions(rows: List<SessionRow>)
    @Query("DELETE FROM sessions WHERE start >= :from") suspend fun dropSessionsFrom(from: Long)
    @Query("SELECT * FROM sessions WHERE start < :to AND `end` > :from ORDER BY start") suspend fun sessions(from: Long, to: Long): List<SessionRow>
    @Query("SELECT MIN(start) FROM sessions") suspend fun firstSession(): Long?
    @Query("SELECT COUNT(*) FROM sessions") suspend fun sessionCount(): Int

    /** One step, so readers never see half a rebuild. */
    @Transaction
    suspend fun replaceSessions(from: Long, rows: List<SessionRow>) {
        dropSessionsFrom(from)
        addSessions(rows)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addScreen(rows: List<ScreenRow>)
    @Query("SELECT * FROM screen WHERE time >= :from AND time < :to ORDER BY time") suspend fun screen(from: Long, to: Long): List<ScreenRow>

    @Upsert suspend fun saveShorts(row: ShortsRow)
    @Query("SELECT * FROM shorts WHERE start < :to AND `end` >= :from ORDER BY start") suspend fun shorts(from: Long, to: Long): List<ShortsRow>
    @Upsert suspend fun saveCover(row: CoverRow)
    @Query("SELECT * FROM shorts_cover WHERE start < :to AND `end` > :from ORDER BY start") suspend fun cover(from: Long, to: Long): List<CoverRow>
    @Query("DELETE FROM shorts") suspend fun clearShorts()
    @Query("DELETE FROM shorts_cover") suspend fun clearCover()
    @Query("SELECT MAX(`end`) FROM shorts_cover") suspend fun lastCover(): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addTotals(rows: List<TotalRow>)
    @Query("SELECT * FROM daily_totals WHERE day BETWEEN :from AND :to") suspend fun totals(from: Long, to: Long): List<TotalRow>
    @Query("SELECT MIN(day) FROM daily_totals") suspend fun firstTotal(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addGap(row: GapRow)
    @Query("SELECT * FROM gaps WHERE start < :to AND `end` > :from ORDER BY start DESC") suspend fun gaps(from: Long, to: Long): List<GapRow>

    @Insert suspend fun addHealth(row: HealthRow)
    @Query("SELECT * FROM health WHERE component = :component AND until IS NULL ORDER BY since DESC LIMIT 1") suspend fun openHealth(component: String): HealthRow?
    @Query("UPDATE health SET until = :at WHERE component = :component AND until IS NULL") suspend fun closeHealth(component: String, at: Long)
    @Query("SELECT * FROM health ORDER BY since DESC LIMIT 30") suspend fun health(): List<HealthRow>

    @Insert suspend fun addImport(row: ImportRow)
    @Query("SELECT * FROM imports ORDER BY at DESC") suspend fun imports(): List<ImportRow>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addWatched(rows: List<WatchedRow>): List<Long>
    @Query("SELECT * FROM watched ORDER BY time DESC LIMIT :limit") suspend fun watched(limit: Int): List<WatchedRow>
    @Query("DELETE FROM watched") suspend fun clearWatched()

    @Query("DELETE FROM sessions WHERE `end` < :before") suspend fun dropSessionsBefore(before: Long)
    @Query("DELETE FROM screen WHERE time < :before") suspend fun dropScreenBefore(before: Long)
    @Query("DELETE FROM shorts WHERE `end` < :before") suspend fun dropShortsBefore(before: Long)
    @Query("DELETE FROM shorts_cover WHERE `end` < :before") suspend fun dropCoverBefore(before: Long)
    @Query("DELETE FROM gaps WHERE `end` < :before") suspend fun dropGapsBefore(before: Long)
    @Query("DELETE FROM daily_totals WHERE day < :day") suspend fun dropTotalsBefore(day: Long)
    @Query("DELETE FROM watched WHERE time < :before") suspend fun dropWatchedBefore(before: Long)

    @Transaction
    suspend fun deleteBefore(time: Long, day: Long) {
        dropSessionsBefore(time)
        dropScreenBefore(time)
        dropShortsBefore(time)
        dropCoverBefore(time)
        dropGapsBefore(time)
        dropTotalsBefore(day)
        dropWatchedBefore(time)
        dropEventsBefore(time)
    }
}

@Database(
    entities = [
        AppRow::class, EventRow::class, SessionRow::class, ScreenRow::class, ShortsRow::class, CoverRow::class,
        TotalRow::class, GapRow::class, HealthRow::class, ImportRow::class, WatchedRow::class,
    ],
    version = 1,
)
abstract class Db : RoomDatabase() {
    abstract fun dao(): UsageDao

    companion object {
        // Never add a destructive fallback here: an update must not erase a family's records.
        fun open(context: Context) = Room.databaseBuilder(context, Db::class.java, "focuslens.db").build()
    }
}
