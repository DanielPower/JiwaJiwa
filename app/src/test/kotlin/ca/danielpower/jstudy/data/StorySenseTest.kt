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

    @Test
    fun `the reader lists the story's sense first, keeping each sense's number`() {
        val tasty = Sense(emptyList(), listOf("tasty"), null)
        val umai = umai(1, listOf(skillful, delicious, tasty))
        assertEquals(listOf(1 to delicious, 0 to skillful, 2 to tasty), umai.sensesStoryFirst.map { it.index to it.value })
    }

    @Test
    fun `with no pin the reader keeps the word page's order`() {
        assertEquals(listOf(0 to skillful, 1 to delicious), umai(null).sensesStoryFirst.map { it.index to it.value })
        assertEquals(listOf(0 to skillful, 1 to delicious), umai(5).sensesStoryFirst.map { it.index to it.value })
    }

    @Test
    fun `the pane leaves the story's sense unnumbered when it isn't the first`() {
        val tasty = Sense(emptyList(), listOf("tasty"), null)
        val umai = umai(1, listOf(skillful, delicious, tasty))
        assertEquals(listOf(null to delicious, 0 to skillful, 2 to tasty), umai.paneSenses())
    }

    @Test
    fun `the pane numbers every sense when the story's is the first`() {
        assertEquals(listOf(0 to skillful, 1 to delicious), umai(0).paneSenses())
        assertEquals(listOf(0 to skillful, 1 to delicious), umai(null).paneSenses())
    }

    @Test
    fun `the pane shows at most three senses and no number for a single one`() {
        val more = listOf(skillful, delicious, Sense(emptyList(), listOf("tasty"), null), Sense(emptyList(), listOf("good"), null))
        assertEquals(listOf(null, 0, 2), umai(1, more).paneSenses().map { it.first })
        assertEquals(listOf(null to skillful), umai(null, listOf(skillful)).paneSenses())
    }
}
