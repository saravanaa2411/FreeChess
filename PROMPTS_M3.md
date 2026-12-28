# Prompts for M3 — Review and analysis

Give these to opencode/freebuff **one at a time**, in the order shown. Commit after each one works.
Start every session with: "Read AGENTS.md and CHESS_APP_SPEC.md first."

The task numbers stay the same as in the first plan, so older notes still match.
The **run order** is: P3.1, P3.2, P3.3, P3.4, P3.7, P3.8, P3.9, P3.5, P3.6, P3.10, P3.11, P3.12.
The review (run, labels, accuracy, graph) is the main value. Variations and file import come after it.

## Status (2026-12-28): M3 is NOT done yet

All M3 code is in and 582 unit tests pass. P3.11 is **partly done**: the review log, the debug timing report and the debug benchmark exist, but no run on a low-end or a mid-range phone is recorded yet. **Phone timing is NOT verified until the benchmark reports arrive.**

| Task | Status | Evidence |
|---|---|---|
| P3.1 Module and screen | done in code | `feature-review` with `ReviewScreen`; routes from My games and from the play screen after a game |
| P3.2 One-position analysis | done in code | `EngineManager.analyzePosition`, MultiPV 1 to 3, progress flow, cancel; `PositionAnalysisTest` |
| P3.3 Analysis board | done in code | eval bar (number or "M3" for mate, follows the flip), top 3 lines, what-if, Back to game; `EvalDisplayTest` |
| P3.4 Move list with jump | done in code | shared `MoveStrip` with notes, jump and auto-scroll; `MoveStripTest`, `ReviewViewModelTest` |
| P3.7 Review run and storage | done in code | N+1 MultiPV 1 searches, resume from saved plies, Room v3 migration (db now at v5); `ReviewRunTest`, `ChessDatabaseMigrationTest` |
| P3.8 Move labels and best-move arrow | done in code | loss limits 5, 10, 15 points of win probability; best-move arrow; Kids words "Hmm", "Oh no", "Oops"; `MoveLabelTest`, `ReviewGoldenTest` |
| P3.9 Accuracy, graph and key moments | done in code | `ReviewStats`, `EvalGraphChart` with text description, key moments; `ReviewStatsTest`, `ReviewAccessibilityTest` |
| P3.5 Variations | done in code | `VariationsPanel` with top engine line and what-if rows, one level, up to 6 moves; `ReviewVariationTest` |
| P3.6 PGN and FEN import and export | done in code | `PgnImport`, `GameExport`, Copy and Paste FEN; no new permission; `PgnImportTest`, `GameExportTest`; not tried by hand on a phone |
| P3.10 Accessibility and tests | done in code | screen reader text for eval bar, graph and best-move arrow; `ReviewAccessibilityTest`; not tried on a phone |
| P3.11 Phone check and timing log | partly done | review log has nodes per second per search and per run; debug timing report and debug benchmark added; **no phone run recorded yet** |
| P3.12 Docs | done | status tables, known limits, README, THIRD_PARTY check, before-release list |

## Rules for every task
- Reuse, do not rebuild: `MoveStrip` from `ui-board` (with its auto-scroll), `ChessBoard`, the arrow overlay and `UciScores.winProbabilityForWhite` in `core-engine`. Do not add a second win-probability formula.
- Text goes in string resources. Kids mode uses friendlier names (for example "Oops" for Blunder), Adult mode uses the standard names.
- `feature-review` may depend on `core-*`, `ui-board` and `ui-theme` only. Never on other `feature-*`.

---

## Phase 1 — Analysis base

### P3.1 Module and screen — done in code
```
Add feature-review with a review screen and an analysis board. The screen shows the board, turn and result. Add a route from My games and from the play screen after a game. Change nothing else.
```
Check: screen opens from both routes; `./gradlew assembleDebug test`; engine stays off when the screen closes.

### P3.2 One-position analysis — done in code
```
In core-engine, add an analysis API for one position: fixed depth or time, top 3 lines (MultiPV 3), score in centipawns or mate, best move, a progress flow, and cancel. All engine work on a background dispatcher. Add unit tests with the fake engine, including mate scores, cancel and strength restore. Connect it to the UI only in the next task.
```
Check: fake-engine tests for the API; engine settings are put back after a search, a cancel or a failure.

### P3.3 Analysis board view — done in code
```
In feature-review, show the analysis board with the eval bar and the top 3 engine lines. Let the user tap a line to see its first move. The eval bar shows a number, and "M3" for mate, not only a color, and follows the board flip. The user can play a move from any position ("what if") and the engine analyses it, with a "Back to game" button. Keep it to one level of variation. Reuse ChessBoard and the arrow overlay. Run all engine work on a background dispatcher. Add tests and summarize.
```
Check: fake-engine tests for state and "Back to game"; eval bar value and mate text follow the flip.

---

## Phase 2 — Game review (main value)

### P3.4 Move list with jump — done in code
```
Show the moves as the same sideways MoveStrip from the play screen, with its auto-scroll. Tap any move to jump to that position. Show the label and eval for that move when they exist, and keep the current move highlighted. Change nothing else.
```
Check: tests for jump, highlight, auto-scroll; large text check on the list.

### P3.7 Review run and storage — done in code
```
Add the game review run in feature-review. Run one search per position, so N+1 searches for N plies, with MultiPV 1. Use each search as the best result for its position and, with the side flipped, as the after-the-played-move result for the previous position. Run at full strength and restore the bot's settings afterwards. Stop the play engine first, because only one engine may run at a time. Cancel when the app goes to the background, keep partial results, and resume from them. Offer Quick / Normal / Deep, with the default picked from the measured nodes per second. Save the result per game so it need not run again.

Storage: raise the Room schema to version 3 with MIGRATION_2_3 (version 2 is already used for bot_id) and a migration test, so existing saved games survive. For every ply store the FEN, the played move, the best move, the scores before and after, and the label, so M4 can make puzzles from mistakes and M7 can use it for commentary. Show a progress bar and allow cancel. Add tests with the fake engine for N+1 searches, perspective flip, resume, strength restore and the one-engine rule.
```
Check: migration test from version 1 and 2; fake-engine tests; existing saved games still open.

### P3.8 Move labels and best-move arrow — done in code
```
Classify each move as Best, Good, Inaccuracy, Mistake or Blunder, using the loss in win probability from UciScores.winProbabilityForWhite. Do not add a second formula. Show the label and the loss in the move strip and on the board. After a Mistake or Blunder, show a "best move" arrow with the arrow overlay from the position before that move. Labels in string resources: Kids mode uses friendlier names ("Oops" for Blunder), Adult mode the standard names.

Label edge cases, each with a test: mate scores, a forced move (never a mistake), positions already decided (a small win-probability change is not a mistake), and the perspective flip on every ply. Add a golden test: a short real game with recorded engine output saved as a test resource, so labels are tested on real numbers.
```
Check: all edge-case tests and the golden test; no raw centipawn label used for classification.

### P3.9 Accuracy, graph and key moments — done in code
```
Show accuracy % for each side, an eval graph over the game, and a "key moments" list. Tap a key moment to jump to it and keep the current move highlighted in MoveStrip. The eval graph gets a text description for the screen reader. Accuracy comes from the same win-probability numbers; no second formula. Add tests for accuracy and key moments.
```
Check: fake-engine test for accuracy and key moments; graph description text test.

---

## Phase 3 — Variations and files (after review)

### P3.5 Variations — done in code
```
Add small variations under the main line, starting with the top engine line as one variation. Keep it to one level of variation. Reuse the board and arrow overlay to show a variation move. Keep the list readable with large text. Add tests and change nothing else.
```
Check: tests for showing and closing a variation; large text check.

### P3.6 PGN and FEN import and export — done in code
```
Add PGN export and import, and FEN copy and paste. Use the system file picker and the share sheet only: no storage permission, no INTERNET permission. If a PGN file has many games, take the first one or ask the user. Show a clear error for a bad file. Store imported games like normal games.

Test real-world PGNs: clock comments, NAGs, variations, multiple games in one file, and bad files. Add a PGN round-trip test (game to PGN to game) and FEN copy/paste tests.
```
Check: real-world PGN tests; no new permission in the manifest; no dependency without a license check.

---

## Phase 4 — Finish

### P3.10 Accessibility and tests — done in code
```
Check screen reader labels for the eval bar, labels, best-move arrow and the eval graph description. Check large text, portrait and landscape, and Kids/Adult wording. Add THIRD_PARTY.md notes if any new data is added. Summarize tests and list what must be checked by hand on a phone.
```

### P3.11 Phone check and timing log — partly done (phone timing not verified)
```
Run a full review on a low-end and a mid-range phone. Check no UI freeze, clean engine shutdown, background cancel and resume, and time under ~60 seconds. The review log must report nodes per second for each search and in total, so the time on slower phones can be estimated from Quick / Normal / Deep.
```

### P3.12 Docs — done
```
Mark M3 done in CHESS_APP_SPEC.md and PROMPTS_M3.md, add known limits, and update README.
```

---

## Risks
- **Slow review on old phones.** One search per position, Quick / Normal / Deep, progress, cancel, and saved partial results. Use the nodes-per-second log to tune the default.
- **One engine at a time.** Stop the play engine before the review starts, and restore the bot settings after the review.
- **Migration.** Existing saved games must survive. Test version 1 and 2 to version 3.
- **Win probability.** One formula only: `UciScores.winProbabilityForWhite`. Never mix models in one review.
- **Import errors.** Test bad PGN and FEN files and real-world PGNs early. No storage or network permission.
- **Module rule.** `feature-review` may use `core-*`, `ui-board` and `ui-theme` only.
