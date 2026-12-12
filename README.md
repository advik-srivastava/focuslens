# FocusLens

**Every minute, accounted for.**

FocusLens shows a family how a phone is used: total screen time, YouTube, games and every other app, by day, week and month. It runs on the phone being reviewed, in plain sight. There is no account, no server, no ads and no tracking of any other kind.

Made with ❤️ by [Crazified Studios](https://crazifiedstudios.com)

| Overview | YouTube | Activity | Reports |
|---|---|---|---|
| ![Overview](docs/screens/overview.png) | ![YouTube](docs/screens/youtube.png) | ![Activity](docs/screens/activity.png) | ![Reports](docs/screens/reports.png) |

*Screens use sample data from the automated tests.*

## Install

1. On the phone, open the [latest release](https://github.com/advik-srivastava/focuslens/releases/latest) and download **`FocusLens-1.0.1.apk`**.
2. Open the file. Android asks to allow installs from your browser or file app. Allow it, then tap **Install**.
3. Open FocusLens with the person who uses the phone, and follow the setup. It takes about three minutes.

Needs Android 8 or later. Later versions appear in **Settings → Software update**.

### Which file?

| File | For | Shorts counting | Install by |
|---|---|---|---|
| `FocusLens-1.0.1.apk` | Everyone | No. All YouTube time is counted together | Opening it on the phone |
| `FocusLens-with-Shorts-1.0.1.apk` | Families who want the Shorts estimate | Yes | USB from a computer. See [Build instructions](BUILD_INSTRUCTIONS.md#install-the-shorts-edition) |

Counting Shorts needs Android's Accessibility permission. In some countries, Google Play Protect blocks any app with that permission when it is opened from a browser, chat app or file manager. The standard file does not contain it.

## Good to know

- Write down the recovery code at setup. It is shown once and can only be replaced, not shown again.
- In the Shorts edition, counts are estimates and can stop working after a YouTube update. FocusLens then shows "Not available", never zero.
- This is the first release. Automated tests pass, but it has **not yet been tested on a physical phone**. See [Test results](TEST_RESULTS.md).

## Documents

| For families | For developers |
|---|---|
| [Privacy](PRIVACY.md) | [Build instructions](BUILD_INSTRUCTIONS.md) |
| [Known limitations](KNOWN_LIMITATIONS.md) | [Architecture](ARCHITECTURE.md) |
| [YouTube Shorts: what is possible](YOUTUBE_FEASIBILITY.md) | [Tracking engine](TRACKING_ENGINE.md) |
| [Changelog](CHANGELOG.md) | [Design system](DESIGN_SYSTEM.md) |
| | [Requirements](PRODUCT_REQUIREMENTS.md), [status](IMPLEMENTATION_STATUS.md), [test plan](TEST_PLAN.md), [test results](TEST_RESULTS.md) |
