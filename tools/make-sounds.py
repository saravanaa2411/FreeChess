"""Makes the soft game sounds of the app.

The sounds are synthesized here, so no other author and no other license is
involved. They are soft, low sounds: a tap on a wooden board with a cloth on
it, not a beep. There is no musical tone in a move and no high frequency.

Run this file from the repository root:

    python tools/make-sounds.py

Needs Python 3.9 or newer with these packages:

    pip install numpy soundfile

`soundfile` needs the libsndfile library. It comes with the pip wheel on
Windows and macOS. On Linux, install it with your package manager
(for example `apt install libsndfile1`).

The script writes six OGG Vorbis files into feature-play/src/main/res/raw
and six WAV previews into tools/sound-previews (not used by the app, so you
can listen on a computer). When it is done, it reads the OGG files back and
fails if a file is 0.6 s or longer, if a peak is above its target, or if all
the files together are 100 KiB or more.
"""

from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 22050
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "feature-play" / "src" / "main" / "res" / "raw"
PREVIEW = ROOT / "tools" / "sound-previews"

MAX_SECONDS = 0.6
MAX_TOTAL_KIB = 100.0
DB_TOLERANCE = 1.0

# Peak level of each file, in dBFS. A move must be quiet and a game over calm.
PEAKS = {
    "move": -20.0,
    "capture": -17.0,
    "check": -19.0,
    "castle": -19.0,
    "promotion": -19.0,
    "game_over": -20.0,
}


def biquad(wave, b0, b1, b2, a0, a1, a2):
    """A second-order filter, one sample at a time."""
    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0
    out = np.zeros_like(wave)
    x1 = x2 = y1 = y2 = 0.0
    for i, x in enumerate(wave):
        y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out[i] = y
        x2, x1, y2, y1 = x1, x, y1, y
    return out


def lowpass(wave, freq, passes=2):
    """Removes everything above about [freq] Hz. Two passes give a soft slope."""
    w0 = 2.0 * np.pi * freq / RATE
    alpha = np.sin(w0) / (2.0 * 0.7071)
    cos = np.cos(w0)
    b0 = (1.0 - cos) / 2.0
    b1 = 1.0 - cos
    for _ in range(passes):
        wave = biquad(wave, b0, b1, b0, 1.0 + alpha, -2.0 * cos, 1.0 - alpha)
    return wave


def bandpass(wave, low, high, passes=2):
    """Keeps only the band from [low] to [high] Hz."""
    center = np.sqrt(low * high)
    q = center / (high - low)
    w0 = 2.0 * np.pi * center / RATE
    alpha = np.sin(w0) / (2.0 * q)
    cos = np.cos(w0)
    for _ in range(passes):
        wave = biquad(wave, alpha, 0.0, -alpha, 1.0 + alpha, -2.0 * cos, 1.0 - alpha)
    return wave


def ramp(n, seconds, up=True):
    """A 2 ms style fade, so no sample jumps and there is no click."""
    length = max(1, int(RATE * seconds))
    curve = 0.5 - 0.5 * np.cos(np.pi * np.arange(length) / length)
    out = np.ones(n) if up else np.zeros(n)
    if up:
        out[:length] = curve
    else:
        out[n - length:] = curve[::-1]
    return out


def tap(seconds, seed, body_freq, tap_level=1.0, body_level=0.3, decay=0.014):
    """A short, soft wooden tap. A noise burst plus a faint low body."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    rng = np.random.default_rng(seed)

    burst = bandpass(rng.standard_normal(n), 600.0, 2500.0)
    burst *= np.exp(-t / decay) * tap_level

    body = np.sin(2.0 * np.pi * body_freq * t) * np.exp(-t / 0.022) * body_level

    wave = burst + body
    wave *= ramp(n, 0.002, up=True) * ramp(n, 0.008, up=False)
    return lowpass(wave, 4000.0)


def soft_tone(seconds, freq, target, attack, level=1.0):
    """A quiet sine tone with a slow attack and a smooth fade out."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    phase = 2.0 * np.pi * np.cumsum(np.full(n, freq) / RATE) if target is None else \
        2.0 * np.pi * np.cumsum(np.linspace(freq, target, n) / RATE)
    wave = np.sin(phase) * level
    return wave * ramp(n, attack, up=True) * ramp(n, seconds / 2.0, up=False)


def place(total, start, part):
    """Puts [part] into a buffer of [total] samples at [start] seconds."""
    out = np.zeros(total)
    first = int(RATE * start)
    end = min(total, first + len(part))
    out[first:end] += part[: end - first]
    return out


def silence(seconds):
    return np.zeros(int(RATE * seconds))


def normalize(wave, peak_db):
    """Sets the highest sample of [wave] to [peak_db] dBFS."""
    peak = np.max(np.abs(wave))
    if peak > 0.0:
        wave = wave * (10.0 ** (peak_db / 20.0) / peak)
    return np.clip(wave, -1.0, 1.0)


def make(name, wave, peak_db):
    wave = normalize(wave, peak_db).astype(np.float32)
    sf.write(OUT / f"{name}.ogg", wave, RATE, format="OGG", subtype="VORBIS")
    sf.write(PREVIEW / f"{name}.wav", wave, RATE, format="WAV", subtype="PCM_16")


def build():
    sounds = {}

    # A move: one very short, soft tap. No tone at all.
    sounds["move"] = tap(0.07, seed=11, body_freq=190.0, body_level=0.22)

    # A capture: the same tap, firmer and a little longer.
    sounds["capture"] = tap(0.11, seed=12, body_freq=165.0, tap_level=1.15,
                            body_level=0.34, decay=0.020)

    # Castling: two soft taps about 90 ms apart, the second a little lower.
    first = tap(0.07, seed=13, body_freq=210.0, body_level=0.24)
    second = tap(0.07, seed=14, body_freq=160.0, body_level=0.26)
    sounds["castle"] = place(int(RATE * 0.16), 0.0, first) + \
        place(int(RATE * 0.16), 0.09, second)

    # Check: a tap, then one very quiet low tone. No rising jingle.
    n = int(RATE * 0.23)
    sounds["check"] = place(n, 0.0, tap(0.07, seed=15, body_freq=200.0, body_level=0.22)) + \
        place(n, 0.08, soft_tone(0.15, 392.0, None, attack=0.020, level=0.22))

    # Promotion: a tap, then a quiet glide up a few semitones.
    n = int(RATE * 0.20)
    sounds["promotion"] = place(n, 0.0, tap(0.07, seed=16, body_freq=205.0, body_level=0.22)) + \
        place(n, 0.05, soft_tone(0.15, 392.0, 523.0, attack=0.030, level=0.20))

    # Game over: three very quiet low tones. Calm, not dramatic.
    n = int(RATE * 0.52)
    sounds["game_over"] = (
        place(n, 0.00, soft_tone(0.18, 349.0, None, attack=0.045, level=0.30))
        + place(n, 0.17, soft_tone(0.18, 330.0, None, attack=0.045, level=0.30))
        + place(n, 0.34, soft_tone(0.18, 294.0, None, attack=0.045, level=0.32))
    )
    # A very quiet tap starts the end of the game, like the last move.
    sounds["game_over"] += place(n, 0.0, tap(0.08, seed=17, body_freq=180.0, body_level=0.16))

    for name, wave in sounds.items():
        make(name, wave, PEAKS[name])


def check():
    """Reads the files back and fails if a limit is broken."""
    problems = []
    total = 0
    for name, peak_db in PEAKS.items():
        path = OUT / f"{name}.ogg"
        wave, rate = sf.read(path, dtype="float32")
        seconds = len(wave) / rate
        peak = 20.0 * np.log10(max(float(np.max(np.abs(wave))), 1e-9))
        size = path.stat().st_size
        total += size
        print(f"{name:11s} {seconds * 1000:6.0f} ms  peak {peak:6.1f} dBFS  "
              f"target {peak_db:6.1f}  {size / 1024:5.1f} KiB")
        if seconds >= MAX_SECONDS:
            problems.append(f"{name}: {seconds:.3f} s is too long")
        if peak > peak_db + DB_TOLERANCE:
            problems.append(f"{name}: peak {peak:.1f} dBFS is too high")
    print(f"total {total / 1024:.1f} KiB")
    if total >= MAX_TOTAL_KIB * 1024:
        problems.append(f"total {total / 1024:.1f} KiB is too big")
    return problems


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    build()
    problems = check()
    if problems:
        raise SystemExit("sound check failed: " + "; ".join(problems))
    print("sound check passed")


if __name__ == "__main__":
    main()
