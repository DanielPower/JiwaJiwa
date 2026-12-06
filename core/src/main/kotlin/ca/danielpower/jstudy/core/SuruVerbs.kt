package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.long

/**
 * The nouns each chapter uses as a verb with する (運転する, 失敗した), by word id (#808). The dictionary
 * glosses them as nouns ("driving"), so once a learner has met one as a verb, cards and Home head it
 * 運転(する) ([Headword.shown]); one met only as a noun (電話 on its own) keeps its plain heading. The story
 * tools write them to stories/verbs.json, so the app knows which a learner has met without reading every
 * chapter they've read.
 */
object SuruVerbs {
    /** The words in [paragraphs] written as one of their entry's [spellings] with する after it. */
    fun of(paragraphs: List<List<ReadingWord>>, spellings: (Long) -> Collection<String>): Set<Long> {
        val out = sortedSetOf<Long>()
        for (p in paragraphs) for (w in p) {
            val id = w.wordId ?: continue
            if (w.kind != WordKind.WORD || id in out || !w.lemma.endsWith("する") || w.lemma.length <= 2) continue
            if (w.lemma.dropLast(2) in spellings(id)) out += id
        }
        return out
    }

    /** Chapter id to its [of], chapters with none left out. */
    fun write(verbs: Map<String, Set<Long>>): String {
        val kept = verbs.filterValues { it.isNotEmpty() }.toSortedMap()
        if (kept.isEmpty()) return "{}\n"
        return kept.entries.joinToString(",\n", "{\n", "\n}\n") { (chapter, ids) ->
            " ${JsonPrimitive(chapter)}: ${ids.sorted().joinToString(",", "[", "]")}"
        }
    }

    fun parse(json: String): Map<String, Set<Long>> =
        Json.parseToJsonElement(json).jsonObject.mapValues { (_, ids) -> ids.jsonArray.mapTo(HashSet()) { (it as JsonPrimitive).long } }
}
