# Test plan

## Automated

Run `./gradlew :app:testStandardDebugUnitTest :app:testShortsDebugUnitTest :app:lintStandardRelease`.

| Suite | Covers |
|---|---|
| `EngineTest` | Sessions, lost events, restarts, midnight, split screen, time zones, Shorts counting |
| `CollectorTest` | Repeated reads, late events, gaps, retention, deletion, permission loss |
| `PinTest` | Right and wrong PINs, waiting, clock changes, restarts, recovery code |
| `UpdateAndExportTest` | Release parsing, version order, CSV safety, YouTube history files |
| `ScreensTest` | Opens every main screen with sample data, light and dark, large text, 48 dp targets, setup start, deletion |

`ScreensTest` saves a picture of each screen in the build folder under `screens`.

## On a phone (do this before relying on it)

| # | Check | Expected |
|---|---|---|
| 0 | Open the standard APK from a chat app | Installs. Play Protect may offer a scan, but does not block |
| 1 | Install, then go through setup | Every step opens the right Android page and shows as done when you return |
| 2 | Use one app for 10 minutes by stopwatch | Within a few seconds of 10 minutes |
| 3 | Lock the phone mid-app for 5 minutes | Those 5 minutes are "Screen off" |
| 4 | Restart mid-app | Session ends; nothing runs across the restart |
| 5 | Leave FocusLens closed overnight | Yesterday is complete the next day |
| 6 | Use split screen for 5 minutes | Each app gets 5 minutes; the total gets 5, not 10 |
| 7 | Shorts edition: turn on Shorts counting, swipe exactly 50 Shorts | Note the count. Repeat three times |
| 8 | Let one Short replay five times | Count does not rise |
| 9 | Play a normal video and open comments | No Shorts counted |
| 10 | Compare a full day with Android's own Digital Wellbeing | Close. Rules differ slightly |
| 11 | Turn off Usage Access, then turn it on | Tracking health shows the interruption |
| 12 | Enter a wrong PIN five times, then change the clock | The wait does not shorten |
| 13 | Try to uninstall with "Warn first" on | Android shows the warning |
| 14 | Export PDF and CSV | Both open and match the screen |
| 15 | Update to a newer release | Records are kept |
| 16 | Battery use after 3 days | Not near the top of Android's battery list |
| 17 | TalkBack on the Overview and PIN pages | Everything is announced |
