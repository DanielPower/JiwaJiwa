# tools/dictionary/AGENTS.md

Builds `app/src/main/assets/databases/dictionary.db` from pinned upstream
sources, using only the Python standard library. Beside it go
`dictionary.version`, a digest of its rows and schema: the app copies the
database out of the APK only when that changes (#317); `dictionary.db.N.xz`,
the database in 16 MiB parts, xz-compressed (`PART`, which the app's
`Dictionary.PART` must match), which the APK carries in its place (#468);
and `dictionary.counts`, the words at each level, for first-run setup. None
is committed.

```sh
python3 tools/dictionary/build_dictionary.py          # build, rewrite build_report.md
python3 tools/dictionary/build_dictionary.py --check  # rebuild, compare with the recorded digest
python3 -m unittest discover tools/dictionary
```

- Sources and checksums are pinned in `sources.json`; downloads are cached in
  `.cache/` (gitignored, cached in CI).
- The DB is not committed (it's about 66 MB). `build_report.md` is, and
  records the content digest plus every spelling the build changed and
  anything it couldn't resolve. CI fails if a build changes the report, so
  commit the regenerated report with any change to the build or sources.
- `word.furigana` is compact text, `base|ruby` segments joined by `;`, a
  segment without a reading bare (`encode_furigana`; the app's
  `Dictionary.parseFurigana`). Both sides' tests read
  `app/src/test/resources/furigana_sample.tsv`.
- Hand corrections go in `overrides.csv`, not in code. A `link` override (a
  list word linked to the wrong entry) moves learners' cards too: add the pair
  to core `EntryMoves.ALL`, which `EntryMovesTest` checks.
- A word JMdict lacks (オープンマイク, ひいおじいちゃん) gets an entry of our
  own in `additions.csv`: an id from 90000000 up, never reused, its kana
  (there's no kanji spelling), a JMdict part-of-speech code and the glosses,
  separated by `;`, in our own words. The reader reads a katakana word's
  pieces as the one word; a hiragana one the tokenizer splits needs a token
  repair (core `TokenRepairs.kt`: ひい before a grandparent). If a JMdict update brings
  the word in, the build stops: remove our entry and add the pair to core
  `EntryMoves.ALL`.
- Glosses, notes and kanji meanings are made American (`american`, a short
  explicit word list; capitalized names keep theirs). The `spelling` table
  lists what changed so English search still finds a British spelling.
- `SCHEMA_VERSION` must be bumped when the table layout changes, and the
  app's queries in `app/.../data/Dictionary.kt` updated to match.
- Sources: JMdict and KANJIDIC2 via jmdict-simplified, JmdictFurigana,
  Jonathan Waller's JLPT lists as linked to JMdict by yomitan-jlpt-vocab,
  JLPT kanji levels from kanji-data, KanjiVG stroke paths, and Jiten's global
  frequency list. Jiten's download isn't versioned, so a snapshot is committed
  in `data/` (xz-compressed CSV, `path` instead of `url` in sources.json).
  Its readings are compared in hiragana, because Jiten writes some in
  katakana. English glosses only. Every JMdict entry is included; non-JLPT
  words get level 0 and no study order.
- Every source must allow redistribution in the Play Store app, and the
  database is CC BY-SA 4.0, so new sources need a compatible licence. The app
  shows each source's `description`, `license` and `homepage` in Settings.
  The EDRDG licence requires regular JMdict updates: `update_sources.py` pins
  the newest JMdict, KANJIDIC2 and JmdictFurigana releases, and
  `.github/workflows/update-dictionary.yml` runs it monthly and opens a PR.
