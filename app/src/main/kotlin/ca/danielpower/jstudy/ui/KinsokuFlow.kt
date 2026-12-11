package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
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
 * goes above the quote, which is still set as speech, a character in, as in the reader (#1184, #1752).
 */
@Composable
internal fun KinsokuFlow(modifier: Modifier = Modifier, quoteSize: TextUnit = TextUnit.Unspecified, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        place(flow(measurables, placeables, constraints, quoteSize), placeables, constraints)
    }
}

/**
 * A [KinsokuFlow] whose children are told which line each is on: [content] is composed once with null and broken
 * into lines, then again with those [FlowLines] and drawn on them, so a word can be set for its own line as the story
 * reader sets one ([ca.danielpower.jstudy.core.RubyFit.line], #1511). Its children must come out the same in both,
 * and no wider the second time.
 */
@Composable
internal fun KinsokuLines(modifier: Modifier = Modifier, quoteSize: TextUnit = TextUnit.Unspecified, content: @Composable (FlowLines?) -> Unit) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val measurables = subcompose(MEASURE) { content(null) }
        val measured = measurables.map { it.measure(loose) }
        val flow = flow(measurables, measured, constraints, quoteSize)
        val widths = measured.drop(if (flow.spoken) 1 else 0).map { it.width }
        place(flow, subcompose(DRAW) { content(FlowLines(flow.lines, widths, if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE)) }.map { it.measure(loose) }, constraints)
    }
}

private const val MEASURE = "measure"
private const val DRAW = "draw"

/**
 * Which line each child of a [KinsokuLines] is on: [lines] of the quote's children, a speaker's name not counted,
 * the [widths] they were broken on and the [column] they were broken for.
 */
internal class FlowLines(val lines: List<IntRange>, val widths: List<Int>, val column: Int) {
    /** The line child [i] of the quote is on. */
    fun of(i: Int): IntRange? = lines.firstOrNull { i in it }

    /** How wide children [from] to [to] are, both counted. */
    fun width(from: Int, to: Int): Float = (from..to).sumOf { widths.getOrElse(it) { 0 } }.toFloat()

    /** The room left at the end of [line]. A spoken line's indent isn't counted, as lessons' Japanese is never spoken among English. */
    fun left(line: IntRange): Float = (column - width(line.first, line.last)).coerceAtLeast(0f)

    override fun equals(other: Any?) = other is FlowLines && other.lines == lines && other.widths == widths && other.column == column
    override fun hashCode() = (31 * lines.hashCode() + widths.hashCode()) * 31 + column
}

private class Flow(val lines: List<IntRange>, val spoken: Boolean, val above: Boolean, val column: Int, val em: Int, val level: Boolean = false)

/** Where the flow's children break into lines, from their [placeables]' widths and the text [measurables] say they show. */
private fun MeasureScope.flow(measurables: List<Measurable>, placeables: List<Placeable>, constraints: Constraints, quoteSize: TextUnit): Flow {
    val spoken = quoteSize.isSpecified && placeables.isNotEmpty()
    val column = if (spoken) placeables.first().width else 0
    val em = if (spoken) quoteSize.roundToPx() else 0
    val first = if (spoken) 1 else 0
    val words = placeables.drop(first).mapIndexed { i, p -> FlowWord((measurables[first + i].parentData as? FlowText)?.text.orEmpty(), p.width.toFloat()) }
    val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
    val apart = spoken && words.isNotEmpty() && Speech.nameAbove(column.toFloat(), maxWidth)
    if (apart) {
        val set = HorizontalText.spoken(words, maxWidth, column.toFloat(), em.toFloat())
        return Flow(if (set.above) set.lines.drop(1) else set.lines, spoken, set.above, column, em, set.level)
    }
    val lines = if (words.isEmpty()) emptyList() else HorizontalText.scriptLines(words, maxWidth, column.toFloat(), em.toFloat())
    return Flow(lines, spoken, above = false, column, em)
}

/** The [placeables] laid out on [flow]'s lines, the first the speaker's name when it's spoken. */
private fun MeasureScope.place(flow: Flow, placeables: List<Placeable>, constraints: Constraints): MeasureResult {
    val name = if (flow.spoken) placeables.first() else null
    val column = name?.width ?: 0
    val above = flow.above
    val lines = flow.lines
    val quote = placeables.drop(if (flow.spoken) 1 else 0)
    // Where the quote starts: under a long name, a character in, else on the name's own line; its wrapped lines a character further.
    val top = if (above) name!!.height else 0
    fun indent(n: Int) = if (!flow.spoken) 0 else (if (above) flow.em else column) + if (n == 0 || flow.level) 0 else flow.em
    // A hung 」 is drawn past the edge, without widening the layout.
    val widest = maxOf(lines.mapIndexed { n, line -> indent(n) + line.sumOf { quote[it].width } }.maxOrNull() ?: column, if (above) column else 0)
    val width = widest.coerceIn(constraints.minWidth, constraints.maxWidth)
    val heights = lines.mapIndexed { n, line -> maxOf(line.maxOf { quote[it].height }, if (n == 0 && !above) name?.height ?: 0 else 0) }
    val height = maxOf(constraints.minHeight, if (lines.isEmpty()) name?.height ?: 0 else top + heights.sum())
    return layout(width, height) {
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

/** Tells [KinsokuFlow] the text this child shows, so it knows where a line may break. */
internal fun Modifier.flowText(text: String): Modifier = this then FlowText(text)

private class FlowText(val text: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = this@FlowText
}
