package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.topicLabel

// How screens keep text whole at a large font size or on a narrow phone.

/** Whether text is large enough that rows with something beside their text should stack or wrap it. */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.3f

/** [largeText], or a phone narrow enough that something beside a row's text squeezes it just the same. */
@Composable
internal fun tightRows(): Boolean = largeText() || LocalConfiguration.current.screenWidthDp < 380

/**
 * [text] with its Japanese words held together: a line may otherwise break between
 * any two kana, which at large text splits です in two, and between a ～ and the
 * word it stands for. Spaces still break.
 */
internal fun wholeWords(text: String): String {
    if (text.none { isKana(it) || isTilde(it) }) return text
    return buildString {
        var prev = ' '
        for (c in text) {
            val joins = (isKana(prev) || isTilde(prev)) && (isKana(c) || isTilde(c)) || isTilde(prev) && !c.isWhitespace()
            if (joins) append('\u2060')
            append(c)
            prev = c
        }
    }
}

/**
 * [text] with every Japanese word in it held whole, kanji too (見る, 運転(する), which [wholeWords] lets break),
 * for a sentence naming words (#1637). It breaks only at spaces.
 */
internal fun wholeNames(text: String): String = text.split(' ').joinToString(" ") { word ->
    if (word.none { it >= '\u3000' }) return@joinToString word
    buildString {
        for (c in word) {
            if (isNotEmpty() && !c.isLowSurrogate()) append('\u2060')
            append(c)
        }
    }
}

/**
 * A chapter's "what's new" [line], whose end names the grammar [topic] it brings in: that name in [grammar]'s
 * indigo, the rest in the text's own colour, as vermilion is for words (#1533). A null [grammar] leaves it all plain.
 */
internal fun whatsNew(line: String, topic: GrammarTopic?, grammar: Color?): AnnotatedString = buildAnnotatedString {
    val name = topic?.let(::topicLabel)
    if (name == null || grammar == null || !line.endsWith(name)) {
        append(heldDots(wholeWords(line)))
    } else {
        append(heldDots(wholeWords(line.removeSuffix(name))))
        withStyle(SpanStyle(color = grammar)) { append(wholeWords(name)) }
    }
}

private fun isTilde(c: Char): Boolean = c == '～' || c == '〜'

/** Core's Kana.isKana for one character, without making a string of it: this runs as list rows compose. */
private fun isKana(c: Char): Boolean = c in 'ぁ'..'ゖ' || c in 'ァ'..'ヺ' || c == 'ー'

/**
 * A grammar pattern's name ("～ようになる / ～ようにする") for a line that may be
 * narrow: each form is held whole, so nothing breaks between ～ and its word
 * or inside the word, and the only place it wraps is after a "/" (the slash
 * stays on the line it ends).
 */
internal fun patternName(title: String): String =
    title.split(" / ").joinToString("\u00a0/ ") { form ->
        buildString {
            for ((i, c) in form.withIndex()) {
                if (i > 0 && c != ' ' && form[i - 1] != ' ') append('\u2060')
                append(c)
            }
        }
    }

/**
 * The pattern as the reader's empty pane names it: held whole ([patternName]), or as written where [romaji] sets
 * the line a word at a time, which keeps a word whole itself and couldn't read one with joiners in it.
 */
internal fun hintForms(forms: String, romaji: Boolean): String = if (romaji) forms else patternName(forms)

/** Whether a Grammar row puts its English under the pattern: when the screen is tight, or the name is long enough that a caption beside it would wrap it. */
internal fun stackGrammarRow(title: String, tight: Boolean): Boolean = tight || title.length > 10

/**
 * [text] with each separator "·" held to what's before it, so a wrapped line never starts with one (#1699).
 * Every line with a "·" that can wrap goes through this, or through [HeldLine], which does it too.
 */
internal fun heldDots(text: String): String = if ('·' in text) text.replace(SPACE_BEFORE_DOT, "\u00a0") else text

private val SPACE_BEFORE_DOT = Regex(" (?= *·)")

/**
 * A short line ("or read The Umbrella Thief 3", "Arrival · 4 new words") for large text: [heldDots], and a number
 * at the end, or before "first", stays with the word before it (#1132). Every count stays whole with its unit
 * ([heldCounts]), so "Keep reviewing · 29 cards" never ends a line on "29".
 */
internal fun heldLine(text: String): String = heldCounts(heldDots(text)).replace(LAST_NUMBER, "\u00a0")

private val LAST_NUMBER = Regex(" (?=\\d+(?: first)?$)")

/**
 * [text] with each count held to its unit, "About 1 minute", "3 new words", "15 kana", "29 cards": never "About"
 * or "3 new" ending a line with the rest under it (#1813, #1814). Home's times hold themselves ([aboutMinutes]).
 */
internal fun heldCounts(text: String): String = text.replace(COUNT) { it.value.replace(' ', '\u00a0') }

private val COUNT = Regex("(?:\\b[Aa]bout )?\\b\\d+ (?:new\\b(?: (?:words?|kana|chapters?)\\b)?|minutes?\\b|words?\\b(?: cards?\\b)?|cards?\\b|kana\\b|chapters?\\b)")

/**
 * [content] draws [line] with its dots held ([heldDots]), and held together by [hold] at large text, while TalkBack
 * still reads it as written.
 * It puts the modifier it's given on its text; where the line is held, [modifier] goes round it instead.
 * [properties] are set on whichever node TalkBack reads, such as a section label's heading (#1796).
 */
@Composable
internal fun HeldLine(
    line: String,
    modifier: Modifier = Modifier,
    hold: (String) -> String = ::heldLine,
    properties: (SemanticsPropertyReceiver.() -> Unit)? = null,
    content: @Composable (String, Modifier) -> Unit,
) {
    val shown = heldDots(if (largeText()) hold(line) else line)
    if (shown == line) {
        content(line, if (properties == null) modifier else modifier.semantics(properties = properties))
    } else {
        Box(modifier) { Box(Modifier.clearAndSetSemantics { text = AnnotatedString(line); properties?.invoke(this) }) { content(shown, Modifier) } }
    }
}
