package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.LessonBlock
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.NoteFlow
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.RubySides
import ca.danielpower.jstudy.core.romajiPieces

/**
 * A grammar topic's page, laid out by core [Lessons]: its summary, the
 * examples with their English, the forms table after the first, a note or
 * two, and the rest folded under "More on …". Japanese anywhere on it is
 * read like a story's, so any word can be tapped, and words held for their
 * sentence's English. Opened before a chapter, it ends with a button into
 * the chapter; opened any other time, with lines from the chapters you've
 * read that use it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LessonPage(
    state: Screen.StoryReader,
    topic: GrammarTopic,
    size: Float,
    family: FontFamily,
    selected: Pair<Int, Int>?,
    lit: Set<Pair<Int, Int>>,
    washed: Set<Pair<Int, Int>>,
    spoken: Pair<Int, Int>?,
    onTap: (Pair<Int, Int>) -> Unit,
    onHold: (Pair<Int, Int>) -> Unit,
    onBlank: () -> Unit,
    onRead: () -> Unit,
    onPlayLine: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onTildeShown: () -> Unit = {},
    covered: Dp = 0.dp,
    focus: Pair<Int, Int>? = null,
    seen: LessonSeen? = null,
) {
    val reading = state.reading
    val blocks = remember(topic) { Lessons.blocks(topic) }
    // What ～ means opens the first page that has one (#832); after that it folds under a row at the foot.
    val tilde = remember(topic) { Lessons.tildeNote(topic) }
    val tildeFirst = !state.tildeSeen
    var tildeOpen by remember(topic.id) { mutableStateOf(false) }
    if (tilde != null && tildeFirst) LaunchedEffect(topic.id) { onTildeShown() }
    // At large text the Japanese stops growing at 1.3 times while the English goes on, so a 2.0 reader
    // still meets the summary and the start of the lead on the first screen (#1100). 1 up to 1.3.
    val cap = japaneseCap(LocalDensity.current.fontScale)
    val jaSize = size * cap
    // Furigana and romaji at the reader's size, even over the smaller prose and tables: the
    // readings (the こ of 来ない) are what a lesson is there to show.
    val rubySize = (jaSize * RUBY_RATIO).sp
    var more by remember(topic.id) { mutableStateOf(false) }

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // The words at place [p] (a paragraph, or one of the reading's extras), set for the [lines] they were broken into
    // ([lineSides]) as a story's line is, [at] the first's place among them, English [before] or [after] them giving
    // their readings room on its line (#1511). Before it's broken, and in a table, which works out its own [afters]
    // and [clears], each keeps its last reading clear of the next one's.
    @Composable
    fun Words(
        p: Int, words: List<ReadingWord>, textSize: Float, plain: Boolean = false, cue: Boolean = false, ruby: TextUnit = rubySize,
        afters: List<Float> = emptyList(), clears: List<Float>? = null,
        lines: FlowLines? = null, at: Int = 0, english: EnglishAround? = null,
    ) {
        val measure = { text: String, style: TextStyle -> measurer.measure(text, style, softWrap = false).size.width }
        val sides = remember(reading, words, textSize, ruby, family, density, afters, clears, lines, at, english) {
            val em = with(density) { textSize.sp.toPx() }
            when {
                lines != null && clears == null -> reading.lineSides(words, textSize.sp, ruby, family, em, lines, at, english ?: EnglishAround(at, at + words.size, false, false), measure)
                else -> {
                    val kept = clears ?: reading.clears(words, textSize.sp, ruby, family, em, measure)
                    words.indices.map { RubySides(afters.getOrElse(it) { 0f }, 0f, null, 0f, kept.getOrElse(it) { 0f }) }
                }
            }
        }
        words.forEachIndexed { i, word ->
            Box(Modifier.flowText(word.surface)) {
                // A word too wide for its line is drawn shrunk to fit one, as the reader draws it (#1346, #1787).
                Shrunk(lines?.scale(at + i) ?: 1f) {
                    StoryWord(
                        word = word,
                        next = words.getOrNull(i + 1),
                        previous = words.getOrNull(i - 1),
                        // Said with the paragraph, line or cell it's part of ([readAsOne]), never as a stop of its own.
                        heard = null,
                        reading = reading,
                        selected = selected == (p to i),
                        lit = (p to i) in lit,
                        washed = (p to i) in washed,
                        spoken = spoken == (p to i),
                        onTap = { if (word.tappable()) onTap(p to i) else onBlank() },
                        onHold = { onHold(p to i) },
                        size = textSize.sp,
                        rubySize = ruby,
                        family = family,
                        plain = plain,
                        cue = cue && word.tappable(),
                        after = sides[i].after,
                        before = sides[i].before,
                        push = sides[i].push,
                        pull = sides[i].pull,
                        clear = sides[i].clear,
                        amongEnglish = english != null && (english.from < at || english.until > at + words.size),
                        places = sides[i].places,
                    )
                }
            }
        }
    }

    // A screen reader's look-up opens the word, and unlike a second tap never closes it again.
    val lookUp = { key: Pair<Int, Int> -> if (selected != key) onTap(key) }

    // English with its Japanese read as words: run n is extra n.
    @Composable
    fun Rich(pieces: List<LessonPiece>, style: TextStyle, color: Color = Color.Unspecified) {
        val runs = pieces.filterIsInstance<LessonPiece.Japanese>()
        val said = buildAnnotatedString {
            for (piece in pieces) {
                val run = (piece as? LessonPiece.Japanese)?.let { reading.extra.getOrNull(it.run) }
                append(if (run.isNullOrEmpty()) spokenText((piece as? LessonPiece.English)?.text ?: (piece as LessonPiece.Japanese).text) else spokenWords(run))
            }
        }
        val words = runs.flatMap { lookUps(reading.paragraphs.size + it.run, reading.extra.getOrNull(it.run).orEmpty()) }
        // Each piece's first place among the flow's children: a word of English or of Japanese each.
        val starts = remember(pieces, reading.extra) {
            pieces.runningFold(0) { at, piece ->
                val run = (piece as? LessonPiece.Japanese)?.let { reading.extra.getOrNull(it.run) }
                at + NoteFlow.lesson(piece, run?.map { it.surface }).size
            }
        }
        // The pieces drawn as Japanese words, whose readings share the English between them.
        val japanese = pieces.indices.filter { k -> (pieces[k] as? LessonPiece.Japanese)?.let { reading.extra.getOrNull(it.run) }?.isNotEmpty() == true }
        KinsokuLines(Modifier.fillMaxWidth().readAsOne(said, words, lookUp)) { lines ->
            for ((k, piece) in pieces.withIndex()) {
                val run = (piece as? LessonPiece.Japanese)?.let { reading.extra.getOrNull(it.run) }
                if (run != null && run.isNotEmpty()) {
                    // In plain ink, as the forms table is: a note's Japanese shows forms to read, not words to learn,
                    // and its examples may come before the stories bring them in. Furigana still shows.
                    Words(
                        reading.paragraphs.size + (piece as LessonPiece.Japanese).run, run, (style.fontSize.value + 2) * cap, plain = true, cue = true,
                        lines = lines, at = starts[k],
                        english = japanese.indexOf(k).let { j ->
                            val prev = japanese.getOrNull(j - 1)
                            val next = japanese.getOrNull(j + 1)
                            EnglishAround(prev?.let { starts[it + 1] } ?: 0, next?.let { starts[it] } ?: starts.last(), prev != null, next != null)
                        },
                    )
                } else {
                    val text = (piece as? LessonPiece.English)?.text ?: (piece as LessonPiece.Japanese).text
                    // A word at a time, so the line breaks between words as text would, and never before 。 or a small kana (#1838).
                    for (w in NoteFlow.englishWords(text)) {
                        when {
                            // A mark the English is about ("。 ends a sentence") is shown as a character, not as punctuation.
                            NoteFlow.namedMark(w) -> NamedMark(w, style, family, Modifier.flowText(w), color)
                            // A lone kana or ending (る, ～た) gets romaji over it as a word would.
                            Lessons.split(w).none { it.first } -> Text(w, style = style, color = color, modifier = Modifier.flowText(w))
                            else -> EnglishWithKana(w, style, color, ((style.fontSize.value + 2) * cap).sp, family, rubySize, reading.unreadKana, Modifier.flowText(w))
                        }
                    }
                }
            }
        }
    }

    val then = state.then
    // Opened before a chapter, the button on into it comes at the end of the main part, above "More on …",
    // so opening that never puts it further off (#577). It used to stay pinned at the foot, which let a
    // learner leave before reading the notes below the fold (#895). The scroll ends above the
    // read-aloud bar, so it never shows half under it (#302).
    // The Read button's place, so the fade at the foot never washes it out (#1832).
    var button by remember { mutableStateOf<LayoutCoordinates?>(null) }
    @Composable
    fun ReadButton(label: String, modifier: Modifier) {
        PrimaryButton(onClick = onRead, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).onGloballyPositioned { button = it }) {
            Text(label, textAlign = TextAlign.Center)
        }
    }
    val scroll = rememberScrollState()
    // At large text the page drops its Grammar tag and sits closer, for room above the fold (#1100).
    val large = largeText()
    // An open pane is drawn over the lesson's top (#1832). Where it would cover the word just tapped or held, the
    // lesson scrolls back to show it, and only in its first lines, with no room to scroll, moves down for it.
    var tapY by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var pushed by remember(topic.id) { mutableFloatStateOf(0f) }
    val coveredPx = with(density) { covered.toPx() }
    // From the finger to the top of the word it's on, furigana included, and a little room over that.
    val wordRoom = with(density) { (jaSize * 2).sp.toPx() }
    LaunchedEffect(focus, coveredPx) {
        if (focus == null || coveredPx <= 0f) {
            pushed = 0f
            return@LaunchedEffect
        }
        val (back, down) = reveal(tapY + pushed - wordRoom, coveredPx, scroll.value.toFloat())
        // Used once: a word opened with no tap of its own (a keyboard, switch access) moves nothing.
        tapY = Float.MAX_VALUE
        pushed += down
        if (back > 0f) scroll.animateScrollBy(-back)
    }
    var view by remember { mutableStateOf<LayoutCoordinates?>(null) }
    seen?.covered = coveredPx
    seen?.slop = with(density) { SEEN_SLOP.toPx() }
    // Each part of the page marked with what "Report a problem" calls it.
    fun part(name: String, pieces: List<LessonPiece> = emptyList(), text: String = ""): Modifier {
        val start = pieces.joinToString("") { (it as? LessonPiece.English)?.text ?: (it as LessonPiece.Japanese).text }.ifEmpty { text }
        val said = if (start.isEmpty()) name else "$name “${if (start.length > SEEN_TEXT) start.take(SEEN_TEXT).trimEnd() + "…" else start}”"
        return if (seen == null) Modifier else Modifier.onGloballyPositioned { seen.parts[said] = it }
    }
    val pushedDp = with(density) { pushed.toDp() }
    Column(modifier.padding(top = pushedDp)) {
        // Faded at the foot while there's more below, so a note under the fold reads as more to come (#995).
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned {
                    view = it
                    seen?.view = it
                }
                // Where a tap lands, before the word takes it, for the pane to stay clear of it.
                .pointerInput(Unit) {
                    awaitEachGesture { tapY = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.y }
                }
                .scrollWithFade(scroll, fade = 48.dp, keepClear = {
                    val b = button?.takeIf { it.isAttached }
                    val v = view?.takeIf { it.isAttached }
                    if (b == null || v == null) null else v.localPositionOf(b, Offset(0f, b.size.height.toFloat())).y
                }, keepClearTop = {
                    val b = button?.takeIf { it.isAttached }
                    val v = view?.takeIf { it.isAttached }
                    if (b == null || v == null) null else v.localPositionOf(b, Offset.Zero).y
                })
                .padding(horizontal = 24.dp, vertical = if (large) 12.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (large) 10.dp else 14.dp),
        ) {
            if (!large) Tag("Grammar", MaterialTheme.colorScheme.secondary)
            val body = MaterialTheme.typography.bodyLarge
            if (tilde != null && tildeFirst) Box(part("What ～ means")) { Rich(tilde, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant) }
            for ((n, block) in blocks.withIndex()) {
                // The first block folded under More: the row that opens it, then the rest only once it's open.
                if (block.more && !blocks[n - 1].more) {
                    then?.let { ReadButton(it.label, part("Read button")) }
                    Box(part("More on ${topic.page.title}")) { MoreRow(topic.page.title, more) { more = !more } }
                }
                if (block.more && !more) continue
                when (block) {
                    is LessonBlock.Summary -> Box(part("Summary", block.pieces).testTag(LESSON_SUMMARY)) { Rich(block.pieces, body) }
                    is LessonBlock.Note -> Box(part("Note", block.pieces)) { Rich(block.pieces, body) }
                    is LessonBlock.Line -> Column(
                        part("Line ${block.p + 1}", text = reading.paragraphs.getOrNull(block.p).orEmpty().joinToString("") { it.surface })
                            .testTag(if (block.p == 0) LESSON_LEAD else LESSON_LINE),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val speaker = reading.speakers.getOrNull(block.p)
                        val label = reading.labels.getOrNull(block.p)
                        val line = reading.paragraphs.getOrNull(block.p).orEmpty()
                        KinsokuLines(
                            Modifier
                                .fillMaxWidth()
                                .readAsOne(spokenLine(speaker, line), lookUps(block.p, line), lookUp, newWords(line.filter(reading::isUnknown)))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                                .padding(horizontal = CARD_SIDE, vertical = 10.dp),
                            quoteSize = if (speaker != null) jaSize.sp else TextUnit.Unspecified,
                            shrinks = true,
                            // A 。」 ending a line hangs into the card's side, never past its edge (#1798).
                            hangSize = jaSize.sp,
                            hangRoom = HANG_ROOM,
                        ) { lines ->
                            // A lead line from a chapter (#534) says who speaks it, as "From your stories" does.
                            label?.let {
                                val name = TextStyle(fontSize = (jaSize * NAME_RATIO).sp, fontFamily = family)
                                SpeakerLabel(it, reading, name, rubySize, family, speakerColor(), Modifier.padding(end = (jaSize * NAME_GAP).dp))
                            }
                            Words(block.p, line, jaSize, lines = lines)
                        }
                        // A lesson's lines are a sentence each, in the order of their English.
                        reading.story.translations.getOrNull(block.p)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is LessonBlock.Forms -> Box(part("Forms table")) { FormsTable(block, reading, family, rubySize) {
                        val cell = it.cell
                        val run = reading.extra.getOrNull(cell.run)
                        val p = reading.paragraphs.size + cell.run
                        // A table shows forms, not words to learn, so it's in plain ink: red would mark some cells and not others.
                        Box(Modifier.readAsOne(if (run.isNullOrEmpty()) spokenText(cell.text) else spokenWords(run), lookUps(p, run.orEmpty()), lookUp)) {
                            when {
                                run.isNullOrEmpty() -> WrittenJapanese(cell.text, reading.unreadKana, it.size.sp, family, rubySize = it.rubySize)
                                joinsReading(run) -> JoinedWords(
                                    run, reading, it.size.sp, it.rubySize, family,
                                    marked = { i -> selected == (p to i) || (p to i) in lit },
                                    onTap = { i -> onTap(p to i) },
                                    onHold = { i -> onHold(p to i) },
                                )
                                else -> KinsokuFlow { Words(p, run, it.size, plain = true, ruby = it.rubySize, afters = it.afters, clears = it.clears) }
                            }
                        }
                    } }
                }
            }
            if (tilde != null && !tildeFirst) {
                Box(part("What ～ means")) { MoreRow("～", tildeOpen, label = "What ～ means") { tildeOpen = !tildeOpen } }
                if (tildeOpen) Rich(tilde, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (then == null && reading.fromStories.isNotEmpty()) {
                Column(part("From your stories").padding(top = 8.dp)) {
                    Text(
                        "FROM YOUR STORIES",
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    val nameColor = speakerColor()
                    reading.fromStories.forEachIndexed { n, line ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                val lineSize = STORY_LINE_SIZE * cap
                                val place = reading.storyLineAt(n)
                                KinsokuLines(
                                    Modifier.readAsOne(
                                        spokenLine(line.speaker, line.words), lookUps(place, line.words), lookUp,
                                        newWords(line.words.filter(reading::isUnknown)), onSentence = { onHold(place to 0) },
                                    ),
                                    quoteSize = if (line.speaker != null) lineSize.sp else TextUnit.Unspecified,
                                    shrinks = true,
                                    // Hung marks stay clear of the play button beside it.
                                    hangSize = lineSize.sp,
                                ) { lines ->
                                    line.label?.let {
                                        val name = TextStyle(fontSize = (lineSize * NAME_RATIO).sp, fontFamily = family)
                                        SpeakerLabel(it, reading, name, rubySize, family, nameColor, Modifier.padding(end = (lineSize * NAME_GAP).dp))
                                    }
                                    Words(place, line.words, lineSize, lines = lines)
                                }
                                HeldLine(line.chapter) { shown, _ -> Text(shown, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            SayButton(label = "Play this line") { onPlayLine(n) }
                        }
                    }
                }
            }
            if (blocks.none { it.more }) then?.let { ReadButton(it.label, part("Read button")) }
        }
    }
}

/** How much of a part must show for a report to name it, and how much of its text the report quotes. */
private val SEEN_SLOP = 12.dp
private const val SEEN_TEXT = 40

/**
 * Where a lesson's parts are, for "Report a problem" (#2130): a lesson is one scrolling page with no page numbers,
 * so a report names what's on screen, worked out at the tap.
 */
internal class LessonSeen {
    var view: LayoutCoordinates? = null
    /** How much of the view's top the open word pane covers, and the sliver of a part that doesn't count, in px. */
    var covered = 0f
    var slop = 0f
    val parts = mutableMapOf<String, LayoutCoordinates>()

    /** The parts in view, top to bottom. */
    fun onScreen(): List<String> {
        val view = view?.takeIf { it.isAttached } ?: return emptyList()
        return parts.entries.filter { it.value.isAttached }
            .map { (name, at) -> Triple(name, view.localPositionOf(at, Offset.Zero).y, at.size.height) }
            .filter { (_, top, height) -> top < view.size.height - slop && top + height > covered + slop }
            .sortedBy { it.second }
            .map { it.first }
    }
}

/**
 * A word of a lesson's English with a lone kana or ending in it (る, ～た, "た on the end"), the Japanese drawn
 * [japaneseSize] with romaji over its unread kana. It sits on the English's baseline: at large text the Japanese is
 * smaller than the English ([japaneseCap]) but kept the English's tall line, and set by its foot it floated above the
 * words beside it. So it takes its own font's line, on the baseline of a zero-width line of the English (empty text
 * wouldn't take its line height), which keeps the word's foot where theirs is.
 */
@Composable
internal fun EnglishWithKana(
    word: String, style: TextStyle, color: Color, japaneseSize: TextUnit, family: FontFamily, rubySize: TextUnit,
    unread: Set<String>, modifier: Modifier = Modifier,
) {
    Row(modifier) {
        Text("\u200b", style = style, maxLines = 1, modifier = Modifier.alignBy(LastBaseline))
        for ((japanese, part) in Lessons.split(word)) {
            // On its own font's line, not the English's taller one, whose room under the baseline set it above the English.
            // (Provided whole: ProvideTextStyle merges, which keeps a line height.)
            if (japanese) CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified)) {
                WrittenJapanese(part, unread, japaneseSize, family, Modifier.alignBy(LastBaseline), color = color, rubySize = rubySize)
            }
            else Text(part, style = style, color = color, modifier = Modifier.alignBy(LastBaseline))
        }
    }
}

/**
 * A Japanese mark a note's English is about ("。 ends a sentence, like a period, and 、 is a comma"), drawn as a
 * character shown: in its own square, as it sits in a line of Japanese, on a faint tile, then the space after it.
 * Bare, a 。 starting a note read as a stray dot (#1838). It sits on the English's baseline, as [EnglishWithKana] does.
 */
@Composable
internal fun NamedMark(word: String, style: TextStyle, family: FontFamily, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val mark = word.trimEnd()
    val tile = MaterialTheme.colorScheme.surfaceContainerHighest
    var baseline by remember { mutableFloatStateOf(0f) }
    Row(modifier) {
        Text("\u200b", style = style, maxLines = 1, modifier = Modifier.alignBy(LastBaseline))
        Text(
            mark, style = style.copy(fontFamily = family), color = color, maxLines = 1, softWrap = false,
            onTextLayout = { baseline = it.firstBaseline },
            // A square a character wide and tall, as on manuscript paper: a character's square sits an eighth of it
            // under the baseline, not the English's tall line.
            modifier = Modifier.alignBy(LastBaseline).drawBehind {
                val side = size.width / mark.length.coerceAtLeast(1)
                drawRoundRect(tile, Offset(0f, baseline + side * 0.12f - side), Size(size.width, side), CornerRadius(3.dp.toPx()))
            },
        )
        if (word.length > mark.length) Text(word.drop(mark.length), style = style, color = color, modifier = Modifier.alignBy(LastBaseline))
    }
}

/** The sides of a lesson line's card, into which its hung closing marks may draw (#1798). */
private val CARD_SIDE = 16.dp

/** How far into [CARD_SIDE] a hung mark's ink may reach, keeping clear of the card's rounded edge. */
private val HANG_ROOM = 12.dp

/** How much of [fontScale] a lesson's Japanese takes: all of it up to [JAPANESE_SCALE_MOST], then no more (#1100). */
internal fun japaneseCap(fontScale: Float): Float = if (fontScale <= JAPANESE_SCALE_MOST) 1f else JAPANESE_SCALE_MOST / fontScale

internal const val JAPANESE_SCALE_MOST = 1.3f

/** Test tags for the lesson's summary and the line it leads with, which large text must keep on the first screen (#1100). */
internal const val LESSON_SUMMARY = "lesson summary"
internal const val LESSON_LEAD = "lesson lead"

/** A lesson's other lines, which LessonLeadFitsTest measures with its lead (#1787). */
internal const val LESSON_LINE = "lesson line"

/**
 * Japanese written out rather than read as words (a lesson's る, a topic's
 * title), with romaji over the kana in [unread] as the reader puts it over a
 * word's, so a few letters of sound sit over it until its kana are practised.
 */
@Composable
internal fun WrittenJapanese(
    text: String,
    unread: Set<String>,
    size: TextUnit,
    family: FontFamily,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    weight: FontWeight? = null,
    rubySize: TextUnit = size * RUBY_RATIO,
) {
    val pieces = romajiPieces(text, unread)
    if (pieces == null) {
        Text(text, fontSize = size, fontFamily = family, fontWeight = weight, color = color, softWrap = false, modifier = modifier)
        return
    }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        for (piece in pieces) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(piece.ruby ?: " ", fontSize = rubySize, lineHeight = RUBY_LINE, fontFamily = family, color = color, maxLines = 1, softWrap = false)
                Text(piece.base, fontSize = size, fontFamily = family, fontWeight = weight, color = color, softWrap = false)
            }
        }
    }
}

/**
 * A line of English that names some Japanese (Home's lesson card, the reader's note on a chapter's grammar), with
 * romaji over the kana in [unread] ([WrittenJapanese]), set a word at a time so it still wraps. TalkBack hears
 * [said], the line as written.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RomajiText(
    text: AnnotatedString,
    unread: Set<String>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
    said: String = text.text,
) {
    val color = style.color.takeOrElse { LocalContentColor.current }
    val gap = with(LocalDensity.current) { (style.fontSize * 0.25f).toDp() }
    ProvideTextStyle(style) {
        FlowRow(
            modifier.clearAndSetSemantics { this.text = AnnotatedString(said) },
            horizontalArrangement = Arrangement.spacedBy(gap, alignment),
        ) {
            var at = 0
            // A slash stays with the form before it, so no line starts with one.
            for (word in text.text.replace(" /", "\u00a0/").split(' ')) {
                val part = text.subSequence(at, at + word.length)
                at += word.length + 1
                if (word.isEmpty()) continue
                val bottom = Modifier.align(Alignment.Bottom)
                if (romajiPieces(word, unread) == null) {
                    Text(AnnotatedString(word, part.spanStyles), color = color, modifier = bottom)
                } else {
                    val span = part.spanStyles.firstOrNull()?.item
                    // Romaji larger than a story's ratio would give at this size, as in the pane's notes.
                    WrittenJapanese(
                        word, unread, style.fontSize, Gothic, bottom,
                        color = span?.color?.takeOrElse { color } ?: color,
                        weight = span?.fontWeight ?: style.fontWeight,
                        rubySize = 10.sp,
                    )
                }
            }
        }
    }
}

/** The row that opens and closes what a grammar page folds under "More on [pattern]". */
@Composable
private fun MoreRow(pattern: String, open: Boolean, label: String = "More on $pattern", onClick: () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Fold" else "Open", role = Role.Button, onClick = onClick)
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                wholeWords(label),
                fontFamily = Gothic,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            Text(if (open) "▴" else "▾", fontSize = 14.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.clearAndSetSemantics {})
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
