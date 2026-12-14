package ca.danielpower.jstudy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord

/*
 * A text message in the reader (#2117, Daniel's pick of the mockups' variant B): a named line in 『』 is drawn on a
 * light paper tint, with a small phone outline after its sender's name. Neither moves a word or takes a tap: the
 * tint is drawn behind the words, and the mark sits after the name on its row, or under it in vertical text ([Speech.MESSAGE_MARK_DOWN]).
 */

/** The tint behind a text message's lines: the theme's paper variant, a little see-through, as in the mockup. */
@Composable
internal fun messageTint(): Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = MESSAGE_TINT_ALPHA)

internal const val MESSAGE_TINT_ALPHA = 0.8f

/** How far the tint reaches past a line's first and last word, or a column's top and foot. */
internal val MESSAGE_TINT_OUTSET = 6.dp
internal val MESSAGE_TINT_CORNER = 4.dp

/** The tint starts this share of the way down a line's furigana, so it doesn't crowd the line above. */
internal const val MESSAGE_TINT_TOP = 0.15f

/** How far a line's tint runs past its foot: just over the gap to the message's next line, a little more after its last. */
internal val MESSAGE_TINT_JOIN = 1.dp
internal val MESSAGE_TINT_FOOT = 4.dp

/** In vertical text, how far a column's tint reaches past its top and foot. */
internal val MESSAGE_TINT_VERTICAL = 4.dp

/** In vertical text, the space between the name's last character and the phone under it. */
internal val MESSAGE_MARK_GAP = 4.dp

/**
 * The tint behind a horizontal line of a message: from [top] down its whole height and [below] further, and
 * [MESSAGE_TINT_OUTSET] past each end, so the lines of one message read as one block.
 */
internal fun Modifier.messageTint(color: Color, top: Float, below: Dp): Modifier = drawBehind {
    val out = MESSAGE_TINT_OUTSET.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(-out, top),
        size = Size(size.width + 2 * out, size.height - top + below.toPx()),
        cornerRadius = CornerRadius(MESSAGE_TINT_CORNER.toPx()),
    )
}

/**
 * The phone outline after a text message's sender's name, [height] tall, in the name's [color]. It's decoration:
 * a screen reader hears "Text message from" with the name instead ([WordSpeech.messageFrom]), so it has no
 * semantics of its own.
 */
@Composable
internal fun PhoneMark(color: Color, height: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(height * PHONE_ASPECT, height)) {
        // The mockup's 12 × 18 phone: a rounded body and a short line for its button.
        val sx = size.width / 12f
        val sy = size.height / 18f
        val stroke = 1.4f * sx
        drawRoundRect(color, Offset(1f * sx, 1f * sy), Size(10f * sx, 16f * sy), CornerRadius(2f * sx), style = Stroke(stroke))
        drawLine(color, Offset(4.5f * sx, 14f * sy), Offset(7.5f * sx, 14f * sy), strokeWidth = stroke, cap = StrokeCap.Butt)
    }
}

/** The phone's width against its height. */
internal const val PHONE_ASPECT = 12f / 18f

/** The phone's height against the name's size. */
internal const val PHONE_HEIGHT = 0.95f

/** What a screen reader says for a text message's name: "Text message from" and the name in a Japanese voice. */
internal fun WordSpeech.messageFrom(label: List<ReadingWord>): AnnotatedString = buildAnnotatedString {
    append("Text message from ")
    withStyle(SpanStyle(localeList = WordSpeech.JAPANESE)) { append(name(label)) }
}
