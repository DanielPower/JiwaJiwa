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

    /** A check's problems and warnings as (rule, page) pairs, in the order it found them, and what the problems say. */
    private class Found(val problems: List<Pair<String, String?>>, val warnings: List<Pair<String, String?>>, val texts: List<String>)

    private class Story(val id: String, val extra: String, val chapters: List<Pair<String, String>>)

    private fun story(id: String, extra: String, vararg chapters: Pair<String, String>) = Story(id, extra, chapters.toList())

    private fun check(group: Group, vararg stories: Story, grammar: String = "[]", files: Map<String, String> = emptyMap()) =
        check(setOf(group), *stories, grammar = grammar, files = files)

    /** [stories] in a temporary root, in that order, with [grammar] as grammar.json and [files] beside it, checked for [groups] alone. */
    private fun check(groups: Set<Group>, vararg stories: Story, grammar: String = "[]", files: Map<String, String> = emptyMap()): Found {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories")
        val series = File(dir, "series").apply { mkdirs() }
        File(dir, "stories.json").writeText(stories.joinToString(prefix = "[", postfix = "]") { "\"${it.id}\"" })
        File(dir, "grammar.json").writeText(grammar)
        for ((name, text) in files) File(dir, name).writeText(text)
        for (s in stories) {
            val folder = File(series, s.id).apply { mkdirs() }
            File(folder, "story.json").writeText("""{"title": "T", "blurb": "B", ${s.extra} "chapters": [${s.chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, body) in s.chapters) File(folder, "$slug.json").writeText("""{"title": "T", "plot": "P", $body}""")
        }
        return StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val check = StoryCheck(tools, groups)
            Found(check.problems.map { it.rule to it.page }, check.warnings.map { it.rule to it.page }, check.problems.map { it.text })
        }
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
