package ca.danielpower.jstudy.core

/**
 * Every meaning a screen shows for a word, worked out in one place (#808) from its
 * senses' glosses and the stories' two pins: the sense a chapter means
 * ([pinnedSense], stories/senses.json; うまい is "delicious", not "skillful") and,
 * where that sense's brief would mislead, the one gloss a chapter pins in it
 * ([pin], stories/glosses.json, #768), or the English a transitive or intransitive verb's cards
 * show to tell it from its partner (tools/stories/pairs.json, #544: 起こす is "to wake (someone) up",
 * not 起きる's "to wake up"). Cards and a chapter's end page show [brief];
 * the word's page and the reader's pane list senses with [glosses]; the Dictionary's
 * and a kanji page's rows show [row].
 * A screen that showed a meaning any other way could miss a pin.
 *
 * Every one of them but the word's page shows a sense as [Gloss.tidy] leaves it (#1785): no Latin names, and
 * no long definition after a plain gloss. The word's page ([glosses]) keeps the dictionary's text whole.
 */
class StoryGloss(
    /** Each sense's glosses, in the dictionary's order. */
    val senses: List<List<String>>,
    pinnedSense: Int? = null,
    /** The gloss a chapter pins in the story's sense, as it pins it, or a verb pair's card English; null for none. */
    val pin: String? = null,
    /** Who says the word, for a pronoun ([SenseNotes]): 俺 is "I; me (male, casual)". */
    val note: SenseNotes.Note? = null,
    /** The word's kana, so [Gloss.tidy] keeps the definition after a gloss that is only its name in romaji. */
    val reading: String? = null,
    /** Each sense's dictionary info, in [senses]' order, for the pane's [Gloss.negativeInfo]; empty for none. */
    val infos: List<String?> = emptyList(),
    /** Wordings for senses a line pins, not the card's ([SenseNotes.otherSenses]): 出る of a voice. */
    val others: List<SenseNotes.Note> = emptyList(),
) {
    /** The sense the stories teach, from 0: the pinned one, else the first. Null only for a word with no senses. */
    val sense: Int? = pinnedSense?.takeIf { it in senses.indices } ?: 0.takeIf { senses.isNotEmpty() }

    /** Where [pin] is in the story's sense; null without one, or for a pin the sense doesn't have. */
    private val pinAt: Int? = pin?.let { p -> sense?.let { Gloss.pinned(senses[it], p) } }

    /**
     * What a card or a chapter's end page shows: the pinned gloss as pinned, else the story's
     * sense cut short ([Gloss.brief]), with its notes as an English → Japanese card's question,
     * or, for a pronoun's sense, its [note] in their place.
     */
    fun brief(keepNotes: Boolean = false): String =
        pin?.let(::shown) ?: shownNote?.text ?: sense?.let { Gloss.brief(Gloss.tidy(senses[it], reading), keepNotes) }.orEmpty()

    /** A pronoun's [note] when [brief] shows it: a card's back puts it on a quiet line under the meaning. */
    val shownNote: SenseNotes.Note? get() = (listOfNotNull(note) + others).firstOrNull { pin == null && it.sense == sense }

    /** What [brief] cuts short: the pinned gloss alone, else the story's sense. */
    fun toBrief(): List<String> = pin?.let { listOf(shown(it)) } ?: sense?.let { Gloss.tidy(senses[it], reading) }.orEmpty()

    /** A pinned gloss as a screen shows it: the dictionary's, so without a Latin name ([Gloss.withoutLatin]). */
    private fun shown(pin: String): String = Gloss.withoutLatin(pin).ifEmpty { pin }

    /**
     * Sense [index]'s glosses as the word's page and the reader's pane list them: whole, with the
     * pinned gloss first in its own sense, as the dictionary writes it, so they lead where the card does.
     */
    fun glosses(index: Int): List<String> {
        val all = senses.getOrNull(index).orEmpty()
        val at = pinAt?.takeIf { index == sense } ?: return all
        return listOf(all[at]) + all.filterIndexed { i, _ -> i != at }
    }

    /**
     * Sense [index]'s glosses as the reader's pane lists them: as [glosses], with a pronoun's [note] in place of
     * the glosses it stands for, "I; me (male, casual)", where the word's page has the sense's own note.
     * A pinned gloss that leads in their place (a chapter pinning 私's "me") leaves the note out, as the card does.
     * The note is matched against the dictionary's glosses; what the pane shows is [Gloss.tidy]'s.
     */
    fun paneGlosses(index: Int): List<String> = withNegative(Gloss.tidy(noted(index), reading), index)

    /**
     * [glosses] with a note after the last when sense [index]'s info says it goes with a negative (#1959): いつも's
     * second sense reads "never (with a negative verb)", not a bare "never" a beginner takes as what いつも means.
     * Not where every gloss already says it's negative ([Gloss.saysNegative]): 全然's "(not) at all".
     */
    private fun withNegative(glosses: List<String>, index: Int): List<String> {
        val note = Gloss.negativeInfo(infos.getOrNull(index)) ?: return glosses
        if (glosses.isEmpty() || glosses.all(Gloss::saysNegative)) return glosses
        return glosses.dropLast(1) + "${glosses.last()} ($note)"
    }

    private fun noted(index: Int): List<String> {
        val all = glosses(index)
        val n = (listOfNotNull(note) + others).firstOrNull { it.sense == index && all.take(it.glosses.size) == it.glosses } ?: return all
        // A plain wording with no note (#1656) keeps every other gloss after it, unless it [replaces] them, as a
        // note's own wording does; neither repeats what its first line already says (帰る's "to go home").
        val said = (n.shown.split("; ") + listOfNotNull(n.note)).map(::same).toSet()
        val rest = if (n.replaces) all.drop(n.glosses.size) else all
        return listOf(n.text) + rest.filter { same(it) !in said && spelledOut(it) !in said }
    }

    /** A gloss as words to compare: "a walk" says what "walk" does (散歩する, #1983), as "the" did. */
    private fun same(gloss: String) = bare(Gloss.plain(gloss).lowercase())

    /** A gloss with its brackets read as words: 上手's "good (at)" says what its "good at" does (#1970). */
    private fun spelledOut(gloss: String) = bare(gloss.replace("(", "").replace(")", "").lowercase())

    private fun bare(gloss: String): String {
        val noThe = gloss.removePrefix("the ")
        // "a few" and "a little" say something "few" and "little" don't (some, not hardly any), so they keep their "a".
        val article = Regex("^an? (?!(few|little)\\b)").find(noThe)?.value.orEmpty()
        return noThe.removePrefix(article).trim()
    }

    /**
     * The reader pane's senses, at most [limit], the story's first: each with its number on the word's
     * page (from 0), or null for none, and its index. A story sense that isn't the first leads with no
     * number, since a leading "2." reads as a missing 1; a single sense has no number. A note's sense
     * shown [SenseNotes.Note.alone] is the only one, unnumbered (申す, #1168), a chapter's gloss pin in it or not (犬's
     * "dog", #2118); the word's page has the rest.
     */
    fun pane(limit: Int = 3): List<Pair<Int?, Int>> {
        (listOfNotNull(note) + others).firstOrNull { it.alone && it.sense == sense }?.let { return listOf(null to it.sense) }
        val lead = sense?.takeIf { it != 0 }
        val order = listOfNotNull(lead) + senses.indices.filter { it != lead }
        return order.take(limit).map { i -> (if (senses.size < 2 || i == lead) null else i) to i }
    }

    /**
     * The reader pane's lines, at most [limit]: each with its number on the word's page (from 0), or null
     * for none, and the glosses it shows ([pane], [paneGlosses]). A line's own pin ([alone]: a sentence
     * pinning its word to one gloss, the cat's 足 "paw") leads with that gloss alone, unnumbered, as the
     * meaning in this sentence ([PaneMark.Here], #1025), not its whole sense ("paw; foot; arm (of an
     * octopus, squid, etc.)"). Its sense follows whole with its number, then the others, so the pin is
     * always seen in its sense (できる's "to be finished" over 5, not 1 and 2); a word's only sense isn't
     * numbered. Without a pinned gloss, or not [alone] (a chapter's pin, a repair's), it's [pane]. A lesson's
     * word may pin English of its own, which no sense has ([alone] too: お願いする, "to ask (a favor)", #1442).
     */
    fun paneLines(limit: Int = 3, alone: Boolean = false): List<Pair<Int?, List<String>>> {
        val story = sense ?: return emptyList()
        val own = pin?.takeIf { alone }?.let { p -> shown(pinAt?.let { senses[story][it] } ?: p) }
            ?: return pane(limit).map { (number, i) -> number to paneGlosses(i) }
        val plain = StoryGloss(senses, note = note, reading = reading, infos = infos, others = others)
        val order = listOf(story) + senses.indices.filter { it != story }
        return listOf(null to listOf(own)) + order.take(limit - 1).map { i -> i.takeIf { senses.size > 1 } to plain.paneGlosses(i) }
    }

    /**
     * What the pane puts before one of its sense lines ([pane]), given the line's [number] there and how
     * many [lines] it shows: the word page's number; [PaneMark.Here] for the sense this use means when
     * it isn't the first (a chapter's pin, a repair's or a line's), so it reads as the meaning in this
     * sentence, not a heading over a list that starts at 1 (#1035); or nothing for a word's only sense,
     * and for any unnumbered line but the [first] (a one-sense word's sense under a line's "Here: paw").
     */
    sealed interface PaneMark {
        data class Number(val number: Int) : PaneMark
        data object Here : PaneMark
        data object None : PaneMark
    }

    companion object {
        fun paneMark(number: Int?, lines: Int, first: Boolean = true): PaneMark = when {
            number != null -> PaneMark.Number(number)
            lines > 1 && first -> PaneMark.Here
            else -> PaneMark.None
        }
    }

    /**
     * A row in the Dictionary or on a kanji page: the meaning it leads with, and the first sense after it,
     * quieter, when that's another one (#363). Before a chapter you've read has the word ([met] false), the
     * dictionary's first sense; after, the story's sense, its pinned gloss first; either as [Gloss.tidy] leaves it.
     */
    fun row(met: Boolean): Pair<String, String?> {
        val first = senses.firstOrNull()?.let { Gloss.tidy(it, reading) }.orEmpty().joinToString("; ")
        val story = sense ?: return first to null
        if (!met || (story == 0 && (pinAt ?: 0) == 0)) return first to null
        return Gloss.tidy(glosses(story), reading).joinToString("; ") to first.takeIf { story != 0 }
    }
}
