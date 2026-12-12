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
./gradlew :app:testDebugUnitTest      # all tests
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug
```

On Windows use `gradlew.bat`. To build in another folder, set the Gradle property `focuslens.buildDir`.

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
4. Run `./gradlew :app:lintRelease :app:assembleRelease`.

Back up both files privately. Without the same key, phones refuse the update.

## Publish an update

1. Raise `versionCode` by 1 and change `versionName` in `app/build.gradle.kts`.
2. Update `CHANGELOG.md`, run the tests and build the release.
3. Create a GitHub release whose tag is `v` plus the version name, for example `v1.0.1`, and attach the APK:
   ```
   gh release create v1.0.1 FocusLens-1.0.1.apk --title "FocusLens 1.0.1" --notes "What changed"
   ```

Phones find it within about a day, or at once from Settings → Software update. GitHub adds the checksum the app verifies.

## Optional: require the PIN to uninstall

This makes FocusLens the phone's manager. It is untested, and works only while the phone has no accounts signed in. Turn on USB debugging, connect the phone to a computer with `adb`, then run:

```
adb shell dpm set-device-owner com.crazifiedstudios.focuslens/.system.Admin
```

Then choose Settings → Uninstall protection → Require the PIN. Choosing **Off** there removes it again.
