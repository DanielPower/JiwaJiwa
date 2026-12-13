package ca.danielpower.jstudy.core

/** Short English labels for JMdict's part-of-speech tags, with no romanized Japanese grammar terms (#957). */
object PartOfSpeech {
    private val PLAIN = mapOf(
        "n" to "noun",
        "adj-i" to "i-adjective",
        "adj-ix" to "i-adjective",
        "adj-na" to "na-adjective",
        "adj-no" to "noun that can take の",
        "adj-pn" to "pre-noun adjective",
        "adv" to "adverb",
        "int" to "interjection",
        "exp" to "expression",
        "vs" to "noun that can act as a verb",
        "vs-i" to "する verb",
        "vs-s" to "する verb",
        "vz" to "する verb",
        "vk" to "irregular verb",
        "vi" to "intransitive verb",
        "vt" to "transitive verb",
        "v5r-i" to "verb (irregular)",
        // くださる, なさる, いらっしゃる, ござる: their ます form and command are their own (ください).
        "v5aru" to "verb (irregular)",
    )

    // One lowercase word in brackets after a description: "(common)", "(keiyoushi)".
    private val BRACKETED_WORD = Regex("""\s*\([a-z]+\)""")

    // Ichidan and Godan verbs, named by a verb that changes the same way, as the lessons show them (#1981):
    // 飲む is regular in every form (the lessons call 行く the odd one), and 帰る and 知る change like it.
    private fun verbClass(code: String): String? = when {
        code == "v1" || code == "v1-s" -> "verb (like 食べる)"
        code.startsWith("v5") -> "verb (like 飲む)"
        else -> null
    }

    /** The label for a tag [code]; [description] is JMdict's own wording, cleaned when the code has no label of its own. */
    fun plain(code: String, description: String?): String =
        PLAIN[code] ?: verbClass(code) ?: description?.let { BRACKETED_WORD.replace(it, "").trim() }?.ifEmpty { null } ?: code
}
