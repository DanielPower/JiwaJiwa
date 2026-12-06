package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DictionaryEntriesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SQLiteDatabase

    @Before
    fun open() {
        db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE word (id INTEGER, kanji TEXT, kana TEXT, usually_kana INTEGER, furigana TEXT, jlpt INTEGER, study_order INTEGER)")
        db.execSQL("CREATE TABLE sense (word_id INTEGER, ord INTEGER, gloss TEXT)")
        db.execSQL("INSERT INTO word VALUES (1612680, 'お休み', 'おやすみ', 0, NULL, 5, 1), (1001780, 'お休みなさい', 'おやすみなさい', 1, NULL, 5, 2)")
        db.execSQL(
            """INSERT INTO sense VALUES (1612680, 0, '["holiday","day off","absence"]'), (1612680, 1, '["sleep","rest"]'),
               (1612680, 2, '["good night"]'), (1001780, 0, '["good night"]')""",
        )
    }

    @After
    fun close() = db.close()

    private fun dictionary(senses: Map<Long, Int>, glosses: Map<Long, String> = emptyMap()) =
        Dictionary(db, "test", context.assets, pinnedSenses = senses, pinnedGlosses = glosses, pinnedReadings = emptyMap())

    @Test
    fun `a row leads with the sense the stories pin once met, the first sense beside it`() {
        val rows = dictionary(mapOf(1612680L to 2)).entries()
        assertEquals(listOf("holiday; day off; absence" to null, "good night" to null), rows.map { it.meanings.row(met = false) })
        assertEquals(listOf("good night" to "holiday; day off; absence", "good night" to null), rows.map { it.meanings.row(met = true) })
    }

    @Test
    fun `a pin on the first sense, or none, adds nothing`() {
        val rows = dictionary(mapOf(1001780L to 0)).entries(listOf(1612680L, 1001780L))
        assertEquals(listOf("holiday; day off; absence" to null, "good night" to null), rows.map { it.meanings.row(met = true) })
    }

    @Test
    fun `a gloss pinned past the first leads its sense in the row`() {
        val rows = dictionary(emptyMap(), mapOf(1612680L to "day off")).entries(listOf(1612680L))
        assertEquals("day off; holiday; absence" to null, rows.single().meanings.row(met = true))
    }
}
