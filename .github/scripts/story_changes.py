"""Lists what changed in each chapter's new words, lessons and kana between two
sets of story summaries (core/build/reports/stories), as Markdown, and flags
a change that leaves a chapter over its allowance of new words. Prints nothing
when nothing moved.

    python3 .github/scripts/story_changes.py <base reports> <head reports>
"""
import re
import sys
from pathlib import Path

CHAPTER = re.compile(r"### \d+\. .* \(`([^`]+)`\)$")
LESSON = re.compile(r"- Teaches (.+) \(`[^`]+`\)\.$")
# A word and what's said of it, such as 来る (くる, N5).
WORD = re.compile(r"(.+? \([^()]*\))(?:, |\.$)")
ALLOWANCE = re.compile(r"- \d+ words; (\d+) new of (\d+) allowed\.$")
KINDS = ("New words", "Lessons", "Kana")


def chapters(reports):
    """Each chapter's new words, lessons, kana and allowance, by chapter id."""
    files = [f for f in sorted(Path(reports).glob("*.md")) if f.name != "coverage.md"]
    if not files:
        sys.exit(f"no story summaries in {reports}")
    out = {}
    for file in files:
        chapter = None
        for line in file.read_text(encoding="utf-8").splitlines():
            if line.startswith("## "):
                chapter = None
            elif m := CHAPTER.match(line):
                chapter = out[m[1]] = {kind: [] for kind in KINDS} | {"allowance": None}
            elif chapter is None:
                continue
            elif m := ALLOWANCE.match(line):
                chapter["allowance"] = (int(m[1]), int(m[2]))
            elif m := LESSON.match(line):
                chapter["Lessons"].append(m[1])
            elif line.startswith("- New: "):
                chapter["New words"] = WORD.findall(line.removeprefix("- New: "))
            elif line.startswith("- New kana: "):
                chapter["Kana"] = line.removeprefix("- New kana: ").removesuffix(".").split()
    return out


def changes(base, head):
    lines = []
    for chapter in sorted(base.keys() | head.keys()):
        before, after = base.get(chapter), head.get(chapter)
        moved = []
        for kind in KINDS:
            old, new = (before or {}).get(kind, []), (after or {}).get(kind, [])
            parts = [f"+ {x}" for x in new if x not in old] + [f"− {x}" for x in old if x not in new]
            if parts:
                moved.append(f"  - {kind}: {'; '.join(parts)}")
        count = (after or {}).get("allowance")
        if count and count[0] > count[1] and count != (before or {}).get("allowance"):
            moved.append(f"  - ⚠️ Over its allowance: {count[0]} new words, {count[1]} allowed")
        note = " (new chapter)" if before is None else " (removed)" if after is None else ""
        if moved or note:
            lines += [f"- `{chapter}`{note}"] + moved
    return "\n".join(lines)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    print(changes(chapters(sys.argv[1]), chapters(sys.argv[2])))
