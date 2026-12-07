package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Transitive and intransitive verbs that the dictionary glosses alike (#544): 起こす is "to wake; to wake up" and
 * 起きる "to wake up", so an English → Japanese card asking "to wake up" takes either. tools/stories/pairs.json
 * lists the pairs, and for each verb whose card English must change, the English its cards show instead, with
 * the sense it rewords: `{"起こす": {"sense": 2, "en": "to wake (someone) up"}, "起きる": null}`. Null keeps the
 * card's own English. A verb is written as the dictionary writes it, with its reading in brackets where the
 * stories have two words written so (開く (あく)).
 *
 * The story tools write each change to stories/glosses.json, as a gloss pin is ([StoryTools.glosses]), so one
 * word's card English is set in one place and every card, the end page and a kana preview show it; the word's
 * page and the reader's pane keep the dictionary's senses. The check fails a change whose sense isn't the one
 * the card shows, and warns when both verbs of a pair are met and their cards still share a meaning.
 */
object VerbPairs {
    /** What a verb's cards show in place of the dictionary's: [en], rewording sense [sense] (from 1, as the word's page counts). */
    data class Card(val sense: Int, val en: String)

    /** A verb as pairs.json names it: [written] as the dictionary writes it, [reading] when the key gives one. */
    data class Verb(val key: String, val written: String, val reading: String?, val card: Card?)

    private val bracketed = Regex("""^(.+?)\s*\((.+)\)$""")

    fun verb(key: String, card: Card?): Verb {
        val m = bracketed.matchEntire(key.trim())
        return if (m == null) Verb(key, key.trim(), null, card) else Verb(key, m.groupValues[1], m.groupValues[2], card)
    }

    /** tools/stories/pairs.json's pairs, each its two verbs; none without the file. */
    fun read(root: File): List<List<Verb>> {
        val file = File(root, "tools/stories/pairs.json").takeIf { it.exists() } ?: return emptyList()
        return parse(file.readText(), file.path)
    }

    fun parse(json: String, where: String = "pairs.json"): List<List<Verb>> =
        Json.parseToJsonElement(json).jsonObject.getValue("pairs").jsonArray.map { p ->
            val pair = p as? JsonObject ?: error("$where: a pair is an object of two verbs: $p")
            require(pair.size == 2) { "$where: a pair is two verbs: $pair" }
            pair.map { (key, value) ->
                val card = when (value) {
                    is JsonNull -> null
                    is JsonObject -> {
                        require(value.keys == setOf("sense", "en")) { "$where: $key is null or {\"sense\": n, \"en\": \"…\"}: $value" }
                        Card(value.getValue("sense").jsonPrimitive.int, value.getValue("en").jsonPrimitive.content)
                    }
                    else -> error("$where: $key is null or {\"sense\": n, \"en\": \"…\"}: $value")
                }
                verb(key, card)
            }
        }

    /**
     * Whether two cards' English could be answered with either verb: a meaning in both, gloss by gloss ("to
     * wake; to wake up" and "to wake up" share one), or the same but for notes that don't say which verb it is
     * ("to stop" and "to stop (moving)"). A note naming the object or the subject tells them apart: "to close (a
     * door, window, etc.)" and "to close; to be closed" share none, nor do "to start (something)" and "to begin
     * (of an event)". An example ("(e.g. doors)") names neither.
     */
    fun alike(a: String, b: String): Boolean {
        fun meanings(s: String) = s.split(";").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val (ma, mb) = meanings(a) to meanings(b)
        if (ma.intersect(mb.toSet()).isNotEmpty()) return true
        fun unmarked(m: List<String>) = m.filter { g -> MARKS.none { it in g } }.map(Gloss::plain).toSet()
        return unmarked(ma).intersect(unmarked(mb)).isNotEmpty()
    }

    /** Notes that say whether a verb takes an object: they name the object, or the subject, "(of an event)". */
    private val MARKS = listOf("(someone", "(something", "(a ", "(an ", "(the ", "(of ", "oneself")
}
