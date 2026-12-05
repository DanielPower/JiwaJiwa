#!/usr/bin/env python3
"""Writes the app's fonts: the story fonts, Zen Old Mincho and Zen Maru Gothic, cut down to the characters
they can draw, and Zen Kaku Gothic New, which draws the dictionary and anything typed, with every character.

Run by hand, with the dictionary built (python3 tools/dictionary/build_dictionary.py) and uv installed:

    python3 tools/fonts/subset.py

It keeps every character of the sources in sources.txt, all Jōyō kanji (so a new story rarely needs a
rerun), kana, ASCII and CJK punctuation, with all layout features (vertical text needs vert and vrt2),
and writes the two story fonts into app/src/main/res/font and the characters it asked for into chars.txt.
Zen Kaku Gothic New keeps all its glyphs and only loses what the app never reads, mostly the glyph names.
All four fonts' checksums go into fonts.sha256. Commit what changed. core's FontSubsetTest fails when the
sources use a character chars.txt lacks. The originals are downloaded from pinned commits of google/fonts.
"""

import hashlib
import json
import re
import sqlite3
import subprocess
import sys
import tempfile
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
CACHE = HERE / ".cache"
DICTIONARY = ROOT / "app/src/main/assets/databases/dictionary.db"
FONT_DIR = ROOT / "app/src/main/res/font"
FONTTOOLS = "fonttools==4.60.1"

UPSTREAM = "https://raw.githubusercontent.com/google/fonts/{commit}/ofl/{path}"
FONTS = {
    "zen_old_mincho_regular.ttf": (
        "dac28ca2a883c27a817104b72bfa8d5e7e973954",
        "zenoldmincho/ZenOldMincho-Regular.ttf",
        "4c051a78a21c4e8e9dccf1c754776d33f356b8cc6ef95d9b64761b9bae814b84",
    ),
    "zen_maru_gothic_regular.ttf": (
        "633bf7f8bd80897a8c2680385c53fb0ac4399f6e",
        "zenmarugothic/ZenMaruGothic-Regular.ttf",
        "a0c0b53543e0993ae2225e629c833f3d51495ad31720694ff112ce4ce11111ef",
    ),
}
# Never cut down: dictionary entries and user-typed text can need any of its characters.
WHOLE_FONTS = {
    "zen_kaku_gothic_new_regular.ttf": (
        "ba225958c40ae6268a256861d80355a84b26e535",
        "zenkakugothicnew/ZenKakuGothicNew-Regular.ttf",
        "b840cd07a67d89cacca44249ae49aa99ee7640eb5ce623be8d8983d6aabac801",
    ),
    "zen_kaku_gothic_new_bold.ttf": (
        "ba225958c40ae6268a256861d80355a84b26e535",
        "zenkakugothicnew/ZenKakuGothicNew-Bold.ttf",
        "0081cedabc4921982fcd061f845a005664ac7fb642af2dd34b4007bc63ccd235",
    ),
}
# Every layout feature, and the names that carry the copyright and licence. pyftsubset drops glyph names
# by default; Android draws without hinting these CJK outlines, so any a font brings goes too.
OPTIONS = [
    "--layout-features=*", "--name-IDs=*", "--name-languages=*", "--name-legacy",
    "--notdef-outline", "--no-hinting",
]

# ASCII (romaji and English); general punctuation, quotes, dashes and dots; CJK punctuation, hiragana
# and katakana; katakana phonetic extensions; full-width and half-width forms.
RANGES = [(0x20, 0x7E), (0xB7, 0xB7), (0x2010, 0x2027), (0x3000, 0x30FF), (0x31F0, 0x31FF), (0xFF00, 0xFFEF)]

# A Kotlin string or character, kept, or a comment, dropped.
KOTLIN = re.compile(r'("""[\s\S]*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])+\')|//[^\n]*|/\*[\s\S]*?\*/')


def strings(value):
    if isinstance(value, str):
        yield value
    elif isinstance(value, list):
        for item in value:
            yield from strings(item)
    elif isinstance(value, dict):
        for key, item in value.items():
            yield key
            yield from strings(item)


def source_text():
    for line in (HERE / "sources.txt").read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        path = ROOT / line
        if path.is_dir():
            for file in sorted(path.rglob("*.json")):
                yield from strings(json.loads(file.read_text(encoding="utf-8")))
        else:
            yield KOTLIN.sub(lambda m: m.group(1) or "", path.read_text(encoding="utf-8"))


def joyo():
    if not DICTIONARY.exists():
        sys.exit("Build the dictionary first: python3 tools/dictionary/build_dictionary.py")
    with sqlite3.connect(DICTIONARY) as db:
        # KANJIDIC2 grades 1 to 6 are taught in primary school and 8 is the rest of the Jōyō list.
        kanji = [row[0] for row in db.execute("SELECT literal FROM kanji WHERE grade BETWEEN 1 AND 8")]
    if len(kanji) < 2100:
        sys.exit(f"Only {len(kanji)} Jōyō kanji in the dictionary")
    return kanji


def original(name):
    commit, path, digest = (FONTS | WHOLE_FONTS)[name]
    file = CACHE / name
    if not file.exists() or hashlib.sha256(file.read_bytes()).hexdigest() != digest:
        CACHE.mkdir(exist_ok=True)
        with urllib.request.urlopen(UPSTREAM.format(commit=commit, path=path)) as response:
            data = response.read()
        if hashlib.sha256(data).hexdigest() != digest:
            sys.exit(f"{name}: the download doesn't match its pinned checksum")
        file.write_bytes(data)
    return file


def fonttools(*args):
    return subprocess.run(["uvx", "--from", FONTTOOLS, *args], check=True, capture_output=True, text=True).stdout


def codepoints(font):
    """The characters a font has, from its cmap."""
    with tempfile.TemporaryDirectory() as tmp:
        out = Path(tmp) / "cmap.ttx"
        fonttools("ttx", "-q", "-t", "cmap", "-o", str(out), str(font))
        return {int(code, 16) for code in re.findall(r'<map code="0x([0-9a-f]+)"', out.read_text(encoding="utf-8"))}


def main():
    used = {c for text in source_text() for c in text if c >= " "}
    chars = used | set(joyo()) | {chr(c) for first, last in RANGES for c in range(first, last + 1)}
    ordered = "".join(sorted(chars))
    (HERE / "chars.txt").write_text(
        "".join(ordered[i : i + 64] + "\n" for i in range(0, len(ordered), 64)), encoding="utf-8"
    )
    sums = []

    def write(name, full, *keep):
        out = FONT_DIR / name
        fonttools("pyftsubset", str(full), *keep, f"--output-file={out}", *OPTIONS)
        sums.append(f"{hashlib.sha256(out.read_bytes()).hexdigest()}  app/src/main/res/font/{name}\n")
        print(f"{name}: {full.stat().st_size} -> {out.stat().st_size} bytes")

    with tempfile.TemporaryDirectory() as tmp:
        wanted = Path(tmp) / "wanted.txt"
        wanted.write_text(ordered, encoding="utf-8")
        for name in FONTS:
            full = original(name)
            write(name, full, f"--text-file={wanted}")
            missing = sorted(used - {chr(c) for c in codepoints(full)})
            if missing:
                print(f"{name}: not in the full font, so the phone's own font draws them: {' '.join(missing)}")
    for name in WHOLE_FONTS:
        write(name, original(name), "--glyphs=*", "--unicodes=*")
    (HERE / "fonts.sha256").write_text("".join(sums), encoding="utf-8")
    print(f"{len(chars)} characters asked for, {len(used)} of them used by the sources")


if __name__ == "__main__":
    main()
