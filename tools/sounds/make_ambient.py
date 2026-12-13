"""
Makes the soft background sounds of the story pages and the little page and sparkle sounds,
from plain waves and noise (nothing recorded, so nothing to license):
  app/src/main/assets/read/en/audio/ambient/{birds,stream,wind,home}.ogg  20 s loops
  app/src/main/assets/read/en/audio/clips/{page,sparkle,clap}.ogg
  python3 tools/sounds/make_ambient.py
"""
import os
import subprocess
import tempfile

import numpy as np
import soundfile as sf

RATE = 24000
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app/src/main/assets/read/en/audio")
rng = np.random.default_rng(7)


def smooth_noise(seconds, a):
    n = int(seconds * RATE)
    # Filter in blocks with numpy for speed: repeated moving averages approximate a low pass
    x = rng.standard_normal(n)
    k = max(1, int(1 / (1 - a)))
    kernel = np.ones(k) / k
    for _ in range(3):
        x = np.convolve(x, kernel, mode="same")
    return x / (np.abs(x).max() + 1e-9)


def swell(n, period, depth, phase=0.0):
    t = np.arange(n) / RATE
    return 1 - depth + depth * (0.5 + 0.5 * np.sin(2 * np.pi * t / period + phase))


def chirp(f0, f1, length, vol):
    t = np.arange(int(length * RATE)) / RATE
    f = np.linspace(f0, f1, t.size)
    ph = 2 * np.pi * np.cumsum(f) / RATE
    env = np.sin(np.pi * np.linspace(0, 1, t.size)) ** 2
    return vol * np.sin(ph) * env


def add(track, clip, at):
    i = int(at * RATE)
    j = min(track.size, i + clip.size)
    track[i:j] += clip[: j - i]


def loop(x, fade=1.5):
    """Makes the end fade into the start, so the sound loops without a click."""
    f = int(fade * RATE)
    head, body = x[:f], x[f:]
    ramp = np.linspace(0, 1, f)
    body[-f:] = body[-f:] * (1 - ramp) + head * ramp
    return body


def birds(seconds=21.5):
    n = int(seconds * RATE)
    x = 0.05 * smooth_noise(seconds, 0.97) * swell(n, 9, 0.5)
    t = 0.3
    while t < seconds - 1:
        base = rng.uniform(2200, 4200)
        for k in range(rng.integers(2, 5)):
            add(x, chirp(base, base * rng.uniform(1.1, 1.5), rng.uniform(0.06, 0.12), 0.16), t + k * 0.13)
        t += rng.uniform(0.9, 2.6)
    return loop(x)


def stream(seconds=21.5):
    n = int(seconds * RATE)
    x = 0.22 * smooth_noise(seconds, 0.6) * swell(n, 3.1, 0.35)
    for _ in range(int(seconds * 6)):
        f = rng.uniform(500, 1400)
        add(x, chirp(f, f * 1.6, rng.uniform(0.02, 0.05), 0.07), rng.uniform(0, seconds - 0.2))
    return loop(x)


def wind(seconds=21.5):
    n = int(seconds * RATE)
    return loop(0.3 * smooth_noise(seconds, 0.985) * swell(n, 7.3, 0.8) * swell(n, 2.9, 0.3, 1.0))


def home(seconds=21.5):
    """A cosy fire: a low warm hum and little crackles."""
    n = int(seconds * RATE)
    x = 0.12 * smooth_noise(seconds, 0.99) * swell(n, 5, 0.4)
    for _ in range(int(seconds * 5)):
        length = int(rng.uniform(0.004, 0.012) * RATE)
        crack = rng.standard_normal(length) * np.exp(-np.linspace(0, 6, length)) * rng.uniform(0.1, 0.3)
        add(x, crack, rng.uniform(0, seconds - 0.1))
    return loop(x)


def page():
    """A paper page turning: a quick soft swish."""
    length = int(0.32 * RATE)
    x = rng.standard_normal(length)
    x = np.convolve(x, np.ones(6) / 6, mode="same")
    env = np.sin(np.pi * np.linspace(0, 1, length) ** 0.7) ** 2
    return 0.5 * x * env


def sparkle():
    """A little magic twinkle: quick bells going up."""
    out = np.zeros(int(0.9 * RATE))
    for k, f in enumerate([1568, 2093, 2637, 3136, 4186]):
        t = np.arange(int(0.5 * RATE)) / RATE
        bell = (np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * 2.01 * f * t)) * np.exp(-t * 7)
        add(out, 0.18 * bell, k * 0.07)
    return out


def clap():
    """A hand clap: a sharp burst of noise that dies away fast."""
    length = int(0.18 * RATE)
    x = rng.standard_normal(length) * np.exp(-np.linspace(0, 9, length))
    return 0.8 * (x - np.convolve(x, np.ones(3) / 3, mode="same"))


def save(x, path):
    x = x / (np.abs(x).max() + 1e-9) * 0.8
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix=".wav") as tmp:
        sf.write(tmp.name, x.astype(np.float32), RATE)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", tmp.name, "-ac", "1",
                        "-c:a", "libvorbis", "-q:a", "2", path], check=True)
    print(path, os.path.getsize(path) // 1024, "KB")


def main():
    for name, make in [("birds", birds), ("stream", stream), ("wind", wind), ("home", home)]:
        save(make(), os.path.join(ROOT, "ambient", f"{name}.ogg"))
    save(page(), os.path.join(ROOT, "clips", "page.ogg"))
    save(sparkle(), os.path.join(ROOT, "clips", "sparkle.ogg"))
    save(clap(), os.path.join(ROOT, "clips", "clap.ogg"))


if __name__ == "__main__":
    main()
