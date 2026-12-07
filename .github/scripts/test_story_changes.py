"""Tests for story_changes.py: python3 -m unittest discover .github/scripts"""
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import story_changes  # noqa: E402


def reports(chapters):
    """A reports folder with changes.json for [chapters]: id to (words, lessons, kana, new, allowed)."""
    folder = Path(tempfile.mkdtemp())
    out = {
        id: {"words": words, "lessons": lessons, "kana": kana, "new": new, "allowed": allowed}
        for id, (words, lessons, kana, new, allowed) in chapters.items()
    }
    (folder / "changes.json").write_text(json.dumps({"chapters": out}, ensure_ascii=False), encoding="utf-8")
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
