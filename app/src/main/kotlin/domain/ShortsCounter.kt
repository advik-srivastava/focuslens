package com.crazifiedstudios.focuslens.domain

/**
 * Counts moves to another Short. It knows nothing about videos, titles or accounts, only whether
 * the Shorts player is showing and which page it is on.
 *
 * - The same page again (a replay, a pause, a layout refresh) adds nothing.
 * - A drag that snaps back to the same page adds nothing.
 * - Without page numbers, one finished scroll counts as one move. This is less certain.
 */
class ShortsCounter(private val leaveAfterMs: Long = 1_500, private val settleMs: Long = 350) {
    data class Span(val start: Long, val end: Long, val swipes: Int)

    private var start = 0L
    private var seen = 0L
    private var page: Int? = null
    private var swipes = 0
    private var scrollAt: Long? = null

    val inFeed get() = start != 0L
    val current: Span? get() = if (inFeed) Span(start, seen, swipes) else null

    /** Call for every look at the screen. Returns a finished span when the feed has been left. */
    fun check(time: Long, feedVisible: Boolean): Span? {
        settle(time)
        if (feedVisible) {
            if (!inFeed) start = time
            seen = maxOf(seen, time)
            return null
        }
        return if (inFeed && time - seen >= leaveAfterMs) leave() else null
    }

    fun leave(): Span? {
        if (scrollAt != null) swipes++
        val done = current
        start = 0
        seen = 0
        swipes = 0
        page = null
        scrollAt = null
        return done
    }

    /** [from] and [to] are the first and last visible pages, or -1 when YouTube does not report them. */
    fun scrolled(time: Long, from: Int, to: Int) {
        if (!inFeed) return
        if (from >= 0 && to >= 0) {
            scrollAt = null
            if (from != to) return // between two pages
            if (page != null && page != from) swipes++
            page = from
        } else if (page == null) {
            settle(time)
            scrollAt = time
        }
    }

    private fun settle(time: Long) {
        val at = scrollAt ?: return
        if (time - at >= settleMs) {
            swipes++
            scrollAt = null
        }
    }
}
