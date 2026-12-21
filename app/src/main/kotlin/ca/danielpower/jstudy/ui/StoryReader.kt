package ca.danielpower.jstudy.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.englishBeside
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.FlowWord
import ca.danielpower.jstudy.core.RubyBox
import ca.danielpower.jstudy.core.SentenceLines
import ca.danielpower.jstudy.core.SplitFlow
import ca.danielpower.jstudy.core.WideWords
import ca.danielpower.jstudy.core.wordParts
import ca.danielpower.jstudy.core.GrammarPoint
import ca.danielpower.jstudy.core.HorizontalText
import ca.danielpower.jstudy.core.TextLine
import ca.danielpower.jstudy.core.StageLine
import ca.danielpower.jstudy.core.StageRoom
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StoryLines
import ca.danielpower.jstudy.core.ChapterArt
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.data.SpeechSettings
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.finished
import kotlin.math.floor
import kotlin.math.roundToInt
import ca.danielpower.jstudy.core.inSentence

// ------------------------------------------------------------------ reader

private const val READER_SETTINGS = "Reader settings"
private const val READING_SPEED = "Reading speed"
private const val HOW_TO_READ = "How to read this →"
/** What the pane keeps under the premise when it can't hold the help too: the link to the help, and the padding round them. */
private val PREMISE_LINK_ROOM = 56.dp
private const val PREMISE_MIN_SIZE = 11f
/** The slot [PremiseAndHelp] measures the premise and the help together in, before it knows if they fit. */
private const val PROBE = "probe"
/** The empty pane's padding over and under what it says. */
private val PANE_PADDING_V = 4.dp
private const val NO_VOICE = "Your phone has no Japanese voice yet. Add one in its text-to-speech settings to hear stories read aloud."

/** The height of the reader's title row: [TITLE_HEIGHT], or two of its lines where large text needs more. */
@Composable
internal fun readerTitleHeight(): Dp {
    val line = MaterialTheme.typography.headlineSmall.lineHeight
    return with(LocalDensity.current) { maxOf(TITLE_HEIGHT, line.toDp() * 2) }
}

/**
 * A chapter's title, whole, in the room the header already has: it wraps, and where that's still too tall or
 * would split a word, it's set smaller. The header never grows, so nothing under it moves (#1160).
 */
@Composable
internal fun ChapterTitle(title: String) {
    BoxWithConstraints {
        // Lines closer than the heading's own, whose two never quite fit the row.
        val heading = MaterialTheme.typography.headlineSmall.copy(lineHeight = 1.2.em)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = remember(title, heading, measurer, density, constraints) {
            val sizes = generateSequence(heading.fontSize.value) { it - 1 }.takeWhile { it >= TITLE_MIN_SIZE }
            sizes.map { heading.copy(fontSize = it.sp) }.firstOrNull { style ->
                val laid = measurer.measure(title, style, constraints = Constraints(maxWidth = constraints.maxWidth))
                laid.size.height <= constraints.maxHeight &&
                    (0 until laid.lineCount - 1).all { title[laid.getLineEnd(it) - 1] in " -" }
            } ?: heading.copy(fontSize = TITLE_MIN_SIZE.sp)
        }
        Text(title, style = style, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * What the empty pane says: [help], with a story's [premise] over it until the learner has [movedOn] (a word
 * tapped, a page turned or the link below), so it's the first page's only (#1723). Where the pane's [height]
 * can't hold both whole, as at large text, which cut the colour key off mid-line (#1438), and a long premise at
 * normal size, which cut it at "Tap a word to look" (#1723), the premise has the pane to itself, with a link
 * under it to the help ([onMore]): a first chapter can be a single page, so the link can't be left out. There
 * the premise is set a little smaller where it needs to be, so that it and the link are whole in the pane, and
 * where even its smallest size is too tall (The Share House's and New Housemate's at text size 2.0), the story's
 * [short] premise, Home's, takes its place.
 */
@Composable
internal fun PremiseAndHelp(
    premise: String?,
    movedOn: Boolean,
    onMore: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    short: String? = null,
    art: String? = null,
    help: @Composable (Modifier) -> Unit,
) {
    if (premise == null || movedOn) {
        help(modifier)
        return
    }
    val large = largeText()
    val color = MaterialTheme.colorScheme.onSurface
    val both = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(premise, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.Center)
            help(Modifier)
        }
    }
    // The story's first chapter's picture beside the premise, where the two and the help fit whole; else the picture
    // goes and the premise keeps its rules (docs/art: text first). Only with its file in the app (#2187).
    val pictured = @Composable { modifier: Modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SCENE_GAP)) {
            // A slot measured before can recompose once more after the picture's gone (text size changed to 1.3 and up),
            // so it never assumes one.
            if (art != null) ArtBeside(art) { Text(premise, style = MaterialTheme.typography.bodyMedium, color = color) }
            else Text(premise, style = MaterialTheme.typography.bodyMedium, color = color)
            help(Modifier)
        }
    }
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val room = (height - PANE_PADDING_V * 2).roundToPx()
        val withArt = art != null && !large &&
            subcompose(PROBE + "art") { pictured(Modifier.clearAndSetSemantics {}) }.sumOf { it.measure(loose).height } <= room
        // Both, where the help fits whole under the premise; large text never has the room. Measured apart, with
        // nothing for TalkBack to read, as a layout measured and not placed stays in the tree.
        val fits = !large && subcompose(PROBE) { both(Modifier.clearAndSetSemantics {}) }.sumOf { it.measure(loose).height } <= room
        val shown = if (withArt) subcompose("art") { pictured(Modifier) }.map { it.measure(loose) }
        else if (fits) subcompose(true) { both(Modifier) }.map { it.measure(loose) } else subcompose(false) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints {
                    // Set closer than usual, and smaller where that's still too tall for the link to fit under it.
                    val body = MaterialTheme.typography.bodyMedium.copy(lineHeight = 1.25.em, textAlign = TextAlign.Center)
                    val measurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val (text, style) = remember(premise, short, body, measurer, density, constraints.maxWidth, height) {
                        val fits = with(density) { (height - PREMISE_LINK_ROOM).roundToPx() }
                        val sizes = generateSequence(body.fontSize.value) { it - 0.5f }.takeWhile { it >= PREMISE_MIN_SIZE }.toList()
                        listOfNotNull(premise, short).firstNotNullOfOrNull { text ->
                            sizes.map { body.copy(fontSize = it.sp) }.firstOrNull {
                                measurer.measure(text, it, constraints = Constraints(maxWidth = constraints.maxWidth)).size.height <= fits
                            }?.let { text to it }
                        } ?: ((short ?: premise) to body.copy(fontSize = PREMISE_MIN_SIZE.sp))
                    }
                    Text(text, style = style, color = color)
                }
                PaneButton(onClick = onMore) {
                    Text(HOW_TO_READ, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly(HOW_TO_READ))
                }
            }
        }.map { it.measure(loose) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else shown.maxOf { it.width }
        val tall = shown.sumOf { it.height }.coerceAtLeast(constraints.minHeight)
        layout(width, tall) {
            var y = 0
            for (placeable in shown) {
                placeable.placeRelative((width - placeable.width) / 2, y)
                y += placeable.height
            }
        }
    }
}

/** The reader's start-pane picture: 150 × 100 dp, the full 3:2 frame (docs/art, "The reader, at a chapter's start"). */
internal val PANE_ART_WIDTH = 150.dp
internal val PANE_ART_HEIGHT = 100.dp

/** The chapter's scene in the reader's pane, for tests. */
internal const val PANE_SCENE = "pane-scene"

/** [art]'s picture with [text] beside it, top-aligned: the start pane's and the finish page's preview. */
@Composable
internal fun ArtBeside(art: String, modifier: Modifier = Modifier, text: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ArtTile(art, PANE_ART_WIDTH, PANE_ART_HEIGHT)
        Box(Modifier.weight(1f)) { text() }
    }
}

/**
 * The empty pane at a chapter's start (#2187): its picture (where [art] has shipped) and [description] over the
 * [help] at text size 1.0, where the help waits behind "How to read this →" if the two can't be whole in the pane's
 * [height]. At large text there's no picture: the description has the pane and the help waits until you've
 * [movedOn], as under a premise (#1438), but for a chapter that brings in [grammar], whose line is content, not
 * help: it leads, and the description waits instead; and for an [easy] read, whose line comes after the
 * description, never behind the link (#1131). With no description, or once moved on, the help alone, as before.
 */
@Composable
internal fun SceneAndHelp(
    description: String?,
    art: String?,
    grammar: Boolean,
    easy: Boolean,
    movedOn: Boolean,
    onMore: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    help: @Composable (Modifier) -> Unit,
) {
    val large = !artShown()
    val color = MaterialTheme.colorScheme.onSurface
    val body = MaterialTheme.typography.bodyMedium
    if (description == null || (movedOn && !(large && grammar)) || (large && grammar && !movedOn)) {
        help(modifier)
        return
    }
    val said = Modifier.testTag(PANE_SCENE)
    if (large) {
        if (grammar || easy) {
            // Moved on from the grammar's line, or an easy read's: the scene, then the help, which keeps its line.
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description, style = body, color = color, textAlign = TextAlign.Center, modifier = said)
                help(Modifier)
            }
        } else {
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(description, style = body, color = color, textAlign = TextAlign.Center, modifier = said)
                PaneButton(onClick = onMore) {
                    Text(HOW_TO_READ, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly(HOW_TO_READ))
                }
            }
        }
        return
    }
    val pictured = @Composable { m: Modifier ->
        if (art != null) ArtBeside(art, m) { Text(description, style = body, color = color, modifier = said) }
        else Text(description, style = body, color = color, textAlign = TextAlign.Center, modifier = m.then(said))
    }
    val plain = @Composable { m: Modifier -> Text(description, style = body, color = color, textAlign = TextAlign.Center, modifier = m.then(said)) }
    val link = @Composable { _: Modifier ->
        PaneButton(onClick = onMore) {
            Text(HOW_TO_READ, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly(HOW_TO_READ))
        }
    }
    // The first of these that's whole in the pane: the picture and scene over the help; for a chapter's grammar, which
    // is never put off, the scene alone over it, then the grammar's line alone (the scene waits, as at large text);
    // else the picture and scene, with the help behind the link. An easy read's line is never put off either. Each is
    // chosen by the words and whether the picture has shipped, both known on the first frame (#2187).
    val choices: List<List<@Composable (Modifier) -> Unit>> = if (grammar || easy) {
        listOf(listOf(pictured, help), listOf(plain, help), listOf(help))
    } else {
        listOf(listOf(pictured, help), listOf(pictured, link))
    }
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val room = (height - PANE_PADDING_V * 2).roundToPx()
        val gap = SCENE_GAP.roundToPx()
        fun tall(parts: List<Placeable>) = parts.sumOf { it.height } + gap * (parts.size - 1).coerceAtLeast(0)
        val chosen = choices.indices.first { c ->
            c == choices.lastIndex || tall(choices[c].flatMapIndexed { i, part -> subcompose("$PROBE$c-$i") { part(Modifier.clearAndSetSemantics {}) }.map { it.measure(loose) } }) <= room
        }
        val shown = choices[chosen].flatMapIndexed { i, part -> subcompose("shown$chosen-$i") { part(Modifier) }.map { it.measure(loose) } }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else shown.maxOf { it.width }
        layout(width, tall(shown).coerceAtLeast(constraints.minHeight)) {
            var y = 0
            for (placeable in shown) {
                placeable.placeRelative((width - placeable.width) / 2, y)
                y += placeable.height + gap
            }
        }
    }
}

/** Between the start pane's scene and the help under it. */
private val SCENE_GAP = 4.dp

/** Paragraph [p]'s speaker, where their name isn't drawn over it ([StoryReading.hidesName]). */
private fun StoryReading.unnamed(p: Int): List<ReadingWord>? = if (hidesName(p)) labels.getOrNull(p) else null

/** The word pane, for the tests that hold its height (#2137, #2138). */
internal const val READER_PANE = "reader-pane"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryReaderScreen(state: Screen.StoryReader, vm: AppViewModel) {
    val reading = state.reading
    val style = state.style
    // The settings menu shares the pane with words and sentences; opening one closes the other.
    // It, a note and the speed are saved as the word is (#1701): a new text size rebuilds the app, and closed them (#1774).
    var menu by rememberSaveable { mutableStateOf(false) }
    var directionNew by remember { mutableStateOf(false) }
    // What the pane shows: a word, or the sentence around it. From a word's page, that word's sentence.
    // On warm-up 1, until you've tapped a word yourself, its first word opens on its own, to show what a tap does (#843).
    // Both are saved: the app rebuilt for a new theme or text size keeps the pane as it was, rather than opening
    // the word again, over the finish page too (#1701).
    var intro by rememberSaveable(reading.story.id) { mutableStateOf(state.tapIntro != null && state.startAt == null) }
    var open by rememberSaveable(reading.story.id, stateSaver = OpenedSaver) {
        mutableStateOf(state.startAt?.let { Opened(it.first, it.second, sentence = true) } ?: state.tapIntro?.takeIf { intro }?.let { Opened(it.first, it.second, sentence = false) })
    }
    // Or a chapter's note, by the paragraph whose marker opened it.
    var note by rememberSaveable(reading.story.id) { mutableStateOf<Int?>(null) }
    // Or the reading-aloud speed, from the playback bar.
    var audio by rememberSaveable { mutableStateOf(false) }
    val voice by vm.voiceState.collectAsState()
    val speech by vm.speech.collectAsState()
    // The line being read aloud, or the one reading stopped at, in this story.
    val lineIndex = voice.line?.takeIf { voice.key == reading.story.id }
    val line = lineIndex?.let { reading.narration.getOrNull(it) }
    val playing = voice.playing && line != null
    val spoken = line?.let { l -> voice.offset?.let { l.p to l.wordAt(it) } }
    // The first word on the page showing, where reading starts with nothing else to start from.
    var pageFirst by remember(reading.story.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    // The reader's place on the page showing, so a turn can clear the pane, and whether it's the stamp's page.
    var placeNow by remember(reading.story.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var onStamp by remember(reading.story.id) { mutableStateOf(false) }
    // The page showing and how many, from 0, for "Report a problem" (#2098).
    var pageNow by remember(reading.story.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    // A lesson has no pages: the report names the parts of it on screen (#2130).
    val lessonSeen = remember(reading.story.id) { LessonSeen() }
    // Asked for the help, looked a word up or turned the page: the pane's premise then makes way for it (#1438, #1723).
    var movedOn by remember(reading.story.id) { mutableStateOf(false) }
    DisposableEffect(reading.story.id) { onDispose { vm.stopPlayback() } }
    // The day's time counts a page only while it's in front of you (#1694): not with the app behind another, the
    // screen off, or after the reader's left for another screen.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.readerPaused() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.readerResumed() }
    DisposableEffect(Unit) { onDispose { vm.readerLeft() } }
    val openWord = open?.let { reading.word(it.p, it.i) }
    val openSentence = open?.takeIf { it.sentence }?.let { reading.sentence(it.p, it.i) }
    // Shaded along with the open word: the rest of its grammar patterns, or the whole sentence.
    val lit = open?.let { o ->
        val indices = if (o.sentence) {
            openSentence?.words?.toList().orEmpty()
        } else {
            openWord?.grammar.orEmpty().flatMap { use -> use.first..use.last }
        }
        indices.map { o.p to it }.toSet()
    }.orEmpty()
    val selected = open?.takeIf { !it.sentence }?.key
    // Washed lightly: the sentence being read aloud, or else the tapped word's, where reading would start.
    val washed = when {
        line != null -> line.words.map { line.p to it }.toSet()
        selected != null -> reading.sentence(selected.first, selected.second)?.words?.map { selected.first to it }?.toSet().orEmpty()
        else -> emptySet()
    }
    val close = {
        open = null
        note = null
        menu = false
        audio = false
        intro = false
    }
    val tap = { key: Pair<Int, Int> ->
        // Tapped yourself: no word opens on its own again.
        intro = false
        movedOn = true
        vm.wordTapped()
        menu = false
        note = null
        audio = false
        open = if (selected == key) null else Opened(key.first, key.second, sentence = false)
        // While reading aloud, a tapped word's sentence is where it carries on: how you go back.
        if (playing) Narration.lineOf(reading.narration, key.first, key.second)?.let(vm::play)
        // Looking a word up means reading it doesn't count towards its mastery.
        val id = reading.word(key.first, key.second)?.takeIf { it.kind == WordKind.WORD }?.wordId
        if (id != null) vm.lookedUp(id)
    }
    val hold = { key: Pair<Int, Int> ->
        intro = false
        movedOn = true
        menu = false
        note = null
        audio = false
        open = Opened(key.first, key.second, sentence = true)
    }
    val tapNote = { p: Int ->
        menu = false
        audio = false
        open = null
        note = if (note == p) null else p
    }
    val togglePlay = {
        if (playing) {
            vm.pausePlayback()
        } else if (voice.missing && reading.clips.all { it == null }) {
            open = null
            note = null
            menu = false
            audio = true
        } else {
            // From the tapped word's sentence, else where reading stopped, else the page's first.
            val start = selected?.let { Narration.lineOf(reading.narration, it.first, it.second) }
                ?: lineIndex
                ?: pageFirst?.let { Narration.lineOf(reading.narration, it.first, it.second) }
                ?: 0
            vm.play(start)
        }
        Unit
    }
    val pageShown = { page: Int, pages: Int, first: Pair<Int, Int>?, at: Pair<Int, Int>?, chars: Int ->
        vm.readerAt(page, pages, at, chars)
        pageFirst = first
        pageNow = page to pages
        // The place only moves when the page is turned, not when new text sizes number the pages afresh (#1526).
        val turned = placeNow != null && placeNow != at
        if (turned) movedOn = true
        // A word or sentence belongs to the page it was on. The first word opened on its own is page 1's only.
        if (turned || (intro && page != 0)) {
            open = null
            note = null
            intro = false
        }
        // Turned by hand while stopped (or first shown): play starts from the new page.
        if (placeNow != at && !voice.playing) vm.forgetPlaybackPlace()
        placeNow = at
        onStamp = page == pages - 1
    }
    val anyOpen = open != null || note != null || menu || audio
    // "Report a problem" (#2098): at the end of the reading-aloud bar, so it takes nothing from the title; on the end
    // page, which has no bar and no text to set, in the gear's place.
    val report: @Composable () -> Unit = {
        ReportButton(vm, leadsInto = state.then?.storyId?.takeIf { reading.lesson != null }) {
            readerFeedback(state, pageNow?.first, pageNow?.second, open?.let { it.p to it.i }, open?.sentence == false, pageFirst, lessonSeen.onScreen())
        }
    }
    BackHandler(enabled = anyOpen, onBack = close)

    // A tap in the story that isn't on a word clears the pane.
    val tapToClear = if (anyOpen) Modifier.pointerInput(Unit) { detectTapGestures { close() } } else Modifier
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WashiIconButton(WashiIcons.Back, "Back", vm::storyBackPressed)
            // One height for every title, so the pane under it never moves between pages (#239).
            val titleHeight = readerTitleHeight()
            // A lesson at large text shows only its pattern, its English left to the summary, for room above the fold (#1100).
            val lessonLarge = reading.lesson != null && largeText()
            val titleRoom = when {
                reading.lesson == null -> Modifier.height(titleHeight)
                lessonLarge -> Modifier.heightIn(min = TITLE_HEIGHT)
                else -> Modifier.heightIn(min = titleHeight)
            }
            Box(Modifier.weight(1f).then(titleRoom), contentAlignment = Alignment.CenterStart) {
                // A chapter's English title, or a grammar page's pattern and its English, isn't read like the story.
                val lesson = reading.lesson
                val style = MaterialTheme.typography.headlineSmall
                // The story's title where it has one chapter, as Home and Read name it (#1403).
                if (lesson == null) ChapterTitle(state.chapter?.series?.takeIf { it.single }?.title ?: reading.story.title)
                else Column(Modifier.readAsTitle(lesson.title, lesson.titleEn)) {
                    // The English under the pattern. A long pattern shrinks to its one line rather than wrap,
                    // and romaji over it takes a smaller size, so the two lines always fit.
                    BoxWithConstraints {
                        val romaji = romajiPieces(lesson.title, reading.unreadKana)?.any { it.ruby != null } == true
                        // Turned into sp a character at a time: large font sizes don't scale evenly,
                        // so a share of the width in sp would come out too big.
                        val fits = with(LocalDensity.current) { (maxWidth * 0.95f / titleEms(lesson.title)).toSp() }
                        val size = minOf(style.fontSize.value, fits.value, if (romaji) TITLE_ROMAJI_SIZE else Float.MAX_VALUE).sp
                        WrittenJapanese(lesson.title, reading.unreadKana, size, Gothic, weight = style.fontWeight)
                    }
                    if (!lessonLarge) Text(englishBeside(lesson.titleEn), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (state.impact != null) report() else CompositionLocalProvider(LocalContentColor provides if (menu) MaterialTheme.colorScheme.primary else LocalContentColor.current) {
                Box {
                    WashiIconButton(WashiIcons.Settings, READER_SETTINGS, {
                        open = null
                        note = null
                        audio = false
                        menu = !menu
                        // The menu marks vertical text as new this once.
                        if (menu) {
                            directionNew = state.verticalNew
                            vm.readerMenuOpened()
                        }
                    })
                    // Vertical text came back with the last kana: a dot on the gear until its menu is opened.
                    if (state.verticalNew) {
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    }
                }
            }
        }
        // Always there, the same height over a story's pages, the stamp's, the summary and a grammar page, so it never
        // covers them and nothing moves when it fills or a page turns (Daniel, 2026-12-04; #2137, #2138).
        val paneHeight = paneHeight(LocalDensity.current.fontScale)
        // A grammar point followed from the open word's card, which takes the card's place until you go back.
        // Kept per word, so one followed in one word's card doesn't carry over to the next.
        var followed by remember(open) { mutableStateOf<GrammarPoint?>(null) }
        // What opens in the pane is said, as a polite live region: the pane is above the story,
        // away from a screen reader's focus (#675, #1150). A word or a point followed from it,
        // a note, a sentence's English, or the menu's name.
        val noVoice = voice.missing && reading.clips.all { it == null }
        val openNote = note?.let { reading.notes[it] }
        val speaks = openWord?.takeIf { open?.sentence == false && !menu && !audio && note == null }
        val opened = remember(speaks, followed, reading) {
            speaks?.let { word ->
                followed?.let(WordSpeech::grammarLink) ?: run {
                    val entry = reading.shownEntry(word)
                    val meaning = reading.names[word.surface]?.takeIf { word.kind == WordKind.NAME }
                        ?: entry?.let { reading.paneSenses(it, word).firstOrNull()?.second?.joinToString("; ") }
                    WordSpeech.opened(word, meaning)
                }
            }
        }
        // Built once a note, not on every page turn or line read aloud while it's open.
        val noteSaid = remember(openNote, reading) { openNote?.let { WordSpeech.note(it, reading.noteRuns) } }
        // By place, not text: the next of 人、人、人 is said again too.
        val (token, saying) = when {
            menu -> "menu" to AnnotatedString(READER_SETTINGS)
            audio -> "audio" to AnnotatedString(if (noVoice) NO_VOICE else READING_SPEED)
            noteSaid != null -> note to noteSaid
            open?.sentence == true -> {
                val english = openSentence?.translation ?: NO_TRANSLATION
                open to (open?.p?.let(reading::unnamed)?.let { buildAnnotatedString { append(WordSpeech.marked(WordSpeech.name(it))); append(", $english") } } ?: AnnotatedString(english))
            }
            else -> speaks?.let { Triple(open?.p, open?.i, followed?.id) } to opened
        }
        val said = announced(token, saying)
        Box(Modifier.fillMaxWidth().height(paneHeight).testTag(READER_PANE).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            val o = open
            when {
                // A warm-up is always horizontal, for the English under each sentence.
                menu -> ReaderMenu(style, vm::setReaderStyle, direction = !reading.glossed, directionNew = directionNew, directionOpen = reading.verticalOpen && reading.verticalAllowed, directionKana = reading.verticalOpen && !reading.verticalAllowed)
                audio -> AudioMenu(speech, noVoice, vm::setSpeechRate)
                openNote != null -> NoteCard(openNote, reading, style.font.family)
                // The stamp's page has nothing to look up, so the empty pane says nothing there; over the summary, it
                // previews what Next leads to, where there's a chapter to show (#2187).
                o == null && state.impact != null -> endPreview(state)?.let { (label, preview) -> EndPreview(label, preview, Modifier.align(Alignment.Center)) }
                o == null && onStamp -> {}
                o == null -> {
                    // The grammar it names gets romaji over kana not practised yet, as the lesson's header does (#1174).
                    val names = reading.lesson == null && !reading.warmUp && !reading.nothingNew && reading.marksGrammar
                    val romaji = names && romajiPieces(reading.teachesForms, reading.unreadKana) != null
                    // Says what the red and the blue mean, in their colours, since a newcomer could take them for mistakes or links.
                    val line = buildAnnotatedString {
                        val red = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        val blue = SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                        val topic = reading.teaches?.takeIf { reading.marksGrammar }
                        if (reading.lesson != null) {
                            append("Tap a word to look it up")
                            return@buildAnnotatedString
                        }
                        if (reading.warmUp) {
                            // Its words are new, but they're for reading the kana, not to learn yet.
                            // Warm-up 1's opening word already said what 注 is (TAP_INTRO), so this doesn't again.
                            append("A first read of your new kana, with romaji over each. Tap a word to see it; the stories bring these words back to learn.")
                            return@buildAnnotatedString
                        }
                        if (reading.nothingNew) {
                            // With no red or blue at all, say why, so the plain text doesn't look broken.
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Easy read:") }
                            append(" every word in this chapter is one you've met. Tap any to see it again, or hold one for its sentence in English.")
                            return@buildAnnotatedString
                        }
                        if (reading.hasNewWords) {
                            withStyle(red) { append("Red") }
                            append(" words are new. ")
                        }
                        if (topic != null) {
                            withStyle(blue) { append("Blue") }
                            append(" is this chapter's grammar, ")
                            withStyle(blue) { append(hintForms(reading.teachesForms, romaji)) }
                            append(" (${inSentence(reading.teachesMeaning)}). ")
                        }
                        // Every chapter says how the pane works, the first ones (which all teach grammar) too.
                        append("Tap a word to look it up; hold to translate the line.")
                    }
                    val style = MaterialTheme.typography.bodyMedium
                    val color = MaterialTheme.colorScheme.onSurfaceVariant
                    // Before a story's first line, the first time: who's telling it and why (#1286), in ink over the help.
                    val opening = state.chapter?.takeIf { reading.lesson == null && it.chapter.number == 1 && reading.story.readAt == null }?.series
                    val premise = opening?.premise
                    // The chapter's scene and its picture (#2187), on any read; not a lesson's page, nor a warm-up's,
                    // whose first word opens on its own (#843). The premise does the description's job where it shows.
                    val scene = state.chapter?.chapter?.takeIf { reading.lesson == null && !reading.warmUp }
                    val description = scene?.description?.ifEmpty { null }
                    // Its picture where its file has shipped; with none, the words have the pane's width.
                    val art = scene?.let(ChapterArt::chapter).takeIf { artShipped(it) }
                    val large = largeText()
                    // At large text the premise or the description takes the width it can, to stay inside the pane (#1438);
                    // beside the picture, the two columns take the pane's width less 24 dp a side.
                    val side = when {
                        (premise != null || description != null) && !movedOn && large -> 16.dp
                        (premise != null || description != null) && !movedOn -> 24.dp
                        else -> 32.dp
                    }
                    val modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(horizontal = side, vertical = PANE_PADDING_V)
                    @Composable fun Help(modifier: Modifier) {
                        if (romaji) {
                            RomajiText(line, reading.unreadKana, style.copy(color = color), modifier.fillMaxWidth(), Alignment.CenterHorizontally)
                        } else {
                            Text(line, style = style, color = color, textAlign = TextAlign.Center, modifier = modifier)
                        }
                    }
                    // The grammar a chapter brings in, and an easy read's line, are content, not help, so neither is put
                    // off (docs/art, "The reader", #1131).
                    val grammar = reading.lesson == null && !reading.warmUp && !reading.nothingNew && reading.teaches != null && reading.marksGrammar
                    val easy = reading.lesson == null && !reading.warmUp && reading.nothingNew
                    if (premise != null && !movedOn) {
                        PremiseAndHelp(premise, movedOn, { movedOn = true }, paneHeight, modifier, short = opening?.premiseShort, art = art) { Help(it) }
                    } else {
                        SceneAndHelp(description, art, grammar, easy, movedOn, { movedOn = true }, paneHeight, modifier) { Help(it) }
                    }
                }
                o.sentence -> {
                    // Its own line of the narration, when it has something to say and something to say it with.
                    // More than one where a quote is attributed inside it, each in its own voice.
                    val words = openSentence?.words
                    val sentenceLines = reading.narration.indices.filter { reading.narration[it].p == o.p && words != null && reading.narration[it].words.first in words }
                        .takeIf { lines -> lines.isNotEmpty() && !(voice.missing && lines.all { reading.clips.getOrNull(it) == null }) }
                    SentenceCard(
                        openSentence?.translation,
                        onPlay = sentenceLines?.let { l -> { vm.playLine(l.first()..l.last()) } },
                        speaker = reading.unnamed(o.p)?.let { label -> { SentenceSpeaker(label, reading, style.font.family) } },
                    )
                }
                // Keyed by place, so a card's own state doesn't carry over to the next word.
                openWord != null -> key(o.p, o.i) {
                    WordCard(
                        word = openWord,
                        reading = reading,
                        forgotten = state.forgotten,
                        onForgot = vm::toggleForgot,
                        onLesson = vm::openGrammar,
                        onEntry = vm::openWord,
                        onSay = vm::sayWord,
                        followed = followed,
                        onFollow = { followed = it },
                        hint = if (intro) TAP_INTRO else null,
                    )
                }
            }
            // Beside the card, not around it, so only this is said and not every button on the card after it.
            // On top of it, as Compose leaves out a node the card covers (a note's, or any at large text),
            // and one dot, so it covers nothing itself.
            Box(Modifier.size(1.dp).paneSpeech(said))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // A sequel opens in this same screen; it starts on its first page.
        key(reading.story.id) {
            val lesson = reading.lesson
            if (state.impact != null) {
                // Finished: the summary takes the text's place.
                Box(Modifier.weight(1f).fillMaxWidth()) { StoryEnd(state, vm) }
            } else if (lesson != null) Box(Modifier.weight(1f).fillMaxWidth()) {
                LessonPage(
                    state = state,
                    topic = lesson,
                    size = style.size.toFloat(),
                    family = style.font.family,
                    selected = selected,
                    lit = lit,
                    washed = washed,
                    spoken = spoken,
                    onTap = tap,
                    onHold = hold,
                    onBlank = close,
                    onRead = vm::readAfterLesson,
                    onPlayLine = vm::playStoryLine,
                    onTildeShown = vm::tildeNoteShown,
                    modifier = Modifier.fillMaxSize().then(tapToClear),
                    seen = lessonSeen,
                )
            } else {
                // The word you're at, kept however the text is set: across a new size, font or direction,
                // and the app being rebuilt for the phone's text size (#1526).
                val place = rememberSaveable(reading.story.id) { mutableStateOf(state.startAt ?: state.resumeAt) }
                if (style.vertical && !reading.glossed) {
                    VerticalStory(
                        reading = reading,
                        size = style.size.toFloat(),
                        family = style.font.family,
                        selected = selected,
                        lit = lit,
                        washed = washed,
                        spoken = spoken,
                        follow = if (playing) spoken ?: line?.let { it.p to it.words.first } else null,
                        onTap = { p, i -> tap(p to i) },
                        onHold = { p, i -> hold(p to i) },
                        openNote = note,
                        onNote = tapNote,
                        onBlank = close,
                        onFinish = vm::finishStory,
                        startPage = state.startPage,
                        onPageShown = pageShown,
                        modifier = Modifier.weight(1f).fillMaxWidth().then(tapToClear),
                        place = place,
                    )
                } else {
                    HorizontalStory(
                        reading = reading,
                        size = style.size.toFloat(),
                        family = style.font.family,
                        selected = selected,
                        lit = lit,
                        washed = washed,
                        spoken = spoken,
                        follow = if (playing) spoken ?: line?.let { it.p to it.words.first } else null,
                        onTap = { p, i -> tap(p to i) },
                        onHold = { p, i -> hold(p to i) },
                        openNote = note,
                        onNote = tapNote,
                        onBlank = close,
                        onFinish = vm::finishStory,
                        startPage = state.startPage,
                        onPageShown = pageShown,
                        modifier = Modifier.weight(1f).fillMaxWidth().then(tapToClear),
                        place = place,
                    )
                }
            }
            if (state.impact == null) {
                PlaybackBar(
                    playing = playing,
                    rate = speech.rate,
                    open = audio,
                    onPlay = togglePlay,
                    onMenu = {
                        open = null
                        note = null
                        menu = false
                        audio = !audio
                    },
                    end = report,
                )
            }
        }
    }
}

/**
 * The bar under the story for reading it aloud: the speed on the left, which
 * opens its menu in the pane, and play in the middle. Sentences play on by
 * themselves; tapping one moves there. [end] goes at the right ("Report a problem").
 */
@Composable
internal fun PlaybackBar(playing: Boolean, rate: Float, open: Boolean, onPlay: () -> Unit, onMenu: () -> Unit, end: @Composable () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (open) scheme.primary else scheme.onSurface
    HorizontalDivider(color = scheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().height(44.dp).background(scheme.surfaceContainerLow).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            Box(
                Modifier
                    .clip(WashiShape)
                    .border(1.dp, if (open) scheme.primary else scheme.outlineVariant, WashiShape)
                    .clickable(role = Role.Button, onClick = onMenu)
                    .semantics { contentDescription = "Reading speed, ${rateLabel(rate)}" }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(rateLabel(rate), style = MaterialTheme.typography.labelLarge, color = tint, modifier = Modifier.clearAndSetSemantics {})
            }
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(WashiShape)
                .background(scheme.primary)
                .clickable(role = Role.Button, onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) WashiIcons.Pause else WashiIcons.Play,
                contentDescription = if (playing) "Pause" else "Read aloud",
                tint = scheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

private fun rateLabel(rate: Float) = String.format(java.util.Locale.ROOT, "%.1f×", rate)

/**
 * Reading aloud's settings, in the pane like the reader's: the speed. With
 * nothing recorded and no Japanese voice on the phone, how to get one.
 */
@Composable
private fun AudioMenu(speech: SpeechSettings, missing: Boolean, onRate: (Float) -> Unit) {
    if (missing) {
        val context = LocalContext.current
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                NO_VOICE,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = {
                runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) {
                Text("Open speech settings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        MenuRow("Speed") {
            for (rate in SpeechSettings.RATES) {
                MenuOption(speech.rate == rate, { onRate(rate) }) {
                    Text(rateLabel(rate), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/**
 * The story set across the page, a page at a time. Words are measured here so
 * lines and pages can be broken in core, with the same rules as vertical text.
 */
@Composable
internal fun HorizontalStory(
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
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelHeight = pageLabelHeight()
    val padding = pagePadding()
    val body = MaterialTheme.typography.bodyMedium
    BoxWithConstraints(modifier) {
        val gap = with(density) { PARAGRAPH_GAP.toPx() }
        // A pixel or two spare, so rounding never pushes a word past the edge.
        val width = constraints.maxWidth - with(density) { (PAGE_PADDING_H * 2 + 2.dp).toPx() }
        val height = constraints.maxHeight - with(density) { (padding * 2 + labelHeight).toPx() }
        // Closing punctuation may hang into the page's margin, short of the screen's edge.
        val margin = with(density) { PAGE_PADDING_H.toPx() }
        // Each size's words, measured once: a pane opening or closing changes only the height.
        // Each size's words measured and broken into lines once: a pane opening or closing changes only the height,
        // which only pages turn on.
        val measures = remember(reading, density, family) { HashMap<Float, Measured>() }
        val sizes = remember(reading, density, family, width, body) { HashMap<Float, Lines>() }
        val linesAt = { s: Float ->
            sizes.getOrPut(s) { lineUp(reading, measures.getOrPut(s) { measure(reading, s, family, measurer, density) }, family, measurer, density, body, width, gap, margin) }
        }
        val lines = remember(reading, density, size, family, width, body) { linesAt(size) }
        val laid = remember(lines, height, gap) {
            // A warm-up page holds each sentence whole with its English under it (#1572): on a short phone at large
            // text it's set smaller until it does, at most to SPLIT_SHRINK of its size; past that a sentence breaks
            // between its lines, at the largest size where a line and its English fit a page.
            val scenes = reading.sceneStarts
            if (!reading.glossed) paginate(lines, gap, height, scenes)
            else HorizontalText.fitGlossed(size, MIN_GLOSSED_SIZE, size * SPLIT_SHRINK, { s -> paginate(linesAt(s), gap, height, scenes) }, whole = { !it.split && it.fits }, fits = { it.fits })
        }
        val size = laid.lines.size
        val rubySize = laid.lines.rubySize
        val markerWidth = laid.lines.markerWidth
        val nameStyle = laid.lines.nameStyle
        val charWidth = laid.lines.charWidth
        val lineHeight = laid.lines.lineHeight
        val boxes = laid.lines.boxes
        val afters = laid.lines.afters
        val splits = laid.lines.splits
        val partBoxes = laid.lines.partBoxes
        val flows = laid.lines.flows
        val nameHeights = laid.lines.nameHeights
        val nameCorners = laid.lines.nameCorners
        val blocks = laid.lines.blocks
        val set = laid.lines.set
        val glossStyle = laid.lines.glossStyle
        val glosses = laid.lines.glosses
        val pages = laid.pages
        val nameColor = speakerColor()
        val lineDp = with(density) { lineHeight.toDp() }
        // Lines are ranges of their paragraph's items, which are its words but for a word too wide for a line, in pieces.
        val pageOf = { (p, i): Pair<Int, Int> ->
            val items = splits.getOrNull(p)?.items(i) ?: IntRange.EMPTY
            pages.indexOfFirst { page -> page.any { it.paragraph == p && !items.isEmpty() && items.first in it.words } }.takeIf { it >= 0 }
        }
        // The page with the word being read aloud, to turn to.
        val followPage = follow?.let(pageOf)
        val firsts = remember(pages) {
            pages.map { page -> page.firstOrNull()?.let { line -> line.paragraph to if (line.words.isEmpty()) line.words.first else splits[line.paragraph].word(line.words.first) } }
        }
        // Each page's Japanese characters, which cap the time it counts towards the day (#1694).
        val chars = remember(pages) {
            pages.map { page ->
                page.sumOf { line ->
                    val words = reading.paragraphs.getOrNull(line.paragraph).orEmpty()
                    line.words.sumOf { k -> if (splits[line.paragraph].word(k) < words.size) flows[line.paragraph][k].text.length else 0 }
                }
            }
        }
        val shown = { page: Int, at: Pair<Int, Int>? ->
            // The finish stamp has the last page to itself.
            onPageShown(page, pages.size + 1, firsts.getOrNull(page), at, chars.getOrElse(page) { 0 })
        }
        StoryPager(firsts, pageOf, place, reverse = false, startPage, shown, followPage, onFinish) { page ->
            Column(Modifier.fillMaxSize().padding(horizontal = PAGE_PADDING_H, vertical = padding)) {
                val shownLines = pages.getOrNull(page).orEmpty()
                // At large text a page's gaps may close up to fit another line (#1532).
                val pageGap = with(density) { (if (blocks == null) HorizontalText.pageGap(shownLines, lineHeight, gap, height, reading.sceneStarts, laid.lines.stageRoom) { nameHeights[it] } else gap).toDp() }
                shownLines.forEachIndexed { n, line ->
                    if (n > 0 && shownLines[n - 1].paragraph != line.paragraph) Spacer(Modifier.height(pageGap))
                    // A new scene's blank line, which a page never starts with (#2162).
                    if (n > 0 && HorizontalText.sceneBreak(shownLines[n - 1], line, reading.sceneStarts)) Spacer(Modifier.height(lineDp))
                    // The paragraph's stage lines over its first line (#2194).
                    if (StageRoom.opens(shownLines, n)) Stages(reading.stages[line.paragraph], laid.lines.stageHeights[line.paragraph], laid.lines.stageStyle)
                    val message = reading.messages.getOrElse(line.paragraph) { false }
                    // A speaker's name has a short row of its own above its line (#2146), so it draws a little into the
                    // line under it, whose top is room for furigana: where any shows under the name, the row takes that
                    // room too (#2165). A text message's draws up into the space above instead, as under it its bubble's
                    // tint would cover the phone's foot.
                    val tall = if (line.words.isEmpty()) {
                        Modifier.height(with(density) { nameHeights[line.paragraph].toDp() }).wrapContentHeight(if (message) Alignment.Bottom else Alignment.Top, unbounded = true)
                    } else {
                        Modifier.height(lineDp)
                    }
                    // The first line under a name that stays short draws nothing in the corner the name reaches into,
                    // so a tapped word's shading or its sentence's wash never covers the name (#2165). Nothing there has
                    // a reading, or the row would have made room for it.
                    val corner = nameCorners[line.paragraph]?.takeIf { n > 0 && shownLines[n - 1].paragraph == line.paragraph && shownLines[n - 1].words.isEmpty() }
                    val clear = if (corner == null) Modifier else Modifier.drawWithContent {
                        val (wide, deep) = corner
                        clipRect(-CLIP_ANYWHERE, deep, CLIP_ANYWHERE, CLIP_ANYWHERE) { this@drawWithContent.drawContent() }
                        clipRect(wide, -CLIP_ANYWHERE, CLIP_ANYWHERE, deep) { this@drawWithContent.drawContent() }
                    }
                    // Unbounded, so a hanging 」 is drawn past the edge rather than squeezed.
                    Row(tall.wrapContentWidth(Alignment.Start, unbounded = true).then(clear), verticalAlignment = Alignment.Bottom) {
                        if (line.words.isEmpty()) {
                            val label = reading.labels[line.paragraph].orEmpty()
                            if (message) {
                                // A text message's name has a phone after it, centred on the name's line (#2117).
                                SpeakerLabel(label, reading, nameStyle, rubySize.sp, family, nameColor, heard = WordSpeech.messageFrom(label))
                                val name = with(density) { (size * NAME_RATIO).sp.toDp() }
                                Box(
                                    Modifier.padding(start = name * (Speech.MESSAGE_MARK - PHONE_HEIGHT * PHONE_ASPECT))
                                        .height(with(density) { (size * NAME_RATIO).sp.toDp() * NAME_ROW_LINE.value }),
                                    contentAlignment = Alignment.Center,
                                ) { PhoneMark(nameColor, name * PHONE_HEIGHT) }
                            } else {
                                SpeakerLabel(label, reading, nameStyle, rubySize.sp, family, nameColor)
                            }
                        }
                        val start = set[line.paragraph].start(line.words)
                        // A quote that wraps carries on a character further in, so it never reads as narration (#1752).
                        if (!line.words.isEmpty() && start > 0f) Spacer(Modifier.width(with(density) { start.toDp() }))
                        // How each word is drawn beside its neighbours on the line (#1170, #1217), and which of its romaji
                        // are set tight. Lines are broken without it, so it moves no line or page.
                        // The words the line draws, each whole or the pieces of it on the line, with their boxes.
                        val segments = remember(splits, line) { if (line.words.isEmpty()) emptyList() else splits[line.paragraph].segments(line.words) }
                        val segmentBoxes = { (i, part): Pair<Int, IntRange?> ->
                            if (part == null) boxes[line.paragraph][i] else partBoxes[line.paragraph].getValue(i).slice(part)
                        }
                        val drawn = remember(boxes, flows, line, start, width) {
                            val p = line.paragraph
                            val words = segments.filter { it.first < boxes[p].size }
                            // A speaker's name has a row of its own, with no words.
                            if (words.isEmpty()) return@remember emptyList()
                            // Whether the line ends with its paragraph's note marker, after its words.
                            val marked = words.size < segments.size
                            // The room left past the line's last word, where its reading may move (never past a note's marker).
                            val room = if (marked) 0f else width - start - line.words.sumOf { flows[p][it].width.toDouble() }.toFloat() - flows[p][line.words.last].overhang
                            val (last, lastPart) = words.last()
                            // The bare kana after the line's last word, which its last reading may overhang: the next word's,
                            // or the next piece's where the word carries on on the next line.
                            val after = if (lastPart != null && lastPart.last < partBoxes[p].getValue(last).lastIndex) RubyFit.after(partBoxes[p].getValue(last)[lastPart.last + 1])
                            else afters[p].getOrElse(last + 1) { 0f }
                            val padding = with(density) { PAGE_PADDING_H.toPx() }
                            // Romaji starting a line at the margin may hang into it as over a kana this wide (half of it
                            // less the gap), at most half the page's padding, clear of a phone's curved edge (#1310).
                            val lead = if (start == 0f) minOf(charWidth, padding + 2 * RubyFit.GAP * charWidth) else 0f
                            // Romaji ending one may run on into the room past it, and half the padding.
                            val limit = if (marked) null else flows[p][line.words.last].let { it.width + it.overhang } + room.coerceAtLeast(0f) + padding / 2
                            val sides = RubyFit.line(words.map(segmentBoxes), charWidth, after, room, lead, limit)
                            words.mapIndexed { k, segment ->
                                val side = sides[k]
                                val pieces = segmentBoxes(segment)
                                // Only romaji can be set tight, so a word with none (every word, for a kana reader) isn't fitted twice.
                                if (pieces.none { it.romaji && it.tight > 0f }) return@mapIndexed side to emptySet<Int>()
                                val fit = RubyFit.word(pieces, charWidth, side.after, side.before, side.push, side.pull, side.clear, side.limit)
                                side to fit.places.indices.filter { fit.places[it].tight }.toSet()
                            }
                        }
                        // A text message's lines on a tint behind their words, reaching down to the next line of the message,
                        // a message carried on in the next paragraph too, so they read as one block (#2117).
                        val tint = if (!message || line.words.isEmpty()) Modifier else {
                            val p = line.paragraph
                            val last = line.words.last >= flows[p].lastIndex
                            val next = shownLines.getOrNull(n + 1)
                            val carries = last && next != null && next.paragraph == p + 1 && next.paragraph !in reading.sceneStarts && reading.messages.getOrElse(p + 1) { false } && reading.speakers.getOrNull(p + 1) == null
                            val below = when {
                                carries -> pageGap + MESSAGE_TINT_JOIN
                                last -> MESSAGE_TINT_FOOT
                                else -> MESSAGE_TINT_JOIN
                            }
                            Modifier.fillMaxHeight().messageTint(messageTint(), with(density) { rubySize.sp.toPx() } * RUBY_LINE.value * MESSAGE_TINT_TOP, below)
                        }
                        Row(tint, verticalAlignment = Alignment.Bottom) {
                        for ((k, segment) in segments.withIndex()) {
                            val p = line.paragraph
                            val (i, part) = segment
                            val word = reading.paragraphs[p].getOrNull(i)
                            if (word == null) {
                                // Past the paragraph's words: its note's marker.
                                NoteMarker(
                                    textSize = size.sp,
                                    open = openNote == p,
                                    onClick = { onNote(p) },
                                    modifier = Modifier.width(with(density) { markerWidth.toDp() }).height(with(density) { (size.sp.toPx() * TEXT_LINE.value).toDp() }),
                                )
                                continue
                            }
                            val (side, tight) = drawn[k]
                            StoryWord(
                                word = word,
                                next = reading.paragraphs[p].getOrNull(i + 1),
                                previous = reading.paragraphs[p].getOrNull(i - 1),
                                // A word broken across lines is said once, where it starts.
                                heard = if (part != null && part.first > 0) null else WordSpeech.label(reading.paragraphs[p], i),
                                reading = reading,
                                selected = selected == (p to i),
                                lit = (p to i) in lit,
                                washed = (p to i) in washed,
                                spoken = spoken == (p to i),
                                onTap = { if (word.tappable()) onTap(p, i) else onBlank() },
                                onHold = { onHold(p, i) },
                                size = size.sp,
                                rubySize = rubySize.sp,
                                family = family,
                                newGrammar = reading.newGrammar(p, i),
                                after = side.after,
                                before = side.before,
                                push = side.push,
                                pull = side.pull,
                                clear = side.clear,
                                limit = side.limit,
                                tight = tight,
                                part = part,
                                unnamed = reading.hidesName(p),
                                rubyRise = READER_RUBY_RISE,
                            )
                        }
                        }
                    }
                    // A warm-up sentence's English, read after its words, in the quiet colour.
                    line.words.takeIf { !it.isEmpty() }?.let { glosses[line.paragraph to it.last] }?.let { (english, _, start) ->
                        Text(
                            english,
                            style = glossStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = with(density) { start.toDp() }, bottom = GLOSS_GAP),
                        )
                    }
                    // Stage lines after the text's last line.
                    if (laid.lines.stageRoom.after(line) > 0f) {
                        // A paragraph's gap above, as stage lines over a paragraph have, so they don't read as its English.
                        Spacer(Modifier.height(pageGap))
                        val end = reading.stages.keys.filter { it >= reading.paragraphs.size }
                        for (p in end.sorted()) Stages(reading.stages[p], laid.lines.stageHeights[p], laid.lines.stageStyle)
                    }
                }
            }
        }
    }
}

/** Far enough past any edge of a line to clip nothing there. */
private const val CLIP_ANYWHERE = 100_000f

/** A speaker's name's line in its own row: tight, so it sits close over its quote. */
private val NAME_ROW_LINE = Speech.NAME_LINE.em

/** The story broken into lines at one text size and width. */
private class Lines(
    val size: Float,
    val rubySize: Float,
    val markerWidth: Float,
    val nameStyle: TextStyle,
    val charWidth: Float,
    val lineHeight: Float,
    val boxes: List<List<List<RubyBox>>>,
    val afters: List<List<Float>>,
    /** Each paragraph's words as its lines were broken, a word too wide for a line in pieces ([WideWords]). */
    val splits: List<SplitFlow>,
    /** The boxes of each piece of those words, by paragraph and word. */
    val partBoxes: List<Map<Int, List<RubyBox>>>,
    /** [splits]' flows: each line is a range of their items. */
    val flows: List<List<FlowWord>>,
    /** How tall each paragraph's speaker's name row is, where it has one. */
    val nameHeights: List<Float>,
    /** Where a name's short row reaches into its quote's first line, nothing under it having a reading: how wide and deep. */
    val nameCorners: List<Pair<Float, Float>?>,
    val blocks: List<SentenceLines>?,
    val set: List<StoryLines>,
    val glossStyle: TextStyle,
    /** Each sentence's English, by its paragraph and last word, with how tall it's drawn and where it starts. */
    val glosses: Map<Pair<Int, Int>, Triple<String, Float, Float>>,
    /** How stage lines are drawn (#2194), and each one's height as drawn, by the paragraph it's before. */
    val stageStyle: TextStyle,
    val stageHeights: Map<Int, List<Float>>,
    /** The room they take on a page, as pages are broken ([StageRoom]). */
    val stageRoom: StageRoom,
)

/** The story's [lines] broken into pages: what [HorizontalStory] draws. */
private class Laid(
    val lines: Lines,
    val pages: List<List<TextLine>>,
    /** Whether a warm-up sentence breaks across pages. */
    val split: Boolean,
    /** Whether every page's lines and English fit it. */
    val fits: Boolean,
)

/** [reading]'s words measured at one text size, as [StoryWord] draws them. */
private class Measured(
    val size: Float,
    val markerWidth: Float,
    val boxes: List<List<List<RubyBox>>>,
    val afters: List<List<Float>>,
    val charWidth: Float,
    val flows: List<List<FlowWord>>,
)

/** Measures [reading]'s words at text size [size], once a size: [lineUp] and [paginate] run again more often. */
private fun measure(reading: StoryReading, size: Float, family: FontFamily, measurer: TextMeasurer, density: Density): Measured {
    // Words measured as StoryWord draws them, each piece placed as RubyFit says.
    val rubySize = size * RUBY_RATIO
    // A note's marker, with a little room before it, ends its paragraph and never starts a line.
    val markerWidth = run {
        val style = TextStyle(fontSize = (size * MARKER_RATIO).sp, fontFamily = Gothic, fontWeight = FontWeight.Bold)
        measurer.measure("注", style, softWrap = false).size.width + with(density) { (MARKER_PADDING * 2 + MARKER_BORDER * 2).toPx() + (size * 0.4f).sp.toPx() }
    }
    // Each word's pieces measured once, for both its width and the bare kana it starts with; romaji set tight too.
    val boxes = run {
        val base = storyText(size.sp, family)
        val ruby = storyText(rubySize.sp, family)
        val tight = tightText(rubySize.sp, family)
        reading.paragraphs.map { words ->
            words.mapIndexed { i, word ->
                val showRuby = reading.showsRuby(word)
                reading.pieces(words, i).map { piece ->
                    piece.box(
                        measurer.measure(piece.base, base, softWrap = false).size.width,
                        measurer.measure(piece.ruby ?: " ", ruby, softWrap = false).size.width,
                        showRuby,
                        if (piece.romaji) measurer.measure(piece.ruby ?: " ", tight, softWrap = false).size.width else 0,
                    )
                }
            }
        }
    }
    // The width of the bare kana each word starts with (0 for a kanji or romaji), which a reading before it may overhang.
    val afters = boxes.map { words -> words.map { w -> RubyFit.after(w.firstOrNull()) } }
    val charWidth = with(density) { size.sp.toPx() }
    val flows = reading.paragraphs.mapIndexed { p, words ->
        // As wide as StoryWord draws them.
        RubyFit.flow(boxes[p], charWidth).mapIndexed { i, fit -> FlowWord(words[i].surface, fit.width.toFloat(), overhang = fit.overhang) } +
            listOfNotNull(FlowWord("注", markerWidth, glued = true).takeIf { p in reading.notes })
    }
    return Measured(size, markerWidth, boxes, afters, charWidth, flows)
}

/** [reading]'s words, [measured] at one size, broken into lines [width] wide. */
private fun lineUp(
    reading: StoryReading,
    measured: Measured,
    family: FontFamily,
    measurer: TextMeasurer,
    density: Density,
    body: TextStyle,
    width: Float,
    gap: Float,
    margin: Float,
): Lines {
    val size = measured.size
    val rubySize = size * RUBY_RATIO
    val markerWidth = measured.markerWidth
    val boxes = measured.boxes
    val afters = measured.afters
    val charWidth = measured.charWidth
    // Script style: a line of dialogue has its speaker's name on a short row above it (#2146), and a quote that
    // wraps carries on a character further in, named or not.
    val nameStyle = TextStyle(fontSize = (size * NAME_RATIO).sp, lineHeight = NAME_ROW_LINE, fontFamily = family)
    val lineHeight = with(density) { rubySize.sp.toPx() * RUBY_LINE.value + size.sp.toPx() * TEXT_LINE.value }
    val named = reading.paragraphs.indices.map { reading.shownSpeakers.getOrNull(it) != null }
    // A warm-up's sentences each start a line, with their English under them (#843): each sentence's lines.
    val sentences = if (reading.glossed) reading.paragraphs.indices.map(reading::sentencesOf) else null
    // A word too wide for a line of its own breaks inside it, at the page's size, rather than run off the screen
    // (#1346) or be drawn smaller than the lines round it (#2022): its pieces measured as StoryWord draws them.
    val partBoxes = reading.paragraphs.map { HashMap<Int, List<RubyBox>>() }
    val laidOut = measured.flows.mapIndexed { p, flow ->
        val words = reading.paragraphs[p]
        val parts = { i: Int ->
            val showRuby = reading.showsRuby(words[i])
            val parts = wordParts(reading.pieces(words, i), showRuby)
            val pieces = parts.map { part ->
                part.box(
                    measurer.measure(part.base, storyText(size.sp, family), softWrap = false).size.width,
                    measurer.measure(part.ruby ?: " ", storyText(rubySize.sp, family), softWrap = false).size.width,
                    showRuby,
                    if (part.romaji) measurer.measure(part.ruby ?: " ", tightText(rubySize.sp, family), softWrap = false).size.width else 0,
                )
            }
            partBoxes[p][i] = pieces
            val fit = RubyFit.word(pieces, charWidth, afters[p].getOrElse(i + 1) { 0f })
            parts.mapIndexed { n, part -> FlowWord(part.base, fit.widths[n].toFloat(), overhang = if (n == parts.lastIndex) flow[i].overhang else 0f) }
        }
        val quote = Speech.opensQuote(words)
        if (sentences == null) WideWords.story(flow, width, charWidth, named[p], quote, margin, parts).let { (split, set) -> split to (set to null) }
        else WideWords.sentences(flow, sentences[p].map { it.words }, width, charWidth, named[p], quote, margin, parts).let { (split, set) ->
            split to (StoryLines(set.sentences.flatten(), set.wrap) to set)
        }
    }
    val splits = laidOut.map { it.first }
    val flows = splits.map { it.words }
    val blocks = sentences?.let { laidOut.map { it.second.second!! } }
    val set = laidOut.map { it.second.first }
    // The name, its furigana or romaji where any piece of it shows one, and room for the readings of its quote's first
    // words where any sit under it (#2165): the short row reaches into the top of the line below, which is theirs. Not a
    // text message's, which sits up off its tinted line, clear of its readings.
    val nameEm = with(density) { (size * NAME_RATIO).sp.toPx() }
    val rubyRoom = with(density) { rubySize.sp.toPx() * RUBY_LINE.value }
    // Where the row stays short, the corner of the line under it the name reaches into: how wide and how deep (#2165).
    val nameCorners = MutableList<Pair<Float, Float>?>(reading.paragraphs.size) { null }
    val nameHeights = reading.paragraphs.indices.map { p ->
        val label = reading.labels.getOrNull(p)
        val reads = label?.let(reading::labelPieces)?.any { it.second } == true
        val first = set[p].lines.getOrNull(1)?.takeIf { named[p] && set[p].lines.first().isEmpty() }
        if (label == null || first == null || reading.messages.getOrElse(p) { false }) return@map nameEm * Speech.NAME_ROW + if (reads) rubyRoom else 0f
        val nameWidth = reading.labelWidth(label, nameStyle, rubySize.sp, family, measurer).toFloat()
        val under = HorizontalText.readsUnderName(
            nameWidth, set[p].start(first),
            first.map { k ->
                val i = splits[p].word(k)
                flows[p][k].width to if (i >= boxes[p].size) emptyList() else if (splits[p].parts[k].whole) boxes[p][i] else listOf(partBoxes[p].getValue(i)[splits[p].parts[k].part])
            },
            charWidth * HorizontalText.NAME_RUBY_SLACK,
        )
        if (!under) nameCorners[p] = nameWidth to nameEm * (Speech.NAME_LINE - Speech.NAME_ROW)
        nameEm * Speech.NAME_ROW + (if (reads) rubyRoom else 0f) + if (under) HorizontalText.nameClearance(nameEm, rubyRoom) else 0f
    }
    val glossStyle = glossStyle(body, size)
    val glossGap = with(density) { GLOSS_GAP.toPx() }
    val glosses = if (sentences == null || blocks == null) emptyMap() else buildMap {
        sentences.forEachIndexed { p, all ->
            all.forEachIndexed { k, sentence ->
                val english = sentence.translation ?: return@forEachIndexed
                val last = blocks[p].sentences[k].lastOrNull()?.takeIf { !it.isEmpty() }?.last ?: return@forEachIndexed
                // The English starts where its sentence does: at the margin, or in with its quote's later lines.
                val start = blocks[p].sentences[k].firstOrNull { !it.isEmpty() }?.let(set[p]::start) ?: 0f
                val room = (width - start).roundToInt().coerceAtLeast(1)
                val tall = measurer.measure(english, glossStyle, constraints = Constraints(maxWidth = room)).size.height + glossGap
                put(p to last, Triple(english, tall, start))
            }
        }
    }
    // Stage lines (#2194): English on lines of their own, wrapped at the page's width, each as tall as it's drawn.
    val stageStyle = stageStyle(body, size)
    val stageTall = HashMap<String, Float>()
    val tallOf = { text: String ->
        stageTall.getOrPut(text) { measurer.measure(text, stageStyle, constraints = Constraints(maxWidth = width.roundToInt().coerceAtLeast(1))).size.height.toFloat() }
    }
    // A stage line over a speaker's name row leaves room under it for the name's reading (#2200), in its last line's height.
    val stageClear = { p: Int -> if (named.getOrElse(p) { false }) StageRoom.nameClear(nameEm) else 0f }
    val stageHeights = reading.stages.mapValues { (p, texts) -> texts.map(tallOf).toMutableList().also { if (p < set.size && it.isNotEmpty()) it[it.lastIndex] += stageClear(p) } }
    val stageRoom = StageRoom.of(reading.stages.flatMap { (p, texts) -> texts.map { StageLine(p, it) } }, set.map { it.lines }, gap, stageClear, tallOf)
    return Lines(
        size, rubySize, markerWidth, nameStyle, charWidth, lineHeight, boxes, afters, splits, partBoxes, flows, nameHeights, nameCorners, blocks, set,
        glossStyle, glosses, stageStyle, stageHeights, stageRoom,
    )
}

/** [lines] broken into pages [height] tall, with [gap] between paragraphs. */
private fun paginate(lines: Lines, gap: Float, height: Float, scenes: Set<Int>): Laid {
    val flows = lines.flows
    val set = lines.set
    val nameHeights = lines.nameHeights
    val blocks = lines.blocks
    val glosses = lines.glosses
    val lineHeight = lines.lineHeight
    val stages = lines.stageRoom
    val pages = if (blocks == null) HorizontalText.pages(flows, set.map { it.lines }, lineHeight, gap, height, scenes, stages) { nameHeights[it] }
    else {
        val english = blocks.mapIndexed { p, sentenceLines ->
            sentenceLines.sentences.map { block -> block.lastOrNull()?.let { glosses[p to it.last]?.second } ?: 0f }
        }
        // A name's row, a paragraph's first line, is shorter than a line of text.
        val short = { p: Int -> if (set[p].lines.firstOrNull()?.isEmpty() == true) lineHeight - nameHeights[p] else 0f }
        // The stage lines over each paragraph, and those after the last under it, at the paragraph count.
        val staged = lines.stageHeights.mapValues { (p, tall) -> tall.sum() + if (p >= set.size) gap else 0f }
        HorizontalText.blockPages(blocks.map { b -> b.sentences.map { it.size } }, english, lineHeight, gap, height, scenes, staged, short).map { page ->
            page.flatMap { part -> blocks[part.paragraph].sentences[part.sentence].slice(part.lines).map { TextLine(part.paragraph, it) } }
        }
    }
    // Each sentence's last line is on the page with its first, or it broke across pages.
    val split = blocks != null && blocks.withIndex().any { (p, b) ->
        b.sentences.any { lines -> lines.isNotEmpty() && pageOfLine(pages, p, lines.first()) != pageOfLine(pages, p, lines.last()) }
    }
    // Each page's lines, the English under any that end a sentence and the gaps between paragraphs, within the page,
    // with a pixel spare for the line's rounding and the English's.
    val fits = blocks == null || pages.all { page ->
        HorizontalText.tall(page, lineHeight, scenes) { nameHeights[it] } + stages.on(page) +
            page.sumOf { line -> (glosses[line.paragraph to line.words.last]?.second ?: 0f).toDouble() } +
            page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph } * gap <= height - 2f
    }
    return Laid(lines, pages, split, fits)
}


/** A warm-up sentence's English at text size [size]. */
private fun glossStyle(body: TextStyle, size: Float) = body.copy(fontSize = (size * GLOSS_RATIO).sp, lineHeight = (size * GLOSS_RATIO * GLOSS_LINE).sp)

/** A stage line at text size [size] (#2194): the app's English, italic, a little over half the story's size. */
internal fun stageStyle(body: TextStyle, size: Float) =
    body.copy(fontSize = (size * StageRoom.RATIO).sp, lineHeight = (size * StageRoom.RATIO * StageRoom.LINE).sp, fontStyle = FontStyle.Italic)

/** Stage lines [texts], each as tall as pages were broken for ([heights]). */
@Composable
private fun Stages(texts: List<String>?, heights: List<Float>?, style: TextStyle) {
    if (texts.isNullOrEmpty()) return
    val density = LocalDensity.current
    texts.forEachIndexed { k, text ->
        val tall = heights?.getOrNull(k)
        StageText(text, style, Modifier.fillMaxWidth().then(if (tall == null) Modifier else Modifier.height(with(density) { tall.toDp() })))
    }
}

/** A stage line, for tests. */
internal const val STAGE_LINE = "stage-line"

/**
 * A stage line drawn [tall] as pages were broken for it (#2194): quiet English, read as plain text by a screen reader,
 * with no taps of its own.
 */
@Composable
internal fun StageText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.testTag(STAGE_LINE))
}

private fun pageOfLine(pages: List<List<TextLine>>, p: Int, words: IntRange) =
    pages.indexOfFirst { page -> page.any { it.paragraph == p && it.words == words } }

/**
 * [content] drawn [scale] times its size, taking that much room, from its bottom left so it sits on the line as the
 * words beside it do; taps land on it as drawn. A word too wide for a lesson's line is drawn this way ([HorizontalText.shrink]).
 */
@Composable
internal fun Shrunk(scale: Float, content: @Composable () -> Unit) {
    if (scale >= 1f) return content()
    Box(
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
            layout(floor(placeable.width * scale).toInt(), placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 1f)
                }
            }
        },
    ) { content() }
}
