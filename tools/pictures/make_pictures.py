"""
Makes the Read tab's pictures: app/src/main/assets/read/en/pictures/<kind>/<name>_<scene>.webp

Each line of prompts.txt is drawn with LCM Dreamshaper v7 (an open Stable Diffusion 1.5 model
under the CreativeML OpenRAIL-M licence, so the pictures may ship in the app), in one shared
picture-book style so every picture looks like it belongs to the same book. It runs on a CPU.

It also draws a picture for every page of every story book (assets/read/en/book/*.txt, from its
"look" and "page" lines) and the pictures of Create my story (assets/read/en/create/choices.txt),
once for a boy and once for a girl.

  python tools/pictures/make_pictures.py OUT_DIR [SHARD COUNT [HAVE_DIR]]
With SHARD and COUNT, only every COUNT-th picture from SHARD on is drawn, so several machines
can share the work. Pictures already in HAVE_DIR are not drawn again.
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
HERE = os.path.dirname(os.path.abspath(__file__))
PROMPTS = os.path.join(HERE, "prompts.txt")
ASSETS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "read", "en")
SHORT_STYLE = "children's picture book watercolor illustration, warm cheerful colors, cute rounded characters, no text"


def seed_of(text):
    return int(hashlib.md5(text.encode()).hexdigest(), 16) % (2 ** 31)


def lines():
    """(file name under the pictures folder, prompt, seed) for every picture."""
    for line in open(PROMPTS, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, _, scene = line.partition(":")
        kind, name, n = key.strip().split("/")
        yield f"{kind}/{name}_{n}.webp", f"{scene.strip()}, {STYLE}", seed_of(key.strip())
    # A picture for each page of each story book. One seed per story keeps its pages alike.
    books = os.path.join(ASSETS, "book")
    for file in sorted(os.listdir(books)):
        name = file[:-4]
        look, page = "", 0
        for line in open(os.path.join(books, file), encoding="utf-8"):
            key, _, value = line.strip().partition(":")
            if key == "look":
                look = value.strip()
            elif key.startswith("page "):
                page += 1
                yield f"story/{name}_p{page}.webp", f"{value.strip()}, {SHORT_STYLE}, {look}", seed_of(name)
    # Create my story: three pictures for each choice, for a boy and for a girl
    kind = ""
    for line in open(os.path.join(ASSETS, "create", "choices.txt"), encoding="utf-8"):
        line = line.strip()
        if line.startswith("type "):
            kind = line[5:].split("|")[0].strip()
        elif line.startswith("choice "):
            cells = [c.strip() for c in line[7:].split("|")]
            for child in ("boy", "girl"):
                for n, scene in enumerate(cells[4].split("~")):
                    scene = scene.strip().replace("little Indian KID", f"little Indian {child}").replace("KID", f"little {child}")
                    yield (f"create/{kind}_{cells[0]}_{child}_{n}.webp", f"{scene}, {SHORT_STYLE}",
                           seed_of(f"{kind}_{cells[0]}_{child}"))


def main():
    out = sys.argv[1]
    shard, count = (int(sys.argv[2]), int(sys.argv[3])) if len(sys.argv) > 3 else (0, 1)
    have = sys.argv[4] if len(sys.argv) > 4 else None
    todo = [p for p in lines() if not (have and os.path.exists(os.path.join(have, p[0])))]
    print(f"{len(todo)} pictures to draw in all", flush=True)
    todo = todo[shard::count]
    if not todo:
        return
    torch.set_num_threads(os.cpu_count() or 4)
    pipe = DiffusionPipeline.from_pretrained("SimianLuo/LCM_Dreamshaper_v7", torch_dtype=torch.float32)
    pipe.set_progress_bar_config(disable=True)
    for file, prompt, seed in todo:
        path = os.path.join(out, file)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        image = pipe(
            prompt=prompt,
            num_inference_steps=6,
            guidance_scale=8.0,
            width=WIDTH,
            height=HEIGHT,
            generator=torch.Generator().manual_seed(seed),
        ).images[0]
        image.save(path, "WEBP", quality=82, method=6)
        print(f"{file}: {os.path.getsize(path) // 1024} KB", flush=True)


if __name__ == "__main__":
    main()
