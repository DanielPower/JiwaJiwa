package ca.danielpower.jstudy.core

/**
 * Whether a line's English gives it as said or texted. A line with no speaker and no 「」 is only narration or a
 * thought (Daniel, #2104), so a bare one that reads this way has lost its speaker.
 */
object BareSpeech {
    // A quote that opens: at the start, or after a clause (I say, "…"). Not a closing mark, nor a word
    // quoted for what it means (which means "lively.").
    private val quote = Regex("""(^|[,:.!?…]\s+|—\s*)["“]""")

    // The narrator doing the saying, at the start of the line. Anywhere else it's narration ("whatever I ask"),
    // and "I think" or "I wonder" is a thought.
    private val verb = Regex("""^((And|So|Then) )?I (say|ask|reply|answer|shout|yell|call|whisper|text|tell|write back)\b""")

    // Speech given without quote marks, named after it: "Sorry, she says."
    private val after = Regex("""[,!?…—]\s+(I|[Ss]he|[Hh]e|[Tt]hey) (says?|asks?|repl(y|ies)|answers?|shouts?|yells?|calls?|whispers?|texts?|tells?|writes? back)\.?$""")

    fun reads(english: String): Boolean = english.trim().let { e -> listOf(quote, verb, after).any { it.containsMatchIn(e) } }
}
