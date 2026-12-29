# Hafizu

*Hafizu* (حافظوا) is the first word of Quran 2:238: “Guard the prayers”.

[![Build](https://github.com/CH4R4F/Hafizu/actions/workflows/build.yml/badge.svg?branch=develop)](https://github.com/CH4R4F/Hafizu/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/CH4R4F/Hafizu)](https://github.com/CH4R4F/Hafizu/releases/latest)
[![Licence: MIT](https://img.shields.io/badge/licence-MIT-0E4B3C)](LICENSE)

A free, open source Android app that helps Muslims build and keep the habit of salat.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Today: the current prayer inside an arch">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="The adhan over the lock screen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="The streak">
  <img src="fastlane/metadata/android/ar/images/phoneScreenshots/1.png" width="24%" alt="Today in Arabic">
</p>

- **One tap** to record a prayer. Nothing to plan, and no place or time to set.
- **A streak that never resets.** A missed prayer waits to be made up, and the count carries on.
- **One at a time** after many missed prayers: only the next one is shown, and the full count has its own page.
- **Eight languages:** English, Arabic, Urdu, Turkish, French, Indonesian, Malay and Bengali.
- **Ayat and hadith** in Arabic, with a translation and source.
- **Adhan** at prayer time, with the app closed and over the lock screen. Adhan, notification or nothing for each prayer, a separate adhan for Fajr, and your own audio file if you prefer. Stop it with one tap or a volume button.
- **Reminders** when a prayer begins and 30 minutes before it ends, if it is still open.
- **Works offline.** No account, ads or analytics. Prayers and location are kept on the phone. The prayer log is
  included in the phone's encrypted Google backup when that is turned on; the location is not.

## Get it

Download the APK from the [latest release](https://github.com/CH4R4F/Hafizu/releases/latest). It needs Android 8 or newer.

## Build it

You need JDK 17 or newer and the Android SDK (platform 36).

```
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :core:test :app:testDebugUnitTest
./gradlew :app:recordRoborazziDebug # draws every screen into app/build/screens
```

## Take part

Code, translations and corrections are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md). `develop` holds the next
version, and `main` always holds the released one.

| Read | For |
| --- | --- |
| [Architecture](docs/ARCHITECTURE.md) | How the code is arranged |
| [Translating](docs/TRANSLATING.md) | Fixing or adding a language |
| [Releasing](docs/RELEASING.md) | Versions, signing and Google Play |
| [Changelog](CHANGELOG.md) | What changed in each version |
| [Privacy](PRIVACY.md) | What the app stores |
| [Security](SECURITY.md) | Reporting a problem privately |
| [Code of conduct](CODE_OF_CONDUCT.md) | How we treat each other |

## Sources

- Prayer times and qibla: [adhan-java](https://github.com/batoulapps/adhan-java)
- Quran text and translations: [quran-json](https://www.npmjs.com/package/quran-json); Malay (Abdullah Muhammad Basmeih)
  from [quran-api](https://github.com/fawazahmed0/quran-api)
- Hadith: [hadith-api](https://github.com/fawazahmed0/hadith-api)
- Adhan: famous muezzins from AlAdhan.com, Aaqib Azeez (CC0 1.0), and Islamic Center Malmö for Fajr (CC BY 3.0, shortened). Terms in `docs/licenses/adhan.md`; the files from AlAdhan are not under an open licence
- Fonts: Readex Pro and Amiri Quran, under the SIL Open Font License (`docs/licenses`)

## Licence

[MIT](LICENSE) for the code. Recordings, fonts and texts keep their own terms: see [NOTICE.md](NOTICE.md).
