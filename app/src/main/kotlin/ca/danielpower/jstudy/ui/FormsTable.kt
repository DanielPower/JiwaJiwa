package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.FormsFit
import ca.danielpower.jstudy.core.LessonBlock
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPlace
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.data.StoryReading
import kotlin.math.roundToInt

/** How one cell of a forms table is drawn: its text's size, its readings', and the bare kana after each of its words ([RubyFit]). */
internal class FormsCell(val cell: LessonPiece.Japanese, val size: Float, val rubySize: TextUnit, val afters: List<Float>, val clears: List<Float>)

/**
 * A grammar page's forms: headings, then a row each of the form you know, the
 * new form made from it, and its English. Each column is as wide as what's in
 * it ([FormsFit]), so every row lines up and no word breaks or runs into the
 * English. On a narrow phone or at a large font size, where that would leave
 * the text tiny, the English goes under its row.
 */
@Composable
internal fun FormsTable(
    forms: LessonBlock.Forms,
    reading: StoryReading,
    family: FontFamily,
    /** The reader's reading size, which a table's readings keep unless its text has had to shrink. */
    rubySize: TextUnit,
    cell: @Composable (FormsCell) -> Unit,
) {
    val density = LocalDensity.current
    // Large English beside small Japanese reads badly, so at large text it goes under the row if that frees much room.
    val stackGain = if (largeText()) STACK_GAIN_LARGE else Float.POSITIVE_INFINITY
    val measurer = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val heading = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    val english = MaterialTheme.typography.bodySmall
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        val width = constraints.maxWidth
        val plan = remember(forms, reading, family, rubySize, density, width, base, heading, english) {
            fun measure(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false).size.width
            fun longestWord(text: String, style: TextStyle) = text.split(' ').maxOf { measure(it, style) }
            val columns = { size: Float ->
                forms.head.mapIndexed { n, title ->
                    val head = longestWord(title.uppercase(), tableHeading(heading, size))
                    val cells = forms.rows.maxOfOrNull { row ->
                        row.cells.getOrNull(n)?.let { reading.cellWidth(it, size, tableRuby(size, rubySize), family, with(density) { size.sp.toPx() }) { text, s -> measure(text, base.merge(s)) } } ?: 0
                    } ?: 0
                    // A couple of pixels spare, so rounding never wraps a word that just fits.
                    (maxOf(head, cells) + SPARE).toFloat()
                }
            }
            with(density) {
                FormsFit.plan(
                    width = width.toFloat(),
                    gap = CELL_GAP.toPx(),
                    englishLeast = maxOf(ENGLISH_LEAST.toPx(), forms.rows.maxOf { longestWord(it.english, english) }.toFloat()),
                    englishLine = forms.rows.maxOf { measure(it.english, english) } + SPARE.toFloat(),
                    minSize = FORMS_LEAST,
                    // In dp: at a large font size, fewer sp are as easy to read.
                    minBeside = BESIDE_LEAST.toPx() / 1.sp.toPx(),
                    maxSize = FORMS_SIZE,
                    stackGain = stackGain,
                    columns = columns,
                )
            }
        }
        val ruby = tableRuby(plan.size, rubySize)
        val columns = with(density) { plan.columns.map { it.toDp() } }
        val englishWidth = with(density) { plan.english.toDp() }
        Column(verticalArrangement = Arrangement.spacedBy(if (plan.stacked) 12.dp else 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                forms.head.forEachIndexed { n, h ->
                    Text(h.uppercase(), style = tableHeading(heading, plan.size), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(columns[n]))
                }
            }
            for (row in forms.rows) {
                @Composable
                fun English(modifier: Modifier) = Text(row.english, style = english, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                        row.cells.forEachIndexed { n, c ->
                            val (afters, clears, lead) = remember(reading, c, plan.size, family, density, base) {
                                val measure = { text: String, s: TextStyle -> measurer.measure(text, base.merge(s), softWrap = false).size.width }
                                val em = with(density) { plan.size.sp.toPx() }
                                Triple(reading.afters(c, plan.size, family, measure), reading.clears(c, plan.size, ruby, family, em, measure), reading.lead(c, plan.size, ruby, family, em, measure))
                            }
                            // The Japanese sits on one baseline across the row, whichever cells have readings over them.
                            Box(
                                Modifier
                                    .width(columns[n])
                                    .alignBy(LastBaseline)
                                    // A reading wider than the kanji a cell starts with hangs out to the left, so the kanji still line up.
                                    .offset { IntOffset(-minOf(lead, LEAD_MOST.roundToPx()), 0) },
                            ) { cell(FormsCell(c, plan.size, ruby, afters, clears)) }
                        }
                        if (!plan.stacked) English(Modifier.width(englishWidth).alignByBaseline())
                    }
                    if (plan.stacked) English(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Headings over a table whose text has shrunk far shrink with it, so a column is never narrower than a word of its heading. */
private fun tableHeading(style: TextStyle, size: Float): TextStyle {
    val shrunk = maxOf(HEADING_LEAST, size * HEADING_RATIO)
    if (shrunk >= style.fontSize.value) return style
    val by = shrunk / style.fontSize.value
    return style.copy(fontSize = style.fontSize * by, lineHeight = style.lineHeight * by, letterSpacing = style.letterSpacing * by)
}

/** Readings in a table whose text has shrunk shrink with it, so じゅんび doesn't dwarf 準備 and push its row apart. */
private fun tableRuby(size: Float, rubySize: TextUnit): TextUnit = minOf(rubySize.value, size * TABLE_RUBY_RATIO).sp

/** The width of the bare kana starting each of [cell]'s words' next one, which its last reading may overhang. */
private fun StoryReading.afters(cell: LessonPiece.Japanese, size: Float, family: FontFamily, measure: (String, TextStyle) -> Int): List<Float> {
    val words = extra.getOrNull(cell.run).orEmpty()
    return words.indices.map { if (it + 1 < words.size) after(words, it + 1, size, family, measure) else 0f }
}

/** The width of the bare kana word [i] of [words] starts with, or 0 when it starts with a kanji or romaji. */
private fun StoryReading.after(words: List<ReadingWord>, i: Int, size: Float, family: FontFamily, measure: (String, TextStyle) -> Int): Float {
    val first = pieces(words, i).firstOrNull()?.takeIf { it.ruby == null && !it.romaji } ?: return 0f
    return measure(first.base, storyText(size.sp, family)).toFloat()
}

/** How far each of a forms cell's words keeps its last reading from the next one's ([clears]). */
private fun StoryReading.clears(cell: LessonPiece.Japanese, size: Float, rubySize: TextUnit, family: FontFamily, em: Float, measure: (String, TextStyle) -> Int): List<Float> =
    clears(extra.getOrNull(cell.run).orEmpty(), size.sp, rubySize, family, em, measure)

/** How far in a forms cell's first text starts, past the room a wider reading over it takes. */
private fun StoryReading.lead(cell: LessonPiece.Japanese, size: Float, rubySize: TextUnit, family: FontFamily, em: Float, measure: (String, TextStyle) -> Int): Int {
    val words = extra.getOrNull(cell.run).orEmpty()
    if (words.isEmpty()) return 0
    if (joinsReading(words)) {
        val text = words.sumOf { measure(it.surface, storyText(size.sp, family)) }
        return maxOf(0, joinedRubyWidth(words, rubySize, family, measure) - text) / 2
    }
    return places(words, 0, size, rubySize, family, em, measure).firstOrNull()?.baseAt?.roundToInt() ?: 0
}

/** Where the pieces of word [i] of a cell's [words] sit, as StoryWord places them. */
private fun StoryReading.places(
    words: List<ReadingWord>,
    i: Int,
    size: Float,
    rubySize: TextUnit,
    family: FontFamily,
    em: Float,
    measure: (String, TextStyle) -> Int,
): List<RubyPlace> {
    val style = storyText(size.sp, family)
    val rubyStyle = storyText(rubySize, family)
    val word = words[i]
    val boxes = pieces(words, i).map { it.box(measure(it.base, style), measure(it.ruby ?: " ", rubyStyle), showsRuby(word)) }
    // An em in pixels, as StoryWord has it: the width of one full-width character.
    val after = words.getOrNull(i + 1)?.let { after(words, i + 1, size, family, measure) } ?: 0f
    return RubyFit.places(boxes, measure("あ", style).toFloat(), after, clear = clears(words, size.sp, rubySize, family, em, measure)[i])
}

/** How wide a forms cell is drawn, in pixels, as [LessonPage] draws it: written out, joined under one reading, or a word at a time. */
private fun StoryReading.cellWidth(
    cell: LessonPiece.Japanese,
    size: Float,
    rubySize: TextUnit,
    family: FontFamily,
    em: Float,
    measure: (String, TextStyle) -> Int,
): Int {
    val style = storyText(size.sp, family)
    val rubyStyle = storyText(rubySize, family)
    val words = extra.getOrNull(cell.run).orEmpty()
    if (words.isEmpty()) {
        val pieces = romajiPieces(cell.text, unreadKana) ?: return measure(cell.text, style)
        return pieces.sumOf { maxOf(measure(it.base, style), measure(it.ruby ?: " ", rubyStyle)) }
    }
    if (joinsReading(words)) {
        val text = words.sumOf { measure(it.surface, style) }
        // A hidden reading still holds its room here ([JoinedWords]).
        return maxOf(text, joinedRubyWidth(words, rubySize, family, measure))
    }
    return words.indices.sumOf { i -> places(words, i, size, rubySize, family, em, measure).sumOf { it.width.roundToInt() } }
}

/** How wide the one reading over joined words is ([JoinedWords]). */
private fun joinedRubyWidth(words: List<ReadingWord>, rubySize: TextUnit, family: FontFamily, measure: (String, TextStyle) -> Int): Int =
    measure(words.joinToString("") { w -> w.ruby.joinToString("") { it.ruby.orEmpty() } }, storyText(rubySize, family))

/** Japanese in a grammar page's forms table, in sp: at most, and at the very least. */
private const val FORMS_SIZE = 20f
private const val FORMS_LEAST = 5.5f

/** A table's Japanese smaller than this beside the English moves the English under its row. */
private val BESIDE_LEAST = 13.dp

/** At large text, how many times bigger the Japanese must get under the English's row to move the English there. */
private const val STACK_GAIN_LARGE = 1.3f

/** A shrunken table's headings against its text, and the smallest they get, in sp. */
private const val HEADING_RATIO = 1.3f
private const val HEADING_LEAST = 7f

/** The narrowest the English goes beside the Japanese, unless it's all shorter. */
private val ENGLISH_LEAST = 80.dp

/** The space between the columns of a forms table, so neighbouring words never touch. */
private val CELL_GAP = 10.dp

/** The furthest a cell's leading reading hangs into the space before it. */
private val LEAD_MOST = 8.dp

/** A table reading's size against its text, where the reader's is bigger than that. */
private const val TABLE_RUBY_RATIO = 0.65f

private const val SPARE = 2
