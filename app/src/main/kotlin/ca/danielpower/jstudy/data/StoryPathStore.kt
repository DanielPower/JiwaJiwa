package ca.danielpower.jstudy.data

import kotlin.concurrent.thread
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.core.GrammarFirst
import ca.danielpower.jstudy.core.GrammarFromLevel
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.KnownWords
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterOpening
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StudyAhead
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.GrammarReadings
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.AddedChapters
import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.LockTopic
import ca.danielpower.jstudy.core.sceneWaits
import ca.danielpower.jstudy.core.markCarriedCast
import ca.danielpower.jstudy.core.markSceneWaits
import ca.danielpower.jstudy.core.wordSources
import ca.danielpower.jstudy.core.commonSources
import ca.danielpower.jstudy.core.LockWord
import ca.danielpower.jstudy.core.taughtEarlier
import ca.danielpower.jstudy.core.toLearnFirst
import ca.danielpower.jstudy.core.followNotes
import ca.danielpower.jstudy.core.inOrder
import ca.danielpower.jstudy.core.lastResort
import ca.danielpower.jstudy.core.neverOpen

/** Words you've started, or suspended to leave alone, count as known while reading. */
internal fun known(statuses: Map<Long, WordStatus>): (Long) -> Boolean = { id ->
    statuses[id].let { StoryPath.started(it?.state, it?.suspended == true) }
}

/**
 * The story path, worked out from your progress: each story and chapter with what's left of it to learn,
 * the locks and where to pick up what they wait on, the grammar list, chapters added behind you, and the
 * stories a chapter opens. [Repository] owns one and hands its callers through unchanged (#664); it shares
 * the progress store, the catalog and the dictionary with it, and asks it for the rest of what you know.
 */
internal class StoryPathStore(
    private val store: ProgressStore,
    private val catalogOf: () -> StoryCatalog,
    private val needsOf: () -> Map<String, StepNeeds>,
    private val dictionaryOf: () -> Dictionary,
    /** A text file in the app's assets ([Repository.assetText]). */
    private val assetText: (String) -> String,
    private val clock: () -> StudyClock,
    private val readLevel: () -> Int,
    private val kanaKnown: () -> KanaKnown,
    private val kanaState: () -> KanaState,
    private val readerPlace: () -> ReaderPlace?,
    /** Whether a chapter's text has any of the kana ([Repository.hasKana]). */
    private val hasKana: (String, Collection<String>) -> Boolean,
    /** The readings finishing a chapter meets ([Repository.readingsIn]), saved for chapters read before they were kept. */
    private val readingsIn: (StoryRef) -> Set<MetReading>,
) {
    private val catalog: StoryCatalog get() = catalogOf()
    private val needs: Map<String, StepNeeds> get() = needsOf()
    private val dictionary: Dictionary get() = dictionaryOf()

    /** False until the first path of a process has saved the stories; a restore or reset sets it back ([savedPath]). */
    @Volatile var pathSynced = false

    /** Where each topic is first met, by topic id: the chapters that bring it in on their own story's walk, in path order. */
    private val introductions: Map<String, List<String>> by lazy { catalog.introductions(needs) }

    /** The topic each chapter brings in on its own story's walk, by chapter id. */
    private val introduces: Map<String, String> by lazy {
        introductions.flatMap { (topic, ids) -> ids.map { it to topic } }.toMap()
    }

    /**
     * For each topic, the open, unread chapters of [chapters] (in path order) whose only missing topic it is
     * ([StoryPath.lessonChapters]): reading one brings it in, lesson first.
     */
    private fun lessonChapters(chapters: List<ChapterEntry>): Map<String, List<ChapterEntry>> =
        StoryPath.lessonChapters(chapters.filter { !it.read && !it.warmUp && it.waitsFor == 0 }) { it.gap }

    /** The chapters that bring in [topic] on their own story's walk, in path order. */
    private fun introducing(topic: String, chapters: List<ChapterEntry>): List<ChapterEntry> {
        val ids = introductions[topic].orEmpty()
        return ids.mapNotNull { id -> chapters.firstOrNull { it.chapter.story.id == id } }
    }

    /** [introducing], from [byId]: each chapter by its id, the first in path order where a story lists another's ([firstById]). */
    private fun introducing(topic: String, byId: Map<String, ChapterEntry>): List<ChapterEntry> =
        introductions[topic].orEmpty().mapNotNull { byId[it] }

    /** [chapters] by id, each the first with it in path order, as [introducing] finds them; for every topic at once. */
    private fun firstById(chapters: List<ChapterEntry>): Map<String, ChapterEntry> =
        HashMap<String, ChapterEntry>(chapters.size * 2).apply { for (c in chapters) putIfAbsent(c.chapter.story.id, c) }

    // The saved chapters and the path, kept while [onePath] runs on this thread.
    class PathOnce {
        var saved: Map<String, StoryRow>? = null
        var path: List<SeriesEntry>? = null
        var gateCount: Int? = null
        var cards: WordCards? = null
        var plans: MutableMap<Triple<StudySettings, Long, StudyAhead>, Repository.Plan>? = null
    }
    private val pathOnce = ThreadLocal<PathOnce>()

    /** What [onePath] keeps on this thread, or null outside it: Repository keeps its review queue there too. */
    fun once(): PathOnce? = pathOnce.get()

    /**
     * [block], with the story path worked out at most once however often it's asked for: for a screen
     * that asks several things of it. Only for reading, as anything [block] saves won't show in the path.
     */
    fun <T> onePath(block: () -> T): T {
        if (pathOnce.get() != null) return block()
        pathOnce.set(PathOnce())
        try {
            return block()
        } finally {
            pathOnce.remove()
        }
    }

    /** Saves the chapters and grammar pages on first use, so they can be opened like any story. */
    fun savedPath(): Map<String, StoryRow> {
        val once: PathOnce? = pathOnce.get()
        once?.saved?.let { return it }
        if (!pathSynced) store.writing {
            if (pathSynced) return@writing
            val stories = catalog.chapters.map { it.second.story } + catalog.grammar.map { it.page }
            store.syncPathStories(stories.associate { it.id to it.title })
            store.backfillReadings(readingsIn)
            val respread = clock().let { c -> store.respreadLevelFill(c.dayOf(System.currentTimeMillis()), c::startOf) { dictionary.freqRanks() } }
            // Cards read and queues worked out before the spread moved them would be from before it.
            if (respread) once?.apply { cards = null; plans = null }
            pathSynced = true
        }
        return store.pathRows().also { once?.saved = it }
    }

    /**
     * Every word's recognition card ([ProgressStore.wordCards]), read once while [onePath] runs: Home, the
     * path's start and its gaps each want them, and reading them was a large part of a long-time learner's
     * cold start (#980). Only for reading, as [onePath] is.
     */
    fun wordCards(): WordCards {
        val once = pathOnce.get() ?: return store.wordCards()
        return once.cards ?: store.wordCards().also { once.cards = it }
    }

    /** What you know, for working out what's left of a step to learn ([gap]) and whether a library story opens ([readsInOrder]). */
    private inner class Learner {
        private val statuses = wordCards().statuses
        private val isKnown = KnownWords(known(statuses))
        private val grammar = seenGrammar()
        private val gateOpen = grammarGateOpen(catalog.grammar, grammar) { countGate(statuses) }

        /** What's left of a step to learn: words you haven't started, and grammar you haven't seen. */
        fun gap(needs: StepNeeds): StepGap = StoryPath.gap(needs, isKnown, grammar, catalog, gateOpen)

        /** Whether [steps] read in order each open as you reach them ([StoryPath.readsInOrder]). */
        fun readsInOrder(steps: List<StepNeeds>): Boolean = StoryPath.readsInOrder(steps, isKnown, grammar, catalog, gateOpen)
    }

    /** The most common N5 words, by id: read only once the count of them is wanted. */
    private val commonWords: LongArray by lazy {
        parseCommonWords(assetText("stories/common.json"))
    }

    private val commonSet: Set<Long> by lazy { commonWords.toHashSet() }

    private fun countGate(statuses: Map<Long, WordStatus>): Int =
        startedCommon(commonWords, statuses).also { pathOnce.get()?.gateCount = it }

    /**
     * Every story that comes with the app, in order, with each chapter and what you haven't learned of it.
     * The kana warm-ups are only for someone who read neither kana at the start, and are always open:
     * their words aren't learned, so they have none to learn. Those you haven't read leave once you've
     * moved past them ([KanaState.warmUpShown]); see [warmUpsAside] for those a learner skipped.
     */
    fun storyPath(): List<SeriesEntry> {
        val once: PathOnce? = pathOnce.get()
        once?.path?.let { return it }
        // In onePath, so the gate's count is shared between the gaps and the lock copy.
        return onePath { path(aside = false) }.also { once?.path = it }
    }

    /**
     * The kana warm-ups, for someone who read neither kana at the start and skipped ahead into the stories
     * with some unread whose rows they haven't practised (#224): those, with any read, or null when there
     * are none. They're off [storyPath], so they aren't unread progress and Home doesn't suggest them; Read
     * lists them below the stories.
     */
    fun warmUpsAside(): SeriesEntry? =
        onePath { path(aside = true) }.firstOrNull { it.series.prologue }?.takeIf { e -> e.chapters.any { !it.read } }

    /** The path, with the warm-ups a learner skipped ([KanaState.warmUpAside]) in place of the rest, when [aside]. */
    private fun path(aside: Boolean): List<SeriesEntry> {
        val saved = savedPath()
        val learner = Learner()
        val seen = seenGrammar()
        val warmUps = kanaKnown() == KanaKnown.NONE
        val kana = if (warmUps) kanaState() else null
        val mainRead = catalog.chapters.any { (s, c) -> !s.prologue && saved[c.story.id]?.readAt != null }
        val listed = catalog.series.filter { !it.prologue || warmUps }
        val start = pathStart(listed)
        // A chapter you've opened stays open: the one you left part way, and those whose lesson you've read.
        val placed = readerPlace()?.storyId
        val lessonRead = grammarFirst().values.toHashSet()
        val entries = listed.mapIndexed { i, series ->
            val gaps = series.chapters.map { c ->
                val n = needs.getValue(c.story.id)
                if (series.prologue) StepGap(emptyList(), emptyList(), n.allowance) else learner.gap(n)
            }
            fun read(c: Chapter) = saved[c.story.id]?.readAt != null
            fun leftHere(c: Chapter) = saved[c.story.id]?.let { it.id == placed } == true
            val opened = series.chapters.map { c -> ChapterOpening.opened(read(c), leftHere(c), c.story.id in lessonRead) }
            val unread = series.chapters.indices.filter { !read(series.chapters[it]) }
            val storyOpen = ChapterOpening.storyOpen(series.kind, opened, unread.map { gaps[it] }) {
                learner.readsInOrder(unread.map { needs.getValue(series.chapters[it].story.id) })
            }
            SeriesEntry(series, series.chapters.mapIndexedNotNull { j, c ->
                val story = saved[c.story.id] ?: return@mapIndexedNotNull null
                val read = story.readAt != null
                val keep = if (aside) kana?.warmUpAside(c.number, read, mainRead) == true || read else kana?.warmUpShown(c.number, read, mainRead) == true
                if (series.prologue && !keep) return@mapIndexedNotNull null
                val left = gaps[j]
                val opening = ChapterOpening.of(read, leftHere(c), c.story.id in lessonRead, left, storyOpen, series.prologue)
                val kept = opening.keptOpen
                // A word topic it names, or else the one topic it's missing, whose lesson comes before it.
                val lesson = if (kept) left.keptOpenLesson(introduces[c.story.id]) else left.lesson
                val topic = catalog.topic(c.topic)?.takeIf { !seen.containsAll(it.points) } ?: lesson?.let(catalog::topic)
                val movedIn = !read && catalog.movedPast(series, c) { saved[it]?.readAt }
                ChapterEntry(series, c, story, left, topic, atLevel = start.before(i, j), movedIn = movedIn, keptOpen = kept, opened = opening.opened)
            })
        }.filter { !it.series.prologue || it.chapters.isNotEmpty() }
        val added = addedChapters(entries)
        val behind = addedBehind(entries)
        val passedOver = passedOver(entries)
        // A story's chapters come in order (#800): each waits for the first unread one before it, so only that
        // one can open, and a lesson is only ever pointed to at a chapter its story would offer.
        val ordered = entries.map { s ->
            s.copy(chapters = inOrder(s.chapters.map { c ->
                val kept = if (c.story.pathId in passedOver) c.copy(keptDone = true) else c
                val marked = if (c.story.pathId in behind) kept.copy(addedBehind = true) else kept
                added[c.story.pathId]?.let { marked.copy(added = true, continues = it) } ?: marked
            }))
        }
        val common by lazy { gateCount() }
        // A story whose first unread chapter nothing you can reach would open isn't stuck for good: it opens, lessons first.
        // Kept open by a lesson read before it doesn't count, so one opened this way stays so through its lessons.
        fun firstUnread(s: SeriesEntry) = s.chapters.filter { !it.read && (!it.atLevel || it.added) && !it.passed }
        val stuck = neverOpen(
            ordered.filter { !it.series.prologue }.map(::firstUnread),
            { it.gap }, { it.gap.ready || it.keptOpen && it.chapter.story.id !in lessonRead }, commonSet, common,
        ).toMutableSet()
        // Home never offers a scene that waits on its chapter, which neverOpen reads: with nothing else open, the first
        // story Home could offer that may wait (as its Waiting card would have named) opens too.
        val scenes = sceneWaits(ordered)
        lastResort(
            ordered.filter { !it.series.prologue && it.series.id !in scenes }.mapNotNull { firstUnread(it).firstOrNull() },
            { it.gap.ready || it.keptOpen || it in stuck },
            // keptOpen, not SeriesEntry.started, but they agree wherever this asks: a chapter kept open only because its
            // library story reads whole by its words (#706) means every unread chapter fits in order, gated topics
            // included, so the story's first unread chapter is open and lastResort never gets here (pinned by
            // StartedStoryTest).
            { c -> c.series.kind == StoryKind.FOUNDATION || c.series.kind == StoryKind.CORE || ordered.any { s -> s.series.id == c.series.id && s.chapters.any { it.read || it.keptOpen } } },
        )?.let(stuck::add)
        val opened = if (stuck.isEmpty()) ordered else ordered.map { s ->
            s.copy(chapters = s.chapters.map { c ->
                if (c !in stuck) c else {
                    val first = c.newTopic ?: c.gap.keptOpenLesson(introduces[c.story.pathId])?.let(catalog::topic)
                    val more = c.gap.topics.filter { it !in c.gap.gated && it != first?.id }.mapNotNull(catalog::topic)
                    c.copy(unstuck = true, newTopic = first, moreLessons = more)
                }
            })
        }
        val bringing = lessonChapters(opened.flatMap { it.chapters })
        val path = opened.map { s ->
            s.copy(chapters = s.chapters.map { c ->
                val missing = lockingTopics(c).map { t -> t to bringing[t.id]?.firstOrNull()?.let { it.series to it.chapter } }
                if (missing.isNotEmpty()) c.copy(missingTopics = missing, common = if (c.gap.gated.isEmpty()) 0 else common) else c
            })
        }
        // Marked once here, for both lists (aside or not), so no caller works sceneWaits out again. Nothing it reads
        // (read, at your level, opened) changes after ordered, so its set is the final path's.
        return markCarriedCast(markSceneWaits(path, scenes))
    }

    /**
     * The topics that lock [entry] ([StepGap.locking]): only grammar it can't bring in itself, as a topic
     * it brings in comes as its lesson. Gated ones first, as they're what holds it longest; only those
     * when the rest would leave it open, so nothing points to a lesson that wouldn't help.
     */
    private fun lockingTopics(entry: ChapterEntry): List<GrammarTopic> {
        val gap = entry.gap
        val ungated = gap.copy(topics = gap.topics - gap.gated.toSet(), gated = emptyList())
        val ids = if (gap.gated.isNotEmpty() && !ungated.grammarLocked) gap.gated else gap.locking(introduces[entry.chapter.story.id]).sortedBy { it !in gap.gated }
        return ids.mapNotNull(catalog::topic)
    }

    /**
     * How many of the most common N5 words you've started, for a gated chapter's lock: gated grammar
     * opens at [StoryPath.GATE] ([startedCommon]). The path has already counted them when it asks.
     */
    private fun gateCount(): Int = pathOnce.get()?.gateCount ?: countGate(wordCards().statuses)

    /** How many words the most common list holds, for the lock sheet. */
    private fun commonTotal(): Int = commonWords.size

    /** Where you met each grammar topic, by topic id: the chapter its lesson came before ([GrammarFirst]). */
    fun grammarFirst(): Map<String, String> = GrammarFirst.parse(store.getValue(SavedKeys.GRAMMAR_FIRST))

    /**
     * The chapters the stories added behind where you'd read to that haven't been pointed out yet
     * ([AddedChapters]), by path id, keeping the record ([SavedKeys.CHAPTERS_LISTED]) up to date: it's written
     * only when the stories gain a chapter, so it costs one stored value most of the time. Each maps to
     * [ChapterEntry.continues]: a story you'd finished that gained chapters has only its first open one.
     */
    private fun addedChapters(path: List<SeriesEntry>): Map<String, Int> =
        addedChapters(path, locked = false) ?: store.writing { addedChapters(path, locked = true)!! }

    /**
     * The chapters, by path id, added behind where you'd read to ([AddedChapters.behind]): not on the record of
     * chapters you'd passed ([SavedKeys.CHAPTERS_LISTED]), or pointed out as added ([SavedKeys.CHAPTERS_PASSED]). Unlike
     * [addedChapters], it counts locked ones and keeps those pointed out, as none of them holds its story up.
     */
    private fun addedBehind(path: List<SeriesEntry>): Set<String> {
        val listed = store.getValue(SavedKeys.CHAPTERS_LISTED)?.split(',')?.toHashSet().orEmpty()
        val passed = store.getValue(SavedKeys.CHAPTERS_PASSED)?.split(',')?.toHashSet().orEmpty()
        return path.filter { !it.series.prologue }
            .flatMap { s -> AddedChapters.behind(s.chapters) { it.read } }
            .map { it.story.pathId }
            .filter { it !in listed || it in passed }
            .toHashSet()
    }

    /**
     * The chapters, by path id, counted done because Home passes their story over ([SeriesEntry.passedOver]), now or
     * once ([SavedKeys.CHAPTERS_PASSED_OVER]): kept, so a reset word that gives one something to learn again never
     * locks what it opened (#1294). Read ones drop out, as they're done anyway.
     */
    private fun passedOver(path: List<SeriesEntry>): Set<String> {
        fun saved() = store.getValue(SavedKeys.CHAPTERS_PASSED_OVER)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
        val now = path.filter { !it.series.prologue && it.passedOver }.flatMap { s -> s.chapters.filter { !it.read && !it.atLevel } }.map { it.story.pathId }
        val read = path.flatMap { it.chapters }.filter { it.read }.mapTo(HashSet()) { it.story.pathId }
        val kept = saved()
        if (kept.containsAll(now)) return kept - read
        return store.writing {
            val all = (saved() + now - read).sorted()
            store.setValues(mapOf(SavedKeys.CHAPTERS_PASSED_OVER to all.joinToString(",")))
            all.toSet()
        }
    }

    /** [addedChapters], or null when the record needs writing and the writer lock isn't held ([locked]), so a path that writes nothing never waits for a write. */
    private fun addedChapters(path: List<SeriesEntry>, locked: Boolean): Map<String, Int>? {
        val chapters = path.filter { !it.series.prologue }.map { it.chapters }
        // A chapter of one story listed in another (alexs-coffee/… in The Share House) is often skipped on purpose.
        fun own(c: ChapterEntry) = c.story.pathId.startsWith(c.series.id + "/")
        val behind = chapters.flatMap { c -> AddedChapters.behind(c) { it.read } }.filter(::own)
        val listed = store.getValue(SavedKeys.CHAPTERS_LISTED)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
        val appended = chapters.map { c -> AddedChapters.appended(c.filter(::own), { it.story.pathId }, { it.read }, listed) }.filter { it.isNotEmpty() }
        val opens = { c: ChapterEntry -> c.ready && !c.atLevel }
        // A story you'd finished carrying on is worth telling you about even when you know every word: an easy read (#430).
        val result = AddedChapters.of(
            chapters.flatten().map { it.story.pathId },
            behind.map { it.story.pathId }.toSet(),
            (behind.filter(opens) + appended.flatten().filter { it.ready }).map { it.story.pathId }.toSet(),
            listed,
            appended.flatten().map { it.story.pathId }.toSet(),
        )
        if (result.listed != listed) {
            if (!locked) return null
            store.setValues(mapOf(SavedKeys.CHAPTERS_LISTED to result.listed.sorted().joinToString(",")))
        }
        val continues = appended.mapNotNull { a -> a.firstOrNull { it.ready }?.let { it.story.pathId to a.size } }.toMap()
        return result.added.filter { id -> appended.none { a -> a.any { it.story.pathId == id } } }.associateWith { 0 } + continues
    }

    /**
     * [chapters], added behind you, have been pointed out on Home or the Read tab, so they won't be again;
     * for a story that carries on, all its chapters, so the rest of the new ones aren't pointed out one by one.
     */
    fun surfaceAdded(chapters: Collection<ChapterEntry>) {
        store.writing {
            if (chapters.isEmpty()) return
            val listed = store.getValue(SavedKeys.CHAPTERS_LISTED)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
            val ids = chapters.flatMap { c -> if (c.continues > 0) c.series.chapters.map { it.story.id } else listOf(c.story.pathId) }
            val passed = store.getValue(SavedKeys.CHAPTERS_PASSED)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
            val behind = chapters.filter { it.addedBehind }.map { it.story.pathId }
            store.setValues(
                mapOf(SavedKeys.CHAPTERS_LISTED to AddedChapters.surfaced(listed, ids).sorted().joinToString(",")) +
                    (if (behind.isEmpty()) emptyMap() else mapOf(SavedKeys.CHAPTERS_PASSED to (passed + behind).sorted().joinToString(","))),
            )
        }
    }

    fun isWarmUp(story: StoryRef): Boolean = catalog.chapter(story.pathId)?.first?.prologue == true

    /**
     * The first chapter with something new to you: see [StoryPath.start].
     * Only what you knew before reading counts (words from your level, an
     * import or marked known, your level's grammar and the kana you read at
     * setup), so the start stays put as you read.
     */
    private fun pathStart(series: List<PathSeries>): PathStart {
        val known = wordCards().started.filter { it.source != StartSource.STORY }.map { it.wordId }.toSet()
        val level = readLevel()
        val met = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
        // The kana you read at setup, not those practised since, so practising doesn't move the start either.
        val unread = KanaState(kanaKnown(), emptyMap()).toLearn
        return StoryPath.start(
            series.map { s -> s.chapters.map { needs.getValue(it.story.id) } },
            { it in known },
            met,
            newKana = { s, c -> unread.isNotEmpty() && hasKana(series[s].chapters[c].story.id, unread) },
            library = { series[it].kind == StoryKind.LIBRARY },
        )
    }

    /** The story a saved chapter belongs to, and the chapter. */
    fun chapterEntry(story: StoryRef): ChapterEntry? =
        storyPath().flatMap { it.chapters }.firstOrNull { it.chapter.story.id == story.pathId }
            ?: if (isWarmUp(story)) warmUpsAside()?.chapters?.firstOrNull { it.chapter.story.id == story.pathId } else null

    /** How many words in a chapter you haven't learned yet, and its new grammar, or null off the path. */
    fun stepToLearn(story: StoryRef): StepToLearn? {
        val entry = chapterEntry(story) ?: return null
        return StepToLearn(entry.gap.newWords, entry.newTopic)
    }

    /**
     * The lessons still to read before [story], in order: an open chapter's one, or every one an [ChapterEntry.unstuck]
     * chapter takes. None for a chapter kept open, which takes one lesson and reads the rest unmet (#534).
     */
    fun lessonsBefore(story: StoryRef): List<GrammarTopic> {
        val entry = chapterEntry(story) ?: return emptyList()
        return if (entry.unstuck || entry.gap.ready) entry.lessons else emptyList()
    }

    /** Why [chapterId] is locked: what it's missing, and where to pick that up. */
    fun lockInfo(chapterId: String): LockInfo? {
        val path = storyPath()
        val chapters = path.flatMap { it.chapters }
        val entry = chapters.firstOrNull { it.chapter.story.id == chapterId } ?: return null
        val missing = entry.gap.words.mapNotNull { it.wordId }.toSet()
        // Grammar it can't bring in itself, each with the nearest open chapter that would bring it in, as its row has
        // it, else the story that brings it in later.
        val grammar = entry.missingTopics.map { (topic, bringing) ->
            val gated = topic.id in entry.gap.gated
            val open = bringing?.takeUnless { gated }?.let { (_, c) -> chapters.firstOrNull { it.chapter.story.id == c.story.id } }
            // Never its own story: its later chapters wait for this one.
            val later = introducing(topic.id, chapters).firstOrNull { it !== entry && it.series.id != entry.series.id }?.series?.title
            LockTopic(topic, gated, open, later, open?.let(chapters::indexOf) ?: 0)
        }
        // The same ranking Home goes by while the story on your path waits on words (#1428).
        val sources = wordSources(entry, path)
        val story = path.first { s -> s.chapters.any { it === entry } }.chapters
        val earlier = taughtEarlier(entry, story)
        val found = dictionary.words(missing)
        return LockInfo(
            entry = entry,
            words = toLearnFirst(entry.gap.words, earlier).mapNotNull { w ->
                w.wordId?.let { found[it] }?.let { word ->
                    val title = Headword.shown(w.lemma, word.display)
                    LockWord(word.id, title, word.kana.takeUnless { Kana.isKana(title) }, word.briefGloss())
                }
            },
            grammar = grammar,
            sources = sources,
            earlier = earlier,
            commonOf = if (entry.gap.gated.isEmpty()) null else entry.common to commonTotal(),
            own = introduces[entry.chapter.story.id]?.takeIf { it in entry.gap.topics }?.let(catalog::topic),
            commonSources = if (entry.gap.gated.isEmpty()) emptyList() else commonSources(entry, chapters, commonWords.toHashSet()),
            first = story.firstOrNull { it.chapter.number == entry.waitsFor }.takeIf { entry.waitsFor != 0 },
        )
    }

    /**
     * Every grammar topic, the ones you've met first by the day you learned them, newest first (#956; a day's topics and
     * those with no day, from a level's fill or before days were kept, in reverse catalog order, undated last), then the
     * ones you haven't, in the order they come.
     */
    fun grammarRows(): List<GrammarRow> {
        val saved = savedPath()
        val seen = seenGrammar()
        val chapters = storyPath().flatMap { it.chapters }
        // Where an unmet topic's lesson opens: the first open chapter that brings it in, as the lock sheets and Next have it.
        val bringing = lessonChapters(chapters)
        val byId = firstById(chapters)
        val days = grammarDays()
        val first = grammarFirst()
        val level = readLevel()
        val filled = store.getValue(SavedKeys.LEVEL_TOPICS)?.split(',').orEmpty().toSet()
        val rows = catalog.grammar.mapNotNull { topic ->
            val page = saved[topic.page.id] ?: return@mapNotNull null
            val introducing = introducing(topic.id, byId)
            if (!seen.containsAll(topic.points)) {
                val taughtIn = introducing.firstOrNull { it.read } ?: introducing.firstOrNull()
                return@mapNotNull GrammarRow(topic, false, taughtIn, page.id, opensIn = bringing[topic.id]?.firstOrNull())
            }
            val fromLevel = GrammarFromLevel.line(level, topic.id, topic.points, topic.id in days, filled)
            // Only a chapter you've read: where its lesson came before ([GrammarFirst]), else one that brings it in (#1186).
            val taughtIn = if (fromLevel != null) null
            else byId[first[topic.id]]?.takeIf { it.read } ?: introducing.firstOrNull { it.read }
            GrammarRow(topic, true, taughtIn, page.id, fromLevel = fromLevel)
        }
        val (met, unmet) = rows.partition { it.seen }
        return met.reversed().sortedByDescending { days[it.topic.id] ?: Long.MIN_VALUE } + unmet
    }

    /** The saved story holding [topic]'s page. */
    fun grammarPageId(topic: GrammarTopic): Long? = savedPath()[topic.page.id]?.id

    /**
     * Grammar points you knew before reading, whose lessons are skipped: your
     * level's ([ReadLevel.knowsGrammar]), and those seen with no day learned,
     * which a level's fill left, so lowering the level later doesn't bring
     * them back as new.
     */
    fun grammarKnewBefore(): Set<String> {
        val level = readLevel()
        val seen = seenGrammar()
        val days = grammarDays()
        return catalog.grammar.filter { t ->
            ReadLevel.knowsGrammar(level, t.points) || (t.id !in days && seen.containsAll(t.points))
        }.flatMap { it.points }.toSet()
    }

    /** How many chapters using 時 or 中 you've finished in each grammar point since its lesson ([GrammarReadings.readIn], #1240). */
    fun grammarReads(): Map<String, Int> =
        store.getValue(SavedKeys.GRAMMAR_READS)?.split(',').orEmpty().mapNotNull { entry ->
            val (id, n) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            n.toIntOrNull()?.let { id to it }
        }.toMap()

    /** The grammar points whose 時 and 中 you've met in enough chapters to read bare ([GrammarReadings.readEnough]). */
    fun grammarReadEnough(): Set<String> = GrammarReadings.readEnough(grammarReads())

    /**
     * A chapter finished for the first time counts once for each point of [points] it uses 時 or 中 in
     * that you've learned: counting starts at the lesson, and reading it again doesn't count.
     */
    fun readGrammar(points: Set<String>) {
        val learned = points.intersect(seenGrammar())
        if (learned.isEmpty()) return
        val reads = grammarReads().toMutableMap()
        for (p in learned) reads[p] = (reads[p] ?: 0) + 1
        store.setValues(mapOf(SavedKeys.GRAMMAR_READS to reads.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }))
    }

    /** Grammar points you've been taught, or said you knew: each topic whole, with any point added to it since (#2118). */
    fun seenGrammar(): Set<String> =
        catalog.wholeTopics(store.getValue(SavedKeys.GRAMMAR_SEEN)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty())

    /**
     * Marks [topic]'s points seen, and the study day it was learned, unless it already has one. Its
     * lesson came before chapter [before] (a saved story id), where it's met ([GrammarFirst]).
     */
    fun learnGrammar(topic: GrammarTopic, now: Long, before: Long) {
        store.writing {
            val days = grammarDays().toMutableMap()
            days.putIfAbsent(topic.id, clock().dayOf(now))
            val chapter = store.row(before)?.pathId
            store.setValues(
                listOfNotNull(
                    SavedKeys.GRAMMAR_SEEN to (seenGrammar() + topic.points).sorted().joinToString(","),
                    SavedKeys.GRAMMAR_DAYS to days.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" },
                    chapter?.let { SavedKeys.GRAMMAR_FIRST to GrammarFirst.format(grammarFirst() + (topic.id to it)) },
                ).toMap(),
            )
        }
    }

    /**
     * The study day each grammar topic was learned, by topic id. Topics
     * learned before the app kept these have none.
     */
    fun grammarDays(): Map<String, Long> =
        store.getValue(SavedKeys.GRAMMAR_DAYS)?.split(',').orEmpty().mapNotNull { entry ->
            val (id, day) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            day.toLongOrNull()?.let { id to it }
        }.toMap()

    /** What each open main-line story in [path] says it follows, by story id, while that's unread ([followNotes]). */
    fun follows(path: List<SeriesEntry>): Map<String, String> = catalog.followNotes(path)

    /** Each story in [path] waiting on its scene ([SeriesEntry.waitsOnScene]), by id, with the chapter it waits on: "Opens after New Housemate 1 · First day". */
    fun sceneWaitNotes(path: List<SeriesEntry>): Map<String, String> =
        path.filter { it.waitsOnScene }.associate { e ->
            e.series.id to (e.sceneWait?.let(catalog::branchesFrom)?.let { "Opens after $it" } ?: "Opens later on your path")
        }

    /**
     * What a finished [series] did for this learner, for its end page (#1322): its chapters, the lessons first opened
     * in them (from [grammarFirst], so a learner who knew a topic already isn't told they learned it), and for a warm-up
     * its kana, only for a learner who didn't read them already ([kanaKnown]).
     */
    fun totals(series: PathSeries, newKana: Boolean): StoryTotals {
        val ids = series.chapters.mapTo(HashSet()) { it.story.id }
        if (series.prologue) return StoryTotals(ids.size, 0, if (newKana) series.chapters.sumOf { KanaCourse.warmUpSet(it.number)?.kana?.size ?: 0 } else 0)
        return totalsOf(ids, ids.size)
    }

    /** What the foundation did for this learner (#1486), as [totals] counts a story's: its chapters read, and the words and lessons they brought. */
    fun foundationTotals(path: List<SeriesEntry>): StoryTotals {
        val foundation = path.filter { it.series.kind == StoryKind.FOUNDATION }.flatMap { it.chapters }
        return totalsOf(foundation.mapTo(HashSet()) { it.chapter.story.id }, foundation.count { it.read })
    }

    /** [chapters] chapters' totals, over the chapters [ids], from the learner's own record. */
    private fun totalsOf(ids: Set<String>, chapters: Int): StoryTotals {
        // Words it started: the learner's story-started words that its chapters use and none they'd read before its first did.
        val startedByStory = wordCards().started.filter { it.source == StartSource.STORY }.mapTo(HashSet()) { it.wordId }
        // A warm-up starts no words (#1553), so one it used is still new in the story that starts it.
        fun wordsOf(id: String) = if (catalog.chapter(id)?.first?.prologue == true) emptyList() else needs[id]?.words.orEmpty().mapNotNull { it.wordId }
        val readAt = savedPath().values.mapNotNull { r -> r.readAt?.let { r.pathId to it } }.toMap()
        val earlier = StoryTotals.readBefore(readAt, ids, ::wordsOf)
        return StoryTotals(chapters, grammarFirst().values.count { it in ids }, words = StoryTotals.wordsStarted(ids.flatMap(::wordsOf), earlier, startedByStory))
    }

    /** Whether [series] is off the main line ([StoryCatalog.isBranch]). */
    fun isBranch(series: PathSeries) = catalog.isBranch(series)

    /** The new stories finishing [chapter] opened ([StoryCatalog.branchesAt]): open, none of them read yet, main stories first. */
    fun branchesOpenedBy(chapter: ChapterEntry): List<SeriesEntry> {
        val path = storyPath()
        val read = path.flatMap { it.chapters }.filter { it.read }.mapTo(HashSet()) { it.chapter.story.id }
        if (chapter.chapter.story.id !in read) return emptyList()
        val ids = catalog.branchesAt(chapter.chapter.story.id, read).mapTo(HashSet()) { it.id }
        return path.filter { it.series.id in ids && it.next != null && it.readCount == 0 }.sortedBy { isBranch(it.series) }
    }

    /** Of the [open] branches, the one Home names under the [card] story today ([BranchMention]), keeping the record of it. */
    fun mentionBranch(open: List<SeriesEntry>, card: String, today: Long): SeriesEntry? {
        // Worked out again as the writer only when the record changes, so most Homes don't wait for a write.
        fun mention(locked: Boolean): Pair<SeriesEntry?, Boolean> {
            val record = BranchMention.Record.parse(store.getValue(SavedKeys.BRANCH_MENTION))
            val result = BranchMention.of(open.map { it.series.id }, card, today, record)
            val changed = result.record != null && result.record != record
            if (changed && !locked) return null to false
            if (changed) store.setValues(mapOf(SavedKeys.BRANCH_MENTION to result.record!!.format()))
            return open.firstOrNull { it.series.id == result.shown } to true
        }
        val (shown, done) = mention(locked = false)
        return if (done) shown else store.writing { mention(locked = true).first }
    }

    /**
     * When each library story's first chapter opened for you, by story id (#904), noting any open now that
     * isn't on the record yet as opened at [now]. The first time there's no record, everything already open is
     * noted as opened long ago (0), so an update or a fresh setup doesn't call the whole library new. One whose
     * `from` is still [ahead] isn't noted until you reach it, so its days of "New" start there (#1109).
     */
    fun libraryOpened(path: List<SeriesEntry>, now: Long): Map<String, Long> {
        fun read(value: String?) = value.orEmpty().split(',').mapNotNull { p ->
            val (id, at) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            at.toLongOrNull()?.let { id to it }
        }.toMap()
        val passed = passedChapters(path)
        val open = path.filter { it.library && it.shown && !it.atLevel && !it.waitsOnScene && !ahead(it.series, passed) }.map { it.series.id }
        val saved = store.getValue(SavedKeys.LIBRARY_OPENED)
        val known = read(saved)
        if (saved != null && open.all { it in known }) return known
        return store.writing {
            val value = store.getValue(SavedKeys.LIBRARY_OPENED)
            val had = read(value)
            val all = had + open.filter { it !in had }.associateWith { if (value == null) 0L else now }
            store.setValues(mapOf(SavedKeys.LIBRARY_OPENED to all.entries.joinToString(",") { "${it.key}:${it.value}" }))
            all
        }
    }

    /** Whether [series] is at the library's door: written for the library, past the early tier. The first to open asks what you like (#684). */
    fun atLibraryDoor(series: PathSeries) = series.kind == StoryKind.LIBRARY && !series.earlyTier && !series.setInFoundation

    /**
     * The reading levels at which a learner fresh from setup, with both kana, finds the library's door
     * open: a story [atLibraryDoor] open and not all at their level, as Read would show it. Setup asks
     * them what they like to read; anyone else is asked at the door (#684). Worked out as [path] would
     * after the level's fill, from the dictionary's levels, so it waits for its copy: setup asks it in the background.
     */
    fun libraryLevels(): Set<Int> {
        val levels = dictionary.levels()
        val listed = catalog.series.filter { !it.prologue }
        val steps = listed.map { s -> s.chapters.map { needs.getValue(it.story.id) } }
        return (5 downTo 1).filterTo(HashSet()) { level ->
            val words = ReadLevel.covered(level, levels)
            val known = { id: Long -> id in words }
            val met = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
            val gateOpen = grammarGateOpen(catalog.grammar, met) { commonWords.count { it in words } }
            val start = StoryPath.start(steps, known, met, library = { listed[it].kind == StoryKind.LIBRARY }) { _, _ -> false }
            listed.indices.any { i ->
                if (!atLibraryDoor(listed[i]) || steps[i].indices.all { start.before(i, it) }) return@any false
                val gaps = steps[i].map { StoryPath.gap(it, known, met, catalog, gateOpen) }
                // Open as a chapter's own gap would, or whole once it reads in order (#706), as [path] has it.
                gaps.any { it.ready } || gaps.any { it.gated.isEmpty() } && StoryPath.readsInOrder(steps[i], known, met, catalog, gateOpen)
            }
        }
    }
}
