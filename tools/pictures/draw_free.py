"""
Draws the Read tab's pictures again with FLUX through Pollinations' free image service (no key,
no account), which follows a description far better than the small model in make_pictures.py:
the right characters, the right number of each, and no letters in the picture.

Same pictures and file names as make_pictures.py. A line in fixes.txt ("story/name_p1: words")
replaces the description of that one picture, for any picture that came out wrong.

  python tools/pictures/draw_free.py OUT_DIR SHARD COUNT [ONLY_FILE]
ONLY_FILE lists the pictures to draw, one file name a line ("all" draws every picture).
"""
import io
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import make_pictures as mp  # noqa: E402  (only its lists of pictures, not its model)

STYLE = ("bright cheerful children's picture book illustration, vivid happy colors, soft lighting, cute friendly "
         "rounded characters, the main characters large and clear in the front, clear simple composition, "
         "safe and happy for small children")
RULES = ("every character appears only once, nothing extra, absolutely no text, no letters, no words, "
         "no writing, no signature, no watermark, no speech bubbles")
FIXES = os.path.join(mp.HERE, "fixes.txt")
WIDTH, HEIGHT = 768, 448


def fixes():
    out = {}
    if os.path.exists(FIXES):
        for line in open(FIXES, encoding="utf-8"):
            line = line.strip()
            if line and not line.startswith("#"):
                key, _, words = line.partition(":")
                out[key.strip()] = words.strip()
    return out


COMMON = set("""a an the with of in on at and his her its their little big small tiny piece bunch bunches
fast slow black brown orange green yellow white red grey gray blue pink purple golden gold kind sly old young cute
happy round faced fluffy smiling busy lazy silly clever hungry poor proud playful colourful colorful wooden clear
wide tall leafy sunny cosy cozy full near high up""".split())


def who_is_in(scene, look):
    """The parts of a story's "look" line that this page's words name, so only they are drawn."""
    said = set(re.findall(r"[a-z]+", scene.lower()))
    said |= {w[:-1] for w in said if w.endswith("s")}
    named = []
    for part in re.split(r",| and (?=a |an |the |his |her |two |three )", look):
        part = part.strip()
        words = {w for w in re.findall(r"[a-z]+", part.lower()) if w not in COMMON and len(w) > 2}
        if words & said or {w[:-1] for w in words if w.endswith("s")} & said:
            named.append(part)
    return named


# How the child in Create my story looks, so a boy is always clearly a boy and a girl a girl
CHILD = {
    "boy": "cheerful little Indian boy about six years old, with short neat black hair",
    "girl": "cheerful little Indian girl about six years old, with long black hair in two pigtails",
}
# What the child wears in each kind of story, on every page
OUTFIT = {
    "hero": "dressed as a child superhero in a bright red superhero costume with a flowing red cape, a small blue eye mask and a gold star on the chest",
    "space": "wearing a white and orange child's space suit with a round clear helmet",
    "animal": "wearing a yellow t-shirt and blue shorts" ,
    "magic": "wearing a light green outfit and a little crown of flowers",
}


def prompts():
    looks = {}
    books = os.path.join(mp.ASSETS, "book")
    for file in os.listdir(books):
        for line in open(os.path.join(books, file), encoding="utf-8"):
            if line.startswith("look:"):
                looks[file[:-4]] = line[5:].strip()
    fixed = fixes()
    for file, prompt, seed in mp.lines():
        key = file[:-5]
        if key in fixed:
            yield file, f"{fixed[key]}. {STYLE}. {RULES}", seed
            continue
        if file.startswith("story/") and "_p" in file:
            name = file[6:].rsplit("_p", 1)[0]
            scene = prompt.split(", children's")[0]
            cast = who_is_in(scene, looks.get(name, ""))
            text = f"Scene: {scene}."
            if cast:
                text += " Who is in it (each one drawn only once, looking the same on every page): " + "; ".join(cast) + "."
            yield file, f"{text} {STYLE}. {RULES}", seed
        elif file.startswith("create/"):
            # create/<kind>_<choice>_<boy|girl>_<n>: one clearly drawn child, dressed for the story kind
            kind, rest = file[7:-5].split("_", 1)
            child = "girl" if "_girl_" in file else "boy"
            scene = re.split(r", (children's|soft watercolor)", prompt)[0]
            scene = re.sub(r"(a )?(cheerful )?little (Indian )?(boy|girl)", f"the {child}", scene)
            scene = scene.replace("the the ", "the ").replace("The the ", "The ")
            scene = scene.replace(" in a cape", "").replace(" in a bright cape", "").replace(" in a small space suit", "")
            hero = f"The main character is ONE {CHILD[child]}, {OUTFIT.get(kind, '')}, drawn the same on every page"
            yield file, f"{hero}. Scene: {scene}. {STYLE}. {RULES}", seed
        else:
            scene = re.split(r", (children's|soft watercolor)", prompt)[0]
            yield file, f"{scene}. {STYLE}. {RULES}", seed


def draw(prompt, seed):
    url = ("https://image.pollinations.ai/prompt/" + urllib.parse.quote(prompt, safe="")
           + f"?width={WIDTH}&height={HEIGHT}&seed={seed}&model=flux&nologo=true&safe=true")
    for attempt in range(6):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "wordbloom-build"}), timeout=240) as r:
                data = r.read()
            image = Image.open(io.BytesIO(data)).convert("RGB")
            if image.size != (WIDTH, HEIGHT):
                image = image.resize((WIDTH, HEIGHT), Image.LANCZOS)
            return image
        except urllib.error.HTTPError as e:  # the free service allows one picture every 45 seconds
            wait = 46
            try:
                m = re.search(r"Retry after (\d+)s", e.read().decode("utf-8", "replace"))
                if m:
                    wait = int(m.group(1)) + 2
            except Exception:
                pass
            print(f"  try {attempt + 1}: {e.code}, waiting {wait}s", flush=True)
            time.sleep(wait)
        except Exception as e:  # busy or slow: wait and try again
            print(f"  try {attempt + 1}: {e}", flush=True)
            time.sleep(46)
    return None


def main():
    out, shard, count = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
    only = None
    if len(sys.argv) > 4:
        wanted = [l.strip() for l in open(sys.argv[4], encoding="utf-8") if l.strip() and not l.startswith("#")]
        if wanted != ["all"]:
            only = set(wanted)
    todo = [p for p in prompts() if only is None or p[0] in only]
    print(f"{len(todo)} pictures to draw in all", flush=True)
    for file, prompt, seed in todo[shard::count]:
        image = draw(prompt, seed)
        if image is None:
            print(f"{file}: FAILED", flush=True)
            continue
        path = os.path.join(out, file)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        image.save(path, "WEBP", quality=82, method=6)
        print(f"{file}: {os.path.getsize(path) // 1024} KB | {prompt[:160]}", flush=True)
        time.sleep(46)  # one picture every 45 seconds is free


if __name__ == "__main__":
    main()
