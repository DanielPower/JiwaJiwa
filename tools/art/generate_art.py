#!/usr/bin/env python3
"""Draw the foundation's and the kana prologue's chapter thumbnails and story covers with Gemini (#2187).

Needs Python 3.9+ and, for a real run, Pillow 10 or later (pip install 'pillow>=10'); the dry run and tests use the
standard library only.

Each prompt is built from docs/art: the style guide's fixed style block, a character block from
characters.md for each person the brief names, the chapter's `image` brief (or the story's, for a
cover) as the scene block, and the guide's negative prompt. A chapter with `image_shared` has no
brief and no file of its own, so it's skipped.

Output goes where the app reads it (core `ChapterArt`):
  app/src/main/assets/art/chapter/<chapter id>.webp   480 x 320, WebP quality 80
  app/src/main/assets/art/story/<story id>.webp       960 x 640, WebP quality 80
and the model's own image, the master, to tools/art/masters/ (not committed).

The API key is read from the file given with --key-file, never from the repo, and is never printed.
See "Generating the art" in docs/art/thumbnail-placement.md.
"""

import argparse
import base64
import json
import re
import sys
import http.client
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SERIES = ROOT / "tools" / "stories" / "series"
STYLE_GUIDE = ROOT / "docs" / "art" / "style-guide.md"
CHARACTERS = ROOT / "docs" / "art" / "characters.md"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MASTERS = ROOT / "tools" / "art" / "masters"
REFS = ROOT / "tools" / "art" / "ref"

# Gemini's image model, pinned (style guide, "One model, one version"). Nano Banana Pro, stable, per
# Google's model list as of 2026-12. Change it only after rerunning the style guide's test set.
MODEL = "gemini-3-pro-image"
ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
API_REVISION = "2026-05-20"
# The most reference images a request takes.
MAX_REFS = 14
TIMEOUT_SECONDS = 300

# The shipped sizes (style guide, "Sizes, format and budget").
SIZES = {"chapter": (480, 320), "story": (960, 640)}
WEBP_QUALITY = 80

# For a model with no negative prompt (style guide, "Negative prompt").
NO_TEXT = "There is absolutely no text, lettering, numbers or writing anywhere in the image."


def chapter_path(chapter_id):
    """Where the app looks for a chapter's thumbnail: core ChapterArt.chapter."""
    return ASSETS / "art" / "chapter" / f"{chapter_id}.webp"


def cover_path(story_id):
    """Where the app looks for a story's cover: core ChapterArt.cover."""
    return ASSETS / "art" / "story" / f"{story_id}.webp"


# ------------------------------------------------------------------ docs/art

def fenced_after(text, heading):
    """The first fenced block after [heading] in a markdown [text]."""
    start = text.index(heading)
    match = re.search(r"```[^\n]*\n(.*?)```", text[start:], re.S)
    return match.group(1).strip()


def style_blocks(guide_text):
    """The style guide's fixed style block and negative prompt."""
    style = fenced_after(guide_text, "### Style block")
    negative = fenced_after(guide_text, "### Negative prompt")
    return " ".join(style.split()), " ".join(negative.split())


# A character block's first line: "ALEX: …" (the base) or "ALEX, summer: …" (a variant). A variant's label can run
# on to the next line ("KIMURA-SAN, after his fall (Spring Next Door; add this to the indoors or / winter outdoors
# line): …"), so a block's lines are joined before the label is split off.
CHARACTER_START = re.compile(r"^([A-Z][A-Z'. \-]*?[A-Z])([:,])\s")


def _label_and_body(rest):
    """Splits "summer: plain T-shirt" at the first colon outside brackets: ("summer", "plain T-shirt")."""
    depth = 0
    for i, ch in enumerate(rest):
        if ch in "([":
            depth += 1
        elif ch in ")]":
            depth -= 1
        elif ch == ":" and depth == 0:
            return rest[:i].strip(), rest[i + 1:].strip()
    return None, rest


def character_sheets(characters_text):
    """Each character's base line and variant lines from characters.md's fenced blocks, by name in caps."""
    entries = []
    for block in re.findall(r"```[^\n]*\n(.*?)```", characters_text, re.S):
        for line in block.splitlines():
            if CHARACTER_START.match(line):
                entries.append([line.strip()])
            elif entries and line.strip():
                entries[-1].append(line.strip())
    sheets = {}
    for lines in entries:
        text = " ".join(lines)
        match = CHARACTER_START.match(text)
        name = match.group(1)
        sheet = sheets.setdefault(name, {"base": "", "variants": {}})
        if match.group(2) == ":":
            sheet["base"] = text
        else:
            label, _ = _label_and_body(text[match.end():])
            if label:
                sheet["variants"][label] = text
    return {name: s for name, s in sheets.items() if s["base"]}


def spoken(name):
    """How a brief names a character: ALEX is Alex, KIMURA-SAN Kimura-san, THE MANAGER the manager."""
    return name.lower()


def name_pattern(name):
    """[name] as a whole word in a brief, any case: "Alex" in "Alex's suitcase" but not in "Alexander"."""
    return re.compile(r"(?<![\w'])" + re.escape(spoken(name)) + r"(?![\w-])", re.I)


# After "Miho's", a word that puts Miho in the scene; any other ("Kenta's village", "Kimura-san's house next door",
# "Tanaka-san's very tidy") only names something of theirs.
ON_THEM = {
    "shoulder", "shoulders", "hand", "hands", "arm", "arms", "back", "face", "head", "hair", "lap", "knee", "knees",
    "foot", "feet", "side", "eyes", "neck", "fingers", "elbow", "cheek",
}


def mentions(brief, sheets):
    """
    Every mention of a character in [brief], in order: (start, end, name, possessive). Longer names are found first
    and taken out of the text, so "Alex's mom" is ALEX'S MOM and not ALEX too.
    """
    found = []
    text = brief
    for name in sorted(sheets, key=len, reverse=True):
        for match in list(name_pattern(name).finditer(text)):
            after = brief[match.end():]
            possessive = re.match(r"['’]s\s+(\w+)", after)
            on_them = bool(possessive) and possessive.group(1).lower() in ON_THEM
            found.append((match.start(), match.end(), name, bool(possessive) and not on_them))
        text = name_pattern(name).sub(lambda m: " " * len(m.group(0)), text)
    return sorted(found)


def people_in(brief, sheets):
    """
    The characters in the scene, in order of first mention: named other than only as an owner ("Kenta's village"
    doesn't put Kenta there). A brief that says "No people" has none ("no one else in the picture" isn't that).
    """
    if re.search(r"\bno people\b|\bno one\b(?!\s+else)|\bnobody\b(?!\s+else)", brief, re.I):
        return []
    people = []
    for _, _, name, possessive in mentions(brief, sheets):
        if not possessive and name not in people:
            people.append(name)
    return people


SEASONS = ("spring", "summer", "autumn", "winter")
MONTHS = {
    "january": "winter", "february": "winter", "march": "spring", "april": "spring", "may": "spring",
    "june": "summer", "july": "summer", "august": "summer", "september": "autumn", "october": "autumn",
    "november": "autumn", "december": "winter", "new year": "winter",
}


def lead(brief):
    """The brief's opening, before its first colon: season, time and setting (style guide, "Scene block")."""
    return brief.split(":", 1)[0].lower()


def season_of(brief):
    """The brief's season, from its opening: the first season named ("Late winter, almost spring" is winter), else
    its month ("August"); snow makes it winter; "fall" only as a season word there, never "after his fall" or "snow falling"."""
    head = lead(brief)
    if re.search(r"\bsnow", head):
        # "Late autumn, the first snow": dressed as for winter.
        return "winter"
    words = re.findall(r"[a-z]+(?: year)?", head)
    for word in words:
        if word in SEASONS:
            return word
        if word == "fall":
            return "autumn"
    for word in words:
        if word in MONTHS:
            return MONTHS[word]
    return None


# Where a scene is, from its opening. Shops, stations and trains keep winter coats on (style guide, rule 5).
TRANSIT = r"\b(train|trains|station|platform|shop|store|konbini|caf[eé]|restaurant|supermarket|bakery|airport|arrivals|lobby|bus|clinic|hospital|doctor's)\b"
OUTDOORS = r"\b(outside|outdoors|street|garden|road|steps|path|park|river|riverbank|beach|sea|shore|shrine|temple|gate|yard|field|fields|hill|hillside|from the street|seen from the street|in snow|rooftop|balcony|porch|veranda|back step|car park|square|village|streets|course|in front of|beside|mountain|roadside)\b"
INDOORS = r"\b(inside|indoors|table room|tatami room|kitchen|room|corridor|genkan|hallway|upstairs|front door|bathroom|living room|studio|classroom|office|at home|live house|university|school)\b"


def place_of(brief):
    """
    "home" (indoors, not a shop), "transit" (a shop, station or train) or "outdoors": by the first place word in the
    brief's opening, as it names the setting first ("the table room, snow white outside the window" is indoors).
    """
    head = lead(brief)
    if re.search(r"\binside\b|\bindoors\b", head):
        return "transit" if re.search(TRANSIT, head) else "home"
    firsts = [(m.start(), kind) for kind, rx in (("outdoors", OUTDOORS), ("transit", TRANSIT), ("home", INDOORS))
              for m in [re.search(rx, head)] if m]
    return min(firsts)[1] if firsts else "outdoors"


# What a brief says about one person, right after their name ("Kimura-san, indoors, after his fall, sits").
CUES = {
    "work": r"\bat work\b|\bbehind the counter\b",
    "home": r"\bat home\b|\bhome clothes\b",
    "indoors": r"\bindoors\b|\b(?:his|her) coat off\b",
    "coat": r"\bin (?:his|her|their) (?:long |winter |down |wool )?coats?\b|\bcoats? (?:worn )?open\b|\bparkas?\b",
    "fall": r"\bafter his fall\b",
    "stage": r"\bon ?stage\b|\bfor the stage\b",
    "nocoat": r"\bno coat\b",
    # Moving in or out with luggage; "just arrived" somewhere isn't that.
    "bag": r"\b(?:huge|big|duffel)\b[^.;]{0,20}\bbag\b|\barriv(?:es|ing)\b|(?<!just )\barrived\b|\bleaving\b|\bdepart\w*|\bmov(?:es|ing) (?:in|out)\b",
    "best": r"\bbest clothes\b",
    "interview": r"\binterview\b",
    "off": r"\boff duty\b",
    "outside": r"\boutside\b",
    # Out in the weather themselves, whatever the scene's place ("outside Yuki's door" isn't).
    "out": r"\bout in the cold\b|\b(?:stands|is|works) outdoors\b",
}


def clauses_of(brief, sheets):
    """
    What the brief says of each person present, in order: (name, clause), from their name to the end of its clause or
    the next person, where "Kenta and Sora, in their winter coats," gives both the coats.
    """
    found = mentions(brief, sheets)
    present = [m for m in found if not m[3]]
    clauses = {}
    for i, (start, end, name, _) in enumerate(present):
        stop = len(brief)
        punct = re.search(r"[.;:]", brief[end:])
        if punct:
            stop = end + punct.start()
        if i + 1 < len(present) and present[i + 1][0] < stop:
            stop = present[i + 1][0]
        clauses[i] = brief[end:stop]
    for i in reversed(range(len(present))):
        clause = clauses[i]
        # "Kenta and Sora, in their coats": Kenta's clause is only " and ", so he shares Sora's.
        if i + 1 < len(present) and re.fullmatch(r"\s*(?:,|,? and)\s*", clause):
            clause = clauses[i + 1]
            clauses[i] = clause
    return [(present[i][2], clauses[i]) for i in range(len(present))]


def cues_for(brief, sheets):
    """Each person's cues, from what the brief says of them (clauses_of)."""
    cues = {}
    for name, clause in clauses_of(brief, sheets):
        cues.setdefault(name, set()).update(c for c, rx in CUES.items() if re.search(rx, clause, re.I))
        # A brief that names the line ("Kimura-san (his spring outdoors line)") is followed as it says.
        named = re.search(r"\((?:his|her|their) \"?([^\")]+?)\"? lines?\)", clause, re.I)
        if named:
            cues[name].add("line=" + named.group(1).lower())
    return cues


class Story:
    """Where each foundation chapter comes on the path, for the lines that turn on it (characters.md)."""

    def __init__(self, series_dir=SERIES):
        self.series_dir = series_dir
        stories = {}
        for story_json in sorted(series_dir.glob("*/story.json")):
            stories[story_json.parent.name] = json.loads(story_json.read_text())
        rank = {}
        kinds = {"prologue": 0, "foundation": 1, "core": 2, "library": 3}

        def place(sid, seen=()):
            if sid in rank:
                return rank[sid]
            after = stories.get(sid, {}).get("after") or []
            before = [place(a, seen + (sid,)) for a in after if a in stories and a not in seen]
            rank[sid] = (max(before) + 1) if before else 0
            return rank[sid]

        for sid in stories:
            place(sid)
        self.order = {
            sid: (kinds.get(s.get("kind") or "foundation", 3), rank[sid])
            for sid, s in stories.items()
        }
        self.chapters = {}
        for sid, s in stories.items():
            for i, entry in enumerate(s.get("chapters", [])):
                cid = entry if "/" in entry else f"{sid}/{entry}"
                self.chapters.setdefault(cid, (sid, i))

    def position(self, job_id):
        """A chapter's place (its story's, then its own); a cover's is its story's first chapter's."""
        if job_id in self.chapters:
            sid, i = self.chapters[job_id]
        else:
            sid, i = job_id.split("/")[0], -1
        return self.order.get(sid, (9, 0)) + (i,)

    def on_or_after(self, job_id, chapter_id):
        """Whether [job_id] (a chapter or a story) comes at or after [chapter_id]; never for an id it doesn't know."""
        known = job_id in self.chapters or job_id.split("/")[0] in self.order
        return known and chapter_id in self.chapters and self.position(job_id) >= self.position(chapter_id)

    def between(self, job_id, first, last):
        return self.on_or_after(job_id, first) and not self.on_or_after(job_id, self._next(last))

    def _next(self, chapter_id):
        sid, i = self.chapters[chapter_id]
        later = [c for c, (s, j) in self.chapters.items() if s == sid and j == i + 1]
        return later[0] if later else chapter_id + "/past-the-end"


def _label(sheet, prefix):
    """The sheet's variant whose label starts with [prefix], or None."""
    for label in sheet["variants"]:
        if label.lower().startswith(prefix):
            return label
    return None


def dressed_for_out(cues, place):
    """Whether a person wears what they'd wear outside: their own words first ("no coat on", "out in the cold")."""
    if "nocoat" in cues:
        return False
    if "coat" in cues or "out" in cues:
        return True
    return "indoors" not in cues and "home" not in cues and place in ("outdoors", "transit")


def choose(name, sheet, cues, season, place, job_id, story):
    """The labels [_choose] picks, but for the line a brief names for the person, which takes the clothes' place."""
    labels = _choose(name, sheet, cues, season, place, job_id, story)
    named = [_label(sheet, c[5:]) for c in cues if c.startswith("line=")]
    named = [l for l in named if l]
    if not named:
        return labels
    kept = [l for l in labels if l.startswith("hair")]
    if name == "KIMURA-SAN" and "after his fall" in " ".join(labels) and named[0].startswith(("indoors", "winter")):
        return kept + named[:1] + [_label(sheet, "after his fall")]
    return kept + named[:1]


def _choose(name, sheet, cues, season, place, job_id, story):
    """
    The variant lines for one person (style guide, rule 5): one, by their cues, the season and where they are; for
    Kenta a hair line too, for Kimura-san his fall's line too. Returns the labels in order.
    """
    out_dress = dressed_for_out(cues, place)
    winter_out = season == "winter" and out_dress
    pick = None
    if name == "ALEX":
        pick = ("at work" if "work" in cues else "summer" if season == "summer"
                else "winter outdoors" if winter_out else "spring and autumn")
    elif name == "YUKI":
        new_year = story.between(job_id, "new-year/the-first-visit", "new-year/way-too-soon")
        pick = ("on stage" if "stage" in cues else "best clothes" if "best" in cues else "new year" if new_year
                else "summer" if season == "summer" else "winter outdoors" if winter_out else "spring and autumn")
    elif name == "MIHO":
        pick = ("at work" if "work" in cues else "summer" if season == "summer"
                else "winter outdoors" if winter_out else "spring and autumn")
    elif name == "SORA":
        pick = ("interview" if "interview" in cues else "summer" if season == "summer"
                else "winter outdoors" if winter_out else "spring and autumn")
    elif name == "RIN":
        pick = "summer" if season == "summer" else "winter outdoors" if winter_out else "spring and autumn"
    elif name == "KENTA":
        hair = "hair from" if story.on_or_after(job_id, "spring-next-door/a-big-place") else "hair up to"
        clothes = ("at work" if "work" in cues else "summer" if season == "summer"
                   else "winter outdoors" if winter_out else "at home")
        return [l for l in (_label(sheet, hair), _label(sheet, clothes)) if l]
    elif name == "KIMURA-SAN":
        pick = ("interview practice" if "interview" in cues else "summer" if season == "summer"
                else "winter outdoors" if winter_out else "spring outdoors" if out_dress and season != "winter"
                else "indoors")
        labels = [_label(sheet, pick)]
        fell = "fall" in cues or (job_id.startswith("spring-next-door/") and story.chapters.get(job_id, ("", 0))[1] >= 2)
        if fell and pick in ("indoors", "winter outdoors"):
            labels.append(_label(sheet, "after his fall"))
        return [l for l in labels if l]
    elif name == "DAICHI":
        pick = "winter" if season == "winter" else "spring to autumn"
    elif name == "THE MANAGER":
        pick = "outside the shop" if ("outside" in cues or place == "outdoors") and "work" not in cues else "at work"
    elif name == "TANAKA-SAN":
        pick = "off duty" if "off" in cues else "winter outdoors" if winter_out else "at work"
    elif name == "HANA":
        pick = "summer" if season == "summer" else "other seasons"
    elif name == "MIHO'S MOM":
        pick = "summer" if season == "summer" else None
    elif name == "ALEX'S MOM":
        pick = "winter outdoors" if winter_out else None
    label = _label(sheet, pick) if pick else None
    return [label] if label else []


def _brackets(text, keep):
    """Each "[Only …: what]" kept as "what" where [keep] says so (given its condition), else left out (rule 5)."""
    def one(match):
        inner = match.group(1)
        cond, body = (inner.split(":", 1) + [""])[:2] if ":" in inner else ("", inner)
        if not keep(cond.lower()):
            return ""
        # Its first sentence; the rest is for whoever pastes it ("Not at home, not on stage.").
        sentence = re.match(r"\s*(.*?\.)(?:\s|$)", body)
        kept = sentence.group(1) if sentence else body.strip()
        return kept[:1].upper() + kept[1:]
    return " ".join(re.sub(r"\[([^\]]*)\]", one, text).split())


def his_bag_unclaimed(brief, name, sheets):
    """
    Whether "his big bag" is [name]'s though the brief names him earlier ("Yuki shows Sora in, and he looks at …, his
    big bag on the floor"): he's the only man present, and the bag isn't in another man's words.
    """
    def man(n):
        return bool(re.search(r"\b(?:man|boy)\b", sheets[n]["base"].split(".")[0]))
    said = clauses_of(brief, sheets)
    men = {n for n, _ in said if man(n)}
    if men != {name}:
        return False
    return any(re.search(r"\bhis (?:huge |big |duffel )+bag\b", clause, re.I) for n, clause in said if not man(n))


# Sora's camera is first with him here (characters.md).
CAMERA_FROM = "kentas-village/packing-for-the-village"


def shown_label(label, place):
    """
    A variant's label as the prompt shows it: without the notes to whoever pastes it ("(at home in winter, paste …)",
    "(Spring Next Door; add this …)"), and the coat "worn open" only where it is, in a shop, station or train.
    """
    short = re.sub(r"\s*\([^)]*\)", "", label).strip()
    if short.startswith("winter outdoors, and inside shops"):
        if place == "transit":
            return "winter, inside a shop, station or train" + short.split("trains", 1)[1]
        return "winter outdoors"
    return short


def character_block(name, sheet, brief, job_id="", story=None, sheets=None):
    """
    The person's base line and the variant lines their scene calls for, with only the bracketed lines that apply.
    [sheets] (everyone's) ends what the brief says of them at the next person it names.
    """
    story = story or Story()
    cues = cues_for(brief, sheets or {name: sheet}).get(name, set())
    season, place = season_of(brief), place_of(brief)
    labels = choose(name, sheet, cues, season, place, job_id, story)
    out_dress = dressed_for_out(cues, place)

    def keep(cond):
        if "kenta's village" in cond:
            return story.on_or_after(job_id, CAMERA_FROM) and "interview" not in cues
        if "arriving or leaving" in cond:
            return "bag" in cues or his_bag_unclaimed(brief, name, sheets or {name: sheet})
        if "bass" in cond:
            return out_dress and "stage" not in cues and bool(re.search(r"gig bag|bass on her back|carr\w+ her bass|with her bass", brief, re.I))
        if "sato's card" in cond:
            return story.on_or_after(job_id, "mihos-manga/satos-card")
        return False

    lines = [_brackets(sheet["base"], keep)]
    for label in labels:
        line = sheet["variants"][label]
        line = f"{name}, {shown_label(label, place)}:" + line[len(name) + 2 + len(label) + 1:]
        if name == "SORA" and label.startswith("spring and autumn") and season == "winter":
            # Indoors in winter: the spring and autumn line without the windbreaker (his sheet).
            line = re.sub(r"[A-Z][a-z]+(?: \d+)? \([^)]*\) windbreaker over an? ", "", line)
        lines.append(_brackets(line, keep))
    return "\n".join(lines)


def scene_block(brief, people, sheets):
    """
    The brief as the scene block, each person in caps where it first puts them in the scene, as their character block
    names them and as the style guide's test set writes it ("Kimura-san's house …: KIMURA-SAN sits …, the tree, Maru").
    """
    firsts = {}
    for start, end, name, possessive in mentions(brief, sheets):
        if name in people and not possessive:
            firsts.setdefault(name, (start, end))
    scene = brief
    for name, (start, end) in sorted(firsts.items(), key=lambda kv: kv[1][0], reverse=True):
        scene = scene[:start] + name + scene[end:]
    return " ".join(scene.split())


def build_prompt(brief, guide_text, characters_text, job_id="", story=None):
    """The four blocks, in the style guide's order, and the people in them."""
    style, negative = style_blocks(guide_text)
    sheets = character_sheets(characters_text)
    story = story or Story()
    people = people_in(brief, sheets)
    parts = [style]
    parts += [character_block(name, sheets[name], brief, job_id, story, sheets) for name in people]
    parts.append(scene_block(brief, people, sheets) + " " + NO_TEXT)
    parts.append("Avoid: " + negative + ".")
    return "\n\n".join(parts), people


def reference_images(people, ref_dir):
    """Each person's reference sheet, where one has been kept: <ref_dir>/<name>.png (style guide, "Consistency")."""
    refs = []
    for name in people:
        slug = re.sub(r"[^a-z0-9]+", "-", name.lower().replace("'", "")).strip("-")
        for ext, mime in ((".png", "image/png"), (".jpg", "image/jpeg")):
            path = ref_dir / f"{slug}{ext}"
            if path.exists():
                refs.append((path, mime))
                break
    return refs[:MAX_REFS]


# ------------------------------------------------------------------ the stories

def foundation_jobs(series_dir=SERIES, kinds=("foundation",)):
    """Every image to draw: each chosen story's cover, then its chapters', in story order."""
    jobs = []
    for story_json in sorted(series_dir.glob("*/story.json")):
        story = json.loads(story_json.read_text())
        kind = story.get("kind") or ("prologue" if story.get("prologue") else "foundation")
        if kind not in kinds:
            continue
        story_id = story_json.parent.name
        if story.get("image"):
            jobs.append({"kind": "story", "id": story_id, "story": story_id, "brief": story["image"], "out": cover_path(story_id)})
        for entry in story.get("chapters", []):
            chapter_id = entry if "/" in entry else f"{story_id}/{entry}"
            chapter = json.loads((series_dir / f"{chapter_id}.json").read_text())
            if chapter.get("image_shared") or not chapter.get("image"):
                continue
            jobs.append({"kind": "chapter", "id": chapter_id, "story": story_id, "brief": chapter["image"],
                         "out": chapter_path(chapter_id)})
    return jobs


def test_set_jobs(guide_text, runs=1, masters=MASTERS):
    """
    The style guide's first test set (its "First test set" table): each row's scene block, drawn [runs] times and
    kept as masters only (tools/art/masters/test-set/<id>-<n>.png), never shipped.
    """
    table = guide_text[guide_text.index("## First test set"):]
    jobs = []
    for row in re.findall(r"^\| \d+ \|(.*)\|\s*$", table, re.M):
        cells = [c.strip() for c in row.split(" | ")]
        chapter_id = re.search(r"`([^`]+)`", cells[0]).group(1)
        for n in range(1, runs + 1):
            out = masters / "test-set" / f"{chapter_id.replace('/', '--')}-{n}.png"
            jobs.append({"kind": "test", "id": chapter_id, "run": n, "brief": cells[-1], "out": out})
    return jobs


# ------------------------------------------------------------------ Gemini

def read_key(path):
    """The API key, from its own file outside the repo. Never printed, never logged."""
    path = Path(path).expanduser().resolve()
    if path.is_relative_to(ROOT):
        raise SystemExit("keep the key file outside the repo, not under " + str(ROOT))
    key = path.read_text().strip()
    if not key:
        raise SystemExit(f"{path} is empty")
    return key


def request_body(prompt, refs, model=MODEL):
    blocks = [{"type": "text", "text": prompt}]
    for path, mime in refs:
        blocks.append({"type": "image", "mime_type": mime, "data": base64.b64encode(path.read_bytes()).decode("ascii")})
    return {
        "model": model,
        "input": blocks,
        "response_format": {"type": "image", "mime_type": "image/png", "aspect_ratio": "3:2", "image_size": "2K"},
    }


class GeminiError(RuntimeError):
    """A failed call: [retry] when trying again may work (429, 5xx, a timeout), with the wait Gemini asked for."""

    def __init__(self, message, retry=False, wait=None):
        super().__init__(message)
        self.retry = retry
        self.wait = wait


def post(body, key):
    """POSTs [body] to Gemini's interactions endpoint and returns its JSON reply."""
    request = urllib.request.Request(
        ENDPOINT,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json", "x-goog-api-key": key, "Api-Revision": API_REVISION},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as reply:
            return json.load(reply)
    except urllib.error.HTTPError as e:
        # The reply's body says why; the request, which holds the key in its headers, isn't shown.
        wait = e.headers.get("Retry-After") if e.headers else None
        raise GeminiError(
            f"Gemini answered {e.code}: {e.read().decode('utf-8', 'replace')[:500]}",
            retry=e.code == 429 or e.code >= 500,
            wait=float(wait) if wait and wait.replace(".", "", 1).isdigit() else None,
        ) from None
    except (urllib.error.URLError, TimeoutError, OSError, http.client.HTTPException, ValueError) as e:
        # A dropped connection, a cut-off reply or one that isn't JSON (ValueError covers JSONDecodeError).
        raise GeminiError(f"no whole answer from Gemini: {e}", retry=True) from None


def image_from(reply):
    """The generated image's bytes: the first image block of the model's output step."""
    for step in reply.get("steps", []):
        if step.get("type") != "model_output":
            continue
        for block in step.get("content", []):
            if block.get("type") == "image" and block.get("data"):
                return base64.b64decode(block["data"])
    # A reply with no image (a safety block, say) would most likely say the same again, so it isn't retried.
    raise GeminiError("Gemini's reply has no image: " + json.dumps(reply)[:300])


def draw(body, key, poster=post, sleep=time.sleep, tries=4, out=sys.stdout):
    """One image, trying again after a 429, 5xx or timeout: after Retry-After, else 5, 10, 20 s (at most 60)."""
    for attempt in range(1, tries + 1):
        try:
            return image_from(poster(body, key))
        except GeminiError as e:
            if not e.retry or attempt == tries:
                raise
            wait = min(e.wait if e.wait is not None else 5 * 2 ** (attempt - 1), 60)
            print(f"  {e}; trying again in {wait:g} s", file=out)
            sleep(wait)


def check_pillow():
    """Writing WebP needs Pillow 10 or later with WebP; checked before any paid call."""
    try:
        from PIL import features
    except ImportError:
        raise SystemExit("Writing WebP needs Pillow: pip install 'pillow>=10'") from None
    if not features.check("webp"):
        raise SystemExit("This Pillow can't write WebP: pip install --upgrade 'pillow>=10'")


def write_webp(master_bytes, out, size):
    """Crops the master to 3:2 about its centre, resizes it to [size] and writes it as WebP, quality 80, no metadata."""
    from PIL import Image
    import io

    image = Image.open(io.BytesIO(master_bytes)).convert("RGB")
    w, h = image.size
    target = size[0] / size[1]
    if w / h > target:
        cw = round(h * target)
        image = image.crop(((w - cw) // 2, 0, (w - cw) // 2 + cw, h))
    else:
        ch = round(w / target)
        image = image.crop((0, (h - ch) // 2, w, (h - ch) // 2 + ch))
    image = image.resize(size, Image.LANCZOS)
    out.parent.mkdir(parents=True, exist_ok=True)
    image.save(out, "WEBP", quality=WEBP_QUALITY, method=6)


def master_path(job, masters=MASTERS):
    if job["kind"] == "test":
        return job["out"]
    return masters / job["kind"] / f"{job['id']}.png"


# ------------------------------------------------------------------ run

def select(jobs, only, force, stories=()):
    """
    The jobs to run: [only]'s ids (a chapter's or a story's cover) and [stories]' covers and chapters, if either is
    given, and, unless [force], only those with no file yet.
    """
    if stories:
        known = {job.get("story") for job in jobs}
        missing = [s for s in stories if s not in known]
        if missing:
            raise SystemExit("no story with image briefs: " + ", ".join(missing))
        only = set(only) | {job["id"] for job in jobs if job.get("story") in stories}
    if only:
        known = {job["id"] for job in jobs}
        missing = [i for i in only if i not in known]
        if missing:
            raise SystemExit("no chapter or story with an image brief: " + ", ".join(missing))
        jobs = [job for job in jobs if job["id"] in only]
    return [job for job in jobs if force or not job["out"].exists()]


def run(args, poster=post, writer=write_webp, out=sys.stdout, sleep=time.sleep):
    """Draws what [args] asks for. Returns the jobs that failed (empty when all went well)."""
    guide_text = STYLE_GUIDE.read_text()
    characters_text = CHARACTERS.read_text()
    masters = Path(args.masters)
    story = Story()
    if args.test_set:
        jobs = select(test_set_jobs(guide_text, args.runs, masters), set(args.only or []), args.force)
    else:
        jobs = select(foundation_jobs(kinds=tuple(args.kind)), set(args.only or []), args.force, set(args.story or []))
    if not args.dry_run and jobs:
        if writer is write_webp:
            check_pillow()
        key = read_key(args.key_file)
    else:
        key = None
    failed, in_a_row, called = [], 0, False
    for n, job in enumerate(jobs, 1):
        prompt, people = build_prompt(job["brief"], guide_text, characters_text, job["id"], story)
        refs = reference_images(people, Path(args.ref_dir))
        rel = job["out"].relative_to(ROOT) if job["out"].is_relative_to(ROOT) else job["out"]
        if args.dry_run:
            print(f"=== {n}/{len(jobs)} {job['kind']} {job['id']} -> {rel}", file=out)
            print(f"people: {', '.join(people) or 'none'}; references: {', '.join(p.name for p, _ in refs) or 'none'}", file=out)
            print(prompt, file=out)
            print(file=out)
            continue
        mp = master_path(job, masters)
        if job["kind"] != "test" and mp.exists() and not args.force:
            # The master is here but the WebP isn't (its cut failed): cut it again rather than pay for a new one.
            print(f"{n}/{len(jobs)} {job['id']} -> {rel} (cut from its master)", file=out)
            try:
                writer(mp.read_bytes(), job["out"], SIZES[job["kind"]])
                continue
            except Exception as e:
                # A master that won't open (cut off on disk, say) is drawn again.
                print(f"  its master won't cut ({e}); drawing it again", file=out)
        if called and args.delay:
            sleep(args.delay)
        called = True
        print(f"{n}/{len(jobs)} {job['id']} -> {rel}", file=out)
        try:
            master = draw(request_body(prompt, refs, args.model), key, poster, sleep, out=out)
        except GeminiError as e:
            print(f"  failed: {e}", file=out)
            failed.append(job)
            in_a_row += 1
            if in_a_row >= args.max_failures:
                print(f"stopping: {in_a_row} failures in a row (a bad key or quota?)", file=out)
                break
            continue
        in_a_row = 0
        mp.parent.mkdir(parents=True, exist_ok=True)
        mp.write_bytes(master)
        if job["kind"] != "test":
            try:
                writer(master, job["out"], SIZES[job["kind"]])
            except Exception as e:
                # Bytes that aren't an image: listed as failed, and drawn again next run, as its master won't cut.
                print(f"  failed to cut: {e}", file=out)
                failed.append(job)
    if not jobs:
        print("nothing to draw: every image has a file (--force draws them again)", file=out)
    if failed:
        print("failed (run again to retry them): " + " ".join(job["id"] for job in failed), file=out)
    return failed


def parse(argv):
    p = argparse.ArgumentParser(description="Draw the foundation's chapter thumbnails and story covers with Gemini.")
    p.add_argument("--key-file", help="a file outside the repo holding the Gemini API key")
    p.add_argument("--only", action="append", metavar="ID", help="a chapter id (arrival/narita) or story id (arrival); repeatable")
    p.add_argument("--story", action="append", metavar="ID", help="a story id: its cover and all its chapters; repeatable")
    p.add_argument("--force", action="store_true", help="draw an image again even when its file exists")
    p.add_argument("--dry-run", action="store_true", help="print each prompt and make no calls")
    p.add_argument("--kind", action="append", default=None,
                   help="story kinds to draw (default: foundation and prologue); repeatable")
    p.add_argument("--test-set", action="store_true", help="draw the style guide's first test set, as masters only")
    p.add_argument("--runs", type=int, default=1, help="with --test-set, how many of each (the guide asks for 4)")
    p.add_argument("--delay", type=float, default=0, help="seconds to wait between calls")
    p.add_argument("--max-failures", type=int, default=3, help="stop after this many failed images in a row")
    p.add_argument("--model", default=MODEL, help=f"the Gemini image model (default {MODEL})")
    p.add_argument("--ref-dir", default=str(REFS), help="character reference sheets, <name>.png (default tools/art/ref)")
    p.add_argument("--masters", default=str(MASTERS), help="where the model's own images are kept (default tools/art/masters)")
    args = p.parse_args(argv)
    args.kind = args.kind or ["foundation", "prologue"]
    if not args.dry_run and not args.key_file:
        p.error("--key-file is needed unless --dry-run")
    return args


if __name__ == "__main__":
    sys.exit(1 if run(parse(sys.argv[1:])) else 0)
