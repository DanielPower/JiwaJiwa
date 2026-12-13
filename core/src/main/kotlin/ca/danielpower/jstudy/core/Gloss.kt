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

    /**
     * What the reader's pane says after a sense's glosses when its dictionary [info] says the sense goes with a negative
     * ([negativeUse]), in plain words TalkBack reads right: "with a negative verb", else "with a negative sentence"; null
     * for none (#1959). いつも's "never" is "with neg. verb" there, and a bare "never" reads as what いつも means.
     */
    fun negativeInfo(info: String?): String? {
        val parts = info?.split(";")?.map { it.trim().lowercase() }?.filter { negativeUse.matches(it) }.orEmpty()
        if (parts.isEmpty()) return null
        return if (parts.any { "verb" in it }) "with a negative verb" else "with a negative sentence"
    }

    /**
     * Whether [gloss] already says it's negative, so [negativeInfo]'s note would say it twice: a bracketed "(not)",
     * "(none)", "(cannot)" and the like ("(not) at all", "absolutely (not)"), one that says so ("(with neg. verb)"),
     * or "not …" or "no …" ("no longer"). A bare "never" doesn't: いつも's needs the note (#1959).
     */
    fun saysNegative(gloss: String): Boolean =
        negativeNote.containsMatchIn(gloss) || innermost.findAll(gloss).any { keeps(it.groupValues[1]) } ||
            gloss.trim().lowercase().let { it.startsWith("not ") || it.startsWith("no ") }

    private val negativeNote = Regex("""\((not|never|none|nothing|nobody|cannot|no)\b[^)]*\)""", RegexOption.IGNORE_CASE)

    private fun keeps(note: String): Boolean {
        val n = note.trim().lowercase()
        return n in negations || negativeUse.matches(n)
    }

    /**
     * One sense's [glosses] as a learner sees them, everywhere but the word's page, which keeps the
     * dictionary's text whole (#1785). Two things a beginner meeting cat or watermelon gains nothing from go:
     *
     * 1. A bracketed note that holds a Latin name ([latinName]): "cat (esp. the domestic cat, Felis catus)"
     *    is "cat", "sea bream (esp. Pagrus major)" "sea bream". A gloss that was nothing but one goes too.
     * 2. A long definition ([longDefinition]) after a plain gloss in the same sense: 飴 is "rice-sugar", without
     *    "sugar made from the starch of rice, potatoes, etc.", and ほう "oh; ho", without "exclamation of
     *    surprise, admiration, etc.".
     *
     * Three exceptions keep what a learner needs (Lesson Planner, #1785):
     * - A definition stays when every gloss before it is only the word's own name in romaji ([reading], the
     *   word's kana): 焼酎 is "shochu; Japanese spirit distilled from sweet potatoes, rice, etc.", ラムネ "ramune;
     *   type of lemon soda sold in a Codd-neck bottle", 先生 "sensei; title or form of address for a teacher, …".
     *   A one-word name that holds the reading counts too, so compounds keep theirs: 鞠 (まり) "kemari", 渋 (しぶ)
     *   "kakishibu", 握り (にぎり) "nigirizushi". (すし is just "sushi" by its own [SenseNotes] entry, as everyone
     *   knows the word.)
     * - A gloss ending "etc." is long only past 40 characters ([ETC_CHARS]): 白紙's "lack of prior opinion,
     *   positions, etc." is a second meaning, not a definition.
     * - A verb's meaning, a gloss opening "to ", is never long: 机に向かう keeps "to set to work on revision,
     *   homework, etc.", 募る "to solicit help, participation, etc.".
     * - A gloss that is only "et al." goes: it's Latin a learner can't use, and the gloss before it says it
     *   (ほか's "the rest; et al.", #1970).
     *
     * A sense is never left empty: one whose every gloss would go keeps them as the dictionary writes them.
     * Pins still match the dictionary's own glosses ([pinned]); this is only for showing them.
     */
    fun tidy(glosses: List<String>, reading: String? = null): List<String> {
        val named = glosses.map(::withoutLatin).filter { it.isNotEmpty() && it != "et al." }
        val name = reading?.let { sameName(Romaji.of(it)) }
        val kept = named.filterIndexed { i, g ->
            !longDefinition(g) || named.take(i).all { longDefinition(it) || (name != null && isName(plain(it), name)) }
        }
        return kept.ifEmpty { glosses.map { it.trim() } }
    }

    /**
     * Whether [gloss] is the word's own name, [name] its reading as [sameName] has it: the same, or one word holding
     * it, when the reading is long enough (4 letters) not to turn up in other words by chance ("kemari" holds まり's
     * "mari"). A name changed by the compound's sound (葉蘭 はらん's "baran") isn't caught: guessing those would
     * match unrelated words too.
     */
    private fun isName(gloss: String, name: String): Boolean {
        val g = sameName(gloss)
        return g == name || (name.length >= 4 && ' ' !in gloss.trim() && name in g)
    }

    /** A gloss ending "etc." past this is a definition, not a short list of uses (#1785). */
    const val ETC_CHARS = 40

    /** [text] lowercased, letters only, long vowels as one: "shouchuu", "shōchū" and "shochu" are the same name. */
    private fun sameName(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).filter { it in 'a'..'z' }.replace("ou", "o").replace(Regex("([aeiou])\\1+"), "\$1")

    /**
     * [gloss] without the Latin names in its bracketed notes ([latinName]), each with the lead-in naming its one
     * species ("esp. the fringed pink,"), and the rest of the note kept in its brackets (UX, #1785):
     * "daikon (variety of large white Oriental radish, Raphanus sativus var. longipinnatus)" is "daikon
     * (variety of large white Oriental radish)", "pink (any flower of genus Dianthus, esp. the fringed pink,
     * Dianthus superbus)" "pink (any flower of genus Dianthus)", so a homograph still says what it is. A note
     * with nothing else goes, brackets and all: "dog (Canis (lupus) familiaris)" is "dog", "cat (esp. the
     * domestic cat, Felis catus)" "cat". Other notes stay whole, "(Edo period)" as much as "(of animate
     * objects)". Empty for a gloss that was all Latin name.
     */
    fun withoutLatin(gloss: String): String {
        val out = StringBuilder()
        var depth = 0
        var open = 0
        for ((i, c) in gloss.withIndex()) {
            when {
                c == '(' -> { if (depth == 0) open = i; depth++ }
                c == ')' && depth > 0 -> {
                    depth--
                    if (depth == 0) {
                        val inner = gloss.substring(open + 1, i)
                        if (!latinName(inner)) out.append('(').append(inner).append(')')
                        else withoutLatinParts(inner).takeIf { it.isNotEmpty() }?.let { out.append('(').append(it).append(')') }
                    }
                }
                depth == 0 -> out.append(c)
            }
        }
        if (depth > 0) out.append(gloss, open, gloss.length)
        return out.toString().replace(spaces, " ").replace(" ,", ",").replace(" ;", ";").trim()
    }

    /**
     * Whether a bracketed [note] (its text, without the brackets) gives a Latin name: one of its parts, split
     * at commas and semicolons, is a genus and a species and nothing else ("Felis catus", "Canis (lupus)
     * familiaris", "Brassica rapa var. akana"), or a genus's "spp.", after at most a lead-in like "esp. the"
     * or "e.g.". To tell a genus from an English place or people ("Edo period", "Kansai specialty",
     * "Korean script"), the genus has a Latin ending (-us, -a, -um, -is, -o, …, never -n, -ese or -ist) and so
     * does the species, which isn't one of [notSpecies], English words seen after a Latin-looking name in the
     * dictionary ("Kyoto townhouses", "Shinto shrine"). A few genera fall outside it (Pan, Alligator).
     */
    fun latinName(note: String): Boolean = parts(note).any { latinPart(it.second) }

    private fun latinPart(part: String): Boolean {
        val m = binomial.matchEntire(leadIn.replaceFirst(part.trim(), "")) ?: return false
        val (genus, species, sub) = m.destructured
        if (species == "sp." || species == "spp.") return genus.contains(genusEnding) || genus.endsWith("idae")
        return genus.contains(genusEnding) && listOf(species, sub).filter { it.isNotEmpty() }.all { it.contains(speciesEnding) && it !in notSpecies }
    }

    /**
     * A note's text without its Latin parts, nor a part just before one that opens with a lead-in ("esp. the
     * red-crowned crane" before "Grus japonensis"): the rest joined as the note had it. Empty when that's all.
     */
    private fun withoutLatinParts(note: String): String {
        val all = parts(note)
        val kept = all.filterIndexed { i, (_, part) ->
            !latinPart(part) && !(namesOne.containsMatchIn(part.trim()) && all.getOrNull(i + 1)?.let { latinPart(it.second) } == true)
        }
        return kept.withIndex().joinToString("") { (i, p) -> if (i == 0) p.second.trim() else "${p.first} ${p.second.trim()}" }
    }

    /**
     * Whether [gloss] is a long, encyclopedic definition rather than a meaning to remember, measured without
     * its notes: over [LONG_CHARS] and opening "range of", "any of", "type of" and the like ("type of traditional
     * Japanese handheld fan"), or over [ETC_CHARS] and ending "etc." ("sugar made from the starch of rice,
     * potatoes, etc."). A verb's meaning ("to …") and a list of what a counter or suffix counts ("counter for
     * helmets, masks, etc.") are never long.
     */
    fun longDefinition(gloss: String): Boolean {
        val p = plain(gloss)
        if (p.length <= LONG_CHARS || p.startsWith("to ") || usesList.containsMatchIn(p)) return false
        return encyclopedic.containsMatchIn(p) || (p.length > ETC_CHARS && p.endsWith("etc."))
    }

    /**
     * [note] split at its top-level commas and semicolons, so "(Canis (lupus) familiaris)" stays one part: each
     * part with the mark before it (a comma for the first).
     */
    private fun parts(note: String): List<Pair<Char, String>> {
        val out = mutableListOf<Pair<Char, String>>()
        var depth = 0
        var from = 0
        var mark = ','
        for ((i, c) in note.withIndex()) {
            if (c == '(') depth++ else if (c == ')') depth--
            else if (depth == 0 && (c == ',' || c == ';')) { out += mark to note.substring(from, i); from = i + 1; mark = c }
        }
        return out + (mark to note.substring(from))
    }

    /** A lead-in naming one species of the gloss's kind: "esp. the fringed pink", "e.g. the …". */
    private val namesOne = Regex("""^(?:esp|e\.g|incl|usu)\. """)

    private val leadIn = Regex("""^(?:(?:esp|e\.g|incl|i\.e|usu|prob|poss)\.|was|formerly|or|and)?\s*(?:the |a |an )?""")
    private val binomial = Regex("""([A-Z][a-z]{2,}) (?:\([a-z]+\) )?([a-z]{3,}|spp?\.)(?: (?:(?:var|ssp|subsp|f|cv)\. )?([a-z]{3,}))?(?: etc\.)?""")
    private val genusEnding = Regex("(?:us|a|um|is|es|ex|ix|ax|yx|ys|ps|os|er|o|on|x|i)$")
    private val speciesEnding = Regex("(?:us|um|a|is|ae|i|es|ens|ans|ex|ix|ax|ys|ps|or|on|x|e|o)$")

    /** English words the dictionary puts after a name that looks Latin: "(Okinawa prefecture)", "(Meiji era)". */
    private val notSpecies = setOf(
        "area", "asthma", "console", "constitution", "dice", "disease", "era", "exercise", "eye", "galette",
        "game", "games", "lion", "machine", "massage", "meditation", "page", "palace", "pike", "prefecture",
        "prefectures", "sea", "series", "shogunate", "shrine", "studio", "style", "temple", "testicle",
        "townhouses", "tree",
    )

    private val encyclopedic =
        Regex("""^(?:an? |the )?(?:range|any|any kind|general term|generic term|kind|type|sort|variety|class|group|family|genus)s? (?:of|for)\b""", RegexOption.IGNORE_CASE)
    private val usesList = Regex("""^(?:counter|suffix|prefix) (?:for|of|used)\b""", RegexOption.IGNORE_CASE)
    private val spaces = Regex("""\s{2,}""")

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
