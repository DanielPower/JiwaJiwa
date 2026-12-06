package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.data.FuriganaSegment

/**
 * A word with its reading set above each kanji run. The reading row always
 * takes up its space, so showing or hiding it doesn't move the word.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FuriganaText(
    segments: List<FuriganaSegment>,
    showFurigana: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 44.sp,
) {
    val rubySize = fontSize * RUBY_SCALE
    // Flowed, so a word too long for its line at large text carries on below instead of being cut off.
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.Center) {
        for (segment in segments) {
            Column(Modifier.align(Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = segment.ruby ?: " ",
                    fontSize = rubySize,
                    // In em: from Android 14 a large sp line height ends up shorter than its text.
                    lineHeight = 1.15.em,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    fontFamily = Gothic,
                    color = LocalContentColor.current.copy(alpha = 0.8f),
                    // Hidden furigana is still there for layout; keep screen readers from reading it out.
                    modifier = if (showFurigana && segment.ruby != null) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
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
    }
}

/** Furigana size, as a share of the word's size. */
const val RUBY_SCALE = 0.36f
