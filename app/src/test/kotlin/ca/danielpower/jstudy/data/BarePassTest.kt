package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.ui.readingHidden
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The card leads (#1117): a story hides a word's reading past known only once a card has tested it bare. */
@RunWith(RobolectricTestRunner::class)
class BarePassTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val cat = 101L

    private fun card(): Card = store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()

    /** Alpha 1 read, and 猫 grown past known by reads and answers with its reading shown, as a story word does. */
    private fun pastKnown() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        store.writableDatabase.execSQL("UPDATE card SET state = 2, stability = 10.0, difficulty = 5.0, last_review_at = $now, due_at = ${now + 10 * day} WHERE word_id = $cat AND direction = 0")
        store.writableDatabase.execSQL("UPDATE word_progress SET mastery = ${MasteryRules.fromStability(10.0)} WHERE word_id = $cat")
        assertTrue(MasteryRules.fromStability(10.0) >= MasteryRules.HIDE_AT)
    }

    private fun catInStory(): Pair<StoryReading, ReadingWord> {
        val reading = repo.readStory(fixture.saved("alpha/one").id)!!
        return reading to reading.paragraphs.flatten().first { it.wordId == cat }
    }

    private fun storyShowsCat(): Boolean = catInStory().let { (reading, word) -> reading.showsFurigana(word) }

    @Test
    fun `a word past known that no card has shown bare keeps its furigana in a story`() {
        pastKnown()
        assertFalse(store.wordStatuses().getValue(cat).barePassed)
        assertTrue(storyShowsCat())
        assertFalse(catInStory().let { (reading, word) -> reading.readingHidden(word) })
    }

    @Test
    fun `after a bare right on its card the story hides the reading, and undoing it brings it back`() {
        pastKnown()
        val (_, undo) = repo.answer(card(), correct = true, now = now + 10 * day, bare = true)
        assertTrue(store.wordStatuses().getValue(cat).barePassed)
        assertFalse(storyShowsCat())

        repo.undo(undo)
        assertTrue(storyShowsCat())
    }

    @Test
    fun `a bare wrong, or a right with the reading shown, doesn't let the story hide it`() {
        pastKnown()
        repo.answer(card(), correct = false, now = now + 10 * day, bare = true)
        assertFalse(store.wordStatuses().getValue(cat).barePassed)
        repo.answer(card(), correct = true, now = now + 10 * day + 60_000)
        assertFalse(store.wordStatuses().getValue(cat).barePassed)
    }

    @Test
    fun `a word you say you know counts as passed bare`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.knowStartedWord(cat, now)
        assertTrue(store.wordStatuses().getValue(cat).barePassed)
        assertFalse(storyShowsCat())
    }
}
