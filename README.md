<p align="center"><img src="docs/icon.png" width="112" alt="Daily Alarm icon"></p>
<h1 align="center">Daily Alarm</h1>
<p align="center">A calm Android alarm clock with flexible routines and temporary breaks.</p>

Daily Alarm is a native Kotlin and Jetpack Compose app for Android 8.0 (API 26) and newer. Alarm schedules, preferences, skips and history are stored locally. The app does not require internet access.

- One-time alarms and recurring schedules with individual weekday selection.
- Skip a specific occurrence, skip today, undo a skip, or pause a routine through a chosen date.
- Early wake-up shortcut, upcoming timeline and per-alarm snooze duration.
- Full-screen alarm notifications, looping alarm audio, optional vibration and independent controls for overlapping alarms.
- Light/dark themes, 12/24-hour time and adaptive/themed launcher icons.

## Development

Open this folder in Android Studio, or use the Gradle wrapper. The project uses AGP 9.4.1, Gradle 9.6.0, Android SDK 37.0, and a Gradle daemon toolchain configured for JDK 25. Set `sdk.dir` in your local, ignored `local.properties` or configure `ANDROID_HOME`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

The second command requires a running Android emulator or device. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. Release builds intentionally require your own signing configuration; signing keys, local SDK paths and generated binaries are excluded from Git.

GitHub Actions runs unit tests, lint and APK/test APK compilation. Instrumentation tests are verified locally on the emulator and are not automatically run by that workflow.

## Alarm behavior

Enable the access shown by **Finish alarm setup**. Android 12 requires exact alarm access; Android 13+ uses the dedicated alarm clock permission. Notifications and full-screen alerts have separate system controls. If full-screen access is unavailable, the alarm notification provides its controls. Scheduled alarms restore after reboot and device unlock, time/timezone changes, application update and reopening the app. Pending snoozes are persisted. Alarm audio stops after 10 minutes and records a missed alarm.

A one-time alarm has a fixed due date and is disabled on dismissal. Recurring schedules keep their weekday rules when a date is skipped or paused. The Room v1→v2 migration preserves existing records.

Alarms before the first device unlock after reboot are not supported. Force-stopping the app prevents Android from delivering alarms until the app is opened again. Manufacturer battery restrictions, physical-device audio, Do Not Disturb settings and device-specific lock-screen behavior require device testing.

See [verification notes](docs/verification.md) for the checks and remaining coverage limits. The editable icon source is [docs/icon.svg](docs/icon.svg); Android uses vector adaptive foreground and monochrome resources.
