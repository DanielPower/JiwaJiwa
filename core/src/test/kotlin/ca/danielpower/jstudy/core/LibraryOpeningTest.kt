package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A library story opens when, read in order, every chapter fits your allowance, its assumed words you lack counted as new (#706). */
class LibraryOpeningTest {
    private fun chapter(words: IntRange, running: Int = 20, grammar: Set<String> = emptySet()) =
        StepNeeds(words.map { StepWord(it.toLong(), "w$it") }, running, grammar, emptySet())

    private fun topic(id: String) = GrammarTopic(id, id, id, listOf(id), "", PathStory("grammar/$id", id, "", emptyList()))

    private val catalog = StoryCatalog(emptyList(), listOf(topic("made"), topic("dake"), topic("tara")))

    /** Knowing words 1 to [upTo]. */
    private fun knows(upTo: Int): (Long) -> Boolean = { it <= upTo }

    // Two chapters assuming words 1 to 10: the first brings in 11 to 13, the second 14 to 16 and uses 11 to 13.
    private val story = listOf(chapter(1..13), chapter(8..16))

    @Test
    fun `a learner who knows the words it assumes reads it all in order`() {
        assertTrue(StoryPath.readsInOrder(story, knows(10), emptySet(), catalog))
        // Chapter 2 alone has 6 new words, over its 3; after chapter 1 it has 3.
        assertFalse(StoryPath.gap(story[1], knows(10), emptySet(), catalog).ready)
    }

    @Test
    fun `a learner missing many of the words it assumes doesn't`() {
        assertFalse(StoryPath.readsInOrder(story, knows(5), emptySet(), catalog))
        assertFalse(StoryPath.readsInOrder(story, { false }, emptySet(), catalog))
    }

    @Test
    fun `an assumed word you lack counts as new, up to the allowance of 3 percent and at least 3`() {
        // 20 running words: at least 3. Knowing 1 to 10 leaves 3 new in chapter 1; one assumed word fewer is 4.
        assertTrue(StoryPath.readsInOrder(listOf(chapter(1..13)), knows(10), emptySet(), catalog))
        assertFalse(StoryPath.readsInOrder(listOf(chapter(1..13)), knows(9), emptySet(), catalog))
        // 300 running words: 3% is 9.
        assertTrue(StoryPath.readsInOrder(listOf(chapter(1..19, running = 300)), knows(10), emptySet(), catalog))
        assertFalse(StoryPath.readsInOrder(listOf(chapter(1..19, running = 300)), knows(9), emptySet(), catalog))
        // A missing word counts once, in the first chapter that uses it.
        assertTrue(StoryPath.readsInOrder(listOf(chapter(1..12), chapter(1..13)), knows(10), emptySet(), catalog))
        assertFalse(StoryPath.readsInOrder(listOf(chapter(1..12), chapter(1..16)), knows(10), emptySet(), catalog))
    }

    @Test
    fun `a chapter's lesson is met for the chapters after it, and a gated one waits`() {
        val lessons = listOf(chapter(1..3, grammar = setOf("made")), chapter(1..3, grammar = setOf("made", "dake")))
        assertTrue(StoryPath.readsInOrder(lessons, knows(3), emptySet(), catalog))
        assertFalse(StoryPath.readsInOrder(lessons.reversed(), knows(3), emptySet(), catalog))
        val gated = listOf(chapter(1..3, grammar = setOf("tara")))
        assertFalse(StoryPath.readsInOrder(gated, knows(3), emptySet(), catalog, gateOpen = false))
        assertTrue(StoryPath.readsInOrder(gated, knows(3), emptySet(), catalog, gateOpen = true))
    }
}

/** The main line must fit its allowance for a reader who never opens a side or library story (#946). */
class MainLineAllowanceTest {
    private fun chapter(words: IntRange, running: Int = 20) =
        StepNeeds(words.map { StepWord(it.toLong(), "w$it") }, running, emptySet(), emptySet())

    // The second chapter has 6 new words: 4 to 6 are met in a side story first, which the main line alone never reads.
    private val first = "a" to chapter(1..3)
    private val second = "b" to chapter(1..9)
    private val side = "s" to chapter(4..6)

    @Test
    fun `a main-line chapter that fits only after a side story fails when it is left out`() {
        assertTrue(mainLineMargins(listOf(first, side, second)).all { it.fits })
        val margins = mainLineMargins(listOf(first, second))
        val b = margins.single { !it.fits }
        assertEquals(listOf("b", 6, 3), listOf(b.id, b.count, b.allowance))
        assertEquals(listOf("w4", "w5", "w6", "w7", "w8", "w9"), b.words)
    }

    @Test
    fun `a chapter at exactly its allowance fits`() {
        assertTrue(mainLineMargins(listOf("a" to chapter(1..3))).single().fits)
    }
}
