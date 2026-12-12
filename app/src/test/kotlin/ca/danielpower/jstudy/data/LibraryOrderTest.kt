package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.markSceneWaits
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryKind
import org.junit.Assert.assertEquals
import org.junit.Test
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry

/** Home's order over the stories and the ranked "Nothing new" list, from the path as the app builds it (#707). */
class LibraryOrderTest {
    /** A two-chapter story: its first [read] chapters read; with [fresh], its chapters have a new word. */
    private fun series(id: String, number: Int, library: Boolean = true, core: Boolean = false, read: Int = 0, fresh: Boolean = false, genres: List<String> = emptyList(), set: Boolean = false, from: String? = null, atLevel: Boolean = false, keptDone: Boolean = false): SeriesEntry {
        val stories = (1..2).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(
            id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) },
            kind = if (core) StoryKind.CORE else if (library) StoryKind.LIBRARY else StoryKind.FOUNDATION, genres = genres, from = from, setInFoundation = set,
        )
        val words = if (fresh) listOf(StepWord(number.toLong(), "w")) else emptyList()
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(path, c, StoryRow(number * 10L + n, c.story.id, readAt = if (n < read) 1L + number else null), StepGap(words, emptyList(), 3), null, atLevel = atLevel, keptDone = keptDone)
        })
    }

    @Test
    fun `Home tries the foundation as listed, then the library as ranked for you`() {
        val path = listOf(series("plain", 1, fresh = true), series("arrival", 2, library = false), series("food", 3, fresh = true, genres = listOf("food")), series("share", 4, library = false))
        assertEquals(listOf("arrival", "share", "food", "plain"), suggestOrder(path, setOf("food"), null).map { path[it].series.id })
    }

    @Test
    fun `past the foundation the core comes before any library story, however it's listed or liked`() {
        val path = listOf(
            series("food", 1, fresh = true, genres = listOf("food")),
            series("core", 2, library = false, core = true, fresh = true),
            series("arrival", 3, library = false, read = 2),
        )
        assertEquals(listOf("arrival", "core", "food"), suggestOrder(path, setOf("food"), null).map { path[it].series.id })
    }

    @Test
    fun `Home never tries a story waiting on the scene it carries on from`() {
        // Marked as StoryPathStore marks the path it builds.
        val path = markSceneWaits(listOf(series("arrival", 1, library = false, fresh = true), series("scene", 2, set = true, from = "arrival/2"), series("curry", 3)))
        assertEquals(listOf("arrival", "curry"), suggestOrder(path, emptySet(), null).map { path[it].series.id })
        // Once its scene is read, it's tried like any other.
        val read = markSceneWaits(listOf(series("arrival", 1, library = false, read = 2), path[1], path[2]))
        assertEquals(setOf("arrival", "scene", "curry"), suggestOrder(read, emptySet(), null).map { read[it].series.id }.toSet())
    }

    @Test
    fun `nothing new leads with the story you're reading, then started ones, then liked genres, then the shortest`() {
        val path = listOf(
            series("long", 1),
            series("short", 2),
            series("food", 3, genres = listOf("food")),
            series("started", 4, read = 1),
            series("reading", 5, read = 1),
            series("new", 6, fresh = true),
        )
        val running = mapOf("long" to 900, "short" to 100, "food" to 900, "started" to 900, "reading" to 900)
        val ranked = rankNothingNew(path, setOf("food"), reading = "reading") { running.getValue(it.series.id) }
        assertEquals(listOf("reading/2", "started/2", "food/1", "short/1", "long/1"), ranked.map { it.chapter.story.id })
    }

    @Test
    fun `nothing new leads the library with the story whose from you reached last, then earlier ones, then those ahead`() {
        // Past the foundation the first beginner chapters had led for being the shortest (#1828).
        val path = listOf(
            series("arrival", 1, library = false, read = 2),
            series("village", 2, library = false, read = 2),
            series("next", 3, library = false, fresh = true),
            series("beer", 4, from = "arrival/2"),
            series("end", 5, from = "village/2"),
            series("ahead", 6, from = "next/2"),
            series("loose", 7),
        )
        val running = mapOf("beer" to 50, "end" to 900, "ahead" to 10, "loose" to 20)
        val ranked = rankNothingNew(path, emptySet(), reading = "village") { running.getValue(it.series.id) }
        // Those not reached, or with no `from`, go by length as before.
        assertEquals(listOf("end/1", "beer/1", "ahead/1", "loose/1"), ranked.map { it.chapter.story.id })
    }

    @Test
    fun `a from passed only by your level or by passing it over counts as reached`() {
        val path = listOf(
            series("level", 1, library = false, atLevel = true),
            series("kept", 2, library = false, fresh = true, keptDone = true),
            // Nothing new in any chapter left: Home passes it over, so it's done without a chapter read.
            series("passed", 3, library = false),
            series("ahead", 4, library = false, fresh = true),
            series("from-level", 5, from = "level/2"),
            series("from-kept", 6, from = "kept/2"),
            series("from-passed", 7, from = "passed/2"),
            series("from-ahead", 8, from = "ahead/2"),
        )
        val ranked = rankNothingNew(path, emptySet(), reading = null) { 100 }
        // The passed-over story's own next chapter is the main line's, ahead of the library.
        assertEquals(listOf("passed/1", "from-passed/1", "from-kept/1", "from-level/1", "from-ahead/1"), ranked.map { it.chapter.story.id })
    }

    @Test
    fun `a story waiting on the scene it carries on from is never offered as nothing new`() {
        val path = markSceneWaits(listOf(series("arrival", 1, library = false, fresh = true), series("scene", 2, set = true, from = "arrival/2")))
        assertEquals(emptyList<String>(), rankNothingNew(path, emptySet(), null) { 100 }.map { it.chapter.story.id })
    }
}
