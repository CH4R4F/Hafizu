# Hafizu

*Hafizu* (حافظوا) is the first word of Quran 2:238: “Guard the prayers”.

An Android app that helps Muslims build and keep the habit of salat.

- **One tap** to record a prayer. Nothing to plan, and no place or time to set.
- **A streak that never resets.** A missed prayer waits to be made up, and the count carries on.
- **One at a time** after many missed prayers: only the next one is shown, and the full count has its own page.
- **Eight languages:** English, Arabic, Urdu, Turkish, French, Indonesian, Malay and Bengali.
- **Ayat and hadith** in Arabic, with a translation and source.
- **Adhan** at prayer time, with the app closed and over the lock screen. Adhan, notification or nothing for each prayer, a separate adhan for Fajr, and your own audio file if you prefer. Stop it with one tap or a volume button.
- **Reminders** when a prayer begins and 30 minutes before it ends, if it is still open.
- **Works offline.** No account, ads or analytics. Prayers and location are kept on the phone. The prayer log is
  included in the phone's encrypted Google backup when that is turned on; the location is not.

## Try it

Every push to `main` builds an APK. Open **Actions**, choose the latest **Build** run and download `hafizu-debug-apk`.

## Build it

You need JDK 17 or newer and the Android SDK (platform 36).

```
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :core:test :app:testDebugUnitTest
./gradlew :app:recordRoborazziDebug # draws every screen into app/build/screens
```

## How it is arranged

| Where | What |
|---|---|
| `core` | Prayer windows, the log, the streak, waiting prayers and which reminder comes next. Plain Kotlin, fully tested. |
| `app` | Screens (Jetpack Compose), storage, notifications, qibla. |
| `app/src/main/res/raw/quotes.json` | The ayat and hadith. |

`app/debug.keystore` is a throwaway key for test builds, so that a new build can update an older one. A store release
needs its own key, which must never be committed.

## Before a public release

- A scholar should review the ayat and hadith excerpts, their translations and the wording about make-up prayers.
- Native speakers should review the app's text in each language.
- Google Play asks apps that fill the lock screen to declare it (`USE_FULL_SCREEN_INTENT`), and to declare the media playback service. Without approval, people allow the screen themselves from the adhan settings.

## Sources

- Prayer times and qibla: [adhan-java](https://github.com/batoulapps/adhan-java)
- Quran text and translations: [quran-json](https://www.npmjs.com/package/quran-json); Malay (Abdullah Muhammad Basmeih)
  from [quran-api](https://github.com/fawazahmed0/quran-api)
- Hadith: [hadith-api](https://github.com/fawazahmed0/hadith-api)
- Adhan: famous muezzins from AlAdhan.com, Aaqib Azeez (CC0 1.0), and Islamic Center Malmö for Fajr (CC BY 3.0, shortened). Terms in `docs/licenses/adhan.md`; the files from AlAdhan are not under an open licence
- Fonts: Readex Pro and Amiri Quran, under the SIL Open Font License (`docs/licenses`)
