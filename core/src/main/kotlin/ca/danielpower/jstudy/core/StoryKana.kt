package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The kana each chapter introduces, read in order after the stories it
 * follows: the ones its preview lists ([Chapter.kana], ahead of the text
 * that needs them), and any other its text is the first to use. A learner
 * is taken to have the kana prologue's first [PROLOGUE_SETS] sets of the
 * course (the vowels and the か, さ, た and な rows), and a chapter brings in
 * at most [MAX_NEW]. The story tools write them to the app's
 * stories/kana.json, for the chapter previews.
 */
object StoryKana {
    /** The course's sets the kana prologue teaches before the stories. */
    const val PROLOGUE_SETS = 5

    /** The most kana a chapter introduces, hiragana and katakana together. */
    const val MAX_NEW = 4

    /** How many chapters, in path order, a chapter's `kana` may list a kana before the text first uses it. */
    const val MAX_AHEAD = 2

    /** What a learner reads before the stories. */
    val prologue: Set<String> get() = KanaCourse.sets.take(PROLOGUE_SETS).flatMap { it.kana }.toSet()

    /** The course's kana in [text], each once, in order: names and speaker labels too, but not furigana. */
    fun inText(text: String): List<String> = KanaCourse.segments(text).filter { KanaCourse.unit(it) != null }.distinct()

    /** Chapter id to the kana it introduces, in order; chapters that introduce none are left out. */
    fun write(kana: Map<String, List<String>>): String =
        kana.filterValues { it.isNotEmpty() }.entries.sortedBy { it.key }
            .joinToString(",\n", "{\n", "\n}\n") { (id, k) -> " ${JsonPrimitive(id)}: [${k.joinToString(", ") { JsonPrimitive(it).toString() }}]" }
            .let { if (kana.values.all { it.isEmpty() }) "{}\n" else it }

    fun parse(json: String): Map<String, List<String>> =
        Json.parseToJsonElement(json).jsonObject.mapValues { (_, k) -> k.jsonArray.map { it.jsonPrimitive.content } }
}
