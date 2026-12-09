package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.LearnedAs
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.ReadLevel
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
    fun `the catch-up marks known a story word that joined the level since, keeping its reviews`() {
        // 九月 joined N5 (#1216) after a reader at N5 met it in a story and has a card for it.
        repo.setReadLevel(5, now)
        joinedLater(109)
        repo.startWord(109, now)
        repo.answer(store.cards("word_id = 109", emptyArray(), "id").first(), correct = false, now = now)
        val answers = store.logs(109)
        assertEquals(1, answers.size)

        repo.catchUpReadLevel(now + day)
        val word = store.startedWords().single { it.wordId == 109L }
        assertEquals(MasteryRules.fromStability(ReadLevel.stabilityDays(5, 5)!!.toDouble()), word.mastery)
        // Still started by its story, its Wrong answer kept.
        assertEquals(StartSource.STORY, word.source)
        assertEquals(answers, store.logs(109))
    }

    @Test
    fun `the catch-up leaves a suspended story word as it is`() {
        repo.setReadLevel(5, now)
        joinedLater(109)
        repo.startWord(109, now)
        repo.setSuspended(109, true)
        val mastery = store.wordStatuses().getValue(109).mastery

        repo.catchUpReadLevel(now + day)
        assertEquals(mastery, store.wordStatuses().getValue(109).mastery)
    }

    @Test
    fun `a learner who already has a card for an entry now learned as another keeps it, and Home and reviews carry on`() {
        // Pre-release, so no migration (#1362): a card for 一緒 made before it was learned as 一緒に stays an ordinary card.
        val fixture = RepositoryFixture(ah = true)
        val repo = fixture.repo
        val own = LearnedAs.WORDS.keys.first()
        repo.startWord(own, now)
        repo.startWord(101, now)
        assertEquals(setOf(own, 101L), fixture.store.startedWords().map { it.wordId }.toSet())
        repo.dashboard(now + day)
        repo.session(now + day)
        repo.stats(now + day)
        assertEquals(own, repo.wordDetail(own)?.word?.id)
    }

    @Test
    fun `setup promises as many words as Home then says came with the level`() {
        for (level in listOf(5, 4)) {
            // あ is on the N5 list and never filled in, so neither screen counts it (#1220).
            val repo = RepositoryFixture(ah = true).repo
            val promised = repo.levelCounts().filterKeys { it >= level }.values.sum()
            repo.setReadLevel(level, now)
            assertEquals("Plus $promised from your N$level level", repo.dashboard(now).waiting)
        }
    }

    @Test
    fun `the fill and its catch-up leave out あ, which is never reviewed, and the entries learned as another`() {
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
        // 一緒 and the rest would be a second card for one word (#1362).
        for (id in LearnedAs.WORDS.keys) assertNull(store.cards("word_id = $id", emptyArray(), "id").firstOrNull())
    }

    @Test
    fun `with no level picked the catch-up does nothing`() {
        fixture.repo.storyPath()
        val rows = fixture.dump()
        repo.catchUpReadLevel(now)
        assertEquals(rows, fixture.dump())
    }
}
