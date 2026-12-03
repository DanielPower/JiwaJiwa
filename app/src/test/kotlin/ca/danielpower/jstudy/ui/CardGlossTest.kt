package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardGlossTest {
    private fun word(vararg senses: List<String>) =
        Word(1, "来る", "くる", false, null, 5, senses.map { Sense(emptyList(), it, null) })

    @Test
    fun `a card shows only the first sense, its glosses joined`() {
        val kuru = word(listOf("to come", "to approach"), listOf("to come back"), listOf("to become"))
        assertEquals("to come; to approach", cardGloss(kuru))
    }

    @Test
    fun `a word with no senses has no meaning line`() {
        assertNull(cardGloss(word()))
    }
}
