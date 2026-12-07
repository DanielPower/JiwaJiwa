package ca.danielpower.jstudy.core

import ca.danielpower.jstudy.core.StoryCheck.Group
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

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
        val source = File("src/stories/kotlin/ca/danielpower/jstudy/core/StoryCheck.kt").readText()
        val named = Regex("""(?:problem|Problem)\(\s*"([a-z-]+)"""").findAll(source).map { it.groupValues[1] }.toSet()
        val listed = Group.entries.flatMap { it.rules }.toSet()
        assertEquals(named.sorted(), listed.sorted())
        // Only a page's own problems are checked by two groups, chapters' and lessons'.
        val twice = Group.entries.flatMap { it.rules }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertEquals(setOf("page-sentences", "page-unexplained"), twice)
    }

    /** A check's problems and warnings as (rule, page) pairs, in the order it found them. */
    private class Found(val problems: List<Pair<String, String?>>, val warnings: List<Pair<String, String?>>)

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
            Found(check.problems.map { it.rule to it.page }, check.warnings.map { it.rule to it.page })
        }
    }

    private companion object {
        const val DA_WA = """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]]},
            {"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]}]"""

        /** です's lesson with [unmet] (its "unmet" and "unmet_why") added. */
        fun unmet(unmet: String) =
            """[{"id": "da", "title": "です", "title_en": "Is", "points": ["desu"], "summary": "S", "parts": [["猫です。", "A cat."]], $unmet}]"""
    }
}
