## What and why

<!-- What does this change, and which issue or discussion is it for? -->

## Testing (required, see CONTRIBUTING.md)

- [ ] Tried every screen this touches on a phone or emulator, in **light and dark** theme: screenshot attached
- [ ] Tried the edge cases this code meets: empty list, no network, a server without resume (no `Range`), a paused
      and resumed download, a huge file, rotation and Back
- [ ] Android 7 (API 24/25) checked, if this touches files, storage, notifications or dates
- [ ] Added a test for this change, including its empty or edge case
- [ ] `./gradlew :engine:test :app:testFullDebugUnitTest` passes
- [ ] Builds both flavours: `./gradlew :app:assembleFullDebug :app:assemblePlayDebug`
- [ ] Risky download-engine, threading or storage change? It's behind a setting that is off by default
- [ ] No new hosts, network calls, permissions, dependencies or build/CI changes (or explained below)

## Screenshots

<!-- Light and dark, for UI changes. Hide private links. -->
