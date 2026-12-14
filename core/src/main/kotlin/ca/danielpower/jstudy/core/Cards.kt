package ca.danielpower.jstudy.core

import kotlin.random.Random

enum class Direction(val value: Int) {
    /** Japanese on the front, meaning on the back. */
    RECOGNITION(0),

    /** Meaning on the front, Japanese on the back. */
    PRODUCTION(1),
    ;

    companion object {
        fun of(value: Int) = entries.first { it.value == value }
    }
}

enum class CardState(val value: Int) {
    NEW(0),
    LEARNING(1),
    REVIEW(2),
    RELEARNING(3),
    ;

    val inSteps get() = this == LEARNING || this == RELEARNING

    companion object {
        fun of(value: Int) = entries.first { it.value == value }
    }
}

/**
 * How a word was started. Only [STORY] words count against the daily limit,
 * and imported or level-filled words stay out of Home's Recent row.
 * Stored in the app's database: don't renumber.
 */
enum class StartSource(val value: Int) {
    /** Introduced by finishing a story. */
    STORY(0),

    /** Marked known by hand. */
    KNOWN(1),

    /** Imported from Renshuu. */
    IMPORT(2),

    /** Filled in from the level you can already read. */
    LEVEL(3),
    ;

    /** Shown among the week's new words on Home. */
    val recent get() = this == STORY || this == KNOWN

    companion object {
        fun of(value: Int) = entries.first { it.value == value }
    }
}

/**
 * Where a word the reading level filled in stands once it's left the fill (#793). Until then it's the
 * fill's and has no English → Japanese card. Whatever its status, its first review, until it's
 * answered, waits on the daily budget ([ReviewBudget]). Stored in the app's database: don't renumber.
 */
enum class FillStatus(val value: Int) {
    /**
     * Answered Right on its first review: confirmed known, as the level said, and out of reviews for
     * good, so the fill brings no repeats. Reading still moves its mastery. It becomes [ORDINARY] if
     * you look it up in a chapter or a chapter brings it in.
     */
    KNOWN(1),

    /**
     * An ordinary card, as a story word's: missed on its first review, looked up in a finished chapter,
     * or brought in by one (the first chapter on the path to use it). Once its first review is answered
     * it keeps its schedule and the budget never holds it back. It gets its English → Japanese card,
     * which waits until the fill's first reviews are all in ([ReviewBudget.productionCap]).
     */
    ORDINARY(2),
    ;

    companion object {
        fun of(value: Int) = entries.first { it.value == value }

        /** After a filled word's first answer. */
        fun answered(correct: Boolean) = if (correct) KNOWN else ORDINARY

        /**
         * After a finished chapter that uses a filled word whose status is [status] (null: still the
         * fill's): ordinary if you [lookedUp] it or the chapter [bringsIn] it, else as it was.
         */
        fun read(status: FillStatus?, lookedUp: Boolean, bringsIn: Boolean): FillStatus? =
            if (status != ORDINARY && (lookedUp || bringsIn)) ORDINARY else status
    }
}

data class Card(
    val id: Long,
    val wordId: Long,
    val direction: Direction,
    val state: CardState = CardState.NEW,
    val step: Int? = null,
    val stability: Double? = null,
    val difficulty: Double? = null,
    /** When the card is next due. For review cards this is the start of a study day. */
    val dueAt: Long = 0,
    val lastReviewAt: Long? = null,
    val reps: Int = 0,
    val lapses: Int = 0,
    /** Study day the word was started, whichever way ([startSource]). */
    val introducedDay: Long? = null,
    val startSource: StartSource = StartSource.STORY,
    /**
     * Whether a story keeps this word's reading past [MasteryRules.HIDE_AT] until the card tests it bare
     * (no furigana or romaji over its kanji). Set when a Right with the reading shown takes the word
     * across [MasteryRules.HIDE_AT], so the card, not a story, is the first to hide it (#1117), and by a
     * bare miss; cleared by a bare Right, an English → Japanese Right ([Reviewer.freesReading]), reading
     * taking the word across, marking it known, or [Reviewer.HOLD_MILLIS] after it was set ([heldAt], #1415).
     * Growth from reading alone never sets it, so a reader who doesn't review loses furigana at 40 (#1142).
     */
    val readingHeld: Boolean = false,
    /** When [readingHeld] was last set, by a Right across or a bare miss; null while it isn't held. */
    val heldAt: Long? = null,
)

data class WordProgress(
    val wordId: Long,
    /**
     * Derived from the recognition card's stability by [MasteryRules.fromStability]
     * and kept here so lists can sort and filter by it.
     */
    val mastery: Int = 0,
    val productionUnlocked: Boolean = false,
)

/** What a [ReviewLog] row records. Stored in the app's database: don't renumber. */
enum class LogKind(val value: Int) {
    /** A Wrong or Right answer to a card. */
    ANSWER(0),

    /** A word read in a story ([Reviewer.read]). */
    READ(1),

    /** A word marked known, imported or filled in by reading level. */
    KNOWN(2),

    /**
     * A Japanese → English card answered Right by its word's English → Japanese Right ([Reviewer.produced], #1820). It
     * moves mastery as an answer does, but isn't one you gave, so it stays out of answer counts and recall.
     */
    PRODUCED(3),

    /**
     * A Japanese → English card answered Right by reading its word in a story, untapped, close to its review
     * ([Reviewer.readCredits], [Reviewer.readCredit], #1820, #1881). It moves the card as a Right answer would, but isn't
     * one you gave, so it stays out of answer counts, recall and the miss rates, and an analysis can tell it apart.
     */
    READ_CREDIT(4),
    ;

    /** Whether it's an answer you gave, which answer counts, recall, the miss rates and the review cap count (`kind = 0`). */
    val isAnswer: Boolean get() = this == ANSWER

    companion object {
        fun of(value: Int) = entries.first { it.value == value }
    }
}

data class ReviewLog(
    val cardId: Long,
    val reviewedAt: Long,
    val day: Long,
    val correct: Boolean,
    val stateBefore: CardState,
    val stateAfter: CardState,
    /** Whole study days since the previous review; null for a new card. */
    val elapsedDays: Int?,
    val stabilityAfter: Double,
    val difficultyAfter: Double,
    val dueAt: Long,
    val masteryBefore: Int,
    val masteryAfter: Int,
    /** Only answers count in review stats and the review cap; reads and known words just move mastery. */
    val kind: LogKind = LogKind.ANSWER,
)

data class Answer(
    val card: Card,
    val progress: WordProgress,
    /** True when this answer unlocked the word's production card. */
    val unlockedProduction: Boolean,
    val log: ReviewLog,
)

/** Applies one Wrong or Right answer: FSRS scheduling plus mastery. */
class Reviewer(
    private val fsrs: Fsrs,
    private val clock: StudyClock,
) {
    /**
     * When a production card unlocked at [now] is first due: the next
     * rollover, so it never joins a sitting that's already said it's done.
     */
    fun productionDue(now: Long): Long = clock.startOf(clock.dayOf(now) + 1)

    /**
     * A Wrong or Right answer. [filled] says [card] is a word the reading level filled in, still the
     * fill's: awaiting its first answer ([FillStatus]). Its card began that way, which the app knows
     * from the fill's status; the default goes by how the card began. [bare] says the front showed the
     * word with no reading over its kanji, as the stories write it: Right, a story may hide it ([Card.readingHeld]
     * clears); Wrong, a story shows it until the next bare Right (#2021): held, or below known by its mastery. A Right with the reading
     * shown that takes the word across [MasteryRules.HIDE_AT] holds it too: a story mustn't be the first to test
     * it; and so does one to a card that had [lapsed], as its reading came back for it. [recognition] is the word's
     * Japanese → English card, for a new English → Japanese card's first answer ([seeded]).
     */
    fun answer(
        card: Card,
        progress: WordProgress,
        correct: Boolean,
        now: Long,
        fuzz: Random? = null,
        filled: Boolean = card.startSource == StartSource.LEVEL && card.direction == Direction.RECOGNITION,
        bare: Boolean = false,
        recognition: Card? = null,
    ): Answer {
        if (correct && card.direction == Direction.PRODUCTION && card.state == CardState.NEW && recognition != null && seeds(recognition)) {
            return seeded(card, progress, recognition, now, fuzz)
        }
        val graded = grade(card, progress, if (correct) Rating.GOOD else Rating.AGAIN, now, fuzz, unlocks = !filled, guessed = filled)
        val answer = if (correct && provesKnown(card, filled)) known(graded, now, fuzz) else graded
        if (card.direction != Direction.RECOGNITION) return answer
        // A bare Wrong holds it, and a Wrong with it shown that leaves the word known (below, its mastery shows the reading,
        // and the Right back across holds it); so does a Right with it shown to a card overdue or crossing known (#2021).
        val sets = if (correct) !bare && (crosses(progress, answer) || lapsed(card, now, filled)) else bare || answer.progress.mastery >= MasteryRules.HIDE_AT
        val held = when {
            sets -> true
            bare -> false
            else -> card.readingHeld
        }
        val heldAt = if (sets) now else card.heldAt.takeIf { held }
        val kept = answer.copy(card = answer.card.copy(readingHeld = held, heldAt = heldAt))
        return if (sets) bareTestSoon(kept, now) else kept
    }

    /**
     * The answer that holds a word's reading ([Card.readingHeld]) brings its Japanese → English card due within
     * [HOLD_TEST_DAYS], for the bare test that lets it go (#1820, Lesson Planner): a Right there frees it, a Wrong
     * keeps it. Its English → Japanese card had done that the day after the word was known, but comes only at
     * [MasteryRules.PRODUCTION_AT] now, and the first reading to fade in a story had moved from day 4 to day 10. Only
     * that answer: a Right with the reading shown on a card still held keeps FSRS's date, or a learner who always shows
     * the reading would be asked every few days until [HOLD_MILLIS], the backstop. Not the next day: an answer a day
     * after the last adds little stability, and a month's load at three chapters a day rose by about 6.5 answers a day
     * in its fourth week (FillLoadTest). Only while the card's front will be bare (in
     * review, at [MasteryRules.HIDE_AT] or more): below that, every front shows the reading. Never later than FSRS has it.
     */
    private fun bareTestSoon(answer: Answer, now: Long): Answer {
        if (answer.card.state != CardState.REVIEW || answer.progress.mastery < MasteryRules.HIDE_AT) return answer
        val by = clock.startOf(clock.dayOf(now) + HOLD_TEST_DAYS)
        if (answer.card.dueAt <= by) return answer
        return answer.copy(card = answer.card.copy(dueAt = by), log = answer.log.copy(dueAt = by))
    }

    /**
     * Whether [card]'s recognition has lapsed at [now] by being overdue (#2021, Lesson Planner): a Japanese → English
     * review card due before yesterday, so it slipped past a whole study day, as Home's catching up counts it (#1715).
     * Its reading comes back in stories ([Card.readingHeld], set by [lapse]) until a bare Right; a card a day's time
     * kept for tomorrow isn't. The app holds every such card's reading when the study day starts, from [lapsedBefore].
     * Nor is a [filled] word, the reading level's still waiting on its first review or confirmed known by it
     * ([FillStatus]): the one waits on the daily budget, the other has left reviews, so neither has a bare test coming
     * and a hold could only end at the backstop (the app's ProgressStore.holdLapsed leaves them out too, #2021).
     */
    fun lapsed(card: Card, now: Long, filled: Boolean = false): Boolean =
        !filled && card.direction == Direction.RECOGNITION && card.state == CardState.REVIEW && card.dueAt < lapsedBefore(now)

    /** The due date before which a review card has [lapsed] at [now]: the start of yesterday. */
    fun lapsedBefore(now: Long): Long = clock.startOf(clock.dayOf(now) - 1)

    /** [card] with its reading held, as [lapsed] says, or null when it hasn't lapsed or is held already. */
    fun lapse(card: Card, now: Long): Card? =
        if (card.readingHeld || !lapsed(card, now)) null else card.copy(readingHeld = true, heldAt = now)

    /**
     * Whether a [correct] answer to [card] frees its word's reading for stories ([Card.readingHeld] on the Japanese →
     * English card clears): an English → Japanese Right, as recalling えき and checking it against 駅 with its reading
     * tests the sound, and that card came the day after the word was known. Below 40 the Japanese →
     * English card always shows the reading, so a reviewer's every word crossed held, and its next bare test was a
     * whole interval on: no reading faded in three weeks (#1415). A Wrong there holds nothing. Since #1820 that card
     * unlocks only at [MasteryRules.PRODUCTION_AT], so a held card comes due for its bare test within days ([bareTestSoon]).
     */
    fun freesReading(card: Card, correct: Boolean): Boolean = correct && recalls(card)

    /**
     * Whether a Right on English → Japanese [card] was recalled, not just shown, so it counts for the word's Japanese →
     * English card too ([produced], [freesReading]): one from review or a new card's first. A Right on its steps comes a
     * minute after a Wrong showed the answer, so it answers only [card], and the Wrong's [retest] stands (#2103:
     * コーヒー's Japanese → English card grew from 35.6 days to 86, with no retest).
     */
    private fun recalls(card: Card) =
        card.direction == Direction.PRODUCTION && (card.state == CardState.REVIEW || card.state == CardState.NEW)

    /**
     * The word's Japanese → English [recognition] card after an answer to its English → Japanese [card], or null when it
     * stays as it was (#1751). A Wrong there doesn't prove you can't read the word, so it changes no mastery or
     * furigana; it brings the Japanese → English card due at the next rollover instead, and a miss there brings the
     * reading back as any miss does. Never the same day, as the answer was just shown, and never later than it was due:
     * a card in its steps, or due by then, is left alone, so more misses before the rollover change nothing. [extraDays]
     * is Study more's pull on today ([StudyAhead.extraOn]): a card due within it is in today's queue, so the retest goes
     * past it. Study more tapped after the miss pulls it in as it does any card due tomorrow, as asked.
     */
    fun retest(card: Card, correct: Boolean, recognition: Card, now: Long, extraDays: Int = 0): Card? {
        if (correct || card.direction != Direction.PRODUCTION) return null
        require(recognition.wordId == card.wordId && recognition.direction == Direction.RECOGNITION)
        val tomorrow = clock.startOf(clock.dayOf(now) + 1 + extraDays)
        if (recognition.state != CardState.REVIEW || recognition.dueAt <= tomorrow) return null
        return recognition.copy(dueAt = tomorrow)
    }

    /**
     * The word's Japanese → English [recognition] card answered Right, as an English → Japanese Right to [card] answers
     * it too (#1820): recalling えき for "station" and checking it against 駅 with its reading tests the word both ways.
     * Null when it isn't a Right or [recognition] isn't past its steps. Its mastery moves as an answer's would, but it's
     * logged as [LogKind.PRODUCED], not an answer you gave. It frees the reading for stories ([freesReading]). Never
     * brings the card sooner: a Right only grows stability, and its interval runs from today. A Wrong is [retest]'s.
     * Only a Right from review or a new card's first ([recalls]).
     */
    fun produced(card: Card, correct: Boolean, recognition: Card, progress: WordProgress, now: Long, fuzz: Random? = null): Answer? {
        if (!correct || !recalls(card) || recognition.state != CardState.REVIEW) return null
        require(recognition.wordId == card.wordId && recognition.direction == Direction.RECOGNITION)
        val graded = grade(recognition, progress, Rating.GOOD, now, fuzz, unlocks = false)
        return graded.copy(
            card = graded.card.copy(readingHeld = false, heldAt = null),
            log = graded.log.copy(kind = LogKind.PRODUCED),
        )
    }

    /**
     * A new English → Japanese [card]'s first answer, Right: it goes straight to review from [PRODUCTION_SEED] of its
     * word's Japanese → English [recognition] card's stability and that card's difficulty (#1820), never less than a
     * new card's first Right gives. The word is known by then (mastery 40, a week's stability), so its learning steps
     * and first short intervals asked again what the other card had shown. A Wrong takes the steps, as any new card,
     * and so does one whose word didn't start from a story ([seeds]).
     */
    /**
     * Whether [recognition]'s stability is the learner's own, for [seeded]: a word a story started, past its steps. A
     * word your level, an import or "I know this" started has a stability that's only a guess until answered, and its
     * English → Japanese card takes the steps, never jumping to a month (#793).
     */
    private fun seeds(recognition: Card) = recognition.state == CardState.REVIEW && recognition.startSource == StartSource.STORY

    private fun seeded(card: Card, progress: WordProgress, recognition: Card, now: Long, fuzz: Random?): Answer {
        val today = clock.dayOf(now)
        val first = fsrs.review(FsrsMemory.NEW, Rating.GOOD, null).memory
        val stability = maxOf((recognition.stability ?: 0.0) * PRODUCTION_SEED, first.stability!!)
        val difficulty = recognition.difficulty ?: first.difficulty!!
        val days = fsrs.nextInterval(stability).let { if (fuzz != null) fsrs.fuzzed(it, fuzz) else it }
        val dueAt = clock.startOf(today + days)
        return Answer(
            card = card.copy(
                state = CardState.REVIEW,
                step = null,
                stability = stability,
                difficulty = difficulty,
                dueAt = dueAt,
                lastReviewAt = now,
                reps = card.reps + 1,
                introducedDay = card.introducedDay ?: today,
            ),
            progress = progress,
            unlockedProduction = false,
            log = ReviewLog(
                cardId = card.id,
                reviewedAt = now,
                day = today,
                correct = true,
                stateBefore = CardState.NEW,
                stateAfter = CardState.REVIEW,
                elapsedDays = null,
                stabilityAfter = stability,
                difficultyAfter = difficulty,
                dueAt = dueAt,
                masteryBefore = progress.mastery,
                masteryAfter = progress.mastery,
            ),
        )
    }

    /** Whether [answer] takes the word from under [MasteryRules.HIDE_AT] to it or past. */
    private fun crosses(before: WordProgress, answer: Answer) =
        before.mastery < MasteryRules.HIDE_AT && answer.progress.mastery >= MasteryRules.HIDE_AT

    /**
     * Whether a Right answer to [card] shows its filled-in word is known, as the level guessed (#539):
     * its first answer, Right ([FillStatus.KNOWN]). Such a word was going to climb the whole ladder
     * again, a few days at a time, and made most of a new learner's reviews. A miss puts the word on
     * the usual schedule for good.
     */
    private fun provesKnown(card: Card, filled: Boolean): Boolean =
        filled && card.direction == Direction.RECOGNITION && card.state == CardState.REVIEW

    /**
     * [answer] with its card's stability raised to at least [KNOWN_STABILITY], so its mastery says known,
     * never mastered. Never lowers it: a word already further out keeps what FSRS gives. It leaves reviews
     * then ([FillStatus.KNOWN]); the due date it's given, one to two intervals out with [fuzz] (29 to 58
     * days, #545), only counts if a story makes it an ordinary card again. It gets no English → Japanese card.
     */
    private fun known(answer: Answer, now: Long, fuzz: Random?): Answer {
        val stability = maxOf(answer.card.stability!!, KNOWN_STABILITY)
        if (answer.card.state == CardState.REVIEW && stability == answer.card.stability) return answer
        val days = fsrs.nextInterval(stability).let { if (fuzz != null) fuzz.nextInt(it, KNOWN_SPREAD * it + 1) else it }
        val dueAt = clock.startOf(clock.dayOf(now) + days)
        val mastery = maxOf(MasteryRules.fromStability(stability), answer.progress.mastery)
        return answer.copy(
            card = answer.card.copy(state = CardState.REVIEW, step = null, stability = stability, dueAt = dueAt),
            progress = answer.progress.copy(mastery = mastery),
            log = answer.log.copy(stateAfter = CardState.REVIEW, stabilityAfter = stability, dueAt = dueAt, masteryAfter = mastery),
        )
    }

    /**
     * Whether reading [card]'s word in a story without looking it up counts
     * as a [read]: a review card once it's due, or a word still in learning
     * at most once a study day, so a word only ever read still grows. A word
     * the reading level filled in counts before its first review too, from
     * the day after the fill: meeting it is evidence you know it (#347).
     */
    fun readCounts(card: Card, now: Long): Boolean = when (card.state) {
        CardState.REVIEW -> card.dueAt <= now || awaitsFirstReview(card) && lastSeenDay(card)!! < clock.dayOf(now)
        CardState.LEARNING -> lastSeenDay(card)?.let { it < clock.dayOf(now) } ?: false
        else -> false
    }

    /**
     * Whether reading [card]'s word in a chapter answers its Japanese → English card Right ([readCredit], #1820's rrw3):
     * a card past its steps, due within [READ_CREDIT_DAYS] (by the end of the third study day from today) or overdue by
     * at most as many (a card longer overdue, after a break, takes the [read] share as before; JWJ Orchestrator on
     * #1881), not answered, read or credited yet today, so once a day at most. Only a word read untapped ([tapped]),
     * with its furigana shown or not (Lesson Planner on #1881: barring furigana left about 11 credits a day;
     * [readCredit] holds a shown reading it takes across known). Not a card whose reading is held ([Card.readingHeld]):
     * its bare test, due within [HOLD_TEST_DAYS], is the answer that lets it go, and a credit first would keep it held
     * to the backstop (JWJ UX Enthusiast on #1881). A word the reading level filled in that's still the fill's isn't:
     * its first review settles it, and waits on the budget (#793).
     */
    fun readCredits(card: Card, now: Long, tapped: Boolean, filled: Boolean = false): Boolean {
        if (tapped || filled || card.direction != Direction.RECOGNITION || card.state != CardState.REVIEW) return false
        // A held reading waits for its bare test, which falls inside the window: a read there would answer for it. Not an
        // overdue card's: read with its reading shown again, the credit holds it and brings that test soon (#2021).
        if (card.readingHeld && !lapsed(card, now)) return false
        val today = clock.dayOf(now)
        if (card.lastReviewAt?.let { clock.dayOf(it) >= today } == true) return false
        return card.dueAt < clock.startOf(today + READ_CREDIT_DAYS + 1) && card.dueAt >= clock.startOf(today - READ_CREDIT_DAYS)
    }

    /**
     * A word read as [readCredits] allows: a Right on its Japanese → English [card], with FSRS, as #1820's ReplaySim
     * models it, logged as [LogKind.READ_CREDIT]; its English → Japanese card unlocks as a Right's would. Read with
     * its reading shown ([aided], [Furigana.aided]), it's a Right with the reading shown: one that takes the word across
     * known holds its reading for a bare test (#1142, #1881, Daniel's rule; JWJ Orchestrator and Lesson Planner), and
     * brings that test soon ([bareTestSoon]). Read without it, it holds nothing. Either way a credit never lets a held
     * reading go: only a bare answer or the backstop does.
     */
    fun readCredit(card: Card, progress: WordProgress, now: Long, aided: Boolean, fuzz: Random? = null): Answer {
        val answer = answer(card, progress, correct = true, now = now, fuzz = fuzz, filled = false, bare = !aided)
        val kept = if (card.readingHeld) answer.card.copy(readingHeld = true, heldAt = card.heldAt) else answer.card
        return answer.copy(card = kept, log = answer.log.copy(kind = LogKind.READ_CREDIT))
    }

    /** A word the reading level filled in that hasn't been answered or read since. */
    private fun awaitsFirstReview(card: Card) = card.startSource == StartSource.LEVEL && card.reps == 0 && card.lastReviewAt != null

    /**
     * A word read in a story without looking it up. Context helps in a
     * story, so it's worth [READ_SHARE] of a Right answer's stability gain,
     * and leaves difficulty alone. A word still in learning goes to review,
     * from [READ_START_STABILITY] if no answer has given it one yet. Read
     * before it's due, its review never comes sooner than it would have:
     * a level's words trickle in over months, and a read shouldn't undo that. A [filled] word, one
     * still the fill's or confirmed known ([FillStatus]), gets no English → Japanese card from it,
     * and keeps its day: put back by reads, the first reviews of words the first chapters all use
     * came due together two weeks on, past what the daily budget takes (#793).
     */
    fun read(card: Card, progress: WordProgress, now: Long, fuzz: Random? = null, filled: Boolean = false): Answer {
        require(card.state == CardState.REVIEW || card.state == CardState.LEARNING)
        val graded = grade(card, progress, Rating.GOOD, now, fuzz, read = true, unlocks = !filled)
        // Reading that takes the word across the line is reason enough to hide its reading (#1142), but a lapsed
        // card's read, with its reading shown again, holds it for a bare test (#2021).
        val read = when {
            lapsed(card, now, filled) -> graded.copy(card = graded.card.copy(readingHeld = true, heldAt = card.heldAt ?: now))
            crosses(progress, graded) -> graded.copy(card = graded.card.copy(readingHeld = false, heldAt = null))
            else -> graded
        }
        if (card.state != CardState.REVIEW || read.card.dueAt >= card.dueAt && !filled) return read
        return read.copy(card = read.card.copy(dueAt = card.dueAt), log = read.log.copy(dueAt = card.dueAt))
    }

    private fun lastSeenDay(card: Card): Long? = card.lastReviewAt?.let { clock.dayOf(it) } ?: card.introducedDay

    /** [guessed] says the word's mastery is the reading level's guess, not an answer's ([MasteryRules.afterMiss]). */
    private fun grade(card: Card, progress: WordProgress, rating: Rating, now: Long, fuzz: Random?, read: Boolean = false, unlocks: Boolean = true, guessed: Boolean = false): Answer {
        require(card.wordId == progress.wordId)
        val correct = rating != Rating.AGAIN
        val today = clock.dayOf(now)
        val memory = if (read) {
            FsrsMemory(
                state = FsrsState.REVIEW,
                step = null,
                stability = card.stability ?: READ_START_STABILITY,
                difficulty = card.difficulty ?: fsrs.startingDifficulty(Rating.GOOD),
            )
        } else if (card.state == CardState.NEW) {
            FsrsMemory.NEW
        } else {
            FsrsMemory(
                state = when (card.state) {
                    CardState.REVIEW -> FsrsState.REVIEW
                    CardState.RELEARNING -> FsrsState.RELEARNING
                    else -> FsrsState.LEARNING
                },
                step = card.step,
                stability = card.stability,
                difficulty = card.difficulty,
            )
        }
        val since = if (read) lastSeenDay(card) else card.lastReviewAt?.let { clock.dayOf(it) }
        val elapsed = since?.let { (today - it).toInt().coerceAtLeast(0) }
        val result = if (read) fsrs.read(memory, elapsed, READ_SHARE, fuzz) else fsrs.review(memory, rating, elapsed, fuzz)

        val dueAt = when (val interval = result.interval) {
            is FsrsInterval.Minutes -> now + (interval.minutes * 60_000).toLong()
            is FsrsInterval.Days -> clock.startOf(today + interval.days)
        }
        val state = when (result.memory.state) {
            FsrsState.LEARNING -> CardState.LEARNING
            FsrsState.REVIEW -> CardState.REVIEW
            FsrsState.RELEARNING -> CardState.RELEARNING
        }

        // Mastery follows the card you see the word itself on. Production
        // reviews schedule their own card but leave it alone.
        val newMastery = when {
            card.direction == Direction.PRODUCTION -> progress.mastery
            !correct -> MasteryRules.afterMiss(progress.mastery, result.memory.stability, guessed)
            else -> MasteryRules.afterRight(progress.mastery, result.memory.stability)
        }
        val unlock = correct && unlocks && unlocksProduction(card, progress, newMastery)

        val updated = card.copy(
            state = state,
            step = result.memory.step,
            stability = result.memory.stability,
            difficulty = result.memory.difficulty,
            dueAt = dueAt,
            lastReviewAt = now,
            reps = card.reps + 1,
            lapses = card.lapses + if (card.state == CardState.REVIEW && !correct) 1 else 0,
            // A word marked known starts as a review, and never counts as a new word,
            // even once a lapse has put it back through relearning.
            introducedDay = card.introducedDay ?: today.takeIf { card.state == CardState.NEW || card.state == CardState.LEARNING },
        )
        return Answer(
            card = updated,
            progress = progress.copy(
                mastery = newMastery,
                productionUnlocked = progress.productionUnlocked || unlock,
            ),
            unlockedProduction = unlock,
            log = ReviewLog(
                cardId = card.id,
                reviewedAt = now,
                day = today,
                correct = correct,
                stateBefore = card.state,
                stateAfter = state,
                elapsedDays = elapsed,
                stabilityAfter = result.memory.stability!!,
                difficultyAfter = result.memory.difficulty!!,
                dueAt = dueAt,
                masteryBefore = progress.mastery,
                masteryAfter = newMastery,
                kind = if (read) LogKind.READ else LogKind.ANSWER,
            ),
        )
    }

    companion object {
        /**
         * Share of a Right answer's stability gain that a read gives. With
         * [READ_START_STABILITY], ten reads, counting the one that starts the
         * word, take a new word to mastery 40.
         */
        const val READ_SHARE = 0.06

        /**
         * How many days ahead a review card's due date may be for reading its word to answer it ([readCredits], #1820):
         * three, Lesson Planner's rrw3, which cut nearly as many cards as crediting every read with a quarter the credits.
         */
        const val READ_CREDIT_DAYS = 3

        /** Stability (mastery 0) a read starts from for a word no answer has given one yet. */
        const val READ_START_STABILITY = 1.0

        /**
         * Stability in days, and so the interval, that a filled-in word gets when a Right answer shows
         * it's known ([provesKnown]): about a month, still known, not mastered, since one answer with
         * the reading a tap away doesn't prove the kanji. The next Right answer takes it past.
         */
        val KNOWN_STABILITY = MasteryRules.stabilityFor(MasteryRules.OFF_AT - 1)

        /**
         * Share of its word's Japanese → English stability a new English → Japanese card starts review from at its first
         * Right ([seeded], #1820): half, as producing a word is harder than reading it (Orchestrator's 3c).
         */
        const val PRODUCTION_SEED = 0.5

        /** How many of its intervals out, at most, a word shown known comes back ([known]). */
        const val KNOWN_SPREAD = 2

        /**
         * How long a story keeps a held reading ([Card.readingHeld]) at most, whatever the cards say (#1415): the bare
         * test that usually frees it ([bareTestSoon]) may be missed or skipped, and the pane gives the reading on a tap.
         * Four days since #1820 (Lesson Planner; a week before), as the English → Japanese card no longer frees it early.
         */
        const val HOLD_MILLIS = 4 * 24 * 60 * 60 * 1000L

        /** How many days on, at most, a held word's card comes due for its bare test ([bareTestSoon], #1820). */
        const val HOLD_TEST_DAYS = 3
    }

    /**
     * First sight of a new word you don't know yet. Nothing is graded: the
     * card enters its first learning step, and its first FSRS review is the
     * next time you see it.
     */
    fun introduce(card: Card, now: Long): Card {
        require(card.state == CardState.NEW)
        val firstStep = fsrs.learningStepsMinutes.firstOrNull() ?: 0.0
        return card.copy(
            state = CardState.LEARNING,
            step = 0,
            stability = null,
            difficulty = null,
            dueAt = now + (firstStep * 60_000).toLong(),
            introducedDay = clock.dayOf(now),
        )
    }

    /**
     * Mark a word you already know. The card skips learning and gets a
     * review schedule to match the chosen mastery, so it still comes back
     * for occasional checks. The first review lands on a random day within
     * that interval, so marking many words at once doesn't bunch them up.
     *
     * A word that wasn't started yet, or was started today, counts as started
     * today from [source], so it's in the words graph from today but never
     * against the daily limit. One started on an earlier day keeps that day.
     */
    fun markKnown(card: Card, progress: WordProgress, mastery: Int, now: Long, random: Random, source: StartSource = StartSource.KNOWN): Known {
        val newMastery = mastery.coerceIn(0, MasteryRules.MAX)
        val days = MasteryRules.stabilityDays(newMastery)
        // The exact stability, so the next answer doesn't move mastery on its own.
        return known(card, progress, newMastery, MasteryRules.stabilityFor(newMastery), 1 + random.nextInt(days), now, source)
    }

    /**
     * Mark a word known with a stability of [days], as the reading level
     * does, first due [firstDue] days from today ([ReadLevel.firstDays]).
     * Its English-to-Japanese card waits until the word becomes an ordinary
     * card ([FillStatus.ORDINARY], [meet]): the level is only a guess (#325, #793).
     */
    fun markKnownFor(card: Card, progress: WordProgress, days: Int, firstDue: Int, now: Long): Known =
        known(card, progress, MasteryRules.fromStability(days.toDouble()), days.toDouble(), firstDue, now, StartSource.LEVEL, unlocks = false)

    /**
     * A filled word becoming an ordinary card ([FillStatus.ORDINARY]): the progress with its
     * English-to-Japanese card unlocked, when the reading level held it back ([markKnownFor]), else null.
     */
    fun meet(card: Card, progress: WordProgress): WordProgress? =
        progress.copy(productionUnlocked = true).takeIf {
            card.state == CardState.REVIEW && unlocksProduction(card, progress, progress.mastery)
        }

    /**
     * Whether [card], at [mastery], unlocks its word's English → Japanese card: a Japanese → English card reaching
     * [MasteryRules.PRODUCTION_AT] with it still locked. The one rule for answers, reads and read credits ([grade]), words
     * marked known ([known]) and filled words becoming ordinary ([meet]), so a change to it is made once (#1925).
     */
    private fun unlocksProduction(card: Card, progress: WordProgress, mastery: Int) =
        card.direction == Direction.RECOGNITION && !progress.productionUnlocked && mastery >= MasteryRules.PRODUCTION_AT

    private fun known(card: Card, progress: WordProgress, newMastery: Int, stability: Double, firstDue: Int, now: Long, source: StartSource, unlocks: Boolean = true): Known {
        require(card.wordId == progress.wordId)
        val today = clock.dayOf(now)
        val startsToday = card.state == CardState.NEW || card.introducedDay == today
        val unlock = unlocks && unlocksProduction(card, progress, newMastery)
        val updated = card.copy(
            state = CardState.REVIEW,
            step = null,
            // At 90% target retention the FSRS interval equals the stability.
            stability = stability,
            difficulty = fsrs.startingDifficulty(Rating.GOOD),
            dueAt = clock.startOf(today + firstDue),
            lastReviewAt = now,
            introducedDay = if (startsToday) today else card.introducedDay,
            startSource = if (startsToday) source else card.startSource,
            // You've said you can read it (or your level, or Renshuu, has), so a story needn't wait for a card.
            readingHeld = false,
            heldAt = null,
        )
        return Known(
            card = updated,
            progress = progress.copy(mastery = newMastery, productionUnlocked = progress.productionUnlocked || unlock),
            unlockedProduction = unlock,
            log = ReviewLog(
                cardId = card.id,
                reviewedAt = now,
                day = today,
                correct = true,
                stateBefore = card.state,
                stateAfter = CardState.REVIEW,
                elapsedDays = card.lastReviewAt?.let { (today - clock.dayOf(it)).toInt().coerceAtLeast(0) },
                stabilityAfter = updated.stability!!,
                difficultyAfter = updated.difficulty!!,
                dueAt = updated.dueAt,
                masteryBefore = progress.mastery,
                masteryAfter = newMastery,
                kind = LogKind.KNOWN,
            ),
        )
    }
}

data class Known(
    val card: Card,
    val progress: WordProgress,
    val unlockedProduction: Boolean,
    /** Its mastery change, so the words graph shows it. */
    val log: ReviewLog,
)
