"""
Asks the free story writer (Pollinations, no key) for a few Create my story stories, the same
way the app does, and prints what came back, so its answers can be checked by a person.
The name is never sent: the app asks for a story about HERO.
"""
import random, time, urllib.parse, urllib.request

SYSTEM = ("You write gentle, happy picture-book stories for small children aged 3 to 8. "
          "Use only short, simple words a small child knows. "
          "Never include violence, fighting, weapons, danger, monsters, anything scary or sad, death, injury, "
          "romance, kissing, bad words, food or drink for grown-ups, brands, cartoon or film characters, real people or real places. "
          "The main character is always called HERO: write the word HERO every time you name them. "
          "Write only the story in plain English, with no title, no notes, no lists and no emoji.")
ASKS = [
    ("a gentle superhero story where the hero uses a special power to help friends and neighbours", "boy", "he and him", "can fly high up in the sky like a bird", 3),
    ("a warm story about the hero and a lovely animal friend playing and helping each other", "girl", "she and her", "makes friends with a friendly baby elephant", 2),
    ("a happy space adventure in a little rocket, full of wonder, with nothing scary", "boy", "he and him", "flies in a little rocket to visit the Moon", 4),
    ("a gentle fairy-tale story in a magic garden full of kind surprises", "girl", "she and her", "meets a tiny kind fairy with shiny wings", 3),
]
for about, child, pronouns, does, n in ASKS:
    prompt = (f"Write {about}. It is about a little {child} called HERO who {does}. "
              f"Use {pronouns} for HERO. Write exactly 3 short paragraphs separated by empty lines. "
              f"Each paragraph has {n} short sentences. HERO is kind and helps others, and the story ends happily.")
    url = ("https://text.pollinations.ai/" + urllib.parse.quote(prompt, safe="") +
           "?system=" + urllib.parse.quote(SYSTEM, safe="") + f"&private=true&seed={random.randint(1, 999999)}")
    print("=" * 70)
    print(prompt)
    print("-" * 70)
    start = time.time()
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers={"Accept": "text/plain"}), timeout=60) as r:
            print("HTTP", r.status, f"{time.time() - start:.1f}s")
            print(r.read().decode("utf-8", "replace")[:3000])
    except Exception as e:
        print("FAILED", e)
    time.sleep(35)  # anonymous use allows about one request every 30 seconds
