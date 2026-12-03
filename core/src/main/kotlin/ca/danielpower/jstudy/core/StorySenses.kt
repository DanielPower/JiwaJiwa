package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The dictionary sense the stories teach for each word whose first sense
 * isn't the one they mean (うまい is "skillful" first; the stories mean
 * "delicious"). Chapters pin them in `senses` ([PathStory.senses]); the
 * story tools resolve each to its word and write them to the app's
 * stories/senses.json, so cards can show the sense the reader met.
 */
object StorySenses {
    /** Word id to the sense's index in the word's senses (its `ord`, from 0). */
    fun write(senses: Map<Long, Int>): String =
        senses.entries.sortedBy { it.key }.joinToString(",\n", "{\n", "\n}\n") { (id, ord) -> " ${JsonPrimitive(id.toString())}: $ord" }
            .let { if (senses.isEmpty()) "{}\n" else it }

    fun parse(json: String): Map<Long, Int> =
        Json.parseToJsonElement(json).jsonObject.entries.associate { (id, ord) -> id.toLong() to ord.jsonPrimitive.int }
}
