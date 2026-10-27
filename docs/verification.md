# Daily Alarm 1.3 verification

Verified on 27 October 2026. Application ID: `com.fehmicitiloglu.dailyalarm`; version code 4. No store submission is part of this update.

## Automated checks

- 37 JVM tests passed: recurring and fixed-date one-time calculations, exact-date skips, long/overlapping pauses, repository behavior, timeline ordering and daylight-saving gap/fold resolution.
- 4 instrumentation tests passed on Pixel_10a Android 17 (API 37.2) emulator: existing context smoke test, Room v1→v2 migration/data preservation, saving two alarms through consecutive fresh add screens, and real AlarmManager delivery with independent snooze/dismiss for two simultaneous alarms.
- Debug APK and unsigned, R8-minified release APK assembled successfully. Release output is a build validation artifact and needs production signing before distribution.
- Android lint completed with zero errors. Remaining warnings are dependency update suggestions and style/platform compatibility advice; lint checks are not suppressed.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
```

## Main corrections

- Fixed-date one-time alarms instead of silently repeating every day; data-preserving Room migration.
- Correct future-date skip, sorted/live upcoming alarms, inclusive vacation dates, and UTC date-picker conversion.
- Fresh add/edit ViewModels on navigation, duplicate-save guard, deletion confirmation, visible error feedback and correct 12/24-hour picker behavior.
- Synchronous foreground-service promotion, full-screen notification delivery, independent overlapping alarms, persisted snoozes, cancellation of stale snoozes and a 10-minute auto-silence timeout.
- DST gap/fold handling and persisted occurrence consumption to avoid ringing twice when clocks move backward.
- Permission readiness cards and system-settings recovery after notification denial.
- Replaced the small padded bitmap launcher with adaptive vector/themed icons. Removed unused camera, networking, location and image libraries and the unused internet permission.
- Pinned the floating Lifecycle dependency, disabled the resource-discovery-sensitive Gradle configuration cache, added a source-only Git ignore policy and GitHub Actions build checks.

## Coverage limits

Physical-device sound output, vibration strength, manufacturer battery restrictions, Do Not Disturb configurations, full-screen behavior on every lock-screen variant and minimum-supported API 26 devices have not been validated. Reboot restoration and timezone receiver wiring were inspected; real reboot/timezone-change device tests have not been performed. Alarms before the first device unlock after reboot are unsupported because storage is credential protected. Force-stopped apps cannot receive alarms until reopened.

Platform decisions follow Android's official [exact alarm guidance](https://developer.android.com/develop/background-work/services/alarms), [time-sensitive notification guidance](https://developer.android.com/develop/ui/views/notifications/time-sensitive), and [Navigation 3 ViewModel scoping guidance](https://developer.android.com/guide/navigation/navigation-3/save-state).
