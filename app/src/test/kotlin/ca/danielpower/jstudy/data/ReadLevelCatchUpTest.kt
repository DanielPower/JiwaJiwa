package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.StartSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The reading level's fill, and its catch-up after an update adds words to the level (#318, #661). */
@RunWith(RobolectricTestRunner::class)
class ReadLevelCatchUpTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun filled() = store.startedWords().filter { it.source == StartSource.LEVEL }.map { it.wordId }.sorted()

    /** As though [wordId] joined the level's list in an update: not covered by the fill, and the dictionary changed since. */
    private fun joinedLater(wordId: Long) {
        val covered = store.getValue("level_words")!!.split(',').filter { it != wordId.toString() }
        store.setValues(mapOf("level_words" to covered.joinToString(","), "level_fill" to "5:an older dictionary"))
        repo.reset(wordId)
    }

    @Test
    fun `picking a level fills its words and not harder ones`() {
        repo.setReadLevel(5, now)
        assertEquals((101L..109L).toList(), filled())
        assertNull(store.cards("word_id = 110", emptyArray(), "id").firstOrNull())
    }

    @Test
    fun `the catch-up fills only words that joined the level since, once`() {
        repo.setReadLevel(5, now)
        joinedLater(109)
        // A word you reset yourself stays reset.
        repo.reset(105)

        repo.catchUpReadLevel(now + day)
        assertEquals((101L..109L).toList() - 105L, filled())

        // Done once: reset again, it stays reset.
        repo.reset(109)
        val rows = fixture.dump()
        repo.catchUpReadLevel(now + 2 * day)
        assertEquals(rows, fixture.dump())
    }

    @Test
    fun `the fill and its catch-up leave out あ, which is never reviewed`() {
        val fixture = RepositoryFixture(ah = true)
        val repo = fixture.repo
        val store = fixture.store
        val ah = NotReviewed.IDS.first()
        repo.setReadLevel(5, now)
        assertEquals((101L..109L).toList(), store.startedWords().map { it.wordId }.sorted())
        assertNull(store.cards("word_id = $ah", emptyArray(), "id").firstOrNull())
        store.setValues(mapOf("level_fill" to "5:an older dictionary"))
        repo.catchUpReadLevel(now + day)
        assertNull(store.cards("word_id = $ah", emptyArray(), "id").firstOrNull())
    }

    @Test
    fun `with no level picked the catch-up does nothing`() {
        fixture.repo.storyPath()
        val rows = fixture.dump()
        repo.catchUpReadLevel(now)
        assertEquals(rows, fixture.dump())
    }
}
