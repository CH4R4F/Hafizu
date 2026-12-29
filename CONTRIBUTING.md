# Contributing to Hafizu

Thank you for helping. Code, translations, corrections and bug reports are all welcome.

## What Hafizu is for

It helps people keep the habit of salat, gently. Before proposing a feature, check that it fits:

- The streak never resets, and nothing shames anyone for a missed prayer.
- One tap records a prayer. Nothing has to be planned.
- It works offline, with no account, ads or tracking. Pull requests that add the internet permission are not accepted.
- Every ayah, hadith and ruling needs a source. Quran text is never typed by hand.

For anything larger than a small fix, open an issue first so nobody's work is wasted.

## Branches

| Branch | Purpose |
| --- | --- |
| `main` | Production. Every merge is a released version. |
| `develop` | The next version. Pull requests go here. |
| `feature/…`, `fix/…`, `docs/…` | Your work, started from `develop`. |
| `release/x.y.z` | Prepares a version, then goes to `main`. |
| `hotfix/x.y.z` | An urgent fix, started from `main`. |

```
git switch develop && git pull
git switch -c feature/short-name
# work, commit, push, then open a pull request into develop
```

## Before you open a pull request

```
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
```

- Add a test for new behaviour, and one that fails without your fix for a bug.
- If a screen changed, run `./gradlew :app:recordRoborazziDebug` and add its picture from `app/build/screens`. Check
  Arabic too, because the layout is mirrored.
- New text goes in all eight languages ([docs/TRANSLATING.md](docs/TRANSLATING.md)). If you do not speak one, say so in
  the pull request.
- Add a line under **Unreleased** in [CHANGELOG.md](CHANGELOG.md), written for the people who use the app.
- New sounds, fonts or texts need a licence that allows them. Record it in [NOTICE.md](NOTICE.md).

Write commit messages that say what changes for people: "Stop the adhan with a volume button", not "Update service".

By contributing, you agree that your work is under the [MIT licence](LICENSE). Please follow the
[code of conduct](CODE_OF_CONDUCT.md).

Maintainers: see [docs/RELEASING.md](docs/RELEASING.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
