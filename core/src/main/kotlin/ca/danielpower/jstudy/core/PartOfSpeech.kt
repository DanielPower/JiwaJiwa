package ca.danielpower.jstudy.core

/** Short English labels for JMdict's part-of-speech tags, with no romanized Japanese grammar terms (#957). */
object PartOfSpeech {
    private val PLAIN = mapOf(
        "n" to "noun",
        "adj-i" to "i-adjective",
        "adj-ix" to "i-adjective",
        "adj-na" to "na-adjective",
        "adj-no" to "no-adjective",
        "adj-pn" to "pre-noun adjective",
        "adv" to "adverb",
        "int" to "interjection",
        "exp" to "expression",
        "vs" to "noun that can act as a verb",
    )

    // One lowercase word in brackets after a description: "(common)", "(keiyoushi)".
    private val BRACKETED_WORD = Regex("""\s*\([a-z]+\)""")

    /** The label for a tag [code]; [description] is JMdict's own wording, cleaned when the code has no label of its own. */
    fun plain(code: String, description: String?): String =
        PLAIN[code] ?: description?.let { BRACKETED_WORD.replace(it, "").trim() }?.ifEmpty { null } ?: code
}
