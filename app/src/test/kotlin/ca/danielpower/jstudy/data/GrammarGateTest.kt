package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StoryPath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The count of common N5 words that opens gated grammar (#534). That the list itself is right, StoryPathTest checks. */
class GrammarGateTest {
    private val common = parseCommonWords((1L..522L).joinToString(",", "[", "]\n"))

    private fun status(state: CardState = CardState.REVIEW, suspended: Boolean = false) = WordStatus(state, suspended, mastery = 0)

    private fun gated(statuses: Map<Long, WordStatus>) = grammarGateOpen(listOf(topic("tara")), emptySet()) { startedCommon(common, statuses) }

    private fun topic(point: String, early: Boolean = false) =
        GrammarTopic(point, point, point, listOf(point), "", PathStory("grammar/$point", point, "来た。", listOf("Came.")), early = early)

    @Test
    fun theListIsReadAsTheStoryToolsWriteIt() {
        assertArrayEquals(longArrayOf(1000220, 2028920), parseCommonWords("[1000220,2028920]\n"))
        assertEquals(522, common.size)
    }

    @Test
    fun theCountLeavesOutNewAndSuspendedWordsAndWordsOffTheList() {
        val statuses = mapOf(
            1L to status(CardState.LEARNING),
            2L to status(CardState.REVIEW),
            3L to status(CardState.RELEARNING),
            4L to status(CardState.NEW),
            5L to status(CardState.NEW, suspended = true),
            6L to status(CardState.REVIEW, suspended = true),
            9999L to status(),
        )
        assertEquals(3, startedCommon(common, statuses))
    }

    @Test
    fun theGateOpensAt400StartedWordsAndShutsAgainBelow() {
        val started = (1L..StoryPath.GATE).associateWith { status() }
        assertTrue(gated(started))
        assertFalse(gated(started - 1L))
        assertFalse(gated(started + (1L to status(suspended = true))))
        assertFalse(gated(started + (1L to status(CardState.NEW))))
    }

    @Test
    fun wordsAreOnlyCountedWhileAGatedTopicWaits() {
        val never = { error("counted with nothing gated waiting") }
        assertTrue(grammarGateOpen(listOf(topic("desu"), topic("tara", early = true)), emptySet(), never))
        assertTrue(grammarGateOpen(listOf(topic("tara")), setOf("tara"), never))
        assertFalse(grammarGateOpen(listOf(topic("tara")), emptySet()) { 0 })
    }
}
