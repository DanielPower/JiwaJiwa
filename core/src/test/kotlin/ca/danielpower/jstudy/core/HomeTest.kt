package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeTest {
    // A chapter is read today unless [read] says not: before the day's first, word reviews wait for it (#1412, DayStopTest).
    private fun pace(newToday: Int = 0, limit: Int = 20, reviewsDue: Int = 0, dayMinutes: Int = 20, read: Boolean = true) =
        Pace(newToday, limit, reviewsDue, dayMinutes, readToday = read)

    private val ch5 = Candidate("ch5", newWords = 4, teachesGrammar = false)
    private val easy = Candidate("easy", newWords = 0, teachesGrammar = false)

    // ------------------------------------------------------------ newly opened branches

    @Test
    fun `a library story is named for the rest of that day, and again only once every other has had a day`() {
        val first = BranchMention.of(listOf("sora"), card = "share", today = 10, record = null)
        assertEquals("sora", first.shown)
        assertEquals("sora", BranchMention.of(listOf("sora"), "share", 10, first.record).shown)
        // The only one open: a new round each day.
        assertEquals("sora", BranchMention.of(listOf("sora"), "share", 11, first.record).shown)
    }

    @Test
    fun `a story you've started is no longer named, and nothing takes its place that day`() {
        val first = BranchMention.of(listOf("job", "sora"), "share", 10, null)
        assertNull(BranchMention.of(listOf("sora"), "share", 10, first.record).shown)
        assertEquals("sora", BranchMention.of(listOf("sora"), "share", 11, first.record).shown)
    }

    @Test
    fun `each day names the best story not named yet, and only that one is recorded`() {
        val open = listOf("job", "sora", "race")
        val one = BranchMention.of(open, "share", 10, null)
        assertEquals("job", one.shown)
        assertEquals(setOf("job"), one.record!!.covered)
        val two = BranchMention.of(open, "share", 11, one.record)
        assertEquals("sora", two.shown)
        val three = BranchMention.of(open, "share", 12, two.record)
        assertEquals("race", three.shown)
        assertEquals(setOf("job", "sora", "race"), three.record!!.covered)
        // All named: the round starts again from the top.
        val four = BranchMention.of(open, "share", 13, three.record)
        assertEquals("job", four.shown)
        assertEquals(setOf("job"), four.record!!.covered)
    }

    @Test
    fun `the day's story stays all day, even when the ranking changes`() {
        val first = BranchMention.of(listOf("sora", "job"), "share", 10, null)
        assertEquals("sora", BranchMention.of(listOf("job", "sora"), "share", 10, first.record).shown)
        assertEquals("job", BranchMention.of(listOf("job", "sora"), "share", 11, first.record).shown)
    }

    @Test
    fun `a story opened later is named before the round starts again`() {
        val one = BranchMention.of(listOf("job"), "share", 10, null)
        assertEquals("race", BranchMention.of(listOf("job", "race"), "share", 11, one.record).shown)
    }

    @Test
    fun `a story not yet named waits however long for a card that can name it`() {
        // Days when kana or reviews lead record nothing, so it's still unnamed when a reading card comes back.
        val earlier = BranchMention.of(listOf("sora"), "share", 8, null)
        assertEquals("job", BranchMention.of(listOf("job", "sora"), "share", 12, earlier.record).shown)
        assertEquals("sora", BranchMention.of(listOf("sora"), "share", 12, null).shown)
    }

    @Test
    fun `a new round doesn't name the story named the day before, unless it's the only one`() {
        // Race opened and ranks first; named last, it would top the next round too.
        val one = BranchMention.of(listOf("job", "sora"), "share", 10, null)
        val two = BranchMention.of(listOf("job", "sora"), "share", 11, one.record)
        val three = BranchMention.of(listOf("race", "job", "sora"), "share", 12, two.record)
        assertEquals("race", three.shown)
        val four = BranchMention.of(listOf("race", "job", "sora"), "share", 13, three.record)
        assertEquals("job", four.shown)
        assertEquals(setOf("job"), four.record!!.covered)
        // The only one open: named again.
        assertEquals("race", BranchMention.of(listOf("race"), "share", 13, three.record).shown)
    }

    @Test
    fun `a single open story is named every day the line is free`() {
        var record: BranchMention.Record? = null
        for (day in 10L..14L) {
            val result = BranchMention.of(listOf("sora"), "share", day, record)
            assertEquals("sora", result.shown)
            record = result.record
        }
    }

    @Test
    fun `an old record that covered every open story starts a new round rather than staying quiet`() {
        val old = BranchMention.Record(9, "job", setOf("job", "sora", "race"))
        // From the top, past the one it named last.
        assertEquals("sora", BranchMention.of(listOf("job", "sora", "race"), "share", 10, old).shown)
    }

    @Test
    fun `the story on the card isn't named under it`() {
        assertNull(BranchMention.of(listOf("sora"), card = "sora", today = 10, record = null).shown)
        assertEquals("job", BranchMention.of(listOf("sora", "job"), "sora", 10, null).shown)
    }

    @Test
    fun `the record of a mention reads back as written`() {
        val record = BranchMention.Record(20_000, "sora", setOf("sora", "job"))
        assertEquals(record, BranchMention.Record.parse(record.format()))
        assertNull(BranchMention.Record.parse(null))
        assertNull(BranchMention.Record.parse("nonsense"))
    }

    @Test
    fun `only a card suggesting a chapter to read on can name a branch`() {
        fun read(kind: ReadKind) = NextUp.Read(ch5, kind, orReview = 0)
        for (kind in listOf(ReadKind.START, ReadKind.CONTINUE, ReadKind.LESSON, ReadKind.NEXT, ReadKind.ADDED)) {
            assertTrue(BranchMention.fits(read(kind), kanaLeads = false))
        }
        // While reviews are due, the card keeps "or review N due" (#937).
        assertFalse(BranchMention.fits(NextUp.Read(ch5, ReadKind.NEXT, orReview = 6), kanaLeads = false))
        assertFalse(BranchMention.fits(read(ReadKind.NEXT), kanaLeads = true))
        assertFalse(BranchMention.fits(read(ReadKind.NOTHING_NEW), kanaLeads = false))
        // The reviews card keeps its own "or" line, to start or keep reading.
        assertFalse(BranchMention.fits(NextUp.Review(80, backlog = true, orRead = ch5), kanaLeads = false))
        assertFalse(BranchMention.fits(NextUp.Done(ch5, ch5), kanaLeads = false))
        assertFalse(BranchMention.fits(NextUp.AllRead, kanaLeads = false))
    }

    // ------------------------------------------------------------ where you start

    // Arrival (three chapters), Ramen Night (two), The Share House (three). Words 1 to 9 are N5, 10 to 19 N3, the rest harder.
    private fun chapter(vararg words: Long, grammar: Set<String> = setOf("desu"), teaches: Set<String> = emptySet()) =
        StepNeeds(words.map { StepWord(it, "w$it") }, 100, grammar, teaches)

    private val needs = listOf(
        listOf(chapter(1, 2, 10, teaches = setOf("desu")), chapter(3, 11), chapter(4, 20)),
        listOf(chapter(5, 21, grammar = setOf("desu", "ta"), teaches = setOf("ta")), chapter(6, 22)),
        listOf(chapter(7, 23), chapter(24), chapter(25)),
    )
    private val grammar = setOf("desu", "ta")

    private fun start(known: (Long) -> Boolean, met: Set<String> = grammar, newKana: (Int, Int) -> Boolean = { _, _ -> false }) =
        StoryPath.start(needs, known, met, newKana = newKana)

    /** The chapter Home suggests, as "story/chapter" counted from 0, with every chapter open and [read] read. */
    private fun current(
        start: PathStart,
        read: Set<String> = emptySet(),
        last: Int? = null,
        new: (String) -> Boolean = { true },
        sizes: List<Int> = needs.map { it.size },
        open: (String) -> Boolean = { true },
        branch: (Int) -> Boolean = { false },
        resumed: String? = null,
        order: List<Int> = sizes.indices.toList(),
    ) =
        Suggest.current(
            sizes.indices.map { s -> (0 until sizes[s]).map { "$s/$it" } },
            start,
            open = open,
            read = { it in read },
            last = last,
            resumed = resumed,
            new = new,
            branch = branch,
            order = order,
        )

    @Test
    fun `with no level, the path starts at the first chapter with nothing folded`() {
        val start = start({ false }, met = emptySet())
        assertEquals(PathStart(0, 0), start)
        assertEquals("0/0", current(start))
    }

    @Test
    fun `an N5 learner starts at the first chapter while it has a word past N5`() {
        assertEquals(PathStart(0, 0), start({ it < 10 }))
    }

    @Test
    fun `an N3 learner starts at the first chapter with something new, past the ones at their level`() {
        val start = start({ it < 20 })
        assertEquals(PathStart(0, 2), start)
        assertTrue(start.before(0, 1))
        assertFalse(start.before(0, 2))
        assertFalse(start.before(1, 0))
        assertEquals("0/2", current(start))
    }

    @Test
    fun `stories with nothing new fold whole, and the start can fall inside a later one`() {
        val start = start({ it != 22L })
        assertEquals(PathStart(1, 1), start)
        assertTrue(start.before(0, 2))
        assertEquals("1/1", current(start))
    }

    @Test
    fun `grammar not met and kana not practised count as something new`() {
        // Ramen Night teaches ～た, which an N3 reader who hasn't met it would find new.
        assertEquals(PathStart(1, 0), start({ it != 22L }, met = setOf("desu")))
        assertEquals(PathStart(0, 1), start({ it < 20 }, newKana = { s, c -> s == 0 && c == 1 }))
    }

    @Test
    fun `with nothing new anywhere, there's no later place to start, so nothing folds`() {
        assertEquals(PathStart(0, 0), start({ true }))
    }

    // Story 1 is a library story listed between the foundation's stories 0 and 2.
    private fun libraryStart(known: (Long) -> Boolean, met: Set<String> = grammar) =
        StoryPath.start(needs, known, met, library = { it == 1 }) { _, _ -> false }

    @Test
    fun `only the foundation and core set the start, so a library story listed before it never folds for that`() {
        // Every word but 22 (library story 1's second chapter) and 25: the start skips the library story to story 2.
        val start = libraryStart({ it != 22L && it != 25L })
        assertEquals(PathStart(2, 2, setOf(1)), start)
        assertTrue(start.before(0, 2))
        assertTrue(start.before(2, 1))
        assertFalse(start.before(2, 2))
        assertFalse(start.before(1, 0))
    }

    @Test
    fun `a library story never folds, so it opens at its first chapter even when you knew its opening`() {
        // An N3 learner who knew library story 1's first chapter but not its second: it still starts at chapter 1.
        val start = libraryStart({ it < 20 || it == 21L })
        assertEquals(PathStart(0, 2, setOf(1)), start)
        assertFalse(start.before(1, 0))
        assertFalse(start.before(1, 1))
    }

    @Test
    fun `a library story with nothing new folds nothing, so it stays a read with nothing new`() {
        val start = libraryStart({ it != 25L })
        assertEquals(PathStart(2, 2, setOf(1)), start)
        assertFalse(start.before(1, 0))
        assertFalse(start.before(1, 1))
    }

    @Test
    fun `with nothing new on the foundation but something in the library, the foundation folds whole`() {
        val start = libraryStart({ it != 22L })
        assertEquals(PathStart(3, 0, setOf(1)), start)
        assertTrue(start.before(2, 2))
        assertTrue(start.before(0, 0))
        assertFalse(start.before(1, 0))
    }

    @Test
    fun `with nothing new anywhere, nothing folds, the library included`() {
        val start = libraryStart({ true })
        assertEquals(PathStart(0, 0, setOf(1)), start)
        assertFalse(start.before(0, 0))
        assertFalse(start.before(1, 0))
    }

    @Test
    fun `Home goes past the foundation to the library in the order it's given, not as listed`() {
        // Stories 1 and 2 are library stories; story 2 ranks first for this learner.
        val read = setOf("0/0", "0/1", "0/2")
        assertEquals("1/0", current(PathStart(0, 0), read = read, last = 0, branch = { it > 0 }))
        assertEquals("2/0", current(PathStart(0, 0), read = read, last = 0, branch = { it > 0 }, order = listOf(0, 2, 1)))
    }

    @Test
    fun `the story you read last carries on whatever order the library ranks in`() {
        val read = setOf("0/0", "0/1", "0/2", "1/0")
        assertEquals("1/1", current(PathStart(0, 0), read = read, last = 1, branch = { it > 0 }, order = listOf(0, 2, 1)))
    }

    @Test
    fun `reading a chapter at your level keeps the start where it was`() {
        // What counts is what you knew before reading, so the start stays; and Home doesn't go back to the fold.
        val start = start({ it < 20 })
        assertEquals("0/2", current(start, read = setOf("0/0"), last = 0))
        assertEquals("0/2", current(start, read = setOf("0/1"), last = 0))
        assertEquals("1/0", current(start, read = setOf("0/2"), last = 0))
    }

    @Test
    fun `after a chapter, a story whose next chapter has nothing new is passed over for the first one on the path with something`() {
        // An N4 reader after Arrival 1, whose only new word was off the JLPT list: the rest of Arrival has nothing new (#293).
        val sizes = listOf(14, 2, 3)
        assertEquals("1/0", current(PathStart(0, 0), read = setOf("0/0"), last = 0, new = { !it.startsWith("0/") }, sizes = sizes))
        // Three nothing-new chapters left is still more than a closing one.
        val read = (0..10).map { "0/$it" }.toSet()
        assertEquals("1/0", current(PathStart(0, 0), read = read, last = 0, new = { !it.startsWith("0/") }, sizes = sizes))
    }

    @Test
    fun `a story you've started keeps its last chapter or two, though they have nothing new`() {
        // After Sora's First Term ch. 7, its closing ch. 8 has no new words: Home offers it rather than going back to New Housemate (#344).
        val nothing = setOf("0/1", "0/2")
        assertEquals("0/1", current(PathStart(0, 0), read = setOf("0/0"), last = 0, new = { it !in nothing }))
        assertEquals("0/2", current(PathStart(0, 0), read = setOf("0/0", "0/1"), last = 0, new = { it !in nothing }))
        // A story you haven't started is still passed over.
        assertEquals("1/0", current(PathStart(0, 0), new = { !it.startsWith("0/") }))
    }

    @Test
    fun `a started story's closing chapter is offered only once it's open`() {
        // Arrival's last chapter is locked (a word or grammar not met yet): Ramen Night's open chapter comes first.
        val nothing = setOf("0/1", "0/2")
        assertEquals("1/0", current(PathStart(0, 0), read = setOf("0/0", "0/1"), last = 0, new = { it !in nothing }, open = { it != "0/2" }))
    }

    @Test
    fun `a story passed over with three nothing-new chapters left comes back once only two are left`() {
        // Skipped from Home, but read on from the Read tab: with two left it's a closing stretch, worth finishing.
        val sizes = listOf(5, 2, 3)
        val new = { c: String -> !c.startsWith("0/") }
        assertEquals("1/0", current(PathStart(0, 0), read = setOf("0/0", "0/1"), last = 0, new = new, sizes = sizes))
        assertEquals("0/3", current(PathStart(0, 0), read = setOf("0/0", "0/1", "0/2"), last = 0, new = new, sizes = sizes))
    }

    @Test
    fun `a story with something new further on keeps its next chapter, though that one has nothing new`() {
        // Arrival's ch. 2 is at your level but ch. 3 has a new word: Home stays in Arrival rather than skipping to Ramen Night, or past ch. 2 (#282).
        assertEquals("0/1", current(PathStart(0, 0), read = setOf("0/0"), last = 0, new = { it != "0/1" }))
        // The same for the first story on the path, with nothing read.
        assertEquals("0/0", current(PathStart(0, 0), new = { it == "0/2" }))
    }

    @Test
    fun `a fresh reader with something new everywhere starts at the first chapter and goes on in order`() {
        assertEquals("0/0", current(PathStart(0, 0), new = { true }))
        assertEquals("0/1", current(PathStart(0, 0), read = setOf("0/0"), last = 0, new = { true }))
    }

    @Test
    fun `with nothing new in any open chapter, it's the next chapter as before`() {
        assertEquals("0/1", current(PathStart(0, 0), read = setOf("0/0"), last = 0, new = { false }))
        assertEquals("0/0", current(PathStart(0, 0), new = { false }))
    }

    @Test
    fun `a library story you're reading carries on to its end, though it has nothing new`() {
        // A short story with nothing new (a side story before #705) is finished as any story is ([Suggest.CLOSING]).
        val sizes = listOf(3, 2, 3)
        assertEquals("1/1", current(PathStart(0, 0), read = setOf("1/0"), last = 1, new = { false }, sizes = sizes, branch = { it == 1 }))
        assertEquals("1/1", current(PathStart(0, 0), read = setOf("1/0"), last = 1, new = { !it.startsWith("1/") }, sizes = sizes, branch = { it == 1 }))
    }

    // Three stories of two chapters: story 1 is a branch, listed before the main-line story 2.
    private fun branched(read: Set<String>, last: Int?, new: (String) -> Boolean = { true }, resumed: String? = null) =
        current(PathStart(0, 0), read = read, last = last, new = new, sizes = listOf(2, 2, 2), branch = { it == 1 }, resumed = resumed)

    @Test
    fun `with the story you read last finished, an open main-line story comes before a branch listed earlier`() {
        assertEquals("2/0", branched(read = setOf("0/0", "0/1"), last = 0))
    }

    @Test
    fun `a branch you read last or left part way carries on`() {
        assertEquals("1/1", branched(read = setOf("0/0", "0/1", "1/0"), last = 1))
        assertEquals("1/0", branched(read = setOf("0/0", "0/1"), last = 0, resumed = "1/0"))
    }

    @Test
    fun `a library chapter only looked into doesn't carry on, but one in a story you've started does`() {
        fun carries(resumed: String, started: Boolean) = Suggest.carriesOn(resumed, library = { it.startsWith("lib") }) { started }
        // The Umbrella Thief opened and left on page 3: the story you were reading leads (#952).
        assertFalse(carries("lib/0", started = false))
        assertTrue(carries("lib/1", started = true))
        // The main line left part way always leads.
        assertTrue(carries("spring/12", started = false))
    }

    @Test
    fun `under a library story the or line is the main line, and under the main line the library story set aside`() {
        fun library(c: String) = c.startsWith("lib")
        assertEquals("spring/12", Suggest.alongside("lib/0", ::library, aside = null) { "spring/12" })
        assertEquals("lib/0", Suggest.alongside("spring/12", ::library, aside = "lib/0") { error("not asked") })
        // Nothing set aside, nothing on the main line, or nothing leading: no line.
        assertNull(Suggest.alongside("spring/12", ::library, aside = null) { "spring/12" })
        assertNull(Suggest.alongside("lib/0", ::library, aside = "lib/1") { null })
        assertNull(Suggest.alongside(null, ::library, aside = "lib/0") { "spring/12" })
    }

    @Test
    fun `a chapter card names the story alongside it in place of the reviews, and no new story then`() {
        val other = Candidate("lib/0", newWords = 2, teachesGrammar = false, resumePage = 2, opened = true)
        // Before the day's first chapter, as once one is read the reviews lead (#1714).
        val next = Suggest.next(pace(reviewsDue = 6, read = false), 6, ch5, easy, anyRead = true, alongside = other)
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 6, other, afterKana = 0), next)
        assertFalse(BranchMention.fits(next, kanaLeads = false))
        // The same chapter isn't named twice, and past the day's limit the chapter with nothing new has no such line.
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 6, afterKana = 0), Suggest.next(pace(reviewsDue = 6, read = false), 6, ch5, easy, anyRead = true, alongside = ch5))
        assertEquals(NextUp.Review(6, backlog = false, orRead = easy, nextWouldPass = true, reason = StopReason.NEW_WORDS), Suggest.next(pace(newToday = 20, reviewsDue = 6), 6, ch5, easy, anyRead = true, alongside = other))
    }

    @Test
    fun `at the day's stop the reviews card offers the next chapter when there's no easy read (#1700)`() {
        // Reviews lead, but the stop never locks the next chapter: with no easy read it's the quiet "or" line.
        val next = Suggest.next(pace(newToday = 20, reviewsDue = 40), 40, ch5, null, anyRead = true)
        assertEquals(NextUp.Review(40, backlog = false, orRead = null, nextWouldPass = true, reason = StopReason.NEW_WORDS, readOn = ch5), next)
        assertEquals(ch5, (next as NextUp.Review).offers)
        // A pile of reviews at the stop too.
        val pile = Suggest.next(pace(newToday = 20, reviewsDue = 120), 120, ch5, null, anyRead = true)
        assertEquals(ch5, (pile as NextUp.Review).readOn)
        // With an easy read, that's the line, as before.
        val withEasy = Suggest.next(pace(newToday = 20, reviewsDue = 40), 40, ch5, easy, anyRead = true) as NextUp.Review
        assertEquals(easy, withEasy.offers)
        assertNull(withEasy.readOn)
        // Short of the stop, reviews with nothing to read have no chapter to offer.
        assertNull((Suggest.next<String>(pace(reviewsDue = 40), 40, null, null, anyRead = true) as NextUp.Review).readOn)
    }

    @Test
    fun `a branch is offered once the main line has nothing left`() {
        assertEquals("1/0", branched(read = setOf("0/0", "0/1", "2/0", "2/1"), last = 2))
    }

    @Test
    fun `a branch with something new comes before a main-line story with nothing new`() {
        assertEquals("1/0", branched(read = setOf("0/0", "0/1"), last = 0, new = { !it.startsWith("2/") }))
        // With nothing new in either, the main line first.
        assertEquals("2/0", branched(read = setOf("0/0", "0/1"), last = 0, new = { false }))
    }

    @Test
    fun `main-line stories go ahead of branches, each in the order they came`() {
        assertEquals(listOf("b", "d", "a", "c"), Suggest.mainLineFirst(listOf("a", "b", "c", "d")) { it == "a" || it == "c" })
    }

    @Test
    fun `a finished story's end page goes to another open main-line story before a branch`() {
        val stories = listOf("housemate", "sora", "locked", "job")
        fun other(open: Set<String>) = Suggest.otherStory(stories, here = { it == "housemate" }, open = { it in open }) { it == "sora" }
        assertEquals("job", other(setOf("housemate", "sora", "job")))
        assertEquals("sora", other(setOf("housemate", "sora")))
        assertNull(other(setOf("housemate")))
    }

    // ------------------------------------------------------------ suggestion

    // Chapters 1 to 10: read up to 9, 10 open, and with [locked] closed.
    private fun path(read: Int = 9, locked: Set<Int> = emptySet()) = (1..10).toList().let { c ->
        // Next is the same whichever chapter was just read ([at]): the story's first unread.
        { _: Int -> Suggest.after(c, open = { it !in locked }, read = { it <= read }) }
    }

    @Test
    fun `after a chapter read for the first time, next is the one that follows it`() {
        assertEquals(10, path()(9))
    }

    @Test
    fun `after re-reading an earlier chapter, next is the first you haven't read, never a read one`() {
        assertEquals(10, path()(6))
        assertEquals(9, path(read = 8)(8))
    }

    @Test
    fun `a chapter added behind you leads while it's open, and is passed over when it's locked`() {
        // 7 came out after you'd read 8 and 9.
        val chapters = (1..10).toList()
        assertEquals(10, Suggest.after(chapters, open = { true }, read = { it <= 9 }))
        assertEquals(7, Suggest.after(chapters, open = { true }, read = { it <= 9 && it != 7 }, passed = { it == 7 }))
        assertEquals(10, Suggest.after(chapters, open = { it != 7 }, read = { it <= 9 && it != 7 }, passed = { it == 7 }))
    }

    @Test
    fun `with 23 read and 21 inserted behind it, Next after 21 is 24`() {
        val chapters = (19..26).toList()
        val read = setOf(19, 20, 21, 22, 23)
        assertEquals(24, Suggest.after(chapters, open = { true }, read = { it in read }))
    }

    @Test
    fun `a locked chapter is never passed over for a later one, the story waits`() {
        // Chapter 7 is locked by its words: Next is another story, not 8 (#800).
        assertNull(path(read = 6, locked = setOf(7))(6))
        assertNull(path(read = 6, locked = setOf(7, 8))(6))
        assertEquals(7, path(read = 6)(6))
    }

    @Test
    fun `Next is the story's first unread chapter whatever was just read, as after a restore`() {
        val chapters = (1..10).toList()
        assertEquals(4, Suggest.after(chapters, open = { true }, read = { it <= 3 || it >= 7 }))
        assertNull(Suggest.after(chapters, open = { it != 4 }, read = { it <= 3 || it >= 7 }))
        // Chapters 1 and 3 read, 2 locked by its words: not 4, and Home agrees (#800 review).
        assertNull(Suggest.after(chapters, open = { it != 2 }, read = { it == 1 || it == 3 }))
        assertNull(Suggest.current(listOf(chapters), PathStart(0, 0), open = { it != 2 }, read = { it == 1 || it == 3 }, last = 0, resumed = null))
    }

    @Test
    fun `Kenta's Village and The White Car come in order when a chapter is word-locked`() {
        // #800: with ch 2 locked by its words after ch 1, Next went to 3; with 4 locked after 2, to 6.
        val village = (1..10).toList()
        assertNull(Suggest.after(village, open = { it != 2 }, read = { it == 1 }))
        assertEquals(2, Suggest.after(village, open = { true }, read = { it == 1 }))
        assertNull(Suggest.after(village, open = { it != 4 }, read = { it <= 3 }))
        // The White Car after ch 5, with 6 and 7 locked: not 8.
        val car = (1..10).toList()
        assertNull(Suggest.after(car, open = { it !in setOf(6, 7) }, read = { it <= 5 }))
        assertNull(Suggest.after(car, open = { it !in setOf(6, 7) }, read = { it <= 5 }, waits = { it == 6 }, via = { 8 }))
    }

    @Test
    fun `a chapter its grammar locks isn't skipped, next is the open chapter that brings in what it waits on`() {
        val chapters = (1..10).toList()
        // 7 waits on a lesson chapter 20, in another story, brings in; 8 is open.
        assertEquals(20, Suggest.after(chapters, open = { it != 7 }, read = { it <= 6 }, waits = { it == 7 }, via = { 20 }))
        // With no open chapter bringing it in, the story has no next: another story's comes instead.
        assertNull(Suggest.after(chapters, open = { it != 7 }, read = { it <= 6 }, waits = { it == 7 }, via = { null }))
        // Locked by its words alone, the story waits too (#800).
        assertNull(Suggest.after(chapters, open = { it != 7 }, read = { it <= 6 }))
        // A later chapter of its own story that brings the lesson in isn't offered ahead of it.
        assertNull(Suggest.after(chapters, open = { it != 7 }, read = { it <= 6 }, waits = { it == 7 }, via = { 9 }))
    }

    @Test
    fun `Home stops at a chapter its grammar locks in the story you're reading`() {
        val stories = listOf(listOf("a/1", "a/2", "a/3"), listOf("b/1", "b/2"))
        fun pick(via: String?, read: Set<String> = setOf("a/1")) = Suggest.current(
            stories, PathStart(0, 0), open = { it != "a/2" }, read = { it in read }, last = 0, resumed = null,
            waits = { it == "a/2" }, via = { via },
        )
        assertEquals("b/2", pick("b/2", read = setOf("a/1", "b/1")))
        // b/2 is a later chapter of b while b/1 is unread: b/1 instead (#800).
        assertEquals("b/1", pick("b/2"))
        // Nothing open brings it in: on to another story, not a/3.
        assertEquals("b/1", pick(null))
        // Nor when a/3 is what brings it in: the story's chapters come in order (#800).
        assertEquals("b/1", pick("a/3"))
        // Nor a later chapter of another story: with only a tried, b/2 isn't offered while b/1 is unread.
        assertNull(Suggest.current(
            stories, PathStart(0, 0), open = { it != "a/2" }, read = { it == "a/1" }, last = 0, resumed = null,
            waits = { it == "a/2" }, via = { "b/2" }, order = listOf(0),
        ))
    }

    @Test
    fun `Home waits on a chapter its words lock and goes to another story, not a later chapter`() {
        val stories = listOf(listOf("a/1", "a/2", "a/3"), listOf("b/1", "b/2"))
        fun pick(open: (String) -> Boolean, last: Int?) =
            Suggest.current(stories, PathStart(0, 0), open = open, read = { it == "a/1" }, last = last, resumed = null)
        assertEquals("b/1", pick({ it != "a/2" }, last = 0))
        assertEquals("b/1", pick({ it != "a/2" }, last = null))
        assertEquals("a/2", pick({ true }, last = 0))
        // Every story waiting, there's nothing to offer, never a later chapter.
        assertNull(pick({ it != "a/2" && it != "b/1" }, last = 0))
    }

    @Test
    fun `with every chapter of the story read, there's no next in it`() {
        assertEquals(null, path(read = 10)(6))
        assertEquals(null, path(read = 10)(10))
    }

    @Test
    fun `with nothing open and nothing due, a waiting story is said, not All read`() {
        assertEquals(NextUp.Waiting("arrival/2"), Suggest.next(pace(), 0, null, null, anyRead = true, waiting = "arrival/2"))
        assertEquals(NextUp.AllRead, Suggest.next<String>(pace(), 0, null, null, anyRead = true))
        // Reviews still come first: after a chapter today as any due do (#1714), before one as all there is.
        assertEquals(NextUp.Review<String>(3, backlog = true, orRead = null), Suggest.next(pace(), 3, null, null, anyRead = true, waiting = "arrival/2"))
        assertEquals(NextUp.Review<String>(3, backlog = false, orRead = null), Suggest.next(pace(read = false), 3, null, null, anyRead = true, waiting = "arrival/2"))
    }

    @Test
    fun `back after days away, the chapter still comes first with a welcome back, the reviews after it (#1721)`() {
        // JWJ Returning Student, four days away: 207 due had led, and a 20-minute learner read nothing that day.
        val away = pace(reviewsDue = 207, read = false)
        assertEquals(
            NextUp.Read(ch5, ReadKind.NEXT, 207, afterKana = 0, welcomeBack = true),
            Suggest.next(away, 207, ch5, easy, anyRead = true, daysAway = 7),
        )
        // With only an easy read, that's the chapter; with nothing to read, the reviews lead, welcomed back as before.
        assertEquals(NextUp.Read(easy, ReadKind.NOTHING_NEW, 207, afterKana = 0, welcomeBack = true), Suggest.next(away, 207, null, easy, anyRead = true, daysAway = 7))
        assertEquals(NextUp.Review<String>(207, backlog = true, orRead = null, welcomeBack = true), Suggest.next(away, 207, null, null, anyRead = true, daysAway = 7))
        // After the chapter it's an ordinary day (nothing is away once something's done today): the reviews lead, as
        // after any first chapter (#1714), and having waited more than a day, they're catching up (#1715).
        assertEquals(
            NextUp.Review(207, backlog = true, orRead = ch5, catchUp = true),
            Suggest.next(pace(reviewsDue = 207), 207, ch5, easy, anyRead = true, daysAway = 0, overdue = true),
        )
    }

    @Test
    fun `the welcome back's line only spreads the reviews over days when they won't fit today (#1763)`() {
        // The issue's learner: 60 due, about 15 minutes of a 20-minute day. A pile, but one that fits today.
        val fits = Pace(newToday = 0, limit = 20, reviewsDue = 60, dayMinutes = 20, dueMinutes = 15.0)
        assertTrue(fits.pile)
        assertEquals("About 60 reviews come after, later today.", Suggest.welcomeBackLine(fits))
        // Longer than the day, or than what's left of it, they really are spread.
        val long = fits.copy(reviewsDue = 207, dueMinutes = 50.0)
        assertEquals("About 207 reviews come after, spread over the next few days.", Suggest.welcomeBackLine(long))
        assertEquals("About 60 reviews come after, spread over the next few days.", Suggest.welcomeBackLine(fits.copy(minutesToday = 6.0)))
        // More waiting past today's review limit are named apart (#1826, OverLimitTest).
        assertEquals("About 60 reviews come after, and 12 more past today's limit.", Suggest.welcomeBackLine(fits.copy(reviewsOverLimit = 12)))
        // With the day's guide off nothing keeps for another day.
        assertEquals("About 207 reviews come after, later today.", Suggest.welcomeBackLine(long.copy(dayMinutes = 0)))
    }

    @Test
    fun `the welcome back counts the cards a sitting takes, as the screens after it do (#1763)`() {
        val pace = Pace(newToday = 0, limit = 20, reviewsDue = 12, dayMinutes = 20, dueMinutes = 3.0, reviewsAhead = 3)
        assertEquals(15, pace.sittingCards)
        assertEquals("About 15 reviews come after, later today.", Suggest.welcomeBackLine(pace))
        assertEquals("1 review comes after, later today.", Suggest.welcomeBackLine(pace.copy(reviewsDue = 1, reviewsAhead = 0)))
        assertNull(Suggest.welcomeBackLine(pace.copy(reviewsDue = 0)))
    }

    @Test
    fun `missing only one day keeps the chapter first`() {
        // Away, nothing is read today yet: reading comes first (#1412).
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 18, afterKana = 0), Suggest.next(pace(reviewsDue = 18, read = false), 18, ch5, easy, anyRead = true, daysAway = 2))
    }

    @Test
    fun `back after days away with nothing due, the chapter comes first`() {
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 0, afterKana = 0, welcomeBack = true), Suggest.next(pace(read = false), 0, ch5, easy, anyRead = true, daysAway = 7))
    }

    @Test
    fun `after three warm-ups in a day Home says that's enough, and day two reads the other two (#1147)`() {
        val warm4 = Candidate("warm4", newWords = 0, teachesGrammar = false)
        fun next(c: Candidate<String>, kind: ReadKind = ReadKind.NEXT): NextUp<String> = NextUp.Read(c, kind, orReview = 0)
        val warmUp = { c: String -> c.startsWith("warm") }
        // Day 1: warm-ups 1 and 2 go straight on to the next; after 3, it's good for today, warm-up 4 kept as the quieter choice.
        assertNull(Suggest.warmUpsDone(next(warm4), warmUp, readToday = 2))
        assertEquals("warm4", Suggest.warmUpsDone(next(warm4), warmUp, readToday = 3))
        // One more taken, the next still waits behind "Good for today".
        assertEquals("warm5", Suggest.warmUpsDone(next(Candidate("warm5", 0, false)), warmUp, readToday = 4))
        // Day 2 starts over: warm-ups 4 and 5, then the stories, which are never held.
        assertNull(Suggest.warmUpsDone(next(warm4), warmUp, readToday = 0))
        assertNull(Suggest.warmUpsDone(next(ch5), warmUp, readToday = 2))
        // A warm-up opened and left is finished, not more; and reviews are never held.
        assertNull(Suggest.warmUpsDone(next(warm4, ReadKind.CONTINUE), warmUp, readToday = 3))
        assertNull(Suggest.warmUpsDone(NextUp.Review(5, backlog = false, orRead = warm4), warmUp, readToday = 3))
    }

    @Test
    fun `a few reviews leading after a chapter give way to the warm-ups' stop, as the finish page's Good for today holds (#1714)`() {
        val warmUp = { c: String -> c.startsWith("warm") }
        // All five warm-ups read today, then Arrival 1 anyway, whose two words are due: the stop holds for the chapter after it.
        val home = Suggest.next(pace(newToday = 2, reviewsDue = 2), 2, ch5, null, anyRead = true)
        assertEquals(NextUp.Review(2, backlog = true, orRead = ch5), home)
        assertEquals(ch5.item, Suggest.warmUpsDone(home, warmUp, readToday = 5, pile = false))
        // A pile, or a return, still leads over it, as it does on the finish page.
        assertNull(Suggest.warmUpsDone(home, warmUp, readToday = 5, pile = true))
        assertNull(Suggest.warmUpsDone(NextUp.Review(2, backlog = true, orRead = ch5, welcomeBack = true), warmUp, readToday = 5, pile = false))
        val stop = pace(newToday = 2, reviewsDue = 2).today(0, warmUps = true)
        assertEquals(listOf(StopLead.GOOD_FOR_TODAY, ReviewsAs.NONE), listOf(stop.lead, stop.reviews))
    }

    @Test
    fun `all five warm-ups read in a day, the stop holds for the chapter after them (#1597)`() {
        val warmUp = { c: String -> c.startsWith("warm") }
        fun next(kind: ReadKind = ReadKind.NEXT): NextUp<String> = NextUp.Read(ch5, kind, orReview = 0)
        // Day 1, all five read: Arrival 1 is for tomorrow, as warm-up 4 and 5 were.
        assertEquals(ch5.item, Suggest.warmUpsDone(next(), warmUp, readToday = 5))
        assertEquals(ch5.item, Suggest.warmUpsDone(next(ReadKind.LESSON), warmUp, readToday = 5))
        // Past the allowance with a warm-up read today, too.
        assertEquals(ch5.item, Suggest.warmUpsDone(next(), warmUp, readToday = 1, pastAllowance = true))
        // A day that read no warm-up never holds the stories, whatever kana practice brought.
        assertNull(Suggest.warmUpsDone(next(), warmUp, readToday = 0, pastAllowance = true))
        // A chapter left part way is finished, not more.
        assertNull(Suggest.warmUpsDone(next(ReadKind.CONTINUE), warmUp, readToday = 5))
    }

    @Test
    fun `today's new kana past the day's allowance make it good for today however few warm-ups that took (#1198)`() {
        val warm4 = Candidate("warm4", newWords = 0, teachesGrammar = false)
        val next: NextUp<String> = NextUp.Read(warm4, ReadKind.NEXT, orReview = 0)
        val warmUp = { c: String -> c.startsWith("warm") }
        assertEquals("warm4", Suggest.warmUpsDone(next, warmUp, readToday = 1, pastAllowance = true))
        assertNull(Suggest.warmUpsDone(next, warmUp, readToday = 1, pastAllowance = false))
        assertNull(Suggest.warmUpsDone(NextUp.Read(warm4, ReadKind.CONTINUE, orReview = 0), warmUp, readToday = 1, pastAllowance = true))
    }

    @Test
    fun `with kana due after a break, kana lead with a welcome back, then the chapter, the reviews after it (#1721)`() {
        val next = Suggest.next(pace(reviewsDue = 73, read = false), 73, ch5, easy, anyRead = true, daysAway = 4)
        assertEquals(KanaFirst(welcomeBack = true, then = next, reviews = 0), Suggest.kanaFirst(next, daysAway = 4))
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 73, afterKana = 0, welcomeBack = true), next)
        // With nothing to read, the kana go on to the reviews in the same sitting, as before.
        val nothing = Suggest.next<String>(pace(reviewsDue = 73, read = false), 73, null, null, anyRead = true, daysAway = 4)
        assertEquals(KanaFirst(welcomeBack = true, then = nothing, reviews = 73), Suggest.kanaFirst(nothing, daysAway = 4))
    }

    @Test
    fun `with kana due and reviews piled up but no break, kana lead without a welcome and the reviews come after`() {
        val next = Suggest.next(pace(reviewsDue = 73), 73, ch5, easy, anyRead = true, daysAway = 1)
        assertEquals(KanaFirst(welcomeBack = false, then = NextUp.Review(73, backlog = true, orRead = ch5), reviews = 73), Suggest.kanaFirst(next, daysAway = 1))
    }

    @Test
    fun `a sitting's time counts the reviews the kana go on to, not just the kana (#842)`() {
        val kana = KanaCounts(new = 0, check = 20, clear = 0, total = 105)
        // 20 checks at 4 s, then 34 cards at 10 s, 12 started yesterday and 22 reviews, with 1 in 8 of each
        // missed and 5 s more to read a miss (#1114, #1321): 20 × 8/7 × 4.625 s + (12 × 2.45 + 22 × 8/7) × 10.625 s = 685 s.
        assertEquals(12, Suggest.sittingMinutes(kana, 34, due = CardsDue(fresh = 12, settled = 22)))
        assertEquals(2, Suggest.sittingMinutes(kana, 0))
        assertEquals(1, Suggest.sittingMinutes(KanaCounts(new = 0, check = 1, clear = 0, total = 105), 0))
    }

    @Test
    fun `with kana due and a few reviews on a normal day, the reviews follow the kana and the chapter is offered`() {
        // After the day's first chapter the reviews lead, so the kana go on to them, the chapter the "or" line (#1714).
        val next = Suggest.next(pace(reviewsDue = 12), 12, ch5, easy, anyRead = true, daysAway = 1)
        assertEquals(KanaFirst(welcomeBack = false, then = NextUp.Review(12, backlog = true, orRead = ch5), reviews = 12), Suggest.kanaFirst(next, daysAway = 1))
        // Before it, the chapter comes after the kana, the reviews waiting for it (#1412).
        val morning = Suggest.next(pace(reviewsDue = 12, read = false), 12, ch5, easy, anyRead = true, daysAway = 1)
        assertEquals(KanaFirst(welcomeBack = false, then = NextUp.Read(ch5, ReadKind.NEXT, 12, afterKana = 0), reviews = 0), Suggest.kanaFirst(morning, daysAway = 1))
    }

    @Test
    fun `with kana due and no reviews, only the chapter is offered after them`() {
        val next = Suggest.next(pace(), 0, ch5, easy, anyRead = true, daysAway = 1)
        assertEquals(KanaFirst(welcomeBack = false, then = NextUp.Read(ch5, ReadKind.NEXT, 0), reviews = 0), Suggest.kanaFirst(next, daysAway = 1))
    }

    @Test
    fun `with only kana due, nothing is offered after them`() {
        assertEquals(KanaFirst<String>(welcomeBack = false, then = null), Suggest.kanaFirst(NextUp.AllRead, daysAway = 0))
        assertEquals(KanaFirst<String>(welcomeBack = true, then = null), Suggest.kanaFirst(NextUp.AllRead, daysAway = 5))
    }

    @Test
    fun `days away counts from the last study day, and is 0 once you study today or never have`() {
        assertEquals(7, Suggest.daysAway(setOf(90L, 93L), 100))
        assertEquals(0, Suggest.daysAway(setOf(93L, 100L), 100))
        assertEquals(0, Suggest.daysAway(emptySet(), 100))
    }

    @Test
    fun `before the day's first chapter, the next chapter comes first, with due reviews as the other option`() {
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 14, afterKana = 0), Suggest.next(pace(reviewsDue = 14, read = false), 14, ch5, easy, anyRead = true))
    }

    @Test
    fun `once a chapter is read today, any reviews due come first, with the next chapter as the other option (#1714)`() {
        // However few: waiting for a pile left whole days with no word reviewed.
        for (due in listOf(1, 3, 14, 49)) {
            assertEquals(NextUp.Review(due, backlog = true, orRead = ch5), Suggest.next(pace(reviewsDue = due), due, ch5, easy, anyRead = true), "$due due")
        }
        // With none due, the chapter.
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 0), Suggest.next(pace(), 0, ch5, easy, anyRead = true))
        // Once a card is answered after the chapter, the next chapter leads again, the rest the "or" line: a card the
        // sitting left for later isn't put back in front of it a minute on. The next chapter read, they lead again.
        val reviewed = pace(reviewsDue = 1).copy(reviewedSinceRead = true)
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 1), Suggest.next(reviewed, 1, ch5, easy, anyRead = true))
        assertEquals(ReviewsAs.NONE, reviewed.today(ch5.newWords).reviews)
        // A pile still leads, as it did.
        assertEquals(NextUp.Review(64, backlog = true, orRead = ch5), Suggest.next(pace(reviewsDue = 64).copy(reviewedSinceRead = true), 64, ch5, easy, anyRead = true))
        // The finish page leads with them too, Next an outlined button under them.
        val stop = pace(newToday = 3, reviewsDue = 3).today(ch5.newWords)
        assertEquals(listOf(false, StopLead.REVIEWS, NextAs.OUTLINED, ReviewsAs.MAIN, StopLead.NEXT), listOf(stop.stopped, stop.lead, stop.next, stop.reviews, stop.homeLead))
    }

    @Test
    fun `a backlog of reviews comes first, with reading as the other option`() {
        assertEquals(NextUp.Review(64, backlog = true, orRead = ch5), Suggest.next(pace(reviewsDue = 64), 64, ch5, easy, anyRead = true))
        // At the day's new-word stop they're the stop's card, as the finish page says Good for today's reason (#1655).
        assertEquals(NextUp.Review(64, backlog = false, orRead = easy, nextWouldPass = true, reason = StopReason.NEW_WORDS), Suggest.next(pace(newToday = 20, reviewsDue = 64), 64, ch5, easy, anyRead = true))
    }

    @Test
    fun `many reviews due today come first without saying catch up, which waits for ones due before today`() {
        val today = Suggest.next(pace(reviewsDue = 90), 90, ch5, easy, anyRead = true)
        assertEquals(false, (today as NextUp.Review).catchUp)
        val behind = Suggest.next(pace(reviewsDue = 90), 90, ch5, easy, anyRead = true, overdue = true)
        assertEquals(NextUp.Review(90, backlog = true, orRead = ch5, catchUp = true), behind)
        // Back after a break it's a welcome, not falling behind: the chapter first, the reviews after it (#1721).
        val back = Suggest.next(pace(reviewsDue = 90, read = false), 90, ch5, easy, anyRead = true, daysAway = 7, overdue = true)
        assertEquals(true, (back as NextUp.Read).welcomeBack)
        val nothingToRead = Suggest.next<String>(pace(reviewsDue = 90, read = false), 90, null, null, anyRead = true, daysAway = 7, overdue = true)
        assertEquals(false, (nothingToRead as NextUp.Review).catchUp)
    }

    @Test
    fun `with the day's guide off, reviews never come first`() {
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 300), Suggest.next(pace(reviewsDue = 300, dayMinutes = 0), 300, ch5, null, anyRead = true))
    }

    @Test
    fun `past today's limit, reviews come first and a chapter with nothing new is the or line`() {
        // The day's stop (#1528): Home's choices are as before, but the easy read is the "or" line, not the card.
        assertEquals(NextUp.Review(14, backlog = false, orRead = easy, nextWouldPass = true, reason = StopReason.NEW_WORDS), Suggest.next(pace(newToday = 18), 14, ch5, easy, anyRead = true))
    }

    @Test
    fun `at the day's stop with nothing due, it's good for today with tomorrow's chapter and the easy read under it`() {
        // As the end page's Good for today said one tap before (#1528), and short of the limit too, as it stops there (#1529).
        assertEquals(NextUp.Done(ch5, orRead = easy, button = StopButton.EASY_READ), Suggest.next(pace(newToday = 17), 0, ch5, easy, anyRead = true))
        assertEquals(NextUp.Done(ch5, orRead = easy, button = StopButton.EASY_READ), Suggest.next(pace(newToday = 20), 0, ch5, easy, anyRead = true))
        // Within the limit the chapter you're on leads as ever.
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 0), Suggest.next(pace(newToday = 16), 0, ch5, easy, anyRead = true))
        // Kana due lead, with the easy read still there to read first.
        assertEquals(NextUp.Done(ch5, orRead = easy, button = StopButton.EASY_READ), Suggest.kanaFirst(Suggest.next(pace(newToday = 20), 0, ch5, easy, anyRead = true), daysAway = 0).then)
    }

    @Test
    fun `after a day of reviews, it's good for today with tomorrow's chapter to read now, and no easy read`() {
        // #1611: today's kana, word cards and reading took the day's 20 minutes, with a chapter read (#1655).
        val reviewed = Pace(4, 20, 0, 20, minutesToday = 20.0, readToday = true)
        // With the day's time used, no easy read is offered: "Time left?" under "A full day's study." contradicted it (#1882).
        // A short one leads tomorrow's chapter once the day's time is used (#1967); a long one doesn't.
        val done = NextUp.Done(ch5, orRead = easy, button = StopButton.SHORT_READ)
        assertEquals(done, Suggest.next(reviewed, 0, ch5, easy, anyRead = true))
        assertEquals(NextUp.Done(ch5, orRead = easy.copy(short = false)), Suggest.next(reviewed, 0, ch5, easy.copy(short = false), anyRead = true))
        assertEquals(null, done.easyRead)
        // It's still offered, as a plain line, when it's a short read (#1882, Lesson Planner); a long one isn't.
        assertEquals(easy, done.shortRead)
        assertEquals(null, NextUp.Done(ch5, orRead = easy.copy(short = false)).shortRead)
        assertEquals(null, NextUp.Done(ch5, orRead = easy, button = StopButton.EASY_READ).shortRead)
        assertEquals(NextUp.Done(ch5, orRead = ch5), Suggest.next(reviewed, 0, ch5, null, anyRead = true))
        // Nor tomorrow's chapter when it's an easy read itself: it's offered to read now, not as time left.
        val easyNext = ch5.copy(newWords = 0)
        assertEquals(null, (Suggest.next(reviewed.copy(stopShown = true), 0, easyNext, null, anyRead = true) as NextUp.Done).easyRead)
        // Cards still due keep for tomorrow: a sitting started now would end at once (#1412), so Good for today leads.
        assertEquals(done, Suggest.next(reviewed.copy(reviewsDue = 3), 3, ch5, easy, anyRead = true))
        // Once Keep reviewing is chosen they lead as the stop's card, and the line doesn't blame new words.
        assertEquals(
            NextUp.Review(3, backlog = false, orRead = easy, nextWouldPass = false, reason = StopReason.REVIEWS),
            Suggest.next(reviewed.copy(reviewsDue = 3, keepReviewing = true), 3, ch5, easy, anyRead = true),
        )
        // With only an easy read open, it's tomorrow's too: reading it spends the day's time as any chapter does (#1905).
        assertEquals(NextUp.Done(easy, easy), Suggest.next(reviewed, 0, null, easy, anyRead = true))
        // Past the new words as well, the day's time used, no easy read either.
        assertEquals(done, Suggest.next(reviewed.copy(newToday = 18), 0, ch5, easy, anyRead = true))
        // A little short, or with nothing read today however long the reviews, the chapter leads as ever.
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 0), Suggest.next(reviewed.copy(minutesToday = 40.0, readToday = false), 0, ch5, easy, anyRead = true))
        assertEquals(NextUp.Read(ch5, ReadKind.NEXT, 0), Suggest.next(reviewed.copy(minutesToday = 19.9), 0, ch5, easy, anyRead = true))
        // With a backlog too it's Good for today: the pile keeps for tomorrow, the most at risk first (#1412).
        assertEquals(done, Suggest.next(reviewed.copy(reviewsDue = 60), 60, ch5, easy, anyRead = true))
        // The day's time is never used on a day back, as nothing's done yet; a break never lifts the stop.
        assertEquals(done, Suggest.next(reviewed.copy(reviewsDue = 60), 60, ch5, easy, anyRead = true, daysAway = 7))
        // Short of the stop, a backlog leads as ever.
        assertTrue((Suggest.next(reviewed.copy(reviewsDue = 60, minutesToday = 0.0), 60, ch5, easy, anyRead = true) as NextUp.Review).backlog)
    }

    @Test
    fun `the easy read is another story's chapter with nothing new, else yours when it has no word or lesson (#1634)`() {
        val mine = Candidate("mine", newWords = 0, teachesGrammar = false)
        assertEquals(easy, Suggest.easyRead(mine, easy))
        assertEquals(mine, Suggest.easyRead(mine, null))
        // "No new words" has to be true, and a lesson is something new.
        assertNull(Suggest.easyRead(ch5, null))
        assertNull(Suggest.easyRead(mine.copy(teachesGrammar = true), null))
    }

    @Test
    fun `with no open chapter to stop before, reviews due lead it, and else a chapter with nothing new still leads`() {
        // After a chapter today the reviews lead, the easy read under them (#1714); before one, the easy read.
        assertEquals(NextUp.Review(14, backlog = true, orRead = easy), Suggest.next(pace(newToday = 20), 14, null, easy, anyRead = true))
        assertEquals(NextUp.Read(easy, ReadKind.NOTHING_NEW, 14, afterKana = 0), Suggest.next(pace(newToday = 20, read = false), 14, null, easy, anyRead = true))
        assertEquals(NextUp.Read(easy, ReadKind.NOTHING_NEW, 0), Suggest.next(pace(newToday = 20), 0, null, easy, anyRead = true))
    }

    @Test
    fun `past the limit with nothing new open, reviews lead with the next chapter under them`() {
        // The next chapter is never locked by the stop, so it's the quiet line under the reviews (#1700).
        assertEquals(NextUp.Review(14, backlog = false, orRead = null, nextWouldPass = true, reason = StopReason.NEW_WORDS, readOn = ch5), Suggest.next(pace(newToday = 20), 14, ch5, null, anyRead = true))
        // Said so even short of the limit, so Home's card doesn't call today's new words in under "17 of about 20" (#1472).
        assertTrue((Suggest.next(pace(newToday = 17), 14, ch5, null, anyRead = true) as NextUp.Review).nextWouldPass)
    }

    @Test
    fun `past the limit with nothing open or due, it's done for today`() {
        // Tomorrow's chapter is still there to read now, so Home is never left with nothing to tap (#1639).
        assertEquals(NextUp.Done(ch5, orRead = ch5), Suggest.next(pace(newToday = 20), 0, ch5, null, anyRead = true))
        assertEquals(NextUp.Done(ch5, orRead = ch5), Suggest.next(pace(newToday = 17), 0, ch5, null, anyRead = true))
    }

    @Test
    fun `with every chapter read and nothing due, everything is read`() {
        assertEquals(NextUp.AllRead, Suggest.next(pace(), 0, null, null, anyRead = true))
    }

    @Test
    fun `a chapter with nothing new fits even past the limit`() {
        val quiet = Candidate("ch6", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Read(quiet, ReadKind.NEXT, 0), Suggest.next(pace(newToday = 25), 0, quiet, easy, anyRead = true))
    }

    @Test
    fun `the first chapter starts, a half-read one continues, and grammar comes first`() {
        assertEquals(ReadKind.START, (Suggest.next(pace(), 0, ch5, null, anyRead = false) as NextUp.Read).kind)
        val half = ch5.copy(resumePage = 3)
        assertEquals(ReadKind.CONTINUE, (Suggest.next(pace(), 0, half, null, anyRead = false) as NextUp.Read).kind)
        // Left on its first page, it's still a chapter to finish rather than to start.
        val left = ch5.copy(opened = true)
        assertEquals(ReadKind.CONTINUE, (Suggest.next(pace(), 0, left, null, anyRead = false) as NextUp.Read).kind)
        val lesson = ch5.copy(teachesGrammar = true)
        assertEquals(ReadKind.LESSON, (Suggest.next(pace(), 0, lesson, null, anyRead = true) as NextUp.Read).kind)
    }

    @Test
    fun `a chapter left part way, even on its first page, is unfinished, and one not yet opened isn't`() {
        assertEquals(null, Suggest.unfinished(ch5))
        assertEquals(null, Suggest.unfinished<String>(null))
        val left = ch5.copy(opened = true)
        assertEquals(left, Suggest.unfinished(left))
        val half = ch5.copy(opened = true, resumePage = 3)
        assertEquals(half, Suggest.unfinished(half))
    }

    // ------------------------------------------------------------ word history

    @Test
    fun `words count as seen from their first day and known or mastered from the review that got them there`() {
        val started = mapOf(1L to 10L, 2L to 11L)
        val changes = listOf(
            MasteryChange(1, 12, 0, 45),
            MasteryChange(1, 14, 45, 72),
            MasteryChange(2, 13, 0, 20),
        )
        val days = WordHistory.days(started, emptyMap(), changes, from = 10, to = 15)
        assertEquals(listOf(1, 2, 2, 2, 2, 2), days.map { it.seen })
        assertEquals(listOf(0, 0, 1, 1, 1, 1), days.map { it.known })
        assertEquals(listOf(0, 0, 0, 0, 1, 1), days.map { it.mastered })
    }

    @Test
    fun `a missed review takes a word back out of known`() {
        val changes = listOf(MasteryChange(1, 11, 0, 50), MasteryChange(1, 13, 50, 30))
        val days = WordHistory.days(mapOf(1L to 10L), emptyMap(), changes, from = 10, to = 14)
        assertEquals(listOf(0, 1, 1, 0, 0), days.map { it.known })
    }

    @Test
    fun `words with no first day count from the start at their mastery, until a review changes it`() {
        val started = mapOf(1L to null, 2L to null)
        val mastery = mapOf(1L to 75, 2L to 50)
        val changes = listOf(MasteryChange(2, 12, 50, 72))
        val days = WordHistory.days(started, mastery, changes, from = 10, to = 13)
        assertEquals(listOf(2, 2, 2, 2), days.map { it.seen })
        assertEquals(listOf(2, 2, 2, 2), days.map { it.known })
        assertEquals(listOf(1, 1, 2, 2), days.map { it.mastered })
    }

    @Test
    fun `words started before the range count on its first day`() {
        val days = WordHistory.days(mapOf(1L to 2L), emptyMap(), listOf(MasteryChange(1, 5, 0, 40)), from = 10, to = 11)
        assertEquals(listOf(WordDay(10, 1, 1, 0), WordDay(11, 1, 1, 0)), days)
    }

    @Test
    fun `a level's word is met when first answered, an imported one when first answered or read`() {
        val words = listOf(
            StartedWord(1, 10, 50, StartSource.LEVEL),
            StartedWord(2, 10, 70, StartSource.IMPORT),
            StartedWord(3, 10, 50, StartSource.LEVEL),
            StartedWord(4, 12, 0, StartSource.STORY),
            StartedWord(5, 12, 40, StartSource.KNOWN),
            StartedWord(6, null, 0, StartSource.STORY),
        )
        val changes = listOf(
            MasteryChange(1, 10, 0, 50, LogKind.KNOWN),
            MasteryChange(2, 10, 0, 70, LogKind.KNOWN),
            MasteryChange(3, 10, 0, 50, LogKind.KNOWN),
            MasteryChange(1, 13, 50, 52, LogKind.READ),
            MasteryChange(2, 14, 70, 75),
            MasteryChange(1, 14, 52, 60),
            MasteryChange(2, 15, 75, 76, LogKind.READ),
        )
        assertEquals(mapOf(1L to 14L, 2L to 14L, 4L to 12L, 5L to 12L, 6L to null), WordHistory.met(words, changes))
        val read = listOf(MasteryChange(2, 15, 70, 72, LogKind.READ))
        assertEquals(15L, WordHistory.met(words, read)[2L])
    }

    @Test
    fun `a level fill alone adds nothing to the words graph`() {
        val words = listOf(StartedWord(1, 10, 50, StartSource.LEVEL), StartedWord(2, 10, 0, StartSource.STORY))
        val changes = listOf(MasteryChange(1, 10, 0, 50, LogKind.KNOWN), MasteryChange(1, 12, 50, 55))
        val days = WordHistory.days(WordHistory.met(words, changes), emptyMap(), changes, from = 10, to = 12)
        assertEquals(listOf(1, 1, 2), days.map { it.seen })
        assertEquals(listOf(0, 0, 1), days.map { it.known })
    }

    @Test
    fun `stories showing a level's words are no progress this week`() {
        val words = (1L..150L).map { StartedWord(it, 10, 50, StartSource.LEVEL) } + StartedWord(200, 11, 0, StartSource.STORY)
        val changes = (1L..150L).map { MasteryChange(it, 10, 0, 50, LogKind.KNOWN) } + (1L..150L).map { MasteryChange(it, 11, 50, 52, LogKind.READ) }
        val met = WordHistory.met(words, changes)
        assertEquals(listOf(WordDay(10, 0, 0, 0), WordDay(11, 1, 0, 0)), WordHistory.days(met, emptyMap(), changes, from = 10, to = 11))
        assertEquals("Plus 150 from your N5 level", WordHistory.waiting(words, met).line(5))
    }

    @Test
    fun `filled and imported words wait for a line under the totals until they're met`() {
        val words = listOf(
            StartedWord(1, 10, 50, StartSource.LEVEL),
            StartedWord(2, 10, 50, StartSource.LEVEL),
            StartedWord(3, 10, 70, StartSource.IMPORT),
            StartedWord(4, 12, 0, StartSource.STORY),
        )
        val changes = listOf(MasteryChange(1, 10, 0, 50, LogKind.KNOWN), MasteryChange(2, 12, 50, 55))
        val waiting = WordHistory.waiting(words, WordHistory.met(words, changes))
        assertEquals(Waiting(level = 1, imported = 1), waiting)
        assertEquals("Plus 1 from your N5 level and 1 imported", waiting.line(5))
        assertEquals("Plus 667 from your N5 level", Waiting(667, 0).line(5))
        assertEquals("Plus 40 imported", Waiting(0, 40).line(ReadLevel.NONE))
        assertEquals("Plus 3 from your level", Waiting(3, 0).line(ReadLevel.NONE))
        assertNull(Waiting(0, 0).line(5))
    }

    // ------------------------------------------------------------ recent

    @Test
    fun `recent items run newest first, a day's grammar before its words`() {
        val words = listOf("店長" to 12L, "面接" to 12L, "明日" to 10L)
        val grammar = listOf("～たい" to 11L, "～て" to 12L)
        assertEquals(listOf("～て", "店長", "面接", "～たい", "明日") to 0, Recent.pick(words, grammar, shown = 8))
    }

    @Test
    fun `words met on one day keep the order they're given in`() {
        val words = listOf("newest" to 12L, "older" to 12L, "oldest" to 10L)
        assertEquals(listOf("newest", "older", "oldest") to 0, Recent.pick(words, emptyList(), shown = 8))
    }

    @Test
    fun `grammar is never left out, and words fill the rest`() {
        val words = listOf("a" to 5L, "b" to 4L, "c" to 3L)
        val grammar = listOf("x" to 1L, "y" to 2L)
        assertEquals(listOf("a", "y", "x") to 2, Recent.pick(words, grammar, shown = 3))
        assertEquals(listOf("y", "x") to 3, Recent.pick(words, grammar, shown = 1))
    }

    // ------------------------------------------------------------ streak

    @Test
    fun `a streak runs to today, or to yesterday while today is empty`() {
        assertEquals(3, Streak.current(setOf(8L, 9L, 10L), today = 10))
        assertEquals(3, Streak.current(setOf(7L, 8L, 9L), today = 10))
        assertNull(Streak.note(setOf(8L, 9L, 10L), today = 10))
    }

    @Test
    fun `one missed day is a rest day and keeps the streak, adding nothing (#1943)`() {
        // Studied 1 to 12, missed 13: on day 14, before studying, the 12 days hold.
        val twelve = (1L..12L).toSet()
        assertEquals(12, Streak.current(twelve, today = 14))
        assertTrue(Streak.restedYesterday(twelve, today = 14))
        assertEquals("Yesterday was a rest day. One rest day won't break your streak.", Streak.note(twelve, today = 14))
        // A rest day inside the run is bridged too.
        assertEquals(2, Streak.current(setOf(8L, 10L), today = 10))
        assertEquals(4, Streak.current(setOf(5L, 6L, 8L, 9L), today = 10))
    }

    @Test
    fun `studying after a rest day carries the streak on`() {
        val back = (1L..12L).toSet() + 14L
        assertEquals(13, Streak.current(back, today = 14))
        assertTrue(Streak.restedYesterday(back, today = 14))
        // The next day, yesterday was studied: no rest day to mention.
        assertEquals(13, Streak.current(back, today = 15))
        assertFalse(Streak.restedYesterday(back, today = 15))
        assertNull(Streak.note(back, today = 15))
    }

    @Test
    fun `two missed days in a row end it, and Home offers a new one, never 0 days`() {
        val twelve = (1L..12L).toSet()
        assertEquals(0, Streak.current(twelve, today = 15))
        assertFalse(Streak.restedYesterday(twelve, today = 15))
        assertEquals("Start a new streak today.", Streak.note(twelve, today = 15))
        // Two missed days inside the run end it there: only the days after them count.
        assertEquals(2, Streak.current(setOf(5L, 6L, 9L, 10L), today = 10))
        assertEquals(1, Streak.current(twelve + 15L, today = 15))
        assertNull(Streak.note(twelve + 15L, today = 15))
        assertEquals("Start a streak today.", Streak.note(emptySet(), today = 15))
    }

    @Test
    fun `a first study day's yesterday was before the app, not a rest day`() {
        assertEquals(1, Streak.current(setOf(10L), today = 10))
        assertFalse(Streak.restedYesterday(setOf(10L), today = 10))
        assertNull(Streak.note(setOf(10L), today = 10))
    }

    @Test
    fun `a long streak counts every day, and studying every other day keeps it`() {
        assertEquals(400, Streak.current((1L..400L).toSet(), today = 400))
        assertEquals(50, Streak.current((1L..99L step 2).toSet(), today = 100))
    }

    @Test
    fun `the days are study days, turning at the learner's new-day hour`() {
        val clock = StudyClock(ZoneOffset.UTC, rolloverHour = 4)
        fun at(date: String, time: String) = clock.dayOf(LocalDateTime.parse("${date}T$time").toInstant(ZoneOffset.UTC).toEpochMilli())
        // Studied Monday evening and again at 2am Wednesday, which is still Tuesday's study day: no day missed.
        val days = setOf(at("2026-10-12", "20:00"), at("2026-10-14", "02:00"))
        val wednesday = at("2026-10-14", "09:00")
        assertEquals(2, Streak.current(days, wednesday))
        assertFalse(Streak.restedYesterday(days, wednesday))
        // Studied only at 5am Wednesday instead: Tuesday was a rest day.
        val late = setOf(at("2026-10-12", "20:00"), at("2026-10-14", "05:00"))
        assertEquals(2, Streak.current(late, wednesday))
        assertTrue(Streak.restedYesterday(late, wednesday))
        // Nothing by 3:59am Thursday is still Wednesday: the streak holds until the new day starts at 4.
        val monday = setOf(at("2026-10-12", "20:00"))
        assertEquals(1, Streak.current(monday, at("2026-10-15", "03:59")))
        assertEquals(0, Streak.current(monday, at("2026-10-15", "04:00")))
    }

    @Test
    fun `weeks start on Monday`() {
        val saturday = LocalDate.parse("2026-10-17").toEpochDay()
        assertEquals(LocalDate.parse("2026-10-12").toEpochDay(), Streak.weekOf(saturday))
        assertEquals(LocalDate.parse("2026-10-12").toEpochDay(), Streak.weekOf(LocalDate.parse("2026-10-12").toEpochDay()))
    }

    @Test
    fun allChipsShowWhenTheyFit() {
        assertEquals(3, Recent.fitting(listOf(30f, 30f, 30f), maxWidth = 100f, gap = 5f, lines = 2) { 20f })
    }

    @Test
    fun chipsStopAtTwoLinesWithRoomForMore() {
        // Two 45s fill a line of 100, so four fill two lines; the fifth needs a "+N", which takes the fourth's place.
        val widths = List(6) { 45f }
        assertEquals(3, Recent.fitting(widths, maxWidth = 100f, gap = 5f, lines = 2) { 20f })
    }

    @Test
    fun aWideMoreChipCanPushOutSeveral() {
        assertEquals(2, Recent.fitting(List(6) { 30f }, maxWidth = 100f, gap = 5f, lines = 1) { 30f })
    }

    @Test
    fun `recent shows the week up to the last day you learned something, even after a break`() {
        assertEquals(94L, Recent.from(listOf(90L, 100L), today = 100, days = 7))
        assertEquals(86L, Recent.from(listOf(80L, 92L), today = 100, days = 7))
        assertEquals(94L, Recent.from(emptyList(), today = 100, days = 7))
    }

    // ------------------------------------------------------------ chapters added behind you

    @Test
    fun `a chapter is behind you when it's unread and a later one in its story is read`() {
        assertEquals(listOf(21), AddedChapters.behind((19..23).toList()) { it != 21 && it < 23 })
        assertEquals(emptyList(), AddedChapters.behind((1..5).toList()) { it <= 3 })
        assertEquals(emptyList(), AddedChapters.behind((1..5).toList()) { false })
    }

    @Test
    fun `a chapter added behind you is new once, until it's surfaced`() {
        val all = listOf("19", "20", "22", "23")
        // Read up to 22, so 23 is next and nothing is behind.
        val first = AddedChapters.of(all, emptySet(), emptySet(), null)
        assertEquals(emptySet(), first.added)
        assertEquals(all.toSet(), first.listed)
        // An update adds 21 behind you.
        val update = AddedChapters.of(all + "21", setOf("21"), setOf("21"), first.listed)
        assertEquals(setOf("21"), update.added)
        assertEquals(all.toSet(), update.listed, "not listed until it's surfaced")
        val shown = AddedChapters.surfaced(update.listed, listOf("21"))
        assertEquals(emptySet(), AddedChapters.of(all + "21", setOf("21"), setOf("21"), shown).added)
    }

    @Test
    fun `an added chapter that's locked waits to be surfaced until it opens`() {
        val listed = setOf("19", "20", "22", "23")
        assertEquals(emptySet(), AddedChapters.of(listed + "21", setOf("21"), emptySet(), listed).added)
        assertEquals(setOf("21"), AddedChapters.of(listed + "21", setOf("21"), setOf("21"), listed).added)
    }

    @Test
    fun `with no record yet, a chapter already behind you is new, and one added at the end never is`() {
        assertEquals(setOf("21"), AddedChapters.of(listOf("20", "21", "22"), setOf("21"), setOf("21"), null).added)
        val listed = setOf("20", "21", "22")
        val appended = AddedChapters.of(listed + "23", emptySet(), emptySet(), listed)
        assertEquals(emptySet(), appended.added)
        assertEquals(listed + "23", appended.listed)
    }

    @Test
    fun `chapters added after a story you'd finished are new, and only then`() {
        val sora = (1..8).map { "sora/$it" }
        // You'd read its one chapter; the update brings 2 to 8.
        assertEquals(sora.drop(1), AddedChapters.appended(sora, { it }, { it == "sora/1" }, setOf("sora/1")))
        // Not finished then: you'll come to them in order.
        assertEquals(emptyList(), AddedChapters.appended(sora, { it }, { false }, setOf("sora/1", "sora/2")))
        // A story you hadn't started, or no record yet.
        assertEquals(emptyList(), AddedChapters.appended(sora, { it }, { false }, emptySet()))
        assertEquals(emptyList(), AddedChapters.appended(sora, { it }, { true }, null))
    }

    @Test
    fun `appended chapters stay out of the record until surfaced`() {
        val listed = setOf("sora/1")
        val all = (1..8).map { "sora/$it" }
        val appended = all.drop(1).toSet()
        val update = AddedChapters.of(all, emptySet(), setOf("sora/2"), listed, appended)
        assertEquals(setOf("sora/2"), update.added, "only the open one")
        assertEquals(listed, update.listed)
        val shown = AddedChapters.surfaced(update.listed, appended)
        assertEquals(emptyList(), AddedChapters.appended(all, { it }, { it == "sora/1" }, shown))
    }

    @Test
    fun `an added chapter leads Home as a new chapter, not a jump back`() {
        val added = Candidate("21", newWords = 3, teachesGrammar = true, added = true)
        assertEquals(NextUp.Read(added, ReadKind.ADDED, 0), Suggest.next(pace(), 0, added, null, anyRead = true))
    }

    @Test
    fun `an easy read leads only with no open next chapter, so it never blames the day's allowance`() {
        val big = Candidate("big", newWords = 10, teachesGrammar = false)
        // An open next chapter past the allowance is the day's stop, with the easy read under it (#1528).
        assertEquals(NextUp.Done(big, orRead = easy, button = StopButton.EASY_READ), Suggest.next(pace(newToday = 19), 0, big, easy, anyRead = true))
        assertEquals(NextUp.Read(easy, ReadKind.NOTHING_NEW, 0), Suggest.next(pace(newToday = 19), 0, null, easy, anyRead = true))
    }

    // ------------------------------------------------------------ the Review tab follows Home (#1944)

    @Test
    fun `before the day's first chapter the reviews wait for the chapter Home leads with`() {
        val morning = pace(reviewsDue = 31, read = false)
        val home = Suggest.next(morning, 31, ch5, null, anyRead = true)
        assertEquals(ch5, Suggest.readsBeforeReviews(home, morning))
        // A pile waits for it too: reading comes first (#1412).
        val pile = pace(reviewsDue = 120, read = false)
        assertEquals(ch5, Suggest.readsBeforeReviews(Suggest.next(pile, 120, ch5, null, anyRead = true), pile))
    }

    @Test
    fun `once a chapter is read today the reviews lead the tab, as they lead Home`() {
        val afternoon = pace(reviewsDue = 31)
        val home = Suggest.next(afternoon, 31, ch5, null, anyRead = true)
        assertTrue(home is NextUp.Review)
        assertNull(Suggest.readsBeforeReviews(home, afternoon))
    }

    @Test
    fun `with nothing to read the reviews lead the tab even before any chapter`() {
        val morning = pace(reviewsDue = 31, read = false)
        val home = Suggest.next<String>(morning, 31, null, null, anyRead = true)
        assertTrue(home is NextUp.Review)
        assertNull(Suggest.readsBeforeReviews(home, morning))
    }
}
