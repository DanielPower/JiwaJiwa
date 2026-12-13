package ca.danielpower.jstudy.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.VisibleForTesting
import ca.danielpower.jstudy.core.KnownCrossing
import ca.danielpower.jstudy.core.Setback
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardAnswer
import ca.danielpower.jstudy.core.LoggedAnswer
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.EntryMoves
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.KanaAnswer
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MasteryChange
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.ReviewLog
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StartedWord
import ca.danielpower.jstudy.core.WordProgress
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import ca.danielpower.jstudy.core.StoryRow

/** [readingHeld]: a story keeps the reading past 40 until the card tests it bare ([Card.readingHeld], #1117, #1142). */
data class WordStatus(val state: CardState, val suspended: Boolean, val mastery: Int, val readingHeld: Boolean = false)

/** Every word's recognition card ([ProgressStore.wordCards]): its status, and the started ones in card order. */
data class WordCards(val statuses: Map<Long, WordStatus>, val started: List<StartedWord>)

data class ReviewEntry(val at: Long, val correct: Boolean, val masteryAfter: Int, val day: Long = 0, val masteryBefore: Int = masteryAfter) {
    /** As [Setback.of] reads it, for why a word's mastery fell (#2075). */
    val answered: Setback.Answered get() = Setback.Answered(day, correct, masteryBefore, masteryAfter)
}

/** The setback that stands for a word at [mastery], from its answers newest first ([ProgressStore.logs]): its Japanese → English ones. */
fun setbackOf(history: List<Pair<Direction, ReviewEntry>>, mastery: Int): Setback? =
    Setback.of(history.filter { it.first == Direction.RECOGNITION }.map { it.second.answered }, mastery)

/** A word with a started recognition card: its first day, mastery now, and mastery before its first review, if it's had one. */
/** Your cards, mastery and review history. This is what a backup saves. */
class ProgressStore(
    context: Context,
    /** Story words moved to another dictionary entry, whose cards follow them ([EntryMoves]). */
    private val moves: List<Pair<Long, Long>> = EntryMoves.ALL,
) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    /** How many times the database has been opened: a restore or reset closes and reopens it. */
    @Volatile var opened = 0
        private set

    /**
     * Held by every write, so progress is written by one thread at a time (#665): taps, and the work
     * the app does beside them, such as an update's level catch-up. A change that reads before it
     * writes holds it across both ([writing]), so nothing else writes in between. Reads don't take it.
     */
    @PublishedApi internal val writer = ReentrantLock()

    /** [block], with no other thread writing meanwhile: for a change that reads what it's about to change. */
    inline fun <T> writing(block: () -> T): T = writer.withLock(block)

    /** [setValues] if no other thread is writing, else nothing: for a read that keeps what it worked out, and must never wait. */
    fun setValuesIfFree(values: Map<String, String>) {
        if (!writer.tryLock()) return
        try {
            setValues(values)
        } finally {
            writer.unlock()
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        opened++
        // On every open, as a restored backup may be from before a move.
        if (!db.isReadOnly) moveEntries(db)
    }

    /**
     * Move each card on a moved entry, with its history, mastery and readings met, to the entry the
     * stories use now. Where both entries have a card the stronger one stays ([EntryMoves.stronger]) and
     * the other goes with its history. Done again only when [moves] changes, and harmless to redo.
     */
    private fun moveEntries(db: SQLiteDatabase) {
        val key = EntryMoves.key(moves)
        val done = db.rawQuery("SELECT value FROM kv WHERE key = ?", arrayOf(SavedKeys.ENTRY_MOVES)).use { if (it.moveToFirst()) it.getString(0) else null }
        // A store too old to have cards (as some upgrade tests make) has none to move.
        if (done == key || !hasColumn(db, "card", "word_id")) return
        db.beginTransaction()
        try {
            for ((from, to) in moves) moveEntry(db, from, to)
            db.execSQL("INSERT OR REPLACE INTO kv (key, value) VALUES (?, ?)", arrayOf(SavedKeys.ENTRY_MOVES, key))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun moveEntry(db: SQLiteDatabase, from: Long, to: Long) {
        fun cardsOf(word: Long) = db.rawQuery("SELECT $CARD_COLUMNS FROM card WHERE word_id = ?", arrayOf(word.toString()))
            .use { c -> buildList { while (c.moveToNext()) add(card(c)) } }.associateBy { it.direction }
        val moved = cardsOf(from)
        if (moved.isEmpty()) return
        val there = cardsOf(to)
        // Mastery comes from the recognition card, so it goes with the one kept.
        var masteryFrom = to
        for ((direction, old) in moved) {
            val new = there[direction]
            val kept = if (new == null) old else EntryMoves.stronger(new, old)
            val dropped = if (kept == old) new else old
            if (dropped != null) {
                db.delete("review_log", "card_id = ?", arrayOf(dropped.id.toString()))
                db.delete("card", "id = ?", arrayOf(dropped.id.toString()))
            }
            if (kept == old) {
                db.execSQL("UPDATE card SET word_id = ? WHERE id = ?", arrayOf<Any>(to, old.id))
                if (direction == Direction.RECOGNITION) masteryFrom = from
            }
        }
        fun progressOf(word: Long) = db.rawQuery("SELECT mastery, production_unlocked FROM word_progress WHERE word_id = ?", arrayOf(word.toString()))
            .use { if (it.moveToFirst()) it.getInt(0) to (it.getInt(1) != 0) else null }
        val progress = listOfNotNull(progressOf(from), progressOf(to))
        if (progress.isNotEmpty()) {
            val values = ContentValues().apply {
                put("word_id", to)
                put("mastery", progressOf(masteryFrom)?.first ?: 0)
                put("production_unlocked", if (progress.any { it.second }) 1 else 0)
            }
            db.insertWithOnConflict("word_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        db.delete("word_progress", "word_id = ?", arrayOf(from.toString()))
        db.execSQL("INSERT OR IGNORE INTO reading_met (word_id, reading) SELECT ?, reading FROM reading_met WHERE word_id = ?", arrayOf<Any>(to, from))
        db.delete("reading_met", "word_id = ?", arrayOf(from.toString()))
        if (hasColumn(db, "spelling_met", "word_id")) {
            db.execSQL("INSERT OR IGNORE INTO spelling_met (word_id, spelling, sense, gloss, met_at) SELECT ?, spelling, sense, gloss, met_at FROM spelling_met WHERE word_id = ?", arrayOf<Any>(to, from))
            db.delete("spelling_met", "word_id = ?", arrayOf(from.toString()))
        }
        if (hasColumn(db, "fill_status", "word_id")) {
            db.execSQL("INSERT OR IGNORE INTO fill_status (word_id, status, day, answered) SELECT ?, status, day, answered FROM fill_status WHERE word_id = ?", arrayOf<Any>(to, from))
            db.delete("fill_status", "word_id = ?", arrayOf(from.toString()))
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE card (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                word_id INTEGER NOT NULL,
                direction INTEGER NOT NULL,
                state INTEGER NOT NULL,
                step INTEGER,
                stability REAL,
                difficulty REAL,
                due_at INTEGER NOT NULL,
                last_review_at INTEGER,
                reps INTEGER NOT NULL,
                lapses INTEGER NOT NULL,
                introduced_day INTEGER,
                start_source INTEGER NOT NULL DEFAULT 0,
                sort_key INTEGER NOT NULL,
                suspended INTEGER NOT NULL DEFAULT 0,
                met_spelling TEXT,
                met_sense INTEGER,
                met_gloss TEXT,
                bare_passed INTEGER NOT NULL DEFAULT 0,
                reading_held INTEGER NOT NULL DEFAULT 0,
                held_at INTEGER,
                UNIQUE (word_id, direction)
            )
            """,
        )
        db.execSQL("CREATE INDEX card_state_due ON card (state, due_at)")
        db.execSQL("CREATE INDEX card_introduced ON card (introduced_day)")
        db.execSQL(
            """
            CREATE TABLE word_progress (
                word_id INTEGER PRIMARY KEY,
                mastery INTEGER NOT NULL,
                production_unlocked INTEGER NOT NULL
            )
            """,
        )
        db.execSQL(
            """
            CREATE TABLE review_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                card_id INTEGER NOT NULL,
                reviewed_at INTEGER NOT NULL,
                day INTEGER NOT NULL,
                correct INTEGER NOT NULL,
                state_before INTEGER NOT NULL,
                state_after INTEGER NOT NULL,
                elapsed_days INTEGER,
                stability REAL NOT NULL,
                difficulty REAL NOT NULL,
                due_at INTEGER NOT NULL,
                mastery_before INTEGER NOT NULL,
                mastery_after INTEGER NOT NULL,
                kind INTEGER NOT NULL DEFAULT 0
            )
            """,
        )
        db.execSQL("CREATE INDEX review_log_day ON review_log (day)")
        db.execSQL("CREATE INDEX review_log_card ON review_log (card_id)")
        db.execSQL("CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        createStories(db)
        createKana(db)
        createReadingMet(db)
        createFillStatus(db)
        createSpellingMet(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE card ADD COLUMN suspended INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 4) deriveMastery(db)
        if (oldVersion < 8) keepOnlyBundledStories(db)
        if (oldVersion < 9) dropRemovedCards(db)
        // Version 10: how each word was started, so only story words count against the daily limit.
        if (oldVersion < 10 && hasColumn(db, "card", "id") && !hasColumn(db, "card", "start_source")) {
            db.execSQL("ALTER TABLE card ADD COLUMN start_source INTEGER NOT NULL DEFAULT 0")
        }
        // Also version 10: reads in stories and known words are logged apart from answers.
        if (oldVersion < 10 && hasColumn(db, "review_log", "id") && !hasColumn(db, "review_log", "kind")) {
            db.execSQL("ALTER TABLE review_log ADD COLUMN kind INTEGER NOT NULL DEFAULT 0")
        }
        // Version 11: a word's history (its page, resetting it) is looked up by card.
        // Settings that were removed from the app are cleared too.
        if (oldVersion < 11 && hasColumn(db, "review_log", "id")) {
            db.execSQL("CREATE INDEX IF NOT EXISTS review_log_card ON review_log (card_id)")
        }
        if (oldVersion < 11 && hasColumn(db, "kv", "key")) {
            db.execSQL("DELETE FROM kv WHERE key = '${SavedKeys.RETIRED_RETENTION}' OR key LIKE 'mastery\\_%' ESCAPE '\\'")
        }
        // Version 12: kana practice.
        if (oldVersion < 12) createKana(db)
        // Version 13: settings that were renamed or removed long ago, still left in some databases.
        if (oldVersion < 13 && hasColumn(db, "kv", "key")) {
            db.execSQL("DELETE FROM kv WHERE key IN ('${SavedKeys.RETIRED_NEW_PER_DAY}', '${SavedKeys.RETIRED_PRODUCTION_AT}', '${SavedKeys.RETIRED_SPEECH_NARRATOR}')")
        }
        // Version 14: readings met in stories. The chapters already read fill it once the app has their text
        // ([backfillReadings]), so furigana doesn't come back over readings you've read many times.
        if (oldVersion < 14) {
            createReadingMet(db)
            if (hasColumn(db, "kv", "key")) db.execSQL("INSERT OR REPLACE INTO kv (key, value) VALUES ('${SavedKeys.BACKFILL_READINGS}', '1')")
        }
        // Version 15: where each level-filled word stands once it's left the fill (#793).
        if (oldVersion < 15) createFillStatus(db)
        // Version 16: how each word was first met in a story, which its card shows (#1035). Left empty:
        // a card shows as it did until a chapter you finish meets its word ([meetWords]).
        if (oldVersion < 16 && hasColumn(db, "card", "id") && !hasColumn(db, "card", "met_spelling")) {
            db.execSQL("ALTER TABLE card ADD COLUMN met_spelling TEXT")
            db.execSQL("ALTER TABLE card ADD COLUMN met_sense INTEGER")
            db.execSQL("ALTER TABLE card ADD COLUMN met_gloss TEXT")
        }
        // Version 17: whether a card has tested its word's reading bare, which a story waits for before
        // hiding it (#1117). Filled in from what came before, so no one sees more furigana for it ([backfillBare]).
        if (oldVersion < 17 && hasColumn(db, "card", "id") && !hasColumn(db, "card", "bare_passed")) {
            db.execSQL("ALTER TABLE card ADD COLUMN bare_passed INTEGER NOT NULL DEFAULT 0")
            backfillBare(db)
        }
        // Version 18: bare_passed turned round into reading_held (#1142), so reading alone can hide a reading
        // at 40 again. bare_passed is left unused, in new databases too, so every one has the same columns:
        // SQLite can't drop a column before API 34.
        if (oldVersion < 18 && hasColumn(db, "card", "id") && !hasColumn(db, "card", "reading_held")) {
            db.execSQL("ALTER TABLE card ADD COLUMN reading_held INTEGER NOT NULL DEFAULT 0")
            backfillHeld(db)
        }
        // Version 19: every spelling a word was met in, which kanji pages go by (#1141). The chapters already read
        // fill it once Home is showing, and each card's first meeting with them ([backfillSpellings]).
        if (oldVersion < 19) {
            createSpellingMet(db)
            if (hasColumn(db, "kv", "key")) db.execSQL("INSERT OR REPLACE INTO kv (key, value) VALUES ('${SavedKeys.BACKFILL_SPELLINGS}', '1')")
        }
        // Version 20: when a reading was held, so a story lets it go a week on (#1415). A hold from before counts from
        // the card's last answer, which set it or came after.
        if (oldVersion < 20 && hasColumn(db, "card", "id") && !hasColumn(db, "card", "held_at")) {
            db.execSQL("ALTER TABLE card ADD COLUMN held_at INTEGER")
            db.execSQL("UPDATE card SET held_at = COALESCE(last_review_at, 0) WHERE reading_held = 1")
        }
    }

    /**
     * Holds a card's reading where #1117's rule held it and the steady rule still would: it hadn't passed bare,
     * and the last thing to take it across [MasteryRules.HIDE_AT] was an answer (a Right with the reading
     * shown, as every front under 40 has it), or it was missed since at 40 or more. A word grown across by
     * reading, or marked known, isn't held. Only ever holds a card bare_passed held, so no word shows more
     * furigana than before (#1142).
     */
    private fun backfillHeld(db: SQLiteDatabase) {
        if (!hasColumn(db, "review_log", "kind")) return
        val passed = if (hasColumn(db, "card", "bare_passed")) "bare_passed = 0 AND " else ""
        val hide = MasteryRules.HIDE_AT
        db.execSQL(
            """
            UPDATE card SET reading_held = 1
            WHERE direction = ${Direction.RECOGNITION.value} AND $passed (
                SELECT l.kind FROM review_log l WHERE l.card_id = card.id AND (
                    (l.mastery_before < $hide AND l.mastery_after >= $hide) OR
                    (l.kind = ${LogKind.ANSWER.value} AND l.correct = 0 AND l.mastery_before >= $hide)
                )
                ORDER BY l.id DESC LIMIT 1
            ) = ${LogKind.ANSWER.value}
            """,
        )
    }

    /**
     * A card has passed bare if its word was marked known, imported or filled in by reading level (that
     * says you can read it), or it was answered Right while its mastery hid the reading (40 and up).
     * Only reviews of the recognition card count: it's the one that shows the kanji.
     */
    private fun backfillBare(db: SQLiteDatabase) {
        val hasKind = hasColumn(db, "review_log", "kind")
        val known = if (hasKind) "l.kind = ${LogKind.KNOWN.value} OR " else ""
        val answer = if (hasKind) "l.kind = ${LogKind.ANSWER.value} AND " else ""
        val source = if (hasColumn(db, "card", "start_source")) "start_source != ${StartSource.STORY.value} OR " else ""
        db.execSQL(
            """
            UPDATE card SET bare_passed = 1
            WHERE direction = ${Direction.RECOGNITION.value} AND ($source EXISTS (
                SELECT 1 FROM review_log l WHERE l.card_id = card.id AND
                    ($known ($answer l.correct = 1 AND l.mastery_before >= ${MasteryRules.HIDE_AT}))
            ))
            """,
        )
    }

    /**
     * Words the reading level filled in that have left the fill ([FillStatus]): the status, the day it
     * left, and the day its first review was answered (null until then: the budget still holds it back,
     * [FILL_FIRST], and counts it on that day, [fillAnswered]). A filled word with no row is the fill's.
     */
    private fun createFillStatus(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS fill_status (word_id INTEGER PRIMARY KEY, status INTEGER NOT NULL, day INTEGER NOT NULL, answered INTEGER)")
    }

    /** Where a filled word stands ([createFillStatus]). */
    data class FillRow(val status: FillStatus, val answered: Long?)

    /** Filled word [wordId]'s row: null while it's still the fill's, or not a filled word. */
    fun fillRow(wordId: Long): FillRow? =
        readableDatabase.rawQuery("SELECT status, answered FROM fill_status WHERE word_id = ?", arrayOf(wordId.toString()))
            .use { if (it.moveToFirst()) FillRow(FillStatus.of(it.getInt(0)), if (it.isNull(1)) null else it.getLong(1)) else null }

    fun fillStatus(wordId: Long): FillStatus? = fillRow(wordId)?.status

    /** The filled words that are [status] now. */
    fun filledWords(status: FillStatus): Set<Long> =
        readableDatabase.rawQuery("SELECT word_id FROM fill_status WHERE status = ?", arrayOf(status.value.toString()))
            .use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }

    /** Filled word [wordId] is an ordinary card from [day], made one by a chapter. */
    fun makeOrdinary(db: SQLiteDatabase, wordId: Long, day: Long) {
        db.execSQL("UPDATE fill_status SET status = ? WHERE word_id = ?", arrayOf<Any>(FillStatus.ORDINARY.value, wordId))
        db.execSQL("INSERT OR IGNORE INTO fill_status (word_id, status, day) VALUES (?, ?, ?)", arrayOf<Any>(wordId, FillStatus.ORDINARY.value, day))
    }

    /** Filled word [wordId]'s first review answered on [day]; [status] for one that was still the fill's. */
    fun answerFirst(db: SQLiteDatabase, wordId: Long, status: FillStatus, day: Long) {
        db.execSQL("UPDATE fill_status SET answered = ? WHERE word_id = ?", arrayOf<Any>(day, wordId))
        db.execSQL("INSERT OR IGNORE INTO fill_status (word_id, status, day, answered) VALUES (?, ?, ?, ?)", arrayOf<Any>(wordId, status.value, day, day))
    }

    /** Undo [answerFirst]: back to [before], the word's row before it. */
    fun unanswerFirst(db: SQLiteDatabase, wordId: Long, before: FillRow?) {
        if (before == null) {
            db.delete("fill_status", "word_id = ?", arrayOf(wordId.toString()))
        } else {
            db.execSQL("UPDATE fill_status SET status = ?, answered = NULL WHERE word_id = ?", arrayOf<Any>(before.status.value, wordId))
        }
    }

    /** First reviews of the fill answered on [day]: what the day's budget has spent ([ReviewBudget.fill]). */
    fun fillAnswered(day: Long): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM fill_status WHERE answered = ?", arrayOf(day.toString()))
            .use { it.moveToFirst(); it.getInt(0) }

    /** Each reading of a word's kanji you've met in a story (core [MetReading]): 来:こ once you've read 来ない. */
    private fun createReadingMet(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reading_met (
                word_id INTEGER NOT NULL,
                reading TEXT NOT NULL,
                PRIMARY KEY (word_id, reading)
            )
            """,
        )
    }

    /**
     * Each spelling a word was met in a story (core [MetWord.spellingsIn]), with the sense that first use of it
     * meant and when (#1141): わかる and later 分かる. Kept by word, as [createReadingMet] is, so resetting a word
     * keeps where you met it, and read only by a kanji page, which lists the word under the kanji of each; the
     * card keeps only the first ([meetWords]).
     */
    private fun createSpellingMet(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS spelling_met (
                word_id INTEGER NOT NULL,
                spelling TEXT NOT NULL,
                sense INTEGER,
                gloss TEXT,
                met_at INTEGER NOT NULL,
                PRIMARY KEY (word_id, spelling)
            )
            """,
        )
    }

    /**
     * The spellings [met] in a chapter finished at [at], each word's in the order met. A spelling already met keeps
     * its meeting, unless this one is earlier: the backfill reads chapters after later ones may have been finished.
     */
    fun meetSpellings(db: SQLiteDatabase, met: Map<Long, List<MetWord>>, at: Long) {
        val insert = db.compileStatement("INSERT OR IGNORE INTO spelling_met (word_id, spelling, sense, gloss, met_at) VALUES (?, ?, ?, ?, ?)")
        val earlier = db.compileStatement("UPDATE spelling_met SET sense = ?, gloss = ?, met_at = ? WHERE word_id = ? AND spelling = ? AND met_at > ?")
        fun bindMeaning(s: android.database.sqlite.SQLiteStatement, from: Int, word: MetWord) {
            word.sense?.let { s.bindLong(from, it.toLong()) } ?: s.bindNull(from)
            word.gloss?.let { s.bindString(from + 1, it) } ?: s.bindNull(from + 1)
        }
        for ((id, words) in met) for (word in words) {
            insert.bindLong(1, id)
            insert.bindString(2, word.spelling)
            bindMeaning(insert, 3, word)
            insert.bindLong(5, at)
            if (insert.executeInsert() != -1L) continue
            bindMeaning(earlier, 1, word)
            earlier.bindLong(3, at)
            earlier.bindLong(4, id)
            earlier.bindString(5, word.spelling)
            earlier.bindLong(6, at)
            earlier.executeUpdateDelete()
        }
    }

    /** Every spelling each word was met in ([meetSpellings]), the first met first; every word for null [ids]. */
    fun spellingsMet(ids: Collection<Long>? = null): Map<Long, List<MetWord>> {
        if (ids != null && ids.isEmpty()) return emptyMap()
        val only = ids?.let { " WHERE word_id IN (${it.joinToString(",")})" }.orEmpty()
        return readableDatabase.rawQuery("SELECT word_id, spelling, sense, gloss FROM spelling_met$only ORDER BY met_at, rowid", null).use { c ->
            val out = LinkedHashMap<Long, MutableList<MetWord>>()
            while (c.moveToNext()) {
                out.getOrPut(c.getLong(0)) { ArrayList(1) }
                    .add(MetWord(c.getString(1), if (c.isNull(2)) null else c.getInt(2), if (c.isNull(3)) null else c.getString(3)))
            }
            out
        }
    }

    /**
     * Once, after the upgrade to version 19: the spellings of every chapter already read, as finishing it would have
     * met them, at when it was read. [spellings] gives a read story's (none for a grammar page or a warm-up). Then
     * each card's first meeting ([meetWords]) where no chapter gave it (a chapter's text changed since), as the
     * first met, so every word with one has at least that.
     */
    fun backfillSpellings(spellings: (StoryRow) -> Map<Long, List<MetWord>>) {
        if (getValue(SavedKeys.BACKFILL_SPELLINGS) == null) return
        val read = slimRows("read_at IS NOT NULL", null).values.sortedBy { it.readAt }
        val met = read.map { it to spellings(it) }
        transaction { db ->
            for ((row, words) in met) meetSpellings(db, words, row.readAt ?: 0)
            db.execSQL(
                "INSERT OR IGNORE INTO spelling_met (word_id, spelling, sense, gloss, met_at) " +
                    "SELECT word_id, met_spelling, met_sense, met_gloss, 0 FROM card WHERE direction = ? AND met_spelling IS NOT NULL",
                arrayOf<Any>(Direction.RECOGNITION.value),
            )
            db.delete("kv", "key = ?", arrayOf(SavedKeys.BACKFILL_SPELLINGS))
        }
    }

    /** The readings you've met of words [ids]. */
    fun metReadings(ids: Collection<Long>): Set<MetReading> {
        if (ids.isEmpty()) return emptySet()
        return readableDatabase.rawQuery(
            "SELECT word_id, reading FROM reading_met WHERE word_id IN (${ids.joinToString(",")})",
            null,
        ).use { c -> buildSet { while (c.moveToNext()) add(MetReading(c.getLong(0), c.getString(1))) } }
    }

    /**
     * Once, after the upgrade to version 14: the readings of every chapter you'd already read, as
     * finishing it would have met them. [readings] gives a read story's (none for a grammar page or a warm-up).
     */
    fun backfillReadings(readings: (StoryRow) -> Set<MetReading>) {
        if (getValue(SavedKeys.BACKFILL_READINGS) == null) return
        val met = slimRows("read_at IS NOT NULL", null).values.flatMap(readings)
        transaction {
            meetReadings(met)
            deleteValue(SavedKeys.BACKFILL_READINGS)
        }
    }

    /**
     * Once (#325): first reviews from a reading level filled in before they trickled in, spread again
     * from [today] as a fill now spreads them ([ReadLevel.firstDays]). Only cards the fill started
     * that you haven't answered or read since are moved; their history stays. [startOf] gives a
     * study day's start, and [ranks] each word's frequency rank, asked for only when it runs.
     * Whether it moved any card.
     */
    fun respreadLevelFill(today: Long, startOf: (Long) -> Long, ranks: () -> Map<Long, Int>): Boolean {
        if (getValue(SavedKeys.LEVEL_SPREAD) != null) return false
        val days = readableDatabase.rawQuery(
            "SELECT word_id, stability FROM card WHERE direction = ? AND state = ? AND start_source = ? AND reps = 0 AND stability IS NOT NULL",
            arrayOf(Direction.RECOGNITION.value.toString(), CardState.REVIEW.value.toString(), StartSource.LEVEL.value.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), Math.round(c.getDouble(1)).toInt().coerceAtLeast(1)) } }
        val firstDays = if (days.isEmpty()) emptyMap() else ReadLevel.firstDays(days, ranks())
        transaction { db ->
            val update = db.compileStatement("UPDATE card SET due_at = ? WHERE word_id = ? AND direction = ?")
            for ((id, day) in firstDays) {
                update.bindLong(1, startOf(today + day))
                update.bindLong(2, id)
                update.bindLong(3, Direction.RECOGNITION.value.toLong())
                update.executeUpdateDelete()
            }
            db.execSQL("INSERT OR REPLACE INTO kv (key, value) VALUES (?, '1')", arrayOf(SavedKeys.LEVEL_SPREAD))
        }
        return firstDays.isNotEmpty()
    }

    fun meetReadings(readings: Collection<MetReading>) = transaction { db ->
        for (r in readings) {
            db.execSQL("INSERT OR IGNORE INTO reading_met (word_id, reading) VALUES (?, ?)", arrayOf<Any>(r.wordId, r.reading))
        }
    }

    /** Your progress with each kana you've practised (core [KanaProgress]), and every answer. */
    private fun createKana(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kana (
                text TEXT PRIMARY KEY,
                stage INTEGER NOT NULL,
                introduced_day INTEGER,
                pass_days INTEGER NOT NULL,
                last_day INTEGER,
                late_check_at INTEGER,
                check_due INTEGER,
                checks INTEGER NOT NULL,
                confusions TEXT NOT NULL DEFAULT ''
            )
            """,
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kana_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                text TEXT NOT NULL,
                answered_at INTEGER NOT NULL,
                day INTEGER NOT NULL,
                correct INTEGER NOT NULL,
                millis INTEGER NOT NULL
            )
            """,
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS kana_log_day ON kana_log (day)")
    }

    /**
     * Version 9 dropped kana cards (direction 2, negative word ids), their
     * history and settings, and the new-word queue: words waiting there
     * unstarted never come up now that stories bring in new words.
     */
    private fun dropRemovedCards(db: SQLiteDatabase) {
        db.execSQL("DELETE FROM kv WHERE key IN ('${SavedKeys.KANA_KNOWN}', '${SavedKeys.RETIRED_NEW_KANA_PER_DAY}', '${SavedKeys.RETIRED_START_LEVEL}')")
        if (!hasColumn(db, "card", "direction")) return
        db.execSQL("DELETE FROM card WHERE state = 0 AND direction = 0 AND reps = 0 AND suspended = 0")
        db.execSQL("DELETE FROM review_log WHERE card_id IN (SELECT id FROM card WHERE direction = 2)")
        db.execSQL("DELETE FROM card WHERE direction = 2")
        db.execSQL("DELETE FROM word_progress WHERE word_id < 0")
    }

    /**
     * Version 8 dropped stories written by Claude. The bundled stories are
     * saved again from the app, so all that carries over is when you read them.
     */
    private fun keepOnlyBundledStories(db: SQLiteDatabase) {
        val hadStories = hasColumn(db, "story", "id")
        val hadPath = hasColumn(db, "story", "path_id")
        if (hadStories) db.execSQL("ALTER TABLE story RENAME TO old_story")
        createStories(db)
        if (hadPath) {
            db.execSQL(
                "INSERT INTO story (path_id, title, body, translations, read_at, read_ms) " +
                    "SELECT path_id, title, body, translations, read_at, read_ms FROM old_story WHERE path_id IS NOT NULL",
            )
        }
        if (hadStories) db.execSQL("DROP TABLE old_story")
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            generateSequence { if (c.moveToNext()) c.getString(1) else null }.any { it == column }
        }

    /** Replace the old points-based mastery with the value from each word's own card. */
    private fun deriveMastery(db: SQLiteDatabase) {
        db.rawQuery(
            "SELECT word_id, stability FROM card WHERE direction != ?",
            arrayOf(Direction.PRODUCTION.value.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val stability = if (c.isNull(1)) null else c.getDouble(1)
                db.update(
                    "word_progress",
                    ContentValues().apply { put("mastery", MasteryRules.fromStability(stability)) },
                    "word_id = ?",
                    arrayOf(c.getLong(0).toString()),
                )
            }
        }
    }

    private fun createStories(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE story (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                path_id TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                -- One line per sentence.
                translations TEXT NOT NULL DEFAULT '',
                read_at INTEGER,
                -- How long a reading took, no longer saved. Android 8's SQLite can't drop a column.
                read_ms INTEGER
            )
            """,
        )
    }

    // ------------------------------------------------------------ stories

    /**
     * Add the stories that come with the app ([titles], by path id), keeping whether you've read them,
     * and remove those it no longer has. Their text isn't saved (#710): the app reads it from the
     * stories it comes with, so starting it doesn't read or compare every chapter's. Text an older
     * version saved is cleared, which shrinks backups; an older version that restores one
     * writes its own text back, as it does whenever a story's text changes.
     * A row's title is the one it was first saved with: the app reads titles from the catalog.
     */
    fun syncPathStories(titles: Map<String, String>) = transaction { db ->
        val saved = slimRows(null, null)
        for (old in saved.values) if (old.pathId !in titles) db.delete("story", "id = ?", arrayOf(old.id.toString()))
        for ((id, title) in titles) {
            if (id in saved) continue
            val values = ContentValues().apply {
                put("path_id", id)
                put("title", title)
                put("body", "")
                put("translations", "")
            }
            db.insert("story", null, values)
        }
        // Only the first launch after the update, or a restore of an older backup, finds any.
        db.execSQL("UPDATE story SET body = '', translations = '' WHERE body != '' OR translations != ''")
    }

    /**
     * A chapter keeps only its latest finish, so a reread keeps the one it replaces in [SavedKeys.EARLIER_READS]:
     * a day whose only study was that reading stays a study day (#1272).
     */
    fun markStoryRead(id: Long, at: Long) {
        val values = ContentValues().apply { put("read_at", at) }
        writing {
            row(id)?.readAt?.takeIf { it != at }?.let { earlier ->
                setValues(mapOf(SavedKeys.EARLIER_READS to (earlierReads() + earlier).joinToString(",")))
            }
            writableDatabase.update("story", values, "id = ?", arrayOf(id.toString()))
        }
    }

    private fun earlierReads(): List<Long> =
        getValue(SavedKeys.EARLIER_READS)?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty()

    /** Each saved story's text, by path id: for tests, as the app saves none ([syncPathStories]). */
    @VisibleForTesting
    fun savedText(): Map<String, Pair<String, String>> =
        readableDatabase.rawQuery("SELECT path_id, body, translations FROM story", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1) to c.getString(2)) }
        }

    /** The stories that come with the app, keyed by path id, without their text. */
    fun pathRows(): Map<String, StoryRow> = slimRows(null, null)

    /** The saved path stories among [ids], by path id: a few rows, not the whole table. */
    fun pathRows(ids: Collection<String>): Map<String, StoryRow> =
        if (ids.isEmpty()) emptyMap() else slimRows("path_id IN (${ids.joinToString(",") { "?" }})", ids.toTypedArray())

    private fun slimRows(where: String?, args: Array<String>?): Map<String, StoryRow> =
        readableDatabase.rawQuery("SELECT id, path_id, read_at FROM story" + (where?.let { " WHERE $it" } ?: ""), args).use { c ->
            LinkedHashMap<String, StoryRow>(c.count * 2).apply {
                while (c.moveToNext()) {
                    val row = StoryRow(c.getLong(0), c.getString(1), if (c.isNull(2)) null else c.getLong(2))
                    put(row.pathId, row)
                }
            }
        }

    /** Saved story [id] without its text. */
    fun row(id: Long): StoryRow? = slimRows("id = ?", arrayOf(id.toString())).values.firstOrNull()


    // ------------------------------------------------------------ cards

    fun cards(where: String, args: Array<String>, orderBy: String, limit: Int? = null): List<Card> =
        readableDatabase.rawQuery(
            "SELECT $CARD_COLUMNS FROM card WHERE $where ORDER BY $orderBy" + (limit?.let { " LIMIT $it" } ?: ""),
            args,
        ).use { c -> buildList { while (c.moveToNext()) add(card(c)) } }

    fun card(id: Long): Card? = cards("id = ?", arrayOf(id.toString()), "id").firstOrNull()

    fun insertNewCard(
        db: SQLiteDatabase,
        wordId: Long,
        direction: Direction,
        sortKey: Long,
        suspended: Boolean = false,
        dueAt: Long = 0L,
    ): Long {
        val values = ContentValues().apply {
            put("suspended", if (suspended) 1 else 0)
            put("word_id", wordId)
            put("direction", direction.value)
            put("state", CardState.NEW.value)
            put("due_at", dueAt)
            put("reps", 0)
            put("lapses", 0)
            put("sort_key", sortKey)
        }
        return db.insertWithOnConflict("card", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun updateCard(db: SQLiteDatabase, card: Card) {
        val values = ContentValues().apply {
            put("state", card.state.value)
            putNullable("step", card.step)
            putNullable("stability", card.stability)
            putNullable("difficulty", card.difficulty)
            put("due_at", card.dueAt)
            putNullable("last_review_at", card.lastReviewAt)
            put("reps", card.reps)
            put("lapses", card.lapses)
            putNullable("introduced_day", card.introducedDay)
            put("start_source", card.startSource.value)
            put("reading_held", if (card.readingHeld) 1 else 0)
            putNullable("held_at", card.heldAt)
        }
        db.update("card", values, "id = ?", arrayOf(card.id.toString()))
    }

    /**
     * Lets stories hide the readings held since [Reviewer.HOLD_MILLIS] before [now] ([Card.readingHeld]), whatever the
     * cards have said: the English → Japanese card that usually frees one may come later (#1415). Only if no other
     * thread is writing, as Home calls it and never waits; its next visit does it then.
     */
    fun releaseHolds(now: Long) {
        if (!writer.tryLock()) return
        try {
            writableDatabase.execSQL(
                "UPDATE card SET reading_held = 0, held_at = NULL WHERE reading_held = 1 AND held_at <= ?",
                arrayOf<Any>(now - Reviewer.HOLD_MILLIS),
            )
        } finally {
            writer.unlock()
        }
    }

    /**
     * Brings back the reading of every word whose Japanese → English card had lapsed by being overdue at [now], due before
     * [before] ([Reviewer.lapsed], #2021): a story shows it until a bare Right. Not a suspended card, nor the level fill's
     * first reviews or its words confirmed known, which wait on the budget or have left reviews and are never overdue.
     * Only if no other thread is writing, as [releaseHolds]; called after it, so a hold the backstop let go on a card
     * still overdue is set again.
     */
    fun holdLapsed(before: Long, now: Long) {
        if (!writer.tryLock()) return
        try {
            writableDatabase.execSQL(
                """
                UPDATE card SET reading_held = 1, held_at = ?
                WHERE direction = ? AND state = ? AND reading_held = 0 AND due_at < ? AND suspended = 0 AND NOT $FILL_FIRST AND NOT $FILL_KNOWN
                """,
                arrayOf<Any>(now, Direction.RECOGNITION.value, CardState.REVIEW.value, before),
            )
        } finally {
            writer.unlock()
        }
    }

    fun setSuspended(db: SQLiteDatabase, wordId: Long, suspended: Boolean) {
        val values = ContentValues().apply { put("suspended", if (suspended) 1 else 0) }
        db.update("card", values, "word_id = ?", arrayOf(wordId.toString()))
    }

    fun isSuspended(wordId: Long): Boolean =
        count("SELECT COUNT(*) FROM card WHERE word_id = ? AND suspended = 1", wordId) > 0

    /**
     * Words [met] in a chapter just finished: each word's Japanese → English card keeps its first
     * meeting ([MetWord]) and never takes a later one, so a word met as 空く and then as 開く stays 空く.
     */
    fun meetWords(db: SQLiteDatabase, met: Map<Long, MetWord>) {
        for ((id, word) in met) {
            db.execSQL(
                "UPDATE card SET met_spelling = ?, met_sense = ?, met_gloss = ? WHERE word_id = ? AND direction = ? AND met_spelling IS NULL",
                arrayOf<Any?>(word.spelling, word.sense, word.gloss, id, Direction.RECOGNITION.value),
            )
        }
    }

    /** How word [wordId] was first met in a story, which its cards show; null before a chapter you finished met it. */
    fun metWord(wordId: Long): MetWord? = metWords(listOf(wordId))[wordId]

    /**
     * How each of [ids] was first met, in one query (every word met, for null), for a list to head them as
     * their cards do (#1076); words no chapter you finished has met are left out.
     */
    fun metWords(ids: Collection<Long>? = null): Map<Long, MetWord> {
        if (ids != null && ids.isEmpty()) return emptyMap()
        val only = ids?.let { " AND word_id IN (${it.joinToString(",")})" }.orEmpty()
        return readableDatabase.rawQuery(
            "SELECT word_id, met_spelling, met_sense, met_gloss FROM card WHERE direction = ? AND met_spelling IS NOT NULL$only",
            arrayOf(Direction.RECOGNITION.value.toString()),
        ).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    put(c.getLong(0), MetWord(c.getString(1), if (c.isNull(2)) null else c.getInt(2), if (c.isNull(3)) null else c.getString(3)))
                }
            }
        }
    }

    /** Recognition state, suspension and mastery for every word with a card. */
    fun wordStatuses(): Map<Long, WordStatus> = wordCards().statuses

    /**
     * [wordStatuses] and [startedWords] from one read of the recognition cards: Home and the path ask for
     * both, and each was the same join over every card (#980).
     */
    fun wordCards(): WordCards =
        readableDatabase.rawQuery(
            """
            SELECT c.word_id, c.state, c.suspended, COALESCE(p.mastery, 0), c.introduced_day, c.start_source, c.reading_held, c.id
            FROM card c LEFT JOIN word_progress p ON p.word_id = c.word_id
            WHERE c.direction = ?
            ORDER BY c.id
            """,
            arrayOf(Direction.RECOGNITION.value.toString()),
        ).use { c ->
            val statuses = LinkedHashMap<Long, WordStatus>(c.count * 2)
            val started = ArrayList<StartedWord>(c.count)
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val state = CardState.of(c.getInt(1))
                val mastery = c.getInt(3)
                statuses[id] = WordStatus(state, c.getInt(2) != 0, mastery, c.getInt(6) != 0)
                if (state != CardState.NEW) started += StartedWord(id, if (c.isNull(4)) null else c.getLong(4), mastery, StartSource.of(c.getInt(5)), c.getLong(7))
            }
            WordCards(statuses, started)
        }

    /** Removes every card, the mastery and the history of a word. */
    fun deleteWord(db: SQLiteDatabase, wordId: Long) {
        val id = arrayOf(wordId.toString())
        db.delete("review_log", "card_id IN (SELECT id FROM card WHERE word_id = ?)", id)
        db.delete("card", "word_id = ?", id)
        db.delete("word_progress", "word_id = ?", id)
        db.delete("fill_status", "word_id = ?", id)
    }

    fun logs(wordId: Long): List<Pair<Direction, ReviewEntry>> =
        readableDatabase.rawQuery(
            """
            SELECT c.direction, l.reviewed_at, l.correct, l.mastery_after, l.day, l.mastery_before
            FROM review_log l JOIN card c ON c.id = l.card_id
            WHERE c.word_id = ? AND l.kind = 0 ORDER BY l.reviewed_at DESC, l.id DESC
            """,
            arrayOf(wordId.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Direction.of(c.getInt(0)) to ReviewEntry(c.getLong(1), c.getInt(2) != 0, c.getInt(3), c.getLong(4), c.getInt(5)))
                }
            }
        }

    fun deleteCard(db: SQLiteDatabase, id: Long) {
        db.delete("card", "id = ?", arrayOf(id.toString()))
    }

    /** Rows written since the database was opened, by anything; it's one connection, so every write counts. */
    fun changes(): Long =
        readableDatabase.rawQuery("SELECT total_changes()", null).use {
            it.moveToFirst()
            it.getLong(0)
        }

    fun count(sql: String, vararg args: Any): Int =
        readableDatabase.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use {
            it.moveToFirst()
            it.getInt(0)
        }

    // ------------------------------------------------------------ mastery

    fun progress(wordId: Long): WordProgress =
        readableDatabase.rawQuery(
            "SELECT mastery, production_unlocked FROM word_progress WHERE word_id = ?",
            arrayOf(wordId.toString()),
        ).use { c ->
            if (c.moveToFirst()) WordProgress(wordId, c.getInt(0), c.getInt(1) != 0) else WordProgress(wordId)
        }

    fun saveProgress(db: SQLiteDatabase, progress: WordProgress) {
        val values = ContentValues().apply {
            put("word_id", progress.wordId)
            put("mastery", progress.mastery)
            put("production_unlocked", if (progress.productionUnlocked) 1 else 0)
        }
        db.insertWithOnConflict("word_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ------------------------------------------------------------ history

    /**
     * The only way rows go into the log. Write each as it happens, never back-dated:
     * Home replays the log in id order as time order ([MASTERY_CHANGES]). Rows are only added or
     * deleted, never updated: [WordGraph] keeps Home's graph until the log's count or last id moves.
     */
    fun insertLog(db: SQLiteDatabase, log: ReviewLog): Long {
        val values = ContentValues().apply {
            put("card_id", log.cardId)
            put("reviewed_at", log.reviewedAt)
            put("day", log.day)
            put("correct", if (log.correct) 1 else 0)
            put("state_before", log.stateBefore.value)
            put("state_after", log.stateAfter.value)
            putNullable("elapsed_days", log.elapsedDays)
            put("stability", log.stabilityAfter)
            put("difficulty", log.difficultyAfter)
            put("due_at", log.dueAt)
            put("mastery_before", log.masteryBefore)
            put("mastery_after", log.masteryAfter)
            put("kind", log.kind.value)
        }
        return db.insert("review_log", null, values)
    }

    fun deleteLog(db: SQLiteDatabase, id: Long) {
        db.delete("review_log", "id = ?", arrayOf(id.toString()))
    }

    /** Every logged change that took a word across to known, oldest first. */
    fun knownCrossings(): List<KnownCrossing> =
        readableDatabase.rawQuery(
            "SELECT c.word_id, l.day, l.kind, c.start_source FROM review_log l JOIN card c ON c.id = l.card_id " +
                "WHERE l.mastery_before < ${MasteryRules.HIDE_AT} AND l.mastery_after >= ${MasteryRules.HIDE_AT} ORDER BY l.id",
            null,
        ).use { c ->
            buildList { while (c.moveToNext()) add(KnownCrossing(c.getLong(0), c.getLong(1), LogKind.of(c.getInt(2)), StartSource.of(c.getInt(3)))) }
        }

    /** Whether any card has ever been answered, so the first card ever can say how reviews work (#1863). */
    fun anyAnswer(): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM review_log WHERE kind = 0 LIMIT 1", null).use { it.moveToFirst() }

    /** Answers per study day, from [fromDay] on. */
    fun answersPerDay(fromDay: Long): Map<Long, Int> =
        readableDatabase.rawQuery(
            "SELECT day, COUNT(*) FROM review_log WHERE day >= ? AND kind = 0 GROUP BY day",
            arrayOf(fromDay.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Answers and right answers per study day, from [fromDay] on. */
    fun answersAndRightPerDay(fromDay: Long): Map<Long, Pair<Int, Int>> =
        readableDatabase.rawQuery(
            "SELECT day, COUNT(*), SUM(correct) FROM review_log WHERE day >= ? AND kind = 0 GROUP BY day",
            arrayOf(fromDay.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1) to c.getInt(2)) } }

    /** Right answers and all answers on cards that were in review (not still learning), from [fromDay] on. */
    fun reviewRecall(fromDay: Long): Pair<Int, Int> =
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(correct), 0), COUNT(*) FROM review_log WHERE state_before = ? AND day >= ? AND kind = 0",
            arrayOf(CardState.REVIEW.value.toString(), fromDay.toString()),
        ).use { c ->
            c.moveToFirst()
            c.getInt(0) to c.getInt(1)
        }

    /**
     * A card coming up: a review (else an unlocked English → Japanese card), when it's due, when it
     * was last answered, and whether it's the reading level's fill (a [FILL_FIRST], or a filled word's
     * English → Japanese card), which the daily review budget holds back ([ReviewBudget]). A word
     * confirmed known ([FILL_KNOWN]) has none. [unlockedAt]: an English → Japanese card's sort key, when it
     * was unlocked (`DailyLimits.isNewDue`).
     */
    data class Upcoming(val review: Boolean, val dueAt: Long, val lastReviewAt: Long?, val fill: Boolean, val unlockedAt: Long = 0)

    /** Cards not suspended coming up: reviews due before [reviewsBefore], English → Japanese cards before [newBefore]. */
    fun upcoming(reviewsBefore: Long, newBefore: Long): List<Upcoming> =
        readableDatabase.rawQuery(
            """
            SELECT state = ${CardState.REVIEW.value}, due_at, last_review_at,
                CASE WHEN state = ${CardState.REVIEW.value} THEN $FILL_FIRST ELSE $FILLED_WORD END,
                CASE WHEN state = ${CardState.REVIEW.value} THEN 0 ELSE sort_key * 1000 END
            FROM card
            WHERE suspended = 0 AND NOT $FILL_KNOWN AND (
                (state = ${CardState.REVIEW.value} AND due_at < ?) OR
                (state = ${CardState.NEW.value} AND direction = ${Direction.PRODUCTION.value} AND due_at < ?)
            )
            """,
            arrayOf(reviewsBefore.toString(), newBefore.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(Upcoming(c.getInt(0) == 1, c.getLong(1), if (c.isNull(2)) null else c.getLong(2), c.getInt(3) == 1, c.getLong(4)))
            }
        }

    // ------------------------------------------------------------ backup

    /** Fold any write-ahead log into the main file, so the file alone is a complete copy. */
    fun checkpoint() {
        writing { writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() } }
    }

    /** The path ids of the chapters whose latest finish is in [from] until [until] (#1655). */
    fun readBetween(from: Long, until: Long): List<String> =
        readableDatabase.rawQuery(
            "SELECT path_id FROM story WHERE read_at >= ? AND read_at < ? AND path_id IS NOT NULL",
            arrayOf(from.toString(), until.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    /** When the last chapter finished in [from, until) was, or null: [Pace.reviewedSinceRead] (#1714). */
    fun lastReadBetween(from: Long, until: Long): Long? =
        readableDatabase.rawQuery(
            "SELECT MAX(read_at) FROM story WHERE read_at >= ? AND read_at < ? AND path_id IS NOT NULL",
            arrayOf(from.toString(), until.toString()),
        ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    /** Every time a chapter was finished: each one's latest, and the earlier ones rereads replaced (#1272). */
    fun storyReadTimes(): List<Long> =
        readableDatabase.rawQuery("SELECT read_at FROM story WHERE read_at IS NOT NULL", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        } + earlierReads()

    /**
     * Each started word's first day, its mastery now and how it was started,
     * from the recognition card. Words filled in or imported before version 10
     * have no first day.
     */
    fun startedWords(): List<StartedWord> = wordCards().started

    /** The review log's row count, last id and that row's time: together they move with any row added or deleted. */
    data class LogStamp(val count: Long, val lastId: Long, val lastAt: Long?)

    fun logStamp(): LogStamp =
        readableDatabase.rawQuery(
            "SELECT COUNT(*), COALESCE(MAX(id), 0), (SELECT reviewed_at FROM review_log ORDER BY id DESC LIMIT 1) FROM review_log",
            null,
        ).use {
            it.moveToFirst()
            LogStamp(it.getLong(0), it.getLong(1), if (it.isNull(2)) null else it.getLong(2))
        }

    /** How many log rows come after [id], and when the row [id] was logged (null if it's gone). */
    fun logAfter(id: Long): Pair<Long, Long?> =
        readableDatabase.rawQuery(
            "SELECT (SELECT COUNT(*) FROM review_log WHERE id > ?1), (SELECT reviewed_at FROM review_log WHERE id = ?1)",
            arrayOf(id.toString()),
        ).use {
            it.moveToFirst()
            it.getLong(0) to if (it.isNull(1)) null else it.getLong(1)
        }

    /**
     * Every recognition review's mastery change logged after row [after], oldest first, read [pageSize] rows at a time.
     * One cursor over the whole log is slow: Android refills its 2 MB window by running the
     * query again from the first row, so a long log was read many times over (#478).
     */
    fun masteryChanges(after: Long = 0, pageSize: Int = MASTERY_PAGE): List<MasteryChange> = buildList {
        val direction = Direction.RECOGNITION.value.toString()
        var after = after
        while (true) {
            val read = readableDatabase.rawQuery(MASTERY_CHANGES, arrayOf(direction, after.toString(), pageSize.toString())).use { c ->
                while (c.moveToNext()) {
                    add(MasteryChange(c.getLong(0), c.getLong(1), c.getInt(2), c.getInt(3), LogKind.of(c.getInt(4))))
                    after = c.getLong(5)
                }
                c.count
            }
            if (read < pageSize) break
        }
    }

    /** Study days with at least one answer, newest first. */
    fun studyDays(): List<Long> =
        readableDatabase.rawQuery(STUDY_DAYS, null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }

    /**
     * The first 4 days a Japanese → English card was answered, so shown, oldest first: [Repository.inFirstStudyDays]
     * counts these, not kana or reading days, and four are enough to tell the fourth from the third. Capped so a long
     * history isn't walked at each sitting's first card.
     */
    fun recognitionDays(): Set<Long> =
        readableDatabase.rawQuery(
            "SELECT DISTINCT l.day FROM review_log l JOIN card c ON c.id = l.card_id WHERE l.kind = 0 AND c.direction = ? ORDER BY l.day LIMIT 4",
            arrayOf(Direction.RECOGNITION.value.toString()),
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }

    // ------------------------------------------------------------ kana

    /** Each kana question answered from [sinceDay] on, in order, for [SittingPace.measure], each kana's first ever marked. */
    fun kanaAnswers(sinceDay: Long): List<KanaAnswer> =
        readableDatabase.rawQuery(
            "SELECT answered_at, correct, id IN (SELECT MIN(id) FROM kana_log GROUP BY text) FROM kana_log WHERE day >= ? ORDER BY answered_at",
            arrayOf(sinceDay.toString()),
        ).use { c ->
            buildList { while (c.moveToNext()) add(KanaAnswer(c.getLong(0), c.getInt(1) != 0, c.getInt(2) != 0)) }
        }

    /** Each card answered (not read or marked known) from [sinceDay] on, in order, for [SittingPace.measure]. */
    fun cardAnswers(sinceDay: Long): List<CardAnswer> =
        readableDatabase.rawQuery(
            "SELECT l.card_id, l.reviewed_at, l.correct, l.state_before, c.direction = ? FROM review_log l JOIN card c ON c.id = l.card_id " +
                "WHERE l.kind = ? AND l.day >= ? ORDER BY l.reviewed_at, l.id",
            arrayOf(Direction.RECOGNITION.value.toString(), LogKind.ANSWER.value.toString(), sinceDay.toString()),
        ).use { c ->
            CardAnswer.of(
                buildList {
                    while (c.moveToNext()) {
                        add(LoggedAnswer(c.getLong(0), c.getLong(1), c.getInt(2) != 0, CardState.of(c.getInt(3)), c.getInt(4) != 0))
                    }
                },
            )
        }

    fun kanaProgress(): Map<String, KanaProgress> {
        // How long each kana's last answer took, a miss as the slowest: which kana a full day checks first (#842).
        val last = readableDatabase.rawQuery(
            "SELECT text, correct, millis FROM kana_log WHERE id IN (SELECT MAX(id) FROM kana_log GROUP BY text)",
            null,
        ).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), if (c.getInt(1) == 0) KanaProgress.MISSED else c.getLong(2)) }
        }
        return readableDatabase.rawQuery(
            "SELECT text, stage, introduced_day, pass_days, last_day, late_check_at, check_due, checks, confusions FROM kana",
            null,
        ).use { c ->
            fun long(i: Int) = if (c.isNull(i)) null else c.getLong(i)
            buildMap {
                while (c.moveToNext()) {
                    val text = c.getString(0)
                    put(
                        text,
                        KanaProgress(
                            text = text,
                            stage = KanaStage.of(c.getInt(1)),
                            introducedDay = long(2),
                            passDays = c.getInt(3),
                            lastDay = long(4),
                            lateCheckAt = long(5),
                            checkDue = long(6),
                            checks = c.getInt(7),
                            confusions = c.getString(8).split(' ').filter { it.isNotEmpty() },
                            lastMillis = last[text],
                        ),
                    )
                }
            }
        }
    }

    /** Save [progress] and log the answer that led to it. */
    fun saveKana(progress: KanaProgress, answeredAt: Long, day: Long, correct: Boolean, millis: Long) = transaction { db ->
        putKana(db, progress)
        db.insert(
            "kana_log",
            null,
            ContentValues().apply {
                put("text", progress.text)
                put("answered_at", answeredAt)
                put("day", day)
                put("correct", if (correct) 1 else 0)
                put("millis", millis)
            },
        )
    }

    /** Kana a chapter's reading counted as checked ([KanaState.readCredits], #2049): their progress, with no answer logged. */
    fun creditKana(progress: Collection<KanaProgress>) = transaction { db -> progress.forEach { putKana(db, it) } }

    private fun putKana(db: SQLiteDatabase, progress: KanaProgress) {
        val values = ContentValues().apply {
            put("text", progress.text)
            put("stage", progress.stage.value)
            putNullable("introduced_day", progress.introducedDay)
            put("pass_days", progress.passDays)
            putNullable("last_day", progress.lastDay)
            putNullable("late_check_at", progress.lateCheckAt)
            putNullable("check_due", progress.checkDue)
            put("checks", progress.checks)
            put("confusions", progress.confusions.joinToString(" "))
        }
        db.insertWithOnConflict("kana", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** For each kana, the study days from [sinceDay] on whose first answer of it was right (#1247). */
    fun kanaFirstRight(sinceDay: Long): Map<String, Set<Long>> =
        readableDatabase.rawQuery(
            "SELECT text, day FROM kana_log WHERE correct = 1 AND id IN (SELECT MIN(id) FROM kana_log WHERE day >= ? GROUP BY text, day)",
            arrayOf(sinceDay.toString()),
        ).use { c ->
            val out = HashMap<String, MutableSet<Long>>()
            while (c.moveToNext()) out.getOrPut(c.getString(0)) { HashSet() }.add(c.getLong(1))
            out
        }

    /** Study days with kana practice. */
    fun kanaDays(): List<Long> =
        readableDatabase.rawQuery("SELECT DISTINCT day FROM kana_log", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }

    // ------------------------------------------------------------ settings

    fun getValue(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM kv WHERE key = ?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    fun deleteValue(key: String) {
        writing { writableDatabase.delete("kv", "key = ?", arrayOf(key)) }
    }

    fun setValues(values: Map<String, String>): Unit = writing {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((key, value) in values) {
                db.insertWithOnConflict(
                    "kv",
                    null,
                    ContentValues().apply {
                        put("key", key)
                        put("value", value)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** [block] in one transaction, as the only writer ([writing]). */
    fun <T> transaction(block: (SQLiteDatabase) -> T): T = writing { snapshot(block) }

    /**
     * [block] in one transaction without the writer lock: for reads that must see one moment, such as the
     * words graph's stamp and rows. It still holds the database's connection until it ends, so writes (and
     * reads, where the pool has one connection) wait for it there; it only keeps clear of the writer lock's
     * order, as the words graph takes its own lock first.
     */
    fun <T> snapshot(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun card(c: Cursor) = Card(
        id = c.getLong(0),
        wordId = c.getLong(1),
        direction = Direction.of(c.getInt(2)),
        state = CardState.of(c.getInt(3)),
        step = if (c.isNull(4)) null else c.getInt(4),
        stability = if (c.isNull(5)) null else c.getDouble(5),
        difficulty = if (c.isNull(6)) null else c.getDouble(6),
        dueAt = c.getLong(7),
        lastReviewAt = if (c.isNull(8)) null else c.getLong(8),
        reps = c.getInt(9),
        lapses = c.getInt(10),
        introducedDay = if (c.isNull(11)) null else c.getLong(11),
        startSource = StartSource.of(c.getInt(12)),
        readingHeld = c.getInt(13) != 0,
        heldAt = if (c.isNull(14)) null else c.getLong(14),
    )

    private fun ContentValues.putNullable(key: String, value: Any?) {
        when (value) {
            null -> putNull(key)
            is Int -> put(key, value)
            is Long -> put(key, value)
            is Double -> put(key, value)
            else -> error("unsupported type for $key")
        }
    }

    companion object {
        const val NAME = "progress.db"
        const val VERSION = 20

        /**
         * A level-filled word's Japanese → English card whose first review, which the daily budget holds
         * back ([ReviewBudget]), is still to come ([createFillStatus]). A read in a story doesn't change that.
         */
        val FILL_FIRST =
            "(direction = ${Direction.RECOGNITION.value} AND start_source = ${StartSource.LEVEL.value} AND word_id NOT IN (SELECT word_id FROM fill_status WHERE answered IS NOT NULL))"

        /** A card whose word the reading level filled in: its Japanese → English card began that way. */
        val FILLED_WORD =
            "word_id IN (SELECT word_id FROM card WHERE direction = ${Direction.RECOGNITION.value} AND start_source = ${StartSource.LEVEL.value})"

        /** A card of a filled word confirmed known ([FillStatus.KNOWN]): out of reviews. */
        val FILL_KNOWN = "word_id IN (SELECT word_id FROM fill_status WHERE status = ${FillStatus.KNOWN.value})"

        /**
         * Logs are written as they happen ([insertLog]), so id order is time order. Sorting by
         * reviewed_at instead made SQLite sort the whole log, again for every
         * cursor window: seconds on Home after a few years of reviews (#314).
         */
        internal const val MASTERY_CHANGES = """
            SELECT c.word_id, l.day, l.mastery_before, l.mastery_after, l.kind, l.id
            FROM review_log l JOIN card c ON c.id = l.card_id
            WHERE c.direction = ? AND l.id > ?
            ORDER BY l.id
            LIMIT ?
            """

        /**
         * Jumps from one day to the next one down in the review_log_day index, so it costs
         * about a lookup a study day. SELECT DISTINCT read every row of the log (#479).
         */
        internal const val STUDY_DAYS = """
            WITH RECURSIVE study(day) AS (
                SELECT MAX(day) FROM review_log WHERE kind = 0
                UNION ALL
                SELECT (SELECT MAX(day) FROM review_log WHERE kind = 0 AND day < study.day)
                FROM study WHERE day IS NOT NULL
            )
            SELECT day FROM study WHERE day IS NOT NULL ORDER BY day DESC
            """

        /** Rows of [MASTERY_CHANGES] a page: well inside one cursor window (about 20,000 of these rows). */
        private const val MASTERY_PAGE = 10_000
        private const val CARD_COLUMNS =
            "id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, reading_held, held_at"
    }
}
