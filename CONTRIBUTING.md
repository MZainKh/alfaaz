# Contributing to Alfaaz

Thanks for helping. This guide covers how changes reach `main`. The [README](README.md) covers what the
app does and how to build and run it.

## Access

- **Collaborators** have write access: push your branches to this repository directly, no fork needed.
- **Everyone else:** fork the repository and open a pull request from your fork.
- `main` is protected. Nobody pushes to it directly; every change goes through a pull request that passes
  `checks` and is approved by the maintainer.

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
6. **The `checks` run must pass.** It runs the unit tests, lint, and the debug and release builds.
7. **The maintainer reviews and merges.** A pull request needs the maintainer's approval before it can
   merge, and pushing new commits after an approval asks for a fresh one.

Versions (`versionCode`, `versionName`) and release tags are set by the maintainer when merging, so leave
them unchanged in your pull request.

## Setting up

Follow [Requirements](README.md#requirements) and [Build](README.md#build) in the README. To try your build:

- **Phone:** [Run on a phone](README.md#run-on-a-phone). Debug builds have a demo mode in Settings with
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
