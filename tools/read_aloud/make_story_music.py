"""
Makes the "with music" version of every story: audio/story/<name>_music.ogg, the same reading as
<name>.ogg (made by make_audio.py) over a soft, slow music bed, with a few small sound effects
where the story calls for them: hooves on a bridge, a splash, a sparkle of magic, birds, wind,
footsteps, a knock, a snap. Everything is made here from plain waves and noise, so it is ours to
ship. The bed steps back while someone speaks, so the words stay clear. The timing is the same
as <name>.timing.

Run from the project folder, after make_audio.py:
  venv/bin/python tools/read_aloud/make_story_music.py [name ...]
"""
import hashlib
import os
import re
import subprocess
import sys
import tempfile

import numpy as np
import soundfile as sf

sys.path.insert(0, os.path.dirname(__file__))
from make_audio import ASSETS, RATE  # noqa: E402
from make_poems import add, noise, tone  # noqa: E402

MAJOR = [0, 2, 4, 5, 7, 9, 11]
KEYS = [261.63, 293.66, 329.63, 349.23, 392.00]
BED_LEVEL = 0.11
EFFECT_LEVEL = 0.32

# words in a sentence -> the effect that goes with it
EFFECTS = [
    (r"\b(trip|trap|bridge|hooves|clip|clop)\b", "hooves"),
    (r"\b(splash|river|water|pond|well|swim|swam|sea|lake)\b", "splash"),
    (r"\b(magic|wish|fairy|gold|golden|sparkl\w*|elves|shiny)\b", "sparkle"),
    (r"\b(bird|birds|crow|dove|sing|sang|song|morning|caw|duck\w*|swans?)\b", "birds"),
    (r"\b(wind|blew|blow|huff\w*|puff\w*|storm)\b", "wind"),
    (r"\b(ran|run|running|race|chased|raced|hopped|jumped)\b", "steps"),
    (r"\b(knock\w*|door)\b", "knock"),
    (r"\b(break|broke|snap\w*|crack\w*|stick|sticks)\b", "snap"),
]


def hooves():
    out = np.zeros(int(1.2 * RATE), np.float32)
    knock = tone(180, 0.12, 0.02, ((1, 1.0), (2.7, 0.5), (5.1, 0.2))) + noise(0.12, 0.01, 800, 4000, 5) * 0.3
    for i, at in enumerate((0, 0.22, 0.5, 0.72)):
        add(out, knock * (1 if i % 2 == 0 else 0.8), at, 1.0)
    return out


def splash():
    burst = noise(0.9, 0.25, 300, 6000, 6)
    t = np.arange(len(burst)) / RATE
    drops = sum(tone(900 + 300 * k, 0.15, 0.04) * 0.3 for k in range(3))
    out = burst * np.minimum(1, t / 0.03)
    add(out, drops, 0.15, 0.5)
    return out


def sparkle():
    out = np.zeros(int(1.6 * RATE), np.float32)
    for i, step in enumerate((0, 2, 4, 7, 9, 11, 14)):
        f = 1046.5 * 2 ** ((MAJOR[step % 7] + 12 * (step // 7)) / 12)
        add(out, tone(f, 0.9, 0.25, ((1, 1.0), (3, 0.08))), i * 0.07, 0.35)
    return out


def birds():
    out = np.zeros(int(1.3 * RATE), np.float32)
    for at, f0, f1 in ((0.0, 3200, 4200), (0.18, 3600, 2800), (0.5, 3000, 4400), (0.66, 3800, 3000)):
        n = int(0.12 * RATE)
        t = np.arange(n) / RATE
        f = np.linspace(f0, f1, n)
        chirp = np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.sin(np.pi * t / t[-1])
        add(out, chirp.astype(np.float32), at, 0.4)
    return out


def wind():
    n = int(2.0 * RATE)
    w = noise(2.0, 100, 200, 1200, 7)
    t = np.arange(n) / RATE
    return (w * np.sin(np.pi * t / 2.0) ** 2 * 0.8).astype(np.float32)


def steps():
    out = np.zeros(int(1.1 * RATE), np.float32)
    tap = noise(0.06, 0.012, 200, 2500, 8)
    for i in range(6):
        add(out, tap, i * 0.16, 0.8 if i % 2 == 0 else 0.6)
    return out


def knock():
    out = np.zeros(int(0.8 * RATE), np.float32)
    k = tone(140, 0.15, 0.03, ((1, 1.0), (2.3, 0.6), (4.1, 0.3))) + noise(0.15, 0.015, 300, 2000, 9) * 0.4
    for at in (0, 0.18, 0.36):
        add(out, k, at, 1.0)
    return out


def snap():
    s = noise(0.25, 0.03, 1000, 8000, 10)
    return (s * 1.0).astype(np.float32)


SOUNDS = {"hooves": hooves, "splash": splash, "sparkle": sparkle, "birds": birds,
          "wind": wind, "steps": steps, "knock": knock, "snap": snap}


def pad(seconds, key, seed):
    """A slow, warm wash of chords, with a few music box notes floating over it."""
    rng = np.random.default_rng(seed)
    out = np.zeros(int(seconds * RATE) + RATE * 4, np.float32)
    progression = [0, 5, 3, 4]  # I vi IV V
    chord_len = 4.0
    t = np.arange(int((chord_len + 2) * RATE)) / RATE
    swell = np.minimum(1, t / 1.0) * np.exp(-np.maximum(0, t - chord_len) / 0.8)
    for c in range(int(seconds / chord_len) + 1):
        degree = progression[c % 4]
        for i in (0, 2, 4):
            step = degree + i
            f = key * 2 ** ((MAJOR[step % 7] + 12 * (step // 7)) / 12) / 2
            wave = (np.sin(2 * np.pi * f * t) + 0.2 * np.sin(4 * np.pi * f * t)) * swell
            add(out, wave.astype(np.float32), c * chord_len, 0.18)
        for _ in range(2):
            step = degree + int(rng.choice([0, 2, 4, 7]))
            f = key * 2 ** ((MAJOR[step % 7] + 12 * (step // 7)) / 12) * 2
            add(out, tone(f, 1.5, 0.5), c * chord_len + float(rng.choice([0.5, 1.5, 2.5, 3.0])), 0.12)
    return out[:int(seconds * RATE)]


def make(name):
    folder = f"{ASSETS}/audio/story"
    text = open(f"{ASSETS}/story/{name}.txt", encoding="utf-8").read().strip()
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "story.wav")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", f"{folder}/{name}.ogg", wav], check=True)
        voice, rate = sf.read(wav, dtype="float32")
    assert rate == RATE
    seed = int(hashlib.md5(name.encode()).hexdigest(), 16) % 2 ** 32
    bed = pad(len(voice) / RATE, KEYS[seed % len(KEYS)], seed)[:len(voice)]
    bed = np.pad(bed, (0, len(voice) - len(bed)))  # the same length as the reading, to the sample
    envelope = np.convolve(np.abs(voice), np.ones(int(0.3 * RATE)) / int(0.3 * RATE), "same")
    bed *= 1 - 0.55 * np.minimum(1, envelope / 0.08)
    bed *= BED_LEVEL / (np.max(np.abs(bed)) or 1)

    effects = np.zeros_like(voice)
    last_used = {}
    for n, line in enumerate(open(f"{folder}/{name}.timing", encoding="utf-8")):
        start, end, s, e = map(int, line.split())
        if s < 0:
            continue
        sentence = text[s:e].lower()
        for pattern, sound in EFFECTS:
            if re.search(pattern, sentence) and n - last_used.get(sound, -9) >= 3:
                last_used[sound] = n
                add(effects, SOUNDS[sound](), max(0, start / 1000 - 0.35), EFFECT_LEVEL)
                break
    mixed = voice + bed + effects * (1 - 0.4 * np.minimum(1, envelope / 0.08))
    mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "mixed.wav")
        sf.write(wav, mixed, RATE)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-ac", "1",
                        "-c:a", "libvorbis", "-q:a", "3", f"{folder}/{name}_music.ogg"], check=True)
    print(f"story/{name}: with music")


def main():
    wanted = set(sys.argv[1:])
    for file in sorted(os.listdir(f"{ASSETS}/story")):
        name = file[:-4]
        if not wanted or name in wanted:
            make(name)


if __name__ == "__main__":
    main()
