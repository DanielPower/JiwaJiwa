"""Tests for story_changes.py: python3 -m unittest discover .github/scripts"""
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import story_changes  # noqa: E402


def reports(chapters, plan=None):
    """A reports folder with changes.json for [chapters]: id to (words, lessons, kana, new, allowed), and [plan]."""
    folder = Path(tempfile.mkdtemp())
    out = {
        id: {"words": words, "lessons": lessons, "kana": kana, "new": new, "allowed": allowed}
        for id, (words, lessons, kana, new, allowed) in chapters.items()
    }
    changes = {"chapters": out} | ({"plan": plan} if plan is not None else {})
    (folder / "changes.json").write_text(json.dumps(changes, ensure_ascii=False), encoding="utf-8")
    return folder


class StoryChangesTest(unittest.TestCase):
    def test_nothing_moved_prints_nothing(self):
        side = {"trip/a": (["猫 (ねこ, N5)"], ["は"], ["ね"], 1, 3)}
        self.assertEqual("", story_changes.changes(story_changes.chapters(reports(side)), story_changes.chapters(reports(side))))

    def test_an_added_word_a_removed_lesson_a_new_chapter_and_over_the_allowance(self):
        base = reports({"trip/a": (["猫 (ねこ, N5)"], ["は"], [], 1, 3)})
        head = reports({
            "trip/a": (["猫 (ねこ, N5)", "犬 (いぬ, N5)", "鳥 (とり, N5)", "魚 (さかな, N5)"], [], [], 4, 3),
            "trip/b": ([], [], ["ぬ"], 0, 3),
        })
        self.assertEqual(
            "\n".join([
                "- `trip/a`",
                "  - New words: + 犬 (いぬ, N5); + 鳥 (とり, N5); + 魚 (さかな, N5)",
                "  - Lessons: − は",
                "  - ⚠️ Over its allowance: 4 new words, 3 allowed",
                "- `trip/b` (new chapter)",
                "  - Kana: + ぬ",
            ]),
            story_changes.changes(story_changes.chapters(base), story_changes.chapters(head)),
        )

    def test_a_removed_chapter(self):
        base = reports({"trip/a": ([], [], [], 0, 3), "trip/b": ([], [], [], 0, 3)})
        head = reports({"trip/a": ([], [], [], 0, 3)})
        self.assertEqual("- `trip/b` (removed)", story_changes.changes(story_changes.chapters(base), story_changes.chapters(head)))

    def test_a_changed_plan_names_each_setting_that_moved(self):
        before = {"about": "A", "n5_by": "band-end", "n4_early": ["n-desu"], "known": {"plan-n5-late": {"no-nominal": "#1"}}}
        after = {"about": "B", "n5_by": "the-band/the-festival", "n4_early": ["n-desu"], "known": {}}
        self.assertEqual(
            "\n".join([
                "- ⚠️ `tools/stories/plan.json` changed",
                '  - known: {"plan-n5-late": {"no-nominal": "#1"}} → {}',
                '  - n5_by: "band-end" → "the-band/the-festival"',
            ]),
            story_changes.plan_changes(story_changes.plan(reports({}, before)), story_changes.plan(reports({}, after))),
        )

    def test_an_unchanged_plan_or_a_side_without_one_says_nothing_but_a_new_plan_does(self):
        plan = {"n5_by": "band-end"}
        self.assertEqual("", story_changes.plan_changes(story_changes.plan(reports({}, plan)), story_changes.plan(reports({}, plan))))
        self.assertEqual("", story_changes.plan_changes(story_changes.plan(reports({})), story_changes.plan(reports({}))))
        self.assertEqual(
            '- ⚠️ `tools/stories/plan.json` changed\n  - n5_by: (none) → "band-end"',
            story_changes.plan_changes(story_changes.plan(reports({})), story_changes.plan(reports({}, plan))),
        )

    def test_a_side_without_changes_json_is_read_from_its_summaries(self):
        folder = Path(tempfile.mkdtemp())
        (folder / "trip.md").write_text("\n".join([
            "# Trip",
            "## Chapters",
            "### 1. A (`trip/a`)",
            "",
            "Plot.",
            "",
            "- 12 words; 2 new of 3 allowed.",
            "- Teaches は (`wa`).",
            "- New: 猫 (ねこ, N5), ある (N5).",
            "- New kana: ね こ.",
            "## Known at the end",
        ]), encoding="utf-8")
        self.assertEqual(
            {"trip/a": {"New words": ["猫 (ねこ, N5)", "ある (N5)"], "Lessons": ["は"], "Kana": ["ね", "こ"], "allowance": (2, 3)}},
            story_changes.chapters(folder),
        )


if __name__ == "__main__":
    unittest.main()
