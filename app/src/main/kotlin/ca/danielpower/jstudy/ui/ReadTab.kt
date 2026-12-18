package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.ChapterArt
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.chapterName
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.DayStop
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.KanaDayStop
import ca.danielpower.jstudy.data.LinePreview
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.data.finished
import ca.danielpower.jstudy.data.holds
import ca.danielpower.jstudy.data.library
import ca.danielpower.jstudy.data.libraryOrder
import ca.danielpower.jstudy.data.ahead
import ca.danielpower.jstudy.data.libraryStory
import ca.danielpower.jstudy.data.passedChapters
import ca.danielpower.jstudy.data.pastFoundation
import ca.danielpower.jstudy.data.partWay
import ca.danielpower.jstudy.core.branchStatus
import ca.danielpower.jstudy.core.startReason
import ca.danielpower.jstudy.core.topicLabel
import ca.danielpower.jstudy.core.easyRead
import ca.danielpower.jstudy.core.newLabel
import ca.danielpower.jstudy.core.nowIn
import ca.danielpower.jstudy.core.progressStories
import ca.danielpower.jstudy.core.lockReason
import ca.danielpower.jstudy.core.stillLocked
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.waitsRow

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
    data class PaceMeter(val pace: Pace, val noWords: Boolean = false) : ReadRow { override val key = "pace" }
    /** Over a [Pace.backlog], or at the day's [stop], which heads it with Good for today's reason (#1741). */
    data class Nudge(val pace: Pace, val overdue: Boolean, val stop: DayStop? = null) : ReadRow { override val key = "nudge" }
    /** The kana warm-ups' stop, as Home's card gives it (#1777). */
    data class WarmUpStop(val stop: KanaDayStop) : ReadRow { override val key = "warm-up-stop" }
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
        /** A library story that just opened ([Library.isNew]), marked "New" (#904). */
        val new: Boolean = false,
    ) : ReadRow { override val key = "$section:${entry.series.id}" }
    /** A library story already listed higher up, named in a line under the Library's label while no other is there (#1437). */
    data class Above(val entry: SeriesEntry) : ReadRow { override val key = "above:${entry.series.id}" }
    /** The library's genres you like, with the link to change them, under its label. */
    data class Picks(val liked: List<String>) : ReadRow { override val key = "picks" }
    /** Under the label while no library story is open yet, so the section isn't only a link (#1331). */
    data object LibraryEmpty : ReadRow { override val key = "library-empty" }
    /** "What do you like to read?", asked under the label once the library's door opens, until answered or dismissed. */
    data object GenreAsk : ReadRow { override val key = "genre-ask" }
    /** Told once to someone who read before the library: side stories and branches are now one library. */
    data object LibraryNote : ReadRow { override val key = "library-note" }
    /** The library's chips: For you, each genre, All; [selected] is one of their ids ([LibraryView.chip]). */
    data class Chips(val genres: List<Genre>, val selected: String) : ReadRow { override val key = "chips" }
    /**
     * A fold in the library: [kind] is which ([LibraryFold]), [count] the stories under it. For Read, [latest]
     * names the stories read last, so a closed fold still shows the one you just finished is in it (#1088).
     */
    data class Fold(val kind: LibraryFold, val count: Int, val open: Boolean, val latest: List<String> = emptyList()) : ReadRow {
        override val key = "fold:${kind.name}"
        val label get() = when (kind) {
            LibraryFold.ALL -> "All stories · $count"
            LibraryFold.MORE -> "More · $count"
            LibraryFold.SHORT -> "Short reads · $count"
            LibraryFold.READ -> "Read · $count"
            LibraryFold.OPENS -> "Opens as you learn · $count"
            LibraryFold.ABOVE -> "Shown above · $count"
        }
        /** Under a closed Read: "Rush Hour, The Wait and 29 more". */
        val detail get() = if (open || latest.isEmpty()) null else latestLine(latest, count)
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

/** The gap between the Read tab's rows. */
internal val READ_SPACING = 12.dp

/** How far the Library's "Pick what you like" row rises into the list's spacing above it: all of it, so it touches neither neighbour. */
internal val PICKS_PULL = READ_SPACING

/** The library folds that hold unread stories open to read: one story in them shows as itself (#2052). */
private val SINGLE_SHOWN = setOf(LibraryFold.ALL, LibraryFold.MORE, LibraryFold.SHORT)

/** [latest], the first of [count] stories, named in a line: "Rush Hour", "Rush Hour and The Wait", "Rush Hour, The Wait and 29 more". */
internal fun latestLine(latest: List<String>, count: Int): String {
    val more = count - latest.size
    return when {
        more > 0 -> latest.joinToString(", ") + " and $more more"
        latest.size == 1 -> latest.single()
        else -> latest.dropLast(1).joinToString(", ") + " and " + latest.last()
    }
}

/** When a story was last read: its latest chapter's time. */
private fun lastRead(e: SeriesEntry) = e.chapters.maxOfOrNull { it.story.readAt ?: 0L } ?: 0L

/**
 * The library's folds: the rest before the foundation's end, the rest of a chip, the short reads left over
 * from either ([Library.shortRead]), the ones read, the ones not open yet.
 */
internal enum class LibraryFold { ALL, MORE, SHORT, READ, OPENS, ABOVE }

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
    val passed = passedChapters(path)
    return Library.offers(Library.rank(candidates.mapIndexed { i, e -> libraryStory(e, i, place, passed) }, liked, past), past).map { byId.getValue(it.id) }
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

/**
 * The line under a main-line story shown under "Also open" (#2055): what it follows while that's unread, else that it's
 * where it sits on the path after [lead] when it comes later, else nothing. It never says to wait: an open story is fine to read now.
 */
internal fun alsoOpenLine(entry: SeriesEntry, lead: SeriesEntry, state: Screen.Stories): String? {
    state.follows[entry.series.id]?.let { return it }
    val order = state.path.map { it.series.id }
    return if (order.indexOf(entry.series.id) > order.indexOf(lead.series.id)) "On your path after ${lead.series.title}" else null
}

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
    // With only warm-ups read there are no words yet: "No new words today" read as falling short (#1863).
    val noWords = pace?.newToday == 0 && state.path.none { e -> e.chapters.any { it.read && !it.warmUp } }
    if (begun && pace != null) add(ReadRow.PaceMeter(pace, noWords))
    val lead = state.next?.let { n -> state.path.firstOrNull { it.series.id == n.series.id } }
    // The nudge shows over a pile of reviews, or at the day's stop, the one the finish page and Home show ([Pace.today]),
    // so the Read tab never looks like an ordinary day after Good for today (#1741).
    // The warm-ups' stop takes the nudge's place, as it does Home's card (#1777).
    val nudges = pace != null && state.warmUpStop == null && (pace.backlog || state.stop != null)
    state.warmUpStop?.let { add(ReadRow.WarmUpStop(it)) }
    val nudged = nudges || state.nothingNewFirst
    fun leadStory(entry: SeriesEntry) {
        val origin = if (entry.library) libraryLine(entry.series, state.genres, state.showLevel) else state.follows[entry.series.id]
        // At the warm-ups' stop the next one is for tomorrow, so it's there but not pushed (#1777).
        val stopped = state.warmUpStop != null
        add(ReadRow.Story(entry, "lead", next = state.next, origin = origin, lead = !stopped, dimmed = stopped))
    }
    if (nudged) {
        // Just after the foundation, the story the path goes on to leads even so, until it's started: the finish
        // page and Home have just pointed to it, and a long list of easy reads buried it (#1737). Not when easy
        // reads were asked for.
        val newPath = lead?.takeIf { e ->
            state.foundationHeading != null && !state.nothingNewFirst && e.series.kind == StoryKind.CORE && e.chapters.none { it.read }
        }
        if (newPath != null) {
            add(ReadRow.Label("Next on your path", gap = false))
            leadStory(newPath)
        }
        // At the day's stop, behind on reviews, or asked for: what you can read with nothing new comes first.
        // Asked for short of the stop, the list says enough on its own.
        if (nudges) add(ReadRow.Nudge(pace!!, state.overdue, state.stop))
        val easy = state.nothingNew.filter { it.series.id != newPath?.series?.id }
        if (easy.isNotEmpty()) {
            add(ReadRow.Label("Easy reads", gap = nudges))
            // Past the day's time the short ones lead, as Home and the finish page offer only those; the longer ones
            // follow in full, for whoever browses by choice (#1929).
            val (short, longer) = if (nudges && pace!!.reviewsTookDay && state.shortReads.isNotEmpty()) easy.partition { it.chapter.story.id in state.shortReads } else easy to emptyList()
            short.forEach { add(ReadRow.NothingNew(it)) }
            if (short.isNotEmpty() && longer.isNotEmpty()) add(ReadRow.Label("Longer easy reads", gap = true))
            longer.forEach { add(ReadRow.NothingNew(it)) }
        } else {
            add(ReadRow.NoneWithNothingNew)
        }
        val listed = easy.filter { it.series.single }.map { it.series.id }.toSet()
        val onPath = shown.filter { !it.library && it.series.id !in listed && it.series.id != newPath?.series?.id }
        if (onPath.isNotEmpty()) {
            add(ReadRow.Label("More on your path", gap = true))
            // Stories with a chapter open come first here too (#516).
            onPath.sortedByDescending { openOnPath(it) }.forEach { add(ReadRow.Story(it, "path", origin = state.follows[it.series.id], dimmed = true)) }
        }
        atLevelFold(atLevel)
        val (above, open) = shown.filter { it.library }.partition { it.series.id in listed }
        library(state, view, open, above, emptyList(), dimmed = true)
    } else {
        // Home's pick leads (#295; at the day's stop the chapter you're on, #1662), library story or not, with the
        // path's other open stories right under it (#516), then the library.
        val path = shown.filter { !it.library && it.series.id != lead?.series?.id }
        val (upNext, rest) = path.partition { openOnPath(it) }
        // Waiting for more but not finished: still on your path. Finished ones go under the library's "Read".
        val (finishedPath, waiting) = rest.partition { it.finished }
        // With every path story read, the bar says so, so what's next isn't "on your path" (#958).
        val main = progressStories(state.path)
        val pathDone = main.isNotEmpty() && main.all { it.finished }
        if (lead != null || upNext.isNotEmpty() || waiting.isNotEmpty()) add(ReadRow.Label(if (pathDone) "Next to read" else "Next on your path", gap = false))
        if (lead != null) leadStory(lead)
        // Under a main-line lead, another open main-line story is a choice, not the next step: it's set apart and quiet,
        // with why, so a newcomer can tell which to read (#2055). Waiting ones have nothing open, so they stay with the lead.
        val apart = lead != null && !lead.library && lead.series.kind != StoryKind.PROLOGUE && upNext.isNotEmpty()
        if (apart) {
            waiting.forEach { add(ReadRow.Story(it, "main", origin = state.follows[it.series.id], dimmed = state.warmUpStop != null)) }
            add(ReadRow.Label("Also open", gap = true))
            upNext.forEach { add(ReadRow.Story(it, "main", origin = alsoOpenLine(it, lead!!, state), dimmed = true)) }
        } else {
            (upNext + waiting).forEach { add(ReadRow.Story(it, "main", origin = state.follows[it.series.id], dimmed = state.warmUpStop != null)) }
        }
        val (above, open) = shown.filter { it.library }.partition { it.series.id == lead?.series?.id }
        library(state, view, open, above, finishedPath, dimmed = false)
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
 * pick For you, a genre or All, each showing [Library.SHOWN], or every one you've started and one more, before "More". Short reads
 * left over go under "Short reads" after either fold, so the longer stories aren't lost among them (#1128); before the
 * foundation's end the longer ones are then "More", not "All stories". Then the ones read (with the path's [finishedPath])
 * and, under a genre or All, the ones not open yet.
 *
 * [above] are library stories listed higher up, so not among [open]. With no other story to show, each gets a
 * line here, so the Library the end page sent you to never looks empty (#1437).
 */
private fun MutableList<ReadRow>.library(
    state: Screen.Stories, view: LibraryView, open: List<SeriesEntry>, above: List<SeriesEntry>, finishedPath: List<SeriesEntry>, dimmed: Boolean,
) {
    val past = pastFoundation(state.path)
    // A story set in the foundation waits, under "Opens as you learn", until you've read the scene it carries on from.
    // One that just opened comes near the top for a few days, marked "New" (#904).
    val ordered = libraryOrder(open.filter { !it.waitsOnScene }, state.liked, past, state.place, passedChapters(state.path), state.opened, state.now)
    val (finished, unfinished) = ordered.partition { it.finished }
    val locked = state.path.filter { it.library && (!it.shown || it.waitsOnScene) && !it.atLevel && it.chapters.isNotEmpty() }
    val named = if (unfinished.isEmpty()) above.filter { !it.finished } else emptyList()
    val none = unfinished.isEmpty() && named.isEmpty() && finished.isEmpty() && finishedPath.isEmpty()
    if (none && locked.isEmpty()) return
    add(ReadRow.Label("Library", gap = true))
    // The question and the note have their own "Pick what you like", so the link waits until they're gone.
    // Only one shows: answering the question settles the note too.
    val ask = state.askGenres && !dimmed
    val note = state.libraryNote && !dimmed
    if (ask) add(ReadRow.GenreAsk)
    else if (note) add(ReadRow.LibraryNote)
    else if (state.genres.isNotEmpty()) {
        if (none) add(ReadRow.LibraryEmpty)
        add(ReadRow.Picks(state.genres.filter { it.id in state.liked }.map { it.label }))
    }
    // One such line is the Library's one story; several are only the cards above again, so they fold under one
    // row that names them, closed, as Read does (#1948).
    if (named.size > 1) {
        val open = LibraryFold.ABOVE in view.open
        add(ReadRow.Fold(LibraryFold.ABOVE, named.size, open, latest = named.take(2).map { it.series.title }))
        if (open) named.forEach { add(ReadRow.Above(it)) }
    } else named.forEach { add(ReadRow.Above(it)) }
    fun origin(e: SeriesEntry) = libraryLine(e.series, state.genres, state.showLevel)
    val passed = passedChapters(state.path)
    fun story(e: SeriesEntry) = ReadRow.Story(
        e, "library", origin = origin(e), dimmed = dimmed,
        new = !partWay(e, state.place) && !e.finished && Library.isNew(state.opened[e.series.id], state.now, ahead(e.series, passed)),
    )
    fun fold(kind: LibraryFold, stories: List<SeriesEntry>) {
        if (stories.isEmpty()) return
        // One story alone is shown, not folded behind a row for a tap that opens nothing more (#2052).
        if (stories.size == 1 && kind in SINGLE_SHOWN) { add(story(stories.single())); return }
        add(ReadRow.Fold(kind, stories.size, kind in view.open))
        if (kind in view.open) stories.forEach { add(ReadRow.Folded(it, kind, if (it.library) origin(it) else state.follows[it.series.id])) }
    }
    // What's left after the cards: the longer stories under [rest], the short reads under their own fold, each in rank order.
    fun folds(rest: LibraryFold, stories: List<SeriesEntry>) {
        val (short, longer) = stories.partition { Library.shortRead(it.series) }
        fold(if (short.isNotEmpty()) LibraryFold.MORE else rest, longer)
        fold(LibraryFold.SHORT, short)
    }
    val chips = past && unfinished.size > Library.CHIPS_PAST
    val chip = view.chip.takeIf { c -> chips && (c == LibraryView.ALL || state.genres.any { it.id == c }) } ?: LibraryView.FOR_YOU
    fun inChip(e: SeriesEntry) = chip == LibraryView.FOR_YOU || chip == LibraryView.ALL || chip in e.series.genres
    if (chips) {
        add(ReadRow.Chips(state.genres, chip))
        val list = unfinished.filter(::inChip)
        // Every one you're reading shows, however many, so a started story is never folded under More (#1027).
        // This relies on Library.rank putting the stories partWay() counts first.
        val going = list.count { partWay(it, state.place) }
        val top = maxOf(Library.SHOWN, going + minOf(1, list.size - going))
        list.take(top).forEach { add(story(it)) }
        folds(LibraryFold.MORE, list.drop(top))
    } else if (past) {
        unfinished.forEach { add(story(it)) }
    } else {
        // A few, so there's an obvious one to pick however many are open: every one you're reading, and at least one new.
        val going = unfinished.count { partWay(it, state.place) }
        val top = going + minOf(unfinished.size - going, maxOf(1, Library.FIRST - going))
        unfinished.take(top).forEach { add(story(it)) }
        folds(LibraryFold.ALL, unfinished.drop(top))
    }
    // The latest read first, path and library alike, so a story you just finished is at the top, not under
    // the path's twenty (#1088); the closed fold names the first two.
    val read = ((if (chip == LibraryView.FOR_YOU || chip == LibraryView.ALL) finishedPath else emptyList()) + finished.filter(::inChip))
        .sortedByDescending(::lastRead)
    if (read.isNotEmpty()) {
        val open = LibraryFold.READ in view.open
        add(ReadRow.Fold(LibraryFold.READ, read.size, open, latest = read.take(2).map { it.series.title }))
        if (open) read.forEach { add(ReadRow.Folded(it, LibraryFold.READ, if (it.library) origin(it) else state.follows[it.series.id])) }
    }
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
        verticalArrangement = Arrangement.spacedBy(READ_SPACING),
    ) {
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            when (row) {
                ReadRow.Title -> Text("Read", style = MaterialTheme.typography.headlineMedium)
                ReadRow.Progress -> PathProgress(state.path, state.next?.series?.id, state.offMain, state.reading, state.foundationHeading)
                is ReadRow.PaceMeter -> PaceMeter(row.pace, row.noWords)
                is ReadRow.Nudge -> NudgeCard(row.pace, row.overdue, row.stop, onReview = vm::startReview)
                is ReadRow.WarmUpStop -> WarmUpStopCard(row.stop) { vm.openStory(row.stop.done.next.story.id) }
                // Headings, so TalkBack can jump from the path to the library to what's locked.
                is ReadRow.Label -> SectionLabel(row.text, Modifier.padding(top = if (row.gap) 8.dp else 0.dp).semantics { heading() })
                is ReadRow.NothingNew -> NothingNewRow(row.entry, state.lines[row.entry.chapter.story.id], state.follows[row.entry.series.id]) {
                    vm.openStory(row.entry.story.id)
                }
                ReadRow.NoneWithNothingNew -> Text(
                    "No easy reads are open right now. Reviews make room for more.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Dimmed in grey, not faded, so its text still reads at 4.5:1 (#679).
                is ReadRow.Story -> PathRow(
                    row.entry, state.place, state.lines, next = row.next, origin = row.origin,
                    lead = row.lead, quiet = row.quiet || row.dimmed, dimmed = row.dimmed, new = row.new,
                ) { vm.openPathStory(row.entry) }
                is ReadRow.Above -> AboveRow(row.entry.series.title) { vm.openPathStory(row.entry) }
                ReadRow.LibraryEmpty -> Text(
                    "Stories open here as you learn more words.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is ReadRow.Picks -> PicksRow(row.liked, vm::pickGenres)
                ReadRow.GenreAsk -> GenreAskCard(onPick = vm::pickGenres, onSkip = { vm.likeGenres(emptyList()) })
                ReadRow.LibraryNote -> LibraryNoteCard(onPick = vm::pickGenres, onDone = vm::libraryNoteSeen)
                is ReadRow.Chips -> LibraryChips(row.genres, row.selected) { chip = it; folds = emptyList() }
                is ReadRow.Fold -> FoldRow(row.label, row.open, row.detail) { folds = view.toggled(row.kind).open.map { it.name } }
                is ReadRow.Folded -> BranchRow(row.entry, row.origin, state.lines) { vm.openPathStory(row.entry) }
                is ReadRow.AtLevelFold -> FoldRow("Already at your level · ${row.count}", row.open) { atLevelOpen = !atLevelOpen }
                is ReadRow.AtLevel -> AtLevelRow(row.entry, state.lines) { vm.openPathStory(row.entry) }
                ReadRow.OptionalNote -> Text(
                    "Kana warm-ups for the rows you're learning.",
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
internal fun PicksRow(liked: List<String>, onClick: () -> Unit) {
    val text = if (liked.isEmpty()) "Pick what you like ›" else "Your picks: ${liked.joinToString(", ")} · Change ›"
    Text(
        wholeWords(heldDots(text)),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier
            // The row's 48 dp touch target keeps its size but starts the list's 12 dp spacing above it, under the
            // label, which takes nothing: it overlaps no row, so the link sits near its label and not alone in a
            // gap (#2053).
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val pull = PICKS_PULL.roundToPx()
                layout(placeable.width, placeable.height - pull) { placeable.place(0, -pull) }
            }
            .clip(WashiShape)
            .clickable(onClickLabel = "Pick what you like to read", role = Role.Button, onClick = onClick)
            .saidPlainly(text)
            .heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(vertical = 4.dp),
    )
}

/** A story that's already a card higher up: its title in a line, which opens it as the card does. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboveRow(title: String, onClick: () -> Unit) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 12.dp))
        Text(
            "Shown above",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

/**
 * The library door's question as a card in the list, so it never stands between you and what you came to
 * find (#1426). "Pick what you like" opens the genres; "Anything is fine" dismisses it for good.
 */
@Composable
internal fun GenreAskCard(onPick: () -> Unit, onSkip: () -> Unit) {
    LibraryCard(GENRES_QUESTION, GENRES_HELP, "Pick what you like", onPick, "Anything is fine", onSkip)
}

/** Told once to someone who read before the library came: side stories and branches are one library now. */
@Composable
private fun LibraryNoteCard(onPick: () -> Unit, onDone: () -> Unit) {
    LibraryCard(
        "New: the library",
        "Side stories and branching stories are now one library, sorted by kind of story. " +
            "Pick the kinds you like and they come first. Nothing is hidden.",
        "Pick what you like", onPick, "Got it", onDone,
    )
}

/** A card under the library's label: a heading, a few lines, and two buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryCard(title: String, body: String, primary: String, onPrimary: () -> Unit, secondary: String, onSecondary: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(onClick = onPrimary, modifier = Modifier.heightIn(min = 48.dp)) { Text(primary) }
            SecondaryButton(onClick = onSecondary, modifier = Modifier.heightIn(min = 48.dp)) { Text(secondary) }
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
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    "comedy" to "Mix-ups, bad luck and things that go wrong.",
    "sci-fi" to "Robots, the near future and the people living with them.",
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
    Column(Modifier.fillMaxWidth()) {
        // The question and list scroll, fading out while there's more, so the buttons are on screen from the start (#1129).
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().scrollWithFade(rememberScrollState(), fade = 48.dp).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(GENRES_QUESTION, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(GENRES_HELP, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            GenreChecklist(genres, picked) { picked = it }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrimaryButton(onClick = { onDone(picked) }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Done") }
            SecondaryButton(onClick = { onDone(emptyList()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Anything is fine") }
        }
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

/**
 * A folded section's label, with an arrow: one tap shows its stories. A [detail] line under it says what's in
 * it while it's closed. TalkBack hears one heading button: "Read, 31. Rush Hour, …, collapsed" (#1088).
 */
@Composable
internal fun FoldRow(label: String, open: Boolean, detail: String? = null, onClick: () -> Unit) {
    Column(
        Modifier.padding(top = 8.dp).clip(WashiShape)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = if (open) "Expanded" else "Collapsed"
            }
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The label gives way, so large text that wraps it doesn't push the arrow off. Read as "Read, 31", not "READ dot 31".
            SectionLabel(
                label.replace(" · ", "\u00a0·\u00a0"),
                Modifier.weight(1f, fill = false).semantics { contentDescription = label.replace(" · ", ", ") },
            )
            Icon(
                if (open) WashiIcons.Up else WashiIcons.Down,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        if (detail != null) Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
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
    val grammar = MaterialTheme.colorScheme.secondary
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // A finished one in grey, not faded, so it still reads at 4.5:1 (#679).
        Text(entry.series.title, style = MaterialTheme.typography.titleMedium, color = if (done) muted else Color.Unspecified, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FirstLine(shownChapter, lines[shownChapter.chapter.story.id], MaterialTheme.typography.bodyMedium, color = if (done) muted else Color.Unspecified)
        Text(
            buildAnnotatedString {
                if (origin != null) append(heldDots("$origin · "))
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(whatsNew(status, next?.newTopic, grammar)) }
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
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(entry.series.title, style = MaterialTheme.typography.titleLarge)
        FirstLine(first, lines[first.chapter.story.id], MaterialTheme.typography.bodyMedium)
        Text(
            heldDots(if (entry.series.single) "Easy read" else "${entry.chapters.size} chapters · Easy read"),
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
            .then(if (scene == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.series.title, style = MaterialTheme.typography.titleLarge, color = muted)
            Text(wholeWords(heldDots(scene ?: waits ?: lockReason(first))), style = MaterialTheme.typography.labelMedium, color = muted)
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
 * A finished one is in grey with a faded progress bar: dimmed in colour, not faded as a
 * whole, so the text still reads at 4.5:1 (#679). A [dimmed] one, while ones with nothing new
 * lead, keeps its ink and only fades its bar, so it never looks locked (#1858).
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
    // A dimmed card is open, only not the one to read now: its words stay in ink, as grey text is how a lock reads
    // (#1858). Only its bar fades, and a finished story is grey.
    val grey = done
    val fade = dimmed || done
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
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            Modifier.padding(start = if (bar) 19.dp else 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val shownChapter = next ?: entry.chapters.first()
            // The story's cover at the card's top right, a 56 dp square at text size 1.0, beside the title and first
            // line; its space is kept before the art ships, so the card doesn't change when it does (#2187).
            CardArt(ChapterArt.cover(entry.series.id)) {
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
                FirstLine(shownChapter, lines[shownChapter.chapter.story.id], MaterialTheme.typography.bodyMedium, color = text)
            }
            if (!single) {
                val line = MaterialTheme.colorScheme.outlineVariant
                // Faded with the card: the line under it says the same in words.
                Row(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(6.dp).alpha(if (fade) 0.6f else 1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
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
                            next?.movedIn == true -> "${next.tag} was added"
                            next?.added == true -> "${next.tag} was just added"
                            folded > 0 -> startReason(PathStart(0, folded))!!
                            waiting.isNotEmpty() -> {
                                // What opens it: its lessons, else how many more words ("Chapter 2 opens when you've learned 4 more of its words").
                                val run = waiting
                                val after = StoryPath.opensAfter(run.map { it.gap }) { i ->
                                    // Each its own: a later chapter's lesson may be one the first brings in itself.
                                    run[i].missingTopics.map { (topic, taught) ->
                                        // "Arrival: Narita", or a one-chapter story's title.
                                        topicLabel(topic) to taught?.let { (s, c) -> chapterName(s, c) }
                                    }
                                } ?: "as you learn"
                                "${run.first().tag} opens $after"
                            }
                            else -> "${entry.readCount} of ${entry.chapters.size} ${if (entry.series.prologue) "warm-ups" else "chapters"} read"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The line above already says what it waits on.
                if (single || done || easy != null || next != null || waiting.isEmpty()) Text(
                    whatsNew(when {
                        // Rereading is how furigana fade, so a finished story still invites it.
                        done -> "Read again"
                        easy != null -> easy
                        next == null -> stillLocked(entry)
                        // What's new in it, as a one-chapter story says, so stories can be compared (#295).
                        !single -> "${next.tag} · ${newLabel(next)}"
                        else -> newLabel(next)
                    }, next?.newTopic, grammar = if (quiet) null else MaterialTheme.colorScheme.secondary),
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

/** A Read card's picture: a 56 dp square at its top right. */
internal val CARD_ART = 56.dp

/**
 * A Read card's [lines] with [art] at their top right at text size 1.0 (#2187, docs/art "The Read tab"); at large text
 * the lines alone, full width.
 */
@Composable
private fun CardArt(art: String, lines: @Composable () -> Unit) {
    if (!artShown()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { lines() }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { lines() }
        ArtTile(art, CARD_ART, CARD_ART)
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
    // Room to wrap, so large text or a narrow phone doesn't cut off "not finished yet".
    Text(wholeWords(heldDots(text)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
}

/**
 * How far along the main path you are: one segment per story, sized by its
 * chapters and filled as far as you've read it. Library stories aren't counted.
 */
@Composable
private fun PathProgress(path: List<SeriesEntry>, next: String?, offMain: Set<String>, reading: String?, done: String?) {
    val main = progressStories(path)
    if (main.isEmpty()) return
    val seal = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PathHeading(main.sumOf { it.readCount }, main.sumOf { it.chapters.size })
        Row(Modifier.fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (entry in main) {
                Box(Modifier.weight(entry.chapters.size.toFloat()).fillMaxHeight().clip(WashiShape).background(line)) {
                    Box(Modifier.fillMaxWidth(entry.readCount / entry.chapters.size.toFloat()).fillMaxHeight().background(seal))
                }
            }
        }
        Text(
            whereLine(main, nowIn(main, next, offMain, reading), SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold), done),
            style = MaterialTheme.typography.labelMedium,
            color = muted,
        )
    }
}

/** "Your path" and how many of its chapters you've read. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PathHeading(read: Int, chapters: Int) {
    // As PaceMeter does: large text puts the count under the label, rather than breaking the label (#1132).
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SectionLabel("Your path", Modifier.align(Alignment.CenterVertically).padding(end = 8.dp))
        Text(
            "$read of $chapters chapters",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

/**
 * The line under [PathProgress]'s bar, for the story of [stories] at [current] ([nowIn]), its title in
 * [title]. When all that's unread there was moved in after you'd passed it ([ChapterEntry.movedIn]),
 * it says a chapter was added, not that you're back in that story (#581). No "story 2 of 19": the
 * list drops the kana warm-ups and stories at your level as you go, so the total and the place both
 * moved after Ramen Night, which read as a mistake (#1293); the bar above shows where you are.
 * Just after the foundation is [done], it says that first: "N5 stories done · Now in The Letter" (#1533).
 */
internal fun whereLine(stories: List<SeriesEntry>, current: Int, title: SpanStyle, done: String? = null): AnnotatedString = buildAnnotatedString {
    if (done != null) append(heldDots("$done · "))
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
}

/**
 * Today's new words, only the count ([Pace.todayLine]): no bar filling towards the daily limit, as the limit is an
 * upper bound, not a target, and a bar part empty every day said the learner fell short (#1993, #1753).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaceMeter(pace: Pace, noWords: Boolean = false) {
    // Before any word, the line goes under the label: beside it, it ran into the label with no room between (#1863).
    if (noWords) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("New vocabulary")
        Text(NO_WORDS_METER, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    }
}

/** The meter's line before any word is met, with only warm-ups read (#1863). */
internal const val NO_WORDS_METER = "Words start with your first story"

/**
 * The nudge's title and line over a [Pace.backlog], [due] the cards the sitting takes, as every screen counts them
 * ([Pace.sittingCards], #1762). "Catch up" only when some reviews have waited more than a day
 * ([overdue]), as Home's card says (#325): today's alone isn't falling behind, and Home offers "keep reading"
 * beside them, so this does too (#1697).
 */
internal fun backlogNudge(due: Int, overdue: Boolean): Pair<String, String> {
    val reviews = if (due == 1) "1 review" else "$due reviews"
    return if (overdue) {
        "$reviews waiting" to "Catch up before adding more, so the words you've started don't slip. Easy reads help too."
    } else {
        "$reviews due today" to "Review them now, or keep reading and come back to them later today."
    }
}

/** [backlogNudge] over the cards a sitting started now takes, the count Home and the Review tab give (#1762). */
internal fun backlogNudge(pace: Pace, overdue: Boolean) = backlogNudge(pace.sittingCards, overdue)

/** The kana warm-ups' stop on the Read tab, in Home's words ([warmUpsDoneContent]), with its quieter way on (#1777). */
@Composable
internal fun WarmUpStopCard(stop: KanaDayStop, open: () -> Unit) {
    val pine = MaterialTheme.washi.pine
    val content = warmUpsDoneContent(stop.done, stop.kana, pine, open)
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(WashiShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(pine))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HeldLine("${content.tag} · ${content.title}") { shown, _ -> Text(shown, style = MaterialTheme.typography.titleMedium) }
            Text(content.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            stopWayOn(stop.done)?.let { label ->
                SecondaryButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
                    HeldLine(label) { shown, _ -> Text(shown) }
                }
            }
        }
    }
}

/** Why the list leads with stories that have nothing new: reviews piling up, or the day's [stop] (#1741). */
@Composable
private fun NudgeCard(pace: Pace, overdue: Boolean, stop: DayStop?, onReview: () -> Unit) {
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
                val (title, line) = backlogNudge(pace, overdue)
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PrimaryButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text("Review now") }
            } else {
                // Good for today's reason as Home gives it, then the finish page's words after it (#1741).
                stop?.title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                stop?.nudgeLine?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (pace.reviewsDue > 0) {
                    // Past the day's time, keeping on (#1412).
                    SecondaryButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) {
                        HeldLine(pace.keepReviewingLabel ?: "Review · ${pace.reviewsLabel}") { shown, _ -> Text(shown) }
                    }
                }
            }
        }
    }
}

/** An Easy reads card's title: the chapter's, or a one-chapter story's own, its one name everywhere (#1702). */
internal fun easyReadTitle(entry: ChapterEntry) = if (entry.series.single) entry.series.title else entry.chapter.story.title

/** An open chapter with nothing new to learn: its story, title and first line. */
@Composable
private fun NothingNewRow(entry: ChapterEntry, line: LinePreview?, follows: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // The chapter's own picture, not the story's cover, as the card names one chapter (#2187).
        CardArt(ChapterArt.chapter(entry.chapter)) {
            if (!entry.series.single) Tag(entry.series.title, MaterialTheme.colorScheme.primary)
            Text(easyReadTitle(entry), style = MaterialTheme.typography.titleLarge)
            follows?.let { StoryOrigin(it) }
            FirstLine(entry, line, MaterialTheme.typography.bodyMedium)
        }
        Text(
            "Easy read",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A chapter's first line, as a preview: as written, or in kana where the
 * reader would show furigana ([LinePreview.kana]), with romaji under it while
 * any hiragana is still to be practised, under every card alike (core
 * [ca.danielpower.jstudy.core.previewsShowRomaji], #1949).
 */
@Composable
internal fun FirstLine(entry: ChapterEntry, line: LinePreview?, style: TextStyle, color: Color = Color.Unspecified) {
    // Large text fits so little on a line that a second one saves the preview from ending mid-word.
    val text = line?.kana ?: Speech.firstLine(entry.chapter.story.first)
    // Said in Japanese by its reading, as the reader says its words, kanji or not; the romaji under it isn't said again.
    Text(
        if (largeText()) wholeWords(text) else text, style = style, fontFamily = Gothic, color = color, maxLines = if (largeText()) 2 else 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.japaneseSpeech(line?.said ?: text),
    )
    line?.romaji?.let { PreviewRomaji(it) }
}

/**
 * The romaji under a chapter's preview ([FirstLine]), on as many lines as the Japanese over it, so at large text it
 * doesn't end mid-word under a line that doesn't ("shimokitazawa da! tsuini ki…" under ついにきた！).
 */
@Composable
internal fun PreviewRomaji(romaji: String, modifier: Modifier = Modifier) {
    Text(
        romaji, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (largeText()) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = modifier.clearAndSetSemantics {},
    )
}

/** A small capitalised label over a card's title. */
@Composable
internal fun Tag(text: String, color: Color) {
    HeldLine(text.uppercase(), hold = ::heldDots) { shown, _ ->
        Text(
            shown,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = color,
        )
    }
}
