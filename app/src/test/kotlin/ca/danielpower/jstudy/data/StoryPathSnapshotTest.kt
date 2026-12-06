package ca.danielpower.jstudy.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The story path, Home, the Grammar list and the lock sheets, for a fixed progress database, as the
 * app built them before #660 read the path without chapter text (`story_path_snapshot.txt`). A change
 * meant to leave what a learner sees alone shouldn't change any of it.
 */
@RunWith(RobolectricTestRunner::class)
class StoryPathSnapshotTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** Everything that's built from the path, as text, with a saved story shown only by what the path reads of it. */
    private fun snapshot(label: String): String = buildString {
        appendLine("== $label")
        appendLine("path ${repo.storyPath()}")
        appendLine("aside ${repo.warmUpsAside()}")
        appendLine("grammar ${repo.grammarRows()}")
        appendLine("met ${repo.wordsMet().sorted()}")
        for (s in repo.storyPath()) for (c in s.chapters) {
            val id = c.chapter.story.id
            appendLine("lock $id ${repo.lockInfo(id)}")
            appendLine("learn $id ${repo.stepToLearn(fixture.saved(id))}")
            appendLine("entry $id ${repo.chapterEntry(fixture.saved(id))}")
            val reading = repo.readStory(fixture.saved(id).id)!!
            appendLine("read $id lessons=${reading.lessons} teaches=${reading.teaches} notes=${reading.notes} clips=${reading.clips}")
        }
        appendLine("home ${repo.dashboard(now)}")
    }.let(::plain)

    /** A saved story as the path reads it, whether it was loaded with its text or without. */
    private fun plain(text: String): String = text
        .replace(Regex("""SavedStory\(id=(\d+), pathId=([^,]+), title=.*?, readAt=([^)]+)\)""")) { m -> "Story(${m.groupValues[1]}, ${m.groupValues[2]}, ${m.groupValues[3]})" }
        .replace(Regex("""StoryRow\(id=(\d+), pathId=([^,]+), readAt=([^)]+)\)""")) { m -> "Story(${m.groupValues[1]}, ${m.groupValues[2]}, ${m.groupValues[3]})" }
        .replace(Regex("""@[0-9a-f]{6,8}\b"""), "@")

    @Test
    fun `the path is what it was before it was read without chapter text`() {
        val actual = buildString {
            append(snapshot("fresh"))
            repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
            append(snapshot("alpha 1 read"))
            repo.saveReaderPlace(ReaderPlace(fixture.saved("alpha/two").id, 1, 3, null))
            repo.learnGrammar(fixture.topic("made"), now + 60_000, fixture.saved("beta/one").id)
            append(snapshot("alpha 2 left part way, made's lesson read"))
            repo.finishChapter(fixture.saved("beta/one"), now + 120_000, emptySet(), emptySet())
            repo.finishChapter(fixture.saved("alpha/two"), now + 180_000, emptySet(), emptySet())
            append(snapshot("beta 1 and alpha 2 read"))
        }
        val expected = javaClass.getResource("/story_path_snapshot.txt")?.readText()
        if (expected != actual) File("build/story_path_snapshot.actual.txt").writeText(actual)
        assertEquals(expected, actual)
    }
}
