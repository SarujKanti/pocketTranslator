"""Walks through the main screens on a running emulator and saves a screenshot of each.
Usage: python3 screens.py OUT_DIR. Taps by view id or text, read from uiautomator dumps."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.saruj.dictionary.preview"
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
log = open(os.path.join(OUT, "walk.txt"), "w")

def adb(*a, out=False):
    r = subprocess.run(["adb", *a], capture_output=True)
    return r.stdout if out else r.returncode

def dump():
    for _ in range(3):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml", out=True)
        try:
            return ET.fromstring(x)
        except ET.ParseError:
            time.sleep(1)
    return ET.fromstring(b"<hierarchy/>")

def bounds(n):
    a = list(map(int, re.findall(r"\d+", n.get("bounds"))))
    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2

def find(id=None, text=None, child_of=None):
    root = dump()
    nodes = root.iter("node")
    if child_of:
        par = [n for n in root.iter("node") if n.get("resource-id") == f"{PKG}:id/{child_of}"]
        nodes = [c for p in par for c in p if c.get("clickable") == "true" or len(c)]
    for n in nodes:
        if id and n.get("resource-id") == f"{PKG}:id/{id}":
            return n
        if text and (n.get("text") or "").strip().lower() == text.lower():
            return n
        if child_of and not id and not text:
            return n
    return None

def tap(id=None, text=None, child_of=None, wait=2.5):
    n = find(id, text, child_of)
    log.write(f"tap {id or text or 'first in ' + child_of}: {'ok' if n is not None else 'NOT FOUND'}\n")
    if n is None:
        return False
    x, y = bounds(n)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)
    return True

def shot(name):
    with open(os.path.join(OUT, name + ".png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", out=True))
    log.write(f"shot {name}\n")

def back(wait=2):
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(wait)

adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(3); shot("00-splash")
time.sleep(9); shot("01-login")
if not tap(text="Skip"):
    back()
time.sleep(2); shot("02-translate")
if tap(id="tvCoins"):
    shot("03-coin-message")
    tap(text="My coins") or tap(text="MY COINS")
    shot("04-coin-sheet"); back()
tap(id="tabLearn", wait=3); shot("05-learn")
tap(id="btnModeTrace"); shot("06-learn-trace")
tap(id="tabRead", wait=3); shot("07-read-stories")
tap(child_of="rvReadTitles", wait=4); shot("08-story-reader")
adb("shell", "input", "swipe", "900", "1200", "200", "1200"); time.sleep(2); shot("09-story-page-2")
back(); back(1)
tap(id="tabRead", wait=2)
tap(id="btnSectionPoem"); shot("10-rhymes")
tap(child_of="rvReadTitles", wait=4); shot("11-rhyme-reader"); back()
tap(id="btnSectionStory")
if tap(id="readCreateCard", wait=3):
    shot("12-create"); back()
tap(id="btnSectionPlay"); shot("13-play")
tap(id="btnGameStart", wait=3); shot("14-play-menu")
tap(child_of="menuTiles", wait=3); shot("15-game"); back(); back()
tap(id="btnSectionQuiz"); shot("16-quiz-card")
tap(id="btnGameStart", wait=3); shot("17-quiz"); back()
tap(id="tabSettings", wait=3); shot("18-settings"); back()
out = adb("logcat", "-d", out=True).decode("utf8", "replace")
crash = "FATAL EXCEPTION" in out and PKG in out
open(os.path.join(OUT, "logcat.txt"), "w").write(out)
log.write("CRASH\n" if crash else "no crash\n")
log.close()
print(open(os.path.join(OUT, "walk.txt")).read())
sys.exit(1 if crash else 0)
