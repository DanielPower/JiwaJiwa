package ca.danielpower.jstudy.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.WordKind

/**
 * What a screen reader says for a story's words (#674): one stop a word, said
 * once by its reading rather than its furigana and then its kanji, with
 * "New word" or "New grammar" as its state. Punctuation and spaces aren't
 * stops of their own; they're said with the word before them, or the word
 * after where none comes before (an opening 「).
 */
internal object WordSpeech {
    /** Whether a word is a stop of its own: anything but punctuation and spaces. */
    fun isStop(word: ReadingWord) = word.kind != WordKind.PUNCTUATION && word.surface.isNotBlank()

    /**
     * What word [i] of [words] is read as, in Japanese, or null where it's
     * said with a word beside it. A line with no stop at all is read whole by
     * its first word, so it's never skipped.
     */
    fun label(words: List<ReadingWord>, i: Int): AnnotatedString? {
        val word = words.getOrNull(i) ?: return null
        val first = words.indexOfFirst(::isStop)
        // A stop takes the punctuation after it, and the line's first stop the punctuation before it too.
        // A line with no stop is read whole by its first word.
        val owns = if (first == -1) i == 0 else isStop(word)
        if (!owns) return null
        val start = if (first == -1 || i == first) 0 else i
        val end = (i + 1 until words.size).firstOrNull { isStop(words[it]) } ?: words.size
        val text = buildString {
            for (k in start until end) append(if (isStop(words[k])) said(words[k]) else words[k].surface.trim())
        }
        return AnnotatedString(text.ifEmpty { word.surface }, SpanStyle(localeList = JAPANESE))
    }

    /** A word's reading: its kana, the reading of its kanji, and a particle は or へ as わ or え, so a voice says it right. */
    fun said(word: ReadingWord): String = buildString {
        var at = 0
        for (part in word.ruby) {
            if (part.ruby != null) append(part.ruby)
            else part.base.forEachIndexed { k, c ->
                append(if (at + k in word.particles) PARTICLE_SOUNDS[c] ?: c else c)
            }
            at += part.base.length
        }
    }.ifEmpty { word.surface }

    /** What's new about a word, as its colour shows: vermilion for a new word, indigo for the chapter's grammar. */
    fun state(newWord: Boolean, newGrammar: Boolean): String? = listOfNotNull(
        "New word".takeIf { newWord },
        (if (newWord) "new grammar" else "New grammar").takeIf { newGrammar },
    ).joinToString(", ").ifEmpty { null }

    const val LOOK_UP = "Look up"
    const val SHOW_ENGLISH = "Show English"

    /** Marks Japanese in a label so a screen reader can read it in a Japanese voice. */
    val JAPANESE = LocaleList("ja")
    private val PARTICLE_SOUNDS = mapOf('は' to 'わ', 'へ' to 'え')
}

/**
 * A story word as a screen reader has it: [label] (from [WordSpeech.label])
 * with its [state], a tap to look it up where there's something to show and a
 * hold for its sentence's English. A null label takes it out of the reading
 * order: it's said with the word beside it. Put it before the word's gestures,
 * which it replaces for screen readers.
 */
internal fun Modifier.wordSpeech(label: AnnotatedString?, state: String?, tappable: Boolean, onTap: () -> Unit, onHold: () -> Unit): Modifier =
    if (label == null) clearAndSetSemantics {}
    else clearAndSetSemantics {
        text = label
        state?.let { stateDescription = it }
        if (tappable) onClick(WordSpeech.LOOK_UP) { onTap(); true }
        onLongClick(WordSpeech.SHOW_ENGLISH) { onHold(); true }
    }
