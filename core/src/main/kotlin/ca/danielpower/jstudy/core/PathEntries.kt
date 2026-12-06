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
     * drop it from Continue with no word why (#534).
     */
    val keptOpen: Boolean = false,
    /** For a chapter a gated topic locks ([StepGap.gated]): how many of the most common words you've started. */
    val common: Int = 0,
) {
    val ready get() = gap.ready || keptOpen && !read
    val read get() = story.readAt != null

    /** Shown as a new chapter: added behind you ([added]) or moved in after you'd passed ([movedIn]). */
    val isNew get() = added || movedIn

    /** A kana warm-up, before the stories: its words aren't learned, and it opens with its row of kana. */
    val warmUp get() = series.prologue

    /** Open, with no new words or grammar: something new to read with nothing to learn. A warm-up teaches kana. */
    val nothingNew get() = ready && gap.words.isEmpty() && newTopic == null && !warmUp
}

/** A story that comes with the app, with each of its chapters. */
data class SeriesEntry(val series: PathSeries, val chapters: List<ChapterEntry>) {
    val readCount get() = chapters.count { it.read }

    /** The first chapter that's open and unread, past those already at your level unless just [ChapterEntry.added]. */
    val next get() = chapters.firstOrNull { it.ready && !it.read && (!it.atLevel || it.added) }

    /**
     * The chapter to read next, when it's open with nothing new: the first you haven't read, past those
     * already at your level, so something with nothing new never starts a story part way through.
     */
    val nothingNewNext get() = chapters.firstOrNull { !it.read && !it.atLevel }?.takeIf { it.nothingNew }

    /** Every chapter is already at your level, so the story is folded away. */
    val atLevel get() = chapters.isNotEmpty() && chapters.all { it.atLevel }

    /** How many of its chapters are already at your level: its first few, or all of it. */
    val atLevelCount get() = chapters.count { it.atLevel }

    /** On the list once something in it is open, or read. */
    val shown get() = chapters.any { it.ready || it.read }

    /** The people you've met in the chapters you've read, in order. */
    val cast: List<CastMember> get() = chapters.filter { it.read }.flatMap { it.chapter.meets }.distinctBy { it.name }

    /** Whether chapters you haven't read introduce anyone else. */
    val moreCast get() = chapters.any { !it.read && it.chapter.meets.isNotEmpty() }
}

/**
 * The stories set in the foundation's scenes that wait on the chapter they carry on from (`from`): not read yet,
 * nor at your level, and the story not started. They continue that scene with its cast, introducing no one, so
 * until then they stay off the library and Nothing new however well your words cover them (Lesson Planner, #711).
 */
fun sceneWaits(path: List<SeriesEntry>): Set<String> {
    val passed = path.flatMap { it.chapters }.filter { it.read || it.atLevel }.mapTo(HashSet()) { it.chapter.story.id }
    return path.filter { e ->
        e.series.kind == StoryKind.LIBRARY && e.series.setInFoundation && e.series.from?.let { it !in passed } == true &&
            e.chapters.none { it.read || it.keptOpen }
    }.mapTo(HashSet()) { it.series.id }
}

/** [StoryCatalog.follows] for each story in [path] with a chapter open to read, by story id; chapters at your level or new behind you are passed. */
fun StoryCatalog.followNotes(path: List<SeriesEntry>): Map<String, String> {
    val chapters = path.flatMap { it.chapters }
    val read = chapters.filter { it.read }.mapTo(HashSet()) { it.chapter.story.id }
    val passed = chapters.filter { it.atLevel || it.isNew }.mapTo(HashSet()) { it.chapter.story.id }
    return path.filter { it.next != null }.mapNotNull { s -> follows(s.series, read, passed)?.let { s.series.id to it } }.toMap()
}

/** Why a chapter is locked, and what would open it. */
data class LockInfo(
    val entry: ChapterEntry,
    /**
     * New words with dictionary entries, headed as the chapter writes them ([Headword.shown]), each with its reading
     * unless that's kana; those earlier chapters teach come last ([toLearnFirst]).
     */
    val words: List<Pair<String, String?>>,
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
