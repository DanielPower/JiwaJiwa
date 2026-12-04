package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    /** [base] with chapters 1 to [locked] waiting on grammar, and [newWord] (by number) bringing a word. */
    private fun branch(base: SeriesEntry, locked: Int = 0, newWord: Int? = null) = base.copy(
        chapters = base.chapters.map { c ->
            when {
                c.chapter.number <= locked -> c.copy(gap = StepGap(emptyList(), listOf("jan"), 0))
                c.chapter.number == newWord -> c.copy(gap = StepGap(listOf(StepWord(1L, "授業")), emptyList(), 3))
                else -> c
            }
        },
    )

    @Test
    fun `a branch with nothing new says which chapter to start on, in one label`() {
        val sora = branch(series("sora", chapters = 8), locked = 3)
        assertEquals("Ch. 4 · Easy read", easyRead(sora, sora.chapters[3]))
    }

    @Test
    fun `a one-chapter branch with nothing new needs no chapter number`() {
        val short = series("short", chapters = 1)
        assertEquals("Easy read · nothing new", easyRead(short, short.chapters[0]))
    }

    @Test
    fun `a branch isn't an easy read when an open chapter has something new, or it's a side story`() {
        val sora = branch(series("sora", chapters = 8), locked = 3, newWord = 6)
        assertNull(easyRead(sora, sora.chapters[3]))
        assertNull(easyRead(stalls, stalls.chapters[0]))
        val locked = branch(series("later", chapters = 2), locked = 2)
        assertNull(easyRead(locked, null))
    }

    /** [base]'s chapters 1 to [upTo] opening with the が lesson taught before [teacher], the first [wordsToo] of them needing words too. */
    private fun opensWithLesson(base: SeriesEntry, upTo: Int, teacher: ChapterEntry, wordsToo: Int = 0): SeriesEntry {
        val ga = GrammarTopic("ga", "が", "Subject", listOf("ga"), "", PathStory("ga", "が", "", emptyList()))
        return base.copy(
            chapters = base.chapters.map { c ->
                val n = c.chapter.number
                if (n > upTo) c else c.copy(
                    gap = StepGap(if (n <= wordsToo) List(5) { StepWord(it.toLong(), "w$it") } else emptyList(), listOf("ga"), 3),
                    missingTopics = listOf(ga to null),
                    opensWith = if (n <= wordsToo) null else teacher,
                )
            },
        )
    }

    @Test
    fun `a branch whose first chapters wait only on a lesson offers it to start at chapter 1, before the easy read`() {
        val which = share.chapters[0]
        val sora = opensWithLesson(series("sora", chapters = 8), upTo = 3, teacher = which)
        assertEquals("Ch. 4 · Easy read", easyRead(sora, sora.chapters[3]))
        assertEquals("Take the が lesson in “share 1” to start at Ch. 1" to which, lessonStart(sora, sora.chapters[3]))
    }

    @Test
    fun `a branch offers no lesson when an earlier chapter also needs words, or nothing before is waiting`() {
        val which = share.chapters[0]
        val words = opensWithLesson(series("sora", chapters = 8), upTo = 3, teacher = which, wordsToo = 2)
        assertNull(lessonStart(words, words.chapters[3]))
        val plain = series("sora", chapters = 8)
        assertNull(lessonStart(plain, plain.chapters[0]))
        // Chapter 1 read already: the lesson only opens 2 and 3, so start there.
        val partWay = opensWithLesson(series("sora", chapters = 8, read = 1), upTo = 3, teacher = which)
        assertEquals("Take the が lesson in “share 1” to start at Ch. 2" to which, lessonStart(partWay, partWay.chapters[3]))
    }
}
