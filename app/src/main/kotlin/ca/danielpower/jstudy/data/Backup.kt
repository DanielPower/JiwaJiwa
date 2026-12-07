package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Saving, restoring and erasing your progress (#664). Owned by [Repository], which hands its
 * functions through to this.
 */
internal class Backup(
    private val appContext: Context,
    private val store: ProgressStore,
    private val wordGraph: WordGraph,
    private val paths: StoryPathStore,
) {
    // ------------------------------------------------------------ backup

    /** Write a copy of all your progress, settings and stories. */
    fun exportBackup(out: OutputStream, now: Long) {
        store.writing {
            store.checkpoint()
            appContext.getDatabasePath(ProgressStore.NAME).inputStream().use { it.copyTo(out) }
            backups.edit().putLong("last_saved", now).apply()
        }
    }

    // Outside the progress database, so restoring an older backup doesn't turn the date back.
    private val backups = appContext.getSharedPreferences("backup", Context.MODE_PRIVATE)

    /** When a backup was last saved, if ever. */
    fun lastBackup(): Long? = backups.getLong("last_saved", 0).takeIf { it > 0 }

    // Held while a restore or reset swaps the progress database, and by the reminder's receivers,
    // which don't go through the app's own lock, so they never read it closed or half-copied. Taken
    // before the store's writer lock ([ProgressStore.writing]), never after.
    private val swapping = Any()

    /** [block], once no restore or reset is swapping the progress database: for the reminder's receivers. */
    fun <T> settled(block: () -> T): T = synchronized(swapping) { block() }

    /** Replace all progress with a backup. The file is checked before anything is replaced. */
    fun importBackup(input: InputStream) {
        val incoming = File(appContext.cacheDir, "import.db")
        try {
            incoming.outputStream().use { input.copyTo(it) }
            checkBackup(incoming)
            synchronized(swapping) { store.writing {
                store.close()
                wordGraph.forget()
                val target = appContext.getDatabasePath(ProgressStore.NAME)
                for (suffix in listOf("-wal", "-shm", "-journal")) File(target.path + suffix).delete()
                incoming.copyTo(target, overwrite = true)
                // The backup's chapters may be older than the app's.
                paths.pathSynced = false
                // The next query reopens the database, upgrading an older backup's schema.
                store.count("SELECT COUNT(*) FROM card")
            } }
        } finally {
            incoming.delete()
        }
    }

    private fun checkBackup(file: File) {
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException("That file isn't a Jiwa Jiwa backup.")
        }
        db.use {
            // SQLite reads the header at the first statement, so a file that isn't a database fails here, not at the open.
            val tables: Set<String> = try {
                it.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                    buildSet<String> { while (c.moveToNext()) add(c.getString(0)) }
                }
            } catch (e: SQLiteException) {
                throw BackupException("That file isn't a Jiwa Jiwa backup.")
            }
            if (!tables.containsAll(listOf("card", "word_progress", "review_log", "kv"))) {
                throw BackupException("That file isn't a Jiwa Jiwa backup.")
            }
            if (it.version > ProgressStore.VERSION) {
                throw BackupException("That backup is from a newer version of Jiwa Jiwa. Update the app first.")
            }
        }
    }

    // ------------------------------------------------------------ reset

    /**
     * Erase everything you've done here: cards, mastery, history, settings
     * and stories read. The next query recreates an empty database, so the
     * app starts again at first-run setup.
     */
    fun resetAll() {
        synchronized(swapping) { store.writing {
            store.close()
            wordGraph.forget()
            val target = appContext.getDatabasePath(ProgressStore.NAME)
            SQLiteDatabase.deleteDatabase(target)
            paths.pathSynced = false
            store.count("SELECT COUNT(*) FROM card")
        } }
    }
}
