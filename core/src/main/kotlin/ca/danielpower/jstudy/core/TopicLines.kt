package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A sentence of a chapter: words [words] of its paragraph [p], [size] of
 * them words rather than punctuation, using its topic's points [points]
 * (by their place in the topic's list). [lead] marks the line a lesson opens
 * with when it comes before this chapter, one for each chapter that uses the
 * topic; [example] one that's also among the lesson's own lines.
 */
data class TopicLine(
    val chapter: String,
    val p: Int,
    val words: IntRange,
    val size: Int = words.count(),
    val points: List<Int> = listOf(0),
    val lead: Boolean = false,
    val example: Boolean = false,
)

/**
 * Where each grammar topic is used in the chapters, a sentence at a time, so
 * a topic's page can show the lines you've read with it. The story tools
 * work it out (stories/lines.json), so the app doesn't read every chapter.
 */
object TopicLines {
    /** The most lines a topic's page shows, and the most from any one chapter. */
    const val SHOWN = 6
    const val PER_CHAPTER = 2

    /** A sentence this long or shorter, in words, is picked before longer ones. */
    const val SHORT = 12

    /**
     * Each topic's lines, in the order the catalog lists the chapters, by
     * topic id. A sentence that's one of the topic's own examples
     * ([Lessons.sameLine]) is marked [TopicLine.example]: its page already
     * shows it. Each chapter's [TopicLine.lead] for a topic is the line
     * [leads] names for it (by chapter id, then topic id: the sentence as
     * written), else [lead] picks it.
     */
    fun of(
        catalog: StoryCatalog,
        leads: Map<String, Map<String, String>> = emptyMap(),
        text: (String) -> List<List<ReadingWord>>,
    ): Map<String, List<TopicLine>> {
        val examples = catalog.grammar.associate { t -> t.id to paragraphs(t.page.body) }
        val out = LinkedHashMap<String, MutableList<TopicLine>>()
        for ((_, c) in catalog.chapters) {
            val paragraphs = text(c.story.id)
            val found = LinkedHashMap<GrammarTopic, MutableList<Pair<TopicLine, String>>>()
            paragraphs.forEachIndexed { p, words ->
                for (range in sentenceRanges(words)) {
                    val used = range.flatMap { i -> words[i].grammar.map { it.point.id } }.distinct()
                    val sentence = range.joinToString("") { words[it].surface }
                    val size = range.count { words[it].kind != WordKind.PUNCTUATION }
                    for (t in used.mapNotNull(catalog::topicOf).distinct()) {
                        val example = examples.getValue(t.id).any { Lessons.sameLine(it, sentence) }
                        val points = t.points.indices.filter { t.points[it] in used }
                        found.getOrPut(t, ::ArrayList) += TopicLine(c.story.id, p, range, size, points, example = example) to sentence
                    }
                }
            }
            for ((t, lines) in found) {
                val named = leads[c.story.id]?.get(t.id)?.let { want -> lines.firstOrNull { Lessons.sameLine(want, it.second) }?.first }
                val lead = named ?: lead(lines.map { it.first }, examples.getValue(t.id), lines.map { it.second }) { counted(paragraphs, it) }
                out.getOrPut(t.id, ::ArrayList) += lines.map { (line, _) -> if (line === lead) line.copy(lead = true) else line }
            }
        }
        return out
    }

    /** How many words of [line] count, as a chapter's words do: not grammar, names or punctuation. */
    fun counted(paragraphs: List<List<ReadingWord>>, line: TopicLine) = line.words.count { paragraphs[line.p][it].kind == WordKind.WORD }

    /**
     * Of a chapter's [lines] using a topic ([sentences], as written), the one
     * its lesson opens with when it comes before that chapter: one of the
     * lesson's own [examples], the first of them it has; else the shortest in
     * [counted] words using the topic's first point, else any of its points,
     * the first of those.
     */
    fun lead(lines: List<TopicLine>, examples: List<String>, sentences: List<String>, counted: (TopicLine) -> Int): TopicLine? {
        examples.firstNotNullOfOrNull { e -> lines.indices.firstOrNull { Lessons.sameLine(e, sentences[it]) } }?.let { return lines[it] }
        return (lines.filter { 0 in it.points }.ifEmpty { lines }).minByOrNull(counted)
    }

    /**
     * The lines a topic's page shows from [lines], its lines in catalog
     * order: none of its page's own ([TopicLine.example]), only from chapters you've read ([readAt], when each was read),
     * at most [perChapter] from any one and [shown] in all. The picks take
     * the topic's [points] in turn, its first first, so each part of it
     * shows; short sentences come before long ones, and within each, the
     * chapter read last first. They're listed the chapter read last first.
     */
    fun pick(lines: List<TopicLine>, readAt: Map<String, Long>, points: Int, shown: Int = SHOWN, perChapter: Int = PER_CHAPTER): List<TopicLine> {
        val latest = lines.filter { it.chapter in readAt && !it.example }.sortedByDescending { readAt.getValue(it.chapter) }
        val picked = LinkedHashSet<TopicLine>()
        val fromChapter = HashMap<String, Int>()
        for (short in listOf(true, false)) {
            val queues = (0 until maxOf(points, 1)).map { n -> latest.filter { (it.size <= SHORT) == short && n in it.points }.toMutableList() }
            while (picked.size < shown) {
                var took = false
                for (queue in queues) {
                    if (picked.size >= shown) break
                    queue.removeAll { it in picked || (fromChapter[it.chapter] ?: 0) >= perChapter }
                    val line = queue.removeFirstOrNull() ?: continue
                    picked += line
                    fromChapter.merge(line.chapter, 1, Int::plus)
                    took = true
                }
                if (!took) break
            }
        }
        val order = latest.withIndex().associate { (i, line) -> line to i }
        return picked.sortedBy { order.getValue(it) }
    }

    /** A line's [TopicLine.lead] and [TopicLine.example], as one number after its points when either is set. */
    private const val LEAD = 1
    private const val EXAMPLE = 2

    fun write(lines: Map<String, List<TopicLine>>): String =
        lines.entries.joinToString(",\n", "{\n", "\n}\n") { (topic, list) ->
            " \"$topic\": [" + list.joinToString(",") {
                val flags = (if (it.lead) LEAD else 0) or (if (it.example) EXAMPLE else 0)
                "[\"${it.chapter}\",${it.p},${it.words.first},${it.words.last},${it.size},${it.points.joinToString(",", "[", "]")}${if (flags == 0) "" else ",$flags"}]"
            } + "]"
        }

    fun parse(json: String): Map<String, List<TopicLine>> =
        Json.parseToJsonElement(json).jsonObject.mapValues { (_, list) ->
            list.jsonArray.map { e ->
                val a = e.jsonArray
                val words = a[2].jsonPrimitive.int..a[3].jsonPrimitive.int
                val flags = a.getOrNull(6)?.jsonPrimitive?.int ?: 0
                TopicLine(
                    a[0].jsonPrimitive.content, a[1].jsonPrimitive.int, words, a[4].jsonPrimitive.int, a[5].jsonArray.map { it.jsonPrimitive.int },
                    lead = flags and LEAD != 0, example = flags and EXAMPLE != 0,
                )
            }
        }
}
