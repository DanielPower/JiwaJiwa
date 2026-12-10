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

    /** A first gloss longer than this, without its notes, is a description, not a meaning to remember. */
    const val LONG_CHARS = 30

    /**
     * About two lines of a card's question: a first gloss whose notes take it past this keeps the
     * gloss and drops the notes, as 幼稚園's "(in Japan, non-compulsory education from age 3 until
     * primary school)" would bury "kindergarten" (#1567).
     */
    const val NOTED_CHARS = 60

    /**
     * [glosses] (one sense's) without bracketed notes, and only as many as fit
     * in [BRIEF_CHARS] joined by "; ", at most three and always the first:
     * "to come; to approach; to arrive" for 来る's "to come (spatially or
     * temporally)", "to approach", "to arrive".
     *
     * With [keepNotes], for an English → Japanese card's question, the notes
     * stay (and count toward the length): there the English is all the learner
     * has, and a note is often what tells two words apart, いる's "to be (of
     * animate objects)" from ある's, 寝る's "to sleep (lying down)" from 眠る's.
     *
     * A first gloss over [LONG_CHARS] without its notes gives way to the sense's shortest, alone:
     * ライブハウス is "live music club", not "shop, bar, etc. where live jazz, … is performed" (#609).
     * Only the gloss is measured, not its notes (#1567): 来る is "to come (spatially or temporally)",
     * not the shortest, "to arrive", which is 着く's, and 消す "to turn off (a light, TV, heater, etc.)".
     * A note that would take the question past [NOTED_CHARS] goes, leaving the gloss.
     */
    fun brief(glosses: List<String>, keepNotes: Boolean = false): String {
        val kept = glosses.map { if (keepNotes) it.trim() else plain(it) }.filter { it.isNotEmpty() }.distinct()
        if (kept.isEmpty()) return ""
        val first = plain(kept.first())
        if (first.length > LONG_CHARS) return kept.minBy { it.length }
        var out = if (kept.first().length > NOTED_CHARS) first else kept.first()
        for (g in kept.drop(1).take(BRIEF_GLOSSES - 1)) {
            if (out.length + 2 + g.length > BRIEF_CHARS) break
            out += "; $g"
        }
        return out
    }

    /**
     * [gloss] without anything in brackets, nested ones too, so "dog (Canis
     * (lupus) familiaris)" is "dog"; one that's all brackets, "(something)",
     * stays as it is.
     *
     * A note that turns the gloss negative stays (#882): あまり's "(not) much"
     * read "much" without it. That's [negations] and [negativeUse], and nothing
     * else, since a wider rule changes too many meanings (#767).
     */
    fun plain(gloss: String): String {
        // Kept notes become placeholders the stripping can't see, unless a note around them goes.
        val kept = mutableListOf<String>()
        var short = innermost.replace(gloss) { m ->
            if (!keeps(m.groupValues[1])) m.value else "\u0000${kept.size}\u0001".also { kept += m.value }
        }
        // Innermost brackets first, until none are left.
        while (true) short = short.replace(innermost, "").takeIf { it != short } ?: break
        short = placeholder.replace(short) { kept[it.groupValues[1].toInt()] }
        return short.trim().ifEmpty { gloss.trim() }
    }

    /** Notes that are part of a negative gloss: "(not) at all", "(not even) a bit of", "(never) again". */
    private val negations = setOf("not", "not even", "never")

    /** Notes that say the gloss goes with a negative: "not in the least (with neg. verb)", "(not) either (in a negative sentence)". */
    private val negativeUse = Regex("""(with|in) (a )?neg(\.|ative)?( verb| sentence)?""")

    private fun keeps(note: String): Boolean {
        val n = note.trim().lowercase()
        return n in negations || negativeUse.matches(n)
    }

    /**
     * Which of [glosses] (one sense's) a chapter's gloss pin names ([StorySenses]): the one
     * that is [pin] as the dictionary writes it, notes and all, or without its notes
     * ([plain]). Null when none is: a pin can't reword the dictionary.
     */
    fun pinned(glosses: List<String>, pin: String): Int? =
        glosses.indexOfFirst { it.trim() == pin || plain(it) == pin }.takeIf { it >= 0 }

    private val innermost = Regex("""\s*\(([^()]*)\)""")
    private val placeholder = Regex("\u0000(\\d+)\u0001")
}
