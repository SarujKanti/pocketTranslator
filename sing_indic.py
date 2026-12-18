"""
Sings a Hindi or Telugu rhyme with the teacher's own cloned voice.

The rhyme is first spoken line by line by the teacher voice (IndicF5). Here the WORLD vocoder
keeps that voice as it is, but holds each syllable for its note and sets it to the note's pitch,
with a little vibrato and gentle glides between notes, so it sounds like her singing. Under it
plays a soft music box, bass, claps and a shaker on chords that fit the tune.

Usage: python sing_indic.py in.mp3 lines.txt tune_name out_name [tabla,dholak,guitar,musicbox]
Makes out/<out_name> - with <band>.mp3 for each band asked for, and out/<out_name> - voice only.mp3.
"""
import os
import re
import subprocess
import sys

import numpy as np
import pyworld as pw
import soundfile as sf

RATE = 24000
FRAME = 5.0
MAJOR = [0, 2, 4, 5, 7, 9, 11]
KEY = 220.0                      # A3: her own speaking voice sits just above it
CHORDS = {0: (0, 2, 4), 3: (3, 5, 7), 4: (4, 6, 8), 5: (5, 7, 9)}

# Tunes written for each rhyme: a pattern per line, steps of the major scale, one unit = a beat;
# "-" a beat longer, "_" half as long. Notes are split or joined to fit the syllables.
TUNES = {
    "machli": (112, ["0 0 2 2 4 4 2-", "4 4 2 2 1 1 0-", "4 4 5 5 4 4 2-", "2 2 1 1 2 1 0-"]),
    "chandamama": (108, ["4 4 2 2 4 4 2-", "5 5 4 4 2 1 0-", "4 4 2 2 4 4 2-", "5 5 4 4 2 1 0-"]),
}
# Simple new tunes of our own for every other rhyme, picked by the rhyme's name so each keeps its tune
MORE_TUNES = [
    (110, ["0 2 4 4 5 4 2-", "4 4 2 2 1 1 0-", "0 2 4 4 5 4 2-", "2 2 1 1 2 1 0-"]),
    (104, ["4 4 4 2 4 5 4-", "2 2 2 1 2 1 0-", "4 4 4 2 4 5 4-", "5 4 2 1 2 1 0-"]),
    (114, ["0 0 4 4 5 5 4-", "2 2 1 1 0 1 2-", "0 0 4 4 5 5 4-", "2 2 1 1 2 1 0-"]),
    (108, ["2 4 4 2 1 2 0-", "2 4 5 4 2 1 2-", "2 4 4 2 1 2 0-", "4 2 1 2 1 0 0-"]),
    (100, ["4 2 4 2 5 4 2-", "1 2 4 2 1 0 1-", "4 2 4 2 5 4 2-", "1 2 1 0 1 0 0-"]),
    (112, ["0 1 2 2 4 2 4-", "5 4 2 4 2 1 0-", "0 1 2 2 4 2 4-", "5 4 2 1 2 1 0-"]),
    (106, ["7 5 4 4 5 4 2-", "4 2 1 2 4 2 1-", "7 5 4 4 5 4 2-", "4 2 1 2 1 0 0-"]),
    (116, ["4 4 5 4 2 2 4-", "1 1 2 1 0 0 1-", "4 4 5 4 2 2 4-", "2 2 1 2 1 0 0-"]),
]


ALIASES = {"machli_jal_ki_rani": "machli", "chandamama_rave": "chandamama"}


def tune_for(name):
    name = ALIASES.get(name, name)
    if name in TUNES:
        return TUNES[name]
    import hashlib
    return MORE_TUNES[int(hashlib.md5(name.encode()).hexdigest(), 16) % len(MORE_TUNES)]

VIRAMA = {"\u094d", "\u0c4d"}
SIGNS = set("\u0901\u0902\u0903\u093c\u0c00\u0c01\u0c02\u0c03")


def is_vowel(c):
    return "\u0904" <= c <= "\u0914" or "\u0c05" <= c <= "\u0c14"


def is_consonant(c):
    return "\u0915" <= c <= "\u0939" or "\u0958" <= c <= "\u095f" or "\u0c15" <= c <= "\u0c39"


def is_matra(c):
    return "\u093e" <= c <= "\u094c" or "\u0c3e" <= c <= "\u0c4c"


def syllables(word, hindi):
    """Sung syllables of a word: each vowel sound once. A Hindi word that ends on a bare
    consonant drops its last 'a' (जल is one syllable, जीवन two)."""
    chars = [c for c in word if c not in SIGNS]
    n = 0
    for i, c in enumerate(chars):
        if is_vowel(c):
            n += 1
        elif is_consonant(c):
            nxt = chars[i + 1] if i + 1 < len(chars) else ""
            if nxt in VIRAMA:
                continue
            n += 1
    if hindi and n > 1 and chars and is_consonant(chars[-1]):
        n -= 1
    return max(1, n)


def freq(step):
    octave, degree = divmod(step, 7)
    return KEY * 2 ** ((MAJOR[degree] + 12 * octave) / 12)


def parse(text):
    out = []
    for tok in text.split():
        length = (1 + tok.count("-")) * 0.5 ** tok.count("_")
        out.append([int(tok.rstrip("-_")), length])
    return out


def fit(notes, count):
    notes = [list(n) for n in notes]
    while len(notes) > count and len(notes) > 1:
        i = min(range(len(notes) - 1), key=lambda k: notes[k][1] + notes[k + 1][1])
        notes[i][1] += notes[i + 1][1]
        del notes[i + 1]
    while len(notes) < count:
        i = max(range(len(notes) - 1 or 1), key=lambda k: notes[k][1])
        half = notes[i][1] / 2
        notes[i][1] = half
        notes.insert(i + 1, [notes[i][0], half])
    return notes


def load(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(RATE),
                          "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64)


def frame_db(x):
    hop = int(RATE * FRAME / 1000)
    win = hop * 4
    pad = np.pad(x, (win // 2, win // 2))
    n = len(x) // hop + 1
    rms = np.array([np.sqrt(np.mean(pad[i * hop:i * hop + win] ** 2) + 1e-12) for i in range(n)])
    return 20 * np.log10(rms + 1e-9)


def split_lines(x, count):
    """The spoken lines, cut at the pauses between them."""
    db = frame_db(x)
    loud = db > db.max() - 38
    runs, i = [], 0
    while i < len(loud):
        if loud[i]:
            j = i
            while j < len(loud) and loud[j:j + 50].any():   # gaps under 250 ms stay inside a line
                j += 1
            runs.append([i, j])
            i = j
        else:
            i += 1
    while len(runs) > count:
        k = min(range(len(runs) - 1), key=lambda k: runs[k + 1][0] - runs[k][1])
        runs[k][1] = runs[k + 1][1]
        del runs[k + 1]
    hop = int(RATE * FRAME / 1000)
    return [x[max(0, a * hop - hop * 4):b * hop + hop * 6] for a, b in runs]


def syllable_edges(db, f0, n):
    """Frame edges of n syllables: at the deepest dips in loudness between voiced sounds."""
    loud = np.flatnonzero(db > db.max() - 35)
    a, b = int(loud[0]), int(loud[-1]) + 1
    smooth = np.convolve(db, np.ones(7) / 7, mode="same")
    cands = []
    for i in range(a + 10, b - 10):
        w = smooth[max(0, i - 12):i + 13]
        if smooth[i] <= w.min() + 1e-9:
            left = smooth[max(a, i - 30):i].max()
            right = smooth[i:min(b, i + 30)].max()
            depth = min(left, right) - smooth[i]
            if f0[i] == 0:
                depth += 3
            cands.append((depth, i))
    cands.sort(reverse=True)
    chosen = []
    for depth, i in cands:
        if len(chosen) == n - 1:
            break
        if all(abs(i - c) >= 14 for c in chosen):
            chosen.append(i)
    edges = sorted([a, b] + chosen)
    while len(edges) < n + 1:
        k = max(range(len(edges) - 1), key=lambda k: edges[k + 1] - edges[k])
        edges.insert(k + 1, (edges[k] + edges[k + 1]) // 2)
    return edges


NUCLEUS = False


def slow_to(x, seconds):
    """Stretch a spoken line to the given length, pitch kept (ffmpeg atempo)."""
    import subprocess, tempfile, soundfile as sfile
    tempo = max(0.5, len(x) / RATE / seconds)
    with tempfile.TemporaryDirectory() as d:
        sfile.write(d + '/a.wav', x, RATE)
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', d + '/a.wav', '-af', f'atempo={tempo:.3f}', d + '/b.wav'], check=True)
        y, _ = sfile.read(d + '/b.wav', dtype='float64')
    return y


def sing_line(x, notes, beat):
    f0, t = pw.harvest(x, RATE, frame_period=FRAME, f0_floor=80, f0_ceil=700)
    sp = pw.cheaptrick(x, f0, t, RATE)
    ap = pw.d4c(x, f0, t, RATE)
    db = frame_db(x)[:len(f0)]
    edges = syllable_edges(db, f0, len(notes))
    out_f0, out_sp, out_ap = [], [], []
    for k, (step, beats) in enumerate(notes):
        seg = slice(edges[k], edges[k + 1])
        sf0, ssp, sap = f0[seg], sp[seg], ap[seg]
        want = int(beats * beat * 1000 / FRAME * (0.9 if k == len(notes) - 1 else 1.0))
        v = np.flatnonzero(sf0 > 0)
        if len(v) >= 3 and want > len(sf0):
            # hold the vowel, keep the consonants as they were said
            a, b = v[0], v[-1] + 1
            if NUCLEUS:
                # Telugu runs voiced sounds together: hold only the vowel in the middle,
                # so the consonant before it and the glide after it stay as she said them
                a, b = a + int(0.35 * (b - a)), a + max(int(0.8 * (b - a)), int(0.35 * (b - a)) + 2)
            hold = want - (len(sf0) - (b - a))
            idx = np.concatenate([np.arange(a), a + np.floor(np.arange(hold) * (b - a) / hold).astype(int),
                                  np.arange(b, len(sf0))])
        else:
            idx = np.floor(np.arange(want) * len(sf0) / max(want, 1)).astype(int)
        nf0 = sf0[idx].copy()
        tt = np.arange(len(idx)) * FRAME / 1000
        vibrato = 2 ** (0.3 / 12 * np.sin(2 * np.pi * 5.2 * tt) * np.clip((tt - 0.2) / 0.2, 0, 1))
        nf0[nf0 > 0] = freq(step) * vibrato[nf0 > 0]
        out_f0.append(nf0)
        out_sp.append(ssp[idx])
        out_ap.append(sap[idx])
    f0s = np.concatenate(out_f0)
    # gentle glides between notes, as a singer slides from one to the next
    voiced = f0s > 0
    logf = np.log(np.where(voiced, f0s, 1))
    glide = np.convolve(logf, np.ones(9) / 9, mode="same")
    norm = np.convolve(voiced.astype(float), np.ones(9) / 9, mode="same")
    f0s[voiced] = np.exp(glide[voiced] / np.maximum(norm[voiced], 1e-6))
    return f0s, np.concatenate(out_sp), np.concatenate(out_ap), edges


def tone(f, seconds, decay, harmonics=((1, 1.0), (2, 0.25), (3, 0.08), (4, 0.06))):
    t = np.arange(int(seconds * RATE)) / RATE
    wave = sum(a * np.sin(2 * np.pi * f * h * t) for h, a in harmonics)
    return (wave * np.minimum(1, t / 0.006) * np.exp(-t / decay)).astype(np.float32)


def noise(seconds, decay, low, high, seed):
    rng = np.random.default_rng(seed)
    n = int(seconds * RATE)
    spec = np.fft.rfft(rng.standard_normal(n))
    fr = np.fft.rfftfreq(n, 1 / RATE)
    spec[(fr < low) | (fr > high)] = 0
    burst = np.fft.irfft(spec, n) * np.exp(-np.arange(n) / RATE / decay)
    return (burst / (np.max(np.abs(burst)) or 1)).astype(np.float32)


def add(track, sound, at, gain):
    i = int(at * RATE)
    if i >= len(track):
        return
    end = min(len(track), i + len(sound))
    track[i:end] += sound[:end - i] * gain


def chord_for(notes):
    weight = {c: 0.0 for c in CHORDS}
    for step, beats in notes:
        for c, tones in CHORDS.items():
            if step % 7 in {t % 7 for t in tones}:
                weight[c] += beats
    return max(weight, key=lambda c: (weight[c], c == 0, c == 4))


# ---- the backing bands ---------------------------------------------------------------------

def pluck(f, seconds, bright=0.5, seed=0):
    """A plucked string (Karplus-Strong), like a nylon guitar."""
    n = int(seconds * RATE)
    period = max(2, int(RATE / f))
    rng = np.random.default_rng(seed)
    buf = rng.uniform(-1, 1, period)
    buf = np.convolve(buf, np.ones(3) / 3, mode="same")
    out = np.zeros(n, np.float32)
    for i in range(n):
        j = i % period
        out[i] = buf[j]
        buf[j] = 0.996 * (bright * buf[j] + (1 - bright) * buf[j - 1])
    return out


def reed(f, seconds):
    """A harmonium reed: rich, two reeds a little apart, soft start and end."""
    t = np.arange(int(seconds * RATE)) / RATE
    wave = np.zeros_like(t)
    for detune in (1.0, 1.003):
        for h in range(1, 9):
            wave += np.sin(2 * np.pi * f * detune * h * t) / h ** 1.2
    env = np.minimum(1, t / 0.06) * np.minimum(1, (seconds - t) / 0.12).clip(0, 1)
    return (wave * env).astype(np.float32)


def flute(f, seconds):
    """A bansuri note: soft, breathy, with a little vibrato after it starts."""
    t = np.arange(int(seconds * RATE)) / RATE
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.clip((t - 0.15) / 0.15, 0, 1)
    phase = 2 * np.pi * np.cumsum(f * vib) / RATE
    wave = np.sin(phase) + 0.18 * np.sin(2 * phase) + 0.05 * np.sin(3 * phase)
    breath = noise(seconds, seconds, 1500, 6000, int(f)) * 0.06
    env = np.minimum(1, t / 0.07) * np.minimum(1, (seconds - t) / 0.08).clip(0, 1)
    return ((wave + breath[:len(t)]) * env).astype(np.float32)


def drum(f0, f1, seconds, decay, harmonics=((1, 1.0),)):
    """A tuned drum whose pitch slides from f0 to f1 (the tabla's bayan, the dholak's bass)."""
    t = np.arange(int(seconds * RATE)) / RATE
    f = f1 + (f0 - f1) * np.exp(-t / 0.05)
    phase = 2 * np.pi * np.cumsum(f) / RATE
    wave = sum(a * np.sin(h * phase) for h, a in harmonics)
    return (wave * np.minimum(1, t / 0.002) * np.exp(-t / decay)).astype(np.float32)


def bell(seconds, seed):
    """Manjira: two small cymbals, bright and ringing."""
    t = np.arange(int(seconds * RATE)) / RATE
    rng = np.random.default_rng(seed)
    wave = sum(np.sin(2 * np.pi * f * t + rng.uniform(0, 6)) for f in (3120, 4370, 5230, 6890, 8150))
    return (wave / 5 * np.exp(-t / 0.35)).astype(np.float32)


def chord_steps(inside):
    return CHORDS[chord_for(inside) if inside else 0]


def band_musicbox(n, bars, melody, beat, bar, end):
    band = np.zeros(n, np.float32)
    shaker = noise(0.08, 0.025, 5000, 11000, 1)
    clap = noise(0.12, 0.03, 900, 3000, 2)
    for at, inside in bars:
        chord = chord_steps(inside)
        for i in range(4):
            x = at + i * beat
            add(band, tone(freq(chord[[0, 1, 2, 1][i]] + 7), 1.0, 0.3), x, 0.16)
            if i in (0, 2):
                add(band, tone(freq(chord[0] - 14), 1.5, 0.5, ((1, 1.0), (2, 0.15))), x, 0.3 if i == 0 else 0.2)
            if i in (1, 3):
                add(band, clap, x, 0.06)
            add(band, shaker, x + beat / 2, 0.03)
    for x, step, length in melody:
        add(band, tone(freq(step + 7), 0.9, 0.35, ((1, 1.0), (2, 0.1), (3, 0.05))), x, 0.1)
    for st in (0, 2, 4, 7):
        add(band, tone(freq(st + 7), 2.5, 0.8), end, 0.1)
    return band


def band_tabla(n, bars, melody, beat, bar, end):
    """Tabla in keherwa (dha ge na ti, na ka dhi na), harmonium chords and a bansuri."""
    band = np.zeros(n, np.float32)
    sa = freq(7)
    na = lambda: tone(sa, 0.5, 0.12, ((1, 1.0), (2.01, 0.5), (3.0, 0.3), (4.1, 0.1)))
    ti = lambda: tone(sa * 1.5, 0.15, 0.04, ((1, 1.0), (2.3, 0.4)))
    ge = lambda: drum(140, 95, 0.6, 0.28, ((1, 1.0), (2, 0.2)))
    ka = lambda: noise(0.06, 0.015, 150, 900, 7)
    pattern = [("dha",), ("ge",), ("na",), ("ti",), ("na",), ("ka",), ("dhi",), ("na",)]
    sounds = {"na": [(na, 0.5)], "ti": [(ti, 0.35)], "ge": [(ge, 0.7)], "ka": [(ka, 0.25)],
              "dha": [(na, 0.5), (ge, 0.8)], "dhi": [(ti, 0.3), (ge, 0.6)]}
    for at, inside in bars:
        for k, (bol,) in enumerate(pattern):
            for make, g in sounds[bol]:
                add(band, make(), at + k * beat / 2, g * 0.55)
        chord = chord_steps(inside)
        for st in chord:
            add(band, reed(freq(st), bar * 0.98), at, 0.05)
    for x, step, length in melody:
        add(band, flute(freq(step + 7), length * 0.95), x, 0.11)
    for st in (0, 2, 4):
        add(band, reed(freq(st), 2.5), end, 0.06)
    add(band, na(), end, 0.5)
    add(band, ge(), end, 0.8)
    return band


def band_dholak(n, bars, melody, beat, bar, end):
    """Dholak, manjira and a bansuri: a village fair, quick and happy."""
    band = np.zeros(n, np.float32)
    dhin = lambda: drum(120, 70, 0.7, 0.3, ((1, 1.0), (2, 0.15)))
    ta = lambda: noise(0.1, 0.035, 700, 4000, 3) * 0.7 + tone(320, 0.1, 0.03)
    for at, inside in bars:
        for k, (what, g) in enumerate([(dhin, 1.0), (ta, 0.5), (ta, 0.35), (dhin, 0.7),
                                       (ta, 0.5), (dhin, 0.6), (ta, 0.5), (ta, 0.35)]):
            add(band, what(), at + k * beat / 2, g * 0.6)
        for i in (1, 3):
            add(band, bell(0.6, i), at + i * beat, 0.12)
        chord = chord_steps(inside)
        add(band, tone(freq(chord[0] - 7), bar, 0.6, ((1, 1.0), (2, 0.3))), at, 0.12)
    for x, step, length in melody:
        add(band, flute(freq(step + 14), length * 0.9), x, 0.08)
    add(band, dhin(), end, 0.8)
    add(band, bell(1.5, 9), end, 0.15)
    return band


def band_guitar(n, bars, melody, beat, bar, end):
    """A gentle nylon guitar picking the chords, soft shaker, a little piano on the tune."""
    band = np.zeros(n, np.float32)
    shaker = noise(0.08, 0.025, 5000, 11000, 1)
    cache = {}
    def pl(f, sec):
        key = (round(f, 1), sec)
        if key not in cache:
            cache[key] = pluck(f, sec, 0.5, int(f))
        return cache[key]
    for at, inside in bars:
        chord = chord_steps(inside)
        order = [chord[0] - 7, chord[1], chord[2], chord[1], chord[0], chord[1], chord[2], chord[1]]
        for k, st in enumerate(order):
            add(band, pl(freq(st), 1.6), at + k * beat / 2, 0.22 if k == 0 else 0.13)
        for i in range(4):
            add(band, shaker, at + i * beat + beat / 2, 0.025)
    for x, step, length in melody:
        add(band, tone(freq(step + 7), 1.2, 0.5, ((1, 1.0), (2, 0.2), (3, 0.05))), x, 0.05)
    for st in (-7, 0, 2, 4):
        add(band, pl(freq(st), 3.0), end + 0.04 * (st + 7) / 7, 0.18)
    return band


BANDS = {"musicbox": band_musicbox, "tabla": band_tabla, "dholak": band_dholak, "guitar": band_guitar}
LABEL = {"musicbox": "with music box", "tabla": "with tabla, harmonium and flute",
         "dholak": "with dholak, manjira and flute", "guitar": "with soft guitar"}
GAIN = {"musicbox": 0.24, "tabla": 0.3, "dholak": 0.3, "guitar": 0.28}


def save(samples, path):
    tmp = path + ".wav"
    sf.write(tmp, samples, RATE)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", tmp, "-ac", "1", "-b:a", "128k", path], check=True)
    os.remove(tmp)


def trim(x):
    loud = np.flatnonzero(np.abs(x) > 0.03 * (np.max(np.abs(x)) or 1))
    return x[max(0, loud[0] - 600): loud[-1] + 1200] if len(loud) else x


def chant_line(x, notes, length, hindi):
    """Her own spoken line, slowed a little and drawn toward the tune word by word: the natural
    rise and fall of her voice stays, nothing is held or bent hard."""
    f0, t = pw.harvest(x, RATE, frame_period=FRAME, f0_floor=80, f0_ceil=700)
    sp = pw.cheaptrick(x, f0, t, RATE)
    ap = pw.d4c(x, f0, t, RATE)
    db = frame_db(x)[:len(f0)]
    edges = syllable_edges(db, f0, len(notes))
    factor = np.ones(len(f0))
    for k, (step, _) in enumerate(notes):
        seg = f0[edges[k]:edges[k + 1]]
        v = seg[seg > 0]
        if len(v) >= 2:
            factor[edges[k]:edges[k + 1]] = (freq(step) / np.median(v)) ** PULL
    factor = np.exp(np.convolve(np.log(factor), np.ones(19) / 19, mode="same"))
    f0 = np.where(f0 > 0, f0 * factor, 0)
    want = int(length * 1000 / FRAME)
    idx = np.floor(np.arange(want) * len(f0) / max(want, 1)).astype(int)
    y = pw.synthesize(f0[idx].copy(order="C"), sp[idx].copy(order="C"), ap[idx].copy(order="C"), RATE, FRAME)
    return y.astype(np.float32)


PULL = 0.5


def main_soft(style, src, lines, tune_name, out_name, hindi):
    """chant: a gentle sing-song in her own voice; recite: said to the beat, exactly as she said it."""
    tempo, patterns = tune_for(tune_name)
    spoken = [trim(p) for p in split_lines(load(src), len(lines))]
    print(f"{len(spoken)} spoken lines for {len(lines)} written lines")
    d = float(np.median([len(p) / RATE for p in spoken]))
    stretch = 1.3 if style == "chant" else 1.08
    bar = float(np.clip(d * stretch / 0.9, 1.9, 3.2))
    beat = bar / 4
    intro_bars = 2
    start = intro_bars * bar + 0.3
    plan, clock = [], start
    for n, (line, piece) in enumerate(zip(lines, spoken)):
        words = [w.strip(",.।!?") for w in line.split()]
        counts = [syllables(w, hindi) for w in words]
        notes = [[st, b / 2] for st, b in fit(parse(patterns[n % len(patterns)]), sum(counts))]
        length = min(len(piece) / RATE * stretch, bar * 0.95)
        plan.append((clock, piece, notes, words, length))
        clock += bar
        if n % 2 == 1:
            clock += bar * 0.5
    total = clock + 3.0
    voice = np.zeros(int(total * RATE) + RATE, np.float32)
    for at, piece, notes, words, length in plan:
        if style == "chant":
            y = chant_line(piece, notes, length, hindi)
        else:
            y = slow_to(piece, length).astype(np.float32) if abs(length - len(piece) / RATE) > 0.03 else piece.astype(np.float32)
        i = int(at * RATE)
        voice[i:i + len(y)] += y[:len(voice) - i]
    voice *= 0.85 / (np.max(np.abs(voice)) or 1)
    bars = [(0.3 + b * bar, []) for b in range(intro_bars)] + [(at, notes) for at, _, notes, _, _ in plan]
    melody = []
    for at, _, notes, _, _ in plan:
        x = at
        for st, b in notes:
            melody.append((x, st, b * beat)); x += b * beat
    x = 0.3
    for st, b in plan[0][2] * 2:
        melody.append((x, st, b * beat)); x += b * beat
    end = plan[-1][0] + bar
    styles = sys.argv[5].split(",") if len(sys.argv) > 5 else ["tabla"]
    for band_style in styles:
        band = BANDS[band_style](len(voice), bars, melody, beat, bar, end)
        band *= GAIN.get(band_style, 0.24) * 0.85 / (np.max(np.abs(band)) or 1)
        mixed = voice + band
        mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)
        save(mixed, f"out/{out_name} - {LABEL[band_style]}.mp3")
    save(voice[int((start - 0.4) * RATE):], f"out/{out_name} - voice only.mp3")
    poem = os.environ.get("TIMING_TEXT")
    if poem:
        text = open(poem, encoding="utf-8").read().strip()
        ranges = []
        for m in re.finditer(r"[^\n]+", text):
            words = m.group(0).strip()
            if words:
                a = m.start() + m.group(0).index(words)
                ranges.append((a, a + len(words)))
        assert len(ranges) == len(plan), (poem, len(ranges), len(plan))
        for label, shift in (("music", 0.0), ("voice", start - 0.4)):
            with open(f"out/{out_name} - {label}.timing", "w") as f:
                f.write(f"0 {round((start - shift) * 1000) - 200} -1 -1\n")
                for (at, _, _, _, length), (a, b) in zip(plan, ranges):
                    f.write(f"{round((at - shift) * 1000)} {round((at - shift + length) * 1000)} {a} {b}\n")
    print(style, out_name, f"{total:.1f}s, bar {bar:.2f}s")


def main():
    src, text_file, tune_name, out_name = sys.argv[1:5]
    lines = [l.strip() for l in open(text_file, encoding="utf-8") if l.strip()]
    hindi = any("\u0900" <= c <= "\u097f" for c in "".join(lines))
    style = os.environ.get("SING_STYLE", "sing")
    if style in ("chant", "recite"):
        return main_soft(style, src, lines, tune_name, out_name, hindi)
    tempo, patterns = tune_for(tune_name)
    beat = 60 / tempo
    bar = 4 * beat
    spoken = split_lines(load(src), len(lines))
    print(f"{len(spoken)} spoken lines for {len(lines)} written lines")

    intro_bars = 2
    start = intro_bars * bar + 0.3
    global NUCLEUS
    mode = os.environ.get("SING_MODE", "auto")   # auto, plain, slow, nucleus, both
    NUCLEUS = (not hindi) if mode == "auto" else mode in ("nucleus", "both")
    slow_on = (not hindi) if mode == "auto" else mode in ("slow", "both")
    plan, clock = [], start
    for n, (line, piece) in enumerate(zip(lines, spoken)):
        words = [w.strip(",.।!?") for w in line.split()]
        counts = [syllables(w, hindi) for w in words]
        if slow_on and len(piece) / RATE < 0.26 * sum(counts):
            # fast Telugu lines: give each syllable room before finding its edges
            piece = np.concatenate([np.zeros(1200), slow_to(piece, 0.26 * sum(counts)), np.zeros(1200)])
        notes = fit(parse(patterns[n % len(patterns)]), sum(counts))
        plan.append((clock, piece, notes, words, counts))
        clock += 2 * bar
        if n % 2 == 1:
            clock += bar * 0.5
    total = clock + 3.0

    count = int(total * 1000 / FRAME) + 1
    f0 = np.zeros(count)
    sp = ap = None
    log = open(f"out/{out_name} - syllables.txt", "w", encoding="utf-8")
    for at, piece, notes, words, counts in plan:
        lf0, lsp, lap, edges = sing_line(piece, notes, beat)
        if sp is None:
            sp = np.full((count, lsp.shape[1]), 1e-12)
            ap = np.ones((count, lsp.shape[1]))
        i = int(at * 1000 / FRAME)
        j = min(count, i + len(lf0))
        f0[i:j], sp[i:j], ap[i:j] = lf0[:j - i], lsp[:j - i], lap[:j - i]
        log.write(f"{' '.join(words)} | syllables {counts} = {sum(counts)} | edges(ms) {[e * 5 for e in edges]}\n")
    log.close()
    voice = pw.synthesize(f0, sp, ap, RATE, FRAME).astype(np.float32)
    voice *= 0.85 / (np.max(np.abs(voice)) or 1)

    bars = [(0.3 + b * bar, []) for b in range(intro_bars)]
    for at, _, notes, _, _ in plan:
        x, first, second = 0.0, [], []
        for step, beats in notes:
            (first if x < 4 else second).append((step, beats))
            x += beats
        bars += [(at, first), (at + bar, second)]
    melody = []
    for at, _, notes, _, _ in plan:
        x = at
        for step, beats in notes:
            melody.append((x, step, beats * beat))
            x += beats * beat
    # the intro plays the first line's tune
    x = 0.3
    for step, beats in plan[0][2]:
        melody.append((x, step, beats * beat))
        x += beats * beat
    end = plan[-1][0] + 2 * bar
    styles = sys.argv[5].split(",") if len(sys.argv) > 5 else ["musicbox"]
    for style in styles:
        band = BANDS[style](len(voice), bars, melody, beat, bar, end)
        band *= GAIN.get(style, 0.24) / (np.max(np.abs(band)) or 1)
        mixed = voice + band
        mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)
        save(mixed, f"out/{out_name} - {LABEL[style]}.mp3")
    save(voice[int((start - 0.4) * RATE):], f"out/{out_name} - voice only.mp3")
    poem = os.environ.get("TIMING_TEXT")
    if poem:
        # The app highlights each line as it is sung: "startMs endMs from to", title first
        text = open(poem, encoding="utf-8").read().strip()
        ranges = []
        for m in re.finditer(r"[^\n]+", text):
            words = m.group(0).strip()
            if words:
                a = m.start() + m.group(0).index(words)
                ranges.append((a, a + len(words)))
        assert len(ranges) == len(plan), (poem, len(ranges), len(plan))
        for label, shift in (("music", 0.0), ("voice", start - 0.4)):
            with open(f"out/{out_name} - {label}.timing", "w") as f:
                f.write(f"0 {round((start - shift) * 1000) - 200} -1 -1\n")
                for (at, _, notes, _, _), (a, b) in zip(plan, ranges):
                    length = sum(n[1] for n in notes) * beat
                    f.write(f"{round((at - shift) * 1000)} {round((at - shift + length) * 1000)} {a} {b}\n")
    print("sung", out_name, f"{total:.1f}s")


if __name__ == "__main__":
    os.makedirs("out", exist_ok=True)
    main()
