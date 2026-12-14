"""
Makes the sing-along audio of the poems in the Read tab, in two versions that share one timing:
  audio/poem/<name>.ogg        voice only: the poem said in rhythm, every line starting on the beat
  (the version with music is sung by make_songs.py)
  audio/poem/<name>.timing     as for stories: "startMs endMs from to" per line, the title first

How the rhythm is made: each line is said by Kokoro ("af_heart"), trimmed, and gently stretched
(Rubber Band, pitch kept) so it fills one bar of four beats, or two for a long line. The tempo
of each poem comes from how long its lines naturally take, so nothing is rushed. The tune is
made here from plain sine waves (a music box, a soft bass, a shaker and claps), so it is our own
and free to ship. Nothing is sent anywhere.

Run from the project folder, with the same setup as make_audio.py:
  venv/bin/python tools/read_aloud/make_poems.py path/to/model/folder [name ...]
Without names, every poem is made again.
"""
import hashlib
import os
import re
import subprocess
import sys
import tempfile

import numpy as np
import soundfile as sf
from kokoro_onnx import Kokoro

sys.path.insert(0, os.path.dirname(__file__))
from make_audio import ASSETS, RATE, catalogue_titles, poem_voice, spoken, title_of  # noqa: E402

BEATS = 4                 # beats in a bar; every line starts on the first beat of a bar
FILL = 0.84               # how much of its bars a line fills; the rest is a breath
BPM_RANGE = (88, 132)     # the pace of a nursery rhyme, calm enough to clap along to
STRETCH = (0.88, 1.15)    # how far a line may be slowed or sped up; the voice stays natural
MUSIC_LEVEL = 0.24        # the tune's loudness under the voice
NOTE = {"C": 261.63, "D": 293.66, "F": 349.23, "G": 392.00}
MAJOR = [0, 2, 4, 5, 7, 9, 11]
PROGRESSIONS = [[0, 3, 4, 0], [0, 4, 3, 4], [0, 5, 3, 4], [0, 3, 0, 4]]  # I IV V I and friends


def trim(samples, floor=0.02):
    """Cuts the quiet before and after the words, so a line starts right on the beat."""
    loud = np.flatnonzero(np.abs(samples) > floor * (np.max(np.abs(samples)) or 1))
    if not len(loud):
        return samples
    return samples[max(0, loud[0] - int(0.01 * RATE)):loud[-1] + int(0.04 * RATE)]


def stretch(samples, length):
    """Makes [samples] [length] samples long without changing the voice's pitch."""
    ratio = len(samples) / length
    if abs(ratio - 1) < 0.02:
        out = samples
    else:
        with tempfile.TemporaryDirectory() as tmp:
            src, dst = os.path.join(tmp, "in.wav"), os.path.join(tmp, "out.wav")
            sf.write(src, samples, RATE)
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", src, "-af",
                            f"rubberband=tempo={ratio:.4f}:formant=preserved:pitchq=quality",
                            dst], check=True)
            out, _ = sf.read(dst, dtype="float32")
    if len(out) >= length:
        return out[:length]
    return np.concatenate([out, np.zeros(length - len(out), np.float32)])


def lines_of(text):
    """(from, to, words, last line of its verse) for each line of the poem."""
    out = []
    for block in re.finditer(r"(?:[^\n]+\n?)+", text):
        verse = []
        for line in re.finditer(r"[^\n]+", block.group(0)):
            s = block.start() + line.start()
            verse.append([s, s + len(line.group(0).rstrip()), line.group(0).strip(), False])
        verse[-1][3] = True
        out += verse
    return out


# ---- the tune ---------------------------------------------------------------------------

def tone(freq, seconds, decay, harmonics=((1, 1.0), (2, 0.25), (3, 0.08), (4, 0.06))):
    t = np.arange(int(seconds * RATE)) / RATE
    wave = sum(a * np.sin(2 * np.pi * freq * h * t) for h, a in harmonics)
    attack = np.minimum(1, t / 0.006)
    return (wave * attack * np.exp(-t / decay)).astype(np.float32)


def noise(seconds, decay, low, high, seed):
    rng = np.random.default_rng(seed)
    n = int(seconds * RATE)
    spectrum = np.fft.rfft(rng.standard_normal(n))
    freqs = np.fft.rfftfreq(n, 1 / RATE)
    spectrum[(freqs < low) | (freqs > high)] = 0
    t = np.arange(n) / RATE
    burst = np.fft.irfft(spectrum, n) * np.exp(-t / decay)
    return (burst / (np.max(np.abs(burst)) or 1)).astype(np.float32)


def add(track, sound, at, gain):
    i = int(at * RATE)
    if i >= len(track):
        return
    end = min(len(track), i + len(sound))
    track[i:end] += sound[:end - i] * gain


def music(seconds, beat, bars, key, progression):
    """A soft music box tune: an arpeggio on the beat, bass on 1 and 3, a shaker and claps."""
    track = np.zeros(int(seconds * RATE) + RATE, np.float32)
    root = NOTE[key]
    shaker = noise(0.08, 0.025, 5000, 11000, 1)
    clap = noise(0.12, 0.03, 900, 3000, 2)
    for bar in range(bars):
        degree = progression[bar % len(progression)]
        chord = [MAJOR[(degree + i) % 7] + 12 * ((degree + i) // 7) for i in (0, 2, 4)]
        start = bar * BEATS * beat
        for b in range(BEATS):
            at = start + b * beat
            note = chord[[0, 1, 2, 1][b]]
            add(track, tone(root * 2 ** (note / 12 + 1), 1.2, 0.35), at, 0.22)
            if b % 2 == 0:
                add(track, tone(root * 2 ** (chord[0] / 12 - 1), 1.6, 0.5, ((1, 1.0), (2, 0.15))), at, 0.32)
            else:
                add(track, clap, at, 0.07)
            add(track, shaker, at + beat / 2, 0.035)
            if bar % 2 == 1 and b == 3:  # a little lift into the next line
                add(track, tone(root * 2 ** ((chord[2] + 12) / 12 + 1), 0.6, 0.2), at + beat / 2, 0.1)
    # the last chord rings out
    end = bars * BEATS * beat
    for note in (0, 4, 7, 12):
        add(track, tone(root * 2 ** (note / 12 + 1), 2.5, 0.8), end, 0.12)
    add(track, tone(root / 2, 2.5, 0.9, ((1, 1.0), (2, 0.15))), end, 0.3)
    return track[:int(seconds * RATE)]


# ---- putting it together ----------------------------------------------------------------

def make(kokoro, name, title):
    text = open(f"{ASSETS}/poem/{name}.txt", encoding="utf-8").read().strip()
    lines = lines_of(text)
    VOICE = poem_voice(name)
    said = [trim(kokoro.create(spoken(words), voice=VOICE, speed=0.92, lang="en-us")[0].astype(np.float32))
            for _, _, words, _ in lines]
    heading = trim(kokoro.create(spoken(title) + ".", voice=VOICE, speed=0.92, lang="en-us")[0].astype(np.float32))

    # A tempo where a typical line fills one bar
    typical = float(np.median([len(s) for s in said])) / RATE
    bpm = min(max(60 / (typical / (BEATS * FILL)), BPM_RANGE[0]), BPM_RANGE[1])
    beat = 60 / bpm
    bar = BEATS * beat

    voice = []        # (start in seconds, samples)
    timing = []
    clock = bar / 2   # a half bar to settle in
    hb = max(1, int(np.ceil(len(heading) / RATE / bar)))
    voice.append((clock, heading))
    timing.append((clock, clock + len(heading) / RATE, -1, -1))
    clock += (hb + 1) * bar  # the title, then one bar of tune before the first line
    for (s, e, words, verse_end), samples in zip(lines, said):
        assert text[s:e].strip() == words
        bars = max(1, int(round(len(samples) / RATE / (bar * FILL))))
        target = int(bars * bar * FILL * RATE)
        target = int(min(max(target, len(samples) / STRETCH[1]), len(samples) / STRETCH[0], bars * bar * RATE))
        fitted = stretch(samples, target)
        voice.append((clock, fitted))
        timing.append((clock, clock + len(fitted) / RATE, s, e))
        clock += bars * bar
        if verse_end:
            clock += bar  # a bar of tune between verses
    total = clock + 2.5

    seed = int(hashlib.md5(name.encode()).hexdigest(), 16)
    key = list(NOTE)[seed % len(NOTE)]
    progression = PROGRESSIONS[(seed // 7) % len(PROGRESSIONS)]

    voiced = np.zeros(int(total * RATE), np.float32)
    for at, samples in voice:
        add(voiced, samples, at, 1.0)
    voiced *= 0.89 / (np.max(np.abs(voiced)) or 1)

    # the tune starts a half bar in, under the title, and steps back a little while words are said
    tune = np.zeros_like(voiced)
    bars = int(round((clock - bar / 2) / bar))
    add(tune, music(total, beat, bars, key, progression), bar / 2, 1.0)
    envelope = np.convolve(np.abs(voiced), np.ones(int(0.15 * RATE)) / int(0.15 * RATE), "same")
    duck = 1 - 0.45 * np.minimum(1, envelope / 0.12)
    tune *= MUSIC_LEVEL / (np.max(np.abs(tune)) or 1) * duck
    mixed = voiced + tune
    mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)

    out_dir = f"{ASSETS}/audio/poem"
    os.makedirs(out_dir, exist_ok=True)
    for suffix, samples in (("", voiced),):  # the "_music" version is sung by make_songs.py
        with tempfile.TemporaryDirectory() as tmp:
            wav = os.path.join(tmp, "poem.wav")
            sf.write(wav, samples, RATE)
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-ac", "1",
                            "-c:a", "libvorbis", "-q:a", "3", f"{out_dir}/{name}{suffix}.ogg"], check=True)
    with open(f"{out_dir}/{name}.timing", "w", encoding="utf-8") as f:
        for start, end, s, e in timing:
            f.write(f"{round(start * 1000)} {round(end * 1000)} {s} {e}\n")
    print(f"poem/{name}: {total:.1f}s at {bpm:.0f} bpm in {key}")


def main():
    model = sys.argv[1]
    wanted = set(sys.argv[2:])
    kokoro = Kokoro(os.path.join(model, "kokoro-v1.0.onnx"), os.path.join(model, "voices-v1.0.bin"))
    titles = catalogue_titles()
    for file in sorted(os.listdir(f"{ASSETS}/poem")):
        name = file[:-4]
        if not wanted or name in wanted:
            make(kokoro, name, title_of(name, titles))


if __name__ == "__main__":
    main()
