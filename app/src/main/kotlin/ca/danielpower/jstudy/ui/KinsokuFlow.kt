package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import ca.danielpower.jstudy.core.FlowWord
import ca.danielpower.jstudy.core.HorizontalText
import ca.danielpower.jstudy.core.Speech

/**
 * Lays its children out in lines like a FlowRow, but breaks them as the
 * story reader does ([HorizontalText.lines]), so no line starts with 。 or a
 * small kana. Each child says what it shows with [flowText]; one that doesn't
 * breaks anywhere. Children in a line sit on its bottom.
 *
 * Given a [quoteSize], it's a line of dialogue set as the reader sets one
 * ([HorizontalText.scriptLines]): the first child is the speaker's name, and
 * the quote after it, in text that size, wraps a character in from where it
 * started rather than under the name. A name [Speech.nameAbove] sets apart
 * has the quote under it instead, as in the reader (#1184).
 */
@Composable
internal fun KinsokuFlow(modifier: Modifier = Modifier, quoteSize: TextUnit = TextUnit.Unspecified, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val spoken = quoteSize.isSpecified && placeables.isNotEmpty()
        val name = if (spoken) placeables.first() else null
        val column = name?.width ?: 0
        val em = if (spoken) quoteSize.roundToPx() else 0
        val first = if (spoken) 1 else 0
        val quote = placeables.drop(first)
        val words = quote.mapIndexed { i, p -> FlowWord((measurables[first + i].parentData as? FlowText)?.text.orEmpty(), p.width.toFloat()) }
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
        val above = spoken && Speech.nameAbove(column.toFloat(), maxWidth)
        val lines = when {
            words.isEmpty() -> emptyList()
            above -> HorizontalText.spoken(words, maxWidth, column.toFloat(), em.toFloat()).lines.drop(1)
            else -> HorizontalText.scriptLines(words, maxWidth, column.toFloat(), em.toFloat())
        }
        // Where the quote starts: under a long name, else on the name's own line.
        val top = if (above) name!!.height else 0
        fun indent(n: Int) = if (!spoken) 0 else (if (above) 0 else column) + if (n > 0) em else 0
        // A hung 」 is drawn past the edge, without widening the layout.
        val widest = maxOf(lines.mapIndexed { n, line -> indent(n) + line.sumOf { quote[it].width } }.maxOrNull() ?: column, if (above) column else 0)
        val width = widest.coerceIn(constraints.minWidth, constraints.maxWidth)
        val heights = lines.mapIndexed { n, line -> maxOf(line.maxOf { quote[it].height }, if (n == 0 && !above) name?.height ?: 0 else 0) }
        val height = maxOf(constraints.minHeight, if (lines.isEmpty()) name?.height ?: 0 else top + heights.sum())
        layout(width, height) {
            name?.placeRelative(0, if (above) 0 else (heights.firstOrNull() ?: name.height) - name.height)
            var y = top
            lines.forEachIndexed { n, line ->
                var x = indent(n)
                for (i in line) {
                    quote[i].placeRelative(x, y + heights[n] - quote[i].height)
                    x += quote[i].width
                }
                y += heights[n]
            }
        }
    }
}

/** Tells [KinsokuFlow] the text this child shows, so it knows where a line may break. */
internal fun Modifier.flowText(text: String): Modifier = this then FlowText(text)

private class FlowText(val text: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = this@FlowText
}
