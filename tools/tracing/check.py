import sys; sys.path.insert(0, "tools/tracing")
from pipe import *
lang = sys.argv[1]
rows = []
for line in open(f"tools/tracing/data/{lang}.txt", encoding="utf-8"):
    if "=" not in line or line.startswith("#"): continue
    L, t = line.split("=", 1); rows.append((L.strip(), t.strip()))
only = sys.argv[2].split(",") if len(sys.argv) > 2 else None
items = []
for L, t in rows:
    if only and L not in only: continue
    try:
        st, ink, box, skel, r = build(L, lang, parse(t))
        items.append((L, st, ink, box, skel))
    except SystemExit as e:
        print("FAIL", e)
for k in range(0, len(items), 12):
    sheet(items[k:k+12], lang, f"tools/tracing/out/c{lang}{k//12}.png", cols=4, cell=380)
print(len(items))
