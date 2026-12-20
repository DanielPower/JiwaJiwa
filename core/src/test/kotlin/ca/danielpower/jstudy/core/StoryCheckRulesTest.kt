package ca.danielpower.jstudy.core

import ca.danielpower.jstudy.core.StoryCheck.Group
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * StoryCheck's rules one group at a time, on small story roots, matched by rule id rather than wording, so a reworded
 * message can't leave a test passing on nothing. Skipped where the dictionary isn't built.
 */
class StoryCheckRulesTest {
    private val yuki = """{"name": "ユキ", "about": "a housemate", "voice": "woman"}"""

    @Test
    fun `a cast member with no voice is a problem in the chapter that meets them`() {
        val found = check(Group.CAST, story("trip", "", "a" to """"meets": [{"name": "ユキ", "about": "a housemate"}], "paragraphs": [[["猫だ。", "A cat."]]]"""))
        assertEquals(listOf("cast-no-voice" to "trip/a"), found.problems)
    }

    @Test
    fun `a cast member met again in another voice is a problem`() {
        val found = check(
            Group.CAST,
            story(
                "trip", "",
                "a" to """"meets": [$yuki], "paragraphs": [[["猫だ。", "A cat."]]]""",
                "b" to """"meets": [${yuki.replace("woman", "man")}], "paragraphs": [[["犬だ。", "A dog."]]]""",
            ),
        )
        assertEquals(listOf("cast-voice-differs" to null), found.problems)
    }

    @Test
    fun `a voice for someone in no story's cast is a problem`() {
        val found = check(
            Group.CAST,
            story("trip", "", "a" to """"meets": [$yuki], "paragraphs": [[["猫だ。", "A cat."]]]"""),
            files = mapOf("voices.json" to """{"model": "m", "narrator": "n", "cast": {"ユキ": "v1", "ダレモ": "v2"}}"""),
        )
        assertEquals(listOf("cast-unknown-voice" to null), found.problems)
    }

    @Test
    fun `a name with no line saying what it is is a problem where it's first used`() {
        val found = check(Group.NAME, story("trip", "", "a" to """"paragraphs": [[["大野さんだ。", "It's Ms. Ono."]]]"""), files = mapOf("names.json" to """{"さん": "Mr. or Ms."}"""))
        assertEquals(listOf("name-unglossed" to "trip/a"), found.problems)
    }

    @Test
    fun `a name in names json that no story uses is a problem`() {
        val found = check(Group.NAME, story("trip", "", "a" to """"paragraphs": [[["猫だ。", "A cat."]]]"""), files = mapOf("names.json" to """{"大野": "Ono, a family name"}"""))
        assertEquals(listOf("name-unused" to null), found.problems)
    }

    @Test
    fun `a bare line whose English is a quote or a text is a problem, and one marked as spoken or written isn't`() {
        val found = check(
            Group.BARE,
            story(
                "trip", "",
                "a" to """"paragraphs": [[["猫だ。", "\"A cat!\""]]]""",
                "b" to """"paragraphs": [[["着いた！", "I text Yuki that I'm here."]]]""",
                "c" to """"paragraphs": [[["ユキ|「猫だ。」", "\"A cat.\""]], [["「犬だ。」", "\"A dog.\""]], [["ユキ|『着いた？』", "\"Are you there?\""]], [["『外の壁。』", "\"Outer wall.\""]]]""",
                "d" to """"paragraphs": [[["「猫だ。", "\"A cat."], ["犬もいる。", "There's a dog too."], ["行こう。」", "Let's go.\""]]]""",
                "e" to """"paragraphs": [[["猫だと思う。", "I think it's a cat."], ["犬だと言った。", "He said it was a dog."]]]""",
            ),
        )
        assertEquals(listOf("bare-speech" to "trip/a", "bare-speech" to "trip/b"), found.problems)
    }

    @Test
    fun `a line marked as narration isn't held to it, and the mark is a problem where nothing needs it`() {
        val found = check(
            Group.BARE,
            story(
                "trip", "",
                "a" to """"paragraphs": [[["母に電話する。", "I call Mom.", {"narration": true}]]]""",
                "b" to """"paragraphs": [[["猫だ。", "A cat.", {"narration": true}]]]""",
            ),
        )
        assertEquals(listOf("bare-narration-needless" to "trip/b"), found.problems)
    }

    @Test
    fun `a reading written in a chapter's note is a problem, as the app shows it itself`() {
        val found = check(Group.NOTE, story("trip", "", "a" to """"paragraphs": [[["母だ。", "It's Mom."]], {"note": "母 (はは) is your own mother."}]"""))
        assertEquals(listOf("note-reading" to "trip/a"), found.problems)
    }

    @Test
    fun `a foundation grammar popup using words not met by the chapter it can open in is a problem naming them`() {
        // が's popup says 人が多い！, which this chapter's reader can't read yet.
        val found = check(Group.POPUP_WORDS, story("trip", "", "a" to """"paragraphs": [[["猫がいる。", "There's a cat."]]]"""))
        assertEquals(listOf("popup-words" to "_points/ga"), found.problems)
        assertTrue(found.texts.single().let { "人が多い！" in it && "が popup" in it && "多い" in it }, found.texts.single())
    }

    @Test
    fun `a grammar popup whose words are met by then passes, and one outside the foundation isn't held to it`() {
        val met = story("trip", "", "a" to """"paragraphs": [[["人が多い。", "So many people."]]]""")
        assertEquals(emptyList(), check(Group.POPUP_WORDS, met).problems)
        val core = story("trip", """"kind": "core",""", "a" to """"paragraphs": [[["猫がいる。", "There's a cat."]]]""")
        assertEquals(emptyList(), check(Group.POPUP_WORDS, core).problems)
    }

    @Test
    fun `a lesson no chapter uses is a problem on its page`() {
        val found = check(Group.LESSON_PAGE, story("trip", "", "a" to """"paragraphs": [[["猫です。", "A cat."]]]"""), grammar = DA_WA)
        assertEquals(listOf("lesson-unused" to "grammar/wa"), found.problems.filter { it.first == "lesson-unused" })
    }

    @Test
    fun `a lesson's line naming a speaker is a problem unless who says it is the lesson's point`() {
        fun da(extra: String) = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", $extra
            "parts": [["ユキ|「猫です。」", "A cat."]]}]"""
        val chapter = story("trip", "", "a" to """"paragraphs": [[["ユキ|「猫です。」", "A cat."]]]""")
        assertEquals(listOf("lesson-speaker" to "grammar/da"), check(Group.LESSON_PAGE, chapter, grammar = da("")).problems.filter { it.first == "lesson-speaker" })
        assertEquals(emptyList(), check(Group.LESSON_PAGE, chapter, grammar = da(""""speaker": true,""")).problems.filter { it.first == "lesson-speaker" })
    }

    @Test
    fun `a lesson set to lead with its own line needn't open with a chapter's`() {
        fun da(extra: String) = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", $extra
            "parts": [["犬です。", "A dog."]]}]"""
        val chapter = story("trip", "", "a" to """"paragraphs": [[["犬だ。", "A dog."]], [["猫です。", "A cat."]]]""")
        assertEquals(listOf("lesson-layout" to "grammar/da"), check(Group.LESSON_PAGE, chapter, grammar = da("")).problems.filter { it.first == "lesson-layout" })
        assertEquals(emptyList(), check(Group.LESSON_PAGE, chapter, grammar = da(""""own_lead": true,""")).problems.filter { it.first == "lesson-layout" })
    }

    @Test
    fun `a lesson opening before a chapter uses only words met before it`() {
        // は comes in with chapter b, whose 猫 is new there: its lesson opens before b, so a line with 猫 is too soon,
        // though b uses 猫 before the line it leads with.
        fun wa(extra: String, line: String) = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["犬です。", "A dog."]]},
            {"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", $extra "parts": [["$line", "E."]]}]"""
        val trip = story("trip", "", "a" to """"paragraphs": [[["犬です。", "A dog."]]]""", "b" to """"paragraphs": [[["猫だ。", "A cat."]], [["猫は、犬？", "The cat? A dog?"]]]""")
        fun found(grammar: String) = check(Group.WALK, trip, grammar = grammar).problems.filter { it.first == "walk-lead-words" }
        assertEquals(listOf("walk-lead-words" to "trip/b"), found(wa("", "猫は、犬？")))
        assertEquals(listOf("walk-lead-words" to "trip/b"), found(wa(""""own_lead": true,""", "猫は？")))
        assertEquals(emptyList(), found(wa(""""own_lead": true,""", "犬は？")))
    }

    @Test
    fun `a lesson's unmet list needs a why`() {
        val found = check(setOf(Group.WALK, Group.LESSON_WORDS), story("trip", "", "a" to """"paragraphs": [[["猫です。", "A cat."]]]"""), grammar = unmet(""""unmet": ["猫です。"]"""))
        assertEquals(listOf("lesson-words-why" to "grammar/da"), found.problems.filter { it.first == "lesson-words-why" })
    }

    @Test
    fun `an unmet entry that isn't a forms cell or note run with new words is a problem`() {
        val found = check(
            setOf(Group.WALK, Group.LESSON_WORDS),
            story("trip", "", "a" to """"paragraphs": [[["猫です。", "A cat."]]]"""),
            grammar = unmet(""""unmet": ["犬です。"], "unmet_why": "W""""),
        )
        assertEquals(listOf("lesson-words-unused" to "grammar/da"), found.problems)
    }

    @Test
    fun `no story follows a library story`() {
        val found = check(
            Group.LIBRARY,
            story("trip", "", "a" to """"paragraphs": [[["猫です。", "A cat."]]]"""),
            story("side", """"kind": "library", "from": "trip/a",""", "x" to """"paragraphs": [[["猫だ。", "A cat."]]]"""),
            story("next", """"after": ["side"],""", "b" to """"paragraphs": [[["犬だ。", "A dog."]]]"""),
            grammar = DA_WA,
        )
        assertEquals(listOf("library-followed" to "next"), found.problems)
    }

    @Test
    fun `a chapter's named lead must be a line of it`() {
        val found = check(Group.NAMED_LEAD, story("trip", "", "a" to """"leads": {"da": "犬です。"}, "paragraphs": [[["猫です。", "A cat."]]]"""), grammar = DA_WA)
        assertEquals(listOf("named-lead" to "trip/a"), found.problems)
    }

    @Test
    fun `the kana prologue has one warm-up a set the stories start from`() {
        val found = check(Group.PROLOGUE, story("warm", """"prologue": true,""", "a" to """"paragraphs": [[["あい。", "Love."]]]"""))
        assertEquals(listOf("prologue-sets" to "warm"), found.problems)
    }

    @Test
    fun `a warm-up has no cast`() {
        val warmUps = (1..KanaCourse.PROLOGUE_SETS).map { "w$it" to """"paragraphs": [[["あい。", "Love."]]]""" }.toMutableList()
        warmUps[0] = "w1" to """"meets": [$yuki], "paragraphs": [[["あい。", "Love."]]]"""
        val found = check(Group.PROLOGUE, story("warm", """"prologue": true,""", *warmUps.toTypedArray()))
        assertEquals(listOf("prologue-chapter" to "warm/w1"), found.problems)
    }

    @Test
    fun `a story can only follow a story or chapter there is`() {
        val found = check(Group.WALK, story("trip", """"after": ["nowhere"],""", "a" to """"paragraphs": [[["猫だ。", "A cat."]]]"""))
        assertEquals(listOf("walk-after" to "trip"), found.problems.filter { it.first == "walk-after" })
    }

    @Test
    fun `a word topic's own example may use only words met by its chapter`() {
        val grammar = """[{"id": "kosoado", "title": "これ / それ", "title_en": "This, that", "points": ["kosoado"], "summary": "S", "parts": [["これ、うまい！", "This is great!"]]}]"""
        val found = check(Group.WALK, story("trip", "", "a" to """"topic": "kosoado", "paragraphs": [[["これだ。", "This."]]]"""), grammar = grammar)
        assertEquals(listOf("walk-example-words" to "trip/a"), found.problems.filter { it.first == "walk-example-words" })
    }

    @Test
    fun `a chapter that brings in a gated topic before the common words' gate is a problem`() {
        val grammar = """[{"id": "ba", "title": "～ば", "title_en": "If", "points": ["ba"], "summary": "S", "parts": [["行けば、いい。", "Just go."]]}]"""
        val found = check(Group.WALK, story("trip", "", "a" to """"paragraphs": [[["行けば、いい。", "Just go."]]]"""), grammar = grammar)
        assertEquals(listOf("walk-gate" to "trip/a"), found.problems.filter { it.first == "walk-gate" })
    }

    @Test
    fun `a topic unused for more than eight chapters on a walk is a warning`() {
        // は comes in, then nine chapters go without it, then the tenth brings it back.
        val quiet = (1..9).map { "q$it" to """"paragraphs": [[["猫だ。", "A cat."]]]""" }
        val chapters = listOf("a" to """"paragraphs": [[["猫は？", "The cat?"]]]""") + quiet + ("z" to """"paragraphs": [[["猫は？", "The cat?"]]]""")
        val found = check(Group.WALK, story("trip", "", *chapters.toTypedArray()), grammar = DA_WA)
        assertEquals(listOf("grammar-gap" to "trip"), found.warnings.filter { it.first == "grammar-gap" })
    }

    @Test
    fun `more than ten topics per hundred new words over ten chapters is a warning`() {
        // Past the walk's first 11 topics, a run of chapters that each bring one in on a word or two.
        val points = listOf("wa", "ga", "wo", "ni", "de", "to", "mo", "no", "ka", "yo", "ne", "kara", "made", "desu")
        val grammar = points.joinToString(prefix = "[", postfix = "]") { """{"id": "$it", "title": "T", "title_en": "E", "points": ["$it"], "summary": "S", "parts": [["猫だ。", "A cat."]]}""" }
        val lines = listOf(
            "猫は？", "猫だ。", "犬が来た。", "犬だ。", "魚を見た。", "魚だ。", "鳥に会った。", "鳥だ。", "家で見た。", "家だ。", "本と猫。", "本だ。",
            "猫も。", "猫だ。", "犬の本。", "犬だ。", "魚か？", "魚だ。", "鳥だよ。", "鳥だ。", "家だね。", "家だ。", "駅から。", "駅だ。", "駅まで。", "駅だ。", "本です。",
        )
        val chapters = lines.mapIndexed { i, line -> "c$i" to """"paragraphs": [[["$line", "E."]]]""" }
        val found = check(Group.WALK, story("trip", "", *chapters.toTypedArray()), grammar = grammar)
        assertEquals(listOf("grammar-pace" to "trip"), found.warnings.filter { it.first == "grammar-pace" })
    }

    @Test
    fun `the full check runs every group`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText("[]")
        File(dir, "story.json").writeText("""{"title": "T", "blurb": "B", "chapters": ["a"]}""")
        File(dir, "a.json").writeText("""{"title": "T", "plot": "P", "paragraphs": [[["猫だ。", "A cat."]]]}""")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            assertEquals(Group.entries.toList(), StoryCheck(tools).ran)
        }
    }

    /** A group that finds something under an id it doesn't list fails the check, so each id the check names is listed once. */
    @Test
    fun `every rule id the check names is listed under its group, and every listed id is named`() {
        // GrammarTags names the tag rules, which StoryCheck's TAGS group reports, and PaneSenses the sense rules, SENSES's.
        val source = listOf("StoryCheck.kt", "GrammarTags.kt", "PaneSenses.kt").joinToString("\n") { File("src/stories/kotlin/ca/danielpower/jstudy/core/$it").readText() }
        val named = Regex("""(?:problem|Problem|MisTag|Miss|Rule)\(\s*"([a-z0-9-]+)"""").findAll(source).map { it.groupValues[1] }.toSet()
        val listed = Group.entries.flatMap { it.rules }.toSet()
        assertEquals(named.sorted(), listed.sorted())
        // Only a page's own problems are checked by two groups, chapters' and lessons'.
        val twice = Group.entries.flatMap { it.rules }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertEquals(setOf("page-sentences", "page-unexplained"), twice)
    }

    @Test
    fun `an N5 topic opening after the plan's n5_by, or never, is a problem`() {
        val found = check(
            Group.PLAN,
            story("trip", "", "a" to CAT_DESU),
            story("home", "", "x" to CAT, "b" to CAT_WA),
            grammar = DA_WA_GA,
            files = mapOf("plan.json" to """{"n5_by": "trip"}"""),
        )
        assertEquals(listOf("plan-n5-late" to "home/b", "plan-n5-late" to "grammar/ga"), found.problems)
    }

    @Test
    fun `a known failure is a warning, and a known entry that passes is a problem`() {
        val found = check(
            Group.PLAN,
            story("trip", "", "a" to CAT_DESU),
            story("home", "", "x" to CAT, "b" to CAT_WA),
            grammar = DA_WA_GA,
            files = mapOf("plan.json" to """{"n5_by": "home", "known": {"plan-n5-late": {"ga": "#1", "wa": "#2"}}}"""),
        )
        assertEquals(listOf("plan-n5-late" to "grammar/ga"), found.warnings)
        assertEquals(listOf("plan-known" to null), found.problems)
    }

    @Test
    fun `an N4 topic opening before the plan's n4_from is a problem, unless n4_early lets it`() {
        val grammar = """[{"id": "tara", "title": "～たら", "title_en": "If", "points": ["tara"], "summary": "S", "early": true, "parts": [["勝ったら、いい。", "If we win, good."]]}]"""
        val stories = arrayOf(story("trip", "", "a" to """"paragraphs": [[["勝ったら、いい。", "If we win, good."]]]"""), story("home", "", "b" to CAT))
        assertEquals(listOf("plan-n4-early" to "trip/a"), check(Group.PLAN, *stories, grammar = grammar, files = mapOf("plan.json" to """{"n4_from": "home"}""")).problems)
        assertEquals(emptyList(), check(Group.PLAN, *stories, grammar = grammar, files = mapOf("plan.json" to """{"n4_from": "home", "n4_early": ["tara"]}""")).problems)
    }

    @Test
    fun `two lessons in a chapter, or back to back past the starter, read in path order, are problems`() {
        val found = check(
            Group.PLAN,
            story("trip", "", "a" to CAT, "b" to CAT, "c" to CAT),
            story("home", "", "d" to CAT_DESU, "e" to CAT_WA),
            story("away", "", "f" to CAT, "g" to """"paragraphs": [[["猫が猫を見た。", "A cat saw a cat."]]]"""),
            grammar = DA_WA_GA.removeSuffix("]") + """, {"id": "wo", "title": "を", "title_en": "Object", "points": ["wo"], "summary": "S", "parts": [["猫を見た。", "I saw a cat."]]}]""",
            files = mapOf("plan.json" to "{}"),
        )
        assertEquals(listOf("plan-lessons" to "home/e", "plan-lessons" to "away/g"), found.problems)
    }

    @Test
    fun `a chapter far longer than the ones before it is a warning, unless it ends its story and the plan exempts that`() {
        val lines = { n: Int -> """"paragraphs": [[${(1..n).joinToString { """["猫。", "A cat."]""" }}]]""" }
        val stories = arrayOf(story("trip", "", *(1..5).map { "a$it" to lines(2) }.toTypedArray(), "long" to lines(4)))
        fun ramp(most: Double, skipLast: Boolean) =
            check(Group.PLAN, *stories, files = mapOf("plan.json" to """{"ramp": {"window": 5, "most": $most, "floor": 0, "skip_last": $skipLast}}""")).warnings
        assertEquals(listOf("plan-ramp" to "trip/long"), ramp(1.75, skipLast = false))
        assertEquals(emptyList(), ramp(1.75, skipLast = true))
        assertEquals(emptyList(), ramp(2.0, skipLast = false))
    }

    @Test
    fun `a plan naming no checkpoint, story or topic is a problem`() {
        val found = check(Group.PLAN, story("trip", "", "a" to CAT), files = mapOf("plan.json" to """{"n5_by": "nowhere", "n4_from": "trip/a", "n4_early": ["nothing"]}"""))
        assertEquals(listOf("plan-file" to null, "plan-file" to null, "plan-file" to null), found.problems)
    }

    @Test
    fun `a foundation chapter a beginner reads for over 12 minutes is a warning, and a library one isn't held to it`() {
        // 300 lines of 猫が好きだ。: 1,800 characters, about 40 minutes at 1.2 s a character.
        val long = """"paragraphs": [${(1..300).joinToString { """[["猫が好きだ。", "I like cats."]]""" }}]"""
        val short = """"paragraphs": [${(1..20).joinToString { """[["猫が好きだ。", "I like cats."]]""" }}]"""
        val found = check(Group.SPLIT, story("trip", "", "a" to short, "b" to long), story("side", """"kind": "library", "from": "trip/a",""", "x" to long))
        assertEquals(listOf("chapter-long" to "trip/b"), found.warnings)
        assertEquals(emptyList(), found.problems)
    }

    @Test
    fun `a beginner's minutes are 1·2 s a character and 10 s a page, and a longer chapter takes more pages`() {
        assertEquals((100 * 1.2 + 10 + 50 * 1.2 + 10) / 60, ChapterTime.minutes(listOf(100, 50)), 1e-9)
        tools(story("trip", "", "a" to CAT)) { tools ->
            val line = tools.text.getValue("trip/a")
            val one = ChapterTime.pages(List(5) { line.first() }, List(5) { null })
            val many = ChapterTime.pages(List(200) { line.first() }, List(200) { null })
            assertEquals(1, one.size)
            assertTrue(many.size > 1, "$many")
            assertEquals(200 * line.first().sumOf { it.surface.length }, many.sum())
        }
    }

    @Test
    fun `a beginner's page counts each speaker's name once, on the page where their line starts`() {
        tools(story("trip", "", "a" to """"paragraphs": [${(1..200).joinToString { """[["ユキ|「猫だ。」", "A cat."]]""" }}]""")) { tools ->
            val story = tools.catalog.chapters.single().second.story
            val pages = ChapterTime.pages(tools.text.getValue("trip/a"), Speech.speakers(story.body))
            assertTrue(pages.size > 1, "$pages")
            assertEquals(200 * "ユキ「猫だ。」".length, pages.sum())
        }
    }

    @Test
    fun `English in a sitting is read at 170 words a minute and the Japanese in it at 1·2 s a character`() {
        // ～くらい and 三日ぐらい are 9 characters; "means" and "about:" are the English.
        assertEquals(9 * 1.2 + 2 * 60 / 170.0, ChapterTime.seconds("～くらい means about: 三日ぐらい."), 1e-9)
    }

    @Test
    fun `a chapter's minutes add the lesson it brings in, its lead line in place of the lesson's first, and leave out More`() {
        val grammar = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "です ends a sentence politely: 猫です.",
            "parts": [["本です。", "A book."], "A note on です.", ["犬です。", "A dog."]], "more": ["A long note under More that the chapter's sitting never shows."]}]"""
        tools(story("trip", "", "a" to """"paragraphs": [[["猫です。", "A cat."]], [["ユキ|「犬だ。」", "A dog."]]]"""), grammar = grammar) { tools ->
            val step = tools.walk(tools.catalog.series.single()).single()
            assertEquals(listOf("da"), step.topics)
            val lesson = ChapterTime.lesson(tools.catalog.topic("da")!!, listOf("猫です。", "A cat."))
            assertEquals(listOf("です", "Is", "です ends a sentence politely: 猫です.", "猫です。", "A cat.", "犬です。", "A dog.", "A note on です."), lesson)
            val story = step.chapter.story
            val pages = ChapterTime.minutes(tools.text.getValue("trip/a"), Speech.speakers(story.body))
            val expected = pages + lesson.sumOf(ChapterTime::seconds) / 60
            assertEquals(expected, tools.minutes("trip/a", step.topics), 1e-9)
            assertEquals(expected, StoryCheck(tools, setOf(Group.SPLIT)).minutes.getValue("trip/a"), 1e-9)
        }
    }

    @Test
    fun `a split's later part names a chapter of its story that it follows, the parts in a row`() {
        val ok = story("trip", "", "a" to CAT, "b" to """"split_from": "a", $CAT_DESU""", "c" to """"split_from": "a", $CAT""")
        assertEquals(emptyList(), check(Group.SPLIT, ok).problems)
        // Misordered: a part listed before the chapter it was split from.
        val misordered = story("trip", "", "b" to """"split_from": "a", $CAT_DESU""", "a" to CAT)
        assertEquals(listOf("split-from" to "trip/a"), check(Group.SPLIT, misordered).problems)
        // Another chapter between the chapter and its part.
        val apart = story("trip", "", "a" to CAT, "x" to CAT, "b" to """"split_from": "a", $CAT_DESU""")
        assertEquals(listOf("split-from" to "trip/a"), check(Group.SPLIT, apart).problems)
        // A part naming a chapter that isn't there, or one in another story.
        val nowhere = story("trip", "", "a" to CAT, "b" to """"split_from": "gone", $CAT_DESU""")
        assertEquals(listOf("split-from" to "trip/b"), check(Group.SPLIT, nowhere).problems)
        val elsewhere = arrayOf(story("trip", "", "a" to CAT), story("next", """"after": ["trip"],""", "b" to """"split_from": "trip/a", $CAT_DESU"""))
        assertEquals(listOf("split-from" to "next/b"), check(Group.SPLIT, *elsewhere).problems)
    }

    @Test
    fun `a library story, checkpoint or after left on a split chapter's first part is a problem, and its last part passes`() {
        val split = story("trip", "", "a" to CAT, "b" to """"split_from": "a", $CAT_DESU""", "c" to """"split_from": "a", $CAT""")
        fun library(from: String) = story("side", """"kind": "library", "from": "$from",""", "x" to CAT)
        assertEquals(listOf("split-ref" to "side"), check(Group.SPLIT, split, library("trip/a")).problems)
        assertEquals(emptyList(), check(Group.SPLIT, split, library("trip/c")).problems)
        assertEquals(emptyList(), check(Group.SPLIT, split, library("trip")).problems)
        val after = story("next", """"after": ["trip/a"],""", "y" to CAT)
        assertEquals(listOf("split-ref" to "next"), check(Group.SPLIT, split, after).problems)
        val point = check(Group.SPLIT, split, files = mapOf("points" to """{"trip-end": "trip/a"}"""))
        assertEquals(listOf("split-ref" to null), point.problems)
        assertTrue("trip/c" in point.texts.single(), point.texts.single())
    }

    @Test
    fun `a reading pinned in one part of a split and read otherwise in another is a problem, and pinned in both passes`() {
        val pin = """"readings": {"家": "うち"}, "paragraphs": [[["家に帰った。", "I went home."]]]"""
        val bare = """"paragraphs": [[["家に帰った。", "I went home."]]]"""
        val lost = check(Group.SPLIT, story("trip", "", "a" to pin, "b" to """"split_from": "a", $bare"""))
        assertEquals(listOf("split-reading" to "trip/b"), lost.problems)
        assertEquals(emptyList(), check(Group.SPLIT, story("trip", "", "a" to pin, "b" to """"split_from": "a", $pin""")).problems)
        // Chapters that aren't parts of one split may read a word their own ways.
        assertEquals(emptyList(), check(Group.SPLIT, story("trip", "", "a" to pin, "b" to bare)).problems)
    }

    @Test
    fun `a part of a split that meets someone who's only in another part is a problem`() {
        val left = check(Group.SPLIT, story("trip", "", "a" to """"meets": [$yuki], $CAT""", "b" to """"split_from": "a", "paragraphs": [[["ユキ|「猫だ。」", "A cat."]]]"""))
        assertEquals(listOf("split-meets" to "trip/a"), left.problems)
        val moved = check(Group.SPLIT, story("trip", "", "a" to CAT, "b" to """"split_from": "a", "meets": [$yuki], "paragraphs": [[["ユキ|「猫だ。」", "A cat."]]]"""))
        assertEquals(emptyList(), moved.problems)
    }

    @Test
    fun `the split planner reads each part on the walk, the second knowing the first's words, and names what a part fails`() {
        // Eleven lines with no new word after the first, then three new words in the last line.
        val lines = (List(10) { """[["猫だ。", "A cat."]]""" } + """[["犬と鳥と魚だ。", "A dog, a bird and a fish."]]""").joinToString()
        tools(story("trip", "", "a" to """"paragraphs": [$lines]""")) { tools ->
            val plan = SplitPlan(tools, "trip/a")
            val whole = plan.parts(emptyList()).single()
            val (first, second) = plan.parts(listOf(10))
            assertEquals(whole.running, first.running + second.running)
            assertEquals(listOf("猫"), first.newWords)
            // 猫 again in the second part isn't new: the first taught it.
            assertEquals(listOf("犬", "鳥", "魚"), second.newWords)
            assertEquals(whole.minutes, first.minutes + second.minutes, 0.5)
            // The last line alone is a fifth of the first part's length.
            assertTrue(second.fails.any { it.startsWith("walk-short") }, "${second.fails}")
            assertTrue("✓" !in plan.report(listOf(10)).lines().first { "paragraphs 10" in it })
            assertTrue(plan.report(null).lines().count { it.trimStart().firstOrNull()?.isDigit() == true || it.startsWith("✓") } == 10)
        }
    }

    @Test
    fun `an attributed paragraph needs a quote, and not naming its speaker is only a warning`() {
        val found = check(
            Group.SPEAKER,
            story(
                "trip", "",
                "a" to """"paragraphs": [[["ケンタ>猫だと言った。", "Kenta says it's a cat."]]]""",
                "b" to """"paragraphs": [[["ケンタ>「ケンタ？」と聞いた。", "Someone asks for Kenta."]]]""",
                "c" to """"paragraphs": [[["ケンタ>「猫だ」とケンタが言った。", "Kenta says it's a cat."]]]""",
                "d" to """"paragraphs": [[["男の人>「猫だ」と男の人が言った。", "A man says it's a cat."]]]""",
            ),
        )
        assertEquals(listOf("attributed-no-quote" to "trip/a"), found.problems)
        assertEquals(listOf("attributed-name" to "trip/b"), found.warnings)
    }

    @Test
    fun `three speakers in a row with their names hidden and no narration is a warning`() {
        val three = """[["ユキ|「猫だ。」", "\"A cat.\""]], [["ケンタ|「犬だ。」", "\"A dog.\""]], [["ソラ|「鳥だ。」", "\"A bird.\""]]"""
        val broken = """[["ユキ|「猫だ。」", "\"A cat.\""]], [["ケンタ|「犬だ。」", "\"A dog.\""]], [["雨だ。", "Rain."]], [["ソラ|「鳥だ。」", "\"A bird.\""]]"""
        val two = """[["ユキ|「猫だ。」", "\"A cat.\""]], [["ケンタ|「犬だ。」", "\"A dog.\""]], [["ユキ|「鳥だ。」", "\"A bird.\""]]"""
        val found = check(
            Group.SPEAKER,
            story(
                "trip", "",
                "a" to """"speakerLabels": "hidden", "paragraphs": [$three]""",
                "b" to """"speakerLabels": "hidden", "paragraphs": [$broken]""",
                "c" to """"speakerLabels": "hidden", "paragraphs": [$two]""",
                "d" to """"speakerLabels": "first", "paragraphs": [$three]""",
            ),
        )
        assertEquals(emptyList(), found.problems)
        assertEquals(listOf("speaker-hidden-run" to "trip/a"), found.warnings)
    }

    private val art = """"description": "A cat sits.", "image": "Spring, morning. A cat. Key objects: cat, mat.""""

    private fun foundation(vararg chapters: Pair<String, String>, cover: String = """"image": "A cover.",""") =
        story("trip", """"kind": "foundation", $cover""", *chapters)

    @Test
    fun `a foundation chapter with a description and an image passes`() {
        val found = check(Group.ART, foundation("a" to """$art, $CAT""", "b" to """"description": "Same room.", "image_shared": "trip/a", $CAT"""))
        assertEquals(emptyList(), found.problems)
    }

    @Test
    fun `a foundation chapter with no description, a blank one or one over 90 characters is a problem`() {
        val found = check(
            Group.ART,
            foundation(
                "a" to """"image": "Spring. X. Key objects: a.", $CAT""",
                "b" to """"description": " ", "image": "Spring. X. Key objects: a.", $CAT""",
                "c" to """"description": "${"x".repeat(91)}", "image": "Spring. X. Key objects: a.", $CAT""",
                "d" to """"description": "${"x".repeat(90)}", "image": "Spring. X. Key objects: a.", $CAT""",
                "e" to """"description": "${"😀".repeat(90)}", "image": "Spring. X. Key objects: a.", $CAT""",
            ),
        )
        assertEquals(listOf("art-description" to "trip/a", "art-description" to "trip/b", "art-description" to "trip/c"), found.problems)
    }

    @Test
    fun `a foundation chapter needs exactly one of image and image_shared`() {
        val found = check(
            Group.ART,
            foundation(
                "a" to """"description": "D.", $CAT""",
                "b" to """"description": "D.", "image": "Spring. X. Key objects: a.", "image_shared": "trip/b", $CAT""",
                "c" to """"description": "D.", "image": " ", $CAT""",
            ),
        )
        assertEquals(listOf("art-image" to "trip/a", "art-image" to "trip/b", "art-image" to "trip/c"), found.problems)
    }

    @Test
    fun `image_shared must name an earlier chapter with its own image`() {
        val found = check(
            Group.ART,
            foundation(
                "a" to """"description": "D.", "image_shared": "trip/b", $CAT""",
                "b" to """"description": "D.", "image": "Spring. X. Key objects: a.", $CAT""",
                "c" to """"description": "D.", "image_shared": "trip/b", $CAT""",
                "d" to """"description": "D.", "image_shared": "trip/c", $CAT""",
                "e" to """"description": "D.", "image_shared": "trip/nowhere", $CAT""",
            ),
        )
        assertEquals(listOf("art-image-shared" to "trip/a", "art-image-shared" to "trip/d", "art-image-shared" to "trip/e"), found.problems)
    }

    @Test
    fun `a description with kana or kanji, or a brief with no season or no key objects, is a problem`() {
        val found = check(
            Group.ART,
            foundation(
                "a" to """"description": "Alex lands at 成田.", "image": "Spring. X. Key objects: a.", $CAT""",
                "b" to """"description": "D.", "image": "A cat on a mat. Key objects: cat.", $CAT""",
                "c" to """"description": "D.", "image": "Spring, morning. A cat.", $CAT""",
                "d" to """"description": "D.", "image": "Late summer, dusk. A cat. Key objects: cat.", $CAT""",
            ),
        )
        assertEquals(listOf("art-description" to "trip/a", "art-image" to "trip/b", "art-image" to "trip/c"), found.problems)
    }

    @Test
    fun `image_shared may not name a chapter of another story`() {
        val found = check(
            Group.ART,
            foundation("a" to """$art, $CAT"""),
            story("other", """"kind": "foundation", "image": "C.",""", "b" to """"description": "D.", "image_shared": "trip/a", $CAT"""),
        )
        assertEquals(listOf("art-image-shared" to "other/b"), found.problems)
    }

    @Test
    fun `a foundation story needs a cover image`() {
        val missing = check(Group.ART, foundation("a" to """$art, $CAT""", cover = ""))
        assertEquals(listOf("art-cover" to "trip"), missing.problems)
        val blank = check(Group.ART, foundation("a" to """$art, $CAT""", cover = """"image": " ","""))
        assertEquals(listOf("art-cover" to "trip"), blank.problems)
        assertTrue(blank.texts.single().contains("blank"))
    }

    @Test
    fun `the kana warm-ups are held to the same rules`() {
        val found = check(Group.ART, story("warm", """"kind": "prologue", "prologue": true,""", "a" to CAT))
        assertEquals(listOf("art-description" to "warm/a", "art-image" to "warm/a", "art-cover" to "warm"), found.problems)
    }

    @Test
    fun `a library chapter with neither field passes`() {
        val found = check(Group.ART, story("trip", """"kind": "core",""", "t" to CAT), story("lib", """"kind": "library", "from": "trip/t",""", "a" to CAT))
        assertEquals(emptyList(), found.problems)
    }

    @Test
    fun `a description or image that isn't a string is a problem in any story`() {
        val found = check(
            Group.ART,
            story("trip", """"kind": "core",""", "t" to CAT),
            story("lib", """"kind": "library", "from": "trip/t",""", "a" to """"description": 5, "image": ["x"], "image_shared": {}, $CAT"""),
        )
        assertEquals(listOf("art-type" to "lib/a", "art-type" to "lib/a", "art-type" to "lib/a"), found.problems)
        val cover = check(Group.ART, story("trip", """"kind": "core", "image": 5,""", "t" to CAT))
        assertEquals(listOf("art-type" to "trip"), cover.problems)
    }

    @Test
    fun `a stage line in the N5 foundation or a warm-up passes, and one in any other story is a problem`() {
        val staged = """"paragraphs": [[["猫だ。", "A cat."], {"stage": "Yuki laughs."}, ["犬だ。", "A dog."]]]"""
        val found = check(
            Group.STAGE,
            story("trip", """"kind": "foundation",""", "a" to staged),
            story("warm", """"kind": "prologue", "prologue": true,""", "w" to staged),
            story("core", """"kind": "core",""", "c" to staged),
            story("lib", """"kind": "library", "from": "trip/a",""", "l" to staged),
        )
        assertEquals(listOf("stage-outside" to "core/c", "stage-outside" to "lib/l"), found.problems)
    }

    @Test
    fun `a stage line with Japanese in it, over 80 characters or empty is a problem`() {
        val long = "Alex walks past the station, the konbini and the park, then stops at the noodle bar."
        assertTrue(long.length > StoryCheck.STAGE_CHARS)
        val fits = "a".repeat(StoryCheck.STAGE_CHARS)
        fun line(text: String) = """[["猫だ。", "A cat."], {"stage": "$text"}]"""
        val found = check(
            Group.STAGE,
            story(
                "trip", "",
                "a" to """"paragraphs": [${line("Yuki points at the 切符 machine.")}]""",
                "b" to """"paragraphs": [${line("Yuki says「はい」.")}]""",
                "c" to """"paragraphs": [${line(long)}]""",
                "d" to """"paragraphs": [${line(fits)}]""",
                "e" to """"paragraphs": [${line(" ")}]""",
            ),
        )
        assertEquals(listOf("stage-japanese" to "trip/a", "stage-japanese" to "trip/b", "stage-long" to "trip/c", "stage-blank" to "trip/e"), found.problems)
    }

    @Test
    fun `more than three stage lines in a chapter is a problem`() {
        fun stages(n: Int) = (1..n).joinToString(", ") { """{"stage": "Alex waits $it."}""" }
        val found = check(
            Group.STAGE,
            story(
                "trip", "",
                "a" to """"paragraphs": [[${stages(StoryCheck.STAGE_LINES)}, ["猫だ。", "A cat."]]]""",
                "b" to """"paragraphs": [[["猫だ。", "A cat."], ${stages(2)}], [${stages(2)}, ["犬だ。", "A dog."]]]""",
            ),
        )
        assertEquals(listOf("stage-many" to "trip/b"), found.problems)
    }

    @Test
    fun `a stage line saying what a line beside it in its paragraph says is a warning`() {
        val found = check(
            Group.STAGE,
            story(
                "trip", "",
                // Repeated after: the line's English says it.
                "a" to """"paragraphs": [[{"stage": "The train arrives."}, ["電車が来た。", "The train arrived."]]]""",
                // Repeated before.
                "b" to """"paragraphs": [[["アレックスは切符を買う。", "Alex buys a ticket from the machine."], {"stage": "Alex buys a ticket at the machine."}]]""",
                // Adds something the lines don't say.
                "c" to """"paragraphs": [[{"stage": "Yuki points at the ticket machine."}, ["あれ。", "That one."], ["切符だ。", "There's the ticket machine."]]]""",
                // Next to it, but in another paragraph.
                "d" to """"paragraphs": [[["電車が来た。", "The train arrived."]], [{"stage": "The train arrives."}]]""",
            ),
        )
        assertEquals(emptyList(), found.problems)
        assertEquals(listOf("stage-echo" to "trip/a", "stage-echo" to "trip/b"), found.warnings)
    }

    @Test
    fun `a stage line between hidden names is narration between them`() {
        fun lines(stage: Boolean) = """[["ユキ|「猫だ。」", "\"A cat.\""]], [["ケンタ|「犬だ。」", "\"A dog.\""]], """ +
            (if (stage) """[{"stage": "Miho laughs."}], """ else "") + """[["ミホ|「魚だ。」", "\"A fish.\""]]"""
        val cast = """"meets": [$yuki, {"name": "ケンタ", "about": "a housemate", "voice": "man"}, {"name": "ミホ", "about": "a housemate", "voice": "woman"}],"""
        val hidden = """"speakerLabels": "hidden","""
        assertEquals(listOf("speaker-hidden-run" to "trip/a"), check(Group.SPEAKER, story("trip", hidden, "a" to """$cast "paragraphs": [${lines(false)}]""")).warnings)
        assertEquals(emptyList(), check(Group.SPEAKER, story("trip", hidden, "a" to """$cast "paragraphs": [${lines(true)}]""")).warnings)
    }

    /** A check's problems and warnings as (rule, page) pairs, in the order it found them, and what the problems say. */
    private class Found(val problems: List<Pair<String, String?>>, val warnings: List<Pair<String, String?>>, val texts: List<String>)

    private class Story(val id: String, val extra: String, val chapters: List<Pair<String, String>>)

    private fun story(id: String, extra: String, vararg chapters: Pair<String, String>) = Story(id, extra, chapters.toList())

    private fun check(group: Group, vararg stories: Story, grammar: String = "[]", files: Map<String, String> = emptyMap()) =
        check(setOf(group), *stories, grammar = grammar, files = files)

    /** [stories] in a temporary root, in that order, with [grammar] as grammar.json and [files] beside it, checked for [groups] alone. */
    private fun check(groups: Set<Group>, vararg stories: Story, grammar: String = "[]", files: Map<String, String> = emptyMap()): Found =
        tools(*stories, grammar = grammar, files = files) { tools ->
            val check = StoryCheck(tools, groups)
            Found(check.problems.map { it.rule to it.page }, check.warnings.map { it.rule to it.page }, check.problems.map { it.text })
        }

    /** [block] with the story tools over [stories] in a temporary root, as [check] writes it. */
    private fun <T> tools(vararg stories: Story, grammar: String = "[]", files: Map<String, String> = emptyMap(), block: (StoryTools) -> T): T {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories")
        val series = File(dir, "series").apply { mkdirs() }
        val points = files["points"]
        File(dir, "stories.json").writeText(stories.joinToString(prefix = "[", postfix = "]") { "\"${it.id}\"" }.let { if (points == null) it else """{"stories": $it, "points": $points}""" })
        File(dir, "grammar.json").writeText(grammar)
        for ((name, text) in files - "points") File(dir, name).writeText(text)
        for (s in stories) {
            val folder = File(series, s.id).apply { mkdirs() }
            File(folder, "story.json").writeText("""{"title": "T", "blurb": "B", ${s.extra} "chapters": [${s.chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, body) in s.chapters) File(folder, "$slug.json").writeText("""{"title": "T", "plot": "P", $body}""")
        }
        return StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use(block)
    }

    private companion object {
        const val DA_WA = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]]},
            {"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]}]"""

        /** です, は and が, all N5. */
        const val DA_WA_GA = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]]},
            {"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]},
            {"id": "ga", "title": "が", "title_en": "Subject", "points": ["ga"], "summary": "S", "parts": [["猫がいる。", "There's a cat."]]}]"""

        /** A chapter with no grammar, one with です and one with は. */
        const val CAT = """"paragraphs": [[["猫。", "A cat."]]]"""
        const val CAT_DESU = """"paragraphs": [[["猫です。", "A cat."]]]"""
        const val CAT_WA = """"paragraphs": [[["猫は？", "The cat?"]]]"""

        /** です's lesson with [unmet] (its "unmet" and "unmet_why") added. */
        fun unmet(unmet: String) =
            """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]], $unmet}]"""
    }
}
