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
 * stories/senses.json, so cards can show the sense the reader met. Where
 * even that sense's brief would mislead (浴びる's "to dash over oneself; to
 * take; to bask in", where "to take" means a shower), a chapter pins one of
 * its glosses instead, as text, and cards show that gloss alone
 * (stories/glosses.json, #768). That file also carries the English a
 * transitive or intransitive verb's cards show in place of the dictionary's
 * (tools/stories/pairs.json, [VerbPairs], #544). A kana
 * warm-up's pins stay its own ([inWarmUp]): its lines use words before the
 * stories teach them, maybe in another sense (たかい, expensive).
 */
object StorySenses {
    /**
     * The senses a warm-up's lines use, by word id, from its chapter's [pins] (the word as written or its
     * dictionary form to the sense's number, from 1) and its text. As in [write], a sense's index, from 0.
     */
    fun inWarmUp(pins: Map<String, Int>, paragraphs: List<List<ReadingWord>>): Map<Long, Int> {
        val words = paragraphs.flatten().filter { it.kind == WordKind.WORD }
        return buildMap {
            for ((written, number) in pins) for (w in words) {
                if (w.wordId != null && (w.surface == written || w.lemma == written)) put(w.wordId, number - 1)
            }
        }
    }

    /** The sense one use of a word means, from 0, and the one gloss of it the use shows ([ReadingWord.sense], [ReadingWord.gloss]). */
    data class Use(val sense: Int, val gloss: String?)

    /**
     * The sense each word's first use in [paragraphs] means, and the gloss it shows, by word id, for the
     * words whose first use has one a token repair sets ([ReadingWord.sense]): もう in a chapter that first
     * has it in もう一回 is "more" (#835), できる in 友達ができた "to make (a friend)" (#861). A chapter's end
     * page lists a word with it, and a card takes it from the word's first use on the path when no chapter
     * pins the word, as a reading is taken (#753).
     */
    fun firstUses(paragraphs: List<List<ReadingWord>>): Map<Long, Use> {
        val seen = HashSet<Long>()
        return buildMap {
            for (p in paragraphs) for (w in p) {
                if (w.kind != WordKind.WORD || w.wordId == null || !seen.add(w.wordId)) continue
                if (w.sense != null) put(w.wordId, Use(w.sense, w.gloss))
            }
        }
    }

    /**
     * The sense and gloss a word's card shows, by word id: a chapter's pin ([pins], its gloss null for a pin by
     * number), else the sense and gloss of its first use in path order ([firstUses]), where a repair sets them.
     * A pin wins: it's the sense the stories mostly mean (もう, already), and its gloss goes with it.
     */
    fun forCards(pins: Map<Long, Use>, firstUses: Map<Long, Use>): Map<Long, Use> = firstUses + pins

    /** Word id to the sense's index in the word's senses (its `ord`, from 0). */
    fun write(senses: Map<Long, Int>): String =
        senses.entries.sortedBy { it.key }.joinToString(",\n", "{\n", "\n}\n") { (id, ord) -> " ${JsonPrimitive(id.toString())}: $ord" }
            .let { if (senses.isEmpty()) "{}\n" else it }

    fun parse(json: String): Map<Long, Int> =
        Json.parseToJsonElement(json).jsonObject.entries.associate { (id, ord) -> id.toLong() to ord.jsonPrimitive.int }

    /** Word id to the gloss a chapter pins, as it pins it (stories/glosses.json). */
    fun writeGlosses(glosses: Map<Long, String>): String =
        if (glosses.isEmpty()) "{}\n"
        else glosses.entries.sortedBy { it.key }.joinToString(",\n", "{\n", "\n}\n") { (id, gloss) -> " ${JsonPrimitive(id.toString())}: ${JsonPrimitive(gloss)}" }

    fun parseGlosses(json: String): Map<Long, String> =
        Json.parseToJsonElement(json).jsonObject.entries.associate { (id, gloss) -> id.toLong() to gloss.jsonPrimitive.content }
}
