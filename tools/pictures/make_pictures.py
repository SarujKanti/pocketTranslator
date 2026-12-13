"""
Makes the Read tab's pictures: app/src/main/assets/read/en/pictures/<kind>/<name>_<scene>.webp

Each line of prompts.txt is drawn with LCM Dreamshaper v7 (an open Stable Diffusion 1.5 model
under the CreativeML OpenRAIL-M licence, so the pictures may ship in the app), in one shared
picture-book style so every picture looks like it belongs to the same book. It runs on a CPU.

  python tools/pictures/make_pictures.py OUT_DIR [SHARD COUNT]
With SHARD and COUNT, only every COUNT-th picture from SHARD on is drawn, so several machines
can share the work.
"""
import hashlib
import os
import sys

import torch
from diffusers import DiffusionPipeline

STYLE = ("children's picture book illustration, soft watercolor and gouache, warm cheerful colors, "
         "cute friendly rounded characters, simple clean background, gentle morning light, "
         "storybook art, high quality, no text")
WIDTH, HEIGHT = 768, 448
PROMPTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "prompts.txt")


def lines():
    for line in open(PROMPTS, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, _, scene = line.partition(":")
        yield key.strip(), scene.strip()


def main():
    out = sys.argv[1]
    shard, count = (int(sys.argv[2]), int(sys.argv[3])) if len(sys.argv) > 3 else (0, 1)
    torch.set_num_threads(os.cpu_count() or 4)
    pipe = DiffusionPipeline.from_pretrained("SimianLuo/LCM_Dreamshaper_v7", torch_dtype=torch.float32)
    pipe.set_progress_bar_config(disable=True)
    for i, (key, scene) in enumerate(lines()):
        if i % count != shard:
            continue
        kind, name, n = key.split("/")
        path = os.path.join(out, kind, f"{name}_{n}.webp")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        seed = int(hashlib.md5(key.encode()).hexdigest(), 16) % (2 ** 31)
        image = pipe(
            prompt=f"{scene}, {STYLE}",
            num_inference_steps=6,
            guidance_scale=8.0,
            width=WIDTH,
            height=HEIGHT,
            generator=torch.Generator().manual_seed(seed),
        ).images[0]
        image.save(path, "WEBP", quality=82, method=6)
        print(f"{key}: {os.path.getsize(path) // 1024} KB", flush=True)


if __name__ == "__main__":
    main()
