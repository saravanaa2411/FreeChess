# Prompts for M2 — Bots with personalities

Give these to opencode/freebuff **one at a time**, in order. Commit after each one works.
Start every session with: "Read AGENTS.md and CHESS_APP_SPEC.md first."

P2.1 to P2.10 are done. See "Known limits of M2" at the end.

---

## M2 — Bots with personalities

### P2.1 Bot data file (done)
```
Define 15-20 bots from about 400 to 3000 Elo in a JSON data file, with name,
avatar, bio, style and level, and add unit tests that load and check the file.
```
Done: `core-data/src/main/assets/bots.json`, `Bot.kt`, `BotParser.kt`,
`BotCatalogTest.kt`.

### P2.2 Bot picker (done)
```
Show the bots from bots.json with avatar, name, bio, style and Elo in the
start dialog, hide Level, store picker state in the ViewModel, add tests, and
change nothing else.
```

### P2.3 Save the bot with the game (done)
```
Store the bot id with each saved game, so resume and the "My games" list show
the bot's name and avatar, not only a level. Keep old saved games that have no
bot id working. Add a Room migration if the schema changes, and tests for the
new field and the old rows. Change nothing else.
```

Done: `bot_id` column, `ChessDatabase.VERSION = 2`, `ChessMigrations.MIGRATION_1_2`,
`saved_games` bot id, bot name and avatar in resume and "My games", bot picker and
Random color label fixes.

### P2.4 Opening preferences (done)
```
In core-data, add opening preferences to the bot JSON file: for some bots, a
small list of opening move sequences the bot likes, in UCI moves. Add a parser
field with tests that check the file and reject bad moves or bad FENs. Bots
with no list play any opening. Change nothing else.
```

### P2.5 Bot style in move choice (done)
```
In core-engine, add a pure, tested style step on top of LevelMapping. For an
aggressive bot, prefer a top MultiPV line that gives check, captures a piece or
attacks the king. For a defensive bot, prefer a quieter line. Keep the change
small and put all numbers in one constants table. A bot with style "balanced"
plays as before. Add unit tests for each style. Do not connect it to the UI yet.
```

### P2.6 Use the style and openings in a game (done)
```
Connect the bot's style and opening preferences to PlayViewModel. While the
game follows a known opening line, the bot plays that line. After the opening,
the engine move choice uses the bot's style. Keep the Level behavior for bots
with style "balanced". Add tests with the fake engine. Change nothing else.
```

### P2.7 Deliberate beginner mistakes (done)
```
Add "oops" mistakes for weak bots: with a small chance, a bot below about
1000 Elo picks a clearly weaker move from the top MultiPV lines, even when the
normal weak-move chance would not pick one. Put the chance in one constants
table and make it zero for strong bots. Add unit tests. Change nothing else.
```

### P2.8 Bot reaction messages data file (done)
```
Add a JSON data file for short bot reaction messages. Each bot has a few
messages for these moments: bot cheers (bot did well), bot teases (human
blundered), bot encourages (human did well), bot oops (bot made an oops move).
Keep each message short and friendly, in Kids and Adult wording. Write all
messages originally. Add a parser and unit tests that load and check the file.
Do not show messages in the UI yet.
```

### P2.9 Show reaction messages (done)
```
Show one bot reaction message in the play screen after the matching moment:
a bot oops, a human blunder, a human good move or a bot win. Pick the message
from the bot's data file without repeating the last one. Hide messages in Adult
mode when the mode says no extra messages, and keep them short. Messages never
go into the saved game and never leave the device. Add tests for the message
choice and the screen state. Change nothing else.
```
Done: `ReactionEvents`, `ReactionCoordinator`, play screen bubble, "Bot chat"
setting, cooldown and priority rules, tests. Messages stay in memory only.

### P2.10 Bots end to end (done)
```
Add a test that picks a bot, plays a full game with the fake engine and checks
that the bot's style, level and reaction messages show in the state. Then list
what must be checked by hand on a phone: pick a bot, see its bio and avatar,
play a game, see reaction messages, resume the game with the same bot. Run
./gradlew assembleDebug and ./gradlew test and summarize.
```
Done: one `StrengthLabels` table for all bot and Level approximate Elo labels,
data audit tests, code-drawn vector avatars, per-bot end-to-end tests with the
real data files, debug-only real Stockfish bot smoke action on the Engine test
screen, picker polish (Random bot, level without a bot, scroll-safe dialog) and
this documentation.

### Known limits of M2
- Opening lines have no per-line weights in the data yet; every line has equal weight.
- A bot can skip its book now and then (10% chance per move) even when a line matches.
- Mistake detection is a simple one-move check; it does not search deeper.
- Only levels 1-8 have a mistake profile; strong levels make no deliberate mistakes.
- Reaction messages exist only in English and are never saved with the game.
- Avatars are simple original vectors drawn in code; there are no illustration assets yet.
- Elo labels are approximate, not true ratings, and live in one table (`StrengthLabels`).
- Real-engine timing and the bot smoke test must be checked on a phone or emulator.

---

## After M2
Come back to me with: what worked, what broke, and the agent's summary.
We will write the M3 (review and analysis) prompts next.
