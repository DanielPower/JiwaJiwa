package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** Which chapters stay open whatever their gap says ([ChapterOpening]), one boundary a test (#534, #706, #1183). */
class ChapterOpeningTest {
    private fun word(id: Long) = StepWord(id, "w$id")

    /** Open by its gap: no new words. */
    private val fits = StepGap(emptyList(), emptyList(), 3)

    /** Locked by its words: 4 new, over an allowance of 3. */
    private val tooMany = StepGap((1L..4L).map(::word), emptyList(), 3)

    /** Locked by a gated topic (しか) still waiting for its count. */
    private val gated = StepGap(emptyList(), listOf("shika"), 3, topics = listOf("shika"), gated = listOf("shika"))

    private fun of(
        gap: StepGap = tooMany, read: Boolean = false, leftHere: Boolean = false, lessonRead: Boolean = false,
        storyOpen: Boolean = false, prologue: Boolean = false,
    ) = ChapterOpening.of(read, leftHere, lessonRead, gap, storyOpen, prologue)

    @Test
    fun `a chapter read is opened, and never kept open`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = false), of(read = true))
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = false), of(read = true, leftHere = true, lessonRead = true, storyOpen = true))
    }

    @Test
    fun `a chapter left part way while locked is opened and kept open`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = true), of(leftHere = true))
    }

    @Test
    fun `a chapter whose lesson you read is opened and kept open`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = true), of(lessonRead = true))
    }

    @Test
    fun `a chapter of a story open whole by its words is kept open, but not opened`() {
        assertEquals(ChapterOpening.Of(opened = false, keptOpen = true), of(storyOpen = true))
    }

    @Test
    fun `opening whole by words leaves a gated topic waiting`() {
        assertEquals(ChapterOpening.Of(opened = false, keptOpen = false), of(gated, storyOpen = true))
    }

    @Test
    fun `a chapter you opened stays open past a gated topic`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = true), of(gated, leftHere = true))
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = true), of(gated, lessonRead = true, storyOpen = true))
    }

    @Test
    fun `a warm-up is never kept open`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = false), of(leftHere = true, storyOpen = true, prologue = true))
    }

    @Test
    fun `a chapter open by its gap is never kept open`() {
        assertEquals(ChapterOpening.Of(opened = true, keptOpen = false), of(fits, leftHere = true, lessonRead = true))
        assertEquals(ChapterOpening.Of(opened = false, keptOpen = false), of(fits, storyOpen = true))
    }

    @Test
    fun `only a library story opens whole`() {
        for (kind in StoryKind.entries.filter { it != StoryKind.LIBRARY }) {
            assertFalse(ChapterOpening.storyOpen(kind, listOf(true), listOf(tooMany)) { true })
        }
    }

    @Test
    fun `a library story you've started opens whole, whatever its words`() {
        assertTrue(ChapterOpening.storyOpen(StoryKind.LIBRARY, listOf(false, true), listOf(tooMany)) { fail("asked to read in order") })
    }

    @Test
    fun `an unstarted library story opens whole only when a locked chapter would fit read in order`() {
        assertTrue(ChapterOpening.storyOpen(StoryKind.LIBRARY, listOf(false, false), listOf(fits, tooMany)) { true })
        assertFalse(ChapterOpening.storyOpen(StoryKind.LIBRARY, listOf(false, false), listOf(fits, tooMany)) { false })
        // With every unread chapter open on its own there's nothing to keep open, so it isn't asked.
        assertFalse(ChapterOpening.storyOpen(StoryKind.LIBRARY, listOf(false, false), listOf(fits, fits)) { fail("asked to read in order") })
    }
}
