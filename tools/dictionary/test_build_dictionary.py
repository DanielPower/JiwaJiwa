"""Tests for build_dictionary.py on small hand-made inputs.

Run with: python3 -m unittest discover tools/dictionary
"""

import json
import lzma
import sqlite3
import tempfile
import unittest
from pathlib import Path

import build_dictionary as bd


def kanji(text, common=True, tags=()):
    return {"text": text, "common": common, "tags": list(tags)}


def kana(text, applies=("*",), tags=(), common=True):
    return {"text": text, "common": common, "tags": list(tags), "appliesToKanji": list(applies)}


def sense(*glosses, misc=(), kanji=("*",), kana=("*",)):
    return {
        "partOfSpeech": ["n"],
        "appliesToKanji": list(kanji),
        "appliesToKana": list(kana),
        "misc": list(misc),
        "info": [],
        "gloss": [{"text": g} for g in glosses],
    }


def entry(id, kanjis, kanas, senses):
    return {"id": str(id), "kanji": kanjis, "kana": kanas, "sense": senses}


HAMIGAKI = entry(
    1601040,
    [kanji("歯磨き"), kanji("歯磨", common=False)],
    [kana("はみがき")],
    [sense("toothpaste")],
)

MADOUSHI = entry(
    2000001,
    [kanji("魔導士", common=False), kanji("魔導師", common=False, tags=["rK"])],
    [kana("まどうし")],
    [sense("sorcerer")],
)

COP = entry(2846389, [], [kana("コップ", common=False)], [sense("cop", "police officer")])
GLASS = entry(1050390, [kanji("洋杯", common=False)], [kana("コップ")], [sense("glass (drinking vessel)", "tumbler")])
SUGU = entry(1430610, [kanji("直ぐ")], [kana("すぐ")], [sense("immediately", misc=["uk"])])

IRU = entry(1577980, [kanji("居る", common=False, tags=["rK"])], [kana("いる")], [sense("to be")])


def character(literal, meanings, on=(), kun=(), strokes=1, grade=None, frequency=None):
    readings = [{"type": "ja_on", "value": r} for r in on] + [{"type": "ja_kun", "value": r} for r in kun]
    readings.append({"type": "pinyin", "value": "x"})
    return {
        "literal": literal,
        "misc": {"grade": grade, "strokeCounts": [strokes], "frequency": frequency},
        "readingMeaning": {
            "groups": [{"readings": readings, "meanings": [{"lang": "en", "value": m} for m in meanings]}]
        },
    }


HA = character("歯", ["tooth"], on=["シ"], kun=["よわい", "は"], strokes=12, grade=3, frequency=1000)
MIGAKU = character("磨", ["grind", "polish"], on=["マ"], kun=["みが.く", "す.る"], strokes=16, grade=8)


class SelectWordTest(unittest.TestCase):
    def test_curated_spelling_replaces_rare_list_spelling(self):
        rows = [bd.JlptRow("1601040", "はみがき", "歯磨", 2)]
        w = bd.select_word(HAMIGAKI, rows, {"はみがき": [("歯磨き", 2)]}, {})
        self.assertEqual((w.kanji, w.kana, w.usually_kana), ("歯磨き", "はみがき", False))
        self.assertIn("spelling 歯磨 -> 歯磨き", w.notes)

    def test_list_spelling_kept_without_curated_match(self):
        rows = [bd.JlptRow("1601040", "はみがき", "歯磨", 2)]
        w = bd.select_word(HAMIGAKI, rows, {}, {})
        self.assertEqual(w.kanji, "歯磨")
        self.assertFalse(w.usually_kana)

    def test_kana_only_list_row_with_common_kanji_is_shown_in_kanji(self):
        rows = [bd.JlptRow("1601040", "はみがき", "", 5)]
        w = bd.select_word(HAMIGAKI, rows, {}, {})
        self.assertFalse(w.usually_kana)
        self.assertEqual(w.kanji, "歯磨き")
        self.assertEqual(w.forms[0], ("歯磨き", False))

    def test_usually_kana_word_stays_in_kana_but_keeps_kanji(self):
        e = entry(1415000, [kanji("沢山")], [kana("たくさん")], [sense("many", misc=["uk"])])
        w = bd.select_word(e, [bd.JlptRow("1415000", "たくさん", "", 5)], {}, {})
        self.assertTrue(w.usually_kana)
        self.assertEqual(w.kanji, "沢山")
        self.assertEqual(w.forms[0], ("たくさん", True))

    def test_rare_kanji_is_dropped(self):
        rows = [bd.JlptRow("1577980", "いる", "居る", 5)]
        w = bd.select_word(IRU, rows, {"いる": [("いる", 5)]}, {})
        self.assertIsNone(w.kanji)
        self.assertTrue(w.usually_kana)
        self.assertNotIn(("居る", False), w.forms)

    def test_easiest_level_wins(self):
        rows = [bd.JlptRow("1601040", "はみがき", "歯磨き", 4), bd.JlptRow("1601040", "はみがき", "歯磨", 1)]
        w = bd.select_word(HAMIGAKI, rows, {}, {})
        self.assertEqual(w.jlpt, 4)

    def test_unknown_reading_falls_back_to_jmdict(self):
        rows = [bd.JlptRow("1601040", "はみかき", "歯磨き", 3)]
        w = bd.select_word(HAMIGAKI, rows, {}, {})
        self.assertEqual(w.kana, "はみがき")
        self.assertTrue(any("not in JMdict" in n for n in w.notes))

    def test_kanji_word_ranked_by_kanji_spelling(self):
        ha = entry(1313000, [kanji("歯")], [kana("は")], [sense("tooth")])
        rows = [bd.JlptRow("1313000", "は", "歯", 5)]
        w = bd.select_word(ha, rows, {}, {("は", "は"): 2, ("歯", "は"): 900})
        self.assertEqual(w.freq_rank, 900)

    def test_usually_kana_words_are_ranked_by_their_kana_spelling_too(self):
        # The JLPT lists write these in kanji the stories never use (#2011).
        cases = [
            (entry(1296400, [kanji("有る"), kanji("在る")], [kana("ある")], [sense("to be", misc=["uk"])]), "ある", "有る", 18, 10382),
            (entry(1588780, [kanji("出来る")], [kana("できる")], [sense("to be able to", misc=["uk"])]), "できる", "出来る", 60, 1136),
            (entry(1604890, [kanji("善く"), kanji("好く")], [kana("よく")], [sense("often", misc=["uk"])]), "よく", "善く", 117, 3407),
        ]
        for e, kana_text, kanji_text, kana_rank, kanji_rank in cases:
            ranks = {(kana_text, kana_text): kana_rank, (kanji_text, kana_text): kanji_rank}
            w = bd.select_word(e, [bd.JlptRow(e["id"], kana_text, kanji_text, 5)], {}, ranks)
            self.assertEqual(w.freq_rank, kana_rank, kana_text)

    def test_a_homophone_does_not_take_the_kana_rank_of_the_word_that_owns_it(self):
        # Jiten ranks いる once for every entry read that way.
        aru = entry(1296400, [kanji("有る"), kanji("在る")], [kana("ある")], [sense("to be", misc=["uk"])])
        aru2 = entry(1586840, [kanji("或る")], [kana("ある")], [sense("a certain", misc=["uk"])])
        iru = entry(1577980, [kanji("居る", common=False, tags=["rK"])], [kana("いる")], [sense("to be", misc=["uk"])])
        kaname = entry(1546640, [kanji("要る")], [kana("いる")], [sense("to need", misc=["uk"])])
        ranks = {("ある", "ある"): 18, ("在る", "ある"): 10382, ("有る", "ある"): 12756, ("或る", "ある"): 53350,
                 ("いる", "いる"): 37, ("要る", "いる"): 3003, ("居る", "いる"): 3423}
        entries = {e["id"]: e for e in (aru, aru2, iru, kaname)}
        owners = bd.kana_owners(entries, ranks)
        self.assertEqual(owners, {"ある": "1296400", "いる": "1577980"})
        got = {}
        for e, k, kj in ((aru, "ある", "有る"), (aru2, "ある", "或る"), (kaname, "いる", "要る")):
            w = bd.select_word(e, [bd.JlptRow(e["id"], k, kj, 5)], {}, ranks, owners)
            got[kj] = w.freq_rank
        self.assertEqual(got, {"有る": 18, "或る": 53350, "要る": 3003})

    def test_a_word_not_marked_usually_kana_can_own_the_kana_rank_too(self):
        yameru = entry(1310680, [kanji("止める")], [kana("やめる")], [sense("to stop", misc=["uk"])])
        quit_ = entry(1314990, [kanji("辞める")], [kana("やめる")], [sense("to quit")])
        ranks = {("やめる", "やめる"): 135, ("止める", "やめる"): 86863, ("辞める", "やめる"): 1674}
        owners = bd.kana_owners({e["id"]: e for e in (yameru, quit_)}, ranks)
        self.assertEqual(owners, {"やめる": "1314990"})
        w = bd.select_word(yameru, [bd.JlptRow("1310680", "やめる", "止める", 4)], {}, ranks, owners)
        self.assertEqual(w.freq_rank, 86863)

    def test_a_kanji_word_not_marked_usually_kana_keeps_its_kanji_rank(self):
        nai = entry(1000001, [kanji("亡い")], [kana("ない")], [sense("dead")])
        ranks = {("ない", "ない"): 5, ("亡い", "ない"): 9000}
        w = bd.select_word(nai, [bd.JlptRow("1000001", "ない", "亡い", 5)], {}, ranks)
        self.assertEqual(w.freq_rank, 9000)

    def test_frequency_readings_compared_in_hiragana(self):
        ranks = bd.parse_frequency("Word,Form,Rank\n眼鏡,メガネ,4876\nめがね,めがね,46385\nドア,ドア,1481\n眼鏡,めがね,9000\n")
        self.assertEqual(ranks[("眼鏡", "めがね")], 4876)
        door = entry(1, [], [kana("ドア")], [sense("door")])
        w = bd.select_word(door, [bd.JlptRow("1", "ドア", "", 5)], {}, ranks)
        self.assertEqual(w.freq_rank, 1481)

    def test_senses_filtered_by_spelling(self):
        e = entry(
            1,
            [kanji("会う"), kanji("遭う")],
            [kana("あう")],
            [sense("to meet"), sense("to have an accident", kanji=["遭う"])],
        )
        w = bd.select_word(e, [bd.JlptRow("1", "あう", "会う", 5)], {}, {})
        self.assertEqual([s["gloss"][0]["text"] for s in w.senses], ["to meet"])


class FuriganaTest(unittest.TestCase):
    def test_segments_are_written_compactly(self):
        self.assertEqual(bd.encode_furigana([["お", None], ["母", "かあ"], ["さん", None]]), "お;母|かあ;さん")
        self.assertEqual(bd.encode_furigana([["今日", "きょう"]]), "今日|きょう")

    def test_a_separator_in_a_segment_stops_the_build(self):
        for segments in ([["a;b", None]], [["a|b", "c"]], [["a", "b;c"]], [["a", "b|c"]], [["a", ""]]):
            with self.assertRaises(AssertionError):
                bd.encode_furigana(segments)

    def test_real_words_round_trip(self):
        """The sample the app's tests read: each old JSON value is written as its compact text, and splits back."""
        sample = bd.REPO / "app" / "src" / "test" / "resources" / "furigana_sample.tsv"
        lines = sample.read_text(encoding="utf-8").splitlines()
        rows = [line.split("\t") for line in lines if not line.startswith("#")]
        self.assertGreaterEqual(len(rows), 2000)
        for old, compact in rows:
            segments = json.loads(old)
            self.assertEqual(bd.encode_furigana(segments), compact)
            self.assertEqual([(s.split("|") + [None])[:2] for s in compact.split(";")], segments)


class BuildTest(unittest.TestCase):
    def source(self):
        n5 = "jmdict_seq,kana,kanji,waller_definition\n1601040,はみがき,歯磨,toothpaste\n1577980,いる,居る,to be\n"
        n1 = "jmdict_seq,kana,kanji,waller_definition\n1601040,はみがき,歯磨,toothpaste\n,い,依,depending on\n"
        return {
            "spec": {"x": {"description": "d", "license": "l", "homepage": "h"}},
            "jmdict": {"version": "1", "dictDate": "2026-01-01", "tags": {"n": "noun"}, "words": [HAMIGAKI, IRU]},
            "furigana": [
                {"text": "歯磨き", "reading": "はみがき", "furigana": [{"ruby": "歯", "rt": "は"}, {"ruby": "磨", "rt": "みが"}, {"ruby": "き"}]}
            ],
            "frequency": "Word,Form,Rank\nいる,いる,18\n歯磨き,ハミガキ,27099\n",
            "jlpt": {5: n5, 1: n1},
            "spellings": [["歯磨き", "freq", {"reading": "はみがき", "frequency": {"displayValue": "N5"}}]],
            "kanjidic": {"databaseVersion": "1", "dictDate": "2026-01-01", "characters": [MIGAKU, HA]},
            "kanji_jlpt": {"歯": {"jlpt_new": 3}, "磨": {"jlpt_new": None}},
            "strokes": {"歯": ["M1,1", "M2,2"]},
        }

    def test_build_orders_collapses_and_writes(self):
        result = bd.build(self.source(), {})
        self.assertEqual([w.id for w in result.words], [1577980, 1601040])
        self.assertEqual(len(result.unlinked), 1)
        self.assertIn(1601040, result.collapsed)
        self.assertEqual(result.furigana[1601040], [["歯", "は"], ["磨", "みが"], ["き", None]])
        self.assertEqual(result.missing_furigana, [])

        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(result, db)
            con = sqlite3.connect(db)
            stored = con.execute("SELECT furigana FROM word WHERE id = 1601040").fetchone()[0]
            con.close()
            self.assertEqual(stored, "歯|は;磨|みが;き")
            first = bd.content_digest(db)
            bd.write_db(result, db)
            self.assertEqual(first, bd.content_digest(db))

    def test_forms_and_senses_are_stored_by_word_without_a_second_copy_of_their_keys(self):
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(bd.build(self.source(), {}), db)
            con = sqlite3.connect(db)
            indexes = {
                table: [row[2:4] for row in con.execute(f"PRAGMA index_list({table})")]
                for table in ("form", "sense")
            }
            without_rowid = {
                table: con.execute("SELECT wr FROM pragma_table_list WHERE name = ?", (table,)).fetchone()[0]
                for table in ("form", "sense")
            }
            con.close()
        self.assertEqual(without_rowid, {"form": 1, "sense": 1})
        # The primary key is the table itself; form has its search index besides.
        self.assertEqual(sorted(origin for _, origin in indexes["form"]), ["c", "pk"])
        self.assertEqual([origin for _, origin in indexes["sense"]], ["pk"])

    def test_identity_is_stable_and_changes_with_the_rows_or_the_schema(self):
        result = bd.build(self.source(), {})
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(result, db)
            first = bd.identity(db, bd.content_digest(db))
            bd.write_db(result, db)
            self.assertEqual(first, bd.identity(db, bd.content_digest(db)))
            conn = sqlite3.connect(db)
            conn.execute("CREATE INDEX extra ON word (kana)")
            conn.commit()
            conn.close()
            digest = bd.content_digest(db)
            self.assertNotEqual(first, bd.identity(db, digest))
            self.assertNotEqual(bd.identity(db, digest), bd.identity(db, "other rows"))

    def test_override_excludes_and_relevels(self):
        result = bd.build(self.source(), {"1577980": {"exclude": "1"}, "1601040": {"jlpt": "3"}})
        self.assertEqual([(w.id, w.jlpt) for w in result.words], [(1601040, 3)])
        self.assertEqual(result.words[0].relevel, "N5 -> N3")
        # An excluded word is still there to look up.
        self.assertEqual([(w.id, w.jlpt) for w in result.others], [(1577980, 0)])

    def test_override_levels_a_word_off_the_lists(self):
        src = self.source()
        src["jmdict"]["words"].append(MADOUSHI)
        result = bd.build(src, {"2000001": {"jlpt": "5"}})
        self.assertEqual([(w.id, w.jlpt) for w in result.words], [(1577980, 5), (1601040, 5), (2000001, 5)])
        self.assertEqual(result.others, [])
        self.assertEqual(result.words[2].relevel, "not listed -> N5")
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(result, db)
            con = sqlite3.connect(db)
            row = con.execute("SELECT kanji, kana, jlpt, study_order FROM word WHERE id = 2000001").fetchone()
            con.close()
        self.assertEqual(row, ("魔導士", "まどうし", 5, 2))

    def glass_source(self):
        src = self.source()
        src["jlpt"][5] += "2846389,コップ,,a glass\n"
        src["jmdict"]["words"] += [COP, GLASS]
        return src

    def test_a_kana_row_linked_to_a_rare_homograph_is_reported(self):
        result = bd.build(self.glass_source(), {})
        self.assertEqual([(r.kana, r.seq, e["id"]) for r, e in result.suspect], [("コップ", "2846389", "1050390")])
        self.assertIn(2846389, [w.id for w in result.words])

    def test_link_override_moves_the_row_to_the_entry_it_means(self):
        result = bd.build(self.glass_source(), {"2846389": {"link": "1050390"}})
        self.assertEqual(result.suspect, [])
        glass = next(w for w in result.words if w.id == 1050390)
        self.assertEqual((glass.kana, glass.jlpt, glass.relevel), ("コップ", 5, None))
        self.assertIn("the list links 2846389", glass.notes)
        self.assertEqual([w.id for w in result.others], [2846389])

    def test_link_to_a_missing_entry_fails(self):
        with self.assertRaises(SystemExit):
            bd.build(self.glass_source(), {"2846389": {"link": "9999999"}})

    def test_usually_kana_override_ranks_by_the_kana_spelling(self):
        src = self.source()
        # Not marked uk here, so only the override moves the rank to the kana.
        src["jmdict"]["words"].append(entry(1430610, [kanji("直ぐ")], [kana("すぐ")], [sense("immediately")]))
        src["jlpt"][1] += "1430610,すぐ,直ぐ,immediately\n"
        src["spellings"].append(["直ぐ", "freq", {"reading": "すぐ", "frequency": {"displayValue": "N1"}}])
        src["frequency"] += "すぐ,すぐ,264\n直ぐ,すぐ,31663\n"
        word = next(w for w in bd.build(src, {}).words if w.id == 1430610)
        self.assertEqual((word.usually_kana, word.freq_rank), (False, 31663))
        word = next(w for w in bd.build(src, {"1430610": {"usually_kana": "1", "jlpt": "5"}}).words if w.id == 1430610)
        self.assertEqual((word.usually_kana, word.jlpt, word.freq_rank), (True, 5, 264))

    def test_override_of_a_missing_entry_fails(self):
        with self.assertRaises(SystemExit):
            bd.build(self.source(), {"9999999": {"jlpt": "5"}})

    def test_words_off_the_lists_are_kept_for_lookups(self):
        src = self.source()
        src["jmdict"]["words"].append(MADOUSHI)
        result = bd.build(src, {})
        self.assertEqual([w.id for w in result.words], [1577980, 1601040])
        self.assertEqual([w.id for w in result.others], [2000001])
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(result, db)
            con = sqlite3.connect(db)
            row = con.execute("SELECT kanji, kana, jlpt, study_order FROM word WHERE id = 2000001").fetchone()
            con.close()
        self.assertEqual(row, ("魔導士", "まどうし", 0, None))


class NumberWordTest(unittest.TestCase):
    """Number words are N5 by rule (#1216): 九月 or 二回, but not a look-alike read another way."""

    KUGATSU = entry(1243660, [kanji("九月")], [kana("くがつ")], [sense("September")])
    NIKAI = entry(1461410, [kanji("二回")], [kana("にかい")], [sense("twice")])
    GOHON = entry(2000010, [kanji("五本")], [kana("ごほん")], [sense("five (long cylindrical things)")])
    MITSUKI = entry(1300260, [kanji("三月")], [kana("みつき")], [sense("three months")])
    JUUBUN = entry(1335050, [kanji("十分")], [kana("じゅうぶん")], [sense("enough")])
    MINANUKA = entry(1579400, [kanji("三七日")], [kana("みなぬか")], [sense("21st day after death")])

    def test_a_number_before_a_counter_read_as_the_counter_is_a_number_word(self):
        for e in (self.KUGATSU, self.NIKAI, self.GOHON):
            self.assertTrue(bd.number_word(e, 9000), e["kanji"][0]["text"])

    def test_a_look_alike_read_another_way_isnt(self):
        self.assertFalse(bd.number_word(self.MITSUKI, 9000))
        self.assertFalse(bd.number_word(self.JUUBUN, 9000))

    def test_a_rare_one_isnt(self):
        self.assertFalse(bd.number_word(self.MINANUKA, 9000 + bd.NUMBER_WORD_RANK))
        self.assertFalse(bd.number_word(self.KUGATSU, None))

    def test_the_build_puts_number_words_at_n5_unless_an_override_says_otherwise(self):
        src = BuildTest().source()
        src["jmdict"]["words"] += [self.KUGATSU, self.NIKAI, self.MITSUKI]
        src["frequency"] += "九月,くがつ,8269\n二回,にかい,3889\n三月,みつき,9000\n"
        result = bd.build(src, {"1461410": {"jlpt": "4"}})
        levels = {w.id: w.jlpt for w in result.words}
        self.assertEqual(levels[1243660], 5)
        self.assertEqual(levels[1461410], 4)
        self.assertNotIn(1300260, levels)
        self.assertEqual(next(w for w in result.words if w.id == 1243660).relevel, "not listed -> N5, number word")


class AdditionsTest(unittest.TestCase):
    def test_our_own_word_is_added_off_the_lists(self):
        added = bd.own_entry(bd.OWN_IDS + 1, "オープンマイク", "n", "open mic (night)")
        result = bd.build(BuildTest().source(), {}, [added])
        word = next(w for w in result.others if w.id == bd.OWN_IDS + 1)
        self.assertEqual((word.kanji, word.kana, word.usually_kana, word.jlpt), (None, "オープンマイク", True, 0))
        self.assertEqual(word.forms, [("オープンマイク", True)])
        self.assertEqual([g["text"] for g in word.senses[0]["gloss"]], ["open mic (night)"])

    def test_a_word_jmdict_has_stops_the_build(self):
        src = BuildTest().source()
        spelled = src["jmdict"]["words"][0]["kana"][0]["text"]
        with self.assertRaisesRegex(SystemExit, "JMdict now has"):
            bd.build(src, {}, [bd.own_entry(bd.OWN_IDS + 1, spelled, "n", "ours")])

    def test_an_id_in_jmdicts_range_stops_the_build(self):
        with self.assertRaises(SystemExit):
            bd.build(BuildTest().source(), {}, [bd.own_entry(2000001, "オープンマイク", "n", "open mic")])


class OtherRankTest(unittest.TestCase):
    def test_a_kanji_word_isnt_ranked_by_its_kana_spelling(self):
        nai = entry(1000001, [kanji("亡い")], [kana("ない")], [sense("dead")])
        w = bd.select_other(nai, {("ない", "ない"): 5, ("亡い", "ない"): 9000})
        self.assertEqual(w.freq_rank, 9000)
        uk = entry(1000002, [kanji("亡い")], [kana("ない")], [sense("dead", misc=["uk"])])
        self.assertEqual(bd.select_other(uk, {("ない", "ない"): 5, ("亡い", "ない"): 9000}).freq_rank, 5)


class KanjiTest(unittest.TestCase):
    def test_kanji_get_readings_meanings_level_and_strokes(self):
        result = bd.build(BuildTest().source(), {})
        self.assertEqual([k.literal for k in result.kanji], ["歯", "磨"])
        ha, migaku = result.kanji
        self.assertEqual((ha.meanings, ha.onyomi, ha.kunyomi), (["tooth"], ["シ"], ["よわい", "は"]))
        self.assertEqual((ha.strokes, ha.grade, ha.jlpt, ha.freq_rank), (12, 3, 3, 1000))
        self.assertEqual(ha.stroke_paths, ["M1,1", "M2,2"])
        self.assertEqual((migaku.jlpt, migaku.stroke_paths), (0, None))
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(result, db)
            con = sqlite3.connect(db)
            row = con.execute("SELECT kunyomi, jlpt, stroke_paths FROM kanji WHERE literal = '歯'").fetchone()
            con.close()
        self.assertEqual(row, ('["よわい", "は"]', 3, '["M1,1", "M2,2"]'))

    def test_kanjivg_strokes_come_from_the_main_file_in_order(self):
        svg = '<svg><g><path id="s1" kvg:type="㇐" d="M10,20c1,2"/><path id="s2" d="M30,40"/></g></svg>'
        strokes = bd.parse_kanjivg({
            "kanji/06b6f.svg": svg,
            "kanji/06b6f-Kaisho.svg": '<svg><path d="M0,0"/></svg>',
        })
        self.assertEqual(strokes, {"歯": ["M10,20c1,2", "M30,40"]})

    def test_kanjivg_numbers_are_rounded_to_one_decimal(self):
        # The start of 亜's strokes as KanjiVG writes them, plus numbers that round to zero or a whole.
        before = "M49.006179,6.3643159C50.501036,7.4,50.9,8.82,50.9,9.97c3.19-0.04,10.0-1.96,0.75,100.25"
        strokes = bd.parse_kanjivg({"kanji/04e9c.svg": f'<svg><path d="{before}"/></svg>'})
        self.assertEqual(strokes["亜"], ["M49,6.4C50.5,7.4,50.9,8.8,50.9,10c3.2-0,10-2,0.8,100.2"])


class SelectOtherTest(unittest.TestCase):
    def test_common_spelling_and_every_form(self):
        w = bd.select_other(MADOUSHI, {("魔導士", "まどうし"): 40000})
        self.assertEqual((w.kanji, w.kana, w.usually_kana, w.jlpt), ("魔導士", "まどうし", False, 0))
        self.assertEqual(w.freq_rank, 40000)
        self.assertEqual([f for f, _ in w.forms], ["魔導士", "まどうし", "魔導師"])

    def test_usually_kana(self):
        e = entry(3, [kanji("流石")], [kana("さすが")], [sense("as expected", misc=["uk"])])
        w = bd.select_other(e, {})
        self.assertTrue(w.usually_kana)
        self.assertEqual(w.forms[0], ("さすが", True))

    def test_kana_only(self):
        e = entry(4, [], [kana("ふわふわ")], [sense("fluffy")])
        w = bd.select_other(e, {})
        self.assertIsNone(w.kanji)
        self.assertTrue(w.usually_kana)


class AmericanSpellingTest(unittest.TestCase):
    def test_british_words_become_american(self):
        self.assertEqual(bd.american("favourite colour"), "favorite color")
        self.assertEqual(bd.american("town centre; theatres"), "town center; theaters")
        self.assertEqual(bd.american("grey; defence; programme"), "gray; defense; program")

    def test_word_families_keep_their_endings(self):
        cases = {
            "discoloured": "discolored",
            "centred": "centered",
            "kilometres": "kilometers",
            "reorganisation": "reorganization",
            "paralysed": "paralyzed",
            "travelling": "traveling",
            "unparallelled": "unparalleled",
        }
        for british, american in cases.items():
            self.assertEqual(bd.american(british), american)

    def test_only_whole_words_change(self):
        for word in ("glamour", "paramour", "barbouri", "palustre", "rise", "promise", "controlled", "cancellation"):
            self.assertEqual(bd.american(word), word)

    def test_the_other_spelling_in_brackets_is_dropped_once_it_repeats(self):
        self.assertEqual(bd.american("amorous rumour (rumor)"), "amorous rumor")
        self.assertEqual(bd.american("honor (honour) code"), "honor code")
        self.assertEqual(bd.american("light pink (color, colour)"), "light pink (color)")
        self.assertEqual(bd.american("project (program, programme, plan)"), "project (program, plan)")
        self.assertEqual(bd.american("sold (monthly) in instalments"), "sold (monthly) in installments")
        # Brackets the change didn't touch stay.
        self.assertEqual(bd.american("color (color)"), "color (color)")

    def test_glosses_repeated_by_the_change_are_dropped(self):
        self.assertEqual(bd.american_list(["colour", "color", "hue"], {}), ["color", "hue"])
        self.assertEqual(bd.american_list(["checkers (board game)", "draughts"], {}), ["checkers (board game)"])
        # Unchanged glosses stay, whatever the others say.
        self.assertEqual(bd.american_list(["tea (drink)", "tea"], {}), ["tea (drink)", "tea"])

    def test_draughts_is_the_board_game(self):
        self.assertEqual(bd.american("draughts"), "checkers")
        self.assertEqual(bd.american("draught beer"), "draft beer")

    def test_case_is_kept_and_names_are_left_alone(self):
        self.assertEqual(bd.american("COLOUR TV"), "COLOR TV")
        self.assertEqual(bd.american("Labour Party; labour"), "Labour Party; labor")
        self.assertEqual(bd.american("Earl Grey (tea)"), "Earl Grey (tea)")

    def test_glosses_notes_and_kanji_meanings_are_written_american(self):
        src = BuildTest().source()
        iro = dict(sense("colour", "color"), info=["of a favourite"])
        src["jmdict"]["words"].append(entry(2000002, [], [kana("いろ")], [iro]))
        src["kanjidic"] = dict(src["kanjidic"], characters=[character("歯", ["tooth", "honour"], strokes=12)])
        with tempfile.TemporaryDirectory() as tmp:
            db = Path(tmp) / "d.db"
            bd.write_db(bd.build(src, {}), db)
            con = sqlite3.connect(db)
            sense_row = con.execute("SELECT gloss, info FROM sense WHERE word_id = 2000002").fetchone()
            meanings = con.execute("SELECT meanings FROM kanji WHERE literal = '歯'").fetchone()[0]
            spellings = con.execute("SELECT british, american FROM spelling").fetchall()
            con.close()
        self.assertEqual(sense_row, ('["color"]', "of a favorite"))
        self.assertIn('"honor"', meanings)
        self.assertEqual(spellings, [("colour", "color"), ("favourite", "favorite"), ("honour", "honor")])


def word(id, kanji, kana, jlpt, rank, relevel=None):
    return bd.Word(id, kanji, kana, False, jlpt, rank, [], [], relevel=relevel)


class LevelCheckTest(unittest.TestCase):
    def test_very_common_words_rated_n4_or_harder_are_listed(self):
        donna = word(1009330, None, "どんな", 3, 167)
        words = [
            donna,
            word(1, "思う", "おもう", 4, 31, relevel="N4 -> N5"),  # overridden
            word(2, "雨", "あめ", 5, 100),  # N5 already
            word(3, "嘘", "うそ", 4, 1804),  # not common enough
            word(4, "事", "こと", 4, 16),
        ]
        self.assertEqual([w.id for w in bd.very_common_above_n5(words)], [4, 1009330])

    def test_plain_form_of_an_n5_polite_word(self):
        self.assertEqual(bd.plain_form("お母さん"), "母")
        self.assertEqual(bd.plain_form("お茶"), "茶")
        self.assertEqual(bd.plain_form("御飯"), "飯")
        self.assertIsNone(bd.plain_form("母"))
        self.assertIsNone(bd.plain_form("お"))

    def test_plain_forms_rated_above_their_polite_form_are_listed(self):
        okaasan = word(1002650, "お母さん", "おかあさん", 5, 400)
        haha = word(1514990, "母", "はは", 0, 1008)
        chichi = word(1497610, "父", "ちち", 5, 917, relevel="not listed -> N5")
        otousan = word(1002590, "お父さん", "おとうさん", 5, 500)
        rare = word(2, "母", "かか", 0, None)
        pairs = bd.plain_above_polite([okaasan, otousan, chichi], [haha, rare])
        self.assertEqual([(p.id, w.id) for p, w in pairs], [(1002650, 1514990)])

    def test_verb_sense_adds_a_last_sense_for_the_suru_verb(self):
        kinchou = entry(1241880, [kanji("緊張")], [kana("きんちょう")], [sense("tension", "nervousness")])
        w = bd.apply_override(bd.select_other(kinchou, {}), kinchou, {"verb_sense": "to get nervous; to be tense"})
        self.assertEqual([[g["text"] for g in s["gloss"]] for s in w.senses], [["tension", "nervousness"], ["to get nervous", "to be tense"]])
        self.assertEqual(w.senses[1]["partOfSpeech"], ["vs", "vi"])

    def test_a_kanji_override_leads_the_forms(self):
        matsuri = entry(1604130, [kanji("祭"), kanji("祭り")], [kana("まつり")], [sense("festival")])
        w = bd.apply_override(bd.select_other(matsuri, {("祭", "まつり"): 1}), matsuri, {"kanji": "祭り"})
        self.assertEqual((w.kanji, w.forms[0]), ("祭り", ("祭り", False)))


BUILT = Path(__file__).resolve().parents[2] / "app/src/main/assets/databases/dictionary.db"


@unittest.skipUnless(BUILT.exists(), "dictionary not built")
class BuiltDictionaryTest(unittest.TestCase):
    """Checks the built dictionary where the JLPT lists link the wrong entry (#277)."""

    def word(self, kana, jlpt):
        con = sqlite3.connect(BUILT)
        try:
            return con.execute(
                "SELECT id, kanji, usually_kana, freq_rank FROM word WHERE kana = ? AND jlpt = ?", (kana, jlpt)
            ).fetchall()
        finally:
            con.close()

    def test_n5_kana_words_are_the_common_entries(self):
        for kana, id in [("コップ", 1050390), ("ボタン", 1123880), ("マッチ", 1128430), ("だんだん", 1597350), ("あれ", 1000580)]:
            with self.subTest(kana):
                self.assertEqual([row[0] for row in self.word(kana, 5)], [id])

    def test_a_search_for_are_lists_that_before_the_rare_entry(self):
        # The Dictionary tab lists exact matches in study order, then words
        # off the lists (AppViewModel.rows), so "that" has to be the one with
        # a study order.
        con = sqlite3.connect(BUILT)
        try:
            rows = con.execute(
                "SELECT w.id, w.study_order IS NOT NULL FROM form f JOIN word w ON w.id = f.word_id"
                " WHERE f.text = 'あれ' ORDER BY w.study_order IS NULL, w.study_order, w.id"
            ).fetchall()
        finally:
            con.close()
        self.assertEqual(rows[0], (1000580, 1))
        self.assertIn((2847612, 0), rows)

    def test_sugu_is_n5_in_kana_and_ranked_as_common(self):
        [(id, kanji, usually_kana, rank)] = self.word("すぐ", 5)
        self.assertEqual((id, kanji, usually_kana), (1430610, "直ぐ", 1))
        self.assertLess(rank, 1000)

    def test_core_beginner_words_are_n5(self):
        # The lists rate だめ N4 and どんな N3, and have no 母, 父 or 顔 (#326).
        for kana, id in [("だめ", 1409110), ("どんな", 1009330), ("はは", 1514990), ("ちち", 1497610), ("かお", 1217730)]:
            with self.subTest(kana):
                self.assertIn(id, [row[0] for row in self.word(kana, 5)])

    def test_the_packed_parts_unpack_to_the_database(self):
        # The APK carries only the xz parts (#468), every one but the last a whole part.
        parts = [lzma.decompress(p.read_bytes()) for p in bd.packed_parts(BUILT.parent)]
        self.assertEqual(b"".join(parts), BUILT.read_bytes())
        self.assertEqual({len(p) for p in parts[:-1]}, {bd.PART})

    def test_the_bundled_level_counts_match_the_database(self):
        self.assertEqual(json.loads(bd.COUNTS.read_text(encoding="utf-8")), bd.level_counts(BUILT))


if __name__ == "__main__":
    unittest.main()
