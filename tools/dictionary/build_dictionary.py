#!/usr/bin/env python3
"""Build the app's read-only dictionary database from pinned upstream sources.

Usage:
    python3 tools/dictionary/build_dictionary.py            # download (cached), build, write report
    python3 tools/dictionary/build_dictionary.py --check    # rebuild and compare with the digest in the report

The database holds every JMdict entry and kanji, about 66 MB, so it is built in CI and
not committed. build_report.md records its content digest instead.

Sources and their checksums are pinned in sources.json. Hand corrections go in
overrides.csv, and words JMdict lacks in additions.csv. Only the Python standard
library is used.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import lzma
import re
import sqlite3
import sys
import tempfile
import urllib.request
import zipfile
from collections import Counter, defaultdict
from concurrent.futures import ProcessPoolExecutor
from dataclasses import dataclass, field
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent.parent
SOURCES = HERE / "sources.json"
OVERRIDES = HERE / "overrides.csv"
ADDITIONS = HERE / "additions.csv"
# Our own words' ids start here, far above JMdict's, so the two never meet.
OWN_IDS = 90_000_000
REPORT = HERE / "build_report.md"
OUTPUT = REPO / "app" / "src" / "main" / "assets" / "databases" / "dictionary.db"
# The database's identity, shipped beside it: the app copies the database out
# of the APK only when this changes, not on every app update (#317).
IDENTITY = OUTPUT.with_name("dictionary.version")
# What the APK carries in place of the database: the same bytes in parts of
# PART bytes (the last shorter), each xz-compressed on its own so the app can
# unpack them side by side as it copies them out (#468). The app's Dictionary.PART
# must match.
PACKED = "dictionary.db.{}.xz"
PART = 16 << 20
# The words at each JLPT level, so first-run setup can show them before the
# database is unpacked (#468).
COUNTS = OUTPUT.with_name("dictionary.counts")
CACHE = HERE / ".cache"

# Bump when the table layout changes; the app's queries must match.
SCHEMA_VERSION = 6

# Kanji and kana forms that are rare, outdated, irregular or search-only.
BAD_KANJI_TAGS = {"rK", "sK", "oK", "iK"}
BAD_KANA_TAGS = {"rk", "sk", "ok", "ik"}

UNRANKED = 10**9
# Interjections ranked this common show in the report when the lists rate them N3 or harder.
COMMON_INTERJECTION_RANK = 5000
# Words ranked this common show in the report when the lists rate them N4 or harder.
VERY_COMMON_RANK = 200
# Plain words ranked this common show in the report when their N5 polite form is rated easier.
PLAIN_FORM_RANK = 5000

SCHEMA = """
CREATE TABLE word (
    id INTEGER NOT NULL PRIMARY KEY,
    kanji TEXT,
    kana TEXT NOT NULL,
    usually_kana INTEGER NOT NULL,
    furigana TEXT,
    jlpt INTEGER NOT NULL,
    freq_rank INTEGER,
    study_order INTEGER
);
CREATE UNIQUE INDEX index_word_study_order ON word (study_order) WHERE study_order IS NOT NULL;
CREATE INDEX index_word_jlpt ON word (jlpt) WHERE jlpt > 0;

-- form and sense are WITHOUT ROWID: stored by (word_id, ord), the order the
-- app reads them in, without a second index holding every key again (#469).
CREATE TABLE form (
    word_id INTEGER NOT NULL,
    ord INTEGER NOT NULL,
    text TEXT NOT NULL,
    is_kana INTEGER NOT NULL,
    PRIMARY KEY (word_id, ord)
) WITHOUT ROWID;
CREATE INDEX index_form_text ON form (text);

CREATE TABLE sense (
    word_id INTEGER NOT NULL,
    ord INTEGER NOT NULL,
    pos TEXT NOT NULL,
    misc TEXT NOT NULL,
    gloss TEXT NOT NULL,
    info TEXT,
    PRIMARY KEY (word_id, ord)
) WITHOUT ROWID;

CREATE TABLE kanji (
    literal TEXT NOT NULL PRIMARY KEY,
    meanings TEXT NOT NULL,
    onyomi TEXT NOT NULL,
    kunyomi TEXT NOT NULL,
    strokes INTEGER NOT NULL,
    grade INTEGER,
    jlpt INTEGER NOT NULL,
    freq_rank INTEGER,
    stroke_paths TEXT
);
CREATE INDEX index_kanji_jlpt ON kanji (jlpt);

CREATE TABLE tag (
    code TEXT NOT NULL PRIMARY KEY,
    description TEXT NOT NULL
);

-- British spellings the build made American, so English search finds them.
CREATE TABLE spelling (
    british TEXT NOT NULL PRIMARY KEY,
    american TEXT NOT NULL
);

CREATE TABLE meta (
    key TEXT NOT NULL PRIMARY KEY,
    value TEXT NOT NULL
);
"""


# ---------------------------------------------------------------- sources


def fetch(url: str, sha256: str, cache: Path) -> Path:
    """Download url into the cache (once) and verify its checksum."""
    cache.mkdir(parents=True, exist_ok=True)
    target = cache / sha256
    if not target.exists():
        print(f"downloading {url}", file=sys.stderr)
        tmp = target.with_suffix(".part")
        with urllib.request.urlopen(url) as response, open(tmp, "wb") as out:
            while chunk := response.read(1 << 20):
                out.write(chunk)
        tmp.rename(target)
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    if digest != sha256:
        target.unlink()
        raise SystemExit(f"checksum mismatch for {url}: got {digest}")
    return target


def local(path: str, sha256: str) -> Path:
    """A snapshot committed next to this script, checked like a download."""
    target = HERE / path
    digest = hashlib.sha256(target.read_bytes()).hexdigest()
    if digest != sha256:
        raise SystemExit(f"checksum mismatch for {path}: got {digest}")
    return target


def load_sources(cache: Path) -> dict:
    spec = json.loads(SOURCES.read_text(encoding="utf-8"))
    jm = spec["jmdict"]
    with zipfile.ZipFile(fetch(jm["url"], jm["sha256"], cache)) as z:
        jmdict = json.loads(z.read(jm["zip_member"]).decode("utf-8"))
    fu = spec["furigana"]
    furigana = json.loads(fetch(fu["url"], fu["sha256"], cache).read_text(encoding="utf-8-sig"))
    fr = spec["frequency"]
    frequency = lzma.decompress(local(fr["path"], fr["sha256"]).read_bytes()).decode("utf-8")
    jlpt = {
        int(level): fetch(s["url"], s["sha256"], cache).read_text(encoding="utf-8")
        for level, s in spec["jlpt"]["levels"].items()
    }
    spellings = []
    for s in spec["jlpt"]["spellings"]:
        spellings += json.loads(fetch(s["url"], s["sha256"], cache).read_text(encoding="utf-8"))
    kd = spec["kanjidic"]
    with zipfile.ZipFile(fetch(kd["url"], kd["sha256"], cache)) as z:
        kanjidic = json.loads(z.read(kd["zip_member"]).decode("utf-8"))
    kj = spec["kanji_jlpt"]
    kanji_jlpt = json.loads(fetch(kj["url"], kj["sha256"], cache).read_text(encoding="utf-8"))
    kv = spec["kanjivg"]
    with zipfile.ZipFile(fetch(kv["url"], kv["sha256"], cache)) as z:
        strokes = parse_kanjivg({name: z.read(name).decode("utf-8") for name in z.namelist() if name.endswith(".svg")})
    return {
        "spec": spec,
        "kanjidic": kanjidic,
        "kanji_jlpt": kanji_jlpt,
        "strokes": strokes,
        "jmdict": jmdict,
        "furigana": furigana,
        "frequency": frequency,
        "jlpt": jlpt,
        "spellings": spellings,
    }


# ---------------------------------------------------------------- parsing


@dataclass
class JlptRow:
    seq: str
    kana: str
    kanji: str
    level: int
    definition: str = ""


def parse_jlpt(texts: dict[int, str]) -> tuple[list[JlptRow], list[JlptRow]]:
    """Return (rows linked to JMdict, rows without a JMdict id). Easiest level first."""
    linked, unlinked = [], []
    for level in sorted(texts, reverse=True):
        for r in csv.DictReader(texts[level].splitlines()):
            row = JlptRow(
                r["jmdict_seq"].strip(), r["kana"].strip(), r["kanji"].strip(), level, r.get("waller_definition", "").strip()
            )
            (linked if row.seq else unlinked).append(row)
    return linked, unlinked


def hiragana(text: str) -> str:
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in text)


def parse_frequency(text: str) -> dict[tuple[str, str], int]:
    """(term, reading in hiragana) -> best (lowest) Jiten rank.

    Jiten sometimes gives a reading in katakana (眼鏡 as メガネ), so readings
    are compared in hiragana.
    """
    ranks: dict[tuple[str, str], int] = {}
    for r in csv.DictReader(text.splitlines()):
        try:
            rank = int(r["Rank"])
        except (TypeError, ValueError):
            continue
        key = (r["Word"], hiragana(r["Form"]))
        if rank < ranks.get(key, UNRANKED):
            ranks[key] = rank
    return ranks


def parse_furigana(entries: list[dict]) -> dict[tuple[str, str], list[list[str | None]]]:
    """(text, reading) -> [[base, ruby or None], ...]."""
    return {
        (e["text"], e["reading"]): [[seg["ruby"], seg.get("rt")] for seg in e["furigana"]]
        for e in entries
    }


def parse_spellings(bank: list[list]) -> dict[str, list[tuple[str, int]]]:
    """reading -> [(curated spelling, level), ...] from the Yomitan JLPT tag bank."""
    out: dict[str, list[tuple[str, int]]] = defaultdict(list)
    for term, _, data in bank:
        out[data["reading"]].append((term, int(data["frequency"]["displayValue"][1:])))
    return out


def parse_overrides(path: Path) -> dict[str, dict[str, str]]:
    """jmdict_seq -> {field: value}. Fields: kanji, kana, jlpt, usually_kana, exclude, link, verb_sense."""
    if not path.exists():
        return {}
    out: dict[str, dict[str, str]] = defaultdict(dict)
    with open(path, encoding="utf-8") as f:
        for r in csv.DictReader(line for line in f if not line.startswith("#")):
            out[r["jmdict_seq"].strip()][r["field"].strip()] = r["value"].strip()
    return out


def parse_additions(path: Path) -> list[dict]:
    """Our own entries for kana words JMdict lacks, in the shape of a JMdict entry."""
    if not path.exists():
        return []
    with open(path, encoding="utf-8") as f:
        rows = csv.DictReader(line for line in f if not line.startswith("#"))
        return [own_entry(int(r["id"]), r["kana"].strip(), r["pos"].strip(), r["gloss"].strip()) for r in rows]


def own_entry(id: int, kana: str, pos: str, gloss: str) -> dict:
    return {
        "id": str(id),
        "kanji": [],
        "kana": [{"text": kana, "common": False, "tags": [], "appliesToKanji": ["*"]}],
        "sense": [
            {
                "partOfSpeech": [pos],
                "appliesToKanji": ["*"],
                "appliesToKana": ["*"],
                "misc": [],
                "info": [],
                "gloss": [{"text": g.strip()} for g in gloss.split(";")],
            }
        ],
    }


def check_additions(additions: list[dict], entries: list[dict]) -> None:
    """Stops the build on an id that isn't ours, or a word JMdict has by now."""
    ids = [int(a["id"]) for a in additions]
    if any(i < OWN_IDS for i in ids) or len(set(ids)) != len(ids):
        raise SystemExit(f"additions.csv: each id must be its own, {OWN_IDS} or more")
    ours = {a["kana"][0]["text"]: a["id"] for a in additions}
    for e in entries:
        for form in e["kanji"] + e["kana"]:
            if form["text"] in ours:
                raise SystemExit(
                    f"additions.csv: JMdict now has {form['text']} ({e['id']}). Remove our entry {ours[form['text']]}"
                    " and add the move to core EntryMoves.ALL"
                )


# The main file for each character is named by its code point alone; the
# others (kanji/04e00-Kaisho.svg) are variant forms.
KANJIVG_MAIN = re.compile(r"kanji/([0-9a-f]{5})\.svg")
KANJIVG_PATH = re.compile(r'<path\b[^>]*?\sd="([^"]+)"')
KANJIVG_DECIMAL = re.compile(r"\d+\.\d+")  # without its sign, so a "-" that separates two numbers stays


def round_path(d: str) -> str:
    """Path data with its numbers to one decimal place: 0.1 on the 109 grid is under a pixel, and saves APK size."""
    return KANJIVG_DECIMAL.sub(lambda m: f"{float(m[0]):.1f}".rstrip("0").rstrip("."), d)


def parse_kanjivg(files: dict[str, str]) -> dict[str, list[str]]:
    """character -> SVG path data for each stroke, in stroke order, on a 109 x 109 grid."""
    out = {}
    for name, svg in files.items():
        m = KANJIVG_MAIN.fullmatch(name)
        if m:
            out[chr(int(m.group(1), 16))] = [round_path(d) for d in KANJIVG_PATH.findall(svg)]
    return out


@dataclass
class Kanji:
    literal: str
    meanings: list[str]
    onyomi: list[str]
    kunyomi: list[str]
    strokes: int
    grade: int | None
    jlpt: int
    freq_rank: int | None
    stroke_paths: list[str] | None


def parse_kanji(kanjidic: dict, levels: dict[str, dict], strokes: dict[str, list[str]]) -> list[Kanji]:
    """Every KANJIDIC2 character, with its JLPT level (0 when it isn't on the lists) and strokes."""
    out = []
    for c in kanjidic["characters"]:
        literal = c["literal"]
        rm = c.get("readingMeaning") or {"groups": []}
        readings = [r for g in rm["groups"] for r in g["readings"]]
        meanings = [m["value"] for g in rm["groups"] for m in g["meanings"] if m["lang"] == "en"]
        level = (levels.get(literal) or {}).get("jlpt_new")
        paths = strokes.get(literal)
        out.append(
            Kanji(
                literal=literal,
                meanings=meanings,
                onyomi=[r["value"] for r in readings if r["type"] == "ja_on"],
                kunyomi=[r["value"] for r in readings if r["type"] == "ja_kun"],
                strokes=c["misc"]["strokeCounts"][0],
                grade=c["misc"].get("grade"),
                jlpt=int(level) if level else 0,
                freq_rank=c["misc"].get("frequency"),
                stroke_paths=paths or None,
            )
        )
    out.sort(key=lambda k: k.literal)
    return out


# ---------------------------------------------------------------- level checks


def very_common_above_n5(words: list["Word"]) -> list["Word"]:
    """Listed words among the most common that the lists rate N4 or harder,
    with no level override: どんな (N3) was one. Each is either honestly N4 or
    harder or belongs at N5 in overrides.csv."""
    return sorted(
        (w for w in words if 1 <= w.jlpt <= 4 and not w.relevel and (w.freq_rank or UNRANKED) <= VERY_COMMON_RANK),
        key=lambda w: w.freq_rank or UNRANKED,
    )


POLITE_PREFIXES = ("お", "御", "ご")
POLITE_SUFFIXES = ("さん", "様", "さま")


def plain_form(text: str) -> str | None:
    """お母さん -> 母, お茶 -> 茶; None when text has no polite prefix."""
    for prefix in POLITE_PREFIXES:
        if text.startswith(prefix) and len(text) > len(prefix):
            rest = text[len(prefix):]
            for suffix in POLITE_SUFFIXES:
                if rest.endswith(suffix) and len(rest) > len(suffix):
                    return rest[: -len(suffix)]
            return rest
    return None


def plain_above_polite(words: list["Word"], others: list["Word"]) -> list[tuple["Word", "Word"]]:
    """(N5 polite word, plain word) where the plain kanji spelling is rated
    above N5 or not listed, with no level override: the lists have お母さん at
    N5 but no 母 at all. Common plain words only, so rare readings stay out."""
    by_kanji: dict[str, list[Word]] = defaultdict(list)
    for w in [*words, *others]:
        if w.kanji and w.jlpt != 5 and not w.relevel and (w.freq_rank or UNRANKED) <= PLAIN_FORM_RANK:
            by_kanji[w.kanji].append(w)
    out = []
    for polite in words:
        plain = polite.jlpt == 5 and polite.kanji and plain_form(polite.kanji)
        for w in by_kanji.get(plain, []) if plain else []:
            out.append((polite, w))
    return sorted(out, key=lambda p: (p[1].freq_rank, p[1].id))


# ---------------------------------------------------------------- word selection


def has_kanji(text: str) -> bool:
    """True when text contains a CJK ideograph (so 〇 and ＯＫ do not count)."""
    return any("\u4e00" <= c <= "\u9fff" or "\u3400" <= c <= "\u4dbf" or c == "々" for c in text)


def is_common(entry: dict, kanji_text: str) -> bool:
    return any(k["text"] == kanji_text and k["common"] for k in entry["kanji"])


def kana_applies(kana: dict, kanji_text: str) -> bool:
    applies = kana.get("appliesToKanji", ["*"])
    return "*" in applies or kanji_text in applies


def valid_kanji(entry: dict) -> list[dict]:
    return [k for k in entry["kanji"] if not BAD_KANJI_TAGS & set(k["tags"])]


def valid_kana(entry: dict) -> list[dict]:
    return [k for k in entry["kana"] if not BAD_KANA_TAGS & set(k["tags"])] or entry["kana"]


def readings_for(entry: dict, kanji_text: str) -> list[str]:
    return [k["text"] for k in valid_kana(entry) if kana_applies(k, kanji_text)]


def senses_for(entry: dict, kanji: str | None, kana: str) -> list[dict]:
    """Senses that apply to this spelling and reading, in JMdict order."""
    out = []
    for s in entry["sense"]:
        k_ok = kanji is None or "*" in s["appliesToKanji"] or kanji in s["appliesToKanji"]
        r_ok = "*" in s["appliesToKana"] or kana in s["appliesToKana"]
        if k_ok and r_ok:
            out.append(s)
    return out or entry["sense"]


@dataclass
class Word:
    id: int
    kanji: str | None
    kana: str
    usually_kana: bool
    jlpt: int
    freq_rank: int | None
    senses: list[dict]
    forms: list[tuple[str, bool]]
    notes: list[str] = field(default_factory=list)
    # What a reviewed level override changed ("N3 -> N5"), for the report.
    relevel: str | None = None


def kana_owners(entries: dict[str, dict], ranks: dict[tuple[str, str], int]) -> dict[str, str]:
    """Kana spelling -> the id of the entry Jiten's kana rank belongs to.

    Jiten ranks a kana spelling once, for every homophone together. It goes to
    the entry with no kanji spelling in use or whose kanji spellings rank best
    of the entries read that way, however they're written: ある is 有る, not
    或る; いる is 居る, not 要る; やめる is 辞める, not 止める. Only an entry
    marked uk takes it (see select_word).
    """
    best: dict[str, tuple[int, str]] = {}
    for eid, entry in entries.items():
        usable = [k["text"] for k in valid_kanji(entry) if has_kanji(k["text"])]
        for k in valid_kana(entry):
            text = k["text"]
            if (text, hiragana(text)) not in ranks:
                continue
            own = [ranks.get((j, hiragana(text)), UNRANKED) for j in usable if kana_applies(k, j)]
            claim = min(own) if own else 0
            if text not in best or (claim, eid) < best[text]:
                best[text] = (claim, eid)
    return {text: eid for text, (_, eid) in best.items()}


def select_word(
    entry: dict,
    rows: list[JlptRow],
    curated: dict[str, list[tuple[str, int]]],
    ranks: dict[tuple[str, str], int],
    kana_owners: dict[str, str] | None = None,
) -> Word:
    """Pick the display spelling and reading for one JMdict entry.

    rows are every JLPT row linked to this entry, easiest level first. The
    easiest row decides the level, the reading, and whether the word is
    written in kana (Waller lists kana-only words without a kanji column).
    For kanji words, the spelling comes from Stephen Kraus's curated list,
    which replaces Waller's rare spellings with common ones and writes some
    words in kana; without a match, Waller's spelling is kept when JMdict
    considers it valid. JMdict's "usually kana" flag is not used: it is set
    on many words learners meet in kanji (分かる, 眼鏡), so it only adds the kana
    spelling's frequency rank (see below). A kana word keeps its
    usual kanji spelling, if any, for the word page.
    """
    first = rows[0]
    notes: list[str] = []
    kanas = [k["text"] for k in valid_kana(entry)]
    kanji_forms = [k["text"] for k in valid_kanji(entry)]
    all_kanji = [k["text"] for k in entry["kanji"]]

    kana = first.kana
    if kana not in kanas:
        other = next((r.kana for r in rows if r.kana in kanas), None)
        notes.append(f"reading {kana} not in JMdict, using {other or kanas[0]}")
        kana = other or kanas[0]

    def rank(text: str) -> int:
        return ranks.get((text, hiragana(kana)), UNRANKED)

    usable = [k for k in kanji_forms if has_kanji(k) and kana in readings_for(entry, k)]
    waller = first.kanji
    kanji: str | None = None
    usually_kana = True
    if waller:
        spellable = [k for k in all_kanji if kana in [r["text"] for r in entry["kana"] if kana_applies(r, k)]]
        options = [
            (t, lvl) for t, lvl in curated.get(kana, []) if (t in spellable and has_kanji(t)) or t == kana
        ]
        options.sort(key=lambda o: (o[1] != first.level, o[0] != waller))
        if options:
            chosen = options[0][0]
        elif waller in usable:
            chosen = waller
        else:
            chosen = kana
            notes.append(f"list spelling {waller} is not a valid JMdict spelling for {kana}")
        if chosen != kana:
            kanji = chosen
            usually_kana = False
            if chosen != waller:
                notes.append(f"spelling {waller} -> {chosen}")
        else:
            if usable:
                kanji = min(usable, key=lambda k: (k != waller, rank(k)))
            notes.append(f"listed as {waller}, curated list writes it in kana")
    elif usable:
        kanji = min(usable, key=lambda k: (not next(f["common"] for f in entry["kanji"] if f["text"] == k), rank(k)))

    senses = senses_for(entry, kanji, kana)
    # The JLPT lists write many easy words in kana only because their kanji
    # are above that level. Furigana covers that here, so a word is shown in
    # kanji whenever JMdict has a common kanji spelling and doesn't mark the
    # word as usually written in kana.
    if usually_kana and kanji and is_common(entry, kanji) and "uk" not in senses[0]["misc"]:
        usually_kana = False
        notes.append(f"shown in kanji as {kanji} (common spelling, not usually kana)")

    # Kana-only spellings collide with particles and homophones (歯 は vs は),
    # so kanji words are ranked by their kanji spellings.
    ranked = usable if (kanji and not usually_kana) else [kana]
    word_rank = min([rank(t) for t in ranked] or [UNRANKED])
    if word_rank == UNRANKED:
        word_rank = min([rank(t) for t in all_kanji + kanas] or [UNRANKED])
    # A word JMdict marks usually kana is met in kana, so its kana rank counts
    # even when the lists show it in kanji (ある, できる, よく; #2011), but only
    # for the entry that owns that kana spelling: Jiten ranks いる once for every
    # homophone (要る "to need" is not 居る). Other kanji words keep the guard
    # above (ない is not 亡い).
    if "uk" in senses[0]["misc"] and (kana_owners is None or kana_owners.get(kana) == entry["id"]):
        word_rank = min(word_rank, rank(kana))

    forms: list[tuple[str, bool]] = []
    shown = [(kana, True), (kanji, False)] if usually_kana or not kanji else [(kanji, False), (kana, True)]
    for item in shown + [(k, False) for k in kanji_forms] + [(k, True) for k in kanas]:
        if item[0] and item not in forms:
            forms.append(item)

    return Word(
        id=int(entry["id"]),
        kanji=kanji,
        kana=kana,
        usually_kana=usually_kana,
        jlpt=first.level,
        freq_rank=None if word_rank == UNRANKED else word_rank,
        senses=senses,
        forms=forms,
        notes=notes,
    )


def verb_sense(glosses: list[str]) -> dict:
    """A sense added by hand for an entry's する verb, after JMdict's own."""
    return {
        "partOfSpeech": ["vs", "vi"],
        "appliesToKanji": ["*"],
        "appliesToKana": ["*"],
        "misc": [],
        "info": [],
        "gloss": [{"text": g} for g in glosses],
    }


def apply_override(
    word: Word, entry: dict, fields: dict[str, str], ranks: dict[tuple[str, str], int] | None = None
) -> Word | None:
    if fields.get("exclude", "").lower() in ("1", "true", "yes"):
        return None
    if "kanji" in fields:
        word.kanji = fields["kanji"] or None
        # The shown spelling leads the forms, as select_word orders them.
        if word.kanji and (word.kanji, False) in word.forms:
            word.forms.remove((word.kanji, False))
            word.forms.insert(1 if word.usually_kana else 0, (word.kanji, False))
    if "kana" in fields:
        word.kana = fields["kana"]
    if "jlpt" in fields:
        old = f"N{word.jlpt}" if word.jlpt else "not listed"
        word.jlpt = int(fields["jlpt"])
        word.relevel = f"{old} -> N{word.jlpt}"
    if "usually_kana" in fields:
        word.usually_kana = fields["usually_kana"].lower() in ("1", "true", "yes")
        # A word written in kana is ranked by its kana spelling too (すぐ, not
        # the rare 直ぐ).
        if word.usually_kana and ranks is not None:
            rank = min(ranks.get((t, hiragana(word.kana)), UNRANKED) for t, _ in word.forms)
            if rank < (word.freq_rank or UNRANKED):
                word.freq_rank = rank
    word.senses = senses_for(entry, word.kanji, word.kana)
    # JMdict glosses a する noun as a noun (緊張: "tension; nervousness"), so a
    # story that writes 緊張する has no sense to pin that reads as a verb.
    if fields.get("verb_sense"):
        glosses = [g.strip() for g in fields["verb_sense"].split(";") if g.strip()]
        word.senses = [*word.senses, verb_sense(glosses)]
    rest = {k: v for k, v in fields.items() if k not in ("jlpt", "link")}
    if rest:
        word.notes.append("override: " + ", ".join(f"{k}={v}" for k, v in sorted(rest.items())))
    return word


# Number words (#1216): a number, or 何, before a counter a beginner learns,
# each counter with its readings, sound changes included. The JLPT lists leave
# most of them out (九月, 一回, 三本), so a reader at N5 or above met them as
# new. Minna no Nihongo I teaches each counter by lesson 11 (本 with its
# practice, 円 and 時 by Genki I lessons 1 and 2).
NUMERALS = "一二三四五六七八九十百千万何"
COUNTERS = {
    "人": ("にん",),
    "年": ("ねん",),
    "月": ("がつ",),
    "ヶ月": ("かげつ",),
    "か月": ("かげつ",),
    "日": ("にち", "か"),
    "時": ("じ",),
    "時間": ("じかん",),
    "分": ("ふん", "ぷん"),
    "回": ("かい",),
    "階": ("かい", "がい"),
    "歳": ("さい",),
    "週間": ("しゅうかん",),
    "本": ("ほん", "ぼん", "ぽん"),
    "枚": ("まい",),
    "台": ("だい",),
    "円": ("えん",),
}
# Only those in Jiten's top 50,000: rarer ones are memorial days (三七日
# みなぬか, the 21st day after a death), almanac days (二百十日) and the like.
NUMBER_WORD_RANK = 50_000
NUMBER_WORD = re.compile(f"^[{NUMERALS}]+({'|'.join(sorted(COUNTERS, key=len, reverse=True))})$")


def number_word(entry: dict, rank: int | None) -> bool:
    """Whether [entry] is a common number before a counter, read as the counter is: 九月 くがつ, not 三月 みつき (three months) or 十分 じゅうぶん (enough)."""
    if (rank or UNRANKED) > NUMBER_WORD_RANK:
        return False
    for k in valid_kanji(entry):
        m = NUMBER_WORD.match(k["text"])
        if m and any(r.endswith(COUNTERS[m.group(1)]) for r in readings_for(entry, k["text"])):
            return True
    return False


def select_other(entry: dict, ranks: dict[tuple[str, str], int]) -> Word:
    """A word that isn't on the JLPT lists: only looked up while reading, or studied on request.

    Its level is 0 and it has no place in the study order. Every spelling is
    kept, rare ones included, so the reader can match whatever a story uses.
    """
    usable = [k for k in valid_kanji(entry) if has_kanji(k["text"])]
    common = [k for k in usable if k["common"]]
    kanji = (common or usable or [None])[0]
    kanji_text = kanji["text"] if kanji else None
    kanas = valid_kana(entry)
    applying = [k for k in kanas if kanji_text is None or kana_applies(k, kanji_text)] or kanas
    kana = next((k for k in applying if k["common"]), applying[0])["text"]
    senses = senses_for(entry, kanji_text, kana)
    usually_kana = kanji_text is None or "uk" in senses[0]["misc"]

    forms: list[tuple[str, bool]] = []
    shown = [(kana, True), (kanji_text, False)] if usually_kana else [(kanji_text, False), (kana, True)]
    for item in shown + [(k["text"], False) for k in entry["kanji"]] + [(k["text"], True) for k in entry["kana"]]:
        if item[0] and item not in forms:
            forms.append(item)
    # As for JLPT words, a word written in kanji is ranked by its kanji
    # spellings: its kana spelling's rank belongs to whatever is written that
    # way (ない, not 亡い).
    ranked = [t for t, is_kana in forms if usually_kana or not is_kana]
    rank = min([ranks.get((t, hiragana(kana)), UNRANKED) for t in ranked] or [UNRANKED])
    return Word(
        id=int(entry["id"]),
        kanji=kanji_text,
        kana=kana,
        usually_kana=usually_kana,
        jlpt=0,
        freq_rank=None if rank == UNRANKED else rank,
        senses=senses,
        forms=forms,
    )


def segments(word: Word, furigana: dict) -> tuple[list | None, bool]:
    """Furigana segments for the kanji spelling, and whether they came from JmdictFurigana."""
    if not word.kanji:
        return None, True
    found = furigana.get((word.kanji, word.kana))
    if found:
        return found, True
    return [[word.kanji, word.kana]], False


def encode_furigana(segments: list) -> str:
    """The word table's furigana: "base|ruby" segments joined by ";", a segment
    without a reading as its base alone (#472). The app's Dictionary.parseFurigana
    splits it again."""
    for base, ruby in segments:
        for part in (base,) if ruby is None else (base, ruby):
            assert part and "|" not in part and ";" not in part, f"furigana can't hold {part!r} in {segments}"
    return ";".join(base if ruby is None else f"{base}|{ruby}" for base, ruby in segments)


# ---------------------------------------------------------------- spelling


# JMdict and KANJIDIC write British English; the app is in American English.
# Word families match inside longer words too (discoloured, kilometre).
_OUR = (
    "arbour ardour armour behaviour clamour colour demeanour endeavour favour fervour flavour harbour honour"
    " humour labour neighbour odour parlour rigour rumour saviour savour splendour succour tumour valour vapour"
    " vigour"
).split()
# Only after these prefixes, so names like barbouri keep their spelling.
_OUR_PREFIXES = "|".join(["", "de", "dis", "mis", "multi", "neuro", "tri", "un", "vari", "water"])
# Roots of -re words: centre, centres, centred, centring.
_RE = "calib cent fib goit lit meag met mit nit sab saltpet scept somb spect theat tit".split()
# Roots of -ise words; "-ise" alone (rise, promise) is left alone.
_ISE = (
    "apologis authoris capitalis centralis characteris civilis coloris criticis emphasis fertilis harmonis legalis"
    " liberalis localis memoris minimis mobilis modernis nationalis neutralis normalis organis popularis"
    " privatis realis recognis specialis standardis sterilis summaris symbolis sympathis visualis vocalis"
).split()
_ISE_ENDINGS = "e es ed ing er ers ation ations".split()
_YSE = "analys catalys dialys electrolys hydrolys paralys".split()
# Words that double their l before -ed or -ing only in British spelling.
_LL = (
    "cancel channel counsel dial dishevel duel equal fuel jewel label level marshal model panel parallel"
    " pedal quarrel ravel rival shovel signal snorkel total travel tunnel yodel"
).split()
_WORDS = {
    "acknowledgement": "acknowledgment",
    "aeroplane": "airplane",
    "aeroplanes": "airplanes",
    "ageing": "aging",
    "aluminium": "aluminum",
    "anaemia": "anemia",
    "anaemic": "anemic",
    "anaesthesia": "anesthesia",
    "anaesthetic": "anesthetic",
    "anaesthetics": "anesthetics",
    "analogue": "analog",
    "artefact": "artifact",
    "artefacts": "artifacts",
    "catalogue": "catalog",
    "catalogues": "catalogs",
    "catalogued": "cataloged",
    "cheque": "check",
    "cheques": "checks",
    "cosy": "cozy",
    "defence": "defense",
    "defences": "defenses",
    "diarrhoea": "diarrhea",
    "draught": "draft",
    # In JMdict "draughts" is the board game, next to "checkers (board game)".
    "draughts": "checkers",
    "encyclopaedia": "encyclopedia",
    "enrol": "enroll",
    "enrolment": "enrollment",
    "faeces": "feces",
    "foetal": "fetal",
    "foetus": "fetus",
    "fulfil": "fulfill",
    "fulfilment": "fulfillment",
    "gaol": "jail",
    "grey": "gray",
    "greyish": "grayish",
    "gynaecologist": "gynecologist",
    "gynaecology": "gynecology",
    "haemorrhage": "hemorrhage",
    "haemorrhoids": "hemorrhoids",
    "instalment": "installment",
    "instalments": "installments",
    "jewellery": "jewelry",
    "judgement": "judgment",
    "judgements": "judgments",
    "kerb": "curb",
    "leukaemia": "leukemia",
    "lustre": "luster",
    "licence": "license",
    "licences": "licenses",
    "liquorice": "licorice",
    "manoeuvre": "maneuver",
    "manoeuvres": "maneuvers",
    "manoeuvred": "maneuvered",
    "manoeuvring": "maneuvering",
    "maths": "math",
    "mediaeval": "medieval",
    "mould": "mold",
    "moulds": "molds",
    "moulded": "molded",
    "moulding": "molding",
    "mouldy": "moldy",
    "moustache": "mustache",
    "oedema": "edema",
    "oestrogen": "estrogen",
    "offence": "offense",
    "offences": "offenses",
    "orthopaedic": "orthopedic",
    "paediatric": "pediatric",
    "paediatrician": "pediatrician",
    "paediatrics": "pediatrics",
    "plough": "plow",
    "ploughs": "plows",
    "ploughed": "plowed",
    "ploughing": "plowing",
    "practise": "practice",
    "practised": "practiced",
    "practising": "practicing",
    "pretence": "pretense",
    "programme": "program",
    "programmes": "programs",
    "pyjamas": "pajamas",
    "sceptic": "skeptic",
    "sceptical": "skeptical",
    "scepticism": "skepticism",
    "skilful": "skillful",
    "skilfully": "skillfully",
    "speciality": "specialty",
    "storey": "story",
    "storeys": "stories",
    "sulphate": "sulfate",
    "sulphide": "sulfide",
    "sulphur": "sulfur",
    "sulphuric": "sulfuric",
    "tyre": "tire",
    "tyres": "tires",
    "wilful": "willful",
    "wilfully": "willfully",
    "woollen": "woolen",
    "yoghurt": "yogurt",
}
_FAMILIES = [
    (re.compile("^(" + _OUR_PREFIXES + ")(" + "|".join(_OUR) + ")"), lambda m: m[1] + m[2][:-3] + "or"),
    (
        re.compile("(" + "|".join(_RE) + ")(re|res|red|ring)$"),
        lambda m: m[1] + {"re": "er", "res": "ers", "red": "ered", "ring": "ering"}[m[2]],
    ),
    (re.compile("(" + "|".join(_ISE) + ")(" + "|".join(_ISE_ENDINGS) + ")$"), lambda m: m[1][:-1] + "z" + m[2]),
    (re.compile("(" + "|".join(_YSE) + ")(e|ed|ing|er|ers)$"), lambda m: m[1][:-1] + "z" + m[2]),
    (re.compile("(" + "|".join(_LL) + ")l(ed|ing|er|ers|ist|ists)$"), lambda m: m[1] + m[2]),
]


def american_word(word: str) -> str:
    """The American spelling of one word. Capitalized words are names (Labour Party, Earl Grey) and keep theirs."""
    if word[0].isupper() and not word.isupper():
        return word
    lower = word.lower()
    out = _WORDS.get(lower)
    if out is None:
        out = lower
        for pattern, fix in _FAMILIES:
            out = pattern.sub(fix, out)
    if out == lower:
        return word
    return out.upper() if word.isupper() and len(word) > 1 else out


def american(text: str, changed: dict[str, str] | None = None) -> str:
    """English text with British spellings made American, a whole word at a time; [changed] collects them.

    JMdict often gives the other spelling in brackets ("rumour (rumor)", "(colour, color)"), so a bracketed
    word that the change made, and that the text now has elsewhere, is dropped.
    """
    made: set[str] = set()

    def fix(m: re.Match) -> str:
        out = american_word(m[0])
        if out != m[0]:
            made.add(out.lower())
            if changed is not None:
                changed[m[0].lower()] = out.lower()
        return out

    text = re.sub(r"[A-Za-z]+", fix, text)
    if not made:
        return text

    def has(rest: str, word: str) -> bool:
        return re.search(r"(?<![a-z])" + word + r"(?![a-z])", rest.lower()) is not None

    def bracket(m: re.Match) -> str:
        items = m[1].split(", ")
        i = 0
        while i < len(items):
            word = items[i].lower()
            rest = text[: m.start()] + ", ".join(items[:i] + items[i + 1 :]) + text[m.end() :]
            if word in made and has(rest, word):
                del items[i]
            else:
                i += 1
        return "(" + ", ".join(items) + ")" if items else ""

    out = re.sub(r"\(([^()]*)\)", bracket, text)
    return re.sub(r"  +", " ", out).replace(" )", ")").strip()


def american_list(texts: list[str], changed: dict[str, str]) -> list[str]:
    """Each text made American, without the repeats that leaves ("colour; color", "checkers (board game); draughts")."""
    made = [(american(t, changed), t) for t in texts]
    # A changed text that another one already says, with a note in brackets, adds nothing.
    noted = {re.sub(r" *\([^()]*\)", "", out).strip() for out, _ in made if "(" in out}
    return list(dict.fromkeys(out for out, t in made if out == t or out not in noted))


# ---------------------------------------------------------------- build


@dataclass
class Build:
    words: list[Word]
    # JMdict entries that aren't on the JLPT lists, in id order.
    others: list[Word]
    furigana: dict[int, list | None]
    missing_furigana: list[Word]
    unlinked: list[JlptRow]
    suspect: list[tuple[JlptRow, dict]]
    collapsed: dict[int, list[JlptRow]]
    tags: dict[str, str]
    meta: dict[str, str]
    kanji: list[Kanji] = field(default_factory=list)


def suspect_links(rows: list[JlptRow], entries: dict[str, dict], overrides: dict) -> list[tuple[JlptRow, dict]]:
    """Kana-only rows that look linked to the wrong entry, with the entry they likely mean.

    A row is suspect when its entry has no common spelling and another entry
    spelled the same way is common and shares more words with the list's
    definition (ボタン linked to "tree peony", not "button"). Rows with an
    override for their entry have been looked at already.
    """
    by_kana: dict[str, list[dict]] = defaultdict(list)
    for e in entries.values():
        for k in e["kana"]:
            by_kana[k["text"]].append(e)

    def common(e: dict) -> bool:
        return any(f["common"] for f in e["kanji"] + e["kana"])

    def overlap(definition: set[str], e: dict) -> int:
        glosses = " ".join(g["text"] for s in e["sense"] for g in s["gloss"])
        return len(definition & set(re.findall(r"[a-z]{2,}", glosses.lower())))

    out = []
    for row in rows:
        entry = entries.get(row.seq)
        if row.kanji or entry is None or common(entry) or row.seq in overrides:
            continue
        definition = set(re.findall(r"[a-z]{2,}", row.definition.lower())) - {"to", "the", "of", "a", "an"}
        own = overlap(definition, entry)
        better = [e for e in by_kana[row.kana] if common(e) and overlap(definition, e) >= max(own, 1)]
        if better:
            out.append((row, max(better, key=lambda e: overlap(definition, e))))
    return out


def build(src: dict, overrides: dict[str, dict[str, str]], additions: list[dict] | None = None) -> Build:
    jmdict = src["jmdict"]
    entries = {e["id"]: e for e in jmdict["words"]}
    ranks = parse_frequency(src["frequency"])
    furigana = parse_furigana(src["furigana"])
    linked, unlinked = parse_jlpt(src["jlpt"])
    curated = parse_spellings(src["spellings"])
    owners = kana_owners(entries, ranks)

    # The lists link some kana-only words to a rarer entry with the same
    # spelling (コップ as "cop"); a link override moves those rows to the
    # entry they mean.
    relinked: dict[str, str] = {}
    for row in linked:
        target = overrides.get(row.seq, {}).get("link")
        if target:
            if target not in entries:
                raise SystemExit(f"overrides.csv: JMdict entry {target} not found")
            relinked[target] = row.seq
            row.seq = target
    suspect = suspect_links(linked, entries, overrides)

    by_seq: dict[str, list[JlptRow]] = defaultdict(list)
    for row in linked:
        by_seq[row.seq].append(row)

    words: list[Word] = []
    for seq, rows in by_seq.items():
        entry = entries.get(seq)
        if entry is None:
            raise SystemExit(f"JMdict entry {seq} ({rows[0].kanji or rows[0].kana}) not found; pin a matching JMdict release")
        word = select_word(entry, rows, curated, ranks, owners)
        if seq in relinked:
            word.notes.append(f"the list links {relinked[seq]}")
        if seq in overrides:
            word = apply_override(word, entry, overrides[seq], ranks)
            if word is None:
                continue
        words.append(word)

    # A level override on a word the lists leave out (コンビニ) puts it on the
    # study path like a listed word.
    for seq, fields in overrides.items():
        if seq in by_seq or "jlpt" not in fields:
            continue
        entry = entries.get(seq)
        if entry is None:
            raise SystemExit(f"overrides.csv: JMdict entry {seq} not found")
        word = apply_override(select_other(entry, ranks), entry, fields, ranks)
        if word is not None:
            words.append(word)

    # Number words are N5 whatever the lists say, unless an override set them.
    listed = {w.id for w in words}
    for w in words:
        if w.jlpt != 5 and "jlpt" not in overrides.get(str(w.id), {}) and number_word(entries[str(w.id)], w.freq_rank):
            w.relevel = f"N{w.jlpt} -> N5, number word"
            w.jlpt = 5
    for seq, entry in entries.items():
        fields = overrides.get(seq, {})
        if int(seq) in listed or "jlpt" in fields or fields.get("exclude"):
            continue
        word = select_other(entry, ranks)
        if not number_word(entry, word.freq_rank):
            continue
        if fields:
            word = apply_override(word, entry, fields, ranks)
        word.jlpt = 5
        word.relevel = "not listed -> N5, number word"
        words.append(word)

    words.sort(key=lambda w: (-w.jlpt, w.freq_rank or UNRANKED, w.id))

    additions = additions or []
    check_additions(additions, jmdict["words"])
    own = [select_other(a, ranks) for a in additions]

    listed = {w.id for w in words}
    others = sorted(
        [select_other(e, ranks) for e in jmdict["words"] if int(e["id"]) not in listed] + own,
        key=lambda w: w.id,
    )

    seg_by_id: dict[int, list | None] = {}
    missing: list[Word] = []
    for w in words:
        seg, ok = segments(w, furigana)
        seg_by_id[w.id] = seg
        if not ok:
            missing.append(w)
    for w in others:
        seg_by_id[w.id] = segments(w, furigana)[0]

    kanji = parse_kanji(src["kanjidic"], src["kanji_jlpt"], src["strokes"])

    spec = src["spec"]
    meta = {
        "schema_version": str(SCHEMA_VERSION),
        "jmdict_version": f"{jmdict['version']} ({jmdict['dictDate']})",
        "kanjidic_version": f"{src['kanjidic']['databaseVersion']} ({src['kanjidic']['dictDate']})",
        "attribution": "; ".join(
            f"{s['description']} ({s['license']}, {s['homepage']})" for s in spec.values()
        ),
    }
    return Build(
        words=words,
        others=others,
        furigana=seg_by_id,
        missing_furigana=missing,
        unlinked=unlinked,
        suspect=suspect,
        collapsed={int(seq): rows for seq, rows in by_seq.items() if len(rows) > 1},
        tags=jmdict["tags"],
        meta=meta,
        kanji=kanji,
    )


def write_db(result: Build, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        path.unlink()
    db = sqlite3.connect(path)
    try:
        db.executescript(SCHEMA)
        used_tags: set[str] = set()
        spellings: dict[str, str] = {}
        orders: list[int | None] = list(range(len(result.words))) + [None] * len(result.others)
        for order, w in zip(orders, result.words + result.others):
            seg = result.furigana[w.id]
            db.execute(
                "INSERT INTO word VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                (
                    w.id,
                    w.kanji,
                    w.kana,
                    int(w.usually_kana),
                    encode_furigana(seg) if seg else None,
                    w.jlpt,
                    w.freq_rank,
                    order,
                ),
            )
        # In the order the tables are keyed, so rows go in at the end.
        for w in sorted(result.words + result.others, key=lambda w: w.id):
            for i, (text, is_kana) in enumerate(w.forms):
                db.execute("INSERT INTO form VALUES (?, ?, ?, ?)", (w.id, i, text, int(is_kana)))
            for i, s in enumerate(w.senses):
                used_tags.update(s["partOfSpeech"])
                used_tags.update(s["misc"])
                db.execute(
                    "INSERT INTO sense VALUES (?, ?, ?, ?, ?, ?)",
                    (
                        w.id,
                        i,
                        json.dumps(s["partOfSpeech"]),
                        json.dumps(s["misc"]),
                        json.dumps(american_list([g["text"] for g in s["gloss"]], spellings), ensure_ascii=False),
                        american("; ".join(s["info"]), spellings) or None,
                    ),
                )
        for k in result.kanji:
            db.execute(
                "INSERT INTO kanji VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (
                    k.literal,
                    json.dumps(american_list(k.meanings, spellings), ensure_ascii=False),
                    json.dumps(k.onyomi, ensure_ascii=False),
                    json.dumps(k.kunyomi, ensure_ascii=False),
                    k.strokes,
                    k.grade,
                    k.jlpt,
                    k.freq_rank,
                    json.dumps(k.stroke_paths) if k.stroke_paths else None,
                ),
            )
        for code in sorted(used_tags):
            db.execute("INSERT INTO tag VALUES (?, ?)", (code, result.tags.get(code, code)))
        db.executemany("INSERT INTO spelling VALUES (?, ?)", sorted(spellings.items()))
        for key, value in sorted(result.meta.items()):
            db.execute("INSERT INTO meta VALUES (?, ?)", (key, value))
        db.execute(f"PRAGMA user_version = {SCHEMA_VERSION}")
        db.commit()
        db.execute("VACUUM")
    finally:
        db.close()


def content_digest(path: Path) -> str:
    """Hash of every row in a stable order, independent of SQLite file layout."""
    h = hashlib.sha256()
    db = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    try:
        tables = [r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name")]
        for t in tables:
            h.update(t.encode())
            for row in db.execute(f"SELECT * FROM {t} ORDER BY 1, 2"):
                h.update(json.dumps(row, ensure_ascii=False).encode())
    finally:
        db.close()
    return h.hexdigest()


def pack(chunk: bytes) -> bytes:
    """One part, xz-compressed with preset 9 and the extreme flag, its dictionary no bigger than the part:
    the app's decoder allocates the whole dictionary."""
    filters = [{"id": lzma.FILTER_LZMA2, "preset": 9 | lzma.PRESET_EXTREME, "dict_size": PART}]
    xz = lzma.compress(chunk, format=lzma.FORMAT_XZ, check=lzma.CHECK_CRC64, filters=filters)
    if lzma.decompress(xz) != chunk:
        raise RuntimeError("an xz part doesn't unpack to its bytes")
    return xz


def packed_parts(folder: Path) -> list[Path]:
    return sorted(folder.glob(PACKED.format("*")), key=lambda p: int(p.name.split(".")[2]))


def write_packed(db: Path) -> list[Path]:
    """Write the database's xz parts beside it, replacing any from an earlier build.

    Four 16 MiB parts come to 0.5 MB more than one xz stream, but a phone
    unpacks them about four times as fast. They're compressed side by side too.
    """
    data = db.read_bytes()
    with ProcessPoolExecutor() as pool:
        packed = list(pool.map(pack, [data[i:i + PART] for i in range(0, len(data), PART)]))
    for old in packed_parts(db.parent):
        old.unlink()
    paths = []
    for i, xz in enumerate(packed):
        path = db.with_name(PACKED.format(i))
        path.write_bytes(xz)
        paths.append(path)
    return paths


def level_counts(path: Path) -> dict[str, int]:
    """The words at each JLPT level, as the app's Dictionary.levelCounts counts them."""
    db = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    try:
        return {str(jlpt): n for jlpt, n in db.execute("SELECT jlpt, COUNT(*) FROM word WHERE jlpt > 0 GROUP BY jlpt ORDER BY jlpt")}
    finally:
        db.close()


def identity(path: Path, digest: str) -> str:
    """The content digest with the schema (indexes too, which the digest leaves out) and its version."""
    h = hashlib.sha256(digest.encode())
    db = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    try:
        h.update(str(db.execute("PRAGMA user_version").fetchone()[0]).encode())
        for row in db.execute("SELECT type, name, sql FROM sqlite_master ORDER BY type, name"):
            h.update(json.dumps(row, ensure_ascii=False).encode())
    finally:
        db.close()
    return h.hexdigest()


# ---------------------------------------------------------------- report


def reported_digest(path: Path) -> str | None:
    if not path.exists():
        return None
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("Content digest: `"):
            return line.split("`")[1]
    return None


def write_report(result: Build, digest: str, path: Path) -> None:
    words = result.words
    by_level = Counter(w.jlpt for w in words)
    lines = [
        "# Dictionary build report",
        "",
        "Generated by `build_dictionary.py`. Do not edit by hand.",
        "",
        f"Content digest: `{digest}`",
        "",
        "| Level | Words | Shown in kanji | Shown in kana | No frequency rank |",
        "| --- | --- | --- | --- | --- |",
    ]
    for level in sorted(by_level, reverse=True):
        ws = [w for w in words if w.jlpt == level]
        kanji = sum(1 for w in ws if w.kanji and not w.usually_kana)
        lines.append(
            f"| N{level} | {len(ws)} | {kanji} | {len(ws) - kanji} | {sum(1 for w in ws if w.freq_rank is None)} |"
        )
    kanji_total = sum(1 for w in words if w.kanji and not w.usually_kana)
    lines.append(
        f"| All | {len(words)} | {kanji_total} | {len(words) - kanji_total} | {sum(1 for w in words if w.freq_rank is None)} |"
    )
    others = result.others
    other_kanji = sum(1 for w in others if w.kanji and not w.usually_kana)
    lines += [
        "",
        f"Other JMdict words, for lookups while reading: {len(others)}"
        f" ({other_kanji} shown in kanji, {sum(1 for w in others if w.freq_rank is not None)} with a frequency rank).",
    ]

    kanji_levels = Counter(k.jlpt for k in result.kanji)
    lines += [
        "",
        f"Kanji: {len(result.kanji)} from KANJIDIC2, {sum(1 for k in result.kanji if k.stroke_paths)} with KanjiVG strokes.",
        "",
        "| Level | Kanji | Without strokes |",
        "| --- | --- | --- |",
    ]
    for level in (5, 4, 3, 2, 1):
        ks = [k for k in result.kanji if k.jlpt == level]
        missing = [k.literal for k in ks if not k.stroke_paths]
        lines.append(f"| N{level} | {kanji_levels[level]} | {', '.join(missing) or 'None'} |")

    def word_label(w: Word) -> str:
        return f"{w.kanji}【{w.kana}】" if w.kanji else w.kana

    lines += [
        "",
        f"## JLPT rows without a JMdict link ({len(result.unlinked)}, dropped)",
        "",
        "These are single-kanji entries in Waller's N1 list rather than words.",
        "",
        ", ".join(f"{r.kanji or r.kana}【{r.kana}】" for r in result.unlinked) or "None",
        "",
        f"## Entries listed more than once ({len(result.collapsed)}, kept at the easiest level)",
        "",
        "JMdict treats these as one word, so they become one card. The other spellings stay searchable.",
        "",
        "| JMdict id | Rows (level: spelling) |",
        "| --- | --- |",
    ]
    for seq, rows in sorted(result.collapsed.items(), key=lambda kv: (-kv[1][0].level, kv[0])):
        lines.append(f"| {seq} | " + ", ".join(f"N{r.level}: {r.kanji or r.kana}【{r.kana}】" for r in rows) + " |")

    lines += [
        "",
        f"## Kana-only rows that may be linked to the wrong entry ({len(result.suspect)})",
        "",
        "Fix each with a link or exclude override in overrides.csv.",
        "",
    ]
    lines += [
        f"- N{r.level} {r.kana} ({r.definition}) is linked to {r.seq}; likely {e['id']}"
        for r, e in result.suspect
    ] or ["None"]

    own = [w for w in others if w.id >= OWN_IDS]
    lines += [
        "",
        f"## Our own words ({len(own)})",
        "",
        "Words JMdict lacks, from additions.csv. Counted among the other words above.",
        "",
    ]
    lines += [f"- {w.id} {word_label(w)}: {'; '.join(g['text'] for g in w.senses[0]['gloss'])}" for w in own] or ["None"]

    noted = [w for w in words if w.notes]
    lines += [
        "",
        f"## Spelling and reading adjustments ({len(noted)})",
        "",
        "| JMdict id | Level | Shown as | What changed |",
        "| --- | --- | --- | --- |",
    ]
    for w in sorted(noted, key=lambda w: (-w.jlpt, w.id)):
        lines.append(f"| {w.id} | N{w.jlpt} | {word_label(w)} | {'; '.join(w.notes)} |")

    relevelled = [w for w in words if w.relevel]
    lines += [
        "",
        f"## Level overrides ({len(relevelled)})",
        "",
        "Levels set by hand in overrides.csv, and number words made N5 by rule (`COUNTERS`, #1216).",
        "",
        "| JMdict id | Shown as | Level |",
        "| --- | --- | --- |",
    ]
    for w in sorted(relevelled, key=lambda w: (-w.jlpt, w.id)):
        lines.append(f"| {w.id} | {word_label(w)} | {w.relevel} |")

    # The lists put most greetings at N3 or N2 (#278), so a common
    # interjection rated that high is worth a look.
    interjections = [
        w for w in words
        if 1 <= w.jlpt <= 3 and not w.relevel and (w.freq_rank or UNRANKED) <= COMMON_INTERJECTION_RANK
        and w.senses and "int" in w.senses[0]["partOfSpeech"]
    ]
    lines += [
        "",
        f"## Common interjections at N3 or harder ({len(interjections)})",
        "",
        f"Frequency rank {COMMON_INTERJECTION_RANK} or better, no level override. Greetings a beginner"
        " learns first belong at N5 with a jlpt override in overrides.csv.",
        "",
    ]
    lines += [
        f"- {w.id} {word_label(w)}: N{w.jlpt}, rank {w.freq_rank}"
        for w in sorted(interjections, key=lambda w: w.freq_rank or UNRANKED)
    ] or ["None"]

    common = very_common_above_n5(words)
    lines += [
        "",
        f"## Very common words rated N4 or harder ({len(common)})",
        "",
        f"Frequency rank {VERY_COMMON_RANK} or better, no level override. A word every beginner course"
        " teaches belongs at N5 with a jlpt override in overrides.csv; the rest are honestly harder.",
        "",
    ]
    lines += [f"- {w.id} {word_label(w)}: N{w.jlpt}, rank {w.freq_rank}" for w in common] or ["None"]

    plain = plain_above_polite(words, result.others)
    lines += [
        "",
        f"## Plain forms rated above their N5 polite form ({len(plain)})",
        "",
        f"The polite form is N5 but its plain spelling isn't, has frequency rank {PLAIN_FORM_RANK} or better"
        " and no level override (お母さん and 母)."
        " Often the plain word is a different, harder one (お金 and 金【きん】); when it's the same word"
        " a beginner learns, give it a jlpt override in overrides.csv.",
        "",
    ]
    lines += [
        f"- {word_label(p)} ({p.id}) -> {w.id} {word_label(w)}: {f'N{w.jlpt}' if w.jlpt else 'not listed'}, rank {w.freq_rank}"
        for p, w in plain
    ] or ["None"]

    lines += [
        "",
        f"## Kanji spellings with no furigana alignment ({len(result.missing_furigana)})",
        "",
        "The whole reading is placed over the whole spelling for these.",
        "",
        ", ".join(f"{word_label(w)} ({w.id})" for w in result.missing_furigana) or "None",
        "",
    ]
    path.write_text("\n".join(lines), encoding="utf-8")


# ---------------------------------------------------------------- main


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="rebuild and fail if the committed database differs")
    parser.add_argument("--cache", type=Path, default=CACHE, help="download cache directory")
    args = parser.parse_args()

    result = build(load_sources(args.cache), parse_overrides(OVERRIDES), parse_additions(ADDITIONS))

    if args.check:
        with tempfile.TemporaryDirectory() as tmp:
            fresh = Path(tmp) / "dictionary.db"
            write_db(result, fresh)
            rebuilt = content_digest(fresh)
        recorded = reported_digest(REPORT)
        if rebuilt != recorded:
            print(f"build_report.md is stale: it records {recorded}, the build gives {rebuilt}", file=sys.stderr)
            return 1
        print(f"build_report.md is up to date ({rebuilt})")
        return 0

    write_db(result, OUTPUT)
    digest = content_digest(OUTPUT)
    # The identity last, so a build cut short never ships an old copy under a new identity.
    parts = write_packed(OUTPUT)
    COUNTS.write_text(json.dumps(level_counts(OUTPUT)) + "\n", encoding="utf-8")
    IDENTITY.write_text(identity(OUTPUT, digest) + "\n", encoding="utf-8")
    write_report(result, digest, REPORT)
    print(
        f"wrote {OUTPUT.relative_to(REPO)}: {len(result.words)} JLPT words, {len(result.others)} others, "
        f"{OUTPUT.stat().st_size // 1024} KiB"
    )
    print(f"wrote {len(parts)} xz parts: {sum(p.stat().st_size for p in parts) // 1024} KiB")
    print(f"wrote {COUNTS.relative_to(REPO)}")
    print(f"wrote {IDENTITY.relative_to(REPO)}")
    print(f"wrote {REPORT.relative_to(REPO)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
