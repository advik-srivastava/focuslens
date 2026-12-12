package com.crazifiedstudios.focuslens

import com.crazifiedstudios.focuslens.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

private const val M = 60_000L

class SessionEngineTest {
    private fun on(t: Long, p: String, c: String = "A") = RawEvent(t, Ev.RESUMED, p, c)
    private fun off(t: Long, p: String, c: String = "A") = RawEvent(t, Ev.PAUSED, p, c)
    private fun dev(t: Long, type: Int) = RawEvent(t, type)
    private fun build(vararg e: RawEvent, now: Long = 1_000 * M) = SessionEngine.build(e.toList(), now)

    @Test fun simpleSession() = assertEquals(listOf(Session("yt", M, 11 * M, EndState.COMPLETE)), build(on(M, "yt"), off(11 * M, "yt")))

    @Test fun movingBetweenScreensIsOneSession() = assertEquals(
        listOf(Session("yt", 0, 5 * M, EndState.COMPLETE)),
        build(on(0, "yt", "Home"), off(M, "yt", "Home"), on(M + 200, "yt", "Watch"), off(5 * M, "yt", "Watch")),
    )

    @Test fun nextScreenResumingBeforeTheLastPausesIsOneSession() = assertEquals(
        listOf(Session("yt", 0, 5 * M, EndState.COMPLETE)),
        build(on(0, "yt", "Home"), on(M, "yt", "Watch"), off(M + 50, "yt", "Home"), off(5 * M, "yt", "Watch")),
    )

    @Test fun comingBackLaterIsASecondSession() =
        assertEquals(2, build(on(0, "yt"), off(M, "yt"), on(M + 10_000, "yt"), off(3 * M, "yt")).size)

    @Test fun screenOffEndsTheSessionAndALatePauseIsIgnored() = assertEquals(
        listOf(Session("yt", 0, 4 * M, EndState.COMPLETE)),
        build(on(0, "yt"), dev(4 * M, Ev.SCREEN_OFF), off(4 * M + 300, "yt")),
    )

    @Test fun restartWithoutShutdownInventsNoEnd() = assertEquals(
        listOf(Session("yt", 0, 2 * M, EndState.INCOMPLETE)),
        build(on(0, "yt"), dev(2 * M, Ev.SCREEN_ON), dev(60 * M, Ev.STARTUP), now = 70 * M),
    )

    @Test fun shutdownEndsTheSession() = assertEquals(EndState.COMPLETE, build(on(0, "yt"), dev(3 * M, Ev.SHUTDOWN)).single().state)

    @Test fun missingPauseEndsWhenTheNextAppStarts() = assertEquals(
        listOf(Session("yt", 0, 5 * M, EndState.RECONSTRUCTED), Session("fc", 5 * M, 9 * M, EndState.COMPLETE)),
        build(on(0, "yt"), on(5 * M, "fc"), off(9 * M, "fc"), dev(10 * M, Ev.STARTUP)),
    )

    @Test fun splitScreenKeepsBothButTheTotalCountsOnce() {
        val s = build(on(0, "yt"), on(2 * M, "chrome"), off(8 * M, "yt"), off(10 * M, "chrome"))
        assertEquals(listOf(8 * M, 8 * M), s.map { it.duration })
        assertEquals(10 * M, unionMs(s.map { it.start..it.end }))
    }

    @Test fun openAppIsOngoing() = assertEquals(Session("yt", 0, 7 * M, EndState.ONGOING), build(on(0, "yt"), now = 7 * M).single())
    @Test fun pauseWithoutStartIsIgnored() = assertTrue(build(off(M, "yt")).isEmpty())
    @Test fun repeatedResumeAddsNothing() = assertEquals(1, build(on(0, "yt"), on(10, "yt"), on(20, "yt"), off(M, "yt")).size)
    @Test fun futureEventsAreIgnored() = assertTrue(build(on(50 * M, "yt"), now = 10 * M).isEmpty())
}

class UsageTest {
    private val utc = ZoneId.of("UTC")
    private val date = LocalDate.of(2026, 12, 10)
    private val a = Day.bounds(date, utc).first
    private val b = Day.bounds(date, utc).second
    private fun s(p: String, from: Long, to: Long) = Session(p, from, to, EndState.COMPLETE)
    private fun day(vararg s: Session) = Day(date, a, b, Kind.MEASURED, split(s.toList(), a, b))

    @Test fun midnightSplitMatchesTheBrief() {
        // 11:50 PM to 12:15 AM: ten minutes on the first day, fifteen on the second, one session.
        val z = ZoneId.of("Asia/Kolkata")
        val mid = Day.bounds(date, z).second
        val days = listOf(date, date.plusDays(1)).map { d ->
            val (x, y) = Day.bounds(d, z)
            Day(d, x, y, Kind.MEASURED, split(listOf(s("yt", mid - 10 * M, mid + 15 * M)), x, y))
        }
        assertEquals(listOf(10 * M, 15 * M), days.map { it.ms() })
        assertTrue(days[0].segs.single().endsAfter && days[1].segs.single().startsBefore)
        assertEquals(1, Period(days).sessions())
        assertEquals(25 * M, Period(days).longest()!!.duration)
    }

    @Test fun daylightSavingDayIsNot24Hours() {
        val (x, y) = Day.bounds(LocalDate.of(2026, 3, 29), ZoneId.of("Europe/London"))
        assertEquals(23 * 60 * M, y - x)
    }

    @Test fun bedtimeCoversBothEndsOfTheDay() {
        val d = day(s("yt", a, a + 15 * M), s("yt", a + 600 * M, a + 660 * M), s("yt", b - 10 * M, b))
        assertEquals(25 * M, d.msWithin(window(d, 22 * 60, 6 * 60, utc)))
        assertEquals(0, d.msWithin(window(d, 17 * 60, 19 * 60, utc)))
    }

    @Test fun noCoverageIsNotZeroShorts() {
        val d = day(s(YOUTUBE, a + M, a + 31 * M))
        assertNull(d.shortsIn())
        assertEquals(Shorts(0, 0, 0), d.copy(shortsCover = listOf(a..b)).shortsIn())
        assertEquals(Shorts(9, 10 * M, 15 * M), d.copy(shortsCover = listOf(a..(a + 16 * M)), shorts = listOf(ShortsSpan(a + 5 * M, a + 15 * M, 9))).shortsIn())
    }

    @Test fun noRecordsIsNotZeroUse() {
        val none = Day(date, a, b, Kind.NONE)
        assertEquals(60 * M, Period(listOf(none, day(s("yt", a, a + 60 * M)))).average())
    }

    @Test fun totalsHaveNoSessions() {
        val p = Period(listOf(Day(date, a, b, Kind.TOTALS, totals = mapOf("yt" to 5 * M))))
        assertEquals(5 * M, p.ms())
        assertNull(p.sessions())
        assertNull(p.longest())
    }

    @Test fun switchesStopAtScreenOff() {
        val d = day(s("yt", a, a + M), s("fc", a + M, a + 2 * M), s("yt", a + 2 * M + 500, a + 3 * M))
        assertEquals(2, switches(d).count)
        assertEquals(1, switches(d.copy(screen = listOf(ScreenEvent(a + 2 * M + 100, Ev.SCREEN_OFF)))).count)
    }

    @Test fun weeksStartOnTheChosenDay() {
        assertEquals(LocalDate.of(2026, 12, 7), weekStart(date, java.time.DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 6), weekStart(date, java.time.DayOfWeek.SUNDAY))
    }

    @Test fun changeNeedsSomethingToCompareWith() {
        assertEquals(Change.Unknown, change(5, null))
        assertEquals(Change.Unknown, change(5, 0))
        assertEquals(Change.By(50, true), change(150, 100))
    }
}

class ShortsCounterTest {
    private fun counter(vararg steps: Pair<Long, Int>) = ShortsCounter().apply { steps.forEach { (t, p) -> check(t, true); scrolled(t, p, p) } }

    @Test fun countsMovesToAnotherPage() = assertEquals(3, counter(1000L to 0, 5000L to 1, 9000L to 2, 12000L to 3).leave()!!.swipes)
    @Test fun replayAndRefreshAddNothing() = assertEquals(1, counter(1000L to 0, 5000L to 1, 5100L to 1, 20000L to 1).current!!.swipes)
    @Test fun rapidSwipesAllCount() = assertEquals(19, counter(*Array(20) { (1000L + it * 200) to it }).current!!.swipes)

    @Test fun snappingBackAddsNothing() {
        val c = counter(1000L to 4)
        c.scrolled(2000, 4, 5)
        c.scrolled(2200, 4, 4)
        assertEquals(0, c.current!!.swipes)
    }

    @Test fun withoutPageNumbersOneBurstIsOneMove() {
        val c = ShortsCounter()
        c.check(1000, true)
        repeat(8) { c.scrolled(2000L + it * 16, -1, -1) }
        c.check(3000, true)
        repeat(8) { c.scrolled(6000L + it * 16, -1, -1) }
        c.check(7000, true)
        assertEquals(2, c.current!!.swipes)
    }

    @Test fun aBriefMissDoesNotEndTheVisit() {
        val c = ShortsCounter()
        c.check(1000, true)
        assertNull(c.check(1500, false))
        c.check(2000, true)
        assertEquals(ShortsCounter.Span(1000, 2000, 0), c.check(4000, false))
        assertFalse(c.inFeed)
    }
}
