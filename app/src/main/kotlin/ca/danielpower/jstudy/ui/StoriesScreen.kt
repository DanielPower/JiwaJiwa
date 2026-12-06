package ca.danielpower.jstudy.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.FlowWord
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.GrammarPoint
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.HorizontalText
import ca.danielpower.jstudy.core.TextLine
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.LessonBlock
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.LibraryStory
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.RubyBox
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.Waits
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.grammarPoint
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.core.labelRomaji
import ca.danielpower.jstudy.core.needsRomaji
import ca.danielpower.jstudy.core.unexplainedConjugation
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.LockTopic
import ca.danielpower.jstudy.data.LinePreview
import ca.danielpower.jstudy.data.ReaderFont
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.data.SpeechSettings
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.finished
import ca.danielpower.jstudy.data.holds
import ca.danielpower.jstudy.core.TaughtEarlier
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.levelLabel
import ca.danielpower.jstudy.data.library
import ca.danielpower.jstudy.data.libraryOrder
import ca.danielpower.jstudy.data.libraryStory
import ca.danielpower.jstudy.data.pastFoundation
import ca.danielpower.jstudy.data.started
import ca.danielpower.jstudy.core.taughtEarlier
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import ca.danielpower.jstudy.core.branchStatus
import ca.danielpower.jstudy.core.startReason
import ca.danielpower.jstudy.core.easyRead
import ca.danielpower.jstudy.core.warmUpKana
import ca.danielpower.jstudy.core.newLabel
import ca.danielpower.jstudy.core.nowIn
import ca.danielpower.jstudy.core.progressStories
import ca.danielpower.jstudy.core.lockReason
import ca.danielpower.jstudy.core.lockWords
import ca.danielpower.jstudy.core.stillLocked
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.waitsRow
import ca.danielpower.jstudy.core.lockGrammar
import ca.danielpower.jstudy.core.commonSourcesLine
import ca.danielpower.jstudy.core.lockTopicRows
import ca.danielpower.jstudy.core.lockRow
import ca.danielpower.jstudy.core.lockSources
import ca.danielpower.jstudy.core.inSentence
import ca.danielpower.jstudy.core.topicLabel
import ca.danielpower.jstudy.core.chapterName

// ------------------------------------------------------------------ list

/**
 * One row of the Read tab, in order, with a [key] that stays the same while
 * the list changes around it. The tab is a lazy list of these, so only the
 * rows on screen are composed: composing every story up front made tapping
 * Read one long frame, longer with every story added (#404).
 */
internal sealed interface ReadRow {
    val key: String

    data object Title : ReadRow { override val key = "title" }
    data object Progress : ReadRow { override val key = "progress" }
    data class PaceMeter(val pace: Pace) : ReadRow { override val key = "pace" }
    data class Nudge(val pace: Pace) : ReadRow { override val key = "nudge" }
    /** A section's label; [gap] puts a little more space above it. */
    data class Label(val text: String, val gap: Boolean, override val key: String = "label:$text") : ReadRow
    data class NothingNew(val entry: ChapterEntry) : ReadRow { override val key = "nothing-new:${entry.chapter.story.id}" }
    data object NoneWithNothingNew : ReadRow { override val key = "none-with-nothing-new" }
    /**
     * A story, under the section [section]; [dimmed] while ones with nothing new lead. [origin] is the
     * line under its title: a library story's genres and length, or what an unread path story follows.
     */
    data class Story(
        val entry: SeriesEntry,
        val section: String,
        val next: ChapterEntry? = entry.next,
        val origin: String? = null,
        val lead: Boolean = false,
        val quiet: Boolean = false,
        val dimmed: Boolean = false,
        /** A library story that just opened ([Library.justOpened]), marked "New" (#904). */
        val new: Boolean = false,
    ) : ReadRow { override val key = "$section:${entry.series.id}" }
    /** The library's genres you like, with the link to change them, under its label. */
    data class Picks(val liked: List<String>) : ReadRow { override val key = "picks" }
    /** Told once to someone who read before the library: side stories and branches are now one library. */
    data object LibraryNote : ReadRow { override val key = "library-note" }
    /** The library's chips: For you, each genre, All; [selected] is one of their ids ([LibraryView.chip]). */
    data class Chips(val genres: List<Genre>, val selected: String) : ReadRow { override val key = "chips" }
    /** A fold in the library: [kind] is which ([LibraryFold]), [count] the stories under it. */
    data class Fold(val kind: LibraryFold, val count: Int, val open: Boolean) : ReadRow {
        override val key = "fold:${kind.name}"
        val label get() = when (kind) {
            LibraryFold.ALL -> "All stories · $count"
            LibraryFold.MORE -> "More · $count"
            LibraryFold.READ -> "Read · $count"
            LibraryFold.OPENS -> "Opens as you learn · $count"
        }
    }
    /** A story under a library fold, on a smaller card; [origin] as for [Story]. */
    data class Folded(val entry: SeriesEntry, val fold: LibraryFold, val origin: String?) : ReadRow {
        override val key = "${fold.name}:${entry.series.id}"
    }
    data class AtLevelFold(val count: Int, val open: Boolean) : ReadRow { override val key = "at-level" }
    data class AtLevel(val entry: SeriesEntry) : ReadRow { override val key = "at-level:${entry.series.id}" }
    data object OptionalNote : ReadRow { override val key = "optional-note" }
    data class ComingUpFold(val count: Int, val open: Boolean) : ReadRow { override val key = "coming-up" }
    /** A locked story; with a [scene], one waiting on the chapter it carries on from, which says so and opens no sheet. */
    data class Locked(val entry: SeriesEntry, val first: ChapterEntry, override val key: String = "coming-up:${entry.series.id}", val scene: String? = null) : ReadRow
}

/** The library's folds: the rest before the foundation's end, the rest of a chip, the ones read, the ones not open yet. */
internal enum class LibraryFold { ALL, MORE, READ, OPENS }

/** Which library chip is picked and which of its folds are open. */
internal data class LibraryView(
    val chip: String = FOR_YOU,
    val open: Set<LibraryFold> = emptySet(),
) {
    fun toggled(fold: LibraryFold) = copy(open = if (fold in open) open - fold else open + fold)

    companion object {
        const val FOR_YOU = "for-you"
        const val ALL = "all"
    }
}

/**
 * The library stories Home's "or" line may name as a new story ([Library.offers]): unstarted, with their
 * first chapter open (past those at your level), so a new story never starts part way in, best first.
 */
internal fun openLibrary(path: List<SeriesEntry>, liked: Set<String>, place: ReaderPlace?): List<SeriesEntry> {
    val past = pastFoundation(path)
    val candidates = path.filter { e -> e.library && e.chapters.firstOrNull { !it.atLevel }?.ready == true && e.readCount == 0 && !holds(e, place) }
    val byId = candidates.associateBy { it.series.id }
    return Library.offers(Library.rank(candidates.mapIndexed { i, e -> libraryStory(e, i, place) }, liked, past), past).map { byId.getValue(it.id) }
}

/**
 * The line under a library story's title: its genres and length ("Food · Everyday · 5 chapters"), and
 * its JLPT level once you've picked a reading level ([showLevel], #90). No starting point: what matters
 * is whether it's open and what's new in it (#684).
 */
internal fun libraryLine(series: PathSeries, genres: List<Genre>, showLevel: Boolean): String =
    (series.genres.mapNotNull { id -> genres.firstOrNull { it.id == id }?.label } +
        (if (series.single) "1 chapter" else "${series.chapters.size} chapters") +
        listOfNotNull(series.level?.takeIf { showLevel })).joinToString(" · ")

/** A story on the path, not the library, with a chapter open to read. */
private fun openOnPath(entry: SeriesEntry) = !entry.library && entry.next != null

/** The Read tab's rows for [state], with the folds open or not and the library as [view] shows it. */
internal fun readRows(state: Screen.Stories, atLevelOpen: Boolean, comingUpOpen: Boolean, view: LibraryView = LibraryView()): List<ReadRow> = buildList {
    add(ReadRow.Title)
    // The stories that come with the app, shown once a chapter is within reach.
    // Those already at your level are folded away after them.
    val atLevel = state.path.filter { it.atLevel }
    // Warm-ups you skipped come after the stories instead, with the ones you read (#224).
    val aside = state.aside
    // Finished stories go after the ones with something left to read (#311).
    val shown = state.path.filter { it.shown && !it.atLevel && it.series.id != aside?.series?.id }.sortedBy { it.finished }
    val pace = state.pace
    fun atLevelFold(stories: List<SeriesEntry>) {
        if (stories.isEmpty()) return
        add(ReadRow.AtLevelFold(stories.size, atLevelOpen))
        if (atLevelOpen) stories.forEach { add(ReadRow.AtLevel(it)) }
    }
    // Not on a fresh install: before anything is read, "0 of 217 chapters" and "0 of 20 words" are only
    // more to take in ahead of the first story. Any chapter read brings both, a kana warm-up too (#605).
    val begun = state.path.any { e -> e.chapters.any { it.read } }
    if (begun && progressStories(state.path).isNotEmpty()) add(ReadRow.Progress)
    if (begun && pace != null) add(ReadRow.PaceMeter(pace))
    val lead = state.next?.let { n -> state.path.firstOrNull { it.series.id == n.series.id } }
    val nudged = pace != null && (pace.nudge || state.nothingNewFirst)
    if (nudged) {
        // Past today's limit, behind on reviews, or asked for: what you can read with nothing new comes first.
        // Asked for under the limit, the list says enough on its own.
        if (pace!!.nudge) add(ReadRow.Nudge(pace))
        if (state.nothingNew.isNotEmpty()) {
            add(ReadRow.Label("Chapters with no new words", gap = pace.nudge))
            state.nothingNew.forEach { add(ReadRow.NothingNew(it)) }
        } else {
            add(ReadRow.NoneWithNothingNew)
        }
        val listed = state.nothingNew.filter { it.series.single }.map { it.series.id }.toSet()
        val onPath = shown.filter { !it.library && it.series.id !in listed }
        if (onPath.isNotEmpty()) {
            add(ReadRow.Label("Your path", gap = true))
            // Stories with a chapter open come first here too (#516).
            onPath.sortedByDescending { openOnPath(it) }.forEach { add(ReadRow.Story(it, "path", origin = state.follows[it.series.id], dimmed = true)) }
        }
        atLevelFold(atLevel)
        library(state, view, shown.filter { it.library && it.series.id !in listed }, emptyList(), dimmed = true)
    } else {
        // Home's pick leads (#295), library story or not, with the path's other open stories right under it (#516),
        // then the library.
        val path = shown.filter { !it.library && it.series.id != lead?.series?.id }
        val (upNext, rest) = path.partition { openOnPath(it) }
        // Waiting for more but not finished: still on your path. Finished ones go under the library's "Read".
        val (finishedPath, waiting) = rest.partition { it.finished }
        // With every path story read, the bar says so, so what's next isn't "on your path" (#958).
        val main = progressStories(state.path)
        val pathDone = main.isNotEmpty() && main.all { it.finished }
        if (lead != null || upNext.isNotEmpty() || waiting.isNotEmpty()) add(ReadRow.Label(if (pathDone) "Next to read" else "Next on your path", gap = false))
        if (lead != null) {
            val origin = if (lead.library) libraryLine(lead.series, state.genres, state.showLevel) else state.follows[lead.series.id]
            add(ReadRow.Story(lead, "lead", next = state.next, origin = origin, lead = true))
        }
        (upNext + waiting).forEach { add(ReadRow.Story(it, "main", origin = state.follows[it.series.id])) }
        library(state, view, shown.filter { it.library && it.series.id != lead?.series?.id }, finishedPath, dimmed = false)
        // After them, so the stories above are the ones to read next.
        atLevelFold(atLevel.filter { it.series.id != lead?.series?.id })
    }
    if (aside != null) {
        add(ReadRow.Label("Optional", gap = true))
        add(ReadRow.OptionalNote)
        add(ReadRow.Story(aside, "optional", quiet = true))
    }
    // The path's stories not open yet, folded away, each with why it's locked. The library's are in its own fold.
    val waiting = state.path.filter { !it.shown && it.chapters.isNotEmpty() && !it.library }
    if (waiting.isNotEmpty()) {
        add(ReadRow.ComingUpFold(waiting.size, comingUpOpen))
        if (comingUpOpen) waiting.forEach { add(ReadRow.Locked(it, it.chapters.first())) }
    }
}

/**
 * The library (#684): stories by genre, best for you first ([Library.rank]). Before the foundation's end a
 * few show and the rest fold under "All stories"; past it, with more than [Library.CHIPS_PAST] open, chips
 * pick For you, a genre or All, each showing [Library.SHOWN] before "More". Then the ones read (with the
 * path's [finishedPath]) and, under a genre or All, the ones not open yet.
 */
private fun MutableList<ReadRow>.library(state: Screen.Stories, view: LibraryView, open: List<SeriesEntry>, finishedPath: List<SeriesEntry>, dimmed: Boolean) {
    val past = pastFoundation(state.path)
    // A story set in the foundation waits, under "Opens as you learn", until you've read the scene it carries on from.
    // One that just opened comes near the top for a few days, marked "New" (#904).
    val ordered = libraryOrder(open.filter { it.series.id !in state.sceneWaits }, state.liked, past, state.place, state.opened, state.now)
    val (finished, unfinished) = ordered.partition { it.finished }
    val locked = state.path.filter { it.library && (!it.shown || it.series.id in state.sceneWaits) && !it.atLevel && it.chapters.isNotEmpty() }
    if (unfinished.isEmpty() && finished.isEmpty() && finishedPath.isEmpty() && locked.isEmpty()) return
    add(ReadRow.Label("Library", gap = true))
    // The note has its own "Pick what you like", so the link waits until it's gone.
    val note = state.libraryNote && !dimmed
    if (note) add(ReadRow.LibraryNote)
    else if (state.genres.isNotEmpty()) add(ReadRow.Picks(state.genres.filter { it.id in state.liked }.map { it.label }))
    fun origin(e: SeriesEntry) = libraryLine(e.series, state.genres, state.showLevel)
    fun story(e: SeriesEntry) = ReadRow.Story(
        e, "library", origin = origin(e), dimmed = dimmed,
        new = !started(e, state.place) && !e.finished && Library.justOpened(state.opened[e.series.id], state.now),
    )
    fun fold(kind: LibraryFold, stories: List<SeriesEntry>) {
        if (stories.isEmpty()) return
        add(ReadRow.Fold(kind, stories.size, kind in view.open))
        if (kind in view.open) stories.forEach { add(ReadRow.Folded(it, kind, if (it.library) origin(it) else state.follows[it.series.id])) }
    }
    val chips = past && unfinished.size > Library.CHIPS_PAST
    val chip = view.chip.takeIf { c -> chips && (c == LibraryView.ALL || state.genres.any { it.id == c }) } ?: LibraryView.FOR_YOU
    fun inChip(e: SeriesEntry) = chip == LibraryView.FOR_YOU || chip == LibraryView.ALL || chip in e.series.genres
    if (chips) {
        add(ReadRow.Chips(state.genres, chip))
        val list = unfinished.filter(::inChip)
        list.take(Library.SHOWN).forEach { add(story(it)) }
        fold(LibraryFold.MORE, list.drop(Library.SHOWN))
    } else if (past) {
        unfinished.forEach { add(story(it)) }
    } else {
        // A few, so there's an obvious one to pick however many are open: every one you're reading, and at least one new.
        val going = unfinished.count { started(it, state.place) }
        val top = going + minOf(unfinished.size - going, maxOf(1, Library.FIRST - going))
        unfinished.take(top).forEach { add(story(it)) }
        fold(LibraryFold.ALL, unfinished.drop(top))
    }
    fold(LibraryFold.READ, (if (chip == LibraryView.FOR_YOU || chip == LibraryView.ALL) finishedPath else emptyList()) + finished.filter(::inChip))
    // Not under For you: that's what you can read now.
    if (chip != LibraryView.FOR_YOU || !chips) {
        val opens = locked.filter(::inChip)
        if (opens.isNotEmpty()) {
            add(ReadRow.Fold(LibraryFold.OPENS, opens.size, LibraryFold.OPENS in view.open))
            if (LibraryFold.OPENS in view.open) opens.forEach { add(ReadRow.Locked(it, it.chapters.first(), key = "opens:${it.series.id}", scene = state.sceneWaits[it.series.id])) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesScreen(state: Screen.Stories, vm: AppViewModel) {
    val list = rememberLazyListState()
    // Sent here for something with nothing new: start at the top, where those stories now lead.
    LaunchedEffect(state.nothingNewFirst) { if (state.nothingNewFirst) list.scrollToItem(0) }
    var atLevelOpen by rememberSaveable { mutableStateOf(false) }
    var comingUpOpen by rememberSaveable { mutableStateOf(false) }
    var chip by rememberSaveable { mutableStateOf(LibraryView.FOR_YOU) }
    var folds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val view = LibraryView(chip, folds.mapNotNull { f -> LibraryFold.entries.firstOrNull { it.name == f } }.toSet())
    val rows = remember(state, atLevelOpen, comingUpOpen, view) { readRows(state, atLevelOpen, comingUpOpen, view) }
    // The story on your path when it waits on words: its row under Locked for now says what to do, as Home's line does (#946).
    val pathWaits = remember(state) { pathWaitsOnWords(state.path, state.offMain, state.reading, state.next?.series?.id) }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            when (row) {
                ReadRow.Title -> Text("Read", style = MaterialTheme.typography.headlineMedium)
                ReadRow.Progress -> PathProgress(state.path, state.next?.series?.id, state.offMain, state.reading)
                is ReadRow.PaceMeter -> PaceMeter(row.pace)
                is ReadRow.Nudge -> NudgeCard(row.pace, onReview = vm::startReview)
                // Headings, so TalkBack can jump from the path to the library to what's locked.
                is ReadRow.Label -> SectionLabel(row.text, Modifier.padding(top = if (row.gap) 8.dp else 0.dp).semantics { heading() })
                is ReadRow.NothingNew -> NothingNewRow(row.entry, state.lines[row.entry.chapter.story.id], state.follows[row.entry.series.id]) {
                    vm.openStory(row.entry.story.id)
                }
                ReadRow.NoneWithNothingNew -> Text(
                    "No stories with nothing new are open right now. Reviews make room for more.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Dimmed in grey, not faded, so its text still reads at 4.5:1 (#679).
                is ReadRow.Story -> PathRow(
                    row.entry, state.place, state.lines, next = row.next, origin = row.origin,
                    lead = row.lead, quiet = row.quiet || row.dimmed, dimmed = row.dimmed, new = row.new,
                ) { vm.openPathStory(row.entry) }
                is ReadRow.Picks -> PicksRow(row.liked, vm::pickGenres)
                ReadRow.LibraryNote -> LibraryNoteCard(onPick = vm::pickGenres, onDone = vm::libraryNoteSeen)
                is ReadRow.Chips -> LibraryChips(row.genres, row.selected) { chip = it; folds = emptyList() }
                is ReadRow.Fold -> FoldRow(row.label, row.open) { folds = view.toggled(row.kind).open.map { it.name } }
                is ReadRow.Folded -> BranchRow(row.entry, row.origin, state.lines) { vm.openPathStory(row.entry) }
                is ReadRow.AtLevelFold -> FoldRow("Already at your level · ${row.count}", row.open) { atLevelOpen = !atLevelOpen }
                is ReadRow.AtLevel -> AtLevelRow(row.entry, state.lines) { vm.openPathStory(row.entry) }
                ReadRow.OptionalNote -> Text(
                    "Easy reads for the kana rows you're learning.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is ReadRow.ComingUpFold -> FoldRow("Locked for now · ${row.count}", row.open) { comingUpOpen = !comingUpOpen }
                is ReadRow.Locked -> LockedRow(
                    row.entry, row.first, row.scene,
                    waits = pathWaits?.takeIf { it.story.series.id == row.entry.series.id && it.chapter == row.first }?.let(::waitsRow),
                ) { vm.showLock(row.first.chapter.story.id) }
            }
        }
    }
    val lockFolds = rememberLockFolds(state.lock)
    state.lock?.let { lock ->
        ModalBottomSheet(onDismissRequest = vm::closeLock, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
            LockSheet(lock, vm, lockFolds)
        }
    }
    if (state.picking) {
        // Whole at once, so a swipe-dismissed sheet never reopens at half height with its buttons below the screen (#829).
        ModalBottomSheet(onDismissRequest = vm::closeGenres, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
            GenreSheet(state.genres, state.liked, onDone = vm::likeGenres)
        }
    }
}

/**
 * Under the Library's label: the genres you picked, and a link to change them, or one to pick some.
 * It lives here, where it's used, not in Settings (#684).
 */
@Composable
private fun PicksRow(liked: List<String>, onClick: () -> Unit) {
    val text = if (liked.isEmpty()) "Pick what you like ›" else "Your picks: ${liked.joinToString(", ")} · Change ›"
    Text(
        wholeWords(text.replace(" · ", "\u00a0· ")),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier
            .clip(WashiShape)
            .clickable(onClickLabel = "Pick what you like to read", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(vertical = 4.dp),
    )
}

/** Told once to someone who read before the library came: side stories and branches are one library now. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryNoteCard(onPick: () -> Unit, onDone: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("New: the library", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            "Side stories and branching stories are now one library, sorted by kind of story. " +
                "Pick the kinds you like and they come first. Nothing is hidden.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(onClick = onPick, modifier = Modifier.heightIn(min = 48.dp)) { Text("Pick what you like") }
            SecondaryButton(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text("Got it") }
        }
    }
}

/**
 * The library's chips: For you, then each genre, then All. Each is a filter TalkBack reads with its state
 * ("Food, selected"). They wrap at large text rather than scroll off (#684).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryChips(genres: List<Genre>, selected: String, onSelect: (String) -> Unit) {
    val chips = listOf(LibraryView.FOR_YOU to "For you") + genres.map { it.id to it.label } + (LibraryView.ALL to "All")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in chips) WashiChip(selected = id == selected, onClick = { onSelect(id) }, label = label)
    }
}

/** What each genre has in it, in a line, for "What do you like to read?". A genre not listed has none. */
internal val GENRE_HINTS = mapOf(
    "everyday" to "Daily life, work, friends and family.",
    "food" to "Cooking, eating out and the people who feed you.",
    "mystery" to "Small puzzles and things that go missing.",
    "fantasy" to "Other worlds, spirits and a little magic.",
    "travel" to "Trains, towns and people met on the way.",
)

/** The question the library's door and setup both ask (#684). */
internal const val GENRES_QUESTION = "What do you like to read?"

/** What picking does, under [GENRES_QUESTION]. */
internal const val GENRES_HELP = "The library has stories of every kind. The kinds you pick come first, and you can still read any of them."

/**
 * "What do you like to read?": a checkbox a genre, then Done, or "Anything is fine" to skip. Picks only
 * rank the library, so nothing is ever hidden by them (#684). [liked] are ticked to begin with.
 */
@Composable
internal fun GenreSheet(genres: List<Genre>, liked: Set<String>, onDone: (List<String>) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(genres.map { it.id }.filter { it in liked }) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(GENRES_QUESTION, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(GENRES_HELP, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GenreChecklist(genres, picked) { picked = it }
        PrimaryButton(onClick = { onDone(picked) }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Done") }
        SecondaryButton(onClick = { onDone(emptyList()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Anything is fine") }
    }
}

/**
 * A checkbox a genre, with a line on what's in it: the library door's and setup's (#684). [picked] are
 * ticked; [onChange] gets the new picks in the library's order.
 */
@Composable
internal fun GenreChecklist(genres: List<Genre>, picked: List<String>, onChange: (List<String>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (genre in genres) {
            val on = genre.id in picked
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(WashiShape)
                    .toggleable(value = on, role = Role.Checkbox) { checked ->
                        onChange(if (checked) genres.map { it.id }.filter { it in picked || it == genre.id } else picked - genre.id)
                    }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(
                    checked = on,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        uncheckedColor = MaterialTheme.colorScheme.outline,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                Column(Modifier.weight(1f)) {
                    Text(genre.label, style = MaterialTheme.typography.titleMedium)
                    GENRE_HINTS[genre.id]?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

/** A folded section's label, with an arrow: one tap shows its stories. */
@Composable
private fun FoldRow(label: String, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).clip(WashiShape).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // The label gives way, so large text that wraps it doesn't push the arrow off.
        SectionLabel(label.replace(" · ", "\u00a0·\u00a0"), Modifier.weight(1f, fill = false))
        Icon(
            if (open) WashiIcons.Up else WashiIcons.Down,
            contentDescription = if (open) "Hide" else "Show",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * A story under one of the library's folds, about half a path card's height: its title, first line, and
 * its genres and length ([origin]) with what's open in it.
 */
@Composable
private fun BranchRow(entry: SeriesEntry, origin: String?, lines: Map<String, LinePreview>, onClick: () -> Unit) {
    val done = entry.readCount == entry.chapters.size
    val next = entry.next
    val shownChapter = next ?: entry.chapters.first()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val status = remember(entry) { branchStatus(entry) }
    val color = when {
        done -> MaterialTheme.washi.pine
        next == null || next.nothingNew -> muted
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // A finished one in grey, not faded, so it still reads at 4.5:1 (#679).
        Text(entry.series.title, style = MaterialTheme.typography.titleMedium, color = if (done) muted else Color.Unspecified, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FirstLine(shownChapter, lines[shownChapter.chapter.story.id], MaterialTheme.typography.bodyMedium, color = if (done) muted else Color.Unspecified)
        Text(
            buildAnnotatedString {
                // A no-break space keeps each · at the end of its line rather than the start of the next.
                if (origin != null) append("$origin · ".replace(" · ", "\u00a0· "))
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(wholeWords(status)) }
            },
            style = MaterialTheme.typography.labelMedium,
            color = muted,
        )
    }
}

/** A story already at your level: its title and first line, with nothing to say read or not, since it's yours to read or skip. */
@Composable
private fun AtLevelRow(entry: SeriesEntry, lines: Map<String, LinePreview>, onClick: () -> Unit) {
    val first = entry.chapters.first()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(entry.series.title, style = MaterialTheme.typography.titleLarge)
        FirstLine(first, lines[first.chapter.story.id], MaterialTheme.typography.bodyMedium)
        Text(
            if (entry.series.single) "Nothing new" else "${entry.chapters.size} chapters · nothing new",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A story under Locked for now: its title, why its first chapter is locked, and a lock. Tap for what would open it. */
@Composable
private fun LockedRow(entry: SeriesEntry, first: ChapterEntry, scene: String? = null, waits: String? = null, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            // Waiting on its scene, there's nothing to learn that would open it: no sheet.
            .then(if (scene == null) Modifier.clickable(onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.series.title, style = MaterialTheme.typography.titleLarge, color = muted)
            Text(wholeWords(scene ?: waits ?: lockReason(first)), style = MaterialTheme.typography.labelMedium, color = muted)
        }
        Icon(WashiIcons.Lock, contentDescription = "Locked", modifier = Modifier.size(18.dp), tint = muted)
    }
}

/**
 * A story on the path, by its English title. One chapter shows its first
 * line and what's new in it; more show a bar with a segment per chapter,
 * how far you've read and what's new in the chapter open next, with a
 * seal-red bar down the side. A chapter left part way at [place] fills as
 * far as its page. [next] is the chapter it offers, its first open one
 * unless Home suggests another. Under its title, its [origin]: a library
 * story's genres and length, or what a story on the path follows while
 * that's unread. A library story says where to start and that it's an easy
 * read when nothing open in it is new.
 * The [lead] one, Home's pick, has a heavier border, not a colour of its own.
 * A [quiet] one, for an optional story off the path, has no bar down the
 * side and says what's open in grey, so it never outranks the path's.
 * A [dimmed] one, while ones with nothing new lead, and a finished one are
 * all in grey with a faded progress bar: dimmed in colour, not faded as a
 * whole, so the text still reads at 4.5:1 (#679).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PathRow(
    entry: SeriesEntry,
    place: ReaderPlace?,
    lines: Map<String, LinePreview>,
    next: ChapterEntry? = entry.next,
    origin: String? = null,
    lead: Boolean = false,
    quiet: Boolean = false,
    dimmed: Boolean = false,
    new: Boolean = false,
    onClick: () -> Unit,
) {
    val seal = MaterialTheme.colorScheme.primary
    val single = entry.series.single
    val done = entry.readCount == entry.chapters.size
    val bar = !single && !quiet
    val grey = dimmed || done
    val text = if (grey) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
    Box(
        Modifier
            .fillMaxWidth()
            // Clipped so the bar follows the card's corners.
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            // Drawn, not a child filling an intrinsic height, which a FlowRow below measures short (#444).
            .drawBehind { if (bar) drawRect(seal, size = Size(3.dp.toPx(), size.height)) }
            .border(if (lead) 2.dp else 1.dp, if (lead) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(onClick = onClick),
    ) {
        Column(
            Modifier.padding(start = if (bar) 19.dp else 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (new) {
                // Flowed, so at large text the mark goes under a long title rather than squeezing it.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.series.title, style = MaterialTheme.typography.titleLarge, color = text)
                    NewMark(Modifier.align(Alignment.CenterVertically))
                }
            } else {
                Text(entry.series.title, style = MaterialTheme.typography.titleLarge, color = text)
            }
            origin?.let { StoryOrigin(it) }
            val shownChapter = next ?: entry.chapters.first()
            FirstLine(shownChapter, lines[shownChapter.chapter.story.id], MaterialTheme.typography.bodyMedium, color = text)
            if (!single) {
                val line = MaterialTheme.colorScheme.outlineVariant
                // Faded with the card: the line under it says the same in words.
                Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(6.dp).alpha(if (grey) 0.6f else 1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (chapter in entry.chapters) {
                        val partWay = place?.takeIf { !chapter.read && it.storyId == chapter.story.id && it.pages > 0 }
                        Box(Modifier.weight(1f).fillMaxHeight().clip(WashiShape).background(line)) {
                            when {
                                chapter.read -> Box(Modifier.fillMaxSize().background(seal))
                                // Already at your level: covered, so not a gap waiting to be filled.
                                chapter.atLevel -> Box(Modifier.fillMaxSize().background(MaterialTheme.washi.pine.copy(alpha = 0.5f)))
                                partWay != null -> Box(
                                    Modifier.fillMaxWidth(((partWay.page + 1f) / partWay.pages).coerceIn(0f, 1f)).fillMaxHeight().background(seal),
                                )
                            }
                        }
                    }
                }
            }
            // Flowed, not a Row: a long "Ch." line goes under the progress instead of squeezing it to nothing (#444).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // A library story whose open chapters have nothing to learn says so plainly, as a break to pick (#399),
                // and alone, so it's one line saying where to start (#425).
                // So is a finished story carrying on with nothing new, still saying it carries on (#430).
                val library = entry.series.kind == StoryKind.LIBRARY
                val easy = remember(entry, next) { if ((library || next?.isNew == true) && !done) easyRead(entry, next) else null }
                val folded = entry.atLevelCount
                // The locked chapter the story waits on: the ones after it wait for it, so only it says why (#800).
                val waiting = listOfNotNull(entry.first?.takeIf { !it.ready })
                if (!single && !done && (easy == null || next?.isNew == true)) {
                    Text(
                        // Chapters already at your level aren't counted as unread: say why they're passed instead.
                        when {
                            next?.added == true && next.continues > 1 -> "${next.series.title} continues: ${next.continues} new chapters"
                            // One moved into a story you'd passed stays marked until read, so isn't "just" added (#581).
                            next?.movedIn == true -> "Chapter ${next.chapter.number} was added"
                            next?.added == true -> "Chapter ${next.chapter.number} was just added"
                            folded > 0 -> startReason(PathStart(0, folded))!!
                            waiting.isNotEmpty() -> {
                                // What opens it: its lessons, else how many more words ("Chapter 2 opens when you've learned 4 more of its words").
                                val run = waiting
                                val after = StoryPath.opensAfter(run.map { it.gap }) { i ->
                                    // Each its own: a later chapter's lesson may be one the first brings in itself.
                                    run[i].missingTopics.map { (topic, taught) ->
                                        // Short: "Arrival 7", or a one-chapter story's title.
                                        topic.title to taught?.let { (s, c) -> if (s.single) s.title else "${s.title} ${c.number}" }
                                    }
                                } ?: "as you learn"
                                "Chapter ${run.first().chapter.number} opens $after"
                            }
                            else -> "${entry.readCount} of ${entry.chapters.size} chapters read"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The line above already says what it waits on.
                if (single || done || easy != null || next != null || waiting.isEmpty()) Text(
                    wholeWords(when {
                        // Rereading is how furigana fade, so a finished story still invites it.
                        done -> "Read again"
                        easy != null -> easy
                        next == null -> stillLocked(entry)
                        // What's new in it, as a one-chapter story says, so stories can be compared (#295).
                        !single -> "Ch. ${next.chapter.number} · ${newLabel(next)}"
                        else -> newLabel(next)
                    }),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = when {
                        done -> MaterialTheme.washi.pine
                        quiet || next == null || next.nothingNew -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> seal
                    },
                )
            }
        }
    }
}

/** A small, quiet "New" beside a library story that just opened (#904): muted ink in a thin outline, no new colour. */
@Composable
internal fun NewMark(modifier: Modifier = Modifier) {
    Text(
        "New",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .semantics { contentDescription = "New" },
    )
}

/** The line under a story's title: a library story's genres and length, or the unread story a path story follows. */
@Composable
private fun StoryOrigin(text: String) {
    // Room to wrap, so large text or a narrow phone doesn't cut off "not read yet".
    Text(wholeWords(text.replace(" · ", "\u00a0· ")), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
}

/**
 * How far along the main path you are: one segment per story, sized by its
 * chapters and filled as far as you've read it. Library stories aren't counted.
 */
@Composable
private fun PathProgress(path: List<SeriesEntry>, next: String?, offMain: Set<String>, reading: String?) {
    val main = progressStories(path)
    if (main.isEmpty()) return
    val seal = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Your path", Modifier.weight(1f))
            Text(
                "${main.sumOf { it.readCount }} of ${main.sumOf { it.chapters.size }} chapters",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
        }
        Row(Modifier.fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (entry in main) {
                Box(Modifier.weight(entry.chapters.size.toFloat()).fillMaxHeight().clip(WashiShape).background(line)) {
                    Box(Modifier.fillMaxWidth(entry.readCount / entry.chapters.size.toFloat()).fillMaxHeight().background(seal))
                }
            }
        }
        Text(
            whereLine(main, nowIn(main, next, offMain, reading), SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)),
            style = MaterialTheme.typography.labelMedium,
            color = muted,
        )
    }
}

/**
 * The line under [PathProgress]'s bar, for the story of [stories] at [current] ([nowIn]), its title in
 * [title]. When all that's unread there was moved in after you'd passed it ([ChapterEntry.movedIn]),
 * it says a chapter was added, not that you're back in that story (#581).
 */
internal fun whereLine(stories: List<SeriesEntry>, current: Int, title: SpanStyle): AnnotatedString = buildAnnotatedString {
    if (current < 0) {
        append("Every story on the path read")
        return@buildAnnotatedString
    }
    val story = stories[current]
    val unread = story.chapters.filter { !it.read }
    val added = unread.isNotEmpty() && unread.all { it.movedIn }
    append(
        when {
            !added -> "Now in "
            unread.size == 1 -> "A chapter was added to "
            else -> "${unread.size} chapters were added to "
        },
    )
    withStyle(title) { append(story.series.title) }
    if (!added) append(" · story ${current + 1} of ${stories.size}")
}

/** Today's new words against the daily limit, in vermilion like new words everywhere, at the limit too. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaceMeter(pace: Pace) {
    val color = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The count goes under the label when large text won't fit both on a line, rather than breaking the label (#378).
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel("New vocabulary", Modifier.align(Alignment.CenterVertically))
            Text(
                pace.todayLine,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(WashiShape).background(MaterialTheme.colorScheme.outlineVariant)) {
            Box(Modifier.fillMaxWidth((pace.newToday / pace.limit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)).fillMaxHeight().background(color))
        }
    }
}

/** Why the list leads with stories that have nothing new: reviews piling up, or today's limit reached. */
@Composable
private fun NudgeCard(pace: Pace, onReview: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape),
    ) {
        // Verdigris for reviews, vermilion for new words.
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (pace.backlog) MaterialTheme.washi.verdigris else MaterialTheme.colorScheme.primary))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pace.backlog) {
                Text(if (pace.reviewsDue == 1) "1 review waiting" else "${pace.reviewsDue} reviews waiting", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Catch up before adding more, so the words you've started don't slip. Stories with nothing new help too.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PrimaryButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text("Review now") }
            } else {
                Text("That's ${pace.newToday} new today", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Give them time to settle. These stories use only what you know, and your reviews will lock them in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pace.reviewsDue > 0) {
                    SecondaryButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text("Review · ${pace.reviewsDue} due") }
                }
            }
        }
    }
}

/** An open chapter with nothing new to learn: its story, title and first line. */
@Composable
private fun NothingNewRow(entry: ChapterEntry, line: LinePreview?, follows: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!entry.series.single) Tag("${entry.series.title} · chapter ${entry.chapter.number}", MaterialTheme.colorScheme.primary)
        Text(entry.chapter.story.title, style = MaterialTheme.typography.titleLarge)
        follows?.let { StoryOrigin(it) }
        FirstLine(entry, line, MaterialTheme.typography.bodyMedium)
        Text(
            "Nothing new",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A chapter's first line, as a preview: as written, or in kana where the
 * reader would show furigana ([LinePreview.kana]), with romaji under it while
 * it has a kana you haven't practised, as the reader would show romaji over those.
 */
@Composable
private fun FirstLine(entry: ChapterEntry, line: LinePreview?, style: TextStyle, color: Color = Color.Unspecified) {
    // Large text fits so little on a line that a second one saves the preview from ending mid-word.
    val text = line?.kana ?: Speech.firstLine(entry.chapter.story.first)
    // Said in Japanese by its reading, as the reader says its words, kanji or not; the romaji under it isn't said again.
    Text(
        if (largeText()) wholeWords(text) else text, style = style, fontFamily = Gothic, color = color, maxLines = if (largeText()) 2 else 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.japaneseSpeech(line?.said ?: text),
    )
    line?.romaji?.let { romaji ->
        Text(romaji, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** A small capitalised label over a card's title. */
@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = color,
    )
}

// ------------------------------------------------------------------ a story's chapters

/**
 * A story with more than one chapter: what it's about, who you've met, and
 * its chapters, scrolled to the next one to read. A locked chapter opens a
 * sheet saying what it's missing.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(state: Screen.Series, vm: AppViewModel) {
    val entry = state.entry
    // Its first chapters, when they're already at your level, fold away; a story that's all at your level shows whole.
    val folded = entry.chapters.filter { it.atLevel }.takeIf { it.size < entry.chapters.size }.orEmpty()
    val chapters = entry.chapters.drop(folded.size)
    var foldOpen by rememberSaveable { mutableStateOf(false) }
    val start = (entry.next ?: chapters.firstOrNull { !it.read })?.let { chapters.indexOf(it) }?.takeIf { it >= 0 }
    val list = rememberLazyListState()
    // Only as far down as it takes to show the next chapter, at the bottom: the header and the chapter
    // just read stay above it while they fit. Once, so turning the phone keeps where you'd scrolled to.
    var placed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (placed) return@LaunchedEffect
        placed = true
        val target = chapterItem(start ?: return@LaunchedEffect, folded.size, foldOpen)
        list.scrollToItem(target)
        val info = list.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return@LaunchedEffect
        list.scrollBy(-(info.viewportEndOffset - info.afterContentPadding - row.offset - row.size).toFloat())
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        item {
            // A story all at your level has no count, so it doesn't look unread.
            SeriesHeader(
                entry.series.title,
                entry.series.blurb,
                entry.cast.map { it.name },
                entry.moreCast,
                if (entry.atLevel) "Chapters" else "Chapters · ${chapters.count { it.read }} of ${chapters.size} read",
                vm::storyBackPressed,
            )
        }
        if (folded.isNotEmpty()) {
            item(key = "at-level") {
                Row(
                    Modifier.fillMaxWidth().clip(WashiShape).clickable { foldOpen = !foldOpen }.padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SectionLabel("Already at your level · ${folded.size}")
                        Text(startReason(PathStart(0, folded.size))!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(
                        if (foldOpen) WashiIcons.Up else WashiIcons.Down,
                        contentDescription = if (foldOpen) "Hide" else "Show",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (foldOpen) {
                items(folded, key = { it.story.id }) { chapter ->
                    ChapterRow(chapter, entry.chapters, next = false, why = false, line = state.lines[chapter.chapter.story.id], onClick = { vm.openStory(chapter.story.id) })
                }
            }
        }
        // Only the first locked chapter says why: the rest would mostly repeat it.
        val firstLocked = chapters.firstOrNull { !it.ready && !it.read }
        items(chapters, key = { it.story.id }) { chapter ->
            ChapterRow(
                chapter,
                entry.chapters,
                next = chapter === entry.next,
                why = chapter === firstLocked,
                line = state.lines[chapter.chapter.story.id],
                onClick = { if (chapter.ready || chapter.read) vm.openStory(chapter.story.id) else vm.showLock(chapter.chapter.story.id) },
            )
        }
    }
    val lockFolds = rememberLockFolds(state.lock)
    state.lock?.let { lock ->
        ModalBottomSheet(onDismissRequest = vm::closeLock, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
            LockSheet(lock, vm, lockFolds)
        }
    }
}

/** The list item [chapter] (of those not folded away) is on, after the header and the fold's row and rows. */
internal fun chapterItem(chapter: Int, folded: Int, foldOpen: Boolean) =
    1 + (if (folded == 0) 0 else 1 + if (foldOpen) folded else 0) + chapter

/**
 * A story page's header, kept short so the chapters start high on a phone (#869): Back beside the
 * title, then what it's about, then the people met on one line that slides sideways (wrapping
 * at large text, where sliding is hard to use). It scrolls away with the list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesHeader(title: String, blurb: String, cast: List<String>, moreCast: Boolean, chaptersLabel: String, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            WashiIconButton(WashiIcons.Back, "Back", onBack)
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        }
        if (blurb.isNotEmpty()) {
            Text(blurb, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (cast.isNotEmpty()) {
            val chips: @Composable () -> Unit = {
                for (name in cast) CastChip(name)
                if (moreCast) CastChip("？", dashed = true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionLabel("People so far")
                if (largeText()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurface)
        SectionLabel(chaptersLabel)
    }
}

@Composable
private fun CastChip(name: String, dashed: Boolean = false) {
    Text(
        name,
        fontFamily = Gothic,
        style = MaterialTheme.typography.labelLarge,
        color = if (dashed) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .background(if (dashed) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** A chapter row's "what's new" short enough to trail it even on a narrow phone: "Ready", "3 new". */
private const val SHORT_NEWS = 12

/** A read chapter's tick, read as "Read" rather than "check mark". */
@Composable
internal fun ReadTick() {
    Text("✓", color = MaterialTheme.washi.pine, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { contentDescription = "Read" })
}

/** A locked chapter's lock. It's only [said] where the row gives a reason: otherwise its line already says "Locked". */
@Composable
internal fun RowLock(said: Boolean) {
    Icon(WashiIcons.Lock, contentDescription = if (said) "Locked" else null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One chapter: its number and title, its first line or that it's locked (and [why]), and a check, what's new, or a lock. */
@Composable
private fun ChapterRow(entry: ChapterEntry, story: List<ChapterEntry>, next: Boolean, why: Boolean, line: LinePreview?, onClick: () -> Unit) {
    val locked = !entry.ready && !entry.read
    // What's new in an open chapter. It trails the row; large text, or a long label on a narrow phone, puts it under the title's lines instead.
    val news = if (entry.read || entry.atLevel || locked) null else {
        val words = entry.gap.words.size
        wholeWords(
            if (entry.warmUp) warmUpKana(entry).joinToString(" ")
            else listOfNotNull(if (words > 0) "$words new" else null, entry.newTopic?.let(::topicLabel)).joinToString(" · ").ifEmpty { "Ready" },
        )
    }
    val stacked = largeText() || (tightRows() && (news?.length ?: 0) > SHORT_NEWS)
    // A chapter waiting for an earlier one always says which (#800); other locks say why on the first only.
    val reason = if (locked && (why || entry.waitsFor != 0)) lockReason(entry, story) else null
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(WashiShape)
                .background(if (next) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent)
                .clickable(onClick = onClick)
                // Read once as a whole, "Chapter 4, Welcome home. Locked. Read chapter 2 first.", not the lock icon again.
                .then(
                    if (!locked) Modifier
                    else Modifier.clearAndSetSemantics {
                        contentDescription = listOfNotNull("Chapter ${entry.chapter.number}, ${sentence(entry.chapter.story.title)}", "Locked.", reason?.let(::sentence)).joinToString(" ")
                        onClick(label = "Show why") { onClick(); true }
                    },
                )
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                entry.chapter.number.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(24.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.chapter.story.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
                )
                if (locked) {
                    Text(reason?.let(::wholeWords) ?: "Locked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FirstLine(entry, line, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (stacked && news != null) Text(news, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            when {
                entry.read -> ReadTick()
                // Already at your level: nothing to call for, read or not.
                entry.atLevel -> {}
                locked -> RowLock(said = why)
                news != null && !stacked -> Text(
                    news,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    // A long topic wraps rather than squeezing the chapter's title.
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
        }
        if (!next) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * A lock sheet's folds and scroll, kept by the screen under it: the sheet's window has a saved-state registry of
 * its own, so state remembered inside it is lost when a word opened from it covers the screen (#973). [words]
 * is null until you open or close the word fold, which starts open unless the lessons fold.
 */
@Stable
internal class LockFolds(later: MutableState<Boolean>, words: MutableState<Boolean?>, val scroll: ScrollState) {
    var later by later
    var words by words
}

/** [LockFolds] for [lock]'s chapter, saveable, so they last while its screen's visit does. */
@Composable
internal fun rememberLockFolds(lock: LockInfo?): LockFolds {
    val chapter = lock?.entry?.chapter?.story?.id
    val later = rememberSaveable(chapter) { mutableStateOf(false) }
    val words = rememberSaveable(chapter) { mutableStateOf<Boolean?>(null) }
    val scroll = rememberSaveable(chapter, saver = ScrollState.Saver) { ScrollState(0) }
    return remember(later, words, scroll) { LockFolds(later, words, scroll) }
}

/** What a locked chapter is missing, and the open chapters that have the most of it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockSheet(lock: LockInfo, vm: AppViewModel, folds: LockFolds) {
    val entry = lock.entry
    val gap = entry.gap
    Column(
        Modifier.fillMaxWidth().verticalScroll(folds.scroll).padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(if (entry.series.single) "Locked" else "Chapter ${entry.chapter.number} · locked")
        Text(entry.chapter.story.title, style = MaterialTheme.typography.titleLarge)
        // Waiting for an earlier chapter (#800): only that, since its words and lessons change once that's read.
        lock.first?.let { first ->
            Text("Read chapter ${first.chapter.number} first. The story's chapters come in order.", style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(WashiShape)
                    .clickable { if (first.ready) { vm.closeLock(); vm.openStory(first.story.id) } else vm.showLock(first.chapter.story.id) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Ch. ${first.chapter.number} · ${first.chapter.story.title}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            return@Column
        }
        for (line in lockGrammar(entry, lock.grammar, lock.commonOf, lock.own)) Text(line, style = MaterialTheme.typography.bodyMedium)
        // A row a topic, to the nearest open chapter that brings it in, lesson first. No row for a gated one.
        // Past a few, only those you can tap now, with the rest folded ([lockTopicRows]).
        val (shownRows, foldedRows) = lockTopicRows(lock.grammar)
        val laterOpen = folds.later
        val rows = if (laterOpen) shownRows + foldedRows else shownRows
        if (rows.isNotEmpty()) Column {
            for (t in rows) {
                val open = t.open
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WashiShape)
                        .then(if (open == null) Modifier else Modifier.clickable { vm.closeLock(); vm.openStory(open.story.id) })
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(lockRow(t), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (open != null) Text("›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (foldedRows.isNotEmpty()) {
            val label = if (shownRows.isEmpty()) "Lessons it waits on" else "Other lessons"
            FoldRow("$label · ${foldedRows.size}", laterOpen) { folds.later = !laterOpen }
        }
        // Gated: the chapters that would raise its count, as only the common words do (#633).
        if (lock.commonOf != null) {
            Text(commonSourcesLine(lock.commonSources.size), style = MaterialTheme.typography.bodyMedium)
            if (lock.commonSources.isNotEmpty()) Column {
                for ((source, count) in lock.commonSources) SourceRow(source, count, vm)
            }
        }
        // With many lessons to go, its words are a long list it won't open on anyway: fold them too.
        val wordsOpen = folds.words ?: foldedRows.isEmpty()
        if (gap.words.size > gap.allowance) {
            Text(
                lockWords(gap.words.size, gap.allowance, lock.earlier),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (foldedRows.isNotEmpty()) FoldRow("Its new words · ${lock.words.size}", wordsOpen) { folds.words = !wordsOpen }
            if (wordsOpen) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Words not met yet, so a kanji one has its reading beside it, as on a chapter's end page.
                for ((id, word, reading, meaning) in lock.words) {
                    Row(
                        Modifier
                            .minimumInteractiveComponentSize()
                            .clip(WashiShape)
                            // Opens the word's page; Back returns to this sheet ([AppViewModel.openWord]).
                            .clickable(role = Role.Button) { vm.openWord(id, fromLock = true) }
                            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(word, reading, meaning).joinToString(", ") }
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(word, fontFamily = Gothic, fontSize = 16.sp)
                        if (reading != null) {
                            Text(reading, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        val sources = lockSources(lock, wordsOpen)
        if (sources.isNotEmpty()) {
            SectionLabel("Pick them up faster", Modifier.padding(top = 8.dp))
            for ((source, count) in sources) SourceRow(source, count, vm)
        }
    }
}

/** A lock sheet's row for an open chapter with [count] of the words it's about: tapping it opens the chapter. */
@Composable
private fun SourceRow(source: ChapterEntry, count: Int, vm: AppViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .clickable {
                vm.closeLock()
                vm.openStory(source.story.id)
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chapterName(source), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(if (count == 1) "1 of them" else "$count of them", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Past today's limit, a chapter that adds more: something with nothing new first, or read it anyway. */
@Composable
fun LimitSheet(prompt: LimitPrompt, vm: AppViewModel) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(listOfNotNull(prompt.chapter, "A lot for one day").joinToString(" · "))
        Text(prompt.title, style = MaterialTheme.typography.titleLarge)
        Text(
            "You've started ${prompt.newToday} new words today, more than a day usually needs. This adds ${prompt.adding} more.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // A suggestion, not a lock: the alternative leads, and reading anyway is one tap.
        PrimaryButton(onClick = vm::readNothingNew, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (prompt.nothingNewOpen) "Read something with nothing new" else "Review instead")
        }
        SecondaryButton(onClick = { vm.openStory(prompt.storyId, anyway = true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Read it anyway")
        }
    }
}

// ------------------------------------------------------------------ reader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryReaderScreen(state: Screen.StoryReader, vm: AppViewModel) {
    val reading = state.reading
    val style = state.style
    // The settings menu shares the pane with words and sentences; opening one closes the other.
    var menu by remember { mutableStateOf(false) }
    var directionNew by remember { mutableStateOf(false) }
    // What the pane shows: a word, or the sentence around it. From a word's page, that word's sentence.
    // On warm-up 1, until you've tapped a word yourself, its first word opens on its own, to show what a tap does (#843).
    var intro by remember(reading.story.id) { mutableStateOf(state.tapIntro != null && state.startAt == null) }
    var open by remember(reading.story.id) {
        mutableStateOf(state.startAt?.let { Opened(it.first, it.second, sentence = true) } ?: state.tapIntro?.takeIf { intro }?.let { Opened(it.first, it.second, sentence = false) })
    }
    // Or a chapter's note, by the paragraph whose marker opened it.
    var note by remember(reading.story.id) { mutableStateOf<Int?>(null) }
    // Or the reading-aloud speed, from the playback bar.
    var audio by remember { mutableStateOf(false) }
    val voice by vm.voiceState.collectAsState()
    val speech by vm.speech.collectAsState()
    // The line being read aloud, or the one reading stopped at, in this story.
    val lineIndex = voice.line?.takeIf { voice.key == reading.story.id }
    val line = lineIndex?.let { reading.narration.getOrNull(it) }
    val playing = voice.playing && line != null
    val spoken = line?.let { l -> voice.offset?.let { l.p to l.wordAt(it) } }
    // The first word on the page showing, where reading starts with nothing else to start from.
    var pageFirst by remember(reading.story.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    // The page showing, so a turn can clear the pane, and whether it's the stamp's.
    var pageNow by remember(reading.story.id) { mutableStateOf<Int?>(null) }
    var onStamp by remember(reading.story.id) { mutableStateOf(false) }
    DisposableEffect(reading.story.id) { onDispose { vm.stopPlayback() } }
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
    val pageShown = { page: Int, pages: Int, first: Pair<Int, Int>? ->
        vm.readerAt(page, pages, first)
        pageFirst = first
        // A word or sentence belongs to the page it was on. The first word opened on its own is page 1's only.
        if ((pageNow != null && pageNow != page) || (intro && page != 0)) {
            open = null
            note = null
            intro = false
        }
        pageNow = page
        onStamp = page == pages - 1
        // Turned by hand while stopped: play starts from the new page.
        if (!voice.playing) vm.forgetPlaybackPlace()
    }
    val anyOpen = open != null || note != null || menu || audio
    BackHandler(enabled = anyOpen, onBack = close)

    // A tap in the story that isn't on a word clears the pane.
    val tapToClear = if (anyOpen) Modifier.pointerInput(Unit) { detectTapGestures { close() } } else Modifier
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WashiIconButton(WashiIcons.Back, "Back", vm::storyBackPressed)
            // One height for every title, so the pane under it never moves between pages (#239).
            val titleLine = MaterialTheme.typography.headlineSmall.lineHeight
            val titleHeight = with(LocalDensity.current) { maxOf(TITLE_HEIGHT, (titleLine.toDp() * 2)) }
            val titleRoom = if (reading.lesson == null) Modifier.height(titleHeight) else Modifier.heightIn(min = titleHeight)
            Box(Modifier.weight(1f).then(titleRoom), contentAlignment = Alignment.CenterStart) {
                // A chapter's English title, or a grammar page's pattern and its English, isn't read like the story.
                val lesson = reading.lesson
                val style = MaterialTheme.typography.headlineSmall
                if (lesson == null) Text(reading.story.title, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
                else Column {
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
                    Text(lesson.titleEn, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (largeText()) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
            CompositionLocalProvider(LocalContentColor provides if (menu) MaterialTheme.colorScheme.primary else LocalContentColor.current) {
                Box {
                    WashiIconButton(WashiIcons.Settings, "Reader settings", {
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
        // Always there over the story's text or a grammar page, so it never covers them and nothing moves when it fills.
        // Away from the text it would only sit empty, so it shows there just while something's open.
        val pane = paneShown(anyOpen, finished = state.impact != null, onStamp = onStamp)
        // Large text gets a taller pane, though not as much taller, so the story keeps most of the screen.
        // A grammar page keeps the usual one: it scrolls as one long page, and needs the room more (#577).
        // A lesson's pane starts as a slim strip with its one line, so the explanation comes first, and
        // opens to full height when a word is tapped; the page scrolls by as much, so nothing moves (#895).
        val fontScale = LocalDensity.current.fontScale
        val slim = reading.lesson != null && !anyOpen
        val paneHeight by animateDpAsState(
            when {
                slim -> PANE_SLIM_HEIGHT * fontScale.coerceIn(1f, 2f)
                reading.lesson != null -> PANE_HEIGHT
                else -> PANE_HEIGHT * fontScale.coerceIn(1f, 1.4f)
            },
            tween(150), label = "pane height",
        )
        // A grammar point followed from the open word's card, which takes the card's place until you go back.
        // Kept per word, so one followed in one word's card doesn't carry over to the next.
        var followed by remember(open) { mutableStateOf<GrammarPoint?>(null) }
        // A word opened in the pane, or a point followed from it, is said, as a polite live region:
        // the pane is above the story, away from a screen reader's focus (#675).
        val speaks = openWord?.takeIf { open?.sentence == false && !menu && !audio && note == null }
        val opened = remember(speaks, followed, reading) {
            speaks?.let { word ->
                followed?.let(WordSpeech::grammarLink) ?: run {
                    val entry = word.wordId?.let { reading.words[it] }
                    val meaning = reading.names[word.surface]?.takeIf { word.kind == WordKind.NAME }
                        ?: entry?.let { reading.paneSenses(it, word).firstOrNull()?.second?.joinToString("; ") }
                    WordSpeech.opened(word, meaning)
                }
            }
        }
        // By place, not text: the next of 人、人、人 is said again too.
        val said = announced(speaks?.let { Triple(open?.p, open?.i, followed?.id) }, opened)
        if (pane) Box(Modifier.fillMaxWidth().height(paneHeight).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            // Under the card, not around it, so only this is said and not every button on the card after it.
            Box(Modifier.matchParentSize().paneSpeech(said))
            val o = open
            val n = note?.let { reading.notes[it] }
            when {
                // A warm-up is always horizontal, for the English under each sentence.
                menu -> ReaderMenu(style, vm::setReaderStyle, direction = reading.verticalAllowed && !reading.glossed, directionNew = directionNew)
                audio -> AudioMenu(speech, voice.missing && reading.clips.all { it == null }, vm::setSpeechRate)
                n != null -> NoteCard(n, reading, style.font.family)
                o == null -> Text(
                    // Says what the red and the blue mean, in their colours, since a newcomer could take them for mistakes or links.
                    buildAnnotatedString {
                        val red = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        val blue = SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                        val topic = reading.teaches?.takeIf { reading.marksGrammar }
                        if (reading.lesson != null) {
                            append("Tap a word to look it up")
                            return@buildAnnotatedString
                        }
                        if (reading.warmUp) {
                            // Its words are new, but they're for reading the kana, not to learn yet.
                            append("A first read of your new kana, with romaji over each. Tap a word to see it; the stories bring these words back to learn.")
                            // Warm-up 1's note is the first 注 a newcomer meets, so say it can be tapped.
                            if (reading.notes.isNotEmpty()) append(" Tap 注 for notes.")
                            return@buildAnnotatedString
                        }
                        if (reading.nothingNew) {
                            // With no red or blue at all, say why, so the plain text doesn't look broken.
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Nothing new here:") }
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
                            withStyle(blue) { append(reading.teachesForms) }
                            append(" (${inSentence(reading.teachesMeaning)}). ")
                        }
                        // Every chapter says how the pane works, the first ones (which all teach grammar) too.
                        append("Tap a word to look it up; hold it for the sentence in English.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 4.dp),
                )
                o.sentence -> {
                    // Its own line of the narration, when it has something to say and something to say it with.
                    val sentenceLine = reading.narration.indexOfFirst { it.p == o.p && o.i in it.words }
                        .takeIf { it >= 0 && !(voice.missing && reading.clips.getOrNull(it) == null) }
                    SentenceCard(openSentence?.translation, onPlay = sentenceLine?.let { l -> { vm.playLine(l) } })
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
        }
        if (pane) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // A sequel opens in this same screen; it starts on its first page.
        key(reading.story.id) {
            val lesson = reading.lesson
            if (state.impact != null) {
                // Finished: the summary takes the text's place.
                Box(Modifier.weight(1f).fillMaxWidth()) { StoryEnd(state, vm) }
            } else if (lesson != null) {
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
                    paneHeight = paneHeight,
                    modifier = Modifier.weight(1f).fillMaxWidth().then(tapToClear),
                )
            } else if (style.vertical && !reading.glossed) {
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
                    startAt = state.startAt ?: state.resumeAt,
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
                    startAt = state.startAt ?: state.resumeAt,
                )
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
                )
            }
        }
    }
}

/**
 * The bar under the story for reading it aloud: the speed on the left, which
 * opens its menu in the pane, and play in the middle. Sentences play on by
 * themselves; tapping one moves there.
 */
@Composable
internal fun PlaybackBar(playing: Boolean, rate: Float, open: Boolean, onPlay: () -> Unit, onMenu: () -> Unit) {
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
        Spacer(Modifier.weight(1f))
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
                "Your phone has no Japanese voice yet. Add one in its text-to-speech settings to hear stories read aloud.",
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
private fun HorizontalStory(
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
    onPageShown: (page: Int, pages: Int, first: Pair<Int, Int>?) -> Unit,
    modifier: Modifier = Modifier,
    startAt: Pair<Int, Int>? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Words measured as StoryWord draws them, each piece placed as RubyFit says.
    val rubySize = size * RUBY_RATIO
    // A note's marker, with a little room before it, ends its paragraph and never starts a line.
    val markerWidth = remember(density, size) {
        val style = TextStyle(fontSize = (size * MARKER_RATIO).sp, fontFamily = Gothic, fontWeight = FontWeight.Bold)
        measurer.measure("注", style, softWrap = false).size.width + with(density) { (MARKER_PADDING * 2 + MARKER_BORDER * 2).toPx() + (size * 0.4f).sp.toPx() }
    }
    // Each word's pieces measured once, for both its width and the bare kana it starts with.
    val boxes = remember(reading, density, size, family) {
        val base = TextStyle(fontSize = size.sp, fontFamily = family)
        val ruby = TextStyle(fontSize = rubySize.sp, fontFamily = family)
        reading.paragraphs.map { words ->
            words.mapIndexed { i, word ->
                val showRuby = reading.showsRuby(word)
                reading.pieces(word, words.getOrNull(i + 1)).map { piece ->
                    piece.box(
                        measurer.measure(piece.base, base, softWrap = false).size.width,
                        measurer.measure(piece.ruby ?: " ", ruby, softWrap = false).size.width,
                        showRuby,
                    )
                }
            }
        }
    }
    // The width of the bare kana each word starts with (0 for a kanji or romaji), which a reading before it may overhang.
    val afters = remember(boxes) { boxes.map { words -> words.map { w -> w.firstOrNull()?.takeIf { it.bare }?.base ?: 0f } } }
    val flows = remember(boxes, markerWidth) {
        val em = with(density) { size.sp.toPx() }
        reading.paragraphs.mapIndexed { p, words ->
            words.mapIndexed { i, word ->
                val after = afters[p].getOrElse(i + 1) { 0f }
                // Rounded a piece at a time, as StoryWord places them.
                val width = RubyFit.places(boxes[p][i], em, after).sumOf { it.width.roundToInt() }
                FlowWord(word.surface, width.toFloat(), overhang = RubyFit.overhang(boxes[p][i], em, after))
            } + listOfNotNull(FlowWord("注", markerWidth, glued = true).takeIf { p in reading.notes })
        }
    }
    // Script style: a line of dialogue starts with its speaker's name, and the
    // quotes in a run of dialogue all start in line, after its widest name.
    // A quote that wraps carries on a character further in.
    // The name keeps the text's line height, so it sits on about the same baseline.
    val nameStyle = TextStyle(fontSize = (size * NAME_RATIO).sp, lineHeight = NAME_LINE, fontFamily = family)
    val nameColumns = remember(reading, density, size, family) {
        val space = with(density) { (size * NAME_GAP).sp.toPx() }
        val rubyStyle = TextStyle(fontSize = rubySize.sp, fontFamily = family)
        // A name with furigana or romaji over it is as wide as the wider of each piece and its reading.
        val widths = reading.speakers.zip(reading.labels).mapNotNull { (name, label) ->
            if (name == null || label == null) null else name to reading.labelWidth(label, measurer, nameStyle, rubyStyle)
        }.toMap()
        Speech.columns(reading.speakers) { widths[it] ?: 0f }.map { it?.let { w -> w + space } }
    }
    val charWidth = with(density) { size.sp.toPx() }
    val labelHeight = pageLabelHeight()
    BoxWithConstraints(modifier) {
        val lineHeight = with(density) { rubySize.sp.toPx() * RUBY_LINE.value + size.sp.toPx() * TEXT_LINE.value }
        val gap = with(density) { PARAGRAPH_GAP.toPx() }
        // A pixel or two spare, so rounding never pushes a word past the edge.
        val width = constraints.maxWidth - with(density) { (PAGE_PADDING_H * 2 + 2.dp).toPx() }
        val height = constraints.maxHeight - with(density) { (PAGE_PADDING * 2 + labelHeight).toPx() }
        // A warm-up's sentences each start a line, with their English under them (#843): each sentence's lines.
        val sentences = remember(reading) { if (reading.glossed) reading.paragraphs.indices.map(reading::sentencesOf) else null }
        val blocks = remember(flows, nameColumns, width, charWidth, sentences) {
            sentences?.let { all ->
                flows.mapIndexed { p, flow -> HorizontalText.sentenceLines(flow, all[p].map { it.words }, width, nameColumns[p] ?: 0f, em = charWidth) }
            }
        }
        // A quote too narrow beside its name (large text, a narrow phone) has the name on a line above it, an empty line here.
        val lines = remember(flows, nameColumns, width, charWidth, blocks) {
            blocks?.map { it.flatten() } ?: flows.mapIndexed { p, flow ->
                // Closing punctuation with nowhere to break before it hangs into the page's margin.
                HorizontalText.spoken(flow, width, nameColumns[p] ?: 0f, em = charWidth)
            }
        }
        // The English starts where its sentence does: past a speaker's name set beside the quote.
        val glossStart = { p: Int -> nameColumns[p]?.takeIf { lines[p].firstOrNull()?.isEmpty() != true } ?: 0f }
        val glossStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = (size * GLOSS_RATIO).sp, lineHeight = (size * GLOSS_RATIO * 1.4f).sp)
        val glossGap = with(density) { GLOSS_GAP.toPx() }
        // Each sentence's English, by its paragraph and last word, with how tall it's drawn.
        val glosses = remember(sentences, blocks, width, glossStyle) {
            if (sentences == null || blocks == null) return@remember emptyMap()
            buildMap {
                sentences.forEachIndexed { p, all ->
                    all.forEachIndexed { k, sentence ->
                        val english = sentence.translation ?: return@forEachIndexed
                        val last = blocks[p][k].lastOrNull()?.takeIf { !it.isEmpty() }?.last ?: return@forEachIndexed
                        val room = (width - glossStart(p)).roundToInt().coerceAtLeast(1)
                        val tall = measurer.measure(english, glossStyle, constraints = Constraints(maxWidth = room)).size.height + glossGap
                        put(p to last, english to tall)
                    }
                }
            }
        }
        val pages = remember(lines, lineHeight, gap, height, glosses) {
            if (blocks == null) HorizontalText.pages(flows, lines, lineHeight, gap, height)
            else {
                val heights = blocks.mapIndexed { p, sentenceLines ->
                    sentenceLines.map { block -> block.size * lineHeight + (block.lastOrNull()?.let { glosses[p to it.last]?.second } ?: 0f) }
                }
                HorizontalText.blockPages(heights, gap, height).map { page -> page.flatMap { (p, k) -> blocks[p][k].map { TextLine(p, it) } } }
            }
        }
        val nameColor = speakerColor()
        val lineDp = with(density) { lineHeight.toDp() }
        // The finish stamp has the last page to itself.
        val count = pages.size + 1
        val pageOf = { (p, i): Pair<Int, Int> -> pages.indexOfFirst { page -> page.any { it.paragraph == p && i in it.words } }.takeIf { it >= 0 } }
        // The page with the word being read aloud, to turn to.
        val followPage = follow?.let(pageOf)
        val shown = { page: Int ->
            onPageShown(page, count, pages.getOrNull(page)?.firstOrNull()?.let { it.paragraph to it.words.first })
        }
        StoryPager(count, reverse = false, startAt?.let(pageOf) ?: startPage, shown, followPage, onFinish) { page ->
            Column(Modifier.fillMaxSize().padding(horizontal = PAGE_PADDING_H, vertical = PAGE_PADDING)) {
                val shownLines = pages.getOrNull(page).orEmpty()
                shownLines.forEachIndexed { n, line ->
                    if (n > 0 && shownLines[n - 1].paragraph != line.paragraph) Spacer(Modifier.height(PARAGRAPH_GAP))
                    // Unbounded, so a hanging 」 is drawn past the edge rather than squeezed.
                    Row(Modifier.height(lineDp).wrapContentWidth(Alignment.Start, unbounded = true), verticalAlignment = Alignment.Bottom) {
                        val column = nameColumns[line.paragraph]
                        // Set above its quote, the name has a line of its own, and the quote starts at the margin.
                        val above = lines[line.paragraph].firstOrNull()?.isEmpty() == true
                        if (column != null) {
                            val start = line.words.first == 0
                            if (line.words.isEmpty() || (start && !above)) {
                                SpeakerLabel(
                                    reading.labels[line.paragraph].orEmpty(), reading, nameStyle, rubySize.sp, family, nameColor,
                                    if (above) Modifier else Modifier.width(with(density) { column.toDp() }),
                                )
                            } else if (!start) {
                                // A wrapped line carries on a character further in than the quote's start.
                                Spacer(Modifier.width(with(density) { ((if (above) 0f else column) + charWidth).toDp() }))
                            }
                        }
                        for (i in line.words) {
                            val p = line.paragraph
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
                            StoryWord(
                                word = word,
                                next = reading.paragraphs[p].getOrNull(i + 1),
                                heard = WordSpeech.label(reading.paragraphs[p], i),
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
                                after = afters[p].getOrElse(i + 1) { 0f },
                            )
                        }
                    }
                    // A warm-up sentence's English, read after its words, in the quiet colour.
                    line.words.takeIf { !it.isEmpty() }?.let { glosses[line.paragraph to it.last] }?.let { (english, _) ->
                        Text(
                            english,
                            style = glossStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = with(density) { glossStart(line.paragraph).toDp() }, bottom = GLOSS_GAP),
                        )
                    }
                }
            }
        }
    }
}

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
    paneHeight: Dp = 0.dp,
) {
    val reading = state.reading
    val blocks = remember(topic) { Lessons.blocks(topic) }
    // What ～ means opens the first page that has one (#832); after that it folds under a row at the foot.
    val tilde = remember(topic) { Lessons.tildeNote(topic) }
    val tildeFirst = !state.tildeSeen
    var tildeOpen by remember(topic.id) { mutableStateOf(false) }
    if (tilde != null && tildeFirst) LaunchedEffect(topic.id) { onTildeShown() }
    // Furigana and romaji at the reader's size, even over the smaller prose and tables: the
    // readings (the こ of 来ない) are what a lesson is there to show.
    val rubySize = (size * RUBY_RATIO).sp
    var more by remember(topic.id) { mutableStateOf(false) }

    // The words at place [p] (a paragraph, or one of the reading's extras), as they'd show in a story.
    @Composable
    fun Words(p: Int, words: List<ReadingWord>, textSize: Float, plain: Boolean = false, cue: Boolean = false, ruby: TextUnit = rubySize, afters: List<Float> = emptyList()) {
        words.forEachIndexed { i, word ->
            Box(Modifier.flowText(word.surface)) {
                StoryWord(
                    word = word,
                    next = words.getOrNull(i + 1),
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
                    after = afters.getOrElse(i) { 0f },
                )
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
        KinsokuFlow(Modifier.fillMaxWidth().readAsOne(said, words, lookUp)) {
            for (piece in pieces) {
                val run = (piece as? LessonPiece.Japanese)?.let { reading.extra.getOrNull(it.run) }
                if (run != null && run.isNotEmpty()) {
                    // In plain ink, as the forms table is: a note's Japanese shows forms to read, not words to learn,
                    // and its examples may come before the stories bring them in. Furigana still shows.
                    Words(reading.paragraphs.size + (piece as LessonPiece.Japanese).run, run, style.fontSize.value + 2, plain = true, cue = true)
                } else {
                    val text = (piece as? LessonPiece.English)?.text ?: (piece as LessonPiece.Japanese).text
                    // A word at a time, so the line breaks between words as text would.
                    for (w in Regex("\\S+\\s*|\\s+").findAll(text)) {
                        // A lone kana or ending (る, ～た) gets romaji over it as a word would.
                        val parts = Lessons.split(w.value)
                        if (parts.none { it.first }) {
                            Text(w.value, style = style, color = color, modifier = Modifier.flowText(w.value))
                        } else Row(Modifier.flowText(w.value), verticalAlignment = Alignment.Bottom) {
                            for ((japanese, part) in parts) {
                                if (japanese) WrittenJapanese(part, reading.unreadKana, (style.fontSize.value + 2).sp, family, color = color, rubySize = rubySize)
                                else Text(part, style = style, color = color)
                            }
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
    @Composable
    fun ReadButton(label: String, modifier: Modifier) {
        PrimaryButton(onClick = onRead, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(label, textAlign = TextAlign.Center)
        }
    }
    // The pane above grows when a word opens in it; the page scrolls by as much, so the text stays where it was (#234).
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var seenPane by remember { mutableStateOf(paneHeight) }
    LaunchedEffect(paneHeight) {
        val grew = with(density) { (paneHeight - seenPane).toPx() }
        seenPane = paneHeight
        if (grew != 0f) scroll.scrollBy(grew)
    }
    Column(modifier) {
        // Faded at the foot while there's more below, so a note under the fold reads as more to come (#995).
        Column(
            Modifier.weight(1f).fillMaxWidth().scrollWithFade(scroll, fade = 48.dp).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Tag("Grammar", MaterialTheme.colorScheme.secondary)
            val body = MaterialTheme.typography.bodyLarge
            if (tilde != null && tildeFirst) Rich(tilde, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            for ((n, block) in blocks.withIndex()) {
                // The first block folded under More: the row that opens it, then the rest only once it's open.
                if (block.more && !blocks[n - 1].more) {
                    then?.let { ReadButton(it.label, Modifier) }
                    MoreRow(topic.page.title, more) { more = !more }
                }
                if (block.more && !more) continue
                when (block) {
                    is LessonBlock.Summary -> Rich(block.pieces, body)
                    is LessonBlock.Note -> Rich(block.pieces, body)
                    is LessonBlock.Line -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val speaker = reading.speakers.getOrNull(block.p)
                        val label = reading.labels.getOrNull(block.p)
                        val line = reading.paragraphs.getOrNull(block.p).orEmpty()
                        KinsokuFlow(
                            Modifier
                                .fillMaxWidth()
                                .readAsOne(spokenLine(speaker, line), lookUps(block.p, line), lookUp, newWords(line.filter(reading::isUnknown)))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            quoteSize = if (speaker != null) size.sp else TextUnit.Unspecified,
                        ) {
                            // A lead line from a chapter (#534) says who speaks it, as "From your stories" does.
                            label?.let {
                                val name = TextStyle(fontSize = (size * NAME_RATIO).sp, fontFamily = family)
                                SpeakerLabel(it, reading, name, rubySize, family, speakerColor(), Modifier.padding(end = (size * NAME_GAP).dp))
                            }
                            Words(block.p, line, size)
                        }
                        // A lesson's lines are a sentence each, in the order of their English.
                        reading.story.translations.getOrNull(block.p)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is LessonBlock.Forms -> FormsTable(block, reading, family, rubySize) {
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
                                else -> KinsokuFlow { Words(p, run, it.size, plain = true, ruby = it.rubySize, afters = it.afters) }
                            }
                        }
                    }
                }
            }
            if (tilde != null && !tildeFirst) {
                MoreRow("～", tildeOpen, label = "What ～ means") { tildeOpen = !tildeOpen }
                if (tildeOpen) Rich(tilde, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (then == null && reading.fromStories.isNotEmpty()) {
                Column(Modifier.padding(top = 8.dp)) {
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
                                val lineSize = STORY_LINE_SIZE
                                val place = reading.storyLineAt(n)
                                KinsokuFlow(
                                    Modifier.readAsOne(
                                        spokenLine(line.speaker, line.words), lookUps(place, line.words), lookUp,
                                        newWords(line.words.filter(reading::isUnknown)), onSentence = { onHold(place to 0) },
                                    ),
                                    quoteSize = if (line.speaker != null) lineSize.sp else TextUnit.Unspecified,
                                ) {
                                    line.label?.let {
                                        val name = TextStyle(fontSize = (lineSize * NAME_RATIO).sp, fontFamily = family)
                                        SpeakerLabel(it, reading, name, rubySize, family, nameColor, Modifier.padding(end = (lineSize * NAME_GAP).dp))
                                    }
                                    Words(place, line.words, lineSize)
                                }
                                Text(line.chapter, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SayButton { onPlayLine(n) }
                        }
                    }
                }
            }
            if (blocks.none { it.more }) then?.let { ReadButton(it.label, Modifier) }
        }
    }
}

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

/** The row that opens and closes what a grammar page folds under "More on [pattern]". */
@Composable
private fun MoreRow(pattern: String, open: Boolean, label: String = "More on $pattern", onClick: () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Fold" else "Open", role = Role.Button, onClick = onClick)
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
            Text(if (open) "▴" else "▾", fontSize = 14.sp, color = MaterialTheme.colorScheme.secondary)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Japanese in a grammar page's lines from your stories, in sp. */
private const val STORY_LINE_SIZE = 20f

/**
 * [count] pages to swipe between, with the page number under them. [reverse]
 * puts the next page on the left. It opens on [startPage], and tells
 * [onPageShown] each page it settles on, so a story can reopen where you were.
 * The last page is the [FinishStamp], on its own so it isn't tapped by
 * mistake while reading; [page] draws the others. Once it's stamped the
 * pages stay put until the summary takes their place. The page before it has
 * a "Finish" link by the page number that turns to it, since its text may not
 * fill the page and so not show there's more.
 */
@Composable
internal fun StoryPager(
    count: Int,
    reverse: Boolean,
    startPage: Int,
    onPageShown: (Int) -> Unit,
    followPage: Int?,
    onFinish: () -> Unit,
    page: @Composable (Int) -> Unit,
) {
    val state = rememberPagerState(startPage.coerceIn(0, (count - 1).coerceAtLeast(0))) { count }
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(onPageShown)
    var stamped by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { snapshotFlow { state.settledPage }.collect { shown(it) } }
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
                    FinishStamp(vertical = reverse, stamped = stamped, onClick = {
                        stamped = true
                        onFinish()
                    })
                }
            } else {
                page(it)
            }
        }
        Box(Modifier.fillMaxWidth().height(pageLabelHeight()), contentAlignment = Alignment.Center) {
            pageLabel(state.currentPage, count)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
 * The page number under a story's [count] pages, the stamp's page last: it
 * counts only the pages of text, so a chapter of one page reads "1 / 1" by
 * its "Finish" link, and the stamp's page has none.
 */
internal fun pageLabel(current: Int, count: Int): String? =
    if (current < count - 1) "${current + 1} / ${count - 1}" else null

/**
 * Whether the reader's pane shows: over the story's text and a grammar page,
 * or wherever something is [open] in it. The stamp's page and the summary
 * have nothing to look up, so there it would only sit empty.
 */
internal fun paneShown(open: Boolean, finished: Boolean, onStamp: Boolean): Boolean =
    open || !(finished || onStamp)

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
 * practised yet. [next] is the word after it, for a small っ at its end.
 */
internal fun StoryReading.pieces(word: ReadingWord, next: ReadingWord? = null): List<RubyPiece> =
    romajiPieces(word, unreadKana, next?.ruby?.firstOrNull()?.let { it.ruby ?: it.base }) ?: word.ruby.map { RubyPiece(it.base, it.ruby) }

internal fun ReadingWord.tappable() = kind == WordKind.WORD || kind == WordKind.NAME || grammar.isNotEmpty()

/** A tapped word's shading, and the lighter wash on its sentence or the one read aloud. */
internal const val HIGHLIGHT = 0.14f
internal const val WASH = 0.06f

/** The reader's title row: a two-line chapter title, or a grammar pattern over its English. */
private val TITLE_HEIGHT = 64.dp

/** The most a grammar pattern's title is, in sp, with romaji over it, so both lines still fit [TITLE_HEIGHT]. */
private const val TITLE_ROMAJI_SIZE = 18f

/** About how many character widths [title] takes: kana, kanji and ～ one each, spaces and slashes less. */
private fun titleEms(title: String): Float = title.sumOf { c -> if (c == ' ' || c == '/') 0.4 else 1.0 }.toFloat().coerceAtLeast(1f)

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
private val NAME_LINE = (TEXT_LINE.value / NAME_RATIO).em

/** Furigana's size against the text it sits on. */
internal const val RUBY_RATIO = 10f / 22f

/** A note's 注 marker against the text it follows. */
internal const val MARKER_RATIO = 0.62f
private val MARKER_PADDING = 2.dp
private val MARKER_BORDER = 1.5.dp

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
private val PAGE_PADDING_H = 24.dp
private val PAGE_LABEL_HEIGHT = 28.dp

/** The room under a story's page for its number and "Finish": taller when large text needs it. */
@Composable
internal fun pageLabelHeight(): Dp {
    val line = MaterialTheme.typography.labelLarge.lineHeight
    return with(LocalDensity.current) { maxOf(PAGE_LABEL_HEIGHT, line.toDp() + 4.dp) }
}
private val PARAGRAPH_GAP = 16.dp
/** Tall enough for a word's first meaning or two and its buttons; the rest scrolls. */
private val PANE_HEIGHT = 160.dp
private val PANE_SLIM_HEIGHT = 44.dp

/** Under the word warm-up 1 opens on its own (#843). */
internal const val TAP_INTRO = "Tap any word to see what it means."

/** A warm-up sentence's English under it: a little over half the text's size, and the room after it (#843). */
private const val GLOSS_RATIO = 0.6f
private val GLOSS_GAP = 8.dp

/** What the reader's pane shows: word [i] of paragraph [p], or with [sentence], the sentence around it. */
private data class Opened(val p: Int, val i: Int, val sentence: Boolean) {
    val key get() = p to i
}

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
    /** The width of the bare kana starting the next word, which this word's last reading may overhang. */
    after: Float = 0f,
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
        .wordSpeech(heard, WordSpeech.state(unknown, newGrammar != null), word.tappable(), onTap, onHold)
        .storyWordGestures(onTap, onHold)
    val pieces = reading.pieces(word, next)
    Layout({
        var at = 0
        for (piece in pieces) {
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
                softWrap = false,
                color = color,
                textDecoration = if (unknown) TextDecoration.Underline else null,
            )
        }
    }, modifier) { measurables, _ ->
        // Each piece's reading over its text, placed as RubyFit says.
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = placed.filterIndexed { k, _ -> k % 2 == 0 }
        val bases = placed.filterIndexed { k, _ -> k % 2 == 1 }
        val boxes = pieces.mapIndexed { n, piece -> piece.box(bases[n].width, rubies[n].width, showRuby) }
        val places = RubyFit.places(boxes, size.toPx(), after)
        val widths = places.map { it.width.roundToInt() }
        val rubyHeight = rubies.maxOfOrNull { it.height } ?: 0
        layout(widths.sum(), rubyHeight + (bases.maxOfOrNull { it.height } ?: 0)) {
            var x = 0
            pieces.indices.forEach { n ->
                val ruby = rubies[n]
                val base = bases[n]
                // The reading centred on its text, which may overhang the kana beside it.
                val baseX = x + places[n].baseAt.roundToInt()
                ruby.placeRelative(baseX + (base.width - ruby.width) / 2, 0)
                base.placeRelative(baseX, rubyHeight)
                x += widths[n]
            }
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
private fun JoinedWords(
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
            maxLines = 1,
            softWrap = false,
            color = color.softened(RUBY_FADE),
            modifier = if (shown) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
        )
        Row {
            words.forEachIndexed { i, word ->
                var m = Modifier.storyWordGestures({ onTap(i) }, { onHold(i) })
                if (marked(i)) m = Modifier.background(seal.copy(alpha = HIGHLIGHT), WashiShape).then(m)
                Text(word.surface, fontSize = size, lineHeight = TEXT_LINE, fontFamily = family, softWrap = false, color = color, modifier = m)
            }
        }
    }
}

/** Whether a piece's furigana or romaji shows, given whether its word's furigana does. */
internal fun RubyPiece.drawsRuby(showRuby: Boolean) = romaji || (showRuby && ruby != null)

/** A piece measured for [RubyFit]: a hidden reading takes no room. */
internal fun RubyPiece.box(base: Int, ruby: Int, showRuby: Boolean) =
    RubyBox(base.toFloat(), if (drawsRuby(showRuby)) ruby.toFloat() else 0f, bare = this.ruby == null && !romaji, romaji = romaji)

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
internal fun ReaderMenu(style: ReaderStyle, onChange: (ReaderStyle) -> Unit, direction: Boolean, directionNew: Boolean) {
    val scroll = if (largeText()) Modifier.scrollWithFade(rememberScrollState()) else Modifier
    Column(
        Modifier.fillMaxSize().then(scroll).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = if (largeText()) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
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
        // Vertical text waits until every kana you learn has been clear: romaji doesn't sit well beside a column.
        if (direction) MenuRow("Direction", new = directionNew) {
            MenuOption(!style.vertical, { onChange(style.copy(vertical = false)) }) {
                Text("Horizontal", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            MenuOption(style.vertical, { onChange(style.copy(vertical = true)) }) {
                Text("Vertical", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuRow(label: String, new: Boolean = false, options: @Composable RowScope.() -> Unit) {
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
private fun RowScope.MenuOption(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val size = if (largeText()) Modifier.heightIn(min = 38.dp).widthIn(min = 56.dp) else Modifier.weight(1f).height(38.dp)
    Box(
        size
            .clip(WashiShape)
            .background(if (selected) ink else Color.Transparent)
            .border(1.dp, ink, WashiShape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (selected) MaterialTheme.colorScheme.surface else ink) {
            Box(Modifier.padding(horizontal = if (largeText()) 8.dp else 0.dp)) { content() }
        }
    }
}

/**
 * A sentence's English, or why there isn't any. Centred in the pane when it
 * fits, from the top when it scrolls. [onPlay], when the sentence can be
 * read aloud, puts a speaker at the top that plays only it.
 */
@Composable
private fun SentenceCard(translation: String?, onPlay: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 20.dp, end = 20.dp, top = if (onPlay != null) 40.dp else 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                translation ?: "There's no translation saved for this story.",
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
                    .clickable(onClick = onPlay)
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

/**
 * A chapter's note, opened from its marker: English the reader might want
 * beside the story. Its Japanese has furigana and romaji as the story's
 * words do, so a beginner can read what it explains; it's in plain ink and
 * isn't tapped, since the note has the pane a word would open in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCard(notes: List<List<LessonPiece>>, reading: StoryReading, family: FontFamily) {
    val size = 16.sp
    // Larger than a story's ratio would give at this size, so romaji stays readable.
    val rubySize = 10.sp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Tag("注 · Note", MaterialTheme.washi.plum)
            for ((n, pieces) in notes.withIndex()) {
                if (n > 0) Spacer(Modifier.height(8.dp))
                FlowRow(Modifier.fillMaxWidth()) {
                    // How much of this piece went with the Japanese before it.
                    var drop = 0
                    for ((k, piece) in pieces.withIndex()) {
                        val words = (piece as? LessonPiece.Japanese)?.let { reading.noteRuns.getOrNull(it.run) }.orEmpty()
                        val text = ((piece as? LessonPiece.English)?.text ?: (piece as LessonPiece.Japanese).text).drop(drop)
                        drop = 0
                        if (words.isEmpty()) {
                            // A word at a time, so the line breaks between words as text would.
                            for (w in Regex("\\S+\\s*|\\s+").findAll(text)) {
                                Text(w.value, fontSize = size, lineHeight = 22.sp, modifier = Modifier.align(Alignment.Bottom))
                            }
                            continue
                        }
                        // Punctuation right after the Japanese stays on its line ("おお, but").
                        val tail = (pieces.getOrNull(k + 1) as? LessonPiece.English)?.text?.let { Regex("^\\S*\\s?").find(it)?.value }.orEmpty()
                        Row(Modifier.align(Alignment.Bottom), verticalAlignment = Alignment.Bottom) {
                            words.forEachIndexed { i, word ->
                                val showRuby = reading.showsRuby(word)
                                for (p in reading.pieces(word, words.getOrNull(i + 1))) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            p.ruby ?: " ",
                                            fontSize = rubySize,
                                            lineHeight = RUBY_LINE,
                                            fontFamily = family,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = LocalContentColor.current.let { if (p.romaji) it else it.softened(RUBY_FADE) },
                                            modifier = if (p.romaji || (showRuby && p.ruby != null)) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
                                        )
                                        Text(p.base, fontSize = size, lineHeight = 22.sp, fontFamily = family, softWrap = false)
                                    }
                                }
                            }
                            if (tail.isNotEmpty()) Text(tail, fontSize = size, lineHeight = 22.sp)
                        }
                        drop = tail.length
                    }
                }
            }
        }
    }
}

/**
 * A note's 注 marker, at the end of the paragraph before the note, in
 * plum so it reads as neither a new word nor grammar. It fills [modifier]'s room,
 * which is all tappable, and is shaded while its note is open.
 */
@Composable
internal fun NoteMarker(textSize: TextUnit, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, family: FontFamily = Gothic) {
    val plum = MaterialTheme.washi.plum
    val shape = RoundedCornerShape(3.dp)
    Box(modifier.clickable(interactionSource = null, indication = null, onClickLabel = "Show note", onClick = onClick), contentAlignment = Alignment.Center) {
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
    /** A line at the foot of the card, saying what it's for: on a word opened on its own ([TAP_INTRO]). */
    hint: String? = null,
) {
    val entry = word.wordId?.let { reading.words[it] }
    // A particle or ending on its own: the card explains its grammar and has no dictionary entry.
    val grammarOnly = word.kind == WordKind.GRAMMAR
    val points = word.grammar.map { it.point }.distinctBy { it.id }
    // The topic's page, unless that's the page you're on.
    fun lessonFor(point: GrammarPoint): (() -> Unit)? = reading.lessons[point.id]?.takeIf { it != reading.story.id }?.let { id -> { onLesson(id) } }
    // Headed as the story wrote it: 来た read きた, from 来る くる; ついに, also 遂に.
    val head = Headword.card(word, entry?.display, entry?.kana)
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
        val heading: @Composable RowScope.() -> Unit = {
            val middle = Modifier.align(Alignment.CenterVertically)
            // Said once, in Japanese, by its reading (来た is きた), as the line it's from is (#858).
            val said = if (grammarOnly) title else kana
            Text(title, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = (if (large) middle else Modifier.weight(1f, fill = false)).japaneseSpeech(said))
            if (!grammarOnly && kana != title) {
                Text(kana, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = middle.clearAndSetSemantics {})
            }
            head.alsoWritten?.takeIf { !grammarOnly && head.dictionary == null && !reading.warmUp }?.let {
                Text("also $it", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = middle)
            }
            // A particle on its own isn't said as it is in a sentence (は is wa), so it has no button.
            if (!grammarOnly) SayButton(middle) { onSay(kana) }
        }
        // The word's dictionary page, where there is one.
        val fullEntry: @Composable () -> Unit = {
            if (entry != null) {
                PaneButton(onClick = { onEntry(entry.id) }) {
                    Text("Full entry →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        // At large text the title row is only the word, its reading and speaker, so the first meaning
        // follows it on screen; "Full entry" and the status wait under that meaning (#953).
        if (large) PaneRow(wraps = true, spacing = 12.dp) {
            heading()
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = heading)
            fullEntry()
        }
        // Under the title, not at the foot of the meanings, so a long entry never cuts it off.
        // A name (さん, 成田) is never a word to learn, even with a dictionary entry: finishing doesn't start it.
        val name = word.kind == WordKind.NAME
        // A warm-up has no status line: its reader can't read the kanji it would give, and "New" suggests something to learn.
        val statusLine: @Composable () -> Unit = {
            if (entry != null && !reading.warmUp && !(name && reading.statuses[entry.id] == null && !LocalShowLevels.current && head.dictionary == null)) {
                val status = reading.statuses[entry.id]
                // A conjugated word's dictionary form leads the line: the mastery and meanings are its.
                val from = head.dictionary?.takeIf { !grammarOnly }?.let { base ->
                    listOfNotNull("from $base", head.dictionaryReading, head.alsoWritten?.let { "also $it" }).joinToString(" ") + "  ·  "
                } ?: head.alsoRead?.takeIf { !grammarOnly }?.let { "also $it  ·  " }.orEmpty()
                PaneRow(wraps = large) {
                    val level = from + if (LocalShowLevels.current) levelLabel(entry.jlpt) + "  ·  " else ""
                    val stageColor = masteryColor(status?.mastery ?: 0)
                    Text(
                        when {
                            // A story's words you haven't started join your reviews when you finish it; a grammar page has none.
                            status == null && name -> AnnotatedString(level.removeSuffix("  ·  "))
                            status == null -> AnnotatedString(level + "New" + if (reading.lesson == null) ", joins your reviews when you finish" else "")
                            status.suspended -> AnnotatedString(level + "Suspended")
                            status.state == CardState.NEW -> AnnotatedString(level + "New")
                            // Named in its own color, so a word that isn't red says what it is instead.
                            else -> buildAnnotatedString {
                                append(level)
                                withStyle(SpanStyle(color = stageColor, fontWeight = FontWeight.Bold)) {
                                    append(MasteryRules.stage(status.mastery).label)
                                }
                                append(MasteryRules.stageDetail(status.mastery, readingHidden = reading.readingHidden(word)))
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
                        )
                    }
                }
                if (!grammarOnly && points.isNotEmpty()) {
                    GrammarLinks(word, title, points, onOpen = onFollow)
                } else if (word.conjugated) {
                    Text(
                        (if (word.surface != title) "${word.surface}: " else "") + word.conjugation.joinToString(", "),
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
            } else if (entry == null) {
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
                // The chapter's sense first, unnumbered; the rest keep the word page's numbers.
                // An empty numeral keeps the lead's text in line with the numbered senses under it.
                val shown = reading.paneSenses(entry, word)
                shown.forEachIndexed { n, (i, glosses) ->
                    val numeral = i?.let(::numeral) ?: "".takeIf { shown.size > 1 }
                    MeaningLine(numeral, glosses.joinToString("; "), compact = true)
                    if (large && n == 0) late()
                }
                if (large && shown.isEmpty()) late()
            }
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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
                    Text("Grammar lesson →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
        Text(
            "Grammar" + if (LocalShowLevels.current) "  ·  " + levelLabel(first.level) else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PaneBody(large, spacing = 2.dp) {
            GrammarBody(first)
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
 * reads as more to scroll to rather than as all there is (#302).
 */
private fun Modifier.scrollWithFade(state: ScrollState, fade: Dp = 28.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (state.canScrollForward) {
            val fade = fade.toPx().coerceAtMost(size.height / 2)
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                topLeft = Offset(0f, size.height - fade),
                size = Size(size.width, fade),
                blendMode = BlendMode.DstIn,
            )
        }
    }
    .verticalScroll(state)

/**
 * A word card's text button, as tall as its speaker rather than the 48dp
 * touch minimum, so a two-line first meaning still fits in the pane.
 */
@Composable
private fun PaneButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
        TextButton(onClick, Modifier.heightIn(min = 36.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), content = content)
    }
}

/** A speaker that says a word's reading. */
@Composable
internal fun SayButton(modifier: Modifier = Modifier, label: String = "Say it", onClick: () -> Unit) {
    Box(modifier.size(36.dp).clip(WashiShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(WashiIcons.Sound, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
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
            if (i > 0) append("  ·  ")
            val start = length
            withLink(LinkAnnotation.Clickable(point.id, link) { onOpen(point) }) {
                append(wholeWords(point.pattern))
                withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" ${point.meaning} ›") }
            }
            parts += start until length to point
        }
        val rest = word.unexplainedConjugation()
        if (rest.isNotEmpty()) {
            append("  ·  ")
            val start = length
            append(rest.joinToString(", "))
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
                modifier = Modifier.clickable(onClickLabel = "Back to $back", onClick = onBack).padding(vertical = 6.dp),
            )
            PatternName(point, reading, 22.sp)
            GrammarLevel(point, onLesson, wraps = large)
        }
        PaneBody(large, spacing = 2.dp) {
            GrammarBody(point)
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
        GrammarBody(point)
    }
}

/** "Grammar · N5" (just "Grammar" while levels are hidden), filling the row, and the Grammar lesson → link when there's a page for it. */
@Composable
private fun RowScope.GrammarLevel(point: GrammarPoint, onLesson: (() -> Unit)?, wraps: Boolean) {
    Text(
        "Grammar" + if (LocalShowLevels.current) "  ·  " + levelLabel(point.level) else "",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (wraps) Modifier.align(Alignment.CenterVertically) else Modifier.weight(1f),
    )
    if (onLesson != null) {
        TextButton(onClick = onLesson) {
            Text("Grammar lesson →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** A grammar point's pattern as the pane heads it, with romaji over its kana while they aren't clear, as a word's sounds show. */
@Composable
private fun PatternName(point: GrammarPoint, reading: StoryReading, size: TextUnit) {
    WrittenJapanese(point.pattern, reading.unclearKana, size, Gothic, weight = FontWeight.Bold)
}

@Composable
private fun GrammarBody(point: GrammarPoint) {
    Text(point.meaning, fontSize = 16.sp, lineHeight = 21.sp)
    Text(point.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(point.example, fontFamily = Gothic, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
    Text(point.exampleMeaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ------------------------------------------------------------------ end page

/** Once the story's finished: what you learned from it, and what to read next. */
@Composable
private fun StoryEnd(state: Screen.StoryReader, vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val chapter = state.chapter
        // A warm-up is named as Home names it, so it isn't taken for the stories' own Chapter 1.
        // The story's last chapter says the story is finished, not just the chapter (#951).
        if (chapter != null && state.finished != null) SectionLabel(endLabel(chapter.series.title))
        else if (chapter != null && !chapter.series.single) SectionLabel("${if (chapter.warmUp) "Warm-up" else "Chapter"} ${chapter.chapter.number} done")
        Text(if (chapter != null && !chapter.series.single) chapter.chapter.story.title else "The end", style = MaterialTheme.typography.headlineSmall)
        state.impact?.topic?.let { topic ->
            SectionLabel("Grammar", Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WrittenJapanese(topic.title, state.reading.unreadKana, 20.sp, Gothic, color = MaterialTheme.colorScheme.secondary, weight = FontWeight.Bold)
                Text(topic.titleEn, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.reading.warmUp && chapter != null) {
            // A warm-up's words aren't learned there, so it says what it did teach: its row of kana.
            SectionLabel("Your kana", Modifier.padding(top = 8.dp))
            Text(warmUpKana(chapter).joinToString("  "), fontFamily = Gothic, fontSize = 26.sp, color = MaterialTheme.colorScheme.tertiary)
            Text(
                "Kana practice checks them again over the next few days, until they're clear. The words come back in the stories, to learn there.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.impact?.let { WordImpact(it, state.reading.knownWords, state.reading.spellings, state.reading.senses, state.knewNew, state.pace, state.reading.unclearKana, vm::openWord, vm::toggleKnewNew) }
        }
        // Only people new to you: someone met again in a library story, whom you know already, isn't (#684).
        val meets = chapter?.chapter?.meets.orEmpty().filter { it.name !in state.metBefore }
        if (meets.isNotEmpty()) {
            SectionLabel(if (meets.size == 1) "New face" else "New faces", Modifier.padding(top = 8.dp))
            for (person in meets) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(person.name, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    // In romaji while it has a kana you haven't practised, as over a speaker's name in the text.
                    state.reading.label(person.name).takeIf { needsRomaji(it, state.reading.unreadKana) }?.let {
                        Text(labelRomaji(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(person.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        val nextStep = state.next
        val pace = state.pace
        // The New list shows the meter when there is one.
        pace?.takeIf { it.atLimit && state.impact?.seen.isNullOrEmpty() }?.let { PaceMeter(it) }
        // Next is the next chapter in order, whatever the limit (#282): once read, its label counts the new words
        // when they'd go past it, so it opens without asking. With no next chapter, something with nothing new.
        // Reviews come under it at the limit, and lead it only with a backlog past the review nudge.
        val go = nextStep ?: state.rest
        val review = pace?.takeIf { it.nudge && it.reviewsDue > 0 }
        val reviewFirst = review != null && (go == null || review.reviewsLead)
        @Composable fun Review(main: Boolean) {
            val label = "Review · ${review?.reviewsDue} due"
            if (main) PrimaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(label) }
            else SecondaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }
        // The path's last story read: what's left is the library, which Next now goes to (#951).
        if (state.finished == Finished.PATH) Text(PATH_DONE, style = MaterialTheme.typography.bodyLarge)
        // The story's next chapter waits on the gate, so Next goes elsewhere: say why (#633).
        state.held?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // Past today's limit Next is still the path's next, so say why its label counts new words (#994).
        if (nextStep?.overLimit == true) Text(LIMIT_REACHED, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (reviewFirst) Review(main = true)
        if (go != null) {
            val open = { vm.openStory(go.storyId, anyway = pace != null) }
            if (reviewFirst) {
                SecondaryButton(onClick = open, modifier = Modifier.fillMaxWidth()) { Text(go.label, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            } else {
                PrimaryButton(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(go.label, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            }
        }
        if (review != null && !reviewFirst) Review(main = false)
        // Home's pick past the limit, something with nothing new, and any new story this one opened.
        for (link in listOfNotNull(nextStep?.nothingNew, nextStep?.branch)) {
            val library = link.libraryStory
            if (library != null) {
                LibraryOpenedLink(link.label, Modifier.align(Alignment.CenterHorizontally)) { vm.openLibraryStory(library) }
                continue
            }
            TextButton(onClick = { vm.openStory(link.storyId) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(link.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        TextButton(onClick = vm::readAgain, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Read it again", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * The end page's "Now open in your Library: Sora's First Term" (#904), the story's name in link ink: a library
 * story isn't Next, so this points to its page. The whole line is one button, so TalkBack reads it as one and
 * a double tap opens it.
 */
@Composable
internal fun LibraryOpenedLink(title: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val text = buildAnnotatedString {
        append("Now open in your Library: ")
        withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
            append(title)
        }
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(WashiShape)
            .clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** The end page's heading when a chapter finished its story: "Saving the House · finished" (#951). */
internal fun endLabel(story: String) = "$story · finished"

/** The end page's line once every story on the path is read (#951). */
internal const val PATH_DONE = "That's every story on the path. From here, read what you like from the Library."

/** The end page's line over Next when reading it goes past today's new-word limit (#994). */
internal const val LIMIT_REACHED = "That's today's new words. Reading on adds more."

/** The end page's line when reading changed none of your words: every word was one you know, so say how many. */
internal fun knownWordsLine(count: Int) =
    "You read this one with words you already know" + (if (count > 1) ", all $count of them." else ".")

/**
 * What reading a path story did for your words: each word newly seen, or
 * moved up to known or mastered. A new word you say you already know is
 * listed as known too, and stops counting against today's new words.
 * Last, quieter, the words you looked up, which reading didn't count.
 */
@Composable
private fun WordImpact(impact: ReadImpact, knownWords: Int, spellings: Map<Long, String>, senses: Map<Long, StorySenses.Use>, knewNew: Set<Long>, pace: Pace?, unclearKana: Set<String>, onWord: (Long) -> Unit, onKnewNew: (Long) -> Unit) {
    SectionLabel("Your words", Modifier.padding(top = 8.dp))
    val known = impact.seen.filter { it.id in knewNew } + impact.known
    val groups = listOf(
        // New words are vermilion, as in the text; the moves up take their new stage's colour.
        Triple("New", impact.seen, MaterialTheme.colorScheme.primary),
        Triple("Seen → known", known, masteryColor(MasteryRules.HIDE_AT)),
        Triple("Known → mastered", impact.mastered, masteryColor(MasteryRules.OFF_AT)),
    ).filter { it.second.isNotEmpty() }
    if (groups.isEmpty()) {
        // Nothing moved, which in a chapter with nothing new means you read all of it yourself: say that instead.
        Text(
            knownWordsLine(knownWords),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    val lookedUp = listOf(Triple("Looked up", impact.lookedUp, MaterialTheme.colorScheme.onSurfaceVariant)).filter { it.second.isNotEmpty() }
    for ((label, words, color) in groups + lookedUp) {
        val isNew = words === impact.seen
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
                Text((if (isNew) words.count { it.id !in knewNew } else words.size).toString(), style = MaterialTheme.typography.titleMedium)
            }
            if (isNew && pace != null) Box(Modifier.padding(bottom = 6.dp)) { PaceMeter(pace) }
            words.forEachIndexed { i, word ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ImpactWord(
                    // In the sense the chapter first used it, with its gloss (もう in もう一回, "more"), where a repair sets one.
                    word = senses[word.id].let { word.meaning(it?.sense, it?.gloss) },
                    written = spellings[word.id],
                    unclearKana = unclearKana,
                    onClick = { onWord(word.id) },
                    knew = if (isNew) word.id in knewNew else null,
                    onKnew = { onKnewNew(word.id) },
                )
            }
        }
    }
}

/**
 * One word in the end page's lists: its spelling as the story [written] it
 * (ついに, not the dictionary's 遂に), its kana if that's in kanji, the
 * romaji of the kana shown while one is in [unclearKana] (as in the word pane), and the
 * meaning the stories teach. Tap for its dictionary page. A new word ([knew] not null)
 * also has "I know this", or "✓ Known" and Undo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImpactWord(word: Word, written: String?, unclearKana: Set<String>, onClick: () -> Unit, knew: Boolean? = null, onKnew: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val faded = if (knew == true) 0.55f else 1f
        // A meaning that won't fit on the line beside the word goes under it, up to two lines, rather than being
        // cut short (#302) or squeezed into a narrow column beside it (#378).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            val title = Headword.of(written, word.display).title
            Text(title, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = LocalContentColor.current.copy(alpha = faded), modifier = Modifier.alignByBaseline())
            // The kana on screen: the story's own spelling when that's kana (あっち, not the dictionary's あちら),
            // and a する verb on its noun's entry read with the する (きんちょうする).
            val kana = Headword.reading(title, word.display, word.kana)
            if (!Kana.isKana(title)) Text(kana, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faded), modifier = Modifier.alignByBaseline())
            val romaji = Romaji.of(kana).takeIf { KanaCourse.unitsIn(kana).any { it.text in unclearKana } }
            if (romaji != null) Text(romaji, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faded), modifier = Modifier.alignByBaseline())
            if (knew != true) {
                Text(
                    // One meaning to remember, not the whole sense (#608); the word's page has the rest.
                    word.briefGloss(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        if (knew == true) Text("✓ Known", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (knew != null) {
            TextButton(onClick = onKnew) {
                Text(if (knew) "Undo" else "I know this", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

/** [text] ending as a sentence: a full stop unless it already ends in punctuation ("Which way?"). */
private fun sentence(text: String) = if (text.lastOrNull()?.let { it in ".?!…。？！" } == true) text else "$text."
