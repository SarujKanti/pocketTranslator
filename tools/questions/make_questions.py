#!/usr/bin/env python3
"""
Builds and grows Wordbloom's question file on GitHub Pages (the gh-pages branch, folder questions/).

The app takes its Numbers, Play and Quiz questions only from these files, saved on the phone once a
day. Each run keeps every question already there and adds new ones it has never written before, so
a child who finishes a set comes back to new questions.

Usage: make_questions.py <app assets folder> <questions folder> [--per-day N]
  First run: the app's own questions are written as the start of each file.
  Every run: new English questions are added, for each class, from the word and number banks here.
  Hindi and Telugu files are the app's own questions (no new ones are made for them yet).
Every file ends up listed in questions/index.txt with today's date, which the app reads first.
"""
import datetime
import hashlib
import os
import random
import sys

LEVELS = ["nursery", "lkg", "ukg"]
LANGS = ["en", "hi", "te"]
CAP = 2400  # most questions kept in one file

# ---- Words with their pictures, by kind -------------------------------------------------------
W = {
    "animal": [("cat", "🐱"), ("dog", "🐶"), ("cow", "🐮"), ("pig", "🐷"), ("hen", "🐔"), ("duck", "🦆"),
               ("sheep", "🐑"), ("horse", "🐴"), ("lion", "🦁"), ("tiger", "🐯"), ("monkey", "🐵"),
               ("elephant", "🐘"), ("rabbit", "🐰"), ("frog", "🐸"), ("fish", "🐟"), ("bird", "🐦"),
               ("owl", "🦉"), ("bear", "🐻"), ("fox", "🦊"), ("goat", "🐐"), ("camel", "🐫"),
               ("zebra", "🦓"), ("giraffe", "🦒"), ("turtle", "🐢"), ("snake", "🐍"), ("bee", "🐝"),
               ("ant", "🐜"), ("butterfly", "🦋"), ("parrot", "🦜"), ("peacock", "🦚"), ("mouse", "🐭"),
               ("crab", "🦀"), ("whale", "🐳"), ("snail", "🐌"), ("penguin", "🐧")],
    "fruit": [("apple", "🍎"), ("banana", "🍌"), ("grapes", "🍇"), ("mango", "🥭"), ("orange", "🍊"),
              ("lemon", "🍋"), ("cherry", "🍒"), ("pear", "🍐"), ("pineapple", "🍍"), ("watermelon", "🍉"),
              ("strawberry", "🍓"), ("coconut", "🥥"), ("kiwi", "🥝"), ("peach", "🍑")],
    "vegetable": [("carrot", "🥕"), ("potato", "🥔"), ("tomato", "🍅"), ("onion", "🧅"), ("corn", "🌽"),
                  ("brinjal", "🍆"), ("broccoli", "🥦"), ("cucumber", "🥒"), ("garlic", "🧄"), ("pepper", "🫑")],
    "vehicle": [("car", "🚗"), ("bus", "🚌"), ("train", "🚂"), ("plane", "✈️"), ("boat", "⛵"), ("bike", "🚲"),
                ("truck", "🚚"), ("ship", "🚢"), ("tractor", "🚜"), ("rocket", "🚀"), ("van", "🚐"),
                ("scooter", "🛵"), ("helicopter", "🚁")],
    "thing": [("ball", "⚽"), ("cup", "🥤"), ("hat", "🎩"), ("shoe", "👟"), ("book", "📖"), ("bed", "🛏️"),
              ("chair", "🪑"), ("door", "🚪"), ("key", "🔑"), ("clock", "⏰"), ("bell", "🔔"), ("kite", "🪁"),
              ("drum", "🥁"), ("box", "📦"), ("pen", "🖊️"), ("umbrella", "☂️"), ("bag", "🎒"), ("sock", "🧦"),
              ("lamp", "💡"), ("gift", "🎁"), ("spoon", "🥄"), ("cake", "🎂"), ("egg", "🥚"), ("milk", "🥛"),
              ("bread", "🍞"), ("sun", "☀️"), ("moon", "🌙"), ("star", "⭐"), ("tree", "🌳"), ("flower", "🌸"),
              ("cloud", "☁️"), ("house", "🏠"), ("leaf", "🍃"), ("rain", "🌧️"), ("fire", "🔥")],
}
PICTURE = {w: e for kind in W.values() for (w, e) in kind}
KIND_OF = {w: k for k, kind in W.items() for (w, _) in kind}
KIND_NAME = {"animal": "an animal", "fruit": "a fruit", "vegetable": "a vegetable", "vehicle": "a vehicle"}
SOUNDS = {"cow": "moo", "dog": "woof", "cat": "meow", "duck": "quack", "sheep": "baa", "hen": "cluck",
          "lion": "roar", "pig": "oink", "horse": "neigh", "owl": "hoot", "bee": "buzz", "frog": "croak",
          "snake": "hiss", "mouse": "squeak"}
LEGS = {"hen": 2, "duck": 2, "bird": 2, "owl": 2, "parrot": 2, "peacock": 2, "penguin": 2,
        "cow": 4, "dog": 4, "cat": 4, "pig": 4, "sheep": 4, "horse": 4, "lion": 4, "tiger": 4, "elephant": 4,
        "rabbit": 4, "goat": 4, "camel": 4, "zebra": 4, "giraffe": 4, "bear": 4, "fox": 4, "mouse": 4,
        "ant": 6, "bee": 6, "butterfly": 6, "crab": 10, "snake": 0, "fish": 0, "whale": 0, "snail": 0}
HOMES = {"fish": "water", "whale": "water", "crab": "water", "bird": "nest", "owl": "nest", "parrot": "nest",
         "lion": "den", "fox": "den", "bear": "den", "bee": "hive", "rabbit": "burrow", "mouse": "hole",
         "cow": "shed", "horse": "stable", "dog": "kennel", "hen": "coop", "ant": "anthill", "spider": "web"}
HOME_PICTURE = {"water": "🌊", "nest": "🪺", "den": "🪨", "hive": "🍯", "burrow": "🕳️", "hole": "🕳️",
                "shed": "🏚️", "stable": "🏚️", "kennel": "🏠", "coop": "🏡", "anthill": "⛰️", "web": "🕸️"}
COLOURS = [("red", "🔴"), ("blue", "🔵"), ("green", "🟢"), ("yellow", "🟡"), ("orange", "🟠"),
           ("purple", "🟣"), ("black", "⚫"), ("white", "⚪"), ("brown", "🟤")]
COLOUR_OF = {"apple": "red", "banana": "yellow", "grapes": "purple", "orange": "orange", "lemon": "yellow",
             "cherry": "red", "carrot": "orange", "tomato": "red", "broccoli": "green", "cucumber": "green",
             "leaf": "green", "sun": "yellow", "milk": "white", "cloud": "white", "frog": "green",
             "strawberry": "red", "corn": "yellow", "brinjal": "purple", "watermelon": "green", "coconut": "brown",
             "bear": "brown", "crow": "black"}
SHAPES = [("circle", "⚪"), ("square", "🟥"), ("triangle", "🔺"), ("star", "⭐"), ("heart", "❤️"), ("diamond", "🔷")]
RHYMES = [["cat", "hat", "bat", "mat"], ["dog", "frog", "log"], ["sun", "bun", "run"], ["star", "car", "jar"],
          ["bee", "tree", "key"], ["cake", "lake", "snake"], ["bear", "pear", "chair"], ["moon", "spoon"],
          ["goat", "boat", "coat"], ["fox", "box", "socks"], ["bell", "shell"], ["mouse", "house"],
          ["fish", "dish"], ["bed", "red"], ["kite", "white"], ["ring", "king", "swing"], ["pen", "hen", "ten"],
          ["rain", "train", "plane"], ["duck", "truck"], ["cow", "bow"]]
RHYME_PICTURE = dict(PICTURE, bat="🦇", mat="🧶", bun="🍞", run="🏃", jar="🫙", lake="🏞️", coat="🧥",
                     shell="🐚", dish="🍽️", red="🔴", white="⚪", ring="💍", king="🤴", swing="🛝",
                     ten="🔟", bow="🎀", log="🪵", socks="🧦", spoon="🥄")
OPPOSITES = [("big", "small"), ("hot", "cold"), ("up", "down"), ("day", "night"), ("fast", "slow"),
             ("happy", "sad"), ("tall", "short"), ("open", "closed"), ("wet", "dry"), ("old", "new"),
             ("full", "empty"), ("in", "out"), ("loud", "quiet"), ("hard", "soft"), ("light", "heavy")]
DAYS = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"]
MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September",
          "October", "November", "December"]
CVC = [("cat", "🐱"), ("dog", "🐶"), ("pig", "🐷"), ("hen", "🐔"), ("sun", "☀️"), ("bus", "🚌"), ("bed", "🛏️"),
       ("box", "📦"), ("pen", "🖊️"), ("cup", "🥤"), ("hat", "🎩"), ("fox", "🦊"), ("bag", "🎒"), ("van", "🚐"),
       ("map", "🗺️"), ("net", "🥅"), ("log", "🪵"), ("jam", "🍯"), ("web", "🕸️"), ("bat", "🦇"), ("ant", "🐜"),
       ("egg", "🥚"), ("owl", "🦉"), ("cow", "🐮"), ("key", "🔑"), ("bee", "🐝"), ("car", "🚗"), ("mug", "☕"),
       ("rat", "🐀"), ("leg", "🦵"), ("lip", "👄"), ("toy", "🧸"), ("zip", "🤐"), ("fan", "🪭"), ("pot", "🍲")]
LONGER = [("frog", "🐸"), ("star", "⭐"), ("fish", "🐟"), ("duck", "🦆"), ("cake", "🎂"), ("ship", "🚢"),
          ("tree", "🌳"), ("drum", "🥁"), ("kite", "🪁"), ("milk", "🥛"), ("lamp", "💡"), ("bell", "🔔"),
          ("moon", "🌙"), ("goat", "🐐"), ("boat", "⛵"), ("crab", "🦀"), ("lion", "🦁"), ("bird", "🐦"),
          ("snail", "🐌"), ("chair", "🪑"), ("train", "🚂"), ("clock", "⏰"), ("plane", "✈️"), ("snake", "🐍"),
          ("tiger", "🐯"), ("zebra", "🦓"), ("horse", "🐴"), ("mango", "🥭"), ("lemon", "🍋"), ("truck", "🚚")]
SIGHT = ["the", "and", "is", "can", "see", "my", "we", "go", "up", "to", "it", "in", "on", "at", "you", "me",
         "he", "she", "big", "little", "look", "come", "play", "run", "said", "here", "was", "for", "are", "like"]
SIGHT_LOOKALIKE = {"the": ["then", "they", "tie"], "and": ["an", "ant", "hand"], "is": ["it", "in", "if"],
                   "can": ["cat", "car", "man"], "see": ["sea", "she", "bee"], "my": ["me", "by", "may"],
                   "we": ["me", "he", "wet"], "go": ["so", "no", "got"], "up": ["us", "cup", "pup"],
                   "to": ["too", "two", "so"], "it": ["is", "in", "at"], "in": ["on", "is", "it"],
                   "on": ["in", "no", "one"], "at": ["it", "as", "an"], "you": ["your", "yes", "yo-yo"],
                   "me": ["my", "we", "be"], "he": ["she", "we", "her"], "she": ["he", "see", "shoe"],
                   "big": ["bag", "dig", "pig"], "little": ["litter", "title", "kettle"],
                   "look": ["book", "cook", "lock"], "come": ["came", "some", "comb"], "play": ["pay", "plate", "clay"],
                   "run": ["sun", "ran", "rub"], "said": ["sad", "sand", "side"], "here": ["hare", "her", "there"],
                   "was": ["saw", "wash", "has"], "for": ["far", "fur", "four"], "are": ["art", "car", "arm"],
                   "like": ["lake", "bike", "lime"]}
PHRASE_ADJ = [("a red", ["apple", "car", "ball", "hat", "flower"]), ("a big", ["tree", "ship", "cake", "house", "elephant"]),
              ("a little", ["mouse", "ant", "bird", "fish", "duck"]), ("a yellow", ["banana", "sun", "lemon", "corn", "star"]),
              ("a green", ["leaf", "frog", "tree", "pepper", "turtle"]), ("a happy", ["dog", "cat", "monkey", "bear", "rabbit"])]


def say_number(n):
    ones = ["zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
            "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"]
    tens = ["", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"]
    if n < 20:
        return ones[n]
    if n == 100:
        return "one hundred"
    if n % 10 == 0:
        return tens[n // 10]
    return tens[n // 10] + "-" + ones[n % 10]


def plural_number(n):
    return {1: "ones", 2: "twos", 3: "threes", 4: "fours", 5: "fives", 6: "sixes", 7: "sevens", 8: "eights",
            9: "nines", 10: "tens"}.get(n, say_number(n) + "s")


def plural(w):
    if w in ("fish", "sheep", "grapes", "corn", "milk", "bread", "rain", "fire"):
        return w
    if w.endswith(("s", "x", "ch", "sh")) or w in ("tomato", "potato", "mango"):
        return w + "es"
    if w.endswith("y") and w[-2:-1] not in "aeiou":
        return w[:-1] + "ies"
    return w + "s"


def cap(s):
    return s[:1].upper() + s[1:]


def ans(picture, word, said=None):
    return f"{picture} ~ {word}" + (f" ~ {said}" if said and said != word else "")


def others(rng, pool, right, k=2):
    rest = [p for p in pool if p[0] != right]
    return rng.sample(rest, k)


# ---- Quiz: one question a line, "question | picture | right answer | two wrong answers" ----------
def quiz_round(level, rng):
    animals, fruits, things = W["animal"], W["fruit"], W["thing"]
    everything = [p for kind in W.values() for p in kind]
    kinds = {
        "nursery": ["which", "which", "colour", "sound", "count", "kind", "shape", "colour_of"],
        "lkg": ["starts", "starts", "sound", "kind", "legs", "home", "after_letter", "colour_of", "count", "bigger"],
        "ukg": ["rhyme", "rhyme", "not_kind", "opposite", "day", "month", "legs", "home", "starts", "plural", "add"],
    }[level]
    kind = rng.choice(kinds)
    if kind == "which":
        right = rng.choice(everything)
        o = others(rng, everything, right[0])
        return f"Which one is the {right[0]}? | | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "colour":
        right = rng.choice(COLOURS)
        o = others(rng, COLOURS, right[0])
        return f"Which one is {right[0]}? | | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "sound":
        a = rng.choice(list(SOUNDS))
        o = rng.sample([x for x in SOUNDS if x != a], 2)
        return f"Which animal says {SOUNDS[a]}? | | {ans(PICTURE[a], a)} | {ans(PICTURE[o[0]], o[0])} | {ans(PICTURE[o[1]], o[1])}"
    if kind == "count":
        thing = rng.choice([p for p in fruits + things[:12] if p[0] not in ("milk", "bread", "rain", "fire")])
        n = rng.randint(1, 5 if level == "nursery" else 9)
        wrong = rng.sample([x for x in range(1, 10) if x != n and abs(x - n) <= 3], 2)
        return f"How many {plural(thing[0])}? | {thing[1] * n} | {n} ~ {say_number(n)} | {wrong[0]} ~ {say_number(wrong[0])} | {wrong[1]} ~ {say_number(wrong[1])}"
    if kind == "kind":
        k = rng.choice(["animal", "fruit", "vegetable", "vehicle"])
        right = rng.choice(W[k])
        o = rng.sample([p for kk, v in W.items() if kk != k for p in v], 2)
        return f"Which one is {KIND_NAME[k]}? | | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "not_kind":
        k = rng.choice(["animal", "fruit", "vegetable", "vehicle"])
        odd = rng.choice([p for kk, v in W.items() if kk != k for p in v])
        same = rng.sample(W[k], 2)
        return f"Which one is not {KIND_NAME[k]}? | | {ans(odd[1], odd[0])} | {ans(same[0][1], same[0][0])} | {ans(same[1][1], same[1][0])}"
    if kind == "shape":
        right = rng.choice(SHAPES)
        o = others(rng, SHAPES, right[0])
        return f"Which shape is a {right[0]}? | | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "colour_of":
        w = rng.choice(list(COLOUR_OF))
        if w not in PICTURE:
            return None
        c = COLOUR_OF[w]
        right = next(p for p in COLOURS if p[0] == c)
        o = others(rng, COLOURS, c)
        return f"What colour is a {w}? | {PICTURE[w]} | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "starts":
        right = rng.choice(everything)
        letter = right[0][0]
        o = rng.sample([p for p in everything if p[0][0] != letter], 2)
        return f"Which word starts with {letter.upper()}? | {letter.upper()} | {ans(right[1], right[0])} | {ans(o[0][1], o[0][0])} | {ans(o[1][1], o[1][0])}"
    if kind == "legs":
        a = rng.choice([x for x in LEGS if x in PICTURE])
        n = LEGS[a]
        wrong = rng.sample([x for x in [0, 2, 4, 6, 8, 10] if x != n], 2)
        return f"How many legs does a {a} have? | {PICTURE[a]} | {n} ~ {say_number(n)} | {wrong[0]} ~ {say_number(wrong[0])} | {wrong[1]} ~ {say_number(wrong[1])}"
    if kind == "home":
        a = rng.choice([x for x in HOMES if x in PICTURE])
        h = HOMES[a]
        o = rng.sample([x for x in set(HOMES.values()) if x != h], 2)
        return f"Where does a {a} live? | {PICTURE[a]} | {ans(HOME_PICTURE[h], h)} | {ans(HOME_PICTURE[o[0]], o[0])} | {ans(HOME_PICTURE[o[1]], o[1])}"
    if kind == "after_letter":
        i = rng.randint(0, 24)
        letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        right = letters[i + 1]
        wrong = rng.sample([c for c in letters if c not in (right, letters[i])], 2)
        return f"Which letter comes after {letters[i]}? | {letters[i]} | {right} ~ {right} | {wrong[0]} ~ {wrong[0]} | {wrong[1]} ~ {wrong[1]}"
    if kind == "bigger":
        pairs = [("elephant", "mouse"), ("whale", "fish"), ("giraffe", "rabbit"), ("bus", "bike"), ("tree", "flower"),
                 ("horse", "cat"), ("ship", "boat"), ("camel", "hen"), ("bear", "bee"), ("truck", "car")]
        a, b = rng.choice(pairs)
        c = rng.choice([p for p in everything if p[0] not in (a, b) and KIND_OF.get(p[0]) in ("fruit", "thing")][:20])
        return f"Which one is the biggest? | | {ans(PICTURE[a], a)} | {ans(PICTURE[b], b)} | {ans(c[1], c[0])}"
    if kind == "rhyme":
        group = rng.choice([g for g in RHYMES if all(x in RHYME_PICTURE for x in g)])
        a, b = rng.sample(group, 2)
        o = rng.sample([x for x in RHYME_PICTURE if x not in group and len(x) <= 6], 2)
        return f"Which word rhymes with {a}? | {RHYME_PICTURE[a]} | {ans(RHYME_PICTURE[b], b)} | {ans(RHYME_PICTURE[o[0]], o[0])} | {ans(RHYME_PICTURE[o[1]], o[1])}"
    if kind == "opposite":
        a, b = rng.choice(OPPOSITES)
        if rng.random() < 0.5:
            a, b = b, a
        o = rng.sample([w for p in OPPOSITES for w in p if w not in (a, b)], 2)
        return f"What is the opposite of {a}? | | 🔁 ~ {b} | 🔁 ~ {o[0]} | 🔁 ~ {o[1]}"
    if kind == "day":
        i = rng.randint(0, 6)
        right = DAYS[(i + 1) % 7]
        o = rng.sample([d for d in DAYS if d not in (right, DAYS[i])], 2)
        return f"Which day comes after {DAYS[i]}? | 📅 | 📅 ~ {right} | 📅 ~ {o[0]} | 📅 ~ {o[1]}"
    if kind == "month":
        i = rng.randint(0, 11)
        right = MONTHS[(i + 1) % 12]
        o = rng.sample([m for m in MONTHS if m not in (right, MONTHS[i])], 2)
        return f"Which month comes after {MONTHS[i]}? | 🗓️ | 🗓️ ~ {right} | 🗓️ ~ {o[0]} | 🗓️ ~ {o[1]}"
    if kind == "plural":
        w = rng.choice(["cat", "dog", "book", "ball", "tree", "star", "car", "hat", "cup", "egg", "pen", "bag"])
        return f"One {w}, two …? | {PICTURE.get(w, '')} | ✌️ ~ {w}s | ✌️ ~ {w}es | ✌️ ~ {w}"
    if kind == "add":
        a, b = rng.randint(1, 5), rng.randint(1, 5)
        n = a + b
        wrong = rng.sample([x for x in range(2, 11) if x != n], 2)
        return f"{say_number(a).capitalize()} and {say_number(b)} make? | {a} + {b} | {n} ~ {say_number(n)} | {wrong[0]} ~ {say_number(wrong[0])} | {wrong[1]} ~ {say_number(wrong[1])}"
    return None


def quiz_key(row):
    cells = [c.strip() for c in row.split("|")]
    return cells[0] + "|" + (cells[2] if len(cells) > 2 else "")


# ---- Play: one round a line, "game | word | picture | others" -----------------------------------
def play_round(level, rng):
    everything = [p for k in ("animal", "fruit", "vegetable", "vehicle", "thing") for p in W[k]]
    if level == "nursery":
        game = rng.choice(["find", "picpop"])
        right = rng.choice(everything)
        o = others(rng, everything, right[0])
        return f"{game} | {right[0]} | {right[1]} | {o[0][1]} ~ {o[0][0]}, {o[1][1]} ~ {o[1][0]}"
    if level == "lkg":
        game = rng.choice(["letter", "letter", "build", "read"])
        right = rng.choice(CVC)
        if game == "letter":
            first = right[0][0]
            wrong = rng.sample([c for c in "bcdfghjklmnprstvwz" if c != first], 2)
            return f"letter | {right[0]} | {right[1]} | {wrong[0]}, {wrong[1]}"
        if game == "build":
            return f"build | {right[0]} | {right[1]} |"
        o = rng.sample([p for p in CVC if p[0] != right[0]], 2)
        return f"read | {right[0]} | {right[1]} | {o[0][1]}, {o[1][1]}"
    game = rng.choice(["fish", "build", "read", "rhyme"])
    if game == "fish":
        w = rng.choice(SIGHT)
        o = rng.sample(SIGHT_LOOKALIKE.get(w, [x for x in SIGHT if x != w]), 3)
        return f"fish | {w} | | {', '.join(o)}"
    if game == "build":
        right = rng.choice(LONGER)
        return f"build | {right[0]} | {right[1]} |"
    if game == "read":
        adj, nouns = rng.choice(PHRASE_ADJ)
        noun = rng.choice([n for n in nouns if n in PICTURE])
        wrong = rng.sample([e for w, e in PICTURE.items() if w != noun], 2)
        return f"read | {adj} {noun} | {PICTURE[noun]} | {wrong[0]}, {wrong[1]}"
    group = rng.choice(RHYMES)
    a, b = rng.sample(group, 2)
    o = rng.sample([x for x in RHYME_PICTURE if x not in group and len(x) <= 5], 3)
    return f"rhyme | {b} | {a} | {', '.join(o)}"


def play_key(row):
    cells = [c.strip() for c in row.split("|")]
    return cells[0] + "|" + (cells[1] if len(cells) > 1 else "")


# ---- Numbers: the rounds of the Numbers tab (the same games as NumberGames.kt) ------------------
THINGS = [("🍎", "apple", "apples"), ("⭐", "star", "stars"), ("🎈", "balloon", "balloons"), ("🐟", "fish", "fish"),
          ("🌸", "flower", "flowers"), ("🐥", "chick", "chicks"), ("🚗", "car", "cars"), ("🍌", "banana", "bananas"),
          ("🐞", "ladybird", "ladybirds"), ("🍪", "cookie", "cookies")]
NUMBER_GAMES = {"nursery": ["count", "find", "more"], "lkg": ["count", "next", "more", "add", "names"],
                "ukg": ["next", "add", "take", "sign", "tables", "names"]}
SEP, LIST = "\t", "¦"


def choices(right, lo, hi, count, rng):
    near = [x for x in range(right - 3, right + 4) if lo <= x <= hi and x != right]
    rng.shuffle(near)
    far = [x for x in range(lo, hi + 1) if x != right and x not in near]
    rng.shuffle(far)
    out = [right] + (near + far)[:count - 1]
    rng.shuffle(out)
    return out


def number_row(game, prompt, answers, right, said, after, thing=None, groups=(), sum_="", tap=False,
               groups_are_answers=False, take_away=0, train=()):
    cells = [game, prompt, LIST.join(answers), str(right), LIST.join(said), after,
             LIST.join(thing) if thing else "", LIST.join(str(g) for g in groups), sum_,
             "1" if tap else "0", "1" if groups_are_answers else "0", str(take_away), LIST.join(train)]
    return SEP.join(cells)


def number_round(level, game, step, rng):
    sn = say_number
    if game == "count":
        most = {"nursery": 5 if step < 3 else 10, "lkg": 10 if step < 3 else 20}.get(level, 20)
        n = rng.randint(8 if most > 10 else 1, most)
        t = rng.choice(THINGS)
        opts = choices(n, 1, most, 3, rng)
        return number_row("count", f"Count the {t[2]}. How many are there?", [str(x) for x in opts], opts.index(n), [sn(x) for x in opts],
                          f"{cap(sn(n))} {t[1] if n == 1 else t[2]}!", thing=t, groups=[n], tap=True)
    if game == "find":
        top = {"nursery": 10, "lkg": 20}.get(level, 100)
        n = rng.randint(1, top)
        opts = choices(n, 1, top, 4, rng)
        if top <= 10 and rng.random() < 0.85:
            # Match the number to a group of things: many more fresh questions, and the child counts
            t = rng.choice(THINGS)
            return number_row("find", f"Count the {t[2]}. Find the number that says how many!", [str(x) for x in opts], opts.index(n),
                              [sn(x) for x in opts], f"{cap(sn(n))} {t[1] if n == 1 else t[2]}!", thing=t, groups=[n])
        return number_row("find", f"Can you find number {sn(n)}? Tap it!", [str(x) for x in opts], opts.index(n), [sn(x) for x in opts], f"{cap(sn(n))}!")
    if game == "more":
        most = 5 if level == "nursery" else 10
        a = rng.randint(1, most)
        b = rng.randint(1, most)
        while a == b:
            b = rng.randint(1, most)
        if level == "nursery" and step < 3:
            a, b = rng.randint(1, 2), rng.randint(4, 5)
            if rng.random() < 0.5:
                a, b = b, a
        t = rng.choice(THINGS)
        ask_more = level == "nursery" or rng.random() < 0.5
        right = 0 if ask_more == (a > b) else 1
        word = "more" if ask_more else "fewer"
        winner = a if right == 0 else b
        return number_row("more", f"Which group has {word} {t[2]}? Tap it!", [str(a), str(b)], right, [sn(a), sn(b)],
                          f"Yes! {cap(sn(winner))} is {word}.", thing=t, groups=[a, b], groups_are_answers=True)
    if game == "next":
        top = 20 if level == "lkg" else 100
        kind = ["after", "before", "between"][step % 3]
        n = rng.randint(2, top - 1)
        row = {"after": [n - 1, n, n + 1, n + 2], "before": [n, n + 1, n + 2, n + 3], "between": [n - 1, n, n + 1]}[kind]
        row = [x for x in row if 1 <= x <= top]
        gap = min({"after": 2, "before": 0, "between": 1}[kind], len(row) - 1)
        if kind == "after" and gap < 1:
            return None
        right = row[gap]
        if kind == "after":
            prompt = f"Which number comes after {sn(row[gap - 1])}?"
        elif kind == "before":
            if len(row) < 2:
                return None
            prompt = f"Which number comes before {sn(row[1])}?"
        else:
            if len(row) < 3:
                return None
            prompt = f"Which number sits between {sn(row[0])} and {sn(row[2])}?"
        opts = choices(right, 1, top, 3, rng)
        return number_row("next", prompt, [str(x) for x in opts], opts.index(right), [sn(x) for x in opts], f"{cap(sn(right))}!",
                          train=["?" if i == gap else str(v) for i, v in enumerate(row)])
    if game == "add":
        most = (5 if step < 3 else 9) if level == "lkg" else 10
        total = rng.randint(2, most)
        a = rng.randint(1, total - 1)
        b = total - a
        t = rng.choice(THINGS)
        opts = choices(total, 1, most + 2, 3, rng)
        return number_row("add", f"{cap(sn(a))} {t[1] if a == 1 else t[2]} and {sn(b)} more. How many {t[2]} in all?", [str(x) for x in opts], opts.index(total), [sn(x) for x in opts],
                          f"{cap(sn(a))} plus {sn(b)} is {sn(total)}!", thing=t, groups=[a, b], sum_=f"{a} + {b} = ?")
    if game == "take":
        most = 6 if step < 3 else 10
        start = rng.randint(2, most)
        gone = rng.randint(1, start - 1)
        left = start - gone
        t = rng.choice(THINGS)
        opts = choices(left, 0, most, 3, rng)
        return number_row("take", f"There were {sn(start)} {t[2]}. {cap(sn(gone))} went away. How many are left?", [str(x) for x in opts], opts.index(left), [sn(x) for x in opts],
                          f"{cap(sn(start))} take away {sn(gone)} is {sn(left)}!", thing=t, groups=[start],
                          sum_=f"{start} − {gone} = ?", take_away=gone)
    if game == "sign":
        a = rng.randint(1, 20)
        b = a if rng.randint(0, 4) == 0 else rng.randint(1, 20)
        signs = [">", "<", "="]
        right = ">" if a > b else "<" if a < b else "="
        said = ["is bigger than", "is smaller than", "is equal to"]
        return number_row("sign", f"Is {sn(a)} bigger than, smaller than, or the same as {sn(b)}?", signs, signs.index(right), said,
                          f"{cap(sn(a))} {said[signs.index(right)]} {sn(b)}!", sum_=f"{a}  ?  {b}")
    if game == "tables":
        table = rng.choice([2, 3, 4, 5])
        times = rng.randint(1, 10)
        total = table * times
        same = [x * table for x in range(1, 11) if x * table != total]
        opts = [total] + rng.sample(same, 2)
        rng.shuffle(opts)
        t = rng.choice(THINGS)
        line = f"{cap(sn(times))} {plural_number(table) if times > 1 else sn(table)} {'is' if times == 1 else 'are'} {sn(total)}."
        return number_row("tables", f"{cap(sn(times))} {'group' if times == 1 else 'groups'} of {sn(table)} {t[2]}. How many {t[2]}?",
                          [str(x) for x in opts], opts.index(total),
                          [sn(x) for x in opts], line, thing=t, groups=[table] * times, sum_=f"{times} × {table} = ?")
    if game == "names":
        top = 10 if level == "lkg" else 20
        n = rng.randint(1, top)
        opts = choices(n, 1, top, 3, rng)
        if n <= 10 and rng.random() < 0.6:
            t = rng.choice(THINGS)
            return number_row("names", f"Count the {t[2]}. Which word says how many?", [sn(x) for x in opts], opts.index(n),
                              [sn(x) for x in opts], f"{cap(sn(n))} {t[1] if n == 1 else t[2]}!", thing=t, groups=[n])
        if rng.random() < 0.5:
            return number_row("names", f"Which word says the number {n}?", [sn(x) for x in opts], opts.index(n), [sn(x) for x in opts],
                              f"{cap(sn(n))}!", sum_=str(n))
        return number_row("names", f"Tap the number {sn(n)}.", [str(x) for x in opts], opts.index(n), [sn(x) for x in opts],
                          f"{cap(sn(n))}!", sum_=sn(n))
    return None


def number_key(row):
    c = row.split(SEP)
    # The same as NumberGames.key: game, prompt, sum, train, groups
    return "|".join([c[0], c[1], c[8], c[12], c[7]])


# ---- Files -------------------------------------------------------------------------------------
def read_rows(path):
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as f:
        return [l.rstrip("\n") for l in f if l.strip() and not l.startswith("#")]


def write_rows(path, header, rows):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(header + "\n")
        f.write("\n".join(rows[-CAP:]) + "\n")


def grow(path, header, seed, make, key, wanted, rng):
    rows = read_rows(path) or list(seed)
    keys = {key(r) for r in rows}
    added, tries = 0, 0
    while added < wanted and tries < wanted * 60:
        tries += 1
        row = make(rng)
        if not row or key(row) in keys:
            continue
        keys.add(key(row))
        rows.append(row)
        added += 1
    write_rows(path, header, rows)
    return added


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(2)
    assets, out = sys.argv[1], sys.argv[2]
    per_day = int(sys.argv[sys.argv.index("--per-day") + 1]) if "--per-day" in sys.argv else 12
    today = datetime.date.today().isoformat()
    rng = random.Random()
    made = {}
    for lang in LANGS:
        for level in LEVELS:
            for subject in ("quiz", "play"):
                seed = read_rows(os.path.join(assets, "read", lang, subject, f"{level}.txt"))
                path = os.path.join(out, lang, f"{subject}_{level}.txt")
                header = f"# Wordbloom {subject} questions, {lang}, {level}. Updated {today}. Same lines as the app's own files."
                if lang != "en":
                    made[path] = grow(path, header, seed, lambda r: None, quiz_key if subject == "quiz" else play_key, 0, rng)
                    continue
                if subject == "quiz":
                    made[path] = grow(path, header, seed, lambda r, lv=level: quiz_round(lv, r), quiz_key, per_day, rng)
                else:
                    made[path] = grow(path, header, seed, lambda r, lv=level: play_round(lv, r), play_key, per_day, rng)
    for level, games in NUMBER_GAMES.items():
        for game in games:
            path = os.path.join(out, "numbers", f"{level}_{game}.txt")
            header = (f"# Wordbloom Numbers rounds, {level}, {game}. Updated {today}. One round a line, cells split by tabs: "
                      "game, prompt, answers, right, said, after, thing, groups, sum, tap, groups are answers, take away, train")
            existing = read_rows(path)
            # Six steps of difficulty, as the app plays them
            count = per_day * 3 if existing else 180
            made[path] = grow(path, header, [], lambda r, lv=level, g=game: number_round(lv, g, r.randint(0, 5), r),
                              number_key, count, rng)
    # The list the app reads first: every file, with the day it last changed
    index_lines = []
    for root, _, files in os.walk(out):
        for name in sorted(files):
            if name == "index.txt":
                continue
            rel = os.path.relpath(os.path.join(root, name), out).replace(os.sep, "/")
            # The day and a short fingerprint of the file, so a phone fetches it again whenever it changed
            with open(os.path.join(root, name), "rb") as fh:
                mark = hashlib.sha1(fh.read()).hexdigest()[:10]
            index_lines.append(f"{rel}\t{today}-{mark}")
    with open(os.path.join(out, "index.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(sorted(index_lines)) + "\n")
    print("\n".join(f"{os.path.relpath(p, out)}: +{n}" for p, n in sorted(made.items())))


if __name__ == "__main__":
    main()
