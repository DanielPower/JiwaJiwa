package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.StoryReadings
import ca.danielpower.jstudy.ui.reviewCard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Cards and the end page read a word as the stories do (#652): 描く, met as かく in The Band 12, not the entry's えがく. */
@RunWith(RobolectricTestRunner::class)
class StoryReadingsDictionaryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SQLiteDatabase
    private val kaku = 1583460L
    private val taberu = 1358280L
    private val readings = mapOf(kaku to StoryReadings.Reading("かく", "描|か;く"))

    @Before
    fun open() {
        db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE word (id INTEGER, kanji TEXT, kana TEXT, usually_kana INTEGER, furigana TEXT, jlpt INTEGER, study_order INTEGER)")
        db.execSQL("CREATE TABLE sense (word_id INTEGER, ord INTEGER, pos TEXT, gloss TEXT, info TEXT)")
        db.execSQL("INSERT INTO word VALUES ($kaku, '描く', 'えがく', 0, '描|えが;く', 2, 1), ($taberu, '食べる', 'たべる', 0, '食|た;べる', 5, 2)")
        db.execSQL("""INSERT INTO sense VALUES ($kaku, 0, '["v5k"]', '["to draw","to paint"]', NULL), ($taberu, 0, '["v1"]', '["to eat"]', NULL)""")
    }

    @After
    fun close() = db.close()

    private fun dictionary() = Dictionary(db, "test", context.assets, pinnedSenses = emptyMap(), pinnedReadings = readings)

    @Test
    fun `a word the stories read another way is read their way, with furigana to match`() {
        val word = dictionary().word(kaku)!!
        assertEquals("かく", word.kana)
        assertEquals(listOf(FuriganaSegment("描", "か"), FuriganaSegment("く", null)), word.furigana)
        assertEquals("描く", word.display)
        assertEquals("かく", dictionary().entries().first { it.id == kaku }.secondary)
    }

    @Test
    fun `the review card and the end page read 描く as かく`() {
        val word = dictionary().word(kaku)!!
        val card = reviewCard(Card(1, kaku, Direction.RECOGNITION), word, 0, "描く", KanaState(KanaKnown.NONE, emptyMap()))
        assertEquals("kaku", card.romaji)
        assertEquals("かく", card.word.kana)
        // The end page's row reads Headword.reading of the word as the chapter wrote it.
        assertEquals("かく", Headword.reading("描く", word.display, word.kana))
    }

    @Test
    fun `a word with one reading is unchanged`() {
        val word = dictionary().word(taberu)!!
        assertEquals("たべる", word.kana)
        assertEquals(listOf(FuriganaSegment("食", "た"), FuriganaSegment("べる", null)), word.furigana)
        val plain = Dictionary(db, "test", context.assets, pinnedSenses = emptyMap(), pinnedReadings = emptyMap()).word(kaku)!!
        assertEquals("えがく", plain.kana)
    }
}
