package ca.danielpower.jstudy.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density

/**
 * A chart of many small days or bars, tapped as one: a tap anywhere on it goes
 * to [onTap], which picks the nearest, and a screen reader gets [summary] in
 * place of an unlabelled item for each (#678).
 */
internal fun Modifier.chart(summary: String, onTap: Density.(Offset, width: Int) -> Unit): Modifier =
    pointerInput(onTap) { detectTapGestures { onTap(it, size.width) } }
        .clearAndSetSemantics { contentDescription = summary }

/** Which of [count] cells, [pitch] apart with [gap] between them, is nearest to [at]. */
internal fun nearestCell(at: Float, pitch: Float, gap: Float, count: Int): Int =
    ((at + gap / 2) / pitch).toInt().coerceIn(0, count - 1)

/**
 * The index of the day nearest ([x], [y]) in a grid of [days] days filled a
 * column of seven at a time, so the last column may stop short.
 */
internal fun nearestDay(x: Float, y: Float, pitch: Float, gap: Float, days: Int): Int {
    val weeks = (days + 6) / 7
    val week = nearestCell(x, pitch, gap, weeks)
    val row = nearestCell(y, pitch, gap, 7)
    val day = week * 7 + row
    if (day < days) return day
    // Below the last day: that day, or the one beside the tap in the week before, whichever is closer.
    val size = pitch - gap
    fun distance(i: Int): Float {
        val dx = x - (i / 7 * pitch + size / 2)
        val dy = y - (i % 7 * pitch + size / 2)
        return dx * dx + dy * dy
    }
    return listOf(days - 1, day - 7).filter { it >= 0 }.minBy(::distance)
}
