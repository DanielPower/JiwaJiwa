package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadRowsTest {
    private fun series(
        id: String,
        chapters: Int = 2,
        read: Int = 0,
        open: Boolean = true,
        atLevel: Boolean = false,
        side: Boolean = false,
        prologue: Boolean = false,
    ): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, side = side, prologue = prologue)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, SavedStory(n.toLong(), c.story.id, c.story.title, "", readAt = if (n < read) 1L else null),
                StepGap(emptyList(), if (open) emptyList() else listOf("te"), 0), null, atLevel = atLevel,
            )
        })
    }

    private val arrival = series("arrival", atLevel = true)
    private val ramen = series("ramen", read = 1)
    private val share = series("share")
    private val stalls = series("stalls", chapters = 1, side = true)
    private val band = series("band", open = false)
    private val later = series("later", open = false)
    private val warmUps = series("warm-ups", prologue = true)
    private val path = listOf(warmUps, arrival, ramen, share, stalls, band, later)

    private fun keys(state: Screen.Stories, atLevel: Boolean = false, comingUp: Boolean = false) =
        readRows(state, atLevel, comingUp).map { it.key }

    @Test
    fun `the list is in the same order as before, the folds closed`() {
        val state = Screen.Stories(path, aside = warmUps, next = ramen.chapters[1], branches = mapOf("stalls" to "After Ramen night 1"))
        assertEquals(
            listOf(
                "title", "progress",
                "label:Next on your path", "lead:ramen",
                "label:Side stories", "side:stalls",
                "label:main", "main:share",
                "at-level",
                "label:Optional", "optional-note", "optional:warm-ups",
                "coming-up",
            ),
            keys(state),
        )
    }

    @Test
    fun `a story branching off the path has its own group, ahead of the side stories`() {
        val state = Screen.Stories(path, aside = warmUps, next = ramen.chapters[1], branches = mapOf("stalls" to "After Ramen night 1", "share" to "After Ramen night 2"))
        assertEquals(
            listOf("label:Next on your path", "lead:ramen", "label:Branching off your path", "branching:share", "label:Side stories", "side:stalls", "at-level"),
            keys(state).drop(2).take(7),
        )
    }

    @Test
    fun `an open fold lists its stories right under it`() {
        val state = Screen.Stories(path)
        val open = keys(state, atLevel = true, comingUp = true)
        assertEquals(listOf("at-level", "at-level:arrival"), open.subList(open.indexOf("at-level"), open.indexOf("at-level") + 2))
        assertEquals(listOf("coming-up", "coming-up:band", "coming-up:later"), open.takeLast(3))
    }

    @Test
    fun `past the limit, chapters with nothing new lead and the path is dimmed`() {
        val state = Screen.Stories(path, pace = Pace(20, 20, 0, 50), nothingNew = listOf(share.chapters[0]))
        val rows = readRows(state, atLevelOpen = true, comingUpOpen = true)
        assertEquals(
            listOf("title", "progress", "pace", "nudge", "label:Nothing new to learn", "nothing-new:share/1", "label:Your path"),
            rows.take(7).map { it.key },
        )
        assert(rows.filterIsInstance<ReadRow.Story>().all { it.dimmed })
    }

    @Test
    fun `no key is used twice, whatever is open (a lazy list crashes on one)`() {
        val states = listOf(
            Screen.Stories(path, aside = warmUps, next = ramen.chapters[1], branches = mapOf("stalls" to "After Ramen night 1", "share" to "After Ramen night 2")),
            Screen.Stories(path, aside = arrival, pace = Pace(3, 20, 0, 50), nothingNewFirst = true, nothingNew = listOf(share.chapters[0], stalls.chapters[0])),
            Screen.Stories(path, pace = Pace(20, 20, 80, 50)),
            Screen.Stories(path, next = arrival.chapters[0]),
        )
        for (state in states) for (a in listOf(false, true)) for (c in listOf(false, true)) {
            val k = keys(state, a, c)
            assertEquals(k.size, k.toSet().size)
        }
    }
}
