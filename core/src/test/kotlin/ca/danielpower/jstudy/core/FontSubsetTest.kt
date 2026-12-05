package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The story fonts are cut down to tools/fonts/chars.txt (tools/fonts/subset.py), so nothing may need a character past it. */
class FontSubsetTest {
    private val root = File("..")
    private val fonts = File(root, "tools/fonts")
    private val subset: Set<Int> by lazy { File(fonts, "chars.txt").readText().codePoints().toArray().toSet() - '\n'.code }

    private val rerun = "Build the dictionary, run `python3 tools/fonts/subset.py`, and commit the fonts, chars.txt and fonts.sha256."

    @Test
    fun `the story fonts have every character the stories and lessons use`() {
        val sources = File(fonts, "sources.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        val missing = LinkedHashMap<Int, String>()
        fun check(text: String, where: () -> String) {
            text.codePoints().forEach { if (it >= ' '.code && it !in subset) missing.getOrPut(it, where) }
        }
        for (source in sources) {
            val file = File(root, source)
            assertTrue(file.exists(), "tools/fonts/sources.txt lists $source, which isn't there")
            if (file.isDirectory) {
                for (json in file.walk().filter { it.extension == "json" }.sortedBy { it.path }) {
                    for (s in strings(Json.parseToJsonElement(json.readText()))) check(s) { "${json.relativeTo(root).path}: \"${s.take(60)}\"" }
                }
            } else {
                val code = KOTLIN.replace(file.readText()) { m ->
                    // A comment goes, but for its line breaks, so line numbers hold.
                    m.groups[1]?.value ?: "\n".repeat(m.value.count { it == '\n' })
                }
                code.lines().forEachIndexed { n, line -> check(line) { "$source:${n + 1}: ${line.trim().take(60)}" } }
            }
        }
        assertNoneMissing(missing)
    }

    @Test
    fun `the story fonts have every character the reader shows`() {
        // What's read with the dictionary: furigana, romaji over names, kana notes. Skipped without it, as StoryPathTest is.
        assumeTrue(File(root, "app/src/main/assets/databases/dictionary.db").exists())
        val missing = LinkedHashMap<Int, String>()
        StoryTools.open(root).use { tools ->
            val unread = KanaCourse.sets.flatMap { it.kana }.toSet()
            for ((id, paragraphs) in tools.text + tools.runs) {
                for (words in paragraphs) {
                    for (word in words) {
                        val drawn = word.surface + word.ruby.joinToString("") { it.base + it.ruby.orEmpty() } +
                            romajiPieces(word, unread).orEmpty().joinToString("") { it.base + it.ruby.orEmpty() }
                        drawn.codePoints().forEach { if (it >= ' '.code && it !in subset) missing.getOrPut(it) { "$id: ${word.surface}" } }
                    }
                }
            }
        }
        assertNoneMissing(missing)
    }

    @Test
    fun `the committed fonts are the ones cut to the character list`() {
        for (line in File(fonts, "fonts.sha256").readLines()) {
            val (digest, path) = line.split("  ")
            val actual = MessageDigest.getInstance("SHA-256").digest(File(root, path).readBytes()).joinToString("") { "%02x".format(it) }
            assertEquals(digest, actual, "$path isn't the font tools/fonts/subset.py wrote. $rerun")
        }
    }

    private fun assertNoneMissing(missing: Map<Int, String>) = assertTrue(
        missing.isEmpty(),
        "The story fonts lack " + missing.entries.joinToString("; ") { (c, where) -> "${String(Character.toChars(c))} (U+%04X) in %s".format(c, where) } +
            ". $rerun",
    )

    private fun strings(e: JsonElement): List<String> = when (e) {
        is JsonPrimitive -> if (e.isString) listOf(e.content) else emptyList()
        is JsonArray -> e.flatMap(::strings)
        is JsonObject -> e.flatMap { (key, value) -> strings(value) + key }
    }

    private companion object {
        // As in subset.py: a Kotlin string or character, kept, or a comment, dropped.
        val KOTLIN = Regex("(\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])+')|//[^\\n]*|/\\*[\\s\\S]*?\\*/")
    }
}
