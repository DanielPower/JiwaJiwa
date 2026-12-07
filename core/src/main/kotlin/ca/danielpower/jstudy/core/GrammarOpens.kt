package ca.danielpower.jstudy.core

/** What the Grammar list says about a topic you haven't met: where its lesson will open (#893). */
object GrammarOpens {
    /** The chapter whose lesson-before-chapter brings the topic in ([StoryPath.lessonChapters]). */
    data class Where(val series: String, val chapter: Int, val single: Boolean)

    /** "Opens before The White Car, ch. 2", or "Opens when a story needs it" when no open chapter brings it in yet. */
    fun line(where: Where?): String = when {
        where == null -> "Opens when a story needs it"
        where.single -> "Opens before ${where.series}"
        else -> "Opens before ${where.series}, ch. ${where.chapter}"
    }

    /** What a screen reader says for the row: it isn't a button, so it says it's closed. */
    fun spoken(pattern: String, english: String, line: String) = "$pattern, $english. Not open yet, ${line.replaceFirstChar { it.lowercase() }}"
}

/** What the Grammar list says about a topic you've met that no chapter brought you (#1186). */
object GrammarFromLevel {
    /**
     * "From your N5 level" for a topic your reading level met: one with no day [learned] (a lesson gives it
     * one) that [readLevel] knows, or that a fill covered ([filled]) before you lowered the level. Null for
     * any other, which names the chapter you read it in.
     */
    fun line(readLevel: Int, topic: String, points: List<String>, learned: Boolean, filled: Set<String>): String? = when {
        learned -> null
        ReadLevel.knowsGrammar(readLevel, points) -> "From your N$readLevel level"
        topic in filled -> "From your level"
        else -> null
    }
}
