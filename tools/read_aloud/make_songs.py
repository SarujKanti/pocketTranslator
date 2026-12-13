"""
Makes the sung version of every poem: audio/poem/<name>_music.ogg and <name>_music.timing.

Each word is said by Kokoro ("af_heart"), then sung: the WORLD vocoder keeps the voice as it is
but holds each syllable for its note and sets it to the note's pitch, with a little vibrato, like
a person singing. The tune is an old free tune from tunes.txt where the poem has one, or else a
simple one made here: lines go up and come home, and a line with the same beat pattern as an
earlier one gets the same tune, so a verse sounds like a song. Under it plays the music box,
bass and claps of make_poems.py, with chords that fit the tune, and a soft bell plays the tune.

Run from the project folder, after make_poems.py (which makes the voice-only version):
  venv/bin/python tools/read_aloud/make_songs.py path/to/model/folder [name ...]
Needs pyworld as well (venv/bin/pip install pyworld "setuptools<81").
"""
import hashlib
import os
import random
import re
import subprocess
import sys
import tempfile

import numpy as np
import pyworld as pw
import soundfile as sf
from kokoro_onnx import Kokoro

sys.path.insert(0, os.path.dirname(__file__))
from make_audio import ASSETS, RATE, VOICE, catalogue_titles, poem_voice, spoken, title_of  # noqa: E402
from make_poems import add, lines_of, noise, tone, trim  # noqa: E402

BPM = 100
FRAME = 5.0                     # WORLD frame, in milliseconds
MAJOR = [0, 2, 4, 5, 7, 9, 11]
KEY = 261.63                    # C4: easy for a child to sing along to
TUNES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "tunes.txt")
CHORDS = {0: (0, 2, 4), 3: (3, 5, 7), 4: (4, 6, 8), 5: (5, 7, 9)}  # I, IV, V, vi as scale steps


# Words the syllable count below gets wrong
SYLLABLES = {"any": 2, "many": 2, "couldn't": 2, "diamond": 2, "quietly": 3, "every": 2, "everywhere": 3}

# How a word is said when it is sung on its own: Kokoro says a lone "a" or "o" as a letter name
SUNG = {"a": "uh", "baa": "bah", "o'": "oh", "o": "oh", "e": "ee", "i": "eye",
        "incy": "insy", "wincy": "winsy", "tishoo": "tishoo", "macdonald": "McDonald"}


def syllables(word):
    if word.lower() in SYLLABLES:
        return SYLLABLES[word.lower()]
    w = re.sub(r"[^a-z]", "", word.lower())
    if not w:
        return 0
    if len(w) <= 3:
        return 1
    if w.endswith("e") and not w.endswith(("le", "ee")) or w.endswith(("es", "ed")) and not w.endswith(("ted", "ded", "ses", "ces", "zes")):
        w = w[:-2] if w.endswith(("es", "ed")) else w[:-1]
    return max(1, len(re.findall(r"[aeiouy]+", w)))


def freq(step):
    octave, degree = divmod(step, 7)
    return KEY * 2 ** ((MAJOR[degree] + 12 * octave) / 12)


class Tune:
    """A poem's tune: a pattern of notes for each line, in [meter] ("4/4" or "6/8") at [tempo]
    counts of its unit (a quarter note in 4/4, an eighth in 6/8) a minute."""

    def __init__(self, meter, tempo, lines):
        self.meter = meter
        self.bar = 6 if meter == "6/8" else 4
        self.unit = 60 / tempo
        self.lines = lines          # for each line: [(start, length, step or None for a rest)]


def parse_notes(text):
    """ "0 4- 5_ r 2." -> [(start, length, step)]: a step of the major scale (0 the key note),
    1 unit long, "-" a unit longer, "_" half as long, "." half as long again; "r" is a rest."""
    out, at = [], 0.0
    for token in text.split():
        m = re.fullmatch(r"(r|-?\d+)(-*)(_*)(\.?)", token)
        if not m:
            raise ValueError(f"bad note {token!r}")
        length = (1 + len(m.group(2))) * 0.5 ** len(m.group(3)) * (1.5 if m.group(4) else 1)
        out.append((at, length, None if m.group(1) == "r" else int(m.group(1))))
        at += length
    return out


def load_tunes():
    """tunes.txt: "name [meter tempo]: line patterns in order | pattern = notes; ..."; the order
    starts again from the top when a poem has more lines than it."""
    tunes = {}
    if not os.path.exists(TUNES):
        return tunes
    for line in open(TUNES, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        head, _, rest = line.partition(":")
        head = head.split()
        name = head[0]
        meter = head[1] if len(head) > 1 else "4/4"
        tempo = float(head[2]) if len(head) > 2 else (BPM * 2 if meter == "6/8" else BPM)
        order, _, patterns = rest.partition("|")
        bank = {}
        for p in patterns.split(";"):
            key, _, notes = p.partition("=")
            bank[key.strip()] = parse_notes(notes)
        tunes[name] = Tune(meter, tempo, [bank[k] for k in order.split()])
    return tunes


def fit(notes, count):
    """The sung notes of a line made [count] long, keeping its rhythm: the two shortest notes
    next to each other become one, or the longest is split in two."""
    sung = [list(n) for n in notes if n[2] is not None]
    while len(sung) > count and len(sung) > 1:
        i = min(range(len(sung) - 1), key=lambda k: sung[k][1] + sung[k + 1][1])
        sung[i][1] = sung[i + 1][0] + sung[i + 1][1] - sung[i][0]
        del sung[i + 1]
    while len(sung) < count:
        i = max(range(len(sung)), key=lambda k: sung[k][1])
        half = sung[i][1] / 2
        sung[i][1] = half
        sung.insert(i + 1, [sung[i][0] + half, half, sung[i][2]])
    return [tuple(n) for n in sung]


def rhythm(count):
    """Beats for each of [count] syllables, filling one or two bars; the last one is held."""
    k = count - 1
    bar = 4 if k <= 3 else 8 if k <= 14 else 16
    if k <= bar - 1:
        beats = [1.0] * k
        last = min(bar - k, 3)
        return beats + [last], bar
    eighths = 2 * (k - (bar - 1))
    beats = []
    for i in range(k):
        # pairs of quick notes in the middle of the line, so it skips along
        beats.append(0.5 if i >= 1 and eighths > 0 and (i % 2 == 1 or k - i <= eighths) else 1.0)
        if beats[-1] == 0.5:
            eighths -= 1
    while sum(beats) > bar - 1:
        i = beats.index(1.0)
        beats[i] = 0.5
    return beats + [bar - sum(beats)], bar


def make_tune(counts, verse_ends, seed):
    """A note for each syllable of each line: lines that answer come home to the key note."""
    rng = random.Random(seed)
    seen = {}
    out = []
    in_verse = 0
    for count, end in zip(counts, verse_ends):
        beats, bar = rhythm(count)
        home = end or in_verse % 2 == 1
        key = (count, home)
        if key in seen:
            out.append((seen[key], bar))
        else:
            step = rng.choice([0, 2, 4]) if not home else rng.choice([2, 4])
            notes = []
            for i, beat in enumerate(beats):
                left = len(beats) - i
                target = 0 if home else 4
                if left <= 3:
                    step += (target > step) - (target < step)
                else:
                    step = min(7, max(-1, step + rng.choice([-2, -1, -1, 0, 1, 1, 2])))
                notes.append((step, beat))
            notes[-1] = (target, beats[-1])
            seen[key] = notes
            out.append((notes, bar))
        in_verse = 0 if end else in_verse + 1
    return out


SINGER = {"voice": VOICE, "octave": 1.0}  # set for each poem; men sing an octave lower


def sing_word(kokoro, word, notes, beat):
    """WORLD frames (f0, sp, ap) for [word] sung on [notes]: (step, beats) for each syllable."""
    x, _ = kokoro.create(SUNG.get(word.lower(), word), voice=SINGER["voice"], speed=0.95, lang="en-us")
    x = trim(x.astype(np.float32)).astype(np.float64)
    f0, t = pw.harvest(x, RATE, frame_period=FRAME, f0_floor=80, f0_ceil=700)
    sp = pw.cheaptrick(x, f0, t, RATE)
    ap = pw.d4c(x, f0, t, RATE)
    n = len(notes)
    # syllable edges: between the voiced runs when they match the syllables, else evenly
    voiced = f0 > 0
    runs, i = [], 0
    while i < len(voiced):
        if voiced[i]:
            j = i
            while j < len(voiced) and (voiced[j] or (j + 3 < len(voiced) and voiced[j:j + 4].any())):
                j += 1
            runs.append((i, j))
            i = j
        else:
            i += 1
    if len(runs) == n:
        edges = [0] + [(runs[k][1] + runs[k + 1][0]) // 2 for k in range(n - 1)] + [len(f0)]
    else:
        edges = [round(len(f0) * k / n) for k in range(n + 1)]
    out_f0, out_sp, out_ap = [], [], []
    for k, (step, beats) in enumerate(notes):
        seg = slice(edges[k], edges[k + 1])
        sf0, ssp, sap = f0[seg], sp[seg], ap[seg]
        want = int(beats * beat * 1000 / FRAME * (0.92 if k == n - 1 else 1.0))
        v = np.flatnonzero(sf0 > 0)
        if len(v) and want > len(sf0):
            # hold the vowel, keep the consonants as they are
            a, b = v[0], v[-1] + 1
            hold = want - (len(sf0) - (b - a))
            idx = np.concatenate([np.arange(a), a + np.floor(np.arange(hold) * (b - a) / hold).astype(int),
                                  np.arange(b, len(sf0))])
        else:
            idx = np.floor(np.arange(want) * len(sf0) / max(want, 1)).astype(int)
        nf0 = sf0[idx].copy()
        target = freq(step) * SINGER["octave"]
        tt = np.arange(len(idx)) * FRAME / 1000
        vibrato = 2 ** (0.25 / 12 * np.sin(2 * np.pi * 5.3 * tt) * np.clip((tt - 0.18) / 0.2, 0, 1))
        nf0[nf0 > 0] = target * vibrato[nf0 > 0]
        out_f0.append(nf0); out_sp.append(ssp[idx]); out_ap.append(sap[idx])
    return np.concatenate(out_f0), np.concatenate(out_sp), np.concatenate(out_ap)


def chord_for(notes_in_bar):
    weight = {c: 0.0 for c in CHORDS}
    for step, beats in notes_in_bar:
        for c, tones in CHORDS.items():
            if step % 7 in {t % 7 for t in tones}:
                weight[c] += beats
    return max(weight, key=lambda c: (weight[c], c == 0, c == 4))


def tune_for(name, lines, counts, tunes):
    """The poem's notes, line by line: its old tune from tunes.txt, or one made for it."""
    tune = tunes.get(name)
    if tune:
        return tune, [tune.lines[i % len(tune.lines)] for i in range(len(lines))]
    seed = int(hashlib.md5(name.encode()).hexdigest(), 16)
    made = Tune("4/4", BPM, [])
    for notes, bar in make_tune(counts, [l[3] for l in lines], seed):
        at, line = 0.0, []
        for step, beats in notes:
            line.append((at, beats, step))
            at += beats
        if at < bar:
            line.append((at, bar - at, None))
        made.lines.append(line)
    return made, made.lines


def make(kokoro, name, title, tunes):
    SINGER["voice"] = poem_voice(name)
    SINGER["octave"] = 0.5 if SINGER["voice"][1] == "m" else 1.0
    text = open(f"{ASSETS}/poem/{name}.txt", encoding="utf-8").read().strip()
    lines = lines_of(text)
    words_of = [re.findall(r"[A-Za-z']+", words) for _, _, words, _ in lines]
    counts = [sum(max(1, syllables(w)) for w in ws) for ws in words_of]
    tune, per_line = tune_for(name, lines, counts, tunes)
    unit = tune.unit
    bar_s = tune.bar * unit

    frames_per_s = 1000 / FRAME
    heading, _ = kokoro.create(spoken(title) + ".", voice=SINGER["voice"], speed=0.92, lang="en-us")
    heading = trim(heading.astype(np.float32))
    start = 1.0
    first_line = start + (int(np.ceil(len(heading) / RATE / bar_s)) + 1) * bar_s
    timeline, timing, bars = [], [(start, start + len(heading) / RATE, -1, -1)], []
    clock = first_line
    for (s, e, words, verse_end), ws, count, pattern in zip(lines, words_of, counts, per_line):
        sung = fit(pattern, count)
        k = 0
        for w in ws:
            n = max(1, syllables(w))
            mine = sung[k:k + n] or sung[-1:]
            timeline.append((clock + mine[0][0] * unit, w, [(step, length) for _, length, step in mine]))
            k += n
        length = max(a + b for a, b, _ in pattern)
        line_bars = max(1, int(np.ceil(length / tune.bar - 1e-6)))
        timing.append((clock, clock + length * unit, s, e))
        for b in range(line_bars):
            inside = [(step, length) for a, length, step in sung if b * tune.bar <= a < (b + 1) * tune.bar]
            bars.append((clock + b * bar_s, inside))
        clock += line_bars * bar_s
        if verse_end:
            bars.append((clock, []))
            clock += bar_s
    total = clock + 3.0

    count = int(total * frames_per_s) + 1
    f0 = np.zeros(count)
    sp = ap = None
    for at, w, notes in timeline:
        wf0, wsp, wap = sing_word(kokoro, w, notes, unit)
        if sp is None:
            sp = np.full((count, wsp.shape[1]), 1e-12)
            ap = np.ones((count, wsp.shape[1]))
        i = int(at * frames_per_s)
        j = min(count, i + len(wf0))
        f0[i:j], sp[i:j], ap[i:j] = wf0[:j - i], wsp[:j - i], wap[:j - i]
    sung_voice = pw.synthesize(f0, sp, ap, RATE, FRAME).astype(np.float32)
    voice = np.zeros(int(total * RATE), np.float32)
    add(voice, heading, start, 1.0)
    add(voice, sung_voice, 0, 1.0)
    voice *= 0.85 / (np.max(np.abs(voice)) or 1)

    # music: a music box on the chords that fit the tune, bass, claps and a shaker, and a
    # soft bell on the tune itself
    band = np.zeros_like(voice)
    shaker = noise(0.08, 0.025, 5000, 11000, 1)
    clap = noise(0.12, 0.03, 900, 3000, 2)
    intro = [(start + i * bar_s, []) for i in range(int(round((first_line - start) / bar_s)))]
    six = tune.bar == 6
    for at, inside in intro + bars:
        chord = CHORDS[chord_for(inside) if inside else 0]
        for i in range(tune.bar):
            x = at + i * unit
            arp = [0, 1, 2, 1, 2, 1][i] if six else [0, 1, 2, 1][i]
            add(band, tone(freq(chord[arp] + 7), 1.0, 0.3), x, 0.12 if six else 0.16)
            if i in ((0, 3) if six else (0, 2)):
                add(band, tone(freq(chord[0] - 14), 1.5, 0.5, ((1, 1.0), (2, 0.15))), x, 0.3 if i == 0 else 0.2)
            if i in ((3,) if six else (1, 3)):
                add(band, clap, x, 0.06)
            if six:
                if i % 2 == 1:
                    add(band, shaker, x, 0.03)
            else:
                add(band, shaker, x + unit / 2, 0.03)
    for at, w, notes in timeline:
        x = at
        for step, length in notes:
            add(band, tone(freq(step + 7), 0.9, 0.35, ((1, 1.0), (2, 0.1), (3, 0.05))), x, 0.12)
            x += length * unit
    end = bars[-1][0] + bar_s if bars else total - 3
    for st in (0, 2, 4, 7):
        add(band, tone(freq(st + 7), 2.5, 0.8), end, 0.1)
    add(band, tone(freq(-14), 2.5, 0.9, ((1, 1.0), (2, 0.15))), end, 0.3)
    band *= 0.36 / (np.max(np.abs(band)) or 1)
    mixed = voice + band
    mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)

    out_dir = f"{ASSETS}/audio/poem"
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "song.wav")
        sf.write(wav, mixed, RATE)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-ac", "1",
                        "-c:a", "libvorbis", "-q:a", "3", f"{out_dir}/{name}_music.ogg"], check=True)
    with open(f"{out_dir}/{name}_music.timing", "w", encoding="utf-8") as f:
        for a, b, s, e in timing:
            f.write(f"{round(a * 1000)} {round(b * 1000)} {s} {e}\n")
    print(f"poem/{name}: sung, {total:.1f}s")


def main():
    model = sys.argv[1]
    wanted = set(sys.argv[2:])
    kokoro = Kokoro(os.path.join(model, "kokoro-v1.0.onnx"), os.path.join(model, "voices-v1.0.bin"))
    titles, tunes = catalogue_titles(), load_tunes()
    for file in sorted(os.listdir(f"{ASSETS}/poem")):
        name = file[:-4]
        out = f"{ASSETS}/audio/poem/{name}_music.ogg"
        # Without names, only the songs older than this tool or their poem are sung again
        up_to_date = os.path.exists(out) and os.path.getmtime(out) > max(
            os.path.getmtime(__file__), os.path.getmtime(f"{ASSETS}/poem/{file}"))
        if name in wanted or (not wanted and not up_to_date):
            make(kokoro, name, title_of(name, titles), tunes)


if __name__ == "__main__":
    main()
