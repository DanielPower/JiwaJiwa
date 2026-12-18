package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoryPathTest {
    private val ids = mapOf("猫" to 1L, "犬" to 2L, "魚" to 3L, "好き" to 4L, "食べる" to 5L)
    private val reader = Reader { text, reading -> ids[text]?.let { LexiconMatch(it, reading.orEmpty()) } }

    @Test
    fun `a story counts each word once, and skips grammar and names`() {
        val words = StoryPath.words(reader.read("タマは猫が好きです。猫は魚を食べます。"))
        assertEquals(listOf("猫", "好き", "魚", "食べる"), words.map { it.lemma })
    }

    @Test
    fun `words with no dictionary entry always count as new`() {
        val words = needs("猫はりんごを食べます。").words
        val new = StoryPath.newWords(words) { it == 1L || it == 5L }
        assertEquals(listOf("りんご"), new.map { it.lemma })
    }

    private fun needs(body: String, teaches: List<String> = emptyList()) =
        StoryPath.needs(PathStory("x", "A title in English", body, emptyList(), teaches), reader.read(body))

    @Test
    fun `a step needs its grammar, but not its English title's`() {
        val n = needs("猫と犬です。")
        assertEquals(setOf("to", "desu"), n.grammar)
        assertEquals(setOf("wa", "desu"), needs("猫は犬です。").grammar)
    }

    @Test
    fun `the new word allowance is 3 percent of running words, and at least 3`() {
        fun allowance(running: Int) = StepNeeds(emptyList(), running, emptySet(), emptySet()).allowance
        assertEquals(3, allowance(10))
        assertEquals(3, allowance(133))
        assertEquals(6, allowance(200))
        assertEquals(30, allowance(1000))
    }

    @Test
    fun `locked chapters say what opens them, grammar first, else the most words any needs`() {
        fun gap(words: Int, grammar: List<String> = emptyList()) = StepGap(List(words) { StepWord(it.toLong(), "w$it") }, grammar, 3)
        val none = { _: Int -> emptyList<Pair<String, String?>>() }
        assertEquals("when you\'ve learned 4 more of their words", StoryPath.opensAfter(listOf(gap(5), gap(7)), none))
        assertEquals("when you\'ve learned 1 more of its words", StoryPath.opensAfter(listOf(gap(4)), none))
        // The lesson the first grammar-locked chapter waits on, with the open chapter that brings it in when there's one.
        val te = { i: Int -> if (i == 1) listOf("～て" to "Arrival 7") else emptyList() }
        assertEquals("after the ～て lesson in Arrival 7", StoryPath.opensAfter(listOf(gap(9), gap(2, listOf("te", "own"))), te))
        assertEquals("after the よ lesson", StoryPath.opensAfter(listOf(gap(2, listOf("yo", "own"))), { listOf("よ" to null) }))
        // One topic it brings in itself doesn't lock it: its words do.
        assertEquals("when you\'ve learned 6 more of its words", StoryPath.opensAfter(listOf(gap(9, listOf("te"))), none))
        // A point with no lesson to name falls back to the words.
        assertEquals("when you\'ve learned 6 more of its words", StoryPath.opensAfter(listOf(gap(9, listOf("odd", "other"))), none))
        assertNull(StoryPath.opensAfter(listOf(gap(1, listOf("odd", "other"))), none))
    }

    @Test
    fun `a story card names the first locked chapter's own lessons, not a later chapter's`() {
        // Chapter 1 waits on ～た; chapter 2 waits on が, which chapter 1 brings in itself.
        val first = StepGap(emptyList(), listOf("ga", "ta"), 3)
        val second = StepGap(emptyList(), listOf("ga", "wa"), 3)
        val locking = listOf(listOf("～た" to "Narita"), listOf("が" to null, "は" to null))
        assertEquals("after the ～た lesson in Narita", StoryPath.opensAfter(listOf(first, second)) { locking[it] })
    }

    @Test
    fun `a story card's lock line names only the first chapters locked the same way`() {
        fun words(n: Int) = StepGap(List(n) { StepWord(it.toLong(), "w$it") }, emptyList(), 3)
        fun grammar(n: Int) = StepGap(List(n) { StepWord(it.toLong(), "w$it") }, listOf("a", "b", "c"), 3)
        // Yuki's Song: chapter 1 waits on words, chapter 2 on lessons; the line is about chapter 1 alone (#655).
        val yuki = listOf(words(6), grammar(2))
        assertEquals(1, StoryPath.lockRun(yuki))
        assertEquals("when you\'ve learned 3 more of its words", StoryPath.opensAfter(yuki.take(StoryPath.lockRun(yuki))) { emptyList() })
        // And the other way round: a lesson's chapter isn't followed by one only words lock.
        assertEquals(1, StoryPath.lockRun(listOf(grammar(0), words(5))))
        assertEquals(2, StoryPath.lockRun(listOf(words(5), words(7), grammar(0))))
        assertEquals(2, StoryPath.lockRun(listOf(grammar(0), grammar(4))))
        assertEquals(0, StoryPath.lockRun(emptyList()))
    }

    @Test
    fun `a chapter missing one, two or three topics, or a gated one, says how many lessons it waits on`() {
        // Its own topic and one other: the other.
        assertEquals(Waits.One("ta"), StepGap(emptyList(), listOf("ga", "ta"), 3).waits(listOf("ta")))
        // Two it doesn't bring in: meeting either opens it.
        assertEquals(Waits.Either("tara", "nakya"), StepGap(emptyList(), listOf("nakya", "tara"), 3).waits(listOf("tara", "nakya")))
        // Three: any two.
        assertEquals(Waits.Some(2, 3), StepGap(emptyList(), listOf("a", "b", "c"), 3).waits(listOf("a", "b", "c")))
        // Gated: the count, whatever else.
        assertEquals(Waits.Gate, StepGap(emptyList(), listOf("ba"), 3, gated = listOf("ba")).waits(listOf("ba")))
        // Not locked by grammar: nothing.
        assertNull(StepGap(emptyList(), listOf("ga"), 3).waits(emptyList<String>()))
        assertEquals("at 400 common words", StoryPath.opensAfter(listOf(StepGap(emptyList(), listOf("ba"), 3, gated = listOf("ba")))) { listOf("～ば" to null) })
        assertEquals("after the ～たら or ～なきゃ lesson", StoryPath.opensAfter(listOf(StepGap(emptyList(), listOf("a", "b"), 3))) { listOf("～たら" to "x", "～なきゃ" to null) })
        assertEquals("after 2 of 3 lessons", StoryPath.opensAfter(listOf(StepGap(emptyList(), listOf("a", "b", "c"), 3))) { listOf("A" to null, "B" to null, "C" to null) })
    }

    @Test
    fun `a topic met before a chapter you then left moves to the chapter you finish first that uses it`() {
        val first = mapOf("tara" to "band/if-we-win", "ga" to "arrival/which-way")
        // Back out of If we win after its lesson, and finish The video, which uses ～たら too.
        val moved = GrammarFirst.moved(first, "band/the-video", setOf("tara", "ga"), read = setOf("arrival/which-way"))
        assertEquals(mapOf("tara" to "band/the-video", "ga" to "arrival/which-way"), moved)
        assertEquals("tara", GrammarFirst.broughtIn(moved, "band/the-video"))
        assertNull(GrammarFirst.broughtIn(moved, "band/if-we-win"))
        // Finishing the chapter it was met before keeps it there.
        assertEquals(first, GrammarFirst.moved(first, "band/if-we-win", setOf("tara"), read = emptySet()))
        // A topic the chapter doesn't use, or one never met before a chapter, doesn't move.
        assertEquals(first, GrammarFirst.moved(first, "band/the-video", setOf("node"), read = emptySet()))
        // Read while it's still to move, The video shows ～たら as new, as finishing it will move it there.
        assertEquals("tara", GrammarFirst.shownIn(first, "band/the-video", setOf("tara", "ga"), read = setOf("arrival/which-way")))
        assertEquals("tara", GrammarFirst.shownIn(first, "band/if-we-win", setOf("tara"), read = emptySet()))
        assertNull(GrammarFirst.shownIn(first, "band/the-video", setOf("tara"), read = setOf("band/if-we-win")))
        assertEquals(first, GrammarFirst.parse(GrammarFirst.format(first)))
        assertEquals(emptyMap(), GrammarFirst.parse(null))
    }

    private fun topic(id: String, vararg points: String, early: Boolean = false) =
        GrammarTopic(id, id, id, points.toList(), "", PathStory("grammar/$id", id, "", emptyList()), early = early)

    private val topics = StoryCatalog(emptyList(), listOf(topic("wa", "wa"), topic("da", "desu"), topic("to", "to")))

    @Test
    fun `a topic met before a point joined it counts that point met too`() {
        // ～たらいいな joined ～たら's topic after learners had met it (#2118): no chapter asks for its lesson again.
        val catalog = StoryCatalog(emptyList(), listOf(topic("tara", "tara", "tara-ii"), topic("da", "desu")))
        assertEquals(setOf("tara", "tara-ii", "wa"), catalog.wholeTopics(setOf("tara", "wa")))
        assertEquals(emptySet(), catalog.wholeTopics(emptySet()))
        assertTrue(StoryPath.gap(needs("早く来たらいいな。"), { true }, catalog.wholeTopics(setOf("tara")), catalog).grammar.none { it.startsWith("tara") })
    }

    @Test
    fun `a chapter opens with one topic you haven't met, whose lesson comes before it, but not two`() {
        val story = needs("猫は犬です。")
        val none = StoryPath.gap(story, { true }, emptySet(), topics)
        assertEquals(listOf("desu", "wa"), none.grammar)
        assertEquals(listOf("da", "wa"), none.topics)
        assertFalse(none.ready)
        assertNull(none.lesson)
        val one = StoryPath.gap(story, { true }, setOf("wa"), topics)
        assertTrue(one.ready)
        assertEquals("da", one.lesson)
        val met = StoryPath.gap(story, { true }, setOf("wa", "desu"), topics)
        assertTrue(met.ready)
        assertNull(met.lesson)
        // Too many new words: the lesson alone doesn't open it.
        assertFalse(StoryPath.gap(story, { false }, setOf("wa"), topics).copy(allowance = 1).ready)
    }

    @Test
    fun `grammar locks a chapter only past the one lesson it can bring in, and a kept-open chapter still gets one`() {
        val story = needs("猫は犬です。")
        val one = StoryPath.gap(story, { false }, setOf("wa"), topics).copy(allowance = 1)
        assertFalse(one.ready)
        assertFalse(one.grammarLocked)
        assertNull(one.lesson)
        assertEquals("da", one.keptOpenLesson(own = null))
        val two = StoryPath.gap(story, { true }, emptySet(), topics)
        assertTrue(two.grammarLocked)
        assertEquals("da", two.keptOpenLesson(own = null))
        assertEquals("wa", two.keptOpenLesson(own = "wa"))
    }

    @Test
    fun `a chapter missing two topics is locked by the one it doesn't bring in itself`() {
        // Arrival 3 brings in が and needs Narita's ～た; it waits on ～た.
        val which = StepGap(emptyList(), listOf("ga", "ta"), 3)
        assertEquals(listOf("ta"), which.locking(own = "ga"))
        assertEquals(listOf("ga", "ta"), which.locking(own = null))
        assertEquals(listOf("ga", "ta"), which.copy(gated = listOf("ga")).locking(own = "ga"))
        assertEquals(emptyList(), StepGap(emptyList(), listOf("ga"), 3).locking(own = "ga"))
        assertEquals(listOf("ga"), StepGap(emptyList(), listOf("ga"), 3, gated = listOf("ga")).locking(own = "ga"))
    }

    @Test
    fun `the chapters that bring in each topic on their own are listed once, in path order`() {
        val gaps = listOf(
            "a" to StepGap(emptyList(), listOf("te"), 3),
            "b" to StepGap(emptyList(), listOf("te", "ni"), 3),
            "c" to StepGap(emptyList(), listOf("ni", "te"), 3),
            "d" to StepGap(List(5) { StepWord(it.toLong(), "w") }, listOf("ni"), 3),
            "e" to StepGap(emptyList(), listOf("te"), 3),
            "f" to StepGap(emptyList(), emptyList(), 3),
        )
        assertEquals(mapOf("te" to listOf("a", "e")), StoryPath.lessonChapters(gaps) { it.second }.mapValues { (_, l) -> l.map { it.first } })
    }

    @Test
    fun `a topic's points are met together, so two points of one topic are one lesson`() {
        val both = StoryCatalog(emptyList(), listOf(topic("wa-desu", "wa", "desu")))
        val gap = StoryPath.gap(needs("猫は犬です。"), { true }, emptySet(), both)
        assertEquals(listOf("wa-desu"), gap.topics)
        assertEquals("wa-desu", gap.lesson)
    }

    @Test
    fun `a word topic a chapter names is taught there whatever you know`() {
        val story = needs("猫は犬です。", teaches = listOf("counters"))
        assertTrue(StoryPath.gap(story, { true }, setOf("wa", "desu"), topics).ready)
        assertEquals(setOf("wa", "desu"), story.grammar)
    }

    @Test
    fun `a new N4 topic waits for the gate, but not one taught before it`() {
        assertTrue(topic("tara", "tara").gated)
        assertFalse(topic("tara", "tara", early = true).gated)
        assertFalse(topic("da", "desu").gated)
        val catalog = StoryCatalog(emptyList(), listOf(topic("tara", "tara")))
        val story = StepNeeds(emptyList(), 10, setOf("tara"), emptySet())
        val shut = StoryPath.gap(story, { true }, emptySet(), catalog, gateOpen = false)
        assertEquals(listOf("tara"), shut.gated)
        assertFalse(shut.ready)
        assertTrue(StoryPath.gap(story, { true }, emptySet(), catalog, gateOpen = true).ready)
        assertFalse(StoryPath.gateOpen(StoryPath.GATE - 1))
        assertTrue(StoryPath.gateOpen(StoryPath.GATE))
    }

    @Test
    fun `the solver reads whatever is open until nothing is, and finds what can't be reached`() {
        val first = needs("猫は猫。")
        val story = needs("犬は魚です。")
        val far = needs("犬は魚と好きです。", teaches = listOf("counters"))
        val farther = StepNeeds(List(9) { StepWord(100L + it, "w$it") }, 10, emptySet(), emptySet())
        assertEquals(listOf(0, 1, 2), StoryPath.solve(listOf(first, story, far, farther), topics))
    }

    @Test
    fun `the solver takes one lesson a step, and the whole topic with it`() {
        val two = needs("猫は犬です。")
        val one = needs("犬です。")
        val lone = needs("猫は犬。")
        // From nothing, only the chapter missing one topic opens; then the other is one short.
        assertEquals(listOf(1, 0), StoryPath.solve(listOf(two, one), topics))
        assertEquals(listOf(1, 0), StoryPath.solve(listOf(two, lone), topics))
        // A topic of two points comes in whole: the step that brings in だ has は met too.
        val both = StoryCatalog(emptyList(), listOf(topic("wa-desu", "wa", "desu"), topic("to", "to")))
        assertEquals(listOf(0, 1), StoryPath.solve(listOf(one, needs("猫は犬と好き。")), both))
    }

    @Test
    fun `the solver opens a gated topic only once enough common words are known`() {
        val catalog = StoryCatalog(emptyList(), listOf(topic("tara", "tara")))
        val gated = StepNeeds(emptyList(), 10, setOf("tara"), emptySet())
        val words = StepNeeds(listOf(StepWord(1, "猫"), StepWord(2, "犬")), 100, emptySet(), emptySet())
        assertEquals(listOf(1, 0), StoryPath.solve(listOf(gated, words), catalog, setOf("1", "2"), gate = 2))
        assertEquals(listOf(1), StoryPath.solve(listOf(gated, words), catalog, setOf("1", "9"), gate = 2))
    }

    @Test
    fun `a chapter's lead line is the lesson's own where it has it, else its shortest using the first point`() {
        val reader = Reader { _, _ -> null }
        val topic = GrammarTopic(
            id = "kara-made",
            title = "～から～まで",
            titleEn = "From, to",
            points = listOf("kara-from", "made"),
            summary = "",
            page = PathStory("grammar/kara-made", "～から～まで", "今夜から朝まで？", listOf("From tonight till morning?"), lesson = true),
        )
        val catalog = StoryCatalog(emptyList(), listOf(topic))
        val night = reader.read("ユキ|「ケンタ、今夜から朝まで？」\n駅まで歩いた。朝から雨だった。")
        // The lesson's own line, in the first paragraph, though the others are shorter.
        assertEquals(0, StoryPath.leads(catalog, night).getValue("kara-made").p)
        val day = reader.read("駅まで歩いた。朝から雨だった。")
        // から comes first in the topic, so its line leads, though まで's is as short.
        val lead = StoryPath.leads(catalog, day).getValue("kara-made")
        assertEquals("朝から雨だった。", lead.words.joinToString("") { day[lead.p][it].surface })
        // A chapter can name its own.
        val named = StoryPath.leads(catalog, day, mapOf("kara-made" to "駅まで歩いた。")).getValue("kara-made")
        assertEquals("駅まで歩いた。", named.words.joinToString("") { day[named.p][it].surface })
        // One set to lead with its own line has none from the chapter (#2139).
        assertEquals(emptyMap(), StoryPath.leads(StoryCatalog(emptyList(), listOf(topic.copy(ownLead = true))), night))
        // Led by a chapter's line with no speaker, the lesson shows it without its 「」, its grammar counted from the new first word.
        val line = sentenceRanges(night[0]).first().map { night[0][it] }
        val plain = Lessons.unquoted(line)
        assertEquals("ケンタ、今夜から朝まで？", plain.joinToString("") { it.surface })
        val made = plain.flatMap { it.grammar }.first { it.point.id == "made" }
        assertEquals("まで", plain.subList(made.first, made.last + 1).joinToString("") { it.surface })
        assertEquals(plain, Lessons.unquoted(plain))
        // A quote that doesn't close the line stays: 「…」と言った。
        val said = plain.take(1).map { it.copy(surface = "「", lemma = "「", kind = WordKind.PUNCTUATION, grammar = emptyList()) } + plain +
            plain.take(1).map { it.copy(surface = "」", lemma = "」", kind = WordKind.PUNCTUATION, grammar = emptyList()) } + plain.takeLast(1)
        assertEquals(said, Lessons.unquoted(said))
        // Its English loses the quote marks around it too, but not ones inside it.
        assertEquals("Yeah, beer too!", Lessons.unquotedEnglish("\"Yeah, beer too!\""))
        assertEquals("Me too!", Lessons.unquotedEnglish("\u201CMe too!\u201D"))
        assertEquals("Me too!", Lessons.unquotedEnglish("Me too!"))
        assertEquals("\"Hi,\" she said, \"bye.\"", Lessons.unquotedEnglish("\"Hi,\" she said, \"bye.\""))
    }

    @Test
    fun `a chapter's lead lines are written with its needs and read back`() {
        val leads = mapOf("tara" to LeadLine(5, 2..14), "te-kureru" to LeadLine(3, 0..9))
        val needs = mapOf(
            "s/1" to StepNeeds(emptyList(), 4, setOf("tara"), emptySet(), packedLeads = StoryPath.packLeads(leads)),
            "s/2" to StepNeeds(emptyList(), 4, emptySet(), emptySet()),
        )
        val chapters = needs.keys.mapIndexed { i, id -> Chapter(PathStory(id, id, "", emptyList()), i + 1, null, emptyList()) }
        val written = StoryPath.writeNeeds(needs)
        assertTrue("tara:5:2:14;te-kureru:3:0:9" in written.decodeToString(), "the lead lines packed as one string")
        val read = StoryPath.parseNeeds(written, StoryCatalog(listOf(PathSeries("s", "S", "", emptyList(), chapters)), emptyList()))
        assertEquals(needs, read)
        assertEquals(leads, read.getValue("s/1").leads)
        assertEquals(emptyMap(), read.getValue("s/2").leads, "a chapter with no lead lines")
    }

    @Test
    fun `a topic id with a mark that separates lead lines fails the build`() {
        for (id in listOf("a:b", "a;b")) assertFailsWith<IllegalArgumentException> { StoryPath.packLeads(mapOf(id to LeadLine(0, 0..1))) }
    }

    @Test
    fun `a topic is brought in where its story's walk first uses it`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val main = PathSeries("main", "Main", "", emptyList(), listOf(chapter("main/1", 1), chapter("main/2", 2)))
        val branch = PathSeries("branch", "Branch", "", listOf("main/1"), listOf(chapter("branch/1", 1)))
        val catalog = StoryCatalog(listOf(main, branch), topics.grammar)
        val needs = mapOf("main/1" to needs("犬です。"), "main/2" to needs("猫は犬です。"), "branch/1" to needs("猫は犬です。"))
        assertEquals(listOf(listOf("da"), listOf("wa")), catalog.broughtIn(branch, needs).map { it.second })
        val brings = catalog.series.flatMap { catalog.brings(it, needs).entries }.associate { it.key to it.value }
        assertEquals(mapOf("main/1" to listOf("da"), "main/2" to listOf("wa"), "branch/1" to listOf("wa")), brings)
        // The app reads where each topic is met from what the tools wrote.
        val written = needs.mapValues { (id, n) -> n.copy(brings = brings.getValue(id)) }
        assertEquals(mapOf("da" to listOf("main/1"), "wa" to listOf("main/2", "branch/1")), catalog.introductions(written))
    }

    @Test
    fun `a library story is read after its from chapter, not its after`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val main = PathSeries("main", "Main", "", emptyList(), listOf(chapter("main/1", 1), chapter("main/2", 2)))
        // Until the headers move (#704), an old "after" can stand beside "from"; the walk goes by "from".
        val lib = PathSeries("lib", "Lib", "", listOf("main"), listOf(chapter("lib/1", 1)), kind = StoryKind.LIBRARY, from = "main/1")
        val catalog = StoryCatalog(listOf(main, lib), emptyList())
        assertEquals(listOf("main/1"), catalog.before(lib).map { it.story.id })
        assertEquals(listOf("main/1", "main/2"), catalog.before(lib.copy(kind = StoryKind.FOUNDATION)).map { it.story.id })
    }

    @Test
    fun `a library story says the story or chapter it branches off`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val ramen = PathSeries("ramen", "Ramen Night", "", emptyList(), listOf(chapter("ramen/a", 1), chapter("ramen/b", 2), chapter("ramen/c", 3)))
        val konbini = PathSeries("konbini", "Midnight konbini", "", listOf("ramen"), listOf(chapter("konbini/a", 1)), kind = StoryKind.LIBRARY)
        val catalog = StoryCatalog(listOf(ramen, konbini), emptyList())
        assertEquals("Ramen Night 3 · ramen/c", catalog.branchesFrom("ramen/c"))
        assertEquals("Ramen Night", catalog.branchesFrom("ramen"))
        // A one-chapter story's only chapter goes by its title.
        assertEquals("Midnight konbini", catalog.branchesFrom("konbini/a"))
        assertNull(catalog.branchesFrom("gone"))
    }

    private fun branchCatalog(): Pair<StoryCatalog, (String) -> PathSeries> {
        fun chapter(id: String, title: String, n: Int) = Chapter(PathStory(id, title, "", emptyList()), n, null, emptyList())
        val arrival = PathSeries("arrival", "Arrival", "", emptyList(), listOf(chapter("arrival/a", "Landing", 1), chapter("arrival/b", "The train", 2)))
        val band = PathSeries("band", "The Band", "", listOf("arrival"), listOf(chapter("band/a", "Flyer", 1), chapter("band/b", "The studio", 2)))
        val konbini = PathSeries("konbini", "Midnight konbini", "", listOf("arrival"), listOf(chapter("konbini/a", "Night", 1)))
        fun after(id: String) = PathSeries("x", "X", "", listOf(id), listOf(chapter("x/a", "X", 1)))
        return StoryCatalog(listOf(arrival, band, konbini), emptyList()) to ::after
    }

    @Test
    fun `a branch point says After once its chapter is read, and Set after … not read yet before`() {
        val (catalog, after) = branchCatalog()
        assertEquals(BranchPoint(3, true, "After The Band 2 · The studio", "After The Band 2"), catalog.branchPoint(after("band/b"), setOf("band/b")))
        assertEquals(
            BranchPoint(3, false, "Set after The Band 2 · The studio · not read yet", "Set after The Band 2"),
            catalog.branchPoint(after("band/b"), setOf("band/a")),
        )
        // A one-chapter story's only chapter goes by its title.
        assertEquals(BranchPoint(4, true, "After Midnight konbini", "After Midnight konbini"), catalog.branchPoint(after("konbini/a"), setOf("konbini/a")))
        assertNull(catalog.branchPoint(after("band/b").copy(after = emptyList()), emptySet()))
    }

    @Test
    fun `a branch after a whole story branches from its last chapter`() {
        val (catalog, after) = branchCatalog()
        assertEquals(BranchPoint(1, true, "After Arrival", "After Arrival"), catalog.branchPoint(after("arrival"), setOf("arrival/a", "arrival/b")))
        // Read only once all of it is.
        assertEquals(BranchPoint(1, false, "Set after Arrival · not read yet", "Set after Arrival"), catalog.branchPoint(after("arrival"), setOf("arrival/b")))
    }

    @Test
    fun `a branch with two afters is read once both are, and placed at the later one`() {
        val (catalog, after) = branchCatalog()
        // Listed latest first: it's the place that counts, not the order they're written in.
        val two = after("konbini/a").copy(after = listOf("konbini/a", "band/a"))
        assertEquals(BranchPoint(4, true, "After Midnight konbini", "After Midnight konbini"), catalog.branchPoint(two, setOf("band/a", "konbini/a")))
        assertEquals(
            BranchPoint(4, false, "Set after Midnight konbini · not read yet", "Set after Midnight konbini"),
            catalog.branchPoint(two, setOf("band/a")),
        )
        // The later one read, it names the one still to read.
        assertEquals(
            BranchPoint(4, false, "Set after The Band 1 · Flyer · not read yet", "Set after The Band 1"),
            catalog.branchPoint(two, setOf("konbini/a")),
        )
    }

    @Test
    fun `a branch off a chapter inside another branch story is placed after that story's own branch point`() {
        val (base, after) = branchCatalog()
        val song = PathSeries(
            "song", "The song", "", listOf("band/a"),
            listOf(Chapter(PathStory("song/a", "Lyrics", "", emptyList()), 1, null, emptyList()), Chapter(PathStory("song/b", "After the show", "", emptyList()), 2, null, emptyList())),
        )
        val catalog = base.copy(series = base.series + song)
        val inner = catalog.branchPoint(after("song/b"), setOf("band/a", "song/a", "song/b"))!!
        assertEquals(BranchPoint(6, true, "After The song 2 · After the show", "After The song 2"), inner)
        assert(inner.at > catalog.branchPoint(song, emptySet())!!.at)
        // Having read what the outer story branches off isn't enough.
        assertEquals(false, catalog.branchPoint(after("song/b"), setOf("band/a"))!!.read)
    }

    @Test
    fun `a main-line story says which unread story it follows, the latest of them`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        fun story(id: String, title: String, vararg after: String) =
            PathSeries(id, title, "", after.toList(), listOf(chapter("$id/a", 1), chapter("$id/b", 2)))
        val band = story("band", "The Band")
        val job = story("job", "First Job")
        val song = story("song", "Yuki's Song", "job", "band")
        val year = story("year", "New Year", "song")
        val branch = story("branch", "Branch", "band/a")
        val side = story("side", "Side", "band").copy(kind = StoryKind.LIBRARY)
        val catalog = StoryCatalog(listOf(band, job, song, year, branch, side), emptyList())
        fun read(vararg s: PathSeries) = s.flatMap { it.chapters }.mapTo(HashSet()) { it.story.id }

        assertEquals("Follows Yuki's Song · not read yet", catalog.follows(year, emptySet()))
        // Only the story it follows counts, not the ones before that.
        assertNull(catalog.follows(year, read(song)))
        // Half read isn't read, but it isn't unread either (#1507).
        assertEquals("Follows Yuki's Song · not finished yet", catalog.follows(year, setOf("song/a")))
        // Only chapters you've read count as begun, not ones at your level.
        assertEquals("Follows Yuki's Song · not read yet", catalog.follows(year, emptySet(), passed = setOf("song/a")))
        // Of several, the latest in path order, however they're written; then the one still to read.
        assertEquals("Follows First Job · not read yet", catalog.follows(song, emptySet()))
        assertEquals("Follows The Band · not read yet", catalog.follows(song, read(job)))
        assertNull(catalog.follows(song, read(job, band)))
        // Chapters at your level, or added behind you, aren't waiting to be read.
        assertNull(catalog.follows(year, setOf("song/a"), passed = setOf("song/b")))
        // Both started: it gained a chapter since you passed it.
        assertNull(catalog.follows(year, setOf("song/a", "year/a")))
        assertEquals("Follows Yuki's Song · not read yet", catalog.follows(year, setOf("year/a")))
        // Branches and library stories say their branch point instead, and the first story follows nothing.
        assertNull(catalog.follows(branch, emptySet()))
        assertNull(catalog.follows(side, emptySet()))
        assertNull(catalog.follows(band, emptySet()))
    }

    @Test
    fun `finishing a chapter opens the stories that branch off it, once all they follow is read`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val ramen = PathSeries("ramen", "Ramen Night", "", emptyList(), listOf(chapter("ramen/a", 1), chapter("ramen/b", 2)))
        val house = PathSeries("house", "House", "", listOf("ramen"), listOf(chapter("house/a", 1), chapter("house/b", 2)))
        val wait = PathSeries("wait", "The Wait", "", listOf("ramen/a"), listOf(chapter("wait/a", 1)), kind = StoryKind.LIBRARY)
        val both = PathSeries("both", "Both", "", listOf("ramen", "house/a"), listOf(chapter("both/a", 1)))
        val catalog = StoryCatalog(listOf(ramen, house, wait, both), emptyList())
        assertEquals(listOf(wait), catalog.branchesAt("ramen/a", emptySet()))
        // A story that follows a whole story opens with its last chapter, once the rest of it is read too.
        assertEquals(listOf(house), catalog.branchesAt("ramen/b", setOf("ramen/a")))
        assertEquals(emptyList(), catalog.branchesAt("ramen/b", emptySet()))
        assertEquals(listOf(both), catalog.branchesAt("house/a", setOf("ramen/a", "ramen/b")))
        assertEquals(emptyList(), catalog.branchesAt("house/a", setOf("ramen/a")))
    }

    @Test
    fun `a chapter's lesson is new in it on a first reading`() {
        fun chapter(id: String, n: Int, topic: String?) = Chapter(PathStory(id, id, "", emptyList()), n, topic, emptyList())
        val ta = GrammarTopic("ta", "～た", "Did", listOf("ta"), "", PathStory("grammar/ta", "～た", "来た。", listOf("Came.")))
        val catalog = StoryCatalog(
            series = listOf(PathSeries("s", "S", "", emptyList(), listOf(chapter("s/1", 1, null), chapter("s/3", 2, null)))),
            grammar = listOf(ta),
        )
        assertEquals(ta, catalog.teaches("s/1", emptySet(), lesson = "ta"))
        // Read again, it's nothing new.
        assertNull(catalog.teaches("s/1", setOf("s/1"), lesson = "ta"))
        // A chapter that brings in no lesson teaches nothing.
        assertNull(catalog.teaches("s/3", emptySet(), lesson = null))
        // Known before reading, such as from your level, it isn't new either.
        assertNull(catalog.teaches("s/1", emptySet(), knew = setOf("ta"), lesson = "ta"))
        assertEquals(ta, catalog.teaches("s/1", emptySet(), knew = setOf("wa"), lesson = "ta"))
    }

    @Test
    fun `grammar a level learner knows from setup isn't new in the chapter that teaches it`() {
        fun chapter(id: String, n: Int, topic: String?) = Chapter(PathStory(id, id, "", emptyList()), n, topic, emptyList())
        val desu = GrammarTopic("desu", "だ / です", "Is", listOf("desu"), "", PathStory("grammar/desu", "だ", "日本だ。", listOf("It's Japan.")))
        val catalog = StoryCatalog(
            series = listOf(PathSeries("arrival", "Arrival", "", emptyList(), listOf(chapter("arrival/1", 1, null)))),
            grammar = listOf(desu),
        )
        // What the setup fill marks seen, and the path start counts, for each level.
        fun knew(level: Int) = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
        // N4 knows だ (N5), so nothing is blue, the pane names no grammar and the end page lists none.
        assertNull(catalog.teaches("arrival/1", emptySet(), knew(4), "desu"))
        assertNull(catalog.teaches("arrival/1", emptySet(), knew(5), "desu"))
        // With no level (Neither, or Both at None), it's taught as before.
        assertEquals(desu, catalog.teaches("arrival/1", emptySet(), knew(ReadLevel.NONE), "desu"))
    }

    @Test
    fun `reads the bundled stories file`() {
        val catalog = StoryPath.parse(bundled)
        assertTrue(catalog.series.isNotEmpty())
        val ids = catalog.chapters.map { it.second.story.id } + catalog.grammar.map { it.page.id }
        assertEquals(ids.size, ids.toSet().size, "ids are unique")
        assertEquals(catalog.series.size, catalog.series.map { it.id }.toSet().size, "story ids are unique")
        // A chapter's note follows a paragraph, whose end has its marker.
        for ((_, c) in catalog.chapters) for (note in c.story.notes) {
            assertTrue(note.before in 1..paragraphs(c.story.body).size, "${c.story.id}: note before paragraph ${note.before}")
        }
        assertTrue(catalog.chapters.any { it.second.story.notes.isNotEmpty() }, "chapter notes are read")
        // Kana names are names: a cast member's from where they're met on (リン, after The Band), and one a story
        // lists everywhere (マル the dog, not 丸), but not every kana key in names.json, which is a glossary (バン is a sound there).
        fun names(series: String) = catalog.series.first { it.id == series }.chapters.first().story.names
        val story = catalog.chapters.first().second.story
        assertTrue("マル" in story.names && "リン" !in story.names, "a story's listed names are names everywhere, the cast's once met")
        assertTrue("リン" in names("white-car") && "マル" in names("white-car"), "kana names are read as names")
        // A cast name is a name only in its own story and those read after it: おばあちゃん is "grandma" elsewhere (#1094).
        assertTrue("おばあちゃん" in names("grandmas-eightieth") && "おばあちゃん" !in names("crossing-guard"), "a cast name stays in its story")
        assertTrue("おばあさん" in names("summer-in-hokkaido") && "おばあさん" !in names("night-school"), "a cast name stays in its story")
        for (word in listOf("さん", "ちゃん", "タイ", "バン", "ボン", "ドン")) assertTrue(word !in story.names, "$word is in names.json, not forced as a name")
    }

    /**
     * Checks the bundled stories against the real dictionary (StoryCheck),
     * and that the story tools can write their reports. Needs the
     * dictionary built (python3 tools/dictionary/build_dictionary.py), so
     * it's skipped where it isn't. Writes build/reports/story-path.txt.
     */
    @Test
    fun `every chapter of the bundled stories can be reached from knowing nothing`() {
        BundledStories.tools().let { tools ->
            val check = StoryCheck(tools)
            assertEquals(StoryCheck.Group.entries.toList(), check.ran, "the full check runs every group")
            val problems = check.problems.map { it.toString() }.toMutableList()
            // Writers read the summaries in place of every chapter, so they must all still write.
            tools.outputs()
            // The app shows the stories as the tools read them.
            for ((file, text) in StoryText.write(tools.text)) {
                val written = tools.text.filterKeys { StoryText.file(it) == file }
                assertEquals(written, StoryText.parse(text), "$file reads back as written")
                // And a page at a time, as the app reads them (#1913).
                val pages = StoryText.Pages(text)
                assertEquals(written, pages.ids.associateWith { pages[it] }, "$file's pages read back one at a time")
            }
            assertEquals(tools.needs, StoryPath.parseNeeds(StoryPath.writeNeeds(tools.needs), tools.catalog), "the index reads back as written")
            assertEquals(tools.senses, StorySenses.parse(StorySenses.write(tools.senses)), "the sense pins read back as written")
            assertEquals(tools.glosses, StorySenses.parseGlosses(StorySenses.writeGlosses(tools.glosses)), "the gloss pins read back as written")
            assertEquals(tools.lines, TopicLines.parse(TopicLines.write(tools.lines)), "the lines read back as written")
            // A bare 違う in The name is "no, that's wrong", a line's pin (#888); in Drums Next Door it keeps the
            // dictionary's "to differ", and 違う's card keeps it too.
            fun chigau(page: String, line: String) = tools.text.getValue(page).single { p -> p.joinToString("") { it.surface } == line }.first { it.lemma == "違う" }
            val wrong = chigau("the-band/the-name", "「違う。」")
            assertEquals(1 to "to be wrong", wrong.sense to wrong.gloss, "The name's 違う")
            val different = chigau("drums-next-door/drums-next-door", "「…違う。」")
            assertEquals(null to null, different.sense to different.gloss, "Drums Next Door's 違う")
            assertTrue(wrong.wordId!! !in tools.senses && wrong.wordId !in tools.glosses, "違う's card keeps its first sense")
            // With Arrival 1 read, Arrival 3 waits on ～た (Narita's), not on its own が.
            val which = tools.needs.getValue("arrival/which-way")
            val gap = StoryPath.gap(which, { true }, tools.needs.getValue("arrival/im-here").grammar.toSet(), tools.catalog)
            assertEquals(listOf("ta"), gap.locking(which.brings.singleOrNull()), "Arrival 3's lock")
            // The topic each chapter brings in, as written, is the one its story's walk brings in there.
            for (s in tools.catalog.series.filter { !it.prologue }) for (step in tools.walk(s).filter { it.own }) {
                assertEquals(step.topics, tools.needs.getValue(step.chapter.story.id).brings, "${step.chapter.story.id} brings in what its walk does")
            }

            File("build/reports").mkdirs()
            File("build/reports/story-path.txt").writeText(check.report() + problems.drop(check.problems.size).joinToString("") { "$it\n" })
            assertTrue(problems.isEmpty(), problems.distinct().joinToString("\n"))
        }
    }

    /**
     * A lesson's button marks all its topic's points seen, and nothing else does, so reading a story in order
     * meets each lesson once: ～てくれる's before Yuki's Song 1, not again before ch. 13's first ～てあげる (#897).
     * Skipped where the dictionary isn't built.
     */
    @Test
    fun `reading a story in order opens each topic's lesson once, with all its points`() {
        BundledStories.tools().let { tools ->
            for (s in tools.catalog.series.filter { !it.prologue }) {
                // Seen as the app keeps it: only the points of the lessons read, whole topics at a time.
                val seen = HashSet<String>()
                val opened = LinkedHashMap<String, String>()
                for (step in tools.walk(s)) {
                    val id = step.chapter.story.id
                    val gap = StoryPath.gap(step.needs, { true }, seen, tools.catalog)
                    for (topic in gap.topics) {
                        val first = opened.putIfAbsent(topic, id)
                        assertEquals(null, first, "${s.id}: $topic's lesson opens again before $id, after $first")
                        seen += tools.catalog.topic(topic)?.points ?: listOf(topic)
                    }
                    seen += step.needs.teaches.flatMap { tools.catalog.topic(it)?.points.orEmpty() }
                }
                if (s.id == "yukis-song") {
                    assertEquals("yukis-song/the-live-house", opened["te-kureru"], "Yuki's Song's ～てくれる lesson")
                    assertTrue(setOf("te-kureru", "te-ageru", "te-morau").all { it in seen }, "all three points are met with it")
                }
            }
        }
    }

    /**
     * A sense pin is checked against the real dictionary: it names one word
     * in its chapter and a sense that word has, and a word is pinned one way
     * in every story. Skipped where the dictionary isn't built.
     */
    @Test
    fun `a sense pin must name a word in its chapter and a sense it has, the same everywhere`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a", "b", "c", "d"]}""")
        fun chapter(slug: String, senses: String) =
            File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", "senses": {$senses}, "paragraphs": [[["ラーメン、うまい。", "Ramen, delicious."]]]}""")
        chapter("a", "\"うまい\": 2")
        chapter("b", "\"うまい\": 3, \"猫\": 1")
        chapter("c", "\"うまい\": 9")
        chapter("d", "")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("sense-") }.map { it.toString() }
            val umai = tools.sensePins.first().words.single()
            assertEquals(
                listOf(
                    "trip/b: senses: no word written 猫",
                    "trip/c: senses: ${tools.lexicon.describe(umai)} has no sense 9 (it has 3, counting from 1)",
                    "senses: ${tools.lexicon.describe(umai)} is pinned to different senses: 2 in trip/a, 3 in trip/b",
                ),
                problems,
            )
        }
    }

    /**
     * A gloss pin is checked against the real dictionary (#768): its text is one of a sense's glosses, with
     * its notes or without them, never reworded, and the word is pinned one way everywhere. A valid pin
     * pins its sense too. Skipped where the dictionary isn't built.
     */
    @Test
    fun `a gloss pin must be one of a sense's glosses, with or without its notes`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["warm", "trip", "bath"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        fun story(id: String, extra: String, vararg pins: String) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": [${pins.indices.joinToString { "\"c$it\"" }}]}""")
            for ((i, pin) in pins.withIndex()) {
                File(dir, "c$i.json").writeText("""{"title": "T", "plot": "P", "senses": {"浴びる": $pin}, "paragraphs": [[["水を浴びた。", "He poured water over himself."]]]}""")
            }
        }
        story("warm", """"prologue": true,""", "\"to take\"")
        story("trip", "", "\"to take (a shower)\"", "\"to take\"", "\"to take (e.g. shower)\"")
        story("bath", "", "\"to dash over oneself (e.g. water)\"")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val abiru = tools.sensePins.first().words.single()
            val word = tools.lexicon.describe(abiru)
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("sense-") }.map { it.toString() }
            assertEquals(3, problems.size, problems.joinToString("\n"))
            assertEquals("warm/c0: senses: a warm-up pins 浴びる's sense by its number, not a gloss", problems[0])
            assertTrue(problems[1].startsWith("trip/c0: senses: $word has no gloss \"to take (a shower)\"; pin one of a sense's glosses, with its notes or without them: 1. to dash over oneself (e.g. water); to take (e.g. shower);"), problems[1])
            assertEquals(
                "senses: $word is pinned to different senses: \"to take\" in trip/c1, \"to take (e.g. shower)\" in trip/c2, \"to dash over oneself (e.g. water)\" in bath/c0",
                problems[2],
            )
        }
        // Pinned one way, it's the word's sense and its gloss, as the app reads them.
        File(root, "tools/stories/stories.json").writeText("""["bath"]""")
        for (id in listOf("warm", "trip")) File(series, id).deleteRecursively()
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val abiru = tools.sensePins.single().words.single()
            assertEquals(emptyList(), StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("sense-") }.map { it.toString() })
            assertEquals(mapOf(abiru to 0), tools.senses)
            assertEquals(mapOf(abiru to "to dash over oneself (e.g. water)"), tools.glosses)
        }
    }

    /**
     * A line can pin the sense of a word on it (#888), written as a chapter's pin is, and checked the same
     * way: the word must be on that line, the sense or gloss one the word has, and the pin must change what
     * what a use there shows. It sets the sense and gloss of every use on its line (#1629), or with `#2` only the
     * second, not the chapter's other uses or the card.
     */
    @Test
    fun `a line's sense pin holds for its line alone and is checked like a chapter's`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["warm", "trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        fun story(id: String, extra: String, vararg chapters: String) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": [${chapters.indices.joinToString { "\"c$it\"" }}]}""")
            for ((i, c) in chapters.withIndex()) File(dir, "c$i.json").writeText("""{"title": "T", "plot": "P", $c}""")
        }
        val water = """["水を浴びた。", "He poured water over himself."]"""
        fun pinned(line: String, pin: String, word: String = "浴びる") = """["$line", "E.", {"senses": {"$word": $pin}}]"""
        story("warm", """"prologue": true,""", """"paragraphs": [[${pinned("水を浴びた。", "1")}]]""")
        story(
            "trip", "",
            // Valid: the shower line shows another gloss of the pinned sense, on both its 浴びる.
            """"senses": {"浴びる": "to dash over oneself (e.g. water)"}, "paragraphs": [[$water, ${pinned("シャワーを浴びて、浴びた。", "\"to take (e.g. shower)\"")}], [$water], [${pinned("シャワーを浴びて、浴びた。", "\"to take (e.g. shower)\"", "浴びる#2")}]]""",
            """"paragraphs": [[${pinned("水だ。", "1")}], [${pinned("水を浴びた。", "\"to take (a shower)\"")}], [${pinned("水を浴びた。", "9")}], [${pinned("水を浴びた。", "\"to dash over oneself (e.g. water)\"")}], [${pinned("水を浴びた。", "1")}], [${pinned("水を浴びた。", "\"to take (e.g. shower)\"", "浴びる#2")}]]""",
        )
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val abiru = tools.sensePins.single().words.single()
            val word = tools.lexicon.describe(abiru)
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("sense-") || it.rule.startsWith("line-") }.map { it.toString() }
            assertEquals(7, problems.size, problems.joinToString("\n"))
            assertEquals("trip/c1: senses on 「水だ。」: no word on the line is written 浴びる", problems[0])
            assertTrue(problems[1].startsWith("trip/c1: senses on 「水を浴びた。」: $word has no gloss \"to take (a shower)\"; pin one of a sense's glosses"), problems[1])
            assertEquals("trip/c1: senses on 「水を浴びた。」: $word has no sense 9 (it has ${tools.lexicon.senseCount(abiru)}, counting from 1)", problems[2])
            assertEquals("trip/c1: senses on 「水を浴びた。」: 浴びる already shows \"to dash over oneself (e.g. water)\" there (the stories pin); drop the line's pin", problems[3])
            assertEquals("trip/c1: senses on 「水を浴びた。」: 浴びる already shows sense 1 there (the stories pin); drop the line's pin", problems[4])
            assertEquals("trip/c1: senses on 「水を浴びた。」: no word on the line is written 浴びる as use 2", problems[5])
            assertEquals("warm/c0: senses on 「水を浴びた。」: a warm-up pins its senses for the chapter, not a line", problems[6])
            // Both of the pinned line's 浴びる show the shower gloss, and only the second where the pin names it;
            // the chapter's other lines don't.
            val uses = tools.text.getValue("trip/c0").map { p -> p.filter { it.wordId == abiru }.map { it.sense to it.gloss } }
            val shower = 0 to "to take (e.g. shower)"
            assertEquals(listOf(listOf(null to null, shower, shower), listOf(null to null), listOf(null to null, shower)), uses)
            // The card keeps the chapter's pin.
            assertEquals(mapOf(abiru to "to dash over oneself (e.g. water)"), tools.glosses)
        }
    }

    @Test
    fun `a line's third part must be its senses pin`() {
        for (line in listOf("""["来た。", "E.", {"sense": {"来る": 1}}]""", """["来た。", "E.", {"senses": {}}]""", """["来た。", "E.", {"senses": {"来る": [1]}}]""", """["来た。", "E.", 1]""")) {
            val root = Files.createTempDirectory("stories").toFile()
            val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
            File(root, "tools/stories/stories.json").writeText("""["trip"]""")
            File(root, "tools/stories/grammar.json").writeText("[]")
            File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a"]}""")
            File(dir, "a.json").writeText("""{"title": "T", "plot": "P", "paragraphs": [[$line]]}""")
            assertFailsWith<IllegalArgumentException>(line) { StorySource.pathJson(root) }
        }
    }

    @Test
    fun `a warm-up's sense pin is its own, not the stories' sense for the word`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["warm", "trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        fun story(id: String, extra: String, sense: Int) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": ["a"]}""")
            File(dir, "a.json").writeText("""{"title": "T", "plot": "P", "senses": {"うまい": $sense}, "paragraphs": [[["うまい。", "Delicious."]]]}""")
        }
        story("warm", """"prologue": true,""", 2)
        story("trip", "", 3)
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val umai = tools.sensePins.first().words.single()
            assertEquals(mapOf(umai to 2), tools.senses)
            assertEquals(emptyList(), StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("sense-") }.map { it.toString() })
        }
    }

    /**
     * The check holds the stories to one lesson a chapter on each story's walk, a chapter with none between
     * two that bring one in, in a library story too (#705), and a chapter `topic` only for a topic no text uses.
     * Skipped where the dictionary isn't built.
     */
    @Test
    fun `the check allows one lesson a chapter, spaced out, in every story`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["two", "trip", "side"]""")
        File(root, "tools/stories/grammar.json").writeText(
            """[{"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]},
                {"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "It's a cat."]]}]""",
        )
        fun story(id: String, extra: String, vararg chapters: Pair<String, String>) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": [${chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, body) in chapters) File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", $body}""")
        }
        story("two", "", "x" to """"topic": "wa", "paragraphs": [[["猫は犬です。", "Cats are dogs."]]]""")
        story(
            "trip", "",
            "a" to """"paragraphs": [[["猫です。", "A cat."]]]""",
            "b" to """"paragraphs": [[["猫は？", "The cat?"]]]""",
        )
        story("side", """"kind": "library", "from": "trip/a",""", "s" to """"paragraphs": [[["猫は？", "The cat?"]]]""")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.CHAPTER, StoryCheck.Group.WALK)).problems
                .filter { it.rule in setOf("chapter-named-topic", "walk-topics", "walk-topics-adjacent") }.map { it.toString() }
            assertEquals(
                listOf(
                    "two/x: topic: wa is brought in by the first chapter that uses it; only a topic no text uses (counting, これ / それ) is named",
                    "two/x: brings in 2 grammar topics (da, wa), one at most: use one of them in an earlier chapter, or reword",
                    "trip/b: brings in wa right after trip/a brings in da: keep a chapter with no new grammar between them",
                    "side/s: brings in wa right after trip/a brings in da: keep a chapter with no new grammar between them",
                ),
                problems,
            )
        }
    }

    /**
     * A lesson can open before any chapter that uses its topic, led by that chapter's line (#575), so each
     * point a lead line uses shows above More, and the part above More puts nothing off to it. A library
     * story's lines count too, as any chapter can bring in a lesson (#705). Skipped where the dictionary isn't built.
     */
    @Test
    fun `the check fails a lead line whose point its lesson leaves to More`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip", "side"]""")
        File(root, "tools/stories/grammar.json").writeText(
            """[{"id": "yo-ne", "title": "よ / ね", "title_en": "You know", "points": ["yo", "ne"], "summary": "よ fills someone in. ね, under More, comes later.",
                 "parts": [["猫だよ。", "It's a cat."]], "more": [["犬だね。", "A dog, huh."]]}]""",
        )
        fun story(id: String, extra: String, vararg chapters: Pair<String, String>) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": [${chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, body) in chapters) File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", $body}""")
        }
        story(
            "trip", "",
            "a" to """"paragraphs": [[["猫だ。", "A cat."]], [["犬だ。", "A dog."]]]""",
            "b" to """"paragraphs": [[["犬だね。", "A dog, huh."]], [["猫だ。", "A cat."]]]""",
            // Past b, the topic is met: c can't bring it in, so its lead line isn't counted (#1640).
            "c" to """"paragraphs": [[["猫だね。", "A cat, huh."]]]""",
        )
        story("side", """"kind": "library", "from": "trip/a",""", "s" to """"paragraphs": [[["猫だね。", "A cat, huh."]]]""")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.LEAD_POINT)).problems.map { it.toString() }
            assertEquals(
                listOf(
                    "grammar/yo-ne: lead lines use ne in 2 chapters (trip/b, 犬だね。), but nothing above More shows it: add a line with it, " +
                        "or a word with it in the summary or a note (a lone kana or a ～ ending isn't read), or name another lead in \"leads\"",
                    "grammar/yo-ne: the part above More puts something off (\"under More\"); a lead line can use any point, so explain it up top",
                ),
                problems,
            )
        }
    }

    /**
     * A chapter's new kana are those no chapter before it on its story's walk used, beyond the chart sets the
     * warm-ups teach ([KanaCourse.prologue]); a chapter's own list changes nothing (#1161). Skipped where the
     * dictionary isn't built.
     */
    @Test
    fun `the check allows a chapter four new kana, not five, and pins the two exceptions`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip", "arrival"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        fun story(id: String, vararg chapters: Pair<String, String>) {
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", "chapters": [${chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, text) in chapters) File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", "paragraphs": [[["$text。", "Sounds."]]]}""")
        }
        // The vowels and the か row are the warm-ups', so they don't count; は's and ま's rows do.
        story("trip", "four" to "あかはひふへ", "five" to "はまみむめも")
        // Narita may not grow past its pin, and the konbini has none.
        story("arrival", "the-konbini" to "はひふへほ", "narita" to "みむめもやゆよらりれ")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.KANA_PACE)).problems.map { it.toString() }
            assertEquals(
                listOf(
                    "trip/five: introduces 5 new kana (ま み む め も), 4 at most: reword, or use some in an earlier chapter",
                    "arrival/the-konbini: introduces 5 new kana (は ひ ふ へ ほ), 4 at most: reword, or use some in an earlier chapter",
                    "arrival/narita: introduces 10 new kana (み む め も や ゆ よ ら り れ), 9 at most: reword, or use some in an earlier chapter",
                ),
                problems,
            )
        }
    }

    /**
     * A scene may use a less common word (#650): one on no JLPT list and past the 3,000 most common counts
     * against the allowance as one new word, and the check says nothing else about it, as a problem or a
     * warning. Skipped where the dictionary isn't built.
     */
    @Test
    fun `a rare word off the JLPT lists only counts against the new word allowance`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "kind": "core", "chapters": ["a", "b"]}""")
        fun chapter(slug: String, vararg words: String) =
            File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", "paragraphs": [${words.joinToString { """[["$it。", "A word."]]""" }}]}""")
        chapter("a", "風鈴", "提灯", "火鉢")
        chapter("b", "蚊帳", "番傘", "囲炉裏", "下駄箱")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val rare = tools.needs.values.flatMap { it.words }.map { it.wordId!! }
            assertEquals(7, rare.size)
            assertTrue(rare.all { tools.lexicon.entry(it)!!.jlpt == 0 }, "off the JLPT lists: ${rare.map(tools.lexicon::describe)}")
            assertTrue(tools.lexicon.common(3000).none { it.id in rare }, "past the 3,000 most common")
            // Reading in path order and the solver repeat an over-full chapter; its own step says it once.
            val check = StoryCheck(tools)
            val problems = check.problems.filter { it.page?.startsWith("trip/") == true && it.rule != "path-order" && it.rule != "main-line" }
            assertEquals(listOf("trip/b: 4 new words, 3 allowed"), problems.map { it.toString() })
            assertEquals(emptyList(), check.warnings.filter { it.page?.startsWith("trip/") == true })
        }
    }

    /**
     * An entry pin is checked against the real dictionary: it names a word in
     * its chapter and an entry written that way, other than the reader's own
     * pick, and a spelling is pinned one way. It holds in every chapter.
     */
    @Test
    fun `an entry pin must name a word in its chapter and an entry written that way, the same everywhere`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a", "b", "c", "d", "e"]}""")
        fun chapter(slug: String, entries: String) =
            File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", "entries": {$entries}, "paragraphs": [[["ユキのベースだ。", "It's Yuki's bass."]]]}""")
        chapter("a", "\"ベース\": 2845313")
        chapter("b", "\"ベース\": 1310460, \"猫\": 2845313")
        chapter("c", "\"ベース\": 1119210")
        chapter("d", "")
        chapter("e", "\"ベース\": 99999999")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("entry-") }.map { it.toString() }
            assertEquals(
                listOf(
                    "trip/b: entries: ${tools.lexicon.describe(1310460)} isn't written ベース",
                    "trip/b: entries: no word written 猫",
                    "trip/c: entries: ベース is already ${tools.lexicon.describe(1119210)}",
                    "trip/e: entries: the dictionary has no entry 99999999",
                    "entries: ベース is pinned to different entries: 2845313 in trip/a, 1310460 in trip/b, 1119210 in trip/c, 99999999 in trip/e",
                ),
                problems,
            )
            // Unpinned chapter d still reads ベース as the pinned entry: a pin holds for its spelling everywhere.
            assertTrue(tools.text.getValue("trip/d").flatten().any { it.surface == "ベース" && it.wordId != 1119210L })
        }
    }

    /**
     * An entry pin holds for its word written in kana too, in any form, as the reader deinflects it (#780):
     * a pin of 無くなる "to go missing" reads なくなる and なくなった as that word, not 亡くなる "to die",
     * though the tokenizer splits なくなった after a noun into なく and なった. The word in kanji reads as before.
     * The ない of 楽しくなくなった is left alone. A pin still fails on a chapter without the word, or on a word that isn't the entry in any form (なって).
     */
    @Test
    fun `an entry pin holds for its word written in kana, conjugated or not`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/lost").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["lost"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        File(dir, "story.json").writeText("""{"title": "Lost", "blurb": "B", "chapters": ["a", "b", "c", "d", "e"]}""")
        fun chapter(slug: String, entries: String, line: String) =
            File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", "entries": {$entries}, "paragraphs": [[["$line", "E"]]]}""")
        chapter("a", "\"無くなる\": 1529550", "傘が一つなくなった。なくなる？")
        chapter("b", "", "傘が無くなった。")
        chapter("c", "\"無くなる\": 1529550", "猫だ。")
        chapter("d", "\"なって\": 1529550", "傘が一つなくなって、困った。")
        // An adjective's or a verb's negative before なる is ない and なる, never the pinned word.
        chapter("e", "", "楽しくなくなった。高くなくなる。いなくなった。")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            fun read(page: String) = tools.text.getValue(page).flatten().filter { "なく" in it.surface || "無く" in it.surface }.map { it.surface to it.wordId }
            assertEquals(listOf("なくなった" to 1529550L, "なくなる" to 1529550L), read("lost/a"))
            assertEquals(listOf("無くなった" to 1529550L), read("lost/b"))
            assertEquals(listOf("なくなって" to 1529550L), read("lost/d"))
            val negatives = tools.text.getValue("lost/e").flatten()
            assertTrue(negatives.none { it.wordId == 1529550L || it.lemma == "なくなる" }, negatives.joinToString { "${it.surface} ${it.lemma} ${it.wordId}" })
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.PIN)).problems.filter { it.rule.startsWith("entry-") }.map { it.toString() }
            assertEquals(
                listOf(
                    "lost/c: entries: no word written 無くなる",
                    "lost/d: entries: no word written なって",
                ),
                problems,
            )
        }
    }

    /**
     * A library story (#684) is walked from its `from`, carrying on from its foundation story's walk: it assumes
     * the words and lessons it uses that are known there, and in the early tier (before `foundation-end`) it
     * brings in no lesson. Skipped where the dictionary isn't built.
     */
    @Test
    fun `a library story reads from its from, assumes what it uses known there, and brings in no lesson in the early tier`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = library(
            """{"points": {"foundation-end": "trip"}, "stories": ["trip", "early", "late", "set"]}""",
            "trip" to "" to listOf("a" to """"paragraphs": [[["猫です。", "A cat."]]]""", "b" to """"paragraphs": [[["犬です。", "A dog."]]]"""),
            "early" to """"kind": "library", "from": "trip/a",""" to listOf("x" to """"paragraphs": [[["猫は？", "The cat?"]]]"""),
            "late" to """"kind": "library", "from": "foundation-end",""" to listOf("x" to """"paragraphs": [[["犬は？", "The dog?"]]]"""),
            "set" to """"kind": "library", "from": "trip/a", "setting": "foundation",""" to listOf("x" to """"paragraphs": [[["猫。", "A cat."]]]"""),
        )
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            fun series(id: String) = tools.catalog.series.first { it.id == id }
            assertEquals(listOf("trip/a" to false, "early/x" to true), tools.walk(series("early")).map { it.chapter.story.id to it.own })
            assertEquals(listOf("trip/a", "trip/b", "late/x"), tools.walk(series("late")).map { it.chapter.story.id })
            assertTrue(tools.earlyTier(series("early")))
            assertFalse(tools.earlyTier(series("late")), "foundation-end itself is past the early tier")
            assertFalse(tools.earlyTier(series("set")), "a story set in the foundation has no cast of its own")
            assertEquals(listOf(true, false, false, false), listOf("early", "late", "set", "trip").map { tools.catalog.series.first { s -> s.id == it }.earlyTier }, "the app model agrees with earlyTier")
            assertTrue(tools.catalog.series.first { it.id == "set" }.setInFoundation)
            assertTrue(tools.startsEarly(series("set")), "but it brings in no lesson there either")
            val cat = tools.needs.getValue("trip/a").words.single().wordId!!
            val dog = tools.needs.getValue("trip/b").words.single().wordId!!
            // It uses 猫, known at its from, and brings in は itself.
            assertEquals(StoryTools.Assumes(listOf(cat), emptyList()), tools.assumes.getValue("early"))
            assertEquals(StoryTools.Assumes(listOf(dog), emptyList()), tools.assumes.getValue("late"))
            val problems = StoryCheck(tools, setOf(StoryCheck.Group.LIBRARY)).problems.filter { it.rule == "library-early-lesson" }.map { it.toString() }
            assertEquals(listOf("early/x: brings in wa, but an early-tier story brings in no lesson: use grammar met by trip/a, or start it from foundation-end"), problems)
            assertTrue("\"early\":{\"words\":[$cat]" in tools.assumesJson(), tools.assumesJson())
        }
    }

    /**
     * Everyone who speaks in a library story is met in it (#684), someone met before its `from` as a cameo and
     * only them, and a chapter with little room under its allowance there is a warning. Skipped where the
     * dictionary isn't built.
     */
    @Test
    fun `a library story meets everyone who speaks in it, as cameos, and leaves room under its allowance`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val yuki = """{"name": "ユキ", "about": "a housemate", "voice": "woman"}"""
        val root = library(
            """{"points": {"foundation-end": "trip"}, "stories": ["trip", "quiet", "set", "cameo", "again", "full"]}""",
            "trip" to "" to listOf("a" to """"meets": [$yuki], "paragraphs": [[["ユキ|「猫です。」", "It's a cat."]]]"""),
            "quiet" to """"kind": "library", "from": "trip",""" to listOf("x" to """"paragraphs": [[["ユキ|「猫だ。」", "A cat."]]]"""),
            // Set in the foundation's scenes, its cast speak without being met again.
            "set" to """"kind": "library", "from": "trip", "setting": "foundation",""" to listOf("x" to """"paragraphs": [[["ユキ|「犬だ。」", "A dog."]]]"""),
            "cameo" to """"kind": "library", "from": "trip",""" to listOf(
                "x" to """"meets": [${yuki.replace("}", ", \"cameo\": true}")}, {"name": "ケンタ", "about": "a friend", "voice": "man", "cameo": true}], "paragraphs": [[["ユキ|「猫だ。」", "A cat."]]]""",
            ),
            "again" to """"kind": "library", "from": "trip",""" to listOf("x" to """"meets": [$yuki], "paragraphs": [[["ユキ|「猫だ。」", "A cat."]]]"""),
            "full" to """"kind": "library", "from": "trip",""" to listOf("x" to """"paragraphs": [[["犬と魚と鳥。", "A dog, a fish and a bird."]]]"""),
        )
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val check = StoryCheck(tools, setOf(StoryCheck.Group.LIBRARY))
            assertEquals(
                listOf(
                    "quiet/x: ユキ speaks, but isn't met in this story: add them to its \"meets\" with \"cameo\": true, so it stands alone",
                    "cameo/x: ケンタ is a cameo, but isn't met before trip/a: take out \"cameo\"",
                    "again/x: ユキ is met before trip/a: mark them \"cameo\": true, so a reader who knows them isn't told they met them",
                ),
                check.problems.filter { it.rule in setOf("library-speaks-unmet", "library-cameo-unmet", "library-cameo-unmarked") }.map { it.toString() },
            )
            assertEquals(
                listOf("full: little room under the allowance at trip/a, so a learner who lacks a word it assumes may not fit: new words in chapter 1 (3 of 3) (see core/build/reports/library.md)"),
                check.warnings.filter { it.rule == "library-headroom" }.map { it.toString() },
            )
            assertTrue("## T (`full`)" in check.libraryMarkdown(), check.libraryMarkdown())
        }
    }

    /**
     * A story's premise reaches the app, and someone it introduces is met in its first chapter as such, so no end
     * page calls them a new face (#1286); anywhere else that's a problem. Skipped where the dictionary isn't built.
     */
    @Test
    fun `a premise reaches the app and only its story's first chapter meets someone through it`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val alex = """{"name": "アレックス", "about": "from Canada", "voice": "man", "premise": true}"""
        val root = library(
            """{"points": {"foundation-end": "trip"}, "stories": ["trip", "half"]}""",
            "trip" to """"premise": "Alex lands. Alex tells this story himself.", "premise_short": "Alex lands.",""" to listOf(
                "a" to """"meets": [$alex], "paragraphs": [[["猫です。", "It's a cat."]]]""",
                "b" to """"meets": [${alex.replace("アレックス", "ユキ").replace("man", "woman")}], "paragraphs": [[["アレックス|「猫です。」", "It's a cat."]]]""",
            ),
            "half" to """"after": ["trip"], "premise": "Only one.",""" to listOf("x" to """"paragraphs": [[["猫です。", "It's a cat."]]]"""),
        )
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val trip = tools.catalog.series.first { it.id == "trip" }
            assertEquals("Alex lands. Alex tells this story himself." to "Alex lands.", trip.premise to trip.premiseShort)
            assertTrue(trip.chapters.first().meets.single().premise)
            assertEquals(
                listOf(
                    "trip/b: ユキ is marked \"premise\", but only a story's first chapter, under its \"premise\", can meet someone that way",
                    "half: give it both \"premise\" and \"premise_short\", or neither",
                ),
                StoryCheck(tools, setOf(StoryCheck.Group.CAST)).problems.filter { it.rule == "cast-premise" }.map { it.toString() },
            )
        }
    }

    /** A story root in a temporary folder: stories.json as [listing], each story's id and story.json fields to its chapters' slugs and fields. */
    private fun library(listing: String, vararg stories: Pair<Pair<String, String>, List<Pair<String, String>>>): File {
        val root = Files.createTempDirectory("stories").toFile()
        val series = File(root, "tools/stories/series").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText(listing)
        File(root, "tools/stories/grammar.json").writeText(
            """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]]},
                {"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]}]""",
        )
        for ((head, chapters) in stories) {
            val (id, extra) = head
            val dir = File(series, id).apply { mkdirs() }
            File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": [${chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, body) in chapters) File(dir, "$slug.json").writeText("""{"title": "T", "plot": "P", $body}""")
        }
        return root
    }

    /**
     * The gate end to end, on the bundled stories (#601): The White Car 2 brings in ～ば, the first gated
     * topic. Read in order up to it, a learner below [StoryPath.GATE] common words finds it waiting on
     * the gate; at the gate it's open, with the ～ば lesson first. The walk itself is past the gate there.
     * Skipped where the dictionary isn't built.
     */
    @Test
    fun `The White Car 2 waits on the gate below 400 common words and opens with the ～ば lesson at 400`() {
        BundledStories.tools().let { tools ->
            val walk = tools.walk(tools.catalog.series.first { it.id == "white-car" })
            val at = walk.indexOfFirst { it.chapter.story.id == "white-car/how-do-i-get-one" }
            val before = walk[at - 1]
            val needs = tools.needs.getValue("white-car/how-do-i-get-one")
            assertTrue(tools.catalog.topic("ba")!!.gated, "～ば is gated")
            assertEquals(listOf("ba"), needs.brings)
            assertTrue(walk[at].common >= StoryPath.GATE, "the main walk is past the gate before it: ${walk[at].common}")

            fun gap(common: Int) = StoryPath.gap(needs, { it in before.words }, before.grammar, tools.catalog, StoryPath.gateOpen(common))
            val shut = gap(StoryPath.GATE - 1)
            assertFalse(shut.ready)
            assertTrue(shut.grammarLocked)
            assertEquals(listOf("ba"), shut.gated)
            assertEquals(Waits.Gate, shut.waits(listOf("～ば")))
            assertEquals("at 400 common words", StoryPath.opensAfter(listOf(shut)) { listOf("～ば" to null) })

            val open = gap(StoryPath.GATE)
            assertTrue(open.ready)
            assertEquals("ba", open.lesson)
            // It leads with its own line, in words met by then, not the chapter's 免許って (#2139).
            assertTrue("ba" !in needs.leads, "its lesson leads with its own line")
        }
    }

    /**
     * The most common N5 words, whose count opens gated grammar, are the app's: N5 by the levels the app
     * reads (its dictionary's `levels()`), ranked in the top 3,000 by its `freqRanks()`, but not あ, which no
     * one ever starts ([NotReviewed], #1116).
     */
    @Test
    fun `the common N5 words are N5 by the app's own levels`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        BundledStories.tools().let { tools ->
            DriverManager.getConnection("jdbc:sqlite:${db.path}").use { conn ->
                fun query(sql: String) = conn.createStatement().use { st -> st.executeQuery(sql).use { rs -> buildMap { while (rs.next()) put(rs.getLong(1), rs.getInt(2)) } } }
                val levels = query("SELECT id, jlpt FROM word WHERE jlpt > 0")
                val ranks = query("SELECT id, freq_rank FROM word WHERE jlpt > 0 AND freq_rank IS NOT NULL")
                assertEquals(levels.filter { (id, level) -> level == 5 && (ranks[id] ?: Int.MAX_VALUE) <= 3000 && !NotReviewed.has(id) && !LearnedAs.has(id) }.keys.sorted(), tools.common)
            }
            assertTrue(tools.common.size > StoryPath.GATE)
        }
    }

    /**
     * Counters and number words are N5 (#1216; the JLPT lists left them out): an N4 entrant's fill covers each
     * one a fresh N4 install met as a new word, a beginner still meets each as new in its chapter, and the
     * counting lesson still comes before The Share House's festival chapter. Skipped where the dictionary isn't built.
     */
    @Test
    fun `counters and number words are known to a level entrant, new to a beginner, and keep their lesson`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        // 人 にん, 年 ねん, 分 ふん, 一回, 九月 and 十月, ない (無い), each where the stories bring it in.
        val cases = listOf(
            Triple("the-band", "the-band/the-guitarist", 2149890L),
            Triple("the-letter", "the-letter/were-you-scared", 2084840L),
            Triple("the-first-bus", "the-first-bus/the-four-fifty", 1502840L),
            Triple("share-house", "share-house/game-night", 1161310L),
            Triple("dads-first-race", "dads-first-race/the-poster", 1243660L),
            Triple("dads-first-race", "dads-first-race/the-poster", 1334570L),
            Triple("the-band", "the-band/a-call-from-alex", 1529520L),
        )
        StoryTools.open(File("..")).use { tools ->
            val levels = DriverManager.getConnection("jdbc:sqlite:${db.path}").use { conn ->
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT id, jlpt FROM word WHERE id IN (${cases.joinToString { it.third.toString() }})").use { rs ->
                        buildMap { while (rs.next()) put(rs.getLong(1), rs.getInt(2)) }
                    }
                }
            }
            for ((series, chapter, id) in cases) {
                assertEquals(5, levels[id], "$id is N5")
                assertTrue(id in ReadLevel.covered(4, levels), "an N4 fill covers $id")
                val walk = tools.walk(tools.catalog.series.first { it.id == series })
                val at = walk.indexOfFirst { it.chapter.story.id == chapter }
                assertTrue(id !in walk[at - 1].words && id in walk[at].words, "$id is new to a beginner in $chapter")
            }
            assertTrue("counters" in tools.needs.getValue("share-house/the-festival").teaches, "the counting lesson stays")
        }
    }

    private val bundled = StorySource.pathJson(File(".."))
}
