"""
Draws chosen story pages again, a few tries each, with FLUX through Pollinations' free service
(no key, no account), so the best try can be picked by eye. Reads redraw_pages.txt:
  story/<name>_p<n> | seed1,seed2,... | description

  python tools/pictures/redraw_pages.py OUT_DIR SHARD COUNT
"""
import io, os, sys, time, urllib.parse, urllib.request
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
STYLE = ("bright cheerful children's picture book illustration, smooth soft painted shading, vivid happy colours, "
         "cute friendly rounded characters, a full detailed background scene, clear simple composition with the "
         "main characters large in the front, safe and happy for small children")
RULES = ("every character appears only once, nothing extra, no text, no letters, no watermark, no stars, no sparkles, "
         "nothing floating in the air")
W, H = 768, 512


def jobs():
    for line in open(os.path.join(HERE, "redraw_pages.txt"), encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, seeds, words = [c.strip() for c in line.split("|", 2)]
        for s in seeds.split(","):
            yield key, int(s), f"{words}. {STYLE}. {RULES}"


def draw(prompt, seed):
    url = ("https://image.pollinations.ai/prompt/" + urllib.parse.quote(prompt, safe="")
           + f"?width={W}&height={H}&seed={seed}&model=flux&nologo=true&safe=true")
    for attempt in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "wordbloom-build"}), timeout=240) as r:
                img = Image.open(io.BytesIO(r.read())).convert("RGB")
            return img.resize((W, H), Image.LANCZOS) if img.size != (W, H) else img
        except Exception as e:
            print(f"  try {attempt + 1}: {e}", flush=True)
            time.sleep(46)
    return None


def main():
    out, shard, count = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
    for key, seed, prompt in list(jobs())[shard::count]:
        img = draw(prompt, seed)
        if img is None:
            print(f"{key} {seed}: FAILED", flush=True)
            continue
        path = os.path.join(out, f"{key}__{seed}.webp")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path, "WEBP", quality=86, method=6)
        print(f"{key} {seed}: ok", flush=True)
        time.sleep(46)


if __name__ == "__main__":
    main()
