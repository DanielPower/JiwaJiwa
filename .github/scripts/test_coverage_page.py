"""Tests for coverage_page.py's history: python3 -m unittest discover .github/scripts"""
import csv
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import coverage_page  # noqa: E402


def row_file(fields):
    path = Path(tempfile.mkdtemp()) / "coverage.csv"
    with open(path, "w", newline="") as f:
        w = csv.DictWriter(f, list(fields))
        w.writeheader()
        w.writerow(fields)
    return path


def read(history):
    with open(history, newline="") as f:
        reader = csv.DictReader(f)
        return reader.fieldnames, list(reader)


class AppendTest(unittest.TestCase):
    def test_a_new_column_widens_the_header_and_leaves_older_rows_blank(self):
        history = Path(tempfile.mkdtemp()) / "history.csv"
        coverage_page.append(history, row_file({"all_n5": "10"}), "aaa", "2026-12-01")
        coverage_page.append(history, row_file({"all_n5": "12", "all_n4": "3"}), "bbb", "2026-12-02")
        header, rows = read(history)
        self.assertEqual(["date", "commit", "all_n5", "measured", "all_n4"], header)
        self.assertEqual([("aaa", "10", ""), ("bbb", "12", "3")], [(r["commit"], r["all_n5"], r["all_n4"]) for r in rows])

    def test_a_commit_run_again_replaces_its_row(self):
        history = Path(tempfile.mkdtemp()) / "history.csv"
        coverage_page.append(history, row_file({"all_n5": "10"}), "aaa", "2026-12-01")
        coverage_page.append(history, row_file({"all_n5": "11"}), "bbb", "2026-12-02")
        rows = coverage_page.append(history, row_file({"all_n5": "13"}), "bbb", "2026-12-03")
        self.assertEqual([("aaa", "10"), ("bbb", "13")], [(r["commit"], r["all_n5"]) for r in rows])
        self.assertEqual([("aaa", "10", "live"), ("bbb", "13", "live")], [(r["commit"], r["all_n5"], r["measured"]) for r in read(history)[1]])


if __name__ == "__main__":
    unittest.main()
