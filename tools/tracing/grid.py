import sys; sys.path.insert(0, "tools/tracing")
from pipe import *
def gsheet(letters, lang, file, cols=4, cell=420):
    rows = (len(letters) + cols - 1) // cols
    img = Image.new("RGB", (cols * cell, rows * cell), "white"); d = ImageDraw.Draw(img)
    f = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 13)
    fb = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 18)
    for i, L in enumerate(letters):
        ink, box = render(L, lang); skel = skeletonize(ink)
        ox, oy = (i % cols) * cell, (i // cols) * cell
        s = (cell - 60) / max(ink.shape)
        arr = np.where(ink, 220, 255).astype("uint8"); rgb = np.stack([arr]*3, -1); rgb[skel] = (0, 0, 0)
        # thicken skeleton for visibility
        g = Image.fromarray(rgb).resize((int(ink.shape[1]*s), int(ink.shape[0]*s)), Image.NEAREST)
        X0, Y0 = ox + 40, oy + 40
        img.paste(g, (X0, Y0))
        d.text((ox + 4, oy + 4), f"{i+1}", fill="black", font=fb)
        for t in range(0, 101, 10):
            X = X0 + to_px((t, 0), box)[0] * s; Y = Y0 + to_px((0, t), box)[1] * s
            col = (255, 150, 150) if t % 50 == 0 else (170, 200, 255)
            d.line([(X, Y0), (X, Y0 + ink.shape[0]*s)], fill=col, width=1)
            d.line([(X0, Y), (X0 + ink.shape[1]*s, Y)], fill=col, width=1)
            d.text((X - 6, Y0 - 16), str(t), fill=(80, 80, 200), font=f)
            d.text((X0 - 30, Y - 7), str(t), fill=(80, 80, 200), font=f)
        # redraw skeleton on top of grid
        ys, xs = np.nonzero(skel)
        for y, x in zip(ys, xs):
            d.rectangle([X0 + x*s - 1, Y0 + y*s - 1, X0 + x*s + 1, Y0 + y*s + 1], fill="black")
    img.save(file)
hi = "अ आ इ ई उ ऊ ऋ ए ऐ ओ औ अं अः अँ क ख ग घ ङ च छ ज झ ञ ट ठ ड ढ ण त थ द ध न प फ ब भ म य र ल व श ष स ह क्ष त्र ज्ञ श्र".split()
te = "అ ఆ ఇ ఈ ఉ ఊ ఋ ౠ ఎ ఏ ఐ ఒ ఓ ఔ అం అః క ఖ గ ఘ ఙ చ ఛ జ ఝ ఞ ట ఠ డ ఢ ణ త థ ద ధ న ప ఫ బ భ మ య ర ల వ శ ష స హ ళ క్ష ఱ".split()
print(len(hi), len(te))
for k in range(0, len(hi), 12): gsheet(hi[k:k+12], "hi", f"out/ghi{k//12}.png")
for k in range(0, len(te), 12): gsheet(te[k:k+12], "te", f"out/gte{k//12}.png")
