<p align="center">
  <img src="assets/logo.svg" alt="Habits, Reminders &amp; Todos logo" width="120" />
</p>

<h1 align="center">Habits, Reminders &amp; Todos</h1>

<p align="center">
  Todos, reminders and habits for Android, with reminders that ring like an alarm, full screen,
  until you've dealt with them: Done, Reschedule to a real time, or Drop. No account, no
  analytics, no internet access.
</p>

<p align="center">
  <a href="https://github.com/wwwescape/habits-reminders-todos/releases"><img src="https://img.shields.io/github/v/release/wwwescape/habits-reminders-todos.svg?style=flat-square" alt="GitHub release" /></a>
  <a href="https://github.com/wwwescape/habits-reminders-todos/commits/master"><img src="https://img.shields.io/github/last-commit/wwwescape/habits-reminders-todos.svg?style=flat-square" alt="GitHub last commit" /></a>
  <a href="https://github.com/wwwescape/habits-reminders-todos"><img src="https://img.shields.io/github/languages/code-size/wwwescape/habits-reminders-todos.svg?color=red&style=flat-square" alt="GitHub code size" /></a>
</p>

## Features

### Reminders that can't quietly disappear

- Every reminder needs an answer: **Done**, **Reschedule** to a real time, or **Drop**. One that's
  closed without an answer waits on Today under "Needs an answer".
- Four nag levels, set per task, per list, or as the default for habits:
  - **Gentle**: a notification.
  - **Persistent**: a notification that comes back until it's answered.
  - **Alarm**: full screen, over the lock screen, with sound, like an alarm clock.
  - **Relentless**: an alarm that keeps coming back, with a limited number of snoozes (each one
    shorter) and a challenge to finish.
- Escalation: an ignored persistent reminder becomes an alarm after 3 rings, and follow-ups
  come sooner each time.
- Quiet hours, snooze lengths and follow-up intervals in Settings.
- **Answer from the notification**: reply "done", "drop", "30", "5pm", "tomorrow 9" or "friday"
  without opening the app. Rings due together stack into one group.
- Nags stop after 3 rings by default and wait on Today, instead of coming back forever.

### Finishing feels good

- A burst of confetti in the item's color, a haptic and an optional soft tick when you finish.
- Finish the day's plan for a moment of its own, and a streak of days you finished your plan.
- Streak milestones at 7, 30, 100 and 365 days.
- A weekly recap at the turn of the week: finished, put off and let go, your best time of day,
  and the task you've put off most, with "Shrink it".
- Undo instead of "are you sure?".

### Things that make you actually do it

- **Challenges** to mark something done: tick every step, hold a button, type the task's name,
  solve sums, scan an NFC tag or QR code stuck where the task happens, or take a photo (kept in
  the history).
- **Start now**: a focus timer that asks "Done?" when it runs out.
- **Reschedule friction**: a task pushed back twice offers "Just 5 minutes now" or "Break it
  down" into steps.
- **Streaks on the line**: a habit's alarm says how long a streak is at stake.
- **Morning plan and evening review**: a daily ring where every open task gets a time, a new
  day, or gets dropped, and today's habits get checked off. The plan is a deck of cards: swipe
  right for today, left for not today, up to let it go.

### Todos

- Lists with colors, tasks with notes, priority, a due date and time, several reminders, a
  checklist of steps and file attachments.
- Repeats: every N days, on chosen weekdays, monthly by day or weekday, yearly, or N days after
  it was last done.
- Today (with a strip of the days around it), Lists and Upcoming.

### Habits

- Three kinds: **do it** (done or not), **count it** (an amount towards a target, like 8 glasses
  of water) and **avoid it** (each day is clean until you slip).
- Every day, on chosen weekdays, every N days, or N times a week or month.
- Reminders at set times through the same alarm engine, with check-in (or +1) from the alarm and
  the notification.
- Tap a habit's card to check in, and see its last few months fill up as a tile grid.
- An emoji for each habit, suggested from its name.
- Streaks, best streaks, success rates over 30, 90 and 365 days, a calendar heatmap for filling
  in past days, and a by-weekday breakdown.
- Skips allowed per month, pauses for holidays or illness, groups, and habit stacking: "after
  habit A, remind me of habit B".

### Context

- **Places**: remind on arriving at or leaving home, work or the gym (geofences).
- **Bluetooth**: when the car or headphones connect.
- **Wi-Fi**: when the phone joins a network.
- **Unlock**: on the first unlock after a set time.

### Quick input

- **Quick add** in one line: "Call mum tomorrow 6pm #family !high @alarm" or "Gym every week on
  mon,wed,fri 7:00". Highlights what it understood as you type.
- Text shared from any app opens quick add.
- A Quick Settings tile and launcher shortcuts.
- Home-screen widgets: today's tasks with tick boxes, and today's habits with tap-to-check-in.

### Insights and data

- History of everything done, dropped, snoozed or moved, with proof photos.
- Stats: tasks done per week, what got dropped or pushed back, and each habit's success rate.
- Backup and restore to a JSON file you choose. Everything stays on the phone.

## Installation

Download the APK from the [latest release](https://github.com/wwwescape/habits-reminders-todos/releases/latest) and install it
on your phone. On first launch, Today asks for the access reminders need: **notifications**,
**alarms & reminders** (exact alarms) and **full-screen alerts**. Some phones (Samsung, Xiaomi,
OnePlus and others) also need the app exempted from battery optimisation, or alarms can be
delayed.

Requires Android 8.0 (API 26) or newer.

## Privacy

Habits, Reminders &amp; Todos collects nothing and has no internet permission: no account, no
analytics, and everything stays on the phone. Backups go to a file you choose. Each permission
is asked for only when the feature that needs it is used:

| Permission | Used for |
|---|---|
| Notifications, exact alarms, full-screen intent, vibrate | Reminders that ring on the minute, over the lock screen |
| Run at startup | Setting the next alarm again after a reboot |
| Location (including "all the time") | Arrive and leave reminders, and reading the Wi-Fi network's name |
| Nearby devices (Bluetooth) | "When this device connects" reminders |
| Wi-Fi and network state | "When I join this Wi-Fi" reminders |
| NFC, camera | The NFC, QR code and photo challenges |

## Development

### Prerequisites

- [Android Studio](https://developer.android.com/studio) (Narwhal or newer)
- JDK 17+ (bundled with Android Studio)
- An Android device or emulator running Android 8.0 (API 26) or newer

### Build & run

```bash
git clone https://github.com/wwwescape/habits-reminders-todos.git
cd habits-reminders-todos
./gradlew installDebug
```

Or open the project in Android Studio and run the `app` configuration.

### Test

```bash
./gradlew lint testDebugUnitTest
```

The pure rules are covered by JVM unit tests: recurrence and reminder timing (`data/schedule`),
habit day states, streaks and rates (`data/habits`), the quick-add parser (`data/parse`) and the
backup format (`data/backup`). Settings → Test reminder rings a sample alarm on a device.

### Release a new version

Bump `appVersionCode` and `appVersionName` in `gradle.properties`, commit, then:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The tag push builds a signed release APK and AAB (`habits-reminders-todos-<tag>.apk/.aab`) and
attaches them to a new GitHub Release (see `.github/workflows/release.yml`). It needs the
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` repository secrets, which
are kept locally in the gitignored `keystore.properties` and `keystore/` folder. Upload them all
from those files with:

```bash
scripts/set_github_secrets.sh
```

### Icons

The launcher icon is Material Symbols Outlined "alarm_on" (an alarm clock with a check mark) in
#2A7FFF on white, which is also the status-bar icon. Regenerate every icon resource with
`python scripts/generate_icons.py` (needs `pip install resvg-py`).

### Reminder sound

`app/src/main/res/raw/reminder_chime.ogg` is "Musical reveal" from
[Mixkit](https://mixkit.co/free-sound-effects/) (Mixkit Sound Effects Free License). It was
trimmed, normalised to -1 dBFS, mixed down to mono and encoded as Ogg Vorbis (1.7 s, ~20 KB). The
notification channel addresses it by name, so `res/raw/keep.xml` stops the resource shrinker from
removing it.

### Project layout

```
app/       Kotlin, Jetpack Compose (Material 3), single module
  data/db/        Room entities and DAOs: lists, tasks, habits, occurrences, events, triggers, places
  data/schedule/  Recurrence and reminder timing rules (unit tested)
  data/habits/    Habit frequencies, day states, streaks and rates (unit tested)
  data/parse/     The quick-add parser (unit tested)
  data/reminders/ The alarm engine: rings, escalation, snooze budget, focus timer, plan and review
  data/triggers/  Geofence, Bluetooth, Wi-Fi and first-unlock triggers
  data/backup/    JSON backup and restore (unit tested)
  data/settings/  Settings (DataStore)
  ui/alarm/       The full-screen alarm, ringing card and challenges
  ui/quickadd/    The quick-add sheet (also the share target) and Quick Settings tile
  ui/             Compose screens, components, navigation and theme
  widget/         Glance home-screen widgets
  schemas/        Room schema history
scripts/   generate_icons.py and set_github_secrets.sh
design/    Play Store icon assets and the logo source
assets/    README assets
```

## Roadmap

- A Wear OS companion: the watch rings and buzzes, and answers Done, Snooze, Reschedule and habit
  check-ins.

## License

GPL-3.0 — see [LICENSE](LICENSE).

The reminder sound is from Mixkit under the
[Mixkit Sound Effects Free License](https://mixkit.co/license/#sfxFree). The launcher icon uses
[Material Symbols](https://fonts.google.com/icons) (Apache License 2.0).

## Support

If you find Habits, Reminders &amp; Todos useful, consider buying me a coffee:

[<img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="40" />](https://buymeacoffee.com/wwwescape)
