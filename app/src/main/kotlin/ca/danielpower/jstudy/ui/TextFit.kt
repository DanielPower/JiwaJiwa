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
 * any two kana, which at large text splits です in two. Spaces still break.
 */
internal fun wholeWords(text: String): String {
    if (text.none(::isKana)) return text
    return buildString {
        var afterKana = false
        for (c in text) {
            val kana = isKana(c)
            if (kana && afterKana) append('\u2060')
            append(c)
            afterKana = kana
        }
    }
}

/** Core's Kana.isKana for one character, without making a string of it: this runs as list rows compose. */
private fun isKana(c: Char): Boolean = c in 'ぁ'..'ゖ' || c in 'ァ'..'ヺ' || c == 'ー'
