# SYSPIN (IISc) VITS voices: MIT / CC BY 4.0, allowed in an app. Makes short samples.
import glob, json, os, subprocess, sys, traceback
from huggingface_hub import snapshot_download
lang = sys.argv[1]
texts = {
 "Hindi": {"Story": "एक दिन बहुत गर्मी थी। एक प्यासा कौआ पानी ढूँढ रहा था। तभी उसे एक घड़ा दिखाई दिया।",
           "Rhyme": "मछली जल की रानी है, जीवन उसका पानी है। हाथ लगाओ डर जाएगी, बाहर निकालो मर जाएगी।",
           "Letters": "अ से अनार। आ से आम। इ से इमली। क से कबूतर।"},
 "Telugu": {"Story": "ఒక రోజు బాగా ఎండగా ఉంది. ఒక కాకికి చాలా దాహం వేసింది. దానికి ఒక కుండ కనిపించింది.",
            "Rhyme": "చందమామ రావే, జాబిల్లి రావే. కొండెక్కి రావే, గోగుపూలు తేవే.",
            "Letters": "అ, అమ్మ. ఆ, ఆవు. ఇ, ఇల్లు. క, కలం."},
}[lang]
os.makedirs("out", exist_ok=True)
from TTS.utils.synthesizer import Synthesizer
for g in ["Female", "Male"]:
    repo = f"SYSPIN/vits_{lang}_{g}"
    try:
        d = snapshot_download(repo)
        files = sorted(glob.glob(d + "/**/*", recursive=True))
        print(repo, [os.path.relpath(f, d) for f in files], flush=True)
        ckpt = [f for f in files if f.endswith((".pth", ".pt"))][0]
        cfg = [f for f in files if f.endswith("config.json")][0]
        try:
            json.load(open(cfg))
        except Exception as e:
            print("config not plain json:", e)
        syn = Synthesizer(tts_checkpoint=ckpt, tts_config_path=cfg, use_cuda=False)
        for title, text in texts.items():
            import re
            pieces = [x.strip() for x in re.split(r"[।.,]", text) if x.strip()]
            wav = []
            for piece in pieces:
                got = list(syn.tts(piece + "।" if lang == "Hindi" else piece + "."))
                print(g, title, repr(piece), round(len(got) / syn.output_sample_rate, 2), "s", flush=True)
                wav += got + [0.0] * int(syn.output_sample_rate * 0.35)
            p = f"out/{lang}_{g}_{title}.wav"
            syn.save_wav(wav, p)
            subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-b:a", "128k",
                            f"out/{lang} {g.lower()} voice - {title} (SYSPIN, app-safe).mp3"], check=True)
            sr = syn.output_sample_rate
            if title == "Letters":
                # slower, clearer teacher pace
                subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-filter:a", "atempo=0.85", "-b:a", "128k",
                                f"out/{lang} {g.lower()} teacher voice - Letters slow (SYSPIN, app-safe).mp3"], check=True)
            if title == "Rhyme" and g == "Female":
                # a little child-like voice: pitch raised, same length
                k = 1.2
                subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", p, "-filter:a",
                                f"asetrate={int(sr*k)},aresample={sr},atempo={1/k:.4f}", "-b:a", "128k",
                                f"out/{lang} little voice - Rhyme (SYSPIN pitched up, app-safe).mp3"], check=True)
            os.remove(p)
            print("made", g, title, flush=True)
    except Exception:
        traceback.print_exc()
