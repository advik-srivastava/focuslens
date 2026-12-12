# Build instructions

## You need

- JDK 21
- Android SDK with platform `android-37.2` (the command-line name also works with slashes: `platforms/android-37.2`) and build-tools `37.0.0`
- About 4 GB of free disk space

Create `local.properties` in the project folder:

```
sdk.dir=/path/to/Android/Sdk
```

On Windows, write the drive as `C\:/Users/you/Android/Sdk`.

## Build and test

```
./gradlew :app:testStandardDebugUnitTest :app:testShortsDebugUnitTest
./gradlew :app:assembleDebug          # app/build/outputs/apk
```

On Windows use `gradlew.bat`. To build in another folder, set the Gradle property `focuslens.buildDir`.

## Two editions

| Edition | Accessibility service | Release file name |
|---|---|---|
| `standard` | None | `FocusLens-<version>.apk` |
| `shorts` | Counts Shorts | `FocusLens-with-Shorts-<version>.apk` |

They share the code, package name, version and key. The `with-Shorts` part of the file name matters: the updater uses it to pick the right file.

## Install the Shorts edition

[Google's guidance](https://developers.google.com/android/play-protect/warning-dev-guidance) says Play Protect blocks apps with an accessibility service when they come from browsers, messaging apps or file managers, in select markets. Installing over USB is the normal route for developers:

1. On the phone, turn on Developer options and USB debugging, then connect it to the computer.
2. Run `adb install -r FocusLens-with-Shorts-1.0.1.apk`.
3. Turn USB debugging off again.

It can be installed over the standard edition, and records are kept. Updating it inside the app may be blocked for the same reason; repeat these steps instead.

## Signed release

The signing key is **not** in this repository and must never be added to it.

1. Create a key once:
   ```
   keytool -genkeypair -keystore focuslens.jks -alias focuslens -keyalg RSA -keysize 4096 -validity 10950
   ```
2. Next to it, outside the project, create `signing.properties`:
   ```
   storeFile=/path/to/focuslens.jks
   storePassword=...
   keyAlias=focuslens
   keyPassword=...
   ```
3. In your personal `~/.gradle/gradle.properties`, add `focuslens.signing=/path/to/signing.properties`.
4. Run `./gradlew :app:lintStandardRelease :app:assembleRelease`.

Back up both files privately. Without the same key, phones refuse the update.

## Publish an update

1. Raise `versionCode` by 1 and change `versionName` in `app/build.gradle.kts`.
2. Update `CHANGELOG.md`, run the tests and build the release.
3. Create a GitHub release whose tag is `v` plus the version name, for example `v1.0.1`, and attach the APK:
   ```
   gh release create v1.0.1 FocusLens-1.0.1.apk FocusLens-with-Shorts-1.0.1.apk --title "FocusLens 1.0.1" --notes "What changed"
   ```

Phones find it within about a day, or at once from Settings → Software update. GitHub adds the checksum the app verifies.

## Optional: require the PIN to uninstall

This makes FocusLens the phone's manager. It is untested, and works only while the phone has no accounts signed in. Turn on USB debugging, connect the phone to a computer with `adb`, then run:

```
adb shell dpm set-device-owner com.crazifiedstudios.focuslens/.system.Admin
```

Then choose Settings → Uninstall protection → Require the PIN. Choosing **Off** there removes it again.
