package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import ca.danielpower.jstudy.core.GrammarPoint
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.WordKind
import kotlinx.coroutines.delay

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
    fun said(word: ReadingWord): String = word.said()

    /**
     * A speaker's label as a screen reader says it: each word by its reading, as the line's words are,
     * so 店の人 is みせのひと beside a line read in kana, not its kanji (#858).
     */
    fun name(label: List<ReadingWord>): String = label.joinToString("") { said(it) }

    /** What's new about a word, as its colour shows: vermilion for a new word, indigo for the chapter's grammar. */
    fun state(newWord: Boolean, newGrammar: Boolean): String? = listOfNotNull(
        "New word".takeIf { newWord },
        (if (newWord) "new grammar" else "New grammar").takeIf { newGrammar },
    ).joinToString(", ").ifEmpty { null }

    /** A grammar point's button in the word pane: its [grammarName] (#675). */
    fun grammarLink(point: GrammarPoint): AnnotatedString = grammarName(point.pattern, point.meaning)

    /**
     * A grammar pattern as it's said: its Japanese as written, without the ～ a
     * voice would read out as a symbol, then its English.
     */
    fun grammarName(pattern: String, meaning: String): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(localeList = JAPANESE)) { append(pattern.replace("～", "")) }
        append(", $meaning")
    }

    /**
     * What the pane says when a word opens in it, since it's above the story,
     * away from a screen reader's focus (#675): the word's reading, then the
     * meaning the pane shows first, or a grammar point's pattern and English
     * for a particle or ending.
     */
    fun opened(word: ReadingWord, meaning: String?): AnnotatedString {
        val point = word.grammar.firstOrNull()?.point?.takeIf { word.kind == WordKind.GRAMMAR }
        if (point != null) return grammarLink(point)
        return buildAnnotatedString {
            withStyle(SpanStyle(localeList = JAPANESE)) { append(said(word)) }
            meaning?.let { append(", $it") }
        }
    }

    /** What the pane says when a note's marker opens it: all of it, so it needn't be found first (#1150). */
    fun note(notes: List<List<LessonPiece>>, runs: List<List<ReadingWord>>): AnnotatedString = buildAnnotatedString {
        append("Note: ")
        notes.forEachIndexed { i, pieces ->
            if (i > 0) append(" ")
            append(spokenNote(pieces, runs))
        }
    }

    const val LOOK_UP = "Look up"
    const val SHOW_ENGLISH = "Show English"
    const val WHO_SPEAKS = "Who's speaking"
    const val OPEN_GRAMMAR = "Open explanation"

    /** Marks Japanese in a label so a screen reader can read it in a Japanese voice. */
    val JAPANESE = LocaleList("ja")

    /**
     * [text] with each run of kana or kanji marked [JAPANESE], so a screen reader says
     * those in a Japanese voice and the English around them in the phone's own: a kana
     * lesson's "in かお (kao), face", or a kana answer.
     */
    fun marked(text: AnnotatedString): AnnotatedString {
        val runs = JAPANESE_RUN.findAll(text.text).toList()
        if (runs.isEmpty()) return text
        return buildAnnotatedString {
            append(text)
            for (run in runs) addStyle(SpanStyle(localeList = JAPANESE), run.range.first, run.range.last + 1)
        }
    }

    fun marked(text: String): AnnotatedString = marked(AnnotatedString(text))

    /**
     * A line of English with Japanese in it as a screen reader should say it: its Japanese marked,
     * and without the ～ a voice reads out as a symbol, as [grammarName] says a pattern (#1793):
     * Home's "～た (past), then Landed?" is said "た (past), then Landed?", た in a Japanese voice.
     */
    fun spoken(written: String): AnnotatedString = marked(written.replace("～", ""))

    // Kana, kanji and 々, and the word joiner a line puts between kana to keep a word whole.
    private val JAPANESE_RUN = Regex("[\u3005\u3041-\u30ff\u4e00-\u9fff][\u2060\u3005\u3041-\u30ff\u4e00-\u9fff]*")
}

/**
 * A story word as a screen reader has it: [label] (from [WordSpeech.label])
 * with its [state], a tap to look it up where there's something to show and a
 * hold for its sentence's English. A null label takes it out of the reading
 * order: it's said with the word beside it. Put it before the word's gestures,
 * which it replaces for screen readers.
 */
internal fun Modifier.wordSpeech(
    label: AnnotatedString?,
    state: String?,
    tappable: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
    /** Whether the line's speaker isn't named on screen, so the hold that names them is offered by that too. */
    unnamed: Boolean = false,
): Modifier =
    if (label == null) clearAndSetSemantics {}
    else clearAndSetSemantics {
        text = label
        state?.let { stateDescription = it }
        if (tappable) onClick(WordSpeech.LOOK_UP) { onTap(); true }
        onLongClick(WordSpeech.SHOW_ENGLISH) { onHold(); true }
        if (unnamed) customActions = listOf(CustomAccessibilityAction(WordSpeech.WHO_SPEAKS) { onHold(); true })
    }

/**
 * What the reader's pane says as it changes (#675, #1150): [opened], such as
 * [WordSpeech.opened] or [WordSpeech.note], as a polite live region, so a screen
 * reader whose focus is down in the story hears what a double tap opened.
 * Nothing while the pane has nothing open.
 */
internal fun Modifier.paneSpeech(opened: AnnotatedString?): Modifier = semantics {
    if (opened != null) {
        liveRegion = LiveRegionMode.Polite
        text = opened
    }
}

/**
 * [opened] for [paneSpeech], cleared for a moment whenever [token] (what's
 * open, by place) changes, so a screen reader hears each one: a live region
 * only speaks when its text changes, and the next of 人、人、人 reads the same.
 * Cleared again once it's had time to be heard, so it isn't left as a stop
 * that repeats the card or the whole note (#1150).
 */
@Composable
internal fun announced(token: Any?, opened: AnnotatedString?): AnnotatedString? {
    var shown by remember { mutableStateOf<AnnotatedString?>(null) }
    LaunchedEffect(token, opened) {
        shown = null
        if (opened != null) {
            // Longer than Compose takes to pass a change on to accessibility (100 ms), so the gap is seen.
            delay(ANNOUNCE_GAP_MS)
            shown = opened
            delay(ANNOUNCE_HOLD_MS)
            shown = null
        }
    }
    return shown
}

internal const val ANNOUNCE_GAP_MS = 200L
internal const val ANNOUNCE_HOLD_MS = 1000L
