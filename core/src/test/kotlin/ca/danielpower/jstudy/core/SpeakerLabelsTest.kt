package ca.danielpower.jstudy.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Speaker names fading from the reader (`speakerLabels`), and speech quoted inside narration (`Name>`). */
class SpeakerLabelsTest {
    private val speakers = listOf("ユキ", "ケンタ", null, "ユキ", "ユキ", "ケンタ", "ユキ")
    private val spoken = List(speakers.size) { false }

    @Test
    fun `shown draws every name`() {
        assertEquals(speakers, SpeakerLabels.SHOWN.shown(speakers, spoken, setOf(4)))
    }

    @Test
    fun `first draws a speaker's name on their first line of each scene only`() {
        assertEquals(listOf("ユキ", "ケンタ", null, null, "ユキ", "ケンタ", null), SpeakerLabels.FIRST.shown(speakers, spoken, setOf(4)))
    }

    @Test
    fun `hidden draws no names`() {
        assertEquals(List<String?>(7) { null }, SpeakerLabels.HIDDEN.shown(speakers, spoken, setOf(4)))
    }

    @Test
    fun `a text message keeps its name, however names are set`() {
        val messages = listOf(false, false, false, true, false, false, true)
        assertEquals(listOf(null, null, null, "ユキ", null, null, "ユキ"), SpeakerLabels.HIDDEN.shown(speakers, messages))
        // It's a line of theirs, so their next spoken one isn't their first.
        assertEquals(listOf("ユキ", "ケンタ", null, "ユキ", null, null, "ユキ"), SpeakerLabels.FIRST.shown(speakers, messages))
    }

    @Test
    fun `a story's own lines say which show, a scene marker starting a new scene and a note not`() {
        val page = PathStory(
            "trip/a", "A", "ユキ|「ねえ。」\nケンタ|「なに？」\nユキ|「見て。」\nユキ|「ね？」\nケンタ|『着いた』", emptyList(),
            notes = listOf(LessonNote(2, "An aside.")), sceneStarts = setOf(3), speakerLabels = SpeakerLabels.FIRST,
        )
        assertEquals(listOf("ユキ", "ケンタ", null, "ユキ", "ケンタ"), page.shownSpeakers())
        assertEquals(listOf(null, null, null, null, "ケンタ"), page.copy(speakerLabels = SpeakerLabels.HIDDEN).shownSpeakers())
    }

    @Test
    fun `a paragraph starting with a name and a mark is narration with a speaker for its quote`() {
        val line = Speech.of("ケンタ>「行こう」とケンタが言った。")
        assertEquals(Speech("ケンタ", "「行こう」とケンタが言った。", inNarration = true), line)
        assertEquals("「行こう」とケンタが言った。", line.toString())
        val body = "ケンタ>「行こう」と言った。\nユキ|「うん。」\n雨だ。"
        assertEquals(listOf(null, "ユキ", null), Speech.speakers(body))
        assertEquals(listOf("ケンタ", null, null), Speech.quoted(body))
        assertEquals(listOf("ケンタ", "ユキ", null), Speech.voices(body))
        assertEquals(listOf("ユキ"), Speech.names(body))
    }

    @Test
    fun `an attributed quote is said in its speaker's voice and the rest by the narrator`() {
        fun word(s: String) = ReadingWord(s, s, s, if (s.all { it in "「」、。！" }) WordKind.PUNCTUATION else WordKind.WORD, null, emptyList(), listOf(Ruby(s, null)))
        val words = listOf("「", "いい", "ね", "！", "」", "と", "言った", "。", "「", "行こう", "」").map(::word)
        val lines = Narration.lines(listOf(words), listOf(null), listOf("ケンタ"))
        assertEquals(listOf("「いいね！」" to "ケンタ", "と言った。" to null, "「行こう」" to "ケンタ"), lines.map { it.text to it.speaker })
        assertEquals(words.indices.toList(), lines.flatMap { it.words })
        assertEquals(1, Narration.lineOf(lines, 0, 6))
    }

    @Test
    fun `a story's setting holds for its chapters, and a chapter's own overrides it`() {
        val catalog = catalog(""""speakerLabels": "first",""", "a" to "", "b" to """"speakerLabels": "hidden",""", "c" to """"speakerLabels": "shown",""")
        assertEquals(listOf(SpeakerLabels.FIRST, SpeakerLabels.HIDDEN, SpeakerLabels.SHOWN), catalog.chapters.map { it.second.story.speakerLabels })
        assertEquals(listOf(SpeakerLabels.SHOWN), catalog("", "a" to "").chapters.map { it.second.story.speakerLabels })
    }

    @Test
    fun `only a scene marker in a chapter starts a new scene, not a note`() {
        val jp = """[["ユキ|「ねえ。」", "Hey."]], {"note": "An aside."}, [["ユキ|「見て。」", "Look."]], {"scene": true}, [["ユキ|「ね？」", "Right?"]]"""
        val story = catalog(""""speakerLabels": "first",""", "a" to "", jp = jp).chapters.single().second.story
        assertEquals(setOf(2), story.sceneStarts)
        assertEquals(listOf("ユキ", null, "ユキ"), story.shownSpeakers())
        // A chapter can't open with one: its start is a scene already.
        val first = assertFailsWith<IllegalArgumentException> { catalog("", "a" to "", jp = """{"scene": true}, [["雨だ。", "Rain."]]""") }
        assertTrue("trip/a" in first.message.orEmpty(), first.message)
    }

    @Test
    fun `an unknown setting fails, on a story or a chapter`() {
        val story = assertFailsWith<IllegalArgumentException> { catalog(""""speakerLabels": "none",""", "a" to "") }
        assertTrue("trip: \"speakerLabels\" is none" in story.message.orEmpty(), story.message)
        val chapter = assertFailsWith<IllegalArgumentException> { catalog("", "a" to """"speakerLabels": "Hidden",""") }
        assertTrue("trip/a: \"speakerLabels\" is Hidden" in chapter.message.orEmpty(), chapter.message)
    }

    @Test
    fun `a sentence with an attributed quote starts a paragraph of its own`() {
        val catalog = catalog("", "a" to "", jp = """[["雨だ。", "Rain."], ["ケンタ>「行こう」と言った。", "Kenta says to go."], ["行く。", "We go."]]""")
        assertEquals("雨だ。\n\nケンタ>「行こう」と言った。行く。", catalog.chapters.single().second.story.body)
    }

    @Test
    fun `a line pin after an attributed quote counts from the line without its name`() {
        root("", listOf("a" to ""), """[["ケンタ>「行こう」と言った。", "Kenta says to go."], ["前だ。", "In front.", {"senses": {"前": 1}}]]""") { root ->
            assertEquals("「行こう」と言った。".length, StorySource.linePins(root).single().at)
        }
    }

    private fun catalog(story: String, vararg chapters: Pair<String, String>, jp: String = """[["雨だ。", "Rain."]]"""): StoryCatalog =
        root(story, chapters.toList(), jp) { StoryPath.parse(StorySource.pathJson(it)) }

    private fun <T> root(story: String, chapters: List<Pair<String, String>>, jp: String, block: (File) -> T): T {
        val root = Files.createTempDirectory("labels").toFile()
        try {
            val dir = File(root, "tools/stories")
            val folder = File(dir, "series/trip").apply { mkdirs() }
            File(dir, "stories.json").writeText("""["trip"]""")
            File(dir, "grammar.json").writeText("[]")
            File(folder, "story.json").writeText("""{"title": "T", "blurb": "B", $story "chapters": [${chapters.joinToString { "\"${it.first}\"" }}]}""")
            for ((slug, extra) in chapters) File(folder, "$slug.json").writeText("""{"title": "T", "plot": "P", $extra "paragraphs": [$jp]}""")
            return block(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
