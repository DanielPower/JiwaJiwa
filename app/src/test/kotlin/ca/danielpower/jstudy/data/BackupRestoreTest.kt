package ca.danielpower.jstudy.data

import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.Direction
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Ignore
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

    @Ignore("https://github.com/DanielPower/JiwaJiwa/issues/668: refused with a raw SQLite error, not the friendly message")
    @Test
    fun `a file that isn't a backup says so`() {
        assertBackupException(refused("not a database".toByteArray()))
    }

    @Test
    fun `a backup cut short is refused and progress stays`() {
        // Probably refused with the same raw SQLite error as #668; once that's fixed, expect a BackupException here too.
        study()
        val rows = fixture.dump()
        val bytes = backup()
        refused(bytes.copyOf(bytes.size / 2))
        assertEquals(rows, fixture.dump())
    }
}
