"""(helpers copied from deep.py) Deep bug walk on a running emulator: every screen, turning the screen on each, playing games,
answering quizzes, tracing, Create my story, locked titles, then a long random-tap run.
Saves screenshots, the walk log and every crash, freeze and error the app wrote.
Usage: python3 deep.py OUT_DIR SEED"""
import os, re, subprocess, sys, time, random
import xml.etree.ElementTree as ET

PKG = "com.saruj.dictionary.preview"
OUT = sys.argv[1]
SEED = int(sys.argv[2]) if len(sys.argv) > 2 else 7
random.seed(SEED)
os.makedirs(OUT, exist_ok=True)
log = open(os.path.join(OUT, "walk.txt"), "w", buffering=1)
n_shot = [0]

def adb(*a, out=False, timeout=60):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        log.write(f"adb timeout: {a}\n"); return b"" if out else 1
    return r.stdout if out else r.returncode

def dump():
    for _ in range(5):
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
    return a

def centre(n):
    a = bounds(n); return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2

def nodes_with(id=None, text=None, root=None):
    root = root if root is not None else dump()
    res = []
    for n in root.iter("node"):
        if id and n.get("resource-id") == f"{PKG}:id/{id}":
            res.append(n)
        elif text and (n.get("text") or "").strip().lower().startswith(text.lower()):
            res.append(n)
    return res

def children_of(id):
    root = dump()
    out = []
    for p in root.iter("node"):
        if p.get("resource-id") == f"{PKG}:id/{id}":
            for c in p.iter("node"):
                if c is not p and c.get("clickable") == "true":
                    out.append(c)
    return out

def press_xy(x, y, wait=1.2):
    adb("shell", "input", "tap", str(x), str(y)); time.sleep(wait)

def clear_system_dialogs():
    root = dump()
    for n in root.iter("node"):
        t = n.get("text") or ""
        if "isn't responding" in t or "keeps stopping" in t or "has stopped" in t:
            log.write(f"SYSTEM DIALOG: {t}\n")
            shot("system-dialog")
            for w in root.iter("node"):
                if (w.get("text") or "").strip() in ("Wait", "Close app", "OK", "Close"):
                    press_xy(*centre(w), wait=2); break
            return True
    return False

def tap(id=None, text=None, wait=2.0, nth=0):
    ns = nodes_with(id, text)
    # Not on the screen yet: scroll the page up a little and look again, a few times
    tries = 0
    while len(ns) <= nth and tries < 3:
        w, h = size()
        adb("shell", "input", "swipe", str(w // 2), str(h * 2 // 3), str(w // 2), str(h // 3), "300"); time.sleep(1)
        ns = nodes_with(id, text)
        tries += 1
    log.write(f"tap {id or text}: {'ok' if len(ns) > nth else 'NOT FOUND'}\n")
    if len(ns) <= nth:
        return False
    press_xy(*centre(ns[nth]), wait=wait)
    return True

def shot(name):
    n_shot[0] += 1
    with open(os.path.join(OUT, f"{n_shot[0]:03d}-{name}.png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", out=True))

def size():
    m = re.findall(rb"(\d+)x(\d+)", adb("shell", "wm", "size", out=True))
    w, h = map(int, m[-1]); return w, h

def turn(r):
    adb("shell", "settings", "put", "system", "user_rotation", str(r)); time.sleep(3)

def turn_twice(name):
    base = adb("shell", "settings", "get", "system", "user_rotation", out=True).strip().decode() or "0"
    turn(1 if base == "0" else 0); shot(name + "-turned"); turn(int(base)); clear_system_dialogs()

def in_app():
    win = adb("shell", "dumpsys", "window", out=True).decode("utf8", "replace")
    return any(PKG in l for l in win.splitlines() if "mCurrentFocus" in l or "mFocusedApp" in l)

def start():
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(12)
    # The sign-in offer may show after the splash; Back only when something other than the app is on top
    if not tap(text="Skip") and not in_app():
        adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(2)

def ensure():
    clear_system_dialogs()
    if not in_app():
        log.write("APP NOT IN FRONT: starting again\n"); start()

def back(wait=1.8):
    adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(wait)

def swipe(x1, y1, x2, y2, ms=300):
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms)); time.sleep(1)

def random_taps(id, k):
    ns = nodes_with(id)
    if not ns:
        return
    a = bounds(ns[0])
    for _ in range(k):
        press_xy(random.randint(a[0] + 5, a[2] - 5), random.randint(a[1] + 5, a[3] - 5), wait=0.5)

def mark(t):
    log.write(f"== {t}\n"); adb("shell", "log", "-t", "DEEPWALK", t)


# ---------------- Indian letters tracing check ----------------
# For every letter, screenshots while the toy shows how to write it, so the order and direction
# of the lines can be checked against how schools teach them.
start()
tap(id="tabLearn", wait=3)
# QUICK walks a few letters of each group, to check a build fast
QUICK = bool(os.environ.get("QUICK"))
# LANGS picks the languages to walk (all four when not set); letters per group: vowels, consonants
GROUPS = {"Hindi": (14, 37), "Telugu": (16, 36), "Bengali": (11, 39), "Marathi": (15, 36)}
LANGS = [l for l in (os.environ.get("LANGS") or "Hindi,Telugu,Bengali,Marathi").split(",") if l in GROUPS]
for lang, count in ([(l, (3, 3)) for l in LANGS] if QUICK else [(l, GROUPS[l]) for l in LANGS]):
    ensure()
    mark(lang)
    if not nodes_with(id="languageTabs"):
        tap(id="switchAdvance", wait=3)
    shot(f"{lang}-regional-languages")
    if not tap(text=lang, wait=4):
        log.write(f"could not open {lang}\n"); continue
    pv = nodes_with(id="playView")
    open(os.path.join(OUT, f"{lang}-board.txt"), "w").write(" ".join(map(str, bounds(pv[0]))) if pv else "none")
    for group, n in enumerate(count):
        tap(id="btnGroupFirst" if group == 0 else "btnGroupSecond", wait=3)
        for i in range(n):
            for k in range(5):
                time.sleep(0.6)
                shot(f"{lang}-g{group}-{i:02d}-t{k}")
            tap(id="btnNextLetter", wait=1.0)
    turn_twice(lang + "-sideways")
log.write("done\n")
if os.environ.get("NO_READ"):
    open(os.path.join(OUT, "errors.txt"), "wb").write(adb("logcat", "-d", "-v", "brief", "AndroidRuntime:E", "*:S", out=True))
    sys.exit(0)
# ---------------- Hindi and Telugu stories and rhymes ----------------
# Opens the first and last story and rhyme of every level in each language, plays it,
# switches the rhyme between music and voice only, and saves screenshots and any crash.
W, H = size()
for lang in ("Hindi", "Telugu"):
    # The Read tab reads in the language picked on the Learn tab
    ensure(); tap(id="tabLearn", wait=3)
    mark("read-" + lang)
    if not nodes_with(id="languageTabs"):
        tap(id="switchAdvance", wait=3)
    if not tap(text=lang, wait=3):
        log.write(f"could not choose {lang} on the Learn tab\n"); continue
    tap(id="tabRead", wait=3)
    for section, play_id in (("btnSectionStory", "btnReadPlay"), ("btnSectionPoem", "btnPoemPlay")):
        tap(id=section, wait=2)
        ages = children_of("ageGroups")
        for ai in range(max(1, len(ages))):
            ensure(); tap(id="tabRead", wait=2); tap(id=section, wait=2)
            ag = children_of("ageGroups")
            if ag and ai < len(ag):
                press_xy(*centre(ag[ai]), wait=2)
            shot(f"{lang}-{section}-age{ai}")
            titles = children_of("rvReadTitles")
            for ti in ([0, len(titles) - 1] if titles else []):
                titles = children_of("rvReadTitles")
                if ti >= len(titles):
                    continue
                if ti > 0:
                    # The last title can sit under the bottom bar: bring it up first
                    swipe(*centre(titles[0]), centre(titles[0])[0], centre(titles[0])[1] - 400)
                    titles = children_of("rvReadTitles")
                    ti = len(titles) - 1
                press_xy(*centre(titles[ti]), wait=4); shot(f"{lang}-{section}-a{ai}-t{ti}")
                if not nodes_with(id=play_id):
                    log.write(f"{lang} {section} age {ai} title {ti}: did not open\n")
                    continue
                tap(id=play_id, wait=6); shot(f"{lang}-{section}-a{ai}-t{ti}-playing")
                if section == "btnSectionPoem":
                    tap(id="btnReadAlong", wait=4); shot(f"{lang}-poem-a{ai}-t{ti}-switched")
                back(); ensure()
    turn_twice("read-" + lang)
log.write("read walk done\n")
adb("logcat", "-d", "-v", "brief", "*:E")
open(os.path.join(OUT, "errors.txt"), "wb").write(adb("logcat", "-d", "-v", "brief", "AndroidRuntime:E", "*:S", out=True))
