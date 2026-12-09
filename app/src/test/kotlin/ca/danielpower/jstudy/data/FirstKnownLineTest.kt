package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.MasteryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The first words reviews make known are said once, on the review done screen (#1433). */
@RunWith(RobolectricTestRunner::class)
class FirstKnownLineTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private var now = 20_000 * day + 15 * 3_600_000L

    /** Reads Alpha 1, then answers its words Right, a day at a time, until all three are known. */
    private fun learnAlphaOne() {
        val story = fixture.saved("alpha/one")
        repo.finishChapter(story, now, emptySet(), emptySet())
        repeat(30) {
            now += day
            for (card in fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id")) {
                if (repo.progress(card.wordId).mastery < MasteryRules.HIDE_AT && card.dueAt <= repo.endOfToday(now)) repo.answer(card, true, now)
            }
            if (listOf(101L, 102L, 103L).all { repo.progress(it).mastery >= MasteryRules.HIDE_AT }) return
        }
    }

    @Test
    fun `said once, naming the words`() {
        assertNull(repo.takeFirstKnownLine(now))
        learnAlphaOne()
        val line = repo.takeFirstKnownLine(now)!!
        assertTrue(line, line.startsWith("Your first 3 words are known: "))
        for (word in listOf("猫", "犬", "見る")) assertTrue(line, word in line)
        assertNull(repo.takeFirstKnownLine(now))
    }

    @Test
    fun `first words from long ago are never announced`() {
        learnAlphaOne()
        assertNull(repo.takeFirstKnownLine(now + 60 * day))
        assertEquals("1", fixture.store.getValue(SavedKeys.FIRST_KNOWN))
    }

    @Test
    fun `a word marked known by hand says nothing and leaves the line for later`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.knowStartedWord(101, now)
        assertNull(repo.takeFirstKnownLine(now))
        assertNull(fixture.store.getValue(SavedKeys.FIRST_KNOWN))
    }
}
