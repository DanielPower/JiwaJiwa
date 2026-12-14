package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.VerticalRun
import ca.danielpower.jstudy.core.VerticalSpot
import ca.danielpower.jstudy.core.VerticalText
import ca.danielpower.jstudy.data.StoryReading
import kotlin.math.ceil
import kotlin.math.roundToInt

// Compose has no vertical writing mode, so stories are set here by hand: each
// character in its own square cell, columns running top to bottom and right
// to left, furigana to the right of its kanji. The fonts' "vert" feature
// turns punctuation, brackets and ー to their vertical forms.

/**
 * A run of characters set together: a kanji run with its furigana, which
 * shouldn't break across columns, or a single character. [at] is where it
 * starts in its word, in characters. A [note] piece is the marker for
 * paragraph [p]'s note, after its words.
 */
private class Piece(val chars: List<String>, val ruby: List<String>?, val p: Int, val i: Int, val paragraphStart: Boolean, val note: Boolean = false, val at: Int = 0)

/** Vertical forms of punctuation, brackets and the long vowel mark. */
private val Vertical = TextStyle(fontFeatureSettings = "vert")

private fun String.characters(): List<String> = buildList {
    var k = 0
    while (k < length) {
        val n = Character.charCount(codePointAt(k))
        add(substring(k, k + n))
        k += n
    }
}

private fun pieces(reading: StoryReading): List<Piece> = buildList {
    reading.paragraphs.forEachIndexed { p, words ->
        var start = true
        words.forEachIndexed { i, word ->
            val showRuby = reading.showsRuby(word)
            var at = 0
            for (part in word.ruby) {
                val partStart = at
                at += part.base.length
                val chars = part.base.characters().filter { it.isNotBlank() }
                if (chars.isEmpty()) continue
                val furigana = part.ruby
                if (showRuby && furigana != null) {
                    add(Piece(chars, furigana.characters(), p, i, start, at = partStart))
                    start = false
                } else {
                    var k = partStart
                    for (c in chars) {
                        add(Piece(listOf(c), null, p, i, start, at = k))
                        k += c.length
                        start = false
                    }
                }
            }
        }
        if (p in reading.notes) add(Piece(listOf("注"), null, p, -1, paragraphStart = false, note = true))
    }
}

/**
 * A piece of a speaker's name set vertically: a kanji run with the furigana
 * it shows, which goes to its right as the text's does (#735), or one character.
 */
private class NamePart(val chars: List<String>, val ruby: List<String>?) {
    /** How far down the column it runs, in the text's cells: its characters, or its furigana where that's longer. */
    val length: Float get() = maxOf(chars.size * NAME_RATIO, (ruby?.size ?: 0) * RUBY_RATIO)
}

/** A speaker's [label] in [NamePart]s, with furigana wherever the text would show its words' ([showsRuby]). */
private fun StoryReading.nameParts(label: List<ReadingWord>): List<NamePart> = label.flatMap { word ->
    val showRuby = showsRuby(word)
    word.ruby.flatMap { part ->
        val chars = part.base.characters().filter { it.isNotBlank() }
        val furigana = part.ruby
        if (showRuby && furigana != null && chars.isNotEmpty()) listOf(NamePart(chars, furigana.characters()))
        else chars.map { NamePart(listOf(it), null) }
    }
}

/**
 * The story set vertically, a page at a time. The first page is at the right,
 * where reading starts, and the next page comes in from the left, as in a
 * Japanese book. Each page's columns are centred across it.
 */
@Composable
fun VerticalStory(
    reading: StoryReading,
    size: Float,
    family: FontFamily,
    selected: Pair<Int, Int>?,
    lit: Set<Pair<Int, Int>>,
    washed: Set<Pair<Int, Int>>,
    spoken: Pair<Int, Int>?,
    follow: Pair<Int, Int>?,
    onTap: (p: Int, i: Int) -> Unit,
    onHold: (p: Int, i: Int) -> Unit,
    openNote: Int?,
    onNote: (p: Int) -> Unit,
    onBlank: () -> Unit,
    onFinish: () -> Unit,
    startPage: Int,
    onPageShown: (page: Int, pages: Int, first: Pair<Int, Int>?, at: Pair<Int, Int>?, chars: Int) -> Unit,
    modifier: Modifier = Modifier,
    place: MutableState<Pair<Int, Int>?> = rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) },
) {
    val pieces = remember(reading) { pieces(reading) }
    val labelHeight = pageLabelHeight()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val rubySize = size * RUBY_RATIO
        val cell = with(density) { (size * 1.15f).sp.toPx() }
        val rubyCell = with(density) { (rubySize * 1.15f).sp.toPx() }
        // The space past each column's furigana: about as tight as a paperback, fitting an extra column.
        val gap = cell * 0.45f
        val colWidth = cell + rubyCell
        val pad = with(density) { PAGE_PADDING.toPx() }
        val width = constraints.maxWidth - 2 * pad
        val height = constraints.maxHeight - 2 * pad - with(density) { labelHeight.toPx() }
        // Keep one cell spare at the foot for hanging punctuation.
        val rows = ((height / cell).toInt() - 1).coerceAtLeast(4)
        val perPage = ((width + gap) / (colWidth + gap)).toInt().coerceAtLeast(1)
        // Script style: a line of dialogue starts with its speaker's name at the
        // top of the column, and the quotes in a run of dialogue all start level,
        // below its longest name. A quote that runs on carries on a cell lower.
        // A name too long to set the run by (#1184) whose quote runs past the
        // rest of its column has a column of its own, and its quote starts a cell
        // down the next, carrying on two cells down, so it never reads as
        // narration (#1752).
        val nameParts = remember(reading) { reading.labels.map { it?.let(reading::nameParts) } }
        val longestName = Speech.longestName(rows.toFloat(), NAME_GAP)
        val nameLengths = remember(nameParts, longestName) {
            val lengths = reading.speakers.zip(nameParts).mapNotNull { (name, parts) -> if (name == null || parts == null) null else name to parts.sumOf { it.length.toDouble() }.toFloat() }.toMap()
            // A text message's name has its phone mark under it, so its quote starts that much lower (#2117).
            Speech.columns(reading.shownSpeakers, reading.messages, Speech.MESSAGE_MARK_DOWN, longestName) { lengths[it] ?: 0f }
        }
        val nameRows = remember(nameLengths) { nameLengths.map { it?.let { r -> ceil(r + NAME_GAP).toInt() } } }
        val long = remember(pieces, nameLengths, nameRows, rows) {
            val lengths = pieces.filter { !it.note }.groupBy { it.p }.mapValues { (_, ps) -> ps.sumOf { it.chars.size } }
            nameLengths.mapIndexed { p, name ->
                name != null && Speech.nameAbove(name, rows.toFloat(), NAME_GAP) && (lengths[p] ?: 0) > rows - nameRows[p]!!
            }
        }
        // The share of a cell the page has below the spare cell, its bottom padding too: a closing mark hangs there
        // only where it takes the mark's ink (#1847).
        val foot = (height + pad) / cell - (rows + 1)
        // A name is set apart too where its quote would leave a column of only 「『 (#1848), or start one with a
        // closing mark that can't hang there (#1847).
        val (apart, spots) = remember(pieces, rows, perPage, long, foot) {
            val runs = pieces.map { piece ->
                val names = nameRows[piece.p]
                if (names == null) VerticalRun(piece.chars, piece.paragraphStart, glued = piece.note)
                else {
                    if (long[piece.p]) VerticalRun(piece.chars, piece.paragraphStart, indent = 1, wrapIndent = 2, glued = piece.note, apart = true)
                    else VerticalRun(piece.chars, piece.paragraphStart, indent = names, wrapIndent = names + 1, glued = piece.note)
                }
            }
            val (set, placed) = VerticalText.placeNamed(runs, rows, foot) { k -> nameRows[pieces[k].p] != null }
            val apart = long.toMutableList()
            set.forEachIndexed { k, run -> if (run.paragraphStart && run.apart) apart[pieces[k].p] = true }
            apart to VerticalText.paginate(set, placed, perPage)
        }
        // The pieces on each page, by index.
        val pages = remember(spots, perPage) {
            val count = (spots.maxOfOrNull { it.col } ?: 0) / perPage + 1
            List(count) { page -> spots.indices.filter { spots[it].col / perPage == page } }
        }
        // Every page's columns sit where a full page's would, so they don't shift as you turn pages.
        val fullWidth = perPage * colWidth + (perPage - 1) * gap
        val right = (width + fullWidth) / 2

        val cellDp = with(density) { cell.toDp() }
        val rubyDp = with(density) { rubyCell.toDp() }
        val ink = LocalContentColor.current
        val seal = MaterialTheme.colorScheme.primary
        val indigo = MaterialTheme.colorScheme.secondary
        val highlight = seal.copy(alpha = HIGHLIGHT)
        val wash = seal.copy(alpha = WASH)
        val nameColor = speakerColor()
        val nameCell = cell * NAME_RATIO
        val nameCellDp = with(density) { nameCell.toDp() }

        val pageOf = { (p, i): Pair<Int, Int> -> pages.indexOfFirst { page -> page.any { pieces[it].p == p && pieces[it].i == i } }.takeIf { it >= 0 } }
        // The page with the word being read aloud, to turn to.
        val followPage = follow?.let(pageOf)
        // Each page's first word that starts there, not one running over from the page before.
        val firsts = remember(pages) {
            pages.mapIndexed { n, page ->
                val words = page.filter { !pieces[it].note }.map { pieces[it].p to pieces[it].i }
                words.firstOrNull { pageOf(it) == n } ?: words.firstOrNull()
            }
        }
        // Each page's Japanese characters, which cap the time it counts towards the day (#1694).
        val chars = remember(pages) { pages.map { page -> page.filter { !pieces[it].note }.sumOf { pieces[it].chars.sumOf { c -> c.length } } } }
        val shown = { page: Int, at: Pair<Int, Int>? ->
            // The finish stamp has the last page to itself.
            onPageShown(page, pages.size + 1, pages.getOrNull(page)?.firstOrNull { !pieces[it].note }?.let { pieces[it].p to pieces[it].i }, at, chars.getOrElse(page) { 0 })
        }
        StoryPager(firsts, pageOf, place, reverse = true, startPage, shown, followPage, onFinish) { page ->
            val onPage = pages.getOrNull(page).orEmpty()
            // Speakers whose lines start on this page, by the piece their line starts with.
            val names = onPage.filter { pieces[it].paragraphStart && reading.shownSpeakers.getOrNull(pieces[it].p) != null }
            // A word set a character at a time is one stop for a screen reader, on its first piece on the page.
            val heardAt = onPage.distinctBy { pieces[it].p to pieces[it].i }.toSet()
            // A screen reader would go by position, top row first, hopping
            // between columns from the left: it's given the reading order
            // instead, each speaker's name just before their line.
            val order = { n: Int -> Modifier.semantics { traversalIndex = 2f * n + 1 } }
            // A text message's columns on this page, each with the rows its pieces take, for the tint behind them (#2117).
            val tints = remember(onPage, spots) {
                onPage.filter { reading.messages.getOrElse(pieces[it].p) { false } }
                    .groupBy { pieces[it].p to spots[it].col }
                    .map { (key, ks) -> Triple(key.second, ks.minOf { spots[it].row }, ks.maxOf { spots[it].row + pieces[it].chars.size }) }
            }
            Layout(
                modifier = Modifier.fillMaxSize().padding(PAGE_PADDING).semantics { isTraversalGroup = true },
                content = {
                    onPage.forEachIndexed { n, k ->
                        val piece = pieces[k]
                        if (piece.note) {
                            // In the text's cell, with the furigana's room beside it.
                            Box {
                                NoteMarker(
                                    textSize = size.sp,
                                    open = openNote == piece.p,
                                    onClick = { onNote(piece.p) },
                                    modifier = order(n).size(cellDp),
                                )
                            }
                            return@forEachIndexed
                        }
                        val word = reading.paragraphs[piece.p][piece.i]
                        val isSelected = selected == (piece.p to piece.i)
                        val unknown = reading.isUnknown(word)
                        // The grammar the chapter teaches, in indigo with an indigo line beside it.
                        val newGrammar = reading.newGrammar(piece.p, piece.i)?.let { piece.at in it } == true
                        PieceView(
                            piece = piece,
                            textSize = size.sp,
                            rubySize = rubySize.sp,
                            family = family,
                            cell = cellDp,
                            rubyCell = rubyDp,
                            // A tapped word keeps its colour; the highlight shows the tap.
                            color = if (newGrammar) indigo else if (unknown) seal else ink,
                            sideline = unknown || newGrammar,
                            spoken = spoken == (piece.p to piece.i),
                            background = when {
                                isSelected || (piece.p to piece.i) in lit -> highlight
                                (piece.p to piece.i) in washed -> wash
                                else -> Color.Transparent
                            },
                            gestures = run {
                                val tap = { if (word.tappable()) onTap(piece.p, piece.i) else onBlank() }
                                val hold = { onHold(piece.p, piece.i) }
                                // Before wordSpeech, which would clear it.
                                order(n)
                                    .wordSpeech(
                                        if (k in heardAt) WordSpeech.label(reading.paragraphs[piece.p], piece.i, reading.labels[piece.p].takeIf { reading.hidesName(piece.p) }) else null,
                                        WordSpeech.state(unknown, reading.newGrammar(piece.p, piece.i) != null),
                                        word.tappable(), tap, hold,
                                    )
                                    .storyWordGestures(onTap = tap, onHold = hold)
                            },
                        )
                    }
                    names.forEach { k ->
                        val label = reading.labels[pieces[k].p] ?: return@forEach
                        val message = reading.messages.getOrElse(pieces[k].p) { false }
                        // One stop, just before the line's first word, not a stop a character.
                        val before = Modifier.semantics { traversalIndex = 2f * onPage.indexOf(k) }
                        Column(if (message) before.clearAndSetSemantics { text = WordSpeech.messageFrom(label) } else before.japaneseSpeech(WordSpeech.name(label))) {
                            for (part in nameParts[pieces[k].p].orEmpty()) {
                                // Its characters centred in the text's cell, its furigana beside them, both centred down its length.
                                Box(Modifier.width(cellDp + rubyDp).height(cellDp * part.length)) {
                                    Column(Modifier.width(cellDp).align(Alignment.CenterStart), horizontalAlignment = Alignment.CenterHorizontally) {
                                        for (c in part.chars) Glyph(c, (size * NAME_RATIO).sp, family, nameCellDp, nameColor)
                                    }
                                    part.ruby?.let { ruby ->
                                        Column(Modifier.width(rubyDp).align(Alignment.CenterEnd)) {
                                            for (c in ruby) Glyph(c, rubySize.sp, family, rubyDp, nameColor)
                                        }
                                    }
                                }
                            }
                            if (message) {
                                // The phone under the name, centred on the text's cells (#2117).
                                val name = with(density) { (size * NAME_RATIO).sp.toDp() }
                                Box(Modifier.width(cellDp + rubyDp).height(cellDp * Speech.MESSAGE_MARK_DOWN)) {
                                    PhoneMark(nameColor, name * PHONE_HEIGHT, Modifier.width(cellDp).wrapContentWidth().padding(top = MESSAGE_MARK_GAP))
                                }
                            }
                        }
                    }
                    val tint = messageTint()
                    tints.forEach { Box(Modifier.background(tint, RoundedCornerShape(MESSAGE_TINT_CORNER))) }
                },
            ) { measurables, constraints ->
                fun left(spot: VerticalSpot): Float {
                    val col = spot.col % perPage
                    return right - (col + 1) * colWidth - col * gap
                }
                // Round each piece's top and foot, not its height, so a word's
                // pieces meet exactly: rounding the height on its own left
                // highlighted words with a pixel of overlap or gap between them.
                fun top(row: Int) = (row * cell).roundToInt()
                val placeables = measurables.take(onPage.size).mapIndexed { n, m ->
                    val row = spots[onPage[n]].row
                    val height = top(row + pieces[onPage[n]].chars.size) - top(row)
                    m.measure(Constraints.fixed(colWidth.roundToInt(), height))
                }
                val nameables = measurables.drop(onPage.size).take(names.size).map { it.measure(Constraints()) }
                // A message's tint reaches a little past its column's ends and over its furigana's side, as in the mockup.
                val outset = MESSAGE_TINT_VERTICAL.toPx()
                val tintables = measurables.drop(onPage.size + names.size).zip(tints).map { (m, t) ->
                    m.measure(Constraints.fixed((colWidth + outset / 2).roundToInt(), (top(t.third) - top(t.second) + 2 * outset).roundToInt()))
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    // Behind the words.
                    tintables.forEachIndexed { n, placeable ->
                        val (col, row) = tints[n]
                        placeable.place((left(VerticalSpot(col, row)) - outset * 3 / 4).roundToInt(), (top(row) - outset).roundToInt(), zIndex = -1f)
                    }
                    placeables.forEachIndexed { n, placeable ->
                        val spot = spots[onPage[n]]
                        placeable.place(left(spot).roundToInt(), top(spot.row))
                    }
                    // Each name at the top of its line's first column, its characters centred on the text's cells.
                    // The quotes start on a whole cell, so the run's names drop by what's
                    // left over, keeping the gap after the longest one at NAME_GAP.
                    nameables.forEachIndexed { n, placeable ->
                        val line = pieces[names[n]].p
                        // A name set apart has the column before its quote's to itself, from the top.
                        val spot = spots[names[n]]
                        val x = left(if (apart[line]) spot.copy(col = spot.col - 1) else spot)
                        val drop = if (apart[line]) 0f else (nameRows[line]!! - nameLengths[line]!! - NAME_GAP) * cell
                        placeable.place(x.roundToInt(), drop.roundToInt())
                    }
                }
            }
        }
    }
}

@Composable
private fun PieceView(
    piece: Piece,
    textSize: TextUnit,
    rubySize: TextUnit,
    family: FontFamily,
    cell: Dp,
    rubyCell: Dp,
    color: Color,
    sideline: Boolean,
    spoken: Boolean,
    background: Color,
    gestures: Modifier,
) {
    var modifier = Modifier.background(background).then(gestures)
    val rubyColor = color.softened(RUBY_FADE)
    if (spoken) {
        // The word being read aloud: a heavier ink line down its left side,
        // so it isn't taken for a new word's vermilion one.
        val ink = MaterialTheme.colorScheme.onSurface
        modifier = modifier.drawBehind {
            val x = 1.dp.toPx()
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5.dp.toPx())
        }
    }
    if (sideline) {
        // New words get a line down their left side, where underlines go in vertical text.
        modifier = modifier.drawBehind {
            val x = 1.dp.toPx()
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
    }
    Box(modifier) {
        Column(Modifier.width(cell)) {
            for (c in piece.chars) {
                Glyph(c, textSize, family, cell, color)
            }
        }
        val ruby = piece.ruby
        if (ruby != null) {
            // Long readings run past their kanji, centred on them.
            Column(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(rubyCell)
                    .requiredHeight(rubyCell * ruby.size),
            ) {
                for (c in ruby) {
                    Glyph(c, rubySize, family, rubyCell, rubyColor)
                }
            }
        }
    }
}

/**
 * One character centred in its square cell. The text keeps the font's own
 * line height, which is taller than the cell, and is left free to overflow
 * it: squeezing the line to the cell clipped the feet of some kanji.
 */
@Composable
private fun Glyph(c: String, size: TextUnit, family: FontFamily, cell: Dp, color: Color) {
    Box(Modifier.size(cell), contentAlignment = Alignment.Center) {
        Text(
            c,
            modifier = Modifier.wrapContentHeight(unbounded = true),
            fontSize = size,
            fontFamily = family,
            style = Vertical,
            color = color,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Visible,
            softWrap = false,
        )
    }
}
