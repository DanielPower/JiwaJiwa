#!/usr/bin/env python3
"""Rewrites every story.json header to the library's format (#704).

    python3 tools/stories/headers.py

Each story gets a "kind" and a "level". A library story's "after" becomes its
"from", and it gets "genres", and "setting": "foundation" where it's set in the
foundation's scenes with its cast. The old "side" flag goes: kinds replace it
(#705). Only the header lines change; the rest of
each file is kept as written. Running it again changes nothing, and a header
already written is kept, so after a rebase, take main's story.json files and
run it again rather than resolving conflicts by hand.
"""

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent

# #684, section 7: these bring in a lesson of their own, so they start at the foundation's end.
MOVED = {"summer-in-hokkaido", "bakery-on-the-hill", "harus-first-apartment", "dads-first-race", "grandmas-eightieth"}

# The Lesson Planner's picks (#709, with its correction; #684 for the branches), primary genre first.
GENRES = {
    "everyday": """rush-hour day-off all-nighter tanaka-sans-day-off kentas-weekend tanakas-lesson
        alexs-first-morning the-last-night soras-coffee hokkaido-snow tanaka-sans-morning the-new-suit
        last-summer sora-makes-coffee daichis-words daichis-bag rainy-day-at-the-shop moms-call
        rainy-weekend mihos-reader past-my-stop new-strings soras-first-term harus-first-apartment
        dads-first-race""",
    "everyday food": "late-practice after-the-festival the-hot-day grandmas-eightieth",
    "everyday travel": "takao mountain-day all-of-it summer-in-hokkaido mountain-inn",
    "food": """konbini-run celebration-ramen the-wait hot-day ramen-for-kenta a-busy-night kentas-lunch
        bakery-on-the-hill""",
    "food everyday": "mom-at-the-shop the-managers-memory",
    "mystery everyday": """missing-manga the-missing-eggs wheres-yuki drums-next-door the-other-entry
        the-missing-ice-cream soras-secret""",
}

# Library stories that aren't side stories but are set in the foundation with its cast. Side stories all are.
FOUNDATION_SET = {"soras-first-term", "summer-in-hokkaido"}

# The header keys this writes. On a library story, "from" also replaces "after".
WRITTEN = ("kind", "from", "genres", "level", "setting")

# Keys no header keeps: "side" (#705), which kinds replace.
DROPPED = ("side",)


def genres_by_story():
    return {story: genres.split() for genres, ids in GENRES.items() for story in ids.split()}


def header(story, meta, points, order, genres):
    """The fields [story]'s header should have, in the order they're written."""
    after = meta.get("after", [])
    kind = meta.get("kind") or (
        "prologue" if meta.get("prologue") else "library" if meta.get("side") or any("/" in a for a in after) else "foundation"
    )
    out = {"kind": kind}
    if kind != "library":
        out["level"] = meta.get("level") or ("N4" if kind == "core" else "N5")
        return out
    if story in MOVED:
        out["from"] = "foundation-end"
    elif "from" in meta:
        out["from"] = meta["from"]
    else:
        assert len(after) == 1, f"{story}: a library story starts from one chapter"
        out["from"] = after[0]
    named = meta.get("genres") or genres.get(story)
    if named:
        out["genres"] = named
    else:
        print(f"{story}: no genres; add them to its story.json", file=sys.stderr)
    # N4 from the foundation's end on, as the tools work it out when it's left out.
    start = points.get(out["from"], out["from"])
    start = start if "/" in start else order[start][-1]
    chapters = [c for ids in order.values() for c in ids]
    end = points["foundation-end"]
    end = end if "/" in end else order[end][-1]
    out["level"] = meta.get("level") or ("N4" if chapters.index(start) >= chapters.index(end) else "N5")
    setting = meta.get("setting") or ("foundation" if meta.get("side") or story in FOUNDATION_SET else None)
    if setting:
        out["setting"] = setting
    return out


def rewrite(text, fields):
    """[text], a story.json, with its WRITTEN keys (a library story's "after" too) replaced by [fields], put after its blurb."""
    lines = text.rstrip("\n").split("\n")
    assert lines[0] == "{" and lines[-1] == "}"
    entries = []  # each top-level key with its lines, without the comma after them
    for line in lines[1:-1]:
        key = re.match(r'  "([^"]+)"\s*:', line)
        if key:
            entries.append((key[1], [line]))
        else:
            entries[-1][1].append(line)
    for _, block in entries:
        block[-1] = block[-1].rstrip().removesuffix(",")
    old = json.loads(text)
    gone = WRITTEN + DROPPED + (("after",) if fields["kind"] == "library" else ())
    kept = [(k, block) for k, block in entries if k not in gone]
    new = []
    for key, value in fields.items():
        # A value that doesn't change keeps its lines.
        same = [block for k, block in entries if k == key and old[k] == value]
        new.append((key, same[0] if same else [f'  "{key}": {json.dumps(value, ensure_ascii=False)}']))
    at = [k for k, _ in kept].index("blurb") + 1
    kept[at:at] = new
    out = "{\n" + ",\n".join("\n".join(block) for _, block in kept) + "\n}\n"
    assert json.loads(out) == {**{k: v for k, v in old.items() if k not in gone}, **fields}
    return out


def main():
    listing = json.loads((ROOT / "stories.json").read_text(encoding="utf-8"))
    ids, points = listing["stories"], listing["points"]
    files = {i: ROOT / "series" / i / "story.json" for i in ids}
    metas = {i: json.loads(f.read_text(encoding="utf-8")) for i, f in files.items()}
    order = {i: [c if "/" in c else f"{i}/{c}" for c in m["chapters"]] for i, m in metas.items()}
    genres = genres_by_story()
    missing = (set(genres) | MOVED | FOUNDATION_SET) - set(ids)
    assert not missing, f"no such story: {sorted(missing)}"
    changed = 0
    for story, file in files.items():
        text = file.read_text(encoding="utf-8")
        out = rewrite(text, header(story, metas[story], points, order, genres))
        if out != text:
            file.write_text(out, encoding="utf-8")
            changed += 1
    print(f"rewrote {changed} of {len(files)} story.json files")


if __name__ == "__main__":
    main()
