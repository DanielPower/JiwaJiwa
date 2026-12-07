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
 * and a kanji page's rows show [row]; a kana lesson's example, for a word not met yet, shows [unmet].
 * A screen that showed a meaning any other way could miss a pin.
 */
class StoryGloss(
    /** Each sense's glosses, in the dictionary's order. */
    val senses: List<List<String>>,
    pinnedSense: Int? = null,
    /** The gloss a chapter pins in the story's sense, as it pins it, or a verb pair's card English; null for none. */
    val pin: String? = null,
    /** Who says the word, for a pronoun ([SenseNotes]): 俺 is "I; me (male, casual)". */
    val note: SenseNotes.Note? = null,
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
        pin ?: shownNote?.text ?: sense?.let { Gloss.brief(senses[it], keepNotes) }.orEmpty()

    /** A pronoun's [note] when [brief] shows it: a card's back puts it on a quiet line under the meaning. */
    val shownNote: SenseNotes.Note? get() = note?.takeIf { pin == null && it.sense == sense }

    /** What [brief] cuts short: the pinned gloss alone, else the story's sense. A tighter place cuts it itself ([KanaPreview.meaning]). */
    fun toBrief(): List<String> = pin?.let(::listOf) ?: sense?.let(senses::get).orEmpty()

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
     */
    fun paneGlosses(index: Int): List<String> {
        val all = glosses(index)
        val n = note?.takeIf { it.sense == index && all.take(it.glosses.size) == it.glosses } ?: return all
        return listOf(n.text) + all.drop(n.glosses.size)
    }

    /**
     * The reader pane's senses, at most [limit], the story's first: each with its number on the word's
     * page (from 0), or null for none, and its index. A story sense that isn't the first leads with no
     * number, since a leading "2." reads as a missing 1; a single sense has no number.
     */
    fun pane(limit: Int = 3): List<Pair<Int?, Int>> {
        val lead = sense?.takeIf { it != 0 }
        val order = listOfNotNull(lead) + senses.indices.filter { it != lead }
        return order.take(limit).map { i -> (if (senses.size < 2 || i == lead) null else i) to i }
    }

    /**
     * What the pane puts before one of its sense lines ([pane]), given the line's [number] there and how
     * many [lines] it shows: the word page's number; [PaneMark.Here] for the sense this use means when
     * it isn't the first (a chapter's pin, a repair's or a line's), so it reads as the meaning in this
     * sentence, not a heading over a list that starts at 1 (#1035); or nothing for a word's only sense.
     */
    sealed interface PaneMark {
        data class Number(val number: Int) : PaneMark
        data object Here : PaneMark
        data object None : PaneMark
    }

    companion object {
        fun paneMark(number: Int?, lines: Int): PaneMark = when {
            number != null -> PaneMark.Number(number)
            lines > 1 -> PaneMark.Here
            else -> PaneMark.None
        }
    }

    /**
     * A row in the Dictionary or on a kanji page: the meaning it leads with, and the first sense after it,
     * quieter, when that's another one (#363). Before a chapter you've read has the word ([met] false), the
     * dictionary's first sense as it is; after, the story's sense, its pinned gloss first.
     */
    fun row(met: Boolean): Pair<String, String?> {
        val first = senses.firstOrNull().orEmpty().joinToString("; ")
        val story = sense ?: return first to null
        if (!met || (story == 0 && (pinAt ?: 0) == 0)) return first to null
        return glosses(story).joinToString("; ") to first.takeIf { story != 0 }
    }

    /**
     * The word's core meaning, for a learner who hasn't met it yet: the dictionary's first gloss, not the
     * stories' pins, which say what one line needed (そんな is "such", not "no way!"). A kana lesson's
     * example word says it, without notes (Lesson Planner, #808).
     */
    fun unmet(): String? = senses.firstOrNull()?.firstOrNull()
}
