# Contributing to Dlora

Thanks for helping make Dlora better! Bug reports, ideas, translations, docs and code are all welcome.
Dlora is created and maintained by **Amit Kumar** ([@Amitk2108](https://github.com/Amitk2108)).

## Ground rules

- **Original work only.** Don't copy code, images, icons, texts or layouts from 1DM, ADM, IDM or any other
  proprietary app, and don't decompile one to "see how it does it". Describe the behaviour you want in your own
  words and build it fresh. Code from open-source projects is fine when its licence allows it (GPL-3.0
  compatible) and it is credited in [NOTICE](NOTICE).
- **Free for everyone.** No paywalls, ads, analytics or tracking. No Google Play services or Firebase.
- **No secrets.** Never commit `keystore.properties`, `local.properties`, `*.jks` or any login. They are
  git-ignored; keep it that way.
- **Respect sites and the law.** No features that break DRM or bypass paywalls, and no built-in torrent or
  streaming sites.
- **Google Play rules.** The `play` flavour must stay within Google Play's policies (no self-update, no
  donations, no YouTube). Features that Play doesn't allow go in the `full` flavour only (see `PlayRules.kt`).

## Getting set up

1. Install **JDK 17** and **Android Studio** (or the Android SDK with platform 37.1).
2. Fork the repo and clone your fork:
   ```bash
   git clone https://github.com/<you>/dlora.git
   cd dlora
   ```
3. Build and install the debug app on a phone or emulator:
   ```bash
   ./gradlew :app:installFullDebug
   ```

## How the code is organised

- `engine/` is plain Kotlin with no Android code: the multi-part HTTP downloader, HLS/DASH parsers and file
  naming. Put download logic here and test it with `MockWebServer` (`./gradlew :engine:test`).
- `app/` holds everything Android: `download/` (queue, service, notifications), `data/` (Room and settings),
  `capture/` (links from other apps), `stream/`, `torrent/`, `web/` (the browser's Dlora side) and `ui/`
  (Compose screens).
- `browser/` is the built-in browser, based on Lightning Browser (MPL-2.0). Keep the licence header in its
  files; mark Dlora's changes with a `Dlora:` comment.
- User-visible text goes in `app/src/main/res/values/strings.xml` so it can be translated.

## Making a change

1. Create a branch: `git checkout -b fix/pause-on-wifi-loss`.
2. **Write a test first**, then the code. JVM tests live in `engine/src/test` and `app/src/test`.
3. Keep the style of the file you touch: Kotlin, Compose, short functions, comments that say *why*.
4. Commit with a clear message, for example `fix(engine): resume when the server drops Range on retry`.
5. Do the testing below, then open a pull request and fill in its checklist.

## Testing before a pull request (required)

Dlora runs on thousands of different phones, and one bad change can break downloads people care about. Every
pull request needs:

1. **A real run.** Try every screen your change touches on a phone or emulator, in light **and** dark theme,
   and attach a screenshot.
2. **Edge cases.** At least the ones your code meets:
   - an **empty** list (no downloads, no torrents, no history);
   - **no network**, and the network dropping mid-download;
   - a server **without resume** (no `Range` support) and one that limits connections (429/503);
   - **pause and resume**, and a restart of the app while downloading;
   - a **huge** file (several GB) and a tiny one;
   - **Android 7** (API 24/25) when you touch files, storage, notifications or dates;
   - rotation, and **Back** from your screen.
   Any `first()`, `[index]` or `lastIndex` must handle an empty list.
3. **A test for your change**, including its empty or edge case.
4. **The checks**, listed in the pull request:
   ```bash
   ./gradlew :engine:test :app:testFullDebugUnitTest
   ./gradlew :app:assembleFullDebug :app:assemblePlayDebug
   ```
5. **Risky changes behind a setting.** Changes to the download engine, threading or storage go behind a
   setting that is off by default, so they can be tried without affecting everyone.
6. **Small and focused.** One topic per pull request, so it can be reviewed and tested properly.

## Translations

Dlora is in 13 languages; 12 of them were machine-translated and need native speakers. To improve one, edit
`app/src/main/res/values-<language>/strings.xml` (and the matching file in `browser/src/main/res/`). Keep
placeholders such as `%1$s` and `%d`, and keep product names (Dlora, GitHub, HLS, DASH) unchanged. To add a
language, copy `values/strings.xml` into a new `values-<code>` folder and translate it.

## Reporting bugs

Open an [issue](https://github.com/Amitk2108/dlora/issues/new/choose) with your Dlora version (*Settings →
About*), your phone and Android version, what you did and what happened, and the site you downloaded from if
you can share it. **Hide private links, cookies and logins.** Questions and ideas go to
[Discussions](https://github.com/Amitk2108/dlora/discussions).

## Licence

By contributing you agree that your work is released under the project's licence, the **GNU General Public
License v3.0** (see [LICENSE](LICENSE)).
