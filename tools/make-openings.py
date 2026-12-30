#!/usr/bin/env python3
"""Build the bundled opening-name asset from the lichess-org/chess-openings dataset.

Source: https://github.com/lichess-org/chess-openings (CC0-1.0).
License check: README.md says the data set is in the public domain and, insofar as
it qualifies for copyright, is released under the CC0 Public Domain Dedication;
COPYING.txt holds the CC0 1.0 Universal legal text.

The raw dataset files are small and stay git-ignored:
    git clone --depth 1 https://github.com/lichess-org/chess-openings lichess_openings
    or download a.tsv, b.tsv, c.tsv, d.tsv and e.tsv into lichess_openings/

Run:  python tools/make-openings.py
      python tools/make-openings.py --source path/to/dir --out path/to/openings.txt

What it does:
- Reads a.tsv .. e.tsv (columns: eco, name, pgn). Each PGN is a known move line.
- Replays every line with python-chess and checks that every move is legal.
- Turns the final position into a position key:
      piece placement, side to move, castling rights,
      en passant square only when a legal en passant capture is possible.
  The key does not depend on the move order, so transpositions match.
- Writes a compact asset of position key -> ECO code and name, one entry per line,
  tab separated. The app parses it off the main thread on first use.
- Writes a test fixture with eco, name and the UCI moves of every dataset line, so
  the app tests can replay every line with the app's own move generator and check
  that the final position maps to the same ECO code and name.

Tool dependency only (not shipped in the app): python-chess (GPL-3.0).
"""

from __future__ import annotations

import argparse
import io
import sys
from pathlib import Path

try:
    import chess
    import chess.pgn
except ImportError:  # pragma: no cover
    sys.exit("python-chess is needed: pip install chess")

FILES = ("a.tsv", "b.tsv", "c.tsv", "d.tsv", "e.tsv")
MAX_BYTES = 600_000


def position_key(board: chess.Board) -> str:
    """Board, side to move, castling, and en passant only for a legal ep capture."""
    placement = board.board_fen()
    side = "w" if board.turn == chess.WHITE else "b"
    castling = board.castling_xfen()
    if board.ep_square is not None and board.has_legal_en_passant():
        en_passant = chess.square_name(board.ep_square)
    else:
        en_passant = "-"
    return f"{placement} {side} {castling} {en_passant}"


def read_lines(source: Path):
    rows = []
    for name in FILES:
        path = source / name
        if not path.is_file():
            raise SystemExit(f"Dataset file not found: {path}")
        with path.open(encoding="utf-8") as handle:
            for number, line in enumerate(handle, start=1):
                text = line.rstrip("\r\n")
                if not text or text.startswith("eco\t"):
                    continue
                parts = text.split("\t")
                if len(parts) != 3:
                    raise SystemExit(f"{path}:{number}: expected 3 columns, got {len(parts)}")
                eco, opening_name, pgn = parts
                rows.append((eco.strip(), opening_name.strip(), pgn.strip(), f"{path.name}:{number}"))
    return rows


def build(rows):
    entries = {}
    fixtures = []
    skipped = 0
    for eco, name, pgn, where in rows:
        game = chess.pgn.read_game(io.StringIO(pgn))
        if game is None or game.errors:
            raise SystemExit(f"{where}: cannot read PGN: {pgn}")
        board = game.board()
        moves = []
        for move in game.mainline_moves():
            if not board.is_legal(move):
                raise SystemExit(f"{where}: illegal move {move.uci()} in {pgn}")
            board.push(move)
            moves.append(move.uci())
        if not moves:
            raise SystemExit(f"{where}: empty move line for {name}")
        if not eco or not name:
            raise SystemExit(f"{where}: empty ECO code or name")
        key = position_key(board)
        existing = entries.get(key)
        if existing is not None:
            if existing != (eco, name):
                # Same position, different name: keep the longer (more specific) name.
                if len(name) > len(existing[1]):
                    entries[key] = (eco, name)
                skipped += 1
            else:
                skipped += 1
            continue
        entries[key] = (eco, name)
        fixtures.append((eco, name, " ".join(moves)))
    return entries, fixtures, skipped


def write_asset(path: Path, entries: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".tmp")
    with temp.open("w", encoding="utf-8", newline="\n") as out:
        for key in sorted(entries):
            eco, name = entries[key]
            out.write(f"{key}\t{eco}\t{name}\n")
    temp.replace(path)


def write_fixture(path: Path, fixtures: list) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".tmp")
    with temp.open("w", encoding="utf-8", newline="\n") as out:
        for eco, name, moves in fixtures:
            out.write(f"{eco}\t{name}\t{moves}\n")
    temp.replace(path)


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--source", type=Path, default=root / "lichess_openings")
    parser.add_argument(
        "--out",
        type=Path,
        default=root / "core-data" / "src" / "main" / "assets" / "openings.txt",
    )
    parser.add_argument(
        "--lines",
        type=Path,
        default=root / "core-data" / "src" / "test" / "resources" / "openings_lines.tsv",
    )
    args = parser.parse_args()

    rows = read_lines(args.source)
    entries, fixtures, skipped = build(rows)
    write_asset(args.out, entries)
    write_fixture(args.lines, fixtures)

    size = args.out.stat().st_size
    fixture_size = args.lines.stat().st_size
    print(f"Source lines: {len(rows)}")
    print(f"Positions in asset: {len(entries)}")
    print(f"Duplicate position lines skipped: {skipped}")
    print(f"Asset: {args.out} ({size} bytes, {size / 1024:.0f} KiB)")
    print(f"Test fixture: {args.lines} ({fixture_size} bytes, {len(fixtures)} lines)")
    if size > MAX_BYTES:
        raise SystemExit(f"Opening asset is {size} bytes, over the {MAX_BYTES} byte limit")


if __name__ == "__main__":
    main()
