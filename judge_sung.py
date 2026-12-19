"""Keep a sung rhyme only where it comes out clear; otherwise the app gets the clear spoken rhyme
(voice only, no music switch). Usage: judge_sung.py Hindi|Telugu"""
import glob, os, re, subprocess, sys
from difflib import SequenceMatcher
import numpy as np
import sing_indic as si
from faster_whisper import WhisperModel

L = sys.argv[1]; short = "hi" if L == "Hindi" else "te"
model = WhisperModel("medium", device="cpu", compute_type="int8") if short == "hi" else None


def letters(t):
    return "".join(c for c in t if c.isalpha() or "\u0900" <= c <= "\u0c7f")


def score(path, want):
    segs, _ = model.transcribe(path, language=short, vad_filter=False)
    heard = " ".join(s.text for s in segs)
    return SequenceMatcher(None, letters(want), letters(heard)).ratio(), heard


def spoken_timing(mp3, poem, out):
    x = si.load(mp3)
    text = open(poem, encoding="utf-8").read().strip()
    ranges = []
    for m in re.finditer(r"[^\n]+", text):
        w = m.group(0).strip()
        if w:
            a = m.start() + m.group(0).index(w); ranges.append((a, a + len(w)))
    db = si.frame_db(x); loud = db > db.max() - 38
    runs, i = [], 0
    while i < len(loud):
        if loud[i]:
            j = i
            while j < len(loud) and loud[j:j + 50].any():
                j += 1
            runs.append([i, j]); i = j
        else:
            i += 1
    while len(runs) > len(ranges):
        k = min(range(len(runs) - 1), key=lambda k: runs[k + 1][0] - runs[k][1])
        runs[k][1] = runs[k + 1][1]; del runs[k + 1]
    if len(runs) != len(ranges):
        return False
    ms = int(si.FRAME)
    with open(out, "w") as f:
        f.write(f"0 {max(0, runs[0][0] * ms - 200)} -1 -1\n")
        for (a, b), (p, q) in zip(runs, ranges):
            f.write(f"{a * ms} {b * ms} {p} {q}\n")
    return True


def mfcc_cost(a_path, b_path):
    """How far the sung words sound from the spoken words, with the tune ignored (MFCC, DTW)."""
    import librosa
    a, _ = librosa.load(a_path, sr=16000); b, _ = librosa.load(b_path, sr=16000)
    a, _ = librosa.effects.trim(a, top_db=35); b, _ = librosa.effects.trim(b, top_db=35)
    A = librosa.feature.mfcc(y=a, sr=16000, n_mfcc=20)[1:]; B = librosa.feature.mfcc(y=b, sr=16000, n_mfcc=20)[1:]
    A = (A - A.mean(1, keepdims=True)) / (A.std(1, keepdims=True) + 1e-6)
    B = (B - B.mean(1, keepdims=True)) / (B.std(1, keepdims=True) + 1e-6)
    D, wp = librosa.sequence.dtw(X=A, Y=B, metric="euclidean")
    return float(D[-1, -1] / len(wp)), len(a) / max(len(b), 1)


def drop(n, poem, spoken):
    for f in (f"out/{short}/{n}_music.ogg", f"out/{short}/{n}_music.timing"):
        if os.path.exists(f): os.remove(f)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", spoken, "-ac", "1", "-ar", "24000",
                    "-c:a", "libvorbis", "-q:a", "2", f"out/{short}/{n}.ogg"], check=True)
    if not spoken_timing(spoken, poem, f"out/{short}/{n}.timing"):
        print(f"{n}\tno line timing for the spoken rhyme", flush=True)
        if os.path.exists(f"out/{short}/{n}.timing"): os.remove(f"out/{short}/{n}.timing")


if short == "te":
    # Speech recognition can't read Telugu well enough to judge, so each sung rhyme is held
    # against its own clear spoken version: the words must still sound the same.
    rows = []
    for poem in sorted(glob.glob(f"poems/{short}/*.txt")):
        n = os.path.basename(poem)[:-4]
        if os.environ.get("ONLY") and n not in os.environ["ONLY"].split():
            continue
        spoken, sung = f"spoken/{n}.mp3", f"work/{n}.mp3"
        if not os.path.exists(spoken):
            continue
        if os.path.exists(sung) and os.path.exists(f"out/{short}/{n}_music.ogg"):
            cost, ratio = mfcc_cost(sung, spoken)
            rows.append((n, poem, spoken, cost, ratio))
        else:
            print(f"{n}\tnot sung", flush=True); drop(n, poem, spoken)
    costs = np.array([r[3] for r in rows])
    med = float(np.median(costs)); mad = float(np.median(np.abs(costs - med))) or 0.01
    limit = med + 2.0 * mad
    kept = 0
    for n, poem, spoken, cost, ratio in rows:
        good = cost <= limit and 0.8 <= ratio <= 1.8
        print(f"{n}\tcost {cost:.2f} (limit {limit:.2f})\tlength x{ratio:.2f}\t{'KEEP' if good else 'DROP'}", flush=True)
        if good: kept += 1
        else: drop(n, poem, spoken)
    print(f"{L}: sung kept {kept}, spoken only {len(rows) - kept}")
    sys.exit(0)

kept = dropped = 0
for poem in sorted(glob.glob(f"poems/{short}/*.txt")):
    n = os.path.basename(poem)[:-4]
    spoken, sung = f"spoken/{n}.mp3", f"work/{n}.mp3"
    if not os.path.exists(spoken):
        continue
    want = open(poem, encoding="utf-8").read()
    base, _ = score(spoken, want)
    good = False
    if os.path.exists(sung) and os.path.exists(f"out/{short}/{n}_music.ogg"):
        got, heard = score(sung, want)
        good = got >= 0.6 and got >= base * 0.85
        print(f"{n}\tspoken {base:.2f}\tsung {got:.2f}\t{'KEEP' if good else 'DROP'}\t{heard[:80]}", flush=True)
    if good:
        kept += 1; continue
    dropped += 1
    for f in (f"out/{short}/{n}_music.ogg", f"out/{short}/{n}_music.timing"):
        if os.path.exists(f): os.remove(f)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", spoken, "-ac", "1", "-ar", "24000",
                    "-c:a", "libvorbis", "-q:a", "2", f"out/{short}/{n}.ogg"], check=True)
    if not spoken_timing(spoken, poem, f"out/{short}/{n}.timing"):
        print(f"{n}\tno line timing for the spoken rhyme", flush=True)
        if os.path.exists(f"out/{short}/{n}.timing"): os.remove(f"out/{short}/{n}.timing")
print(f"{L}: sung kept {kept}, spoken only {dropped}")
