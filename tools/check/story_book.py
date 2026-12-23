"""Reads a story of each age group as a picture book on a running emulator, with a screenshot of
every page, every thing to do, the quiz and the award. Usage: python3 story_book.py OUT_DIR."""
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
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml", out=True)
        try:
            return ET.fromstring(x)
        except ET.ParseError:
            time.sleep(1.5)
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
        if text and (n.get("text") or "").strip().lower().startswith(text.lower()):
            return n
        if child_of and not id and not text:
            return n
    return None

def clear_slow_warning():
    """A slow emulator can show "isn't responding"; press Wait and note it, so the walk goes on."""
    root = dump()
    for n in root.iter("node"):
        if "isn't responding" in (n.get("text") or ""):
            log.write("SLOW: system asked to close the app\n")
            for w in root.iter("node"):
                if (w.get("text") or "").strip() == "Wait":
                    x, y = bounds(w)
                    adb("shell", "input", "tap", str(x), str(y))
                    time.sleep(2)
            return

def tap(id=None, text=None, child_of=None, wait=2.5):
    clear_slow_warning()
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

def screen_size():
    m = re.search(rb"(\d+)x(\d+)", adb("shell", "wm", "size", out=True).splitlines()[-1])
    w, h = int(m.group(1)), int(m.group(2))
    turned = b"1" in adb("shell", "settings", "get", "system", "user_rotation", out=True)
    return (h, w) if turned and h > w else (w, h)

def in_app():
    win = adb("shell", "dumpsys", "window", out=True).decode("utf8", "replace")
    return any(PKG in l for l in win.splitlines() if "mCurrentFocus" in l or "mFocusedApp" in l)

def ensure_app():
    if in_app():
        return
    log.write("app was not in front: opening it again\n")
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(10)
    tap(text="Skip")

def back(wait=2):
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(wait)


def read_book(level, prefix, look=None):
    ensure_app(); tap(id="tabRead", wait=2); tap(text=level, wait=2); tap(id="btnSectionStory")
    tap(child_of="rvReadTitles", wait=6)
    if look:
        tap(id=look, wait=2)
    for i in range(24):
        shot(f"{prefix}-{i:02d}")
        root = dump()
        texts = [(n.get("text") or "") for n in root.iter("node")]
        # Something to do: press its first answer, so the book goes on
        done = False
        for n in root.iter("node"):
            if n.get("resource-id") == f"{PKG}:id/actAnswers":
                kids = [c for c in n.iter("node") if c.get("clickable") == "true"]
                if kids:
                    x, y = bounds(kids[0])
                    adb("shell", "input", "tap", str(x), str(y))
                    time.sleep(2.5)
                    shot(f"{prefix}-{i:02d}-answered")
                    done = True
                break
        if any("Colour time" in t for t in texts):
            if tap(text="🎨 Colour time", wait=4):
                shot(f"{prefix}-{i:02d}-colouring")
                back()
        if any("Read again" in t for t in texts):
            break
        if not tap(id="btnPageNext", wait=2.5) and not done:
            break
    back(); back()

adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(12)
if not tap(text="Skip"):
    back()
time.sleep(2)
def theme_switch():
    """Opens a story on page 3, switches dark mode on and off, and shoots each, so the page,
    the picture and its size can be compared across the switch."""
    ensure_app(); tap(id="tabRead", wait=2); tap(text="LKG", wait=2); tap(id="btnSectionStory")
    tap(child_of="rvReadTitles", wait=6)
    for _ in range(2):
        tap(id="btnPageNext", wait=2.5)
    shot("theme-0-light")
    adb("shell", "cmd", "uimode", "night", "yes"); time.sleep(6)
    shot("theme-1-dark")
    adb("shell", "cmd", "uimode", "night", "no"); time.sleep(6)
    shot("theme-2-light-again")
    back(); back()

read_book("Nursery", "nursery")
read_book("LKG", "lkg")
read_book("UKG", "ukg")
theme_switch()
out = adb("logcat", "-d", out=True).decode("utf8", "replace")
crash = "FATAL EXCEPTION" in out and PKG in out
open(os.path.join(OUT, "logcat.txt"), "w").write(out)
log.write("CRASH\n" if crash else "no crash\n")
log.close()
print(open(os.path.join(OUT, "walk.txt")).read())
sys.exit(1 if crash else 0)
