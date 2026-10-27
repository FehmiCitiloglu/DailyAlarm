# Daily Alarm 1.4 (5)

Requested behavior: an interval starts when saved; every tick stays anchored to that start. Quiet hours skip ticks rather than restarting or postponing the timer.

- User-defined hours and minutes, from one minute to seven days; not hard-coded to five hours.
- Multiple editable daily quiet-hour windows, including windows that cross midnight. Start is excluded; end is allowed.
- 10:00 + 5 hours with 23:00–08:00 quiet hours: 15:00, 20:00, next day 11:00. The 01:00 and 06:00 ticks are skipped.
- Editing title/quiet hours, rebooting and reopening preserve the anchor. Changing the interval starts a new cadence on save.
- Clock alarms and interval alarms remain separate modes. Saving creates exactly one record. Interval dismissal stops the current ring and keeps future ticks enabled.
- Removed the extra next-alarm hero and all I'm Awake UI/state. The only skip shortcut is Skip alarm today; it skips all remaining ticks that local date without shifting tomorrow.
- Room v1/v2 migrate to v3 without deleting saved alarms or overrides.

Validation on 27 October 2026:

- 51 JVM tests passed, including the user's exact five-hour example, a three-hour custom interval, custom minutes, overnight/daytime/multiple exclusions, boundary times, skip-day phase preservation, long pauses, restart and DST behavior.
- 7 Android 17 emulator tests passed, including custom three-hour UI save with exactly one alarm, editing quiet-hour start/end plus adding a second window, actual interval AlarmManager delivery/rescheduling/dismiss, overlapping alarms and data migration.
- Final debug and signed, R8-minified AAB builds passed. Android lint and offline Play readiness/preflight completed with zero blocking errors. Upload certificate matches the previous release; ProGuard mapping is embedded in the AAB.
- Preflight warnings cover the existing backup setting, system broadcast receivers, required exact/full-screen alarm permissions and standard AGP bundle metadata. No credential files are present in the bundle. Server-side Console validation is checked before submission.

The upload credentials are local-only in ignored signing.properties. Never commit the keystore or credentials.

Play Console accepted the signed AAB and attached ReTrace mapping. The production release is set to a 100% rollout in existing targeted countries. The review request was submitted; Console shows Changes in review while automated quick checks run. Google approval and public availability are not yet confirmed. Managed publishing was on at submission.

With explicit user approval, Managed publishing was turned off and verified after reloading Console. Release 1.4 (5) and future approved updates will publish automatically. Google quick checks/review are still pending; public availability is not yet confirmed. Evidence: screenshots/play-auto-publish.png.
