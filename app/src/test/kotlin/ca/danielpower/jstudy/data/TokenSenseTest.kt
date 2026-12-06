package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A use of a word that means another sense than the stories pin (#835): もう in もう一回 is "more", though the
 * stories pin "already". Its pane leads with "more", and a chapter's end page lists もう as the chapter first
 * used it. A plain もう keeps the pin.
 */
class TokenSenseTest {
    private val already = Sense(emptyList(), listOf("already", "yet", "by now", "now", "(not) any more", "(not) any longer"), null)
    private val soon = Sense(emptyList(), listOf("soon", "shortly", "before long", "presently"), null)
    private val more = Sense(emptyList(), listOf("further", "more", "again", "another", "the other"), null)
    private val mou = Word(1012480, null, "もう", true, null, 5, listOf(already, soon, more), storySenseIndex = 0)

    private fun use(sense: Int?) = ReadingWord("もう", "もう", "もう", WordKind.WORD, mou.id, emptyList(), listOf(Ruby("もう", null)), sense = sense)
    private val ikkai = ReadingWord("一回", "一回", "いっかい", WordKind.WORD, 1160850, emptyList(), listOf(Ruby("一回", "いっかい")))

    private fun reading(vararg paragraphs: List<ReadingWord>) = StoryReading(
        story = SavedStory(1, "ch1", "Again", "もう一回"),
        paragraphs = paragraphs.toList(),
        words = mapOf(mou.id to mou),
        statuses = emptyMap(),
    )

    @Test
    fun `もう一回's pane leads with "more", unnumbered`() {
        val r = reading(listOf(use(2), ikkai))
        assertEquals(listOf(null to more.glosses, 0 to already.glosses, 1 to soon.glosses), r.paneSenses(mou, use(2)))
    }

    @Test
    fun `a plain もう's pane keeps the pin`() {
        val r = reading(listOf(use(null)))
        assertEquals(listOf(0 to already.glosses, 1 to soon.glosses, 2 to more.glosses), r.paneSenses(mou, use(null)))
        assertEquals(listOf(0 to already.glosses, 1 to soon.glosses, 2 to more.glosses), r.paneSenses(mou))
    }

    @Test
    fun `the end page lists もう in the sense the chapter first used it`() {
        assertEquals("further; more; again", mou.meaning(reading(listOf(use(2), ikkai), listOf(use(null))).senses[mou.id]).briefGloss())
        assertEquals("already; yet; by now", mou.meaning(reading(listOf(use(null)), listOf(use(2), ikkai)).senses[mou.id]).briefGloss())
    }

    @Test
    fun `a gloss pin gives way to the use's own sense`() {
        val pinned = mou.copy(storyGloss = "already")
        assertEquals("further; more; again", pinned.meaning(2).briefGloss())
        assertEquals("already", pinned.meaning(0).briefGloss())
        assertEquals("already", pinned.meaning(null).briefGloss())
    }
}
