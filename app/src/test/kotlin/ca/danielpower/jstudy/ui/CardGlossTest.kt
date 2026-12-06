package ca.danielpower.jstudy.ui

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
    fun `a word with no senses has no meaning line`() {
        assertNull(cardGloss(word()))
    }
}
