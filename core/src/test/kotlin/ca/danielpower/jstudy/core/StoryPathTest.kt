package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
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
        val lessons = mapOf("te" to ("～て" to "Arrival 7"), "yo" to ("よ" to null)).let { m -> { point: String -> m[point] } }
        assertEquals("after 4 more of their words", StoryPath.opensAfter(listOf(gap(5), gap(7)), lessons))
        assertEquals("after 1 more of its words", StoryPath.opensAfter(listOf(gap(4)), lessons))
        // The lesson, with the chapter that teaches it when there's one.
        assertEquals("after the ～て lesson (Arrival 7)", StoryPath.opensAfter(listOf(gap(9), gap(2, listOf("te"))), lessons))
        assertEquals("after the よ lesson", StoryPath.opensAfter(listOf(gap(2, listOf("yo"))), lessons))
        // A point with no lesson to name falls back to the words.
        assertEquals("after 6 more of its words", StoryPath.opensAfter(listOf(gap(9, listOf("odd"))), lessons))
        assertNull(StoryPath.opensAfter(listOf(gap(1, listOf("odd"))), lessons))
    }

    @Test
    fun `a chapter waiting only on a lesson that's open now opens with it`() {
        fun gap(words: Int, grammar: List<String> = emptyList()) = StepGap(List(words) { StepWord(it.toLong(), "w$it") }, grammar, 3)
        val open = setOf("kara-because", "te")
        // Yuki's song after Autumn: its new words fit, and Autumn's から lesson can be taken now (#382).
        assertTrue(StoryPath.opensWithLesson(gap(2, listOf("kara-because")), open::contains))
        assertTrue(StoryPath.opensWithLesson(gap(0, listOf("kara-because", "te")), open::contains))
        // Too many new words: the lesson alone wouldn't open it.
        assertFalse(StoryPath.opensWithLesson(gap(5, listOf("kara-because")), open::contains))
        // One of its lessons isn't open yet.
        assertFalse(StoryPath.opensWithLesson(gap(1, listOf("kara-because", "yo")), open::contains))
        // Only words hold it back, or nothing does.
        assertFalse(StoryPath.opensWithLesson(gap(5), open::contains))
        assertFalse(StoryPath.opensWithLesson(gap(1), open::contains))
    }

    @Test
    fun `a chapter waits for its grammar to be taught, unless it teaches it`() {
        val story = needs("猫は犬です。")
        val none = StoryPath.gap(story, { true }, emptySet())
        assertEquals(listOf("desu", "wa"), none.grammar)
        assertFalse(none.ready)
        assertTrue(StoryPath.gap(story, { true }, setOf("wa", "desu")).ready)
        assertTrue(StoryPath.gap(needs("猫は犬です。", teaches = listOf("wa", "desu")), { true }, emptySet()).ready)
    }

    @Test
    fun `the solver reads whatever is open until nothing is, and finds what can't be reached`() {
        val lesson = needs("猫は猫です。", teaches = listOf("wa", "desu"))
        val story = needs("犬は魚です。")
        val far = needs("犬は魚と好きです。")
        assertEquals(listOf(1, 0), StoryPath.solve(listOf(story, lesson)))
        assertEquals(listOf(0, 1), StoryPath.solve(listOf(lesson, story, far)))
    }

    @Test
    fun `a side story says the story or chapter it branches off`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val ramen = PathSeries("ramen", "Ramen night", "", emptyList(), listOf(chapter("ramen/a", 1), chapter("ramen/b", 2), chapter("ramen/c", 3)))
        val konbini = PathSeries("konbini", "Midnight konbini", "", listOf("ramen"), listOf(chapter("konbini/a", 1)), side = true)
        val catalog = StoryCatalog(listOf(ramen, konbini), emptyList())
        assertEquals("Ramen night 3 · ramen/c", catalog.branchesFrom("ramen/c"))
        assertEquals("Ramen night", catalog.branchesFrom("ramen"))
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
    fun `finishing a chapter opens the stories that branch off it, once all they follow is read`() {
        fun chapter(id: String, n: Int) = Chapter(PathStory(id, id, "", emptyList()), n, null, emptyList())
        val ramen = PathSeries("ramen", "Ramen night", "", emptyList(), listOf(chapter("ramen/a", 1), chapter("ramen/b", 2)))
        val house = PathSeries("house", "House", "", listOf("ramen"), listOf(chapter("house/a", 1), chapter("house/b", 2)))
        val wait = PathSeries("wait", "The wait", "", listOf("ramen/a"), listOf(chapter("wait/a", 1)), side = true)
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
    fun `a chapter's topic is new in it on a first reading, in whichever chapter that lists it you reach first`() {
        fun chapter(id: String, n: Int, topic: String?) = Chapter(PathStory(id, id, "", emptyList()), n, topic, emptyList())
        val ta = GrammarTopic("ta", "～た", "Did", listOf("ta"), "", PathStory("grammar/ta", "～た", "来た。", listOf("Came.")))
        val catalog = StoryCatalog(
            series = listOf(PathSeries("s", "S", "", emptyList(), listOf(chapter("s/1", 1, "ta"), chapter("s/2", 2, "ta"), chapter("s/3", 3, null)))),
            grammar = listOf(ta),
        )
        assertEquals(ta, catalog.teaches("s/1", emptySet()))
        assertEquals(ta, catalog.teaches("s/2", emptySet()))
        // Read again, it's nothing new.
        assertNull(catalog.teaches("s/1", setOf("s/1")))
        // Learned in one chapter, it isn't new in the other.
        assertNull(catalog.teaches("s/2", setOf("s/1")))
        assertNull(catalog.teaches("s/3", emptySet()))
        assertNull(catalog.teaches("grammar/ta", emptySet()))
        // Known before reading, such as from your level, it isn't new either.
        assertNull(catalog.teaches("s/1", emptySet(), knew = setOf("ta")))
        assertEquals(ta, catalog.teaches("s/1", emptySet(), knew = setOf("wa")))
    }

    @Test
    fun `grammar a level learner knows from setup isn't new in the chapter that teaches it`() {
        fun chapter(id: String, n: Int, topic: String?) = Chapter(PathStory(id, id, "", emptyList()), n, topic, emptyList())
        val desu = GrammarTopic("desu", "だ / です", "Is", listOf("desu"), "", PathStory("grammar/desu", "だ", "日本だ。", listOf("It's Japan.")))
        val catalog = StoryCatalog(
            series = listOf(PathSeries("arrival", "Arrival", "", emptyList(), listOf(chapter("arrival/1", 1, "desu")))),
            grammar = listOf(desu),
        )
        // What the setup fill marks seen, and the path start counts, for each level.
        fun knew(level: Int) = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
        // N4 knows だ (N5), so nothing is blue, the pane names no grammar and the end page lists none.
        assertNull(catalog.teaches("arrival/1", emptySet(), knew(4)))
        assertNull(catalog.teaches("arrival/1", emptySet(), knew(5)))
        // With no level (Neither, or Both at None), it's taught as before.
        assertEquals(desu, catalog.teaches("arrival/1", emptySet(), knew(ReadLevel.NONE)))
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
    }

    /**
     * Checks the bundled stories against the real dictionary (StoryCheck),
     * and that the files the story tools write are up to date. Needs the
     * dictionary built (python3 tools/dictionary/build_dictionary.py), so
     * it's skipped where it isn't. Writes build/reports/story-path.txt.
     */
    @Test
    fun `every chapter of the bundled stories can be reached from knowing nothing`() {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        StoryTools.open(root).use { tools ->
            val check = StoryCheck(tools)
            val problems = check.problems.map { it.toString() }.toMutableList()
            // Writers read the summaries in place of every chapter, so they must match the stories.
            for ((file, text) in tools.outputs()) {
                if (!file.exists() || file.readText() != text) problems += "${file.relativeTo(root)} is out of date: run ./gradlew -PcoreOnly=true :core:stories"
            }
            // The app shows the stories as the tools read them.
            for ((file, text) in StoryText.write(tools.text)) assertEquals(tools.text.filterKeys { StoryText.file(it) == file }, StoryText.parse(text), "$file reads back as written")
            assertEquals(tools.needs, StoryPath.parseNeeds(StoryPath.writeNeeds(tools.needs), tools.catalog), "the index reads back as written")
            assertEquals(tools.senses, StorySenses.parse(StorySenses.write(tools.senses)), "the sense pins read back as written")

            File("build/reports").mkdirs()
            File("build/reports/story-path.txt").writeText(check.report() + problems.drop(check.problems.size).joinToString("") { "$it\n" })
            assertTrue(problems.isEmpty(), problems.distinct().joinToString("\n"))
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
            val problems = StoryCheck(tools).problems.map { it.toString() }.filter { "senses:" in it }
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
            val problems = StoryCheck(tools).problems.map { it.toString() }.filter { "entries:" in it }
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

    private val bundled = StorySource.pathJson(File(".."))
}
