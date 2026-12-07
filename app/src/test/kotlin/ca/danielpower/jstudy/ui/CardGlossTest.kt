package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.StoryGloss
import ca.danielpower.jstudy.data.Entry
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.KanjiWordRow
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardGlossTest {
    private fun word(vararg senses: List<String>, pinned: Int? = null, gloss: String? = null) =
        Word(1, "来る", "くる", false, null, 5, senses.map { Sense(emptyList(), it, null) }, storySenseIndex = pinned, storyGloss = gloss)

    @Test
    fun `a card shows the sense a story pins, not the first`() {
        val umai = word(listOf("skillful", "clever"), listOf("delicious", "tasty"), pinned = 1)
        assertEquals("delicious; tasty", cardGloss(umai))
    }

    @Test
    fun `without a pinned sense a card shows only the first, its glosses joined`() {
        val kuru = word(listOf("to come", "to approach"), listOf("to come back"), listOf("to become"))
        assertEquals("to come; to approach", cardGloss(kuru))
    }

    @Test
    fun `a card cuts a long sense to a few glosses without notes`() {
        val kuru = word(listOf("to come (spatially or temporally)", "to approach", "to arrive"))
        assertEquals("to come; to approach; to arrive", cardGloss(kuru))
        val wakaru = word(listOf("to understand", "to comprehend", "to grasp", "to see", "to get", "to follow"))
        assertEquals("to understand; to comprehend; to grasp", cardGloss(wakaru))
    }

    @Test
    fun `an English to Japanese question keeps the notes that tell words apart`() {
        val iru = word(listOf("to be (of animate objects)", "to exist"))
        assertEquals("to be (of animate objects); to exist", cardGloss(iru, question = true))
        assertEquals("to be; to exist", cardGloss(iru))
    }

    @Test
    fun `a pinned gloss shows as pinned on both sides of the card`() {
        val abiru = word(listOf("to dash over oneself (e.g. water)", "to take (e.g. shower)", "to bask in (e.g. the sun)"), gloss = "to take (e.g. shower)")
        assertEquals("to take (e.g. shower)", cardGloss(abiru))
        assertEquals("to take (e.g. shower)", cardGloss(abiru, question = true))
    }

    @Test
    fun `the end page's row is the card's meaning`() {
        val unten = word(listOf("operation (of a machine)", "running", "working"), listOf("driving (a vehicle)"), pinned = 1)
        assertEquals("driving", unten.briefGloss())
        assertEquals(cardGloss(unten), unten.briefGloss())
    }

    @Test
    fun `a Dictionary row and a kanji page row lead with the stories' sense once met`() {
        val meanings = StoryGloss(listOf(listOf("operation (of a machine)", "running", "working"), listOf("driving (a vehicle)")), pinnedSense = 1)
        val entry = Entry(1172830, "運転", "うんてん", "うんてん", 3, meanings)
        assertEquals("driving (a vehicle)" to "operation (of a machine); running; working", DictionaryRow(entry, null, met = true).glosses)
        assertEquals("operation (of a machine); running; working" to null, DictionaryRow(entry, null, met = false).glosses)
        assertEquals("driving (a vehicle)", kanjiWordGloss(entry, KanjiWordRow(entry, 50, "うん", met = true)))
        assertEquals("operation (of a machine); running; working", kanjiWordGloss(entry, null))
    }

    @Test
    fun `a card's (suru) is spoken without its brackets, after the reading or the spelling`() {
        val segments = listOf(FuriganaSegment("運", "うん"), FuriganaSegment("転", "てん"))
        assertEquals("うんてんする", furiganaSpoken(segments, showFurigana = true, WordSuffix.SURU))
        assertEquals("運転する", furiganaSpoken(segments, showFurigana = false, WordSuffix.SURU))
        assertEquals("うんてん", furiganaSpoken(segments, showFurigana = true))
    }

    @Test
    fun `a word with no senses has no meaning line`() {
        assertNull(cardGloss(word()))
    }
}
