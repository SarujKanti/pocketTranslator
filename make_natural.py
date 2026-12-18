# Natural-sounding Hindi from Kokoro (Apache-2.0, already used by Wordbloom), and a check of
# which other app-safe Indic voices can be downloaded without a token.
import os, subprocess, traceback
import numpy as np, soundfile as sf
os.makedirs("out", exist_ok=True)
texts = {
 "Letters": "अ से अनार। आ से आम। इ से इमली। क से कबूतर।",
 "Story": "एक दिन बहुत गर्मी थी। एक प्यासा कौआ पानी ढूँढ रहा था। तभी उसे एक घड़ा दिखाई दिया।",
 "Rhyme": "मछली जल की रानी है, जीवन उसका पानी है। हाथ लगाओ डर जाएगी, बाहर निकालो मर जाएगी।",
}
try:
    from kokoro import KPipeline
    pipe = KPipeline(lang_code="h")
    for voice in ["hf_alpha", "hf_beta"]:
        for title, text in texts.items():
            speed = 0.8 if title == "Letters" else 0.9
            parts = []
            for _, _, audio in pipe(text, voice=voice, speed=speed, split_pattern=r"[।]"):
                parts.append(np.asarray(audio)); parts.append(np.zeros(int(24000 * 0.35)))
            sf.write("t.wav", np.concatenate(parts), 24000)
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", "t.wav", "-b:a", "128k",
                            f"out/Hindi {voice} - {title} (Kokoro, app-safe).mp3"], check=True)
            print("made", voice, title, flush=True)
except Exception:
    traceback.print_exc()
from huggingface_hub import hf_hub_download
for repo in ["ai4bharat/indic-parler-tts", "ai4bharat/IndicF5", "ai4bharat/indic-parler-tts-pretrained"]:
    try:
        p = hf_hub_download(repo, "README.md")
        head = open(p).read()[:600].replace("\n", " ")
        print("OPEN", repo, head, flush=True)
        hf_hub_download(repo, "config.json")
        print("CONFIG OPEN", repo, flush=True)
    except Exception as e:
        print("CLOSED", repo, type(e).__name__, str(e)[:200], flush=True)
