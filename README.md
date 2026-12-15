# Chess Teacher

A free, offline chess teacher for Android. It teaches chess from first move to
master level: lessons, puzzles, openings, bots and game review.

- No accounts.
- No ads.
- No network permission at all.
- Everything runs on the phone.

Working name: **ChessTeacher**. The final name is chosen before the release.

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
