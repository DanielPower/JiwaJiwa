package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.wordParts
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.RubyPlace
import ca.danielpower.jstudy.core.RubySides
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.VerticalReading
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.drawsRuby
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.data.ReaderFont
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.finished
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Japanese in a grammar page's lines from your stories, in sp. */
internal const val STORY_LINE_SIZE = 20f

/** The place in a story that's the finish stamp's page rather than a word of the text. */
internal val ON_STAMP = -1 to -1

/**
 * A story's pages to swipe between, with the page number under them. [firsts]
 * is the first word (paragraph and index) starting on each page of text, and
 * [pageOf] the page a word is on. [reverse] puts the next page on the left.
 *
 * [place] is where the reader is: a word, or [ON_STAMP]. Only turning the
 * page moves it. When the text falls into different pages (its size or font,
 * the phone's text size), the pages open on the one now holding that word, not
 * on the old page's number (#1526), and since the word stays put, changing
 * back returns to the page you left. With no word it opens on [startPage].
 * [onPageShown] hears each page it settles on, with the place.
 *
 * The last page is the [FinishStamp], on its own so it isn't tapped by
 * mistake while reading; [page] draws the others. Once it's stamped the
 * pages stay put until the summary takes their place. The page before it has
 * a "Finish" link by the page number that turns to it, since its text may not
 * fill the page and so not show there's more.
 */
@Composable
internal fun StoryPager(
    firsts: List<Pair<Int, Int>?>,
    pageOf: (Pair<Int, Int>) -> Int?,
    place: MutableState<Pair<Int, Int>?>,
    reverse: Boolean,
    startPage: Int,
    onPageShown: (page: Int, at: Pair<Int, Int>?) -> Unit,
    followPage: Int?,
    onFinish: () -> Unit,
    page: @Composable (Int) -> Unit,
) {
    var stamped by rememberSaveable { mutableStateOf(false) }
    // New pages get a new pager, which starts on the right one: moving the old one would show its page first.
    key(firsts) {
        PagesAt(firsts, pageOf, place, reverse, startPage, onPageShown, followPage, stamped, { stamped = true; onFinish() }, page)
    }
}

/** [StoryPager] for one way of falling into pages. */
@Composable
private fun PagesAt(
    firsts: List<Pair<Int, Int>?>,
    pageOf: (Pair<Int, Int>) -> Int?,
    place: MutableState<Pair<Int, Int>?>,
    reverse: Boolean,
    startPage: Int,
    onPageShown: (page: Int, at: Pair<Int, Int>?) -> Unit,
    followPage: Int?,
    stamped: Boolean,
    onStamped: () -> Unit,
    page: @Composable (Int) -> Unit,
) {
    // The finish stamp has the last page to itself.
    val count = firsts.size + 1
    val state = remember {
        val at = place.value
        // Only a reader who was on the stamp opens on it.
        val open = if (at == ON_STAMP) count - 1 else (at?.let(pageOf) ?: startPage).coerceIn(0, (count - 2).coerceAtLeast(0))
        PagerState(currentPage = open) { count }
    }
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(onPageShown)
    LaunchedEffect(state) {
        snapshotFlow { state.settledPage }.collect { settled ->
            val at = place.value
            // Still the page with the word you're at: the place stays on that word, not the page's first.
            val here = if (settled == count - 1) at == ON_STAMP else at != null && at != ON_STAMP && pageOf(at) == settled
            if (!here) place.value = if (settled == count - 1) ON_STAMP else firsts.getOrNull(settled) ?: at
            shown(settled, place.value)
        }
    }
    // Reading aloud turns the page when it reaches the next one.
    LaunchedEffect(followPage) {
        if (followPage != null && followPage != state.currentPage) state.animateScrollToPage(followPage)
    }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(
            state,
            Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = reverse,
            verticalAlignment = Alignment.Top,
            userScrollEnabled = !stamped,
        ) {
            if (it == count - 1) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    FinishStamp(
                        vertical = reverse,
                        stamped = stamped,
                        onClick = onStamped,
                        // Said once its page has turned, as the Finish link that led here is gone (#1151).
                        modifier = if (state.settledPage == count - 1) Modifier.takesFocus() else Modifier,
                    )
                }
            } else {
                page(it)
            }
        }
        Box(Modifier.fillMaxWidth().height(pageLabelHeight()), contentAlignment = Alignment.Center) {
            PageNumber(state.currentPage, count, announce = followPage == null)
            if (state.currentPage == count - 2) {
                FinishLink(
                    toLeft = reverse,
                    onClick = { scope.launch { state.animateScrollToPage(count - 1) } },
                    modifier = Modifier.align(if (reverse) Alignment.CenterStart else Alignment.CenterEnd),
                )
            }
        }
    }
}

/**
 * Page [current] (from 0) of a story's [count] pages, the stamp's page last, as the reader numbers it: the page and
 * how many there are, counting only the pages of text, so a chapter of one page is 1 of 1. The stamp's page, the
 * Finish page, has no number. The counter under the pages and "Report a problem" (#2130) both say this.
 */
internal fun pageNumbers(current: Int, count: Int): Pair<Int, Int>? = if (current < count - 1) current + 1 to count - 1 else null

/** [pageNumbers] under the pages: "1 / 4". */
internal fun pageLabel(current: Int, count: Int): String? = pageNumbers(current, count)?.let { (page, of) -> "$page / $of" }

/**
 * [pageLabel] under the pages, which a screen reader hears as "Page 2 of 5" when the page turns: a turn
 * says nothing otherwise (#1151). Not while reading aloud turns them ([announce] off), over the voice.
 * Its node stays on the stamp's page, so turning back from there is said too.
 */
@Composable
internal fun PageNumber(current: Int, count: Int, announce: Boolean) {
    val label = pageLabel(current, count)
    val numbers = pageNumbers(current, count)
    Box(
        Modifier.fillMaxHeight().widthIn(min = 1.dp).clearAndSetSemantics {
            if (label != null && numbers != null) {
                text = AnnotatedString(label)
                contentDescription = "Page ${numbers.first} of ${numbers.second}"
                if (announce) liveRegion = LiveRegionMode.Polite
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The word pane's height, the same whether it's empty or has a word open, on a story's pages, its finish stamp's,
 * its summary and a grammar page, so nothing under it ever moves (#2137, #2138). Large text gets a taller pane,
 * though not as much taller, so the story keeps most of the screen. No smaller on a short phone (Daniel,
 * 2026-12-13); its card scrolls inside.
 */
internal fun paneHeight(fontScale: Float): Dp = PANE_HEIGHT * fontScale.coerceIn(1f, 1.4f)

/** Whether [word] shows its furigana ([StoryReading.showsFurigana]). */
internal fun StoryReading.showsRuby(word: ReadingWord): Boolean = showsFurigana(word)

/** Its kanji have a reading the story isn't showing: furigana hidden by mastery, with no romaji in its place. */
internal fun StoryReading.readingHidden(word: ReadingWord): Boolean {
    if (showsRuby(word)) return false
    val pieces = pieces(word)
    return pieces.any { it.ruby != null } && pieces.none { it.romaji }
}

/**
 * A word's pieces as drawn: its furigana, or romaji over the kana you haven't
 * practised yet. [next] is the word after it, for a small っ at its end, and
 * [previous] the word before, whose small っ may say this word's first kana (#1289).
 */
internal fun StoryReading.pieces(word: ReadingWord, next: ReadingWord? = null, previous: ReadingWord? = null): List<RubyPiece> =
    romajiPieces(word, unreadKana, next?.ruby?.firstOrNull()?.let { it.ruby ?: it.base }, previous?.endsInKana(), next?.ruby?.firstOrNull()?.ruby != null)
        ?: word.ruby.map { RubyPiece(it.base, it.ruby) }

/** [pieces] for word [i] of [words], with the words either side of it. */
internal fun StoryReading.pieces(words: List<ReadingWord>, i: Int): List<RubyPiece> = pieces(words[i], words.getOrNull(i + 1), words.getOrNull(i - 1))

/**
 * How far each of [words]' last reading keeps from the next word's ([RubyFit.clear]), the words at [size] and their
 * readings at [rubySize], [em] a character wide: in a lesson or its table as in a story, two words' romaji never touch
 * and read as one (#1310).
 */
internal fun StoryReading.clears(words: List<ReadingWord>, size: TextUnit, rubySize: TextUnit, family: FontFamily, em: Float, measure: (String, TextStyle) -> Int): List<Float> {
    fun box(i: Int, piece: RubyPiece?) = piece?.box(measure(piece.base, storyText(size, family)), measure(piece.ruby ?: " ", storyText(rubySize, family)), showsRuby(words[i]))
    return words.indices.map { i -> if (i == words.lastIndex) 0f else RubyFit.clear(box(i, pieces(words, i).lastOrNull()), box(i + 1, pieces(words, i + 1).firstOrNull()), em) }
}

/**
 * How each of [words] is drawn on the [lines] it was broken into, [at] the first's place among them, at [size], its
 * readings at [rubySize], [em] a character wide. Each line's share of them is set as a story's line is ([RubyFit.run]):
 * two words' readings make room for each other rather than push the kanji apart (仕事中, #1511), and romaji keeps
 * clear of the next word's (#1310). The [english] around the words, where it's on the same line, gives their readings
 * room to run over it (#1170); a word starting or ending a line keeps its reading over itself.
 */
internal fun StoryReading.lineSides(
    words: List<ReadingWord>, size: TextUnit, rubySize: TextUnit, family: FontFamily, em: Float, lines: FlowLines, at: Int,
    english: EnglishAround, measure: (String, TextStyle) -> Int,
): List<RubySides> {
    val boxes = words.indices.map { i ->
        pieces(words, i).map { it.box(measure(it.base, storyText(size, family)), measure(it.ruby ?: " ", storyText(rubySize, family)), showsRuby(words[i])) }
    }
    val end = at + words.lastIndex
    val sides = ArrayList<RubySides>(words.size)
    while (sides.size < words.size) {
        val from = sides.size
        val line = lines.of(at + from)
        val to = line?.let { minOf(words.lastIndex, it.last - at) } ?: words.lastIndex
        // The English beside it on this line, as wide as it's drawn: a reading may run over half the room it's given
        // ([RubyFit.run]), so that's twice the English, or the English once where another run of Japanese on its
        // other side shares it, and at most two characters.
        var before = 0f
        var after = 0f
        if (line != null && from == 0 && line.first < at) {
            val first = maxOf(line.first, english.from)
            before = minOf(2 * em, lines.width(first, at - 1) * if (english.runBefore && english.from > line.first) 1 else 2)
        }
        if (line != null && to == words.lastIndex && line.last > end) {
            val last = minOf(line.last, english.until - 1)
            // English that ends the line has the room past it too.
            val shared = english.runAfter && english.until <= line.last
            after = minOf(2 * em, (lines.width(end + 1, last) + if (last == line.last) lines.left(line) else 0f) * if (shared) 1 else 2)
        }
        sides += RubyFit.run(boxes.subList(from, to + 1), em, before, after)
    }
    return sides
}

/**
 * The English around a run of Japanese among a flow's children: from child [from] up to the run, and on from it up to,
 * not counting, child [until]. [runBefore] and [runAfter] say whether another run of Japanese is past each end.
 */
internal data class EnglishAround(val from: Int, val until: Int, val runBefore: Boolean, val runAfter: Boolean)

/** The kana a word ends with, when its last piece is kana (not a kanji's reading). */
private fun ReadingWord.endsInKana(): String? = ruby.lastOrNull()?.takeIf { it.ruby == null }?.base

internal fun ReadingWord.tappable() = kind == WordKind.WORD || kind == WordKind.NAME || grammar.isNotEmpty()

/** A tapped word's shading, and the lighter wash on its sentence or the one read aloud. */
internal const val HIGHLIGHT = 0.14f
internal const val WASH = 0.06f

/** The reader's title row: a two-line chapter title, or a grammar pattern over its English. */
internal val TITLE_HEIGHT = 64.dp

/** The smallest a long chapter title is set, in sp, to show whole. */
internal const val TITLE_MIN_SIZE = 12f

/** The most a grammar pattern's title is, in sp, with romaji over it, so both lines still fit [TITLE_HEIGHT]. */
internal const val TITLE_ROMAJI_SIZE = 18f

/** About how many character widths [title] takes: kana, kanji and ～ one each, spaces and slashes less. */
internal fun titleEms(title: String): Float = title.sumOf { c -> if (c == ' ' || c == '/') 0.4 else 1.0 }.toFloat().coerceAtLeast(1f)

/** How strong the faint line under a word in plain ink is, at most: [softened] keeps it at 3:1. */
internal const val CUE = 0.3f

/** How strong furigana is, at most: [softened] keeps it at 4.5:1. Its size already sets it apart. */
internal const val RUBY_FADE = 0.75f

/**
 * A story line's furigana and text, as heights of their own sizes. In em, not sp: from
 * Android 14 large text sizes grow less than small ones, so a line height in sp ended
 * up shorter than its characters and lines ran into each other.
 */
internal val RUBY_LINE = 1.2.em
internal val TEXT_LINE = 1.5.em

/** [TEXT_LINE] as a speaker's smaller name counts it, so the name keeps the line of the text it labels. */
internal val NAME_LINE = (TEXT_LINE.value / NAME_RATIO).em

/**
 * How far a reading's baseline sits above its text's in the reader, in ems of the text (#2170): closer than its own row
 * ([RUBY_LINE] over [TEXT_LINE]) would set it, where it floated about half a character over its kanji. Only the reading
 * moves, so lines, names and pages keep their heights. `ReaderRubyGapTest` holds every story's readings clear of their
 * own text and of the line above, in each font and size.
 */
internal const val READER_RUBY_RISE = 1.1f

/**
 * How far down its row a reading moves so its baseline is [rise] px above its text's: its row is [rubyHeight] tall, over
 * the text whose baseline is [baseBaseline] down its own box, the reading's [rubyBaseline] down its own. Never up.
 */
internal fun rubyDrop(rubyHeight: Int, baseBaseline: Int, rubyBaseline: Int, rise: Float): Int =
    (rubyHeight + baseBaseline - rise - rubyBaseline).roundToInt().coerceAtLeast(0)

/** Furigana's size against the text it sits on. */
internal const val RUBY_RATIO = 10f / 22f

/** The reader's letter spacing ([RubyFit.LETTER_SPACING]): a story's words and readings are measured and drawn with it. */
internal val STORY_SPACING = RubyFit.LETTER_SPACING.sp

/** A story's text, or its readings, at [size] in [family], as the reader measures and draws them (#1263). */
internal fun storyText(size: TextUnit, family: FontFamily) = TextStyle(fontSize = size, fontFamily = family, letterSpacing = STORY_SPACING)

/** Romaji set a little tighter where overhanging its neighbours can't make room for it ([RubyFit.TIGHT_SPACING], #1301). */
internal val TIGHT_SPACING = RubyFit.TIGHT_SPACING.sp

internal fun tightText(size: TextUnit, family: FontFamily) = TextStyle(fontSize = size, fontFamily = family, letterSpacing = TIGHT_SPACING)

/** A note's 注 marker against the text it follows. */
internal const val MARKER_RATIO = 0.62f
internal val MARKER_PADDING = 2.dp
internal val MARKER_BORDER = 1.5.dp

/** A speaker's name against the text of their line: smaller, as a label. */
internal const val NAME_RATIO = 0.7f

/** The space after a run of dialogue's widest name, in characters of the text. */
internal const val NAME_GAP = 0.25f

/** Speakers' names: quieter than the text, and in light theme a little more than onSurfaceVariant, as far as 4.5:1 allows. */
@Composable
internal fun speakerColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    return if (light) scheme.onSurfaceVariant.softened(0.81f) else scheme.onSurfaceVariant
}
internal val PAGE_PADDING = 16.dp
internal val PAGE_PADDING_H = 24.dp

/**
 * A horizontal page's margin above and below its text: closer at large text, where a line is so tall that
 * on a short phone the usual margins cost the page its second line (#1576).
 */
@Composable
internal fun pagePadding(): Dp = if (largeText()) PAGE_PADDING / 2 else PAGE_PADDING
private val PAGE_LABEL_HEIGHT = 28.dp

/** The room under a story's page for its number and "Finish": taller when large text needs it. */
@Composable
internal fun pageLabelHeight(): Dp {
    val line = MaterialTheme.typography.labelLarge.lineHeight
    return with(LocalDensity.current) { maxOf(PAGE_LABEL_HEIGHT, line.toDp() + 4.dp) }
}
internal val PARAGRAPH_GAP = 16.dp
/** Tall enough for a word's first meaning or two and its buttons; the rest scrolls. */
private val PANE_HEIGHT = 160.dp

/** Under the word warm-up 1 opens on its own (#843); its note is the first 注 a newcomer meets (#1292). */
internal const val TAP_INTRO = "Tap any word to see what it means, and 注 for a note."

/** A warm-up sentence's English under it: a little over half the text's size, and the room after it (#843). */
internal const val GLOSS_RATIO = 0.6f
internal val GLOSS_GAP = 8.dp
/** The English line's height, in its own size. */
internal const val GLOSS_LINE = 1.4f
/** The smallest a warm-up's text is set to fit a line and its English on a short page (#1572). */
internal const val MIN_GLOSSED_SIZE = 12f
/** How far a warm-up's text may shrink to keep a sentence and its English on one page, before it breaks between lines. */
internal const val SPLIT_SHRINK = 0.75f

/** What the reader's pane shows: word [i] of paragraph [p], or with [sentence], the sentence around it. */
internal data class Opened(val p: Int, val i: Int, val sentence: Boolean) {
    val key get() = p to i
}

/** Keeps what's [Opened] across the app being rebuilt. A closed pane is saved too, or it would open as it started. */
internal val OpenedSaver = Saver<Opened?, IntArray>(
    save = { if (it == null) intArrayOf() else intArrayOf(it.p, it.i, if (it.sentence) 1 else 0) },
    restore = { if (it.isEmpty()) null else Opened(it[0], it[1], it[2] == 1) },
)

/**
 * A tap opens a word in the pane, or closes the pane on a word with nothing
 * to show; a long press opens the word's sentence. No ripple: vertical text
 * lays words out a character at a time, so it flashed on one character, and
 * the tint already shows the tap.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.storyWordGestures(onTap: () -> Unit, onHold: () -> Unit): Modifier =
    combinedClickable(interactionSource = null, indication = null, onLongClick = onHold, onClick = onTap)

@Composable
internal fun StoryWord(
    word: ReadingWord,
    /** The word after it, for romaji over a small っ at its end. */
    next: ReadingWord?,
    /** What a screen reader says for it ([WordSpeech.label]), or null where it's said with the word beside it. */
    heard: AnnotatedString?,
    reading: StoryReading,
    selected: Boolean,
    lit: Boolean,
    washed: Boolean,
    spoken: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
    size: TextUnit,
    rubySize: TextUnit,
    family: FontFamily,
    /** Its characters that are the grammar the chapter teaches, drawn and underlined in indigo. */
    newGrammar: IntRange? = null,
    /** In plain ink, never marked as new, as in a lesson's forms table. */
    plain: Boolean = false,
    /** A faint line in the text colour under it, so a word in plain ink among English still reads as one to tap. */
    cue: Boolean = false,
    /** The word before it, whose small っ may say this word's first kana ([pieces]). */
    previous: ReadingWord? = null,
    /** The width of the bare kana starting the next word, which this word's last reading may overhang. */
    after: Float = 0f,
    /**
     * The width of the end of the word before it on its line, when that draws no reading, which this word's first
     * reading may overhang (一日中, #1170). Only drawn: lines are broken without it, so it never moves a line or page.
     */
    before: Float = 0f,
    /** How far the reading before it runs over its first kanji, whose reading moves right to clear it (五十分, [RubyFit.line]). */
    push: Float? = null,
    /** How far its last reading moves left, to make room for the reading after it ([RubyFit.line]). */
    pull: Float = 0f,
    /** How far its last reading keeps from the next word's, where either is romaji ([RubyFit.clear]). */
    clear: Float = 0f,
    /** Ending its line, how far from its start its last reading may reach ([RubyFit.line]). */
    limit: Float? = null,
    /**
     * The pieces whose romaji is set tight on its line ([RubyFit.TIGHT_SPACING]), as the story's lines were broken
     * for: only those are composed a second time, set tight (#1310).
     */
    tight: Set<Int> = emptySet(),
    /** Among English, in a lesson's summary or note: placed as [RubyFit.run] says, its readings running up to a whole character over the English. */
    amongEnglish: Boolean = false,
    /** Among English, its pieces as [RubyFit.run] placed them to keep its kanji with the next word's ([RubySides.places], #1692). */
    places: List<RubyPlace>? = null,
    /** Only these of its pieces as a word too wide for a line breaks ([RubyPiece.parts], [WideWords]): its share of one line. */
    part: IntRange? = null,
    /** Its line's speaker isn't named on screen ([StoryReading.hidesName]). */
    unnamed: Boolean = false,
    /**
     * In the reader, how far above its text's baseline each reading's baseline sits, in ems of the text ([READER_RUBY_RISE],
     * #2170): the reading drawn lower, closer to its kanji, never higher than its own row. The word's box doesn't change.
     */
    rubyRise: Float? = null,
) {
    val unknown = !plain && reading.isUnknown(word)
    val indigo = MaterialTheme.colorScheme.secondary
    val showRuby = reading.showsRuby(word)
    // A tapped word keeps its colour; the tint shows the tap.
    val color = if (unknown) MaterialTheme.colorScheme.primary else LocalContentColor.current

    val seal = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val cueColor = color.softened(CUE, CUE_CONTRAST)
    var modifier: Modifier = Modifier
    if (selected || lit) modifier = modifier.background(seal.copy(alpha = HIGHLIGHT), WashiShape)
    else if (washed) modifier = modifier.background(seal.copy(alpha = WASH), WashiShape)
    // The word being read aloud: an ink line under it, below any underline it has.
    if (spoken) modifier = modifier.drawBehind {
        val y = this.size.height - 1.dp.toPx()
        drawLine(ink, Offset(0f, y), Offset(this.size.width, y), strokeWidth = 2.dp.toPx())
    }
    else if (cue) modifier = modifier.drawBehind {
        val y = this.size.height - 1.dp.toPx()
        drawLine(cueColor, Offset(0f, y), Offset(this.size.width, y), strokeWidth = 1.dp.toPx())
    }
    modifier = modifier
        .wordSpeech(heard, WordSpeech.state(unknown, newGrammar != null), word.tappable(), onTap, onHold, unnamed)
        .storyWordGestures(onTap, onHold)
    val whole = reading.pieces(word, next, previous)
    val split = part?.let { wordParts(whole, showRuby) }
    // A split word's bare kana go back together, one text, so its underline runs on unbroken; their widths add up as measured.
    val groups = if (split == null) whole.indices.map { it..it } else plainRuns(split.slice(part))
    val pieces = if (split == null) whole else split.slice(part).let { drawn ->
        groups.map { g -> if (g.first == g.last) drawn[g.first] else RubyPiece(drawn.slice(g).joinToString("") { it.base }, null) }
    }
    val tightDrawn = if (split == null) tight else groups.indices.filter { g -> groups[g].first == groups[g].last && groups[g].first in tight }.toSet()
    // Where the pieces drawn start in the word, for its new grammar.
    val offset = if (split == null) 0 else split.take(part.first).sumOf { it.base.length }
    Layout({
        var at = offset
        for ((n, piece) in pieces.withIndex()) {
            val start = at
            at += piece.base.length
            // The new grammar is the word's ending, never inside a kanji, so a piece's furigana follows where it starts.
            // Romaji takes the word's colour too, so it's indigo only over the new grammar.
            val rubyColor = if (newGrammar != null && start in newGrammar) indigo else color
            val base = if (newGrammar == null) AnnotatedString(piece.base) else buildAnnotatedString {
                piece.base.forEachIndexed { k, c ->
                    if (start + k in newGrammar) withStyle(SpanStyle(color = indigo, textDecoration = TextDecoration.Underline)) { append(c) } else append(c)
                }
            }
            Text(
                text = piece.ruby ?: " ",
                fontSize = rubySize,
                lineHeight = RUBY_LINE,
                fontFamily = family,
                letterSpacing = STORY_SPACING,
                maxLines = 1,
                softWrap = false,
                // Romaji is read, not glanced at like furigana, so it's full strength.
                color = if (piece.romaji) rubyColor else rubyColor.softened(RUBY_FADE),
                modifier = if (piece.drawsRuby(showRuby)) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
            )
            Text(
                text = base,
                fontSize = size,
                lineHeight = TEXT_LINE,
                fontFamily = family,
                letterSpacing = STORY_SPACING,
                softWrap = false,
                color = color,
                textDecoration = if (unknown) TextDecoration.Underline else null,
            )
            // Romaji also set tight, drawn instead where RubyFit says, so what's drawn is what was measured.
            if (n in tightDrawn && piece.romaji) {
                Text(
                    text = piece.ruby ?: " ",
                    fontSize = rubySize,
                    lineHeight = RUBY_LINE,
                    fontFamily = family,
                    letterSpacing = TIGHT_SPACING,
                    maxLines = 1,
                    softWrap = false,
                    color = rubyColor,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }, modifier) { measurables, _ ->
        // Each piece's reading over its text, placed as RubyFit says.
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = ArrayList<Placeable>()
        val bases = ArrayList<Placeable>()
        val tights = ArrayList<Placeable?>()
        var k = 0
        for ((n, piece) in pieces.withIndex()) {
            rubies += placed[k++]
            bases += placed[k++]
            tights += if (n in tightDrawn && piece.romaji) placed[k++] else null
        }
        val boxes = pieces.mapIndexed { n, piece -> piece.box(bases[n].width, rubies[n].width, showRuby, tights[n]?.width ?: 0) }
        val fit = if (amongEnglish) RubyFit.amongEnglish(boxes, size.toPx(), RubySides(after, before, push, pull, clear, limit, places))
        else RubyFit.word(boxes, size.toPx(), after, before, push, pull, clear, limit)
        val places = fit.places
        val widths = fit.widths
        val rubyHeight = rubies.maxOfOrNull { it.height } ?: 0
        // How far each reading moves down its row, its baseline [rubyRise] above its text's.
        val drop = { ruby: Placeable, base: Placeable ->
            if (rubyRise == null) 0 else rubyDrop(rubyHeight, base[FirstBaseline], ruby[FirstBaseline], rubyRise * size.toPx())
        }
        layout(fit.width, rubyHeight + (bases.maxOfOrNull { it.height } ?: 0)) {
            var x = 0
            pieces.indices.forEach { n ->
                val ruby = if (places[n].tight) tights[n]!! else rubies[n]
                val base = bases[n]
                // The reading centred on its text, which may overhang the kana beside it.
                val baseX = x + places[n].baseAt.roundToInt()
                ruby.placeRelative(baseX + (base.width - ruby.width) / 2 + places[n].shift.roundToInt(), drop(ruby, base))
                base.placeRelative(baseX, rubyHeight)
                x += widths[n]
            }
        }
    }
}

/** [pieces] in runs to draw as one: neighbouring pieces with no reading (bare kana and marks) together, the rest alone. */
private fun plainRuns(pieces: List<RubyPiece>): List<IntRange> = buildList {
    var start = 0
    for (k in 1..pieces.size) {
        val plain = { i: Int -> pieces[i].ruby == null && !pieces[i].romaji }
        if (k == pieces.size || !(plain(k - 1) && plain(k))) {
            add(start until k)
            start = k
        }
    }
}

/**
 * Whether a forms cell's words are all kanji with their readings showing, as a
 * number and its counter read a piece at a time (三 and 曲): then one reading
 * spans them ([JoinedWords]), since さん is wider than 三 and would push 曲 away.
 */
internal fun joinsReading(words: List<ReadingWord>) = words.size > 1 &&
    words.all { w -> w.kind == WordKind.WORD && w.surface.all(Kanjis::isKanji) && w.ruby.isNotEmpty() && w.ruby.all { it.ruby != null } }

/**
 * A forms cell's words with their readings joined into one, さんきょく over
 * 三曲, in plain ink. Each word is still tapped and held on its own. Where a
 * word's reading is hidden (you know it well), the whole reading is, so it
 * never shows over half the pair.
 */
@Composable
internal fun JoinedWords(
    words: List<ReadingWord>,
    reading: StoryReading,
    size: TextUnit,
    rubySize: TextUnit,
    family: FontFamily,
    marked: (Int) -> Boolean,
    onTap: (Int) -> Unit,
    onHold: (Int) -> Unit,
) {
    val seal = MaterialTheme.colorScheme.primary
    val color = LocalContentColor.current
    val shown = words.all { reading.showsRuby(it) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            words.joinToString("") { w -> w.ruby.joinToString("") { it.ruby.orEmpty() } },
            fontSize = rubySize,
            lineHeight = RUBY_LINE,
            fontFamily = family,
            letterSpacing = STORY_SPACING,
            maxLines = 1,
            softWrap = false,
            color = color.softened(RUBY_FADE),
            modifier = if (shown) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        )
        Row {
            words.forEachIndexed { i, word ->
                var m = Modifier.storyWordGestures({ onTap(i) }, { onHold(i) })
                if (marked(i)) m = Modifier.background(seal.copy(alpha = HIGHLIGHT), WashiShape).then(m)
                Text(word.surface, fontSize = size, lineHeight = TEXT_LINE, fontFamily = family, letterSpacing = STORY_SPACING, softWrap = false, color = color, modifier = m)
            }
        }
    }
}

internal val ReaderFont.family: FontFamily
    get() = when (this) {
        ReaderFont.SANS -> Gothic
        ReaderFont.SERIF -> Mincho
        ReaderFont.ROUNDED -> Maru
    }

private val ReaderFont.label: String
    get() = when (this) {
        ReaderFont.SANS -> "Sans"
        ReaderFont.SERIF -> "Serif"
        ReaderFont.ROUNDED -> "Rounded"
    }

/** What a screen reader calls each of [ReaderStyle.SIZES], which all show あ. */
private val SIZE_NAMES = listOf("Small", "Medium", "Large", "Largest")

/** The reader's settings, laid out to fit the pane without scrolling. Changes apply as you tap. */
@Composable
internal fun ReaderMenu(style: ReaderStyle, onChange: (ReaderStyle) -> Unit, direction: Boolean, directionNew: Boolean, directionOpen: Boolean = true, directionKana: Boolean = false) {
    val scroll = if (largeText()) Modifier.scrollWithFade(rememberScrollState()) else Modifier
    // The line under a Direction row that waits (#2194) needs the room the rows' gaps have, as the pane doesn't scroll.
    val locked = direction && !directionOpen
    Column(
        Modifier.fillMaxSize().then(scroll).padding(horizontal = 20.dp, vertical = if (locked && !largeText()) 4.dp else 12.dp),
        // Two rows (Size and Font) spread over the pane left a hole between them at normal text (#1836): they sit together, in its middle.
        verticalArrangement = if (largeText()) Arrangement.spacedBy(8.dp) else Arrangement.spacedBy(if (locked) 4.dp else 10.dp, Alignment.CenterVertically),
    ) {
        MenuRow("Size") {
            ReaderStyle.SIZES.forEachIndexed { i, size ->
                MenuOption(style.size == size, { onChange(style.copy(size = size)) }) {
                    // Each step a little bigger, as a sample; the real sizes wouldn't fit the buttons.
                    Text(
                        "あ",
                        fontFamily = style.font.family,
                        fontSize = (13 + 3 * i).sp,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = SIZE_NAMES[i] },
                    )
                }
            }
        }
        MenuRow("Font") {
            for (font in ReaderFont.entries) {
                MenuOption(style.font == font, { onChange(style.copy(font = font)) }) {
                    Text(font.label, fontFamily = font.family, fontSize = 15.sp, maxLines = 1)
                }
            }
        }
        // The row is always there (#2200). Vertical can't be picked until the N5 stories are done (#2194), or, past
        // them, until every kana you learn has been clear (romaji doesn't sit well beside a column), with why under it.
        if (direction) Column {
            MenuRow("Direction", new = directionNew && directionOpen) {
                MenuOption(!style.vertical, { onChange(style.copy(vertical = false)) }) {
                    Text("Horizontal", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                MenuOption(style.vertical, { onChange(style.copy(vertical = true)) }, enabled = directionOpen, waits = if (directionOpen) null else if (directionKana) VerticalReading.KANA_SHORT else VerticalReading.LOCKED_SHORT) {
                    Text("Vertical", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
            if (!directionOpen) {
                Text(
                    // At large text the short line, which fits under the row on the pane's first screen.
                    if (directionKana) (if (largeText()) VerticalReading.KANA_SHORT else VerticalReading.KANA_LINE)
                    else if (largeText()) VerticalReading.LOCKED_SHORT else VerticalReading.LOCKED_LINE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = if (largeText()) 0.dp else 78.dp, top = 2.dp).testTag(VERTICAL_LOCKED),
                )
            }
        }
    }
}

/** The line under the reader menu's Direction row while vertical text waits for the N5 stories (#2194), for tests. */
internal const val VERTICAL_LOCKED = "vertical-locked"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuRow(label: String, new: Boolean = false, options: @Composable RowScope.() -> Unit) {
    val name: @Composable () -> Unit = {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (new) Text("New", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
    // At large text the options wrap after the label rather than cut their words short.
    if (largeText()) FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.align(Alignment.CenterVertically).padding(end = 4.dp)) { name() }
        options()
    } else Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.width(72.dp)) { name() }
        options()
    }
}

/** One choice in a menu row: ink when chosen, an ink outline when not, like a chip. */
@Composable
internal fun RowScope.MenuOption(
    selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, waits: String? = null, content: @Composable () -> Unit,
) {
    // One that can't be picked yet is the app's "not yet" (#2194): muted ink, still readable, in a dashed outline, as a
    // kana not started is on the chart; a screen reader says why ([waits]) on it.
    val ink = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val size = if (largeText()) Modifier.heightIn(min = 38.dp).widthIn(min = 56.dp) else Modifier.weight(1f).height(38.dp)
    Box(
        size
            .clip(WashiShape)
            .background(if (selected) ink else Color.Transparent)
            .then(
                if (enabled) Modifier.border(1.dp, ink, WashiShape)
                else Modifier.drawBehind {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    drawOutline(WashiShape.createOutline(this.size, layoutDirection, this), ink, style = Stroke(1.dp.toPx(), pathEffect = dash))
                },
            )
            .selectable(selected = selected, onClick = onClick, enabled = enabled, role = Role.RadioButton)
            .then(if (waits != null) Modifier.semantics { stateDescription = waits } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (selected) MaterialTheme.colorScheme.surface else ink) {
            Box(Modifier.padding(horizontal = if (largeText()) 8.dp else 0.dp)) { content() }
        }
    }
}
