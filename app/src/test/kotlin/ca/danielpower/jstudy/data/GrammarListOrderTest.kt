package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Grammar list puts the topic you learned last on top (#956), with the ones not met yet after, as before (#898). */
@RunWith(RobolectricTestRunner::class)
class GrammarListOrderTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val before get() = fixture.saved("beta/one").id

    private fun order() = repo.grammarRows().map { it.topic.id to it.seen }

    @Test
    fun `a topic learned last leads, a day's ties keep reverse catalog order`() {
        repo.learnGrammar(fixture.topic("dake"), now, before)
        repo.learnGrammar(fixture.topic("shika"), now, before)
        repo.learnGrammar(fixture.topic("made"), now + day, before)
        assertEquals(listOf("made" to true, "shika" to true, "dake" to true), order())
    }

    @Test
    fun `a met topic with no day follows the dated ones and not yet rows come last`() {
        repo.learnGrammar(fixture.topic("dake"), now, before)
        // しか was seen with no day, as a level's fill leaves it.
        fixture.store.setValues(mapOf("grammar_seen" to (repo.seenGrammar() + "shika").sorted().joinToString(",")))
        assertEquals(listOf("dake" to true, "shika" to true, "made" to false), order())
    }
}
