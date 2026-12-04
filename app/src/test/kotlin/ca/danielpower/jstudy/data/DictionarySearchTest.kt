package ca.danielpower.jstudy.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DictionarySearchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SQLiteDatabase
    private lateinit var dictionary: Dictionary

    @Before
    fun open() {
        db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE form (word_id INTEGER, text TEXT)")
        db.execSQL("CREATE TABLE sense (word_id INTEGER, ord INTEGER, gloss TEXT)")
        db.execSQL("CREATE TABLE spelling (british TEXT, american TEXT)")
        db.execSQL("CREATE TABLE word (id INTEGER PRIMARY KEY, freq_rank INTEGER)")
        word(1, "ケー", "[\"K\",\"k\"]")
        word(2, "ちょっと", "[\"a little\",\"a bit\"]")
        word(3, "りんご", "[\"apple\"]")
        word(4, "あい", "[\"love\"]")
        word(5, "けいおん", "[\"light music (K-on)\"]")
        word(6, "ビタミンケー", "[\"vitamin K\"]")
        word(7, "こんばんは", "[\"good evening\"]")
        word(8, "とうきょう", "[\"Tokyo\"]")
        word(9, "ありがとう", "[\"thank you\"]")
        word(10, "せんせい", "[\"teacher\"]")
        // Frequency ranks as in the dictionary, lower is more used.
        word(11, "コーヒー", "[\"coffee\"]", 1997)
        word(12, "おかあさん", "[\"mother\"]", 638)
        word(13, "おねえさん", "[\"older sister\"]")
        word(14, "おじいさん", "[\"grandfather\"]")
        word(15, "おばさん", "[\"aunt\"]", 3277)
        word(16, "おばあさん", "[\"grandmother\"]", 10020)
        word(17, "おかさん", "[\"Okasan\"]", 284812)
        word(18, "こひ", "[\"tiger fur\"]", 136951)
        dictionary = Dictionary(db, "test", context.assets)
    }

    private fun word(id: Long, kana: String, glosses: String, freq: Int? = null) {
        db.insert("word", null, ContentValues().apply { put("id", id); put("freq_rank", freq) })
        db.insert("form", null, ContentValues().apply { put("word_id", id); put("text", kana) })
        db.insert("sense", null, ContentValues().apply { put("word_id", id); put("ord", 0); put("gloss", glosses) })
    }

    @After
    fun close() = db.close()

    private fun search(query: String) = runBlocking { dictionary.search(query) }

    @Test
    fun `a single letter finds English meanings only where it stands alone`() {
        // あい and ありがとう start with "a", おかあさん and おばあさん contain it; りんご's "apple" merely contains it.
        assertEquals(mapOf(2L to 5, 4L to 1, 9L to 1, 12L to 2, 16L to 2), search("a"))
        assertEquals(mapOf(1L to 3, 6L to 5), search("K"))
    }

    @Test
    fun `two letters still find meanings that contain them`() {
        assertEquals(mapOf(3L to 7), search("ap"))
        assertEquals(mapOf(2L to 7), search("lit"))
    }

    @Test
    fun `a superseded search stops instead of scanning on`() {
        var finished = false
        var stopped = false
        runBlocking {
            launch {
                cancel()
                try {
                    dictionary.search("a")
                    finished = true
                } catch (e: CancellationException) {
                    stopped = true
                }
            }
        }
        assertTrue(stopped)
        assertEquals(false, finished)
    }

    @Test
    fun `a greeting is found as it's said and as it's written`() {
        assertEquals(0, search("konbanwa")[7L])
        assertEquals(0, search("konbanha")[7L])
        assertEquals(1, search("konban")[7L])
    }

    @Test
    fun `romaji without its long vowels finds the word, a step after one typed exactly`() {
        assertEquals(1, search("tokyo")[8L])
        assertEquals(0, search("toukyou")[8L])
        assertEquals(1, search("arigato")[9L])
        assertEquals(0, search("arigatou")[9L])
        assertEquals(1, search("sensee")[10L])
    }

    @Test
    fun `katakana's long mark and long a, i and e are found`() {
        assertEquals(1, search("onesan")[13L])
        assertEquals(1, search("ojisan")[14L])
        assertEquals(0, search("obaasan")[16L])
    }

    @Test
    fun `a commoner word its long vowels spell comes before a rarer one typed exactly`() {
        // 岡三 and 虎皮 are spelled as typed, but お母さん and コーヒー are far more used.
        assertEquals(mapOf(12L to 0, 17L to 1), search("okasan").filterKeys { it in setOf(12L, 17L) })
        assertEquals(mapOf(11L to 0, 18L to 1), search("kohi").filterKeys { it in setOf(11L, 18L) })
        // おばさん is commoner than おばあさん, so what was typed stays first.
        assertEquals(mapOf(15L to 0, 16L to 1), search("obasan").filterKeys { it in setOf(15L, 16L) })
    }
}
