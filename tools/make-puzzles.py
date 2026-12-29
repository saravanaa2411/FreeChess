#!/usr/bin/env python3
"""Build the bundled puzzle database from the Lichess puzzle CSV.

Source: https://database.lichess.org/ (file lichess_db_puzzle.csv.zst, CC0-1.0).
The raw CSV is large and stays git-ignored:
    curl -fL -o lichess_db_puzzle.csv.zst https://database.lichess.org/lichess_db_puzzle.csv.zst
    zstd -d lichess_db_puzzle.csv.zst
    move lichess_db_puzzle.csv into lichess_db_puzzle.csv/lichess_db_puzzle.csv

Run:  python tools/make-puzzles.py
      python tools/make-puzzles.py --csv path/to.csv --out path/to/puzzles.db

Selection (deterministic, same CSV gives the same database):
- 20,000 puzzles spread evenly over 21 rating bands from 400 to 2500
  (100 points each; the last band ends at 2500).
- Only puzzles with low rating deviation (<= 120), high popularity (>= 80)
  and many plays (>= 100) are candidates. Inside each band the score
  popularity*200 + min(plays, 100000)//5 - rd*10 ranks them.
- Up to 3 best puzzles for every theme are taken first in each band, rarest
  themes first, so the set has a mix of tactical, mate and endgame themes.
  The rest of each band is filled by the best score.
- The CSV FEN is BEFORE the opponent's first move. The first move in Moves is
  the opponent's setup move. The script plays it, stores the resulting FEN
  (solver to move) and stores the remaining moves (solver's move first).
- Every stored puzzle is checked with python-chess: the setup move and all
  solution moves must be legal from the stored FEN.
- The script writes puzzles.version next to the database. Bump DATA_VERSION
  when the data changes, so the app copies the new asset on the next start.

Tool dependency only (not shipped in the app): python-chess (GPL-3.0).
"""

from __future__ import annotations

import argparse
import csv
import heapq
import os
import sqlite3
import sys
from pathlib import Path

try:
    import chess
except ImportError:  # pragma: no cover
    sys.exit("python-chess is needed: pip install chess")


RATING_MIN = 400
RATING_MAX = 2500
BAND_WIDTH = 100
BANDS = 21  # bands 400-499 ... 2400-2500 (last band keeps rating 2500)
TARGET_COUNT = 20_000
MAX_BYTES = 5_000_000
# Bump this when the puzzle data changes. The app copies the asset again when it changes.
DATA_VERSION = 2

MIN_RD = 120
MIN_POPULARITY = 80
MIN_PLAYS = 100

THEME_SLOTS = 3
THEME_KEEP = 8
OVERALL_KEEP = 3000

LICENSE_NAME = "CC0-1.0"
SOURCE_URL = "https://database.lichess.org/"


def band_of(rating: int) -> int:
    band = (rating - RATING_MIN) // BAND_WIDTH
    return max(0, min(BANDS - 1, band))


def quality(rating_deviation: int, popularity: int, plays: int) -> int:
    return popularity * 200 + min(plays, 100_000) // 5 - rating_deviation * 10


def push_top(heap: list, item: tuple, limit: int) -> None:
    if len(heap) < limit:
        heapq.heappush(heap, item)
    elif (item[0], item[1]) > (heap[0][0], heap[0][1]):
        heapq.heapreplace(heap, item)


def read_candidates(csv_path: Path):
    overall = [[] for _ in range(BANDS)]
    theme_heaps: dict[tuple[int, str], list] = {}
    theme_counts: dict[str, int] = {}

    with csv_path.open(newline="", encoding="utf-8") as handle:
        reader = csv.DictReader(handle)
        for row in reader:
            try:
                rating = int(row["Rating"])
                rd = int(row["RatingDeviation"])
                popularity = int(row["Popularity"])
                plays = int(row["NbPlays"])
            except (KeyError, TypeError, ValueError):
                continue
            if not (RATING_MIN <= rating <= RATING_MAX):
                continue
            if rd > MIN_RD or popularity < MIN_POPULARITY or plays < MIN_PLAYS:
                continue
            moves_text = (row.get("Moves") or "").strip()
            if len(moves_text.split()) < 2:
                continue
            fen = (row.get("FEN") or "").strip()
            puzzle_id = (row.get("PuzzleId") or "").strip()
            themes = [theme for theme in (row.get("Themes") or "").split() if theme]
            if not puzzle_id or not fen or not themes:
                continue

            band = band_of(rating)
            score = quality(rd, popularity, plays)
            entry = (puzzle_id, fen, moves_text, rating, rd, popularity, plays, themes)
            item = (score, puzzle_id, entry)

            push_top(overall[band], item, OVERALL_KEEP)
            for theme in themes:
                theme_counts[theme] = theme_counts.get(theme, 0) + 1
                heap = theme_heaps.setdefault((band, theme), [])
                push_top(heap, item, THEME_KEEP)

    return overall, theme_heaps, theme_counts


def convert(entry) -> tuple | None:
    """Plays the opponent's setup move and checks the solution from the new FEN."""
    puzzle_id, fen, moves_text, rating, rd, popularity, plays, themes = entry
    tokens = moves_text.split()
    if len(tokens) < 2:
        return None
    try:
        board = chess.Board(fen)
    except ValueError:
        return None
    if not board.is_valid():
        return None
    try:
        setup = chess.Move.from_uci(tokens[0])
    except ValueError:
        return None
    if not board.is_legal(setup):
        return None
    board.push(setup)
    # The solver must have a move now, so the game cannot be over.
    if board.is_game_over():
        return None

    solution = tokens[1:]
    probe = board.copy()
    for text in solution:
        try:
            move = chess.Move.from_uci(text)
        except ValueError:
            return None
        if not probe.is_legal(move):
            return None
        probe.push(move)

    # board.fen() has the solver to move: the correct FEN for the puzzle trainer.
    # The setup move is stored too, so the trainer can show it as the last move.
    return (
        puzzle_id,
        board.fen(),
        " ".join(solution),
        rating,
        rd,
        popularity,
        plays,
        themes,
        setup.uci(),
    )


def select(overall, theme_heaps, theme_counts, target_count: int) -> list:
    base, extra = divmod(target_count, BANDS)
    targets = [base + (1 if band < extra else 0) for band in range(BANDS)]
    # Rarest themes first, so rare themes get their slots before shared candidates fill up.
    theme_order = sorted(theme_counts, key=lambda theme: (theme_counts[theme], theme))

    picked = []
    replaced = 0
    for band in range(BANDS):
        stream = []
        seen_theme_pick: set[str] = set()
        for theme in theme_order:
            heap = theme_heaps.get((band, theme))
            if not heap:
                continue
            for item in sorted(heap, key=lambda item: (-item[0], item[1]))[:THEME_SLOTS]:
                if item[1] not in seen_theme_pick:
                    seen_theme_pick.add(item[1])
                    stream.append(item)
        for item in sorted(overall[band], key=lambda item: (-item[0], item[1])):
            if item[1] not in seen_theme_pick:
                seen_theme_pick.add(item[1])
                stream.append(item)

        seen: set[str] = set()
        band_picked = []
        for _score, puzzle_id, entry in stream:
            if puzzle_id in seen:
                continue
            seen.add(puzzle_id)
            converted = convert(entry)
            if converted is None:
                replaced += 1
                continue
            band_picked.append(converted)
            if len(band_picked) == targets[band]:
                break
        if len(band_picked) < targets[band]:
            raise SystemExit(
                f"Only {len(band_picked)} valid puzzles in band {band} "
                f"({RATING_MIN + band * BAND_WIDTH}); need {targets[band]}"
            )
        picked.extend(band_picked)
    if replaced:
        print(f"Skipped {replaced} candidates that failed the legality check")
    return picked


def write_database(out_path: Path, puzzles: list) -> None:
    puzzles.sort(key=lambda puzzle: (puzzle[3], puzzle[0]))  # rating, then Lichess id
    themes = sorted({theme for puzzle in puzzles for theme in puzzle[7]})
    theme_id = {name: index + 1 for index, name in enumerate(themes)}

    out_path.parent.mkdir(parents=True, exist_ok=True)
    temp_path = out_path.with_suffix(out_path.suffix + ".tmp")
    if temp_path.exists():
        temp_path.unlink()

    connection = sqlite3.connect(temp_path)
    connection.execute("PRAGMA page_size = 4096")
    connection.execute("PRAGMA journal_mode = OFF")
    connection.execute("PRAGMA synchronous = OFF")
    connection.execute("PRAGMA user_version = 1")
    connection.executescript(
        """
        CREATE TABLE info (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        ) WITHOUT ROWID;
        CREATE TABLE themes (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL UNIQUE
        );
        CREATE TABLE puzzles (
            num INTEGER PRIMARY KEY,
            id TEXT NOT NULL UNIQUE,
            fen TEXT NOT NULL,
            moves TEXT NOT NULL,
            rating INTEGER NOT NULL,
            rating_deviation INTEGER NOT NULL,
            popularity INTEGER NOT NULL,
            plays INTEGER NOT NULL,
            setup_move TEXT
        );
        CREATE INDEX puzzles_by_rating ON puzzles(rating, num);
        CREATE TABLE puzzle_themes (
            num INTEGER NOT NULL,
            theme_id INTEGER NOT NULL,
            PRIMARY KEY (num, theme_id)
        ) WITHOUT ROWID;
        CREATE INDEX puzzle_themes_by_theme ON puzzle_themes(theme_id, num);
        """
    )

    info = [
        ("schema_version", "1"),
        ("data_version", str(DATA_VERSION)),
        ("count", str(len(puzzles))),
        ("source", "Lichess open puzzle database (lichess_db_puzzle.csv)"),
        ("source_url", SOURCE_URL),
        ("license", LICENSE_NAME),
        ("license_url", "https://creativecommons.org/publicdomain/zero/1.0/"),
        ("generator", "tools/make-puzzles.py"),
        ("rating_min", str(RATING_MIN)),
        ("rating_max", str(RATING_MAX)),
        ("selection", "even 100-point rating bands, theme mix, high popularity/plays, low rating deviation"),
    ]
    connection.executemany("INSERT INTO info(key, value) VALUES (?, ?)", info)
    connection.executemany(
        "INSERT INTO themes(id, name) VALUES (?, ?)",
        [(theme_id[name], name) for name in themes],
    )

    puzzle_rows = []
    theme_rows = []
    for num, puzzle in enumerate(puzzles, start=1):
        puzzle_id, fen, moves_text, rating, rd, popularity, plays, puzzle_themes, setup_move = puzzle
        puzzle_rows.append((num, puzzle_id, fen, moves_text, rating, rd, popularity, plays, setup_move))
        for value in sorted({theme_id[theme] for theme in puzzle_themes}):
            theme_rows.append((num, value))

    connection.executemany(
        "INSERT INTO puzzles(num, id, fen, moves, rating, rating_deviation, popularity, plays, "
        "setup_move) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        puzzle_rows,
    )
    connection.executemany(
        "INSERT INTO puzzle_themes(num, theme_id) VALUES (?, ?)",
        theme_rows,
    )
    connection.commit()
    connection.execute("VACUUM")
    connection.close()

    if out_path.exists():
        out_path.unlink()
    os.replace(temp_path, out_path)
    version_path = out_path.with_name("puzzles.version")
    version_temp = version_path.with_name("puzzles.version.tmp")
    version_temp.write_text(f"{DATA_VERSION}\n", encoding="utf-8")
    os.replace(version_temp, version_path)


def summary(csv_path: Path, out_path: Path, puzzles: list) -> None:
    size = out_path.stat().st_size
    bands: dict[int, int] = {}
    themes: dict[str, int] = {}
    for puzzle in puzzles:
        bands[band_of(puzzle[3])] = bands.get(band_of(puzzle[3]), 0) + 1
        for theme in set(puzzle[7]):
            themes[theme] = themes.get(theme, 0) + 1
    print(f"CSV:   {csv_path}")
    print(f"Out:   {out_path}")
    print(f"Count: {len(puzzles)}")
    print("Per rating band:", ", ".join(f"{RATING_MIN + b * BAND_WIDTH}-{RATING_MIN + b * BAND_WIDTH + BAND_WIDTH - 1}: {bands.get(b, 0)}" for b in range(BANDS)))
    print(f"Themes in set: {len(themes)}; top: " + ", ".join(f"{name}={count}" for name, count in sorted(themes.items(), key=lambda item: (-item[1], item[0]))[:12]))
    print(f"Size:  {size} bytes ({size / 1_000_000:.2f} MB)")
    if size > MAX_BYTES:
        raise SystemExit(f"Database is {size} bytes, over the {MAX_BYTES} byte limit")


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--csv", type=Path, default=root / "lichess_db_puzzle.csv" / "lichess_db_puzzle.csv")
    parser.add_argument("--out", type=Path, default=root / "core-data" / "src" / "main" / "assets" / "puzzles.db")
    parser.add_argument("--count", type=int, default=TARGET_COUNT)
    args = parser.parse_args()

    if not args.csv.is_file():
        raise SystemExit(f"CSV not found: {args.csv}")
    if args.count < BANDS:
        raise SystemExit("--count must be at least the number of rating bands")

    print("Reading candidates...", flush=True)
    overall, theme_heaps, theme_counts = read_candidates(args.csv)
    print("Selecting and checking puzzles...", flush=True)
    puzzles = select(overall, theme_heaps, theme_counts, args.count)
    print("Writing database...", flush=True)
    write_database(args.out, puzzles)
    summary(args.csv, args.out, puzzles)


if __name__ == "__main__":
    main()
