#!/usr/bin/env python3
"""Moves the story and rhyme recordings of each class into its own Play download pack.

Wordbloom's APK was over 250 MB, nearly all of it the read-aloud recordings. Like Lingokids, the
app now keeps only a few starter recordings per class and downloads the rest when a class is
opened (Google Play Asset Delivery, free, hosted by Play).

For every language (read/en, read/hi, read/te) and class (nursery, lkg, ukg, ...):
  - the first STARTER stories and STARTER rhymes of the class stay in the app, so it works
    offline straight after install;
  - the other recordings (<name>.ogg, <name>_music.ogg and their .timing files) move to
    packs/read_<language>_<class>/src/main/assets/read/<language>/audio/<story|poem>/
    keeping the same path, so the app finds them by the same name once the pack is on the phone.
Pictures, texts, word sounds and letter sounds stay in the app.

It also writes app/src/main/assets/read/packs.txt (one line per pack: name | language | class |
size in bytes), which the app reads, and each pack's build.gradle.kts. settings.gradle.kts and
app/build.gradle.kts take every folder in packs/ that has a build.gradle.kts.

Run it again after new recordings are added to app/src/main/assets: it is safe to repeat.
  python3 tools/packs/split_packs.py            # move
  python3 tools/packs/split_packs.py --back     # put every recording back into the app
  python3 tools/packs/split_packs.py --list     # list the classes found, moving nothing
"""
import os
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
APP_ASSETS = ROOT / "app/src/main/assets"
PACKS = ROOT / "packs"
CATALOGUE = ROOT / "app/src/main/java/com/skd/dictionary/utils/ReadingCatalogue.kt"
LANGUAGES = ["en", "hi", "te"]
FOLDERS = {"story": "stories", "poem": "poems"}
STARTER = 2

PACK_GRADLE = """// A Play download pack made by tools/packs/split_packs.py: {what}.
// Downloaded by the app when the class is opened (see utils/ContentPacks.kt).
plugins {{
    alias(libs.plugins.android.asset.pack)
}}

assetPack {{
    packName.set("{name}")
    dynamicDelivery {{
        deliveryType.set("on-demand")
    }}
}}
"""


def slug(title: str) -> str:
    """The same as ReadingCatalogue.slug in the app."""
    s = title.lower().replace("'", "")
    return re.sub(r"[^a-z0-9]+", "_", s).strip("_")


def english_levels():
    """Reads the English levels from ReadingCatalogue.kt: [(key, {"story": [...], "poem": [...]})]."""
    text = CATALOGUE.read_text(encoding="utf-8")
    levels = []
    for m in re.finditer(r'AgeGroup\(\s*"([^"]+)",\s*"[^"]*",\s*stories = titles\(\s*"""(.*?)"""\s*\),\s*poems = titles\(\s*"""(.*?)"""', text, re.S):
        key = m.group(1).lower().replace(" ", "")
        lines = lambda block: [slug(l.strip()) for l in block.strip().splitlines() if l.strip()]
        levels.append((key, {"story": lines(m.group(2)), "poem": lines(m.group(3))}))
    return levels


def other_levels(code):
    """Reads read/<code>/titles.txt the same way ReadingCatalogue.groupsFor does."""
    path = APP_ASSETS / f"read/{code}/titles.txt"
    levels, current = [], None
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("=="):
            key = line[2:].split("|")[0].strip().lower().replace(" ", "")
            current = (key, {"story": [], "poem": []})
            levels.append(current)
            continue
        kind, _, rest = line.partition(":")
        name = rest.split("=")[0].strip()
        if current and kind.strip() in FOLDERS and name:
            current[1][kind.strip()].append(name)
    return levels


def recordings(name: str):
    """The recordings of one title: name.ogg, name_music.ogg and their timing files."""
    return [f"{name}{suffix}{ext}" for suffix in ("", "_music") for ext in (".ogg", ".timing")]


def move(src: Path, dst: Path):
    if not src.is_file():
        return 0
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.move(str(src), str(dst))
    return dst.stat().st_size


def back():
    """Puts every recording from the packs back into the app's assets."""
    if not PACKS.is_dir():
        return
    for pack in sorted(PACKS.glob("read_*")):
        assets = pack / "src/main/assets"
        for f in sorted(assets.rglob("*")):
            if f.is_file() and f.parent.name == "packs":
                f.unlink()
            elif f.is_file():
                move(f, APP_ASSETS / f.relative_to(assets))
    print("All recordings are back in app/src/main/assets.")


def split():
    rows = []
    for code in LANGUAGES:
        levels = english_levels() if code == "en" else other_levels(code)
        for key, titles in levels:
            name = f"read_{code}_{key}"
            pack_assets = PACKS / name / "src/main/assets"
            for kind, folder in (("story", "story"), ("poem", "poem")):
                rel = Path(f"read/{code}/audio/{folder}")
                for index, title in enumerate(titles[kind]):
                    for file in recordings(title):
                        in_app = APP_ASSETS / rel / file
                        in_pack = pack_assets / rel / file
                        if index < STARTER:
                            # A starter recording belongs in the app
                            move(in_pack, in_app)
                        else:
                            move(in_app, in_pack)
            marker = pack_assets / f"read/packs/{name}"
            marker.unlink(missing_ok=True)
            size = sum(f.stat().st_size for f in pack_assets.rglob("*") if f.is_file()) if pack_assets.is_dir() else 0
            if size == 0:
                continue
            # The app knows a pack is on the phone (or inside a preview APK) by this file
            marker.parent.mkdir(parents=True, exist_ok=True)
            marker.write_text(f"{code} {key}\n", encoding="utf-8")
            (PACKS / name / "build.gradle.kts").write_text(
                PACK_GRADLE.format(name=name, what=f"{code} {key} stories and rhymes"), encoding="utf-8")
            rows.append((name, code, key, size))

    # Recordings of titles no class lists stay in the app; say how many
    left = 0
    for code in LANGUAGES:
        for folder in FOLDERS:
            d = APP_ASSETS / f"read/{code}/audio/{folder}"
            if d.is_dir():
                left += sum(f.stat().st_size for f in d.iterdir() if f.is_file())

    (APP_ASSETS / "read/packs.txt").write_text(
        "# Made by tools/packs/split_packs.py. name | language | class | bytes\n" +
        "".join(f"{n} | {c} | {k} | {s}\n" for n, c, k, s in rows), encoding="utf-8")
    total = sum(r[3] for r in rows)
    for n, c, k, s in rows:
        print(f"{n:22s} {s / 1e6:6.1f} MB")
    print(f"{len(rows)} packs, {total / 1e6:.1f} MB moved out of the app; {left / 1e6:.1f} MB of recordings stay in it")


def show():
    """Lists the classes found, without moving anything."""
    for code in LANGUAGES:
        for key, titles in (english_levels() if code == "en" else other_levels(code)):
            print(code, key, len(titles["story"]), "stories,", len(titles["poem"]), "rhymes")


if __name__ == "__main__":
    if "--back" in sys.argv:
        back()
    elif "--list" in sys.argv:
        show()
    else:
        split()
