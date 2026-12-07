package ca.danielpower.jstudy.data

import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.MetWord
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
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

    private fun barePassed(word: Long) = store.wordStatuses().getValue(word).barePassed

    @Test
    fun `a backup keeps which cards have passed bare`() {
        study()
        val card = store.cards("word_id = 102 AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()
        repo.answer(card, correct = true, now = now + 120_000, bare = true)
        val bytes = backup()
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(bytes))
        assertTrue(barePassed(102))
        assertTrue(!barePassed(101))
    }

    @Test
    fun `a version 16 backup restores with a card passed where a right answer came past known, or the word was known`() {
        study()
        fun cardOf(word: Long) = store.cards("word_id = $word AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single().id
        val (cat, dog, see) = listOf(cardOf(101), cardOf(102), cardOf(103))
        // Version 16's card table, before bare passes (#1117).
        val old = edited(backup()) { db ->
            fun log(card: Long, correct: Int, before: Int, kind: Int = 0) = db.execSQL(
                "INSERT INTO review_log (card_id, reviewed_at, day, correct, state_before, state_after, stability, difficulty, due_at, mastery_before, mastery_after, kind) " +
                    "VALUES ($card, $now, 20000, $correct, 2, 2, 10.0, 5.0, $now, $before, $before, $kind)",
            )
            log(cat, correct = 1, before = MasteryRules.HIDE_AT)
            log(dog, correct = 0, before = 60)
            log(dog, correct = 1, before = MasteryRules.HIDE_AT - 1)
            // Read past known in a story: a read isn't a card's test.
            log(dog, correct = 1, before = 50, kind = LogKind.READ.value)
            db.execSQL("UPDATE card SET start_source = ${StartSource.LEVEL.value} WHERE id = $see")
            db.execSQL("CREATE TABLE card16 AS SELECT id, word_id, direction, state, step, stability, difficulty, due_at, last_review_at, reps, lapses, introduced_day, start_source, sort_key, suspended, met_spelling, met_sense, met_gloss FROM card")
            db.execSQL("DROP TABLE card")
            db.execSQL("ALTER TABLE card16 RENAME TO card")
            db.version = 16
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        assertTrue(barePassed(101))
        assertTrue(!barePassed(102))
        assertTrue(barePassed(103))
    }

    @Test
    fun `a backup from the version before restores and opens`() {
        study()
        val rows = fixture.dump()
        // Version 13 had no readings met.
        val old = edited(backup()) { db ->
            db.execSQL("DROP TABLE reading_met")
            db.version = 13
        }
        repo.resetAll()

        repo.importBackup(ByteArrayInputStream(old))
        assertEquals(ProgressStore.VERSION, store.readableDatabase.version)
        assertTrue(fixture.entry("alpha/one").read)
        assertTrue(fixture.entry("alpha/two").ready)
        // Opening the path filled the readings met from the chapters read, so it's as it was.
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
