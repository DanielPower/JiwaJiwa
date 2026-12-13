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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import ca.danielpower.jstudy.core.FlowWord
import ca.danielpower.jstudy.core.HorizontalText
import ca.danielpower.jstudy.core.SpokenLines
import kotlin.math.floor

/**
 * Lays its children out in lines like a FlowRow, but breaks them as the
 * story reader does ([HorizontalText.lines]), so no line starts with 。 or a
 * small kana. Each child says what it shows with [flowText]; one that doesn't
 * breaks anywhere. Children in a line sit on its bottom.
 *
 * Given a [quoteSize], it's a line of dialogue set as the reader sets one
 * ([HorizontalText.spoken]): the first child is the speaker's name, and
 * the quote after it, in text that size, wraps a character in from where it
 * started rather than under the name. Where the quote would break badly
 * beside the name, or be too narrow there, the name goes above it and the
 * quote is still set as speech, a character in, as in the reader (#1184, #1752, #1787). Its line counts only as tall
 * as the name is, so a narrow quote no longer under the name goes there (#1853).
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
 * and no wider the second time. Where it [shrinks], a word wider than a line is broken on as drawn shrunk to fit one
 * ([HorizontalText.shrink], #1346, #1787): its child draws it so, by [FlowLines.scale]. (The story reader breaks such
 * a word inside it instead, [ca.danielpower.jstudy.core.WideWords], #2022.)
 *
 * Given a [hangSize], its Japanese's size, closing marks hang past a line's end by up to a character in that size,
 * as the reader hangs them, with their ink at most [hangRoom] past its edge (a lesson card's padding), and a word
 * shrunk to fit a line leaves the 。」 after it full size, hung (#1798). A mark that would hang further shrinks the
 * rest of its line until it doesn't ([HorizontalText.keepHung]), so nothing draws past the card. Without one, marks
 * hang only as a spoken line always hung them.
 */
@Composable
internal fun KinsokuLines(
    modifier: Modifier = Modifier, quoteSize: TextUnit = TextUnit.Unspecified, shrinks: Boolean = false,
    hangSize: TextUnit = TextUnit.Unspecified, hangRoom: Dp = 0.dp, content: @Composable (FlowLines?) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val measurables = subcompose(MEASURE) { content(null) }
        val measured = measurables.map { it.measure(loose) }
        val flow = flow(measurables, measured, constraints, quoteSize, shrinks, hangSize, hangRoom)
        val widths = measured.drop(if (flow.spoken) 1 else 0).mapIndexed { i, p -> flow.scales.getOrElse(i) { 1f }.let { k -> if (k < 1f) floor(p.width * k).toInt() else p.width } }
        val column = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        place(flow, subcompose(DRAW) { content(FlowLines(flow.lines, widths, column, flow.scales)) }.map { it.measure(loose) }, constraints)
    }
}

private const val MEASURE = "measure"
private const val DRAW = "draw"

/**
 * Which line each child of a [KinsokuLines] is on: [lines] of the quote's children, a speaker's name not counted,
 * the [widths] they were broken on and the [column] they were broken for, and the [scales] each is drawn at.
 */
internal class FlowLines(val lines: List<IntRange>, val widths: List<Int>, val column: Int, val scales: List<Float> = emptyList()) {
    /** How much child [i] of the quote is drawn shrunk, 1 for most. */
    fun scale(i: Int): Float = scales.getOrElse(i) { 1f }

    /** The line child [i] of the quote is on. */
    fun of(i: Int): IntRange? = lines.firstOrNull { i in it }

    /** How wide children [from] to [to] are, both counted. */
    fun width(from: Int, to: Int): Float = (from..to).sumOf { widths.getOrElse(it) { 0 } }.toFloat()

    /** The room left at the end of [line]. A spoken line's indent isn't counted, as lessons' Japanese is never spoken among English. */
    fun left(line: IntRange): Float = (column - width(line.first, line.last)).coerceAtLeast(0f)

    override fun equals(other: Any?) = other is FlowLines && other.lines == lines && other.widths == widths && other.column == column && other.scales == scales
    override fun hashCode() = ((31 * lines.hashCode() + widths.hashCode()) * 31 + column) * 31 + scales.hashCode()
}

private class Flow(
    val lines: List<IntRange>, val spoken: Boolean, val above: Boolean, val column: Int, val em: Int, val level: Boolean = false, val scales: List<Float> = emptyList(),
    val blank: Set<Int> = emptySet(),
)

/** Where the flow's children break into lines, from their [placeables]' widths and the text [measurables] say they show. */
private fun MeasureScope.flow(
    measurables: List<Measurable>, placeables: List<Placeable>, constraints: Constraints, quoteSize: TextUnit, shrinks: Boolean = false,
    hangSize: TextUnit = TextUnit.Unspecified, hangRoom: Dp = 0.dp,
): Flow {
    val spoken = quoteSize.isSpecified && placeables.isNotEmpty()
    val column = if (spoken) placeables.first().width else 0
    val em = if (spoken) quoteSize.roundToPx() else 0
    // Narration hangs its closing marks only where it's told their size: a lesson's English never hangs them.
    val hang = if (hangSize.isSpecified) hangSize.roundToPx().toFloat() else 0f
    val margin = if (hang > 0f) hangRoom.toPx() else 0f
    val first = if (spoken) 1 else 0
    val whole = placeables.drop(first).mapIndexed { i, p -> FlowWord((measurables[first + i].parentData as? FlowText)?.text.orEmpty(), p.width.toFloat()) }
    val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else Float.MAX_VALUE
    if (whole.isEmpty()) return Flow(emptyList(), spoken, above = false, column, em)
    val scales = if (shrinks && constraints.hasBoundedWidth) {
        HorizontalText.shrink(whole, HorizontalText.wordRoom(maxWidth, column.toFloat(), em.toFloat()), hang, margin)
    } else List(whole.size) { 1f }
    val words = whole.mapIndexed { i, w -> if (scales[i] < 1f) FlowWord(w.text, floor(w.width * scales[i])) else w }
    // Spoken, it's set by the reader's own rule, so a line that would break badly beside the name (a 」 or ！ alone
    // on a line) has the name go above it, as in a story (#1787); narration is broken as the reader breaks it where its
    // marks hang, else simply into lines.
    val set = when {
        // The name's own line is only as tall as the name, less than a line of the quote, so a quote no longer under
        // it goes there rather than squeeze into a narrow column beside it, its characters counted as drawn (#1853).
        spoken -> HorizontalText.spoken(words, maxWidth, column.toFloat(), em.toFloat(), margin, nameLine(placeables), drawnChars = true)
        hang > 0f -> SpokenLines(HorizontalText.scriptLines(words, maxWidth, 0f, hang, margin), above = false)
        else -> SpokenLines(HorizontalText.lines(words, maxWidth), above = false)
    }
    val lines = if (set.above) set.lines.drop(1) else set.lines
    // A space a lesson's English starts with after its Japanese (" but said" after は) is a child of its own; where it
    // starts a wrapped line it isn't drawn, so the line starts at the margin as text's would.
    val blank = lines.drop(1).filterNot { it.isEmpty() }.map { it.first }.filter { whole[it].text.isNotEmpty() && whole[it].text.isBlank() }.toSet()
    if (hang <= 0f || !constraints.hasBoundedWidth) return Flow(lines, spoken, set.above, column, em, set.level, scales, blank)
    val starts = lines.indices.map { n -> if (!spoken) 0f else if (n == 0) set.firstStart(column.toFloat(), em.toFloat()) else set.wrapStart(column.toFloat(), em.toFloat()) }
    val kept = HorizontalText.keepHung(words, lines, starts, maxWidth, margin, scales)
    return Flow(lines, spoken, set.above, column, em, set.level, scales.mapIndexed { i, k -> k * kept[i] }, blank)
}

/** How tall a spoken flow's name (the first of [placeables]) is, as a share of its quote's tallest word, at most 1. */
private fun nameLine(placeables: List<Placeable>): Float {
    val line = placeables.drop(1).maxOfOrNull { it.height } ?: return 1f
    return if (line <= 0) 1f else (placeables.first().height.toFloat() / line).coerceAtMost(1f)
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
    fun width(i: Int) = if (i in flow.blank) 0 else quote[i].width
    val widest = maxOf(lines.mapIndexed { n, line -> indent(n) + line.sumOf { width(it) } }.maxOrNull() ?: column, if (above) column else 0)
    val width = widest.coerceIn(constraints.minWidth, constraints.maxWidth)
    val heights = lines.mapIndexed { n, line -> maxOf(line.maxOf { quote[it].height }, if (n == 0 && !above) name?.height ?: 0 else 0) }
    val height = maxOf(constraints.minHeight, if (lines.isEmpty()) name?.height ?: 0 else top + heights.sum())
    return layout(width, height) {
        name?.placeRelative(0, if (above) 0 else (heights.firstOrNull() ?: name.height) - name.height)
        var y = top
        lines.forEachIndexed { n, line ->
            var x = indent(n)
            for (i in line) {
                if (i in flow.blank) continue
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
