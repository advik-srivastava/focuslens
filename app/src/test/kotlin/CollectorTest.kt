package com.crazifiedstudios.focuslens

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.crazifiedstudios.focuslens.data.Apps
import com.crazifiedstudios.focuslens.data.Collector
import com.crazifiedstudios.focuslens.data.Db
import com.crazifiedstudios.focuslens.data.Prefs
import com.crazifiedstudios.focuslens.data.Repo
import com.crazifiedstudios.focuslens.data.UsageSource
import com.crazifiedstudios.focuslens.domain.Ev
import com.crazifiedstudios.focuslens.domain.Kind
import com.crazifiedstudios.focuslens.domain.RawEvent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class CollectorTest {
    private val m = 60_000L
    private val h = 60 * m
    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 10)
    private val midnight = today.atStartOfDay(utc).toInstant().toEpochMilli()
    private var now = midnight + 12 * h

    private class Fake : UsageSource {
        var ok = true
        val list = mutableListOf<RawEvent>()
        var buckets = listOf<UsageSource.Bucket>()
        override fun allowed() = ok
        override fun events(from: Long, to: Long) = list.filter { it.time in from until to }
        override fun dailyTotals(from: Long, to: Long) = buckets
        fun use(pkg: String, from: Long, to: Long) {
            list += RawEvent(from, Ev.RESUMED, pkg, "A")
            list += RawEvent(to, Ev.PAUSED, pkg, "A")
        }
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val source = Fake()
    private lateinit var db: Db
    private lateinit var prefs: Prefs
    private lateinit var repo: Repo
    private lateinit var collector: Collector

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, Db::class.java).allowMainThreadQueries().build()
        prefs = Prefs(context)
        prefs.update { com.crazifiedstudios.focuslens.data.Settings(ready = true, setupAt = now) }
        prefs.collected(0)
        repo = Repo(db, prefs, { utc }, { now })
        collector = Collector(db.dao(), prefs, source, Apps(context), { utc }, { now })
    }

    @After fun tearDown() = db.close()

    @Test fun readingTwiceChangesNothing() = runBlocking {
        source.use("yt", midnight + h, midnight + 2 * h)
        source.use("fc", midnight + 3 * h, midnight + 4 * h)
        collector.collect()
        val first = db.dao().sessions(0, now).map { it.copy(id = 0) }
        val events = db.dao().eventCount()
        repeat(3) { now += 15 * m; collector.collect() }
        assertEquals(first, db.dao().sessions(0, now).map { it.copy(id = 0) })
        assertEquals(events, db.dao().eventCount())
        assertEquals(2 * h, repo.days(today, today).single().ms())
    }

    @Test fun anOpenSessionGrowsWithoutDuplicating() = runBlocking {
        source.list += RawEvent(now - 10 * m, Ev.RESUMED, "yt", "A")
        collector.collect()
        assertEquals(10 * m, repo.days(today, today).single().ms())
        now += 20 * m
        source.list += RawEvent(now - 5 * m, Ev.PAUSED, "yt", "A")
        collector.collect()
        val s = db.dao().sessions(0, now).single()
        assertEquals(25 * m, s.end - s.start)
    }

    @Test fun olderDaysAreTotalsOnlyAndBeforeThatUnknown() = runBlocking {
        source.use("yt", midnight + h, midnight + 2 * h)
        val d = 24 * h
        source.buckets = listOf(UsageSource.Bucket("yt", midnight - 3 * d, midnight - 2 * d, 40 * m))
        collector.collect()
        val days = repo.days(today.minusDays(4), today)
        assertEquals(listOf(Kind.NONE, Kind.TOTALS, Kind.NONE, Kind.NONE, Kind.MEASURED), days.map { it.kind })
        assertEquals(40 * m, days[1].ms())
        assertTrue(days[1].segs.isEmpty())
        assertEquals(today.minusDays(3), repo.firstDate())
    }

    @Test fun losingAccessIsRecordedAndCloses() = runBlocking {
        source.use("yt", midnight + h, midnight + 2 * h)
        collector.collect()
        val at = now
        source.ok = false
        now += h
        assertFalse(collector.collect())
        assertFalse(collector.collect())
        assertEquals(at, db.dao().openHealth(Collector.ACCESS)!!.since)
        source.ok = true
        now += h
        assertTrue(collector.collect())
        assertNull(db.dao().openHealth(Collector.ACCESS))
        assertEquals(1, db.dao().health().size)
    }

    @Test fun expiredRecordsBecomeAGapNotZero() = runBlocking {
        source.use("yt", midnight + h, midnight + 2 * h)
        collector.collect()
        source.list.clear()
        now += 20 * 24 * h
        source.use("yt", now - 5 * 24 * h, now - 5 * 24 * h + h)
        collector.collect()
        assertNotNull(db.dao().gaps(0, now).single())
        assertEquals(Kind.NONE, repo.days(today.plusDays(5), today.plusDays(5)).single().kind)
        assertEquals(1 * h, repo.days(today, today).single().ms())
    }

    @Test fun rawEventsAreTrimmedButSessionsStay() = runBlocking {
        for (d in 0..30) {
            val start = midnight + d * 24 * h
            source.use("yt", start + h, start + 2 * h)
            source.list += RawEvent(start + 3 * h, Ev.SCREEN_OFF)
            now = start + 12 * h
            collector.collect()
        }
        assertEquals(31, db.dao().sessionCount())
        assertTrue(db.dao().eventCount() < 40)
        assertEquals(31 * h, repo.days(today, today.plusDays(30)).sumOf { it.ms() })
    }

    @Test fun deletedRecordsStayDeleted() = runBlocking {
        source.use("yt", now - h, now - 30 * m)
        collector.collect()
        repo.deleteAll()
        now += 15 * m
        collector.collect()
        assertEquals(0, db.dao().sessionCount())
        source.use("fc", now - 5 * m, now)
        now += m
        collector.collect()
        assertEquals("fc", db.dao().sessions(0, now).single().pkg)
    }

    @Test fun movingTheClockBackDoesNotCrash() = runBlocking {
        source.use("yt", midnight + h, midnight + 2 * h)
        collector.collect()
        now -= 3 * h
        assertTrue(collector.collect())
    }
}
