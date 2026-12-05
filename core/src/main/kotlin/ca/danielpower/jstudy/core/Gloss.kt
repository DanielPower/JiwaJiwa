package ca.danielpower.jstudy.core

/**
 * Short forms of a dictionary sense for places where a learner needs one
 * meaning to remember, not the whole entry: a chapter's end page and a
 * review card (#608). The word's page keeps the full text.
 */
object Gloss {
    /** About as much as reads at a glance: two or three short glosses. */
    const val BRIEF_CHARS = 40
    private const val BRIEF_GLOSSES = 3

    /**
     * [glosses] (one sense's) without bracketed notes, and only as many as fit
     * in [BRIEF_CHARS] joined by "; ", at most three and always the first:
     * "to come; to approach; to arrive" for 来る's "to come (spatially or
     * temporally)", "to approach", "to arrive".
     */
    fun brief(glosses: List<String>): String {
        val plain = glosses.map(::plain).filter { it.isNotEmpty() }.distinct()
        if (plain.isEmpty()) return ""
        var out = plain.first()
        for (g in plain.drop(1).take(BRIEF_GLOSSES - 1)) {
            if (out.length + 2 + g.length > BRIEF_CHARS) break
            out += "; $g"
        }
        return out
    }

    /**
     * [gloss] without anything in brackets, nested ones too, so "dog (Canis
     * (lupus) familiaris)" is "dog"; one that's all brackets, "(something)",
     * stays as it is.
     */
    fun plain(gloss: String): String {
        var short = gloss
        // Innermost brackets first, until none are left.
        while (true) short = short.replace(innermost, "").takeIf { it != short } ?: break
        return short.trim().ifEmpty { gloss.trim() }
    }

    private val innermost = Regex("""\s*\([^()]*\)""")
}
