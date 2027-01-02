<img src="docs/icon.svg" width="96" alt="Owl icon">

# Owlways On

*Sempreacceso.* A notification light for Android.

**Original author: [zoff99](https://github.com/zoff99).** This is a fork of
[zoff99/aod](https://github.com/zoff99/aod) ("AoD - Notification Light") under a
new name and icon; the app, its design and almost all
of its code are zoff99's work. All credit goes to the upstream project.

A notification light for phones without an LED: when a notification arrives,
a colored light (camera ring, screen edges, LED dot) or the app icons appear
on the lock screen and on the always-on display. No root, no Xposed.

- No tracking. Network access is used only to update the app from GitHub.
- Never reads notification title or text: only package, time, counter and
  icon. Only exception, off by default: the title of the Pixel's Now Playing. A build-time check enforces it. Details in [PRIVACY.md](PRIVACY.md).
- Upstream app on [F-Droid](https://f-droid.org/app/com.zoffcc.applications.aod).

## What this fork adds

- Settings rewritten in Kotlin + Jetpack Compose (Material 3).
- **Over the stock AOD**: no black field, the phone's own clock stays visible;
  "Use Pixel look" preset; "Over other AODs" (e.g. Essentials).
- Separate icon per priority conversation; star on an app to show only its
  priority conversations; battery dot under the icons.
- Optional: hide icons older than N hours, hide in Focus mode.
- **Large clock faces**: chunky, round, bubbles, outline, analog; optionally
  shown without notifications too.
- **Icons only** switch (also a Quick Settings tile): hides clock and fingerprint symbol at once, and brings them back.
- **Charging animation**: a battery with its level above the clock, with small balls running into it.
- **Now Playing song** (off by default): the song the Pixel recognised, on the black screen.
- **Next alarm** under the clock, only in the hours before it rings (12 by default).
- Fingerprint symbol over the sensor on the black screen; the icons make room for it.
- Optional: messages that pose as an incoming call hide the app for one minute at
  most, not until they are swiped away.
- **Layout page**: drag clock, icons, battery, song, next alarm and battery light on a preview of the screen,
  resize them by the dots on their frame, then confirm.
- **Sliders**: a moved slider only changes the preview until its Confirm button saves it; each has a reset to the default.
  Those that move something have a small drawing with an arrow.
- Quick Settings tile to switch the app on/off; off keeps the accessibility permission.
- **Updates from the app**: a new build shows an "Update" button on the main screen.
- **Simulate icons (test)**: fake icons on the AOD until switched off.

## Updates

[VERSIONI.md](VERSIONI.md) lists every version and is the only place where
numbers are written. To release: add a row on top in a PR and merge it. Once
the tests of `master` pass, `publish.yml` builds the signed release APK and
commits `apk/aod.apk` and `apk/versione.json` (version, SHA-256, notes) to the
branch [`aggiornamenti`](../../tree/aggiornamenti/apk), where the app looks;
`tags.yml` adds the `vX.Y.Z` tag, and a GitHub release with the APK follows. A merge without a new row publishes nothing.
Details in [PRIVACY.md](PRIVACY.md#updates).

## Test APKs

Every `claude/*` branch publishes a debug APK as pre-release
`test-<id>` on the [releases page](../../releases)
(`releases/download/test-<id>/aod-test-<id>.apk`). The app never offers these
as updates.

## How it works

- `NotificationListenerService` (`notificationobserver`) collects
  notifications and picks a color per app.
- An accessibility service (`overlayservice`) is used only to draw a
  `TYPE_ACCESSIBILITY_OVERLAY` window above the keyguard; it reads no screen
  content.
- While the screen is off the overlay draws the light or icons on a black
  field; small position shifts protect against burn-in.

## Setup

1. Install and open the app; grant **notification access**, the
   **accessibility service** and **battery optimization** exemption when asked.
2. Optional, to re-enable accessibility automatically after updates:
   `adb shell pm grant com.zoffcc.applications.aod android.permission.WRITE_SECURE_SETTINGS`
3. Test: `adb shell cmd notification post -S bigtext -t 'Title' 'Tag' 'Hello light'`

## Build

- JDK 17, Android SDK 34, Gradle wrapper included; minSdk 28.
- `./gradlew assembleDebug`
- Sources must stay ASCII (`tools/find_non_ascii_chars_in_source.sh` runs
  before every build).
- Logs: `adb logcat -s AODDBG`

## License

Copyright (C) zoff99 and contributors.

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, version 3 of the License. See [LICENSE](LICENSE) for the full
text. This fork is distributed under the same GPLv3 license.
