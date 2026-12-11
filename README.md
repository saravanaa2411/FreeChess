# Chess Teacher

A free, offline chess teacher for Android. It teaches chess from first move to
master level: lessons, puzzles, openings, bots and game review.

- No accounts.
- No ads.
- No network permission at all.
- Everything runs on the phone.

Working name: **ChessTeacher**. The final name is chosen before the release.

## Status

Milestone M0 (project setup) is in progress. The app opens one screen with the
text "Chess Teacher". There is no board and no engine yet.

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
