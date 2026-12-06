package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity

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

/** Whether a Grammar row puts its English under the pattern: when the screen is tight, or the name is long enough that a caption beside it would wrap it. */
internal fun stackGrammarRow(title: String, tight: Boolean): Boolean = tight || title.length > 10
