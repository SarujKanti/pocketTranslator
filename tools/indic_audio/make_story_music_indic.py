"""
Makes the "with music" version of each Hindi or Telugu story: <name>_music.ogg, the same reading
as <name>.ogg over a soft, slow music bed, with a few small sound effects where the story calls
for them (a splash, birds, wind, footsteps, a knock, a snap, a sparkle of magic, hooves). It is
the Hindi and Telugu version of make_story_music.py: the same bed and sounds, made here from
plain waves and noise so they are ours to ship, with Hindi and Telugu words for the effects.
It needs only numpy and ffmpeg. The timing file stays the same, so it is copied as
<name>_music.timing.

  python3 tools/indic_audio/make_story_music_indic.py <hi|te> <folder with name.ogg, name.timing> <text folder>
"""
import hashlib
import os
import shutil
import subprocess
import sys

import numpy as np

RATE = 24000
MAJOR = [0, 2, 4, 5, 7, 9, 11]
KEYS = [261.63, 293.66, 329.63, 349.23, 392.00]
BED_LEVEL = 0.11
EFFECT_LEVEL = 0.32

# Word stems in a sentence -> the effect that goes with it (Indic letters have no \b, so stems)
EFFECTS = {
    "hi": [
        (("घोड़", "घोडे", "टप-टप", "टपटप"), "hooves"),
        (("पानी", "नदी", "तालाब", "कुआँ", "कुएँ", "कुंए", "समुद्र", "झील", "तैर", "छपाक", "बारिश"), "splash"),
        (("जादू", "परी", "सोने", "सोना", "चमक", "इच्छा"), "sparkle"),
        (("चिड़िया", "चिडिया", "पक्षी", "कौआ", "कौए", "कौवा", "तोता", "तोते", "मोर", "कबूतर", "बत्तख", "हंस", "मैना"), "birds"),
        (("हवा", "आँधी", "आंधी", "तूफ़ान", "तूफान", "फूँक", "फूंक"), "wind"),
        (("दौड़", "दौड", "भागा", "भागी", "भागे", "कूद", "उछल"), "steps"),
        (("दरवाज़", "दरवाज", "खटखट", "खट-खट"), "knock"),
        (("टूट", "तोड़", "लकड़ी", "डंडी", "टहनी"), "snap"),
    ],
    "te": [
        (("గుర్రం", "గుర్రా", "వంతెన"), "hooves"),
        (("నీళ్ళ", "నీళ్ల", "నీరు", "నీటి", "నది", "చెరువు", "బావి", "సముద్ర", "ఈదు", "ఈత", "వాన"), "splash"),
        (("మాయ", "మంత్ర", "బంగారు", "మెరి", "దేవత", "కోరిక"), "sparkle"),
        (("పక్షి", "కాకి", "చిలుక", "నెమలి", "పావుర", "బాతు", "హంస", "పిచ్చుక"), "birds"),
        (("గాలి", "తుఫాను", "ఊది", "ఊదు"), "wind"),
        (("పరుగు", "పరిగెత్త", "పరుగెత్త", "దూకి", "దూకు", "గెంతు"), "steps"),
        (("తలుపు", "తట్టి", "తట్టా"), "knock"),
        (("విరిగ", "విరిచ", "కర్ర", "కొమ్మ"), "snap"),
    ],
}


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


def hooves():
    out = np.zeros(int(1.2 * RATE), np.float32)
    k = tone(180, 0.12, 0.02, ((1, 1.0), (2.7, 0.5), (5.1, 0.2))) + noise(0.12, 0.01, 800, 4000, 5) * 0.3
    for i, at in enumerate((0, 0.22, 0.5, 0.72)):
        add(out, k * (1 if i % 2 == 0 else 0.8), at, 1.0)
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
    return noise(0.25, 0.03, 1000, 8000, 10)


SOUNDS = {"hooves": hooves, "splash": splash, "sparkle": sparkle, "birds": birds,
          "wind": wind, "steps": steps, "knock": knock, "snap": snap}


def pad(seconds, key, seed):
    """A slow, warm wash of chords, with a few soft bell notes floating over it."""
    rng = np.random.default_rng(seed)
    out = np.zeros(int(seconds * RATE) + RATE * 4, np.float32)
    progression = [0, 5, 3, 4]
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


def read(path):
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", path, "-ac", "1", "-ar", str(RATE),
                          "-f", "f32le", "-"], check=True, capture_output=True).stdout
    return np.frombuffer(raw, np.float32).copy()


def write(samples, path):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1",
                    "-i", "-", "-c:a", "libvorbis", "-q:a", "3", path],
                   input=samples.astype(np.float32).tobytes(), check=True)


def make(lang, folder, texts, name):
    text = open(os.path.join(texts, f"{name}.txt"), encoding="utf-8").read().strip()
    voice = read(os.path.join(folder, f"{name}.ogg"))
    seed = int(hashlib.md5(name.encode()).hexdigest(), 16) % 2 ** 32
    bed = pad(len(voice) / RATE, KEYS[seed % len(KEYS)], seed)[:len(voice)]
    bed = np.pad(bed, (0, len(voice) - len(bed)))
    envelope = np.convolve(np.abs(voice), np.ones(int(0.3 * RATE)) / int(0.3 * RATE), "same")
    bed *= 1 - 0.55 * np.minimum(1, envelope / 0.08)
    bed *= BED_LEVEL / (np.max(np.abs(bed)) or 1)
    effects = np.zeros_like(voice)
    last_used, used = {}, []
    for n, line in enumerate(open(os.path.join(folder, f"{name}.timing"), encoding="utf-8")):
        start, end, s, e = map(int, line.split())
        if s < 0:
            continue
        sentence = text[s:e]
        for stems, sound in EFFECTS[lang]:
            if any(st in sentence for st in stems) and n - last_used.get(sound, -9) >= 3:
                last_used[sound] = n
                used.append(sound)
                add(effects, SOUNDS[sound](), max(0, start / 1000 - 0.35), EFFECT_LEVEL)
                break
    mixed = voice + bed + effects * (1 - 0.4 * np.minimum(1, envelope / 0.08))
    mixed *= 0.89 / (np.max(np.abs(mixed)) or 1)
    write(mixed, os.path.join(folder, f"{name}_music.ogg"))
    shutil.copyfile(os.path.join(folder, f"{name}.timing"), os.path.join(folder, f"{name}_music.timing"))
    print(f"{lang} story {name}: with music, effects: {', '.join(used) or 'none'}")


def main():
    lang, folder, texts = sys.argv[1:4]
    wanted = set(sys.argv[4:])
    for file in sorted(os.listdir(folder)):
        if file.endswith(".ogg") and not file.endswith("_music.ogg"):
            name = file[:-4]
            if not wanted or name in wanted:
                make(lang, folder, texts, name)


if __name__ == "__main__":
    main()
