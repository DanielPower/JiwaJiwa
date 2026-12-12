package ca.danielpower.jstudy.core

/** A saved story's row, with or without its text. */
sealed interface StoryRef {
    val id: Long
    /** Its id in the bundled stories file. */
    val pathId: String
    /** When you last reached its end. */
    val readAt: Long?
}

/** A story that comes with the app (a chapter or a grammar topic's page), as saved with whether you've read it. */
data class SavedStory(
    override val id: Long,
    override val pathId: String,
    val title: String,
    val body: String,
    /** English for each sentence of the body, in order. */
    val translations: List<String> = emptyList(),
    override val readAt: Long? = null,
) : StoryRef

/** A saved story without its text: all the story path needs, so building it doesn't read every chapter (#660). */
data class StoryRow(
    override val id: Long,
    override val pathId: String,
    override val readAt: Long? = null,
) : StoryRef

/** What a chapter brings that you haven't learned: how many new words, and the grammar topic it brings in. */
data class StepToLearn(val newWords: Int, val topic: GrammarTopic?)

/** A chapter of a story that comes with the app, and what of it you haven't learned. */
data class ChapterEntry(
    val series: PathSeries,
    val chapter: Chapter,
    val story: StoryRow,
    val gap: StepGap,
    /**
     * The grammar topic whose lesson comes before it: its word topic, or the one topic it's missing
     * ([StepGap.lesson]), or for one [keptOpen], the lesson it would have ([StepGap.keptOpenLesson]).
     */
    val newTopic: GrammarTopic?,
    /** Before where you start on the path ([StoryPath.start]): nothing in it was new to you, so it's folded away. */
    val atLevel: Boolean = false,
    /**
     * The topics that lock it ([StepGap.locking]; empty unless [StepGap.grammarLocked]), gated ones first,
     * each with the first open chapter that would bring it in on its own ([StoryPath.lessonChapters]), if any.
     */
    val missingTopics: List<Pair<GrammarTopic, Pair<PathSeries, Chapter>?>> = emptyList(),
    /** The stories added it behind where you'd read to, and it hasn't been pointed out yet ([AddedChapters]). */
    val added: Boolean = false,
    /** When [added] after the story's last chapter, which you'd read: how many chapters it gained ([AddedChapters.appended]). */
    val continues: Int = 0,
    /** Unread, and moved into its story after you'd passed it ([StoryCatalog.movedPast]): marked new until read. */
    val movedIn: Boolean = false,
    /**
     * Open whatever its gap says, as you've opened it already: you left it part way (its reader place),
     * or read its lesson before it. Otherwise an unsuspended word or a content update could lock it and
     * drop it from Continue with no word why (#534). Worked out with [opened] by [ChapterOpening].
     */
    val keptOpen: Boolean = false,
    /**
     * You've opened it: read it, left it part way or read its lesson before it. Unlike [keptOpen], never set
     * because its library story opens whole by its words (#706), so a scene that waits ([sceneWaits]) still waits (#1183).
     */
    val opened: Boolean = false,
    /** For a chapter a gated topic locks ([StepGap.gated]): how many of the most common words you've started. */
    val common: Int = 0,
    /**
     * The number of the earlier chapter of its story to read first, or 0: a story's chapters come in order,
     * so it stays locked while that one is unread, whatever its own gap says (#800). Set by [inOrder].
     */
    val waitsFor: Int = 0,
    /**
     * [isNew] and behind a chapter you've read: it leads once where it's offered, but a later chapter
     * never waits for it, and a story with it locked carries on past it (#374, #570). Set by [inOrder].
     */
    val passed: Boolean = false,
    /**
     * Added behind a chapter you'd read: [added] when first found, but kept once it's been pointed out,
     * so it never holds its story up whether or not it's open (#800).
     */
    val addedBehind: Boolean = false,
    /**
     * Its story's first unread chapter, and nothing you can reach would ever open it ([neverOpen]): open
     * anyway, its lessons first, so a story is never stuck for good (#800).
     */
    val unstuck: Boolean = false,
    /** For one [unstuck]: the other lessons it takes before it, after [newTopic], in turn. */
    val moreLessons: List<GrammarTopic> = emptyList(),
    /**
     * Once counted done because Home passed its story over ([SeriesEntry.passedOver]): kept, so what that opened stays
     * open when a reset word gives the chapter something to learn again (#1294). Still unread.
     */
    val keptDone: Boolean = false,
) {
    /** The lessons that come before it, in order: [newTopic], then for one [unstuck], [moreLessons]. */
    val lessons get() = listOfNotNull(newTopic) + moreLessons

    val ready get() = opensInTurn && waitsFor == 0

    /** Open once the chapters of its story before it are read ([waitsFor] aside): its own gap, or kept open or unstuck. */
    val opensInTurn get() = gap.ready || keptOpen && !read || unstuck
    val read get() = story.readAt != null

    /** Shown as a new chapter: added behind you ([added]) or moved in after you'd passed ([movedIn]). */
    val isNew get() = added || movedIn

    /** A kana warm-up, before the stories: its words aren't learned, and it opens with its row of kana. */
    val warmUp get() = series.prologue

    /**
     * How a line names this chapter beside its story: its title, "Front row", or "Warm-up 4" for a kana warm-up
     * (#1327). Never its place in the story (#1923): chapters added before it would change a number already
     * announced ([chapterOwnName]).
     */
    val tag get() = chapterOwnName(series, chapter)

    /** Open, with no new words or grammar: something new to read with nothing to learn. A warm-up teaches kana. */
    val nothingNew get() = nothingToLearn && waitsFor == 0

    /**
     * [nothingNew] but for waiting its turn ([waitsFor]): what Home asks of every chapter a story has left, to pass
     * over a story with nothing new in any of them (#293). Asking [nothingNew] there counted every chapter after a
     * story's next as new, as it waits on that one (#800), so the rule never fired (#1264). Locked by its own gap,
     * it's locked for what it brings, so it has something to learn.
     */
    val nothingToLearn get() = opensInTurn && gap.words.isEmpty() && newTopic == null && !warmUp
}

/** A story that comes with the app, with each of its chapters. */
data class SeriesEntry(val series: PathSeries, val chapters: List<ChapterEntry>) {
    /**
     * While it waits on the scene it carries on from ([sceneWaits]), the chapter it waits on (its `from`), else null.
     * Set once per path by [markSceneWaits], so a caller reads it rather than work the rule out again. Kept out of
     * the constructor, so a [copy] doesn't keep it: mark a path once it's built.
     */
    var sceneWait: String? = null
        internal set

    /** Off the library, Home and Nothing new until the chapter it carries on from is read ([sceneWait], #711, #1183). */
    val waitsOnScene get() = sceneWait != null

    val readCount get() = chapters.count { it.read }

    /**
     * You've started it: a chapter read, left part way or its lesson read ([ChapterEntry.opened]). A library story
     * that opens whole by its words (#706) isn't started by that, though its chapters are [ChapterEntry.keptOpen] (#1183).
     */
    val started get() = chapters.any { it.read || it.opened }

    /**
     * The first chapter you haven't read, past those already at your level unless just [ChapterEntry.added],
     * when it's open. Locked, the story waits there: a later chapter is never offered first (#800).
     */
    val next get() = first?.takeIf { it.ready }

    /**
     * Where the story is: its first chapter you haven't read, past those at your level unless just
     * [ChapterEntry.added], and past a locked one added behind you ([ChapterEntry.passed]); open or not.
     */
    val first get() = chapters.firstOrNull { !it.read && (!it.atLevel || it.added) && !(it.passed && !it.ready) }

    /**
     * The chapter to read next, when it's open with nothing new: the first you haven't read, past those
     * already at your level, so something with nothing new never starts a story part way through.
     */
    val nothingNewNext get() = chapters.firstOrNull { !it.read && !it.atLevel && !(it.passed && !it.ready) }?.takeIf { it.nothingNew }

    /**
     * Every chapter you haven't read, past those at your level, has nothing to learn ([ChapterEntry.nothingToLearn]),
     * so Home passes the story over (#293, #1264). Those chapters are never offered, so whatever waits on them being
     * read counts them as done ([done], #1294); they stay unread and readable from the story's page.
     */
    val passedOver get() = chapters.filter { !it.read && !it.atLevel }.let { left -> left.isNotEmpty() && left.all { it.nothingToLearn } }

    /**
     * [chapter], one of [chapters], is behind you for what waits on it: read, at your level, or [passedOver], now or
     * once ([ChapterEntry.keptDone], #1294). Not [ChapterEntry.read].
     */
    fun done(chapter: ChapterEntry) = chapter.read || chapter.atLevel || chapter.keptDone || passedOver

    /** Every chapter is already at your level, so the story is folded away. */
    val atLevel get() = chapters.isNotEmpty() && chapters.all { it.atLevel }

    /** How many of its chapters are already at your level: its first few, or all of it. */
    val atLevelCount get() = chapters.count { it.atLevel }

    /** On the list once something in it is open, or read. */
    val shown get() = chapters.any { it.ready || it.read }

    /**
     * For a story that continues another ([PathSeries.continues]), the people you've met in the chapters you've read
     * of the stories before it, in order, for the header's "People so far" (#1312): Summer to Snow meets no one itself.
     * Set once per path by [markCarriedCast]; only from chapters you've read, so nobody you haven't met is listed.
     */
    var carriedCast: List<CastMember> = emptyList()
        internal set

    /** The people you've met in the chapters you've read, in order, after those carried over from the stories before it. */
    val cast: List<CastMember> get() = (carriedCast + chapters.filter { it.read }.flatMap { it.chapter.meets }).distinctBy { it.name }

    /** Whether chapters you haven't read introduce anyone else. */
    val moreCast get() = chapters.any { !it.read && it.chapter.meets.isNotEmpty() }
}

/**
 * A story's [chapters] with each unread one after the story's first unread chapter marked to wait for it
 * ([ChapterEntry.waitsFor]): its chapters come in order (#800). Chapters at your level don't count, nor one
 * [ChapterEntry.isNew] behind a chapter you've read, which is marked [ChapterEntry.passed] instead.
 */
fun inOrder(chapters: List<ChapterEntry>): List<ChapterEntry> {
    val lastRead = chapters.indexOfLast { it.read }
    var first: Int? = null
    return chapters.mapIndexed { i, c ->
        if (c.read) return@mapIndexed c
        val passed = (c.isNew || c.addedBehind) && i < lastRead
        val waits = first ?: 0
        if (first == null && !passed && !(c.atLevel && !c.added)) first = c.chapter.number
        if (waits == 0 && !passed) c else c.copy(waitsFor = waits, passed = passed)
    }
}

/**
 * The first of each story's [stories] that nothing you can reach would ever open (#800). [stories] are each story's
 * unread chapters in the order it offers them (past those at your level, or added behind you); [open] is whether
 * one is open now, whatever its order says. Reading on as far as you could, every story in order, each chapter
 * once it's [open] or its [gap] fits what the chapters before it taught, a story whose first chapter is still
 * locked at the end is stuck: what it's missing is taught only by its own later chapters, or nowhere. Gated
 * topics open once the [common] words you'd have started, [started] now, reach [StoryPath.GATE].
 */
fun <C> neverOpen(stories: List<List<C>>, gap: (C) -> StepGap, open: (C) -> Boolean, common: Set<Long>, started: Int): Set<C> {
    if (stories.all { s -> s.firstOrNull()?.let(open) != false }) return emptySet()
    val learned = HashSet<Long>()
    val met = HashSet<String>()
    var count = started
    fun left(c: C): StepGap {
        val g = gap(c)
        val topics = g.topics - met
        return g.copy(
            words = g.words.filter { it.wordId == null || it.wordId !in learned },
            topics = topics,
            gated = if (StoryPath.gateOpen(count)) emptyList() else g.gated.filter { it in topics },
        )
    }
    val at = IntArray(stories.size)
    var moved = true
    while (moved) {
        moved = false
        stories.forEachIndexed { s, story ->
            while (at[s] < story.size) {
                val c = story[at[s]]
                val g = left(c)
                if (!open(c) && !g.ready) break
                g.words.forEach { w -> w.wordId?.let { if (learned.add(it) && it in common) count++ } }
                // Its lesson: the one topic it brings in, or for one open anyway, the first it can.
                g.topics.firstOrNull { it !in g.gated }?.let(met::add)
                at[s]++
                moved = true
            }
        }
    }
    return stories.indices.filter { at[it] == 0 && stories[it].isNotEmpty() && !open(stories[it][0]) }.mapTo(HashSet()) { stories[it][0] }
}

/**
 * The chapter to open when no story Home could offer has its next chapter open: the first of [firsts] (each
 * offerable story's first unread chapter, in path order) that [mayWait], so Home never shows a card with no way
 * forward (#800). [neverOpen] reads stories Home won't offer yet (a scene that waits on its chapter, [sceneWaits]),
 * so it can find a way on that Home can't take. Null when something is open, or none may wait.
 */
fun <C> lastResort(firsts: List<C>, open: (C) -> Boolean, mayWait: (C) -> Boolean): C? =
    if (firsts.any(open)) null else firsts.firstOrNull(mayWait)

/**
 * What a lesson card calls the chapter it goes on to: its title, or a one-chapter story's. A chapter titled as its
 * story is goes by its number, "The Letter 1", since "then The letter" over "The Letter" reads as a typo (#1533).
 */
fun afterLesson(entry: ChapterEntry): String = when {
    entry.series.single -> entry.series.title
    entry.chapter.story.title.equals(entry.series.title, ignoreCase = true) -> "${entry.series.title} ${entry.chapter.number}"
    else -> entry.chapter.story.title
}

/** What a lesson card leads with: "～た (past), then Narita", "～た (past) and だ / です (is), then Narita", or "3 lessons, then Narita". */
fun lessonsThen(titles: List<String>, chapter: String): String = when (titles.size) {
    0 -> chapter
    1 -> "${titles[0]}, then $chapter"
    2 -> "${titles[0]} and ${titles[1]}, then $chapter"
    else -> "${titles.size} lessons, then $chapter"
}

/**
 * The stories set in the foundation's scenes that wait on the chapter they carry on from (`from`): not read yet,
 * nor at your level, and the story not started. They continue that scene with its cast, introducing no one, so
 * until then they stay off the library and Nothing new however well your words cover them (Lesson Planner, #711).
 * Opening whole by its words (#706) isn't starting it ([SeriesEntry.started], #1183).
 */
fun sceneWaits(path: List<SeriesEntry>): Set<String> {
    val passed = doneChapters(path)
    return path.filter { e ->
        e.series.kind == StoryKind.LIBRARY && e.series.setInFoundation && e.series.from?.let { it !in passed } == true && !e.started
    }.mapTo(HashSet()) { it.series.id }
}

/** The ids of [path]'s chapters behind you for what waits on them ([SeriesEntry.done]): read, at your level or passed over (#1294). */
fun doneChapters(path: List<SeriesEntry>): Set<String> =
    path.flatMap { e -> e.chapters.filter(e::done) }.mapTo(HashSet()) { it.chapter.story.id }

/** [path], each story [sceneWaits] holds marked with the chapter it waits on ([SeriesEntry.sceneWait]); [waits] if already worked out. */
fun markSceneWaits(path: List<SeriesEntry>, waits: Set<String> = sceneWaits(path)): List<SeriesEntry> {
    for (e in path) e.sceneWait = if (e.series.id in waits) e.series.from else null
    return path
}

/**
 * [path], each story that continues another carrying the people you've met on the way to it ([SeriesEntry.carriedCast],
 * #1312): in every story it follows (`after`), and the ones they follow, back to the start, since someone in it may
 * have been met long before the story it was split from (ユキ in Arrival, for Summer to Snow, #1450). An `after` that
 * names a chapter counts its story only up to there.
 */
fun markCarriedCast(path: List<SeriesEntry>): List<SeriesEntry> {
    val byId = path.associateBy { it.series.id }
    val byChapter by lazy { path.flatMap { e -> e.chapters.map { it.chapter.story.id to e } }.toMap() }
    fun before(e: SeriesEntry, seen: MutableSet<String>): List<ChapterEntry> = e.series.after.flatMap { id ->
        val from = byId[id] ?: byChapter[id] ?: return@flatMap emptyList()
        if (!seen.add(from.series.id)) return@flatMap emptyList()
        val upTo = from.chapters.indexOfFirst { it.chapter.story.id == id }
        before(from, seen) + if (upTo < 0) from.chapters else from.chapters.take(upTo + 1)
    }
    for (e in path) {
        e.carriedCast = if (e.series.continues == null) emptyList()
        else before(e, hashSetOf(e.series.id)).filter { it.read }.flatMap { it.chapter.meets }.distinctBy { it.name }
    }
    return path
}

/**
 * The names of everyone the learner has met in any chapter they've read other than [chapterId], in any story, so a
 * chapter's end page calls only someone new to them a "New face" (#1265). A chapter of the same story counts too: a
 * name listed twice there is still someone they've met.
 */
fun metBefore(path: List<SeriesEntry>, chapterId: String): Set<String> =
    path.flatMap { it.chapters }.filter { it.read && it.chapter.story.id != chapterId }
        .flatMapTo(HashSet()) { c -> c.chapter.meets.map { it.name } }

/**
 * [StoryCatalog.follows] for each story in [path] with a chapter open to read, by story id; chapters at your level,
 * new behind you or passed over ([SeriesEntry.passedOver], #1294) are passed.
 */
fun StoryCatalog.followNotes(path: List<SeriesEntry>): Map<String, String> {
    val chapters = path.flatMap { it.chapters }
    val read = chapters.filter { it.read }.mapTo(HashSet()) { it.chapter.story.id }
    val passed = chapters.filter { it.atLevel || it.isNew }.mapTo(HashSet(doneChapters(path))) { it.chapter.story.id }
    return path.filter { it.next != null }.mapNotNull { s -> follows(s.series, read, passed)?.let { s.series.id to it } }.toMap()
}

/** One new word on a lock sheet: its [id] opens the word's page, [meaning] is its short English for TalkBack. */
data class LockWord(val id: Long, val title: String, val reading: String?, val meaning: String)

/** Why a chapter is locked, and what would open it. */
data class LockInfo(
    val entry: ChapterEntry,
    /**
     * New words with dictionary entries, headed as the chapter writes them ([Headword.shown]), each with its reading
     * unless that's kana; those earlier chapters teach come last ([toLearnFirst]).
     */
    val words: List<LockWord>,
    /** The grammar that locks it ([StepGap.locking]), gated topics first, each with where to meet it. */
    val grammar: List<LockTopic>,
    /** Open, unread chapters that have some of the new words, most first, with how many. */
    val sources: List<Pair<ChapterEntry, Int>>,
    /** What this story's earlier chapters still to be read teach of the new words. */
    val earlier: TaughtEarlier?,
    /** For a gated chapter ([StepGap.gated]): how many of the most common words you've started, of how many. */
    val commonOf: Pair<Int, Int>? = null,
    /** The topic it brings in itself, when it's missing that too: its lesson comes with it. */
    val own: GrammarTopic? = null,
    /** For a gated chapter: open, unread chapters with common words you haven't started ([commonSources]), most first. */
    val commonSources: List<Pair<ChapterEntry, Int>> = emptyList(),
    /** The chapter of its story to read first ([ChapterEntry.waitsFor]): the sheet says only that (#800). */
    val first: ChapterEntry? = null,
)

/**
 * The open, unread chapters other than [entry] that would raise the gate's count: each with how many of the
 * [common] words it would start, most first (then in path order), the first [max]. Only those words count
 * toward the gate, so a chapter whose new words are all others isn't named (#633).
 */
fun commonSources(entry: ChapterEntry, chapters: List<ChapterEntry>, common: Set<Long>, max: Int = 3): List<Pair<ChapterEntry, Int>> =
    chapters
        .filter { it.ready && !it.read && it !== entry && !it.warmUp }
        .map { c -> c to c.gap.words.count { it.wordId in common } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(max)

/**
 * The open, unread chapters other than [entry] with some of its new words, each with how many, most first (then
 * in path order), the first [max]: the lock sheet's list ([LockInfo.sources]), and, for a chapter waiting on words
 * alone, where Home goes instead of a story that teaches none of them (#1428). A warm-up teaches no words, and a
 * story waiting on its scene ([SeriesEntry.waitsOnScene]) can't be read yet.
 */
fun wordSources(entry: ChapterEntry, path: List<SeriesEntry>, max: Int = 3): List<Pair<ChapterEntry, Int>> {
    val missing = entry.gap.words.mapNotNullTo(HashSet()) { it.wordId }
    if (missing.isEmpty()) return emptyList()
    return path.filter { !it.waitsOnScene }.flatMap { it.chapters }
        .filter { it.ready && !it.read && it !== entry && !it.warmUp }
        .map { c -> c to c.gap.words.count { it.wordId in missing } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(max)
}

/**
 * A topic that locks a chapter, on its lock sheet: [gated] until enough common words are started, else
 * the nearest open chapter that brings it in on its own ([open]), else the story that brings it in later
 * ([later], null when none does). [openAt] is that open chapter's place on the path, so a long list's rows
 * can go in reading order.
 */
data class LockTopic(val topic: GrammarTopic, val gated: Boolean, val open: ChapterEntry?, val later: String?, val openAt: Int = 0)

/**
 * The unread chapters numbered [chapters], before a locked one in its story, that share new words with it:
 * [keys] are those words' [StepWord.key]s. [opens] when reading just those chapters, in order, opens it.
 * [allOpen] when they don't, but reading every unread chapter before it does: one that teaches none of
 * its words can be what opens one that does.
 */
data class TaughtEarlier(val chapters: List<Int>, val keys: Set<String>, val opens: Boolean, val allOpen: Boolean = false) {
    /** The last of them. */
    val to get() = chapters.last()

    /** How many of the locked chapter's new words they teach. */
    val words get() = keys.size
}

/**
 * What the unread chapters before [entry] in its [story] teach of its new words. Only those with one of them
 * are named, so a chapter that wouldn't help never is. Null when none does.
 */
fun taughtEarlier(entry: ChapterEntry, story: List<ChapterEntry>): TaughtEarlier? {
    // A word with no dictionary entry is never learned, so reading doesn't teach it.
    val wanted = entry.gap.words.filter { it.wordId != null }.mapTo(HashSet()) { it.key }
    val unread = story.filter { c -> c.chapter.number < entry.chapter.number && !c.read && !c.atLevel }
    val teachers = unread.filter { c -> c.gap.words.any { it.key in wanted } }
    if (teachers.isEmpty()) return null
    val keys = teachers.flatMapTo(HashSet()) { c -> c.gap.words.map { it.key }.filter { it in wanted } }
    val opens = readingOpens(teachers, entry)
    return TaughtEarlier(teachers.map { it.chapter.number }, keys, opens, allOpen = !opens && readingOpens(unread, entry))
}

/** Whether reading [chapters] one after another opens [entry]: each has to be open when you get to it, and then so does [entry]. */
private fun readingOpens(chapters: List<ChapterEntry>, entry: ChapterEntry): Boolean {
    val learned = HashSet<String>()
    val met = HashSet<String>()
    fun open(c: ChapterEntry) =
        c.gap.copy(words = c.gap.words.filter { it.wordId == null || it.key !in learned }, topics = c.gap.topics - met, gated = c.gap.gated - met).ready
    for (c in chapters) {
        if (!open(c)) return false
        learned += c.gap.words.map { it.key }
        // Reading it meets every topic it was missing: at most one, whose lesson comes first.
        met += c.gap.topics
    }
    return open(entry)
}

/** A locked chapter's new [words] with those the chapters before it won't teach first, since those are the ones to learn. */
fun toLearnFirst(words: List<StepWord>, earlier: TaughtEarlier?): List<StepWord> =
    words.sortedBy { earlier != null && it.key in earlier.keys }
