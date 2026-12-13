package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/** Small kana (ァ ィ ゥ ェ ォ ッ ャ ュ ョ and their hiragana). */
private const val SMALL = "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮ"

/** How far a small kana after another kana is pulled in, half on each side of it (#2071). */
internal val SMALL_KANA_PULL = (-0.25).em

/**
 * Zen Kaku Gothic New draws a small kana centred in a full-width box, so ファ shows a wide gap
 * between フ and ァ, and ッ in チケット one on each side. Android puts half a character's letter
 * spacing before it and half after, so a negative spacing on the small kana itself closes its box
 * in on both sides: the kana before and the kana after each sit an ordinary gap from it. (Pulling
 * the kana before in instead drew ッ against ケ and left ト a wide gap off, #2071.) Text without a
 * small kana after a kana comes back unchanged.
 */
internal fun tightKana(text: String): AnnotatedString = buildAnnotatedString {
    text.forEachIndexed { i, c ->
        if (c in SMALL && isKanaLetter(text.getOrNull(i - 1))) withStyle(SpanStyle(letterSpacing = SMALL_KANA_PULL)) { append(c) } else append(c)
    }
}

/** How far a small kana standing alone in a sentence ("small ャ ュ ョ") is pulled in on its own side, and its space on the other (#1827). */
internal val ALONE_PULL = (-0.12).em
internal val ALONE_SPACE_PULL = (-0.08).em

private fun isKanaLetter(c: Char?): Boolean = c != null && (c in 'ぁ'..'ゖ' || c in 'ァ'..'ヺ' || c == 'ー' || c == '⁠')

/**
 * The spacing a character in [text] needs so a small kana standing alone reads evenly (#1827): the font draws it
 * small in a full-width box, so "small ャ ュ ョ" had a wide gap on both sides of each one beside the letters' own.
 * The kana is pulled toward the one before it and its space before it closes up. Null for any other character.
 */
internal fun aloneSpacing(text: String, i: Int): androidx.compose.ui.unit.TextUnit? {
    val c = text[i]
    if (c in SMALL && !isKanaLetter(text.getOrNull(i - 1)) && !isKanaLetter(text.getOrNull(i + 1))) return ALONE_PULL
    if ((c == ' ' || c == '\u00a0') && text.getOrNull(i + 1)?.let { it in SMALL } == true && !isKanaLetter(text.getOrNull(i + 2))) return ALONE_SPACE_PULL
    return null
}

/**
 * [text] with each small kana standing alone kept on its line with what it's named by: "small ャ ュ ョ" and "small ッ"
 * never break inside, which left ャ at a line's end and ュ ョ at the next (#1827). Spaces elsewhere still break.
 */
internal fun keepSmallKana(text: String): String {
    if (text.none { it in SMALL }) return text
    val small = "[$SMALL]"
    return text
        .replace(Regex("(?<=[A-Za-z]) (?=$small)"), "\u00a0")
        .replace(Regex("(?<=$small) (?=$small)"), "\u00a0")
}
