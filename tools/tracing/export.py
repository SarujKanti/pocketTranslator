import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pipe import *
lang, src, dst = sys.argv[1], sys.argv[2], sys.argv[3]
names = {"hi": "Devanagari", "mr": "Devanagari (Marathi forms)", "te": "Telugu", "bn": "Bengali"}
out = ["# Wordbloom tracing strokes (" + lang + "): each stroke is points in percent of the letter's ink box,",
       "# in school writing order. Made from Noto Sans " + names[lang] + " Bold by tools/tracing."]
n = 0
for line in open(src, encoding="utf-8"):
    if "=" not in line or line.startswith("#"): continue
    L, t = line.split("=", 1); L = L.strip()
    st = build(L, lang, parse(t.strip()))[0]
    out.append(L + "=" + "|".join(" ".join(f"{x:.1f},{y:.1f}" for x, y in s) for s in st))
    n += 1
open(dst, "w", encoding="utf-8").write("\n".join(out) + "\n")
print(lang, n)
