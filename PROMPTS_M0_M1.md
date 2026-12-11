# Prompts for M0 and M1

Give these to opencode/freebuff **one at a time**, in order. Commit after each one works.
Start every session with: "Read AGENTS.md and CHESS_APP_SPEC.md first."

---

## M0 — Setup

### P0.1 Project skeleton
```
Create the Android project skeleton per CHESS_APP_SPEC.md section 4.
Kotlin, Jetpack Compose, Material 3, minSdk 24, Gradle Kotlin DSL with a version catalog.
Modules: app, core-chess, core-engine, core-data, ui-theme, feature-play.
core-chess and core-engine must be plain Kotlin/Android libraries with no UI.
The app shows a simple screen with the text "Chess Teacher".
Do NOT add the INTERNET permission.
Run assembleDebug and test, then summarize.
```

### P0.2 Repo files
```
Add: LICENSE (GPLv3), README.md (what the project is, how to build, status),
THIRD_PARTY.md (empty table: name, license, use), .gitignore for Android,
and a GitHub Actions workflow that runs assembleDebug and test on every push
and uploads the debug APK as an artifact.
```

---

## M1 — Board and play vs Stockfish

### P1.1 Stockfish spike (do this FIRST, before any UI)
```
In core-engine, get Stockfish running on Android. Goal: prove it works, nothing more.
Approach: build Stockfish from source with the NDK/CMake (or use prebuilt
arm64-v8a, armeabi-v7a and x86_64 binaries with a clear license), package them so they are placed in
the app's nativeLibraryDir (jniLibs, extractNativeLibs=true), and launch the right one with
ProcessBuilder. All three ABIs are required, because the emulator is x86_64.
Send "uci" and "isready" and log the replies.
Add a temporary debug button in the app that shows the replies on screen.
Explain exactly where the Stockfish source/binary came from and its license.
Add it to THIRD_PARTY.md. Test on emulator and tell me what I must test on a real phone.
```

### P1.2 UCI parser
```
In core-engine, write a UCI parser with unit tests. Parse: "uciok", "readyok",
"bestmove e2e4 ponder e7e5", and "info depth .. score cp/mate .. pv .." lines
into data classes. Pure Kotlin, no Android imports. Include tests for mate scores,
negative scores, multipv, and malformed lines.
```

### P1.3 Engine API
```
In core-engine, build EngineManager on top of the Stockfish process with this interface:
suspend fun start(), suspend fun stop(),
suspend fun bestMove(fen: String, limits: SearchLimits): String,
fun analyze(fen: String, depth: Int, multiPv: Int): Flow<EngineInfo>,
fun setStrength(elo: Int?).
Rules: all I/O on a background dispatcher, cancel searches cleanly with "stop",
one search at a time, process killed on stop(). Add tests with a fake process.
```

### P1.4 Chess rules wrapper
```
In core-chess, wrap chesslib (check its license first) behind our own interface
GameState: legalMoves(), makeMove(), undo(), toFen(), toPgn(), result detection
(checkmate, stalemate, 50-move, threefold, insufficient material).
The rest of the app must not import chesslib directly.
Add tests including castling, en passant, promotion, and each draw type.
```

### P1.5 Board UI
```
In feature-play, build a Compose chessboard.
Tap-to-move and drag, legal-move dots, last-move highlight, check highlight,
promotion picker, flip board. Use simple placeholder pieces (Unicode or open-licensed SVG,
record the license). Board must scale to screen size, with big touch targets.
UI state comes from a ViewModel with StateFlow. No engine yet: two humans on one phone.
```

### P1.6 Play vs engine
```
Connect the board to EngineManager. User picks color and a Level control (1-20).
Show the approximate Elo as a label only, not as a true rating.
Map levels to Elo ~400-3200: use UCI_LimitStrength and UCI_Elo for 1320 and above;
for lower levels use Skill Level plus short move time plus occasional picking of a
weaker move from MultiPV. Put the mapping in one small, tested file.
Add: new game, resign, undo (takes back both moves), show game result.
The engine must never block the UI.
```

### P1.7 Save and resume
```
In core-data, add Room storage for games (PGN, result, date, bot/level).
Auto-save after every move. On app start, offer to resume the unfinished game.
Add a simple "My games" list screen. Include a migration-safe schema export.
```

### P1.8 Hardening
```
Review the engine lifecycle: kill the Stockfish process when the app is backgrounded
or destroyed, restart it cleanly when needed, set Hash size by device RAM,
and handle process crash without crashing the app. Add tests where possible and list
what I must test manually on a low-end phone.
```

---

## After M1
Come back to me with: what worked, what broke, and the agent's summary.
We will write the M2 (bots) prompts next.
