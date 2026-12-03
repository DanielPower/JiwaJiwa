package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Density
import ca.danielpower.jstudy.core.FlowWord
import ca.danielpower.jstudy.core.HorizontalText

/**
 * Lays its children out in lines like a FlowRow, but breaks them as the
 * story reader does ([HorizontalText.lines]), so no line starts with 。 or a
 * small kana. Each child says what it shows with [flowText]; one that doesn't
 * breaks anywhere. Children in a line sit on its bottom.
 */
@Composable
internal fun KinsokuFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val words = measurables.mapIndexed { i, m -> FlowWord((m.parentData as? FlowText)?.text.orEmpty(), placeables[i].width.toFloat()) }
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
        val lines = if (words.isEmpty()) emptyList() else HorizontalText.lines(words, maxWidth)
        val width = maxOf(constraints.minWidth, lines.maxOfOrNull { line -> line.sumOf { placeables[it].width } } ?: 0)
        val heights = lines.map { line -> line.maxOf { placeables[it].height } }
        val height = maxOf(constraints.minHeight, heights.sum())
        layout(width, height) {
            var y = 0
            lines.forEachIndexed { n, line ->
                var x = 0
                for (i in line) {
                    placeables[i].placeRelative(x, y + heights[n] - placeables[i].height)
                    x += placeables[i].width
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
