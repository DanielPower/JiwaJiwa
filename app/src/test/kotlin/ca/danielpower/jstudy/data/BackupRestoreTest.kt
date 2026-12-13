package ca.danielpower.jstudy.data

import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.Reviewer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Saving a backup and restoring it through the repository (#661): progress comes back whole, and a bad file changes nothing. */
@RunWith(RobolectricTestRunner::class)
class BackupRestoreTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** Some progress: a chapter read, a lesson learned, an answer, a setting and a place in a chapter. */
    private fun study() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.learnGrammar(fixture.topic("made"), now, before = fixture.saved("beta/one").id)
        val card = store.cards("word_id = 101 AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()
        repo.answer(card, correct = true, now = now + 60_000)
        repo.saveSettings(repo.settings().copy(newPerDay = 12))
        repo.saveReaderPlace(ReaderPlace(fixture.saved("alpha/two").id, 1, 3, 0 to 1))
    }

    private fun backup(): ByteArray = ByteArrayOutputStream().also { repo.exportBackup(it, now) }.toByteArray()

    /** [bytes] changed as [change] changes the database they hold. */
    private fun edited(bytes: ByteArray, change: (SQLiteDatabase) -> Unit): ByteArray {
        val file = File(fixture.context.cacheDir, "edited.db")
        file.writeBytes(bytes)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(change)
        return file.readBytes().also { file.delete() }
    }

    /** Restores [bytes], expecting it refused before anything is replaced; what it was refused with. */
    private fun refused(bytes: ByteArray): Exception {
        try {
            repo.importBackup(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            return e
        }
        fail("the backup was restored")
        error("unreachable")
    }

    private fun assertBackupException(e: Exception) = assertTrue(e.toString(), e is BackupException)

    /** What the screens show of your progress, beside the raw rows. */
    private fun shown() = listOf(
        repo.storyPath().flatMap { it.chapters }.map { "${it.chapter.story.id} read=${it.read} ready=${it.ready}" },
        repo.seenGrammar().sorted(),
        listOf(repo.settings().newPerDay.toString(), repo.readerPlace().toString()),
        repo.masteries(listOf(101L, 102L, 103L)).toSortedMap().toString(),
    )

    @Test
    fun `a backup keeps how each word was first met, which its card shows`() {
        study()
        store.writableDatabase.execSQL("UPDATE card SET met_spelling = '空く', met_sense = 3, met_gloss = 'to be vacant' WHERE word_id = 102")
        val bytes = backup()
        repo.resetAll()
        assertNull(repo.metWord(101))

        repo.importBackup(ByteArrayInputStream(bytes))
        assertEquals(MetWord("猫"), repo.metWord(101))
        assertEquals(MetWord("空く", 3, "to be vacant"), repo.metWord(102))
    }

    @Test
    fun `a backup keeps every spelling each word was met in`() {
        study()
        // 犬 met again in another spelling, in another sense, a day later (#1141).
        store.transaction { db -> store.meetSpellings(db, mapOf(102L to listOf(MetWord("いぬ"), MetWord("狗", 1, "spy"))), now + day) }
        val spellings = store.spellingsMet()
        assertEquals(listOf(MetWord("犬"), MetWord("いぬ"), MetWord("狗", 1, "spy")), spellings[102L])
        val bytes = backup()
        repo.resetAll()
        assertEquals(emptyMap<Long, List<MetWord>>(), store.spellingsMet())

        repo.importBackup(ByteArrayInputStream(bytes))
        assertEquals(spellings, store.spellingsMet())
        // The card keeps only the first.
        assertEquals(MetWord("犬"), repo.metWord(102))
    }

    @Test
    fun `a version 18 backup restores with every spelling met from the chapters read, and each card's first meeting`() {
        study()
        val rows = fixture.dump()
        // 本 kept a meeting from a chapter whose text has changed since: no chapter read has it now.
        val old = edited(backup()) { db ->
            db.execSQL("INSERT INTO card (word_id, direction, state, due_at, reps, lapses, sort_key, met_spelling) VALUES (104, 0, 2, $now, 1, 0, 104, '本')")
            db.execSQL("DROP TABLE spelling_met")
            db.version = 18
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        // Not on the way to Home: once it shows.
        repo.storyPath()
        assertEquals(emptyMap<Long, List<MetWord>>(), store.spellingsMet())
        repo.fillSpellingsMet()
        assertEquals(
            mapOf(101L to listOf(MetWord("猫")), 102L to listOf(MetWord("犬")), 103L to listOf(MetWord("見る")), 104L to listOf(MetWord("本"))),
            store.spellingsMet(),
        )
        // Alpha 1's, as finishing it kept them, and once only.
        assertEquals(rows.getValue("spelling_met"), fixture.dump().getValue("spelling_met").filter { !it.startsWith("104|") })
        assertNull(store.getValue(SavedKeys.BACKFILL_SPELLINGS))
    }

    @Test
    fun `a version 19 backup's held readings count their week from the card's last answer`() {
        study()
        val answered = now - 3 * day
        val old = edited(backup()) { db ->
            db.execSQL("UPDATE card SET reading_held = 1, last_review_at = $answered WHERE word_id = 101 AND direction = 0")
            // Version 19's card table, before held_at (#1415).
            db.execSQL("CREATE TABLE card19 AS SELECT id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key, suspended, met_spelling, met_sense, met_gloss, bare_passed, reading_held FROM card")
            db.execSQL("DROP TABLE card")
            db.execSQL("ALTER TABLE card19 RENAME TO card")
            db.version = 19
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        val card = store.cards("word_id = 101 AND direction = 0", emptyArray(), "id").single()
        assertTrue(card.readingHeld)
        assertEquals(answered, card.heldAt)
        assertTrue(held(101))
        repo.dashboard(answered + Reviewer.HOLD_MILLIS)
        assertFalse(held(101))
    }

    @Test
    fun `a backup restored after erasing everything brings back the same progress`() {
        study()
        val rows = fixture.dump()
        val screens = shown()
        val bytes = backup()
        assertEquals(now, repo.lastBackup())

        repo.resetAll()
        assertEquals(0, store.count("SELECT COUNT(*) FROM card"))
        assertNotEquals(screens, shown())

        repo.importBackup(ByteArrayInputStream(bytes))
        assertEquals(rows, fixture.dump())
        assertEquals(screens, shown())
        // The last save's date isn't in the database, so restoring doesn't turn it back.
        assertEquals(now, repo.lastBackup())
    }

    @Test
    fun `a backup keeps that the first lesson with a tilde has explained it`() {
        assertTrue(!repo.tildeNoteSeen())
        repo.markTildeNoteSeen()
        val bytes = backup()
        repo.resetAll()
        assertTrue(!repo.tildeNoteSeen())

        repo.importBackup(ByteArrayInputStream(bytes))
        assertTrue(repo.tildeNoteSeen())
    }

    @Test
    fun `a backup keeps that the end page has said what the Library is`() {
        assertTrue(!repo.libraryIntroSeen())
        repo.markLibraryIntroSeen()
        val bytes = backup()
        repo.resetAll()
        assertTrue(!repo.libraryIntroSeen())

        repo.importBackup(ByteArrayInputStream(bytes))
        assertTrue(repo.libraryIntroSeen())
    }

    @Test
    fun `restoring over other progress replaces it`() {
        study()
        val bytes = backup()
        val rows = fixture.dump()
        repo.finishChapter(fixture.saved("alpha/two"), now + day, emptySet(), emptySet())

        repo.importBackup(ByteArrayInputStream(bytes))
        assertEquals(rows, fixture.dump())
        assertTrue(!fixture.entry("alpha/two").read)
    }

    @Test
    fun `a version 15 backup restores into version 16 with every card, and no meeting yet`() {
        study()
        val cards = store.cards("1 = 1", emptyArray(), "id")
        // Version 15's card table, before the meeting columns (#1035).
        val old = edited(backup()) { db ->
            db.execSQL("CREATE TABLE card15 AS SELECT id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key, suspended FROM card")
            db.execSQL("DROP TABLE card")
            db.execSQL("ALTER TABLE card15 RENAME TO card")
            db.version = 15
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        assertEquals(cards, store.cards("1 = 1", emptyArray(), "id"))
        assertNull(repo.metWord(101))
        // The next chapter read fills it in.
        repo.finishChapter(fixture.saved("alpha/two"), now + 86_400_000L, emptySet(), emptySet())
        assertEquals(MetWord("猫"), repo.metWord(101))
    }

    private fun held(word: Long) = store.wordStatuses().getValue(word).readingHeld

    @Test
    fun `a backup keeps which cards hold their reading`() {
        study()
        val card = store.cards("word_id = 102 AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()
        repo.answer(card, correct = false, now = now + 120_000, bare = true)
        assertTrue(held(102))
        val rows = fixture.dump()
        val bytes = backup()
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(bytes))
        assertEquals(rows, fixture.dump())
        assertTrue(held(102))
        assertTrue(!held(101))
    }

    @Test
    fun `a version 16 backup restores, holding only a card that hadn't passed bare and an answer took past known`() {
        study()
        fun cardOf(word: Long) = store.cards("word_id = $word AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single().id
        val (cat, dog, see) = listOf(cardOf(101), cardOf(102), cardOf(103))
        // Version 16's card table, before bare passes (#1117).
        val old = edited(backup()) { db ->
            fun log(card: Long, correct: Int, before: Int, after: Int = before, kind: Int = 0) = db.execSQL(
                "INSERT INTO review_log (card_id, reviewed_at, day, correct, state_before, state_after, stability, difficulty, due_at, mastery_before, mastery_after, kind) " +
                    "VALUES ($card, $now, 20000, $correct, 2, 2, 10.0, 5.0, $now, $before, $after, $kind)",
            )
            // A Right past known: passed bare, so not held.
            log(cat, correct = 1, before = MasteryRules.HIDE_AT)
            // A Right with the reading shown took it past known, and nothing bare since: held.
            log(dog, correct = 1, before = MasteryRules.HIDE_AT - 1, after = MasteryRules.HIDE_AT + 2)
            // Read past known in a story: a read isn't a card's test, but doesn't cross either.
            log(dog, correct = 1, before = 50, kind = LogKind.READ.value)
            db.execSQL("UPDATE card SET start_source = ${StartSource.LEVEL.value} WHERE id = $see")
            db.execSQL("CREATE TABLE card16 AS SELECT id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key, suspended, met_spelling, met_sense, met_gloss FROM card")
            db.execSQL("DROP TABLE card")
            db.execSQL("ALTER TABLE card16 RENAME TO card")
            db.execSQL("DROP TABLE spelling_met")
            db.version = 16
        }
        val spellings = store.spellingsMet()
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        repo.fillSpellingsMet()
        assertEquals(spellings, store.spellingsMet())
        assertTrue(!held(101))
        assertTrue(held(102))
        assertTrue(!held(103))
    }

    /**
     * A version 17 learner's every word, each a history #1117's bare_passed and #1142's reading_held tell apart:
     * its mastery, whether it had passed bare, its log as (correct, mastery before, after, kind), and whether
     * version 18 holds it.
     */
    private class History(val word: Long, val mastery: Int, val passed: Boolean, val log: List<List<Int>>, val held: Boolean)

    private val histories = listOf(
        // Passed bare: never held.
        History(101, 50, passed = true, log = listOf(listOf(1, 35, 45, 0), listOf(1, 45, 50, 0)), held = false),
        // Read past known, never tested bare: free at last.
        History(102, 50, passed = false, log = listOf(listOf(1, 38, 41, 1), listOf(1, 41, 50, 1)), held = false),
        // A Right with the reading shown took it past known: held, as before.
        History(103, 50, passed = false, log = listOf(listOf(1, 35, 45, 0)), held = true),
        // The same, then read on: still held, reading didn't cross.
        History(104, 50, passed = false, log = listOf(listOf(1, 35, 45, 0), listOf(1, 45, 50, 1)), held = true),
        // Crossed by an answer, missed, then read back across: free.
        History(105, 42, passed = false, log = listOf(listOf(1, 35, 45, 0), listOf(0, 45, 20, 0), listOf(1, 38, 42, 1)), held = false),
        // Read across, then missed past known: held, as a bare miss holds it.
        History(106, 60, passed = false, log = listOf(listOf(1, 38, 41, 1), listOf(1, 41, 60, 1), listOf(0, 60, 60, 0)), held = true),
        // Under known: shown either way.
        History(107, 30, passed = false, log = listOf(listOf(1, 20, 30, 0)), held = false),
        // Filled in by level.
        History(108, 50, passed = true, log = listOf(listOf(1, 0, 50, 2)), held = false),
        // Marked known without a pass (it can't happen, but a known word is never held).
        History(109, 70, passed = false, log = listOf(listOf(1, 0, 70, 2)), held = false),
        // Past known with no log left: free.
        History(110, 45, passed = false, log = emptyList(), held = false),
    )

    /** [study], then a version 17 backup with every fixture word's card made as [histories] says. */
    private fun version17(): ByteArray {
        study()
        return edited(backup()) { db ->
            for (h in histories) {
                db.execSQL("INSERT OR IGNORE INTO card (word_id, direction, state, due_at, reps, lapses, sort_key) VALUES (${h.word}, 0, 2, $now, 1, 0, ${h.word})")
                db.execSQL("UPDATE card SET state = 2, stability = 10.0, difficulty = 5.0, bare_passed = ${if (h.passed) 1 else 0}, start_source = 0 WHERE word_id = ${h.word} AND direction = 0")
                db.execSQL("INSERT OR REPLACE INTO word_progress (word_id, mastery, production_unlocked) VALUES (${h.word}, ${h.mastery}, 0)")
                db.execSQL("DELETE FROM review_log WHERE card_id = (SELECT id FROM card WHERE word_id = ${h.word} AND direction = 0)")
                for ((i, l) in h.log.withIndex()) {
                    db.execSQL(
                        "INSERT INTO review_log (card_id, reviewed_at, day, correct, state_before, state_after, stability, difficulty, due_at, mastery_before, mastery_after, kind) " +
                            "SELECT id, ${now + i}, 20000, ${l[0]}, 2, 2, 10.0, 5.0, $now, ${l[1]}, ${l[2]}, ${l[3]} FROM card WHERE word_id = ${h.word} AND direction = 0",
                    )
                }
            }
            // Version 17's card table, before reading_held (#1142).
            db.execSQL("CREATE TABLE card17 AS SELECT id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key, suspended, met_spelling, met_sense, met_gloss, bare_passed FROM card")
            db.execSQL("DROP TABLE card")
            db.execSQL("ALTER TABLE card17 RENAME TO card")
            db.execSQL("DROP TABLE spelling_met")
            db.version = 17
        }
    }

    @Test
    fun `a version 17 backup restores holding only words bare_passed held whose last crossing was an answer`() {
        val old = version17()
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        assertEquals(histories.associate { it.word to it.held }, histories.associate { it.word to held(it.word) })
        // Alpha 1's spellings, from its text once Home shows.
        repo.fillSpellingsMet()
        assertEquals(mapOf(101L to listOf(MetWord("猫")), 102L to listOf(MetWord("犬")), 103L to listOf(MetWord("見る"))), store.spellingsMet())
    }

    /**
     * Every table and its columns' names, in order. Not their types: the old versions here are made with CREATE TABLE AS,
     * which keeps only a column's name.
     */
    private fun schema(db: SQLiteDatabase): Map<String, List<String>> {
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT IN ('android_metadata', 'sqlite_sequence') ORDER BY name", null)
            .use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }
        return tables.associateWith { table ->
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                generateSequence { if (c.moveToNext()) c.getString(1) else null }.toList()
            }
        }
    }

    @Test
    fun `a version 17 install upgrades to the same tables and columns as a fresh one`() {
        val fresh = schema(store.readableDatabase)
        val old = version17()
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(fresh, schema(store.readableDatabase))
    }

    @Test
    fun `a version 17 install's held readings count their week from the card's last answer`() {
        val answered = now - 2 * day
        // Due well after the backstop, so none is overdue: an overdue card's reading comes back (#2021).
        val old = edited(version17()) { db -> db.execSQL("UPDATE card SET last_review_at = $answered, due_at = ${now + 30 * day} WHERE direction = 0") }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        for (h in histories) {
            val card = store.cards("word_id = ${h.word} AND direction = 0", emptyArray(), "id").single()
            assertEquals("word ${h.word}", if (h.held) answered else null, card.heldAt)
        }
        repo.dashboard(answered + Reviewer.HOLD_MILLIS - 60_000)
        assertEquals(histories.associate { it.word to it.held }, histories.associate { it.word to held(it.word) })
        repo.dashboard(answered + Reviewer.HOLD_MILLIS)
        assertTrue(histories.none { held(it.word) })
    }

    @Test
    fun `after the version 18 upgrade no word of any chapter shows more furigana than before it`() {
        val old = version17()
        repo.resetAll()
        repo.importBackup(ByteArrayInputStream(old))

        // Before: the same store read by #1117's rule, a story waiting for a bare pass past known.
        val passed = histories.associate { it.word to it.passed }
        var compared = 0
        var hidden = 0
        for (entry in repo.storyPath().flatMap { it.chapters }) {
            val after = repo.readStory(fixture.saved(entry.chapter.story.id).id) ?: continue
            val before = after.copy(statuses = after.statuses.mapValues { (id, s) -> s.copy(readingHeld = passed[id] == false) })
            for (word in after.paragraphs.flatten().filter { it.wordId != null }) {
                val was = before.showsFurigana(word)
                val now = after.showsFurigana(word)
                assertTrue("${word.surface} in ${entry.chapter.story.id} shows furigana it didn't", was || !now)
                compared++
                if (was && !now) hidden++
            }
        }
        assertTrue(compared > 0)
        // 102 (read across), 105 and 110 now hide wherever they're met.
        assertTrue(hidden > 0)
    }

    @Test
    fun `a backup from the version before restores and opens`() {
        study()
        val rows = fixture.dump()
        // Version 13 had no readings met.
        val old = edited(backup()) { db ->
            db.execSQL("DROP TABLE reading_met")
            db.execSQL("DROP TABLE spelling_met")
            db.version = 13
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        assertTrue(fixture.entry("alpha/one").read)
        assertTrue(fixture.entry("alpha/two").ready)
        // Opening the path filled the readings met from the chapters read, and Home showing the spellings, so it's as it was.
        repo.fillSpellingsMet()
        assertEquals(rows, fixture.dump())
    }

    // Before #710 the app saved every chapter's text with its progress, and compared it at each start.
    @Test
    fun `a backup with every chapter's text, from before the text was left out, restores the same progress`() {
        study()
        val rows = fixture.dump()
        val screens = shown()
        val old = edited(backup()) { db ->
            db.execSQL("UPDATE story SET body = title || '。', translations = 'Saved'")
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(screens, shown())
        // Opening the path cleared the text, so it's as it was.
        assertEquals(rows, fixture.dump())
        textFromTheApp()
    }

    /** A chapter opened after a restore reads its text from the app, not the text the backup saved. */
    private fun textFromTheApp() {
        val story = repo.readStory(fixture.saved("alpha/one").id)!!.story
        assertEquals(fixture.bundledBody("alpha/one") to listOf("One"), story.body to story.translations)
    }

    @Test
    fun `a backup without the chapters' text is one an older version opens, and comes back from it whole`() {
        study()
        val rows = fixture.dump()
        val screens = shown()
        val bytes = backup()
        val db = edited(bytes) { db ->
            // The same version, which an older app restores, with what it reads at each start.
            assertEquals(ProgressStore.VERSION, db.version)
            db.rawQuery("SELECT path_id, title, body, translations FROM story", null).use { c ->
                assertTrue(c.count > 0)
                while (c.moveToNext()) {
                    assertTrue(c.getString(1).isNotEmpty())
                    assertEquals("" to "", c.getString(2) to c.getString(3))
                }
            }
            // An older version writes each chapter's text back, as it does when an update changes one, keeping when it was read.
            // It can't run here, so this does what its sync would.
            db.execSQL("UPDATE story SET body = title || '。', translations = 'Saved'")
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(db))
        assertEquals(screens, shown())
        assertEquals(rows, fixture.dump())
        textFromTheApp()
    }

    @Test
    fun `a backup from a newer version is refused and progress stays`() {
        study()
        val rows = fixture.dump()
        val newer = edited(backup()) { it.version = ProgressStore.VERSION + 1 }
        assertBackupException(refused(newer))
        assertEquals(rows, fixture.dump())
    }

    @Test
    fun `a file missing progress tables is refused and progress stays`() {
        study()
        val rows = fixture.dump()
        val partial = edited(backup()) { it.execSQL("DROP TABLE review_log") }
        assertBackupException(refused(partial))
        assertEquals(rows, fixture.dump())
        assertTrue(fixture.entry("alpha/one").read)
    }

    @Test
    fun `a file that isn't a backup is refused and progress stays`() {
        study()
        val rows = fixture.dump()
        refused("not a database".toByteArray())
        assertEquals(rows, fixture.dump())
    }

    @Test
    fun `a file that isn't a backup says so`() {
        assertBackupException(refused("not a database".toByteArray()))
    }

    @Test
    fun `a backup cut short is refused and progress stays`() {
        study()
        val rows = fixture.dump()
        val bytes = backup()
        assertBackupException(refused(bytes.copyOf(bytes.size / 2)))
        assertEquals(rows, fixture.dump())
    }
}
