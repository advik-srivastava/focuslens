# Test results

Version 1.0.1, 12 December 2026.

## Summary

| Check | Result |
|---|---|
| Unit and screen tests | **52 of 52 passed, in both editions** |
| Android lint on the release build | No errors, 4 warnings (newer library and Android versions, and one folder name) |
| Signed release build | Built, 2.2 MB, signature verified |
| **Running on a physical phone** | **Not done** |
| Running in an emulator | Not possible. The build PC has hardware virtualisation turned off, and the software-only emulator crashed on start |

## First phone result

Version 1.0.0 was blocked by Play Protect on a real phone, because it declared an accessibility service. The standard 1.0.1 APK was inspected: it declares no accessibility service, SMS permission or notification listener, which are the items Google lists for this block. **Installing 1.0.1 on that phone has not been confirmed yet.**

## Automated suites

| Suite | Tests | Passed |
|---|---|---|
| Session engine | 13 | 13 |
| Usage totals | 9 | 9 |
| Shorts counter | 6 | 6 |
| Collector and database | 8 | 8 |
| PIN | 5 | 5 |
| Updates, export, import | 6 | 6 |
| Screens | 5 | 5 |

These run on a PC using Robolectric, which imitates Android 16. They use the debug build and sample data. 47 screen pictures were also checked by eye.

## Problems the tests found, now fixed

- The app opened on an empty page, because a settings route also matched "overview".
- The Back button scrolled away on long pages.
- Row values were not aligned to the right edge.
- At large text sizes, "Custom", weekday names and "Cancel" were cut off.
- Numbers on the month calendar were hard to read.

## Not verified

- That the release build starts on a phone.
- Accuracy against a stopwatch or Digital Wellbeing.
- **Shorts detection on any YouTube version.** The counting logic is tested; recognising the real player is not.
- Android Keystore on real hardware.
- Permission pages and background limits on any brand.
- Installing an update over an older version.
- The look of the PDF, battery use and TalkBack.
- "Require the PIN" uninstall protection.

The steps for checking these are in [TEST_PLAN.md](TEST_PLAN.md).
