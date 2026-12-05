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
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.random.Random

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

    /** A stand-in for the database: some text that compresses well, and some random bytes that don't. */
    private val built: ByteArray = Random(468).let { random ->
        ByteArray(3 * PART + PART / 2) { i -> if (i % 4096 < 3000) TEXT[i % TEXT.length].code.toByte() else random.nextInt().toByte() }
    }

    /** [built] as tools/dictionary packs it: xz parts of [PART] bytes, the last shorter. */
    private val packed: List<ByteArray> = (0 until built.size step PART).map { from ->
        ByteArrayOutputStream().also { out ->
            XZOutputStream(out, LZMA2Options(6).apply { dictSize = PART }).use { it.write(built, from, minOf(PART, built.size - from)) }
        }.toByteArray()
    }

    private fun parts(cut: Int? = null) = packed.mapIndexed { i, bytes ->
        { ByteArrayInputStream(bytes, 0, if (i == cut) bytes.size / 2 else bytes.size) }
    }

    @Test
    fun `the installed dictionary is byte for byte the one built`() {
        assertEquals(4, packed.size)
        Dictionary.unpack(parts(), target, PART)
        assertTrue(built.contentEquals(target.readBytes()))
        assertFalse(File(target.path + ".tmp").exists())
    }

    @Test
    fun `a copy cut short leaves no database, and the next copy starts clean`() {
        // The process dying mid-copy, as a part that ends early does: only the .tmp is left.
        val cut = runCatching { Dictionary.unpack(parts(cut = 2), target, PART) }
        assertTrue(cut.exceptionOrNull() is IOException)
        assertFalse(target.exists())
        assertTrue(File(target.path + ".tmp").exists())
        // An old dictionary is replaced, and the leftover started again.
        target.writeText("old")
        Dictionary.unpack(parts(), target, PART)
        assertTrue(built.contentEquals(target.readBytes()))
        assertFalse(File(target.path + ".tmp").exists())
    }

    @Test
    fun `a part that unpacks short is refused`() {
        val short = listOf(packed[0], packed[3]).map { bytes -> { ByteArrayInputStream(bytes) } }
        assertTrue(runCatching { Dictionary.unpack(short.reversed(), target, PART) }.exceptionOrNull() is IllegalStateException)
        assertFalse(target.exists())
    }

    @Test
    fun `setup's level counts read as the build writes them`() {
        assertEquals(mapOf(1 to 3052, 5 to 813), Dictionary.parseCounts("{\"1\": 3052, \"5\": 813}\n"))
    }

    private companion object {
        const val PART = 1 shl 20
        const val TEXT = "word|reading;"
    }
}
