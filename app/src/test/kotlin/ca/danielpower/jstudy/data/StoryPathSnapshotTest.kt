package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.StoryRow

/**
 * The story path, Home, the Grammar list and the lock sheets, for a fixed progress database, as the
 * app built them before #660 read the path without chapter text (`story_path_snapshot.txt`). A change
 * meant to leave what a learner sees alone shouldn't change any of it.
 */
@RunWith(RobolectricTestRunner::class)
class StoryPathSnapshotTest {
    private val fixture = RepositoryFixture(extras = true)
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
        val chapters = repo.storyPath().flatMap { it.chapters } + repo.warmUpsAside()?.chapters.orEmpty()
        appendLine("romaji ${repo.firstLines(chapters).mapNotNull { (id, line) -> line.romaji?.let { id to it } }.toMap()}")
        for (word in RepositoryFixture.WORDS) appendLine("word ${word.id} ${repo.wordDetail(word.id)?.stories}")
        for (row in repo.grammarRows()) {
            appendLine("page ${row.topic.id} ${repo.readStory(row.pageId)}")
            // まで met but Beta 1 unread, the row names no chapter (#1186); its page before it is still recorded.
            (row.taughtIn ?: fixture.entry("beta/one").takeIf { row.seen && row.topic.id == "made" })?.let { appendLine("page ${row.topic.id} before ${it.chapter.story.id} ${repo.readStory(row.pageId, before = it.story.id)}") }
        }
        for (id in listOf("warm/one", "warm/two", "alpha/one", "alpha/two", "beta/one", "beta/two", "beta/three")) {
            val saved = fixture.saved(id)
            appendLine("kana $id warmUp=${repo.isWarmUp(saved)} ${repo.warmUpKana(saved, System.currentTimeMillis())}")
        }
        for (c in chapters) {
            val id = c.chapter.story.id
            appendLine("lock $id ${repo.lockInfo(id)}")
            appendLine("learn $id ${repo.stepToLearn(fixture.saved(id))}")
            appendLine("entry $id ${repo.chapterEntry(fixture.saved(id))}")
            val reading = repo.readStory(fixture.saved(id).id)!!
            appendLine("read $id lessons=${reading.lessons} teaches=${reading.teaches} notes=${reading.notes} clips=${reading.clips}")
        }
        appendLine("home ${repo.dashboard(now)}")
    }.let(::plain)

    /**
     * A saved story as the path reads it, whether it was loaded with its text or without, and the bundled
     * stories and topics by id alone: they're the fixture's, and a field added to them changes nothing here.
     */
    private fun plain(text: String): String = byId(text)
        .replace(Regex("""SavedStory\(id=(\d+), pathId=([^,]+), title=.*?, readAt=([^)]+)\)""")) { m -> "Story(${m.groupValues[1]}, ${m.groupValues[2]}, ${m.groupValues[3]})" }
        .replace(Regex("""StoryRow\(id=(\d+), pathId=([^,]+), readAt=([^)]+)\)""")) { m -> "Story(${m.groupValues[1]}, ${m.groupValues[2]}, ${m.groupValues[3]})" }
        .replace(Regex("""@[0-9a-f]{6,8}\b"""), "@")

    /** [text] with each catalog object (a story, chapter, page or topic) cut down to its id. */
    private fun byId(text: String): String {
        val names = listOf("PathSeries(id=", "Chapter(story=PathStory(id=", "PathStory(id=", "GrammarTopic(id=")
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val name = names.firstOrNull { text.startsWith(it, i) }
            if (name == null) {
                out.append(text[i++])
                continue
            }
            val idEnd = text.indexOf(',', i + name.length)
            out.append(name.substringBefore('(')).append('(').append(text, i + name.length, idEnd).append(')')
            // Past the parenthesis that closes this object.
            var depth = 0
            var j = i + name.substringBefore('(').length
            do {
                when (text[j]) { '(' -> depth++; ')' -> depth-- }
                j++
            } while (depth > 0)
            i = j
        }
        return out.toString()
    }

    @Test
    fun `the path is what it was before it was read without chapter text`() {
        val actual = buildString {
            append(snapshot("fresh"))
            repo.setKanaKnown(KanaKnown.NONE)
            append(snapshot("fresh, reads neither kana"))
            repo.finishChapter(fixture.saved("warm/one"), now - 60_000, emptySet(), emptySet())
            append(snapshot("first warm-up read"))
            repo.setKanaKnown(KanaKnown.BOTH)
            repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
            append(snapshot("alpha 1 read"))
            repo.saveReaderPlace(ReaderPlace(fixture.saved("alpha/two").id, 1, 3, null))
            repo.learnGrammar(fixture.topic("made"), now + 60_000, fixture.saved("beta/one").id)
            append(snapshot("alpha 2 left part way, made's lesson read"))
            repo.finishChapter(fixture.saved("beta/one"), now + 120_000, emptySet(), emptySet())
            repo.finishChapter(fixture.saved("alpha/two"), now + 180_000, emptySet(), emptySet())
            append(snapshot("beta 1 and alpha 2 read"))
            repo.setKanaKnown(KanaKnown.NONE)
            append(snapshot("reads neither kana"))
        }
        val expected = javaClass.getResource("/story_path_snapshot.txt")?.readText()
        if (expected != actual) File("build/story_path_snapshot.actual.txt").writeText(actual)
        assertEquals(expected, actual)
    }
}
