# Prompts for M4 — Puzzles and openings

Give these to opencode/freebuff **one at a time**, in order. Commit after each one works.
Start every session with: "Read AGENTS.md and CHESS_APP_SPEC.md first."

P4.1 to P4.9 are done in code. M4 is closed in code. See "Known limits of M4" at the end. No phone check is recorded yet.

---

## M4A — Puzzles (`feature-puzzles`)

### P4.1 Bundled puzzle set and data test — done in code
```
Add a trimmed Lichess puzzle set (CC0-1.0) to core-data, make a repeatable script in tools/, record the license in THIRD_PARTY.md, and add a data audit test. Keep the APK size in check.
```
Done: `core-data/src/main/assets/puzzles.db` (~20,000 puzzles), `tools/make-puzzles.py`, `BundledPuzzleRepositoryTest`, `THIRD_PARTY.md` row, raw CSV git-ignored.

### P4.2 Rating, progress and database migration — done in code
```
Add the puzzle rating and progress rules in core-data with tests. Raise the Room schema with a migration and migration test. Add a safe copy of the puzzle asset to private storage with a version file.
```
Done: `PuzzleRating`, `PuzzleProgress`, `PuzzleSession`, `RoomPuzzleProgressRepository`, `PuzzleDatabaseInstaller`, Room migration 6, `RoomPuzzleProgressRepositoryTest`, `PuzzleDatabaseInstallerTest`, `ChessDatabaseMigrationTest`.

### P4.3 Home screen and puzzle trainer — done in code
```
Add the Home screen buttons and the puzzle trainer screen in feature-puzzles. Use the shared board, tap and drag input, hint and solution. Keep the logic in the ViewModel. Add tests.
```
Done: `HomeScreen` with Puzzles button, `feature-puzzles` `PuzzleScreen`, `PuzzleViewModel`, `PuzzleUiState`, `PuzzleViewModelTest`.

### P4.4 Themes, daily puzzle and checkmate fix — done in code
```
Add theme practice, the theme list with solved counts, and the offline date-seeded daily puzzle with its own streak. Add tests. Fix any checkmate edge case found on the way.
```
Done: theme list, `DailyPuzzle`, daily streak, migration 7 and 8, `PuzzleSelectionTest`, `RoomPuzzleProgressRepositoryTest`, checkmate fix.

### P4A.6 Puzzles from review mistakes — done in code (P4.8)
Done: My mistakes tab in `feature-puzzles` with a count; board faces the player and shows "You played X here"; an accepted move or any checkmate solves; a wrong move gives a gentle message and retry; hint and show solution; no rating change; missed comes back the same day, solved after 1, 3, 7 and 14 days; Open game review at that move; empty state "Review a game first."; deleting a game deletes its mistake puzzles. The engine check uses the top 3 lines at full strength, depth 16 or 2000 ms, and accepts moves within 5 win-probability points of the best; it skips when all 3 lines qualify, the old move qualifies, or there is only one legal move. It runs in the background with progress and Cancel, one engine at a time, and stops on leaving or background. Room schema version 10 with `MIGRATION_9_10` and a migration test. Files: `core-data/.../mistake/`, `MistakeCheck`, `PuzzleViewModel`, `PuzzleScreen`, `ReviewViewModel.open(gameId, startPly)`, `MainViewModel`; tests `MistakeScheduleTest`, `RoomMistakeRepositoryTest`, `MistakeCheckTest`, `MistakePuzzleViewModelTest`.

### P4A.7 Tests and phone check — partly done
Unit tests pass (703 tests). Phone checks are listed in `CHESS_APP_SPEC.md` and are not run on a phone yet.

---

## M4B — Openings (`feature-openings`)

### P4.5 Opening names in Play and Review — done in code
```
Use lichess-org/chess-openings. Verify the license at the source (expected CC0) and record it in THIRD_PARTY.md. Make a repeatable script in tools/ that turns the data into a compact bundled asset of position -> ECO code and name. Do not parse PGN on the phone at startup. Match by position (board, side to move, castling, en passant only when a capture is really possible), so transpositions work. Show the latest known name and keep it after the game leaves theory. Show it during play without moving or resizing the board, and on the review screen, including imported games. A game from a custom FEN shows no name. Load off the main thread. Add tests: several openings, a transposition, leaving theory, undo, custom FEN, and every dataset line replays legally. Report the asset size and APK sizes.
```
Done: license check (CC0-1.0, commit `468fab651fdf9d85683f1536b60a90c069b45c32`), `tools/make-openings.py`, `openings.txt` (3,865 positions), `GameState.positionKey()`, `OpeningBook`, `OpeningMatcher`, `BundledOpeningBook`, Play and Review display, `OpeningBookTest`, `OpeningNameTest`, Review tests.

### P4.6 Opening trainer with spaced repetition — done in code
```
Add a new module feature-openings (core-*, ui-board, ui-theme only). No engine. Add 8 beginner lines in a data file, mixed White and Black, 6 to 8 moves each, with one original short sentence per line. Add a test that checks every line is legal and matches the bundled opening names. Learn mode shows arrows for each move. Practice mode asks from memory: the app plays the other side and the board faces the learner. A wrong move shows for about 1 second, then is taken back with a gentle message; input is blocked meanwhile. A known book move outside the line is named but does not count as learned. A hint shows the arrow and counts as not remembered. Spaced repetition: missed lines come back the same day, remembered lines after 1, 3, 7, 14 days. Show what is due today. Progress survives rotation and restart; add a Room migration and test. Add Kids and Adult wording, large text, landscape and screen reader labels. Add tests with a fake clock. Run ./gradlew test and assembleDebug.
```
Done: `feature-openings` (`OpeningScreen`, `OpeningsViewModel`, `OpeningUiState`, strings), `core-data/src/main/assets/opening_lines.tsv` (8 lines: Italian, London, Queen's Gambit, Ruy Lopez, Caro-Kann, French, Sicilian, King's Indian), `OpeningLines`, `OpeningProgress`, `OpeningSchedule`, `RoomOpeningProgressRepository`, Room schema version 9 with `MIGRATION_8_9`, `OpeningLinesTest`, `RoomOpeningProgressRepositoryTest`, `OpeningsViewModelTest` (fake clock, 1-second wrong move, rotation and leaving).

### P4B.4 Opening explorer — done in code (P4.9)
Done: `OpeningExplorerScreen`, `OpeningExplorerViewModel`, `OpeningExplorerUiState` in `feature-openings`. Uses only the bundled `openings.txt` from `core-data`, no engine and no new data. From the shown position it keeps legal moves whose new position is in the book, sorted by SAN, and shows the reached ECO code and name. Tap a move to play it; Back one move and Start again replay the stored moves. Entry button "Explore openings" on the trainer line list; Back returns to the trainer. Kids and Adult strings, screen reader labels, large text and landscape layout. Tests: `OpeningExplorerViewModelTest`, `MainViewModelTest` navigation check. 709 tests pass.

### P4B.6 Tests and phone check — partly done
Unit tests pass. Phone checks are listed in `CHESS_APP_SPEC.md` and are not run on a phone yet.

---

## P4.7 Check and close M4 — done in code
```
Fix the opening line data and sentences. Check large text, landscape, Kids/Adult wording and screen reader labels on the new screens; fix bugs only. Confirm no INTERNET permission, record debug and arm64 release APK sizes, and update CHESS_APP_SPEC.md, PROMPTS_M4.md, README.md and THIRD_PARTY.md with what is really done and the known limits.
```
Done: opening line fixes (London and French lines, Caro-Kann and Italian sentences; line ids kept so saved progress stays), unlabeled loading spinners for screen readers fixed, Kids wording for Practice again, docs updated. Debug APK 100,248,226 bytes; arm64-v8a release APK 93,371,804 bytes; no INTERNET permission; 687 tests pass.

---

## P4.8 Puzzles from my mistakes — done in code
```
Add a My mistakes tab in Puzzles with a count. Only my moves labelled Mistake or Blunder from reviewed games I played; skip imported games; use the deepest saved review; same position only once. Engine check once per candidate at full strength, top 3 lines (depth 16 or 2000 ms); accept moves within 5 win-probability points of the best; skip when all 3 lines qualify, the old move qualifies, or only one legal move exists. Run in background with progress and Cancel; save the result; one engine at a time; stop on leaving or background. Solving: board faces me, show "You played X here", accepted move or any checkmate solves, gentle retry on a wrong move, hint and show solution, no rating change, missed same day, solved after 1, 3, 7, 14 days, open the game review at that move, empty state "Review a game first.", delete mistake puzzles with the game. Room migration 9 -> 10 with test. Tests with fake engine and clock. Run ./gradlew test and assembleDebug.
```
Done: `core-data/.../mistake/` (`MistakePuzzle`, `MistakePuzzleEntity`, `MistakeProgressEntity`, `MistakePuzzleDao`, `MistakeRepository`, `RoomMistakeRepository`), Room schema version 10 with `MIGRATION_9_10`, `MistakeCheck`, `PuzzleViewModel`/`PuzzleUiState`/`PuzzleScreen`, `ReviewViewModel.open(gameId, startPly)`, `MainViewModel` wiring, Kids/Adult strings, tests listed above. 703 tests pass.

---

## Known limits of M4
- My mistakes use only your own Mistake and Blunder moves from reviewed games you played, not imported games, and the same position only once. The engine check uses depth 16 or 2000 ms and the top 3 lines; dates use UTC day numbers. The check was tested with a fake engine, not on a phone.
- The opening explorer shows only moves in the bundled data (3,865 positions), has no search box and always puts White at the bottom. All data text is English only.
- The opening trainer has 8 fixed lines (6 to 7 moves each), 4 for White and 4 for Black. There is no editor, no extra lines and no reset of progress in the app. Spaced repetition uses UTC day numbers.
- The London line leaves the bundled dataset after the early moves; it keeps the last known bundled name, "Queen's Pawn Game: London System".
- A hint, wrong move or known book move outside the line makes the attempt not remembered and due again the same day. A line is learned after the first clean practice; at stage 4 remembered lines stay at 14 days.
- A wrong practice move shows for 1 second with input and Hint blocked. Leaving the line cancels the takeback; rotation keeps the same view model and the timer finishes.
- All app text and data text are English only. No translations yet.
- Large text, landscape, Kids/Adult wording and screen reader labels were checked in code and resources only, not on a phone or emulator.
- No phone check is recorded yet. See the M4.7 phone checklist in `CHESS_APP_SPEC.md`.

## Risks
- **Fixed lines.** The trainer is only as useful as the data file. Adding more lines needs more original sentences and a check against the bundled opening names.
- **Bundled data size.** The puzzle set is limited to keep the APK under about 100 MB. The opening data is small (~423 KiB).
- **Spaced repetition clock.** Days are UTC day numbers. A line due "today" can change at UTC midnight, not local midnight.
- **Opening name matching.** The London line leaves the bundled data after the early moves, so the shown name is the latest known one, not the final position name.
- **Accessibility.** Screen reader labels and large text need a real TalkBack and font-scale check on a phone.
