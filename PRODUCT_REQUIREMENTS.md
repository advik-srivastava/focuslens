# Product requirements

## Purpose

Help a family look at phone use together, on the phone itself. FocusLens reports. It does not block, judge or hide.

## Who uses it

- **Parents** set it up, hold the PIN and read reports.
- **The child** knows it is there and can open every report without the PIN.

## What it must do

| Area | Requirement |
|---|---|
| Screen time | Total, per app, per day, week, month and custom range |
| YouTube | Total time and sessions; estimated Shorts count and feed time when a parent turns counting on |
| Games | Time and sessions per game; a parent can change any app's category |
| Activity | Every session with start, end and length, and when the screen was off |
| Reports | Plain-language summary, comparison with an equal period, study and bedtime use, PDF and CSV export |
| Setup | One guided flow that works across phone brands |
| Protection | Parent PIN for settings, turning off and deletion; optional uninstall warning or lock |
| Updates | New versions from GitHub Releases, verified before install |

## Rules about truth

- Nothing is invented. Every number comes from an Android record.
- Zero and "not recorded" are never shown the same way.
- Shorts figures always carry ≈.
- A session whose end was not recorded is labelled that way.
- Comparisons cover equal periods: today so far is compared with yesterday up to the same time.

## What it must never do

Read messages, searches, passwords or typing. Use the camera, microphone, location or screenshots. Block apps, hide itself, or send usage records anywhere.

## Changes the family approved

| Original brief | Approved change |
|---|---|
| No internet at all | Internet only to check GitHub for updates and download them |
| Uninstall protection left to Android | A warning before removal, or a PIN lock set up once from a computer |
