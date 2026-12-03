package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorySenseTest {
    private val skillful = Sense(emptyList(), listOf("skillful"), null)
    private val delicious = Sense(emptyList(), listOf("delicious"), null)

    private fun umai(index: Int?, senses: List<Sense> = listOf(skillful, delicious)) =
        Word(1310460, "上手い", "うまい", true, null, 4, senses, storySenseIndex = index)

    // storySenseIndex counts from 0: a chapter's "うまい": 2 (from 1) arrives as 1.
    @Test
    fun `the story's sense is the one a chapter pins`() {
        assertEquals(delicious, umai(1).storySense)
    }

    @Test
    fun `with no pin, or a pin past the senses, it's the first`() {
        assertEquals(skillful, umai(null).storySense)
        assertEquals(skillful, umai(5).storySense)
    }

    @Test
    fun `a word with no senses has none`() {
        assertNull(umai(null, emptyList()).storySense)
    }
}
