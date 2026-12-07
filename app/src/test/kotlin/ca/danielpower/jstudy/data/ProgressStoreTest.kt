package ca.danielpower.jstudy.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.ReadingsMet
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.ui.showsRuby
import ca.danielpower.jstudy.core.ReviewLog
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.WordProgress
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.StoryRow

@RunWith(RobolectricTestRunner::class)
class ProgressStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: ProgressStore

    @Before
    fun open() {
        context.deleteDatabase(ProgressStore.NAME)
        store = ProgressStore(context)
    }

    @After
    fun close() {
        store.close()
    }

    private fun wordIds(direction: Direction) =
        store.cards("direction = ?", arrayOf(direction.value.toString()), "id").map { it.wordId }.toSet()

    private fun log(cardId: Long, day: Long, correct: Boolean, before: CardState = CardState.REVIEW) = ReviewLog(
        cardId = cardId, reviewedAt = day * 86_400_000L, day = day, correct = correct,
        stateBefore = before, stateAfter = CardState.REVIEW, elapsedDays = 3,
        stabilityAfter = 10.0, difficultyAfter = 5.0, dueAt = 0, masteryBefore = 40, masteryAfter = 50,
    )

    @Test
    fun respreadLevelFillMovesOnlyUnansweredFillCardsAndOnlyOnce() {
        val day = 86_400_000L
        fun startOf(d: Long) = d * day
        val ids = store.transaction { db ->
            (1L..300L).associateWith { word ->
                val id = store.insertNewCard(db, word, Direction.RECOGNITION, word)
                val source = if (word == 300L) StartSource.STORY else StartSource.LEVEL
                // Word 1 has been answered since the fill; the rest are as the old fill left them, due in two weeks.
                store.updateCard(
                    db,
                    store.card(id)!!.copy(
                        state = CardState.REVIEW, stability = 15.0, difficulty = 5.0, dueAt = startOf(100 + word % 14),
                        reps = if (word == 1L) 1 else 0, introducedDay = 98, startSource = source,
                    ),
                )
                id
            }
        }
        store.transaction { store.insertLog(it, log(ids.getValue(2), day = 98, correct = true)) }

        store.respreadLevelFill(today = 100, startOf = ::startOf) { emptyMap() }
        val dues = ids.mapValues { store.card(it.value)!!.dueAt / day - 100 }
        assertEquals(1L % 14, dues[1L])
        assertEquals(300L % 14, dues[300L])
        val spread = (2L..299L).map { dues.getValue(it) }
        assertEquals(1L..30L, spread.min()..spread.max())
        assertTrue(spread.groupingBy { it }.eachCount().values.all { it <= 10 })
        assertEquals(1, store.logs(2).size)
        assertEquals(15.0, store.card(ids.getValue(2))!!.stability!!, 0.0)

        // Done once: later changes to a fill card's due date stay.
        store.transaction { db -> store.updateCard(db, store.card(ids.getValue(2))!!.copy(dueAt = startOf(500))) }
        store.respreadLevelFill(today = 120, startOf = ::startOf) { error("Only once") }
        assertEquals(startOf(500), store.card(ids.getValue(2))!!.dueAt)
    }

    @Test
    fun cardsRoundTripEveryField() {
        val id = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.RECOGNITION, sortKey = 1) }
        val fresh = store.card(id)!!
        assertEquals(Card(id = id, wordId = 7, direction = Direction.RECOGNITION), fresh)

        val reviewed = fresh.copy(
            state = CardState.RELEARNING, step = 0, stability = 2.5, difficulty = 6.25,
            dueAt = 123_456, lastReviewAt = 100_000, reps = 4, lapses = 1, introducedDay = 20_000, startSource = StartSource.IMPORT,
        )
        store.transaction { store.updateCard(it, reviewed) }
        assertEquals(reviewed, store.card(id))

        // Nulls go back as nulls.
        val cleared = reviewed.copy(step = null, stability = null, difficulty = null, lastReviewAt = null, introducedDay = null, startSource = StartSource.STORY)
        store.transaction { store.updateCard(it, cleared) }
        assertEquals(cleared, store.card(id))
    }

    @Test
    fun aWordHasOneCardPerDirection() {
        store.transaction {
            assertTrue(store.insertNewCard(it, 7, Direction.RECOGNITION, 1) > 0)
            assertEquals(-1L, store.insertNewCard(it, 7, Direction.RECOGNITION, 2))
            assertTrue(store.insertNewCard(it, 7, Direction.PRODUCTION, 3) > 0)
        }
        assertEquals(setOf(7L), wordIds(Direction.RECOGNITION))
        assertEquals(setOf(7L), wordIds(Direction.PRODUCTION))
    }

    @Test
    fun statusesJoinMasteryAndSuspension() {
        store.transaction {
            store.insertNewCard(it, 7, Direction.RECOGNITION, 1)
            store.insertNewCard(it, 8, Direction.RECOGNITION, 2, suspended = true)
            store.saveProgress(it, WordProgress(7, mastery = 55, productionUnlocked = true))
        }
        assertEquals(
            mapOf(7L to WordStatus(CardState.NEW, false, 55, barePassed = false), 8L to WordStatus(CardState.NEW, true, 0, barePassed = false)),
            store.wordStatuses(),
        )
        assertTrue(store.isSuspended(8))
        store.transaction { store.setSuspended(it, 8, false) }
        assertFalse(store.isSuspended(8))
    }

    @Test
    fun progressDefaultsAndReplaces() {
        assertEquals(WordProgress(7), store.progress(7))
        store.transaction { store.saveProgress(it, WordProgress(7, mastery = 30)) }
        store.transaction { store.saveProgress(it, WordProgress(7, mastery = 60, productionUnlocked = true)) }
        assertEquals(WordProgress(7, mastery = 60, productionUnlocked = true), store.progress(7))
    }

    @Test
    fun deletingAWordRemovesItsCardsProgressAndHistory() {
        val (kept, gone) = store.transaction {
            val kept = store.insertNewCard(it, 1, Direction.RECOGNITION, 1)
            val gone = store.insertNewCard(it, 7, Direction.RECOGNITION, 2)
            store.insertNewCard(it, 7, Direction.PRODUCTION, 3)
            store.saveProgress(it, WordProgress(7, mastery = 50))
            store.insertLog(it, log(kept, 10, true))
            store.insertLog(it, log(gone, 10, true))
            kept to gone
        }
        assertEquals(1, store.logs(7).size)
        store.transaction { store.deleteWord(it, 7) }
        assertNull(store.card(gone))
        assertEquals(emptyList<Any>(), store.logs(7))
        assertEquals(WordProgress(7), store.progress(7))
        assertEquals(1, store.logs(1).size)
        assertEquals(kept, store.card(kept)!!.id)
    }

    @Test
    fun historyCountsPerDay() {
        store.transaction {
            store.insertLog(it, log(1, 10, true))
            store.insertLog(it, log(1, 11, false))
            store.insertLog(it, log(2, 11, true))
            store.insertLog(it, log(3, 11, true, before = CardState.LEARNING))
        }
        assertEquals(mapOf(10L to 1, 11L to 3), store.answersPerDay(0))
        assertEquals(mapOf(11L to 3), store.answersPerDay(11))
        assertEquals(mapOf(10L to (1 to 1), 11L to (3 to 2)), store.answersAndRightPerDay(0))
        // Learning answers don't count toward recall.
        assertEquals(2 to 3, store.reviewRecall(0))
        assertEquals(0 to 0, store.reviewRecall(12))
        assertEquals(listOf(11L, 10L), store.studyDays())
    }

    @Test
    fun upcomingCardsSkipSuspendedAndLaterCards() {
        store.transaction {
            for ((word, due) in listOf(1L to 100L, 2L to 200L, 3L to 300L)) {
                val id = store.insertNewCard(it, word, Direction.RECOGNITION, word, suspended = word == 2L)
                store.updateCard(it, store.card(id)!!.copy(state = CardState.REVIEW, dueAt = due))
            }
            store.insertNewCard(it, 1L, Direction.PRODUCTION, 1L, dueAt = 150L)
            store.insertNewCard(it, 3L, Direction.PRODUCTION, 3L, dueAt = 250L)
        }
        assertEquals(
            listOf(ProgressStore.Upcoming(true, 100L, null, false), ProgressStore.Upcoming(false, 150L, null, false)),
            store.upcoming(reviewsBefore = 250, newBefore = 200).sortedBy { it.dueAt },
        )
    }

    @Test
    fun settingsAreStoredAndReplaced() {
        assertNull(store.getValue("new_per_day"))
        store.setValues(mapOf("new_per_day" to "10", "theme" to "dark"))
        store.setValues(mapOf("new_per_day" to "15"))
        assertEquals("15", store.getValue("new_per_day"))
        assertEquals("dark", store.getValue("theme"))
    }

    @Test
    fun finishingAStoryMarksItRead() {
        store.syncPathStories(mapOf("path-01" to "Cat"))
        val id = store.pathRows().getValue("path-01").id
        assertNull(store.row(id)!!.readAt)
        store.markStoryRead(id, 500)
        assertEquals(500L, store.row(id)!!.readAt)
    }

    // Home is kept on a resume only while this stays put (#315), so every way progress moves must move it.
    @Test
    fun changesMoveWithReviewsReadsAndKanaButNotWithLooking() {
        store.syncPathStories(mapOf("path-01" to "Cat"))
        val story = store.pathRows().getValue("path-01").id
        val card = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.RECOGNITION, sortKey = 1) }

        var last = store.changes()
        fun moved(): Boolean = store.changes().let { now -> (now != last).also { last = now } }

        store.masteryChanges()
        store.startedWords()
        store.kanaProgress()
        assertFalse(moved())

        // Back from a review.
        store.transaction { store.insertLog(it, log(card, 10, true)) }
        assertTrue(moved())
        // Back from a chapter.
        store.markStoryRead(story, 500)
        assertTrue(moved())
        // Back from kana practice.
        store.saveKana(KanaProgress("か", KanaStage.LEARNING, introducedDay = 5, lastDay = 5), 1000, 5, true, 900)
        assertTrue(moved())
        store.setValues(mapOf("theme" to "dark"))
        assertTrue(moved())
    }

    @Test
    fun pathStoriesAreSavedOnceWithoutTheirText() {
        store.syncPathStories(mapOf("path-01" to "猫"))
        val saved = store.pathRows().getValue("path-01")
        store.markStoryRead(saved.id, 500)
        store.syncPathStories(mapOf("path-01" to "猫"))
        assertEquals(StoryRow(saved.id, "path-01", 500L), store.pathRows().getValue("path-01"))
        assertEquals("" to "", store.savedText().getValue("path-01"))
    }

    // An older version saved every chapter's text (#710): it's cleared, and when you read it stays.
    @Test
    fun textAnOlderVersionSavedIsCleared() {
        store.writableDatabase.execSQL("INSERT INTO story (path_id, title, body, translations, read_at) VALUES ('path-01', 'Cat', '猫だ。', 'A cat.', 500)")
        store.syncPathStories(mapOf("path-01" to "Cat", "path-02" to "Dog"))
        assertEquals(500L, store.pathRows().getValue("path-01").readAt)
        assertEquals(mapOf("path-01" to ("" to ""), "path-02" to ("" to "")), store.savedText())
    }

    @Test
    fun pathStoriesTheAppNoLongerHasAreRemoved() {
        store.syncPathStories(mapOf("old-01" to "Cat", "new-01" to "Cat"))
        store.syncPathStories(mapOf("new-01" to "Cat"))
        assertEquals(setOf("new-01"), store.pathRows().keys)
    }

    @Test
    fun upgradingToVersion8KeepsOnlyWhenBundledStoriesWereRead() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE story (id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL, title TEXT NOT NULL, " +
                    "body TEXT NOT NULL, prompt TEXT NOT NULL, length TEXT NOT NULL, difficulty TEXT NOT NULL, " +
                    "translations TEXT NOT NULL DEFAULT '', part INTEGER, previous_id INTEGER, read_at INTEGER, read_ms INTEGER, path_id TEXT)",
            )
            db.execSQL("INSERT INTO story (created_at, title, body, prompt, length, difficulty) VALUES (1, '猫', '一', 'cats', 'SHORT', 'EASY')")
            db.execSQL(
                "INSERT INTO story (created_at, title, body, prompt, length, difficulty, translations, read_at, read_ms, path_id) " +
                    "VALUES (1, 'Cat', '猫だ。', '', '', '', 'A cat.', 2, 3, 'path-01')",
            )
            db.version = 7
        }
        store = ProgressStore(context)
        val story = store.pathRows().values.single()
        assertEquals(StoryRow(story.id, "path-01", readAt = 2), story)
        assertEquals("猫だ。" to "A cat.", store.savedText().getValue("path-01"))
    }

    @Test
    fun aFailedTransactionWritesNothing() {
        runCatching {
            store.transaction {
                store.insertNewCard(it, 7, Direction.RECOGNITION, 1)
                error("boom")
            }
        }
        assertEquals(emptySet<Long>(), wordIds(Direction.RECOGNITION))
    }

    @Test
    fun upgradingFromVersion3DerivesMasteryFromStability() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        // A version 3 database with points-based mastery.
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            db.version = 3
            fun card(word: Long, direction: Direction, stability: Double?) = db.insert(
                "card", null,
                ContentValues().apply {
                    put("word_id", word)
                    put("direction", direction.value)
                    put("state", if (stability == null) CardState.NEW.value else CardState.REVIEW.value)
                    if (stability == null) putNull("stability") else put("stability", stability)
                    put("due_at", 0L)
                    put("reps", 0)
                    put("lapses", 0)
                    put("sort_key", word)
                },
            )
            fun mastery(word: Long, points: Int) = db.insert(
                "word_progress", null,
                ContentValues().apply {
                    put("word_id", word)
                    put("mastery", points)
                    put("production_unlocked", 1)
                },
            )
            card(1, Direction.RECOGNITION, 30.0)
            card(1, Direction.PRODUCTION, 1.0)
            mastery(1, 10)
            card(2, Direction.RECOGNITION, null)
            mastery(2, 80)
        }

        store = ProgressStore(context)
        assertEquals(WordProgress(1, mastery = 70, productionUnlocked = true), store.progress(1))
        assertEquals(WordProgress(2, mastery = 0, productionUnlocked = true), store.progress(2))
    }

    @Test
    fun upgradingToVersion9DropsKanaCardsAndQueuedWords() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            db.version = 8
            fun card(word: Long, direction: Int) = db.insert(
                "card", null,
                ContentValues().apply {
                    put("word_id", word)
                    put("direction", direction)
                    put("state", CardState.REVIEW.value)
                    put("due_at", 0L)
                    put("reps", 1)
                    put("lapses", 0)
                    put("sort_key", 0)
                },
            )
            card(7, Direction.RECOGNITION.value)
            card(-1, 2)
            // Waiting unstarted in the old new-word queue.
            db.execSQL(
                "INSERT INTO card (word_id, direction, state, due_at, reps, lapses, sort_key) VALUES (8, 0, 0, 0, 0, 0, 1)",
            )
            db.execSQL("INSERT INTO word_progress (word_id, mastery, production_unlocked) VALUES (7, 50, 0), (-1, 40, 0)")
            db.execSQL("INSERT INTO kv (key, value) VALUES ('kana_known', 'none')")
        }

        store = ProgressStore(context)
        assertEquals(1, store.count("SELECT COUNT(*) FROM card"))
        assertEquals(setOf(7L), wordIds(Direction.RECOGNITION))
        assertEquals(0, store.progress(-1).mastery)
        assertEquals(50, store.progress(7).mastery)
        assertNull(store.getValue("kana_known"))
    }
    @Test
    fun upgradingToVersion10AddsStartSource() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            // A version 9 card table, without start_source.
            db.execSQL("DROP TABLE card")
            db.execSQL(
                "CREATE TABLE card (id INTEGER PRIMARY KEY AUTOINCREMENT, word_id INTEGER NOT NULL, direction INTEGER NOT NULL, " +
                    "state INTEGER NOT NULL, step INTEGER, stability REAL, difficulty REAL, due_at INTEGER NOT NULL, " +
                    "last_review_at INTEGER, reps INTEGER NOT NULL, lapses INTEGER NOT NULL, introduced_day INTEGER, " +
                    "sort_key INTEGER NOT NULL, suspended INTEGER NOT NULL DEFAULT 0, UNIQUE (word_id, direction))",
            )
            db.execSQL(
                "INSERT INTO card (word_id, direction, state, due_at, reps, lapses, introduced_day, sort_key) VALUES (7, 0, 2, 0, 1, 0, 20000, 0)",
            )
            db.version = 9
        }

        store = ProgressStore(context)
        val card = store.cards("word_id = ?", arrayOf("7"), "id").single()
        assertEquals(20_000L, card.introducedDay)
        assertEquals(StartSource.STORY, card.startSource)
        // The review log gains its kind column too, and old rows are answers.
        store.transaction { store.insertLog(it, log(card.id, day = 5, correct = true).copy(kind = LogKind.READ)) }
        assertEquals(1, store.count("SELECT COUNT(*) FROM review_log WHERE kind = 1"))
    }

    @Test
    fun upgradingToVersion11IndexesTheLogByCardAndClearsRemovedSettings() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            // A version 10 database: no card index on the log, and settings the app no longer has.
            db.execSQL("DROP INDEX review_log_card")
            db.execSQL("INSERT INTO kv (key, value) VALUES ('retention', '0.9'), ('mastery_known', '40'), ('reminder_minute', '480')")
            db.version = 10
        }

        store = ProgressStore(context)
        assertEquals(1, store.count("SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'review_log_card'"))
        assertNull(store.getValue("retention"))
        assertNull(store.getValue("mastery_known"))
        assertEquals("480", store.getValue("reminder_minute"))
    }

    @Test
    fun readsInStoriesStayOutOfAnswerStats() {
        val id = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.RECOGNITION, sortKey = 1) }
        store.transaction {
            store.insertLog(it, log(id, day = 10, correct = true))
            store.insertLog(it, log(id, day = 10, correct = true).copy(kind = LogKind.READ))
            store.insertLog(it, log(id, day = 11, correct = true).copy(kind = LogKind.READ))
        }
        assertEquals(mapOf(10L to 1), store.answersPerDay(0))
        assertEquals(1 to 1, store.reviewRecall(0))
        assertEquals(listOf(10L), store.studyDays())
        assertEquals(3, store.masteryChanges().size)
        assertEquals("the word page lists answers only", 1, store.logs(7).size)
    }

    @Test
    fun homesWordHistoryReadsTheLogInOrderWithoutSortingIt() {
        val id = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.RECOGNITION, sortKey = 1) }
        store.transaction {
            store.insertLog(it, log(id, day = 10, correct = true).copy(masteryBefore = 0, masteryAfter = 20))
            store.insertLog(it, log(id, day = 11, correct = true).copy(masteryBefore = 20, masteryAfter = 45))
        }
        assertEquals(listOf(20, 45), store.masteryChanges().map { it.after })
        val plan = store.readableDatabase.rawQuery("EXPLAIN QUERY PLAN ${ProgressStore.MASTERY_CHANGES}", arrayOf("0", "0", "10")).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }
        }
        assertFalse("sorting the whole log made Home slow (#314): $plan", plan.any { "TEMP B-TREE" in it })
    }

    @Test
    fun homesWordHistoryReadsTheLogInPagesWithEveryRowOnceInOrder() {
        // Paged so a long log isn't read again for every cursor window (#478).
        val recognition = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.RECOGNITION, sortKey = 1) }
        val production = store.transaction { store.insertNewCard(it, wordId = 7, direction = Direction.PRODUCTION, sortKey = 2) }
        val other = store.transaction { store.insertNewCard(it, wordId = 8, direction = Direction.RECOGNITION, sortKey = 3) }
        store.transaction {
            for (i in 0 until 10) {
                store.insertLog(it, log(if (i % 2 == 0) recognition else other, day = 10L + i, correct = true).copy(masteryBefore = i, masteryAfter = i + 1))
                store.insertLog(it, log(production, day = 10L + i, correct = true))
            }
        }
        val whole = store.masteryChanges(pageSize = 1000)
        assertEquals((1..10).toList(), whole.map { it.after })
        assertEquals(List(10) { if (it % 2 == 0) 7L else 8L }, whole.map { it.wordId })
        for (size in listOf(1, 3, 5, 9, 10, 11)) assertEquals("pages of $size", whole, store.masteryChanges(pageSize = size))
    }

    @Test
    fun studyDaysAreTheDaysWithAnAnswerNewestFirst() {
        // The query skips from day to day (#479); this is the one it replaced, which read every row.
        fun everyRow() = store.readableDatabase.rawQuery("SELECT DISTINCT day FROM review_log WHERE kind = 0 ORDER BY day DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }
        fun add(day: Long, kind: LogKind) = store.transaction { store.insertLog(it, log(1, day, correct = true).copy(kind = kind)) }

        assertEquals(emptyList<Long>(), store.studyDays())
        // Only reads and known words: no study days.
        add(3, LogKind.READ)
        add(4, LogKind.KNOWN)
        assertEquals(emptyList<Long>(), store.studyDays())
        // Gaps, several rows a day, days with no answer between and at either end, and day 0.
        for (day in listOf(0L, 5, 5, 5, 6, 20, 400, 401)) add(day, LogKind.ANSWER)
        for (day in listOf(5L, 7, 100, 401, 500)) {
            add(day, LogKind.READ)
            add(day, LogKind.KNOWN)
        }
        add(20, LogKind.READ)
        add(100, LogKind.READ)
        assertEquals(listOf(401L, 400, 20, 6, 5, 0), store.studyDays())
        assertEquals(everyRow(), store.studyDays())

        val plan = store.readableDatabase.rawQuery("EXPLAIN QUERY PLAN ${ProgressStore.STUDY_DAYS}", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("detail"))) }
        }
        val reads = plan.filter { "review_log" in it }
        assertEquals("one read for the newest day, one for each step: $plan", 2, reads.size)
        assertTrue("each step searches the day index: $plan", reads.all { it.startsWith("SEARCH") && "INDEX review_log_day" in it })
    }

    @Test
    fun onlyInsertLogWritesTheLogSoItsIdsStayInTimeOrder() {
        // Home reads the log in id order as time order (#314). A path that wrote older
        // rows after newer ones, like a history merge or backfill, would scramble the words graph.
        val writes = Regex("""(insert\w*|replace\w*)\(\s*"review_log"|INSERT[\w\s]*INTO\s+review_log""", RegexOption.IGNORE_CASE)
        val found = File("src/main/kotlin").walk().filter { it.extension == "kt" }
            .flatMap { f -> writes.findAll(f.readText()).map { "${f.name}: ${it.value}" } }.toList()
        assertEquals(listOf("ProgressStore.kt: insert(\"review_log\""), found)
    }

    @Test
    fun upgradingToVersion12AddsKanaPractice() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            // A version 11 database, from before kana practice.
            db.execSQL("DROP TABLE kana")
            db.execSQL("DROP TABLE kana_log")
            db.version = 11
        }

        store = ProgressStore(context)
        assertTrue(store.kanaProgress().isEmpty())
        val p = KanaProgress("か", KanaStage.LEARNING, introducedDay = 5, lastDay = 5, lateCheckAt = 1000, confusions = listOf("が", "さ"))
        store.saveKana(p, answeredAt = 900, day = 5, correct = false, millis = 2400)
        // Its last answer's time comes from the log, a miss as the slowest (#842).
        assertEquals(mapOf("か" to p.copy(lastMillis = KanaProgress.MISSED)), store.kanaProgress())
        store.saveKana(p, answeredAt = 950, day = 5, correct = true, millis = 3600)
        assertEquals(3600L, store.kanaProgress().getValue("か").lastMillis)
        assertEquals(listOf(5L), store.kanaDays())
    }

    @Test
    fun upgradingToVersion13ClearsSettingsTheAppNoLongerReads() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            // A version 12 database still holding settings from older versions.
            db.execSQL(
                "INSERT INTO kv (key, value) VALUES ('new_per_day', '10'), ('production_at', '60'), " +
                    "('speech_narrator', 'Kyoko'), ('daily_new', '8')",
            )
            db.version = 12
        }

        store = ProgressStore(context)
        assertNull(store.getValue("new_per_day"))
        assertNull(store.getValue("production_at"))
        assertNull(store.getValue("speech_narrator"))
        assertEquals("8", store.getValue("daily_new"))
    }

    @Test
    fun upgradingToVersion14StartsWithNoReadingsMet() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            db.execSQL("DROP TABLE reading_met")
            db.version = 13
        }

        store = ProgressStore(context)
        assertTrue(store.metReadings(listOf(3L)).isEmpty())
        store.meetReadings(listOf(MetReading(3, "来:こ"), MetReading(3, "来:こ"), MetReading(4, "後:あと")))
        assertEquals(setOf(MetReading(3, "来:こ")), store.metReadings(listOf(3L)))
    }

    @Test
    fun upgradingToVersion16KeepsEveryCardAndMeetsNoWordYet() {
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            // A version 15 database: the card table as it was then, with a learner's 開く card on it.
            db.execSQL("DROP TABLE card")
            db.execSQL(
                """
                CREATE TABLE card (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, word_id INTEGER NOT NULL, direction INTEGER NOT NULL,
                    state INTEGER NOT NULL, step INTEGER, stability REAL, difficulty REAL, due_at INTEGER NOT NULL,
                    last_review_at INTEGER, reps INTEGER NOT NULL, lapses INTEGER NOT NULL, introduced_day INTEGER,
                    start_source INTEGER NOT NULL DEFAULT 0, sort_key INTEGER NOT NULL, suspended INTEGER NOT NULL DEFAULT 0,
                    UNIQUE (word_id, direction)
                )
                """,
            )
            db.execSQL(
                "INSERT INTO card (word_id, direction, state, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key) " +
                    "VALUES (1586270, 0, 2, 12.5, 5.0, 500, 400, 3, 0, 20000, 0, 0)",
            )
            db.execSQL("INSERT INTO word_progress (word_id, mastery, production_unlocked) VALUES (1586270, 45, 1)")
            db.version = 15
        }

        store = ProgressStore(context)
        val card = store.cards("word_id = 1586270", emptyArray(), "id").single()
        assertEquals(Card(card.id, 1586270, Direction.RECOGNITION, CardState.REVIEW, null, 12.5, 5.0, 500, 400, 3, 0, 20_000, StartSource.STORY), card)
        assertEquals(45, store.progress(1586270).mastery)
        // No meeting yet: the card shows as it did, until a chapter meets the word.
        assertNull(store.metWord(1586270))
        store.transaction { store.meetWords(it, mapOf(1586270L to MetWord("空く", 3, "to be vacant"))) }
        assertEquals(MetWord("空く", 3, "to be vacant"), store.metWord(1586270))
        assertEquals(card, store.card(card.id))
    }

    @Test
    fun aWordKeepsTheSpellingAndSenseItWasFirstMetIn() {
        store.transaction {
            store.insertNewCard(it, 1586270, Direction.RECOGNITION, 1)
            store.insertNewCard(it, 1586270, Direction.PRODUCTION, 2)
        }
        // A word with no card isn't met: it has nothing to show it on.
        store.transaction { store.meetWords(it, mapOf(1586270L to MetWord("空く", 3, "to be vacant"), 9L to MetWord("猫"))) }
        assertNull(store.metWord(9))
        // Met first as 空く, then as 開く: the card keeps 空く.
        store.transaction { store.meetWords(it, mapOf(1586270L to MetWord("開く"))) }
        assertEquals(MetWord("空く", 3, "to be vacant"), store.metWord(1586270))
        // Answering and resetting: an answer keeps it, a reset forgets it with the card.
        val card = store.cards("word_id = 1586270 AND direction = 0", emptyArray(), "id").single()
        store.transaction { store.updateCard(it, card.copy(state = CardState.REVIEW, reps = 1)) }
        assertEquals(MetWord("空く", 3, "to be vacant"), store.metWord(1586270))
        store.transaction { store.deleteWord(it, 1586270) }
        assertNull(store.metWord(1586270))
    }

    @Test
    fun anExistingLearnerKeepsTheReadingsOfChaptersTheyveReadHiddenAfterTheUpdate() {
        // The manager's first line, 店長が来た, as the story tools read it: 来た is 来る read き.
        val kita = ReadingWord("来た", "来る", "きた", WordKind.WORD, 1547720, listOf("past"), listOf(Ruby("来", "き"), Ruby("た", null)))
        val line = listOf(ReadingWord("が", "が", "が", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("が", null))), kita)
        val kuru = Word(1547720, "来る", "くる", false, listOf(FuriganaSegment("来", "く"), FuriganaSegment("る", null)), 5, emptyList())

        // A version 13 learner who has read The manager, with 来る known.
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        val path = context.getDatabasePath(ProgressStore.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            ProgressStore(context).onCreate(db)
            db.execSQL("DROP TABLE reading_met")
            db.execSQL("INSERT INTO story (path_id, title, body, read_at) VALUES ('ramen-night/the-manager', 'The manager', '店長が来た。', 1000)")
            db.execSQL("INSERT INTO story (path_id, title, body) VALUES ('ramen-night/seconds', 'Seconds', '来た。')")
            db.version = 13
        }

        store = ProgressStore(context)
        val asRead = mutableListOf<String>()
        store.backfillReadings { story -> asRead += story.pathId; ReadingsMet.meetIn(line) }
        assertEquals(listOf("ramen-night/the-manager"), asRead)

        val manager = store.pathRows().getValue("ramen-night/the-manager")
        val reading = StoryReading(
            story = SavedStory(manager.id, manager.pathId, "The manager", "店長が来た。", readAt = manager.readAt),
            paragraphs = listOf(line),
            words = mapOf(kuru.id to kuru),
            statuses = mapOf(kuru.id to WordStatus(CardState.REVIEW, suspended = false, mastery = 50)),
            metReadings = store.metReadings(listOf(kuru.id)),
        )
        assertFalse(reading.showsRuby(kita))

        // It runs once: a later load doesn't read the chapters again.
        store.backfillReadings { error("backfilled twice") }
    }

    @Test
    fun aNewLearnerHasNothingToBackfill() {
        store.backfillReadings { error("nothing was read before") }
    }

    // ------------------------------------------------------------ entry moves

    /** Reopen the store with [moves], as an update that moves story words to other entries would. */
    private fun reopen(moves: List<Pair<Long, Long>>) {
        store.close()
        store = ProgressStore(context, moves)
    }

    /** A card on [word] reviewed to [stability], with a log of each of [days] and its mastery. */
    private fun reviewed(word: Long, direction: Direction, stability: Double, mastery: Int, vararg days: Long): Long = store.transaction { db ->
        val id = store.insertNewCard(db, word, direction, word)
        store.updateCard(db, Card(id, word, direction, CardState.REVIEW, stability = stability, difficulty = 5.0, reps = days.size, introducedDay = days.first()))
        for (day in days) store.insertLog(db, log(id, day, true))
        if (direction == Direction.RECOGNITION) store.saveProgress(db, WordProgress(word, mastery, productionUnlocked = mastery >= 40))
        id
    }

    private fun logCount(cardId: Long) = store.count("SELECT COUNT(*) FROM review_log WHERE card_id = ?", cardId)

    @Test
    fun aMovedEntryTakesItsCardHistoryAndMasteryWithIt() {
        reopen(emptyList())
        val recognition = reviewed(1224890, Direction.RECOGNITION, 20.0, 55, 10, 12, 15)
        val production = reviewed(1224890, Direction.PRODUCTION, 3.0, 0, 14)
        store.meetReadings(listOf(MetReading(1224890, "よろしく")))
        assertFalse(store.wordStatuses().containsKey(2846370))

        reopen(listOf(1224890L to 2846370L))
        assertEquals(setOf(2846370L), wordIds(Direction.RECOGNITION))
        assertEquals(setOf(2846370L), wordIds(Direction.PRODUCTION))
        assertEquals(2846370L, store.card(recognition)!!.wordId)
        assertEquals(3, logCount(recognition))
        assertEquals(1, logCount(production))
        assertEquals(WordProgress(2846370, 55, productionUnlocked = true), store.progress(2846370))
        assertEquals(WordProgress(1224890), store.progress(1224890))
        assertEquals(setOf(MetReading(2846370, "よろしく")), store.metReadings(listOf(1224890, 2846370)))
        // The chapter lock counts the stories' よろしく as learned.
        assertEquals(WordStatus(CardState.REVIEW, false, 55, barePassed = false), store.wordStatuses()[2846370])
    }

    @Test
    fun whenBothEntriesHaveACardTheStrongerStays() {
        reopen(emptyList())
        val oldStrong = reviewed(1, Direction.RECOGNITION, 30.0, 70, 10, 20)
        val newWeak = reviewed(2, Direction.RECOGNITION, 1.0, 10, 21)
        val oldProduction = reviewed(1, Direction.PRODUCTION, 1.0, 0, 22)
        val newProduction = reviewed(2, Direction.PRODUCTION, 8.0, 0, 23, 24)

        reopen(listOf(1L to 2L))
        assertEquals(listOf(oldStrong), store.cards("word_id = 2 AND direction = 0", emptyArray(), "id").map { it.id })
        assertEquals(listOf(newProduction), store.cards("word_id = 2 AND direction = 1", emptyArray(), "id").map { it.id })
        assertEquals(0, store.count("SELECT COUNT(*) FROM card WHERE word_id = 1"))
        assertEquals(2, logCount(oldStrong))
        assertEquals(0, logCount(newWeak))
        assertEquals(0, logCount(oldProduction))
        assertEquals(2, logCount(newProduction))
        assertEquals(WordProgress(2, 70, productionUnlocked = true), store.progress(2))
        assertEquals(WordProgress(1), store.progress(1))
    }

    @Test
    fun movingEntriesAgainChangesNothing() {
        reopen(emptyList())
        val id = reviewed(1, Direction.RECOGNITION, 20.0, 55, 10)
        reopen(listOf(1L to 2L))
        // Nothing runs again while the list is the same.
        val later = reviewed(1, Direction.RECOGNITION, 2.0, 10, 30)
        reopen(listOf(1L to 2L))
        assertEquals(2L, store.card(id)!!.wordId)
        assertEquals(1L, store.card(later)!!.wordId)
        assertEquals(WordProgress(2, 55, productionUnlocked = true), store.progress(2))
    }

    @Test
    fun aLaterMoveIsMadeWhenTheListGrows() {
        reopen(emptyList())
        val first = reviewed(1, Direction.RECOGNITION, 20.0, 55, 10)
        reopen(listOf(1L to 2L))
        val second = reviewed(3, Direction.RECOGNITION, 5.0, 25, 11)
        reopen(listOf(1L to 2L, 3L to 4L))
        assertEquals(2L, store.card(first)!!.wordId)
        assertEquals(4L, store.card(second)!!.wordId)
        assertEquals(1, logCount(second))
        assertEquals(WordProgress(4, 25), store.progress(4))
    }

    @Test
    fun theAppsOwnMovesTakeAnAreCardToThatNotHuh() {
        reopen(emptyList())
        val are = reviewed(2847612, Direction.RECOGNITION, 12.0, 40, 10, 14)
        store.close()
        store = ProgressStore(context)
        assertEquals(1000580L, store.card(are)!!.wordId)
        assertEquals(2, logCount(are))
        assertEquals(WordProgress(1000580, 40, productionUnlocked = true), store.progress(1000580))
    }
}
