package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileNotFoundException

/** The dictionary is copied out of the APK once per dictionary, not once per app update (#317). */
@RunWith(RobolectricTestRunner::class)
class DictionaryInstallTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("dictionary-test", Context.MODE_PRIVATE)
    private lateinit var target: File
    private var copies = 0

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
        target = File(context.cacheDir, "dictionary.db").also { it.delete() }
        copies = 0
    }

    private fun install(identity: String) = Dictionary.copyIfChanged(target, prefs, identity) {
        copies++
        it.writeText(identity)
    }

    @Test
    fun `a first install copies, and opening again with the same dictionary doesn't`() {
        assertTrue(install("a"))
        assertFalse(install("a"))
        assertFalse(install("a"))
        assertEquals(1, copies)
    }

    @Test
    fun `an install from before the identity copies once on upgrading, then not again`() {
        target.writeText("old")
        prefs.edit().putLong("copied_for", 1_700_000_000_000).commit()
        assertTrue(install("a"))
        assertFalse(prefs.contains("copied_for"))
        assertFalse(install("a"))
        assertEquals(1, copies)
        assertEquals("a", target.readText())
    }

    @Test
    fun `a new dictionary is copied`() {
        install("a")
        assertTrue(install("b"))
        assertEquals("b", target.readText())
        assertEquals(2, copies)
    }

    @Test
    fun `a missing copy is copied again`() {
        install("a")
        target.delete()
        assertTrue(install("a"))
        assertEquals(2, copies)
    }

    @Test
    fun `an app update keeps the identity when the dictionary is the same`() {
        val before = Dictionary.identity(bundled = { "abc\n" }, updatedAt = { 1L })
        val after = Dictionary.identity(bundled = { "abc\n" }, updatedAt = { 2L })
        assertEquals("abc", before)
        assertEquals(before, after)
        assertNotEquals(before, Dictionary.identity(bundled = { "def\n" }, updatedAt = { 2L }))
    }

    @Test
    fun `a build without an identity falls back to the app's update time`() {
        val missing = { throw FileNotFoundException("databases/dictionary.version") }
        assertEquals("app:1", Dictionary.identity(bundled = missing, updatedAt = { 1L }))
        assertEquals("app:2", Dictionary.identity(bundled = missing, updatedAt = { 2L }))
        assertEquals("app:3", Dictionary.identity(bundled = { " " }, updatedAt = { 3L }))
    }

    @Test
    fun `the level catch-up runs again only when the dictionary changes`() {
        val key = { updatedAt: Long, bundled: String ->
            Repository.fillKey(5, Dictionary.identity(bundled = { bundled }, updatedAt = { updatedAt }))
        }
        assertEquals(key(1L, "abc"), key(2L, "abc"))
        assertNotEquals(key(2L, "abc"), key(3L, "def"))
        // What the catch-up recorded before #317 never matches, so it runs once after upgrading.
        assertNotEquals("5:1700000000000", key(1_700_000_000_000, "abc"))
    }
}
