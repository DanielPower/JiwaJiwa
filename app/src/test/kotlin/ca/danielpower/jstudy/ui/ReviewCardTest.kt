package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewCardTest {
    private val achira = Word(1483185, null, "あちら", true, null, 5, listOf(Sense(emptyList(), listOf("that way"), null)))
    private val card = Card(1, achira.id, Direction.PRODUCTION)
    private val learningKana = KanaState(KanaKnown.NONE, emptyMap())

    @Test
    fun `a card headed as the stories write it reads that spelling in romaji`() {
        val shown = reviewCard(card, achira, 0, "あっち", learningKana)
        assertEquals("あっち", shown.written)
        assertEquals("acchi", shown.romaji)
    }

    @Test
    fun `a card with the dictionary's spelling reads the dictionary's reading`() {
        assertEquals("achira", reviewCard(card, achira, 0, null, learningKana).romaji)
    }

    @Test
    fun `a noun met as a verb with suru says so on its card, with its pinned sense`() {
        val unten = Word(
            1172830, "運転", "うんてん", false, null, 3,
            listOf(Sense(emptyList(), listOf("operation (of a machine)", "running", "working"), null), Sense(emptyList(), listOf("driving (a vehicle)"), null)),
            storySenseIndex = 1,
        )
        val shown = reviewCard(Card(2, unten.id, Direction.RECOGNITION), unten, 0, "運転", learningKana, asVerb = true)
        assertEquals(true, shown.asVerb)
        // Headed as the dictionary spells it, not as kana: the (する) follows the furigana word.
        assertNull(shown.written)
        assertEquals("driving", cardGloss(unten))
        assertEquals(false, reviewCard(Card(2, unten.id, Direction.RECOGNITION), unten, 0, "運転", learningKana).asVerb)
    }

    @Test
    fun `no romaji once every kana is clear`() {
        assertNull(reviewCard(card, achira, 0, "あっち", KanaState(KanaKnown.BOTH, emptyMap())).romaji)
    }
}
