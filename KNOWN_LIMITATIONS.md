# Known limitations

## What FocusLens can't know

- Whether someone was watching, studying or playing. It records which app was on screen.
- YouTube in a browser. That time counts as the browser.
- Other devices, other Android users on the phone, or a private space.
- Whether a video was educational.
- Video in a small floating window, or sound with the screen off.

## YouTube Shorts

- The standard edition does not count Shorts. Everything below is about the Shorts edition.
- Android has no official Shorts counter. FocusLens recognises a part of YouTube's screen by an internal name that YouTube can change at any time.
- **This has not yet been confirmed on a real phone.** If the name is not found, FocusLens shows "Not available".
- Counting covers only the time after a parent turns it on.
- Switching or signing out of YouTube accounts does not affect it.

## Phone differences

- Some brands close background apps. Records usually arrive late, not lost, because Android holds recent events for some days. Leaving FocusLens closed for longer can create a gap.
- Android 13 and later may block the Accessibility switch for apps installed from a file. App info → ⋮ → Allow restricted settings unlocks it.
- A "force stop" ends background collection until FocusLens is opened again.
- Work profiles and managed phones may hide usage.

## Protection

- The PIN protects FocusLens, not Android. Anyone can still turn off Usage Access or Accessibility in Android's settings. FocusLens records when it happened.
- "Warn first" shows a warning. It does not stop removal.
- "Require the PIN" needs a computer once, and a phone with no accounts signed in. It is untested, and some phones refuse it.
- A factory reset or safe mode gets around any app.

## Updates

- Play Protect decides what it allows and can change its rules. An app it has not seen before may also prompt a scan.
- Google plans to require apps to come from [registered developers](https://developer.android.com/developer-verification) on certified phones, in more countries from 2027. FocusLens is not registered yet.
- Updates need the internet and a parent to confirm. Android does not let apps like this update silently.
- If the signing key is lost, updates cannot be installed over the current version.
