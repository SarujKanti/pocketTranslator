"""
Draws the Read tab's pictures with FLUX.1-schnell (open, Apache 2.0) on the AI Horde: a free,
volunteer-run service that takes an anonymous key, so no account and no payment. It follows a
description well: the right characters, the right number of each, and no letters or logo.

Same pictures, file names and descriptions as draw_free.py. Pictures already in OUT_DIR are kept,
so a run that stops can carry on later.

  python tools/pictures/draw_horde.py OUT_DIR SHARD COUNT [ONLY_FILE] [--save CMD]

A story's own beginning, middle and end pictures (story/name_0..2) are not drawn: the app shows
each page's picture (story/name_pN) and only falls back to those.
"""
import base64
import io
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import draw_free as df  # noqa: E402

API = "https://aihorde.net/api/v2"
HEADERS = {"apikey": "0000000000", "Client-Agent": "wordbloom-build:1:anon",
           "User-Agent": "wordbloom-build/1.0", "Content-Type": "application/json"}
MODEL = os.environ.get("HORDE_MODEL", "Flux.1-Schnell fp8 (Compact)")
IN_FLIGHT = 10          # pictures asked for at once on each machine
GIVE_UP = 25 * 60       # seconds to wait for one picture before asking again
SHIFT = int(os.environ.get("SEED_SHIFT", "0"))   # a new seed draws a new picture for the same words
SAVE_EVERY = 10 * 60    # seconds between saving what is drawn so far


def call(method, path, body=None):
    req = urllib.request.Request(API + path, data=json.dumps(body).encode() if body is not None else None,
                                 headers=HEADERS, method=method)
    with urllib.request.urlopen(req, timeout=90) as r:
        return json.loads(r.read())


SOURCES = {}   # file -> a picture of the same story to start from, so characters and style stay the same
DENOISE = {}   # file -> how far the new picture may go from that start (0 to 1)
ASSETS = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "assets", "read", "en", "pictures")


def ask(prompt, seed, file=None):
    body = {
        "prompt": prompt,
        "params": {"width": int(os.environ.get("HORDE_W", "640")), "height": int(os.environ.get("HORDE_H", "384")),
                   "steps": int(os.environ.get("HORDE_STEPS", "4")), "cfg_scale": float(os.environ.get("HORDE_CFG", "1")),
                   "sampler_name": os.environ.get("HORDE_SAMPLER", "k_euler"),
                   "seed": str(seed), "n": 1},
        "models": [MODEL], "nsfw": False, "censor_nsfw": True, "r2": False, "shared": False,
        "slow_workers": True, "extra_slow_workers": True,
    }
    source = SOURCES.get(file)
    if source:
        w, h = body["params"]["width"], body["params"]["height"]
        im = Image.open(os.path.join(ASSETS, source)).convert("RGB").resize((w, h), Image.LANCZOS)
        buf = io.BytesIO(); im.save(buf, "WEBP", quality=90)
        body["source_image"] = base64.b64encode(buf.getvalue()).decode()
        body["source_processing"] = "img2img"
        body["params"]["denoising_strength"] = DENOISE.get(file, float(os.environ.get("HORDE_DENOISE", "0.72")))
    return call("POST", "/generate/async", body)["id"]


def fetch(job):
    s = call("GET", f"/generate/status/{job}")
    for g in s.get("generations", []):
        if g.get("censored"):
            return None
        img = g["img"]
        data = urllib.request.urlopen(img, timeout=90).read() if img.startswith("http") else base64.b64decode(img)
        return Image.open(io.BytesIO(data)).convert("RGB")
    return None


def own_prompts(path):
    """Pictures from a list of "file | what it shows" lines, such as the Hindi and Telugu rhymes."""
    for line in open(path, encoding="utf-8"):
        if line.startswith("#") or "|" not in line:
            continue
        parts = [x.strip() for x in line.split("|")]
        file, scene = parts[0], parts[1]
        if len(parts) > 2 and parts[2]:
            SOURCES[file] = parts[2]
        if len(parts) > 3 and parts[3]:
            DENOISE[file] = float(parts[3])
        yield file, f"{scene}. {df.STYLE}. {df.RULES}", sum(map(ord, file)) % 100000


def main():
    out, shard, count = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
    args = sys.argv[4:]
    save = None
    if "--save" in args:
        i = args.index("--save")
        save = args[i + 1]
        args = args[:i] + args[i + 2:]
    only = None
    if args:
        wanted = [l.strip() for l in open(args[0], encoding="utf-8") if l.strip() and not l.startswith("#")]
        if wanted != ["all"]:
            only = set(wanted)
    every = [p for p in (own_prompts(os.environ["PROMPTS_FILE"]) if os.environ.get("PROMPTS_FILE") else df.prompts())
             if not re.match(r"story/.*_\d+\.webp$", p[0])]
    # Create my story first, then stories, then poems
    order = {"create": 0, "story": 1, "poem": 2}
    every.sort(key=lambda p: (order.get(p[0].split("/")[0], 3), p[0]))
    if only is not None:   # a list is drawn in its own order: the most wrong pictures first
        rank = {f: i for i, f in enumerate(wanted)}
        every.sort(key=lambda p: rank.get(p[0], len(rank)))
    todo = [p for p in every[shard::count]
            if (only is None or p[0] in only) and not os.path.exists(os.path.join(out, p[0]))]
    minutes = float(os.environ.get("DRAW_MINUTES", "0"))
    deadline = time.time() + minutes * 60 if minutes > 0 else None
    print(f"{len(todo)} pictures to draw", flush=True)
    waiting = {}   # job id -> (file, prompt, seed, asked at, tries)
    tries = {}
    last_save = time.time()
    done = failed = 0
    while todo or waiting:
        if deadline and time.time() > deadline:
            print(f"time is up: {len(todo) + len(waiting)} pictures not drawn this run", flush=True)
            for job in waiting:
                try:
                    call("DELETE", f"/generate/status/{job}")
                except Exception:
                    pass
            break
        while todo and len(waiting) < IN_FLIGHT:
            file, prompt, seed = todo[0]
            try:
                job = ask(prompt, seed + SHIFT + 1000 * tries.get(file, 0), file)
            except urllib.error.HTTPError as e:
                print(f"  ask {file}: {e.code} {e.read()[:200]!r}", flush=True)
                time.sleep(30)
                break
            except Exception as e:
                print(f"  ask {file}: {e}", flush=True)
                time.sleep(30)
                break
            todo.pop(0)
            waiting[job] = (file, prompt, seed, time.time())
            time.sleep(2)
        time.sleep(15)
        for job, (file, prompt, seed, at) in list(waiting.items()):
            try:
                s = call("GET", f"/generate/check/{job}")
            except urllib.error.HTTPError as e:
                if e.code == 404:   # the service dropped the request: ask again
                    del waiting[job]
                    todo.append((file, prompt, seed))
                    print(f"  {file}: dropped by the service, asking again", flush=True)
                else:
                    print(f"  check {file}: {e}", flush=True)
                continue
            except Exception as e:
                print(f"  check {file}: {e}", flush=True)
                continue
            if s.get("faulted") or (not s.get("is_possible", True)) or time.time() - at > GIVE_UP:
                del waiting[job]
                tries[file] = tries.get(file, 0) + 1
                if tries[file] < 3:
                    todo.append((file, prompt, seed))
                else:
                    failed += 1
                    print(f"{file}: FAILED", flush=True)
                continue
            if not s.get("done"):
                continue
            del waiting[job]
            try:
                image = fetch(job)
            except Exception as e:
                print(f"  fetch {file}: {e}", flush=True)
                image = None
            if image is None:
                tries[file] = tries.get(file, 0) + 1
                if tries[file] < 3:
                    todo.append((file, prompt, seed))
                continue
            if image.size != (df.WIDTH, df.HEIGHT):
                image = image.resize((df.WIDTH, df.HEIGHT), Image.LANCZOS)
            path = os.path.join(out, file)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            image.save(path, "WEBP", quality=82, method=6)
            done += 1
            print(f"{file}: drawn in {int(time.time() - at)}s ({done} done, {len(todo)} left)", flush=True)
        if save and time.time() - last_save > SAVE_EVERY:
            subprocess.run(save, shell=True)
            last_save = time.time()
    if save:
        subprocess.run(save, shell=True)
    print(f"finished: {done} drawn, {failed} failed", flush=True)


if __name__ == "__main__":
    main()
