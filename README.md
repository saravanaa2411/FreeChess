# KuttyKnight

A free, offline chess teacher for Android. It teaches chess from first move to
master level: lessons, puzzles, openings, bots and game review. Tagline:
"Chess for everyone".

- No accounts.
- No ads.
- No network permission at all.
- Everything runs on the phone.

KuttyKnight was formerly ChessTeacher / FreeChess.

## Status

Milestones M1 and M2 are done in code. Milestone M3 (review and analysis) is
done in code, but it is not marked done yet: the phone timing check (P3.11) is
still open. Milestone M4 (puzzles and openings) is closed in code for the core
goals: the puzzle trainer and the opening trainer work offline, and opening
names show in Play and Review. Puzzles from review mistakes (P4A.6) and the
offline opening explorer (P4B.4) are now built. The app has
an interactive chessboard. You can play a game against Stockfish at Level 1 to
20 or against 20 bots, choose your color, undo a move, start a new game or
resign. The app saves the game and resumes it when you open it again. It has
hints, game sounds, Kids mode and Adult mode, and a Settings screen. Finished
games can be reviewed, and the home screen opens Puzzles and Openings. The
temporary engine test screen is still there, and debug builds show the review
benchmark on it.

The app was not yet tested on a phone. A full game on a device, the app
closing the engine when it exits, the review timing on a phone, and large
text, landscape, Kids/Adult wording and screen reader labels on the puzzle and
opening screens must be checked on a phone.

APK sizes: debug APK at P4.9 (2026-12-31) 100,300,354 bytes (100,248,226
bytes at M4.7, 2026-12-30). The release APK for arm64-v8a only
(`app-release-unsigned.apk`, unsigned) was last built at M4.7: 93,371,804
bytes; it was not rebuilt after P4.9. The app has no INTERNET permission.

The engine binaries are built from source. To rebuild them, run
`tools/build-stockfish.sh` with `ANDROID_NDK_HOME` set.

See [CHESS_APP_SPEC.md](CHESS_APP_SPEC.md) for the scope and the milestones.

## Review and analysis

Open a finished game from My games, or tap the review button on the play
screen after a game ends.

- **Analysis board:** the board shows the game position with an eval bar and a
  number, for example `+0.35`, or `M3` when there is a mate in 3 moves. The bar
  follows the board flip. The top 3 engine lines are shown; tap a line to see
  its first move as an arrow.
- **What-if:** play any legal move from the shown position to try it. The
  engine analyses the new position. Tap **Back to game** to return. A what-if
  move is one level deep only.
- **Speeds:** Quick, Normal and Deep. Each position is searched with a depth or
  a time cap, whichever comes first:

  | Speed | Depth | Time cap per position |
  |---|---|---|
  | Quick | 8 | 250 ms |
  | Normal | 12 | 600 ms |
  | Deep | 16 | 2000 ms |

  The review does one search per position, so N+1 searches for N plies. The
  default speed comes from the measured speed of the engine on the phone:
  below 150,000 nodes per second Quick, from 150,000 to 500,000 Normal, and
  from 500,000 Deep. Each speed has its own saved review. A cancelled review
  keeps its done moves and resumes later.
- **Moves:** the sideways move strip has Previous and Next buttons. Tap a move
  to jump to it. The shown move has its label and eval.
- **Move labels:** each move gets a label from the loss in win chance for the
  side that moved. The loss uses the engine scores before and after the move,
  changed into a win chance with the same formula everywhere in the app.

  | Label | Adult word | Kids word | Win chance loss |
  |---|---|---|---|
  | Best | Best | Best | the engine's best move |
  | Good | Good | Good | under 5 points |
  | Inaccuracy | Inaccuracy | Hmm | 5 points or more |
  | Mistake | Mistake | Oh no | 10 points or more |
  | Blunder | Blunder | Oops | 15 points or more |

  A move that is the engine's best move is always Best, for example the only
  legal move in a forced position. After a Mistake or Blunder, the board shows
  the best move as an arrow. A small win chance change in an already decided
  position is not a mistake.
- **Accuracy:** a whole number for White and Black. Each move gets a score from
  its win chance loss with the Lichess accuracy curve: a loss of 0 points gives
  100%, 10 points give about 64%, and 20 points give about 41%. A side's
  accuracy is the average of a volatility-weighted mean and a harmonic mean of
  its move scores, rounded to whole percent. It is not the same number as on
  other sites.
- **Graph and key moments:** a win chance graph over the game with a screen
  reader description, and a key moments list of every Mistake and Blunder. Tap
  a key moment to jump to it.
- **Variations:** under the main line there is the top engine line of the shown
  position and your what-if moves. A row shows up to 6 moves of an engine line.
- **PGN and FEN:** Share PGN, Save PGN, Paste FEN and Copy FEN, also on the My
  games screen. Import a PGN file or pasted PGN text with the system file
  picker; no storage permission and no network permission are needed. A PGN
  file with many games lets you choose the game to import. Imported games are
  saved like normal games and marked as imported.
- **Timing report:** debug builds show a timing report after a review or a
  benchmark. You can copy or share it. It lists the app version and commit,
  phone, Android version, CPU cores, RAM, engine threads and hash, speed,
  positions searched, total time, average and slowest position, time cap hits,
  average depth, nodes per second, engine memory, interruptions and main-thread
  stalls over 700 ms. Release builds show no report.

### Known limits

- Review time on low-end phones is not measured yet. Phone timing is not
  verified until benchmark reports arrive.
- One level of variation only. A what-if move is one move deep.
- Labels depend on search depth. A deeper review can give a move a different
  label.
- Accuracy is not the same as on other sites.
- The analysis board searches the shown position to depth 12 only.
- App texts and engine error texts are in English only. There are no
  translations yet.
- The timing report and the review benchmark appear only in debug builds.
- Screen reader text, large text, the file picker, the share sheet and the
  clipboard are not yet checked by hand on a phone.

### Review tests

The review tests are in `feature-review/src/test`: `ReviewRunTest`,
`MoveLabelTest`, `ReviewGoldenTest` (recorded Stockfish 19 output in
`src/test/resources/review_golden.txt`), `ReviewStatsTest`, `EvalDisplayTest`,
`ReviewVariationTest`, `ReviewSpeedTest`, `ReviewAccessibilityTest`,
`ReviewViewModelTest`, `ReviewTimingTest`, `ReviewReportTest` and
`ReviewBenchmarkTest`. Run them with `./gradlew test`.

## How bots work

The bots are data, not code. Two files in `core-data/src/main/assets` define them:

- `bots.json`: id, name, avatar key, one-line bio, style, level (1-20), and opening
  lines in UCI moves. A bot with no book says `"noBook": true`.
- `bot_messages.json`: short reaction lines for each event. Every bot has at least
  three variants per event in both tones: `friendly` (Kids mode) and `plain`
  (Adult mode), in English. A `default` section is the fallback.

A bot move is chosen in this order: its opening book first (lines from `bots.json`,
up to 16 plies, 90% chance to follow a matching line), then its style
(aggressive, defensive, tactical, positional or balanced chooses among the top
MultiPV lines), then a deliberate beginner mistake for levels 1-8, and finally the
plain Level engine move. Balanced strong bots play the plain Level best move.

Reaction messages depend on the moment: bot mistake, human blunder, capture, check,
score swing, hint, takeback, resign and game end. They use a cooldown of 3 plies,
a token bucket with about one message per 4 full moves, no repeated event within
6 plies and no repeated last line. Messages are never saved and never leave the
phone. The "Bot chat" setting turns them off.

Approximate Elo labels live in one table in
`core-engine/src/main/kotlin/.../engine/StrengthLabels.kt`. Every bot and every
plain Level gets its label there; no screen computes or hard-codes its own number.
Bot avatars are simple original vectors drawn in code in
`feature-play/src/main/kotlin/.../feature/play/BotAvatar.kt`; the app ships no
avatar images.

### Add a bot in 5 steps

1. Add one entry to `core-data/src/main/assets/bots.json` with a unique id and
   name, an avatar key from `BotAvatars` (`core-data/.../bot/BotAvatars.kt`), a
   one-line bio, a style, a level 1-20, and `openings` or `"noBook": true`.
2. Add its approximate Elo to `BOT_ELO` in `StrengthLabels.kt`.
3. Add its reaction lines to `bot_messages.json` under `"bots"` -> its id, with
   at least 3 variants per event in `friendly` and `plain` English.
4. If you use a new avatar key, add it to `BotAvatars` and add its color and
   shape to `BotAvatarSpecs` in `BotAvatar.kt`.
5. Run the tests that must pass: `./gradlew test` (the bot audit is in
   `BotCatalogTest`, `BotMessagesFileTest`, `StrengthLabelsTest`, `BotAvatarTest`,
   `BotPickerTest`, `BotMovePickerTest`, `BotGameTest`, `BotChatTest` and
   `BotsEndToEndTest`).

## Build

You need:

- JDK 17 or newer (JDK 21 is tested)
- Android SDK with platform `android-37.1`

Set the SDK path in `local.properties`. This file is not committed.

```bash
./gradlew assembleDebug
./gradlew test
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Signing

Debug builds, local and in CI, use the shared debug-only key in
`keystore/freechess-debug-only-not-release.keystore`. Every debug APK uses the
same key, so a new debug build installs over an older one. This key is public:
it is **NOT** the release key. See [keystore/README.md](keystore/README.md).

Release builds read the release key from environment variables
(`RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`RELEASE_KEY_PASSWORD`). The release key lives in GitHub secrets only and is
never in this repo.

## Building Stockfish

The engine is not committed. You must build it before the app can start it.

You need an Android NDK (r29 is the tested version) in `ANDROID_NDK_HOME`.
The build needs git, make, bash and curl.

```bash
ANDROID_NDK_HOME=/path/to/ndk bash tools/build-stockfish.sh
```

This builds Stockfish 19 (tag `sf_19`) for arm64-v8a, armeabi-v7a and x86_64,
and writes each result to `app/src/main/jniLibs/<abi>/libstockfish.so`.
Each file is about 95 MB, because the NNUE network is inside the binary.

To build less, set a list: `ABIS="arm64-v8a" bash tools/build-stockfish.sh`.

CI builds arm64-v8a only and caches the result. The APK then has one ABI.
For a release build with all ABIs, run:

```bash
ABIS="arm64-v8a armeabi-v7a x86_64" bash tools/build-stockfish.sh
./gradlew assembleRelease -PallAbis=true
```

## Game sounds

The game sounds are made by a script, so the repository holds no sound files
from another author. The six `.ogg` files in `feature-play/src/main/res/raw`
are generated from `tools/make-sounds.py`.

You need Python 3.9 or newer with these packages:

```bash
pip install numpy soundfile
```

To make the sounds again:

```bash
python tools/make-sounds.py
```

The script also writes `.wav` files to `tools/sound-previews/` so you can
listen on a computer. That folder is not committed and not part of the app.
The script checks the length, the peak level and the total size of every
file, and it stops with an error if a limit is broken.

## Puzzle data

The bundled puzzle set is `core-data/src/main/assets/puzzles.db`, about 20,000
puzzles from the Lichess open puzzle database (CC0-1.0, see `THIRD_PARTY.md`).
The raw CSV is large, git-ignored and not committed. To make the database again,
download `lichess_db_puzzle.csv.zst` from https://database.lichess.org/, unpack
it to `lichess_db_puzzle.csv/lichess_db_puzzle.csv`, and run:

```bash
pip install chess
python tools/make-puzzles.py
```

The script picks puzzles evenly over ratings 400 to 2500, prefers high
popularity and play count and low rating deviation, mixes themes, checks every
puzzle with python-chess, and stops with an error if the database is 5 MB or
more. The CSV FEN is before the opponent's first move. The script plays that
move and stores the FEN for the solver plus the remaining moves. It also writes
`puzzles.version`; bump `DATA_VERSION` in the script when the data changes.

On the phone, the asset is copied to private storage on first use. It is copied
again only when `puzzles.version` changes. The copy goes to a temp file and is
then renamed, so a killed app never leaves a half file. The player rating and
puzzle progress are stored in the main Room database, keyed by puzzle id, so
a puzzle data update keeps them.

## Puzzles

Tap **Puzzles** on the home screen.

- **Normal:** rated puzzles one after another. A right move gets the
  opponent's reply by itself. A wrong move gives a gentle message and resets
  the board for a retry; the first wrong move records a rated fail. The first
  clean solve changes the rating.
- **Themes:** pick a theme (fork, pin, skewer, mate in 1, mate in 2, back
  rank, endgame) and see solved counts. Theme practice uses the same rating
  rules as Normal.
- **Daily:** one offline puzzle for each date, with its own daily streak. It
  never changes the rating.
- **Hint and solution:** Hint first shows the piece, then the arrow. A hint
  makes the attempt unrated and breaks the solve streak. Show solution ends
  the attempt and shows the moves.
- **My mistakes:** puzzles made from your own mistakes in reviewed games.
  The board faces you and shows "You played X here". An accepted move or any
  checkmate solves. A wrong move gives a gentle message and a retry; Hint and
  Show solution work as in other puzzles. The rating does not change. A missed
  puzzle comes back the same day; a solved puzzle comes back after 1, 3, 7 and
  14 days. The button opens that game's review at that move. The engine check
  runs in the background with progress and Cancel, one engine at a time, and
  stops when you leave the screen or the app goes to the background.
- **Storage:** rating, streaks, puzzle progress and mistake puzzles are in the
  main Room database (schema version 10). Each mode keeps its own unfinished
  attempt.

Known limits: the puzzle set is fixed at about 20,000 Lichess puzzles. My
mistakes use only your own Mistake and Blunder moves from reviewed games you
played, not imported games, and the same position only once. The engine check
uses the top 3 lines, depth 16 or 2000 ms, and accepts moves within 5
win-probability points of the best. Dates use UTC day numbers. Text is English
only; phone checks are not done yet.

## Openings and opening trainer

The bundled opening names are in `core-data/src/main/assets/openings.txt`,
made from the Lichess chess-openings dataset (CC0-1.0, see `THIRD_PARTY.md`).
It has 3,865 positions with an ECO code and an English name. Lookup is by
position: board, side to move, castling, and en passant only when a legal en
passant capture is possible. Transpositions find the same opening. The latest
known name stays after the game leaves theory. Play shows the name in a fixed
one-line band, so the board does not move or resize. Review shows the name at
the shown move, including imported games. A game from a custom FEN shows no
name. The asset loads off the main thread.

To rebuild the asset, copy `a.tsv` to `e.tsv` from
https://github.com/lichess-org/chess-openings into a git-ignored folder and run
`python tools/make-openings.py` (needs `pip install chess`).

Tap **Openings** on the home screen for the trainer.

- **8 lines** are in `core-data/src/main/assets/opening_lines.tsv`: Italian
  Game, London System, Queen's Gambit, Ruy Lopez (White) and Caro-Kann
  Defense, French Defense, Sicilian Defense, King's Indian Defense (Black).
  Each line is 6 to 7 moves and has one short original sentence.
- **Due today:** the list shows how many lines are due today. New lines are
  due today.
- **Learn:** shows each move with an arrow. Next move and Back one move step
  through the line.
- **Practice:** play your moves from memory. The app plays the other side and
  the board faces you. A wrong move shows for about 1 second, then is taken
  back with a gentle message; input and Hint are blocked meanwhile. Leaving
  the line cancels the takeback; rotation keeps the timer. A move that is a
  known opening move but not in this line gets its own message. Neither counts
  as learned.
- **Hint:** shows the arrow for the next move. The attempt is not remembered.
- **Spaced repetition:** a missed, hinted or book-move-outside line comes back
  the same day. A clean remembered line comes back after 1, then 3, then 7,
  then 14 days. Progress is in Room table `opening_progress` (schema version
  9, migration `8 -> 9`) and survives rotation and restart. Days use UTC day
  numbers.

Tap **Explore openings** on the trainer line list for the offline opening
explorer. It uses only the bundled `openings.txt` data and no engine. The board
goes from the start position, and lists the legal moves whose new position is
in the opening data, with the ECO code and name that move reaches. Tap a move
to play it; the name above the board and the move path change. **Back one move**
and **Start again** step back through the shown moves. The board puts White at
the bottom.

Known limits: the trainer has only the 8 fixed lines and no reset button; the
London line leaves the bundled data early and keeps its last known name,
"Queen's Pawn Game: London System"; the explorer shows only moves in the
bundled data (3,865 positions), has no search box and always puts White at the
bottom; all text is English only; large text, landscape, Kids/Adult wording and
screen reader labels are checked in code and resources only, not on a phone yet.

## Modules

| Module | What it does |
|---|---|
| `app` | Application shell, single activity, screen routing |
| `core-chess` | Board, moves, FEN/PGN, game result. Pure Kotlin |
| `core-engine` | Stockfish process, UCI parser, analysis API, bot strength mapping |
| `core-data` | Room database (version 10: saved games, game reviews, puzzle progress, mistake puzzles and progress, opening progress), settings, repositories and data files (bots, puzzles, openings, opening trainer lines) |
| `ui-theme` | Themes and accessibility |
| `ui-board` | Shared chessboard UI, move strip and arrow overlay |
| `feature-play` | Play against a bot, hints, sounds, My games, PGN/FEN import and export, bot picker and reactions |
| `feature-review` | Analysis board, game review, labels, accuracy, graph, key moments, variations |
| `feature-puzzles` | Puzzle trainer, rating, theme practice, daily puzzle, My mistakes puzzles, hints and solution |
| `feature-openings` | Opening trainer: Learn with arrows, Practice from memory, spaced repetition; offline opening explorer |

Bots are not a separate module: their data is in `core-data`, their strength
logic is in `core-engine`, and their UI is in `feature-play`.
Opening names are shared from `core-data` through `OpeningBook`, so Play,
Review and the trainer use one lookup.
Planned modules, one per milestone: `feature-learn` and `feature-commentary`
(later). See `CHESS_APP_SPEC.md` section 4 for the module plans.

## Before release

- Trademark check for the name KuttyKnight and the icon.
- Release signing key: create it, keep it in GitHub secrets and in a safe
  backup, and record who holds it. Never commit it.
- Android developer verification for the app and the signing identity.
- Public repo: check the history for secrets, keystores and private data;
  `LICENSE`, `README.md` and `THIRD_PARTY.md` must be current.
- CI artifact retention: keep debug APKs from GitHub Actions for 30 days;
  keep release APKs and their checksums for good.
- Low-end phone test: run the release build on a 2 GB RAM, Android 7+ phone.
  Check memory (engine hash 16 MB or less), cold start under 3 seconds, review
  time, and APK size under ~100 MB.
- Icon: check the final launcher icon and splash logo on a phone.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).

Third-party code and data are listed in [THIRD_PARTY.md](THIRD_PARTY.md).
