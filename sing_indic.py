"""
Sings a Hindi or Telugu rhyme with the teacher's own cloned voice.

The rhyme is first spoken line by line by the teacher voice (IndicF5). Here the WORLD vocoder
keeps that voice as it is, but holds each syllable for its note and sets it to the note's pitch,
with a little vibrato and gentle glides between notes, so it sounds like her singing. Under it
plays a soft music box, bass, claps and a shaker on chords that fit the tune.

Usage: python sing_indic.py in.mp3 lines.txt tune_name out_name
Makes out/<out_name> - with music.mp3 and out/<out_name> - voice only.mp3.
"""
import os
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
        w = smooth[i - 12:i + 13]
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


def save(samples, path):
    tmp = path + ".wav"
    sf.write(tmp, samples, RATE)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", tmp, "-ac", "1", "-b:a", "128k", path], check=True)
    os.remove(tmp)


def main():
    src, text_file, tune_name, out_name = sys.argv[1:5]
    lines = [l.strip() for l in open(text_file, encoding="utf-8") if l.strip()]
    hindi = any("\u0900" <= c <= "\u097f" for c in "".join(lines))
    tempo, patterns = TUNES[tune_name]
    beat = 60 / tempo
    bar = 4 * beat
    spoken = split_lines(load(src), len(lines))
    print(f"{len(spoken)} spoken lines for {len(lines)} written lines")

    intro_bars = 2
    start = intro_bars * bar + 0.3
    plan, clock = [], start
    for n, (line, piece) in enumerate(zip(lines, spoken)):
        words = [w.strip(",.।!?") for w in line.split()]
        counts = [syllables(w, hindi) for w in words]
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

    band = np.zeros_like(voice)
    shaker = noise(0.08, 0.025, 5000, 11000, 1)
    clap = noise(0.12, 0.03, 900, 3000, 2)
    bars = [(0.3 + b * bar, []) for b in range(intro_bars)]
    for at, _, notes, _, _ in plan:
        x, first, second = 0.0, [], []
        for step, beats in notes:
            (first if x < 4 else second).append((step, beats))
            x += beats
        bars += [(at, first), (at + bar, second)]
    for at, inside in bars:
        chord = CHORDS[chord_for(inside) if inside else 0]
        for i in range(4):
            x = at + i * beat
            add(band, tone(freq(chord[[0, 1, 2, 1][i]] + 7), 1.0, 0.3), x, 0.16)
            if i in (0, 2):
                add(band, tone(freq(chord[0] - 14), 1.5, 0.5, ((1, 1.0), (2, 0.15))), x, 0.3 if i == 0 else 0.2)
            if i in (1, 3):
                add(band, clap, x, 0.06)
            add(band, shaker, x + beat / 2, 0.03)
    for at, _, notes, _, _ in plan:
        x = at
        for step, beats in notes:
            add(band, tone(freq(step + 7), 0.9, 0.35, ((1, 1.0), (2, 0.1), (3, 0.05))), x, 0.1)
            x += beats * beat
    end = plan[-1][0] + 2 * bar
    for st in (0, 2, 4, 7):
        add(band, tone(freq(st + 7), 2.5, 0.8), end, 0.1)
    add(band, tone(freq(-14), 2.5, 0.9, ((1, 1.0), (2, 0.15))), end, 0.3)
    band *= 0.24 / (np.max(np.abs(band)) or 1)
    mixed = voice + band
    mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)
    save(mixed, f"out/{out_name} - with music.mp3")
    save(voice[int((start - 0.4) * RATE):], f"out/{out_name} - voice only.mp3")
    print("sung", out_name, f"{total:.1f}s")


if __name__ == "__main__":
    os.makedirs("out", exist_ok=True)
    main()
