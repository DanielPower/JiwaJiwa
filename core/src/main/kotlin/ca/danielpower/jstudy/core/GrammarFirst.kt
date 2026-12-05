package ca.danielpower.jstudy.core

/**
 * Where you met each grammar topic (#534): by topic id, the chapter whose lesson you read it before,
 * saved as the app's `grammar_first` value in `topic:chapter` pairs. It's what draws the topic in
 * indigo there and names it on that chapter's end page, and which chapter's line its lesson leads
 * with when you open it again. The gap can't say: it's empty once the lesson's button has marked the
 * topic seen, before the chapter opens.
 */
object GrammarFirst {
    fun parse(value: String?): Map<String, String> =
        value?.split(',').orEmpty().mapNotNull { pair ->
            val at = pair.indexOf(':').takeIf { it > 0 } ?: return@mapNotNull null
            pair.substring(0, at) to pair.substring(at + 1)
        }.toMap()

    fun format(first: Map<String, String>): String =
        first.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    /**
     * After finishing [chapter], which uses [topics]: a topic whose lesson you read before another
     * chapter you haven't finished ([read] holds those you have) moves here, so its lesson's line and
     * its indigo are always from a chapter you've actually read first. You read the lesson, backed out,
     * and met the topic here instead.
     */
    fun moved(first: Map<String, String>, chapter: String, topics: Collection<String>, read: Set<String>): Map<String, String> {
        val moving = topics.filter { t -> first[t]?.let { it != chapter && it !in read } == true }
        return if (moving.isEmpty()) first else first + moving.associateWith { chapter }
    }

    /** The topic [chapter] brought in, if its lesson was read before it. */
    fun broughtIn(first: Map<String, String>, chapter: String): String? =
        first.entries.firstOrNull { it.value == chapter }?.key
}
