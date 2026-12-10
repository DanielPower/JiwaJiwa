package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.ui.cardGloss
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A chapter's gloss pin (#768): 浴びる's card says what Kenta's Village means by it, not "to dash over
 * oneself; to take", and the word's page leads its sense with it. Words with no gloss pinned are unchanged.
 */
@RunWith(RobolectricTestRunner::class)
class StoryGlossDictionaryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SQLiteDatabase
    private val abiru = 1547450L
    private val taberu = 1358280L

    @Before
    fun open() {
        db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE word (id INTEGER, kanji TEXT, kana TEXT, usually_kana INTEGER, furigana TEXT, jlpt INTEGER, study_order INTEGER)")
        db.execSQL("CREATE TABLE sense (word_id INTEGER, ord INTEGER, pos TEXT, gloss TEXT, info TEXT)")
        db.execSQL("INSERT INTO word VALUES ($abiru, '浴びる', 'あびる', 0, '浴|あ;びる', 3, 1), ($taberu, '食べる', 'たべる', 0, '食|た;べる', 5, 2)")
        db.execSQL(
            """INSERT INTO sense VALUES
            ($abiru, 0, '["v1"]', '["to dash over oneself (e.g. water)","to take (e.g. shower)","to bask in (e.g. the sun)","to bathe in"]', NULL),
            ($abiru, 1, '["v1"]', '["to suffer (e.g. an attack)","to be showered with"]', NULL),
            ($taberu, 0, '["v1"]', '["to eat"]', NULL)""",
        )
    }

    @After
    fun close() = db.close()

    private fun dictionary(glosses: Map<Long, String>) =
        Dictionary(db, "test", context.assets, pinnedSenses = mapOf(abiru to 0), pinnedGlosses = glosses, pinnedReadings = emptyMap())

    @Test
    fun `浴びる's card shows the gloss its chapter pins, notes and all, both ways`() {
        val word = dictionary(mapOf(abiru to "to dash over oneself (e.g. water)")).word(abiru)!!
        assertEquals("to dash over oneself (e.g. water)", word.storyGloss)
        assertEquals("to dash over oneself (e.g. water)", cardGloss(word))
        assertEquals("to dash over oneself (e.g. water)", cardGloss(word, question = true))
        // The end page's row.
        assertEquals("to dash over oneself (e.g. water)", word.briefGloss())
    }

    @Test
    fun `without the pin 浴びる's card is its plain meaning`() {
        val word = dictionary(emptyMap()).word(abiru)!!
        assertNull(word.storyGloss)
        // Its SenseNotes wording (#1656), which the stories now use in place of the pin.
        assertEquals("to pour water over oneself", cardGloss(word))
        assertEquals("to eat", cardGloss(dictionary(mapOf(abiru to "to take")).word(taberu)!!))
    }

    @Test
    fun `the word's page leads the pinned sense with its gloss, and keeps the rest`() {
        val pinned = dictionary(mapOf(abiru to "to take")).word(abiru)!!
        assertEquals("to take", cardGloss(pinned))
        assertEquals(
            listOf("to take (e.g. shower)", "to dash over oneself (e.g. water)", "to bask in (e.g. the sun)", "to bathe in"),
            pinned.pageGlosses(0),
        )
        assertEquals(pinned.senses[1].glosses, pinned.pageGlosses(1))
        val plain = dictionary(emptyMap()).word(abiru)!!
        assertEquals(plain.senses[0].glosses, plain.pageGlosses(0))
    }

    @Test
    fun `the reader's pane leads the pinned sense with its gloss too, and says it first`() {
        val pinned = dictionary(mapOf(abiru to "to take")).word(abiru)!!
        assertEquals(
            listOf(0 to listOf("to take (e.g. shower)", "to dash over oneself (e.g. water)", "to bask in (e.g. the sun)", "to bathe in"), 1 to pinned.senses[1].glosses),
            pinned.paneSenses(),
        )
    }
}
