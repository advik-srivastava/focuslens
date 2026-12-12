# Tracking engine

## Source

Android's `UsageStatsManager`, which needs the Usage Access permission. FocusLens reads only these events: app screen resumed, paused and stopped; display on and off; phone locked and unlocked; shutdown and startup.

## From events to sessions

`domain/Sessions.kt` is plain Kotlin. The same events always produce the same sessions, so recent days can be rebuilt without duplicates.

| Situation | Result |
|---|---|
| App opens, then closes | One complete session |
| Moving between screens of one app (gap up to 3 seconds) | Still one session |
| Screen turns off or phone shuts down | Session ends at that moment |
| Android lost the closing event, another app opened | Ends when the other app took over. Marked "reconstructed" |
| Phone died with no shutdown event | Ends at the last recorded moment. Marked "incomplete" |
| App still open now | Marked "ongoing" |
| Shorter than 1 second | Ignored |

FocusLens itself and home screens are not counted.

## Totals

- Split-screen minutes count once in total screen time, and once for each app.
- Sessions crossing midnight are split between the two days.
- Days follow the phone's time zone, including 23 and 25 hour days.

## Reading without gaps

1. Each read overlaps the previous one by two hours, because Android writes some events late. A unique index drops repeats.
2. Raw events are kept about 10 days and cut only where the screen was off, so no session is split.
3. If nothing was read for more than two days and Android has already deleted older events, that time is stored as a **gap** and shown as missing.
4. After a parent deletes records, nothing before that moment is read again.

## History from before installation

Android usually holds detailed events for a few days and daily totals for longer. The exact period varies by phone. FocusLens imports both. Days with only totals show time per app but no sessions, because Android no longer has them.

## Shorts

A separate, optional estimate. See [YOUTUBE_FEASIBILITY.md](YOUTUBE_FEASIBILITY.md).
