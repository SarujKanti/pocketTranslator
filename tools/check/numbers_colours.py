"""Walks through the Numbers tab and the colour games on a running emulator, with a screenshot of
each. Usage: python3 numbers_colours.py OUT_DIR. Taps by view id, text or description."""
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
        par = [n for n in root.iter("node") if n.get("resource-id") in (f"{PKG}:id/{child_of}", child_of)]
        nodes = [c for p in par for c in p.iter("node") if c is not p and c.get("clickable") == "true"] or [c for p in par for c in p if len(c)]
    for n in nodes:
        if id and n.get("resource-id") in (f"{PKG}:id/{id}", id):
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


def tap_desc(desc, wait=2.5):
    """Taps the first view whose description is [desc] (crayons and pictures have one)."""
    root = dump()
    for n in root.iter("node"):
        if (n.get("content-desc") or "").strip().lower() == desc.lower():
            x, y = bounds(n)
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(wait)
            log.write(f"tap desc {desc}: ok\n")
            return n
    log.write(f"tap desc {desc}: NOT FOUND\n")
    return None

def colour_in(name, crayons):
    """Picks each crayon in turn and taps the middle of the paper, then a little to the side."""
    root = dump()
    papers = [n for n in root.iter("node") if n.get("class", "").endswith("View") and n.get("content-desc") and n.get("clickable") == "false"]
    shot(name + "-a")
    for i, c in enumerate(crayons):
        if tap_desc(c, wait=1):
            W, H = screen_size()
            # The paper is the biggest square in the middle of the screen
            adb("shell", "input", "tap", str(W // 2 + (i - 1) * W // 12), str(H // 2 + i * H // 30))
            time.sleep(1.2)
    shot(name + "-b")

def menu_tile(text, name, wait=4):
    if tap(text=text, wait=wait):
        shot(name)
        return True
    return False

adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(12)
if not tap(text="Skip"):
    back()
time.sleep(2)
ensure_app(); tap(id="tabNumbers", wait=3); shot("01-numbers-nursery")
menu_tile("Number chart", "02-nursery-chart"); tap(text="5", wait=2); shot("03-nursery-chart-5"); back()
menu_tile("Write numbers", "04-nursery-write"); back()
menu_tile("Count with me", "05-nursery-count", wait=6); back()
menu_tile("Find the number", "06-nursery-find", wait=6); back()
menu_tile("Which has more", "07-nursery-more", wait=6); back()
ensure_app(); tap(text="LKG", wait=2); shot("08-numbers-lkg")
menu_tile("Number chart", "09-lkg-chart"); back()
menu_tile("What comes next", "10-lkg-next", wait=6); back()
menu_tile("Let's add", "11-lkg-add", wait=6); back()
menu_tile("Number names", "12-lkg-names", wait=6); back()
ensure_app(); tap(text="UKG", wait=2); shot("13-numbers-ukg")
adb("shell", "input", "swipe", "500", "1400", "500", "400", "300"); time.sleep(1); shot("14-numbers-ukg-more")
menu_tile("Number chart", "15-ukg-chart"); tap(text="By 10s", wait=4); shot("16-ukg-by-tens"); back()
menu_tile("Times tables", "17-ukg-tables"); back()
menu_tile("Take away", "18-ukg-take", wait=7); back()
menu_tile("Big or small", "19-ukg-sign", wait=6); back()
menu_tile("Tables quiz", "20-ukg-tables-quiz", wait=6); back()
ensure_app(); tap(text="Nursery", wait=2)

# Colours in the Read tab: Nursery's first story ends with colouring
ensure_app(); tap(id="tabRead", wait=3); tap(text="Nursery", wait=2); tap(id="btnSectionStory")
tap(child_of="rvReadTitles", wait=5)
for i in range(14):
    if find(text="🎨 Colour time"):
        break
    tap(id="btnPageNext", wait=1.5)
shot("21-story-last-page")
if tap(text="🎨 Colour time", wait=4):
    colour_in("22-story-colouring", ["black", "orange", "yellow"])
back(); back(); ensure_app()
tap(id="tabRead", wait=2); tap(text="LKG", wait=2); tap(id="btnSectionPoem")
tap(child_of="rvReadTitles", wait=4)
if tap(id="btnPoemColour", wait=4):
    colour_in("23-rhyme-colour-match", ["yellow", "orange", "blue"])
back(); back(); ensure_app()

# Play: the colour games of each age group
tap(id="tabRead", wait=2); tap(text="Nursery", wait=2); tap(id="btnSectionPlay"); tap(id="btnGameStart", wait=3)
shot("24-nursery-play-menu")
adb("shell", "input", "swipe", "500", "1400", "500", "300", "300"); time.sleep(1)
if menu_tile("Colouring", "25-nursery-colouring", wait=6):
    colour_in("26-nursery-colouring", ["red", "green", "blue"])
back()
adb("shell", "input", "swipe", "500", "1400", "500", "300", "300"); time.sleep(1)
menu_tile("Colour balloons", "27-nursery-balloons", wait=6); back(); back(); ensure_app()
tap(id="tabRead", wait=2); tap(text="UKG", wait=2); tap(id="btnSectionPlay"); tap(id="btnGameStart", wait=3)
adb("shell", "input", "swipe", "500", "1400", "500", "300", "300"); time.sleep(1)
if menu_tile("Colour match", "28-ukg-colour-match", wait=6):
    colour_in("29-ukg-colour-match", ["brown", "pink", "blue"])
back(); back(); ensure_app()
tap(id="tabRead", wait=2); tap(id="btnSectionQuiz"); tap(id="btnGameStart", wait=3); shot("30-quiz")
back(); back(); ensure_app()

# Learn: the numbers after ABC and abc, traced the same way
tap(id="tabLearn", wait=3)
if tap(id="btnGroupThird", wait=3):
    shot("30b-learn-123")
    tap(id="btnNextLetter", wait=2); shot("30c-learn-123-two")
    tap(id="btnGroupFirst", wait=2)
ensure_app()

# Read: the Colouring section between Play and Quiz
tap(id="tabRead", wait=2); tap(text="LKG", wait=2)
if tap(id="btnSectionColour", wait=3):
    shot("30d-read-colouring")
    tap(child_of="rvColourPictures", wait=4); shot("30e-read-colour-match")
    back()
tap(text="Nursery", wait=2)
if tap(id="btnSectionColour", wait=3):
    tap(child_of="rvColourPictures", wait=4); shot("30f-read-colour-free")
    back()
ensure_app()

# Learn in the other languages: the language pills, the group switch and the buttons under the board
tap(id="tabLearn", wait=3)
if tap(id="rowAdvance", wait=3):
    shot("31-learn-languages")
    tap(text="Tamil", wait=3); shot("32-learn-tamil")
    tap(id="btnGroupSecond", wait=2); tap(id="btnModeWrite", wait=2); shot("33-learn-consonants-write")
    tap(id="btnNextLetter", wait=2); tap(id="btnClearBoard", wait=1); shot("34-learn-next-letter")
    tap(id="rowAdvance", wait=3)
ensure_app()

# Create my story: what is missing, then a whole story made, turned and read aloud
tap(id="tabRead", wait=2); tap(text="Nursery", wait=2); tap(id="btnSectionStory", wait=2)
if tap(id="readCreateCard", wait=3):
    shot("35-create")
    tap(id="btnCreateMake", wait=1.5); shot("36-create-needs-name")
    if tap(id="etCreateName", wait=1):
        adb("shell", "input", "text", "Asha"); time.sleep(1)
        adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    tap(id="btnCreateGirl", wait=1)
    tap(child_of="createKinds", wait=1.5)
    tap(child_of="createChoices", wait=1.5); shot("37-create-picked")
    tap(id="btnCreateMake", wait=3); shot("38-create-making")
    for _ in range(20):
        if find(id="btnCreateTell"):
            break
        time.sleep(3)
    shot("39-create-book")
    tap(id="btnCreateNext", wait=2); shot("39b-create-page-2")
    tap(id="btnCreateTell", wait=4); shot("39c-create-telling")
    tap(id="btnCreateTell", wait=1); tap(id="btnCreateNew", wait=2); shot("39d-create-new")
    back()
ensure_app()
out = adb("logcat", "-d", out=True).decode("utf8", "replace")
crash = "FATAL EXCEPTION" in out and PKG in out
open(os.path.join(OUT, "logcat.txt"), "w").write(out)

def key(name, wait=1.2):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)
    time.sleep(wait)

if os.environ.get("TV") == "1":
    # The TV remote: the arrows move a golden ring, OK presses
    log.write("TV remote walk\n")
    tap(id="tabNumbers", wait=3)
    key("DPAD_DOWN"); key("DPAD_DOWN"); shot("40-tv-focus-tile")
    key("DPAD_RIGHT"); shot("41-tv-focus-next-tile")
    key("DPAD_CENTER", wait=6); shot("42-tv-opened-with-ok")
    key("DPAD_DOWN"); key("DPAD_CENTER", wait=3); shot("43-tv-answer-with-ok")
    back(); ensure_app()
    if menu_tile("Write numbers", "44-tv-write"):
        tap(text="Show me", wait=6); shot("45-tv-show-me-wrote-it")
    back(); ensure_app()
    tap(id="tabRead", wait=2); tap(text="Nursery", wait=2); tap(id="btnSectionPlay"); tap(id="btnGameStart", wait=3)
    if menu_tile("Colouring", "46-tv-colouring", wait=6):
        key("DPAD_CENTER"); key("DPAD_UP"); shot("47-tv-picture-picked")
        key("DPAD_CENTER", wait=1.5); key("DPAD_RIGHT"); key("DPAD_CENTER", wait=1.5); shot("48-tv-coloured-with-remote")
    back(); ensure_app()
    out = adb("logcat", "-d", out=True).decode("utf8", "replace")
    crash = crash or ("FATAL EXCEPTION" in out and PKG in out)
    open(os.path.join(OUT, "logcat.txt"), "w").write(out)

log.write("CRASH\n" if crash else "no crash\n")
log.close()
print(open(os.path.join(OUT, "walk.txt")).read())
sys.exit(1 if crash else 0)
