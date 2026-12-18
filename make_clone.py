# Cloned Hindi/Telugu voices with Svara TTS voice clone (Kenpath, Apache-2.0, open download, no sign-in)
# and the SNAC 24 kHz codec (MIT). Reference voices: Google FLEURS (CC BY 4.0), real volunteers who
# recorded for open reuse. Prompt format follows Kenpath's own svara-tts-inference code (Apache-2.0).
import csv, io, os, subprocess, sys, tarfile, time, traceback
import numpy as np, soundfile as sf, torch, torchaudio
from huggingface_hub import hf_hub_download
from transformers import AutoTokenizer, AutoModelForCausalLM
from snac import SNAC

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
    scored.append((quality(wav, sr), name, text, wav, sr))
scored.sort(key=lambda s: -s[0])
pick = scored[0 if voice in ("f1", "m1") else 1]
_, ref_name, ref_text, ref_wav, ref_sr = pick
print("reference", ref_name, repr(ref_text), flush=True)
sf.write(f"out/{lang} {voice} reference (Google FLEURS, CC BY 4.0).wav", ref_wav, ref_sr)
open(f"out/{lang} {voice} reference.txt", "w", encoding="utf-8").write(f"FLEURS {code} {ref_name}\n{ref_text}\nLicence: CC BY 4.0 (Google FLEURS)\n")

# ---- models ----
t0 = time.time()
MODEL = "kenpath/svara-tts-voiceclone-beta"
tok = AutoTokenizer.from_pretrained(MODEL)
model = AutoModelForCausalLM.from_pretrained(MODEL, torch_dtype=torch.bfloat16, low_cpu_mem_usage=True).eval()
snac = SNAC.from_pretrained("hubertsiuzdak/snac_24khz").eval()
print("loaded in", round(time.time() - t0), "s", flush=True)

BOS, EOT, AUD = 128000, 128009, 156939
SOS, EOS, SOH, EOH, SOA, EOA = 128257, 128258, 128259, 128260, 128261, 128262
OFF = 128266

r = torch.tensor(ref_wav)[None]
r = torchaudio.functional.resample(r, ref_sr, 24000)[None]
with torch.no_grad():
    c = snac.encode(r)
ref_tokens = []
for i in range(c[0].shape[1]):
    f = [c[0][0][i], c[1][0][2*i], c[2][0][4*i], c[2][0][4*i+1], c[1][0][2*i+1], c[2][0][4*i+2], c[2][0][4*i+3]]
    ref_tokens += [int(v) + OFF + k * 4096 for k, v in enumerate(f)]

def human(text):
    return [SOH, AUD, *tok.encode(text, add_special_tokens=False), EOH, EOT]

def speak(line):
    ids = [BOS, *human(ref_text), SOA, SOS, *ref_tokens, EOS, EOA, EOT, *human(line), SOA, SOS]
    ids = torch.tensor([ids])
    t = time.time()
    with torch.no_grad():
        out = model.generate(ids, attention_mask=torch.ones_like(ids), max_new_tokens=1200, do_sample=True,
                             temperature=0.6, top_p=0.9, repetition_penalty=1.1, eos_token_id=[EOS, EOA])
    gen = out[0, ids.shape[1]:].tolist()
    for stop in (EOS, EOA):
        if stop in gen: gen = gen[:gen.index(stop)]
    gen = [g for g in gen if OFF <= g < OFF + 7 * 4096]
    gen = gen[:len(gen) // 7 * 7]
    l1, l2, l3 = [], [], []
    for i in range(len(gen) // 7):
        f = [gen[7 * i + k] - OFF - k * 4096 for k in range(7)]
        l1.append(f[0]); l2 += [f[1], f[4]]; l3 += [f[2], f[3], f[5], f[6]]
    codes = [torch.tensor([x]).clamp(0, 4095) for x in (l1, l2, l3)]
    with torch.no_grad():
        wav = snac.decode(codes)[0, 0].numpy()
    print(repr(line), len(gen), "tokens", round(len(wav) / 24000, 2), "s audio in", round(time.time() - t), "s", flush=True)
    return wav

label = {"f1": "woman 1", "f2": "woman 2", "m1": "man"}[voice]
for title, lines in texts.items():
    if voice == "m1" and title != "Letters": continue
    try:
        parts = []
        for line in lines:
            parts += [speak(line), np.zeros(int(24000 * (0.6 if title == "Letters" else 0.35)), dtype=np.float32)]
        p = f"out/{lang}_{voice}_{title}.wav"
        sf.write(p, np.concatenate(parts), 24000)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-af", "loudnorm=I=-16", "-b:a", "128k",
                        f"out/{lang} cloned {label} - {title} (Svara clone, app-safe).mp3"], check=True)
    except Exception:
        traceback.print_exc()

try:
    from faster_whisper import WhisperModel
    asr = WhisperModel("small", device="cpu", compute_type="int8")
    with open("out/heard.txt", "w", encoding="utf-8") as fh:
        for p in sorted(x for x in os.listdir("out") if x.endswith(".wav")):
            segs, _ = asr.transcribe("out/" + p, language=code[:2], beam_size=5)
            said = " ".join(s.text.strip() for s in segs)
            fh.write(f"{p}: {said}\n"); print("HEARD", p, said, flush=True)
except Exception:
    traceback.print_exc()
for p in os.listdir("out"):
    if p.endswith(".wav") and "reference" not in p: os.remove("out/" + p)
