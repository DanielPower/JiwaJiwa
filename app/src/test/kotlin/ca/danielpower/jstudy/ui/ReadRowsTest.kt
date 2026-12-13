package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.markSceneWaits
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.followNotes
import ca.danielpower.jstudy.core.sceneWaits
import ca.danielpower.jstudy.data.libraryOrder
import ca.danielpower.jstudy.data.KanaDayStop
import ca.danielpower.jstudy.data.WarmUpsDone
import ca.danielpower.jstudy.data.passedChapters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import ca.danielpower.jstudy.core.branchStatus
import ca.danielpower.jstudy.core.easyRead
import ca.danielpower.jstudy.core.progressStories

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
        genres: List<String> = if (library) listOf("food") else emptyList(),
        early: Boolean = false,
        from: String? = null,
        readAt: Long = 1L,
        learn: Boolean = false,
        core: Boolean = false,
    ): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(
            id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue,
            kind = if (library) StoryKind.LIBRARY else if (prologue) StoryKind.PROLOGUE else if (core) StoryKind.CORE else StoryKind.FOUNDATION,
            from = from, genres = genres, level = "N4", earlyTier = early, setInFoundation = setInFoundation,
        )
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, StoryRow(n.toLong(), c.story.id, readAt = if (n < read) readAt else null),
                StepGap(
                    if (learn && n >= read) listOf(StepWord(1L, "新")) else emptyList(), if (open) emptyList() else listOf("te", "ni"), if (learn) 1 else 0,
                ), null, atLevel = atLevel,
            )
        })
    }

    @Test
    fun `at the warm-ups' stop the tab leads with it, over a next warm-up it doesn't push (#1777)`() {
        val warm = series("warm-ups", chapters = 5, read = 3, prologue = true)
        val stop = KanaDayStop(WarmUpsDone(warm.chapters[3], 15), null)
        val rows = readRows(Screen.Stories(listOf(warm, share), pace = Pace(0, 20, 0, 20), next = warm.chapters[3], warmUpStop = stop), false, false)
        val keys = rows.map { it.key }
        assertTrue(keys.indexOf("warm-up-stop") < keys.indexOf("lead:warm-ups"))
        val stories = rows.filterIsInstance<ReadRow.Story>()
        assertTrue(stories.all { it.dimmed && !it.lead })
        assertEquals(listOf("warm-ups", "share"), stories.map { it.entry.series.id })
    }

    private val arrival = series("arrival", atLevel = true)
    private val ramen = series("ramen", read = 1)
    private val share = series("share")
    private val stalls = series("stalls", chapters = 1, library = true)
    private val band = series("band", open = false)
    private val later = series("later", open = false)
    private val warmUps = series("warm-ups", prologue = true)
    private val path = listOf(warmUps, arrival, ramen, share, stalls, band, later)
    private val genres = listOf(Genre("food", "Food"), Genre("mystery", "Mystery"))

    private fun keys(state: Screen.Stories, atLevel: Boolean = false, comingUp: Boolean = false, view: LibraryView = LibraryView()) =
        readRows(state, atLevel, comingUp, view).map { it.key }

    /**
     * [count] library stories, l01 up, the first [started] with a chapter read; with the path behind you when [past].
     * Each has four chapters, so none is a short read, unless [short] says it is (two chapters).
     */
    private fun shelf(count: Int, started: Int = 0, past: Boolean = false, short: (Int) -> Boolean = { false }, genre: (Int) -> String = { "food" }): Screen.Stories {
        val stories = (1..count).map {
            series("l%02d".format(it), chapters = if (short(it)) 2 else 4, read = if (it <= started) 1 else 0, library = true, genres = listOf(genre(it)))
        }
        return Screen.Stories(listOf(series("share", read = if (past) 2 else 0, learn = true)) + stories, genres = genres)
    }

    @Test
    fun `the path leads, the library follows it, then what's at your level, optional and locked`() {
        val state = Screen.Stories(path, aside = warmUps, next = ramen.chapters[1])
        assertEquals(
            listOf(
                "title", "progress",
                "label:Next on your path", "lead:ramen", "label:Also open", "main:share",
                "label:Library", "library:stalls",
                "at-level",
                "label:Optional", "optional-note", "optional:warm-ups",
                "coming-up",
            ),
            keys(state),
        )
    }

    @Test
    fun `with nothing read, there's no path bar or new-word meter above the first story (#605)`() {
        val fresh = Screen.Stories(listOf(warmUps, share), pace = Pace(0, 20, 0, 20), next = warmUps.chapters[0])
        assertEquals(listOf("title", "label:Next on your path", "lead:warm-ups", "main:share"), keys(fresh))
        // A reading level or an import can leave reviews waiting before any chapter. Reading comes first (#1412): they
        // don't nudge before the day's first chapter, and once one is read they do.
        assertEquals(listOf("title", "label:Next on your path"), keys(fresh.copy(pace = Pace(0, 20, 80, 20))).take(2))
        assertEquals(listOf("title", "nudge"), keys(fresh.copy(pace = Pace(0, 20, 80, 20, readToday = true))).take(2))
    }

    @Test
    fun `at the day's stop short of the limit, the nudge leads with the stop's reason as Home gives it (#1741)`() {
        // 17 of about 20 new words today, and the chapter you're on adds 5: the finish page and Home say Good for today.
        val pace = Pace(17, 20, 0, 20, readToday = true)
        val stop = pace.today(5)
        assertTrue(stop.stopped && pace.newToday < pace.limit)
        val state = Screen.Stories(path, pace = pace, stop = stop, nothingNew = listOf(share.chapters[0]))
        assertEquals(listOf("title", "progress", "pace", "nudge", "label:Easy reads", "nothing-new:share/1"), keys(state).take(6))
        val nudge = readRows(state, false, false).filterIsInstance<ReadRow.Nudge>().single()
        assertEquals("17 new words is enough for one day", nudge.stop?.title)
        assertEquals(
            "The next chapter would take you past about 20 new words today. They'll stick better after a night's sleep.",
            nudge.stop?.nudgeLine,
        )
        // The finish page's line opens with the same words.
        assertTrue(stop.line!!.startsWith("17 new words is enough for one day."))
    }

    @Test
    fun `at the day's-time stop, the nudge says a full day's study, as Home does (#1741)`() {
        // 4 new words today, 21 minutes of a 20-minute day studied with a chapter read.
        val pace = Pace(4, 20, 0, 20, minutesToday = 21.0, readToday = true)
        val stop = pace.today(3)
        val state = Screen.Stories(path, pace = pace, stop = stop, nothingNew = listOf(share.chapters[0]))
        assertEquals("nudge", keys(state)[3])
        val nudge = readRows(state, false, false).filterIsInstance<ReadRow.Nudge>().single()
        assertEquals("A full day's study", nudge.stop?.title)
        // The meter over it says what the day gave, from the same stop (#1753).
        val meter = readRows(state, false, false).filterIsInstance<ReadRow.PaceMeter>().single()
        assertEquals("4 new words today", meter.pace.todayLine)
        assertEquals("The next chapter will keep for tomorrow.", nudge.stop?.nudgeLine)
    }

    private fun fullDay(vararg short: ChapterEntry, all: List<ChapterEntry>): Screen.Stories {
        val pace = Pace(4, 20, 0, 20, minutesToday = 21.0, readToday = true)
        return Screen.Stories(path, pace = pace, stop = pace.today(3), nothingNew = all, shortReads = short.map { it.chapter.story.id }.toSet())
    }

    @Test
    fun `past the day's time, the short easy reads lead and the longer follow in full (#1929)`() {
        val long1 = series("long1", chapters = 1).chapters[0]
        val short1 = series("short1", chapters = 1).chapters[0]
        val long2 = series("long2", chapters = 1).chapters[0]
        val keys = readRows(fullDay(short1, all = listOf(long1, short1, long2)), false, false).map { it.key }.filter { it.startsWith("nothing-new") || it.startsWith("label:") || it == "nudge" }
        assertEquals(
            listOf("nudge", "label:Easy reads", "nothing-new:short1/1", "label:Longer easy reads", "nothing-new:long1/1", "nothing-new:long2/1"),
            keys.take(6),
        )
    }

    @Test
    fun `past the day's time with only long easy reads, the nudge leads and the list follows as before (#1929)`() {
        val a = series("a", chapters = 1).chapters[0]
        val b = series("b", chapters = 1).chapters[0]
        val keys = readRows(fullDay(all = listOf(a, b)), false, false).map { it.key }
        assertEquals(listOf("nudge", "label:Easy reads", "nothing-new:a/1", "nothing-new:b/1"), keys.subList(keys.indexOf("nudge"), keys.indexOf("nudge") + 4))
        assertTrue("label:Longer easy reads" !in keys)
    }

    @Test
    fun `before the day's time, the easy reads keep their order even with short ones marked (#1929)`() {
        val a = series("a", chapters = 1).chapters[0]
        val b = series("b", chapters = 1).chapters[0]
        val pace = Pace(5, 20, 0, 20, readToday = true)
        val state = Screen.Stories(path, pace = pace, stop = pace.today(5), nothingNew = listOf(a, b), shortReads = setOf("b/1"))
        val keys = readRows(state, false, false).map { it.key }
        assertEquals(listOf("nothing-new:a/1", "nothing-new:b/1"), keys.filter { it.startsWith("nothing-new") })
    }

    @Test
    fun `with no stop, there's no nudge, even at the day's new words (#1741)`() {
        // At 20 of 20 with an easy read next, Home and the finish page carry on, so the Read tab does too.
        val state = Screen.Stories(path, pace = Pace(20, 20, 0, 20, readToday = true), nothingNew = listOf(share.chapters[0]))
        assertTrue("nudge" !in keys(state))
        assertTrue("label:Easy reads" !in keys(state))
        // An ordinary day short of the limit neither.
        assertTrue("nudge" !in keys(state.copy(pace = Pace(5, 20, 0, 20, readToday = true))))
    }

    @Test
    fun `the nudge counts the cards the sitting takes, as Home, the finish page and the Review tab do (#1762)`() {
        // The first day back, after its chapter: 53 due and the 3 words just read still in their learning steps.
        val back = Pace(newToday = 3, limit = 20, reviewsDue = 53, dayMinutes = 20, readToday = true, reviewsAhead = 3)
        assertEquals(56, back.sittingCards)
        assertEquals("56 reviews waiting", backlogNudge(back, overdue = true).first)
        assertEquals("56 reviews due today", backlogNudge(back, overdue = false).first)
        // Home's card and the finish page's Review button give the same number.
        assertEquals("56 cards", back.reviewsLabel)
        // With none due there's no sitting, so the cards ahead count nothing, as everywhere else.
        assertEquals(0, back.copy(reviewsDue = 0).sittingCards)
    }

    @Test
    fun `the nudge says to catch up only when reviews are overdue, else keep reading is fine (#1697)`() {
        val today = backlogNudge(42, overdue = false)
        assertEquals("42 reviews due today", today.first)
        assertEquals("Review them now, or keep reading and come back to them later today.", today.second)
        val late = backlogNudge(42, overdue = true)
        assertEquals("42 reviews waiting", late.first)
        assertTrue(late.second.startsWith("Catch up before adding more"))
        assertEquals("1 review due today", backlogNudge(1, overdue = false).first)
        val state = Screen.Stories(listOf(share), pace = Pace(0, 20, 80, 20, readToday = true))
        fun nudge(s: Screen.Stories) = readRows(s, false, false).filterIsInstance<ReadRow.Nudge>().single()
        assertFalse(nudge(state).overdue)
        assertTrue(nudge(state.copy(overdue = true)).overdue)
    }

    @Test
    fun `an easy read that's a whole story is headed by the story's title (#1702)`() {
        // The helper titles a chapter "wait 1", its story "wait".
        assertEquals("wait", easyReadTitle(series("wait", chapters = 1, library = true).chapters[0]))
        assertEquals("rush 2", easyReadTitle(series("rush", library = true).chapters[1]))
    }

    @Test
    fun `any chapter read brings the path bar and meter back, a kana warm-up too (#605)`() {
        for (read in listOf(series("warm-ups", read = 1, prologue = true), series("arrival", read = 1, atLevel = true))) {
            val state = Screen.Stories(listOf(read, share), pace = Pace(0, 20, 0, 20))
            assertEquals(listOf("title", "progress", "pace"), keys(state).take(3))
        }
    }

    @Test
    fun `with only warm-ups read, the meter says words start with the first story, until a chapter is read (#1863)`() {
        fun meter(vararg path: SeriesEntry) =
            readRows(Screen.Stories(path.toList(), pace = Pace(0, 20, 0, 20)), false, false).filterIsInstance<ReadRow.PaceMeter>().single()
        assertTrue(meter(series("warm-ups", read = 1, prologue = true), share).noWords)
        assertFalse(meter(series("warm-ups", read = 1, prologue = true), series("arrival", read = 1), share).noWords)
    }

    @Test
    fun `there's no branching or side stories heading, they're all the library, after the path's open stories`() {
        val sora = series("sora", library = true)
        val done = series("done", read = 2)
        val job = series("job")
        val state = Screen.Stories(listOf(done, ramen, sora, share, stalls, job), next = ramen.chapters[1], genres = genres)
        assertEquals(
            listOf(
                "label:Next on your path", "lead:ramen", "label:Also open", "main:share", "main:job",
                // The newest first, when nothing else tells them apart.
                "label:Library", "picks", "library:stalls", "library:sora",
                // A finished path story is under the library's Read, with the finished library stories.
                "fold:READ",
            ),
            keys(state).drop(2),
        )
        val labels = readRows(state, false, false).filterIsInstance<ReadRow.Label>().map { it.text }
        assertEquals(listOf("Next on your path", "Also open", "Library"), labels)
    }

    @Test
    fun `a library story that leads is named under Library too while it's the only one there (#1437)`() {
        val rush = series("rush", chapters = 1, library = true)
        val state = Screen.Stories(listOf(series("arrival", read = 2), share, rush), next = rush.chapters[0], genres = genres)
        assertEquals(
            listOf("label:Next on your path", "lead:rush", "main:share", "label:Library", "picks", "above:rush", "fold:READ"),
            keys(state).drop(2),
        )
        // With nothing else in the library at all, it still has its section, and doesn't say nothing's open.
        val alone = Screen.Stories(listOf(share, rush), next = rush.chapters[0], genres = genres)
        assertEquals(listOf("label:Library", "picks", "above:rush"), keys(alone).takeLast(3))
        // The first time, under the question the library's door asks.
        assertEquals(listOf("label:Library", "genre-ask", "above:rush"), keys(alone.copy(askGenres = true)).takeLast(3))
    }

    @Test
    fun `with another library story to show, the one that leads isn't listed twice (#1437)`() {
        val rush = series("rush", chapters = 1, library = true)
        val state = Screen.Stories(listOf(share, rush, stalls), next = rush.chapters[0], genres = genres)
        assertEquals(listOf("label:Library", "picks", "library:stalls"), keys(state).takeLast(3))
    }

    @Test
    fun `a library story among the easy reads is named under Library while it's the only one there (#1437)`() {
        val rush = series("rush", chapters = 1, library = true)
        val state = Screen.Stories(
            listOf(share, rush), pace = Pace(30, 20, 0, 20), stop = Pace(30, 20, 0, 20).today(5), nothingNew = listOf(rush.chapters[0]), genres = genres,
        )
        assertEquals(listOf("label:Library", "picks", "above:rush"), keys(state).takeLast(3))
    }

    @Test
    fun `several library stories shown higher up fold under one closed row that names them (#1948)`() {
        val rush = series("rush", chapters = 1, library = true)
        val off = series("off", chapters = 1, library = true)
        val wait = series("wait", chapters = 1, library = true)
        val pace = Pace(30, 20, 0, 20)
        val state = Screen.Stories(
            listOf(share, rush, off, wait), pace = pace, stop = pace.today(5),
            nothingNew = listOf(rush.chapters[0], off.chapters[0], wait.chapters[0]), genres = genres,
        )
        assertEquals(listOf("label:Library", "picks", "fold:ABOVE"), keys(state).takeLast(3))
        val fold = readRows(state, false, false).filterIsInstance<ReadRow.Fold>().single { it.kind == LibraryFold.ABOVE }
        assertEquals("Shown above · 3", fold.label)
        assertFalse(fold.open)
        assertEquals("rush, off and 1 more", fold.detail)
        // Opened, each has its line again.
        val open = readRows(state, false, false, LibraryView(open = setOf(LibraryFold.ABOVE))).map { it.key }
        assertEquals(listOf("fold:ABOVE", "above:rush", "above:off", "above:wait"), open.takeLast(4))

        // One alone is the Library's one story, a line of its own, never a fold of one.
        val one = state.copy(path = listOf(share, rush), nothingNew = listOf(rush.chapters[0]))
        assertEquals(listOf("label:Library", "picks", "above:rush"), keys(one).takeLast(3))
        assertTrue(readRows(one, false, false).filterIsInstance<ReadRow.Fold>().none { it.kind == LibraryFold.ABOVE })
    }

    @Test
    fun `with every path story read, what's next isn't called on your path (#958)`() {
        val sora = series("sora", library = true)
        val state = Screen.Stories(listOf(series("share", read = 2), sora), next = sora.chapters[0], genres = genres)
        val labels = readRows(state, false, false).filterIsInstance<ReadRow.Label>().map { it.text }
        assertEquals("Next to read", labels.first())
    }

    @Test
    fun `a library story leads when Home suggests it, its genres in place of where it branches off`() {
        val sora = series("sora", read = 1, library = true, genres = listOf("food", "mystery"))
        val state = Screen.Stories(listOf(share, sora), next = sora.chapters[1], genres = genres)
        val lead = readRows(state, false, false).filterIsInstance<ReadRow.Story>().first()
        assertEquals("lead:sora", lead.key)
        assertEquals("Food · Mystery · 2 chapters", lead.origin)
        assertEquals(listOf("label:Next on your path", "lead:sora", "main:share"), keys(state).drop(2).take(3))
    }

    @Test
    fun `a library card says its genres and length, and its level only once a reading level is picked (#90)`() {
        val one = series("one", chapters = 1, library = true, genres = listOf("mystery")).series
        assertEquals("Mystery · 1 chapter", libraryLine(one, genres, showLevel = false))
        assertEquals("Mystery · 1 chapter · N4", libraryLine(one, genres, showLevel = true))
        // A genre the app doesn't know is left out, not shown as its id.
        assertEquals("2 chapters", libraryLine(series("odd", library = true, genres = listOf("romance")).series, genres, false))
    }

    @Test
    fun `before the foundation's end three library stories show, every one you're reading, and at least one new`() {
        fun shown(started: Int) = keys(shelf(16, started)).filter { it.startsWith("library:") }
        assertEquals(3, shown(0).size)
        assertEquals(listOf("library:l01", "library:l02", "library:l16"), shown(2))
        assertEquals(listOf("library:l01", "library:l02", "library:l03", "library:l04", "library:l16"), shown(4))
        // The rest fold under "All stories", listed only when it's open.
        val closed = readRows(shelf(5), false, false)
        assertEquals(ReadRow.Fold(LibraryFold.ALL, 2, false), closed.filterIsInstance<ReadRow.Fold>().single())
        assertEquals("All stories · 2", closed.filterIsInstance<ReadRow.Fold>().single().label)
        assertEquals(listOf("fold:ALL", "ALL:l02", "ALL:l01"), keys(shelf(5), view = LibraryView(open = setOf(LibraryFold.ALL))).takeLast(3))
        assert("fold:ALL" !in keys(shelf(3)))
    }

    @Test
    fun `a library story that just opened comes near the top marked New, for three days (#904)`() {
        val day = 24 * 60 * 60 * 1000L
        val now = 100 * day
        val state = shelf(16, started = 1).copy(opened = mapOf("l05" to now - day, "l01" to now - day, "l09" to 0L), now = now)
        val shown = readRows(state, false, false).filterIsInstance<ReadRow.Story>().filter { it.section == "library" }
        // The one you're reading first, then the one that opened, then the rest as before.
        assertEquals(listOf("l01", "l05", "l16"), shown.map { it.entry.series.id })
        // Marked only while it's fresh: not one you've started, nor one opened before the record began.
        assertEquals(listOf(false, true, false), shown.map { it.new })
        val later = readRows(state.copy(now = now + 3 * day), false, false).filterIsInstance<ReadRow.Story>().filter { it.section == "library" }
        assertEquals(listOf("l01", "l16", "l15"), later.map { it.entry.series.id })
        assertTrue(later.none { it.new })
    }

    @Test
    fun `past the foundation, up to six show in full, and more bring chips`() {
        assertEquals(6, keys(shelf(6, past = true)).count { it.startsWith("library:") })
        assert("chips" !in keys(shelf(6, past = true)))
        val many = shelf(9, past = true) { if (it % 3 == 0) "mystery" else "food" }
        val rows = readRows(many, false, false)
        assertEquals(ReadRow.Chips(genres, LibraryView.FOR_YOU), rows.filterIsInstance<ReadRow.Chips>().single())
        // Five, then the rest under More.
        assertEquals(5, rows.count { it is ReadRow.Story && it.section == "library" })
        assertEquals("More · 4", rows.filterIsInstance<ReadRow.Fold>().single { it.kind == LibraryFold.MORE }.label)
        // A genre shows only its own.
        val mystery = keys(many, view = LibraryView("mystery")).filter { it.startsWith("library:") }
        assertEquals(listOf("library:l09", "library:l06", "library:l03"), mystery)
    }

    @Test
    fun `under chips, every library story you've started shows above More, with one new one (#1027)`() {
        val many = shelf(12, started = 7, past = true)
        val rows = readRows(many, false, false)
        val shown = rows.filterIsInstance<ReadRow.Story>().filter { it.section == "library" }.map { it.entry.series.id }
        assertEquals((1..7).map { "l%02d".format(it) }.toSet(), shown.take(7).toSet())
        assertEquals(8, shown.size)
        assertEquals("More · 4", rows.filterIsInstance<ReadRow.Fold>().single { it.kind == LibraryFold.MORE }.label)
        // With few started, still five.
        assertEquals(5, readRows(shelf(12, started = 2, past = true), false, false).count { it is ReadRow.Story && it.section == "library" })
    }

    @Test
    fun `short reads left over fold under their own Short reads below More, which keeps only the longer stories (#1128)`() {
        val many = shelf(14, past = true, short = { it % 2 == 0 })
        val shortIds = many.path.filter { it.series.kind == StoryKind.LIBRARY && it.series.chapters.size == 2 }.map { it.series.id }.toSet()
        val rows = readRows(many, false, false, LibraryView(open = setOf(LibraryFold.MORE, LibraryFold.SHORT)))
        val shown = rows.filterIsInstance<ReadRow.Story>().filter { it.section == "library" }.map { it.entry.series.id }
        val more = rows.filterIsInstance<ReadRow.Folded>().filter { it.fold == LibraryFold.MORE }.map { it.entry.series.id }
        val short = rows.filterIsInstance<ReadRow.Folded>().filter { it.fold == LibraryFold.SHORT }.map { it.entry.series.id }
        assertEquals(5, shown.size)
        assertTrue(more.none { it in shortIds })
        assertTrue(short.all { it in shortIds })
        // Nothing lost or listed twice, and each group keeps the library's order.
        val ranked = libraryOrder(many.path.filter { it.series.kind == StoryKind.LIBRARY }, emptySet(), true, null, passedChapters(many.path)).map { it.series.id }
        assertEquals((shown + more + short).sorted(), ranked.sorted())
        assertEquals(ranked.filter { it in more }, more)
        assertEquals(ranked.filter { it in short }, short)
        // Closed by default, More first, both counted.
        val closed = readRows(many, false, false).filterIsInstance<ReadRow.Fold>().filter { it.kind != LibraryFold.READ }
        assertEquals(listOf("More · ${more.size}", "Short reads · ${short.size}"), closed.map { it.label })
        assertTrue(closed.none { it.open })
    }

    @Test
    fun `a started short read still shows above the folds, and a chip filters both folds with no empty one (#1128)`() {
        // l01 is a short read you've started; it shows, however low it would rank.
        val many = shelf(14, started = 1, past = true, short = { it == 1 || it > 9 }) { if (it % 2 == 0) "mystery" else "food" }
        assertTrue("library:l01" in keys(many))
        assertTrue("SHORT:l01" !in keys(many, view = LibraryView(open = setOf(LibraryFold.SHORT))))
        // Mystery has l02..l14 evens: 7, five shown, and the two left (l04 and l02) aren't short, so no Short reads fold.
        val mystery = readRows(many, false, false, LibraryView("mystery")).filterIsInstance<ReadRow.Fold>().filter { it.kind != LibraryFold.READ }
        assertEquals(listOf("More · 2"), mystery.map { it.label })
        // Under All, every short read left is counted once.
        val all = readRows(many, false, false, LibraryView(LibraryView.ALL)).filterIsInstance<ReadRow.Fold>()
        // Folds hold what the cards don't, and a fold of one is its story shown, so the two together are all 14.
        val shown = readRows(many, false, false, LibraryView(LibraryView.ALL)).count { it is ReadRow.Story && it.section == "library" }
        assertEquals(14, shown + all.filter { it.kind == LibraryFold.MORE || it.kind == LibraryFold.SHORT }.sumOf { it.count })
    }

    @Test
    fun `before the foundation's end, short reads fold apart too, and the longer rest is More, not All stories (#1128)`() {
        val state = shelf(11, short = { it <= 6 })
        val folds = readRows(state, false, false).filterIsInstance<ReadRow.Fold>()
        assertEquals(listOf(LibraryFold.MORE, LibraryFold.SHORT), folds.map { it.kind })
        assertEquals(11 - Library.FIRST, folds.sumOf { it.count })
        // With no short reads it's All stories, as before.
        assertEquals(listOf(LibraryFold.ALL), readRows(shelf(8), false, false).filterIsInstance<ReadRow.Fold>().map { it.kind })
    }

    @Test
    fun `a fold with one story shows the story, not a row for it (#2052)`() {
        val rows = readRows(shelf(Library.FIRST + 1), false, false)
        assertTrue(rows.none { it is ReadRow.Fold && it.kind != LibraryFold.READ })
        assertEquals(Library.FIRST + 1, rows.count { it is ReadRow.Story && it.section == "library" })
        // Two still fold.
        assertEquals("All stories · 2", readRows(shelf(Library.FIRST + 2), false, false).filterIsInstance<ReadRow.Fold>().single().label)
        // A lone short read shows too.
        val short = readRows(shelf(Library.FIRST + 1, short = { it == Library.FIRST + 1 }), false, false)
        assertTrue(short.none { it is ReadRow.Fold })
    }

    @Test
    fun `liked genres come first, and nothing is hidden`() {
        val state = shelf(4) { if (it == 1) "mystery" else "food" }.copy(liked = setOf("mystery"))
        val shown = keys(state, view = LibraryView(open = setOf(LibraryFold.ALL))).filter { it.startsWith("library:") || it.startsWith("ALL:") }
        assertEquals(listOf("library:l01", "library:l04", "library:l03", "library:l02"), shown)
    }

    @Test
    fun `library stories not open yet fold at the library's end, never in Locked for now, and For you leaves them out`() {
        val locked = series("shut", library = true, open = false)
        val state = Screen.Stories(listOf(share, locked, band), genres = genres)
        val k = keys(state, comingUp = true, view = LibraryView(open = setOf(LibraryFold.OPENS)))
        assertEquals(listOf("fold:OPENS", "opens:shut", "coming-up", "coming-up:band"), k.takeLast(4))
        val many = shelf(8, past = true).let { it.copy(path = it.path + locked) }
        assert("fold:OPENS" !in keys(many))
        assert("fold:OPENS" in keys(many, view = LibraryView(LibraryView.ALL)))
    }

    @Test
    fun `with no library story open, the Library says stories open as you learn, over the genre link (#1331)`() {
        val locked = series("shut", library = true, open = false)
        val k = keys(Screen.Stories(listOf(share, locked), genres = genres))
        assertEquals(listOf("library-empty", "picks"), k.dropWhile { it != "library-empty" }.take(2))
        assert("library-empty" !in keys(shelf(2)))
    }

    @Test
    fun `finished library stories are under Read, the latest first`() {
        val done = (1..2).map { series("d$it", read = 2, library = true) }
        val state = Screen.Stories(done, genres = genres)
        assertEquals(listOf("fold:READ", "READ:d1", "READ:d2"), keys(state, view = LibraryView(open = setOf(LibraryFold.READ))).takeLast(3))
        assertEquals("Read · 2", readRows(state, false, false).filterIsInstance<ReadRow.Fold>().single().label)
    }

    @Test
    fun `Read lists the latest read first, path stories and library alike, so one just finished is on top (#1088)`() {
        val path = (1..3).map { series("p$it", read = 2, readAt = it.toLong()) }
        val swim = series("swim", read = 2, library = true, readAt = 100L)
        val curry = series("curry", read = 2, library = true, readAt = 50L)
        val state = Screen.Stories(path + curry + swim, genres = genres)
        val open = keys(state, view = LibraryView(open = setOf(LibraryFold.READ))).dropWhile { it != "fold:READ" }
        assertEquals(listOf("fold:READ", "READ:swim", "READ:curry", "READ:p3", "READ:p2", "READ:p1"), open)
    }

    @Test
    fun `a closed Read names the two read last and how many more, and says nothing extra once open (#1088)`() {
        val path = (1..3).map { series("p$it", read = 2, readAt = it.toLong()) }
        val swim = series("swim", read = 2, library = true, readAt = 100L)
        val state = Screen.Stories(path + swim, genres = genres)
        val closed = readRows(state, false, false).filterIsInstance<ReadRow.Fold>().single()
        assertEquals("Read · 4", closed.label)
        assertEquals("swim, p3 and 2 more", closed.detail)
        val opened = readRows(state, false, false, LibraryView(open = setOf(LibraryFold.READ))).filterIsInstance<ReadRow.Fold>().single()
        assertNull(opened.detail)
    }

    @Test
    fun `the latest line lists one, two, or two and the rest`() {
        assertEquals("Rush Hour", latestLine(listOf("Rush Hour"), 1))
        assertEquals("Rush Hour and The Wait", latestLine(listOf("Rush Hour", "The Wait"), 2))
        assertEquals("Rush Hour, The Wait and 29 more", latestLine(listOf("Rush Hour", "The Wait"), 31))
    }

    @Test
    fun `the note about the library shows under its label while there's one to show`() {
        val state = Screen.Stories(listOf(share, stalls), genres = genres, libraryNote = true)
        // In place of the link to pick genres, since it has its own.
        assertEquals(listOf("label:Library", "library-note", "library:stalls"), keys(state).dropWhile { it != "label:Library" }.take(3))
        assertEquals(listOf("label:Library", "picks", "library:stalls"), keys(state.copy(libraryNote = false)).dropWhile { it != "label:Library" }.take(3))
    }

    @Test
    fun `the genre question is a card under the library's label, in place of the link and the note (#1426)`() {
        val state = Screen.Stories(listOf(share, stalls), genres = genres, askGenres = true, libraryNote = true)
        assertEquals(listOf("label:Library", "genre-ask", "library:stalls"), keys(state).dropWhile { it != "label:Library" }.take(3))
        // Not past today's limit, where the list is about what has nothing new.
        assert("genre-ask" !in keys(state.copy(pace = Pace(20, 20, 0, 20), stop = Pace(20, 20, 0, 20).today(5))))
    }

    @Test
    fun `the path bar counts only the path, not the library (#711)`() {
        val counted = progressStories(listOf(ramen, series("sora", library = true), share)).map { it.series.id }
        assertEquals(listOf("ramen", "share"), counted)
    }

    @Test
    fun `past the limit, open path stories come first on your path, finished ones last, the library after`() {
        val done = series("done", read = 2)
        val sora = series("sora", library = true)
        val state = Screen.Stories(listOf(done, sora, share), pace = Pace(20, 20, 0, 20), stop = Pace(20, 20, 0, 20).today(5))
        assertEquals(listOf("path:share", "path:done", "library:sora"), keys(state).filter { it.startsWith("path:") || it.startsWith("library:") })
    }

    /** The foundation just finished, with reviews piled up: the core's first story is next, and [rush] is an easy read. */
    private fun justDone(letter: SeriesEntry = series("letter", core = true, learn = true)): Screen.Stories {
        val rush = series("rush", chapters = 1, library = true)
        return Screen.Stories(
            listOf(series("share", read = 2), letter, rush), next = letter.chapters[letter.readCount], genres = genres,
            pace = Pace(0, 20, 80, 20, readToday = true), nothingNew = listOf(rush.chapters[0]),
            foundationHeading = "N5 stories done",
        )
    }

    private fun top(state: Screen.Stories) = keys(state).drop(3).take(4)

    @Test
    fun `just after the foundation, the next path story leads over the reviews nudge and easy reads (#1737)`() {
        val state = justDone()
        assertEquals(listOf("label:Next on your path", "lead:letter", "nudge", "label:Easy reads"), top(state))
        val rows = readRows(state, false, false)
        val lead = rows.filterIsInstance<ReadRow.Story>().first()
        assertTrue(lead.lead && !lead.dimmed)
        // Listed once: not again under Your path.
        assertEquals(1, rows.count { it is ReadRow.Story && it.entry.series.id == "letter" })
        // At the day's new words too, with no reviews waiting.
        assertEquals("lead:letter", top(state.copy(pace = Pace(20, 20, 0, 20), stop = Pace(20, 20, 0, 20).today(5)))[1])
    }

    @Test
    fun `once the next path story is started, or the milestone's day is over, easy reads come first again (#1737)`() {
        val usual = listOf("nudge", "label:Easy reads", "nothing-new:rush/1", "label:More on your path")
        assertEquals(usual, top(justDone().copy(foundationHeading = null)))
        assertEquals(usual, top(justDone(series("letter", read = 1, core = true))))
    }

    @Test
    fun `easy reads asked for still come first just after the foundation (#1737)`() {
        assertEquals("nudge", top(justDone().copy(nothingNewFirst = true)).first())
    }

    @Test
    fun `just after the foundation, a library story Home picks doesn't jump the easy reads (#1737)`() {
        val state = justDone()
        val sora = series("sora", library = true)
        assertEquals("nudge", top(state.copy(path = state.path + sora, next = sora.chapters[0])).first())
    }

    @Test
    fun `a folded story names the chapter open next when it isn't the first`() {
        assertEquals("Easy read", branchStatus(series("sora", chapters = 8)))
        // Chapters 1 to 3 locked: the story waits on them, never offering 4 first (#800).
        assertEquals("Needs grammar you haven't met yet", branchStatus(branch(series("sora", chapters = 8), locked = 3)))
        assertEquals("sora 4 · Easy read", branchStatus(branch(series("sora", chapters = 8, read = 3))))
        assertEquals("1 new word", branchStatus(branch(series("sora", chapters = 8), newWord = 1)))
        assertEquals("sora 2 · 1 new word", branchStatus(branch(series("sora", chapters = 8, read = 1), newWord = 2)))
        // Something new further on: the open one is still an easy read, by its own label.
        assertEquals("Easy read", branchStatus(branch(series("sora", chapters = 8), newWord = 3)))
        assertEquals("Easy read", branchStatus(series("short", chapters = 1)))
        assertEquals("Read again", branchStatus(series("done", read = 2)))
        assertEquals("Needs grammar you haven't met yet", branchStatus(branch(series("later"), locked = 2)))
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
        val state = Screen.Stories(path, pace = Pace(20, 20, 0, 20), stop = Pace(20, 20, 0, 20).today(5), nothingNew = listOf(share.chapters[0]))
        val rows = readRows(state, atLevelOpen = true, comingUpOpen = true)
        assertEquals(
            listOf("title", "progress", "pace", "nudge", "label:Easy reads", "nothing-new:share/1", "label:More on your path"),
            rows.take(7).map { it.key },
        )
        assert(rows.filterIsInstance<ReadRow.Story>().all { it.dimmed })
    }

    @Test
    fun `no key is used twice, whatever is open (a lazy list crashes on one)`() {
        val states = listOf(
            Screen.Stories(path, aside = warmUps, next = ramen.chapters[1], genres = genres, libraryNote = true),
            Screen.Stories(path, genres = genres, askGenres = true),
            Screen.Stories(path, aside = arrival, pace = Pace(3, 20, 0, 20), nothingNewFirst = true, nothingNew = listOf(share.chapters[0], stalls.chapters[0])),
            Screen.Stories(path, pace = Pace(20, 20, 80, 20), stop = Pace(20, 20, 80, 20).today(5)),
            Screen.Stories(path, next = arrival.chapters[0]),
            shelf(16),
            shelf(16, started = 2, past = true),
        )
        val views = listOf(LibraryView(), LibraryView(LibraryView.ALL, LibraryFold.entries.toSet()), LibraryView("food", LibraryFold.entries.toSet()))
        for (state in states) for (a in listOf(false, true)) for (c in listOf(false, true)) for (v in views) {
            val k = keys(state, a, c, v)
            assertEquals(k.size, k.toSet().size)
        }
    }

    @Test
    fun `an open main-line story says what it follows, unless that's read or at your level`() {
        fun after(base: SeriesEntry, id: String) = base.series.copy(after = listOf(id)).let { s -> SeriesEntry(s, base.chapters.map { it.copy(series = s) }) }
        fun notes(vararg stories: SeriesEntry) = StoryCatalog(stories.map { it.series }, emptyList()).followNotes(stories.toList())
        val next = after(series("next"), "first")
        assertEquals(mapOf("next" to "Follows first · not read yet"), notes(series("first", learn = true), next))
        // Partly read, you're on your way through it (#1507).
        assertEquals(mapOf("next" to "Follows first · not finished yet"), notes(series("first", read = 1, learn = true), next))
        // Passed over by Home, with nothing left to learn, it's behind you too (#1294).
        assertEquals(emptyMap<String, String>(), notes(series("first"), next))
        assertEquals(emptyMap<String, String>(), notes(series("first", read = 2), next))
        assertEquals(emptyMap<String, String>(), notes(series("first", atLevel = true), next))
        // Nothing open to read in it: locked, or finished.
        assertEquals(emptyMap<String, String>(), notes(series("first"), after(series("next", open = false), "first")))
        assertEquals(emptyMap<String, String>(), notes(series("first"), after(series("next", read = 2), "first")))
        // A chapter moved in behind you doesn't make a story you passed unread.
        val grown = series("first", read = 1).let { s -> s.copy(chapters = s.chapters.map { it.copy(movedIn = !it.read) }) }
        assertEquals(emptyMap<String, String>(), notes(grown, next))
    }

    @Test
    fun `with two main-line stories open, the one Home leads with is the path and the other is set apart, quiet, with why (#2055)`() {
        // On New Housemate, with Kenta's First Job and The Band (both after it) open too.
        val housemate = series("housemate", chapters = 4, read = 3, learn = true)
        val kenta = series("kenta", learn = true)
        val bandOpen = series("band-open", learn = true)
        val ramen = series("ramen", read = 2)
        val state = Screen.Stories(
            listOf(ramen, housemate, kenta, bandOpen), next = housemate.chapters[3],
            follows = mapOf("kenta" to "Follows housemate · not finished yet", "band-open" to "Follows housemate · not finished yet"),
        )
        assertEquals(
            listOf("label:Next on your path", "lead:housemate", "label:Also open", "main:kenta", "main:band-open"),
            keys(state).filter { it.startsWith("label:Next") || it.startsWith("lead:") || it.startsWith("main:") || it == "label:Also open" },
        )
        val stories = readRows(state, false, false).filterIsInstance<ReadRow.Story>()
        assertTrue(stories.single { it.lead }.entry.series.id == "housemate")
        val apart = stories.filter { it.section == "main" }
        assertTrue(apart.all { it.dimmed && !it.lead })
        assertEquals(listOf("Follows housemate · not finished yet", "Follows housemate · not finished yet"), apart.map { it.origin })
        // With what they follow read, the one later on the path says where it sits, after the one you're on.
        val past = state.copy(path = listOf(ramen, series("housemate", chapters = 4, read = 4), kenta, bandOpen), next = kenta.chapters[0], follows = emptyMap())
        val band = readRows(past, false, false).filterIsInstance<ReadRow.Story>().single { it.entry.series.id == "band-open" }
        assertEquals("On your path after kenta", band.origin)
        assertTrue(band.dimmed)
        // Home carrying on with The Band instead: Kenta's First Job comes earlier on the path, so it has no line.
        val other = readRows(past.copy(next = bandOpen.chapters[0]), false, false).filterIsInstance<ReadRow.Story>()
        assertEquals("band-open", other.single { it.lead }.entry.series.id)
        assertNull(other.single { it.entry.series.id == "kenta" }.origin)
    }

    @Test
    fun `under the warm-ups or a library story, the path's open stories aren't set apart (#2055)`() {
        assertEquals(listOf("lead:warm-ups", "main:share"), keys(Screen.Stories(listOf(warmUps, share), next = warmUps.chapters[0])).filter { ":" in it && !it.startsWith("label") })
        val stories = readRows(Screen.Stories(listOf(share, stalls), next = stalls.chapters[0]), false, false)
        assertFalse(stories.any { it.key == "label:Also open" })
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
        assertEquals("sora 4 · Easy read", easyRead(sora, sora.chapters[3]))
    }

    @Test
    fun `a one-chapter branch with nothing new needs no chapter number`() {
        val short = series("short", chapters = 1)
        assertEquals("Easy read", easyRead(short, short.chapters[0]))
    }

    @Test
    fun `a branch isn't an easy read when an open chapter has something new`() {
        val sora = branch(series("sora", chapters = 8), locked = 3, newWord = 6)
        assertNull(easyRead(sora, sora.chapters[3]))
        // A library story is one like any other, as side stories weren't before #705.
        assertEquals("Easy read", easyRead(stalls, stalls.chapters[0]))
        val locked = branch(series("later", chapters = 2), locked = 2)
        assertNull(easyRead(locked, null))
    }

    @Test
    fun `a story set in the foundation waits under Opens as you learn until you've read the chapter it carries on from`() {
        val house = series("house", learn = true)
        val sora = series("sora", library = true, from = "house/1")
        val curry = series("curry", library = true, setInFoundation = false, from = "house/1")
        // Open by its words, but it carries on a scene you haven't read, with people you haven't met.
        assertEquals(setOf("sora"), sceneWaits(listOf(house, sora, curry)))
        val state = Screen.Stories(markSceneWaits(listOf(house, sora, curry)), genres = genres, sceneWaits = mapOf("sora" to "Opens after house 1"))
        val view = LibraryView(open = setOf(LibraryFold.OPENS, LibraryFold.ALL))
        val k = keys(state, view = view)
        assertFalse("library:sora" in k)
        assertTrue("library:curry" in k)
        assertTrue("opens:sora" in k)
        val row = readRows(state, false, false, view).filterIsInstance<ReadRow.Locked>().single { it.entry.series.id == "sora" }
        assertEquals("Opens after house 1", row.scene)
        // Read that chapter, or have it at your level, and it's in the library; started, it never waits.
        assertEquals(emptySet<String>(), sceneWaits(listOf(series("house", read = 1), sora, curry)))
        assertEquals(emptySet<String>(), sceneWaits(listOf(series("house", atLevel = true), sora, curry)))
        // So does one Home passes over, with nothing left to learn, though it stays unread (#1294).
        assertEquals(emptySet<String>(), sceneWaits(listOf(series("house"), sora, curry)))
        assertEquals(emptySet<String>(), sceneWaits(listOf(house, series("sora", read = 1, library = true, from = "house/1"), curry)))

        // Open whole by its words (#706) isn't started: it still waits (#1183). Left part way or its lesson read, it doesn't.
        fun sora(change: (ChapterEntry) -> ChapterEntry) = sora.copy(chapters = sora.chapters.map(change))
        assertEquals(setOf("sora"), sceneWaits(listOf(house, sora { it.copy(keptOpen = true) }, curry)))
        assertEquals(emptySet<String>(), sceneWaits(listOf(house, sora { it.copy(keptOpen = true, opened = true) }, curry)))
    }
}
