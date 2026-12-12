# YouTube Shorts: technical feasibility

Status: 12 December 2026. The design below is built and its counting logic is unit tested. **Detection has not been tested on a phone yet.**

## Finding

Android has no official Shorts counter. `UsageStatsManager` reports that YouTube was on screen, not what was shown inside it. The only on-device route without screen capture is an opt-in `AccessibilityService` limited to the YouTube package. It can support an **estimate**, never an exact count.

Existing apps use this route to recognise the Shorts player: [Shorts Blocker](https://github.com/atick-faisal/Shorts-Blocker) warns that its patterns may need updating after app updates, and [AwayDoomscrollin'](https://f-droid.org/en/packages/com.resolvecommunity.awaydoomscrollin/) labels its Shorts detection beta.

| Question | Expected result |
|---|---|
| 1–2. Entering and leaving the Shorts feed | Likely, by recognising the player's layout |
| 3. Time in the feed | Likely, approximate |
| 4. Counting swipes | Plausible, estimated; needs a ground-truth test |
| 5. Avoiding duplicates | Plausible: one count per settled page change |
| 6. Replay versus next Short | Plausible: a replay causes no page change |
| 7. Knowing coverage is incomplete | Partly: service off is certain; a silent break after a YouTube update must be inferred |
| Unique Shorts, titles, full views | Not available |
| Shorts before setup | Not recoverable |

## Design

- Off by default, with its own explanation and consent screen.
- `packageNames` limited to `com.google.android.youtube`, so Android sends no events from other apps.
- Reads view identifiers and page changes only. No text, gestures, screenshots or key events. Nothing read is stored except start, end and swipe count.
- If YouTube is open but the known layout cannot be recognised, the time is "Not classified" and the count "Not available". Never zero.
- Account-independent: nothing about the account is read.

## Risks

- **Play Protect** blocked version 1.0.0 on a real phone because of this permission. Shorts counting is now a separate edition, installed over USB.
- **YouTube updates** can break it without warning.
- **Android Advanced Protection**: reporting on Android 17 betas says apps that are not accessibility tools are blocked from this API when the mode is on ([Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860)). FocusLens is not an accessibility tool and will not claim to be one.
- **Sideloading**: Android may require "Allow restricted settings" before the permission can be turned on. Check on the actual phone.
- **Google Play** has strict rules for this permission. This plan assumes direct installation.

## Acceptance test

100 known swipes per scenario (normal, rapid, replay, pause, leave and return, lock, app switch). Proposed bar for showing counts: at least 95% detected, at most 2% false or duplicate. Below that, only Shorts time is shown, or the feature is marked unavailable.
