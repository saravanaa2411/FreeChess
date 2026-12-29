# AGENTS.md

Read `CHESS_APP_SPEC.md` first. It is the source of truth for scope and milestones.

## Project
Free, offline, open-source Android chess teacher (beginner to master). GPLv3. No network permission, no accounts, no analytics, no ads.

App name: KuttyKnight. applicationId: `io.github.saravanaa2411.kuttyknight`.

## Stack
- Kotlin, Jetpack Compose, Material 3
- minSdk 24, targetSdk latest
- Stockfish via UCI, running on-device
- chesslib (or similar) for rules, FEN, PGN. Never write our own move generator.
- Room for storage, DataStore for settings
- Coroutines and Flow for async work

## Toolchain (M0)
Checked 2026-12-11 against the official Gradle, Android, Kotlin and Compose pages.

- JDK 17
- Gradle 9.6.1
- Android Gradle plugin (AGP) 9.4.1
- Kotlin 2.5.0 (same version for the Compose compiler plugin)
- Compose BOM 2026.12.00
- compileSdk 37.1 (`compileSdk { version = release(37) { minorApiLevel = 1 } }`), targetSdk 37, minSdk 24
- Compose 1.13.1 needs compileSdk 37.1 or higher. Platform `android-37.1` must be installed

AGP 9 has built-in Kotlin. Do not apply `kotlin-android` and the AGP Kotlin support together.

## Module rules
- `core-chess`: pure Kotlin, no Android imports
- `core-engine`: Stockfish process and UCI parser, exposes suspend/Flow API only
- `core-data`: Room, repositories, settings, bundled data files
- `ui-theme`: themes and accessibility. No chess logic
- `ui-board`: the shared chess UI (draw, input, highlights, promotion picker, move strip, arrows). Depends on `core-chess` and `ui-theme` only
- `feature-*`: may depend on `core-*`, `ui-board` and `ui-theme`, never on other `feature-*`
- Current modules: `feature-play`, `feature-review`. Planned: `feature-puzzles`, `feature-openings`, `feature-learn`, `feature-commentary` (see `CHESS_APP_SPEC.md` section 4)
- No `feature-bots` module: bot data is in `core-data`, bot strength logic is in `core-engine`, bot UI is in `feature-play`
- Shared code goes to `core-*` or `ui-*` before it is copied into a second feature
- Content (bots, puzzles, openings, lessons) lives in data files (JSON/PGN), not in code

## Code style
- Small files, small functions, clear names
- No God classes. One responsibility per class
- UI state in ViewModels, exposed as StateFlow. Composables stay stateless where possible
- No blocking calls on the main thread. Engine work is always on a background dispatcher
- Prefer simple code over clever code. This project must run on low-end phones

## Workflow (every task)
1. Make a short plan (3-6 lines) before editing
2. Change only files related to the task. No unrelated refactors
3. Build: `./gradlew assembleDebug`
4. Test: `./gradlew test`
5. Fix failures before finishing
6. End with a summary: files changed, what works, what is left, any risks

## Rules
- Do not add dependencies without saying why and checking the license (must be GPLv3-compatible)
- Do not add the INTERNET permission
- Do not copy content, art, names, or text from Chess.com or other commercial products
- Do not commit keystores, secrets, or large binaries without asking
- Add every new dependency or dataset to `THIRD_PARTY.md` with its license
- Record the exact Stockfish version (tag or commit hash) and the source link in `THIRD_PARTY.md`
- If a task is unclear or too large, split it and do the first part only
- If the same error happens twice, stop and report the exact error instead of guessing

## Definition of done
- Builds and tests pass
- Works on emulator, and the engine shuts down cleanly when the app exits
- No UI freezes
- Change summary written
