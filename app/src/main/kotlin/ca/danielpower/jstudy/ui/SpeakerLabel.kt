package ca.danielpower.jstudy.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import ca.danielpower.jstudy.core.LabelFit
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.RubyPlace
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.drawsRuby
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
        pieces(label, i).map { it to it.drawsRuby(showRuby) }
    }

/** Where [label]'s pieces sit, from each piece's text and reading width ([RubyFit.label]). Returns each piece's place and the label's width. */
internal fun labelPlaces(pieces: List<Pair<RubyPiece, Boolean>>, bases: List<Int>, rubies: List<Int>, em: Float): Pair<List<RubyPlace>, Int> =
    labelFit(pieces, bases, rubies, em).let { it.places to it.width }

/** How wide [label] is drawn with [nameStyle], its readings at [rubySize], as [SpeakerLabel] lays it out. */
internal fun StoryReading.labelWidth(label: List<ReadingWord>, nameStyle: TextStyle, rubySize: TextUnit, family: FontFamily, measurer: TextMeasurer): Int {
    val pieces = labelPieces(label)
    val ruby = TextStyle(fontSize = rubySize, lineHeight = RUBY_LINE, fontFamily = family, letterSpacing = STORY_SPACING)
    val em = measurer.measure("あ", nameStyle, softWrap = false).size.width.toFloat()
    val bases = pieces.map { (piece, _) -> measurer.measure(piece.base, nameStyle, softWrap = false).size.width }
    val rubies = pieces.map { (piece, _) -> measurer.measure(piece.ruby ?: " ", ruby, softWrap = false).size.width }
    return labelFit(pieces, bases, rubies, em).width
}

private fun labelFit(pieces: List<Pair<RubyPiece, Boolean>>, bases: List<Int>, rubies: List<Int>, em: Float): LabelFit =
    RubyFit.label(pieces.mapIndexed { n, (piece, shown) -> piece.box(bases[n], rubies[n], shown) }, em)

/**
 * A speaker's name over its line, in [color], each piece's furigana or romaji
 * over it ([labelPieces]), placed by [labelPlaces]. The pieces sit on one
 * baseline, so a label with no reading showing is just its name, where it
 * always was. A screen reader hears the name once, in Japanese, by its
 * reading as the line's words are ([WordSpeech.name]), not its pieces and
 * their romaji, or [heard] in its place (a text message's "Text message from ユキ", #2117).
 *
 * A first reading wider than its piece hangs into the margin, so the name
 * starts where the lines do. With [hangs] false it's given room instead, for
 * where the margin is too narrow to hold it at large text.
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
    hangs: Boolean = true,
    heard: AnnotatedString? = null,
) {
    val pieces = reading.labelPieces(label)
    val measurer = rememberTextMeasurer()
    val em = measurer.measure("あ", nameStyle, softWrap = false).size.width.toFloat()
    Layout({
        for ((piece, shown) in pieces) {
            Text(
                piece.ruby ?: " ", fontSize = rubySize, lineHeight = RUBY_LINE, fontFamily = family, letterSpacing = STORY_SPACING, maxLines = 1, softWrap = false, color = color,
                modifier = if (shown) Modifier else Modifier.alpha(0f),
            )
            Text(piece.base, style = nameStyle, color = color, softWrap = false)
        }
    }, if (heard == null) modifier.japaneseSpeech(WordSpeech.name(label)) else modifier.clearAndSetSemantics { text = heard }) { measurables, constraints ->
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = placed.filterIndexed { k, _ -> k % 2 == 0 }
        val bases = placed.filterIndexed { k, _ -> k % 2 == 1 }
        val (places, lead, width) = labelFit(pieces, bases.map { it.width }, rubies.map { it.width }, em)
        // Only a reading that shows takes height, so a bare name sits where it always did.
        val rubyHeight = rubies.filterIndexed { n, _ -> pieces[n].second }.maxOfOrNull { it.height } ?: 0
        layout(constraints.constrainWidth(if (hangs) width else width + lead), constraints.constrainHeight(rubyHeight + (bases.maxOfOrNull { it.height } ?: 0))) {
            var x = if (hangs) -lead else 0
            places.forEachIndexed { n, place ->
                val baseX = x + place.baseAt.roundToInt()
                if (pieces[n].second) rubies[n].placeRelative(baseX + (bases[n].width - rubies[n].width) / 2, 0)
                bases[n].placeRelative(baseX, rubyHeight)
                x += place.width.roundToInt()
            }
        }
    }
}
