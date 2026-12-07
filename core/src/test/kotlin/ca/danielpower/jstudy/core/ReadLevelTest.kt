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
    fun `an N5 fill trickles its first reviews in over ten weeks, never more than 10 a day`() {
        val days = ReadLevel.firstDays((1L..675L).associateWith { 15 })
        val perDay = days.values.groupingBy { it }.eachCount()
        assertEquals(1..68, perDay.keys.min()..perDay.keys.max())
        assertTrue(perDay.values.all { it in 9..10 })
        assertEquals(days, ReadLevel.firstDays((675L downTo 1L).associateWith { 15 }))
    }

    @Test
    fun `a small fill still takes a month`() {
        assertEquals(listOf(1, 4, 7, 10, 13, 16, 19, 22, 25, 28), ReadLevel.firstDays((1L..10L).associateWith { 15 }).values.sorted())
    }

    @Test
    fun `a big fill runs past two years rather than more than 10 a day`() {
        // About an N1 fill: N1 to N3 at their stabilities, N4 and N5 at a year.
        val days = (1L..7700L).associateWith { if (it <= 2800) 15 else if (it <= 4600) 30 else if (it <= 6400) 90 else 365 }
        val first = ReadLevel.firstDays(days)
        val perDay = first.values.groupingBy { it }.eachCount()
        assertEquals(770, perDay.keys.max())
        assertTrue(perDay.values.all { it <= 10 })
        assertEquals(70, (1..7).sumOf { perDay[it] ?: 0 })
    }

    @Test
    fun `the window is never shorter than the longest stability`() {
        val first = ReadLevel.firstDays((1L..900L).associateWith { if (it <= 600) 15 else 365 })
        assertEquals(365, first.values.max())
        assertTrue(first.values.groupingBy { it }.eachCount().values.all { it <= 10 })
    }

    @Test
    fun `your own level's words come first, each level most frequent first, then by id`() {
        val days = mapOf(1L to 30, 2L to 15, 3L to 15, 4L to 15, 5L to 30)
        val ranks = mapOf(3L to 100, 4L to 5, 1L to 1)
        val order = ReadLevel.firstDays(days, ranks).entries.sortedBy { it.value }.map { it.key }
        assertEquals(listOf(4L, 3L, 2L, 1L, 5L), order)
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
    fun `an N5 reader knows the N5 topics that used to share a lesson with harder points`() {
        assertTrue(ReadLevel.knowsGrammar(5, listOf("yo", "ne", "na-final", "deshou")))
        assertTrue(ReadLevel.knowsGrammar(5, listOf("janai")))
        assertTrue(ReadLevel.knowsGrammar(5, listOf("dake")))
        assertFalse(ReadLevel.knowsGrammar(5, listOf("jan")))
        assertFalse(ReadLevel.knowsGrammar(5, listOf("shika")))
    }

    @Test
    fun `catching up meets the level's topics and keeps everything already met`() {
        val topics = mapOf("desu" to listOf("desu"), "ta" to listOf("ta", "to-quote"), "odd" to listOf("no-such-point"))
        assertEquals(ReadLevel.GrammarFill(setOf("desu", "kara"), setOf("desu")), ReadLevel.grammarMet(5, topics, setOf("kara"), null))
        assertEquals(setOf("desu", "ta", "to-quote"), ReadLevel.grammarMet(4, topics, emptySet(), null).seen)
        assertEquals(ReadLevel.GrammarFill(setOf("ta"), emptySet()), ReadLevel.grammarMet(ReadLevel.NONE, topics, setOf("ta"), null))
        assertEquals(setOf("kosoado"), ReadLevel.grammarMet(5, mapOf("kosoado" to listOf("kosoado")), emptySet(), setOf("desu")).seen, "the topic of #362")
    }

    @Test
    fun `a covered topic you later unmark stays unmarked, while a topic new to the stories is met`() {
        val topics = mapOf("desu" to listOf("desu"), "kosoado" to listOf("kosoado"))
        val fill = ReadLevel.grammarMet(5, topics, emptySet(), setOf("desu"))
        assertEquals(ReadLevel.GrammarFill(setOf("kosoado"), setOf("desu", "kosoado")), fill)
        // Reset: kosoado is removed from what you've met, and the next start leaves it so.
        assertEquals(ReadLevel.GrammarFill(emptySet(), setOf("desu", "kosoado")), ReadLevel.grammarMet(5, topics, emptySet(), fill.covered))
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
    fun `a story word that joins the level's list is taken over at the level's stability`() {
        // 九月 joined N5 (#1216) after a reader at N4 met it in a story; 一 a story started was covered all along.
        val days = ReadLevel.stabilityDays(4, 5)!!
        assertEquals(mapOf(3L to days), ReadLevel.takenOver(4, after, ReadLevel.covered(4, before), story = mapOf(1L to 10, 3L to 10)))
    }

    @Test
    fun `a story word already at the fill's mastery keeps its own`() {
        val mastery = MasteryRules.fromStability(ReadLevel.stabilityDays(4, 5)!!.toDouble())
        assertEquals(emptyMap(), ReadLevel.takenOver(4, after, ReadLevel.covered(4, before), story = mapOf(3L to mastery)))
    }

    @Test
    fun `with no fill recorded no story word is taken over`() {
        assertEquals(emptyMap(), ReadLevel.takenOver(5, after, null, story = mapOf(3L to 10)))
    }

    @Test
    fun `a story word harder than the level or off the lists stays a story word`() {
        val levels = before + (3L to 3) + (4L to 0)
        assertEquals(emptyMap(), ReadLevel.takenOver(4, levels, ReadLevel.covered(4, before), story = mapOf(3L to 10, 4L to 10)))
    }

    @Test
    fun `with no level nothing is filled in`() {
        assertEquals(emptySet(), ReadLevel.covered(ReadLevel.NONE, after))
        assertEquals(emptyMap(), ReadLevel.added(ReadLevel.NONE, after, null, started = emptySet()))
    }
}
