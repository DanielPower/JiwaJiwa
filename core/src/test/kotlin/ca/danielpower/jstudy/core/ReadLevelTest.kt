package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadLevelTest {
    @Test
    fun `the level you read is known, easier levels further out`() {
        fun mastery(word: Int) = ReadLevel.stabilityDays(3, word)?.let { MasteryRules.fromStability(it.toDouble()) }
        assertEquals(ReadLevel.AT_LEVEL, mastery(3))
        assertEquals(MasteryRules.OFF_AT, mastery(4))
        assertEquals(MasteryRules.MAX, mastery(5))
        assertEquals(365, ReadLevel.stabilityDays(1, 4))
    }

    @Test
    fun `nothing is filled in above the level, off the lists, or with no level`() {
        assertNull(ReadLevel.stabilityDays(4, 3))
        assertNull(ReadLevel.stabilityDays(4, 0))
        assertNull(ReadLevel.stabilityDays(ReadLevel.NONE, 5))
    }

    @Test
    fun `a big batch spreads its first reviews to about 100 a day`() {
        assertEquals(15, ReadLevel.firstDueWithin(15, 667))
        assertEquals(31, ReadLevel.firstDueWithin(15, 3056))
        assertEquals(90, ReadLevel.firstDueWithin(90, 3056))
    }

    @Test
    fun `grammar of the level and easier is known, harder or unknown points are not`() {
        assertTrue(ReadLevel.knowsGrammar(5, listOf("desu")))
        assertTrue(ReadLevel.knowsGrammar(4, listOf("ta", "to-quote")))
        assertFalse(ReadLevel.knowsGrammar(5, listOf("ta", "to-quote")))
        assertFalse(ReadLevel.knowsGrammar(1, listOf("ta", "no-such-point")))
        assertFalse(ReadLevel.knowsGrammar(1, emptyList()))
    }

    @Test
    fun `with no level no grammar is known`() {
        assertFalse(ReadLevel.knowsGrammar(ReadLevel.NONE, listOf("desu")))
    }

    // おはよう moved to N5 after an N5 reader's fill (#318); 一 was there all along, 漢字 is N4.
    private val before = mapOf(1L to 5, 2L to 4)
    private val after = before + (3L to 5)

    @Test
    fun `a word that joins the level's list after its fill is filled in at the level's stability`() {
        val recorded = ReadLevel.covered(5, before)
        assertEquals(setOf(1L), recorded)
        assertEquals(mapOf(3L to ReadLevel.stabilityDays(5, 5)), ReadLevel.added(5, after, recorded, started = setOf(1L)))
    }

    @Test
    fun `a new word to the list you already have a card for keeps it`() {
        assertEquals(emptyMap(), ReadLevel.added(5, after, ReadLevel.covered(5, before), started = setOf(1L, 3L)))
    }

    @Test
    fun `a word the last fill covered is never filled again, so a reset word stays reset`() {
        val recorded = ReadLevel.covered(5, after)
        assertEquals(emptyMap(), ReadLevel.added(5, after, recorded, started = emptySet()))
    }

    @Test
    fun `a store with no fill recorded fills every list word it has no card for`() {
        assertEquals(mapOf(3L to ReadLevel.stabilityDays(5, 5)), ReadLevel.added(5, after, null, started = setOf(1L)))
    }

    @Test
    fun `with no level nothing is filled in`() {
        assertEquals(emptySet(), ReadLevel.covered(ReadLevel.NONE, after))
        assertEquals(emptyMap(), ReadLevel.added(ReadLevel.NONE, after, null, started = emptySet()))
    }
}
