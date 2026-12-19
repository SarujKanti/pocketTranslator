# Cloned Hindi/Telugu voices with IndicF5 (AI4Bharat, MIT licence; gated: needs the user's HF_TOKEN secret). Reference voices: Google FLEURS (CC BY 4.0), real volunteers who
# recorded for open reuse. Prompt format follows Kenpath's own svara-tts-inference code (Apache-2.0).
import csv, io, os, subprocess, sys, tarfile, time, traceback
import numpy as np, soundfile as sf, torch, torchaudio
from huggingface_hub import hf_hub_download, HfApi
from transformers import AutoModel

import glob, re
lang, voice, shard, nshards = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
code = {"Hindi": "hi_in", "Telugu": "te_in"}[lang]
folder = {"Hindi": "stories/hi", "Telugu": "stories/te"}[lang]
names = sorted(os.path.splitext(os.path.basename(p))[0] for p in glob.glob(folder + "/*.txt") if not p.endswith("titles.txt"))[shard::nshards]
if os.environ.get("ONLY"): names = os.environ["ONLY"].split()
titles = {}
for l in open(folder + "/titles.txt", encoding="utf-8"):
    m = re.match(r"\s*story:\s*(\S+)\s*=\s*(.+)", l)
    if m: titles[m.group(1)] = m.group(2).strip()
print("stories", names, flush=True)
torch.set_num_threads(os.cpu_count())
os.makedirs("out", exist_ok=True)
TOKEN = os.environ.get("HF_TOKEN", "").strip()
if not TOKEN:
    print("HF_TOKEN SECRET MISSING", flush=True); sys.exit(2)
try:
    HfApi().model_info("ai4bharat/IndicF5", token=TOKEN, files_metadata=False)
    hf_hub_download("ai4bharat/IndicF5", "config.json", token=TOKEN)
    print("HF_TOKEN ok, IndicF5 access granted", flush=True)
except Exception as e:
    print("INDICF5 ACCESS FAILED:", type(e).__name__, str(e)[:300], flush=True); sys.exit(3)

# ---- pick a clean ~9 s reference clip from FLEURS ----
rows = []
for split in ["dev", "test", "train"]:
    tsv = hf_hub_download("google/fleurs", f"data/{code}/{split}.tsv", repo_type="dataset")
    for r in csv.reader(open(tsv, encoding="utf-8"), delimiter="\t"):
        if len(r) >= 7: rows.append((split, r[1], r[2], int(r[5]), r[6]))
    if len(rows) > 300: break
want = "FEMALE" if voice.startswith("f") else "MALE"
cands = [r for r in rows if r[4].upper() == want and 7.5 * 16000 <= r[3] <= 11.5 * 16000]
print("candidates", len(cands), flush=True)
splits = sorted({c[0] for c in cands})
audio = {}
for split in splits:
    tgz = hf_hub_download("google/fleurs", f"data/{code}/audio/{split}.tar.gz", repo_type="dataset")
    with tarfile.open(tgz) as tf:
        want = {c[1] for c in cands if c[0] == split}
        for m in tf:
            base = os.path.basename(m.name)
            if base in want:
                audio[base] = tf.extractfile(m).read()

def quality(wav, sr):
    # Prefer steady, clean speech: high speech-to-floor level ratio, little clipping.
    x = wav / (np.abs(wav).max() + 1e-9)
    frames = np.lib.stride_tricks.sliding_window_view(x, int(0.03 * sr))[::int(0.015 * sr)]
    e = 10 * np.log10((frames ** 2).mean(1) + 1e-10)
    return float(np.percentile(e, 90) - np.percentile(e, 10)) - 50 * float((np.abs(wav) > 0.99).mean())

scored = []
for split, name, text, n, g in cands:
    if name not in audio: continue
    wav, sr = sf.read(io.BytesIO(audio[name]), dtype="float32")
    if wav.ndim > 1: wav = wav.mean(1)
    dur = len(wav) / sr
    rate = len(text) / max(dur, 0.1)  # characters per second: lower is calmer
    if not (5 <= dur <= 11): continue  # IndicF5 works best with a short, clean reference
    scored.append((quality(wav, sr) - 1.5 * rate, name, text, wav, sr))
scored.sort(key=lambda s: -s[0])
pick = scored[0 if voice in ("f1", "m1") else 1]
_, ref_name, ref_text, ref_wav, ref_sr = pick
print("reference", ref_name, repr(ref_text), flush=True)
sf.write(f"out/{lang} {voice} reference (Google FLEURS, CC BY 4.0).wav", ref_wav, ref_sr)
open(f"out/{lang} {voice} reference.txt", "w", encoding="utf-8").write(f"FLEURS {code} {ref_name}\n{ref_text}\nLicence: CC BY 4.0 (Google FLEURS)\n")

# ---- IndicF5 ----
t0 = time.time()
model = AutoModel.from_pretrained("ai4bharat/IndicF5", trust_remote_code=True, token=TOKEN, low_cpu_mem_usage=False, device_map=None)
print("loaded in", round(time.time() - t0), "s", flush=True)
ref_path = f"out/{lang} {voice} reference (Google FLEURS, CC BY 4.0).wav"
who = {"f1": "woman 1", "f2": "woman 2", "m1": "man"}[voice]
print("model parts:", [k for k in dir(model) if not k.startswith("__")][:60], flush=True)
ema = getattr(model, "ema_model", None)
voc = getattr(model, "vocoder", None)
try:
    from f5_tts.infer.utils_infer import infer_process, preprocess_ref_audio_text
    pre_audio, pre_text = preprocess_ref_audio_text(ref_path, ref_text)
    ref_len = sf.info(pre_audio).duration
except Exception:
    traceback.print_exc(); infer_process = None
print("own length control:", infer_process is not None and ema is not None, flush=True)
from faster_whisper import WhisperModel
ear = WhisperModel("small", device="cpu", compute_type="int8")
heard = open("out/heard.txt", "a", encoding="utf-8")
LEAD_IN, AFTER_TITLE, BETWEEN_SENTENCES, BETWEEN_PARAGRAPHS, TAIL = 0.25, 0.9, 0.45, 0.85, 0.6

def speak(line):
    want = len(line) * 0.085
    a = None
    if infer_process is not None and ema is not None:
        try:
            a, _, _ = infer_process(pre_audio, pre_text, line, ema, voc, mel_spec_type="vocos",
                                    fix_duration=ref_len + max(want, 1.2), device="cpu")
        except Exception:
            traceback.print_exc()
    if a is None:
        a = model(line, ref_audio_path=ref_path, ref_text=ref_text)
    a = np.asarray(a)
    if a.dtype == np.int16: a = a.astype(np.float32) / 32768.0
    a = a.astype(np.float32).reshape(-1)
    if len(a) / 24000 < want:
        tempo = max(0.6, (len(a) / 24000) / want)
        sf.write("tmp_in.wav", a, 24000)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "tmp_in.wav", "-af", f"atempo={tempo:.3f}", "tmp_out.wav"])
        a, _ = sf.read("tmp_out.wav", dtype="float32")
    env = np.abs(a) > 0.02 * (np.abs(a).max() + 1e-9)
    idx = np.where(env)[0]
    if len(idx): a = a[max(0, idx[0] - 1200): idx[-1] + 2400]
    return a

def sentences(paragraph, offset):
    # the same parts as the app's reading, with the Hindi full stop (danda) ending a sentence too
    parts = []
    for m in re.finditer(r'[^.!?।]*[.!?।]+["”]?|[^.!?।]+$', paragraph):
        text = m.group(0)
        start = m.start() + len(text) - len(text.lstrip())
        text = text.strip()
        if not text:
            continue
        if parts and text[0] in ",;":
            s0, _, _ = parts[-1]
            parts[-1] = (s0, offset + m.end(), paragraph[s0 - offset:m.end()].strip())
        else:
            parts.append((offset + start, offset + start + len(text), text))
    return parts

for name in names:
    text = open(f"{folder}/{name}.txt", encoding="utf-8").read().strip()
    title = titles.get(name, "")
    t1 = time.time()
    audio, timing, clock = [np.zeros(int(24000 * LEAD_IN), np.float32)], [], LEAD_IN
    def put(a, s, e):
        global clock
        timing.append((clock, clock + len(a) / 24000, s, e)); audio.append(a); clock += len(a) / 24000
    def rest(sec):
        global clock
        audio.append(np.zeros(int(24000 * sec), np.float32)); clock += sec
    if title:
        put(speak(title + "।" if lang == "Hindi" else title + "."), -1, -1); rest(AFTER_TITLE)
    pieces = []
    for block in re.finditer(r"(?:[^\n]+\n?)+", text):
        ss = sentences(block.group(0).rstrip("\n"), block.start())
        for k, (s, e, words) in enumerate(ss):
            pieces.append((s, e, words, BETWEEN_PARAGRAPHS if k == len(ss) - 1 else BETWEEN_SENTENCES))
    for s, e, words, pause in pieces:
        assert text[s:e].strip() == words, (name, text[s:e], words)
        try:
            put(speak(words), s, e)
        except Exception:
            traceback.print_exc()
        rest(pause)
    wav = np.concatenate(audio)
    peak = float(np.abs(wav).max()) or 1.0
    wav = wav * (0.89 / peak)
    sf.write(f"out/{name}.wav", wav, 24000)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f"out/{name}.wav", "-ac", "1", "-c:a", "libvorbis", "-q:a", "3", f"out/{name}.ogg"], check=True)
    os.remove(f"out/{name}.wav")
    with open(f"out/{name}.timing", "w", encoding="utf-8") as f:
        for a0, b0, s, e in timing:
            f.write(f"{round(a0 * 1000)} {round(b0 * 1000)} {s} {e}\n")
    segs, _ = ear.transcribe(f"out/{name}.ogg", language={"Hindi": "hi", "Telugu": "te"}[lang])
    heard.write(f"{name}\n  want: {title} {' '.join(p[2] for p in pieces)}\n  heard: {' '.join(x.text for x in segs)}\n")
    heard.flush()
    print(name, len(pieces), "sentences,", round(clock), "s audio in", round(time.time() - t1), "s", flush=True)
heard.close()
print("done in", round(time.time() - t0), "s", flush=True)
