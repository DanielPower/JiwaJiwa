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
