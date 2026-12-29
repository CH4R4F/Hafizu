# How Hafizu is arranged

| Module | What it does |
| --- | --- |
| `core` | Prayer windows, the log, the streak, waiting prayers and which alarm comes next. Plain Kotlin, no Android. |
| `app` | Screens (Jetpack Compose), storage, alarms, the adhan and the qibla. |

## Main files in `app`

| File | Role |
| --- | --- |
| `Store.kt` | The one source of state. Settings are in `SharedPreferences`, prayers in the file `prayers.log`. |
| `MainActivity.kt` | Navigation between screens. |
| `PrayScreens.kt`, `OtherScreens.kt`, `WelcomeScreen.kt` | The screens. |
| `Reminders.kt` | Sets one exact alarm for the next event, and shows notifications. |
| `Adhan.kt`, `AdhanActivity.kt` | Plays the adhan in a foreground service, with a page over the lock screen. |
| `AdhanSettings.kt`, `Recording.kt` | Choosing what each prayer does and which recording plays. |
| `PrayerCopy.kt` | Saving the prayers to a file, and restoring them. |
| `Ui.kt`, `Motion.kt`, `Text.kt` | Colours, shared components, animation, and formatting for each language. |

## From alarm to adhan

1. `Reminders.schedule` asks `Tracker.nextAlarm` for the next event and sets one alarm.
2. The alarm reaches `ReminderReceiver`. If the prayer is still open, it starts `AdhanService` or shows a notification.
3. On silent, on Do Not Disturb or in a call, the notification is used instead of the adhan.
4. The next alarm is set. A restart, an update or a clock change sets it again.

## Rules worth keeping

- No internet permission.
- The application ID stays `com.hafizu.app`. Changing it makes a different app, and people lose their record.
- The format of `prayers.log` must stay readable by newer versions.

## Tests

`CoreTest` covers the rules. `FirstRunTest` and `AdhanTest` run whole flows on several Android versions. `ScreensTest`
draws every screen; the pictures are for looking at and are not compared automatically.
