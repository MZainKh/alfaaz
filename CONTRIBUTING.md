# Contributing to Alfaaz

Thanks for helping. This guide covers how changes reach `main`. The [README](README.md) covers what the
app does and how to build and run it. Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md);
report security problems as [SECURITY.md](SECURITY.md) describes, not in a public issue.

## Access

- **Collaborators** have write access: push your branches to this repository directly, no fork needed.
- **Everyone else:** fork the repository and open a pull request from your fork.
- `main` is protected. Nobody pushes to it directly; every change goes through a pull request that passes
  `checks` and is approved by a reviewer (see [How a change gets in](#how-a-change-gets-in)).

## Your first contribution

1. **Fork** the repository on GitHub, then clone your fork and add this one as `upstream`:
   ```bash
   git clone https://github.com/<you>/alfaaz.git && cd alfaaz
   git remote add upstream https://github.com/MZainKh/alfaaz.git
   ```
2. **Set up** as in [Setting up](#setting-up): JDK 17, the Android SDK, then
   `./gradlew testDebugUnitTest assembleDebug`. The first run downloads Android runtime files of several
   hundred megabytes.
3. **Find something to do.** Issues labelled
   [good first issue](https://github.com/MZainKh/alfaaz/labels/good%20first%20issue) or
   [help wanted](https://github.com/MZainKh/alfaaz/labels/help%20wanted) are good places to start. For anything
   larger, open an issue first so we can agree on the approach before you spend time on it.
4. **Keep your fork current** before you branch: `git fetch upstream && git switch -c fix/my-change upstream/main`.
5. **Open the pull request** from your fork's branch into `MZainKh/alfaaz` `main`. GitHub holds the
   `checks` run of a first-time contributor until the maintainer approves it, so it may show as waiting for a
   while.

## How a change gets in

1. **Pick or open an issue.** Say in the issue that you are working on it, so work isn't duplicated.
2. **Branch from the latest `main`.** Name it after the kind of change, for example `design/app-icon`,
   `feat/…`, `fix/…` or `docs/…`.
3. **Commit** with [Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`, `docs:`,
   `test:`, `refactor:`, `chore:`, optionally with a scope, as in `feat(ui): …`.
4. **Check locally** before you push:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
5. **Open a pull request** into `main`. Link the issue (`Closes #12`), say what changed and how you
   tested it, and add screenshots for anything visible.
6. **The `checks` run must pass.** It runs the unit tests, lint, and the debug and release builds. CodeQL and
   the workflow audit run too and report what they find, but only `checks` blocks a merge.
7. **A reviewer approves, then the maintainer merges.** The approval must come from someone with write access
   other than the author. New commits pushed after an approval need a fresh one. If `main` has moved on since
   you branched, update your branch (GitHub's **Update branch** button, or a rebase) before it can merge.

Leave `versionCode`, `versionName` and release tags as they are: the maintainer sets them for each release.

## Releases (maintainer)

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` in the last pull request of the release.
2. After it merges, tag that commit on `main` and push the tag:
   ```bash
   git tag -a v1.2.3 -m "v1.2.3" && git push origin v1.2.3
   ```
   Only repository admins can push tags. A `v1.2.3-rc.1` tag makes a pre-release instead.
3. Approve the waiting **release** deployment in the Actions tab. The [release workflow](.github/workflows/release.yml)
   first builds the unsigned APK and runs the tests, with no secrets available. A separate job in the
   `release` environment then signs it with `apksigner`, with no Gradle or project code running beside the
   key, and checks the certificate against the `RELEASE_CERT_SHA256` variable. GitHub attests the build and
   publishes the release with the APK and its SHA-256. Published releases can't be changed, so a mistake needs
   a new version.

## Setting up

Follow [Requirements](README.md#requirements) and [Build](README.md#build) in the README. To try your build:

- **Phone:** [Run your own build on a phone](README.md#run-your-own-build-on-a-phone). It installs as
  *Alfaaz dev* (`io.github.mzainkh.alfaaz.debug`), beside the published app. Debug builds have a demo mode in Settings with
  placeholder songs, so you don't need a music app.
- **Car:** [Test in the car simulator](README.md#test-in-the-car-simulator-desktop-head-unit). Android Auto
  caches app icons, so reconnect the simulator after reinstalling before you judge an icon change.

## What may be committed

- **No lyrics.** Tests and fixtures use invented lines; real lyrics are copyrighted.
- **No secrets or personal files:** keystores (`*.jks`, `*.keystore`), `local.properties`, API keys,
  listening history.
- **Your own work, or work under a compatible licence.** Apache-2.0, MIT, BSD, the SIL Open Font License
  and CC0 are fine. Put the licence text of any third-party asset or library in
  `app/src/main/assets/licenses/`.
- **No other brands' logos or look-alikes:** Spotify, YouTube Music, Google, Android Auto and so on.

## Licence

By contributing, you agree that your contribution is licensed under the project's
[Apache-2.0 licence](LICENSE).
