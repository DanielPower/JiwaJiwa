package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A story's text file that's broken or can't be read (#710): its chapters still open from read/, without the text. */
@RunWith(RobolectricTestRunner::class)
class ChapterTextsTest {
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L

    private fun opensWithoutText(fixture: RepositoryFixture) {
        val repo = fixture.repo
        // Home and the path still build, though the warm-ups' kana can't be looked for.
        repo.dashboard(now)
        assertTrue(fixture.entry("alpha/one").ready)

        val reading = repo.readStory(fixture.saved("alpha/one").id)!!
        assertEquals(listOf(101L, 102L, 103L), reading.paragraphs.flatten().mapNotNull { it.wordId })
        assertEquals(emptyList<String>(), reading.story.translations)
        // Alpha 1 is ユキ's line, but who says it is in the text.
        assertTrue(reading.speakers.all { it == null })
        // The other stories' text is still read.
        assertEquals(fixture.bundledBody("beta/one"), fixture.saved("beta/one").body)
    }

    @Test
    fun `a broken text file leaves its chapters with their words and no text`() {
        opensWithoutText(RepositoryFixture(extras = true, texts = mapOf("alpha.json" to "{\"alpha/one\": {\"body\": ", "warm.json" to "[]")))
    }

    @Test
    fun `a text file that can't be read leaves its chapters with their words and no text`() {
        opensWithoutText(RepositoryFixture(extras = true, unreadable = setOf("alpha.json", "warm.json")))
    }
}
