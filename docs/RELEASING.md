# Releasing

`main` is production. When a version that has no release yet reaches `main`, the **Release** workflow tests it, creates
the tag `vX.Y.Z` and publishes a GitHub release with the text from `CHANGELOG.md`.

## Steps

1. From `develop`: `git switch -c release/1.1.0`
2. In `app/build.gradle.kts`, set `versionName`, and raise `versionCode` by one. Google Play refuses a repeated number.
3. In `CHANGELOG.md`, move **Unreleased** into `## [1.1.0] - YYYY-MM-DD` and add its link at the bottom.
4. Add `fastlane/metadata/android/<language>/changelogs/<versionCode>.txt`, at most 500 characters.
5. Open a pull request into `main`. Merge it with a **merge commit**, not a squash.
6. Merge `main` back into `develop`.

Versions: a fix is `1.0.1`, a feature is `1.1.0`, a change that breaks something for people is `2.0.0`. A `hotfix/…`
branch starts from `main` and follows the same steps.

## The release key

Until a private key is set up, releases contain only an APK signed with the public test key, with `test-key` in its name.
Anyone can sign with that key, so it must not be used for Google Play or for wide sharing.

1. Create the key on your own computer:

   ```
   keytool -genkeypair -v -keystore hafizu-release.jks -alias hafizu -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Keep the file and password in two safe places. Never commit them or send them to anyone.
3. In the repository's **Settings → Secrets and variables → Actions**, add:

   | Secret | Value |
   | --- | --- |
   | `HAFIZU_KEYSTORE_BASE64` | The output of `base64 -w0 hafizu-release.jks` (on a Mac: `base64 -i hafizu-release.jks`) |
   | `HAFIZU_KEYSTORE_PASSWORD` | The keystore password |
   | `HAFIZU_KEY_ALIAS` | `hafizu` |
   | `HAFIZU_KEY_PASSWORD` | The key password |

The next release then contains a signed APK, and an AAB for Google Play. Android will not install it over a build made
with the test key: that build has to be uninstalled first, which deletes the prayers recorded in it. Save a copy in Settings before that, and
restore it afterwards.

## Google Play

Rules change, so check each point in Play Console.

- **App ID.** `com.hafizu.app` can never change after the first upload.
- **Listing.** Text, icon, feature graphic and screenshots are in `fastlane/metadata/android`.
- **Privacy policy.** `https://github.com/CH4R4F/Hafizu/blob/main/PRIVACY.md`
- **Data safety.** Nothing is collected or shared. Location is used on the phone only.
- **Declarations.** Exact alarms (`USE_EXACT_ALARM`), the full-screen page (`USE_FULL_SCREEN_INTENT`) and background
  playback (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`). The reason for all three is the adhan at prayer time.
- **Testing.** New personal developer accounts must run a closed test before they can publish.
- **Recordings.** Read [licenses/adhan.md](licenses/adhan.md) first. AlAdhan.com's permission is not a licence from the
  muezzins, and Google may ask for proof.

## Content to review

- [ ] A scholar has checked the ayat and hadith excerpts, their translations and the wording about make-up prayers.
- [ ] Native speakers have checked each language.
- [ ] The adhan has been tested on real phones, locked and unlocked.
