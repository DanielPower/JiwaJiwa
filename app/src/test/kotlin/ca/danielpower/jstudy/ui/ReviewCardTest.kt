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
    fun `no romaji once every kana is clear`() {
        assertNull(reviewCard(card, achira, 0, "あっち", KanaState(KanaKnown.BOTH, emptyMap())).romaji)
    }
}
