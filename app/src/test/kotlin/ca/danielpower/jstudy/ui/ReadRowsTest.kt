package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.BranchPoint
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.StoryRow
import ca.danielpower.jstudy.data.SeriesEntry
import ca.danielpower.jstudy.data.followNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadRowsTest {
    private fun series(
        id: String,
        chapters: Int = 2,
        read: Int = 0,
        open: Boolean = true,
        atLevel: Boolean = false,
        library: Boolean = false,
        setInFoundation: Boolean = library,
        prologue: Boolean = false,
    ): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue, kind = if (library) StoryKind.LIBRARY else if (prologue) StoryKind.PROLOGUE else StoryKind.FOUNDATION, setInFoundation = setInFoundation)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, StoryRow(n.toLong(), c.story.id, readAt = if (n < read) 1L else null),
                StepGap(emptyList(), if (open) emptyList() else listOf("te", "ni"), 0), null, atLevel = atLevel,
            )
        })
    }

    private val arrival = series("arrival", atLevel = true)
    private val ramen = series("ramen", read = 1)
    private val share = series("share")
    private val stalls = series("stalls", chapters = 1, library = true)
    private val band = series("band", open = false)
    private val later = series("later", open = false)
    private val warmUps = series("warm-ups", prologue = true)
    private val path = listOf(warmUps, arrival, ramen, share, stalls, band, later)

    private fun keys(state: Screen.Stories, atLevel: Boolean = false, comingUp: Boolean = false, more: Boolean = false) =
        readRows(state, atLevel, comingUp, more).map { it.key }

    /** [count] branching stories, b01 up, each branching off a later chapter than the one before; the first [started] have a chapter read. */
    private fun branching(count: Int, started: Int = 0): Screen.Stories {
        val stories = (1..count).map { series("b%02d".format(it), read = if (it <= started) 1 else 0) }
        val points = stories.mapIndexed { i, s -> s.series.id to point(i) }.toMap()
        return Screen.Stories(stories, branches = points.mapValues { it.value.label }, branchPoints = points)
    }

    private fun point(at: Int, read: Boolean = true) = BranchPoint(at, read, "After $at", "After $at")

    /** [base]'s next chapter bringing [words] new words. */
    private fun withWords(base: SeriesEntry, words: Int) =
        base.copy(chapters = base.chapters.map { it.copy(gap = StepGap(List(words) { w -> StepWord(w.toLong(), "w$w") }, emptyList(), 9)) })

    /** [base] with chapter 1 read at [at]. */
    private fun readAt(base: SeriesEntry, at: Long) =
        base.copy(chapters = base.chapters.mapIndexed { i, c -> if (i == 0) c.copy(story = c.story.copy(readAt = at)) else c })

    @Test
    fun `the list is in the same order as before, the folds closed`() {
        val state = Screen.Stories(path, aside = warmUps, next = ramen.chapters[1], branches = mapOf("stalls" to "After Ramen night 1"))
        assertEquals(
            listOf(
                "title", "progress",
                "label:Next on your path", "lead:ramen", "main:share",
                "label:Side stories", "side:stalls",
                "at-level",
                "label:Optional", "optional-note", "optional:warm-ups",
                "coming-up",
            ),
            keys(state),
        )
    }

    @Test
    fun `with nothing read, there's no path bar or new-word meter above the first story (#605)`() {
        val fresh = Screen.Stories(listOf(warmUps, share), pace = Pace(0, 20, 0, 50), next = warmUps.chapters[0])
        assertEquals(listOf("title", "label:Next on your path", "lead:warm-ups", "main:share"), keys(fresh))
        // A reading level or an import can leave reviews waiting before any chapter: the nudge still says so.
        assertEquals(listOf("title", "nudge"), keys(fresh.copy(pace = Pace(0, 20, 80, 50))).take(2))
    }

    @Test
    fun `any chapter read brings the path bar and meter back, a kana warm-up too (#605)`() {
        for (read in listOf(series("warm-ups", read = 1, prologue = true), series("arrival", read = 1, atLevel = true))) {
            val state = Screen.Stories(listOf(read, share), pace = Pace(0, 20, 0, 50))
            assertEquals(listOf("title", "progress", "pace"), keys(state).take(3))
        }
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
    fun `other open main-line stories sit with the next chapter, above the branches, finished ones below`() {
        val done = series("done", read = 2)
        val branch = series("sora")
        val job = series("job")
        val state = Screen.Stories(
            listOf(done, ramen, branch, share, stalls, job), next = ramen.chapters[1], branches = mapOf("sora" to "After 0", "stalls" to "After 1"),
        )
        assertEquals(
            listOf(
                "label:Next on your path", "lead:ramen", "main:share", "main:job",
                "label:Branching off your path", "branching:sora",
                "label:Side stories", "side:stalls",
                "label:main", "main:done",
            ),
            keys(state).drop(2),
        )
        assertEquals("Also open", readRows(state, false, false).filterIsInstance<ReadRow.Label>().single { it.key == "label:main" }.text)
    }

    @Test
    fun `a started branch stays first among the branches while a main-line story leads`() {
        val early = series("early", read = 1)
        val late = series("late")
        val points = mapOf("early" to point(0), "late" to point(5))
        val state = Screen.Stories(listOf(ramen, share, late, early), next = ramen.chapters[1], branches = points.mapValues { it.value.label }, branchPoints = points)
        assertEquals(
            listOf("label:Next on your path", "lead:ramen", "main:share", "label:Branching off your path", "branching:early", "branching:late"),
            keys(state).drop(2),
        )
    }

    @Test
    fun `with a branch leading, the open main-line stories still come before the other branches`() {
        val sora = series("sora", read = 1)
        val other = series("other")
        val state = Screen.Stories(listOf(share, sora, other), next = sora.chapters[1], branches = mapOf("sora" to "After 0", "other" to "After 1"))
        assertEquals(listOf("label:Next on your path", "lead:sora", "main:share", "label:Branching off your path", "branching:other"), keys(state).drop(2))
    }

    @Test
    fun `past the limit, open main-line stories come first on your path, finished ones last`() {
        val done = series("done", read = 2)
        val sora = series("sora")
        val state = Screen.Stories(listOf(done, sora, share), pace = Pace(20, 20, 0, 50), branches = mapOf("sora" to "After 0"))
        assertEquals(listOf("path:share", "path:sora", "path:done"), keys(state).filter { it.startsWith("path:") })
    }

    @Test
    fun `branches go started first, then the latest branch point, fewer new words breaking a tie, finished last`() {
        val older = readAt(series("older"), 10)
        val newer = readAt(series("newer"), 20)
        // Left part way, with nothing read yet: still the one to carry on with.
        val partWay = series("part-way").let { s -> s.copy(chapters = s.chapters.map { it.copy(story = it.story.copy(id = 90L + it.chapter.number)) }) }
        val early = series("early")
        val late = series("late")
        val few = withWords(series("few"), 1)
        val many = withWords(series("many"), 5)
        val done = series("done", read = 2)
        val doneLater = series("done-later", read = 2)
        val points = mapOf(
            "older" to point(9), "newer" to point(1), "part-way" to point(0), "early" to point(2), "late" to point(8),
            "few" to point(5), "many" to point(5), "done" to point(3), "done-later" to point(7),
        )
        val order = branchOrder(listOf(done, many, early, older, few, doneLater, newer, late, partWay), points, ReaderPlace(91, 0, 2, null))
        assertEquals(
            listOf("part-way", "newer", "older", "late", "few", "many", "early", "done-later", "done"),
            order.map { it.series.id },
        )
    }

    @Test
    fun `a branch whose branch point you haven't read comes after those you have, nearest first`() {
        val points = mapOf("far" to point(9, read = false), "near" to point(6, read = false), "old" to point(1), "recent" to point(4))
        val stories = listOf("far", "old", "near", "recent", "none").map { series(it) }
        // One with no branch point counts as read, before every other.
        assertEquals(listOf("recent", "old", "none", "near", "far"), branchOrder(stories, points, null).map { it.series.id })
    }

    @Test
    fun `three branches show before the fold, every started one, and at least one not started`() {
        fun shown(started: Int) = keys(branching(16, started)).filter { it.startsWith("branching:") }
        assertEquals(listOf("branching:b16", "branching:b15", "branching:b14"), shown(0))
        assertEquals(listOf("branching:b01", "branching:b02", "branching:b16"), shown(2))
        assertEquals(listOf("branching:b01", "branching:b02", "branching:b03", "branching:b04", "branching:b16"), shown(4))
    }

    @Test
    fun `the fold lists the rest only when open, and is absent with three branches or fewer`() {
        val closed = readRows(branching(5), false, false)
        assertEquals(ReadRow.BranchFold(2, false), closed.filterIsInstance<ReadRow.BranchFold>().single())
        assertEquals(emptyList<String>(), closed.map { it.key }.filter { it.startsWith("branch:") })
        val open = keys(branching(5), more = true)
        assertEquals(listOf("branch-fold", "branch:b02", "branch:b01"), open.takeLast(3))
        assert("branch-fold" !in keys(branching(3), more = true))
    }

    @Test
    fun `with every branch finished, they're all under the fold`() {
        val done = (1..2).map { series("b$it", read = 2) }
        val state = Screen.Stories(done, branches = done.associate { it.series.id to "After 0" })
        val keys = keys(state, more = true)
        assertEquals(emptyList<String>(), keys.filter { it.startsWith("branching:") })
        assertEquals(listOf("branch:b1", "branch:b2"), keys.filter { it.startsWith("branch:") })
        assertEquals("Branches you've read · 2", readRows(state, false, false).filterIsInstance<ReadRow.BranchFold>().single().label)
        // With any left to read, one shows and the rest are "more".
        assertEquals("More branches · 2", readRows(branching(5), false, false).filterIsInstance<ReadRow.BranchFold>().single().label)
    }

    @Test
    fun `a folded branch numbers the chapter open next when it isn't the first`() {
        assertEquals("Easy read", branchStatus(series("sora", chapters = 8)))
        assertEquals("Ch. 4 · Easy read", branchStatus(branch(series("sora", chapters = 8), locked = 3)))
        assertEquals("1 new word", branchStatus(branch(series("sora", chapters = 8), newWord = 1)))
        assertEquals("Ch. 2 · 1 new word", branchStatus(branch(series("sora", chapters = 8, read = 1), newWord = 2)))
        // Something new further on, so the open one isn't called an easy read.
        assertEquals("Nothing new", branchStatus(branch(series("sora", chapters = 8), newWord = 3)))
        assertEquals("Easy read", branchStatus(series("short", chapters = 1)))
        assertEquals("Read again", branchStatus(series("done", read = 2)))
        assertEquals("More opens up as you learn", branchStatus(branch(series("later"), locked = 2)))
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
            branching(16),
        )
        for (state in states) for (a in listOf(false, true)) for (c in listOf(false, true)) {
            val k = keys(state, a, c, more = true)
            assertEquals(k.size, k.toSet().size)
        }
    }

    @Test
    fun `an open main-line story says what it follows, unless that's read or at your level`() {
        fun after(base: SeriesEntry, id: String) = base.series.copy(after = listOf(id)).let { s -> SeriesEntry(s, base.chapters.map { it.copy(series = s) }) }
        fun notes(vararg stories: SeriesEntry) = StoryCatalog(stories.map { it.series }, emptyList()).followNotes(stories.toList())
        val next = after(series("next"), "first")
        assertEquals(mapOf("next" to "Follows first · not read yet"), notes(series("first"), next))
        assertEquals(emptyMap<String, String>(), notes(series("first", read = 2), next))
        assertEquals(emptyMap<String, String>(), notes(series("first", atLevel = true), next))
        // Nothing open to read in it: locked, or finished.
        assertEquals(emptyMap<String, String>(), notes(series("first"), after(series("next", open = false), "first")))
        assertEquals(emptyMap<String, String>(), notes(series("first"), after(series("next", read = 2), "first")))
        // A chapter moved in behind you doesn't make a story you passed unread.
        val grown = series("first", read = 1).let { s -> s.copy(chapters = s.chapters.map { it.copy(movedIn = !it.read) }) }
        assertEquals(emptyMap<String, String>(), notes(grown, next))
    }

    /** [base] with chapters 1 to [locked] waiting on grammar, and [newWord] (by number) bringing a word. */
    private fun branch(base: SeriesEntry, locked: Int = 0, newWord: Int? = null) = base.copy(
        chapters = base.chapters.map { c ->
            when {
                c.chapter.number <= locked -> c.copy(gap = StepGap(emptyList(), listOf("jan", "ga"), 0))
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
    fun `a side story is a library story set in the foundation with no new words left for you (#705)`() {
        assertTrue(sideStory(stalls))
        // New words for this learner: a branch like any other.
        assertFalse(sideStory(withWords(stalls, 1)))
        // Not set in the foundation, or not a library story: never.
        assertFalse(sideStory(series("fox", chapters = 1, library = true, setInFoundation = false)))
        assertFalse(sideStory(share))
        val state = Screen.Stories(listOf(ramen, withWords(stalls, 1)), next = ramen.chapters[1], branches = mapOf("stalls" to "After 1"))
        assertEquals(listOf("label:Branching off your path", "branching:stalls"), keys(state).drop(4))
    }

    @Test
    fun `a one-chapter branch with nothing new needs no chapter number`() {
        val short = series("short", chapters = 1)
        assertEquals("Easy read · nothing new", easyRead(short, short.chapters[0]))
    }

    @Test
    fun `a branch isn't an easy read when an open chapter has something new`() {
        val sora = branch(series("sora", chapters = 8), locked = 3, newWord = 6)
        assertNull(easyRead(sora, sora.chapters[3]))
        // A library story is one like any other, as side stories weren't before #705.
        assertEquals("Easy read · nothing new", easyRead(stalls, stalls.chapters[0]))
        val locked = branch(series("later", chapters = 2), locked = 2)
        assertNull(easyRead(locked, null))
    }
}
