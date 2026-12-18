# Svara TTS v1 (Kenpath, Apache-2.0, open download, no sign-in) + SNAC 24 kHz decoder (MIT).
# Makes short Hindi/Telugu samples, then transcribes them with Whisper as a listening check.
import os, re, subprocess, sys, time, traceback
import numpy as np, soundfile as sf, torch
from transformers import AutoTokenizer, AutoModelForCausalLM
from snac import SNAC
lang = sys.argv[1]
texts = {
 "Hindi": {"Letters": ["अ से अनार।", "आ से आम।", "इ से इमली।", "क से कबूतर।"],
           "Story": ["एक दिन बहुत गर्मी थी।", "एक प्यासा कौआ पानी ढूँढ रहा था।", "तभी उसे एक घड़ा दिखाई दिया।"],
           "Rhyme": ["मछली जल की रानी है,", "जीवन उसका पानी है।", "हाथ लगाओ डर जाएगी,", "बाहर निकालो मर जाएगी।"]},
 "Telugu": {"Letters": ["అ, అమ్మ.", "ఆ, ఆవు.", "ఇ, ఇల్లు.", "క, కలం."],
            "Story": ["ఒక రోజు బాగా ఎండగా ఉంది.", "ఒక కాకికి చాలా దాహం వేసింది.", "దానికి ఒక కుండ కనిపించింది."],
            "Rhyme": ["చందమామ రావే,", "జాబిల్లి రావే.", "కొండెక్కి రావే,", "గోగుపూలు తేవే."]},
}[lang]
tags = {"Letters": "", "Story": " <happy>", "Rhyme": " <happy>"}
torch.set_num_threads(os.cpu_count())
os.makedirs("out", exist_ok=True)
t0 = time.time()
tok = AutoTokenizer.from_pretrained("kenpath/svara-tts-v1")
model = AutoModelForCausalLM.from_pretrained("kenpath/svara-tts-v1", torch_dtype=torch.bfloat16, low_cpu_mem_usage=True).eval()
snac = SNAC.from_pretrained("hubertsiuzdak/snac_24khz").eval()
print("loaded in", round(time.time() - t0), "s", flush=True)
SOH, EOT, EOH, SOS, EOS, OFF = 128259, 128009, 128260, 128257, 128258, 128266

def speak(speaker, line):
    body = tok.encode(f"{speaker}: {line}", add_special_tokens=False)
    ids = torch.tensor([[SOH, tok.bos_token_id, *body, EOT, EOH]])
    t = time.time()
    with torch.no_grad():
        out = model.generate(ids, attention_mask=torch.ones_like(ids), max_new_tokens=1100, do_sample=True,
                             temperature=0.6, top_p=0.9, repetition_penalty=1.1, eos_token_id=EOS)
    gen = out[0, ids.shape[1]:].tolist()
    if SOS in gen: gen = gen[gen.index(SOS) + 1:]
    if EOS in gen: gen = gen[:gen.index(EOS)]
    gen = [g for g in gen if OFF <= g < OFF + 7 * 4096]
    gen = gen[:len(gen) // 7 * 7]
    n = len(gen) // 7
    l1, l2, l3 = [], [], []
    for i in range(n):
        f = [gen[7 * i + k] - OFF - k * 4096 for k in range(7)]
        l1.append(f[0]); l2 += [f[1], f[4]]; l3 += [f[2], f[3], f[5], f[6]]
    codes = [torch.tensor([x]).clamp(0, 4095) for x in (l1, l2, l3)]
    with torch.no_grad():
        wav = snac.decode(codes)[0, 0].numpy()
    print(speaker, repr(line), len(gen), "tokens", round(len(wav) / 24000, 2), "s audio in", round(time.time() - t), "s", flush=True)
    return wav

for g in ["Female", "Male"]:
    for title, lines in texts.items():
        if g == "Male" and title != "Letters": continue
        try:
            parts = []
            for line in lines:
                w = speak(f"{lang} ({g})", line + tags[title])
                parts += [w, np.zeros(int(24000 * (0.6 if title == "Letters" else 0.3)), dtype=np.float32)]
            p = f"out/{lang}_{g}_{title}.wav"
            sf.write(p, np.concatenate(parts), 24000)
            base = f"out/{lang} {g.lower()} voice - {title} (Svara, app-safe)"
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-af", "loudnorm=I=-16", "-b:a", "128k", base + ".mp3"], check=True)
            if title == "Letters":
                subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-af", "atempo=0.9,loudnorm=I=-16", "-b:a", "128k",
                                f"out/{lang} {g.lower()} teacher voice - Letters slow (Svara, app-safe).mp3"], check=True)
            if title == "Rhyme" and g == "Female":
                k = 1.15
                subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-af",
                                f"asetrate={int(24000*k)},aresample=24000,atempo={1/k:.4f},loudnorm=I=-16", "-b:a", "128k",
                                f"out/{lang} little voice - Rhyme (Svara pitched up, app-safe).mp3"], check=True)
        except Exception:
            traceback.print_exc()

# Listening check: what does Whisper hear?
try:
    from faster_whisper import WhisperModel
    asr = WhisperModel("small", device="cpu", compute_type="int8")
    code = {"Hindi": "hi", "Telugu": "te"}[lang]
    with open("out/heard.txt", "w", encoding="utf-8") as fh:
        for p in sorted(x for x in os.listdir("out") if x.endswith(".wav")):
            segs, _ = asr.transcribe("out/" + p, language=code, beam_size=5)
            said = " ".join(s.text.strip() for s in segs)
            fh.write(f"{p}: {said}\n"); print("HEARD", p, said, flush=True)
except Exception:
    traceback.print_exc()
for p in os.listdir("out"):
    if p.endswith(".wav"): os.remove("out/" + p)
