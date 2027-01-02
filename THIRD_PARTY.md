# Third-party software and data

This project is licensed under GPLv3. Every dependency below must have a
GPLv3-compatible license.

| Name | Version | License | Source | Use |
|---|---|---|---|---|
| Kotlin | 2.5.0 | Apache-2.0 | https://github.com/JetBrains/kotlin | Language and standard library |
| Jetpack Compose BOM | 2026.12.00 | Apache-2.0 | https://developer.android.com/jetpack/compose | UI toolkit (ui, foundation, material3) |
| Jetpack Compose Material 3 | 1.5.0 (from BOM) | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-material3 | Design system |
| Jetpack Compose UI tooling and tooling-preview | from BOM 2026.12.00 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-ui | `@Preview` of the pieces in `ui-board` and the preview tooling in debug builds of `app`. Build and development only, not shipped in a release APK |
| AndroidX Activity Compose | 1.13.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/activity | `ComponentActivity`, `setContent`, and the system file picker and share sheet in `app`, `feature-play` and `feature-review` |
| Android Gradle Plugin | 9.4.1 | Apache-2.0 | https://developer.android.com/build | Build tool. Not shipped in the APK |
| Gradle | 9.6.1 | Apache-2.0 | https://gradle.org | Build tool. Not shipped in the APK |
| Stockfish | 19 (tag `sf_19`, commit `edb0d9db`) | GPLv3 | https://github.com/official-stockfish/Stockfish/tree/sf_19 | Chess engine. Shipped in the APK as `libstockfish.so` for arm64-v8a, armeabi-v7a and x86_64. Built from source with the Android NDK |
| kotlinx.coroutines | 1.11.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines | Coroutines and Flow for the engine API, `feature-play` and `feature-review` |
| kotlinx.coroutines test | 1.11.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines | Test helpers for `core-engine`, `feature-play` and `feature-review`. Test only, not shipped in the APK |
| chesslib | 1.3.7 | Apache-2.0 | https://github.com/bhlangonijr/chesslib | Chess rules, move generation, FEN and PGN in `core-chess`. Published on JitPack only |
| Apache Commons Lang 3 | 3.18.0 | Apache-2.0 | https://commons.apache.org/proper/commons-lang/ | Helper library that chesslib needs (string utilities) |
| kotlin-test | 2.5.0 | Apache-2.0 | https://github.com/JetBrains/kotlin | Test helpers for `core-engine` and `core-chess`. Test only, not shipped in the APK. The fake engine is a Gradle test fixture of `core-engine`, so the tests of `feature-play`, `feature-review` and `app` use the same one |
| JUnit 4 | 4.13.2 | EPL-1.0 | https://github.com/junit-team/junit4 | Test runner for the unit tests of `app`, `core-chess`, `core-engine`, `core-data`, `ui-board`, `feature-play` and `feature-review`. Test only, not shipped in the APK |
| Gradle test fixtures | Gradle 9.6.1 | Apache-2.0 | https://docs.gradle.org/current/userguide/java_testing.html#sec:java_test_fixtures | Shares `FakeEngineProcess` from `core-engine` with the tests of `feature-play`, `feature-review` and `app`. Build tool, not shipped in the APK |
| Room runtime | 2.8.5 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/room | Local database for saved games and game reviews in `core-data`. The schema of each version is in `core-data/schemas` |
| Room compiler | 2.8.5 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/room | Generates the Room code at build time (KSP). Build tool, not shipped in the APK |
| Kotlin Symbol Processing (KSP) | 2.3.15 | Apache-2.0 | https://github.com/google/ksp | Runs the Room compiler in `core-data`. Build tool, not shipped in the APK. Works with Kotlin 2.5.0 and AGP 9.4.1 |
| AndroidX DataStore (Preferences) | 1.3.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/datastore | Settings storage (mode, sound, volume, vibration, hints, bot chat, text size, board coordinates) in `core-data`. Kept on the phone |
| AndroidX Lifecycle Process | 2.11.1 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/lifecycle | Stops the engine when the whole app goes to the background, and starts it again on return (app module) |
| Chess pieces (`cburnett` set) | snapshot of commit `5b44d719ec5913dd62aa965f4b8d21e60a00c2c1` of `lichess-org/lila`, folder `public/piece/cburnett` | GPL-2.0-or-later (original author Colin M.L. Burnett; also offered under GFDL 1.2+, CC BY-SA 3.0 and BSD-3-Clause on Wikimedia Commons) | https://github.com/lichess-org/lila/tree/5b44d719ec5913dd62aa965f4b8d21e60a00c2c1/public/piece/cburnett and https://commons.wikimedia.org/wiki/File:Chess_klt45.svg (license check 2027-01-02: lila `COPYING.md` lists `public/piece/cburnett` as GPLv2+; the Wikimedia Commons file page says GPLv2 or later, and the author lets you select the license) | One Staunton-style vector set for all 12 pieces, used for both colors with theme fill and outline. The original SVG files are in `design/pieces/cburnett/`. `tools/make-pieces.py` reads them and writes the paths to `ui-board/.../PieceVectors.kt`; no bitmap textures. GPLv2-or-later combines with this project's GPLv3 license |
| Nunito font | variable font `Nunito[wght].ttf` (snapshot of `googlefonts/nunito` main on 2027-01-02) | SIL OFL 1.1 | https://github.com/googlefonts/nunito (license check 2027-01-02: `OFL.txt` in the repository says "SIL Open Font License, Version 1.1"; the font file was downloaded from `fonts/variable/Nunito[wght].ttf`; the license text is kept in `design/fonts/Nunito-OFL.txt`) | The rounded text font of Kids mode, bundled as `ui-theme/src/main/res/font/nunito.ttf`. Adult mode uses the plain system font. Nunito has no Tamil letters, so the phone's system font draws Tamil text through the normal font fallback. OFL 1.1 is compatible with this project's GPLv3 license |
| Game sounds | 1 | CC0-1.0 (made for this project) | Made by `tools/make-sounds.py` in this repository | Six short sounds for a move, a capture, check, castling, a promotion and the end of a game, in `feature-play/src/main/res/raw` as OGG Vorbis. No other source, so no other license |
| Bot data (`bots.json`) | 1 | GPLv3 (original data of this project) | `core-data/src/main/assets/bots.json` in this repository | Bot ids, names, bios, styles, levels, opening lines and the explicit `noBook` flag. Written for this project; no names, bios or art copied from Chess.com or another product |
| Bot messages (`bot_messages.json`) | 1 | GPLv3 (original text of this project) | `core-data/src/main/assets/bot_messages.json` in this repository | Short original reaction lines for every bot and a default fallback, in friendly and plain English. Written for this project |
| Bot avatars | 1 | GPLv3 (original vectors in code) | `feature-play/src/main/kotlin/.../feature/play/BotAvatar.kt` and `core-data/src/main/kotlin/.../bot/BotAvatars.kt` in this repository | Simple original vector shapes and colors drawn with Compose Canvas, one per bot. No image files and no third-party art. These replaced the earlier Unicode emoji characters, which were rendered by the phone's emoji font and were not project-owned art |
| Review golden data (`review_golden.txt`, `review_golden_long.txt`) | 1 | GPLv3 (original test data, recorded Stockfish 19 output) | `feature-review/src/test/resources` in this repository | Recorded UCI output of Stockfish 19 for the review label and accuracy tests (one Scholar's mate game and one longer game). Test only, not shipped in the APK |
| Robolectric | 4.18.1 | Apache-2.0 | https://github.com/robolectric/robolectric | Runs the in-memory Room database tests of `core-data` on the JVM. Test only, not shipped in the APK |
| Robolectric Android runtime jar | `android-all-instrumented:16-robolectric-13921718-2-i7` | Apache-2.0 | https://github.com/robolectric/robolectric | The Android runtime that Robolectric loads for the `core-data` tests. Downloaded to the Gradle build folder for the tests. Test only, not shipped in the APK |
| AndroidX Test core | 1.7.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/test | Gives the Robolectric tests an application context. Test only, not shipped in the APK |
| Lichess puzzle data (`puzzles.db`) | snapshot from 2026-12-15 (`lichess_db_puzzle.csv`, download of `lichess_db_puzzle.csv.zst` from https://database.lichess.org/, page says last updated 2026-12-02) | CC0-1.0 (public domain dedication) | https://database.lichess.org/ (license check 2026-12-29: "Database exports are released under the Creative Commons CC0 license.") | Trimmed set of about 20,000 puzzles in `core-data/src/main/assets/puzzles.db`, selected by `tools/make-puzzles.py`. The script uses python-chess (GPL-3.0) on the build computer only; it is not in the app. The raw CSV is git-ignored and not committed |
| Lichess opening data (`openings.txt`) | snapshot of commit `468fab651fdf9d85683f1536b60a90c069b45c32` (2026-12-29) of `lichess-org/chess-openings`, files `a.tsv` to `e.tsv` | CC0-1.0 (public domain dedication) | https://github.com/lichess-org/chess-openings (license check 2026-12-30: README copyright note says the data set is in the public domain and, insofar as it qualifies, is released under CC0; `COPYING.txt` is the CC0 1.0 Universal text) | 3,865 positions with ECO code and English opening name in `core-data/src/main/assets/openings.txt`, made by `tools/make-openings.py`. Position key: board, side to move, castling, and en passant only when a legal en passant capture is possible. The script uses python-chess (GPL-3.0) on the build computer only; it is not in the app. The raw TSV files are git-ignored. Test fixture `core-data/src/test/resources/openings_lines.tsv` is test only and not in the APK. The trainer asset `core-data/src/main/assets/opening_lines.tsv` has 8 short lines with opening names from this dataset and original one-sentence notes written for KuttyKnight. The line moves were checked against `openings.txt` in `OpeningLinesTest`; no text was copied from books or websites |

## Stockfish details

- Source: official repository, tag `sf_19`, commit `edb0d9db`, released 5 September 2026.
- Build: `make build ARCH=armv8|armv7|x86-64 COMP=ndk` with Android NDK r29.
  The script is `tools/build-stockfish.sh`.
- Network file: the NNUE network `nn-1a298aa575a0.nnue` (98,511,183 bytes) is
  compiled into the binary. No separate `.nnue` file is in the APK and no
  network download happens on the phone.
- The Stockfish license text is `Copying.txt` in the Stockfish source. The full
  GPLv3 text is also in `LICENSE` at the root of this repository.

## chesslib details

- Version 1.3.7, tag `1.3.7`, commit `2e9b4e1`, released 30 June 2026.
- License: Apache-2.0 (`LICENSE` in the chesslib repository).
- Maven coordinates: `com.github.bhlangonijr:chesslib:1.3.7`, from `https://jitpack.io`.
- Use: `core-chess` owns the only wrapper. The rest of the app never imports chesslib.
- Known risk: `Board.doMove` checks only that the result is a valid position, not
  that the move is legal. One open issue reports an accepted illegal pawn capture.
  Our wrapper plays only moves that are in `Board.legalMoves()` first, so an
  illegal move is rejected before it reaches the library.

## License check

Apache-2.0 code can be included in a GPLv3 project. Keep the Apache-2.0 notices
and license text with the copied files.
