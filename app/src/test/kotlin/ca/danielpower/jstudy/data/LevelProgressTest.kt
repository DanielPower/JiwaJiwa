package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.WordDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What came with the reading level isn't shown as your own doing: the Grammar list names the level, not a
 * chapter you haven't read (#1186), and Home's week doesn't count words a story only showed you (#1187).
 */
@RunWith(RobolectricTestRunner::class)
class LevelProgressTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun row(topic: String) = repo.grammarRows().single { it.topic.id == topic }

    @Test
    fun `a topic that came with the level says so and names no chapter`() {
        repo.setReadLevel(5, now)
        for (topic in listOf("made", "dake")) {
            assertEquals("From your N5 level", row(topic).fromLevel)
            assertNull(row(topic).taughtIn)
        }
    }

    @Test
    fun `a topic learned from its lesson names its chapter once you've read it`() {
        val chapter = fixture.saved("beta/one")
        repo.learnGrammar(fixture.topic("made"), now, chapter.id)
        // Its lesson read, the chapter not: no chapter to name yet.
        assertNull(row("made").taughtIn)
        repo.finishChapter(chapter, now, emptySet(), emptySet())
        assertEquals("beta/one", row("made").taughtIn?.chapter?.story?.id)
        assertNull(row("made").fromLevel)
    }

    @Test
    fun `reading the level's words adds nothing to the week until one is answered`() {
        repo.setReadLevel(5, now)
        val later = now + day
        repo.finishChapter(fixture.saved("alpha/one"), later, emptySet(), emptySet())
        val read = repo.dashboard(later)
        assertEquals(0, read.words.last().seen)
        assertEquals("Plus 9 from your N5 level", read.waiting)

        repo.finishChapter(fixture.saved("alpha/two"), later, setOf(104L), setOf(104L))
        val answered = repo.dashboard(later)
        assertEquals(WordDay(answered.today, 1, 0, 0), answered.words.last())
        assertEquals("Plus 8 from your N5 level", answered.waiting)
    }
}
