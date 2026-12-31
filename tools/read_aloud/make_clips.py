"""
Makes the short spoken clips and sounds of the quiz and the balloon game.

Every question, answer, balloon round and cheer in app/src/main/assets/read/en/{quiz,play}/*.txt
and cheers.txt, and what the story books (book/*.txt) ask the child, is said once in Kokoro's "af_bella" voice and saved as
read_audio/src/main/assets/read/en/audio/clips/<slug>.ogg, where <slug> is made from the words just as
ClipPlayer.slug() makes it in the app. It also makes three small sounds from plain waves:
pop.ogg (a balloon pops), chime.ogg (a right answer) and boop.ogg (not that one).

Run from the project folder, with the same setup as make_audio.py:
  venv/bin/python tools/read_aloud/make_clips.py path/to/model/folder
Clips that exist already are kept.
"""
import glob
import os
import re
import subprocess
import sys
import tempfile

import numpy as np
import soundfile as sf
from kokoro_onnx import Kokoro

sys.path.insert(0, os.path.dirname(__file__))
from make_audio import ASSETS, AUDIO, RATE, VOICE  # noqa: E402
from make_poems import noise, tone, trim  # noqa: E402
import numbers_colours  # noqa: E402

OUT = f"{AUDIO}/clips"
GAME_VOICE = "af_bella"  # a bright, friendly game host, unlike the storytellers


def slug(words):
    s = words.lower().replace("'", "").replace("’", "")
    return re.sub(r"[^a-z0-9]+", "_", s).strip("_")[:80]


def rows(path):
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#"):
            yield [cell.strip() for cell in line.split("|")]


def spoken(answer):
    """What is said for an answer written as 'picture ~ word ~ said'."""
    parts = [p.strip() for p in answer.split("~")] + ["", ""]
    return parts[2] or parts[1] or parts[0]


# Each game's name, said when its tile is tapped (ReadGames.NAMES in the app)
GAME_NAMES = {
    "picpop": "Balloon pop", "find": "Listen and find", "fish": "Go fishing", "memory": "Memory match",
    "feedpic": "Feed the bunny", "peek": "Peekaboo", "letterpop": "Letter balloons", "letter": "Hungry monkey",
    "build": "Word builder", "read": "Read and match", "missing": "Missing letter", "rhyme": "Rhyme bear",
    "train": "Sentence train", "pop": "Hungry frog",
    "colourpop": "Colour balloons", "paint": "Colour match", "colouring": "Colouring",
}


def texts():
    out = []
    for path in sorted(glob.glob(f"{ASSETS}/quiz/*.txt")):
        for row in rows(path):
            out.append(row[0])
            out += [spoken(a) for a in row[2:]]
    # The word games: what starts each round (as WordRound.prompt says it in the app), each word
    # alone, each letter of the words to build, and the word of every other balloon or picture
    for path in sorted(glob.glob(f"{ASSETS}/play/*.txt")):
        for row in rows(path):
            game, word = row[0], row[1]
            picture = row[2] if len(row) > 2 else ""
            others = [w.strip() for w in (row[3] if len(row) > 3 else "").split(",") if w.strip()]
            out.append({
                "pop": f"Feed the frog the word {word}!",
                "picpop": f"Pop the {word}!",
                "find": f"Find the {word}!",
                "letter": f"Feed the monkey the letter that {word} starts with!",
                "rhyme": f"Feed the bear a word that rhymes with {picture}!",
                "build": f"Build the word {word}.",
                "fish": f"Catch the fish with the {word}!" if picture else f"Catch the fish that says {word}!",
                "memory": "Flip the cards and find the pairs!",
                "missing": f"Which letter is missing in {word}?",
                "train": f"Make the train say: {word}.",
                "peek": f"Where is the {word} hiding?",
                "letterpop": f"Pop the letter that {word} starts with!",
                "feedpic": f"Feed the bunny the {word}!",
                "colourpop": f"Pop the {word} balloon!",
                "paint": f"Colour the {others[0] if others else word} just like the picture!",
                "colouring": f"Colour the {others[0] if others else word} with your favourite colours!",
            }.get(game, "Read the word, and tap its picture."))
            out.append(word)
            out.append(GAME_NAMES[game])
            if game == "build":
                out += [c for c in word if c.isalpha()]
            if game == "train":
                out += word.split()
            if game in ("letter", "letterpop"):
                out.append(next(c for c in word if c.isalpha()).lower())
            if game == "missing":
                gap = next((i for i, c in enumerate(word) if i > 0 and c.lower() in "aeiou"), min(1, len(word) - 1))
                out.append(word[gap].lower())
            if game == "rhyme":
                out.append(picture)
            if game in ("pop", "picpop", "letter", "rhyme", "find", "fish", "peek", "letterpop", "feedpic", "missing", "memory", "colourpop"):
                out += [o.split("~")[-1].strip() for o in others]
    out += [row[1] for row in rows(f"{ASSETS}/cheers.txt")]
    # The story books: what each page asks the child to do, the questions at the end, the
    # numbers said while counting, and the award
    for path in sorted(glob.glob(f"{ASSETS}/book/*.txt")):
        for row in rows(path):
            key, _, first = row[0].partition(":")
            if key.strip() in ("act", "find", "count", "pick", "quiz"):
                out.append(first.strip())
    out += ["one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "Well done, reader!", "Yum yum!"]
    # The Numbers tab and the colour games of every story, rhyme and Play
    out += numbers_colours.lines()
    return list(dict.fromkeys(out))


def save(samples, name):
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "clip.wav")
        sf.write(wav, samples, RATE)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-ac", "1",
                        "-c:a", "libvorbis", "-q:a", "3", f"{OUT}/{name}.ogg"], check=True)


def sounds():
    t = np.arange(int(0.18 * RATE)) / RATE
    sweep = np.sin(2 * np.pi * np.cumsum(900 * np.exp(-t / 0.05) + 180) / RATE) * np.exp(-t / 0.04)
    pop = noise(0.18, 0.02, 300, 6000, 3) * 0.7 + sweep.astype(np.float32) * 0.5
    save(pop / np.max(np.abs(pop)) * 0.8, "pop")
    chime = np.zeros(int(1.0 * RATE), np.float32)
    for i, f in enumerate((783.99, 1046.5, 1318.5)):
        part = tone(f, 1.0 - i * 0.08, 0.3)
        chime[int(i * 0.08 * RATE):int(i * 0.08 * RATE) + len(part)] += part * 0.5
    save(chime / np.max(np.abs(chime)) * 0.7, "chime")
    t = np.arange(int(0.35 * RATE)) / RATE
    boop = np.sin(2 * np.pi * np.cumsum(330 - 120 * t / 0.35) / RATE) * np.minimum(1, t / 0.01) * np.exp(-t / 0.15)
    save(boop.astype(np.float32) * 0.6, "boop")


def main():
    os.makedirs(OUT, exist_ok=True)
    kokoro = Kokoro(os.path.join(sys.argv[1], "kokoro-v1.0.onnx"), os.path.join(sys.argv[1], "voices-v1.0.bin"))
    for words in texts():
        name = slug(words)
        if os.path.exists(f"{OUT}/{name}.ogg"):
            continue
        # A letter on its own is said by its name ("bee"), not as a sound
        said = words.upper() + "." if len(words) == 1 else words
        samples, rate = kokoro.create(said, voice=GAME_VOICE, speed=0.92, lang="en-us")
        samples = trim(samples.astype(np.float32))
        samples = np.concatenate([np.zeros(int(0.05 * RATE), np.float32), samples, np.zeros(int(0.15 * RATE), np.float32)])
        save(samples / (np.max(np.abs(samples)) or 1) * 0.89, name)
        print(name)
    sounds()


if __name__ == "__main__":
    main()
