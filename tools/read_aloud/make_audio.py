"""
Makes the read-aloud audio of the Read tab.

For every text in app/src/main/assets/read/en/{story,poem}/ this writes, in
read_audio/src/main/assets/read/en/audio/{story,poem}/:
  <name>.ogg     the reading. Kokoro's "af_heart" voice (a warm, calm storyteller) tells it, and in
                 a story each character speaks in a voice of its own, chosen in casts.txt
  <name>.timing  one line per spoken part: "startMs endMs from to", where from..to are the
                 character positions of that sentence (story) or line (poem) in the text,
                 as the app shows it (trimmed). The title is read first and has from = to = -1.

Kokoro-82M is an open-weight voice model under the Apache 2.0 licence, so the audio may ship
in the app. Nothing is sent anywhere: it runs on this computer.

Setup, once:
  python3 -m venv venv && venv/bin/pip install kokoro-onnx soundfile
  download kokoro-v1.0.onnx and voices-v1.0.bin from
  https://github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0
Run from the project folder (ffmpeg must be installed):
  venv/bin/python tools/read_aloud/make_audio.py path/to/model/folder [name ...]
With names, only those texts are made again; without, the ones with no audio yet.
  venv/bin/python tools/read_aloud/make_audio.py --who [name ...]
prints who says each quote of the stories, to check casts.txt, and makes nothing.
The poems' sing-along audio is made by make_poems.py, which replaces what this makes for them.
"""
import os
import re
import subprocess
import sys
import tempfile

import numpy as np
import soundfile as sf
from kokoro_onnx import Kokoro

VOICE = "af_heart"
SPEED = {"story": 0.88, "poem": 0.9}
RATE = 24000
# Silence, in seconds, that makes the reading calm and easy to follow
LEAD_IN = 0.25
AFTER_TITLE = 0.9
BETWEEN_SENTENCES = 0.45
BETWEEN_PARAGRAPHS = 0.85
BETWEEN_LINES = 0.3
BETWEEN_VERSES = 0.8
TAIL = 0.6

ASSETS = "app/src/main/assets/read/en"
# The sound has a part of the app of its own (see read_audio/build.gradle.kts)
AUDIO = "read_audio/src/main/assets/read/en/audio"
CASTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "casts.txt")
BETWEEN_VOICES = 0.15  # a breath between the narrator and a character
QUOTE = re.compile(r'"[^"]*"')
PRONOUNS = {"he": "m", "she": "f", "they": "p"}
NOT_SPEAKER = {"to", "at", "with", "for", "of"}
SPEAKING = re.compile(r"\b(said|says|asked|cried|shouted|roared|laughed|thought|called|replied|whispered|sang|told|answered|yelled)\b")
NARRATOR = {"name": "narrator", "keys": [], "voice": VOICE, "pitch": 0, "gender": ""}


# Poems are sung and said by different voices too, in turn, so no two poems in a row sound alike.
# Only the clearest, brightest voices sing or say the poems: a man's voice sung an octave down,
# or a whispery one, came out deep and hard to follow.
POEM_VOICES = ["af_heart", "af_bella", "bf_emma"]


# Words Kokoro says wrongly, written as they are said in the familiar sung rhymes
SAID_AS = [
    (r"\bE-I-E-I-O\b", "ee eye ee eye oh"),
    (r"\bBaa\b", "Bah"), (r"\bbaa\b", "bah"),
    (r"\bo' roses\b", "o roses"),
    (r"\bA-tishoo\b", "a-tish-oo"),
    (r"\bIncy Wincy\b", "Insy Winsy"),
    (r"\bPat-a-cake\b", "Pat a cake"), (r"\bpat-a-cake\b", "pat a cake"),
    (r"\bMacDonald\b", "McDonald"),
    (r"\bwhey\b", "way"),
]


def spoken(text):
    """[text] as Kokoro should say it."""
    for pattern, said in SAID_AS:
        text = re.sub(pattern, said, text)
    return text


def poem_voice(name):
    names = sorted(f[:-4] for f in os.listdir(f"{ASSETS}/poem") if f.endswith(".txt"))
    return POEM_VOICES[names.index(name) % len(POEM_VOICES)] if name in names else VOICE


def load_casts():
    casts = {}
    for line in open(CASTS, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        story, _, rest = line.partition(":")
        people, overrides = [], {}
        for entry in rest.split(";"):
            entry = entry.strip()
            if entry.startswith("#"):
                n, _, who = entry[1:].partition("=")
                overrides[int(n)] = who.strip()
                continue
            names, _, how = entry.partition("=")
            if names.strip() == "narrator":
                overrides["narrator"] = how.strip()
                continue
            voice, pitch, gender = how.split()
            keys = [k.strip().lower() for k in names.split("/")]
            people.append({"name": keys[0], "keys": keys, "voice": voice, "pitch": int(pitch), "gender": gender})
        casts[story.strip()] = (people, overrides)
    return casts


def mentions(words, people):
    """(word index, person or gender letter) for every character or he/she/they in [words],
    leaving out the ones that are only spoken to or about ("he said to the fairy")."""
    found = []
    lower = [re.sub(r"[^a-z]", "", w.lower()) for w in words]
    i = 0
    while i < len(lower):
        hit = None
        for person in people:
            for key in sorted(person["keys"], key=len, reverse=True):
                k = key.split()
                if lower[i:i + len(k)] == k and (hit is None or len(k) > hit[1]):
                    hit = (person, len(k))
        before = lower[max(0, i - 2):i]
        if hit and not NOT_SPEAKER & set(before):
            found.append((i, hit[0]))
            i += hit[1]
            continue
        if lower[i] in PRONOUNS:
            found.append((i, PRONOUNS[lower[i]]))
        i += 1
    return found


def who_speaks(text, pieces_, people, overrides):
    """For each piece, the parts to say: (words, person, is a quote). Quotes go to the
    character who says them, even a quote of several sentences; the rest goes to the narrator."""
    paragraphs = [(m.start(), m.end()) for m in re.finditer(r"(?:[^\n]+\n?)+", text)]
    spans = [(m.start(), m.end()) for m in QUOTE.finditer(text)]
    last_of, last_named = {}, None
    speakers = []
    previous = None  # (speaker, paragraph) of the quote before

    def remember(chunk):
        nonlocal last_named
        for _, who in mentions(chunk.split(), people):
            if isinstance(who, dict):
                last_named = who
                last_of[who["gender"]] = who

    for n, (qs, qe) in enumerate(spans):
        para = next(i for i, (a, b) in enumerate(paragraphs) if a <= qs < b)
        p_start, p_end = paragraphs[para]
        prev_end = max([p_start] + [e for _, e in spans[:n] if e > p_start])
        next_start = min([p_end] + [b for b, _ in spans[n + 1:] if b < p_end])
        before_text = text[prev_end:qs]
        after_text = text[qe:next_start]
        after_sentence = re.split(r"(?<=[.!?])\s", after_text, maxsplit=1)[0]
        remember(text[spans[n - 1][1] if n else 0:qs])
        speaker = None
        if n + 1 in overrides:
            name = overrides[n + 1]
            speaker = NARRATOR if name == "narrator" else next(p for p in people if p["name"] == name)
        if speaker is None:
            tag = after_sentence.split()[:6]
            hits = mentions(tag, people) if SPEAKING.search(" ".join(tag)) else []
            if hits:
                who = hits[0][1]
                speaker = who if isinstance(who, dict) else last_of.get(who)
        if speaker is None:
            last_sentence = re.split(r"[.!?]\s", before_text)[-1]
            tag = last_sentence.split()[-8:]
            hits = mentions(tag, people) if SPEAKING.search(" ".join(tag)) else []
            if hits:
                who = hits[-1][1]
                speaker = who if isinstance(who, dict) else last_of.get(who)
        if speaker is None:
            if previous and previous[1] == para and not before_text.strip():
                speaker = previous[0]
            else:
                speaker = last_named or NARRATOR
        if speaker is not NARRATOR:
            last_named = speaker
            last_of[speaker["gender"]] = speaker
        speakers.append(speaker)
        previous = (speaker, para)

    out = []
    for s, e, words, _ in pieces_:
        parts, at = [], s
        for (qs, qe), speaker in zip(spans, speakers):
            if qe <= s or qs >= e:
                continue
            if qs > at:
                parts.append((text[at:qs].strip(), NARRATOR, False))
            parts.append((text[max(qs, s):min(qe, e)].strip().strip('"').strip(), speaker, True))
            at = min(qe, e)
        if at < e:
            parts.append((text[at:e].strip(), NARRATOR, False))
        out.append([p for p in parts if re.search(r"[A-Za-z0-9]", p[0])])
    who_speaks.quotes = [(text[a:b], who["name"]) for (a, b), who in zip(spans, speakers)]
    return out


def shift(samples, semitones):
    """Raises or lowers a voice, for a small mouse or a big troll."""
    if not semitones:
        return samples
    with tempfile.TemporaryDirectory() as tmp:
        src, dst = os.path.join(tmp, "in.wav"), os.path.join(tmp, "out.wav")
        sf.write(src, samples, RATE)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", src, "-af",
                        f"rubberband=pitch={2 ** (semitones / 12):.4f}:pitchq=quality", dst], check=True)
        out, _ = sf.read(dst, dtype="float32")
    return out


def title_of(name, catalogue):
    """The title whose file name is [name], from ReadingCatalogue.kt."""
    for title in catalogue:
        if slug(title) == name:
            return title
    raise SystemExit(f"{name} matches no title in ReadingCatalogue.kt")


def slug(title):
    s = title.lower().replace("'", "")
    return re.sub(r"[^a-z0-9]+", "_", s).strip("_")


def catalogue_titles():
    src = open("app/src/main/java/com/skd/dictionary/utils/ReadingCatalogue.kt", encoding="utf-8").read()
    titles = []
    for block in re.findall(r'"""(.*?)"""', src, re.S):
        titles += [line.strip() for line in block.strip().splitlines() if line.strip()]
    return titles


def sentences(paragraph, offset):
    """Splits a paragraph into sentences, keeping a quote with the words that end it:
    '"Who is that?" roared the troll.' stays one sentence."""
    parts = []
    for m in re.finditer(r'[^.!?]*[.!?]+["”]?|[^.!?]+$', paragraph):
        text = m.group(0)
        start = m.start() + len(text) - len(text.lstrip())
        text = text.strip()
        if not text:
            continue
        if parts and (text[0].islower() or text[0] in ",;"):
            s, _, prev = parts[-1]
            parts[-1] = (s, offset + m.end(), paragraph[s - offset:m.end()].strip())
        else:
            parts.append((offset + start, offset + start + len(text), text))
    return parts


def pieces(text, kind):
    """(from, to, words, pause after) for each part to read."""
    out = []
    for block in re.finditer(r"(?:[^\n]+\n?)+", text):
        if kind == "story":
            for s, e, words in sentences(block.group(0).rstrip("\n"), block.start()):
                out.append([s, e, words, BETWEEN_SENTENCES])
        else:
            for line in re.finditer(r"[^\n]+", block.group(0)):
                s = block.start() + line.start()
                out.append([s, s + len(line.group(0).rstrip()), line.group(0).strip(), BETWEEN_LINES])
        if out:
            out[-1][3] = BETWEEN_PARAGRAPHS if kind == "story" else BETWEEN_VERSES
    out[-1][3] = TAIL
    return out


def silence(seconds):
    return np.zeros(int(seconds * RATE), dtype=np.float32)


def make(kokoro, kind, name, title):
    text = open(f"{ASSETS}/{kind}/{name}.txt", encoding="utf-8").read().strip()
    speed = SPEED[kind]
    audio = [silence(LEAD_IN)]
    timing = []
    clock = LEAD_IN

    def say(words, parts=None):
        nonlocal clock
        start = clock
        for i, (bit, who, _) in enumerate(parts or [(words, NARRATOR, False)]):
            if not re.search(r"[A-Za-z0-9]", bit):
                continue
            if i and clock > start:
                audio.append(silence(BETWEEN_VOICES)); clock += BETWEEN_VOICES
            samples, rate = kokoro.create(bit, voice=who["voice"], speed=speed, lang="en-us")
            assert rate == RATE
            samples = shift(samples.astype(np.float32), who["pitch"])
            audio.append(samples)
            clock += len(samples) / RATE
        return start, clock

    NARRATOR["voice"] = load_casts().get(name, ([], {}))[1].get("narrator", VOICE) if kind == "story" else poem_voice(name)
    start, end = say(title + ".")
    timing.append((start, end, -1, -1))
    audio.append(silence(AFTER_TITLE)); clock += AFTER_TITLE
    all_pieces = pieces(text, kind)
    people, overrides = load_casts().get(name, ([], {}))
    NARRATOR["voice"] = overrides.get("narrator", VOICE) if kind == "story" else poem_voice(name)
    spoken = who_speaks(text, all_pieces, people, overrides) if kind == "story" else [None] * len(all_pieces)
    for (s, e, words, pause), parts in zip(all_pieces, spoken):
        assert text[s:e].strip() == words, (name, text[s:e], words)
        start, end = say(words, parts)
        timing.append((start, end, s, e))
        audio.append(silence(pause)); clock += pause

    joined = np.concatenate(audio)
    peak = float(np.max(np.abs(joined))) or 1.0
    joined = joined * (0.89 / peak)  # the same loudness for every reading, without clipping
    out_dir = f"{AUDIO}/{kind}"
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "reading.wav")
        sf.write(wav, joined, RATE)
        subprocess.run(
            ["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-ac", "1",
             "-c:a", "libvorbis", "-q:a", "3", f"{out_dir}/{name}.ogg"],
            check=True,
        )
    with open(f"{out_dir}/{name}.timing", "w", encoding="utf-8") as f:
        for start, end, s, e in timing:
            f.write(f"{round(start * 1000)} {round(end * 1000)} {s} {e}\n")
    print(f"{kind}/{name}: {clock:.1f}s")


def show_who(names):
    casts = load_casts()
    for file in sorted(os.listdir(f"{ASSETS}/story")):
        name = file[:-4]
        if names and name not in names:
            continue
        text = open(f"{ASSETS}/story/{file}", encoding="utf-8").read().strip()
        people, overrides = casts.get(name, ([], {}))
        print("==", name)
        who_speaks(text, pieces(text, "story"), people, overrides)
        for n, (words, who) in enumerate(who_speaks.quotes, 1):
            print(f"  #{n} {who:>14}: {words[:60]}")


def main():
    if sys.argv[1] == "--who":
        return show_who(set(sys.argv[2:]))
    model = sys.argv[1]
    wanted = set(sys.argv[2:])
    kokoro = Kokoro(os.path.join(model, "kokoro-v1.0.onnx"), os.path.join(model, "voices-v1.0.bin"))
    titles = catalogue_titles()
    for kind in ("story", "poem"):
        for file in sorted(os.listdir(f"{ASSETS}/{kind}")):
            name = file[:-4]
            done = os.path.exists(f"{AUDIO}/{kind}/{name}.ogg")
            if (wanted and name in wanted) or (not wanted and not done):
                make(kokoro, kind, name, title_of(name, titles))


if __name__ == "__main__":
    main()
