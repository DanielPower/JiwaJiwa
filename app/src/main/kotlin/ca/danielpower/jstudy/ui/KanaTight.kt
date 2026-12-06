package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/** Small kana (ァ ィ ゥ ェ ォ ッ ャ ュ ョ and their hiragana). */
private const val SMALL = "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮ"

/** How far a small kana is pulled toward the kana before it. */
internal val SMALL_KANA_PULL = (-0.6).em

/**
 * Zen Kaku Gothic New draws a small kana centred in a full-width box, so ファ shows a wide gap
 * between フ and ァ. Pulling the kana before it in by a fraction of an em closes the gap to an
 * ordinary one. Text without a small kana after another kana comes back unchanged.
 */
internal fun tightKana(text: String): AnnotatedString = buildAnnotatedString {
    text.forEachIndexed { i, c ->
        val next = text.getOrNull(i + 1)
        if (next != null && next in SMALL && c !in SMALL) withStyle(SpanStyle(letterSpacing = SMALL_KANA_PULL)) { append(c) } else append(c)
    }
}
