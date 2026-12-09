package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * The bundled stories as the story tools read them: each page's paragraphs
 * of words, so the app shows exactly what the stories were checked against,
 * and doesn't need a tokenizer of its own. A story's chapters share one file
 * (stories/read/arrival.json), and the grammar pages theirs (grammar.json).
 */
object StoryText {
    /** The file, under stories/read, that has page [id] (arrival/narita, or grammar/wa). */
    fun file(id: String) = id.substringBefore('/') + ".json"

    /**
     * Where chapter [id]'s first paragraph is kept as well ([firstLines]): all
     * of them in one small file, so a list of previews doesn't parse every story's.
     */
    fun firstId(id: String) = "$FIRST/$id"

    private const val FIRST = "_first"

    /**
     * Where the names of the people met in chapter [id] (`meets`) are kept, read as its speakers are, a run a person
     * in order: for a story page's "People so far" (#1450), where someone met may never speak. All in one small file.
     */
    fun castId(id: String) = "$CAST/$id"

    private const val CAST = "_cast"

    /**
     * Each of [chapters]' first paragraph from [pages], and its speakers' runs
     * from [labels] ([Speech.labelsId]), under [firstId]: what a chapter list
     * previews (#858).
     */
    fun firstLines(chapters: Collection<String>, pages: Map<String, List<List<ReadingWord>>>, labels: Map<String, List<List<ReadingWord>>>): Map<String, List<List<ReadingWord>>> =
        chapters.flatMap { id ->
            listOfNotNull(
                pages[id]?.take(1)?.let { firstId(id) to it },
                labels[Speech.labelsId(id)]?.take(1)?.let { Speech.labelsId(firstId(id)) to it },
            )
        }.toMap()

    /** Each file's text, for [pages] by id, in the order given. */
    fun write(pages: Map<String, List<List<ReadingWord>>>): Map<String, String> =
        pages.entries.groupBy { file(it.key) }.mapValues { (_, entries) ->
            buildString {
                append("{\n")
                for ((n, e) in entries.withIndex()) {
                    append(" ").append(JsonPrimitive(e.key)).append(": [\n")
                    for ((p, words) in e.value.withIndex()) {
                        append("  ").append(compact.encodeToString(JsonElement.serializer(), JsonArray(words.map(::word))))
                        append(if (p < e.value.size - 1) ",\n" else "\n")
                    }
                    append(" ]").append(if (n < entries.size - 1) ",\n" else "\n")
                }
                append("}\n")
            }
        }

    /** The pages in one file [write] wrote, by id. */
    fun parse(json: String): Map<String, List<List<ReadingWord>>> =
        Json.parseToJsonElement(json).jsonObject.mapValues { (_, paragraphs) ->
            paragraphs.jsonArray.map { p -> p.jsonArray.map { word(it.jsonObject) } }
        }

    private val compact = Json { prettyPrint = false }

    // A word's fields, leaving out what's as written: its dictionary form, its reading, its furigana.
    private fun word(w: ReadingWord): JsonObject {
        val out = LinkedHashMap<String, JsonElement>()
        out["s"] = JsonPrimitive(w.surface)
        out["k"] = JsonPrimitive(KINDS.getValue(w.kind))
        if (w.lemma != w.surface) out["l"] = JsonPrimitive(w.lemma)
        if (w.reading != Kana.toHiragana(w.surface)) out["r"] = JsonPrimitive(w.reading)
        if (w.wordId != null) out["id"] = JsonPrimitive(w.wordId)
        if (w.conjugation.isNotEmpty()) out["c"] = JsonArray(w.conjugation.map(::JsonPrimitive))
        if (w.ruby != listOf(Ruby(w.surface, null))) out["ruby"] = JsonArray(w.ruby.map { JsonArray(listOf(JsonPrimitive(it.base), it.ruby?.let(::JsonPrimitive) ?: JsonNull)) })
        if (w.grammar.isNotEmpty()) out["g"] = JsonArray(w.grammar.map { g ->
            // Where it starts and ends inside its words, when not at their edges.
            val inside = when {
                g.to != null -> listOf(g.from, g.to)
                g.from != 0 -> listOf(g.from)
                else -> emptyList()
            }
            JsonArray(listOf(JsonPrimitive(g.point.id)) + (listOf(g.first, g.last) + inside).map { JsonPrimitive(it) })
        })
        if (w.particles.isNotEmpty()) out["pa"] = JsonArray(w.particles.map(::JsonPrimitive))
        if (w.sense != null) out["se"] = JsonPrimitive(w.sense)
        if (w.gloss != null) out["gl"] = JsonPrimitive(w.gloss)
        if (w.linePin) out["lp"] = JsonPrimitive(1)
        if (w.entry != null) out["e"] = JsonPrimitive(w.entry)
        return JsonObject(out)
    }

    private fun word(o: JsonObject): ReadingWord {
        val surface = o.getValue("s").jsonPrimitive.content
        return ReadingWord(
            surface = surface,
            lemma = o["l"]?.jsonPrimitive?.content ?: surface,
            reading = o["r"]?.jsonPrimitive?.content ?: Kana.toHiragana(surface),
            kind = BY_CODE.getValue(o.getValue("k").jsonPrimitive.content),
            wordId = o["id"]?.jsonPrimitive?.long,
            conjugation = o["c"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
            ruby = o["ruby"]?.jsonArray?.map { r ->
                val (base, ruby) = r.jsonArray
                Ruby(base.jsonPrimitive.content, (ruby as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content)
            } ?: listOf(Ruby(surface, null)),
            grammar = o["g"]?.jsonArray?.map { g ->
                val parts = g.jsonArray.map { it.jsonPrimitive }
                val (id, first, last) = parts
                GrammarUse(
                    grammarPoint(id.content) ?: error("no grammar point ${id.content}"),
                    first.int,
                    last.int,
                    from = parts.getOrNull(3)?.int ?: 0,
                    to = parts.getOrNull(4)?.int,
                )
            }.orEmpty(),
            particles = o["pa"]?.jsonArray?.map { it.jsonPrimitive.int }.orEmpty(),
            sense = o["se"]?.jsonPrimitive?.int,
            gloss = o["gl"]?.jsonPrimitive?.content,
            linePin = o["lp"] != null,
            entry = o["e"]?.jsonPrimitive?.long,
        )
    }

    private val KINDS = mapOf(WordKind.WORD to "w", WordKind.NAME to "n", WordKind.GRAMMAR to "g", WordKind.PUNCTUATION to "p")
    private val BY_CODE = KINDS.entries.associate { it.value to it.key }
}
