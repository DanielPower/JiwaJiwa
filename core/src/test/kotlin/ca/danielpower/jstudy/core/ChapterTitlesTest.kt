package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * No two chapters share a title (#1747): splits make many new parts, and two chapters called "Alex's secret" read
 * as one on Home, the Read tab and an end page. A repeat with a foundation or core chapter fails; one between
 * library stories only is printed, as those are read apart and renaming them is a call for whoever writes them.
 */
class ChapterTitlesTest {
    private val path = StoryPath.parse(StorySource.pathJson(File("..")))

    @Test
    fun `no two chapter titles repeat, ignoring case`() {
        // A chapter listed inside another story is one chapter, so count each id once.
        val chapters = path.chapters.distinctBy { it.second.story.id }
        val repeats = chapters.groupBy { it.second.story.title.trim().lowercase() }.values.filter { it.size > 1 }
        val (library, rest) = repeats.partition { group -> group.all { it.first.kind == StoryKind.LIBRARY } }
        fun List<Pair<PathSeries, Chapter>>.line() =
            "\"${first().second.story.title}\": " + joinToString { it.second.story.id }
        if (library.isNotEmpty()) println("Library chapter titles that repeat:\n" + library.joinToString("\n") { "  " + it.line() })
        assertTrue(rest.isEmpty(), "Chapter titles that repeat:\n" + rest.joinToString("\n") { "  " + it.line() })
    }
}
