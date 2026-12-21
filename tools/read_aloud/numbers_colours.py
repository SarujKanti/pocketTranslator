"""
Every line the Numbers tab and the colour games say, built exactly as the app builds them
(NumberGames.kt, ColourLines.kt), so make_clips.py records each one once in the game voice.

  python tools/read_aloud/numbers_colours.py     prints the lines
"""
import re

ASSETS = "app/src/main/assets/read/en"

ONES = ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"]
TENS = ["", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"]
PLURAL = {1: "ones", 2: "twos", 3: "threes", 4: "fours", 5: "fives", 6: "sixes", 7: "sevens", 8: "eights",
          9: "nines", 10: "tens"}
THINGS = [("apple", "apples"), ("star", "stars"), ("balloon", "balloons"), ("fish", "fish"), ("flower", "flowers"),
          ("chick", "chicks"), ("car", "cars"), ("banana", "bananas"), ("ladybird", "ladybirds"), ("cookie", "cookies")]
TILES = ["Number chart", "Write numbers", "Count with me", "Find the number", "Which has more?", "What comes next?",
         "Let's add", "Take away", "Big or small?", "Tables quiz", "Times tables", "Number names"]
COLOURS = ["red", "orange", "yellow", "green", "blue", "purple", "pink", "brown", "black", "white", "grey"]


def word(n):
    if n < 20:
        return ONES[n]
    if n == 100:
        return "one hundred"
    if n % 10 == 0:
        return TENS[n // 10]
    return TENS[n // 10] + "-" + ONES[n % 10]


def cap(s):
    return s[:1].upper() + s[1:]


def table_line(t, k):
    return f"{cap(word(t))} {PLURAL[k]} {'is' if k == 1 else 'are'} {word(t * k)}."


def number_lines():
    out = list(TILES)
    out += [word(n) for n in range(0, 101)]
    out += [cap(word(n)) + "!" for n in range(0, 101)]
    out.append("Tap each one to count.")
    for one, many in THINGS:
        out.append(f"How many {many}?")
        out.append(f"How many {many} in all?")
        out.append(f"How many {many} are left?")
        for w in ("more", "fewer"):
            out.append(f"Which side has {w} {many}?")
        for n in range(1, 21):
            out.append(f"{cap(word(n))} {one if n == 1 else many}!")
    for n in range(1, 11):
        out.append(f"Find the number {word(n)}!")
        for w in ("more", "fewer"):
            out.append(f"Yes! {cap(word(n))} is {w}.")
    for m in range(1, 101):
        out.append(f"What comes after {word(m)}?")
        out.append(f"What comes before {word(m)}?")
    for k in range(1, 99):
        out.append(f"What comes between {word(k)} and {word(k + 2)}?")
    for total in range(2, 11):
        for a in range(1, total):
            out.append(f"{cap(word(a))} plus {word(total - a)} is {word(total)}!")
            out.append(f"{cap(word(total))} take away {word(a)} is {word(total - a)}!")
    out.append("Which sign goes in the middle?")
    out += ["is bigger than", "is smaller than", "is equal to"]
    for t in (2, 3, 4, 5):
        out.append(f"Table of {word(t)}")
        for k in range(1, 11):
            out.append(f"{cap(word(t))} times {word(k)}?")
            out.append(table_line(t, k))
    for n in range(1, 21):
        out.append(f"Which word says {n}?")
        out.append(f"Which number is {word(n)}?")
    return out


def drawings():
    """Each picture of colour/drawings.txt: what it is called and its main colour."""
    out = {}
    name = None
    for line in open(f"{ASSETS}/colour/drawings.txt", encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("drawing "):
            cells = [c.strip() for c in line[8:].split("|")]
            name = cells[0]
            out[name] = {"thing": cells[1] if len(cells) > 1 else cells[0], "main": None}
            continue
        key = line.split(":", 1)[0].strip()
        if key not in ("ink", "line") and not key.startswith("fixed") and out[name]["main"] is None:
            out[name]["main"] = key
    return out


def free(thing):
    return f"Colour the {thing} with your favourite colours!"


def colour_lines():
    pictures = drawings()
    out = list(COLOURS)
    out += [f"That is {c}. Try again!" for c in COLOURS]
    out += [f"Pop the {c} balloon!" for c in COLOURS]
    out += ["Look at the picture, and try another colour.", "Pick a colour first!", "Colour balloons", "Colour match",
            "Colouring", "What a beautiful picture!"]

    def paint(thing):
        return [f"Colour the {thing} just like the picture!", f"You coloured the {thing} just like the picture!"]

    level = ""
    for line in open(f"{ASSETS}/colour/plan.txt", encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            level = line.strip("[]")
            continue
        cells = [c.strip() for c in line.split("|")]
        picture = pictures[cells[1]]
        colour = cells[2] if len(cells) > 2 and cells[2] not in ("", "-") else picture["main"]
        thing = cells[3] if len(cells) > 3 and cells[3] else picture["thing"]
        if level == "nursery":
            out.append(free(thing))
        else:
            out += paint(thing)
    for level in ("nursery", "lkg", "ukg"):
        for line in open(f"{ASSETS}/play/{level}.txt", encoding="utf-8"):
            cells = [c.strip() for c in line.split("|")]
            thing = cells[3] if len(cells) > 3 and cells[3] else cells[1] if len(cells) > 1 else ""
            if cells[0] == "paint":
                out += paint(thing)
            if cells[0] == "colouring":
                out.append(free(thing))
    return out


def lines():
    return list(dict.fromkeys(number_lines() + colour_lines()))


def slug(words):
    s = words.lower().replace("'", "").replace("’", "")
    return re.sub(r"[^a-z0-9]+", "_", s).strip("_")[:80]


if __name__ == "__main__":
    for line in lines():
        print(line)
