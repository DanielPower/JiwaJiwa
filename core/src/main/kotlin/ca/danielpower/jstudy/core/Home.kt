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
    /**
     * Whether it's to be shown as a new chapter: added behind where you'd read to and not pointed out
     * yet ([AddedChapters]), or moved into a story after you'd passed it ([StoryCatalog.movedPast]).
     */
    val added: Boolean = false,
    /** Whether you've read any chapter of its story. */
    val storyRead: Boolean = false,
    /**
     * Whether it's a short read, at most [Library.QUICK_READ_SECONDS] at your reading pace: past the day's time only
     * a short easy read is offered (#1882). Worked out for easy reads only; true when unknown.
     */
    val short: Boolean = true,
) {
    /** Reading it brings no new words and no lesson: an easy read. */
    val easy get() = newWords == 0 && !teachesGrammar
}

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
    NOTHING_NEW,

    /** A chapter the stories added to what you'd passed ([Candidate.added]). */
    ADDED,
}

/** What Home suggests for this session. */
sealed interface NextUp<out T> {
    /**
     * Review [due] cards; [orRead] is a chapter to read instead, if there is one.
     * [backlog] when reviews come first, ahead of the next chapter ([Pace.reviewsLead]); [welcomeBack] when you're back
     * after a break with nothing to read, so they're all there is ([Suggest.next], #1721). [catchUp] when some have waited more than a day ([Suggest.next]'s overdue): today's alone, or
     * yesterday's kept for today, isn't falling behind (#325, #1715).
     */
    data class Review<T>(
        val due: Int,
        val backlog: Boolean,
        val orRead: Candidate<T>?,
        val welcomeBack: Boolean = false,
        val catchUp: Boolean = false,
        /**
         * Not a backlog: the chapter you're on would take you past today's new words, so reviews come first (#1472).
         * Unset when only today's reviews stop the day ([Pace.reviewsTookDay], #1611).
         */
        val nextWouldPass: Boolean = false,
        /** Why reviews lead when it's the day's stop ([DayStop.reason]), so Home names the finish page's reason (#1649). */
        val reason: StopReason? = null,
        /**
         * At the day's stop with no easy read ([orRead] null), the chapter you're on, to read now as a quiet link under
         * the reviews: the next chapter is never locked by the stop, as Good for today offers it too (#1661, #1700).
         */
        val readOn: Candidate<T>? = null,
        /**
         * The reviews a kana sitting leading Home goes on to ([Suggest.kanaFirst]): none past the day's time, where they'd
         * end at once and keep for tomorrow ([Pace.sittingEnds], #1412).
         */
        val afterKana: Int = due,
    ) : NextUp<T> {
        /** The chapter the card offers to read instead, on its "or" line: the easy read, else [readOn]. */
        val offers: Candidate<T>? get() = orRead ?: readOn
    }

    /**
     * Read [chapter]; [orReview] is how many reviews could be done instead. [orRead] is another story's chapter
     * for the "or" line, which then names it rather than the reviews ([Suggest.alongside], #952). [afterKana] is the
     * reviews a kana sitting leading Home goes on to: none before the day's first chapter ([Pace.readFirst], #1412).
     * [welcomeBack] on the first day back after a break ([Suggest.AWAY_DAYS]): reading still comes first, the reviews
     * that waited after it ([Suggest.welcomeBackLine], #1721).
     */
    data class Read<T>(
        val chapter: Candidate<T>,
        val kind: ReadKind,
        val orReview: Int,
        val orRead: Candidate<T>? = null,
        val afterKana: Int = orReview,
        val welcomeBack: Boolean = false,
    ) : NextUp<T>

    /**
     * Good for today: the day's stop ([Pace.today]) came before the chapter you're on, [tomorrow], and nothing is due
     * (#1528). [orRead] is the easy read for the line under the card ([Suggest.easyRead], #1634), which may be
     * [tomorrow] itself; with none it's [tomorrow], to read now, so Home never leaves nothing to tap (#1639). [button] is
     * the finish page's outlined button at the same stop ([DayStop.stopButton]), which Home's lines follow (#1967).
     */
    data class Done<T>(val tomorrow: Candidate<T>, val orRead: Candidate<T>, val button: StopButton = StopButton.NEXT) : NextUp<T> {
        /**
         * The easy read the card offers, "Time left? The Wait has no new words.": [orRead] when the finish page's button
         * is the easy read ([DayStop.easyRead]), so not once the day's time is used, where asking about time left
         * contradicted the reason just given (#1882).
         */
        val easyRead: Candidate<T>? get() = orRead.takeIf { it.easy && button == StopButton.EASY_READ }

        /**
         * Past the day's time, the easy read offered as a plain "or" line with no question, "or read the story “Day Off” · no new
         * words": lighter than tomorrow's chapter, which brings new words. Only a short one ([Candidate.short]); with
         * none, nothing (#1882, Lesson Planner).
         */
        val shortRead: Candidate<T>? get() = orRead.takeIf { it.easy && button != StopButton.EASY_READ && it.short }
    }

    /**
     * Nothing open to read and nothing due, but a story still has [chapter] to read: it's locked, so the
     * story waits there (#800). Home says what it waits on, never "All read".
     */
    data class Waiting<T>(val chapter: T) : NextUp<T>

    /** Every chapter has been read and nothing is due. */
    data object AllRead : NextUp<Nothing>
}

/**
 * Kana practice leading Home's card: [welcomeBack] after a break, and [then] the reviews or chapter to offer
 * after it, if any. [reviews] are the cards due, which the kana go on to in the same sitting (#297, #842), and [ahead]
 * the learning cards that sitting takes as well ([Pace.reviewsAhead]).
 */
data class KanaFirst<out T>(val welcomeBack: Boolean, val then: NextUp<T>?, val reviews: Int = 0, val ahead: Int = 0) {
    /**
     * The cards the kana go on to, as the card names them: [sittingCards], the count the Review tab, its badge and the
     * sitting's header give, so Home's "Kana, then 25 word cards" isn't 22 beside the tab's 25 (#1996). [reviews] alone
     * times them, as [SittingPace.minutes] adds the ones ahead itself.
     */
    val cards: Int get() = sittingCards(reviews, ahead)
}

/** The chapter the day's stop is checked before ([Suggest.stopBefore]), and the stop. */
data class StopBefore<out T>(val chapter: Candidate<T>, val stop: DayStop)

object Suggest {
    /**
     * Reviews first once a chapter is read today ([Pace.reviewsLead]), then the chapter you're
     * on ([current]), unless the day's stop comes before it ([Pace.today]):
     * then reviews, or with none due Good for today, a chapter with nothing new for you ([nothingNew]) beside either.
     * [due] is what a review session would show now; [anyRead] is whether
     * any chapter has been read, for the very first suggestion. Back after
     * [AWAY_DAYS] or more ([daysAway]), reading still comes first (#1721): the card welcomes you back with the chapter,
     * and the reviews that waited lead after it as on any day, a day's time of them at a time ([Pace.sittingEnds]).
     * Leading with them had a 20-minute learner spend the whole first day back on 207 of them with nothing read. With
     * nothing to read, they lead, welcomed back, as before. [overdue] is whether any review has waited more than a day (#1715).
     * [waiting] is a story's locked next chapter, for when there's nothing else ([NextUp.Waiting]).
     * [alongside] is the chapter the "or" line names under [current] ([Suggest.alongside]).
     */
    fun <T> next(
        pace: Pace,
        due: Int,
        current: Candidate<T>?,
        nothingNew: Candidate<T>?,
        anyRead: Boolean,
        daysAway: Int = 0,
        overdue: Boolean = false,
        waiting: T? = null,
        alongside: Candidate<T>? = null,
    ): NextUp<T> {
        // The day's stop, as the end page reads it ([Pace.today], #1529), before the chapter [stopBefore] picks.
        val subject = stopBefore(pace, due, current, nothingNew)
        val here = subject?.chapter
        val stop = subject?.stop
        val fits = here?.takeIf { stop?.homeLead == StopLead.NEXT }
        val back = daysAway >= AWAY_DAYS
        // Past the day's time a kana sitting goes on to no cards: they'd end at once (#1412).
        val afterTime = if (pace.sittingEnds) 0 else due
        // At the day's stop the reviews are the stop's card even with a backlog, so the stop holds on Home as it does on
        // the finish page (#1620): timed, half the day's 20 minutes is about the 20 words a day just started (#1655).
        val atStop = here != null && fits == null
        // Short of it, once a chapter is read today, any reviews due lead, sized in minutes, the next chapter the "or" line
        // (#1714): waiting for a pile left whole days with no word reviewed. Before the first, reading comes first (#1412).
        // A return is never past the day's first chapter: today has nothing done yet ([daysAway]), so it doesn't come here.
        if ((pace.backlog || pace.reviewsLead(due)) && !atStop && due > 0) {
            return NextUp.Review(due, backlog = true, orRead = fits ?: nothingNew, catchUp = overdue, afterKana = afterTime)
        }
        // Before the day's first chapter the kana sitting stops at the kana, and the chapter comes before the cards (#1412);
        // so it does once the day's time is used, as a sitting of cards would end at once ([Pace.sittingEnds]).
        val afterKana = if (pace.readFirst || pace.sittingEnds) 0 else due
        // A pile waiting on that chapter is named under it, in place of the story alongside, so it's never out of sight.
        val aside = alongside?.takeIf { it.item != fits?.item && !pace.pile }
        if (fits != null) return NextUp.Read(fits, kind(fits, anyRead), due, aside, afterKana, welcomeBack = back)
        // At the stop: reviews if any are due, else Good for today with tomorrow's chapter. A chapter with nothing new
        // is the "or" line, not the card (#1528); with none, tomorrow's chapter is, to read now, as it's never locked (#1639).
        if (here != null && stop != null) {
            return if (stop.homeLead == StopLead.REVIEWS) {
                NextUp.Review(
                    due,
                    backlog = false,
                    orRead = nothingNew,
                    nextWouldPass = stop.passes,
                    reason = stop.reason,
                    readOn = here.takeIf { nothingNew == null },
                )
            } else {
                val easy = easyRead(here, nothingNew)
                // A short read that isn't tomorrow's chapter itself: that one is Next already, as on the finish page.
                val short = easy != null && easy.easy && easy.short && easy.item != here.item
                NextUp.Done(here, easy ?: here, stop.stopButton(easyReadOpen = easy != null, shortReadOpen = short) ?: StopButton.NEXT)
            }
        }
        if (nothingNew != null) return NextUp.Read(nothingNew, ReadKind.NOTHING_NEW, due, afterKana = afterKana, welcomeBack = back)
        // Back with nothing to read, the reviews are all there is: they lead, welcomed back, as before (#1721).
        if (due > 0) return NextUp.Review(due, backlog = back, orRead = null, welcomeBack = back, afterKana = afterTime)
        return if (waiting != null) NextUp.Waiting(waiting) else NextUp.AllRead
    }

    /**
     * The chapter the day's stop is checked before, and that stop ([Pace.today]): the chapter you're on ([current]), else,
     * with only an easy read open ([nothingNew]), that read once the day's time is used, as the time stops before any
     * chapter (#1905), so it's tomorrow's. Home ([next]), the finish page's Next and the stop's record all read it, so
     * none of them checks only [current] and misses a stop Home shows (#1928). Null with neither.
     */
    fun <T> stopBefore(pace: Pace, due: Int, current: Candidate<T>?, nothingNew: Candidate<T>?): StopBefore<T>? {
        val here = current ?: nothingNew?.takeIf { pace.today(0, due = due).reason == StopReason.REVIEWS } ?: return null
        return StopBefore(here, pace.today(here.newWords, due = due))
    }

    /**
     * The one easy read offered at the day's stop (#1634), by Home's Good for today and the end page alike: another
     * story's chapter with nothing new ([nothingNew]), else the chapter you're on ([current]) when it's one. Never
     * one with a new word or a lesson, as both screens say it has no new words.
     */
    fun <T> easyRead(current: Candidate<T>?, nothingNew: Candidate<T>?): Candidate<T>? = nothingNew ?: current?.takeIf { it.easy }

    /**
     * The chapter the day's reviews wait for (#1944): Home's card, [next], when it leads with a chapter before the day's
     * first is read ([Pace.readFirst]), so the Review tab leads with it too, the reviews its quieter choice, and its badge
     * isn't a call to review. Once a chapter is read today, null: the tab leads with the reviews, as Home does then. Null
     * too when Home leads with the reviews, as it does with nothing to read.
     */
    fun <T> readsBeforeReviews(next: NextUp<T>, pace: Pace): Candidate<T>? = (next as? NextUp.Read)?.chapter?.takeIf { pace.readFirst }

    /**
     * Home's card while kana are due: kana practice comes first, headed
     * "Welcome back" after a break ([AWAY_DAYS], as for reviews), and [next]'s
     * reviews or chapter is the step offered after it, so neither drops out.
     * Reviews due under a chapter come after the kana, as Start studying runs them, once a chapter is read today
     * ([NextUp.Read.afterKana], #1412). The learning cards the sitting takes ahead come from [pace], as every other
     * count of the sitting's cards does ([KanaFirst.cards], #1996); Home passes its own, and with none, none are ahead.
     */
    fun <T> kanaFirst(next: NextUp<T>, daysAway: Int, pace: Pace? = null): KanaFirst<T> =
        KanaFirst(
            welcomeBack = daysAway >= AWAY_DAYS,
            then = next.takeIf { it is NextUp.Review || it is NextUp.Read || it is NextUp.Done },
            reviews = when (next) {
                is NextUp.Read -> next.afterKana
                // Reviews leading go on after the kana in the same sitting (#842), unless past the day's time (#1412).
                is NextUp.Review -> next.afterKana
                else -> 0
            },
            ahead = pace?.reviewsAhead ?: 0,
        )

    /**
     * About how long a sitting of [kana] and then [cards] review cards takes, in whole minutes: the time
     * Home's card gives for the one tap that runs both (#842), at your own [pace] (#927), with each card
     * answered as often as its learning steps and your misses make it, from [due] (#1114).
     */
    fun sittingMinutes(kana: KanaCounts, cards: Int, pace: SittingPace = SittingPace.DEFAULT, due: CardsDue = CardsDue()): Int =
        pace.minutes(kana, cards, due)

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
     * (#282). A story you've started keeps its next chapter while at most
     * [CLOSING] are left, new or not: finishing it is the reward (#344). With
     * nothing new anywhere, it's the next chapter as before. A story's chapters
     * come in order (#800): it offers only its first unread chapter, and when
     * that one is locked the story waits and another is tried. For a grammar
     * lock ([waits]) that's the open chapter that brings in what it waits on
     * ([via]), when it's in another story and that story's first unread (#534). Stories are tried in [order], indexes into [stories]: the library's as
     * [Library.rank] puts them, so with nothing open on the main line it's the library's best for you (#707).
     */
    fun <C> current(
        stories: List<List<C>>,
        start: PathStart,
        open: (C) -> Boolean,
        read: (C) -> Boolean,
        last: Int?,
        resumed: C?,
        new: (C) -> Boolean = { true },
        branch: (Int) -> Boolean = { false },
        waits: (C) -> Boolean = { false },
        via: (C) -> C? = { null },
        order: List<Int> = stories.indices.toList(),
        passed: (C) -> Boolean = { false },
    ): C? {
        fun unread(s: Int) = stories[s].withIndex().filter { (c, ch) -> !start.before(s, c) && !read(ch) }.map { it.value }
        // A chapter a grammar lock points to only when its own story would offer it: its first unread (#800).
        fun leads(c: C) = stories.indices.any { s -> unread(s).firstOrNull { open(it) || !passed(it) } == c }
        fun next(s: Int) = firstOpen(unread(s), stories[s], open, waits, passed) { c -> via(c)?.takeIf(::leads) }
        // A locked chapter is locked for what it brings, so [new] counts it.
        fun fresh(s: Int) = unread(s).let { left -> left.any(new) || left.size <= CLOSING && stories[s].any(read) }
        fun pick(all: Boolean): C? =
            last?.takeIf { all || fresh(it) }?.let(::next)
                ?: mainLineFirst(order.filter { all || fresh(it) }, branch).firstNotNullOfOrNull(::next)
        return resumed ?: pick(all = false) ?: pick(all = true)
    }

    /**
     * The chapter Home's "or" line names under its [lead] (#952), so the main line is always one of the two:
     * under a library story, the main line's next ([mainLine], worked out only then); under the main line, the
     * library story you've set [aside] (one you opened and left without reading a chapter, or the one you read
     * last), so dropping it never hides where you were, and reading on never hides it.
     */
    fun <C> alongside(lead: C?, library: (C) -> Boolean, aside: C?, mainLine: () -> C?): C? = when {
        lead == null -> null
        library(lead) -> mainLine()
        else -> aside?.takeIf { it != lead }
    }

    /**
     * Whether Home carries on with [resumed], a chapter left part way (#952): always on the main line, but in a
     * [library] story only once it's [started] (a chapter of it read). One merely opened and left is a look, not
     * a choice: it waits on the "or" line ([alongside]) while the story you were reading leads.
     */
    fun <C> carriesOn(resumed: C, library: (C) -> Boolean, started: (C) -> Boolean): Boolean = !library(resumed) || started(resumed)

    /** [stories] with the main line ahead of the branches off it, each in the order they came (#516). */
    fun <T> mainLineFirst(stories: List<T>, branch: (T) -> Boolean): List<T> =
        stories.partition { !branch(it) }.let { (main, branches) -> main + branches }

    /** Where a chapter's end page goes once its story ([here]) has no next: the first other [open] one, main line first (#516). */
    fun <T> otherStory(stories: List<T>, here: (T) -> Boolean, open: (T) -> Boolean, branch: (T) -> Boolean): T? =
        mainLineFirst(stories.filter { !here(it) && open(it) }, branch).firstOrNull()

    /**
     * Kana warm-ups a day takes before Home says that's enough (#1147): the vowels and the k and s rows, 15
     * kana. A second day reads the other two, then the stories begin.
     */
    const val WARM_UPS_A_DAY = 3

    /**
     * The warm-up Home's card would offer as [next], when [readToday] warm-ups are read today already: the
     * card says "Good for today" instead, with the warm-up as its quieter second choice, so nothing waits.
     * Not one you opened and left: carrying on with it is finishing, not more. Today's new kana past the day's
     * allowance ([pastAllowance], [KanaState.allowance]) say so too, however few warm-ups that took (#1198).
     * Past the last warm-up the stop holds for the chapter after them on a day that read any (#1597): the learner
     * who read all five on day one has done the most, and is told to stop too. A day that read none, or too few
     * to stop, goes on to the stories as before.
     *
     * Reviews leading only because a chapter is read today ([Pace.reviewsLead], #1714), not a pile ([pile]) or a return,
     * give way to it, as the finish page's Good for today holds over them: the chapter they offer is the one checked.
     */
    fun <T> warmUpsDone(next: NextUp<T>, warmUp: (T) -> Boolean, readToday: Int, pastAllowance: Boolean = false, pile: Boolean = true): T? {
        val chapter = when (next) {
            is NextUp.Read -> next.chapter.takeIf { next.kind != ReadKind.CONTINUE }
            is NextUp.Review -> next.orRead.takeIf { next.backlog && !next.welcomeBack && !pile }?.takeIf { unfinished(it) == null }
            else -> null
        } ?: return null
        if (readToday < WARM_UPS_A_DAY && !pastAllowance) return null
        return chapter.item.takeIf { warmUp(it) || readToday > 0 }
    }

    /**
     * The line under the welcome-back chapter (#1721), or under the kana leading it: the reviews that waited come after
     * it, counted as every screen counts a sitting ([Pace.sittingCards]); "about", as reading the chapter first counts
     * some of them as reviewed and starts new ones. They're "spread over the next few days" only when they'd take longer
     * than the day's time left ([Pace.reviewsOutlastDay], #1763). No number of days, which turns on how many you answer
     * and miss. Reviews past today's review limit ([Pace.reviewsOverLimit]), which no sitting today takes, are named
     * apart, "and 45 more past today's limit" (#1826), as every screen names them ([overLimitCount], #1889): the count
     * alone left them out. Null with none due.
     */
    fun welcomeBackLine(pace: Pace): String? {
        val cards = pace.sittingCards
        if (cards <= 0) return null
        val reviews = if (cards == 1) "1 review comes" else "About $cards reviews come"
        val over = pace.reviewsOverLimit
        val whenDone = when {
            over > 0 -> "and ${overLimitCount(over)}"
            pace.reviewsOutlastDay -> "spread over the next few days"
            else -> "later today"
        }
        return "$reviews after, $whenDone."
    }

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
     * Where a chapter's end page goes next in its story: the story's first chapter you haven't [read],
     * when it's open, or null. Never one you've read (#374): after re-reading an earlier chapter, or
     * reading one added behind you, it's where you'd got to, not a step back. Whatever chapter was just
     * read, so Next and Home agree even with chapters read out of order, as after a restore (#800). A
     * locked one is never skipped for a later one: the story waits, and Next is another story. For a
     * grammar lock ([waits]) that's the open chapter that brings in what it waits on ([via], the lock
     * sheet's first) when it's in another story (#534), else null, for the caller's next story. [via]
     * gives only a chapter its story would offer itself, its first unread. One added behind you ([passed])
     * is offered when open and passed over when locked.
     */
    fun <T> after(
        chapters: List<T>,
        open: (T) -> Boolean,
        read: (T) -> Boolean,
        waits: (T) -> Boolean = { false },
        via: (T) -> T? = { null },
        passed: (T) -> Boolean = { false },
    ): T? = firstOpen(chapters.filter { !read(it) }, chapters, open, waits, passed, via)

    /**
     * The first of [unread], a story's chapters in reading order, when it's [open]. Locked, the story
     * waits: a later chapter would tell it out of order and open lessons in the wrong place (#800). When
     * grammar locks it ([waits]), what [via] gives for it, unless that's in the same [story]. A locked
     * one added behind you ([passed]) is passed over.
     */
    private fun <T> firstOpen(unread: List<T>, story: List<T>, open: (T) -> Boolean, waits: (T) -> Boolean, passed: (T) -> Boolean, via: (T) -> T?): T? {
        for (c in unread) {
            if (open(c)) return c
            if (passed(c)) continue
            return if (waits(c)) via(c)?.takeIf { it !in story } else null
        }
        return null
    }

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
 * Home's "or New story: …" line (#493, #937): a library story you could start is named for the rest of that
 * study day, so someone who only uses Home hears of it without it taking the main chapter's place. Each day
 * names the best one not named yet, and once every open one has been, the round starts again from the top.
 */
object BranchMention {
    /**
     * [shown] is the story named on [day]; [covered], those named this round, which wait until every open one
     * has had a day. Only stories Home named go in it (#937: marking every open one stopped the line for good).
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
     * "Nothing new" one, and not while kana practice leads instead ([kanaLeads]). Reviews come first (#937):
     * while any are due the card keeps "or review N due", and the story is named once they're done. The
     * other cards keep their own line, as does one naming another story's chapter ([NextUp.Read.orRead],
     * #952): the main line, or a story you set aside.
     */
    fun fits(next: NextUp<*>, kanaLeads: Boolean): Boolean =
        !kanaLeads && next is NextUp.Read && next.kind != ReadKind.NOTHING_NEW && next.orRead == null && next.orReview == 0

    /**
     * Which of the [open] library stories (ids of those you could start, the one to name first at the head)
     * the line names on [today]. [card] is the story the card itself suggests, which needs no second mention.
     */
    fun of(open: List<String>, card: String, today: Long, record: Record?): Result {
        val others = open.filter { it != card }
        // One a day, kept all day whatever the ranking does; started or on the card since, it isn't replaced.
        if (record != null && record.day == today) return Result(record.shown.takeIf { it in others }, record)
        val covered = record?.covered.orEmpty()
        others.firstOrNull { it !in covered }?.let { return Result(it, Record(today, it, covered + it)) }
        // Every open one has had its day: a new round, from the top, but not with the story named last.
        val pick = others.firstOrNull { it != record?.shown } ?: others.firstOrNull() ?: return Result(null, record)
        return Result(pick, Record(today, pick, setOf(pick)))
    }
}

// ------------------------------------------------------------ the library

/** A library story as Read and Home's "or" line rank it ([Library.rank], #684). */
data class LibraryStory(
    val id: String,
    /** Its genre ids, the primary first. */
    val genres: List<String>,
    val earlyTier: Boolean,
    val setInFoundation: Boolean,
    /** Part way through: a chapter read or left part way, and not finished. */
    val started: Boolean,
    val finished: Boolean,
    /** Its next open chapter has nothing new to learn. */
    val nothingNew: Boolean,
    /** New words in its next open chapter. */
    val newWords: Int,
    /** Its place in the stories' listing; a later one was added more recently. */
    val order: Int,
    /** When a chapter of it was last read, or left part way (the latest); 0 for never. */
    val lastRead: Long = 0,
    /** When its first chapter opened for you, as [Library.justOpened] goes by; null when not known. */
    val openedAt: Long? = null,
    /** The chapter it starts from (`from`) is still ahead of you: not read, nor at your level (#1072). */
    val ahead: Boolean = false,
)

/** A chapter with nothing new to learn, as [Library.nothingNew] ranks it. */
data class NothingNewOption(
    val id: String,
    /** In the story you're reading: the one you left part way, else the one you read last. */
    val reading: Boolean,
    /** In a story with a chapter read. */
    val started: Boolean,
    /** In a library story, not on the main line. */
    val library: Boolean,
    /** Its story's genres: a library story's, none on the path. */
    val genres: List<String>,
    /** Its running words, for the shortest first. */
    val running: Int,
    /** Its story's place in the listing. */
    val order: Int,
    /**
     * Where a library story's `from` is on the path, a later chapter higher, once you've reached it (read, at your
     * level or passed over); null when it has none or it's still ahead. The nearest reached ranks first (#1828).
     */
    val from: Int? = null,
)

object Library {
    /** Library cards shown before the foundation's end, before the rest fold away. */
    const val FIRST = 3

    /** Cards each genre chip shows before "More". */
    const val SHOWN = 5

    /** Chips appear once more than this many library stories are open, past the foundation's end. */
    const val CHIPS_PAST = 6

    /** The most chapters a short read has ([shortRead]). */
    const val SHORT_READ = 3

    /**
     * A short read (#1128): a library story set in the foundation's scenes, of at most [SHORT_READ] chapters
     * (most have one). Read folds them away under their own "Short reads" so they don't bury the longer
     * stories; a serial written for the library is never one, however short.
     */
    fun shortRead(series: PathSeries): Boolean =
        series.kind == StoryKind.LIBRARY && series.setInFoundation && series.chapters.size <= SHORT_READ

    /** How long a story that opened stays near the top of the library with its "New" mark (#904). */
    const val JUST_OPENED_MS = 3L * 24 * 60 * 60 * 1000

    /** Whether a story whose first chapter opened at [openedAt] did so in the last [JUST_OPENED_MS] before [now]. */
    fun justOpened(openedAt: Long?, now: Long): Boolean =
        openedAt != null && openedAt > 0 && now - openedAt in 0 until JUST_OPENED_MS

    /** Whether a story is marked "New" and ranks by it: it [justOpened], and its `from` isn't still [ahead] (#1109). */
    fun isNew(openedAt: Long?, now: Long, ahead: Boolean): Boolean = !ahead && justOpened(openedAt, now)

    /**
     * [stories] in the order Read lists them and Home's "or" line picks from: the ones you're reading, the
     * latest first; then the stories written for the library (before the foundation's end, the early tier
     * only), then those set in the foundation that bring something new, then the rest, which are mostly
     * short reads with nothing new. In each, a story in a genre you [liked] comes first, then one whose `from`
     * you've reached before one written for later on the path ([LibraryStory.ahead], #1072), then one with
     * something new, then fewer new words, then the newest. Finished ones go last, the latest read first.
     * Liking only ranks: nothing is left out (#684). Given [now], a fresh story that [isNew] comes right after
     * the ones you're reading, the latest opened first and those that opened together as the rest rank (#1057), so the
     * end page's "Now open in your Library" finds it near the top for a few days (#904); Home's pick doesn't pass it,
     * so what Home offers doesn't change.
     */
    fun rank(stories: List<LibraryStory>, liked: Set<String>, pastFoundation: Boolean, now: Long? = null): List<LibraryStory> {
        val (finished, unfinished) = stories.partition { it.finished }
        val (started, notStarted) = unfinished.partition { it.started }
        val (opened, fresh) = notStarted.partition { now != null && isNew(it.openedAt, now, it.ahead) }
        fun shelf(s: LibraryStory) = when {
            !s.setInFoundation && (pastFoundation || s.earlyTier) -> 0
            s.setInFoundation && !s.nothingNew -> 1
            else -> 2
        }
        val order = compareBy<LibraryStory>(
            { shelf(it) },
            { if (it.genres.any(liked::contains)) 0 else 1 },
            { if (it.ahead) 1 else 0 },
            { if (it.nothingNew) 1 else 0 },
            { it.newWords },
        ).thenByDescending { it.order }
        // Stories that opened together (the end of the foundation opens many at once) go by fit among themselves,
        // so the genres you like still lead (#1057).
        val latest = compareByDescending<LibraryStory> { it.openedAt }.then(order)
        return started.sortedByDescending { it.lastRead } + opened.sortedWith(latest) + fresh.sortedWith(order) + finished.sortedByDescending { it.lastRead }
    }

    /**
     * Of the [ranked] stories, those Home's "or" line may name as a new story: not started, and written for
     * the library, so never one set in the foundation's scenes; before the foundation's end, only the early
     * tier (#684). The caller keeps only those whose first chapter is open.
     */
    fun offers(ranked: List<LibraryStory>, pastFoundation: Boolean): List<LibraryStory> =
        ranked.filter { !it.started && !it.finished && !it.setInFoundation && (pastFoundation || it.earlyTier) }

    /**
     * The chapters with nothing new to learn, best first, as Home picks one and Read lists them (#707): the
     * story you're reading, then others you've started, then the main line's in path order, so a later story
     * never gives away what comes before it (#516), then the library's: the one written for where you are, its
     * `from` the latest you've reached, first, then earlier ones, then those still ahead or with none (#1828: past
     * the foundation, the first beginner stories had led); among those from one point, a genre you [liked], then
     * the shortest, then story order. Each is an open story's next unread chapter, never one part way into a
     * story not started.
     */
    fun nothingNew(options: List<NothingNewOption>, liked: Set<String>): List<NothingNewOption> =
        options.sortedWith(
            compareBy<NothingNewOption>(
                { if (it.reading) 0 else 1 },
                { if (it.started) 0 else 1 },
                { if (it.library) 1 else 0 },
                // A reached `from` is a path index, 0 or more, so none or one still ahead (-1) goes after them all.
                { if (it.library) -(it.from ?: -1) else 0 },
                { if (it.library && it.genres.any(liked::contains)) 0 else 1 },
                { if (it.library) it.running else 0 },
                { it.order },
            ),
        )

    /** The least time a single easy read is picked for ([quickRead]): past the day's time, or nearly, a short one still fits. */
    const val QUICK_READ_SECONDS = 5 * 60.0

    /**
     * The seconds a single easy read may take ([quickRead]): what's left of the day's time ([Pace.dayMinutes] less
     * [Pace.minutesToday]), at least [QUICK_READ_SECONDS]; with the guide off, [QUICK_READ_SECONDS], as a single easy
     * read is still meant to be short (the order alone named a 25-minute chapter there).
     */
    fun quickReadBudget(pace: Pace): Double =
        if (pace.dayMinutes > 0) maxOf(QUICK_READ_SECONDS, (pace.dayMinutes - pace.minutesToday) * 60) else QUICK_READ_SECONDS

    /**
     * The one easy read Home's "Time left?" and the finish page name, from the [ranked] chapters with nothing new
     * ([nothingNew]'s order): the first whose [seconds] fit the [budget] ([quickReadBudget]), else the one with the
     * fewest [running] words. The order alone named chapters of 20 minutes and more, mostly after the day's time was
     * used, where the line promises a small extra (#1828). Read's Easy reads keep the whole order.
     */
    fun <T> quickRead(ranked: List<T>, budget: Double, seconds: (T) -> Double, running: (T) -> Int): T? =
        ranked.firstOrNull { seconds(it) <= budget } ?: ranked.minByOrNull(running)

    /** The genres liked, as saved: comma-separated ids. */
    fun parseLiked(value: String?): Set<String> = value?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    fun formatLiked(liked: Collection<String>): String = liked.joinToString(",")
}

// ------------------------------------------------------------ words over time

/** How many words had been seen (started), known and mastered by the end of [day]. Each count includes the next. */
data class WordDay(val day: Long, val seen: Int, val known: Int, val mastered: Int)

/** A recognition review's mastery change, on the study day it happened. */
data class MasteryChange(val wordId: Long, val day: Long, val before: Int, val after: Int, val kind: LogKind = LogKind.ANSWER)

/** A word with a recognition card that isn't new: its first day (null for older ones), mastery now and how it began. */
/** [cardId] orders the words started on one day: a later card is a later start (#1398). */
data class StartedWord(val wordId: Long, val introducedDay: Long?, val mastery: Int, val source: StartSource, val cardId: Long = 0)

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
     * imported weren't met here, so a fill isn't the week's progress: an
     * imported word is left out until first answered or read here, and a
     * level's word until first answered, as reading shows hundreds of them
     * (#1187). Each counts from that day.
     */
    fun met(words: List<StartedWord>, changes: List<MasteryChange>): Map<Long, Long?> = WordReplay.of(words, changes).met()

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
    fun days(started: Map<Long, Long?>, mastery: Map<Long, Int>, changes: List<MasteryChange>, from: Long, to: Long): List<WordDay> =
        WordReplay.of(started.map { (id, day) -> StartedWord(id, day, mastery[id] ?: 0, StartSource.STORY) }, changes).days(mastery, from, to)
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
    /**
     * Study days in a row, ending today, or the last study day while the streak still holds (#1943). One missed day
     * is a rest day and keeps it: the count holds through it, and the rest day adds nothing. Two missed days in a
     * row end it, so on the third day with nothing done it's 0, which Home never shows as a number ([note]).
     */
    fun current(days: Set<Long>, today: Long): Int {
        var day = when {
            today in days -> today
            today - 1 in days -> today - 1
            today - 2 in days -> today - 2
            else -> return 0
        }
        var count = 0
        while (true) {
            count++
            day = when {
                day - 1 in days -> day - 1
                day - 2 in days -> day - 2
                else -> return count
            }
        }
    }

    /** Whether yesterday was missed and the streak kept through it: a study day before it, still in the run. */
    fun restedYesterday(days: Set<Long>, today: Long): Boolean = today - 1 !in days && today - 2 in days

    /**
     * The quiet line under Home's streak week, or null with nothing to say: yesterday's rest day while the streak
     * holds through it, and once it's ended (or before the first study day) a fresh start in place of "0 days".
     */
    fun note(days: Set<Long>, today: Long): String? = when {
        current(days, today) == 0 -> if (days.isEmpty()) "Start a streak today." else "Start a new streak today."
        restedYesterday(days, today) -> "Yesterday was a rest day. One rest day won't break your streak."
        else -> null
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

// ------------------------------------------------------------ what a chapter finished

/** What reading a chapter for the first time finished, for its end page to say so (#951). */
enum class Finished {
    /** Its story: every chapter of it now read. */
    STORY,

    /** Its story, and with it every story on the path (the foundation and core): the library is where reading goes on. */
    PATH,

    /**
     * Its story, and with it the foundation, the N5 stories (#1486): the end of the intro path, said once. Only the chapter
     * that does it, so a learner whose foundation was at their level, or passed over, isn't told on a later read.
     */
    FOUNDATION;

    companion object {
        /**
         * What finishing [storyId] for the first time ([firstRead]) finished, from [path] as it is after: null for a
         * chapter that leaves its story with more to read, a one-chapter story (its page already says "The end"), or
         * a chapter read again. Chapters at your level you haven't read don't hold the path open, as they don't Home, nor do
         * chapters Home passes over ([SeriesEntry.passedOver], #1294).
         */
        fun of(path: List<SeriesEntry>, storyId: String, firstRead: Boolean): Finished? {
            if (!firstRead) return null
            val here = path.firstOrNull { s -> s.chapters.any { it.chapter.story.id == storyId } } ?: return null
            fun main(s: SeriesEntry) = s.series.kind == StoryKind.FOUNDATION || s.series.kind == StoryKind.CORE
            // Chapters Home passes over count as done here too (#1294), or a learner they're left to never gets here.
            fun done(s: SeriesEntry, c: ChapterEntry) = c.read || c.atLevel && !c.added || c.keptDone || s.passedOver
            val pathDone = main(here) && path.filter(::main).all { s -> s.chapters.all { done(s, it) } }
            // The foundation done now, and not before this chapter was: the same checkpoint the library's `foundation-end` is.
            val foundation = path.filter { it.series.kind == StoryKind.FOUNDATION }
            fun foundationDone(without: String?) = foundation.isNotEmpty() &&
                foundation.all { s -> s.chapters.all { c -> if (c.chapter.story.id == without) c.atLevel && !c.added || c.keptDone || s.passedOver else done(s, c) } }
            return when {
                pathDone -> PATH
                here.series.kind == StoryKind.FOUNDATION && foundationDone(null) && !foundationDone(storyId) -> FOUNDATION
                here.chapters.any { !it.read } || here.series.single -> null
                else -> STORY
            }
        }
    }
}

/**
 * What the end page of the chapter that finishes the foundation ([Finished.FOUNDATION]) and Home after it say (#1486):
 * the N5 stories done, what the learner did in them ([StoryTotals], from their own record) and what the path offers next.
 * [levels] is whether JLPT levels are shown (#90): without, the N5 stories are the beginner stories, as setup names N5.
 */
data class FoundationDone(val totals: StoryTotals, val next: String?, val levels: Boolean) {
    /** "N5 stories done". */
    val title get() = title(levels)

    /** "You've read the whole N5 path: 190 chapters, 40 lessons and 1,050 words from the N5 stories." */
    val line get() = "You've read the whole ${if (levels) "N5" else "beginner"} path: $counted."

    /**
     * "190 chapters, 40 lessons and 1,050 words from the N5 stories", a zero part left out. The words say where
     * they're from, as Home's Words box counts every word seen, a few more, right under this (#1533).
     */
    val counted: String get() {
        fun n(c: Int, one: String, many: String) = "${"%,d".format(java.util.Locale.ROOT, c)} ${if (c == 1) one else many}"
        val parts = listOfNotNull(
            n(totals.chapters, "chapter", "chapters"),
            totals.lessons.takeIf { it > 0 }?.let { n(it, "lesson", "lessons") },
            totals.words.takeIf { it > 0 }?.let { "${n(it, "word", "words")} from the ${if (levels) "N5" else "beginner"} stories" },
        )
        return if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }

    /**
     * What comes next: the path's [next] story, the first of the core's (N4) still to read, and the Library; with the
     * core read too, only the Library. Nothing promises stories not written yet.
     */
    val nextLine: String get() = when {
        next == null -> "From here, read what you like from the Library."
        levels -> "Next, $next starts the N4 stories, and the Library has more to read whenever you like."
        else -> "Next, the path goes on with $next, and the Library has more to read whenever you like."
    }

    companion object {
        /** "N5 stories done", or "Beginner stories done" without JLPT [levels] shown. */
        fun title(levels: Boolean) = "${if (levels) "N5" else "Beginner"} stories done"

        /** The first core story in [path] with a chapter still to read, by title: what the path offers after the foundation. */
        fun nextStory(path: List<SeriesEntry>): String? =
            path.firstOrNull { s -> s.series.kind == StoryKind.CORE && s.chapters.any { !it.read && !(it.atLevel && !it.added) && !it.keptDone } && !s.passedOver }?.series?.title
    }
}

/**
 * What a whole story did for this learner, for the end page of its last chapter (#1322): its [chapters], the [words]
 * they started and the [lessons] they opened (both counted from the learner's own record, not the story's), and for
 * the warm-ups the [kana] that were new to them.
 */
data class StoryTotals(val chapters: Int, val lessons: Int = 0, val kana: Int = 0, val words: Int = 0) {
    /** "Your first 25 kana", or "15 chapters · 38 words · 8 lessons" with a zero part left out. */
    fun line(): String {
        if (kana > 0) return "Your first $kana kana"
        fun n(c: Int, one: String, many: String) = "$c ${if (c == 1) one else many}"
        return listOfNotNull(
            n(chapters, "chapter", "chapters"),
            words.takeIf { it > 0 }?.let { n(it, "word", "words") },
            lessons.takeIf { it > 0 }?.let { n(it, "lesson", "lessons") },
        ).joinToString(" · ")
    }

    companion object {
        /**
         * The words a story started: those its chapters use ([own]) that the learner started by reading ([startedByStory]),
         * not counting any in chapters they read before it ([earlier], from [readBefore]), as those started them.
         */
        fun wordsStarted(own: Collection<Long>, earlier: Set<Long>, startedByStory: Set<Long>): Int =
            own.toSet().count { it in startedByStory && it !in earlier }

        /**
         * The words of the chapters read before the story's first was, by read time ([readAt], by chapter id): the order the
         * learner read in, not the catalog's. [wordsOf] gives a chapter's words; the story's own chapters ([own]) are never "before".
         */
        fun readBefore(readAt: Map<String, Long>, own: Set<String>, wordsOf: (String) -> Collection<Long>): Set<Long> {
            val first = own.mapNotNull { readAt[it] }.minOrNull() ?: Long.MAX_VALUE
            return readAt.filter { (id, at) -> id !in own && at < first }.keys.flatMapTo(HashSet()) { wordsOf(it) }
        }
    }
}
