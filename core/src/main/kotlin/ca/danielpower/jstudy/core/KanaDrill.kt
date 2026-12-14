package ca.danielpower.jstudy.core

import kotlin.random.Random

/**
 * Where a kana is. New: not practised yet, so stories show its romaji.
 * Learning: practised, checked the next day, then until it's quick and right
 * on [KanaRules.CLEAR_DAYS] days, the second [KanaRules.LEARNING_GAP] days
 * after the first; a right but slow answer spaces its checks out
 * ([KanaRules.slowGap]). Clear: learned, and kept fresh by reading, with
 * checks further apart each time ([KanaRules.clearGap]); a missed check
 * costs it one day, back in Learning.
 */
enum class KanaStage(val value: Int) {
    NEW(0),
    LEARNING(1),
    CLEAR(2),
    ;

    companion object {
        fun of(value: Int) = entries.firstOrNull { it.value == value } ?: NEW
    }
}

/** Your progress with one kana, as saved. */
data class KanaProgress(
    val text: String,
    val stage: KanaStage = KanaStage.NEW,
    /** The study day it was first practised. */
    val introducedDay: Long? = null,
    /** Days it's been quick and right since its last miss, not counting the day it was introduced. */
    val passDays: Int = 0,
    /** The study day it was last asked. */
    val lastDay: Long? = null,
    /**
     * When it's next asked, once introduced: the day's second look, or for
     * one learned late at night, the earliest the next day's check can be.
     * Null once it's had it.
     */
    val lateCheckAt: Long? = null,
    /**
     * Once clear, the study day of its next check ([KanaRules.clearGap]); null only for one whose weekly checks
     * ended before checks spaced out (#2049). While learning, the day of its next check after a quick day
     * ([KanaRules.LEARNING_GAP]) or a right but slow answer ([KanaRules.slowGap]), or null for the next day.
     */
    val checkDue: Long? = null,
    val checks: Int = 0,
    /** Kana it's been taken for, most recent first. */
    val confusions: List<String> = emptyList(),
    /**
     * How long its last answer took, [MISSED] for a miss, or null before any. Last answered slowly or
     * missed, it waits its turn under [KanaRules.DAILY_CHECKS]. Not saved with the rest; the app reads it
     * from the answer log.
     */
    val lastMillis: Long? = null,
) {
    companion object {
        /** [lastMillis] for a miss: slower than any answer. */
        const val MISSED = Long.MAX_VALUE
    }
}

/**
 * A learning kana after a quick, right day on [today]: one step towards clear, its next check [KanaRules.LEARNING_GAP]
 * days on, or clear after [KanaRules.CLEAR_DAYS] of them. Clear again after a missed check, its checks carry on from the
 * gap it stepped back to.
 */
fun KanaProgress.quickDay(today: Long): KanaProgress {
    val days = passDays + 1
    return if (days >= KanaRules.CLEAR_DAYS) copy(stage = KanaStage.CLEAR, passDays = days, checkDue = today + KanaRules.clearGap(checks))
    else copy(passDays = days, checkDue = today + KanaRules.LEARNING_GAP)
}

object KanaRules {
    /** Right answers in the sitting a kana is introduced, spread out. */
    const val FIRST_RIGHTS = 3

    /** After a miss there, at least this many more. */
    const val AFTER_MISS = 2

    /**
     * Quick and right on this many days makes a kana clear, the second [LEARNING_GAP] days after the first (#2049,
     * Lesson Planner): two quick answers 3 days apart show it's kept as well as three on consecutive days did.
     */
    const val CLEAR_DAYS = 2

    /** Days from a learning kana's first quick day to its next check. */
    const val LEARNING_GAP = 3

    /** A right answer quicker than this counts towards clear. */
    const val QUICK_MILLIS = 3000L

    /** The second look the day a kana is introduced, this long after. */
    const val LATE_CHECK_MILLIS = 3 * 60 * 60 * 1000L

    /** A clear kana's first check comes this many days after it's clear. */
    const val CHECK_DAYS = 7

    /** Each quick check of a clear kana puts the next this many times further off (#2049). */
    const val CHECK_GROWTH = 2.5

    /**
     * Days until a clear kana's next check after [checks] quick ones: 7, 18, 44, 109 and on (#2049, Lesson Planner's option c).
     * The checks never end, but soon come rarely: a kana kept by reading needs only now and then to show it's still there.
     * A miss sends it back a day, and its gap back a step ([KanaSession.answer]).
     */
    fun clearGap(checks: Int): Int = Math.round(CHECK_DAYS * Math.pow(CHECK_GROWTH, checks.toDouble())).toInt()

    /**
     * A clear kana read in a chapter counts as its check, quick and right, when that falls due within this many days
     * either way (#2049, as #1820's read credit for word cards): read for real, it's shown itself kept. Overdue
     * longer, after a break, it waits for practice.
     */
    const val READ_CREDIT_DAYS = 3

    /**
     * Kana last answered slowly or missed are checked at most this many a day, counting every check done
     * or due that day (#842); the rest wait for a later day. Kana last answered quickly aren't held back,
     * so a quick reader keeps the old schedule, while a slow reader's count stays put rather than growing
     * by each day's new kana. The 3-second rule for clear stays as it was.
     */
    const val DAILY_CHECKS = 40

    /**
     * Kana checked at most a day once the course is over (#2109): with a miss's retry each, about 20 answers for a learner
     * who misses 1 in 5 (16 + 4), and fewer for one who misses less. 20 is a ceiling, not a target: the rest carry to a
     * later day ([KanaState.courseOver]).
     */
    const val CHECKS_AFTER_COURSE = 15

    /**
     * With more than this many kana last answered slowly or missed, a day's new sets wait until that day's
     * checks are done (#842): new kana come no faster than the old ones settle. Reading never waits:
     * a kana not practised yet has romaji over it.
     */
    const val SLOW_POOL = 10

    /**
     * The most new kana a day brings in (#1146): whole sets of the day's script ([KanaState.scriptOn]) in chart
     * order while the day's new kana stay at this many or fewer, so a row is never split and the short rows
     * pair up (ま and や, ら and わ).
     * Kana a warm-up or "Learn 5 more" brings in count towards it, but those still come in whole.
     */
    const val NEW_PER_DAY = 8

    /**
     * New kana a day can take before each offer of more cautions (#1198): 15 on a learner's first day of kana
     * (three warm-ups' rows), 12 on the second, then [NEW_PER_DAY]. [day] counts earlier days that brought
     * any in. Offers stop for the day at [OFFER_CEILING] times it. A hiragana reader ([known]) starts on [NEW_PER_DAY]
     * from their first katakana day (#1989, Lesson Planner): they know how kana work and every sound katakana stands for,
     * and setup told them about 5 to 8 a day; the 15 and 12 were sized for a from-zero learner's warm-up rows.
     */
    fun allowance(day: Int, known: KanaKnown = KanaKnown.NONE): Int = when {
        known == KanaKnown.HIRAGANA -> NEW_PER_DAY
        day == 0 -> 15
        day == 1 -> 12
        else -> NEW_PER_DAY
    }

    /** How many allowances a day's offers of more new kana go up to (#1198): past it, more come tomorrow. */
    const val OFFER_CEILING = 2

    /**
     * After a break, new kana wait until at least three in four of the kana left overdue ([KanaLapse]) have been
     * answered right first time on a day (#1247): most of the old shapes are back, while a stubborn lookalike or
     * two, which keeps coming daily anyway, doesn't hold the course up. All of them would be too strict for
     * someone back from a week away; half would let new shapes pile onto ones still slipping.
     */
    fun lapseSettled(unsettled: Int, total: Int): Boolean = unsettled * 4 <= total

    /** The longest a right but slow answer puts off a learning kana's next check, in days. */
    const val SLOW_GAP_MAX = 8

    /**
     * Days until a learning kana's next check after a right but slow answer (#927): 1, then 2, 4 and
     * [SLOW_GAP_MAX], doubling the gap it had ([checkDue] after its last check on [lastDay]). Slow doesn't
     * count towards clear, which stays quick and right on [CLEAR_DAYS] days, but a slow reader then sees
     * each kana now and then rather than daily, so their day's checks fall. A quick answer or a miss
     * brings it back to daily.
     */
    fun slowGap(checkDue: Long?, lastDay: Long?): Int {
        val last = if (checkDue != null && lastDay != null) (checkDue - lastDay).toInt() else 0
        return if (last <= 0) 1 else minOf(SLOW_GAP_MAX, last * 2)
    }

    /** Questions between two asks of the same kana. */
    const val GAP = 3

    const val OPTIONS = 4
    const val CONFUSIONS = 4

    /**
     * When kana learned at [at] are next asked: [LATE_CHECK_MILLIS] later,
     * that day. Too late for that before midnight, they wait for the next
     * study day's check instead, and no sooner than that long after, so
     * they're never asked in the night, and a set learned just before the
     * rollover doesn't count a day's pass half an hour later.
     */
    fun lateCheckAt(at: Long, clock: StudyClock): Long {
        val day = clock.dayOf(at)
        val check = at + LATE_CHECK_MILLIS
        return if (check <= clock.midnightOf(day)) check else maxOf(check, clock.startOf(day + 1))
    }
}

/** How many kana a session would ask, for Home, the Review tab and the badge. */
/**
 * An offer of more new kana than the day's own (#1198), with the [learned] today it's made on: [Kind.OPEN]
 * as it was, [Kind.REACHED] at exactly the day's allowance, saying what the [adding] more bring, [Kind.CAUTION]
 * past it, [Kind.STOPPED] when it isn't made. [Kind.AWAY] isn't made either: after a break the kana met already
 * come first, until most of them are back (#1247); [Kind.BACK] is that on the day back before its first chapter (#2001),
 * and [Kind.LATER] after it, when the day's time left won't take a new set ([KanaDayBack.setFits], #2072).
 */
data class KanaOffer(val learned: Int, val kind: Kind, val adding: Int = 0) {
    enum class Kind { OPEN, REACHED, CAUTION, STOPPED, AWAY, BACK, LATER }

    /** Nothing new comes yet after a break, for the reason [line] gives. */
    val waits: Boolean get() = kind == Kind.AWAY || kind == Kind.BACK || kind == Kind.LATER

    val made: Boolean get() = kind != Kind.STOPPED && !waits

    /** The line beside the offer, or in its place: nothing while it's [Kind.OPEN]. */
    val line: String? get() = when (kind) {
        Kind.OPEN -> null
        // Information, not a warning: a learner who did just the day's sets has done nothing to be cautioned for (#1435).
        Kind.REACHED -> "That's today's $learned new kana. $adding more adds checks over the next few days."
        Kind.CAUTION -> "You've learned $learned new kana today. Each one adds checks over the next few days."
        Kind.STOPPED -> "You've learned $learned new kana today. More come tomorrow."
        Kind.AWAY -> AWAY_LINE
        Kind.BACK -> BACK_LINE
        Kind.LATER -> LATER_LINE
    }

    companion object {
        /** Why nothing new comes yet after a break, said once where a screen would otherwise offer more (#1247). */
        const val AWAY_LINE = "After a break, today starts with the kana you've met already. New kana come once most of them are right."

        /** The same on the day back, where reading comes first (#2001, Lesson Planner's words). */
        const val BACK_LINE = "After a break, today starts with a few kana from your next chapter, then reading. " +
            "The rest of the kana you've met come after, and new kana once most of them are right."

        /** The day back's new kana, after its reading, when the day's time left won't take them (#2072). */
        const val LATER_LINE = "There isn't time left today for new kana. They come tomorrow."
    }
}

data class KanaCounts(
    /** Kana today's sets would bring in now ([KanaState.todaysSets]). */
    val new: Int,
    /** Kana to check today. */
    val check: Int,
    val clear: Int,
    val total: Int,
    /** Kana introduced today whose second look isn't due yet. */
    val later: Int = 0,
    /** Kana practised but not clear yet. */
    val learning: Int = 0,
    /** When the first of the [later] checks comes due, or null with none. */
    val laterAt: Long? = null,
    /**
     * Kana of today's sets held back until today's checks are done ([KanaState.setOpens], #842): the
     * sitting goes on to them after the checks, so they're waiting, not gone (#927).
     */
    val held: Int = 0,
    /** How many of today's sets [new] and [held] are: each comes with its own lesson and intro to read (#1147). */
    val sets: Int = 0,
    /**
     * Kana of today's sets a break holds back ([KanaState.away], #1247), in [awaySets] sets: not promised, but
     * the sitting goes on to them once its checks bring most of the break's kana back, so Home's time counts
     * them as likely as that is (#1251).
     */
    val awayHeld: Int = 0,
    val awaySets: Int = 0,
    /** The break's kana not back yet that are among today's checks: each right first time counts. */
    val awayChecks: Int = 0,
    /** How many of [awayChecks] can be missed with the set still opening today; below 0, it can't. */
    val awaySlack: Int = -1,
    /** The name of the one set a sitting brings in, "Katakana · the vowels", or null with none or several (#1327). */
    val setName: String? = null,
    /**
     * The day back's new kana don't fit the day's time left, so they come tomorrow, whole ([KanaState.away], #2134): Home
     * says so where it would have named them.
     */
    val newTomorrow: Boolean = false,
) {
    val due get() = new + check

    /**
     * New kana the sitting comes to after its checks, as Home's card and the Review tab name them ("then 5 new"): [held],
     * and a break's held sets ([awayHeld]) when its checks can open them, so a set the sitting may teach is never one Home
     * didn't name (#2088). Below [awaySlack] 0 they can't open today, and aren't named.
     */
    val thenNew get() = held + if (awaySlack >= 0) awayHeld else 0

    /**
     * Whether a kana check is due now, what the Review tab's dot means (#1859): new kana aren't a review, as Home
     * leads with them and none has been learned yet on day 1, and a check later today waits for its time.
     */
    val checkDue get() = check > 0

    /** About how many questions a sitting asks: a new kana is asked [KanaRules.FIRST_RIGHTS] times, a check once. */
    val asks get() = (new + held) * KanaRules.FIRST_RIGHTS + check

    /** Whether a sitting brings in a set or two, each with its lesson and intro to read. */
    val bringsSet get() = new + held > 0

    /** The sets a sitting brings in, each with its pages to read: at least one when it brings any kana. */
    val setPages get() = if (bringsSet) maxOf(1, sets) else 0

    companion object {
        /**
         * "5 learning · 0 clear": what's moved, with no total, the same on the
         * Review tab and the kana chart. A total (105, 226) on day one reads as no progress.
         */
        fun progress(learning: Int, clear: Int): String = "$learning learning · $clear clear"

        /**
         * Clear takes a quick, right answer on [KanaRules.CLEAR_DAYS] days after the one a kana
         * was met, so "0 clear" after a good first sitting isn't a failure.
         */
        const val CLEAR_HINT = "A kana turns clear once you've answered it quickly and right on ${KanaRules.CLEAR_DAYS} more days."
    }
}

/** Where you are with kana: what you read already ([known]), and your progress with each of the rest. */
data class KanaState(
    val known: KanaKnown,
    val progress: Map<String, KanaProgress>,
    /**
     * The study day a set's sitting last began, so a kana an older version's chapter preview started on
     * another day doesn't count as its set's ([lessonFor]). How many new kana a day brings in goes by the kana
     * introduced that day ([newOn]), not by this.
     */
    val lastSetDay: Long? = null,
    /** Lessons gone on from already: each shows once (#1118). */
    val lessonsSeen: Set<KanaLesson> = emptySet(),
    /** Study days with any kana answered, to tell a break from an ordinary day ([lapsedOn]). */
    val kanaDays: Set<Long> = emptySet(),
    /** The kana last found overdue after a break, as saved before that day's first answer ([lapsedOn], #1247). */
    val lapse: KanaLapse? = null,
    /** The study day a chapter was last finished, for whether the [dayBack] has had its reading. */
    val readOn: Long? = null,
    /** What the [dayBack] lets practice check, worked out where a sitting is counted or started; null on any other day. */
    val back: KanaDayBack? = null,
    /** Every hiragana set was clear once, as [SavedKeys]' hiragana clear day records: a later missed check doesn't undo it (#2051). */
    val hiraganaCleared: Boolean = false,
) {
    /** The course's sets for the kana you didn't read already. */
    val sets: List<KanaSet> by lazy { KanaCourse.sets.filter { !known.covers(it.script) } }

    /** The kana to learn, in order. */
    val toLearn: List<String> by lazy { sets.flatMap { it.kana } }

    fun stage(text: String): KanaStage {
        val unit = KanaCourse.unit(text) ?: return KanaStage.CLEAR
        if (known.covers(unit.script)) return KanaStage.CLEAR
        return progress[text]?.stage ?: KanaStage.NEW
    }

    /** Whether [text] was first practised on [today] and isn't clear yet: the chart's "new today". */
    fun isNewToday(text: String, today: Long): Boolean =
        stage(text) != KanaStage.CLEAR && progress[text]?.introducedDay == today

    /** How many sets had a kana first practised on [day], each with its pages read ([SittingPace.SET_PAGES_SECONDS]). */
    fun setsOn(day: Long): Int = sets.count { set -> set.kana.any { progress[it]?.introducedDay == day } }

    /**
     * [today]'s new kana in the course's order, laid out as the chart's rows: a set to a row, a set of
     * combinations (きゃ きゅ きょ しゃ しゅ しょ) three to a row.
     */
    fun newTodayRows(today: Long): List<List<String>> = sets.flatMap { set ->
        val new = set.kana.filter { isNewToday(it, today) }
        new.chunked(KanaCourse.chartColumns(set.kana.first()))
    }

    /**
     * Whether the last of your new kana came in on [today]: none is left to meet, and the latest were first
     * practised then, "I know these" too. The done page says so that day, and no day after (#2108).
     */
    fun lastNewKanaOn(today: Long): Boolean =
        toLearn.none { stage(it) == KanaStage.NEW } && toLearn.any { progress[it]?.introducedDay == today }

    /**
     * Every kana practised so far, the latest day's first and in the course's order within a day: Home's progress
     * before any word is started (#1447). Kana the learner said they could read at setup aren't counted.
     */
    val met: List<String> by lazy {
        toLearn.filter { stage(it) != KanaStage.NEW && progress[it]?.introducedDay != null }
            .sortedByDescending { progress[it]!!.introducedDay }
    }

    /** The kana of [met] first practised on or after [from], for Home's Recent row. */
    fun metSince(from: Long): List<String> = met.filter { progress[it]!!.introducedDay!! >= from }

    /** Every kana is clear: nothing to practise, no romaji, and vertical text is back. */
    val done: Boolean get() = toLearn.all { stage(it) == KanaStage.CLEAR }

    private val hiraganaToLearn: List<String> get() = sets.filter { it.script == Script.HIRAGANA }.flatMap { it.kana }

    /**
     * The two meanings of "hiragana is done", side by side (#2051, #1949): practised, when every one has been met and a
     * preview stops drawing romaji over hiragana ([previewsShowRomaji]), and clear, when every one has been checked
     * through and Settings says you read it ([reads]). Practised comes first, so between them a screen shows progress.
     */
    val hiraganaPractised: Boolean get() = !previewsShowRomaji(unread)

    /** Every hiragana set you learn is clear right now (never so with none to learn). */
    val hiraganaClear: Boolean get() = hiraganaToLearn.all { stage(it) == KanaStage.CLEAR }

    /**
     * Hiragana's clear count over its total for a learner of neither script while it's all practised but not all
     * clear (never once [hiraganaCleared]): what Settings shows in place of the row, since the romaji has gone and
     * "Neither" would say hiragana is still to learn.
     */
    val hiraganaProgress: Pair<Int, Int>? get() {
        if (known != KanaKnown.NONE || hiraganaCleared || !hiraganaPractised || hiraganaClear) return null
        return hiraganaToLearn.count { stage(it) == KanaStage.CLEAR } to hiraganaToLearn.size
    }

    /**
     * What you read now (#2051): [known], then Hiragana once every hiragana set has been clear, Both once the course is done,
     * so Settings says what's true after weeks of practice, not only what setup was told. Derived, never stored.
     */
    val reads: KanaKnown get() {
        return when {
            known == KanaKnown.BOTH || done -> KanaKnown.BOTH
            known == KanaKnown.NONE && (hiraganaCleared || hiraganaClear) -> KanaKnown.HIRAGANA
            else -> known
        }
    }

    /** Kana you've never practised, whose romaji stories show. */
    val unread: Set<String> by lazy { toLearn.filter { stage(it) == KanaStage.NEW }.toSet() }

    /**
     * The kana in [words], read in a chapter on [today] without a tap, whose checks a read counts for, each as it is
     * after. A clear one whose check falls due within [KanaRules.READ_CREDIT_DAYS] either way (#2049): a quick check,
     * its next further off. Once the course is over ([courseOver], #2109), a learning one whose check is due, however
     * long the day's cap has held it back: a quick day, as reading a kana untapped is the skill the course is for, and
     * the evidence a slow but right reader gives, whose practice answers rarely come under 3 s. Not one missed at its
     * last check, which practice brings back first, nor one asked today; and once credited its next check is days or
     * weeks away, so another chapter that day doesn't count it again. During the course learning kana aren't credited:
     * their quick days come from practice, which comes before the day's reading.
     */
    fun readCredits(words: Collection<String>, today: Long): List<KanaProgress> {
        val over = courseOver(today)
        return words.flatMap { KanaCourse.unitsIn(it) }.map { it.text }.distinct().mapNotNull { text ->
            val p = progress[text] ?: return@mapNotNull null
            if (p.lastDay == today || KanaCourse.unit(text)?.let { known.covers(it.script) } != false) return@mapNotNull null
            val due = p.checkDue ?: return@mapNotNull null
            when (p.stage) {
                KanaStage.CLEAR -> (p.checks + 1).takeIf { due in today - KanaRules.READ_CREDIT_DAYS..today + KanaRules.READ_CREDIT_DAYS }
                    ?.let { n -> p.copy(checks = n, checkDue = today + KanaRules.clearGap(n)) }
                KanaStage.LEARNING -> p.takeIf { over && due <= today }?.quickDay(today)
                KanaStage.NEW -> null
            }
        }
    }

    /** Kana that aren't clear yet, whose romaji a word's pane shows. */
    val unclear: Set<String> by lazy { toLearn.filter { stage(it) != KanaStage.CLEAR }.toSet() }

    /**
     * The script whose new sets [today] brings in (#1279), or null with nothing left to learn. Plain hiragana
     * and っ ([KanaCourse.plainHiragana]) come first. From the day after them, the two scripts take turns,
     * katakana first: a day goes to the script the last day with new kana didn't have, so a day of checks
     * alone doesn't lose a turn. Once a script has nothing left, the other has every day. A day with new kana
     * already keeps their script, even when it has no more of it, so no day mixes the two.
     */
    fun scriptOn(today: Long): Script? {
        val left = sets.filter { newIn(it).isNotEmpty() }
        if (left.isEmpty()) return null
        if (left.any { set -> set.kana.any { it in KanaCourse.plainHiragana && stage(it) == KanaStage.NEW } }) return Script.HIRAGANA
        val met = toLearn.mapNotNull { t -> progress[t]?.introducedDay?.takeIf { it <= today }?.let { KanaCourse.unit(t)!!.script to it } }
        met.firstOrNull { it.second == today }?.let { return it.first }
        val last = met.maxOfOrNull { it.second }
        val hadHiragana = met.any { it.second == last && it.first == Script.HIRAGANA }
        val turn = if (hadHiragana) Script.KATAKANA else Script.HIRAGANA
        return if (left.any { it.script == turn }) turn else left.first().script
    }

    /**
     * The script a kana chart opens on [today], the done page's and the Dictionary's alike (#1434, #1990): today's new
     * kana's, else the one whose turn today is ([scriptOn]), else katakana for someone who reads hiragana, else hiragana.
     */
    fun chartScript(today: Long): Script =
        newTodayRows(today).firstOrNull()?.let { KanaCourse.unit(it.first())?.script }
            ?: scriptOn(today)
            ?: if (toLearn.isNotEmpty() && toLearn.none { KanaCourse.unit(it)?.script == Script.HIRAGANA }) Script.KATAKANA else Script.HIRAGANA

    /** The sets with kana still to learn in [today]'s script, in chart order. */
    private fun setsLeft(today: Long): List<KanaSet> {
        val script = scriptOn(today)
        return sets.filter { it.script == script && newIn(it).isNotEmpty() }
    }

    private fun next(today: Long): KanaSet? = setsLeft(today).firstOrNull()

    /** The kana not practised yet of the set [today] would bring in next. */
    fun nextSet(today: Long): List<String>? = next(today)?.let(::newIn)

    /** The set kana warm-up [n] teaches ([KanaCourse.warmUpSet]), or null for someone who read its kana at the start. */
    fun warmUpSet(n: Int): KanaSet? = KanaCourse.warmUpSet(n)?.takeIf { !known.covers(it.script) }

    /**
     * Whether kana warm-up [n] is on the path (#214). A warm-up you've read stays, so it never reads as
     * lost. One you haven't is there only for someone who read neither kana at the start, has read no
     * chapter of the stories ([mainRead]), and hasn't moved past its row: practised all of it and begun a
     * later set. Practice can teach the rows without the warm-ups, and someone well into the stories
     * shouldn't be sent back to あおい いえ.
     */
    fun warmUpShown(n: Int, read: Boolean, mainRead: Boolean): Boolean {
        if (read) return true
        if (mainRead) return false
        return warmUpSet(n)?.let { !pastRow(it) } ?: false
    }

    /**
     * Whether kana warm-up [n], unread, is kept aside for someone who read neither kana at the start and
     * skipped ahead into the stories ([mainRead]) before practising its row (#224). It's off the path, so
     * it isn't unread progress and Home doesn't suggest it, but Read still lists it below the stories as
     * easy reading for a row you're practising. Never one whose row you've moved past, as [warmUpShown].
     */
    fun warmUpAside(n: Int, read: Boolean, mainRead: Boolean): Boolean {
        if (read || !mainRead) return false
        return warmUpSet(n)?.let { !pastRow(it) } ?: false
    }

    /** Whether you've moved past [set]'s row: practised all of it and begun a later set. */
    private fun pastRow(set: KanaSet): Boolean {
        val later = KanaCourse.sets.drop(KanaCourse.sets.indexOf(set) + 1)
        return set.kana.none { stage(it) == KanaStage.NEW } && later.any { s -> s.kana.any { stage(it) != KanaStage.NEW } }
    }

    /** [set]'s kana not practised yet, which practice brings in as a new set. */
    fun newIn(set: KanaSet): List<String> = set.kana.filter { stage(it) == KanaStage.NEW }

    /** [set]'s lesson, while none of its kana has been practised in a set's sitting, as [nextLesson] for the next set. */
    fun lessonFor(set: KanaSet): KanaLesson? = set.lesson?.takeIf {
        it !in lessonsSeen && set.kana.none { stage(it) != KanaStage.NEW && progress[it]?.introducedDay.let { day -> day == null || day == lastSetDay } }
    }

    /**
     * The lesson before [today]'s next set, while none of its kana has been
     * practised in a set's sitting: closed on the lesson itself, it shows
     * again next time, but once gone on from it doesn't show again
     * ([lessonsSeen]). A kana an older version's chapter preview started, on a
     * day no set was started, doesn't count, so ア met in アレックス doesn't skip
     * katakana's lesson.
     */
    fun nextLesson(today: Long): KanaLesson? = next(today)?.let(::lessonFor)

    /**
     * Whether [spelling] is all kana from [set] or kana practised already, so
     * it can be a new set's example word: no kanji, and nothing not met yet.
     */
    fun canRead(spelling: String, set: Collection<String>): Boolean {
        val parts = KanaCourse.segments(spelling)
        return parts.isNotEmpty() && parts.all { it in set || (KanaCourse.unit(it) != null && stage(it) != KanaStage.NEW) }
    }

    /**
     * The katakana page's line on what carries over from hiragana (#1402), true of what you've met:
     * a learner who started katakana at day 7 hasn't met ゛, ゜ or small ゃ ゅ ょ yet, so they're told those come
     * later; one who knows hiragana is told they all carry over.
     */
    fun katakanaCarryLine(): String {
        val things = listOf(
            KanaLesson.SMALL_TSU to "small ッ",
            KanaLesson.DAKUTEN to "゛",
            KanaLesson.HANDAKUTEN to "゜",
            KanaLesson.SMALL_YA to "small ャ ュ ョ",
        )
        val (met, later) = things.partition { (lesson, _) ->
            KanaCourse.sets.filter { it.script == Script.HIRAGANA && it.lesson == lesson }.any { set -> set.kana.any { stage(it) != KanaStage.NEW } }
        }
        fun list(items: List<Pair<KanaLesson, String>>): String {
            val labels = items.map { it.second }
            return if (labels.size == 1) labels.single() else labels.dropLast(1).joinToString(", ") + " and " + labels.last()
        }
        if (later.isEmpty()) return "Everything else carries over: ゛ and ゜, small ャ ュ ョ and small ッ work just as they do in hiragana."
        val first = when {
            met.isEmpty() -> null
            met.singleOrNull()?.first == KanaLesson.SMALL_TSU -> "Small ッ works just as っ does."
            else -> "${list(met).replaceFirstChar { it.uppercase() }} work just as they do in hiragana."
        }
        return listOfNotNull(first, "${list(later).replaceFirstChar { it.uppercase() }} come later.").joinToString(" ")
    }

    /**
     * The katakana page's last lines, on how its rows come. "Again" only for someone who learned hiragana's
     * rows here, a row a day; a hiragana reader never did (#1431).
     */
    fun katakanaRowsLine(): String =
        (if (known == KanaKnown.NONE) "Again, a row" else "A row") +
            " a day, or two short ones, starting with アイウエオ. " +
            // The rows come in the stories' order, not the chart's (#1374), so the page says why.
            "The rows come in the order the stories use them, so names like ユキ (Yuki) and アレックス (Alex) soon read as kana."

    /** "said like あ" for a katakana whose hiragana you've met (#299): "said", as most pairs don't look alike (#494). */
    fun likeLine(text: String): String? {
        val unit = KanaCourse.unit(text)?.takeIf { it.script == Script.KATAKANA && !it.mark } ?: return null
        val hiragana = Kana.toHiragana(unit.text).takeIf { it != unit.text && KanaCourse.unit(it) != null } ?: return null
        return if (stage(hiragana) != KanaStage.NEW) "said like $hiragana" else null
    }

    /** The line its intro opens with, for the set [text] is in. */
    fun introLine(text: String, today: Long): String {
        val set = sets.first { text in it.kana }
        val line = KanaCourse.introLine(set)
        // Once plain hiragana is done the scripts take turns a day each (#1279), which the first katakana day
        // otherwise leaves unexplained (#1319). Said only on a day's first set, while it's news (each script's first
        // turn, #1501) and the other script has kana left to take its turn; "next", as a day of checks alone or a day
        // off doesn't use up a turn.
        val taking = newOn(today) == 0 && set.kana.none { it in KanaCourse.plainHiragana } && turnsBefore(today) < 2 &&
            sets.any { it.script != set.script && newIn(it).isNotEmpty() }
        if (!taking) return line
        return if (set.script == Script.KATAKANA) "$line Katakana and hiragana now take turns by day: your next new kana are hiragana."
        else "$line Hiragana and katakana now take turns by day: your next new kana are katakana."
    }

    /** How many days before [today] brought new kana after the day plain hiragana was done: the turns taken so far. */
    private fun turnsBefore(today: Long): Int {
        val plainDone = KanaCourse.plainHiragana.mapNotNull { progress[it]?.introducedDay }.maxOrNull() ?: Long.MIN_VALUE
        return progress.values.mapNotNull { it.introducedDay }.filter { it > plainDone && it < today }.distinct().size
    }

    /**
     * The number of the set [text] is in, as the learner meets them: one more than the other sets started.
     * Not its place in the chart, which would jump back and forth as the scripts take turns (#1279).
     */
    fun setNumber(text: String): Int = sets.count { set -> text !in set.kana && set.kana.any { stage(it) != KanaStage.NEW } } + 1

    fun isDue(text: String, today: Long, now: Long): Boolean {
        val p = progress[text] ?: return false
        if (KanaCourse.unit(text)?.let { known.covers(it.script) } != false) return false
        return when (p.stage) {
            KanaStage.NEW -> false
            KanaStage.LEARNING -> if (p.introducedDay == today) {
                p.lateCheckAt != null && p.lateCheckAt <= now
            } else {
                (p.lastDay ?: Long.MIN_VALUE) < today && (p.lateCheckAt == null || p.lateCheckAt <= now) &&
                    (p.checkDue == null || p.checkDue <= today)
            }
            KanaStage.CLEAR -> p.checkDue != null && p.checkDue <= today
        }
    }

    /**
     * The kana to check now, in course order (#842). Every second look at kana met [today], and every kana
     * whose last answer was quick and right: those are on their way to clear, so they keep the schedule.
     * The rest, last answered slowly or missed, wait in a pool that fills only what's left of
     * [KanaRules.DAILY_CHECKS] after those and the checks done today, the longest waiting first, then the
     * slowest ([KanaProgress.lastMillis]). So a slow reader checks at most that many a day, however many
     * are learning, and each gets its turn.
     */
    fun due(today: Long, now: Long): List<String> =
        scheduled(today, now).let { all -> back?.takeIf { dayBack(today) }?.checks(all, read = readOn == today, checked = checkedOn(today)) ?: all }

    /** [due] as the schedule has it, before the [dayBack] picks from it. */
    private fun scheduled(today: Long, now: Long): List<String> {
        val all = toLearn.filter { isDue(it, today, now) }
        if (courseOver(today)) return afterCourse(all, today)
        val pool = all.filter { t ->
            val p = progress.getValue(t)
            p.introducedDay != today && p.lastMillis != null && p.lastMillis >= KanaRules.QUICK_MILLIS
        }
        val room = (KanaRules.DAILY_CHECKS - checkedOn(today) - (all.size - pool.size)).coerceAtLeast(0)
        if (pool.size <= room) return all
        val picked = pool
            .sortedWith(compareBy<String> { progress.getValue(it).lastDay ?: Long.MIN_VALUE }.thenByDescending { progress.getValue(it).lastMillis })
            .take(room)
            .toSet()
        return all.filter { it !in pool || it in picked }
    }

    /**
     * Whether [today] is after the kana course (#2109): every kana to learn practised, the last of them on an earlier
     * day. From then on the day's checks are about 20 answers ([afterCourse]).
     */
    fun courseOver(today: Long): Boolean =
        toLearn.isNotEmpty() && toLearn.all { t -> progress[t]?.let { it.stage != KanaStage.NEW && (it.introducedDay ?: today) < today } == true }

    /**
     * [all] of today's checks once the course is over (#2109): at most [KanaRules.CHECKS_AFTER_COURSE] a day, counting
     * the checks done today, so a learner who misses often has about 20 answers, each miss's retry among them; the rest
     * wait for a later day. Kana missed at their last check come first (learning, with no later day set for their next
     * check), as they're the ones slipping and come back the next day; there are never more than the day before's checks
     * missed, so they can't crowd out the rest. Then the longest waiting, so each kana held back gets its turn, then the
     * slowest.
     */
    private fun afterCourse(all: List<String>, today: Long): List<String> {
        val room = (KanaRules.CHECKS_AFTER_COURSE - checkedOn(today)).coerceAtLeast(0)
        if (all.size <= room) return all
        val picked = all
            .sortedWith(
                compareBy<String> { progress.getValue(it).let { p -> p.stage != KanaStage.LEARNING || p.checkDue != null } }
                    .thenBy { dueDay(it, today) ?: today }
                    .thenByDescending { progress.getValue(it).lastMillis ?: 0L },
            )
            .take(room)
            .toSet()
        return all.filter { it in picked }
    }

    /** Kana given a day's check on [today]: asked today, but met before it. */
    private fun checkedOn(today: Long): Int = toLearn.count { t ->
        progress[t]?.let { it.lastDay == today && (it.introducedDay ?: today) < today } == true
    }

    /**
     * The study day [text]'s next check fell due, once practised: the day after its last answer while learning
     * daily, or the day a slow answer or a clear kana's next check put it off to. Null for a kana met [today]
     * or not met, or one whose checks are over.
     */
    private fun dueDay(text: String, today: Long): Long? {
        val p = progress[text] ?: return null
        if (p.introducedDay == null || p.introducedDay >= today) return null
        return when (p.stage) {
            KanaStage.NEW -> null
            KanaStage.LEARNING -> p.checkDue ?: ((p.lastDay ?: p.introducedDay) + 1)
            KanaStage.CLEAR -> p.checkDue
        }
    }

    /**
     * The kana left overdue by a break, as [today] starts (#1247): with at least one whole study day since the
     * last with kana answered ([kanaDays]), today's checks ([due]) that fell due before today. So a learner who
     * practised yesterday has none, even with kana the daily cap held back, and an ordinary day's checks (day 2
     * after day 1's set, or a second look learned too late for its evening) aren't overdue. Only before today's
     * first answer: after it, the saved [lapse] says.
     */
    fun lapsedOn(today: Long): Set<String> {
        if (today in kanaDays) return emptySet()
        val last = kanaDays.filter { it < today }.maxOrNull() ?: return emptySet()
        if (today - last < 2) return emptySet()
        return scheduled(today, Long.MAX_VALUE).filter { t -> dueDay(t, today)?.let { it < today } == true }.toSet()
    }

    /** The break [today] goes by: found as today starts, else the one saved, from today or before. */
    private fun lapseFor(today: Long): KanaLapse? =
        lapsedOn(today).takeIf { it.isNotEmpty() }?.let { KanaLapse(today, it) } ?: lapse?.takeIf { it.day <= today }

    /**
     * Whether new kana wait after a break (#1247): until most of the kana it left overdue have been answered right
     * first time on a day, today included ([KanaRules.lapseSettled]). Then today's set opens, in the same sitting
     * when its checks brought them back ([SittingPlan.awayHeld]), so a learner who practises every other day keeps
     * moving, while one whose kana slipped gets no new shapes until another day. Nor on the [dayBack] before its first
     * chapter. Reading never waits: a kana not practised yet has romaji over it, and a warm-up opened meanwhile, from
     * the Read tab too, goes straight to its lines, its row left for practice (#1987).
     */
    fun away(today: Long): Boolean = backFirst(today) || lapsed(today) || backFull(today)

    private fun lapsed(today: Long): Boolean = lapseFor(today)?.let { !it.settled(before = today + 1) } ?: false

    /**
     * [sets] on the day back once it's read: all of them when they fit the day's time left after its checks and the word
     * cards after ([newFits]), else none, so they come whole tomorrow (#2072, #2134); all of them on any other day.
     */
    private fun fitting(today: Long, sets: List<KanaSet>): List<KanaSet> =
        if (sets.isEmpty() || back?.takeIf { dayBack(today) && readOn == today } == null || newFits(today, sets)) sets else emptyList()

    /**
     * Whether the day back's new kana come today (#2134): decided once, as its first sitting after reading starts
     * ([KanaDayBack.newFits], saved with that sitting's first answer), so the count Home named is the one the sitting
     * teaches, however the checks' time turns out. Until then, from the time left now ([KanaDayBack.setFits]). The
     * day's sets come whole or not at all: rows are taught as a unit (#1374), and 3 of a promised 7 read as a miss.
     */
    private fun newFits(today: Long, sets: List<KanaSet>): Boolean {
        val b = back ?: return true
        return b.newFits ?: b.setFits(due(today, Long.MAX_VALUE).size, sets.sumOf { newIn(it).size }, sets.size)
    }

    /**
     * The day back's decision, for saving with the first answer once it's read: whether today's sets fit the time left,
     * as [newFits] makes it before it's saved. Null on any other day, before reading, once decided, or with no set left.
     */
    fun backNewDecision(today: Long): Boolean? {
        val b = back?.takeIf { dayBack(today) && readOn == today && it.newFits == null } ?: return null
        val sets = setsFor(today).takeIf { it.isNotEmpty() } ?: return null
        return b.setFits(due(today, Long.MAX_VALUE).size, sets.sumOf { newIn(it).size }, sets.size)
    }

    /** The day back once it's read, with no time left today for its next set (#2072): it comes another day. */
    private fun backFull(today: Long): Boolean = setsFor(today).let { it.isNotEmpty() && fitting(today, it).isEmpty() }

    /**
     * The day back after a break (#2001): two or more whole study days since the last with kana answered, as Home's welcome
     * back counts them ([Suggest.AWAY_DAYS]). Reading comes first: until the day's first chapter is read, no new kana come
     * from any way in ([away]), and practice checks only the kana that chapter uses ([KanaDayBack]). Someone who practises
     * every other day never has one, and someone who comes every third day gets new kana once they've read. Never once
     * every kana is clear: their checks are weeks apart, so days with no kana are no break (#2132).
     */
    fun dayBack(today: Long): Boolean {
        if (done) return false
        val last = kanaDays.filter { it < today }.maxOrNull() ?: return false
        return today - last >= Suggest.AWAY_DAYS
    }

    /** Why new kana wait [today], for the line that says so. */
    private fun awayKind(today: Long) = when {
        backFirst(today) -> KanaOffer.Kind.BACK
        lapsed(today) -> KanaOffer.Kind.AWAY
        else -> KanaOffer.Kind.LATER
    }

    /** The [dayBack] before its first chapter is read: new kana wait for it, as no break's checks could open them. */
    private fun backFirst(today: Long): Boolean = dayBack(today) && readOn != today

    /** Kana learning whose last answer was slow or missed. */
    val slowPool: Int get() = toLearn.count { t ->
        progress[t]?.let { it.stage == KanaStage.LEARNING && (it.lastMillis ?: 0) >= KanaRules.QUICK_MILLIS } == true
    }

    /**
     * New kana brought in on [today], however they came: a set's sitting, a warm-up or "Learn 5 more".
     * Not ones checked as known and clear straight away, which are nothing to learn.
     */
    fun newOn(today: Long): Int = toLearn.count { t ->
        progress[t]?.let { it.introducedDay == today && it.stage != KanaStage.CLEAR } == true
    }

    /**
     * The sets practice still brings in on [today] (#1146): the next sets of the day's script ([scriptOn], one
     * script a day, #1279) in chart order, each whole, while the day's new kana ([newOn]) stay at
     * [KanaRules.NEW_PER_DAY] or fewer. So a day brings the h row alone, ま and や together, and a day whose
     * warm-ups brought in three rows brings nothing more. A day with nothing new yet always gets at least the
     * next set. A set part started counts only what's left of it. A day opens at most one lesson page (#1320):
     * a set with its own lesson waits for another day once today has had one, so っ's day isn't also ゛'s.
     */
    fun todaysSets(today: Long): List<KanaSet> = if (away(today)) emptyList() else fitting(today, setsFor(today))

    /** [todaysSets] as they'd be with no break holding them back. */
    private fun setsFor(today: Long): List<KanaSet> {
        var count = newOn(today)
        var lesson = sets.any { set -> set.lesson != null && set.kana.any { progress[it]?.introducedDay == today } }
        val out = ArrayList<KanaSet>()
        for (set in setsLeft(today)) {
            val n = newIn(set).size
            if (count + n > KanaRules.NEW_PER_DAY && (out.isNotEmpty() || count > 0)) break
            val opens = lessonFor(set) != null
            if (opens && lesson) break
            out += set
            count += n
            lesson = lesson || opens
        }
        return out
    }

    /** Earlier study days that brought in new kana: 0 on a learner's first day of kana. */
    fun kanaDay(today: Long): Int = toLearn.mapNotNull { progress[it]?.introducedDay }.filter { it < today }.distinct().size

    /** New kana today can take before offers of more caution ([KanaRules.allowance], #1198). */
    fun allowance(today: Long): Int = KanaRules.allowance(kanaDay(today), known)

    /**
     * Whether [today]'s new kana stop the warm-ups for the day, however few were read (#1198): at the day's
     * [allowance] or past it, or after a break, while the next warm-up's row would wait like practice's sets (#1247).
     * Home's card, the Read tab's stop and a warm-up's end page all take it from here ([Suggest.warmUpsDone]).
     */
    fun warmUpsStop(today: Long): Boolean = newOn(today) >= allowance(today) || away(today)

    /**
     * What an offer of [adding] more new kana on [today] says (#1198): "Learn 5 more kana" or one more
     * warm-up. At the day's [allowance] it says that's today's and that more add checks; past it, how many
     * came today and that each adds checks. One that would take the day past [KanaRules.OFFER_CEILING] allowances isn't made, and more come tomorrow.
     */
    fun offer(today: Long, adding: Int): KanaOffer {
        val learned = newOn(today)
        val allowance = allowance(today)
        if (adding > 0 && away(today)) return KanaOffer(learned, awayKind(today))
        val kind = when {
            adding <= 0 -> KanaOffer.Kind.OPEN
            learned + adding > allowance * KanaRules.OFFER_CEILING -> KanaOffer.Kind.STOPPED
            learned > allowance -> KanaOffer.Kind.CAUTION
            learned == allowance -> KanaOffer.Kind.REACHED
            else -> KanaOffer.Kind.OPEN
        }
        return KanaOffer(learned, kind, if (kind == KanaOffer.Kind.REACHED) adding else 0)
    }

    /**
     * The [offer] as the day's stop makes it, in Home's "Good for today" and a warm-up's end page (#1228): a day
     * that has only reached its [allowance], as three warm-ups do on the first, gets no warning with it. The
     * caution comes once today's new kana are past it. "Learn 5 more" is offered with [offer] itself, which says
     * what the extra ones bring before they're tapped. Past the last warm-up there's no row to add ([adding] 0),
     * but today's new kana count as much, so it warns as the stop before it did (#1638).
     */
    fun stopOffer(today: Long, adding: Int): KanaOffer =
        // As if one more were on offer; after a break, with no row waiting, there's nothing to say about it.
        offer(today, if (adding > 0 || away(today)) adding else 1).let {
            if (it.kind == KanaOffer.Kind.REACHED) KanaOffer(it.learned, KanaOffer.Kind.OPEN) else it
        }

    /**
     * The kana "Learn more" would bring in past today's (#1173): the next set of the day's script, once the
     * day's new kana are all in ([todaysSets] is empty). None while the day still has a set, which isn't extra,
     * or once the day's script has run out.
     */
    fun extraNew(today: Long): Int = if (todaysSets(today).isEmpty() && !away(today)) nextSet(today)?.size ?: 0 else 0

    /** Today's sets' kana not practised yet, all of them. */
    private fun todaysNew(today: Long): Int = todaysSets(today).sumOf { newIn(it).size }

    /**
     * Whether practice brings in a new set now: while today has room for one ([todaysSets]), and while more
     * than [KanaRules.SLOW_POOL] are slow, only once the day's checks are done (#842). Today's sets come one
     * after another, each with its own lesson and intro, the next always [nextSet].
     */
    fun setOpens(today: Long, now: Long): Boolean = todaysSets(today).isNotEmpty() && !setHeld(today, now)

    /** Whether today's sets wait only for today's checks: they open in the same sitting once they're done. */
    fun setHeld(today: Long, now: Long): Boolean =
        slowPool > KanaRules.SLOW_POOL && due(today, now).isNotEmpty() && todaysSets(today).isNotEmpty()

    /**
     * What a sitting of practice starting now holds for later, worked out from the progress as it starts. A
     * warm-up's own row ([warmUp]) never goes on. [more] is "Learn 5 more", and [withSet] false keeps today's
     * set out; [opensSet] is whether the session brings in a set of new kana, and [goingOn] whether it's the
     * same sitting going on to the next of today's sets.
     */
    fun sittingPlan(today: Long, now: Long, more: Boolean, withSet: Boolean, warmUp: Boolean, goingOn: Boolean, opensSet: Boolean): SittingPlan {
        val held = withSet && !more && !warmUp && setHeld(today, now)
        val todaysSet = !warmUp && opensSet && (goingOn || (withSet && !more))
        val awayHeld = withSet && !more && !warmUp && away(today) && !backFirst(today) && setsFor(today).isNotEmpty()
        // Today's sets as the sitting starts include the one it opens on, whose answers the session counts.
        val after = when {
            held -> todaysSets(today)
            todaysSet -> todaysSets(today).drop(1)
            else -> emptyList()
        }
        return SittingPlan(held, todaysSet, after.sumOf { newIn(it).size } * KanaRules.FIRST_RIGHTS, awayHeld)
    }

    /**
     * Where a sitting goes once its questions are done, from the progress then. With the checks done, the
     * set they held opens, on in the same sitting as Home's card promised (#927); or a set's done and the
     * day has room for the next, a short row (や after ま, #1146): on to it too. Otherwise it ends, and
     * only the sitting that brought in the day's kana offers more: not a later check, nor the extra set's
     * own end (#1173). At the day's allowance or past it the offer says so, and past twice it isn't made (#1198). After
     * a break, checks that brought most of its kana back open the day's set too; fewer, and the sitting that
     * [checked] them says why nothing new comes yet (#1247).
     */
    fun afterSitting(plan: SittingPlan, today: Long, now: Long, checked: Collection<String> = emptyList()): AfterSitting {
        if ((plan.held || plan.todaysSet || plan.awayHeld) && setOpens(today, now) && !nextSet(today).isNullOrEmpty()) return AfterSitting.GoOn
        val lapse = lapseFor(today)
        if (away(today) && !nextSet(today).isNullOrEmpty() && lapse != null && checked.any { it in lapse.kana }) {
            return AfterSitting.Done(0, KanaOffer(newOn(today), awayKind(today)))
        }
        val extra = if (plan.todaysSet) extraNew(today) else 0
        val offer = extra.takeIf { it > 0 }?.let { offer(today, it) }
        return AfterSitting.Done(if (offer?.made == true) extra else 0, offer)
    }

    fun counts(today: Long, now: Long, tomorrow: Long = Long.MAX_VALUE): KanaCounts = KanaCounts(
        new = if (!setOpens(today, now)) 0 else todaysNew(today),
        held = if (setHeld(today, now)) todaysNew(today) else 0,
        check = due(today, now).size,
        clear = toLearn.count { stage(it) == KanaStage.CLEAR },
        total = toLearn.size,
        later = laterChecks(today, now, tomorrow).size,
        learning = toLearn.count { stage(it) == KanaStage.LEARNING },
        laterAt = laterChecks(today, now, tomorrow).minOrNull(),
        sets = if (setOpens(today, now) || setHeld(today, now)) todaysSets(today).size else 0,
        setName = todaysSets(today).singleOrNull()?.takeIf { setOpens(today, now) }?.let(KanaCourse::setName),
        newTomorrow = newTomorrow(today, now),
    ).let { counts -> awayHeld(today, now)?.let { (sets, checks, slack) ->
        counts.copy(awayHeld = sets.sumOf { newIn(it).size }, awaySets = sets.size, awayChecks = checks, awaySlack = slack)
    } ?: counts }

    /**
     * After a break, today's sets the sitting would go on to ([SittingPlan.awayHeld]), how many of the break's
     * kana not back yet are checked today, and how many of those it can miss with the sets still opening
     * ([KanaLapse.settled]). Null on any other day, or with nothing new left to learn. Never sets the day back's time
     * won't take ([fitting]): Home named 7 that a sitting with room for 3 never brought (#2134).
     */
    private fun awayHeld(today: Long, now: Long): Triple<List<KanaSet>, Int, Int>? {
        if (!away(today) || backFirst(today) || backFull(today)) return null
        val sets = setsFor(today).takeIf { it.isNotEmpty() } ?: return null
        val (checks, slack) = lapseSlack(today, now) ?: return null
        return Triple(sets, checks, slack)
    }

    /** The break's kana not back yet among today's checks, and how many of them can be missed with its new kana still opening. */
    private fun lapseSlack(today: Long, now: Long): Pair<Int, Int>? {
        val lapse = lapseFor(today) ?: return null
        val unsettled = lapse.kana.filter { t -> lapse.firstRight[t].orEmpty().none { it in lapse.day..today } }
        val due = due(today, now).toSet()
        val checks = unsettled.count { it in due }
        return checks to lapse.kana.size / 4 - (unsettled.size - checks)
    }

    /**
     * Whether the day back, read, has new kana the day's time won't take ([backFull]), that would otherwise come today:
     * not while the break's checks can't bring its kana back today, as then nothing says they come tomorrow (#2134).
     */
    private fun newTomorrow(today: Long, now: Long): Boolean =
        !backFirst(today) && backFull(today) && (!lapsed(today) || (lapseSlack(today, now)?.second ?: -1) >= 0)

    /** When each kana introduced [today] is next checked, for those still to come before [tomorrow]. */
    private fun laterChecks(today: Long, now: Long, tomorrow: Long): List<Long> = toLearn.mapNotNull { t ->
        progress[t]?.takeIf { it.introducedDay == today }?.lateCheckAt?.takeIf { it in (now + 1) until tomorrow }
    }
}

/**
 * The kana a break left overdue (#1247): [kana], found on [day] before its first answer, and [firstRight], the
 * days each was answered right first time, from [day] on. While fewer than most of them are, new kana wait.
 */
data class KanaLapse(val day: Long, val kana: Set<String>, val firstRight: Map<String, Set<Long>> = emptyMap()) {
    /** Whether most were answered right first time on a day from [day] up to the one [before]. */
    fun settled(before: Long): Boolean =
        KanaRules.lapseSettled(kana.count { t -> firstRight[t].orEmpty().none { it in day until before } }, kana.size)

    companion object {
        /** As saved: "20123:あ い う". */
        fun parse(value: String?): Pair<Long, Set<String>>? {
            val (day, kana) = value?.split(':', limit = 2)?.takeIf { it.size == 2 } ?: return null
            return (day.toLongOrNull() ?: return null) to kana.split(' ').filter { it.isNotEmpty() }.toSet()
        }

        fun format(day: Long, kana: Set<String>): String = "$day:" + kana.joinToString(" ")
    }
}

/**
 * What practice checks on the day back after a break ([KanaState.dayBack], #2001), where reading comes first: 58 kana led
 * the welcome back after two missed days, 130 after five. Before the day's first chapter, only the kana [chapter] (that
 * chapter's, the most used first) has, up to [BEFORE_READING] for the day, counting those [checked] already: one check, then
 * reading, as its done page says, not a second sitting of the chapter's other kana (#2034); with nothing to read, there's no
 * chapter to wait for. After it, the rest, as many as the day's time left ([secondsLeft], from [Pace.secondsLeft], null with
 * no day's time) takes at [pace] ([SittingPace.checkSeconds], a miss's retry included), so they end at the day's time, and a
 * new set only when it fits after them and the word cards the sitting goes on to ([setFits]): at 16 minutes of 20, Home had
 * offered 30 checks and 6 new kana, about 7 minutes (#2072). The others carry over, due as before, and the set comes another day.
 */
data class KanaDayBack(
    val chapter: List<String>?,
    val secondsLeft: Double? = null,
    val pace: SittingPace = SittingPace.DEFAULT,
    /** Seconds the word cards the sitting goes on to after the kana take ([SittingPace.seconds]): a set must leave room for them (#2088). */
    val reviewSeconds: Double = 0.0,
    /**
     * Whether today's new kana come, as decided when the first sitting after reading began ([KanaState.backNewDecision]),
     * or null before then (#2134).
     */
    val newFits: Boolean? = null,
) {
    fun checks(due: List<String>, read: Boolean, checked: Int = 0): List<String> = when {
        !read && chapter != null -> chapter.filter { it in due }.take((BEFORE_READING - checked).coerceAtLeast(0))
        secondsLeft != null -> due.take((secondsLeft / pace.checkSeconds).toInt())
        else -> due
    }

    /**
     * Whether [kana] new kana in [sets] sets fit in the day's time left after [checks] checks and the word cards the sitting
     * goes on to ([reviewSeconds]): the whole sitting, or the set waits for tomorrow. Counted before the reviews, a set of 7
     * katakana took a day back with 45 reviews due to 23 minutes of 20 (#2088).
     */
    fun setFits(checks: Int, kana: Int, sets: Int): Boolean =
        secondsLeft == null || checks * pace.checkSeconds + pace.newKanaSeconds(kana, sets) + reviewSeconds <= secondsLeft

    companion object {
        /** The most kana checked before the day's first chapter, in one sitting or several. */
        const val BEFORE_READING = 10

        /** The kana [texts] put in front of the reader, the most used first: a chapter's words, read as the reader shows them. */
        fun used(texts: List<String>): List<String> =
            texts.flatMap { KanaCourse.unitsIn(it) }.groupingBy { it.text }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key }
    }
}

/**
 * What a kana sitting holds for later ([KanaState.sittingPlan]): whether today's sets wait for its checks
 * ([held]), whether it brings in one of today's sets ([todaysSet]), and the answers today's sets still to
 * come will take at the fewest ([heldAsks]), for the sitting's cue. [awayHeld]: after a break, today's sets
 * open once its checks bring most of the overdue kana back (#1247). Not promised, so not in [heldAsks].
 */
data class SittingPlan(val held: Boolean = false, val todaysSet: Boolean = false, val heldAsks: Int = 0, val awayHeld: Boolean = false) {
    /** The new kana still to come after the session's own, which its header counts too, as Home's card does (#1641). */
    val heldNew: Int get() = heldAsks / KanaRules.FIRST_RIGHTS
}

/** Where a sitting goes when its questions are done ([KanaState.afterSitting]). */
sealed interface AfterSitting {
    /** On to the next of today's sets, in the same sitting. */
    data object GoOn : AfterSitting

    /** It ends, offering [more] new kana ("Learn 5 more"), or none, as [offer] words it (#1198). */
    data class Done(val more: Int, val offer: KanaOffer? = null) : AfterSitting
}

/**
 * A kana question with four answers: see a kana and pick its sound, or
 * ([listen]) hear a sound and pick its kana. A mark (っ, ー) is asked in a
 * word, for the word's sound.
 */
data class KanaQuestion(
    val unit: KanaUnit,
    val listen: Boolean,
    /** What's shown: the kana, its sound in romaji, or a word with the mark. */
    val prompt: String,
    val options: List<String>,
    val answer: String,
    /** The kana each option stands for, where it's one. */
    val optionUnits: List<String?>,
    /** Whether this is the first time the kana is shown, just after its set's intro. */
    val first: Boolean = false,
    /**
     * A missed check asked again just as the new set starts: its lesson and
     * intro come before it, as the gap between the miss and the retry.
     */
    val opensSet: Boolean = false,
)

data class KanaResult(
    val correct: Boolean,
    val quick: Boolean,
    val progress: KanaProgress,
    /** The kana the wrong answer stands for, to show beside the right one. */
    val picked: String?,
)

/**
 * One sitting of kana practice: today's checks, then maybe a new set,
 * practised until each of the set is right [KanaRules.FIRST_RIGHTS] times.
 * Each answer's progress is handed back to be saved straight away, so
 * leaving part way keeps what was done.
 */
class KanaSession(
    state: KanaState,
    private val today: Long,
    now: Long,
    /** The new set to learn, if any, after the kana due for a check. */
    val newSet: List<KanaUnit>,
    /** Whether a kana has a sound to play, for asking it by sound. */
    private val canListen: (String) -> Boolean = { true },
    private val random: Random = Random.Default,
    /** When kana learned at a time are next asked ([KanaRules.lateCheckAt]). */
    private val lateCheck: (Long) -> Long = { it + KanaRules.LATE_CHECK_MILLIS },
) {
    private enum class Kind { NEW, KNOW_CHECK, DUE, LATE, CHECK }

    private class Item(var kind: Kind, var needed: Int, var asked: Int = 0)

    private val known = state.known
    private val progress = HashMap(state.progress)
    private val items = LinkedHashMap<String, Item>()
    private val queue = ArrayList<String>()

    /** Kana answered right already, asked once more as the gap before a retry; it changes nothing. */
    private val warmUps = HashSet<String>()

    /** The missed check to ask just after the new set's pages, until they've been shown. */
    private var opener: String? = null
    private var pagesShown = false

    init {
        for (unit in newSet) items[unit.text] = Item(Kind.NEW, KanaRules.FIRST_RIGHTS)
        val due = state.due(today, now).filter { it !in items }.shuffled(random)
        for (text in due) {
            val p = progress.getValue(text)
            val kind = when {
                p.stage == KanaStage.CLEAR -> Kind.CHECK
                p.introducedDay == today -> Kind.LATE
                else -> Kind.DUE
            }
            items[text] = Item(kind, 1)
        }
        // Checks first: the kana already met warm you up, and a comeback after days off
        // shouldn't pile new kana on top of the ones slipping.
        queue.addAll(due)
        queue.addAll(newSet.map { it.text })
    }

    /** Check the new set rather than learn it: each one quick and right is clear straight away. */
    fun checkKnown() {
        for (unit in newSet) items[unit.text]?.takeIf { it.asked == 0 }?.kind = Kind.KNOW_CHECK
    }

    val newRemaining: Int get() = items.count { (_, item) -> item.needed > 0 && item.kind in NEW_KINDS }
    val checkRemaining: Int get() = items.count { (_, item) -> item.needed > 0 && item.kind !in NEW_KINDS }
    val answered: Int get() = items.values.sumOf { it.asked }

    /** Right answers still needed, about how many questions are left. */
    val asksLeft: Int get() = items.values.sumOf { maxOf(0, it.needed) }
    val isEmpty: Boolean get() = queue.isEmpty()

    /** The kana this session brought in or checked. */
    val practised: List<String> get() = items.filterValues { it.asked > 0 }.keys.toList()

    fun progress(text: String): KanaProgress = progress[text] ?: KanaProgress(text)

    /**
     * The next question, or null when the session's done. Without [canHear]
     * (the phone muted, or "Can't listen now") it's never asked by sound.
     * Until it's answered, asking again gives the same kana.
     */
    fun next(canHear: Boolean = true): KanaQuestion? {
        skipUnreadableMarks()
        val text = queue.firstOrNull() ?: return null
        val unit = KanaCourse.unit(text)!!
        val item = items.getValue(text)
        val opens = text == opener
        if (unit.mark) return markQuestion(unit, item.asked == 0).copy(opensSet = opens)
        val firstSight = item.kind in NEW_KINDS && item.asked == 0
        val listen = canHear && !firstSight && canListen(text) && random.nextInt(4) == 0
        // Early on there may be too few kana met to choose from: then any will do.
        val pool = pool().takeIf { it.size >= KanaRules.OPTIONS } ?: KanaCourse.units.filter { !it.mark }
        val wrong = Distractors.pick(unit, pool, progress(text).confusions, KanaRules.OPTIONS - 1, listen, random)
        val choices = (wrong + unit).shuffled(random)
        return if (listen) {
            KanaQuestion(unit, true, unit.romaji, choices.map { it.text }, unit.text, choices.map { it.text }, firstSight, opens)
        } else {
            KanaQuestion(unit, false, unit.text, choices.map { it.romaji }, unit.romaji, choices.map { it.text }, firstSight, opens)
        }
    }

    /**
     * Leaves out a mark with no word you can read yet (#285): it stays as it
     * was, and comes back once you've met the kana one of its words needs.
     * The story check keeps the stories from ever bringing one in that way.
     */
    private fun skipUnreadableMarks() {
        while (true) {
            val text = queue.firstOrNull() ?: return
            if (KanaCourse.unit(text)?.mark != true || readable(text, ::met).isNotEmpty()) return
            queue.removeAll { it == text }
            items.remove(text)
        }
    }

    private fun markQuestion(unit: KanaUnit, first: Boolean): KanaQuestion {
        val (word, options) = readable(unit.text, ::met).random(random)
        val shuffled = options.shuffled(random)
        return KanaQuestion(unit, false, word, shuffled, options.first(), shuffled.map { null }, first)
    }

    /** Kana you've met: the ones to draw wrong answers from. */
    private fun pool(): List<KanaUnit> = KanaCourse.units.filter { u -> !u.mark && met(u.text) }

    /** Whether you've met [text]: in a script you read, practised already, or in this sitting. */
    private fun met(text: String): Boolean {
        val u = KanaCourse.unit(text) ?: return false
        return known.covers(u.script) || (progress[text]?.stage ?: KanaStage.NEW) != KanaStage.NEW || text in items
    }

    /** Answer [question] with [choice], [millis] after it was shown. */
    fun answer(question: KanaQuestion, choice: String, millis: Long, now: Long): KanaResult {
        val text = question.unit.text
        val item = items.getValue(text)
        val correct = choice == question.answer
        val quick = correct && millis < KanaRules.QUICK_MILLIS
        val picked = if (correct) null else question.optionUnits.getOrNull(question.options.indexOf(choice))
        var p = progress(text).copy(lastMillis = if (correct) millis else KanaProgress.MISSED)
        if (picked != null) p = p.copy(confusions = (listOf(picked) + p.confusions.filter { it != picked }).take(KanaRules.CONFUSIONS))
        if (question.opensSet) {
            opener = null
            pagesShown = true
        }
        if (warmUps.remove(text) && queue.firstOrNull() == text) {
            // A gap before a retry, not a check: it only counts if it's missed.
            progress[text] = p
            queue.removeAt(0)
            if (!correct) {
                item.needed = maxOf(item.needed, 1)
                retry(text, item, missed = true)
            }
            return KanaResult(correct, quick, p, picked)
        }
        val firstAsk = item.asked == 0
        item.asked++

        when (item.kind) {
            Kind.KNOW_CHECK -> {
                if (quick) {
                    p = p.copy(stage = KanaStage.CLEAR, introducedDay = today, lastDay = today, checkDue = today + KanaRules.clearGap(0), checks = 0, lateCheckAt = null)
                    item.needed = 0
                } else {
                    if (correct) p = p.copy(stage = KanaStage.LEARNING, introducedDay = today, lastDay = today)
                    item.kind = Kind.NEW
                    item.needed = if (correct) KanaRules.AFTER_MISS else KanaRules.FIRST_RIGHTS
                }
            }
            Kind.NEW -> {
                if (correct) {
                    if (p.stage == KanaStage.NEW) p = p.copy(stage = KanaStage.LEARNING, introducedDay = today)
                    item.needed--
                    p = p.copy(lastDay = today)
                    if (item.needed <= 0) p = p.copy(lateCheckAt = lateCheck(now))
                } else {
                    item.needed = maxOf(item.needed, KanaRules.AFTER_MISS)
                }
            }
            Kind.DUE -> {
                if (firstAsk) {
                    p = when {
                        quick -> p.quickDay(today)
                        // Right but slow: no step towards clear, but its next check is further off (#927).
                        correct -> p.copy(checkDue = today + KanaRules.slowGap(p.checkDue, p.lastDay))
                        else -> p.copy(passDays = 0, checkDue = null)
                    }.copy(lastDay = today, lateCheckAt = null)
                }
                item.needed = if (correct) item.needed - 1 else maxOf(item.needed, 1)
            }
            Kind.LATE -> {
                if (firstAsk) p = p.copy(lateCheckAt = null, lastDay = today)
                item.needed = if (correct) item.needed - 1 else maxOf(item.needed, 1)
            }
            Kind.CHECK -> {
                if (firstAsk) {
                    p = when {
                        quick -> (p.checks + 1).let { n -> p.copy(checks = n, checkDue = today + KanaRules.clearGap(n)) }
                        correct -> p.copy(checkDue = today + 3)
                        // A slip costs a day, not the lot: one quick day makes it clear again, its gap a step shorter.
                        else -> p.copy(stage = KanaStage.LEARNING, passDays = KanaRules.CLEAR_DAYS - 1, checkDue = null, checks = maxOf(0, p.checks - 1))
                    }.copy(lastDay = today)
                }
                item.needed = if (correct) item.needed - 1 else maxOf(item.needed, 1)
            }
        }
        progress[text] = p

        queue.removeAt(0)
        if (item.needed > 0) retry(text, item, !correct)
        return KanaResult(correct, quick, p, picked)
    }

    /**
     * Puts [text] back in the queue, [KanaRules.GAP] on, or as far as there
     * is. A missed check comes back before the new set's first kana, so no
     * new kana (maybe a lookalike) comes between the miss and its retry. A
     * miss is never asked again straight after its answer, which would only
     * test what's still on screen: with nothing else to ask first, the new
     * set's lesson and intro are the gap, else a kana answered right
     * already, one that doesn't look like it.
     */
    private fun retry(text: String, item: Item, missed: Boolean) {
        val at = minOf(KanaRules.GAP, retryLimit(item))
        if (at > 0 || !missed) return queue.add(at, text)
        if (item.kind !in NEW_KINDS && !pagesShown && queue.isNotEmpty() && !newStarted()) {
            opener = text
            return queue.add(0, text)
        }
        val gap = items.entries
            .filter { (t, it) -> t != text && it.asked > 0 && it.needed <= 0 && !KanaLooks.alike(t, text) && t !in warmUps }
            .map { it.key }
            .randomOrNull(random)
        queue.add(0, text)
        if (gap != null) {
            warmUps.add(gap)
            queue.add(0, gap)
        }
    }

    /** How far back in the queue [item] can go again: a missed check, no further than the new set's first kana. */
    private fun retryLimit(item: Item): Int {
        if (item.kind in NEW_KINDS || newStarted() || pagesShown) return queue.size
        return queue.indexOfFirst { items.getValue(it).kind in NEW_KINDS }.takeIf { it >= 0 } ?: queue.size
    }

    private fun newStarted() = newSet.any { (items[it.text]?.asked ?: 0) > 0 }

    companion object {
        private val NEW_KINDS = setOf(Kind.NEW, Kind.KNOW_CHECK)

        /**
         * Words that show a mark at work, each with its sound first and three
         * near misses. The misses differ only in what the marks do (a sound
         * doubled or held), never in a kana, which may not have been met yet.
         */
        val MARK_WORDS: Map<String, List<Pair<String, List<String>>>> = mapOf(
            "っ" to listOf(
                "あっち" to listOf("acchi", "achi", "aachi", "acchii"),
                "きって" to listOf("kitte", "kite", "kiite", "kittee"),
                "ちょっと" to listOf("chotto", "choto", "chooto", "chottoo"),
                "もっと" to listOf("motto", "moto", "mooto", "mottoo"),
                "ずっと" to listOf("zutto", "zuto", "zuuto", "zuttoo"),
                "やった" to listOf("yatta", "yata", "yaata", "yattaa"),
            ),
            "ッ" to listOf(
                "アレックス" to listOf("arekkusu", "arekusu", "areekusu", "arekkuusu"),
                "ベッド" to listOf("beddo", "bedo", "beedo", "beddoo"),
                "カップ" to listOf("kappu", "kapu", "kaapu", "kappuu"),
                "ネット" to listOf("netto", "neto", "neeto", "nettoo"),
                "ロック" to listOf("rokku", "roku", "rooku", "rokkuu"),
                "チケット" to listOf("chiketto", "chiketo", "chikeeto", "chikettoo"),
            ),
            "ー" to listOf(
                "レース" to listOf("reesu", "resu", "resuu", "reesuu"),
                "ラーメン" to listOf("raamen", "ramen", "rameen", "raameen"),
                "コーヒー" to listOf("koohii", "kohi", "koohi", "kohii"),
                "ゲーム" to listOf("geemu", "gemu", "gemuu", "geemuu"),
                "ケーキ" to listOf("keeki", "keki", "kekii", "keekii"),
                "スーパー" to listOf("suupaa", "supa", "suupa", "supaa"),
            ),
        )

        /**
         * [mark]'s words whose other kana are all [met], so the question tests
         * the mark and nothing else: a learner who has met ア レ ク ス but not ネ
         * or ト isn't asked ネット (#285). A test holds every mark to having one
         * where the course brings it in.
         */
        fun readable(mark: String, met: (String) -> Boolean): List<Pair<String, List<String>>> =
            MARK_WORDS.getValue(mark).filter { (word, _) -> KanaCourse.segments(word).all { it == mark || met(it) } }
    }
}

/**
 * Wrong answers worth thinking about: kana you've mixed this one up with,
 * then ones that look like it (with or without its voicing marks), then
 * ones that sound like it, then any you've met. Never one that sounds the
 * same (じ and ぢ, お and を, か and カ), since it would be right too.
 */
object Distractors {
    fun pick(unit: KanaUnit, pool: List<KanaUnit>, confusions: List<String>, count: Int, listen: Boolean, random: Random): List<KanaUnit> {
        val scored = pool
            .filter { it.text != unit.text && it.romaji != unit.romaji }
            .map { it to score(unit, it, confusions, listen) + random.nextDouble() * 10 }
            .sortedByDescending { it.second }
        val out = ArrayList<KanaUnit>()
        for ((candidate, _) in scored) {
            if (out.size >= count) break
            if (out.none { it.romaji == candidate.romaji }) out.add(candidate)
        }
        return out
    }

    private fun score(unit: KanaUnit, other: KanaUnit, confusions: List<String>, listen: Boolean): Double {
        var s = 0.0
        if (other.text in confusions) s += 100
        if (KanaLooks.alike(unit.text, other.text)) s += 50
        if (soundsAlike(unit.romaji, other.romaji)) s += 20
        // Picking by sound, a kana from the other script would give itself away.
        if (other.script == unit.script) s += if (listen) 30 else 5
        if (other.text.length == unit.text.length) s += 5
        return s
    }

    /** Sounds that share a consonant or a vowel and are easy to mix up: shi, chi, tsu, su; ru, ro, ri. */
    fun soundsAlike(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val (ca, va) = split(a)
        val (cb, vb) = split(b)
        return (ca == cb && ca.isNotEmpty()) || (va == vb && SIBILANTS.contains(ca) && SIBILANTS.contains(cb))
    }

    private fun split(r: String): Pair<String, String> {
        val v = r.takeLastWhile { it in "aiueo" }
        return r.dropLast(v.length) to v
    }

    private val SIBILANTS = setOf("s", "sh", "ch", "ts", "z", "j", "t")
}
