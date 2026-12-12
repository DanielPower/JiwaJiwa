package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.LibraryStory
import ca.danielpower.jstudy.core.NothingNewOption
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.doneChapters

// How the library's stories rank for a learner (#684, #707): Read's Library section, Home's pick and its "or" line.

/** A library story, not on the path. */
internal val SeriesEntry.library get() = series.kind == StoryKind.LIBRARY

/** Every chapter read. */
internal val SeriesEntry.finished get() = readCount == chapters.size

/** Part way through: not finished, with a chapter read or one left part way at [place]. For rank and "New"; not [SeriesEntry.started]. */
internal fun partWay(entry: SeriesEntry, place: ReaderPlace?) =
    entry.readCount < entry.chapters.size && (entry.readCount > 0 || holds(entry, place))

internal fun holds(entry: SeriesEntry, place: ReaderPlace?) = place != null && entry.chapters.any { it.story.id == place.storyId }

/** Whether the foundation is behind you: each of its chapters read, already at your level, or passed over ([SeriesEntry.done], #1294). */
internal fun pastFoundation(path: List<SeriesEntry>): Boolean =
    path.filter { it.series.kind == StoryKind.FOUNDATION }.let { f -> f.isNotEmpty() && f.all { e -> e.chapters.all(e::done) } }

/** The chapters of [path] behind you ([doneChapters]), by id: a library story whose `from` is among them isn't ahead of you. */
internal fun passedChapters(path: List<SeriesEntry>): Set<String> = doneChapters(path)

/** Whether [series]'s `from` is still ahead of you: not among the chapters you've [passed] ([passedChapters]). */
internal fun ahead(series: PathSeries, passed: Set<String>) = series.from?.let { it !in passed } == true

/**
 * [stories], library stories all, as [Library.rank] orders them for what you've [liked], with the chapters
 * you've [passed] ([passedChapters]). Read passes when each [opened] and the time [now], so one that just opened
 * comes near the top (#904); Home doesn't.
 */
internal fun libraryOrder(
    stories: List<SeriesEntry>, liked: Set<String>, past: Boolean, place: ReaderPlace?, passed: Set<String>,
    opened: Map<String, Long> = emptyMap(), now: Long? = null,
): List<SeriesEntry> {
    val byId = stories.associateBy { it.series.id }
    val ranked = Library.rank(stories.mapIndexed { i, e -> libraryStory(e, i, place, passed, opened[e.series.id]) }, liked, past, now)
    return ranked.map { byId.getValue(it.id) }
}

internal fun libraryStory(e: SeriesEntry, order: Int, place: ReaderPlace?, passed: Set<String>, openedAt: Long? = null): LibraryStory {
    val next = e.next
    return LibraryStory(
        id = e.series.id,
        genres = e.series.genres,
        earlyTier = e.series.earlyTier,
        setInFoundation = e.series.setInFoundation,
        started = partWay(e, place),
        finished = e.finished,
        nothingNew = next?.nothingNew == true,
        newWords = next?.gap?.words?.size ?: Int.MAX_VALUE,
        order = order,
        lastRead = if (holds(e, place) && !e.finished) Long.MAX_VALUE else e.chapters.maxOfOrNull { it.story.readAt ?: 0L } ?: 0L,
        openedAt = openedAt,
        ahead = ahead(e.series, passed),
    )
}

/**
 * The order Home tries [path]'s stories in ([Suggest.current]): the warm-ups and foundation as listed, then the
 * core, the default past the foundation, then the library as [Library.rank] puts it for what you've [liked] (#707).
 * A story waiting on the scene it carries on from ([SeriesEntry.waitsOnScene]) is left out. A library story you only looked into
 * (opened and left, no chapter read) comes last: Home names it on its "or" line instead (#952).
 */
internal fun suggestOrder(path: List<SeriesEntry>, liked: Set<String>, place: ReaderPlace?): List<Int> {
    val (library, spine) = path.indices.filter { !path[it].waitsOnScene }.partition { path[it].library }
    val (core, foundation) = spine.partition { path[it].series.kind == StoryKind.CORE }
    val at = path.withIndex().associate { it.value.series.id to it.index }
    val (looked, rest) = libraryOrder(library.map { path[it] }, liked, pastFoundation(path), place, passedChapters(path)).partition { lookedInto(it, place) }
    return foundation + core + (rest + looked).map { at.getValue(it.series.id) }
}

/** A library story opened and left at [place] without a chapter of it read: a look, not a start (#952). */
internal fun lookedInto(entry: SeriesEntry, place: ReaderPlace?) = entry.library && entry.readCount == 0 && holds(entry, place)

/**
 * Each open story's next chapter when it has nothing new to learn ([SeriesEntry.nothingNewNext]), best first
 * ([Library.nothingNew]): the story you're [reading], then those you've started, then the main line's in path
 * order, then the library's: the latest `from` you've reached first (#1828), then liked genres and the shortest
 * by [running] words. Stories waiting on their scene ([SeriesEntry.waitsOnScene]) are left out.
 */
internal fun rankNothingNew(path: List<SeriesEntry>, liked: Set<String>, reading: String?, running: (ChapterEntry) -> Int): List<ChapterEntry> {
    val passed = passedChapters(path)
    val at = path.flatMap { it.chapters }.withIndex().associate { it.value.chapter.story.id to it.index }
    val options = path.withIndex().filter { !it.value.waitsOnScene }.mapNotNull { (i, e) ->
        val c = e.nothingNewNext ?: return@mapNotNull null
        val from = e.series.from?.takeIf { it in passed }?.let { at[it] }
        c to NothingNewOption(c.chapter.story.id, e.series.id == reading, e.readCount > 0, e.library, e.series.genres, running(c), i, from)
    }
    val byId = options.associate { it.second.id to it.first }
    return Library.nothingNew(options.map { it.second }, liked).map { byId.getValue(it.id) }
}
