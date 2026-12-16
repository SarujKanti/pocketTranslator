"""
Downloads public-domain reference melodies for the rhymes, so the tunes in
tools/read_aloud/tunes.txt can be checked note by note against two sources:
  1. Project Gutenberg ebook 61009, "Our Old Nursery Rhymes" (1911), MusicXML.
  2. Wikipedia's article for each rhyme, whose <score> blocks hold LilyPond notes.
Writes gutenberg/*.xml and wikipedia/*.ly into the folder given.
"""
import io, json, re, sys, time, urllib.parse, urllib.request, zipfile
from pathlib import Path

OUT = Path(sys.argv[1])
UA = {"User-Agent": "wordbloom-tune-check/1.0 (GitHub Actions)"}

GUTENBERG = ["baabaa", "mulberry", "patacake", "humpty", "missmuffet", "dickory",
             "jackandjill", "twinkle", "marylamb"]
WIKIPEDIA = {
    "twinkle_twinkle_little_star": "Twinkle, Twinkle, Little Star",
    "baa_baa_black_sheep": "Baa, Baa, Black Sheep",
    "humpty_dumpty": "Humpty Dumpty",
    "hickory_dickory_dock": "Hickory Dickory Dock",
    "jack_and_jill": "Jack and Jill (nursery rhyme)",
    "mary_had_a_little_lamb": "Mary Had a Little Lamb",
    "london_bridge_is_falling_down": "London Bridge Is Falling Down",
    "here_we_go_round_the_mulberry_bush": "Here We Go Round the Mulberry Bush",
    "row_row_row_your_boat": "Row, Row, Row Your Boat",
    "ring_a_ring_o_roses": "Ring a Ring o' Roses",
    "old_macdonald_had_a_farm": "Old MacDonald Had a Farm",
    "incy_wincy_spider": "Itsy Bitsy Spider",
    "rain_rain_go_away": "Rain Rain Go Away",
    "pat_a_cake": "Pat-a-cake, pat-a-cake, baker's man",
    "little_miss_muffet": "Little Miss Muffet",
    "the_grand_old_duke_of_york": "The Grand Old Duke of York",
    "a_sailor_went_to_sea": "A Sailor Went to Sea",
    "see_saw_margery_daw": "See Saw Margery Daw",
    "if_youre_happy_and_you_know_it": "If You're Happy and You Know It",
    "head_shoulders_knees_and_toes": "Head, Shoulders, Knees and Toes",
    "five_little_ducks": "Five Little Ducks",
    "one_two_three_four_five": "One, Two, Three, Four, Five",
    "two_little_dicky_birds": "Two Little Dicky Birds",
    "johnny_johnny_yes_papa": "Johny Johny Yes Papa",
}

def get(url):
    for attempt in range(3):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
                return r.read()
        except Exception as e:
            print("retry", url, e)
            time.sleep(3)
    return None

g = OUT / "gutenberg"; g.mkdir(parents=True, exist_ok=True)
for name in GUTENBERG:
    data = get(f"https://www.gutenberg.org/cache/epub/61009/music/{name}.mxl")
    if not data:
        print("missing", name); continue
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            xml = [n for n in z.namelist() if n.endswith((".musicxml", ".xml")) and not n.startswith("META-INF")]
            print("gutenberg", name, z.namelist())
            if xml:
                (g / f"{name}.xml").write_bytes(z.read(xml[0]))
    except zipfile.BadZipFile:
        # Not a zip: keep it as it came (it may be plain MusicXML, or an error page to look at)
        (g / f"{name}.raw").write_bytes(data[:200000])
        print("gutenberg", name, "not a zip", data[:80])
    time.sleep(1)

w = OUT / "wikipedia"; w.mkdir(parents=True, exist_ok=True)
for key, title in WIKIPEDIA.items():
    q = urllib.parse.urlencode({"action": "query", "prop": "revisions", "rvprop": "content",
                                "rvslots": "main", "format": "json", "redirects": 1, "titles": title})
    data = get("https://en.wikipedia.org/w/api.php?" + q)
    if not data:
        print("missing", key); continue
    try:
        pages = json.loads(data)["query"]["pages"]
    except Exception as e:
        print("bad answer", key, e); continue
    text = next(iter(pages.values())).get("revisions", [{}])[0].get("slots", {}).get("main", {}).get("*", "")
    scores = re.findall(r"<score[^>]*>(.*?)</score>", text, re.S)
    if scores:
        (w / f"{key}.ly").write_text("\n\n%%%%%% next score\n\n".join(scores))
    print("wikipedia", key, len(scores), "scores")
    time.sleep(1)
