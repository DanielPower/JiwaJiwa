package ca.danielpower.jstudy.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StorySourceTest {
    /** A tools/stories tree with one story, "trip", whose story.json lists [listed] and which has a file for each of [files]. */
    private fun root(listed: List<String>, files: List<String> = listed, chapter: String = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."]]]}""", grammar: String = "[]"): File {
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText(grammar)
        File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": [${listed.joinToString { "\"$it\"" }}]}""")
        for (f in files) File(dir, "$f.json").writeText(chapter)
        return root
    }

    private fun chapterIds(root: File) =
        StoryPath.parse(StorySource.pathJson(root)).chapters.map { it.second.story.id }

    @Test
    fun `chapters take their ids from their slugs, in the order story json lists them`() {
        assertEquals(listOf("trip/the-airport", "trip/arrival"), chapterIds(root(listOf("the-airport", "arrival"))))
    }

    @Test
    fun `a chapter file story json doesn't list, or a listed one with no file, is an error`() {
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("a"), files = listOf("a", "b"))) }
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("a", "b"), files = listOf("a"))) }
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("Not A Slug"))) }
    }

    /**
     * "trip" with chapters a and b, and side-trip's moved in between, declared moved by [moved]; "next" follows trip and
     * "further" follows next, "late" follows trip's b, and "aside" its a.
     */
    private fun movedRoot(moved: String): File {
        val root = root(listOf("a", "side-trip/side-trip", "b"), files = listOf("a", "b"))
        val series = File(root, "tools/stories/series")
        File(series, "side-trip").mkdirs()
        File(series, "side-trip/side-trip.json").writeText(File(series, "trip/a.json").readText())
        File(series, "trip/story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a", "side-trip/side-trip", "b"], "moved": {$moved}}""")
        for ((id, after) in listOf("next" to "trip", "further" to "next", "late" to "trip/b", "aside" to "trip/a")) {
            File(series, id).mkdirs()
            File(series, "$id/a.json").writeText(File(series, "trip/a.json").readText())
            File(series, "$id/story.json").writeText("""{"title": "T", "blurb": "B", "after": ["$after"], "chapters": ["a"]}""")
        }
        File(root, "tools/stories/stories.json").writeText("""["trip", "next", "further", "late", "aside"]""")
        return root
    }

    @Test
    fun `a declared move marks the chapter only for someone who'd passed it before then`() {
        val catalog = StoryPath.parse(StorySource.pathJson(movedRoot(""""side-trip/side-trip": "2026-12-05T02:42:04Z"""")))
        val trip = catalog.series.first()
        val moved = trip.chapters[1]
        val at = trip.moved.getValue(moved.story.id)
        fun passed(vararg read: Pair<String, Long>) = catalog.movedPast(trip, moved) { read.toMap()[it] }
        // A later chapter of the story, or one of a story that follows it, read before the move.
        assertTrue(passed("trip/b" to at - 1))
        assertTrue(passed("next/a" to at - 1))
        // Further along: a story following one that follows it, or one following a chapter after it.
        assertTrue(passed("further/a" to at - 1))
        assertTrue(passed("late/a" to at - 1))
        // Read since: you came to it in order, and passing it by is your choice.
        assertFalse(passed("trip/b" to at + 1, "next/a" to at + 1, "further/a" to at + 1, "late/a" to at + 1))
        // Nothing past it: partway through, or a story that branches off earlier.
        assertFalse(passed("trip/a" to at - 1, "aside/a" to at - 1))
        assertFalse(passed())
        // A chapter no move names is never marked.
        assertFalse(catalog.movedPast(trip, trip.chapters[0]) { at - 1 })
    }

    @Test
    fun `a move must name a chapter moved in, with a time`() {
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(movedRoot(""""a": "2026-12-05T02:42:04Z"""")) }
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(movedRoot(""""side-trip/side-trip": "yesterday"""")) }
    }

    @Test
    fun `a chapter moved in from a story of its own keeps its id and its folder`() {
        val root = root(listOf("a", "side-trip/side-trip", "b"), files = listOf("a", "b"))
        File(root, "tools/stories/series/side-trip").mkdirs()
        val chapter = File(root, "tools/stories/series/trip/a.json").readText()
        File(root, "tools/stories/series/side-trip/side-trip.json").writeText(chapter)
        assertEquals(listOf("trip/a", "side-trip/side-trip", "trip/b"), chapterIds(root))
        // Left out of every story, its chapter would vanish from the app.
        File(root, "tools/stories/series/side-trip/extra.json").writeText(chapter)
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root) }
    }

    @Test
    fun `a story split off another lists its chapters by id, and they keep their ids and folder`() {
        val root = root(listOf("a"), files = listOf("a", "b", "c"))
        File(root, "tools/stories/series/later").mkdirs()
        File(root, "tools/stories/series/later/story.json")
            .writeText("""{"title": "Later", "blurb": "B", "after": ["trip"], "chapters": ["trip/b", "trip/c"]}""")
        File(root, "tools/stories/stories.json").writeText("""["trip", "later"]""")
        assertEquals(listOf("trip/a", "trip/b", "trip/c"), chapterIds(root))
        val later = StoryPath.parse(StorySource.pathJson(root)).series.single { it.id == "later" }
        assertEquals(listOf("trip/b", "trip/c"), later.chapters.map { it.story.id })
        // Listed by both, a chapter would be in two stories.
        File(root, "tools/stories/series/trip/story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a", "b"]}""")
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root) }
    }

    @Test
    fun `a note sits before the paragraph after it and never opens a chapter`() {
        val chapter = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."]], {"note": "N"}, [["駅だ。", "The station."]]]}"""
        val notes = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story.notes
        assertEquals(listOf(LessonNote(1, "N")), notes)
        val first = """{"title": "T", "plot": "P", "paragraphs": [{"note": "N"}, [["来た。", "I'm here."]]]}"""
        val error = assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("a"), chapter = first)) }
        assertTrue("note" in error.message.orEmpty())
    }

    @Test
    fun `a stage line ends the paragraph before it and sits before the next, out of the text and its English`() {
        val chapter = """{"title": "T", "plot": "P", "paragraphs": [
            [{"stage": "Alex lands."}, ["来た。", "I'm here."], ["駅だ。", "The station."], {"stage": "Yuki points."}, ["あれ。", "That one."]],
            [["行こう。", "Let's go."], {"stage": "They go."}]]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(listOf("来た。駅だ。", "あれ。", "行こう。"), story.body.split("\n\n"))
        assertEquals(listOf("I'm here.", "The station.", "That one.", "Let's go."), story.translations)
        assertEquals(listOf(StageLine(0, "Alex lands."), StageLine(1, "Yuki points."), StageLine(3, "They go.")), story.stages)
        assertEquals(mapOf(0 to listOf("Alex lands."), 1 to listOf("Yuki points."), 3 to listOf("They go.")), stagesBefore(story.stages))
    }

    @Test
    fun `a stage line is one English string and nothing else`() {
        for (stage in listOf("""{"stage": "A.", "note": "B"}""", """{"stage": 5}""", """{"stages": "A."}""")) {
            val chapter = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."], $stage]]}"""
            val error = assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("a"), chapter = chapter)) }
            assertTrue("stage" in error.message.orEmpty(), error.message)
        }
    }

    @Test
    fun `stage lines come with the paragraphs beside them as written, for the check`() {
        val chapter = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."], {"stage": "Yuki waves."}, ["あれ。", "That one."]], [{"stage": "Alone."}]]}"""
        assertEquals(
            listOf(StorySource.Stage("trip/a", "Yuki waves.", "I'm here.", "That one."), StorySource.Stage("trip/a", "Alone.", null, null)),
            StorySource.stages(root(listOf("a"), chapter = chapter)),
        )
    }

    @Test
    fun `a chapter's description and image brief come through, the description in the app's index`() {
        val chapter = """{"title": "T", "plot": "P", "description": "Alex looks for the station.", "image": "A busy station.", "image_shared": "trip/z", "paragraphs": [[["来た。", "I'm here."]]]}"""
        val json = StorySource.pathJson(root(listOf("a"), chapter = chapter))
        val read = StoryPath.parse(json).chapters.single().second
        assertEquals("Alex looks for the station.", read.description)
        assertEquals("A busy station.", read.image)
        assertEquals("trip/z", read.imageShared)
        // The app reads the index at start: the description and a shared image are there, the brief only in the text file.
        val index = StoryPath.parse(StoryPath.split(json).first).chapters.single().second
        assertEquals("Alex looks for the station.", index.description)
        assertEquals("trip/z", index.imageShared)
        assertEquals("", index.image)
        // Left out, both are empty, as most chapters' are for now.
        val plain = StoryPath.parse(StorySource.pathJson(root(listOf("a")))).chapters.single().second
        assertEquals("" to "", plain.description to plain.image)
    }

    @Test
    fun `a line written wholly in 『』 goes on a line of its own, as a speaker's quote does`() {
        val paragraph = listOf(
            "ケンタは、カレンダーに書いた。" to "Kenta wrote on the calendar:",
            "『外の壁。』" to "Outside walls.",
            "月曜日には、もう、『屋根のライブ』と書いてある。" to "Monday already said Roof show.",
            "ユキ|「よし。」" to "Right.",
            "『ただいま。』" to "I'm home.",
            "『ここで、待ってる。』" to "I'm waiting here.",
        ).joinToString(prefix = "[", postfix = "]") { (jp, en) -> "[\"$jp\", \"$en\"]" }
        val root = root(listOf("a"), chapter = """{"title": "T", "plot": "P", "meets": [{"name": "ユキ", "about": "a housemate"}], "paragraphs": [$paragraph]}""")
        val story = StoryPath.parse(StorySource.pathJson(root)).chapters.single().second.story
        // 『屋根のライブ』 inside a sentence stays in it.
        assertEquals(
            listOf("ケンタは、カレンダーに書いた。", "『外の壁。』", "月曜日には、もう、『屋根のライブ』と書いてある。", "ユキ|「よし。」", "『ただいま。』", "『ここで、待ってる。』"),
            story.body.split("\n\n"),
        )
        assertEquals(6, story.translations.size)
    }

    @Test
    fun `a quote with no speaker goes on a line of its own, not on from the sentence before it`() {
        // As written in The First Bus and Kenta's Village (#1017): a message read out, then the narration again.
        val paragraph = listOf(
            "すぐ、母から、メッセージが来た。" to "A message came back from his mother at once.",
            "「本当？うれしい。待ってるね。」" to "Really? I'm so glad. I'll be waiting.",
            "ケンタは、少しだけ笑った。" to "Kenta smiled a little.",
            "「帰る」と書いて、送った。" to "He wrote I'm coming home and sent it.",
            "「十年。」「十年？」" to "Ten years. Ten years?",
        ).joinToString(prefix = "[", postfix = "]") { (jp, en) -> "[\"$jp\", \"$en\"]" }
        val root = root(listOf("a"), chapter = """{"title": "T", "plot": "P", "paragraphs": [$paragraph]}""")
        val story = StoryPath.parse(StorySource.pathJson(root)).chapters.single().second.story
        // 「帰る」 inside a sentence stays in it.
        assertEquals(
            listOf("すぐ、母から、メッセージが来た。", "「本当？うれしい。待ってるね。」", "ケンタは、少しだけ笑った。「帰る」と書いて、送った。", "「十年。」「十年？」"),
            story.body.split("\n\n"),
        )
        assertEquals(5, story.translations.size)
    }

    @Test
    fun `names say what they are, from names json or the cast's about`() {
        val root = root(listOf("a"), chapter = """{"title": "T", "plot": "P", "meets": [{"name": "ユキ", "about": "a housemate", "voice": "woman"}], "paragraphs": [[["ユキ|「成田だ。」", "\"Narita.\""]]]}""")
        File(root, "tools/stories/names.json").writeText("""{"成田": "Narita, Tokyo's main international airport"}""")
        val catalog = StoryPath.parse(StorySource.pathJson(root))
        assertEquals("Narita, Tokyo's main international airport", catalog.nameGloss("成田"))
        assertEquals("A housemate", catalog.nameGloss("ユキ"), "the cast's about, capitalized as names.json writes")
        assertEquals(null, catalog.nameGloss("東京"))
    }

    @Test
    fun `a name says what the chapter that introduces them does, whatever order the stories are listed in`() {
        fun chapter(id: String, about: String) =
            """{"id": "$id", "title": "T", "body": "来た。", "translations": ["I'm here."], "meets": [{"name": "ユキ", "about": "$about"}]}"""
        // The later story is listed first, and meets her again with a fuller about that gives the plot away.
        val path = """{"series": [
            {"id": "later", "title": "L", "after": ["first/two"], "chapters": [${chapter("later/one", "sings at the festival")}]},
            {"id": "first", "title": "F", "chapters": [{"id": "first/one", "title": "T", "body": "来た。", "translations": ["I'm here."]}, ${chapter("first/two", "lives in the share house")}]}
        ], "grammar": []}"""
        assertEquals("Lives in the share house", StoryPath.parse(path).nameGloss("ユキ"))
    }

    @Test
    fun `a chapter's pinned readings reach the app`() {
        val chapter = """{"title": "T", "plot": "P", "readings": {"方": "かた"}, "paragraphs": [[["あの方だ。", "It's that person."]]]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(mapOf("方" to "かた"), story.readings)
    }

    @Test
    fun `a chapter's pinned senses reach the app`() {
        val chapter = """{"title": "T", "plot": "P", "senses": {"うまい": 2}, "paragraphs": [[["うまい。", "Delicious."]]]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(mapOf("うまい" to 2), story.senses)
        assertEquals(emptyMap(), story.glosses)
    }

    @Test
    fun `a sense pinned by a gloss reaches the app as that gloss`() {
        val chapter = """{"title": "T", "plot": "P", "senses": {"うまい": 2, "浴びる": "to take (e.g. shower)"}, "paragraphs": [[["うまい。", "Delicious."]]]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(mapOf("うまい" to 2), story.senses)
        assertEquals(mapOf("浴びる" to "to take (e.g. shower)"), story.glosses)
    }

    @Test
    fun `a chapter's pinned entries reach the app`() {
        val chapter = """{"title": "T", "plot": "P", "entries": {"ベース": 2845313}, "paragraphs": [[["ベースだ。", "It's a bass."]]]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(mapOf("ベース" to 2845313L), story.entries)
    }

    @Test
    fun `a warm-up's sense pins name the words its text writes that way`() {
        val takai = ReadingWord("たかい", "たかい", "たかい", WordKind.WORD, 7, emptyList(), emptyList())
        val sushi = ReadingWord("すし", "すし", "すし", WordKind.WORD, 8, emptyList(), emptyList())
        assertEquals(mapOf(7L to 1), StorySenses.inWarmUp(mapOf("たかい" to 2), listOf(listOf(sushi), listOf(takai))))
        assertEquals(emptyMap(), StorySenses.inWarmUp(emptyMap(), listOf(listOf(takai))))
    }

    @Test
    fun `a word's first use gives the sense and gloss a token repair sets, and a plain first use gives none`() {
        fun mou(sense: Int?) = ReadingWord("もう", "もう", "もう", WordKind.WORD, 1012480, emptyList(), emptyList(), sense = sense, gloss = sense?.let { "more" })
        val one = ReadingWord("一", "一", "いち", WordKind.WORD, 1160790, emptyList(), emptyList())
        assertEquals(mapOf(1012480L to StorySenses.Use(2, "more")), StorySenses.firstUses(listOf(listOf(mou(2), one), listOf(mou(null)))))
        assertEquals(emptyMap(), StorySenses.firstUses(listOf(listOf(mou(null)), listOf(mou(2), one))))
    }

    @Test
    fun `a card takes a word's first use's sense and gloss unless a chapter pins the word`() {
        val dekiru = 1340450L
        val friend = StorySenses.Use(2, "to make (a friend)")
        // 友達ができた first, and no pin: the card says "to make (a friend)" (#861).
        assertEquals(mapOf(dekiru to friend), StorySenses.forCards(emptyMap(), mapOf(dekiru to friend)))
        // A pin by number wins, with no gloss of the first use's; a gloss pin brings its own.
        assertEquals(mapOf(dekiru to StorySenses.Use(0, null)), StorySenses.forCards(mapOf(dekiru to StorySenses.Use(0, null)), mapOf(dekiru to friend)))
        assertEquals(mapOf(dekiru to StorySenses.Use(0, "to be able to do")), StorySenses.forCards(mapOf(dekiru to StorySenses.Use(0, "to be able to do")), mapOf(dekiru to friend)))
        // A word whose first use has no repair keeps only its pin.
        assertEquals(mapOf(1547450L to StorySenses.Use(0, "to dash over oneself (e.g. water)")), StorySenses.forCards(mapOf(1547450L to StorySenses.Use(0, "to dash over oneself (e.g. water)")), emptyMap()))
    }

    @Test
    fun `sense pins read back as written`() {
        val senses = mapOf(1310460L to 1, 1586265L to 1)
        assertEquals(senses, StorySenses.parse(StorySenses.write(senses)))
        assertEquals(emptyMap(), StorySenses.parse(StorySenses.write(emptyMap())))
    }

    @Test
    fun `gloss pins read back as written`() {
        val glosses = mapOf(1547450L to "to dash over oneself (e.g. water)", 1L to "say \"hi\"")
        assertEquals(glosses, StorySenses.parseGlosses(StorySenses.writeGlosses(glosses)))
        assertEquals(emptyMap(), StorySenses.parseGlosses(StorySenses.writeGlosses(emptyMap())))
    }

    @Test
    fun `a lesson's forms come after its first line and its more is folded after the rest`() {
        val grammar = """[{"id": "ta", "title": "～た", "title_en": "Did", "points": ["ta"], "summary": "Past: 来た.",
            "parts": [["来た。", "I'm here."], "Plain past.", ["見た。", "I saw it."]],
            "forms": {"head": ["Verb", "Past"], "rows": [["来る", "来た", "come"]]},
            "more": ["Polite: 来ました.", ["食べた。", "I ate."]]}]"""
        val topic = StoryPath.parse(StorySource.pathJson(root(listOf("a"), grammar = grammar))).grammar.single()
        assertEquals(2, topic.moreAt)
        assertEquals(listOf(LessonNote(1, "Plain past."), LessonNote(2, "Polite: 来ました.", more = true)), topic.page.notes)
        assertEquals(LessonForms(listOf("Verb", "Past"), listOf(FormRow("来る", "来た", "come"))), topic.forms)
        val blocks = Lessons.blocks(topic)
        assertEquals(
            listOf(LessonBlock.Summary::class, LessonBlock.Line::class, LessonBlock.Forms::class, LessonBlock.Note::class, LessonBlock.Line::class, LessonBlock.Note::class, LessonBlock.Line::class),
            blocks.map { it::class },
        )
        assertEquals(listOf(false, false, false, false, false, true, true), blocks.map { it.more })
        // Runs are numbered in the order they're shown: the summary's, the table's, then the notes'.
        assertEquals(listOf("来た", "来る", "来た", "来ました"), Lessons.runs(topic))
    }

    @Test
    fun `a topic's meaning for each form is kept, one for each form in its title`() {
        fun grammar(meanings: String) = """[{"id": "ko", "title": "これ / それ", "title_en": "This, that", "forms_en": $meanings,
            "points": ["ko"], "summary": "Pointing.", "parts": [["これだ。", "It's this."]]}]"""
        val topic = StoryPath.parse(StorySource.pathJson(root(listOf("a"), grammar = grammar("""["this", "that"]""")))).grammar.single()
        assertEquals(listOf("this", "that"), topic.formsEn)
        assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root(listOf("a"), grammar = grammar("""["this"]"""))) }
    }

    @Test
    fun `a forms table can have a column for each word in a set`() {
        val grammar = """[{"id": "ko", "title": "これ / それ", "title_en": "This", "points": ["ko"], "summary": "Pointing.",
            "parts": [["これだ。", "It's this."]],
            "forms": {"head": ["Near me", "Near you", "Over there", "Which"], "rows": [["これ", "それ", "あれ", "どれ", "thing"]]}}]"""
        val topic = StoryPath.parse(StorySource.pathJson(root(listOf("a"), grammar = grammar))).grammar.single()
        assertEquals(listOf(FormRow(listOf("これ", "それ", "あれ", "どれ"), "thing")), topic.forms?.rows)
        assertEquals(listOf("これ", "それ", "あれ", "どれ"), Lessons.runs(topic))
    }

    @Test
    fun `japanese in a chapter's notes is numbered on from one note to the next`() {
        val chapter = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."]], {"note": "母 is mother; た stays."},
            [["駅だ。", "The station."]], {"note": "駅, station, and 雨."}]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals("trip/a/notes", Lessons.notesId(story))
        assertEquals(listOf("母", "駅", "雨"), Lessons.noteRuns(story))
        val notes = Lessons.notes(story)
        assertEquals(
            listOf(LessonPiece.Japanese("母", 0), LessonPiece.English(" is mother; "), LessonPiece.English("た"), LessonPiece.English(" stays.")),
            notes[0],
        )
        assertEquals(listOf(1, 2), notes[1].filterIsInstance<LessonPiece.Japanese>().map { it.run })
    }

    @Test
    fun `a single kana named as a sound in a note is shown as written, and only a bracketed reading is flagged`() {
        val text = "きれい, pretty, ends in い, but it takes だ; small ゃ after し makes しゃ. あっち is said acchi."
        val chapter = """{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."]], {"note": "$text"}]}"""
        val story = StoryPath.parse(StorySource.pathJson(root(listOf("a"), chapter = chapter))).chapters.single().second.story
        assertEquals(listOf("きれい", "しゃ", "あっち"), Lessons.noteRuns(story))
        assertEquals(emptyList(), Lessons.writtenReadings(text))
        assertEquals(listOf("はは", "おかあさん"), Lessons.writtenReadings("母 (はは) and お母さん（おかあさん）, but not いらっしゃいませ (\"welcome\")."))
    }

    @Test
    fun `British spellings in the English are flagged, but not in ids or slugs`() {
        val chapter = """{"title": "Honourable mention", "plot": "P", "paragraphs": [[["練習した。", "We practised at the weekend."]], [["来た。", "Our favourite practice, in the center."]]]}"""
        val root = root(listOf("a"), chapter = chapter)
        File(root, "tools/stories/names.json").writeText("{}")
        File(root, "tools/stories/series/trip/story.json").writeText("""{"title": "Trip", "blurb": "B", "after": ["mihos-manga/honourable-mention"], "chapters": ["a"]}""")
        File(root, "tools/stories/series/trip/b.json").writeText("""{"title": "B", "plot": "P", "split_from": "honourable-mention", "paragraphs": [[["来た。", "Came."]]]}""")
        assertEquals(mapOf("trip/a" to listOf("Honourable", "practised", "at the weekend", "favourite")), StorySource.britishSpellings(root))
        assertEquals(emptyList(), StorySource.britishIn("We practiced on the weekend; my favorite color, gray."))
    }

    @Test
    fun `a lesson's line is a chapter's sentence, or its end with a name or lead-in left off`() {
        assertTrue(Lessons.sameLine("今夜から朝まで？", "ケンタ|「今夜から朝まで？」"))
        assertTrue(Lessons.sameLine("着いた！", "アレックス|『着いた！』"))
        assertTrue(Lessons.sameLine("雨、降ってるよ！", "「アレックス、雨、降ってるよ！」"))
        assertTrue(Lessons.sameLine("私、大丈夫かな。", "ソラ…私、大丈夫かな。"))
        // Cut short, or another sentence ending in the same words, it isn't the chapter's.
        assertFalse(Lessons.sameLine("朝までゲーム。", "朝までゲームだった。"))
        assertFalse(Lessons.sameLine("人が多い。", "人が多い！"))
        assertFalse(Lessons.sameLine("部屋だ。", "ユキの部屋だ。"))
    }

    @Test
    fun `a lone kana or an ending written with ～ is shown as written, not read`() {
        for (run in listOf("た", "だ。", "～てる", "～った")) assertTrue(Lessons.fragment(run), run)
        for (run in listOf("来た", "雨", "いい", "成田？")) assertFalse(Lessons.fragment(run), run)
        val grammar = """[{"id": "ta", "title": "～た", "title_en": "Did", "points": ["ta"], "summary": "Add た: 来た; polite ～ました.",
            "parts": [["来た。", "I'm here."]]}]"""
        val topic = StoryPath.parse(StorySource.pathJson(root(listOf("a"), grammar = grammar))).grammar.single()
        assertEquals(listOf("来た"), Lessons.runs(topic))
        val summary = Lessons.blocks(topic).first() as LessonBlock.Summary
        assertEquals(
            listOf("Add ", "た", ": ").map(LessonPiece::English) + LessonPiece.Japanese("来た", 0) + listOf("; polite ", "～ました", ".").map(LessonPiece::English),
            summary.pieces,
        )
    }

    @Test
    fun `japanese in a lesson's english is split into runs`() {
        assertEquals(
            listOf(false to "Add ", true to "ら", false to ": ", true to "勝ったら", false to ", if we win; ", true to "～ましょう", false to "."),
            Lessons.split("Add ら: 勝ったら, if we win; ～ましょう."),
        )
    }

    /** Stories with chapters a and b, each with [headers]' extra story.json fields, listed by [listing] (null: a plain list). */
    private fun shelfRoot(headers: Map<String, String>, listing: String? = null): File {
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories").apply { mkdirs() }
        for ((id, extra) in headers) {
            File(dir, "series/$id").mkdirs()
            File(dir, "series/$id/story.json").writeText("""{"title": "T", "blurb": "B", $extra "chapters": ["a", "b"]}""")
            for (c in listOf("a", "b")) File(dir, "series/$id/$c.json").writeText("""{"title": "T", "plot": "P", "paragraphs": [[["来た。", "I'm here."]]]}""")
        }
        File(dir, "stories.json").writeText(listing ?: headers.keys.joinToString(prefix = "[", postfix = "]") { "\"$it\"" })
        File(dir, "grammar.json").writeText("[]")
        File(dir, "genres.json").writeText("""[{"id": "everyday", "label": "Everyday"}, {"id": "food", "label": "Food"}]""")
        return root
    }

    private fun shelf(root: File) = StoryPath.parse(StorySource.pathJson(root)).series.associateBy { it.id }

    @Test
    fun `stories without the library fields get them from after and prologue`() {
        val s = shelf(
            shelfRoot(
                mapOf(
                    "warm" to """"prologue": true,""",
                    "first" to "",
                    "next" to """"after": ["first"],""",
                    "branch" to """"after": ["next/a"],""",
                ),
            ),
        )
        assertEquals(StoryKind.PROLOGUE, s.getValue("warm").kind)
        assertEquals(StoryKind.FOUNDATION, s.getValue("first").kind)
        assertEquals(StoryKind.FOUNDATION, s.getValue("next").kind)
        assertEquals(null, s.getValue("next").from)
        // A branch off a chapter starts there.
        assertEquals(StoryKind.LIBRARY to "next/a", s.getValue("branch").kind to s.getValue("branch").from)
        assertEquals(listOf("N5"), s.values.map { it.level }.distinct())
        assertEquals(emptyList(), s.getValue("branch").genres)
    }

    @Test
    fun `a library story written with from is placed after it for the app`() {
        val listing = """{"points": {"foundation-end": "first"}, "stories": ["first", "branch", "aside", "old"]}"""
        val s = shelf(
            shelfRoot(
                mapOf(
                    "first" to "",
                    "branch" to """"kind": "library", "from": "foundation-end",""",
                    "aside" to """"kind": "library", "from": "first",""",
                    "old" to """"after": ["first/a"],""",
                ),
                listing,
            ),
        )
        // A checkpoint is placed at its chapter, so the story stays a branch; anything else as written.
        assertEquals(listOf("first/b"), s.getValue("branch").after)
        assertEquals(listOf("first"), s.getValue("aside").after)
        // The old header is still read for a release.
        assertEquals(listOf("first/a") to "first/a", s.getValue("old").after to s.getValue("old").from)
    }

    @Test
    fun `the app model carries the genres in order and each story's tier`() {
        val listing = """{"points": {"foundation-end": "next"}, "stories": ["first", "next", "early", "set", "later"]}"""
        val root = shelfRoot(
            mapOf(
                "first" to "",
                "next" to """"after": ["first"],""",
                "early" to """"kind": "library", "from": "first/a", "genres": ["food"],""",
                "set" to """"kind": "library", "from": "first/a", "setting": "foundation", "genres": ["everyday"],""",
                "later" to """"kind": "library", "from": "foundation-end",""",
            ),
            listing,
        )
        val catalog = StoryPath.parse(StorySource.pathJson(root))
        assertEquals(listOf(Genre("everyday", "Everyday"), Genre("food", "Food")), catalog.genres)
        val s = catalog.series.associateBy { it.id }
        assertEquals(listOf(true, false, false, false), listOf("early", "set", "later", "first").map { s.getValue(it).earlyTier })
        assertEquals(listOf(false, true, false), listOf("early", "set", "later").map { s.getValue(it).setInFoundation })
        assertTrue(s.getValue("early").genres.all { id -> catalog.genres.any { it.id == id } })
    }

    @Test
    fun `a library story names its start by checkpoint, its genres and level`() {
        val listing = """{"points": {"band-end": "first/a", "foundation-end": "next"}, "stories": ["first", "next", "early", "later", "labelled"]}"""
        val s = shelf(
            shelfRoot(
                mapOf(
                    "first" to "",
                    "next" to """"after": ["first"],""",
                    "early" to """"kind": "library", "from": "band-end", "genres": ["food", "everyday"],""",
                    "later" to """"kind": "library", "from": "foundation-end", "genres": ["everyday"],""",
                    "labelled" to """"kind": "library", "from": "next/a", "level": "N3",""",
                ),
                listing,
            ),
        )
        assertEquals("first/a", s.getValue("early").from)
        assertEquals(listOf("food", "everyday"), s.getValue("early").genres)
        // The level follows the start: N5 before the foundation's end, N4 from it on, unless the story says.
        assertEquals("N5", s.getValue("early").level)
        assertEquals("next/b" to "N4", s.getValue("later").from to s.getValue("later").level)
        assertEquals("N3", s.getValue("labelled").level)
        assertEquals(listOf("first", "next", "early", "later", "labelled"), s.keys.toList())
    }

    @Test
    fun `an unknown kind, genre, level, start or checkpoint fails with its story named`() {
        fun fails(extra: String, points: String = "{}"): String {
            val root = shelfRoot(mapOf("first" to "", "lib" to extra), """{"points": $points, "stories": ["first", "lib"]}""")
            return assertFailsWith<IllegalArgumentException> { StorySource.pathJson(root) }.message.orEmpty()
        }
        assertTrue("lib: \"kind\" is spinoff" in fails(""""kind": "spinoff","""))
        assertTrue("genre \"horror\"" in fails(""""kind": "library", "from": "first/a", "genres": ["horror"],"""))
        assertTrue("\"level\" is N6" in fails(""""kind": "library", "from": "first/a", "level": "N6","""))
        assertTrue("no checkpoint" in fails(""""kind": "library", "from": "nowhere","""))
        assertTrue("only a library story" in fails(""""after": ["first"], "from": "first/a","""))
        // Kinds replaced "side" (#705); headers.py takes it out.
        assertTrue("\"side\" is gone" in fails(""""kind": "library", "from": "first/a", "side": true,"""))
        assertTrue("checkpoint end" in fails("", """{"end": "first/z"}"""))
    }
}
