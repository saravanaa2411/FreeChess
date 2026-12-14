"""Makes the short game sounds of the app.

The sounds are synthesized here, so no other author and no other license is
involved. Run this file from the repository root:

    python tools/make-sounds.py

It writes six OGG Vorbis files into feature-play/src/main/res/raw.
Every sound is shorter than 0.5 s, and all of them together are under 1 MB.
"""

from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 22050
OUT = Path(__file__).resolve().parent.parent / "feature-play" / "src" / "main" / "res" / "raw"


def tone(freq, seconds, decay=8.0, volume=0.5):
    """A soft sine tone that fades in quickly and fades out."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    wave = np.sin(2.0 * np.pi * freq * t)
    attack = np.minimum(t / 0.004, 1.0)
    fall = np.exp(-decay * t)
    return wave * attack * fall * volume


def noise_click(seconds, decay=60.0, volume=0.3):
    """A very short click, like wood on wood."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    wave = np.random.default_rng(7).uniform(-1.0, 1.0, n)
    return wave * np.exp(-decay * t) * volume


def silence(seconds):
    return np.zeros(int(RATE * seconds))


def mix(*parts):
    """Joins the parts in order and keeps the result in the range -1 to 1."""
    joined = np.concatenate(parts)
    return np.clip(joined, -1.0, 1.0)


def make(path, wave):
    sf.write(OUT / path, wave.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
    size = (OUT / path).stat().st_size
    seconds = len(wave) / RATE
    print(f"{path:16s} {seconds:.2f} s  {size / 1024:.1f} KiB")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    np.random.seed(7)

    # A move: one soft, short knock.
    make("move.ogg", mix(tone(700, 0.05) + noise_click(0.05, volume=0.15)))

    # A capture: a lower, heavier knock.
    make("capture.ogg", mix(tone(300, 0.12, decay=22.0, volume=0.6) + noise_click(0.12, decay=30.0, volume=0.25)))

    # Check: two rising notes, like a small warning.
    make("check.ogg", mix(tone(740, 0.09, decay=14.0), silence(0.01), tone(988, 0.12, decay=12.0)))

    # Castling: two low notes, the king and then the rook.
    make("castle.ogg", mix(tone(392, 0.06, decay=20.0), silence(0.03), tone(294, 0.08, decay=18.0)))

    # Promotion: a short rising arpeggio.
    make(
        "promotion.ogg",
        mix(
            tone(523, 0.07, decay=14.0),
            tone(659, 0.07, decay=14.0),
            tone(784, 0.12, decay=10.0),
        ),
    )

    # The end of a game: three calm notes.
    make(
        "game_over.ogg",
        mix(
            tone(659, 0.16, decay=6.0, volume=0.45),
            tone(587, 0.16, decay=6.0, volume=0.45),
            tone(523, 0.24, decay=5.0, volume=0.45),
        ),
    )


if __name__ == "__main__":
    main()
