# Cloned Hindi/Telugu voices with IndicF5 (AI4Bharat, MIT licence; gated: needs the user's HF_TOKEN secret). Reference voices: Google FLEURS (CC BY 4.0), real volunteers who
# recorded for open reuse. Prompt format follows Kenpath's own svara-tts-inference code (Apache-2.0).
import csv, io, os, subprocess, sys, tarfile, time, traceback
import numpy as np, soundfile as sf, torch, torchaudio
from huggingface_hub import hf_hub_download, HfApi
from transformers import AutoModel

lang, voice = sys.argv[1], sys.argv[2]          # voice: f1, f2, m1
code = {"Hindi": "hi_in", "Telugu": "te_in"}[lang]
texts = {
 "Hindi": {"Letters": ["अ से अनार।", "आ से आम।", "इ से इमली।", "क से कबूतर।"],
           "Story": ["एक दिन बहुत गर्मी थी।", "एक प्यासा कौआ पानी ढूँढ रहा था।", "तभी उसे एक घड़ा दिखाई दिया।"],
           "Rhyme": ["मछली जल की रानी है,", "जीवन उसका पानी है।", "हाथ लगाओ डर जाएगी,", "बाहर निकालो मर जाएगी।"]},
 "Telugu": {"Letters": ["అ, అమ్మ.", "ఆ, ఆవు.", "ఇ, ఇల్లు.", "క, కలం."],
            "Story": ["ఒక రోజు బాగా ఎండగా ఉంది.", "ఒక కాకికి చాలా దాహం వేసింది.", "దానికి ఒక కుండ కనిపించింది."],
            "Rhyme": ["చందమామ రావే,", "జాబిల్లి రావే.", "కొండెక్కి రావే,", "గోగుపూలు తేవే."]},
}[lang]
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
        names = {c[1] for c in cands if c[0] == split}
        for m in tf:
            base = os.path.basename(m.name)
            if base in names:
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
for kind, lines in texts.items():
    if voice == "m1" and kind != "Letters":
        continue
    pieces = []
    for line in lines:
        try:
            t1 = time.time()
            want = len(line) * {"Letters": 0.16, "Rhyme": 0.11, "Story": 0.085}[kind]
            a = None
            if infer_process is not None and ema is not None:
                # Set the spoken length ourselves: IndicF5's own guess copies the fast
                # reading pace of the reference, which squashes short lines into a blur.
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
            print(kind, repr(line), round(len(a) / 24000, 1), "s audio in", round(time.time() - t1), "s", flush=True)
            # Teacher pace: stretch short lines so a child can follow (pitch kept, WSOLA via ffmpeg atempo)
            if len(a) / 24000 < want:
                tempo = max(0.6, (len(a) / 24000) / want)
                sf.write("tmp_in.wav", a, 24000)
                subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "tmp_in.wav", "-af", f"atempo={tempo:.3f}", "tmp_out.wav"])
                a, _ = sf.read("tmp_out.wav", dtype="float32")
                print("  slowed to", round(len(a) / 24000, 1), "s", flush=True)
            pieces += [a, np.zeros(int(24000 * (0.55 if kind == "Letters" else 0.3)), np.float32)]
        except Exception:
            traceback.print_exc()
    if not pieces: continue
    wav = np.concatenate(pieces)
    wav = wav / (np.abs(wav).max() + 1e-9) * 0.9
    base = f"out/{lang} IndicF5 {who} - {kind} (app-safe, MIT)"
    sf.write(base + ".wav", wav, 24000)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", base + ".wav", "-b:a", "128k", base + ".mp3"])
    os.remove(base + ".wav")
    segs, _ = ear.transcribe(base + ".mp3", language={"Hindi": "hi", "Telugu": "te"}[lang])
    heard.write(f"{os.path.basename(base)}\n  want: {' '.join(lines)}\n  heard: {' '.join(s.text for s in segs)}\n")
    heard.flush()
heard.close()
print("done in", round(time.time() - t0), "s", flush=True)
