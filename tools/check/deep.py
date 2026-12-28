"""Deep bug walk on a running emulator: every screen, turning the screen on each, playing games,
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
    if not tap(text="Skip"):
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

# ---------------- walk ----------------
start(); shot("home"); turn_twice("home")
W, H = size()

mark("coins")
if tap(id="tvCoins"):
    shot("coin-message"); turn_twice("coin-message")
    tap(text="My coins"); shot("coin-sheet"); back()
ensure()

mark("learn")
tap(id="tabLearn", wait=3); shot("learn"); turn_twice("learn")
for mode in ("btnModeTrace", "btnModeWrite", "btnModePlay"):
    ensure(); tap(id=mode)
    ns = nodes_with(id="tracingView")
    if ns:
        a = bounds(ns[0])
        for _ in range(3):
            swipe(a[0] + (a[2] - a[0]) // 3, a[1] + (a[3] - a[1]) // 4, a[0] + (a[2] - a[0]) // 2, a[3] - (a[3] - a[1]) // 4, 400)
    shot("learn-" + mode)
    for _ in range(3):
        tap(id="btnNextLetter", wait=1)
    tap(id="btnPrevLetter", wait=1); tap(id="btnSayLetter", wait=1)
tap(id="btnGroupSecond"); shot("learn-second")
if tap(id="btnMap"):
    shot("letter-map"); turn_twice("letter-map"); back()
ensure()
for nm in ("btnToyCar", "btnToyRocket", "btnToyPencil"):
    tap(id=nm, wait=1)
turn_twice("learn-after")

def read_tab():
    ensure(); tap(id="tabRead", wait=3)

mark("stories")
read_tab(); tap(id="btnSectionStory"); shot("stories")
ages = children_of("ageGroups")
for ai in range(max(1, len(ages))):
    read_tab(); tap(id="btnSectionStory")
    ag = children_of("ageGroups")
    if ag and ai < len(ag):
        press_xy(*centre(ag[ai]), wait=2)
    shot(f"stories-age{ai}")
    titles = children_of("rvReadTitles")
    picks = [0, len(titles) - 1] if titles else []
    for ti in picks:
        titles = children_of("rvReadTitles")
        if ti >= len(titles):
            continue
        press_xy(*centre(titles[ti]), wait=4); shot(f"story-a{ai}-t{ti}")
        if tap(id="btnReadPlay", wait=3):
            turn_twice(f"story-a{ai}-t{ti}-playing")
        for _ in range(4):
            swipe(W * 8 // 10, H * 4 // 10, W * 2 // 10, H * 4 // 10)
        shot(f"story-a{ai}-t{ti}-later"); random_taps("readStage", 4)
        back(); ensure()
    # scroll to the bottom of the list, where locked ones sit
    swipe(W // 2, H * 8 // 10, W // 2, H * 2 // 10, 250); swipe(W // 2, H * 8 // 10, W // 2, H * 2 // 10, 250)
    titles = children_of("rvReadTitles")
    if titles:
        press_xy(*centre(titles[-1]), wait=3); shot(f"locked-a{ai}"); back(); ensure()

mark("rhymes")
read_tab(); tap(id="btnSectionPoem"); shot("rhymes")
titles = children_of("rvReadTitles")
if titles:
    press_xy(*centre(titles[0]), wait=4); shot("rhyme")
    tap(id="btnPoemPlay", wait=3); turn_twice("rhyme-music")
    tap(id="btnReadAlong", wait=2); tap(id="btnPoemRepeat"); tap(id="btnPoemHeart")
    tap(id="btnPoemNext", wait=3); shot("rhyme-next"); tap(id="btnPoemPrev", wait=3)
    adb("shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(3)
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(4)
    shot("rhyme-after-home"); back(); ensure()

mark("create")
read_tab(); tap(id="btnSectionStory")
if tap(id="readCreateCard", wait=3):
    shot("create"); tap(id="btnCreateMake", wait=1); shot("create-empty-make")
    ns = nodes_with(id="etCreateName")
    if ns:
        press_xy(*centre(ns[0])); adb("shell", "input", "text", "Ravi"); back(1)
    tap(id="btnCreateBoy", wait=1)
    tiles = children_of("createKinds")
    if tiles:
        press_xy(*centre(tiles[random.randrange(len(tiles))]), wait=1.5)
    ch = children_of("createChoices")
    if ch:
        press_xy(*centre(ch[0]), wait=1)
    shot("create-filled"); turn_twice("create-filled")
    tap(id="btnCreateMake", wait=4); shot("create-making"); turn_twice("create-making")
    time.sleep(25); shot("create-story")
    tap(id="btnCreateTell", wait=4); tap(id="btnCreateNext", wait=2); tap(id="btnCreateNext", wait=2)
    tap(id="btnCreateNext", wait=2); shot("create-last"); tap(id="btnCreatePrev", wait=2)
    turn_twice("create-story"); tap(id="btnCreateNew", wait=2); shot("create-new"); back(); ensure()

mark("play")
read_tab(); tap(id="btnSectionPlay"); shot("play")
for ai in range(3):
    read_tab(); tap(id="btnSectionPlay")
    ag = children_of("ageGroups")
    if ag and ai < len(ag):
        press_xy(*centre(ag[ai]), wait=2)
    if not tap(id="btnGameStart", wait=3):
        continue
    shot(f"play-menu-a{ai}"); turn_twice(f"play-menu-a{ai}")
    n = len(children_of("menuTiles"))
    for gi in range(n):
        ensure()
        tiles = children_of("menuTiles")
        if not tiles:
            tap(id="btnGameStart", wait=3); tiles = children_of("menuTiles")
        if gi >= len(tiles):
            break
        press_xy(*centre(tiles[gi]), wait=3); shot(f"game-a{ai}-g{gi}")
        for area in ("playView", "balloonSky", "buildTiles", "playMemory", "playFeed", "playRead", "playBuild"):
            random_taps(area, 6)
        for k in range(3):
            for btn in children_of("buildTiles")[:4] + children_of("feedTreats")[:3]:
                press_xy(*centre(btn), wait=0.6)
        if gi % 3 == 0:
            turn_twice(f"game-a{ai}-g{gi}")
        shot(f"game-a{ai}-g{gi}-after"); tap(id="btnPlayBack", wait=2) or back(); ensure()
    back(); ensure()

mark("quiz")
for ai in range(3):
    read_tab(); tap(id="btnSectionQuiz")
    ag = children_of("ageGroups")
    if ag and ai < len(ag):
        press_xy(*centre(ag[ai]), wait=2)
    if not tap(id="btnGameStart", wait=3):
        continue
    shot(f"quiz-a{ai}")
    for q in range(12):
        ans = children_of("quizAnswers")
        if not ans:
            break
        press_xy(*centre(random.choice(ans)), wait=2.2)
        if q == 4:
            turn_twice(f"quiz-a{ai}-mid")
    shot(f"quiz-a{ai}-end"); tap(id="btnQuizAgain", wait=2); back(); ensure()

mark("settings")
ensure(); tap(id="btnMenu", wait=3); shot("settings"); turn_twice("settings")
for t in ("btnThemeDark", "btnThemeLight", "btnThemeDefault"):
    tap(id="rowTheme", wait=1); tap(id=t, wait=3); shot("settings-" + t)
tap(id="rowPencil", wait=1); tap(id="btnPencil3", wait=1); tap(id="rowVoice", wait=2); back(); tap(id="btnSettingsBack", wait=1); ensure()

mark("dictionary")
ensure(); tap(id="tabTranslate", wait=3); shot("translate")
ns = nodes_with(id="etInput")
if ns:
    press_xy(*centre(ns[0])); adb("shell", "input", "text", "apple"); back(1)
    tap(id="btnTranslate", wait=4); tap(id="btnSaveCurrent", wait=1); tap(id="btnSwap", wait=1); shot("translate-done")
    tap(id="btnSaved", wait=2); shot("saved"); back()

mark("no-keep-activities")
adb("shell", "settings", "put", "global", "always_finish_activities", "1")
for tab in ("tabRead", "tabLearn", "btnMenu"):
    ensure(); tap(id=tab, wait=3)
    adb("shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(2)
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(5)
    shot("restored-" + tab)
read_tab(); tap(id="btnSectionStory")
titles = children_of("rvReadTitles")
if titles:
    press_xy(*centre(titles[0]), wait=4); tap(id="btnReadPlay", wait=2)
    adb("shell", "input", "keyevent", "KEYCODE_HOME"); time.sleep(2)
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(5)
    shot("restored-story")
adb("shell", "settings", "put", "global", "always_finish_activities", "0")
ensure()

mark("random")
adb("shell", "monkey", "-p", PKG, "-s", str(SEED), "--pct-syskeys", "0", "--pct-appswitch", "2",
    "--pct-rotation", "4", "--throttle", "150", "--ignore-crashes", "--ignore-timeouts",
    "--monitor-native-crashes", "-v", "4000", timeout=1500)
time.sleep(3); shot("after-random")

# ---------------- collect ----------------
txt = adb("logcat", "-d", "-v", "threadtime", out=True, timeout=120).decode("utf8", "replace")
open(os.path.join(OUT, "logcat.txt"), "w").write(txt)
lines = txt.splitlines()
problems = []
for i, l in enumerate(lines):
    if ("FATAL EXCEPTION" in l or "ANR in " + PKG in l or "has leaked window" in l
            or ("E AndroidRuntime" in l and "Process: " + PKG in l)):
        problems.append("\n".join(lines[i:i + 30]))
for i, l in enumerate(lines):
    if re.search(r" [EW] [A-Za-z0-9_.]+ *:", l) and ("Exception" in l or "Error" in l) and PKG.split(".")[1] in txt:
        pass
errs = [l for l in lines if re.search(r"\s(E|W)\s", l) and re.search(r"skd\.dictionary|Wordbloom|DEEPWALK|java\.lang\.|IllegalState|NullPointer|IndexOutOf", l)]
open(os.path.join(OUT, "problems.txt"), "w").write("\n\n-----\n\n".join(problems) + "\n\n===== warnings and errors =====\n" + "\n".join(errs[:800]))
log.write(f"{len(problems)} crash/freeze/leak blocks, {len(errs)} error lines\n")
log.close()
print(open(os.path.join(OUT, "walk.txt")).read()[-3000:])
