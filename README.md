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

Milestone M1 (board and play vs Stockfish) is done in code. The app has an
interactive chessboard. You can play a game against Stockfish at Level 1 to 20,
choose your color, undo a move, start a new game or resign. The app saves the
game and resumes it when you open it again. It has hints, game sounds, Kids
mode and Adult mode, and a Settings screen. The temporary engine test screen
is still there.

The app was not yet tested on a phone. A full game on a device, and the app
closing the engine when it exits, must be checked on a phone.

The engine binaries are built from source. To rebuild them, run
`tools/build-stockfish.sh` with `ANDROID_NDK_HOME` set.

See [CHESS_APP_SPEC.md](CHESS_APP_SPEC.md) for the scope and the milestones.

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

## Modules

| Module | What it does |
|---|---|
| `app` | Application shell, single activity |
| `core-chess` | Board, moves, FEN/PGN, game result. Pure Kotlin |
| `core-engine` | Stockfish process and UCI parser |
| `core-data` | Room database and repositories |
| `ui-theme` | Themes and accessibility |
| `ui-board` | Shared chessboard UI |
| `feature-play` | Play against a bot |

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).

Third-party code and data are listed in [THIRD_PARTY.md](THIRD_PARTY.md).
