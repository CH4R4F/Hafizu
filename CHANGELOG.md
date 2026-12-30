# Changelog

Every version of Hafizu, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and
versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.2.0] - 2026-12-30

### Added

- A countdown to the next adhan on Today, in hours, minutes and seconds.
- Two Fajr adhans, by Mishary Alafasy and Mansour al-Zahrani.
- Settings has its own tab.

### Changed

- Today and Times say until when the current prayer is on time and that it is qada after that, apart from the countdown.

### Removed

- The Fajr recording made inside the mosque in Malmö.

## [1.1.0] - 2026-12-29

### Added

- Save a copy of your prayers to a file, and restore it on another phone. Restoring adds to what is there and never
  removes a prayer.

### Changed

- The app ID is now `com.hafizu.app`, before the first release on Google Play. Android sees this as a new app, so it does
  not update version 1.0.0 or bring over its prayers. Uninstall 1.0.0 after installing this one, or both will remind you.

## [1.0.0] - 2026-12-29

The first open source release.

### Added

- Record each prayer with one tap, with a streak that never resets. Missed prayers wait to be made up, one at a time.
- The adhan at prayer time, over the lock screen, with eight recordings, a separate one for Fajr, or your own audio file.
- For each prayer: adhan, notification or nothing. A reminder 30 minutes before a prayer ends.
- Prayer times for 58 cities or your location, with several calculation methods, and a qibla compass.
- Ayat and hadith in Arabic, with translations and sources.
- English, Arabic, Urdu, Turkish, French, Indonesian, Malay and Bengali.
- Works offline, with no account, ads or analytics.
- Project files for contributors, automatic releases, and the Google Play listing.

Versions 0.1 to 0.4 were test builds made before the first release.

[Unreleased]: https://github.com/CH4R4F/Hafizu/compare/v1.1.0...develop
[1.1.0]: https://github.com/CH4R4F/Hafizu/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/CH4R4F/Hafizu/releases/tag/v1.0.0
