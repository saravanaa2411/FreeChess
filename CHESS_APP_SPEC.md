# KuttyKnight — Requirements & Roadmap

## 1. Vision
A free, offline, open-source Android app that teaches chess from absolute beginner to master level. Fun for kids and elders alike. No accounts, no servers, no ads, no payments. Distributed via GitHub Releases (APK).

## 2. Principles
1. **Offline-first.** Everything works with no internet. No network permission at all.
2. **Zero running cost.** The engine runs on the phone.
3. **Fun first.** Short lessons, rewards, friendly characters, no punishment for mistakes.
4. **All ages.** Large text, high contrast, color-blind safe, simple navigation.
5. **Light.** Must run on low-end phones (2 GB RAM, Android 7+).
6. **Modular.** Each feature is its own module with a clear interface.
7. **Open source.** GPLv3 (required by Stockfish). Original content only.

## 3. Tech Stack
| Area | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Min SDK | 24 (Android 7.0), target latest |
| Engine | Stockfish (UCI), built with NDK or prebuilt arm64-v8a / armeabi-v7a binaries |
| Chess rules/PGN/FEN | chesslib (Apache 2.0) or equivalent library. Do NOT write own move generator |
| Storage | Room (SQLite) |
| Settings | DataStore |
| DI | Manual or Koin (keep light) |
| Build/CI | Gradle, GitHub Actions (build + sign + attach APK to Release) |
| TTS (later) | Android built-in TextToSpeech |

## 4. Architecture (modules)

The module list matches `settings.gradle.kts`. Each module has one job.
Bots are **not** a separate module: bot data is in `core-data`, bot strength
and style logic is in `core-engine`, and the bot picker and reactions are in
`feature-play`.

### Current modules (in the code)

| Module | Status | What it owns |
|---|---|---|
| `app` | done | App shell, one activity, screen routing, settings wiring |
| `core-chess` | done | Board state, moves, FEN/PGN, game result. Pure Kotlin, no Android deps |
| `core-engine` | done | Stockfish process, UCI parser, coroutine API, bot strength mapping. Interface: `suspend fun bestMove(fen, limits)`, `Flow<EngineInfo> analyze(fen, depth)`, `setStrength(...)` |
| `core-data` | done | Room DB (version 10), settings, repositories, bundled data files (bots, puzzles, openings, opening trainer lines; lessons later) |
| `ui-theme` | started | Kids and Classic themes, text size and contrast settings. No chess logic |
| `ui-board` | done | Shared chess UI: board, tap and drag input, highlights, promotion picker, move strip, arrow overlay. Depends on `core-chess` and `ui-theme` only |
| `feature-play` | done | Play vs bot, clocks, takebacks, hints, sounds, My games, PGN/FEN import and export, bot picker, bot reactions |
| `feature-review` | done in code (M3) | Analysis board, game review, labels, accuracy, graph, key moments, variations |
| `feature-puzzles` | done in code (M4A) | Puzzle trainer, rating, theme filter, hints, streaks, daily puzzle, My mistakes puzzles |
| `feature-openings` | done in code (M4B) | Opening trainer with spaced repetition and the offline opening explorer; opening names are shared from `core-data` through `OpeningBook` |

### Planned modules (one plan per module, same shape: data -> logic -> ViewModel -> screen -> tests -> phone check)

| Module | Milestone | What it will own |
|---|---|---|
| `feature-learn` | M5 | Adventure map, lesson player, mini-games, placement test |
| `feature-commentary` | M7 (later) | Game events to text and speech |

### Module balance rules
- One feature module is one screen family with its ViewModels. Shared code moves to `core-*` or `ui-*` before it is copied into a second feature.
- Features may depend on `core-*`, `ui-board` and `ui-theme` only. Features never depend on each other. The `app` module wires features together.
- Data files go in `core-data`. Text goes in string resources. A feature module holds no large data and no engine binary.
- New behaviour needs tests in the module that owns it. A module is done when its own tests pass and its phone check is listed.
- Known overlap to fix when touched next: PGN/FEN import and export actions exist in both `feature-play` and `feature-review`. Put the shared helpers in `core-data`/`core-chess` first, then use them in both features. Do not add a module for this.

## 5. Milestones and Requirements

### M0 — Project setup
- App name KuttyKnight, applicationId `io.github.saravanaa2411.kuttyknight`.
- Multi-module Gradle project builds and runs on emulator.
- GPLv3 LICENSE, README, CONTRIBUTING, `AGENTS.md` (see section 8).
- GitHub Actions: build debug APK on every push.
- **Done when:** empty app launches; CI is green.

### M1 — Board + play vs Stockfish
- Interactive board: tap-to-move and drag, legal-move dots, last-move highlight, check highlight, promotion picker, flip board.
- All rules: castling, en passant, promotion, draws (stalemate, 50-move, repetition, insufficient material).
- Stockfish runs via UCI in a background coroutine; no UI freezes.
- Build Stockfish for three ABIs: `arm64-v8a` (main phones), `armeabi-v7a` (old phones), and `x86_64` (emulator and x86 tablets).
- Strength control is called **Level**, 1-20. Show the approximate Elo as a label, not as a true rating. Use `UCI_LimitStrength`/`UCI_Elo` (min 1320); below that use Skill Level + move-time limit + randomized weaker move choice.
- Undo/takeback, new game, resign, choose color.
- Save and resume games automatically.

**P1.9 — Arrow overlay and hints**
- `ui-board` draws a generic arrow overlay. Its input is a list of arrows: from square, to square, style, optional label. It holds no game logic.
- Arrows stay correct when the board is flipped, rotated or resized.
- Two styles: "hint" (solid, thicker) and "alternative" (dashed, thinner). Shape and dash carry the meaning as well as color, so color is never the only signal.
- A knight move is drawn as an L-shape, never a straight line through other pieces.
- The screen reader says each arrow, for example "Hint: knight from g1 to f3".
- Play screen Hint button: enabled only when it is the human's turn and the engine is idle. Disabled while thinking and after the game ends.
- First tap highlights the piece to move. A second tap on Hint adds the arrow to the target square.
- The hint search runs at full strength for a short fixed time (about 500 ms) on a background dispatcher. The bot's Level settings come back afterwards, even when the search is cancelled or fails.
- A hint goes away on any move, on undo and on a new game. The screen shows how many hints were used in the game.
- Settings has a Hints on/off switch, stored in DataStore.
- Hints never go into the saved game and never leave the device.

**P1.10 — Basic sounds**
- Sounds for a move, a capture, check, castling, promotion and the end of a game.
- Mute switch, stored in DataStore.
- Use CC0 or self-made sounds only. Record the license and the source in `THIRD_PARTY.md`.

**P1.11 — First launch and Settings**
- On first launch, the app asks for Kids mode or Adult mode. The choice is stored in DataStore.
- Settings screen: mode, sound on/off, hints on/off, and a text size placeholder (the real scaling is M6).
- Kids mode sets these defaults: hints on, free takebacks, friendlier messages, larger pieces.
- Adult mode is calmer and cleaner: hints off by default, no extra messages.
- The full visual themes stay in M6, but every screen must read the mode setting from the start, so M6 only changes how the mode looks.

**P1.12 — piece contrast (outlined pieces)**
- Every piece is drawn from the solid (filled) Unicode glyph set, for both colors, with the U+FE0E text-variation selector so Android keeps the plain text glyph and does not swap in a colored emoji.
- White pieces: white fill with a black outline. Black pieces: near-black fill with a thin light outline, so they stand out on dark squares too.
- The outline is a Compose text stroke pass drawn first, then the fill pass on top, with round joins.
- Outline width is a pure function of the piece size (about 4-6 percent of the size, never below 1 dp), held in one constants table. It follows the Kids piece scale.
- The same drawing is used everywhere a piece appears: board, dragged piece, promotion picker, and any later piece icon.
- Piece fill and outline colors come from the theme, per color, so M6 themes and a high-contrast mode can change them.
- Highlight colors (last move, selected, check) are checked against the outline.

- **Done when:** a full game can be played and finished at several levels; engine is killed cleanly on app exit.

### M2 — Bots with personalities (done, P2.10)
- 15-20 bots from ~400 to 3000 Elo, each with name, avatar, short bio, and playing style.
- Style via engine settings: aggressive/defensive can be approximated with move choice among top MultiPV lines and opening preferences.
- Beginner bots make deliberate "oops" mistakes and react with short messages (cheer, tease, encourage).
- Bots defined in a data file (JSON), so adding bots needs no code.
- **Done when:** user picks a bot, plays, and sees reaction messages.
- **Known limits (M2):**
  - Opening lines have no per-line weights in the data yet; every line has equal weight.
  - A bot can skip its book now and then (10% chance per move) even when a line matches.
  - Mistake detection is a simple one-move check; it does not search deeper.
  - Only levels 1-8 have a mistake profile; strong levels make no deliberate mistakes.
  - Reaction messages exist only in English and are never saved with the game.
  - Avatars are simple original vectors drawn in code; there are no illustration assets yet.
  - Elo labels are approximate, not true ratings. One table in `StrengthLabels` holds every bot and Level label.
  - On-device real-engine timing and the bot smoke test need a phone or emulator run.

### M3 — Review and analysis
- Order: the review (run, labels, accuracy, graph) is the main value. Variations and PGN/FEN import come after the review.
- Reuse, do not rebuild: the sideways move strip from the play screen (with its auto-scroll), the board, the arrow overlay and `UciScores.winProbabilityForWhite`. One win-probability formula only.
- Analysis board: eval bar with a number ("M3" for mate) that follows the board flip, top 3 engine lines, jump to any move. The user can play a "what if" move from any position, with a "Back to game" button, one level of variation.
- Game review: one search per position (N+1 searches for N plies), MultiPV 1. Each search is the best result for its position and, with the side flipped, the after-played-move result for the previous position. Full strength, bot settings restored afterwards, only one engine at a time (stop the play engine first). Cancel when the app goes to the background, keep partial results and resume. One main "Review game" button runs Normal, or Quick on a slow phone from one stored calibration search; a smaller "Deep check" button runs Deep with a time note. Deep is never automatic. Old saved reviews at any speed still open; the deepest saved one is shown.
- Per-move labels: Best, Good, Inaccuracy, Mistake, Blunder, based on win-probability loss. A "best move" arrow after a mistake. Edge cases with tests: mate scores, forced moves (never a mistake), already-decided positions (a small win-probability change is not a mistake), perspective flip on every ply. Golden test: a short real game with recorded engine output as a test resource.
- Labels in string resources: Kids mode uses friendlier names (for example "Oops" for Blunder), Adult mode the standard names.
- Accuracy % for each side, eval graph with a screen reader text description, and a "key moments" list.
- Storage: Room schema version 3 with a migration and a migration test, so existing saved games survive. For every ply store the FEN, played move, best move, scores before and after, and the label, so M4A can make puzzles from mistakes and M7 can use it for commentary.
- Variations: one level of variation under the main line.
- Import/export PGN and FEN: system file picker and share sheet only, no storage permission, no INTERNET. A PGN file with many games: take the first or ask. Test real-world PGNs (clock comments, NAGs, variations).
- The review log reports nodes per second, so time on slower phones can be estimated.
- **Done when:** a finished game produces a review with accuracy and a graph in under ~60 seconds on a mid-range phone, and the nodes-per-second log shows the measured speed.
- **Status (M3, 2026-12-28): NOT done.** All M3 code is in and the 591 unit tests pass. P3.11 is only partly done: the review log, the debug timing report and the debug benchmark exist, but no run on a low-end or a mid-range phone is recorded yet. Phone timing is NOT verified until the benchmark reports arrive.

| Task | Status | Evidence |
|---|---|---|
| P3.1 Module and screen | done in code | `feature-review` with `ReviewScreen` and `AnalysisBoard`; routes from My games and from the play screen after a game (`MainActivity.kt`, `PlayScreen.kt`) |
| P3.2 One-position analysis | done in code | `AnalysisRequest` and `EngineManager.analyzePosition` in `core-engine`: 1 to 3 lines, progress flow, cancel; `PositionAnalysisTest`, `PositionAnalysisGoldenTest` |
| P3.3 Analysis board | done in code | `AnalysisBoard`, `EvalBar`, `EvalDisplay` (number or "M3" for mate, follows the flip), top 3 lines, what-if move, Back to game; `EvalDisplayTest`, `ReviewViewModelTest` |
| P3.4 Move list with jump | done in code | shared `MoveStrip` with label notes, tap to jump, Previous/Next; `MoveStripTest`, `ReviewViewModelTest` |
| P3.7 Review run and storage | done in code | `ReviewRunner` does N+1 MultiPV 1 searches, resumes from saved plies; `ReviewSpeed`; Room schema version 3 with `MIGRATION_2_3` (now at version 5); `ReviewRunTest`, `ReviewSpeedTest`, `ChessDatabaseMigrationTest` |
| P3.8 Move labels and best-move arrow | done in code | `MoveLabelThresholds` 5, 10, 15 points of win probability loss from `UciScores.winProbabilityForWhite`; best-move arrow after Mistake or Blunder; Kids words "Hmm", "Oh no", "Oops"; `MoveLabelTest`, `ReviewGoldenTest` |
| P3.9 Accuracy, graph and key moments | done in code | `ReviewStats` (Lichess accuracy curve and volatility weights), `EvalGraphChart` with text description, key moments; `ReviewStatsTest`, `ReviewAccessibilityTest` |
| P3.5 Variations | done in code | `ReviewVariation` and `VariationsPanel`: top engine line and what-if rows, one level, up to 6 moves of a line; `ReviewVariationTest` |
| P3.6 PGN and FEN import and export | done in code | `PgnImport` from the system file picker or pasted text, `GameExport` for Share PGN and Save PGN, Copy and Paste FEN; manifest has only VIBRATE; `PgnImportTest`, `GameExportTest`; not tried by hand on a phone |
| P3.10 Accessibility and tests | done in code | screen reader text for the eval bar, the graph and the best-move arrow; `ReviewAccessibilityTest`; large text and landscape not tried on a phone |
| P3.11 Phone check and timing log | partly done | review log prints nodes per second per search and per run; debug timing report and debug benchmark added; no phone run on a low-end or a mid-range phone is recorded yet |
| P3.12 Docs | done | this task: status tables, known limits, README, THIRD_PARTY check, before-release list |

- **Known limits (M3):**
  - Review time on low-end phones is not measured yet. Phone timing is not verified until the benchmark reports arrive.
  - One level of variation only. A what-if move is one move deep. A variation row shows up to 6 moves of an engine line.
  - Move labels depend on search depth. Quick is depth 8 or 250 ms, Normal depth 12 or 600 ms, Deep depth 16 or 2000 ms per position. A deeper review can give a move a different label.
  - Accuracy is not the same number as on other sites. It uses the Lichess curve and volatility weights on the engine scores of the chosen speed.
  - The analysis board searches the shown position to depth 12 only.
  - All app texts and engine error texts are in English only. There are no translations yet.
  - The timing report and the review benchmark appear only in debug builds.
  - The eval graph and key moments appear only when that game has a saved review at the chosen speed.
  - Reviews are saved per game and per speed in Room. A cancelled review keeps its done plies and resumes later.
  - Screen reader text, large text, file picker, share sheet and clipboard are not yet checked by hand on a phone.

### Plan balance rules (M4 onward)
- One milestone is one feature module, except M4, which is split into two small modules of equal size (M4A puzzles, M4B openings).
- Every module plan has the same task shape: data and parser in `core-data` -> pure logic in `core-*` with tests -> ViewModel and state -> screen -> tests -> phone check.
- Each task is one prompt and one commit. Aim for 6-8 tasks per milestone and a few files per task. Big content sets are added as data later, not as one big coding task.
- Each milestone ends with a status table and a short phone checklist.

### M4A — Puzzles (`feature-puzzles`)
- Bundle a trimmed Lichess puzzle set (CC0), e.g. 50k-100k puzzles, indexed by rating and theme. Keep APK size in check.
- Puzzle trainer: rated (Elo-style), theme filter, hint, solution, streaks, daily puzzle (offline, date-seeded).
- Planned tasks: P4A.1 choose and trim the puzzle data, add the license note and a data audit test; P4A.2 puzzle parser and file test in `core-data`; P4A.3 rating, streak and theme filter logic in pure Kotlin with tests; P4A.4 daily puzzle selector (date-seeded) with tests; P4A.5 `feature-puzzles` screen and ViewModel with board reuse, hint and solution; P4A.6 puzzles from review mistakes (uses M3 stored plies); P4A.7 tests and phone check.
- **Done when:** a user can solve rated puzzles forever offline and see their rating change.

### M4B — Openings (`feature-openings`)
- Opening names from the Lichess openings dataset (CC0), shown in play and review through one shared lookup in `core-data`.
- Opening explorer: lines from the bundled dataset, no network.
- Opening trainer: learn lines move by move, spaced repetition.
- Planned tasks: P4B.1 choose and trim the opening dataset, add the license note and a data audit test; P4B.2 opening lookup in `core-data` with tests; P4B.3 show the opening name in play and review through the shared helper; P4B.4 explorer screen and ViewModel; P4B.5 trainer with spaced repetition and stored progress; P4B.6 tests and phone check.
- **Done when:** a user can learn a small repertoire offline and see progress.

#### M4 status (2026-12-31)
**Status: closed in code.** All planned M4 parts are built: P4A.6 puzzles from review mistakes in P4.8 and the opening explorer (P4B.4) in P4.9. All unit tests pass (709 tests) and the debug APK builds. No phone check is recorded yet. The opening names, puzzle trainer, mistake puzzles, opening trainer and opening explorer are done.

| Task | Status | Evidence |
|---|---|---|
| P4A.1 Puzzle data, license and audit | done | Lichess puzzle export (CC0-1.0, see `THIRD_PARTY.md`); ~20,000 puzzles in `core-data/src/main/assets/puzzles.db`; `tools/make-puzzles.py`; `BundledPuzzleRepositoryTest` |
| P4A.2 Puzzle parser and file test | done in code | `BundledPuzzleRepository`, `PuzzleDatabaseInstaller` (safe copy to private storage, version file); parser and installer tests |
| P4A.3 Rating, streak and theme logic | done in code | `PuzzleRating`, `PuzzleTrainer`, `PuzzleSelection`; `PuzzleRatingTest`, `PuzzleTrainerTest`, `RoomPuzzleProgressRepositoryTest`; Room migration 6 |
| P4A.4 Daily puzzle selector | done in code | `DailyPuzzle` (date-seeded, offline); `PuzzleSelectionTest`, `RoomPuzzleProgressRepositoryTest`; Room migration 7 and 8 |
| P4A.5 Puzzle screen and ViewModel | done in code | `feature-puzzles` `PuzzleScreen`, `PuzzleViewModel`, `PuzzleUiState`: Normal, Themes, Daily, two-step hint, solution, Next, rating, streaks; `PuzzleViewModelTest` |
| P4A.6 Puzzles from review mistakes | done in code | P4.8: My mistakes tab in `feature-puzzles`; `MistakeCheck` (top 3 lines at full strength, depth 16 or 2000 ms, accept within 5 win-probability points); `MistakePuzzle` schedule (1, 3, 7, 14 days, miss same day); `RoomMistakeRepository`; Room schema version 10 with `MIGRATION_9_10`; `MistakeScheduleTest`, `RoomMistakeRepositoryTest`, `MistakeCheckTest`, `MistakePuzzleViewModelTest` |
| P4A.7 Tests and phone check | partly done | Unit tests pass; phone check not done yet. |
| P4B.1 Opening data, license and audit | done | Lichess chess-openings commit `468fab651fdf9d85683f1536b60a90c069b45c32` (CC0-1.0, see `THIRD_PARTY.md`); 3,865 positions in `core-data/src/main/assets/openings.txt`; `tools/make-openings.py` |
| P4B.2 Opening lookup in `core-data` | done in code | `GameState.positionKey()` (board, side, castling, en passant only for a real capture); `BundledOpeningBook`, `OpeningMatcher`; `OpeningBookTest` checks all 3,865 dataset lines replay legally |
| P4B.3 Opening name in Play and Review | done in code | `PlayViewModel`/`PlayScreen` (fixed one-line band, no board move or resize), `ReviewViewModel`/`AnalysisBoard`, imported standard games show a name, custom FEN shows none; lookup on a background thread; `OpeningNameTest`, `ReviewViewModelTest` |
| P4B.4 Opening explorer screen | done in code | P4.9: `OpeningExplorerScreen`, `OpeningExplorerViewModel`, `OpeningExplorerUiState` in `feature-openings`; board and the known opening moves from the shown position with ECO code and name; tap a move to play it; Back one move and Start again; entry button on the opening trainer line list; `OpeningExplorerViewModelTest`; `MainViewModelTest` checks explorer navigation |
| P4B.5 Opening trainer and spaced repetition | done in code | `feature-openings` (`OpeningScreen`, `OpeningsViewModel`, `OpeningUiState`); 8 lines in `core-data/src/main/assets/opening_lines.tsv` with original one-sentence notes; Learn mode arrows, Practice mode with app replies and board facing the learner; wrong move shows for 1 second with blocked input then is taken back; known book move outside the line is named; hint counts as not remembered; intervals 1, 3, 7, 14 days, miss due the same day; Room schema version 9 with `opening_progress` and `MIGRATION_8_9`; `OpeningLinesTest`, `RoomOpeningProgressRepositoryTest`, `OpeningsViewModelTest` (fake clock, rotation, leaving) |
| P4B.6 Tests and phone check | partly done | Unit tests pass, including fake-clock spaced repetition and the 1-second wrong-move takeback; phone check not done yet. |
| P4.7 Check and close M4 | done in code | Audited strings and semantics on the puzzle and opening screens; fixed unlabeled loading spinners (`openings_loading`, `puzzles_loading`) and added Kids wording for Practice again; no INTERNET permission; APK sizes recorded in README; docs updated. Phone checks are still listed, not run on a phone. |
| P4.8 My mistakes puzzles | done in code | New My mistakes tab in Puzzles with a count; board faces the player; "You played X here"; an accepted move or any checkmate solves; a wrong move gives a gentle message and retry; hint and show solution; no rating change; Open review at that move; empty state "Review a game first."; deleting a game deletes its mistake puzzles. Check runs in the background with progress and Cancel, one engine at a time, and stops on leaving or background. `ChessDatabaseMigrationTest` checks version 9 data survives. Phone check not done. |
| P4.9 Opening explorer | done in code | Offline explorer on the bundled `openings.txt` only; lists legal moves whose new position is in the book, sorted by SAN, with the reached ECO code and name; shows the opening of the shown position; Back one move and Start again; White at the bottom; Kids and Adult words and screen reader labels; no engine and no new data. Phone check not done. |

- **Known limits (M4):**
  - The opening explorer shows only moves that are in the bundled opening data (3,865 positions) and always puts White at the bottom. It has no search box and no line text, only opening names and ECO codes. All data text is English only.
  - The puzzle set is fixed at about 20,000 Lichess puzzles.
  - Mistake puzzles use only your own moves labelled Mistake or Blunder from reviewed games you played (not imported games), from the deepest saved review, and the same position only once. The engine check uses the top 3 lines, depth 16 or 2000 ms, and accepts moves within 5 win-probability points of the best; a position is skipped when all 3 lines qualify, the old move qualifies, or there is only one legal move. Dates for the schedule use UTC day numbers. The check was tested with a fake engine, not on a phone.
  - The opening trainer has 8 fixed lines (6 to 7 moves each), 4 for White and 4 for Black. There is no editor, no extra lines and no reset of progress in the app. Dates for spaced repetition use UTC day numbers.
  - The London line leaves the bundled dataset after the early moves. It keeps the last known bundled name, "Queen's Pawn Game: London System".
  - A hint, a wrong move or a known book move outside the line makes the attempt not remembered and due again the same day. A line is learned after the first clean practice; at stage 4 remembered lines stay at 14 days.
  - A wrong practice move shows for 1 second with input and Hint blocked. Leaving the line cancels the takeback; rotation keeps the same view model and lets the timer finish.
  - All app text, opening names, sentences and puzzle data text are English only. No translations yet.
  - Large text, landscape, Kids/Adult wording and screen reader labels were checked in code and resources only, not on a phone or emulator.
  - The app has no INTERNET permission. No phone run is recorded for the puzzle or opening screens yet.

- **Phone checklist (M4.7):**
  1. Home shows Puzzles and Openings. Both open and Back returns to Home.
  2. Puzzles: normal puzzle solve, wrong move message, two-step hint, show solution, Next, rating change, theme list and Daily puzzle. Check the daily streak.
  3. Openings: list shows 8 lines with sentences and "Due today". Learn shows an arrow for each move and Back/Next work.
  4. Openings Practice: the app plays the other side and the board faces the learner. Check White and Black lines.
  5. Wrong move in Practice: it shows for about 1 second, then goes back. Taps and Hint do nothing during the second. Try leaving the line and rotating during the second.
  6. Book move outside the line gets its own message. Hint shows the arrow and the line is not marked learned. A clean completion lowers "Due today"; restart keeps progress.
  7. Kids mode and Adult mode wording, large text, portrait and landscape on both screens.
  8. TalkBack: board squares and arrows, line rows, tabs, due count, messages, loading spinners and buttons.
  9. My mistakes: open Puzzles and the My mistakes tab. Check the count, the progress bar and Cancel. Leave the screen and send the app to the background during the check; the check must stop.
  10. My mistakes solve: board faces you and "You played X here" shows. Play the accepted move and a checkmate to solve; play a wrong move to see the gentle message and retry. Check Hint and Show solution.
  11. Open game review from a mistake puzzle and confirm it opens at that move. Delete a reviewed game and confirm its mistake puzzles are gone. Check the empty state "Review a game first."
  12. My mistakes: next-day schedule after a solve, missed puzzle returns the same day, Kids and Adult wording, large text, portrait and landscape, TalkBack.
  13. Opening explorer: open Openings and tap "Explore openings". The board shows the start position. Tap e4, then e5; the opening name and ECO code change and the path shows the moves.
  14. Opening explorer: Back one move goes back one step, Start again goes to the start. At a dead end the no-moves message shows. Kids and Adult wording, large text, portrait and landscape, TalkBack on moves and opening names.

### M5 — Adventure map lessons (`feature-learn`)
- Path-style map with levels, stars, and unlockable rewards.
- Lesson format: short explanation, interactive position, "find the move", instant gentle feedback, hint, free retry.
- Lessons stored as data files (JSON/PGN + text), so content can be added without code.
- Mini-games: capture all pawns, knight tour, checkmate races.
- Placement test to skip ahead.
- Curriculum (each stage ~10-20 lessons, 2-3 minutes each):
  1. Board, pieces, moves
  2. Special rules, check, checkmate
  3. Basic mates and simple tactics (fork, pin, skewer)
  4. Opening principles and first repertoire
  5. Intermediate tactics and strategy
  6. Endgames (basic to Lucena/Philidor)
  7. Calculation and positional play
  8. Advanced repertoires and master-level study
- Planned tasks: P5.1 lesson file format and parser with tests; P5.2 progress storage in Room with a migration and test; P5.3 map screen and ViewModel with stars and unlocks; P5.4 lesson player; P5.5 mini-games; P5.6 placement test; P5.7 stages 1-3 content files; P5.8 tests and phone check.
- **Done when:** stages 1-3 are fully playable end to end. Stages 4-8 are later content files and need no new code.

### M6 — Themes and accessibility (`ui-theme`, `ui-board`, light touches in screens)
- Kids theme (colorful pieces, animations) and Classic theme (calm, clean).
- Piece sets and board colors selectable.
- Adjustable text size, large-piece mode, high contrast, color-blind-safe highlights.
- Note: P1.12 gives the pieces a theme-driven outline, but a full high-contrast piece set (with a high-contrast palette for squares and highlights) is still needed here.
- Sound and haptics, optional.
- Screen reader labels for the board.
- Planned tasks: P6.1 theme tokens and mode switch in `ui-theme`; P6.2 piece sets and board colors; P6.3 text scaling and large-piece mode; P6.4 high-contrast and color-blind-safe highlights; P6.5 sound and haptics settings; P6.6 screen reader labels for the board and controls; P6.7 tests and phone check.
- **Done when:** app is usable by a 6-year-old and a 70-year-old without help.

### M7 — Commentary, later (`feature-commentary`)
- Review/play engine emits events per move: capture, check, blunder, brilliant, opening name, mate threat.
- Commentary layer converts events to text via templates; optional spoken output via TextToSpeech.
- Planned tasks: P7.1 game event model in `core-data`; P7.2 text templates in Kids and Adult wording; P7.3 commentary text builder in pure Kotlin with tests; P7.4 wire play and review events in `app`; P7.5 optional speech; P7.6 tests and phone check.
- **Done when:** a game plays back with sensible commentary text.

### M8 — Release
- Signed APK on GitHub Releases via Actions, with changelog.
- README with screenshots, install steps, license notes.
- Planned tasks: P8.1 release key and signing workflow; P8.2 versioning and changelog; P8.3 README screenshots and install steps; P8.4 housekeeping checks; P8.5 low-end phone release test; P8.6 optional F-Droid submission.
- **Done when:** a signed release APK passes the release checklist on a low-end phone.

## 6. Non-functional Requirements
- Cold start under 3 seconds on mid-range phone.
- Engine memory capped (Hash 16-64 MB, set by device RAM).
- Threads: 1-2 for play, up to half the cores for review.
- Battery: stop engine when app is backgrounded.
- APK under ~100 MB (strip unused ABIs; ship NNUE net only if size allows).
- No analytics, no tracking, no network permission.
- Unit tests for `core-chess` and UCI parser; basic UI tests for play flow.

## 7. Data and Licensing
- Stockfish: GPLv3, so the whole app is GPLv3. Record the exact version (tag or commit hash) and the source link in `THIRD_PARTY.md`.
- Lichess puzzles and openings: CC0 (verify license text before bundling).
- Write all lessons, bot bios, and art originally. Do not copy Chess.com content, names, or art.
- Piece art: use open-licensed sets (verify license) or draw own.
- Keep a `THIRD_PARTY.md` listing every dependency and dataset with license.

## 8. Working With Coding Agents (opencode / freebuff)
- Put this file in the repo and create `AGENTS.md` with: stack, module rules, code style, "run the build and tests before finishing".
- **One milestone at a time, one small task per prompt.** Example: "M1: implement UCI parser in core-engine with unit tests."
- Always ask the agent to: build, run tests, and summarize changes.
- Commit after every working step; never let the agent refactor unrelated files.
- Ask for interfaces first, implementation second.
- If something fails twice, paste the exact error back rather than rewording the task.
- Test on a real low-end phone early (M1), not only the emulator.

## 9. Housekeeping (before release)
- **Public repo:** clean before release. No secrets, no keystores, no private data in the history. `LICENSE`, `README.md` and `THIRD_PARTY.md` must be current.
- **CI artifact retention:** keep debug APKs from GitHub Actions for a short time (30 days), so the storage stays small. Keep release APKs and their checksums for good.
- **Final app name:** the app is now KuttyKnight with `applicationId` `io.github.saravanaa2411.kuttyknight`. Keep the manifest label, the Gradle files, the README and the screenshots in sync.
- **Low-end phone test:** run the release build on a 2 GB RAM, Android 7+ phone. Check the memory use (engine Hash 16 MB there), the cold start (under 3 seconds) and the APK size (under ~100 MB).
- **Release signing:** keep the upload key and its passwords only in GitHub secrets and in a safe backup, never in the repo. Record who holds the key.
- **Trademark check:** check that the name KuttyKnight and the icon are free to use before the public release.
- **Android developer verification:** complete the Android developer verification for the app and the release signing identity before release.
- **Icon:** check the launcher icon and the splash logo on a phone and make sure they are the final art.

## 10. Risks
| Risk | Mitigation |
|---|---|
| Stockfish binary cannot execute on newer Android | Build for `arm64-v8a`, `armeabi-v7a` and `x86_64`. Ship as native library (`jniLibs`, `extractNativeLibs=true`) and run from `nativeLibraryDir`, or use JNI. Test all three |
| Weak bots below 1320 Elo feel unnatural | Add randomized/top-N move selection; consider Maia later |
| Review is slow on old phones | Lower depth option, background service, progress/cancel |
| Lesson content is the biggest work | Start with stages 1-3, data-driven format, add more over time |
| APK too large | Trim puzzle set, strip ABIs |
