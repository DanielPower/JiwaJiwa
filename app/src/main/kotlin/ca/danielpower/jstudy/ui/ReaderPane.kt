package ca.danielpower.jstudy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.StoryGloss
import ca.danielpower.jstudy.core.NoteFlow
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarPoint
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.Kinsoku
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.RubyPlace
import ca.danielpower.jstudy.core.WordHead
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.drawsRuby
import ca.danielpower.jstudy.core.shownLabel
import ca.danielpower.jstudy.core.unexplainedConjugation
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.levelLabel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val NO_TRANSLATION = "There's no translation saved for this story."

/**
 * A sentence's English, or why there isn't any. Centred in the pane when it
 * fits, from the top when it scrolls. [onPlay], when the sentence can be
 * read aloud, puts a speaker at the top that plays only it.
 */
@Composable
internal fun SentenceCard(translation: String?, onPlay: (() -> Unit)?, speaker: (@Composable () -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 20.dp, end = 20.dp, top = if (onPlay != null) 40.dp else 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            // Who's speaking, where the line has no name over it.
            speaker?.invoke()
            Text(
                translation ?: NO_TRANSLATION,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                color = if (translation == null) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
            )
        }
        if (onPlay != null) {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 8.dp)
                    .clip(WashiShape)
                    .clickable(role = Role.Button, onClick = onPlay)
                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Play this sentence", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Icon(WashiIcons.Sound, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** The speaker of the sentence in the pane, set as the story sets a name, above its English. */
@Composable
internal fun SentenceSpeaker(label: List<ReadingWord>, reading: StoryReading, family: FontFamily) {
    val style = TextStyle(fontSize = 17.sp, lineHeight = NAME_LINE, fontFamily = family)
    Box(Modifier.testTag(SENTENCE_SPEAKER).padding(bottom = 2.dp)) {
        SpeakerLabel(label, reading, style, 10.sp, family, speakerColor(), hangs = false)
    }
}

internal const val SENTENCE_SPEAKER = "sentence-speaker"

/**
 * A chapter's note, opened from its marker: English the reader might want
 * beside the story. Its Japanese has furigana and romaji as the story's
 * words do, so a beginner can read what it explains; it's in plain ink and
 * isn't tapped, since the note has the pane a word would open in. A note
 * longer than the pane scrolls, and says so ([MoreCue]): cut off at a line's
 * end it reads as all there is (#1111).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoteCard(notes: List<List<LessonPiece>>, reading: StoryReading, family: FontFamily) {
    val size = 16.sp
    // Larger than a story's ratio would give at this size, so romaji stays readable.
    val rubySize = 10.sp
    // Each note opens at its top, not wherever the last one was left.
    val scroll = remember(notes) { ScrollState(0) }
    // Less than the padding under the note still to scroll hides none of it.
    val padding = 10.dp
    val slack = with(LocalDensity.current) { padding.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = with(LocalDensity.current) { maxHeight.toPx() }
        Column(
            Modifier.scrollWithFade(scroll, fade = 48.dp, slack = padding).heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = padding),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Tag("注 · Note", MaterialTheme.washi.plum)
            for ((n, pieces) in notes.withIndex()) {
                if (n > 0) Spacer(Modifier.height(8.dp))
                NoteLine(pieces, reading.noteRuns, reading, size, lineHeight = 22.sp, rubySize, family)
            }
        }
        // Not before it's measured, when the furthest it scrolls is still unknown.
        val more by remember(scroll) { derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.maxValue - scroll.value > slack } }
        if (more) {
            val scope = rememberCoroutineScope()
            MoreCue(Modifier.align(Alignment.BottomEnd)) { scope.launch { scroll.animateScrollBy(page * 0.7f) } }
        }
    }
}

/**
 * A paragraph of English with Japanese in it, the Japanese read as the run of [runs] each piece names and drawn with
 * furigana and romaji as the story's words are ([NoteJapanese]), in plain ink and not tapped: a chapter's note, or a
 * grammar point's in the word pane (#1693). A screen reader has it as one stop, its Japanese said by its readings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteLine(
    pieces: List<LessonPiece>,
    runs: List<List<ReadingWord>>,
    reading: StoryReading,
    size: TextUnit,
    lineHeight: TextUnit,
    rubySize: TextUnit,
    family: FontFamily,
    /** The English's style, at [size] and [lineHeight]: the text's own unless given. */
    english: TextStyle = LocalTextStyle.current,
    keepsRoom: Boolean = true,
    romajiPad: Float = 0f,
) {
    val englishStyle = english.merge(fontSize = size, lineHeight = lineHeight)
    // The Japanese run piece [k] is, read, if any.
    fun runOf(k: Int) = (pieces.getOrNull(k) as? LessonPiece.Japanese)?.let { runs.getOrNull(it.run) }.orEmpty()
    // One stop a paragraph, not one a word or punctuation mark.
    val said = remember(pieces, runs) { spokenNote(pieces, runs) }
    val children = remember(pieces, runs) { NoteFlow.note(pieces) { runOf(it).isNotEmpty() } }
    // Broken as the reader breaks a line, so no line starts with 。 or a small kana: the word before goes down with it (#1838).
    KinsokuFlow(Modifier.fillMaxWidth().readAsOne(said, emptyList(), {})) {
        for ((n, child) in children.withIndex()) {
            val k = child.japanese
            if (k == null) {
                if (NoteFlow.namedMark(child.text)) NamedMark(child.text, englishStyle, family, Modifier.flowText(child.shown))
                else Text(child.text, style = englishStyle, modifier = Modifier.flowText(child.shown))
                continue
            }
            val words = runOf(k)
            Row(Modifier.flowText(child.shown), verticalAlignment = Alignment.Bottom) {
                if (child.lead.isNotEmpty()) Text(child.lead, style = englishStyle)
                NoteJapanese(
                    words.mapIndexed { i, word -> reading.pieces(words, i).map { it to reading.showsRuby(word) } },
                    size, rubySize, family,
                    // English on either side: a wide reading may overhang it, as it would a kana (#1170).
                    before = n > 0, after = child.tail.isNotEmpty(),
                    lineHeight = lineHeight,
                    keepsRoom = keepsRoom,
                    romajiPad = romajiPad,
                )
                if (child.tail.isNotEmpty()) Text(child.tail, style = englishStyle)
            }
        }
    }
}

/**
 * A note's Japanese, its [words]' pieces each with its reading over it if it shows ([RubyPiece.drawsRuby]), placed as
 * [RubyFit] places a story word's: a reading wider than its text overhangs the kana beside it, and the
 * English [before] and [after] it, rather than pushing the text apart ("お客様, a guest", #1170). The words are set as a
 * story's line is ([RubyFit.amongEnglish]): two readings that meet make room for each other rather than spread the kanji apart
 * (仕事中, #1511), and a word's last reading keeps clear of the next word's, so two words' romaji never read as one (#1310).
 * Each reading is drawn where that moves it, so a number read a piece at a time (三十万) stays whole (#1692).
 *
 * With [wraps], as a grammar point's example in the word pane is (#1693), it breaks between words where its line is
 * full, by the story's line-break rules ([Kinsoku]), each line set as above. Without, it's one line, as a note's run of
 * Japanese among English is. Unless it [keepsRoom], a line with no reading showing has no room for one over it, so a
 * grammar point's note and example are no taller for a reader who needs no readings there.
 */
@Composable
private fun NoteJapanese(
    words: List<List<Pair<RubyPiece, Boolean>>>,
    size: TextUnit,
    rubySize: TextUnit,
    family: FontFamily,
    before: Boolean,
    after: Boolean,
    lineHeight: TextUnit = 22.sp,
    wraps: Boolean = false,
    keepsRoom: Boolean = !wraps,
    romajiPad: Float = 0f,
) {
    val color = LocalContentColor.current
    val pieces = words.flatten()
    Layout({
        for ((p, showRuby) in pieces) {
            Text(
                p.ruby ?: " ",
                fontSize = rubySize,
                lineHeight = RUBY_LINE,
                fontFamily = family,
                maxLines = 1,
                softWrap = false,
                color = if (p.romaji) color else color.softened(RUBY_FADE),
                modifier = if (p.drawsRuby(showRuby)) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
            )
            Text(p.base, fontSize = size, lineHeight = lineHeight, fontFamily = family, softWrap = false)
        }
    }) { measurables, constraints ->
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = placed.filterIndexed { k, _ -> k % 2 == 0 }
        val bases = placed.filterIndexed { k, _ -> k % 2 == 1 }
        // English has nothing above it, so a reading may run a whole character over it; a kana still
        // takes only half of its own width ([RubyFit]).
        val reach = size.toPx() * 2
        // Romaji set wider than it's drawn keeps [romajiPad] ems of its own size clear of the readings beside it, so two
        // words' romaji read as two where the readings are large beside the text (a grammar card's, #1693).
        val pad = rubySize.toPx() * romajiPad
        val boxes = pieces.mapIndexed { n, (p, showRuby) -> p.box(bases[n].width, rubies[n].width + if (p.romaji) pad.roundToInt() else 0, showRuby) }
        // The words set as a story's line is, overhanging the bare kana or English either side, and two readings that
        // meet moving apart rather than the kanji under them (#1511).
        val ends = words.runningFold(0) { at, word -> at + word.size }
        val own = words.indices.map { w -> boxes.subList(ends[w], ends[w + 1]) }
        fun set(from: Int, until: Int) = RubyFit.amongEnglish(
            own.subList(from, until), size.toPx(),
            before = if (before && from == 0) reach else 0f, after = if (after && until == words.size) reach else 0f,
        ).flatMap { it.places }
        // Each line's first and last word, and its pieces placed.
        val lines = ArrayList<Pair<IntRange, List<RubyPlace>>>()
        if (!wraps || !constraints.hasBoundedWidth) lines += (words.indices) to set(0, words.size)
        else {
            var from = 0
            while (from < words.size) {
                var until = from + 1
                var places = set(from, until)
                while (until < words.size) {
                    val longer = set(from, until + 1)
                    val text = { w: Int -> words[w].joinToString("") { it.first.base } }
                    // Closing punctuation stays on the line it closes, even past its end, as a story's does.
                    val fits = longer.sumOf { it.width.toDouble() } <= constraints.maxWidth || Kinsoku.mayHang(text(until))
                    if (!fits && Kinsoku.mayBreak(text(until - 1), text(until))) break
                    until++
                    places = longer
                }
                lines += (from until until) to places
                from = until
            }
        }
        val baseHeight = bases.maxOfOrNull { it.height } ?: 0
        val rubyHeight = rubies.maxOfOrNull { it.height } ?: 0
        // A chapter note's run keeps the room over it, so its lines are evenly spaced whatever shows.
        val rubyRoom = lines.map { (range, _) ->
            if (keepsRoom || (ends[range.first] until ends[range.last + 1]).any { pieces[it].first.drawsRuby(pieces[it].second) }) rubyHeight else 0
        }
        val lineWidths = lines.map { (_, places) -> places.sumOf { it.width.roundToInt() } }
        // A wrapped line's closing mark may hang past the line's end, as in a story; reported no wider than the line, so
        // it hangs to the right rather than the whole being centred over the overflow.
        val width = (lineWidths.maxOrNull() ?: 0).let { if (wraps) it.coerceAtMost(constraints.maxWidth) else it }
        layout(width, lines.indices.sumOf { rubyRoom[it] + baseHeight }) {
            var y = 0
            for ((l, line) in lines.withIndex()) {
                val (range, places) = line
                var x = 0
                for ((i, n) in (ends[range.first] until ends[range.last + 1]).withIndex()) {
                    val baseX = x + places[i].baseAt.roundToInt()
                    rubies[n].placeRelative(baseX + (bases[n].width - rubies[n].width) / 2 + places[i].shift.roundToInt(), y + rubyRoom[l] - rubyHeight)
                    bases[n].placeRelative(baseX, y + rubyRoom[l])
                    x += places[i].width.roundToInt()
                }
                y += rubyRoom[l] + baseHeight
            }
        }
    }
}

/**
 * "More ▾" at the foot of a pane with more below, over its faded text, so nothing moves to make room.
 * A tap scrolls on. It's only for the eye: a screen reader is given the whole note already.
 */
@Composable
private fun MoreCue(modifier: Modifier, onClick: () -> Unit) {
    val plum = MaterialTheme.washi.plum
    // The touch target is taller than the pill, which stays in the corner.
    Box(
        modifier
            .clearAndSetSemantics { testTag = MORE_CUE }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(end = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Text(
            "More ▾",
            style = MaterialTheme.typography.labelLarge,
            color = plum,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                .border(1.dp, plum, WashiShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

internal const val MORE_CUE = "more-cue"

/**
 * A note's 注 marker, at the end of the paragraph before the note, in
 * plum so it reads as neither a new word nor grammar. It fills [modifier]'s room,
 * which is all tappable, and is shaded while its note is open.
 */
@Composable
internal fun NoteMarker(textSize: TextUnit, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, family: FontFamily = Gothic) {
    val plum = MaterialTheme.washi.plum
    val shape = RoundedCornerShape(3.dp)
    Box(modifier.clickable(interactionSource = null, indication = null, onClickLabel = "Show note", role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            "注",
            fontSize = textSize * MARKER_RATIO,
            lineHeight = textSize * MARKER_RATIO * 1.25f,
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            color = plum,
            softWrap = false,
            modifier = Modifier
                // Said as what it is: on its own, 注 is only a character.
                .clearAndSetSemantics { contentDescription = "Note" }
                .background(if (open) plum.copy(alpha = 0.18f) else Color.Transparent, shape)
                .border(MARKER_BORDER, plum, shape)
                .padding(horizontal = MARKER_PADDING),
        )
    }
}

/**
 * The open word's card: its meanings, conjugation and grammar, and what to do with it.
 * A word's grammar points are named in its conjugation line, and one tapped there
 * takes the card's place until you go back.
 */
@Composable
internal fun WordCard(
    word: ReadingWord,
    reading: StoryReading,
    forgotten: Set<Long>,
    onForgot: (Long) -> Unit,
    onLesson: (Long) -> Unit,
    onEntry: (Long) -> Unit,
    onSay: (String) -> Unit,
    followed: GrammarPoint?,
    onFollow: (GrammarPoint?) -> Unit,
    /**
     * A line saying what the card is for, on a word opened on its own ([TAP_INTRO]). At its foot, or at large
     * text at its top, as the foot is below the pane's fold there (#1509).
     */
    hint: String? = null,
) {
    // The word you learn, whose status this is ("New", mastery, "I forgot this") and whose page "Full entry" opens.
    val entry = word.wordId?.let { reading.words[it] }
    // The entry it's read as, for its heading and meanings: 一緒 in 一緒だね is 一緒, "(doing) together", learned as 一緒に (#1362).
    val shown = reading.shownEntry(word)
    // A particle or ending on its own: the card explains its grammar and has no dictionary entry.
    val grammarOnly = word.kind == WordKind.GRAMMAR
    val points = word.grammar.map { it.point }.distinctBy { it.id }
    // The topic's page, unless that's the page you're on.
    fun lessonFor(point: GrammarPoint): (() -> Unit)? = reading.lessons[point.id]?.takeIf { it != reading.story.id }?.let { id -> { onLesson(id) } }
    val head = reading.paneHead(word)
    val title = if (grammarOnly) word.surface else head.title
    val kana = head.reading
    followed?.let { point ->
        BackHandler { onFollow(null) }
        GrammarCard(point, reading, back = title, onBack = { onFollow(null) }, onLesson = lessonFor(point))
        return
    }
    if (grammarOnly && points.isNotEmpty()) {
        ParticleCard(points, reading, ::lessonFor)
        return
    }
    val large = largeText()
    // Always from the top, so the title line and its buttons sit in the same place for every word.
    PaneCard(large, top = 4.dp) {
        val hintLine: @Composable (Modifier) -> Unit = { modifier ->
            val body = MaterialTheme.typography.bodyMedium
            // Set closer at large text, so the word and its meaning still show under it on a narrow phone.
            val style = if (large) body.copy(lineHeight = 1.25.em) else body
            if (hint != null) Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
        }
        if (large) hintLine(Modifier.padding(end = 16.dp))
        val heading: @Composable RowScope.() -> Unit = {
            val middle = Modifier.align(Alignment.CenterVertically)
            // Said once, in Japanese, by its reading (来た is きた), as the line it's from is (#858).
            val said = if (grammarOnly) title else kana
            WholeHeadword(title, middle.japaneseSpeech(said))
            if (!grammarOnly && kana != title) {
                Text(kana, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = middle.clearAndSetSemantics {})
            }
            head.alsoWritten?.takeIf { !grammarOnly && head.dictionary == null && !reading.warmUp }?.let {
                Text("also $it", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = middle)
            }
            // A particle on its own isn't said as it is in a sentence (は is wa), so it has no button.
            if (!grammarOnly) SayButton(middle, "Say $kana") { onSay(kana) }
        }
        // The word's dictionary page, where there is one.
        val fullEntry: @Composable () -> Unit = {
            if (entry != null) {
                PaneButton(onClick = { onEntry(entry.id) }) {
                    Text("Full entry →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly("Full entry →"))
                }
            }
        }
        // At large text the title row is only the word, its reading and speaker, so the first meaning
        // follows it on screen; "Full entry" and the status wait under that meaning (#953).
        // The word is never broken inside (#1980): where its reading doesn't fit beside it, the reading and speaker go
        // under it, and only a word too wide for the line shrinks.
        if (large) PaneRow(wraps = true, spacing = 12.dp) {
            heading()
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PaneRow(wraps = true, spacing = 12.dp, content = heading) }
            fullEntry()
        }
        // Under the title, not at the foot of the meanings, so a long entry never cuts it off.
        // A name (さん, 成田) is never a word to learn, even with a dictionary entry: finishing doesn't start it.
        val name = word.kind == WordKind.NAME
        // Nor is あ (#1116), so no "New, joins your reviews" either; it keeps its meanings, as any word does.
        val notLearned = name || NotReviewed.has(word.wordId)
        // A warm-up has no status line: its reader can't read the kanji it would give, and "New" suggests something to learn.
        val statusLine: @Composable () -> Unit = {
            if (entry != null && !reading.warmUp && !(notLearned && reading.statuses[entry.id] == null && !LocalShowLevels.current && head.dictionary == null)) {
                val status = reading.statuses[entry.id]
                // A conjugated word's dictionary form leads the line: the mastery and meanings are its.
                val form = head.dictionary?.takeIf { !grammarOnly }?.let { base ->
                    listOfNotNull("from $base", head.dictionaryReading, head.alsoWritten?.let { "also $it" }).joinToString(" ") + "  ·  "
                } ?: head.alsoRead?.takeIf { !grammarOnly }?.let { "also $it  ·  " }
                // The word it's learned as, whose card this status is: "learned as 一緒に" under 一緒. Not
                // "learned as 何" under 何, read なん.
                val learned = word.lemma.takeIf { word.entry != null && it != head.title }?.let { "learned as $it  ·  " }
                val from = form.orEmpty() + learned.orEmpty()
                PaneRow(wraps = large) {
                    val level = heldDots(from + if (LocalShowLevels.current) levelLabel(entry.jlpt) + "  ·  " else "")
                    val stageColor = masteryColor(status?.mastery ?: 0)
                    Text(
                        when {
                            // A story's words you haven't started join your reviews when you finish it; a grammar page has none.
                            status == null && notLearned -> AnnotatedString(level.removeSuffix(heldDots("  ·  ")))
                            status == null -> AnnotatedString(level + "New" + if (reading.lesson == null) ", joins your reviews when you finish" else "")
                            status.suspended -> AnnotatedString(level + "Suspended")
                            status.state == CardState.NEW -> AnnotatedString(level + "New")
                            // Named in its own color, so a word that isn't red says what it is instead.
                            else -> buildAnnotatedString {
                                append(level)
                                withStyle(SpanStyle(color = stageColor, fontWeight = FontWeight.Bold)) {
                                    append(MasteryRules.stage(status.mastery).label)
                                }
                                append(heldDots(MasteryRules.stageDetail(status.mastery, readingHidden = reading.readingHidden(word))))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = if (large) Modifier.align(Alignment.CenterVertically) else Modifier.weight(1f, fill = false),
                    )
                    // A word you're reviewing can be marked forgotten: one Wrong review when you finish, never just for tapping it.
                    if (status != null && status.state == CardState.REVIEW && !status.suspended && reading.lesson == null) {
                        Spacer(Modifier.width(8.dp))
                        if (entry.id in forgotten) {
                            Text("✓ Forgot", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PaneButton(onClick = { onForgot(entry.id) }) {
                                Text("Undo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                        } else {
                            PaneButton(onClick = { onForgot(entry.id) }) {
                                Text("I forgot this", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
        if (!large) statusLine()
        PaneBody(large, spacing = 4.dp) {
            val detail: @Composable () -> Unit = {
                // While a kana in it isn't clear, its sounds: the answer to a kana you're learning, a tap away.
                // A changed form's follow its dictionary form's (ku · ru → ki · ta), unless that needs a second line.
                if (!grammarOnly) {
                    val single = Romaji.pane(kana, reading.unclearKana)
                    val both = head.dictionary?.let { Romaji.pane(kana, reading.unclearKana, from = head.dictionaryReading ?: it) }
                    var fits by remember(word) { mutableStateOf(true) }
                    (if (fits) both ?: single else single)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            onTextLayout = { layout -> if (layout.hasVisualOverflow) fits = false },
                            modifier = Modifier.saidPlainly(it),
                        )
                    }
                }
                if (!grammarOnly && points.isNotEmpty()) {
                    GrammarLinks(word, title, points, onOpen = onFollow)
                } else if (word.conjugated) {
                    Text(
                        (if (word.surface != title) "${word.surface}: " else "") + word.shownConjugation.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            // At large text what the first meaning pushes down: the entry link, the status, the sounds and grammar.
            val late: @Composable () -> Unit = {
                if (large) {
                    PaneRow(wraps = true) { fullEntry() }
                    statusLine()
                }
                detail()
            }
            if (!large) detail()
            val gloss = reading.names[word.surface]?.takeIf { name }
            if (gloss != null) {
                // A name says what it is (成田: Narita, Tokyo's main international airport), set as a meaning is.
                MeaningLine(null, gloss, compact = true)
                if (large) late()
            } else if (shown == null) {
                if (!grammarOnly) Text(
                    when {
                        word.kind != WordKind.NAME -> "Not in the dictionary"
                        // Numbers in digits are themselves; every other name has a line (StoryCheck).
                        word.surface.all(Char::isDigit) -> "A number"
                        else -> "A name"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (large) late()
            } else {
                // The chapter's sense first, unnumbered, as "Here:" (#1035); the rest keep the word page's numbers.
                // An empty numeral keeps the lead's text in line with the numbered senses under it.
                val senses = reading.paneSenses(shown, word)
                senses.forEachIndexed { n, (i, glosses) ->
                    val mark = StoryGloss.paneMark(i, senses.size, first = n == 0)
                    val numeral = (mark as? StoryGloss.PaneMark.Number)?.number?.let(::numeral) ?: "".takeIf { mark == StoryGloss.PaneMark.Here }
                    val label = "Here:".takeIf { mark == StoryGloss.PaneMark.Here }
                    MeaningLine(numeral, glosses.joinToString("; "), compact = true, label = label)
                    if (large && n == 0) late()
                }
                if (large && senses.isEmpty()) late()
            }
            if (!large) hintLine(Modifier)
        }
    }
}

/**
 * The word pane's heading for [word]: as the story wrote it, 来た read きた, from 来る くる; ついに, also 遂に.
 * A changed one keeps its own entry's dictionary form: よかった, from 良い, learned as いい.
 */
internal fun StoryReading.paneHead(word: ReadingWord): WordHead {
    val shown = shownEntry(word)
    if (word.entry != null) return Headword.card(word.copy(lemma = shown?.display?.takeIf { word.conjugated } ?: word.surface), shown?.display, shown?.kana)
    val entry = word.wordId?.let { words[it] }
    return Headword.card(word, entry?.display, entry?.kana)
}

/** The word pane's headword size. */
internal val HEADWORD_SIZE = 22.sp

/**
 * The least the word pane's headword shrinks to (#1980), at any text size: its reading's size at text size 1.0, so it
 * never reads smaller than its reading does by default. The foundation's longest word, あけましておめでとうございます,
 * fits beside "Full entry" on a 360 dp phone at about 15 dp a character, and needs about 21 at 2.0, where it has the
 * line to itself.
 */
internal val HEADWORD_FLOOR = 14.dp

/** Whether the pane's headword was laid out whole, on one line with nothing cut off; for tests (#1980). */
val WholeLine = SemanticsPropertyKey<Boolean>("WholeLine")

/**
 * The word pane's headword, never broken inside (お願いしま over す, #1980). Wider than the pane, it shrinks to fit,
 * down to [HEADWORD_FLOOR]; only a word too long even at that wraps, as cutting it off would hide some of it.
 */
@Composable
private fun WholeHeadword(title: String, modifier: Modifier) {
    val density = LocalDensity.current
    var size by remember(title) { mutableStateOf(HEADWORD_SIZE) }
    var whole by remember(title) { mutableStateOf(true) }
    var fits by remember(title) { mutableStateOf(true) }
    Text(
        title,
        fontFamily = Gothic,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        softWrap = !fits,
        maxLines = if (fits) 1 else Int.MAX_VALUE,
        onTextLayout = { layout ->
            whole = layout.lineCount == 1 && !layout.hasVisualOverflow
            if (!fits) return@Text
            with(density) {
                // A word's width grows with its size in pixels; Android grows large sizes in sp by less (nonlinear
                // font scaling), so the size it would fill its room at is worked out in pixels, never over the usual.
                val natural = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                val room = layout.layoutInput.constraints.maxWidth.toFloat()
                val wanted = minOf(HEADWORD_SIZE.toPx(), size.toPx() * room / natural * 0.99f)
                when {
                    wanted < HEADWORD_FLOOR.toPx() -> { size = HEADWORD_FLOOR.toSp(); fits = false }
                    // Shrunk whenever it's cut off; grown back only by more than a pixel, so it settles.
                    natural > room || wanted > size.toPx() + 1f -> size = wanted.toSp()
                }
            }
        },
        modifier = Modifier.semantics { set(WholeLine, whole) }.then(modifier),
    )
}

/**
 * A particle or ending's card: its grammar points, the first in the title's
 * place. What you tapped is already marked in the text, so it isn't repeated.
 */
@Composable
private fun ParticleCard(points: List<GrammarPoint>, reading: StoryReading, lessonFor: (GrammarPoint) -> (() -> Unit)?) {
    val first = points.first()
    val large = largeText()
    PaneCard(large) {
        PaneRow(wraps = large, spacing = if (large) 12.dp else 0.dp) {
            Box(if (large) Modifier.align(Alignment.CenterVertically) else Modifier.weight(1f)) { PatternName(first, reading, 22.sp) }
            lessonFor(first)?.let { onLesson ->
                TextButton(onClick = onLesson) {
                    Text("Grammar lesson →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly("Grammar lesson →"))
                }
            }
        }
        HeldLine("Grammar" + if (LocalShowLevels.current) "  ·  " + levelLabel(first.level) else "", hold = ::heldDots) { shown, _ ->
            Text(shown, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PaneBody(large, spacing = 2.dp) {
            GrammarBody(first, reading)
            for (point in points.drop(1)) GrammarNote(point, reading, lessonFor(point))
        }
    }
}

/**
 * A word or grammar card filling the pane. Its heading stays put and the text under it
 * scrolls ([PaneBody]); with [large] text the heading is too tall for that, so it all scrolls.
 */
@Composable
private fun PaneCard(large: Boolean, top: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    val scroll = if (large) Modifier.scrollWithFade(rememberScrollState()) else Modifier
    Column(
        Modifier.fillMaxSize().then(scroll).padding(start = 20.dp, end = 4.dp, top = top, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** The text under a pane card's heading. */
@Composable
private fun ColumnScope.PaneBody(large: Boolean, spacing: Dp, content: @Composable ColumnScope.() -> Unit) {
    val scroll = if (large) Modifier else Modifier.weight(1f, fill = false).scrollWithFade(rememberScrollState())
    Column(scroll.padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
}

/** A row in a pane card, which [wraps] onto more lines at large text. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaneRow(wraps: Boolean, spacing: Dp = 0.dp, content: @Composable RowScope.() -> Unit) {
    if (wraps) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) { content() }
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing), content = content)
}

/**
 * Scrolls, fading out the last [fade] while there's more below, so a sense the pane cuts in half
 * reads as more to scroll to rather than as all there is (#302). [slack] is how much can be
 * left to scroll without any of it being text.
 */
internal fun Modifier.scrollWithFade(state: ScrollState, fade: Dp = 28.dp, slack: Dp = 0.dp, keepClear: () -> Float? = { null }, keepClearTop: () -> Float? = { null }): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (state.maxValue - state.value > slack.roundToPx()) {
            val f = fade.toPx().coerceAtMost(size.height / 2)
            val bottom = keepClear()
            val cut = fadeEnd(size.height, keepClearTop(), bottom)
            // A button cut by the foot stays solid: the fade ends above it (#1994).
            val end = cut ?: size.height
            val top = if (cut != null) (cut - f).coerceAtLeast(0f) else fadeTop(size.height, f, bottom)
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = top, endY = end),
                topLeft = Offset(0f, top),
                size = Size(size.width, end - top),
                blendMode = BlendMode.DstIn,
            )
        }
    }
    .verticalScroll(state)

/**
 * Where the fade at a scroll's foot starts in a view [height] tall: [fade] above the foot, or lower, under
 * [clearBottom], the foot of something it mustn't wash out (a lesson's Read button, #1832) that ends inside it.
 * Something that ends past the foot is cut off anyway, so it fades as the rest does.
 */
internal fun fadeTop(height: Float, fade: Float, clearBottom: Float?): Float {
    val top = height - fade
    return if (clearBottom != null && clearBottom > top && clearBottom < height) clearBottom else top
}

/**
 * Where the fade at a scroll's foot ends when something it mustn't wash out (a lesson's Read button, #1994) runs
 * from [clearTop] to [clearBottom] and the foot cuts it off: at its top, so it's drawn solid, not greyed. Null when
 * nothing is cut off, and the fade goes to the foot as usual.
 */
internal fun fadeEnd(height: Float, clearTop: Float?, clearBottom: Float?): Float? =
    if (clearTop != null && clearBottom != null && clearTop in 0f..height && clearBottom >= height) clearTop else null

/**
 * A word card's text button, as tall as its speaker rather than the 48dp
 * touch minimum, so a two-line first meaning still fits in the pane. Compose
 * still gives it 48dp to touch, past what's drawn, where its row leaves room.
 */
@Composable
internal fun PaneButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
        TextButton(onClick, Modifier.heightIn(min = 36.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), content = content)
    }
}

/**
 * A speaker that says a word's reading. A [label] with Japanese in it is said
 * with that in a Japanese voice, "Say にほん", as a content description can't
 * be marked Japanese and an English voice says kana wrong or not at all (#1792).
 * Drawn 36dp; Compose still gives it 48dp to touch where nothing else is (#1794).
 */
@Composable
internal fun SayButton(modifier: Modifier = Modifier, label: String, onClick: () -> Unit) {
    val said = WordSpeech.marked(label)
    Box(
        modifier.size(36.dp).clip(WashiShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { if (said.spanStyles.isEmpty()) contentDescription = label else text = said },
        contentAlignment = Alignment.Center,
    ) {
        Icon(WashiIcons.Sound, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
    }
}

/**
 * A word's conjugation line naming its grammar points, each a link to its
 * explanation: 食べたい: ～たい want to ›. It takes the place of the word's
 * conjugation labels, except those no point explains, which follow the links:
 * 切れちゃった: ～てしまう … › · past.
 */
@Composable
internal fun GrammarLinks(word: ReadingWord, title: String, points: List<GrammarPoint>, onOpen: (GrammarPoint) -> Unit) {
    val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold))
    // Where each part of the line is, so a screen reader can have it as a stop of its own.
    val parts = mutableListOf<Pair<IntRange, GrammarPoint?>>()
    val text = buildAnnotatedString {
        if (word.surface != title) append("${word.surface}: ")
        if (length > 0) parts += 0 until length to null
        points.forEachIndexed { i, point ->
            if (i > 0) append(heldDots("  ·  "))
            val start = length
            withLink(LinkAnnotation.Clickable(point.id, link) { onOpen(point) }) {
                append(wholeWords(point.pattern))
                withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" ${point.meaning} ›") }
            }
            parts += start until length to point
        }
        val rest = word.unexplainedConjugation()
        if (rest.isNotEmpty()) {
            append(heldDots("  ·  "))
            val start = length
            append(rest.joinToString(", ", transform = ::shownLabel))
            parts += start until length to null
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Box {
        // TalkBack reads a text's links as plain text, and double-tapping one does nothing (#675),
        // so each point is a button of its own laid over its link, and the rest plain text over theirs.
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            onTextLayout = { layout = it },
            modifier = Modifier.clearAndSetSemantics {},
        )
        val shown = layout ?: return@Box
        for ((range, point) in parts) {
            // On its first line only: a link that wraps would otherwise cover both lines in full, over the text before it.
            val line = shown.getLineForOffset(range.first)
            val end = minOf(range.last + 1, shown.getLineEnd(line, visibleEnd = true))
            val bounds = shown.getPathForRange(range.first, maxOf(end, range.first + 1)).getBounds()
            Box(
                Modifier
                    .offset { IntOffset(bounds.left.toInt(), bounds.top.toInt()) }
                    .size(with(LocalDensity.current) { DpSize(bounds.width.toDp(), bounds.height.toDp()) })
                    .clearAndSetSemantics {
                        if (point == null) this.text = AnnotatedString(text.text.substring(range).trim())
                        else {
                            this.text = WordSpeech.grammarLink(point)
                            role = Role.Button
                            onClick(WordSpeech.OPEN_GRAMMAR) { onOpen(point); true }
                        }
                    },
            )
        }
    }
}

/** A grammar point followed from a word's conjugation line, with ‹ [back] to the word. */
@Composable
private fun GrammarCard(point: GrammarPoint, reading: StoryReading, back: String, onBack: () -> Unit, onLesson: (() -> Unit)?) {
    val large = largeText()
    PaneCard(large) {
        PaneRow(wraps = large, spacing = 12.dp) {
            Text(
                "‹ $back",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onBack)
                    .clearAndSetSemantics {
                        text = AnnotatedString("Back to $back")
                        role = Role.Button
                        onClick { onBack(); true }
                    }
                    .padding(vertical = 6.dp),
            )
            PatternName(point, reading, 22.sp)
            GrammarLevel(point, onLesson, wraps = large)
        }
        PaneBody(large, spacing = 2.dp) {
            GrammarBody(point, reading)
        }
    }
}

/** A particle card's second or later grammar point: the pattern, what it means, an example, and [onLesson] for its topic's page. */
@Composable
private fun GrammarNote(point: GrammarPoint, reading: StoryReading, onLesson: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val large = largeText()
        Box(Modifier.padding(top = 4.dp)) {
            PaneRow(wraps = large, spacing = 12.dp) {
                PatternName(point, reading, 17.sp)
                GrammarLevel(point, onLesson, wraps = large)
            }
        }
        GrammarBody(point, reading)
    }
}

/** "Grammar · N5" (just "Grammar" while levels are hidden), filling the row, and the Grammar lesson → link when there's a page for it. */
@Composable
private fun RowScope.GrammarLevel(point: GrammarPoint, onLesson: (() -> Unit)?, wraps: Boolean) {
    HeldLine(
        "Grammar" + if (LocalShowLevels.current) "  ·  " + levelLabel(point.level) else "",
        if (wraps) Modifier.align(Alignment.CenterVertically) else Modifier.weight(1f),
        hold = ::heldDots,
    ) { shown, held ->
        Text(shown, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = held)
    }
    if (onLesson != null) {
        TextButton(onClick = onLesson) {
            Text("Grammar lesson →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly("Grammar lesson →"))
        }
    }
}

/** A grammar point's pattern as the pane heads it, with romaji over its kana while they aren't clear, as a word's sounds show. */
@Composable
private fun PatternName(point: GrammarPoint, reading: StoryReading, size: TextUnit) {
    WrittenJapanese(point.pattern, reading.unclearKana, size, Gothic, Modifier.readAsTitle(point.pattern, point.meaning), weight = FontWeight.Bold)
}

/**
 * A grammar point's meaning, note, example and the example's English. The Japanese in the note and the example
 * have furigana and romaji as the reader gives them you ([StoryReading.pointRuns], #1693): the reader's own
 * words, read at build time, decided by its own rules ([StoryReading.showsRuby], [StoryReading.pieces]).
 */
@Composable
private fun GrammarBody(point: GrammarPoint, reading: StoryReading) {
    // Said with the pattern over it ([PatternName]), so not again here.
    Text(point.meaning, fontSize = 16.sp, lineHeight = 21.sp, modifier = Modifier.clearAndSetSemantics {})
    val runs = reading.pointRuns[point.id]
    if (runs == null) {
        // Not read for this page (a point no word here carries): as written.
        Text(point.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(point.example, fontFamily = Gothic, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
    } else {
        val note = remember(point) { Lessons.pointNote(point) }
        val body = MaterialTheme.typography.bodyMedium
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
            NoteLine(note, runs, reading, body.fontSize, body.lineHeight, POINT_RUBY, Gothic, english = body, keepsRoom = false, romajiPad = POINT_ROMAJI_PAD)
        }
        val example = runs.getOrNull(note.count { it is LessonPiece.Japanese }).orEmpty()
        val said = remember(example) { spokenWords(example) }
        Box(Modifier.padding(top = 2.dp).readAsOne(said, emptyList(), {})) {
            NoteJapanese(
                example.indices.map { i -> reading.pieces(example, i).map { it to reading.showsRuby(example[i]) } },
                15.sp, POINT_RUBY, Gothic, before = false, after = false, lineHeight = 20.sp, wraps = true, romajiPad = POINT_ROMAJI_PAD,
            )
        }
    }
    Text(point.exampleMeaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The reading's size over a grammar point's Japanese: as over a note's, larger than a story's ratio, so romaji stays readable. */
private val POINT_RUBY = 10.sp

/**
 * Extra room kept between a grammar card's romaji and the reading beside it, in ems of [POINT_RUBY]: about a space.
 * [RubyFit.GAP] is an eighth of the text's em, enough for a story's small readings, but at two thirds of the text's
 * size "sakura" and "o" over 桜を read as one word.
 */
private const val POINT_ROMAJI_PAD = 0.3f

