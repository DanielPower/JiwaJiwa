package ca.danielpower.jstudy.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.RubyPlace
import ca.danielpower.jstudy.data.StoryReading
import kotlin.math.roundToInt

/**
 * A speaker's label as its pieces, with the reading each shows: furigana as
 * its word's would in the text ([showsRuby]), or romaji over kana you haven't
 * practised, a piece at a time, so 男の人 is "otoko no hito" over its kanji
 * and kana, never 男no人 (#735).
 */
internal fun StoryReading.labelPieces(label: List<ReadingWord>): List<Pair<RubyPiece, Boolean>> =
    label.flatMapIndexed { i, word ->
        val showRuby = showsRuby(word)
        pieces(word, label.getOrNull(i + 1)).map { it to it.drawsRuby(showRuby) }
    }

/**
 * Where [label]'s pieces sit, from each piece's text and reading width, as
 * [RubyFit] sets a word's: a reading wider than its kanji overhangs the bare
 * kana beside it (おんな over 女 runs over the の). The first reading may
 * also hang before the label, into the margin, so names start level whatever
 * is over them (店長 under てんちょう isn't pushed in). Returns each piece's
 * place and the label's width.
 */
internal fun labelPlaces(pieces: List<Pair<RubyPiece, Boolean>>, bases: List<Int>, rubies: List<Int>, em: Float): Pair<List<RubyPlace>, Int> {
    val boxes = pieces.mapIndexed { n, (piece, shown) -> piece.box(bases[n], rubies[n], shown) }
    val places = RubyFit.places(boxes, em)
    val lead = places.firstOrNull()?.baseAt?.roundToInt() ?: 0
    return places to (places.sumOf { it.width.roundToInt() } - lead)
}

/** How wide [label] is drawn by [SpeakerLabel]. */
internal fun StoryReading.labelWidth(label: List<ReadingWord>, measurer: TextMeasurer, name: TextStyle, ruby: TextStyle): Float {
    val pieces = labelPieces(label)
    val bases = pieces.map { (piece, _) -> measurer.measure(piece.base, name, softWrap = false).size.width }
    val rubies = pieces.map { (piece, _) -> measurer.measure(piece.ruby ?: " ", ruby, softWrap = false).size.width }
    return labelPlaces(pieces, bases, rubies, measurer.measure("あ", name, softWrap = false).size.width.toFloat()).second.toFloat()
}

/**
 * A speaker's name over its line, in [color], each piece's furigana or romaji
 * over it ([labelPieces]), placed by [labelPlaces]. The pieces sit on one
 * baseline, so a label with no reading showing is just its name, where it
 * always was. A screen reader hears the name once, in Japanese, by its
 * reading as the line's words are ([WordSpeech.name]), not its pieces and
 * their romaji.
 */
@Composable
internal fun SpeakerLabel(
    label: List<ReadingWord>,
    reading: StoryReading,
    nameStyle: TextStyle,
    rubySize: TextUnit,
    family: FontFamily,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val pieces = reading.labelPieces(label)
    val measurer = rememberTextMeasurer()
    val em = measurer.measure("あ", nameStyle, softWrap = false).size.width.toFloat()
    Layout({
        for ((piece, shown) in pieces) {
            Text(
                piece.ruby ?: " ", fontSize = rubySize, lineHeight = RUBY_LINE, fontFamily = family, maxLines = 1, softWrap = false, color = color,
                modifier = if (shown) Modifier else Modifier.alpha(0f),
            )
            Text(piece.base, style = nameStyle, color = color, softWrap = false)
        }
    }, modifier.japaneseSpeech(WordSpeech.name(label))) { measurables, constraints ->
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = placed.filterIndexed { k, _ -> k % 2 == 0 }
        val bases = placed.filterIndexed { k, _ -> k % 2 == 1 }
        val (places, width) = labelPlaces(pieces, bases.map { it.width }, rubies.map { it.width }, em)
        // Only a reading that shows takes height, so a bare name sits where it always did.
        val rubyHeight = rubies.filterIndexed { n, _ -> pieces[n].second }.maxOfOrNull { it.height } ?: 0
        val lead = places.firstOrNull()?.baseAt?.roundToInt() ?: 0
        // Given a run's column, as wide as its widest name, it fills it with the name at its start.
        layout(constraints.constrainWidth(width), constraints.constrainHeight(rubyHeight + (bases.maxOfOrNull { it.height } ?: 0))) {
            var x = -lead
            places.forEachIndexed { n, place ->
                val baseX = x + place.baseAt.roundToInt()
                if (pieces[n].second) rubies[n].placeRelative(baseX + (bases[n].width - rubies[n].width) / 2, 0)
                bases[n].placeRelative(baseX, rubyHeight)
                x += place.width.roundToInt()
            }
        }
    }
}
