package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.data.FuriganaSegment

/**
 * A word with its reading set above each kanji run. The reading row always
 * takes up its space, so showing or hiding it doesn't move the word.
 * A screen reader gets it as one word: its reading, or while that's hidden,
 * its spelling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FuriganaText(
    segments: List<FuriganaSegment>,
    showFurigana: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 44.sp,
    /**
     * A quieter ending after the word: a card's (する) ([WordSuffix]). Beside the word's last segment, on its
     * baseline, while the two fit the line; else under the whole word, so the word never splits for it.
     */
    suffix: WordSuffix? = null,
    /**
     * Romaji drawn over each of [segments] in its reading's place, or null for none: a card's front, over
     * the kana not practised yet (#1172). The segments keep their kana reading, for a screen reader and
     * for a kanji's reading hidden behind a tap.
     */
    romaji: List<String?>? = null,
) {
    val rubySize = fontSize * RUBY_SCALE
    val spoken = furiganaSpoken(segments, showFurigana, suffix)
    val drawn = segments.mapIndexed { i, seg -> seg.base to drawnOver(seg, romaji?.getOrNull(i), showFurigana) }
    if (suffix == null) {
        FuriganaWord(segments, romaji, showFurigana, fontSize, null, modifier.japaneseSpeech(spoken, drawn))
        return
    }
    // Measured only for a word with an ending: whether the two fit the line decides where the ending goes.
    BoxWithConstraints(modifier.japaneseSpeech(spoken, drawn), contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val bold = TextStyle(fontSize = fontSize, fontFamily = Gothic, fontWeight = FontWeight.Bold)
        val ruby = TextStyle(fontSize = rubySize, fontFamily = Gothic)
        // Each segment is as wide as its kanji or its furigana, whichever is wider.
        val word = segments.withIndex().sumOf { (i, seg) ->
            maxOf(measurer.measure(seg.base, bold).size.width, (romaji?.getOrNull(i) ?: seg.ruby)?.let { measurer.measure(it, ruby).size.width } ?: 0)
        }
        val tail = measurer.measure(suffix.shown, TextStyle(fontSize = fontSize * WordSuffix.SCALE, fontFamily = Gothic)).size.width
        if (word + tail <= constraints.maxWidth) {
            FuriganaWord(segments, romaji, showFurigana, fontSize, suffix)
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FuriganaWord(segments, romaji, showFurigana, fontSize, null)
            SuffixText(suffix, fontSize)
        }
    }
}

/** The word's segments, each with its furigana above; [suffix] beside the last one, on its baseline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FuriganaWord(segments: List<FuriganaSegment>, romaji: List<String?>?, showFurigana: Boolean, fontSize: TextUnit, suffix: WordSuffix?, modifier: Modifier = Modifier) {
    val rubySize = fontSize * RUBY_SCALE
    // Flowed, so a word too long for its line at large text carries on below instead of being cut off.
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.Center) {
        for ((i, segment) in segments.withIndex()) {
            // Romaji over kana you haven't practised always shows; over a kanji it's its reading, shown or hidden with it.
            val sound = romaji?.getOrNull(i)
            val over = sound ?: segment.ruby
            val shows = drawnOver(segment, sound, showFurigana) != null
            val column: @Composable (Modifier) -> Unit = { m ->
                Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = over ?: " ",
                        fontSize = rubySize,
                        // In em: from Android 14 a large sp line height ends up shorter than its text.
                        lineHeight = 1.15.em,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        fontFamily = Gothic,
                        // Romaji is read, not glanced at like furigana, so it's full strength, as in the reader.
                        color = if (sound != null) LocalContentColor.current else LocalContentColor.current.softened(0.8f),
                        // Hidden furigana is still there for layout.
                        modifier = if (shows) Modifier else Modifier.alpha(0f),
                    )
                    Text(
                        text = segment.base,
                        fontSize = fontSize,
                        fontFamily = Gothic,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 1.2.em,
                        softWrap = false,
                    )
                }
            }
            // The ending sits on the kanji's baseline, outside the column, so the furigana stays centred over the kanji.
            if (suffix != null && i == segments.lastIndex) Row(Modifier.align(Alignment.Bottom)) {
                column(Modifier.alignBy(LastBaseline))
                SuffixText(suffix, fontSize, Modifier.alignBy(LastBaseline))
            } else column(Modifier.align(Alignment.Bottom))
        }
    }
}

/**
 * An ending drawn after a word, quieter than it: a card's (する) after a noun met as a verb (#808).
 * [shown] is drawn; a screen reader says [spoken], without the brackets.
 */
data class WordSuffix(val shown: String, val spoken: String) {
    companion object {
        /** About 0.6 of the word: clearly its own ending, not a reading (furigana is 0.36). */
        const val SCALE = 0.6f
        val SURU = WordSuffix("(する)", "する")
    }
}

/** The ending, at [WordSuffix.SCALE] of the word's [fontSize], in normal weight and softened ink. */
@Composable
internal fun SuffixText(suffix: WordSuffix, fontSize: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text = suffix.shown,
        fontSize = fontSize * WordSuffix.SCALE,
        fontFamily = Gothic,
        color = LocalContentColor.current.softened(0.7f),
        softWrap = false,
        modifier = modifier,
    )
}

/** What a screen reader says for a furigana word: its reading while furigana shows, else its spelling, then the ending's spoken form. */
internal fun furiganaSpoken(segments: List<FuriganaSegment>, showFurigana: Boolean, suffix: WordSuffix? = null): String =
    segments.joinToString("") { if (showFurigana) it.ruby ?: it.base else it.base } + suffix?.spoken.orEmpty()

/** Has a screen reader say [spoken] in a Japanese voice, in place of whatever's drawn inside; [drawn] is [DrawnRuby]. */
internal fun Modifier.japaneseSpeech(spoken: String, drawn: List<Pair<String, String?>>? = null): Modifier =
    clearAndSetSemantics {
        text = AnnotatedString(spoken, SpanStyle(localeList = WordSpeech.JAPANESE))
        if (drawn != null) set(DrawnRuby, drawn)
    }

/**
 * What a [FuriganaText] draws, for tests and the scenario tester: each piece and the reading over it, null where
 * none shows (痛 to いた, い to null). A screen reader gets only the word's reading while it shows, so it can't tell
 * a kanji card with furigana from a kana one (#2021). TalkBack doesn't read it.
 */
val DrawnRuby = SemanticsPropertyKey<List<Pair<String, String?>>>("DrawnRuby")

/** The reading drawn over [segment]: romaji over kana not practised ([sound]) always, else its furigana while shown. */
private fun drawnOver(segment: FuriganaSegment, sound: String?, showFurigana: Boolean): String? =
    (sound ?: segment.ruby)?.takeIf { showFurigana || (sound != null && segment.ruby == null) }

/** Furigana size, as a share of the word's size. */
const val RUBY_SCALE = 0.36f
