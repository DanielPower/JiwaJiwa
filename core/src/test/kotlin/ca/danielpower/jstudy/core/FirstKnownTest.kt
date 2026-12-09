package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class FirstKnownTest {
    private fun answered(id: Long, day: Long = 100) = KnownCrossing(id, day, LogKind.ANSWER, StartSource.STORY)
    private fun read(id: Long, day: Long = 100) = KnownCrossing(id, day, LogKind.READ, StartSource.STORY)
    private fun given(id: Long, source: StartSource) = KnownCrossing(id, 100, LogKind.KNOWN, source)
    private fun of(vararg crossings: KnownCrossing, today: Long = 100) = FirstKnown.of(crossings.toList(), { true }, today)

    @Test
    fun `the first words reviews make known are said in the order they got there`() {
        assertEquals(FirstKnown.Say(listOf(2, 1)), of(answered(2), answered(1)))
    }

    @Test
    fun `nothing known yet waits for a later sitting`() {
        assertEquals(FirstKnown.NotYet, of())
    }

    @Test
    fun `a word missed back under known is left out`() {
        assertEquals(FirstKnown.Say(listOf(1)), FirstKnown.of(listOf(answered(1), answered(2)), { it == 1L }, 100))
        assertEquals(FirstKnown.NotYet, FirstKnown.of(listOf(answered(1)), { false }, 100))
    }

    @Test
    fun `a word that crossed twice counts once`() {
        assertEquals(FirstKnown.Say(listOf(1)), of(answered(1, 98), answered(1)))
    }

    @Test
    fun `reading alone waits for an answer, then counts the words read too`() {
        assertEquals(FirstKnown.NotYet, of(read(1)))
        assertEquals(FirstKnown.Say(listOf(1, 2)), of(read(1), answered(2)))
    }

    @Test
    fun `a learner who started with a level or an import has had known words all along`() {
        assertEquals(FirstKnown.Passed, of(given(1, StartSource.LEVEL), answered(2)))
        assertEquals(FirstKnown.Passed, of(given(1, StartSource.IMPORT), answered(2)))
    }

    @Test
    fun `a word marked known by hand neither counts nor stops the line`() {
        assertEquals(FirstKnown.NotYet, of(given(1, StartSource.STORY)))
        assertEquals(FirstKnown.Say(listOf(2)), of(given(1, StartSource.STORY), answered(2)))
    }

    @Test
    fun `first words from a week ago or more aren't news`() {
        assertEquals(FirstKnown.Say(listOf(1, 2)), of(answered(1, 94), answered(2)))
        assertEquals(FirstKnown.Passed, of(answered(1, 93), answered(2)))
    }

    @Test
    fun `the line names a few words and counts the rest`() {
        assertEquals("Your first word is known: 猫.", FirstKnown.line(listOf("猫"), 1))
        assertEquals("Your first 2 words are known: 猫 and 犬.", FirstKnown.line(listOf("猫", "犬"), 2))
        assertEquals("Your first 3 words are known: 猫, 犬 and 見る.", FirstKnown.line(listOf("猫", "犬", "見る"), 3))
        assertEquals("Your first 26 words are known: 猫, 犬, 見る and 23 more.", FirstKnown.line(listOf("猫", "犬", "見る"), 26))
    }
}
