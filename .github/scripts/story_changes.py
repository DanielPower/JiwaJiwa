"""Lists what changed in each chapter's new words, lessons and kana between two
sets of story reports (core/build/reports/stories), as Markdown, and flags
a change that leaves a chapter over its allowance of new words. A change to the
zero-to-N5 plan (tools/stories/plan.json, #1350) comes first, a line for each
setting that moved. Prints nothing when nothing moved.

    python3 .github/scripts/story_changes.py <base reports> <head reports>

It reads each side's changes.json, which `:core:stories` writes from the same
data as the summaries (StoryTools.changes), so rewording a summary can't hide a
change. A side from before changes.json (main, on the pull request that adds
it) is read from its summaries instead.
"""
import json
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
    path = Path(reports) / "changes.json"
    if not path.exists():
        return summaries(reports)
    return {
        chapter: {"New words": c["words"], "Lessons": c["lessons"], "Kana": c["kana"], "allowance": (c["new"], c["allowed"])}
        for chapter, c in json.loads(path.read_text(encoding="utf-8"))["chapters"].items()
    }


def summaries(reports):
    """chapters(), read from the summaries of a side from before changes.json."""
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


def plan(reports):
    """The plan as changes.json carries it, or {} for a side without one."""
    path = Path(reports) / "changes.json"
    if not path.exists():
        return {}
    return json.loads(path.read_text(encoding="utf-8")).get("plan") or {}


def plan_changes(base, head):
    """A line for each of the plan's settings that changed, by key, "about" left out, as compact JSON."""
    def show(value):
        return "(none)" if value is None else json.dumps(value, ensure_ascii=False, separators=(", ", ": "))

    moved = [
        f"  - {key}: {show(base.get(key))} → {show(head.get(key))}"
        for key in sorted((base.keys() | head.keys()) - {"about"})
        if base.get(key) != head.get(key)
    ]
    return "\n".join(["- ⚠️ `tools/stories/plan.json` changed"] + moved) if moved else ""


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
    parts = [plan_changes(plan(sys.argv[1]), plan(sys.argv[2])), changes(chapters(sys.argv[1]), chapters(sys.argv[2]))]
    print("\n".join(p for p in parts if p))
