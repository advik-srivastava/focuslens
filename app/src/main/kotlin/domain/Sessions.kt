package com.crazifiedstudios.focuslens.domain

/** The only system events FocusLens reads. Values match UsageEvents.Event. */
object Ev {
    const val RESUMED = 1
    const val PAUSED = 2
    const val SCREEN_ON = 15
    const val SCREEN_OFF = 16
    const val LOCKED = 17
    const val UNLOCKED = 18
    const val STOPPED = 23
    const val SHUTDOWN = 26
    const val STARTUP = 27
    val device = setOf(SCREEN_ON, SCREEN_OFF, LOCKED, UNLOCKED, SHUTDOWN, STARTUP)
    val all = device + setOf(RESUMED, PAUSED, STOPPED)
}

data class RawEvent(val time: Long, val type: Int, val pkg: String = "", val cls: String = "")

enum class EndState {
    /** Both the start and the end were recorded by Android. */
    COMPLETE,

    /** The end is the moment another app took over, because Android recorded no end. */
    RECONSTRUCTED,

    /** The end is unknown. [Session.end] is the last moment anything was recorded. */
    INCOMPLETE,

    /** Still open when the records were read. */
    ONGOING,
}

data class Session(val pkg: String, val start: Long, val end: Long, val state: EndState) {
    val duration get() = end - start
}

/**
 * Turns Android's foreground events into sessions. Pure and deterministic: the same events always
 * give the same sessions, so a window can be rebuilt at any time without creating duplicates.
 */
object SessionEngine {
    /** Moving between screens of one app pauses one and resumes the next. Gaps this short are one session. */
    const val MERGE_GAP_MS = 3_000L
    const val MIN_SESSION_MS = 1_000L

    private class Open(val pkg: String, val start: Long) {
        val active = mutableSetOf<String>()
        var pausedAt: Long? = null

        /** First time a different app resumed while this one still looked active. */
        var overtakenAt: Long? = null
    }

    /** [events] must be ordered by time, with Android's own order kept for equal times. */
    fun build(events: List<RawEvent>, now: Long): List<Session> {
        val open = LinkedHashMap<String, Open>()
        val out = ArrayList<Session>()
        var lastSeen = Long.MIN_VALUE

        fun emit(o: Open, end: Long, state: EndState) {
            if (end - o.start >= MIN_SESSION_MS) out += Session(o.pkg, o.start, end, state)
        }

        fun close(o: Open, at: Long, state: EndState) {
            val paused = o.pausedAt
            if (paused != null) emit(o, paused, EndState.COMPLETE) else emit(o, at, state)
        }

        for (e in events) {
            if (e.time > now) continue
            val it = open.values.iterator()
            while (it.hasNext()) {
                val o = it.next()
                val p = o.pausedAt ?: continue
                if (e.time - p > MERGE_GAP_MS) {
                    emit(o, p, EndState.COMPLETE)
                    it.remove()
                }
            }
            when (e.type) {
                Ev.RESUMED -> {
                    val current = open[e.pkg]
                    val overtaken = current?.overtakenAt
                    if (current != null && overtaken != null && e.cls in current.active) {
                        // The same screen resumed twice with another app in between: its first end was lost.
                        emit(current, overtaken, EndState.RECONSTRUCTED)
                        open.remove(e.pkg)
                    }
                    val o = open.getOrPut(e.pkg) { Open(e.pkg, e.time) }
                    o.active += e.cls
                    o.pausedAt = null
                    for (other in open.values) {
                        if (other !== o && other.pausedAt == null && other.overtakenAt == null) other.overtakenAt = e.time
                    }
                }
                Ev.PAUSED, Ev.STOPPED -> open[e.pkg]?.let { o ->
                    if (o.active.remove(e.cls) && o.active.isEmpty()) {
                        o.pausedAt = e.time
                        o.overtakenAt = null
                    }
                }
                Ev.SCREEN_OFF, Ev.SHUTDOWN -> {
                    open.values.forEach { close(it, e.time, EndState.COMPLETE) }
                    open.clear()
                }
                Ev.STARTUP -> {
                    // No shutdown was recorded, so nothing says when these ended.
                    open.values.forEach { o ->
                        val overtaken = o.overtakenAt
                        if (overtaken != null) close(o, overtaken, EndState.RECONSTRUCTED)
                        else close(o, maxOf(o.start, lastSeen), EndState.INCOMPLETE)
                    }
                    open.clear()
                }
            }
            lastSeen = maxOf(lastSeen, e.time)
        }
        open.values.forEach { close(it, now, EndState.ONGOING) }
        return out.sortedWith(compareBy({ it.start }, { it.pkg }))
    }
}

/** Ranges hold first..end in milliseconds, with the end not included. */
fun clip(a: LongRange, b: LongRange): LongRange? {
    val s = maxOf(a.first, b.first)
    val e = minOf(a.last, b.last)
    return if (e > s) s..e else null
}

/** Total time covered by [spans], counting overlapping minutes once. */
fun unionMs(spans: List<LongRange>): Long {
    var total = 0L
    var end = Long.MIN_VALUE
    for (s in spans.sortedBy { it.first }) {
        val from = maxOf(s.first, end)
        if (s.last > from) total += s.last - from
        end = maxOf(end, s.last)
    }
    return total
}

/** Time shared by two sets of spans, counted once. */
fun overlapMs(a: List<LongRange>, b: List<LongRange>): Long = unionMs(a.flatMap { x -> b.mapNotNull { clip(x, it) } })
