package ca.danielpower.jstudy.core

import kotlin.random.Random

data class StudySettings(
    /**
     * New words a day before the app suggests reading something with
     * nothing new, or reviewing. A suggestion, never a lock. Unlocked
     * production cards in reviews fill what's left of it.
     */
    val newPerDay: Int = 20,
    /**
     * About how long a day's study is, in minutes; 0 for no guide. A day whose kana, word cards and reading take it,
     * with something read, is a full day ([Pace.reviewsTookDay], #1655), and reviews due that would take half of it
     * come first ([Pace.backlog]). Until #1655 it was "Suggest catching up at", a count of reviews due, saved under
     * another key, so an old count isn't read as minutes.
     */
    val dayMinutes: Int = 20,
    val reviewCap: Int = 200,
    val rolloverHour: Int = 4,
) {
    init {
        require(newPerDay >= 0 && dayMinutes >= 0 && reviewCap >= 0)
        require(rolloverHour in 0..23)
    }
}

/**
 * Today's new words against the daily limit, the reviews waiting and how long today's practice has taken
 * ([minutesToday]). It only shapes suggestions: nothing is locked by it.
 */
data class Pace(
    val newToday: Int,
    val limit: Int,
    val reviewsDue: Int,
    /** [StudySettings.dayMinutes], in minutes. */
    val dayMinutes: Int,
    /**
     * Minutes today's kana practice, word-card answers and reading took as you spent them, each answer and page capped
     * so an idle screen doesn't count, with Home's rates only for what wasn't timed ([SittingPace.spentToday], #1694).
     */
    val minutesToday: Double = 0.0,
    /** Whether the day's soft stop ([stopsBefore]) has already come today: it then holds until tomorrow (#1620). */
    val stopShown: Boolean = false,
    /**
     * Minutes the [reviewsDue] would take, as Home's reviews card times them ([SittingPace.seconds]); unset, at the
     * first rates ([SittingPace.DEFAULT]), so a copy with other reviews due is timed afresh.
     */
    val dueMinutes: Double? = null,
    /** Whether a chapter has been finished today: a day with no reading is never a full day (#1655). */
    val readToday: Boolean = false,
    /** Learning cards not due yet that a sitting started now takes as well ([CardsDue.ahead]): mostly the words just read, later today's too (#1705). */
    val reviewsAhead: Int = 0,
    /** Keep reviewing was chosen today at a sitting's end ([sittingEnds]): the day's time no longer ends one. */
    val keepReviewing: Boolean = false,
    /** Seconds a card answer takes you ([SittingPace.cardSeconds]), with [secondsLeft] for the sitting's plan. */
    val cardSeconds: Double = SittingPace.DEFAULT.cardSeconds,
    /**
     * A word card has been answered since the last chapter finished today: the reviews after it are done, or begun, so the
     * next chapter leads again ([reviewsLead]), and a card left for later isn't put back in front of it a minute on.
     */
    val reviewedSinceRead: Boolean = false,
    /** Of the [reviewsAhead], those due past the next few minutes, later today ([StudySession.ComingDue.later], #1717). */
    val aheadLater: Int = 0,
    /**
     * Reviews due past today's review limit ([StudySettings.reviewCap]). No sitting today takes them, so no count of
     * cards has them, but the lines that say what waits name them apart ([overLimit], #1826).
     */
    val reviewsOverLimit: Int = 0,
    /**
     * About how many minutes the sitting that takes the [reviewsOverLimit] takes at your pace ([SittingPace.minutes]): the
     * learning cards it asks too ([pastLimitCards]), for [pastLimitLabel].
     */
    val overLimitMinutes: Int = 1,
    /** Reading credited due words today and so took some off the count of [reviewsOverLimit] ([READ_CREDIT_LINE], #1951). */
    val creditsLoweredToday: Boolean = false,
    /** The line saying so has been shown today ([readCreditLine]): it shows once a day. */
    val creditNoteSeenToday: Boolean = false,
) {
    /**
     * The one quiet line that says why the reviews past today's limit fell with nothing reviewed (#1951, JWJ Lesson
     * Planner): only when reading's credits ([LogKind.READ_CREDIT]) lowered the count today, only while some are still
     * past the limit to be named, and once a day. Every screen that names that count asks this, and none decides it.
     */
    val readCreditLine: String? get() = READ_CREDIT_LINE.takeIf { creditsLoweredToday && !creditNoteSeenToday && reviewsOverLimit > 0 }

    /** The cards a review sitting takes now, as the finish page's Review button names them ([reviewCards], #1681). */
    val reviewsLabel get() = reviewCards(reviewsDue, reviewsAhead)

    /**
     * How many cards a review sitting started now takes ([sittingCards]): the one count Home, the finish page, the Review
     * tab and its badge, and the Read tab's nudge give, so none says 53 where the others say 56 (#1762).
     */
    val sittingCards get() = sittingCards(reviewsDue, reviewsAhead)

    private val dueTime get() = dueMinutes ?: (SittingPace.DEFAULT.seconds(null, reviewsDue) / 60)

    val atLimit get() = newToday >= limit

    /**
     * Word reviews wait for the day's first chapter (#1412): Jiwa Jiwa is reading-first, so until a chapter is finished
     * today Home never runs them ahead of it, neither leading with a [backlog] nor going on to them after the kana in
     * the kana card's sitting. Kana practice still leads, and the reviews stay a quieter way in ("or review 52 due").
     * A pile of reviews every morning had taken the whole day before any reading.
     */
    val readFirst get() = !readToday

    /** Reviews due that would take half the day ([dayMinutes]): about 50 at the default 20 minutes. */
    val pile get() = dayMinutes > 0 && reviewsDue > 0 && dueTime * 2 >= dayMinutes

    /**
     * The reviews due would take longer than what's left of the day's time, so a sitting would end with some kept for
     * another day ([sittingEnds]). A [pile] is only half the day, and can still be done today (#1763). Never with the
     * guide off.
     */
    val reviewsOutlastDay get() = dayMinutes > 0 && reviewsDue > 0 && dueTime > dayMinutes - minutesToday

    /**
     * A [pile] of reviews comes first, once something is read today ([readFirst]), until the day's time is used: then a
     * sitting would end at once ([sittingEnds]), and what's due keeps for tomorrow.
     */
    val backlog get() = !readFirst && pile && !sittingEnds

    /**
     * Reviews due lead once the day's first chapter is read (#1714), however few: reading starts the day, then what's
     * due, with the next chapter the quieter choice. Waiting for a [pile] left a learner who followed Home days on end
     * with no word reviewed. Not before the day's first chapter ([readFirst]), nor once the day's time is used, where a
     * sitting would end at once ([sittingEnds]); the day's stop ([today]) keeps its own rule. Once after each chapter:
     * with a card answered since ([reviewedSinceRead]) the next chapter leads again, so a card a sitting left for later
     * doesn't come back as "Review 1 due" over it. The guide off (0) turns it off, as it does a [backlog].
     */
    fun reviewsLead(due: Int = reviewsDue) = dayMinutes > 0 && !readFirst && !reviewedSinceRead && due > 0 && !sittingEnds

    /**
     * The day's time is used (#1611, #1655): today's kana, word cards and reading together took the day's minutes
     * ([dayMinutes], about 20), with a chapter read. Jiwa Jiwa is reading-first, so a day with no reading is never a
     * full day, however heavy its reviews: 107 to 141 answers every morning of the end of N5 stopped a learner before
     * any reading. Time, not answers, so kana count with the cards (JWJ Orchestrator). The guide off (0) never stops it.
     */
    val reviewsTookDay get() = dayMinutes > 0 && readToday && minutesToday >= dayMinutes
    val nudge get() = atLimit || backlog

    /**
     * A review sitting ends at the day's time (#1412): once it's used ([reviewsTookDay]), the sitting stops after the card
     * being answered, with Good for today, and a sitting started then stops before its first. The stop is soft: Keep
     * reviewing carries on, for the rest of the day ([keepReviewing]). What's left is due tomorrow, the most at risk
     * first ([StudySession]). A sitting of 100 answers after the first chapter had run a beginner's day to 35 minutes.
     * Home and the finish page agree: neither leads with reviews a sitting would end at once ([today]).
     */
    val sittingEnds get() = reviewsTookDay && !keepReviewing

    /**
     * Seconds of the day's time left, by which a sitting asks today's new words still in their learning steps
     * ([StudySession.next]); null when no day's time will end it (the guide off, nothing read yet, or kept reviewing).
     */
    val secondsLeft: Double? get() =
        if (dayMinutes > 0 && readToday && !keepReviewing) ((dayMinutes - minutesToday) * 60).coerceAtLeast(0.0) else null

    /**
     * What's left of today's cards, the one count every line about it gives (#1887): every card due and every learning card
     * still to come back, the words just read among them, counted from the start, so Home's count doesn't grow after the end
     * as they come due. While any are due it's [sittingCards]; with none due no sitting is offered, so [sittingCards] is 0,
     * but the learning cards are still left. The reviews past today's limit are apart ([reviewsOverLimit]). Home's Good for
     * today, the Review tab, a sitting's done screen and its end at the day's time all word it with [leftLine].
     */
    val reviewsLeft get() = reviewsDue + reviewsAhead

    /** The learning cards of [reviewsLeft] not due yet, by when they come back ([StudySession.ComingDue], #1717). */
    val comingDue get() = StudySession.ComingDue(reviewsAhead - aheadLater, aheadLater)

    /**
     * Every way into reviews past the day's time ([sittingEnds]) is Keep reviewing, as choosing reviews then is
     * (#1412): Home's card and "or" line, the Read tab's nudge, the Review tab and the finish page all say so, and a
     * sitting started from any of them carries on rather than ending before its first card. Null short of it.
     */
    val keepReviewingLabel: String? get() = if (sittingEnds) "$KEEP_REVIEWING · ${cardCount(reviewsLeft)}" else null

    /**
     * The way on once the day's share of reviews is done and some wait past today's limit (#1896, JWJ Orchestrator):
     * "Keep reviewing · 24 past today's limit · About 3 minutes", the real count and its time. It's the quiet, optional
     * choice on Home, the finish page, the Review tab and a sitting's done screen, in place of Study ahead, which comes
     * only once none are left: Study ahead had offered "39 of tomorrow's cards" over 176 already due, and its sitting
     * asked those first ([StudyAhead.pastLimitDay] lifts the limit for the day instead). Null with any due inside the
     * limit, or none past it.
     */
    val pastLimitLabel: String? get() = when {
        reviewsDue > 0 || reviewsOverLimit == 0 -> null
        reviewsLeft == 0 -> "$KEEP_REVIEWING · $reviewsOverLimit past today's limit · ${aboutMinutes(overLimitMinutes)}"
        else -> "$KEEP_REVIEWING · ${cardCount(pastLimitCards)}, $reviewsOverLimit past today's limit · ${aboutMinutes(overLimitMinutes)}"
    }

    /**
     * The cards the sitting that takes the reviews past today's limit asks ([pastLimitLabel], #1942): those, and today's
     * learning cards still to come back ([reviewsLeft]), which any sitting takes. Home had offered "15 past today's limit"
     * and the Review tab "6 cards", and the link opened 21.
     */
    val pastLimitCards get() = reviewsLeft + reviewsOverLimit

    /**
     * The optional way on once today's share is done, chosen here for every screen (#1926): the reviews past today's limit
     * ([pastLimitLabel]) while any wait, else Study ahead when it would bring in some of tomorrow's [studyAheadCards], else
     * none. The Review tab, a sitting's done screen, Home's "or" line and the finish page all read it, so none offers
     * Study ahead over reviews past the limit (#1897). Home and the finish page never offer Study ahead: they pass 0.
     */
    fun wayOn(studyAheadCards: Int = 0): WayOn = pastLimitLabel?.let(WayOn::PastLimit) ?: if (studyAheadCards >= STUDY_AHEAD_MIN) WayOn.StudyAhead else WayOn.None

    companion object {
        /** Study ahead isn't worth a button and a line under this many of tomorrow's cards (#2036); reviews past the limit have no floor. */
        const val STUDY_AHEAD_MIN = 3
    }

    /**
     * The line under Good for today when a sitting ends at the day's time ([sittingEnds]), [reviewsLeft] still to do,
     * giving the reason Home and the finish page give for the stop before the chapter you're on, [adding] new words
     * ([today], #1649): a full day's study (#1680), or the new words when that chapter would pass the guide. [answered]
     * is whether the sitting answered a card, so "the other" has something to refer to.
     */
    fun sittingEndLine(adding: Int = 0, answered: Boolean = true): String {
        val reason = today(adding).reason ?: StopReason.REVIEWS
        val why = if (reason == StopReason.NEW_WORDS) endLine(reason, adding)!!.substringBefore(". ").removeSuffix(".") + "." else "You've done a full day's study."
        val left = reviewsLeft
        val what = when {
            !answered || left == 0 -> cardCount(left)
            left == 1 -> "The last card"
            else -> "The other $left cards"
        }
        return keptLine(what, left, reviewsOverLimit)?.let { "$why $it." } ?: why
    }

    /**
     * What's left, as every screen says it (#1717, #1887, #1888): with none, null. Past the day's time ([sittingEnds]) the
     * [reviewsLeft] keep for tomorrow, as a sitting ending then says; short of it they're learning cards on today's steps,
     * which come back later the same day and are offered then, so "keep for tomorrow" was wrong: 29 of them were asked
     * 12 minutes on. Either way the reviews past today's limit follow, named one way ([keptLine]). Home's Good for today,
     * the Review tab and a sitting's done screen all give this line; the Review tab and the done screen had their own,
     * "3 cards you're learning keep for tomorrow", where Home said "3 cards keep for tomorrow" of the same cards.
     */
    val leftLine: String? get() =
        if (sittingEnds) keptLine(cardCount(reviewsLeft), reviewsLeft, reviewsOverLimit)
        // Short of it, cards due aren't left but up next; the screens that give this line have none.
        else listOfNotNull(comingBack(comingDue), keptLine(null, 0, reviewsOverLimit)).joinToString(". ").ifEmpty { null }

    /**
     * The meter's line on the Read tab (the finish page has its own label over the same count): only what the day gave, "4 new words today", never against
     * the limit. The limit is an upper bound, not a target (#1993): with the day's time ending most days at 3 to 6, "3 of
     * about 20" read as falling short every day, and "2 of about 20" under Good for today read the same (#1753).
     */
    val todayLine: String get() = if (newToday == 0) "No new words today" else "${newWordCount(newToday)} today"

    /**
     * The day's stop before a Next that adds [adding] new words, as every surface shows it: the finish page, Home,
     * the warm-ups' stop, the stop today's reviews bring and the over-limit sheet all read this one value, so a rule
     * changes in one place ([DayStop]). [hasNext] is whether the finish page has a Next at all; [warmUps] that
     * today's warm-ups are done ([Suggest.warmUpsDone]), which stops the day on its own, its Next adding no words.
     * [due] is the reviews a sitting would show now.
     */
    fun today(adding: Int, hasNext: Boolean = true, warmUps: Boolean = false, due: Int = reviewsDue): DayStop {
        // The warm-ups' stop is about kana: its Next is never counted against the day's new words.
        val words = if (warmUps) 0 else adding
        val stop = stopsBefore(words)
        val stopped = warmUps || stop
        val reason = when {
            warmUps -> StopReason.WARM_UPS
            !stop -> null
            // Within the day's new words, it's the reviews that stop it (#1611), or the stop held from earlier (#1620).
            !over(words) && reviewsTookDay -> StopReason.REVIEWS
            else -> StopReason.NEW_WORDS
        }
        // The finish page leads with what Home's card will (#1852): the words' stop ends new chapters, not the day, so with
        // reviews due and the day's time left they lead it, as they lead Home ([DayStop.homeLead]), and Good for today
        // only once nothing is due or the day's time is used. Short of the stop, once a chapter is read today, any due
        // lead, as on Home, Next under them (#1714); never for the new-word limit alone (#282).
        // The warm-ups' stop holds over them as the words' stop does, only a backlog leading it.
        val offerReviews = (nudge || stop || !warmUps && reviewsLead(due)) && due > 0
        // Once the day's time is used a sitting would end at once ([sittingEnds]), so reviews never lead then: they're
        // offered as Keep reviewing ([DayStop.keepReviewing]).
        val reviewsFirst = offerReviews && !sittingEnds && (!hasNext || backlog || stop && !warmUps || !stopped && reviewsLead(due))
        val lead = when {
            reviewsFirst -> StopLead.REVIEWS
            !hasNext -> StopLead.NONE
            stopped -> StopLead.GOOD_FOR_TODAY
            else -> StopLead.NEXT
        }
        return DayStop(
            stopped = stopped,
            reason = reason,
            keep = stop && !stopShown,
            passes = over(adding),
            line = endLine(reason, words),
            title = stopTitle(reason),
            // The sheet asks before any chapter the stop comes before, for the stop's own reason (#1626).
            sheet = if (stop && adding > 0 && !warmUps) sheetLine(adding, reason) else null,
            lead = lead,
            next = when {
                !hasNext -> NextAs.NONE
                lead == StopLead.NEXT -> NextAs.MAIN
                else -> NextAs.OUTLINED
            },
            reviews = when {
                !offerReviews -> ReviewsAs.NONE
                reviewsFirst -> ReviewsAs.MAIN
                stopped -> ReviewsAs.LINK
                else -> ReviewsAs.OUTLINED
            },
            // Home's card at the stop is the reviews when any are due, not Good for today: the stop is only about new
            // words (#1542), and the finish page leads with them too (#1852). Not once the day's time is used, where the
            // sitting would end at once ([sittingEnds]): the reviews keep for tomorrow.
            homeLead = when {
                !stop -> StopLead.NEXT
                due > 0 && !sittingEnds -> StopLead.REVIEWS
                else -> StopLead.GOOD_FOR_TODAY
            },
            keepReviewing = offerReviews && sittingEnds,
            // Not once the day's time is used: there's no time left to fill, so Good for today stands alone (#1882).
            easyRead = stop && !reviewsFirst && !warmUps && !reviewsTookDay,
            timeUsed = stop && !warmUps && reviewsTookDay,
            adding = adding,
            due = due,
        )
    }

    /**
     * The stop's reason as Home names it under Good for today ([DayStop.title]): "A full day's study", or "17 new words
     * is enough for one day", or with none started today, which only a chapter bigger than the whole guide stops, that
     * chapter. The Read tab's nudge is headed by it too (#1741). Null with no stop, and at the warm-ups', whose reason is the kana's.
     */
    fun stopTitle(reason: StopReason?): String? = when (reason) {
        null, StopReason.WARM_UPS -> null
        StopReason.REVIEWS -> FULL_DAY_STUDY
        StopReason.NEW_WORDS ->
            if (newToday == 0) "The next chapter would take you past today's new words" else "${newWordCount(newToday)} is enough for one day"
    }

    /** Whether learning [adding] more new words now would take you past the limit. */
    private fun over(adding: Int) = adding > 0 && newToday + adding > limit

    /**
     * The day's soft stop (#1487), one rule for the end page and Home (#1529): Next, [adding] new words, would take
     * today's past the limit ([over]), so the stop comes before the day overshoots it, not after; the limit is a
     * guide, and a day may end at 17 of about 20. "Good for today" leads, as kana learners' warm-ups do (#1228), and
     * Next is the quieter way on, never locked; on Home it's tomorrow's chapter (#1528). The day's time used
     * ([reviewsTookDay]) stops it too (#1611), before any Next, an easy read too (#1905): reading counts toward the day's
     * time since #1655, so an easy read spends it as any chapter does, and Home had led with one after 21 minutes.
     *
     * Once it has come ([stopShown]) it holds for the rest of the study day, whatever Next adds (#1620): an easy read
     * taken from the stop's "or" line could make a one-word chapter Next, and the stop lifted for a chapter, then came
     * back. A day with no new words yet and reviews that didn't take it has nothing to hold: there only a chapter bigger
     * than the whole limit stopped it.
     *
     * Never before the day's first chapter ([readFirst], #1742, Lesson Planner's option (b)): it's always offered, however
     * many new words it brings, as the day's time never stops a day with nothing read (#1655). "About 5 a day" is a
     * guide, one chapter over it is within "about", and a stop before any reading put the reviews and the kana card's
     * cards ahead of it. After that chapter the stop works as before.
     */
    private fun stopsBefore(adding: Int) = !readFirst && (over(adding) || reviewsTookDay || holds)

    /** The stop came earlier today and holds ([stopsBefore]). */
    private val holds get() = stopShown && (newToday > 0 || reviewsTookDay)

    /**
     * The end page's line over Next when Next adds [adding] new words, from the same count and limit as the meter
     * ([todayLine]), so the two never disagree (#1472): why the day stops ([reason]), naming the next chapter short of
     * the limit, where the meter alone doesn't say why (#1529). Nothing without a stop, nor at the warm-ups', which
     * gives the kana's reason, even while the words' stop holds (#1667).
     */
    private fun endLine(reason: StopReason?, adding: Int): String? = when {
        reason == null || reason == StopReason.WARM_UPS -> null
        reason == StopReason.REVIEWS -> "You've done a full day's study. The next chapter will keep for tomorrow."
        // Held, Next fits within the guide, so the line doesn't say it would pass it (#1620).
        atLimit || !over(adding) -> "${newWordCount(newToday)} is enough for one day. They'll stick better after a night's sleep."
        newToday == 0 -> "The next chapter would take you past today's new words."
        // The meter's own guide names what the next chapter would pass: "past today's." alone read unfinished (#1598).
        else -> "${newWordCount(newToday)} is enough for one day. The next chapter would take you past about $limit new words today. " +
            "They'll stick better after a night's sleep."
    }

    /**
     * The "A lot for one day" sheet's line, before a chapter whose [adding] new words the day's stop comes before
     * ([stopsBefore]), giving the stop's [reason] as the finish page's line does ([endLine], #1626). Past the limit, short
     * of it, it says the count, as the meter does ([todayLine]), and only then the guide it would pass (#1993: never "18 of about 20", as if 20 were a target); "more than a day usually needs" only once you're at it (#1527). With
     * none started yet, only a chapter bigger than the whole day's limit gets there, so it says that. Within the limit,
     * it's the day's time ([reviewsTookDay]) or the stop held from earlier (#1620).
     */
    private fun sheetLine(adding: Int, reason: StopReason?): String = when {
        reason == StopReason.REVIEWS -> "You've done a full day's study. This one adds ${newWordCount(adding)} and will keep for tomorrow."
        !over(adding) -> "${newWordCount(newToday)} is enough for one day. This one adds $adding more."
        atLimit -> "You've started $newToday new ${if (newToday == 1) "word" else "words"} today, more than a day usually needs. This adds $adding more."
        newToday == 0 -> "This one adds $adding new words, more than the usual $limit or so a day."
        else -> "You've started ${newWordCount(newToday)} today. This one adds $adding, which takes you past your limit of about $limit a day."
    }

}

/** Why the day's stop came ([DayStop.reason]). */
enum class StopReason {
    /** Next would take today's new words past the limit, or the stop came earlier today and holds (#1529, #1620). */
    NEW_WORDS,

    /**
     * The day's time is used ([Pace.reviewsTookDay]) and Next fits within its new words (#1611). Kana, cards and reading
     * all count (#1655), so it's "a full day's study", not of reviews (#1680).
     */
    REVIEWS,

    /** Today's kana warm-ups are done ([Suggest.warmUpsDone], #1147, #1597). */
    WARM_UPS,
}

/**
 * The cards a review sitting started now takes, in the words Home's reviews card, its "or review" line and the finish
 * page's Review button share (#1681): "6 due" while they're all due, and with learning cards it takes ahead too ([ahead],
 * [CardsDue.ahead]), mostly the words just read, "9 cards", the count the sitting's header leads with, its line under
 * it saying "6 due now, plus 3 coming due in the next few minutes." ([StudySession.comingDueLine]). With none due the
 * sitting isn't offered, so [ahead] alone counts nothing.
 */
fun reviewCards(due: Int, ahead: Int): String = if (due > 0 && ahead > 0) "${sittingCards(due, ahead)} cards" else "$due due"

/** "1 card", "6 cards": every count of word cards a day-flow line gives, in one wording. */
fun cardCount(n: Int): String = if (n == 1) "1 card" else "$n cards"

/**
 * A review sitting's header: the one count of the cards it has left, "26 cards left", the same cards Home's "Review 26
 * cards" and the Review tab counted at its start ([sittingCards]). It had "5 learning · 21 due" over "4 of about 33"
 * answered, three numbers that didn't add up and none saying what the sitting was (#1995); the answers stay a line.
 */
fun cardsLeft(n: Int): String = "${cardCount(n)} left"

/**
 * A sitting of kana that goes on to [n] word cards ([sittingCards]), as Home's kana card heads it and the Review tab's
 * Start studying says under it: "Kana, then 25 word cards", one wording and one count, as the two had said "Kana, then 22
 * word cards" and "Kana first, then 25 cards" at once (#1996). "word cards", as beside kana a bare count reads as kana (#1219).
 */
fun kanaThenCards(n: Int): String = "Kana, then $n word ${if (n == 1) "card" else "cards"}"

/** "1 new word", "17 new words": today's new words as the day's stop, Home and the meter name them. */
fun newWordCount(n: Int): String = "$n new ${if (n == 1) "word" else "words"}"

/** "About 1 minute", "About 6 minutes": how long a sitting takes, as Home's cards and the finish page's Review give it. */
fun aboutMinutes(n: Int): String = "About $n minute${if (n == 1) "" else "s"}"

/** "[what] keeps for tomorrow", or "keep" when [n] isn't 1: what's left past the day's time, said one way everywhere (#1720). */
fun keepsForTomorrow(what: String, n: Int): String = "$what ${if (n == 1) "keeps" else "keep"} for tomorrow"

/** Why the reviews past today's limit fell with none answered ([Pace.readCreditLine], #1951): "Some" as a read credit skips held and long overdue cards. */
const val READ_CREDIT_LINE = "Some words you read counted as reviews, so fewer wait."

/**
 * The reviews due past today's review limit ([Pace.reviewsOverLimit]), named one way on every screen (#1889): "24 more past
 * today's limit" after a count of cards that leaves them out, or [alone], "24 reviews past today's limit", or [named], "24 reviews are past today's limit" as a sentence of its own, where no count of cards comes before it (W7). "Review limit
 * per day" is the Settings row's own name. Home's reviews card had said "24 more after that", which read as still today,
 * and the welcome back "in the next few days", a promise the day's answers decide.
 */
fun overLimitCount(n: Int, alone: Boolean = false, named: Boolean = false): String =
    if (named) "${if (n == 1) "1 review is" else "$n reviews are"} past today's limit"
    else "${if (alone) (if (n == 1) "1 review" else "$n reviews") else "$n more"} past today's limit"

/**
 * What keeps for tomorrow (#1887, #1889): [n] cards, said as [what] ("85 cards", "The other 85 cards"), then the [overLimit]
 * reviews past today's limit, named as every screen names them ([overLimitCount]): "85 cards keep for tomorrow, with 24
 * more past today's limit", or with no cards left "24 more past today's limit". Those aren't promised a day (#1896,
 * JWJ Orchestrator): 176 past a limit of 50 take several, and Keep reviewing can take them today ([Pace.pastLimitLabel]).
 * "keep for tomorrow" is only for the day's own cards. Null with neither.
 */
fun keptLine(what: String?, n: Int, overLimit: Int): String? {
    val kept = if (n > 0 && what != null) keepsForTomorrow(what, n) else null
    // Standing alone, "22 more" would ask more what, so it says what they are (newcomer pass 2, W7); joined it follows the cards.
    val over = if (overLimit > 0) overLimitCount(overLimit, named = kept == null) else null
    return listOfNotNull(kept, over).joinToString(", with ").ifEmpty { null }
}

/**
 * The learning cards that come back later today, short of the day's time (#1717, #1725): "3 cards you're learning come
 * back later today". They're all learning cards, so it says so; past the day's time the cards left may be due reviews
 * too, and [keptLine] says "cards" alone. Null with none.
 */
fun comingBack(coming: StudySession.ComingDue): String? = when (coming.total) {
    0 -> null
    1 -> "1 card you're learning comes back ${coming.whenBack}"
    else -> "${coming.total} cards you're learning come back ${coming.whenBack}"
}

/**
 * How many cards a review sitting started now takes: the [due] count and, while any are due, the learning cards it
 * takes [ahead] too ([reviewCards]). The Review tab's Today and its badge count this, so they say what Home's card
 * and the sitting's header say (#1696); with none due there's no sitting, so it's 0.
 */
fun sittingCards(due: Int, ahead: Int): Int = if (due > 0) due + ahead else due

/**
 * The day's-time stop's reason as Home and the Read tab name it ([Pace.stopTitle]), counted in minutes, not answers
 * (#1655): kana, cards and reading together, so the whole day's, not its reviews' (#1680).
 */
const val FULL_DAY_STUDY = "A full day's study"

/** The way into reviews past the day's time ([Pace.keepReviewingLabel]), and the sitting's end's own button. */
const val KEEP_REVIEWING = "Keep reviewing"

/** The finish page's line when the reviews lead at the words' stop ([DayStop.endPageLine], #1852). */
const val REVIEWS_NEXT = "Your reviews are next."

/** The optional way on once today's share is done ([Pace.wayOn]). */
sealed interface WayOn {
    /** Keep reviewing past today's limit, with its [label] ("Keep reviewing · 24 past today's limit · About 3 minutes"). */
    data class PastLimit(val label: String) : WayOn

    /** Study ahead: some of tomorrow's cards. */
    data object StudyAhead : WayOn

    data object None : WayOn

    /** The reviews past today's limit's label, or null with another way on. */
    val pastLimit: String? get() = (this as? PastLimit)?.label
}

/** What leads: the finish page's main button ([DayStop.lead]) or Home's card ([DayStop.homeLead]). */
enum class StopLead { NONE, NEXT, GOOD_FOR_TODAY, REVIEWS }

/** The over-limit sheet's main button ([DayStop.sheetLead]). */
enum class SheetLead { EASY_READ, REVIEWS, GOOD_FOR_TODAY }

/** How the finish page shows Next ([DayStop.next]): the main button, an outlined one under what leads, or not at all. */
enum class NextAs { MAIN, OUTLINED, NONE }

/**
 * The finish page's outlined button under Good for today ([DayStop.stopButton]): the easy read, asked as "Time left?";
 * once the day's time is used a short easy read, with no question; or Next.
 */
enum class StopButton { EASY_READ, SHORT_READ, NEXT }

/** How the finish page offers the reviews due ([DayStop.reviews]): a quiet link at the stop (#1531). */
enum class ReviewsAs { NONE, MAIN, OUTLINED, LINK }

/**
 * The day's stop before one Next ([Pace.today]): the one place every surface decides whether Good for today shows,
 * what leads, how Next and the reviews are offered, and whether opening Next asks first. Nothing is ever locked by it.
 */
data class DayStop(
    /** Good for today: the soft stop before Next ([reason]), or today's warm-ups done. */
    val stopped: Boolean,
    /** Why, when [stopped]. */
    val reason: StopReason?,
    /** The soft stop comes now for the first time today: it's kept, so it holds until tomorrow (#1620). */
    val keep: Boolean,
    /** Next would take today's new words past the limit: its label counts them, and opening it asks first. */
    val passes: Boolean,
    /** The finish page's line over Next, the words' or reviews' stop's reason (#1472, #1529); the warm-ups' has the kana's. */
    val line: String?,
    /** The stop's reason in Home's words ([Pace.stopTitle]), which heads the Read tab's nudge (#1741); null with none. */
    val title: String? = null,
    /**
     * The over-limit sheet's line, shown before a chapter with new words opens while the stop comes before it, for the
     * stop's reason (#1527, #1626); null when it opens without asking.
     */
    val sheet: String?,
    /** The finish page's main button. */
    val lead: StopLead,
    /** How the finish page shows Next. */
    val next: NextAs,
    /** How the finish page offers the reviews due. */
    val reviews: ReviewsAs,
    /**
     * Home's card: the reviews when any are due at the stop, else Good for today with tomorrow's chapter (#1528, #1542).
     * At the words' stop it's the finish page's [lead] (#1852).
     */
    val homeLead: StopLead,
    /**
     * At the words' stop, an easy read, where there is one, takes the finish page's button under Good for today (#1634),
     * and Home asks "Time left?" with it. Never once the day's time is used ([Pace.reviewsTookDay], #1882).
     */
    val easyRead: Boolean,
    /** The stop is the day's time used ([Pace.reviewsTookDay]), where a short easy read leads Next ([stopButton], #1967). */
    val timeUsed: Boolean = false,
    /** The new words Next adds. */
    val adding: Int,
    /** The reviews a sitting would show now. */
    val due: Int = 0,
    /**
     * The reviews are offered past the day's time ([Pace.sittingEnds]): as "Keep reviewing", which carries on for the
     * rest of the day, as the sitting's own end offers it.
     */
    val keepReviewing: Boolean = false,
) {
    /**
     * The day is done, by its new words or its time. Not at the warm-ups' stop, which is about kana.
     */
    val dayDone: Boolean get() = stopped && reason != StopReason.WARM_UPS

    /**
     * The finish page's line over its buttons (#1852): [line], unless the reviews lead at the words' stop, where it gives
     * the stop's reason and says the day goes on with them, "17 new words is enough for one day. Your reviews are
     * next.", as Good for today is only for a day with nothing left in it. Next is still offered under them: the stop is soft.
     */
    val endPageLine: String? get() =
        if (lead == StopLead.REVIEWS && reason == StopReason.NEW_WORDS) line?.let { "${it.substringBefore(". ").removeSuffix(".")}. $REVIEWS_NEXT" }
        else line

    /**
     * The over-limit sheet's main button, given whether an easy read is open (#1626): the calm way to stop, never a
     * dead end. An easy read first, as the finish page's stop offers one; else the reviews due, as Home's card at the
     * stop is; with neither, Good for today. Reading the chapter anyway is always the quieter button under it.
     */
    fun sheetLead(easyRead: Boolean): SheetLead = when {
        easyRead -> SheetLead.EASY_READ
        // Past the day's time a sitting would end before its first card, so reviews step aside (#1412).
        due > 0 && !keepReviewing -> SheetLead.REVIEWS
        else -> SheetLead.GOOD_FOR_TODAY
    }

    /**
     * The Read tab's nudge at the stop (#1741): headed by [title], then the finish page's [line] after its first sentence,
     * which gives the same reason, so it says what the finish page says ("The next chapter will keep for tomorrow.").
     * Null where the line is that one sentence.
     */
    val nudgeLine: String? get() = line?.substringAfter(". ", "")?.ifEmpty { null }

    /**
     * The finish page's outlined button under Good for today, given whether an easy read is open ([Suggest.easyRead]):
     * the easy read where the stop offers one ([easyRead], #1634), else Next (#1531). Home's Good for today leads its
     * "or" lines with the line that opens the same ([NextUp.Done.button], #1946, #1967), so the two never drift apart.
     * Once the day's time is used ([timeUsed]) a short easy read ([shortReadOpen]), in this story or another, leads
     * Next: past that point the gentle choice adds no new words and no new cards to tomorrow's reviews. With none,
     * Next stays. Null where Good for today doesn't lead the finish page.
     */
    fun stopButton(easyReadOpen: Boolean, shortReadOpen: Boolean = false): StopButton? = when {
        lead != StopLead.GOOD_FOR_TODAY -> null
        easyRead && easyReadOpen -> StopButton.EASY_READ
        timeUsed && shortReadOpen -> StopButton.SHORT_READ
        next == NextAs.OUTLINED -> StopButton.NEXT
        else -> null
    }

    /** A next chapter's label past the limit says what it adds, "Next: 10. Title · 3 new words"; within it, [label] as is. */
    fun withNew(label: String) = if (passes) "$label · $adding new word${if (adding == 1) "" else "s"}" else label
}

/** The three kinds of card waiting, in the order their counts show. */
enum class CardCount {
    NEW, LEARNING, DUE;

    companion object {
        /**
         * The counts to show on the Review tab. A zero is left out, so a first session reads just
         * "9 learning" (#602), unless all three are zero. A card's header has one count ([cardsLeft], #1995).
         */
        fun shown(new: Int, learning: Int, due: Int): List<Pair<CardCount, Int>> {
            val all = listOf(NEW to new, LEARNING to learning, DUE to due)
            return all.filter { it.second > 0 }.ifEmpty { all }
        }

        /**
         * The Review tab's split of its "31 cards" under the count ([shown]), or none when it would be one count: the
         * total again ("31 Due" under "31 cards") says nothing the line above didn't (#1945).
         */
        fun breakdown(new: Int, learning: Int, due: Int): List<Pair<CardCount, Int>> =
            shown(new, learning, due).takeIf { it.size > 1 }.orEmpty()
    }
}

/**
 * "Study more" state. Each use pulls every schedule one more day forward and adds one more day's worth of new cards
 * and review allowance, for the rest of the day it's tapped only ([extraDaysToday]). Until #1412 the pull carried on
 * every day after (a `days_ahead` count never reset), so a card answered early came back early again each morning and
 * three taps one day left days of reviews due every day after; the old count is no longer read.
 */
data class StudyAhead(
    /** Study day [extraDaysToday] belongs to. */
    val day: Long = 0,
    val extraDaysToday: Int = 0,
    /**
     * When Study more was last tapped. It brings in English → Japanese cards unlocked before then, not ones its own
     * sitting unlocks, which wait for the rollover as any sitting's do (#116), so "Done for now" isn't followed at once
     * by "Review 6 due" (#1730). Unknown (saved before it was kept), it brings in every one, as it did.
     */
    val at: Long = Long.MAX_VALUE,
    /**
     * The study day Keep reviewing past today's limit was chosen on ([Pace.pastLimitLabel], #1896): that day the review
     * limit no longer holds back cards due that day, and no schedule moves. Null on any other.
     */
    val pastLimitDay: Long? = null,
) {
    /** Whether the review limit is lifted for [today]'s own due cards ([pastLimitDay]). */
    fun pastLimitOn(today: Long) = pastLimitDay == today

    /** Days Study more has pulled [today]'s schedules ahead, and the days' worth of new cards it adds: none on another day. */
    fun extraOn(today: Long) = if (day == today) extraDaysToday else 0

    // Study ahead comes only once none are past the limit, and its own limit (a day's more) holds again, so it counts
    // only tomorrow's cards (#1896, #1897).
    fun studyMore(today: Long, now: Long = Long.MAX_VALUE) = StudyAhead(today, extraOn(today) + 1, now)

    /** Keep reviewing past today's limit, for the rest of [today] ([pastLimitDay]). */
    fun pastLimit(today: Long) = copy(pastLimitDay = today)
}

/** What today's queue may contain. */
data class DailyLimits(
    /** Review cards are due when due before this instant. */
    val reviewDueBefore: Long,
    val newCards: Int,
    val reviews: Int,
    /** New English → Japanese cards for words filled in by reading level, which have a cap of their own ([ReadLevel.NEW_PRODUCTION_PER_DAY]). */
    val filledNewCards: Int = 0,
    /**
     * A card answered since this instant (the start of today) isn't pulled
     * ahead by Study more: it's due only if it's due before [endOfToday].
     * Otherwise a card with a short interval would come back as soon as it
     * was answered, all day.
     */
    val answeredSince: Long = 0,
    val endOfToday: Long = reviewDueBefore,
    /**
     * Unlocked production cards are in today's queue when first due before
     * this: the end of today, a day later for each Study more today. A card
     * unlocked today waits for the rollover, so "Done for today" stays true.
     */
    val newDueBefore: Long = endOfToday,
    /** Study more brings in only cards unlocked before this, when it was last tapped ([StudyAhead.at]). */
    val unlockedBefore: Long = Long.MAX_VALUE,
) {
    /** Whether an unlocked English → Japanese card first due at [dueAt], unlocked at [unlockedAt], is in today's queue. */
    fun isNewDue(dueAt: Long, unlockedAt: Long): Boolean =
        dueAt < endOfToday || (dueAt < newDueBefore && unlockedAt < unlockedBefore)

    /** Whether a review card due at [dueAt], last answered at [lastReviewAt], is in today's queue. */
    fun isDue(dueAt: Long, lastReviewAt: Long?): Boolean =
        dueAt < endOfToday || (dueAt < reviewDueBefore && (lastReviewAt == null || lastReviewAt < answeredSince))

    companion object {
        fun of(
            settings: StudySettings,
            ahead: StudyAhead,
            clock: StudyClock,
            now: Long,
            newIntroducedToday: Int,
            reviewsDoneToday: Int,
            /** Filled-in words' English → Japanese cards first answered today, which [newIntroducedToday] leaves out. */
            filledIntroducedToday: Int = 0,
        ): DailyLimits {
            val today = clock.dayOf(now)
            val days = 1 + ahead.extraOn(today)
            return DailyLimits(
                reviewDueBefore = clock.startOf(today + days),
                newCards = (settings.newPerDay * days - newIntroducedToday).coerceAtLeast(0),
                reviews = (settings.reviewCap * days - reviewsDoneToday).coerceAtLeast(0),
                filledNewCards = (ReadLevel.NEW_PRODUCTION_PER_DAY * days - filledIntroducedToday).coerceAtLeast(0),
                answeredSince = clock.startOf(today),
                endOfToday = clock.startOf(today + 1),
                newDueBefore = clock.startOf(today + days),
                unlockedBefore = ahead.at,
            )
        }
    }
}

/**
 * The order cards are shown in during one sitting.
 *
 * Learning cards come first once their step is due. Otherwise reviews and
 * new cards alternate, spread evenly. When only learning cards remain, the
 * next one is shown early if it is due within [learnAheadMillis], as Anki does.
 *
 * With a [clock], the sitting is planned so that ending it at the day's time ([Pace.sittingEnds], #1412) leaves the
 * safest cards: reviews most at risk come first, overdue ones (carried over from an earlier day) and lapsed ones, the
 * lowest retrievability first ([atRisk]); then the rest, the least safe first, with the new cards spread through them.
 * Today's new words still in their learning steps come before all of them once the day's time left is only enough
 * for their answers ([next]'s secondsLeft): a gap there costs the most.
 *
 * With [random], reviews and new words come in a shuffled order, so cards
 * aren't always met in the same order or next to the same neighbours. So do
 * learning cards: each time, one is picked at random from those due (or, with
 * only learning cards left, from those in the learn-ahead window). Picked by
 * due time, words met together came back in the order they were read, pass
 * after pass, and the order gave the next one away (#336).
 */
class StudySession(
    reviews: List<Card>,
    newCards: List<Card>,
    learning: List<Card>,
    private val learnAheadMillis: Long = LEARN_AHEAD_MILLIS,
    private val random: Random? = null,
    /** How many learning and relearning steps a card goes through, for [asksLeft]. */
    private val learningSteps: Int = Fsrs().learningStepsMinutes.size,
    private val relearningSteps: Int = Fsrs().relearningStepsMinutes.size,
    /** Plans the order by risk, as of [startedAt] (see above); without it, reviews in the order given. */
    private val clock: StudyClock? = null,
    startedAt: Long = 0,
    fsrs: Fsrs = Fsrs(),
) {
    private val today = clock?.dayOf(startedAt)

    private val main = ArrayDeque(
        if (clock != null) {
            byRisk(reviews, newCards, clock, startedAt, fsrs, random)
        } else if (random == null) {
            interleave(reviews, newCards)
        } else {
            interleave(reviews.shuffled(random), newCards.shuffled(random))
        },
    )
    private val learning = learning.sortedBy { it.dueAt }.toMutableList()
    private var lastShownId: Long? = null

    val newRemaining get() = main.count { it.state == CardState.NEW }
    val reviewRemaining get() = main.count { it.state == CardState.REVIEW }
    val learningRemaining get() = learning.size

    /**
     * The fewest answers that finish the sitting at [now], every one Right: a new card takes each of
     * its learning steps, a learning card the steps it has left, anything else one. A Wrong adds more,
     * so it's about how many are left (#1118). A learning card counts only within [learnAheadMillis],
     * as the due count does (#940): one further off waits, and the sitting ends before it.
     */
    fun asksLeft(now: Long): Int =
        main.sumOf { asks(it) } + learning.filter { it.dueAt <= now + learnAheadMillis }.sumOf { asks(it) }

    private fun asks(card: Card): Int = when (card.state) {
        // A new English → Japanese card's first Right takes it to review (Reviewer.seeded, #1820).
        CardState.NEW -> if (card.direction == Direction.PRODUCTION) 1 else learningSteps
        CardState.LEARNING -> (learningSteps - (card.step ?: 0)).coerceAtLeast(1)
        CardState.RELEARNING -> (relearningSteps - (card.step ?: 0)).coerceAtLeast(1)
        CardState.REVIEW -> 1
    }

    /**
     * Whether to say why the card [next] just gave is back: it was answered Right this sitting and stayed
     * in its learning steps. Only the first card to come back that way says so, and only while it's the
     * card showing, so the line never sits over a card it says nothing about (#1470).
     */
    var comesBackHint = false
        private set
    private var hintId: Long? = null
    private var hintAnswered = false

    /** Cards answered Right this sitting that are still in their learning steps. */
    private val steppedForward = mutableSetOf<Long>()

    /** Cards answered this sitting, so [comingDue] and [stepsAhead] have had their say. */
    private var answers = 0

    /** The coming-due line as the sitting started ([startLine]), worked out before its first answer. */
    private var startComing: String? = null
    private var startTaken = false

    /** Whether the sitting's header has said [STEPS_LINE], so it says nothing more ([startLine]). */
    private var stepsSaid = false

    /**
     * The one line under the sitting's header at its start, [after] answers in (1 when the first card ever has its own
     * line there, #1863), else null. [STEPS_LINE] when new words in their steps come back; else, as on the first card
     * (#1397), why there are more cards than Home said ([comingDueLine]), counted as the sitting started, before an
     * answer put the card just answered back in its steps. Never both: the steps line says why more cards come.
     */
    fun startLine(now: Long, after: Int = 0): String? {
        if (!startTaken && answers == 0) {
            startTaken = true
            startComing = comingDueLine(newRemaining + learningRemaining + reviewRemaining, comingDue(now))
        }
        if (answers != after) return null
        if (stepsSaid || stepsAhead(now, after)) {
            stepsSaid = true
            return STEPS_LINE
        }
        return startComing
    }

    /**
     * Learning cards this sitting counts that aren't due yet at [now], before its first answer, else 0 (#1397).
     * Home and the badge count a learning card once it's due (#1297), but the sitting takes the ones coming due
     * within [learnAheadMillis] too, so its header says once why it's more than Home said ([comingDueLine]).
     * [after] answers in, as the first card ever has its own line there (#1863).
     */
    fun comingDue(now: Long, after: Int = 0): ComingDue {
        if (answers != after) return ComingDue(0, 0)
        val ahead = learning.filter { it.dueAt > now }
        return ComingDue(ahead.count { it.dueAt <= now + learnAheadMillis }, ahead.count { it.dueAt > now + learnAheadMillis })
    }

    /**
     * Before the first answer, whether the sitting asks some card more than once: a new word's learning steps
     * (#1863). Its header says so at the start ([STEPS_LINE]), so "14 learning · 0 of about 28" isn't a puzzle,
     * or [after] that many answers, as for [comingDue].
     */
    fun stepsAhead(now: Long, after: Int = 0): Boolean =
        answers == after && (main.asSequence() + learning.asSequence().filter { it.dueAt <= now + learnAheadMillis }).any { asks(it) > 1 }

    /** When the next learning card is due, if any are waiting. */
    val nextLearningDue: Long? get() = learning.firstOrNull()?.dueAt

    fun isEmpty() = main.isEmpty() && learning.isEmpty()

    /** The card just answered, when the answer was a Right that kept it in its learning steps. */
    private var heldRightId: Long? = null

    /**
     * Learning cards this sitting left for the next one (#1291): the last card left, answered Right
     * and still in its steps. It stays due, so the next sitting asks it.
     */
    var leftForLater = 0
        private set

    /**
     * The card to show at [now], or null when nothing is due yet. A card just answered is never taken
     * early (#1291), so it's never asked twice in a row: with nothing else to show in between, a missed
     * card waits for its step (the wait screen), and one answered Right leaves the sitting, which ends.
     *
     * [secondsLeft] is the day's time left ([Pace.secondsLeft]), at [secondsPerAnswer] a card answer: once it's only
     * enough for the answers today's new words still in their learning steps need, they're taken ahead of the reviews,
     * within [learnAheadMillis], so they're asked before the sitting ends at the day's time (#1412).
     */
    fun next(now: Long, secondsLeft: Double? = null, secondsPerAnswer: Double = SittingPace.DEFAULT.cardSeconds): Card? {
        val dueLearning = pick(learning.filter { it.dueAt <= now && (it.id != lastShownId || main.isEmpty()) })
        val card = dueLearning
            ?: reserved(now, secondsLeft, secondsPerAnswer)
            ?: main.firstOrNull()
            ?: pick(learning.filter { it.dueAt <= now + learnAheadMillis && it.id != lastShownId })
        if (card == null) {
            val held = learning.singleOrNull()
            if (held != null && held.id == heldRightId) {
                learning.clear()
                leftForLater++
            }
            comesBackHint = false
            return null
        }
        lastShownId = card.id
        if (hintId == null && card.id in steppedForward) hintId = card.id
        comesBackHint = card.id == hintId && !hintAnswered
        return card
    }

    /** Whether [card] is a word started today still in its first learning steps: the ones a gap costs most. */
    private fun todaysNew(card: Card) = today != null && card.state == CardState.LEARNING && card.introducedDay == today

    /**
     * Today's new words still in their steps, taken ahead (within [learnAheadMillis]) once the day's time left
     * ([secondsLeft]) is only enough for the answers they need ([next]); never the card just shown.
     */
    private fun reserved(now: Long, secondsLeft: Double?, secondsPerAnswer: Double): Card? {
        if (secondsLeft == null || main.isEmpty()) return null
        val todays = learning.filter(::todaysNew)
        if (todays.isEmpty() || secondsLeft > todays.sumOf(::asks) * secondsPerAnswer) return null
        return pick(todays.filter { it.dueAt <= now + learnAheadMillis && it.id != lastShownId })
    }

    /** The cards still in this sitting, for the line saying how many keep for tomorrow when it ends at the day's time. */
    val cardsLeft get() = main.size + learning.size

    /** The earliest of [cards] due, or with [random] any of them, but not the card just shown while another is there. */
    private fun pick(cards: List<Card>): Card? {
        if (random == null) return cards.firstOrNull()
        return cards.filter { it.id != lastShownId }.ifEmpty { cards }.randomOrNull(random)
    }

    /** Record the answered card. Steps that land before [endOfDay] come back this sitting. */
    fun answered(updated: Card, endOfDay: Long) {
        val before = learning.firstOrNull { it.id == updated.id }
        val shown = before ?: main.firstOrNull { it.id == updated.id }
        answers++
        if (updated.id == hintId) hintAnswered = true
        remove(updated.id)
        val staysLearning = updated.state.inSteps && updated.dueAt < endOfDay
        // A Right moves a card on a step; a Wrong puts it back to the first (a new card starts at step 0).
        val stepBefore = if (shown?.state?.inSteps == true) shown.step ?: 0 else if (shown?.state == CardState.NEW) 0 else Int.MAX_VALUE
        heldRightId = if (staysLearning && (updated.step ?: 0) > stepBefore) updated.id else null
        // A Wrong going back a step explains itself.
        if (heldRightId != null) steppedForward.add(updated.id) else steppedForward.remove(updated.id)
        if (staysLearning) {
            learning.add(updated)
            learning.sortBy { it.dueAt }
        }
    }

    /** Put a card back as it was before an undone answer. */
    fun restore(card: Card) {
        remove(card.id)
        if (card.state.inSteps) {
            learning.add(card)
            learning.sortBy { it.dueAt }
        } else {
            main.addFirst(card)
        }
        lastShownId = null
        heldRightId = null
        // The undone Right never happened; if it answered the card with the hint, that card says it again.
        steppedForward.remove(card.id)
        if (card.id == hintId) hintAnswered = false
    }

    /** Take a card out of this sitting, as when its word is reset or suspended mid-review. */
    fun drop(id: Long) {
        remove(id)
        // It left before it was answered, so another card can have the hint.
        if (id == hintId && !hintAnswered) hintId = null
    }

    private fun remove(id: Long) {
        main.removeAll { it.id == id }
        learning.removeAll { it.id == id }
    }

    /** Learning cards counted but not due yet: [soon] within the learn-ahead window, [later] past it. */
    data class ComingDue(val soon: Int, val later: Int) {
        val total get() = soon + later

        /**
         * When they come back, the one phrase every screen gives for it (#1725): "in the next few minutes" only while
         * none is due past the learn-ahead window.
         */
        val whenBack get() = if (later == 0) "in the next few minutes" else "later today"
    }

    companion object {
        /**
         * Why a sitting with new words asks more answers than it has cards ([stepsAhead]). Not "twice": a word started
         * yesterday may have a step left, and a miss adds more (#1863).
         */
        const val STEPS_LINE = "New words come back a few times today."

        /**
         * The line under a sitting's counts before its first answer, when it counts learning cards not due yet
         * ([comingDue]): "14 due now, plus 5 coming due in the next few minutes", so Home's "Review 14 due" and
         * the header's "19 learning" add up; the Review tab counts and says it as the header does (#1397, #1696).
         * Null when every card counted is due.
         */
        fun comingDueLine(counted: Int, coming: ComingDue): String? {
            if (coming.total == 0) return null
            val due = counted - coming.total
            return if (due > 0) "$due due now, plus ${coming.total} coming due ${coming.whenBack}."
            else "${if (coming.total == 1) "This one comes" else "These ${coming.total} come"} due ${coming.whenBack}."
        }

        /**
         * [reviews] and [newCards] in the order a sitting that may end at the day's time asks them (#1412): the reviews
         * [atRisk] first, the least likely to be recalled first; then the rest, the least safe first, with the new cards
         * spread evenly through them, as they have nothing to forget. Retrievability is rounded to [RISK_STEP], and
         * cards in a step come in a shuffled order with [random], so words met together don't come back in the order
         * they were read (#336).
         */
        fun byRisk(reviews: List<Card>, newCards: List<Card>, clock: StudyClock, now: Long, fsrs: Fsrs = Fsrs(), random: Random? = null): List<Card> {
            val today = clock.dayOf(now)
            fun recall(c: Card): Double {
                val s = c.stability ?: return 0.0
                val last = c.lastReviewAt ?: return 0.0
                return fsrs.retrievability(s, (today - clock.dayOf(last)).toInt())
            }
            fun ordered(cards: List<Card>) = (random?.let(cards::shuffled) ?: cards).sortedBy { Math.floor(recall(it) / RISK_STEP) }
            val (risky, rest) = reviews.partition { atRisk(it, clock.startOf(today)) }
            return ordered(risky) + interleave(ordered(rest), random?.let(newCards::shuffled) ?: newCards)
        }

        /**
         * A review most at risk: overdue, carried over from an earlier day (due before [startOfToday]), or lapsed
         * once already. These are asked first, so a sitting that ends at the day's time leaves the safest (#1412).
         */
        fun atRisk(card: Card, startOfToday: Long) = card.dueAt < startOfToday || card.lapses > 0

        /** The step retrievability is rounded to when ordering by risk ([byRisk]). */
        const val RISK_STEP = 0.02

        /** A learning card due within this long is shown now; the counts use the same window (#940). */
        const val LEARN_AHEAD_MILLIS = 20 * 60_000L

        /** Spread [b] evenly through [a], keeping each list's order. */
        fun <T> interleave(a: List<T>, b: List<T>): List<T> {
            val out = ArrayList<T>(a.size + b.size)
            var i = 0
            var j = 0
            while (i < a.size || j < b.size) {
                val posA = (i + 1).toDouble() / (a.size + 1)
                val posB = (j + 1).toDouble() / (b.size + 1)
                if (j >= b.size || (i < a.size && posA <= posB)) out.add(a[i++]) else out.add(b[j++])
            }
            return out
        }
    }
}
