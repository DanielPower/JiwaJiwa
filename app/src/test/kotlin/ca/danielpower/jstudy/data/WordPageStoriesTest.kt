package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.ui.pieces
import ca.danielpower.jstudy.ui.wordFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word's page draws its heading and its "In your stories" lines by the rules the pane, the cards and the
 * reader use for you (#1324): romaji over the kana you haven't practised, and furigana by what you know.
 */
@RunWith(RobolectricTestRunner::class)
class WordPageStoriesTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun detail(): WordDetail {
        repo.setKanaKnown(KanaKnown.NONE)
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val id = fixture.saved("alpha/one").let { repo.wordsMet().first() }
        return repo.wordDetail(id)!!
    }

    @Test
    fun `the lines come with the reader's own rule for romaji over kana not practised`() {
        val detail = detail()
        val reading = detail.reading
        assertNotNull(reading)
        assertTrue(detail.stories.isNotEmpty())
        assertEquals(repo.kanaState().unread, reading!!.unreadKana)
        assertTrue(reading.unreadKana.isNotEmpty())
        // The reader's furigana rule and the learner's mastery come with it too, for the marked word.
        val use = detail.stories.first()
        val word = use.words[use.marked.first()]
        assertTrue(reading.pieces(word).isNotEmpty())
    }

    @Test
    fun `the heading has romaji over the unpractised kana of the word`() {
        repo.setKanaKnown(KanaKnown.NONE)
        val word = repo.wordDetail(repo.wordsMet().firstOrNull() ?: RepositoryFixture.WORDS.first().id)!!.word
        val spelling = listOf(ca.danielpower.jstudy.core.Ruby(word.kana, null))
        val face = wordFace(spelling, repo.kanaState())
        assertNotNull(face)
        assertTrue(face!!.any { it.second != null })
        // Once every kana is read there's none.
        repo.setKanaKnown(KanaKnown.BOTH)
        assertNull(wordFace(spelling, repo.kanaState()))
    }

    @Test
    fun `a word with no story lines has no reading to draw them`() {
        repo.setKanaKnown(KanaKnown.BOTH)
        assertNull(repo.wordDetail(RepositoryFixture.WORDS.first().id)!!.reading)
    }
}
