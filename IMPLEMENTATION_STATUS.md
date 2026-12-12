# Implementation status

Version 1.0.1, 12 December 2026.

| Area | Status |
|---|---|
| Design preview | Approved by the family |
| Screen time, apps, games, sessions | Built, automated tests pass |
| History import from Android | Built, automated tests pass |
| Day, week, month and custom reports | Built, automated tests pass |
| CSV and YouTube history import | Built, automated tests pass |
| PDF export | Built, output not checked |
| Setup, parent PIN, recovery code | Built, automated tests pass; setup not walked through on a phone |
| Shorts counting | Separate edition. Built as an estimate. **Detection not confirmed on a phone** |
| Uninstall protection | Built. "Warn first" is the family's choice. Not tested on a phone |
| Updates from GitHub | Built. Reading releases is tested; installing is not |
| Signed APK | Built and signature verified |
| Physical phone testing | **Not done.** See [TEST_PLAN.md](TEST_PLAN.md) |

## Differences from the approved preview

- The recovery code is shown once at setup. Later it can be replaced, but not shown again, because only a hash is stored.
- App icons come from the phone. Automated screen pictures show letters instead, because no real apps are installed there.

## Next

1. Install on the child's phone and work through the phone checks in the test plan.
2. Measure Shorts counting against 50 real swipes. Adjust or turn it off based on the result.
3. Confirm one real update to the next version.
