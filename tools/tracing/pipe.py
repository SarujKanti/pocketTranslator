import heapq, math, re, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from skimage.morphology import skeletonize

import os
HERE = os.path.dirname(os.path.abspath(__file__))
FONTS = {"hi": "NotoSansDevanagari-Bold.ttf", "mr": "NotoSansDevanagari-Bold.ttf",
         "te": "NotoSansTelugu-Bold.ttf", "bn": "NotoSansBengali-Bold.ttf"}
FONT_DIR = os.environ.get("TRACE_FONTS", os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "fonts"))
SIZE = 360

import unicodedata
def render(letter, lang):
    if unicodedata.category(letter[0]) in ("Mn", "Mc"): letter = "\u00a0" + letter  # as the app shows a lone mark
    font = ImageFont.truetype(os.path.join(FONT_DIR, FONTS[lang]), SIZE, layout_engine=ImageFont.Layout.RAQM)
    img = Image.new("L", (SIZE * 3, SIZE * 3), 0)
    d = ImageDraw.Draw(img)
    d.text((SIZE, SIZE), letter, font=font, fill=255, language=lang)
    a = np.array(img) > 127
    ys, xs = np.nonzero(a)
    y0, y1, x0, x1 = ys.min(), ys.max(), xs.min(), xs.max()
    m = 20
    a = a[y0 - m:y1 + m + 1, x0 - m:x1 + m + 1]
    box = (m, m, x1 - x0, y1 - y0)  # left, top, width, height of ink
    return a, box

def to_px(p, box):
    return (box[0] + p[0] / 100 * box[2], box[1] + p[1] / 100 * box[3])

def to_pc(p, box):
    return ((p[0] - box[0]) / box[2] * 100, (p[1] - box[1]) / box[3] * 100)

N8 = [(-1,-1),(-1,0),(-1,1),(0,-1),(0,1),(1,-1),(1,0),(1,1)]

def nearest(skel_pts, p, used=None):
    d = np.hypot(skel_pts[:,1] - p[0], skel_pts[:,0] - p[1])
    i = int(np.argmin(d))
    return tuple(skel_pts[i])  # (y, x)

def path(skel, a, b, cost_extra=None):
    """Dijkstra over skeleton pixels from a to b (y,x)."""
    h, w = skel.shape
    dist = {a: 0.0}; prev = {}
    q = [(0.0, a)]
    while q:
        c, u = heapq.heappop(q)
        if u == b: break
        if c > dist.get(u, 1e18): continue
        for dy, dx in N8:
            v = (u[0] + dy, u[1] + dx)
            if 0 <= v[0] < h and 0 <= v[1] < w and skel[v]:
                nc = c + math.hypot(dy, dx) * (cost_extra[v] if cost_extra is not None else 1.0)
                if nc < dist.get(v, 1e18):
                    dist[v] = nc; prev[v] = u; heapq.heappush(q, (nc, v))
    if b not in dist: return None
    out = [b]
    while out[-1] != a: out.append(prev[out[-1]])
    return out[::-1]

def rdp(pts, eps):
    if len(pts) < 3: return pts
    a, b = np.array(pts[0]), np.array(pts[-1])
    ab = b - a; L = np.hypot(*ab)
    best, idx = 0, 0
    for i in range(1, len(pts) - 1):
        p = np.array(pts[i])
        dd = abs(ab[0] * (a[1] - p[1]) - ab[1] * (a[0] - p[0])) / L if L else np.hypot(*(p - a))
        if dd > best: best, idx = dd, i
    if best > eps:
        return rdp(pts[:idx + 1], eps)[:-1] + rdp(pts[idx:], eps)
    return [pts[0], pts[-1]]

def extend(pts, ink, at_end):
    """Carry a free end on to the edge of the ink, along its direction."""
    seq = pts if at_end else pts[::-1]
    if len(seq) < 2: return pts
    k = min(8, len(seq) - 1)
    (x1, y1), (x2, y2) = seq[-1 - k], seq[-1]
    dx, dy = x2 - x1, y2 - y1; L = math.hypot(dx, dy)
    if L == 0: return pts
    dx, dy = dx / L, dy / L
    x, y = x2, y2; n = 0
    while n < 60:
        nx, ny = x + dx, y + dy
        if not (0 <= int(ny) < ink.shape[0] and 0 <= int(nx) < ink.shape[1]) or not ink[int(ny), int(nx)]: break
        x, y = nx, ny; n += 1
    back = 0.55 * thick_r
    x, y = x - dx * back, y - dy * back
    if math.hypot(x - x2, y - y2) < 2: return pts
    seq = seq + [(x, y)]
    return seq if at_end else seq[::-1]

thick_r = 10.0

def degree(skel, y, x):
    return sum(1 for dy, dx in N8 if skel[y + dy, x + dx])


def straight(a, b, ink, cap):
    """A straight bar (headline or stem): centred in its own ink and run to the bar's real ends."""
    a = np.array(a, float); b = np.array(b, float)
    L = np.linalg.norm(b - a); u = (b - a) / (L + 1e-9); n = np.array([-u[1], u[0]])
    H, W = ink.shape
    def inside(p):
        x, y = int(round(p[0])), int(round(p[1]))
        return 0 <= x < W and 0 <= y < H and ink[y, x]
    offs = []
    for k in np.linspace(0.1, 0.9, 17):
        q = a + (b - a) * k
        t0 = None
        for d in range(0, 40):
            if inside(q + n * d): t0 = d; break
            if inside(q - n * d): t0 = -d; break
        if t0 is None: continue
        lo = hi = t0
        while inside(q + n * (lo - 1)) and t0 - lo < 200: lo -= 1
        while inside(q + n * (hi + 1)) and hi - t0 < 200: hi += 1
        if hi - lo <= 3.0 * thick_r: offs.append((lo + hi) / 2)
    if offs:
        o = float(np.median(offs)); a = a + n * o; b = b + n * o
    def run(p, d):
        if not inside(p):
            for k in range(1, 80):
                if inside(p - d * k): return p - d * k
            return p
        k = 0
        while inside(p + d) and k < cap: p = p + d; k += 1
        return p
    a2 = run(a, -u); b2 = run(b, u)
    if not inside(a2 - u) : a2 = a2 + u * 0.55 * thick_r
    if not inside(b2 + u) : b2 = b2 - u * 0.55 * thick_r
    return [tuple(a2), tuple(b2)]

def build(letter, lang, order):
    """order: list of strokes, each a list of (x%, y%) waypoints. Returns strokes in % of ink box."""
    global thick_r
    ink, box = render(letter, lang)
    skel = skeletonize(ink)
    from scipy import ndimage
    dt = ndimage.distance_transform_edt(ink)
    thick_r = float(np.median(dt[skel]))
    pts = np.argwhere(skel)
    out = []
    used = np.ones(skel.shape)
    for wp in order:
        if len(wp) == 1:
            y, x = nearest(pts, to_px(wp[0], box))
            out.append([to_pc((x - 0.6, y), box), to_pc((x + 0.6, y), box)])
            continue
        flat = lang in ("bn", "mr") and len(wp) == 2 and abs(wp[0][1] - wp[1][1]) <= 2 and abs(wp[0][0] - wp[1][0]) >= 40
        if len(wp) == 2 and (flat or (wp[0][1] <= 14 and wp[1][1] <= 14) or (abs(wp[0][0] - wp[1][0]) <= 3 and abs(wp[0][1] - wp[1][1]) >= 50)):
            out.append([to_pc(p, box) for p in straight(to_px(wp[0], box), to_px(wp[1], box), ink, (0.12 if flat or (wp[0][1] <= 14 and wp[1][1] <= 14) else 0.05) * max(box[2], box[3]))])
            continue
        snapped = [nearest(pts, to_px(p, box)) for p in wp]
        seq = []
        for a, b in zip(snapped, snapped[1:]):
            if a == b: continue
            pp = path(skel, a, b, used)
            if pp is None: raise SystemExit(f"{letter}: no path")
            seq += pp if not seq else pp[1:]
        for (y, x) in seq: used[y, x] = 3.0  # later strokes avoid reusing a line
        xy = [(x, y) for (y, x) in seq]
        if degree(skel, seq[0][0], seq[0][1]) == 1: xy = extend(xy, ink, False)
        if degree(skel, seq[-1][0], seq[-1][1]) == 1: xy = extend(xy, ink, True)
        xy = rdp(xy, 1.2)
        out.append([to_pc(p, box) for p in xy])
    return out, ink, box, skel, thick_r

def sheet(items, lang, file, cols=6, cell=300, show_skel=False):
    rows = (len(items) + cols - 1) // cols
    img = Image.new("RGB", (cols * cell, rows * cell), "white")
    d = ImageDraw.Draw(img)
    label = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 20)
    colors = [(220,30,30),(30,120,220),(20,160,60),(200,120,0),(150,40,200),(0,160,160),(120,80,40)]
    for i, (letter, strokes, ink, box, skel) in enumerate(items):
        ox, oy = (i % cols) * cell, (i // cols) * cell
        s = (cell - 30) / max(ink.shape)
        g = Image.fromarray(np.where(ink, 215, 255).astype("uint8")).convert("RGB")
        if show_skel:
            arr = np.array(g); arr[skel] = (90, 90, 90); g = Image.fromarray(arr)
        g = g.resize((int(ink.shape[1] * s), int(ink.shape[0] * s)))
        img.paste(g, (ox + 5, oy + 25))
        d.text((ox + 5, oy + 2), f"{i+1}", fill="black", font=label)
        for n, st in enumerate(strokes or []):
            c = colors[n % len(colors)]
            P = [(ox + 5 + to_px(p, box)[0] * s, oy + 25 + to_px(p, box)[1] * s) for p in st]
            if len(P) > 1: d.line(P, fill=c, width=4)
            d.ellipse([P[0][0]-7, P[0][1]-7, P[0][0]+7, P[0][1]+7], fill=c)
            d.text((P[0][0]+6, P[0][1]-22), str(n + 1), fill=c, font=label)
            if len(P) > 1:
                (x1, y1), (x2, y2) = P[-2], P[-1]
                a = math.atan2(y2 - y1, x2 - x1)
                for da in (2.6, -2.6):
                    d.line([P[-1], (x2 + 14 * math.cos(a + da), y2 + 14 * math.sin(a + da))], fill=c, width=4)
        if show_skel:
            # percentage grid every 25
            for t in (0, 25, 50, 75, 100):
                X = ox + 5 + to_px((t, 0), box)[0] * s; Y = oy + 25 + to_px((0, t), box)[1] * s
                d.line([(X, oy + 25), (X, oy + cell - 5)], fill=(200, 230, 255), width=1)
                d.line([(ox + 5, Y), (ox + cell - 5, Y)], fill=(200, 230, 255), width=1)
    img.save(file)

def parse(text):
    strokes = []
    for st in text.split("|"):
        pts = [tuple(float(v) for v in t.split(",")) for t in st.split()]
        if pts: strokes.append(pts)
    return strokes
