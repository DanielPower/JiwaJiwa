package ca.danielpower.jstudy.core

/**
 * Whether a stage line says what a line beside it says (#2194), for the story check's warning: a stage line is for
 * what the Japanese can't show yet, so one the line's English repeats may not be needed.
 *
 * The heuristic, kept simple as it only warns: both are cut to their content words (lowercase letters, a few
 * endings trimmed so "arrives" and "arrived" meet, and common words such as "the", "is" or "to" left out), and the
 * stage line echoes the line when it has at least [MIN_WORDS] of them and [SHARE] or more are in the line's English.
 * "Yuki points at the ticket machine." beside "There's the ticket machine." shares two of three, short of it, as the
 * pointing is what the stage line adds.
 */
object StageEcho {
    /** The fewest content words a stage line needs to be compared: one shared word is no echo. */
    const val MIN_WORDS = 2

    /** The share of a stage line's content words the line's English must have. */
    const val SHARE = 0.75

    fun echoes(stage: String, english: String): Boolean {
        val own = words(stage)
        if (own.size < MIN_WORDS) return false
        val theirs = words(english)
        return own.count { it in theirs } >= own.size * SHARE
    }

    /** [text]'s content words, each with a common ending trimmed. */
    fun words(text: String): Set<String> =
        Regex("[a-z]+(?:'[a-z]+)?").findAll(text.lowercase().replace('’', '\'')).map { it.value.substringBefore('\'') }
            .filter { it.length > 1 && it !in STOP }
            .map(::stem)
            .toSet()

    /** [word] with "s", "ed" or "ing" off it, and then a final "e", so "arrives", "arrived" and "arriving" all meet. */
    private fun stem(word: String): String {
        val cut = listOf("ing", "ed", "s").firstOrNull { word.endsWith(it) && word.length - it.length >= 3 }?.let { word.dropLast(it.length) } ?: word
        return if (cut.length > 3 && cut.endsWith('e')) cut.dropLast(1) else cut
    }

    private val STOP = setOf(
        "the", "an", "and", "or", "but", "so", "to", "of", "in", "on", "at", "by", "for", "with", "from", "up", "down", "out",
        "into", "onto", "over", "off", "is", "are", "was", "were", "be", "been", "am", "it", "its", "this", "that", "these",
        "those", "there", "here", "he", "she", "they", "we", "you", "me", "him", "her", "them", "us", "my", "his", "their",
        "our", "your", "not", "no", "do", "does", "did", "has", "have", "had", "will", "just", "then", "now", "too", "very",
        "what", "who", "how", "as", "if", "all", "some", "one",
    )
}
