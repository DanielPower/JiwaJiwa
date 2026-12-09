package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

class StoryChangesTest {
    /**
     * changes.json, which the Story changes comment compares, says what each chapter's lines in its story's summary
     * say: its new words, lessons, kana and allowance; and it carries the plan (plan.json) as written. Skipped where the dictionary isn't built.
     */
    @Test
    fun `changes json lists what each chapter's summary does`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        val root = Files.createTempDirectory("stories").toFile()
        val dir = File(root, "tools/stories/series/trip").apply { mkdirs() }
        File(root, "tools/stories/stories.json").writeText("""["trip"]""")
        File(root, "tools/stories/grammar.json").writeText(
            """[{"id": "wa", "title": "は", "title_en": "Topic", "points": ["wa"], "summary": "S", "parts": [["猫は？", "The cat?"]]}]""",
        )
        File(root, "tools/stories/plan.json").writeText("""{"n5_by": "trip", "n4_early": ["wa"]}""")
        File(dir, "story.json").writeText("""{"title": "Trip", "blurb": "B", "chapters": ["a", "b"]}""")
        File(dir, "a.json").writeText("""{"title": "A", "plot": "P", "paragraphs": [[["猫は？", "The cat?"]]]}""")
        File(dir, "b.json").writeText("""{"title": "B", "plot": "P", "paragraphs": [[["ぬいぐるみと犬と魚。", "A soft toy, a dog and a fish."]]]}""")
        StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}")).use { tools ->
            val outputs = tools.outputs().mapKeys { it.key.name }
            val chapters = Json.parseToJsonElement(outputs.getValue("changes.json")).jsonObject.getValue("chapters").jsonObject
            assertEquals(listOf("trip/a", "trip/b"), chapters.keys.toList())
            // What the summary lists under each chapter, read back as the comment used to read it.
            val summary = outputs.getValue("trip.md").lines()
            for ((id, c) in chapters) {
                val lines = summary.dropWhile { "(`$id`)" !in it }.drop(1).takeWhile { !it.startsWith("### ") && !it.startsWith("## ") }
                fun list(key: String) = c.jsonObject.getValue(key).jsonArray.map { it.jsonPrimitive.content }
                fun count(key: String) = c.jsonObject.getValue(key).jsonPrimitive.int
                assertEquals(lines.single { it.endsWith(" allowed.") }.substringAfter("; ").removeSuffix(" allowed."), "${count("new")} new of ${count("allowed")}", id)
                assertEquals(lines.filter { it.startsWith("- Teaches ") }.map { it.removePrefix("- Teaches ").substringBefore(" (`") }, list("lessons"), id)
                assertEquals(lines.singleOrNull { it.startsWith("- New: ") }?.removePrefix("- New: ")?.removeSuffix(".").orEmpty(), list("words").joinToString(", "), id)
                assertEquals(lines.singleOrNull { it.startsWith("- New kana: ") }?.removePrefix("- New kana: ")?.removeSuffix(".").orEmpty(), list("kana").joinToString(" "), id)
            }
            assertEquals(listOf("は"), chapters.getValue("trip/a").jsonObject.getValue("lessons").jsonArray.map { it.jsonPrimitive.content })
            assertEquals(3, chapters.getValue("trip/b").jsonObject.getValue("words").jsonArray.size)
            // The plan as written, so the comment can say a pull request changed it (#1350).
            assertEquals(Json.parseToJsonElement("""{"n5_by": "trip", "n4_early": ["wa"]}"""), Json.parseToJsonElement(outputs.getValue("changes.json")).jsonObject["plan"])
        }
    }
}
