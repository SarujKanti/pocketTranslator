"""
Draws pictures with the open FLUX.1-schnell model (Apache 2.0) on the runner's own CPU,
using stable-diffusion.cpp. No account, no key, nothing sent anywhere.

  python draw_local.py SD_BINARY MODEL_DIR OUT_DIR SHARD COUNT LIST_FILE SAVE_COMMAND

Draws every COUNT-th picture of LIST_FILE starting at SHARD, and runs SAVE_COMMAND after each one.
"""
import os, subprocess, sys, tempfile
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import draw_free as df

sd, models, out, shard, count, listfile, save = sys.argv[1:8]
shard, count = int(shard), int(count)
wanted = [l.strip() for l in open(listfile, encoding="utf-8") if l.strip() and not l.startswith("#")]
mine = wanted[shard::count]
prompts = {name: (p, s) for name, p, s in df.prompts()}
t5 = open(os.path.join(models, "t5name")).read().strip()
shift = int(os.environ.get("SEED_SHIFT", "0"))

for name in mine:
    path = os.path.join(out, name)
    if os.path.exists(path):
        continue
    prompt, seed = prompts[name]
    os.makedirs(os.path.dirname(path), exist_ok=True)
    png = tempfile.mktemp(suffix=".png")
    cmd = [sd, "--diffusion-model", f"{models}/flux.gguf", "--vae", f"{models}/ae.safetensors",
           "--clip_l", f"{models}/clip_l.safetensors", "--t5xxl", f"{models}/{t5}",
           "-p", prompt, "--cfg-scale", "1.0", "--sampling-method", "euler", "--steps", "4",
           "-W", str(df.WIDTH), "-H", str(df.HEIGHT), "--seed", str(seed + shift),
           "-t", str(os.cpu_count()), "--vae-tiling", "-o", png]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0 or not os.path.exists(png):
        print("failed", name, r.stderr[-400:], flush=True)
        continue
    Image.open(png).convert("RGB").resize((df.WIDTH, df.HEIGHT), Image.LANCZOS).save(path, "WEBP", quality=82, method=6)
    os.remove(png)
    print("drew", name, flush=True)
    subprocess.run(save, shell=True)
