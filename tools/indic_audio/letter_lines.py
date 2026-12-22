"""
Lists every line the tracing screen says for Hindi or Telugu: each letter on its own, then the
letter with each of its words ("अ से अजगर", "అ అంటే అమ్మ"), read from Alphabets.kt and
ExampleWords.kt so the list always matches the app. Each line is printed with the file name the
app looks for, made the way ClipPlayer.slug() makes it:

  python3 tools/indic_audio/letter_lines.py hi|te      ->  "<slug>\t<line>" per line
"""
import hashlib
import re
import sys

SRC = "app/src/main/java/com/skd/dictionary/utils"


def slug(words):
    if any(ord(c) > 127 and c.isalpha() for c in words):
        return "u" + hashlib.sha1(words.strip().encode("utf-8")).digest()[:8].hex()
    return re.sub(r"[^a-z0-9]+", "_", words.lower().replace("'", "")).strip("_")[:80]


def block(text, name):
    m = re.search(name + r'\s*=\s*(?:parse|letters)\(\s*"""(.*?)"""', text, re.S)
    return m.group(1)


def letters(text):
    return [entry.strip().split(" ")[0] for entry in text.split(",") if entry.strip()]


def lines(lang):
    alph = open(f"{SRC}/Alphabets.kt", encoding="utf-8").read()
    words = open(f"{SRC}/ExampleWords.kt", encoding="utf-8").read()
    examples = {}
    for row in block(words, {"hi": "val hindi", "te": "val telugu"}[lang]).splitlines():
        row = row.strip()
        if not row:
            continue
        glyph, _, rest = row.partition(":")
        examples[glyph.strip()] = [e.strip().rsplit(" ", 1)[0].strip() for e in rest.split(",")]
    if lang == "hi":
        glyphs = letters(block(alph, "private val devanagariVowels")) + ["अँ"] \
            + letters(block(alph, "private val devanagariConsonants")) + ["क्ष", "त्र", "ज्ञ", "श्र"]
        saying = re.search(r'StringConstant\.HINDI,.*?saying = "(.*?)"', alph, re.S).group(1)
    else:
        part = alph[alph.index("private val telugu = Alphabet"):]
        part = part[:part.index("private val kannada")]
        glyphs = [g for b in re.findall(r'letters\(\s*"""(.*?)"""', part, re.S) for g in letters(b)]
        saying = re.search(r'saying = "(.*?)"', part).group(1)
    saying = saying.replace("%1\\$s", "{0}").replace("%2\\$s", "{1}")
    out = []
    for g in glyphs:
        out.append(g)
        out += [saying.format(g, w) for w in examples.get(g.upper(), [])]
    return list(dict.fromkeys(out))


if __name__ == "__main__":
    for line in lines(sys.argv[1]):
        print(f"{slug(line)}\t{line}")
