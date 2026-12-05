package ca.danielpower.jstudy.core

import java.time.DayOfWeek
import java.time.LocalDate

// ------------------------------------------------------------ what to do next

/** A chapter Home could suggest, with what reading it would bring. */
data class Candidate<out T>(
    val item: T,
    val newWords: Int,
    /** Whether it opens with a grammar topic's page. */
    val teachesGrammar: Boolean,
    /** The page you stopped on last time, or 0. */
    val resumePage: Int = 0,
    /** How many pages the chapter had then, or 0 when unknown. */
    val pages: Int = 0,
    /** Whether you opened it and left before finishing, even on its first page. */
    val opened: Boolean = false,
    /** Whether the stories added it behind where you'd read to, and it hasn't been pointed out yet ([AddedChapters]). */
    val added: Boolean = false,
)

enum class ReadKind {
    /** Nothing read yet: the first chapter. */
    START,

    /** A chapter you opened and left before finishing. */
    CONTINUE,

    /** The next chapter, which starts with its grammar's page. */
    LESSON,

    /** The next chapter. */
    NEXT,

    /** Past today's limit: a chapter with nothing new instead. */
    SIDE,

    /** A chapter the stories added behind where you'd read to ([AddedChapters]). */
    ADDED,
}

/** What Home suggests for this session. */
sealed interface NextUp<out T> {
    /**
     * Review [due] cards; [orRead] is a chapter to read instead, if there is one.
     * [backlog] when reviews come first; [welcomeBack] when that's because you've been away.
     * [catchUp] when some were due before today: many due today alone isn't falling behind (#325).
     */
    data class Review<T>(
        val due: Int,
        val backlog: Boolean,
        val orRead: Candidate<T>?,
        val welcomeBack: Boolean = false,
        val catchUp: Boolean = false,
    ) : NextUp<T>

    /** Read [chapter]; [orReview] is how many reviews could be done instead. */
    data class Read<T>(val chapter: Candidate<T>, val kind: ReadKind, val orReview: Int) : NextUp<T>

    /** Today's new words are in and nothing is due; [tomorrow] is the chapter waiting. */
    data class Done<T>(val tomorrow: Candidate<T>?) : NextUp<T>

    /** Every chapter has been read and nothing is due. */
    data object AllRead : NextUp<Nothing>
}

/**
 * Kana practice leading Home's card: [welcomeBack] after a break, and [then] the reviews or chapter to offer
 * after it, if any. With a chapter offered, [reviews] are the cards due, which the kana go on to (#297).
 */
data class KanaFirst<out T>(val welcomeBack: Boolean, val then: NextUp<T>?, val reviews: Int = 0)

object Suggest {
    /**
     * Reviews first once they pile up past the nudge, then the chapter you're
     * on ([current]), unless it would take you past today's new-word limit:
     * then a chapter with nothing new ([side]), then reviews, then nothing.
     * [due] is what a review session would show now; [anyRead] is whether
     * any chapter has been read, for the very first suggestion. Back after
     * [AWAY_DAYS] or more ([daysAway]), reviews come first too: what's slipping
     * before anything new, as kana checks do. [overdue] is whether any review was due before today.
     */
    fun <T> next(
        pace: Pace,
        due: Int,
        current: Candidate<T>?,
        side: Candidate<T>?,
        anyRead: Boolean,
        daysAway: Int = 0,
        overdue: Boolean = false,
    ): NextUp<T> {
        val fits = current?.takeIf { !pace.over(it.newWords) }
        val back = daysAway >= AWAY_DAYS
        if ((pace.backlog || back) && due > 0) {
            return NextUp.Review(due, backlog = true, orRead = fits ?: side, welcomeBack = back, catchUp = overdue && !back)
        }
        if (fits != null) return NextUp.Read(fits, kind(fits, anyRead), due)
        if (side != null) return NextUp.Read(side, ReadKind.SIDE, due)
        if (due > 0) return NextUp.Review(due, backlog = false, orRead = null)
        return if (current == null) NextUp.AllRead else NextUp.Done(current)
    }

    /**
     * Home's card while kana are due: kana practice comes first, headed
     * "Welcome back" after a break ([AWAY_DAYS], as for reviews), and [next]'s
     * reviews or chapter is the step offered after it, so neither drops out.
     * Reviews due under a chapter come after the kana, as Start studying runs them.
     */
    fun <T> kanaFirst(next: NextUp<T>, daysAway: Int): KanaFirst<T> =
        KanaFirst(
            welcomeBack = daysAway >= AWAY_DAYS,
            then = next.takeIf { it is NextUp.Review || it is NextUp.Read },
            reviews = (next as? NextUp.Read)?.orReview ?: 0,
        )

    /**
     * The chapter you're on: the one you left part way ([resumed]), else the
     * next in the story you read last ([last], an index into [stories]), else
     * the first open on the main path, a main-line story before a [branch]
     * (#516). The one you left or read last carries on, branch or not. Chapters before [start] are already at
     * your level, so neither counts them: reading one doesn't move you back.
     * A story with nothing new for you ([new]: no words, grammar or kana to
     * learn) in any chapter it has left is passed over while another has
     * something (#293). One with something new further on keeps its next
     * chapter, even one with nothing new: it's a quick read, and later stories
     * are written to follow it. A story's own chapters are never skipped
     * (#282), and a side story you're reading, which never has anything new,
     * carries on. A story you've started keeps its next chapter while at most
     * [CLOSING] are left, new or not: finishing it is the reward (#344). With
     * nothing new anywhere, it's the next chapter as before.
     */
    fun <C> current(
        stories: List<List<C>>,
        start: PathStart,
        open: (C) -> Boolean,
        read: (C) -> Boolean,
        side: (Int) -> Boolean,
        last: Int?,
        resumed: C?,
        new: (C) -> Boolean = { true },
        branch: (Int) -> Boolean = { false },
    ): C? {
        fun unread(s: Int) = stories[s].withIndex().filter { (c, ch) -> !start.before(s, c) && !read(ch) }.map { it.value }
        fun next(s: Int) = unread(s).firstOrNull(open)
        // A locked chapter is locked for what it brings, so [new] counts it.
        fun fresh(s: Int) = unread(s).let { left -> left.any(new) || left.size <= CLOSING && stories[s].any(read) }
        fun pick(all: Boolean): C? =
            last?.takeIf { all || side(it) || fresh(it) }?.let(::next)
                ?: mainLineFirst(stories.indices.filter { !side(it) && (all || fresh(it)) }, branch).firstNotNullOfOrNull(::next)
        return resumed ?: pick(all = false) ?: pick(all = true)
    }

    /** [stories] with the main line ahead of the branches off it, each in the order they came (#516). */
    fun <T> mainLineFirst(stories: List<T>, branch: (T) -> Boolean): List<T> =
        stories.partition { !branch(it) }.let { (main, branches) -> main + branches }

    /** Where a chapter's end page goes once its story ([here]) has no next: the first other [open] one, main line first (#516). */
    fun <T> otherStory(stories: List<T>, here: (T) -> Boolean, open: (T) -> Boolean, branch: (T) -> Boolean): T? =
        mainLineFirst(stories.filter { !here(it) && open(it) }, branch).firstOrNull()

    /** Chapters a started story may have left with nothing new and still be offered: a quick end to its arc. */
    const val CLOSING = 2

    /** Days since the last study day ([active]) before [today], from which on a return leads with reviews: two days missed. */
    const val AWAY_DAYS = 3

    /** Days since the last of [active] before [today]; 0 once you've studied today, or if you never have. */
    fun daysAway(active: Set<Long>, today: Long): Int {
        if (today in active) return 0
        val last = active.filter { it < today }.maxOrNull() ?: return 0
        return (today - last).toInt()
    }

    /** [chapter], if you opened it and left before finishing: its new words join reviews only once it's finished. */
    fun <T> unfinished(chapter: Candidate<T>?): Candidate<T>? = chapter?.takeIf { it.opened || it.resumePage > 0 }

    /**
     * Where a chapter's end page goes next in its story: the first open chapter after [at] you haven't
     * read, wrapping round, or null. Never one you've read (#374): after re-reading an earlier chapter,
     * or reading one added behind you, it's where you'd got to, not a step back.
     */
    fun <T> after(chapters: List<T>, at: Int, open: (T) -> Boolean, read: (T) -> Boolean): T? =
        (chapters.drop(at + 1) + chapters.take(at)).firstOrNull { open(it) && !read(it) }

    private fun kind(c: Candidate<*>, anyRead: Boolean) = when {
        unfinished(c) != null -> ReadKind.CONTINUE
        !anyRead -> ReadKind.START
        c.added -> ReadKind.ADDED
        c.teachesGrammar -> ReadKind.LESSON
        else -> ReadKind.NEXT
    }
}

// ------------------------------------------------------------ newly opened branches

/**
 * Home's "or New story: …" line (#493): a story that has branched off your path is named once, for the
 * rest of that study day, so someone who only uses Home hears of it without it taking the main chapter's place.
 */
object BranchMention {
    /**
     * [shown] is the branch named on [day]; [covered], every branch open when one got its day: those are
     * never named again, so several open at once don't take a day each.
     */
    data class Record(val day: Long, val shown: String, val covered: Set<String>) {
        fun format() = "$day|$shown|${covered.sorted().joinToString(",")}"

        companion object {
            fun parse(value: String?): Record? {
                val parts = value?.split('|')?.takeIf { it.size == 3 } ?: return null
                return Record(parts[0].toLongOrNull() ?: return null, parts[1], parts[2].split(',').filter { it.isNotEmpty() }.toSet())
            }
        }
    }

    /** [shown]: the branch for the line, if any; [record]: what to keep. */
    data class Result(val shown: String?, val record: Record?)

    /**
     * Whether Home's card for [next] can carry the line: only one suggesting a chapter to read on, not a
     * "Nothing new" one, and not while kana practice leads instead ([kanaLeads]). A chapter's "or review N
     * due" gives way to it, since the Review tab still has those; the other cards keep their own line.
     */
    fun fits(next: NextUp<*>, kanaLeads: Boolean): Boolean = !kanaLeads && next is NextUp.Read && next.kind != ReadKind.SIDE

    /**
     * Which of the [open] branches (ids of those you could start, the one to name first at the head) the
     * line names on [today]. [card] is the story the card itself suggests, which needs no second mention.
     */
    fun of(open: List<String>, card: String, today: Long, record: Record?): Result {
        val others = open.filter { it != card }
        if (record != null && record.day == today && record.shown in others) return Result(record.shown, record)
        val covered = record?.covered.orEmpty()
        val pick = others.firstOrNull { it !in covered } ?: return Result(null, record)
        return Result(pick, Record(today, pick, covered + open))
    }
}

// ------------------------------------------------------------ words over time

/** How many words had been seen (started), known and mastered by the end of [day]. Each count includes the next. */
data class WordDay(val day: Long, val seen: Int, val known: Int, val mastered: Int)

/** A recognition review's mastery change, on the study day it happened. */
data class MasteryChange(val wordId: Long, val day: Long, val before: Int, val after: Int, val kind: LogKind = LogKind.ANSWER)

/** A word with a recognition card that isn't new: its first day (null for older ones), mastery now and how it began. */
data class StartedWord(val wordId: Long, val introducedDay: Long?, val mastery: Int, val source: StartSource)

/** Level-filled and imported words not met in the app yet ([WordHistory.waiting]). */
data class Waiting(val level: Int, val imported: Int) {
    /** "Plus 667 from your N5 level and 40 imported", or null with none; [readLevel] is 5 for N5, [ReadLevel.NONE] for none. */
    fun line(readLevel: Int): String? {
        val parts = listOfNotNull(
            level.takeIf { it > 0 }?.let { if (readLevel in 1..5) "$it from your N$readLevel level" else "$it from your level" },
            imported.takeIf { it > 0 }?.let { "$it imported" },
        )
        return if (parts.isEmpty()) null else "Plus " + parts.joinToString(" and ")
    }
}

object WordHistory {
    /**
     * The day each word was met in the app, null when there's no telling,
     * for [WordHistory.days]. Words filled in from your reading level or
     * imported weren't met here: they're left out until first answered or
     * read, and count from that day, so a fill isn't the week's progress.
     */
    fun met(words: List<StartedWord>, changes: List<MasteryChange>): Map<Long, Long?> {
        val firstUse = HashMap<Long, Long>()
        for (change in changes) if (change.kind != LogKind.KNOWN) firstUse.putIfAbsent(change.wordId, change.day)
        return buildMap {
            for (w in words) {
                if (w.source.recent) put(w.wordId, w.introducedDay) else firstUse[w.wordId]?.let { put(w.wordId, it) }
            }
        }
    }

    /**
     * The words filled in from your reading level or imported that [met]
     * leaves out so far, for Home's line under the totals, so the level you
     * picked doesn't look ignored.
     */
    fun waiting(words: List<StartedWord>, met: Map<Long, Long?>): Waiting {
        val unmet = words.filter { it.wordId !in met }
        return Waiting(unmet.count { it.source == StartSource.LEVEL }, unmet.count { it.source == StartSource.IMPORT })
    }

    /**
     * One [WordDay] for each day from [from] to [to], replaying [changes]
     * (oldest first): answers, reads and marked-known changes. [started] is
     * each started word's first day, null when it has none; [mastery] is each
     * one's mastery now, for words with no changes logged. Words with no first day or
     * review count from the start, since there's no telling when they came.
     * Mastery can drop after a missed review, so known and mastered can too.
     */
    fun days(started: Map<Long, Long?>, mastery: Map<Long, Int>, changes: List<MasteryChange>, from: Long, to: Long): List<WordDay> {
        if (to < from) return emptyList()
        val size = (to - from + 1).toInt()
        val seen = IntArray(size + 1)
        val known = IntArray(size + 1)
        val mastered = IntArray(size + 1)
        // Days before the range land on its first day; the last slot is past the end.
        fun index(day: Long) = when {
            day <= from -> 0
            day > to -> size
            else -> (day - from).toInt()
        }
        val byWord = changes.groupBy { it.wordId }
        for ((word, firstDay) in started) {
            val own = byWord[word].orEmpty()
            val start = firstDay ?: Long.MIN_VALUE
            seen[index(start)]++
            // The stage each day ends on, as (day, mastery) steps.
            var level = own.firstOrNull()?.before ?: mastery[word] ?: 0
            var since = start
            fun close(until: Long) {
                if (until <= since) return
                if (level >= MasteryRules.HIDE_AT) { known[index(since)]++; known[index(until)]-- }
                if (level >= MasteryRules.OFF_AT) { mastered[index(since)]++; mastered[index(until)]-- }
            }
            for (change in own) {
                if (change.day > since) {
                    close(change.day)
                    since = change.day
                }
                level = change.after
            }
            close(Long.MAX_VALUE)
        }
        var s = 0
        var k = 0
        var m = 0
        return List(size) { i ->
            s += seen[i]
            k += known[i]
            m += mastered[i]
            WordDay(from + i, s, k, m)
        }
    }
}

// ------------------------------------------------------------ recent

object Recent {
    /**
     * The first day of Home's recent window: the [days] up to the last day
     * anything was learned ([learned]), so coming back after a break still
     * shows the last words you met rather than nothing.
     */
    fun from(learned: List<Long>, today: Long, days: Int): Long =
        minOf(learned.maxOrNull() ?: today, today) - days + 1

    /**
     * Home's recent words and grammar, newest day first, at most [shown] in
     * all, and how many words were left out. Every grammar topic stays, since
     * there are few; words fill what's left. On the same day a topic comes
     * before the words, as its page comes before the chapter.
     */
    fun <T> pick(words: List<Pair<T, Long>>, grammar: List<Pair<T, Long>>, shown: Int): Pair<List<T>, Int> {
        val room = (shown - grammar.size).coerceAtLeast(0)
        val kept = words.sortedByDescending { it.second }.take(room)
        val items = (grammar.map { Triple(it.first, it.second, 0) } + kept.map { Triple(it.first, it.second, 1) })
            .sortedWith(compareByDescending<Triple<T, Long, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
        return items to words.size - kept.size
    }

    /**
     * How many of the chips, [widths] wide in order, fit in [lines] rows of
     * [maxWidth] with [gap] between them, leaving room at the end for a "+N"
     * chip [more] wide when some are left out ([more] gets how many).
     */
    fun fitting(widths: List<Float>, maxWidth: Float, gap: Float, lines: Int, more: (Int) -> Float): Int {
        fun fits(chips: List<Float>): Boolean {
            var rows = 1
            var x = 0f
            for (w in chips) {
                if (x > 0f && x + gap + w > maxWidth) {
                    rows++
                    x = w
                } else {
                    x += if (x > 0f) gap + w else w
                }
            }
            return rows <= lines
        }
        if (fits(widths)) return widths.size
        for (shown in widths.size - 1 downTo 0) {
            if (fits(widths.take(shown) + more(widths.size - shown))) return shown
        }
        return 0
    }
}

// ------------------------------------------------------------ streak

object Streak {
    /** Days in a row with something done, ending today, or yesterday while today is still empty. */
    fun current(days: Set<Long>, today: Long): Int {
        var day = if (today in days) today else today - 1
        var count = 0
        while (day in days) {
            count++
            day--
        }
        return count
    }

    /** The Monday starting the week [day] is in. */
    fun weekOf(day: Long): Long {
        val date = LocalDate.ofEpochDay(day)
        return day - (date.dayOfWeek.value - DayOfWeek.MONDAY.value)
    }
}

// ------------------------------------------------------------ building it again

/** Which write the progress database is at: it moves with every write, and a restore or reset reopens it. */
data class ProgressStamp(val opened: Int, val changes: Long)

/** When a Home was built, the study day it shows and the progress it was built from. */
data class HomeBuilt(val day: Long, val at: Long, val progress: ProgressStamp)

/**
 * Whether coming back to the app should build Home again (#315). A cold start resumes right after
 * building Home, which then took a second pass over the whole review log. Home's due counts move
 * with the clock, so only a Home built moments ago, on the same study day, with nothing written
 * since, is kept.
 */
object HomeRefresh {
    const val FRESH_MS = 5_000L

    fun needed(built: HomeBuilt?, day: Long, now: Long, progress: ProgressStamp): Boolean =
        built == null || built.day != day || built.progress != progress || now - built.at !in 0 until FRESH_MS
}

/**
 * Chapters the stories gained behind where you'd read to (#374: The stalls came out after its
 * readers had passed it), surfaced once on Home and the Read tab as new rather than left unseen.
 */
object AddedChapters {
    /** The chapters of one story, in order, that are unread with a chapter after them read. */
    fun <C> behind(chapters: List<C>, read: (C) -> Boolean): List<C> =
        chapters.take(chapters.indexOfLast(read).coerceAtLeast(0)).filterNot(read)

    /** [added]: the chapters to surface; [listed]: the record to keep. */
    data class Result(val added: Set<String>, val listed: Set<String>)

    /**
     * Of [all] chapter ids, those [behind] you and [open] that [listed] doesn't have are new to you,
     * and so are the open ones of [appended].
     * Every chapter that isn't behind you joins the record, so one appended at the end, which you'll
     * come to in order, is never surfaced; one behind you joins it once surfaced ([surfaced]). With no
     * record yet (null), it starts as every chapter not behind you, so an existing reader still sees
     * one added before the record existed.
     */
    fun of(all: Collection<String>, behind: Set<String>, open: Set<String>, listed: Set<String>?, appended: Set<String> = emptySet()): Result {
        val base = listed ?: all.filterNot { it in behind }.toSet()
        return Result(behind.intersect(open) - base + appended.intersect(open), base + all.filterNot { it in behind || it in appended })
    }

    /**
     * The chapters of one story, in order, added after its last chapter once you'd read that one: a
     * story you'd finished that carries on (Sora's First Term grew from one chapter to eight), so
     * its new chapters are surfaced, not left for you to find. They stay out of [listed] until
     * surfaced. With no record yet, nothing is known to be new.
     */
    fun <C> appended(chapters: List<C>, id: (C) -> String, read: (C) -> Boolean, listed: Set<String>?): List<C> {
        if (listed == null) return emptyList()
        val last = chapters.indexOfLast { id(it) in listed }
        if (last < 0 || !read(chapters[last])) return emptyList()
        return chapters.drop(last + 1).filter { id(it) !in listed }
    }

    /** The record once [ids] have been surfaced. */
    fun surfaced(listed: Set<String>, ids: Collection<String>): Set<String> = listed + ids
}
