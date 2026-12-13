package ca.danielpower.jstudy.ui

import androidx.lifecycle.ViewModelStore
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.GrammarReadings
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.Script
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.KanjiReading
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StopLead
import ca.danielpower.jstudy.core.StopReason
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.StoryReading
import java.io.File
import kotlin.math.abs
import kotlin.random.Random
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The intro path from a fresh install (#1267): setup, the kana warm-ups, Arrival, Ramen Night, The Share House and Summer to Snow (and New Housemate from zero), over the bundled
 * stories and the built dictionary, driven through [AppViewModel] as the screens drive it, on days the test steps.
 *
 * Each setup's learner opens the app at 9:00 and 19:00 and follows Home's card: kana practice when it leads, a
 * chapter (its kana sitting or lessons first, then the 読了 stamp) when it offers one, at most 3 a day, and
 * reviews when they lead or, with the day's reading done, from the "or" line. Kana are answered quickly and right
 * (or, for one learner, wrong once in each new set); every fifth review is Wrong.
 *
 * At each step it checks what Home offers, the order chapters open in, each chapter's allowance, the cards a
 * chapter makes, the kana brought in, and furigana and romaji over what's opened; for the from-zero learner, that the
 * first stories' katakana names and words read as kana by the day their kana are learned, and come back then. Those checks run wherever it
 * runs. What happened is also written as a transcript, and with -PintroPath=check (Check pull request) compared
 * with `app/src/test/intro-path/<setup>.txt`, so a change to the intro path shows as a diff on the PR that makes
 * it; release doesn't compare, so two content PRs merged one after the other can't stop a release.
 * `./gradlew -Pbundled=required :app:testDebugUnitTest --tests '*IntroPathBundledTest' -PintroPath=update` rewrites
 * them (without -Pbundled=required an unbuilt machine skips the test and writes nothing).
 *
 * The transcript is what the path does, not word for word what a learner reads: the kana card's line is the app's
 * own ([kanaCard]), but a reading card's is put together here from [Dashboard]. It leaves out the library story
 * Home mentions ("or New story"), which changes whenever the library grows; that's still checked. The kana
 * drill's own randomness (question order, options) isn't seeded, so nothing it decides is written down.
 *
 * Every prologue and foundation chapter's end page the from-zero learner meets is drawn on a small phone at text size
 * 1.0 and 2.0, to check its main button shows on the first screen ([endPageMisses], #1495). With -PendPages=all (the
 * nightly run, nightly.yml) the learner then walks on, writing and checking nothing more, to the foundation's end
 * (Kenta's Village), and those pages are drawn too; without it they stop with the transcript, at New Housemate, as the
 * walk on takes far longer than the drawing (#1504).
 *
 * With -PfirstDays=check (the nightly run only) more learners walk their first week ([FIRST_DAYS] days) the way
 * testers do by hand, each reading to the day's soft stop rather than three chapters. Two start from zero: one stops
 * there, and one reads on past it ([Setup.readsOn], #1597) and takes "Learn 5 more kana" when offered. Three more
 * stop there too, one for each of setup's other ways in: Hiragana only, Both, and Both at N5. They check the stop
 * holds on Home and on every finish page for the rest of the day, the day's new kana against its allowance (none at
 * all reading both), Home's time each morning, the day's first chapter by [FIRST_READ_BY] minutes on a day that opens
 * with a pile of reviews (#1412), and the day katakana starts ([Setup.katakanaDay], [firstDayChecks]).
 * Their transcripts are written to app/build/intro-path but never compared.
 *
 * With -PreviewLoad=write (the nightly run only) the first days' learner who stops at the stop walks on to day
 * [LOAD_DAYS], as a gauge of review load for #1412: each day's due cards, the answers they took, their minutes at
 * Home's rates ([SittingPace.DEFAULT]), the new words and chapters, written to app/build/review-load ([writeLoad]).
 * The series never fails anything: what the walk finds is printed. The walk itself fails, once the series is written,
 * on a miss of the day's stop rules ([Walk.stopMisses]), on a day with a pile of reviews whose first chapter starts
 * late ([Walk.lateReads], #1412), or when it breaks off.
 *
 * Skipped where the dictionary and stories aren't built, as the other bundled tests are.
 */
/** A review sitting on a walk: Home's minutes for it at its start, the walk's minutes in it, its answers, and how it ended. */
/**
 * Home's morning count against the day's first card sitting (#1800): [home] cards at Home's first look, [read] of them
 * counted as reviewed by the reading before the sitting and so no longer due today, [started] words that reading started, and [asked] the cards the
 * sitting opened with. Every screen counts what the sitting asks, so [asked] less [started] is [home] less [read].
 */
private data class MorningCount(val day: Int, val home: Int, val read: Int, val started: Int, val asked: Int)

private data class WalkSitting(val day: Int, val shown: Double, val blended: Double, val cards: Int, val spent: Double, val answers: Int, val wrong: Int, val cardSeconds: Double, val misses: Double, val due: String, val ended: String)

/**
 * MODEL ONLY (#2049): a learner's own memory of each kana, FSRS-6's default parameters at real elapsed time, kept apart
 * from the app's schedule. A check is answered right with probability R(t, [k]·S); a read that's recalled adds [g] of a
 * right answer's stability gain. Memory starts at the first right answer.
 */
class KanaMemory(seed: Long, private val k: Double = 1.0, private val g: Double = 0.5) {
    private val random = kotlin.random.Random(seed)
    private class M(var s: Double, var d: Double, var last: Long)
    private val m = HashMap<String, M>()
    private val w = doubleArrayOf(0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542)
    private val decay = -w[20]
    private val factor = Math.pow(0.9, 1 / decay) - 1

    private fun days(from: Long, to: Long) = (to - from) / 86_400_000.0
    private fun r(t: Double, s: Double) = Math.pow(1 + factor * t / (k * s), decay)
    private fun d0(g: Int) = (w[4] - Math.exp(w[5] * (g - 1)) + 1).coerceIn(1.0, 10.0)

    fun recalls(text: String, now: Long): Boolean {
        val x = m[text] ?: return true
        return random.nextDouble() < r(days(x.last, now), x.s)
    }

    private fun good(x: M, t: Double): Double {
        if (t < 1) return x.s * Math.exp(w[17] * w[18]) * Math.pow(x.s, -w[19])
        val rr = r(t, x.s)
        return x.s * (1 + Math.exp(w[8]) * (11 - x.d) * Math.pow(x.s, -w[9]) * (Math.exp(w[10] * (1 - rr)) - 1))
    }

    fun answer(text: String, now: Long, right: Boolean) {
        val x = m[text]
        if (x == null) {
            if (right) m[text] = M(w[2], d0(3), now)
            return
        }
        val t = days(x.last, now)
        if (right) {
            x.s = maxOf(x.s, good(x, t))
        } else {
            val rr = r(t, x.s)
            val forget = w[11] * Math.pow(x.d, -w[12]) * (Math.pow(x.s + 1, w[13]) - 1) * Math.exp(w[14] * (1 - rr))
            x.s = if (t < 1) x.s * Math.exp(w[17] * (1 - 3 + w[18])) * Math.pow(x.s, -w[19]) else minOf(x.s, forget)
            val dd = -w[6] * (1 - 3) * (10 - x.d) / 9
            x.d = (w[7] * d0(4) + (1 - w[7]) * (x.d + dd)).coerceIn(1.0, 10.0)
        }
        x.last = now
    }

    /** How many kana memory holds at [now] with recall under 0.8 and under 0.9, and the mean recall. */
    fun summary(now: Long): String {
        val rs = m.values.map { r(days(it.last, now), it.s) }
        return "memory at end: ${rs.size} kana, ${rs.count { it < 0.8 }} under 0.8, ${rs.count { it < 0.9 }} under 0.9, mean %.3f".format(rs.average())
    }

    fun read(text: String, now: Long) {
        val x = m[text] ?: return
        val t = days(x.last, now)
        if (t < 1) return
        x.s += g * (good(x, t) - x.s)
        x.last = now
    }
}

@RunWith(RobolectricTestRunner::class)
// For the end pages (Setup.endPages): a small phone, and real text sizes to measure.
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IntroPathBundledTest {
    private class Setup(
        val name: String,
        val kana: KanaKnown,
        val level: Int = ReadLevel.NONE,
        val missEachSet: Boolean = false,
        /** The stories walked to their end. */
        val stories: List<String> = STORIES,
        /** The day by which a story first hides a word's reading, for a learner who starts from no words (#1415). */
        val fadesBy: Int? = FADES_BY,
        /**
         * The day each of these katakana names and words reads as kana: from then on no story puts romaji over it
         * (#1374), and some story uses it on that day or after, so it's read as kana before long (#1413).
         */
        val kanaBy: Map<String, Int> = emptyMap(),
        /**
         * Keeps each prologue and foundation chapter's end page as first read, and checks that its main button shows on
         * the first screen ([endPageMisses], #1495). With -PendPages=all, first walks on past [stories], quietly, to
         * the foundation's end.
         */
        val endPages: Boolean = false,
        /**
         * Walks only this many days, reading each day to its soft stop instead of [PER_DAY] chapters, with the
         * first-days checks ([firstDayChecks]); -PfirstDays=check only.
         */
        val firstDays: Int? = null,
        /** Warm-ups or chapters read past the day's stop, each day, as an eager learner taps on (#1597). */
        val readsOn: Int = 0,
        /** Takes the kana done page's "Learn 5 more kana" once a day while it's offered. */
        val moreKana: Boolean = false,
        /** Keeps each day's review load ([Walk.loads], #1412): -PreviewLoad=write only. */
        val gauge: Boolean = false,
        /** Problems known and filed for this setup alone, as [KNOWN] is for every setup. */
        val known: Map<String, String> = emptyMap(),
        /** How fast this learner reads and answers, on the walk's clock, which the app times (#1694). */
        val pace: WalkPace = WalkPace.BEGINNER,
        /** MODEL ONLY (#2049): the learner's own memory of each kana, which answers its checks. */
        val kanaMemory: KanaMemory? = null,
    ) {
        /**
         * The day katakana's first set comes for a daily learner who stops at each day's stop ([KanaState.scriptOn],
         * #1279), or null when there's none to learn: from zero, the day after plain hiragana and っ; reading hiragana
         * already, the first day; reading both, never.
         */
        val katakanaDay: Int? get() = when (kana) {
            KanaKnown.NONE -> KATAKANA_DAY
            KanaKnown.HIRAGANA -> 1
            KanaKnown.BOTH -> null
        }
    }

    /**
     * A learner's pace on the walk's clock (#1694): the reader times each page, and an answer the gap since the one
     * before, so the day's time is the time the walk spends. Reading is [readSecondsPerChar] a character and
     * [pageSeconds] a page of up to [pageChars] characters, a lesson [lessonSeconds]; a word card [cardSeconds], every
     * [wrongEvery]th Wrong with [missSeconds] more, and a word just met Wrong [metWrong] times at its first step before
     * its first Right; a kana question [kanaSeconds], a miss [SittingPace.MISS_SECONDS] more.
     */
    private data class WalkPace(
        val readSecondsPerChar: Double,
        val pageSeconds: Double,
        val pageChars: Int = 150,
        val lessonSeconds: Double = 60.0,
        val cardSeconds: Double = 10.0,
        val wrongEvery: Int = 5,
        val missSeconds: Double = SittingPace.MISS_SECONDS,
        val metWrong: Int = 0,
        val kanaSeconds: Double = 4.0,
    ) {
        companion object {
            /** A from-zero beginner: JWJ Student's model, 1.2 s a character and 10 s a page (#1655). */
            val BEGINNER = WalkPace(readSecondsPerChar = 1.2, pageSeconds = 10.0)

            /**
             * JWJ Returning Student's kana-known learner: 150 characters a minute, 7 s a card, Wrong or Right; a word just
             * met Wrong twice before its first Right, and 1 in 8 of the rest Wrong (its driver, #1782).
             */
            val RETURNING = WalkPace(readSecondsPerChar = 0.4, pageSeconds = 0.0, cardSeconds = 7.0, wrongEvery = 8, missSeconds = 0.0, metWrong = 2)

            /** JWJ Student's learner who reads hiragana: 4 s a kana, 10 s a card, 1 in 8 Wrong, reading as a beginner's. */
            val STUDENT = WalkPace(readSecondsPerChar = 1.2, pageSeconds = 10.0, cardSeconds = 10.0, wrongEvery = 8)
        }
    }

    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val zone: TimeZone = TimeZone.getDefault()

    @Before
    fun utc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        TimeZone.setDefault(zone)
    }

    @Test
    fun `no kana, every answer right`() { walk(Setup("neither", KanaKnown.NONE, stories = STORIES + "new-housemate", kanaBy = KANA_BY, endPages = true, fadesBy = FADES_BY_NO_KANA)) }

    @Test
    // It ends with Arrival on day 7, before its first fade (#1412 put the day's reviews after its reading, so a word a
    // review takes over 40 fades from the next day's reading): the walk above checks the fade.
    fun `no kana, one miss in each new kana set`() { walk(Setup("neither-misses", KanaKnown.NONE, missEachSet = true, stories = listOf("arrival"), fadesBy = null)) }

    @Test
    fun `hiragana only`() {
        val walk = walk(Setup("hiragana", KanaKnown.HIRAGANA))
        // JWJ Student's way in: its days run out of time with cards left, and Home and the Read tab must say so (#1802).
        assertTrue("the day's time never ran out with a chapter read, so Home and the Read tab were never checked as done (#1802)", walk.daysDone > 0)
    }

    @Test
    fun `both kana, no level`() { walk(Setup("both", KanaKnown.BOTH)) }

    @Test
    fun `both kana, N5`() { walk(Setup("n5", KanaKnown.BOTH, level = 5, fadesBy = null)) }

    @Test
    fun `first days, reading to each day's stop`() = firstDays(Setup("first-days", KanaKnown.NONE, missEachSet = true, fadesBy = null, firstDays = FIRST_DAYS))

    @Test
    fun `first days, reading on past each day's stop`() =
        firstDays(Setup("first-days-on", KanaKnown.NONE, missEachSet = true, fadesBy = null, firstDays = FIRST_DAYS, readsOn = 2, moreKana = true))

    // Setup's other ways in: its kana page's Hiragana only and Both, and Both with the level page's N5 (the
    // level page shows only for Both). Each walks the same first week as the from-zero learner who stops.

    @Test
    fun `first days, knowing hiragana`() = firstDays(Setup("first-days-hiragana", KanaKnown.HIRAGANA, missEachSet = true, fadesBy = null, firstDays = FIRST_DAYS))

    @Test
    fun `first days, knowing both kana`() =
        firstDays(Setup("first-days-both", KanaKnown.BOTH, missEachSet = true, fadesBy = null, firstDays = FIRST_DAYS))

    @Test
    fun `first days, reading at N5`() =
        firstDays(Setup("first-days-n5", KanaKnown.BOTH, level = 5, missEachSet = true, fadesBy = null, firstDays = FIRST_DAYS))

    /**
     * The review-load gauge (#1412): the first days' learner who stops at each day's stop, on to day [LOAD_DAYS]. The
     * series is a gauge, written even when the walk breaks off, and nothing in it fails. The walk's checks do.
     */
    @Test
    fun `review load over the first month`() {
        assumeTrue("the review-load gauge runs nightly, with -PreviewLoad=write", System.getProperty("jstudy.reviewLoad") == "write")
        BundledAssets.assume()
        val setup = Setup("review-load", KanaKnown.NONE, missEachSet = true, fadesBy = null, firstDays = loadDays, gauge = true)
        val walk = Walk(setup)
        val began = System.nanoTime()
        val broke = runCatching { walk.run() }.exceptionOrNull()
        val seconds = (System.nanoTime() - began) / 1e9
        File(OUT, "${setup.name}.txt").apply { parentFile!!.mkdirs() }.writeText(walk.out.toString())
        walk.problems.forEach { println("review-load: $it") }
        broke?.let { println("review-load: the walk broke off: $it") }
        runCatching { writeLoad(walk.loads, broke, seconds) }.onFailure { println("review-load: the series wasn't written: $it") }
        // The day's stop has rules, checked every day: it never comes before the day's first chapter (#1655), once shown
        // it holds (#1620), and Home gives the finish page's reason for it (#1649). Only this walk checks them past day 7,
        // so one that breaks off fails too.
        assertEquals("review-load: ${walk.stopMisses.size} miss(es) of the day's stop rules\n" + walk.stopMisses.joinToString("\n"), emptyList<String>(), walk.stopMisses.toList())
        // Reading first (#1412): on a day that opens with a pile of reviews, the first chapter still starts early.
        assertEquals("review-load: ${walk.lateReads.size} day(s) with a pile whose first chapter came late\n" + walk.lateReads.joinToString("\n"), emptyList<String>(), walk.lateReads.toList())
        // A sitting ends at the day's time (#1412): none runs more than a card past it, as the walk never keeps reviewing.
        assertEquals("review-load: ${walk.pastTime.size} sitting(s) past the day's time\n" + walk.pastTime.joinToString("\n"), emptyList<String>(), walk.pastTime.toList())
        // Home's morning count is what the day's first sitting asks, but for what the reading before it changed (#1800).
        assertEquals("review-load: ${walk.morningMisses.size} morning(s) whose count wasn't the sitting's\n" + walk.morningMisses.joinToString("\n"), emptyList<String>(), walk.morningMisses.toList())
        broke?.let { throw AssertionError("review-load: the walk broke off, so its later days went unchecked: $it", it) }
    }

    /**
     * Where the day's time stops each tester's learner (#1694), with -PtesterPace=write, by hand: JWJ Returning
     * Student's, who reads both kana at 150 characters a minute, over 21 days, and JWJ Student's, who reads hiragana, as
     * a beginner reads, over 14. Each reads to the day's stop, as the first days' learners do; the table gives the
     * walk's own minutes of study when the stop came against the 20 the day is for. Nothing in it fails, but the walks'
     * checks do.
     */
    /**
     * MODEL ONLY (#2049): -Djstudy.kanaModel=learner:seed[:k[:g]] (neither or hiragana) walks that learner to day
     * [loadDays], to each day's stop, its kana answered by [KanaMemory], and writes a row a day to app/build/kana-model.
     */
    @Test fun `kana model 00`() = model(0)
    @Test fun `kana model 01`() = model(1)
    @Test fun `kana model 02`() = model(2)
    @Test fun `kana model 03`() = model(3)
    @Test fun `kana model 04`() = model(4)
    @Test fun `kana model 05`() = model(5)
    @Test fun `kana model 06`() = model(6)
    @Test fun `kana model 07`() = model(7)
    @Test fun `kana model 08`() = model(8)
    @Test fun `kana model 09`() = model(9)
    @Test fun `kana model 10`() = model(10)
    @Test fun `kana model 11`() = model(11)
    @Test fun `kana model 12`() = model(12)
    @Test fun `kana model 13`() = model(13)
    @Test fun `kana model 14`() = model(14)
    @Test fun `kana model 15`() = model(15)
    @Test fun `kana model 16`() = model(16)
    @Test fun `kana model 17`() = model(17)
    @Test fun `kana model 18`() = model(18)
    @Test fun `kana model 19`() = model(19)
    @Test fun `kana model 20`() = model(20)
    @Test fun `kana model 21`() = model(21)
    @Test fun `kana model 22`() = model(22)
    @Test fun `kana model 23`() = model(23)
    @Test fun `kana model 24`() = model(24)
    @Test fun `kana model 25`() = model(25)
    @Test fun `kana model 26`() = model(26)
    @Test fun `kana model 27`() = model(27)
    @Test fun `kana model 28`() = model(28)
    @Test fun `kana model 29`() = model(29)
    @Test fun `kana model 30`() = model(30)
    @Test fun `kana model 31`() = model(31)
    @Test fun `kana model 32`() = model(32)
    @Test fun `kana model 33`() = model(33)
    @Test fun `kana model 34`() = model(34)
    @Test fun `kana model 35`() = model(35)
    @Test fun `kana model 36`() = model(36)
    @Test fun `kana model 37`() = model(37)
    @Test fun `kana model 38`() = model(38)
    @Test fun `kana model 39`() = model(39)

    private fun model(n: Int) {
        val specs = System.getProperty("jstudy.kanaModel")?.split(";")
        assumeTrue("the kana spacing model runs by hand", specs != null && n < specs.size)
        BundledAssets.assume()
        for (one in listOf(specs!![n])) {
            val spec = one.split(":")
            val (who, seed, option) = spec
            System.setProperty("jstudy.kanaSpacing", option)
            val k = spec.getOrNull(3)?.toDouble() ?: 1.0
            val g = spec.getOrNull(4)?.toDouble() ?: 0.5
            spec.getOrNull(5)?.let { System.setProperty("jstudy.kanaFactor", it) } ?: System.clearProperty("jstudy.kanaFactor")
            spec.getOrNull(6)?.let { System.setProperty("jstudy.kanaFirstClear", it) } ?: System.clearProperty("jstudy.kanaFirstClear")
            val kana = if (who == "hiragana") KanaKnown.HIRAGANA else KanaKnown.NONE
            val pace = if (who == "hiragana") WalkPace.STUDENT else WalkPace.BEGINNER
            val name = one.replace(":", "-")
            forget()
            val setup = Setup(name, kana, missEachSet = true, fadesBy = null, firstDays = loadDays, gauge = true, pace = pace, kanaMemory = KanaMemory(seed.toLong(), k, g))
            val walk = Walk(setup)
            val began = System.nanoTime()
            val broke = runCatching { walk.run() }.exceptionOrNull()
            val dir = File("build/kana-model").apply { mkdirs() }
            val rows = walk.loads.joinToString("\n") { l ->
                listOf(l.day, l.kanaAnswers, l.kanaNew, l.kanaLearning, l.kanaClear, l.kanaWrong, l.kanaSets, l.kanaCredited, l.kanaLapses, l.kanaBack, l.kanaMetAtEnd, l.kanaLearningAtEnd, l.kanaClearAtEnd, l.cardAnswers, l.chapters, l.newWords, "%.1f".format(l.minutes), "%.1f".format(l.appMinutes)).joinToString(",")
            }
            File(dir, "$name.csv").writeText("day,kana,new,learning,clear,wrong,sets,credited,lapses,back,met,learningEnd,clearEnd,cards,chapters,newWords,studyMin,appMin\n$rows\n")
            File(dir, "$name.txt").writeText(walk.out.toString() + "\n" + setup.kanaMemory!!.summary(walk.now) + "\nstill lapsed: ${walk.lapsedAt}\nback after days: ${walk.backAfter}\nbroke: $broke\nseconds: ${(System.nanoTime() - began) / 1e9}\n" + walk.problems.joinToString("\n"))
        }
    }

    @Test
    fun `the day's time at JWJ Returning Student's pace`() =
        testerPace(Setup("returning-student", KanaKnown.BOTH, fadesBy = null, firstDays = 21, gauge = true, pace = WalkPace.RETURNING))

    @Test
    fun `the day's time at JWJ Student's pace`() =
        testerPace(Setup("student", KanaKnown.HIRAGANA, missEachSet = true, fadesBy = null, firstDays = 14, gauge = true, pace = WalkPace.STUDENT))

    private fun testerPace(setup: Setup) {
        assumeTrue("the testers' paces run by hand, with -PtesterPace=write", System.getProperty("jstudy.testerPace") == "write")
        BundledAssets.assume()
        val walk = Walk(setup)
        val broke = runCatching { walk.run() }.exceptionOrNull()
        File(OUT, "${setup.name}.txt").apply { parentFile!!.mkdirs() }.writeText(walk.out.toString())
        val md = StringBuilder("## ${setup.name}: ${setup.pace}\n\n")
        broke?.let { md.append("**The walk broke off after day ${walk.loads.lastOrNull()?.day ?: 0}:** ${it.toString().lines().first()}\n\n") }
        md.append("| day | stop | study min at stop | app min at stop | study min all day | app min all day | card answers | kana answers | chapters | new words |\n|---|---|---|---|---|---|---|---|---|---|\n")
        for (l in walk.loads) {
            fun f(d: Double?) = d?.let { "%.1f".format(it) } ?: ""
            md.append("| ${l.day} | ${l.stop?.name?.lowercase()?.replace('_', ' ') ?: ""} | ${f(l.stopMinutes)} | ${f(l.stopApp)} | ${f(l.minutes)} | ${f(l.appMinutes)} | ${l.cardAnswers} | ${l.kanaAnswers} | ${l.chapters} | ${l.newWords} |\n")
        }
        md.append("\n| day | shown min | one miss rate min | cards | spent min | answers | wrong | s/answer | miss | due | ended |\n|---|---|---|---|---|---|---|---|---|---|---|\n")
        for (x in walk.sittings) md.append("| ${x.day} | %.1f | %.1f | ${x.cards} | %.1f | ${x.answers} | ${x.wrong} | %.2f | %.3f | ${x.due} | ${x.ended} |\n".format(x.shown, x.blended, x.spent, x.cardSeconds, x.misses))
        md.append("\n| day | Home's morning count | reviewed by reading | sitting opened with | words read since | the morning's cards it asked |\n|---|---|---|---|---|---|\n")
        for (m in walk.mornings) md.append("| ${m.day} | ${m.home} | ${m.read} | ${m.asked} | ${m.started} | ${m.asked - m.started} |\n")
        File("build/tester-pace").apply { mkdirs() }.resolve("${setup.name}.md").writeText(md.toString())
        println(md)
        // Home's minutes for a review sitting are the sitting's at this learner's own pace (#1782): each of 20 cards or more
        // that ran to Done comes within 10% of what Home said when it began. One that ends on the wait screen leaves a card
        // Home counted.
        val offTime = walk.sittings.filter { it.cards >= 20 && it.ended.startsWith("done") && abs(it.shown - it.spent) > 0.1 * it.spent }
            .map { "day ${it.day}: Home said %.1f min for a sitting of ${it.cards} cards that took %.1f (#1782)".format(it.shown, it.spent) }
        // Home's morning count is the cards the day's first sitting asks, but for what the reading before it changed (#1800).
        val misses = walk.stopMisses.toList() + walk.lateReads + walk.pastTime + offTime + walk.morningMisses + listOfNotNull(broke?.let { "the walk broke off: $it" })
        assertEquals(emptyList<String>(), misses)
    }

    /**
     * The gauge's series (#1412), as review-load.csv and a table in review-load.md: a day a row. Minutes are at Home's
     * rates before your own answers ([SittingPace.DEFAULT], the times Home's "About N minutes" starts from), counting
     * the answers the walk really gave (a miss's re-asks included) and a minute's pages for each new kana set. There's
     * no rate for reading in the app, so reading is given in characters.
     */
    private fun writeLoad(loads: List<Walk.DayLoad>, broke: Throwable?, seconds: Double) {
        val pace = SittingPace.DEFAULT
        fun min(s: Double) = "%.1f".format(s / 60)
        val head = listOf("day", "due", "carried in", "card answers", "card wrong", "carried out", "card min", "kana answers", "kana min", "review min", "app min", "study min", "first chapter at", "stop", "stop at", "new words", "chapters", "characters")
        val rows = loads.map { l ->
            val cards = l.cardAnswers * pace.cardSeconds
            val kana = l.kanaAnswers * pace.kanaSeconds + l.kanaSets * SittingPace.SET_PAGES_SECONDS
            listOf("${l.day}", "${l.due}", "${l.carriedIn}", "${l.cardAnswers}", "${l.cardWrong}", "${l.carriedOut}", min(cards), "${l.kanaAnswers}", min(kana), min(cards + kana), "%.1f".format(l.appMinutes), "%.1f".format(l.minutes), l.firstReadAt?.let { "%.1f".format(it) + if (l.pile) " (pile)" else "" } ?: "", l.stop?.name?.lowercase()?.replace('_', ' ') ?: "", l.stopMinutes?.let { "%.1f".format(it) } ?: "", "${l.newWords}", "${l.chapters}", "${l.characters}")
        }
        val dir = File(LOAD_OUT).apply { mkdirs() }
        File(dir, "review-load.csv").writeText((listOf(head) + rows).joinToString("") { it.joinToString(",").replace(" ", "_") + "\n" })
        val md = buildString {
            append("# Review load over a from-zero learner's first ${loads.size} days (#1412)\n\n")
            append("One learner (Neither kana, no level) reading to each day's stop, every fifth card Wrong and one miss in each new kana set. ")
            append("\"due\" is Home's count before the day's first sitting; \"carried in\" the word cards due before that day began, left by the days before, and \"carried out\" those due before the next began, left at the day's end, as a sitting ends at the day's time (#1412); answers count re-asks; minutes are at Home's default rates ")
            append("(%.1f s a card answer, %.1f s a kana question, %.0f s a new kana set's pages); \"app min\" is the whole day as the app counts it, its answers and pages as timed and capped (#1694), ".format(pace.cardSeconds, pace.kanaSeconds, SittingPace.SET_PAGES_SECONDS))
            append("which once something's read stops the day at %d minutes (#1655); \"study min\" is the walk's own time studying (a beginner's reading, 1.2 s a character and 10 s a page, a minute a lesson, 10 s a card and 4 s a kana); \"first chapter at\" is the app's minutes when the day's first chapter opened, \"(pile)\" on a day whose reviews due would take half of it, when it must be by %.0f (#1412); \"stop\" says which stop came first and \"stop at\" the walk's study minutes then. The walk took %.0f s.\n\n".format(StudySettings().dayMinutes, FIRST_READ_BY, seconds))
            broke?.let { append("**The walk broke off after day ${loads.lastOrNull()?.day ?: 0}:** ${it.toString().lines().first()}\n\n") }
            append("| ${head.joinToString(" | ")} |\n|${head.joinToString("") { "---|" }}\n")
            for (r in rows) append("| ${r.joinToString(" | ")} |\n")
        }
        File(dir, "review-load.md").writeText(md)
        println(md)
    }

    private fun firstDays(setup: Setup) {
        assumeTrue("the first days' walk runs nightly, with -PfirstDays=check", System.getProperty("jstudy.firstDays") == "check")
        walk(setup)
    }

    private fun walk(setup: Setup): Walk {
        BundledAssets.assume()
        val walk = Walk(setup)
        walk.run()
        val filed = KNOWN + setup.known
        val known = walk.problems.filter { p -> filed.keys.any { it in p } }
        val problems = (walk.problems - known.toSet()).toList()
        known.forEach { println("${setup.name}: known failure (${filed.entries.first { e -> e.key in it }.value}): $it") }
        File(OUT, "${setup.name}.txt").apply { parentFile!!.mkdirs() }.writeText(walk.out.toString())
        // The checks first: they say what's wrong, where the transcript only says what changed.
        assertEquals("${setup.name}: ${problems.size} problem(s)\n" + problems.joinToString("\n"), emptyList<String>(), problems)
        if (setup.endPages) {
            val misses = endPageMisses(walk)
            assertEquals("${misses.size} end page(s) without their main button on the first screen\n" + misses.joinToString("\n"), emptyList<String>(), misses)
        }
        if (setup.firstDays == null) compare(setup.name, walk.out.toString())
        return walk
    }

    /**
     * Every prologue and foundation chapter's end page the walk met (kana prologue through New Housemate, or through
     * Kenta's Village with -PendPages=all), as the from-zero learner first saw it (#1495), drawn at text size 1.0 and
     * 2.0 and held to [EndPageGuard]'s rule. Each miss is a line naming the chapter, the text size and how far below
     * the fold its main button sits; [KNOWN_END] keeps filed ones from failing until they're fixed. A miss's screen is
     * saved to app/build/end-pages.
     *
     * The walk's learner never reaches the day's new-word limit (three chapters a day stay under it), so a few of the
     * pages are drawn again with the limit reached, as the soft stop: the reason line, "Good for today", then Next
     * outlined (#1487, #1503). They're held to the same rule, must really show "Good for today" as their main button,
     * and finding none to draw is a miss.
     */
    private fun endPageMisses(walk: Walk): List<String> {
        if (walk.endsLeft.isNotEmpty()) return listOf("the walk didn't reach ${walk.endsLeft.joinToString()} by day $END_DAYS")
        val guard = EndPageGuard(compose, walk.viewModel)
        val misses = mutableListOf<String>()
        val stops = softStops(walk.ends)
        if (stops.isEmpty()) misses += "no end page could be drawn as the day's soft stop (#1503)"
        val pages = walk.ends.map { (name, end) -> EndPage(name, end) } + stops
        for (size in listOf(1f, 2f)) {
            for ((name, end, stop) in pages) {
                val miss = guard.miss(end, size, stop) ?: continue
                val id = end.reading.story.pathId
                val key = if (stop) "$id@$size@stop" else "$id@$size"
                val what = "$name ($id)${if (stop) " at the day's new-word limit" else ""} at text size $size: $miss"
                val issue = KNOWN_END[key]
                if (issue != null) {
                    println("known end page miss ($issue): $what")
                    continue
                }
                misses += what
                // The first few only: each takes a second or two.
                if (misses.size <= END_SHOT_COUNT) guard.save("${id.replace('/', '_')}-$size${if (stop) "-stop" else ""}")
            }
        }
        println("drew ${walk.ends.size} end pages, and ${stops.size} again as the soft stop, at 2 text sizes, up to ${walk.ends.lastOrNull()?.first}")
        return misses
    }

    /** An end page to draw, named for its chapter; [stop] when it's drawn as the day's soft stop. */
    private data class EndPage(val name: String, val screen: Screen.StoryReader, val stop: Boolean = false)

    /**
     * A few of [ends] as they'd be with today's new words in: of those whose Next adds words, the ones listing the
     * least and the most, so the stop is drawn on a page it pushes down and on one already long. One review waits, as
     * it would: each is drawn with it leading, as it does with the day's time left (#1852), and again with the day's
     * time used, under Good for today.
     */
    private fun softStops(ends: List<Pair<String, Screen.StoryReader>>): List<EndPage> {
        val could = ends.filter { (_, end) -> end.pace != null && end.next?.let { it.newWords > 0 && it.warmUpsDone == null } == true }
            .sortedBy { (_, end) -> end.impact!!.run { seen.size + known.size + mastered.size + lookedUp.size } }
        return (could.take(STOP_PAGES) + could.takeLast(STOP_PAGES)).distinct().flatMap { (name, end) ->
            val pace = end.pace!!
            // Their time too: the page's own was for the reviews then due, which since #1412 can be many.
            val due = pace.copy(newToday = pace.limit, reviewsDue = 1, dueMinutes = null, readToday = true)
            listOf(
                // With a review due and the day's time left, it leads, and Next is outlined under it (#1852).
                EndPage("$name, a review due", end.copy(pace = due, reviewMinutes = 1)),
                // The day's time used too: Good for today, with Next and Keep reviewing under it.
                EndPage(name, end.copy(pace = due.copy(minutesToday = maxOf(pace.dayMinutes, 1).toDouble(), dayMinutes = maxOf(pace.dayMinutes, 1))), stop = true),
            )
        }
    }

    /** The transcript against its golden copy, or written over it with -PintroPath=update. */
    private fun compare(name: String, actual: String) {
        val golden = File(GOLDEN, "$name.txt")
        val mode = System.getProperty("jstudy.introPath")
        if (mode != "check" && mode != "update") return
        if (mode == "update") {
            golden.parentFile!!.mkdirs()
            golden.writeText(actual)
            return
        }
        val expected = if (golden.exists()) golden.readText() else ""
        if (expected == actual) return
        fail(
            "The intro path for $name changed: ${golden.path} no longer matches (this run's is app/build/intro-path/$name.txt).\n" +
                "If the change is meant, rewrite it with -PintroPath=update and commit the diff.\n" + diff(expected, actual),
        )
    }

    /** The first lines that differ, with a little context. */
    private fun diff(expected: String, actual: String): String {
        val a = expected.lines()
        val b = actual.lines()
        var i = 0
        while (i < a.size && i < b.size && a[i] == b[i]) i++
        var j = 0
        while (j < a.size - i && j < b.size - i && a[a.size - 1 - j] == b[b.size - 1 - j]) j++
        val from = (i - 3).coerceAtLeast(0)
        return buildString {
            for (k in from until i) append("  ${a[k]}\n")
            for (k in i until (a.size - j).coerceAtMost(i + 40)) append("- ${a[k]}\n")
            for (k in i until (b.size - j).coerceAtMost(i + 40)) append("+ ${b[k]}\n")
        }
    }

    private inner class Walk(private val setup: Setup) {
        val out = StringBuilder()
        val problems = LinkedHashSet<String>()
        /**
         * Where the day's stop came before any chapter was read that day (#1655), or once shown didn't hold on a later
         * finish page or Home (#1620): [problems] too.
         */
        val stopMisses = LinkedHashSet<String>()
        /**
         * Days that opened with a pile of reviews ([Pace.pile]) whose first chapter started past [FIRST_READ_BY] minutes of
         * the day, or never (#1412): Home runs no word reviews ahead of the day's first chapter. [problems] too.
         */
        val lateReads = LinkedHashSet<String>()
        /**
         * Review sittings that ran more than a card past the day's time ([Pace.sittingEnds], #1412): the walk never
         * chooses Keep reviewing, so each must end at it. [problems] too.
         */
        val pastTime = LinkedHashSet<String>()
        /** Days whose first card sitting asked other cards than Home's morning count, the reading's own changes apart (#1800). */
        val morningMisses = LinkedHashSet<String>()
        /**
         * Each day's first card sitting against Home's morning count (#1800): what Home counted at its first look, the
         * cards the reading before the sitting counted as reviewed, the words it started, and the sitting's own count
         * of its cards as it opened.
         */
        val mornings = mutableListOf<MorningCount>()
        // Home's count at the day's first look, when, and the word cards due today then, until the day's first card
        // sitting is checked against it.
        private var morningCards: Int? = null
        private var morningAt = 0L
        private var morningDue = emptySet<Long>()
        // Whether today opened with a pile ([Pace.pile]), from Home's first look.
        private var pileToday = false
        // The finish pages at the stop, drawn to read their buttons ([EndPageGuard.buttons]); the first days' walks only.
        private val drawn by lazy { EndPageGuard(compose, vm) }

        private lateinit var vm: AppViewModel
        private lateinit var repo: Repository
        private var t = START
        // The walk's time spent studying today (reading, lessons, answers and new kana sets' pages), against which the
        // app's own count is compared (#1694): the walk's clock also moves between sittings, which isn't study.
        private var active = 0L
        private val pace get() = setup.pace
        private var day = 1
        private var where = "setup"
        private var chaptersToday = 0
        private var reviewAnswers = 0
        /** A just-met word's misses at its first step so far, by card ([WalkPace.metWrong]). */
        private val metMisses = HashMap<Long, Int>()
        private var undoneAtWait = false
        // The day a story first hid a word's reading (#1415).
        private var firstFade: Int? = null
        // The day each of setup.kanaBy's names and words was first read in a story with no romaji over it (#1374).
        private val bareOn = HashMap<String, Int>()
        // The last day each was in a story, so a check that saw none of it from its day says so.
        private val lastIn = HashMap<String, Int>()
        // Chapters read for the first time with a point that uses 時 or 中, since its lesson: our own count for #1240.
        private val pointReads = HashMap<String, Int>()

        // The first days' walk ([Setup.firstDays]): where today's soft stop first showed, whether Home and a finish page
        // each showed it, what's been read past it, the last chapter read, and the day katakana began.
        private var stopSince: String? = null
        // Why today's stop first showed ([StopReason], #1655): the first days' transcripts and the review-load gauge say it.
        private var stopWhy: StopReason? = null
        private var homeStop = false
        private var endStop = false
        // Whether today's stop is the warm-ups' (kana), not the new words' or reviews': only then may a finish page
        // whose Next adds no new words go without it, as Pace holds only a stop with words or reviews behind it (#1620).
        private var warmUpStop = false
        // The reason the last finish page gave for the words' or reviews' stop: Home, opened next, must give the same one
        // (#1649). How many times they were compared, so the check can't pass by never running.
        private var endReason: StopReason? = null
        private var reasonsCompared = 0
        /** Days whose time ran out with a chapter read, on which Home and the Read tab were checked to read as done (#1802). */
        var daysDone = 0
        private var doneChecked = false
        private var readOn = 0
        private var tookMore = false
        private var lastRead = "nothing"
        private var morning = false
        private var katakanaOn: Int? = null
        // Day 0 for a learner who read hiragana at setup: plain hiragana and っ are met before day 1.
        private var plainDoneOn: Int? = if (setup.kana.covers(Script.HIRAGANA)) 0 else null
        private val perDay get() = if (setup.firstDays != null) Int.MAX_VALUE else PER_DAY
        // An N5 entrant reads 40 or so chapters of a word or two before the day's stop, each a step or two.
        private val steps get() = if (setup.firstDays != null) FIRST_DAYS_STEPS else STEPS
        // Easy reads taken from under Good for today: a learner who stops reads a couple, not every library story with
        // nothing new an N5 entrant has open. A stop by today's reviews alone, whose chapter is read, isn't counted.
        private var stopReads = 0

        // Past the transcript's stories, the walk goes on for the end pages alone ([Setup.endPages]).
        private var quiet = false

        /** Each prologue and foundation chapter's end page as first read, with the chapter's name ([Setup.endPages]). */
        val ends = mutableListOf<Pair<String, Screen.StoryReader>>()

        /** The stories whose end pages are wanted but weren't read when the walk stopped, for [Setup.endPages]. */
        var endsLeft = emptyList<String>()
            private set

        val viewModel: AppViewModel get() = vm

        /** One day's review load, for the gauge ([Setup.gauge], #1412). */
        inner class DayLoad(val day: Int) {
            /** Word cards due at the day's first look at Home, as its count says. */
            var due = 0
            /** Word cards due before the day began, and before the next began at its end: what each day leaves (#1412). */
            var carriedIn = 0
            var carriedOut = 0
            var cardAnswers = 0
            var cardWrong = 0
            var kanaAnswers = 0
            /** New kana sets, each with its pages. */
            var kanaSets = 0
            var newWords = 0
            var chapters = 0
            var characters = 0
            // MODEL ONLY (#2049): kana answers by what the kana was when asked, misses, read credits and lapses.
            var kanaNew = 0
            var kanaLearning = 0
            var kanaClear = 0
            var kanaWrong = 0
            var kanaCredited = 0
            var kanaLapses = 0
            var kanaBack = 0
            var kanaClearAtEnd = 0
            var kanaLearningAtEnd = 0
            var kanaMetAtEnd = 0
            /** Why the day's stop came ([stopWhy]), and the minutes today's practice took as the app counts them (#1655). */
            var stop: StopReason? = null
            var appMinutes = 0.0
            /** The walk's own minutes of study at the end of the day, and the app's and the walk's when the stop came (#1694). */
            var minutes = 0.0
            var stopApp: Double? = null
            var stopMinutes: Double? = null
            /** The app's minutes today when the day's first chapter opened, and whether the day opened with a [Pace.pile] (#1412). */
            var firstReadAt: Double? = null
            var pile = false
        }

        /** The gauge's days, one each ([Setup.gauge]). */
        val loads = mutableListOf<DayLoad>()

        /** Each review sitting: Home's minutes for it when it started, the walk's minutes in it, answers, and how it ended. */
        val sittings = mutableListOf<WalkSitting>()
        private var load: DayLoad? = null
        private var firstLook = false

        private fun line(s: String) {
            if (!quiet) out.append(s).append('\n')
        }

        private fun problem(s: String) {
            if (!quiet) problems += "$where: $s"
        }

        fun run() {
            install()
            setUp()
            while (setup.firstDays?.let { day <= it } ?: (day <= DAYS && !pathRead())) {
                chaptersToday = 0
                doneChecked = false
                stopSince = null
                stopWhy = null
                homeStop = false
                endStop = false
                warmUpStop = false
                readOn = 0
                stopReads = 0
                tookMore = false
                pileToday = false
                morningCards = null
                active = 0L
                if (setup.gauge) load = DayLoad(day).also { loads += it }
                firstLook = true
                line("Day $day")
                for (hour in listOf(9, 19)) visit(hour)
                endOfDay()
                day++
            }
            if (setup.firstDays != null) return firstWeekDone()
            val arrival = finishedOn["arrival"]
            line("")
            line(firstFade?.let { "First reading hidden in a story on day $it" } ?: "No reading hidden in a story in ${day - 1} days")
            setup.fadesBy?.let { by -> if ((firstFade ?: Int.MAX_VALUE) > by) problems += "no story hid a word's reading by day $by (#1415)" }
            if (setup.kanaBy.isNotEmpty()) line("Read as kana: " + setup.kanaBy.keys.joinToString { "$it " + (bareOn[it]?.let { d -> "day $d" } ?: "never") })
            for ((word, by) in setup.kanaBy) if ((lastIn[word] ?: 0) < by) problems += "no story used $word from day $by on, when it reads as kana (#1413): bring it back where a scene would say it, or remove it from KANA_BY with a reason"
            line(if (arrival != null) "Arrival read by day $arrival" else "Arrival not read in $DAYS days")
            for (id in setup.stories.drop(1)) line(finishedOn[id]?.let { "$id read by day $it" } ?: "$id not read in $DAYS days")
            if (!setup.endPages) return
            // With -PendPages=all, on to the foundation's end for its end pages, writing and checking nothing else: the
            // transcript and its checks stop where they did, so a story edit past them changes no golden copy. Without
            // it, the stories above are all that's wanted, and they're read already.
            val all = System.getProperty("jstudy.endPages") == "all"
            quiet = true
            while (day <= END_DAYS) {
                endsLeft = repo.storyPath().filter {
                    it.series.kind in END_KINDS && (all || it.series.kind == StoryKind.PROLOGUE || it.series.id in setup.stories) &&
                        !it.chapters.all { c -> c.read || c.atLevel }
                }.map { it.series.id }
                if (endsLeft.isEmpty()) break
                chaptersToday = 0
                for (hour in listOf(9, 19)) visit(hour)
                day++
            }
        }

        // The day each story walked was read to its end, or at your level.
        private val finishedOn = HashMap<String, Int>()

        private fun pathRead(): Boolean {
            val path = repo.storyPath()
            for (id in setup.stories) {
                val s = path.firstOrNull { it.series.id == id } ?: continue
                if (id !in finishedOn && s.chapters.all { it.read || it.atLevel }) finishedOn[id] = day - 1
            }
            return setup.stories.all { it in finishedOn }
        }

        private fun install() {
            val app = bundledApp(viewModels, Random(1267))
            repo = app.first
            vm = app.second
            vm.clock = { t }
        }

        /** Through setup's pages as a learner taps them: their kana, their level when asked, nothing else changed. */
        private fun setUp() {
            // Which levels open the library is worked out behind the first pages; it decides whether genres are asked.
            var s = await<Screen.Setup>("setup") { it.genres.isNotEmpty() }
            val seen = mutableListOf<String>()
            while (true) {
                seen += s.page.name.lowercase()
                when (s.page) {
                    SetupPage.KANA -> vm.editSetup { it.copy(kana = setup.kana) }
                    SetupPage.LEVEL -> vm.editSetup { it.copy(readLevel = setup.level) }
                    else -> {}
                }
                // The answers decide which page is last, where the reminder is and Start ends setup (#1862).
                s = vm.screen.value as Screen.Setup
                if (s.page == s.pages.last()) break
                val page = s.page
                vm.setupNext()
                s = await("setup after $page") { it.page != page }
            }
            vm.finishSetup()
            // Start goes straight into Warm-up 1 for a learner new to kana (#1862); the walk takes it from Home, as Back does.
            val opened = await<Screen>("after setup") { it !is Screen.Setup && it !is Screen.Loading }
            val into = (opened as? Screen.Kana)?.let { " → Warm-up 1" } ?: ""
            line("Setup (${setup.name}): ${seen.joinToString(" → ")}$into")
        }

        private fun visit(hour: Int) {
            t = START + (day - 1) * DAY + hour * HOUR
            where = "day $day %02d:00".format(hour)
            line("  %02d:00".format(hour))
            var orReviewed = false
            morning = hour == 9
            repeat(steps) {
                val d = home()
                val kana = kanaLeading(d.next, d.kana, d.warmUpsDone != null, d.warmUpRow > 0)
                if (kana == null) checkDayDone(d)
                if (setup.firstDays != null) firstDaysHome(d, kana)
                if (d.warmUpsDone != null && kana == null) {
                    if (readOn >= setup.readsOn) return
                    // "One more warm-up", past the day's stop.
                    readOn++
                    read(d.warmUpsDone!!.next)
                    return@repeat
                }
                if (kana != null) {
                    val card = kanaCard(kana, Suggest.kanaFirst(d.next, d.daysAway, d.pace), d.sittingPace, d.cardsDue, d.warmUpsDone)
                    kanaThen(card.cards > 0, kana, d.sittingPace) { vm.startKana(thenCards = card.cards > 0) }
                    return@repeat
                }
                when (val next = d.next) {
                    is NextUp.Read -> when {
                        // Past the day's stop Home has lost it (checked in firstDaysHome): a learner who stops there
                        // reads nothing more with new words, and one who reads on counts it as reading on.
                        stopSince != null && next.kind != ReadKind.NOTHING_NEW -> if (readOn < setup.readsOn) {
                            readOn++
                            read(next.chapter.item)
                        } else return
                        chaptersToday < perDay -> read(next.chapter.item)
                        // The day's reading done, the "or" line's reviews; past the day's time they're Keep reviewing,
                        // which the walk never chooses (#1412).
                        next.orReview > 0 && !orReviewed && !d.pace.sittingEnds -> {
                            orReviewed = true
                            reviews("from the \"or\" line") { vm.startReview() }
                        }
                        else -> return
                    }
                    is NextUp.Review -> if (d.pace.sittingEnds) return else reviews("") { vm.startReview() }
                    // The day's stop (#1528): the easy read under the card, as Home's card was before.
                    is NextUp.Done -> when {
                        stopRead(next, d.pace)?.takeIf { it == next.tomorrow.item || setup.firstDays == null || stopReads < STOP_READS } != null && chaptersToday < perDay -> {
                            val e = stopRead(next, d.pace)!!
                            if (e != next.tomorrow.item) stopReads++
                            // Home's "or read … now" opens tomorrow's chapter without the sheet, as the card gave the stop's reason (#1626).
                            read(e, anyway = e == next.tomorrow.item)
                        }
                        // Past the stop, as the finish page's outlined Next or Home's tomorrow chapter would open it.
                        readOn < setup.readsOn -> {
                            readOn++
                            read(next.tomorrow.item, anyway = true)
                        }
                        else -> return
                    }
                    else -> return
                }
            }
            problem("still going after $steps steps")
        }

        private fun endOfDay() {
            val kana = repo.kanaState()
            load?.let { l ->
                l.kanaClearAtEnd = kana.toLearn.count { kana.stage(it) == KanaStage.CLEAR }
                l.kanaLearningAtEnd = kana.toLearn.count { kana.stage(it) == KanaStage.LEARNING }
                l.kanaMetAtEnd = kana.toLearn.count { kana.stage(it) != KanaStage.NEW }
                for ((k, d) in lapsedAt.toMap()) if (kana.stage(k) == KanaStage.CLEAR) {
                    l.kanaBack++
                    backAfter += day - d
                    lapsedAt.remove(k)
                }
            }
            val learning = kana.toLearn.count { kana.stage(it) == KanaStage.LEARNING }
            val clear = kana.toLearn.count { kana.stage(it) == KanaStage.CLEAR }
            val words = repo.wordStatuses().values.count { it.state != CardState.NEW }
            line("  End of day $day: " + listOfNotNull("kana $learning learning, $clear clear".takeIf { kana.toLearn.isNotEmpty() }, "$words words started").joinToString("; "))
            if (setup.firstDays != null) {
                if (pileToday && chaptersToday == 0) lateRead("the day opened with a pile of reviews, and no chapter was read (#1412)")
                val pace = repo.pace(t)
                line("  Stop: ${stopWhy?.name?.lowercase() ?: "none"}; %.1f minutes of practice today".format(pace.minutesToday))
                load?.let {
                    it.stop = stopWhy
                    it.carriedOut = repo.dueBefore(repo.endOfToday(t))
                    it.appMinutes = pace.minutesToday
                    it.minutes = active / 60_000.0
                }
                firstDayChecks(kana)
            }
        }

        /**
         * What this learner reads from Good for today without counting it as reading past the stop: the easy read, or
         * at a stop by today's reviews alone (#1611) the chapter itself. Tomorrow's chapter offered at the new-word
         * stop (#1639) is reading on.
         */
        private fun stopRead(done: NextUp.Done<ChapterEntry>, pace: Pace): ChapterEntry? {
            val tomorrow = done.tomorrow
            // A first days' learner stops at the day's time as at any stop (#1412): its reviews left keep for tomorrow, and
            // reading on past it, with new words, would leave more each day. The transcripts' learners read their three.
            if (pace.reviewsTookDay && !pace.today(tomorrow.newWords).passes && setup.firstDays == null) return tomorrow.item
            return done.orRead.takeUnless { it.item == tomorrow.item && it.newWords > 0 }?.item
        }

        // ------------------------------------------------------------ the first days (#1597)

        /**
         * The day's soft stop on Home: the warm-ups' "Good for today", or the new words' (#1529) or today's reviews'
         * (#1611), reviews first or not.
         */
        private fun homeShowsStop(d: Dashboard): Boolean =
            d.warmUpsDone != null || d.next is NextUp.Done ||
                (d.next as? NextUp.Review)?.let { it.nextWouldPass || !it.backlog && (d.pace.reviewsTookDay || d.pace.today(0).stopped) } == true

        /**
         * Home in the first days: no stop of any kind before a chapter has been read that day, however long its kana and
         * reviews took, as Jiwa Jiwa is reading-first (#1655); a finish page has always had one read. Once the day's stop
         * has shown, anywhere, Home keeps it for the rest of the day, through the evening's kana and whatever's read past
         * it (#1597). Each morning from day 2, the card that leads says about
         * how long it takes (#1547).
         */
        private fun firstDaysHome(d: Dashboard, kana: KanaCounts?) {
            // Opened next after a finish page at the words' or reviews' stop, Home names the same reason (#1649).
            val end = endReason
            endReason = null
            val shown = homeReason(d).takeIf { kana == null && homeShowsStop(d) }
            if (end != null && shown != null) {
                reasonsCompared++
                if (shown != end) missStop("Home gives the day's stop as ${shown.name.lowercase()}, the finish page of $lastRead as ${end.name.lowercase()}: ${describe(d)}")
            }
            if (homeShowsStop(d)) {
                // The walk's own count of chapters finished today, warm-ups too, not the app's record of them.
                if (chaptersToday == 0) missStop("Home shows the day's stop before any chapter is read today: ${describe(d)}")
                homeStop = true
                if (d.warmUpsDone != null) warmUpStop = true
                if (stopSince == null) {
                    stopSince = "Home, after $lastRead"
                    val next = d.next
                    stopWhy = when {
                        d.warmUpsDone != null -> StopReason.WARM_UPS
                        next is NextUp.Done -> d.pace.today(next.tomorrow.newWords).reason
                        next is NextUp.Review -> if (!next.nextWouldPass && d.pace.reviewsTookDay) StopReason.REVIEWS else StopReason.NEW_WORDS
                        else -> null
                    }
                    stopAt(d.pace.minutesToday)
                }
            } else if (stopSince != null && !(warmUpStop && nothingToStop(d.next))) {
                // After the words' or reviews' stop, Home keeps Good for today with a 0-word chapter as its "or" line
                // (#1620); leading with that chapter is what the hold fixed.
                missStop("the day's stop is gone from Home, after $lastRead (shown since $stopSince): ${describe(d)}")
            }
            if (!morning) return
            morning = false
            if (day == 1) return
            val next = d.next
            val sub = when {
                kana != null -> kanaCard(kana, Suggest.kanaFirst(next, d.daysAway, d.pace), d.sittingPace, d.cardsDue, d.warmUpsDone).sub
                next is NextUp.Review -> reviewCardLine(next, d.pace, d.sittingPace, d.cardsDue)
                next is NextUp.Read -> d.kana?.takeIf { checksThenWarmUp(next.chapter.item, it, d.warmUpRow > 0) != null }?.let { checksThenWarmUpLine(it, d.warmUpRow, d.sittingPace) }
                    // A chapter leads with the reviews on its "or" line, which gives their time too (#1659).
                    ?: next.orRead.let { if (it == null) orReviewLine(next.orReview, d.sittingPace, d.cardsDue, d.pace) else null }
                else -> null
            }
            // Only with something to practise: a reader with no kana to learn and nothing due has no time to give.
            if (kana == null && d.cardsDue.words == 0) return
            // A chapter whose "or" line names another story's chapter offers no reviews on Home, so has no time to give for them.
            if (kana == null && next is NextUp.Read && next.orRead != null) return
            if (sub == null || !MINUTES.containsMatchIn(sub)) problem("Home's first card this morning gives no time for its reviews: ${describe(d)}")
        }

        /**
         * Once the day's time is used with a chapter read ([Pace.sittingEnds], #1802), Home and the Read tab read as done,
         * once a day: Home's Good for today says the cards left keep for tomorrow, with keeping on reviewing the quieter
         * "or" choice while any are due, and the Read tab's meter says what the day gave, with no "of about 20" (#1753).
         * A chapter with no new words still leads, as the day's time stops only one with new words (#1611). The Read
         * tab's stop is the one it's built from ([Repository.endNext]), so the walk changes nothing by looking.
         */
        private fun checkDayDone(d: Dashboard) {
            if (doneChecked || !d.pace.sittingEnds) return
            val next = d.next
            if (next is NextUp.Read && next.chapter.newWords == 0) return
            if (next !is NextUp.Done) {
                // With nothing to read, the reviews are all Home has; they're offered as keeping on.
                if (next is NextUp.Review && next.orRead == null) return
                problem("the day's time is used, but Home's card isn't Good for today: ${describe(d)}")
                return
            }
            doneChecked = true
            daysDone++
            val sub = doneSub(next, d.pace, null)
            if (d.pace.reviewsLeft > 0 && "keep for tomorrow" !in sub && "keeps for tomorrow" !in sub) problem("the day's time is used with ${d.pace.reviewsLeft} cards left, but Good for today doesn't say they keep for tomorrow: $sub")
            if (d.pace.reviewsDue > 0 && doneLineUnder(next, d.pace)?.contains("or keep reviewing") != true) problem("the day's time is used with ${d.pace.reviewsDue} due, but Good for today has no \"or keep reviewing\": ${describe(d)}")
            val stop = repo.endNext(t).stop?.takeIf { it.stopped }
            val meter = d.pace.todayLine
            if (stop?.dayDone != true || "of about" in meter) problem("the day's time is used, but the Read tab's meter says \"$meter\" (#1753)")
        }

        /** The reason Home's card gives for the words' or reviews' stop, in the line it draws under the card, if any (#1649). */
        private fun homeReason(d: Dashboard): StopReason? = when (val next = d.next) {
            is NextUp.Done -> saidReason(doneSub(next, d.pace, null))
            is NextUp.Review -> if (next.backlog) null else saidReason(reviewsLine(d.pace, next.nextWouldPass, next.reason))
            else -> null
        }

        /** Which reason a line gives: the day's time ("A full day's study", #1655, #1680) or new words. */
        private fun saidReason(line: String): StopReason? = when {
            "full day's study" in line.lowercase() -> StopReason.REVIEWS
            "new word" in line -> StopReason.NEW_WORDS
            else -> null
        }

        /** Home offering a chapter that adds no new words: after the warm-ups' stop the words' stop rightly isn't there (#1529). */
        private fun nothingToStop(next: NextUp<ChapterEntry>): Boolean =
            next is NextUp.Read && !next.chapter.item.warmUp && next.chapter.newWords == 0

        /** A finish page in the first days: the day's stop holds there too once it's shown, as StoryEnd draws it. */
        private fun firstDaysEnd(id: String) {
            settle()
            val end = vm.screen.value as? Screen.StoryReader ?: return
            if (end.impact == null) return
            val next = end.next
            val go = next ?: end.rest
            val words = next?.takeIf { it.warmUpsDone == null }?.newWords ?: 0
            val shows = go?.warmUpsDone != null || end.pace?.today(words)?.stopped == true
            if (shows) {
                // The reason the page gives in words, for Home to match when it's opened next (#1649).
                endReason = end.pace?.today(words)?.line?.takeIf { go?.warmUpsDone == null }?.let(::saidReason)
                endStop = true
                if (go?.warmUpsDone != null) warmUpStop = true
                if (stopSince == null) {
                    stopSince = "the finish page of $id"
                    stopWhy = if (go?.warmUpsDone != null) StopReason.WARM_UPS else end.pace?.today(words)?.reason
                    stopAt(end.pace?.minutesToday)
                }
                // As drawn: "Good for today" (or reviews, past the nudge) is the main button, and at the words' or
                // reviews' stop Next is still there under it, never taken away (#1487, #1620): outlined, or a quiet link
                // under the easy read's button, or that button itself when Next is the easy read (#1634). The warm-ups'
                // stop offers one more as a quiet link instead (#1147). Once the day's time is used there's no easy read,
                // as the page draws it ([DayStop.easyRead], #1882): Next keeps its own label.
                if (!quiet && go != null) {
                    val reviewsLead = end.pace?.today(words, warmUps = go.warmUpsDone != null)?.lead == StopLead.REVIEWS
                    val easy = endDay(end)?.easyRead == true
                    val label = go.easyRead?.takeIf { easy && !reviewsLead && it.storyId == go.storyId }?.label ?: go.label
                    val (main, nextUnder) = drawn.buttons(end, label)
                    if (main != GOOD_FOR_TODAY && !main.startsWith("Review")) missStop("the finish page of $id at the day's stop leads with \"$main\", not $GOOD_FOR_TODAY")
                    if (go.warmUpsDone == null && !nextUnder) missStop("the finish page of $id at the day's stop has no \"$label\" under $GOOD_FOR_TODAY")
                }
            } else if (stopSince != null && !(warmUpStop && go != null && go.warmUpsDone == null && go.newWords == 0 && end.chapter?.warmUp != true)) {
                // After the warm-ups' stop, Next adding no new words has nothing to stop for (#1529); after the words'
                // or reviews' stop it holds whatever Next adds (#1620).
                missStop("the day's stop is gone from the finish page of $id (shown since $stopSince): Next is ${go?.label}")
            }
        }

        /**
         * A sitting ended at the day's time (#1412), its own finish page: the stop shows there as on a chapter's, Home
         * opened next gives the same reason (#1649), and it holds from then on (#1620).
         */
        private fun sittingEnd(s: Screen.DayEnd) {
            endStop = true
            endReason = saidReason(s.line)
            if (stopSince == null) {
                stopSince = "a review sitting's end, after $lastRead"
                stopWhy = endReason
                stopAt(repo.pace(t).minutesToday)
            }
        }

        /** The day's stop came: the app's minutes ([app]) and the walk's own, for the gauge and the testers' paces (#1694). */
        private fun stopAt(app: Double?) {
            load?.stopApp = app
            load?.stopMinutes = active / 60_000.0
        }

        private fun missStop(s: String) {
            problem(s)
            if (!quiet) stopMisses += "$where: $s"
        }

        /**
         * At the end of each first day: the stop showed on Home and on a finish page; the new kana brought in are within
         * the day's allowance ([KanaRules.allowance]), or for a learner who reads on, within [KanaRules.OFFER_CEILING]
         * times it; katakana starts only once plain hiragana and っ are all met, on the next day bringing new kana
         * ([KanaState.scriptOn], #1279), and for a daily learner who stops at the stop, on day [KATAKANA_DAY].
         */
        private fun firstDayChecks(kana: KanaState) {
            where = "end of day $day"
            if (!homeStop) problem("Home never showed the day's stop")
            // A review sitting that ends at the day's time is a finish page of its own (#1412).
            if (!endStop) problem("no finish page or sitting's end showed the day's stop")
            if (setup.kana == KanaKnown.BOTH) {
                line("  New kana today: none to learn, reading both")
                // Reading both kana, there's none to learn: the allowance and the katakana day don't apply, and any
                // kana practised at all is a problem.
                if (kana.progress.isNotEmpty()) problem("kana practised (${kana.progress.keys.joinToString(" ")}) by a learner who reads both")
                return
            }
            val today = repo.clock().dayOf(t)
            val brought = kana.metSince(today)
            val allowance = kana.allowance(today)
            val most = if (setup.readsOn > 0 || setup.moreKana) allowance * KanaRules.OFFER_CEILING else allowance
            line("  New kana today: ${brought.size} (allowance $allowance, at most $most)" + if (brought.isEmpty()) "" else ": ${brought.joinToString(" ")}")
            if (brought.size > most) problem("${brought.size} new kana today, over $most (allowance $allowance)")
            val katakana = brought.filter { KanaCourse.unit(it)?.script == Script.KATAKANA }
            if (katakana.isNotEmpty() && katakanaOn == null) {
                katakanaOn = day
                if (plainDoneOn == null) problem("katakana ${katakana.joinToString(" ")} began before plain hiragana and っ were all met")
                else if (plainDoneOn == day) problem("katakana began the same day plain hiragana and っ were finished, not the next (#1279)")
            }
            val plainDone = KanaCourse.plainHiragana.all { kana.stage(it) != KanaStage.NEW }
            if (plainDone && plainDoneOn == null) plainDoneOn = day
            // The day after plain hiragana that brought new kana brought katakana.
            if (katakanaOn == null && plainDoneOn != null && plainDoneOn!! < day && brought.isNotEmpty()) {
                problem("new kana today (${brought.joinToString(" ")}) are hiragana, though plain hiragana and っ were all met on day $plainDoneOn (#1279)")
            }
        }

        /** The first days' walk is over: katakana began when it should. */
        private fun firstWeekDone() {
            where = "after day ${day - 1}"
            line("")
            line("Katakana began " + (katakanaOn?.let { "on day $it" } ?: "after day ${day - 1}"))
            // A learner who reads on, or takes more kana, may meet katakana sooner; only one who stops has a set day.
            val expected = setup.katakanaDay
            if (setup.readsOn == 0 && !setup.moreKana && katakanaOn != expected) {
                problem("katakana began ${katakanaOn?.let { "on day $it" } ?: "later"}, not " + (expected?.let { "day $it" } ?: "never, reading both kana") + " (#1279)")
            }
            if (reasonsCompared == 0) problem("Home's reason for the day's stop was never compared with a finish page's (#1649)")
        }

        // ------------------------------------------------------------ Home

        private fun home(): Dashboard {
            vm.goHome()
            settle()
            val d = (vm.screen.value as? Screen.Home ?: throw AssertionError("$where: Home went to ${vm.screen.value::class.simpleName}")).dashboard
            if (firstLook) {
                firstLook = false
                load?.due = d.cardsDue.words
                load?.carriedIn = repo.dueBefore(repo.clock().let { it.startOf(it.dayOf(t)) })
                pileToday = d.pace.pile
                load?.pile = pileToday
                morningCards = d.pace.sittingCards
                morningAt = t
                morningDue = dueToday().keys
            }
            if (!quiet) {
                line("    Home: " + describe(d))
                checkHome(d)
            }
            return d
        }

        /** What Home's card offers, in a line: its kana card, warm-up stop or chapter, and its "or" line. */
        private fun describe(d: Dashboard): String {
            val kana = kanaLeading(d.next, d.kana, d.warmUpsDone != null, d.warmUpRow > 0)
            val w = d.warmUpsDone
            if (w != null && kana == null) {
                return "Good for today · ${shortName(w.next)} tomorrow" + (if (w.offer.made) " · or one more warm-up" else "") +
                    " (${w.newKana} new kana today)"
            }
            if (kana != null) {
                val card = kanaCard(kana, Suggest.kanaFirst(d.next, d.daysAway, d.pace), d.sittingPace, d.cardsDue, w)
                return "${card.tag} · ${card.title} · ${card.sub.replace("\n", " · ")}" + (card.alt?.let { " · or $it" } ?: "")
            }
            val waits = d.pathWaits?.let { " [${it.chapter.series.title} waits for ${it.words} words]" } ?: ""
            return when (val next = d.next) {
                is NextUp.Read -> {
                    val e = next.chapter.item
                    val title = checksThenWarmUp(e, d.kana, d.warmUpRow > 0)?.let { "$it (${d.kana?.check} to check, ${d.warmUpRow} new)" }
                        ?: "${next.kind.name.lowercase()} ${logName(e)} · ${e.chapter.story.title}"
                    val what = listOfNotNull(
                        count(next.chapter.newWords, "new word").takeIf { !e.warmUp },
                        e.lessons.joinToString(", ") { it.title }.takeIf { it.isNotEmpty() }?.let { "lesson $it" },
                    ).joinToString(", ")
                    val or = next.orRead?.let { " · or ${orReadLine(it)}" } ?: if (next.orReview > 0) " · or review ${next.orReview} due" else ""
                    "$title" + (if (what.isNotEmpty()) " ($what)" else "") + or + waits
                }
                is NextUp.Review -> "Review ${next.due} due" + (if (next.backlog) " (reviews first)" else "") +
                    (next.orRead?.let { " · or ${orKeepReadingLine(it)}" } ?: "") + waits
                is NextUp.Done -> "Good for today" + " · ${storyChapter(next.tomorrow.item)} tomorrow" +
                    (doneLineUnder(next, d.pace)?.let { " · " + it.replace("\n", " · ") } ?: "") + waits
                is NextUp.Waiting -> "Waiting · ${storyChapter(next.chapter)}"
                NextUp.AllRead -> "All read"
            }
        }

        /**
         * Nothing Home offers is out of reach: every chapter it names is open and its story's first unread one, and
         * no library story set in the foundation comes before the chapter it carries on from (#1183).
         */
        private fun checkHome(d: Dashboard) {
            val path = repo.storyPath()
            val offered = buildList {
                when (val next = d.next) {
                    is NextUp.Read -> {
                        add("Home's card" to next.chapter.item)
                        next.orRead?.let { add("Home's \"or\" line" to it.item) }
                    }
                    is NextUp.Review -> next.orRead?.let { add("Home's \"or\" line" to it.item) }
                    is NextUp.Done -> add("Home's \"or\" line" to next.orRead.item)
                    else -> {}
                }
            }
            for ((what, e) in offered) checkOffered(path, e, what)
            d.branch?.let { b -> b.next?.let { checkOffered(path, it, "Home's \"or New story\"") } ?: problem("Home's \"or New story\" ${b.series.id} has no open chapter") }
        }

        private fun checkOffered(path: List<SeriesEntry>, e: ChapterEntry, what: String) {
            val id = e.chapter.story.id
            if (!e.ready) problem("$what offers $id, which is locked")
            val series = path.firstOrNull { it.series.id == e.series.id } ?: return problem("$what offers $id, in no story")
            if (series.first?.chapter?.story?.id != id) problem("$what offers $id before ${series.first?.chapter?.story?.id}")
            sceneWait(path, series)?.let { problem("$what offers $id before $it is read (#1183)") }
        }

        /** The chapter a library story set in the foundation carries on from, while it's unread and the story isn't started. */
        private fun sceneWait(path: List<SeriesEntry>, s: SeriesEntry): String? {
            if (s.series.kind != StoryKind.LIBRARY || !s.series.setInFoundation || s.chapters.any { it.read }) return null
            val from = s.series.from ?: return null
            val passed = path.flatMap { it.chapters }.filter { it.read || it.atLevel }.any { it.chapter.story.id == from || it.series.id == from }
            return from.takeIf { !passed }
        }

        // ------------------------------------------------------------ chapters

        /** Opens [e] from Home, through its kana sitting or lessons, reads it to the 読了 stamp, and checks what it made. */
        private fun read(e: ChapterEntry, anyway: Boolean = false) {
            val id = e.chapter.story.id
            lastRead = id
            vm.openStory(e.story.id, anyway)
            settle()
            val lessons = mutableListOf<String>()
            var kana: Sitting? = null
            val reader: Screen.StoryReader
            while (true) {
                val s = vm.screen.value
                if (vm.limit.value != null) {
                    problem("opening $id asked about the day's limit")
                    vm.closeLimit()
                    return
                }
                when {
                    s is Screen.Kana -> {
                        kana = sitting(s)
                        val after = vm.screen.value
                        if (after !is Screen.StoryReader) return problem("$id's kana sitting ended on ${after::class.simpleName}, not the warm-up")
                    }
                    s is Screen.StoryReader && s.reading.lesson != null -> {
                        lessons += s.reading.lesson!!.title
                        if (s.then == null) return problem("$id's lesson ${s.reading.lesson!!.title} has no way on to the chapter")
                        spend((pace.lessonSeconds * 1000).toLong())
                        vm.readAfterLesson()
                        settle()
                    }
                    s is Screen.StoryReader -> {
                        reader = s
                        break
                    }
                    else -> return problem("opening $id went to ${s::class.simpleName}")
                }
            }
            if (reader.reading.story.pathId != id) return problem("opening $id opened ${reader.reading.story.pathId}")
            val entry = reader.chapter ?: return problem("$id opened with no chapter")
            if (chaptersToday == 0) firstChapter(id)
            if (quiet) {
                // Past the transcript, only its end page is kept.
                readPages(reader)
                vm.finishStory()
                val end = await<Screen.StoryReader>("$id's end page") { it.impact != null }
                keepEnd(entry)
                chaptersToday++
                t += MINUTE
                return
            }
            checkOpened(entry)
            val shown = checkFurigana(reader.reading)
            val romaji = checkRomaji(reader.reading)
            checkKanaBy(reader.reading)
            val before = started()
            readPages(reader)
            vm.finishStory()
            val end = await<Screen.StoryReader>("$id's end page") { it.impact != null }
            keepEnd(entry)
            if (setup.firstDays != null) firstDaysEnd(id)
            chaptersToday++
            val made = started() - before
            setup.kanaMemory?.let { mem -> readKana(mem, reader.reading) }
            load?.let { l ->
                l.chapters++
                if (!entry.warmUp) l.newWords += made.size
                l.characters += reader.reading.paragraphs.sumOf { p -> p.sumOf { it.surface.length } }
            }
            checkMade(entry, reader.reading, made, end.impact!!)
            countPointReads(reader.reading, firstRead = !entry.read)

            val name = "${logName(entry)} · ${entry.chapter.story.title}"
            val parts = listOfNotNull(
                kana?.describe(),
                lessons.takeIf { it.isNotEmpty() }?.let { "lesson ${it.joinToString(", ")}" },
                if (entry.warmUp) null else count(made.size, "new card") + if (made.isEmpty()) "" else ": " + made.map(::metSpelling).joinToString(" "),
                "furigana on $shown",
                romaji,
            )
            line("    Read $name ($id): ${parts.joinToString("; ")}")
            t += MINUTE
        }

        // MODEL ONLY (#2049): the day each kana last lapsed (a clear kana's check missed), until it's clear again.
        val lapsedAt = HashMap<String, Int>()
        val now: Long get() = t
        val backAfter = mutableListOf<Int>()
        private val readToday = HashMap<String, Int>()

        /**
         * MODEL ONLY (#2049): the kana a chapter shows without romaji, each once a day. Each is recalled as memory says: if so
         * it's read on, a share of a right answer to memory, and the app is told (a read credit, where the option has one);
         * if not, the word is tapped, which memory takes as a miss, and nothing is credited.
         */
        private fun readKana(mem: KanaMemory, reading: ca.danielpower.jstudy.data.StoryReading) {
            val state = repo.kanaState()
            val surfaces = reading.paragraphs.flatten().map { it.surface }
            val seen = state.progress.keys.filter { k -> state.stage(k) != KanaStage.NEW && k !in reading.unreadKana && surfaces.any { k in it } }
            val recalled = mutableListOf<String>()
            for (k in seen) {
                if (readToday[k] == day) continue
                readToday[k] = day
                if (mem.recalls(k, t)) {
                    mem.read(k, t)
                    recalled += k
                } else {
                    mem.answer(k, t, false)
                }
            }
            val credited = repo.readKana(recalled, t)
            load?.let { it.kanaCredited += credited.size }
        }

        /**
         * Reads [reader]'s chapter a page at a time at the learner's pace, as the reader's pager reports each page, the
         * finish stamp's last (#1694): pages of up to [WalkPace.pageChars] characters, a word never split.
         */
        private fun readPages(reader: Screen.StoryReader) {
            val pages = mutableListOf<Int>()
            var chars = 0
            for (w in reader.reading.paragraphs.flatten()) {
                if (chars > 0 && chars + w.surface.length > pace.pageChars) {
                    pages += chars
                    chars = 0
                }
                chars += w.surface.length
            }
            pages += chars
            pages.forEachIndexed { n, c ->
                vm.readerAt(n, pages.size + 1, null, c)
                spend(((c * pace.readSecondsPerChar + pace.pageSeconds) * 1000).toLong())
            }
            vm.readerAt(pages.size, pages.size + 1, null, 0)
        }

        /** [millis] of study: the walk's clock and its own count of today's study both move on. */
        private fun spend(millis: Long) {
            t += millis
            active += millis
        }

        /**
         * The day's first chapter, [id], has opened: on a day that opened with a pile of reviews, by about
         * [FIRST_READ_BY] minutes of the day as the app counts them, kana included, as Home runs no word reviews ahead of
         * it (#1412). The first days' walks and the review-load gauge only (nightly).
         */
        private fun firstChapter(id: String) {
            if (setup.firstDays == null) return
            // Opening it may have run its kana sitting or lesson first: the minutes as it opened are without its reading.
            val at = repo.pace(t).minutesToday
            load?.firstReadAt = at
            if (pileToday && at > FIRST_READ_BY) lateRead("the day opened with a pile of reviews, and its first chapter, $id, started at %.1f minutes, past %.0f".format(at, FIRST_READ_BY))
        }

        private fun lateRead(s: String) {
            problem(s)
            if (!quiet) lateReads += "$where: $s"
        }

        /**
         * Keeps a first read prologue or foundation chapter's end page for [Setup.endPages], once settled: the summary
         * lands with the Next worked out when the chapter opened, and the update after it puts in the one it has now.
         */
        private fun keepEnd(entry: ChapterEntry) {
            if (!setup.endPages || entry.read || entry.series.kind !in END_KINDS) return
            settle()
            val end = vm.screen.value as? Screen.StoryReader
            if (end?.impact == null) return problem("${entry.chapter.story.id}'s end page went to ${vm.screen.value::class.simpleName}")
            ends += "${logName(entry)} · ${entry.chapter.story.title}" to end
        }

        /** A chapter opens only when it's open, after every earlier chapter of its story, within its allowance. */
        private fun checkOpened(entry: ChapterEntry) {
            if (entry.read) return
            val id = entry.chapter.story.id
            if (!entry.ready) problem("opened $id while it's locked")
            val series = repo.storyPath().firstOrNull { it.series.id == entry.series.id } ?: return problem("opened $id, in no story")
            val skipped = series.chapters.takeWhile { it.chapter.story.id != id }.filter { !it.read && !it.atLevel && !it.addedBehind }
            if (skipped.isNotEmpty()) problem("opened $id before ${skipped.joinToString { it.chapter.story.id }}")
            if (!entry.warmUp && !entry.unstuck && entry.gap.words.size > entry.gap.allowance) {
                problem("opened $id with ${entry.gap.words.size} new words, over its allowance of ${entry.gap.allowance}")
            }
            if (entry.warmUp) {
                val n = entry.chapter.number
                if (!(1..5).contains(n)) problem("warm-up $id is number $n")
            }
        }

        /**
         * Finishing a chapter starts exactly the words its gap counted as new (#1035: each kept as the chapter
         * spelled it), as its end page lists them; a warm-up starts none; an N5 entrant starts no N5 word (#1216).
         */
        private fun checkMade(entry: ChapterEntry, reading: StoryReading, made: Set<Long>, impact: ReadImpact) {
            val id = entry.chapter.story.id
            val expected = if (entry.warmUp || entry.read) emptySet() else entry.gap.words.mapNotNull { it.wordId }.toSet()
            if (made != expected) problem("finishing $id made cards ${(made - expected).sorted()} it didn't count, and not ${(expected - made).sorted()}")
            val listed = impact.seen.map { it.id }.toSet()
            if (listed != made) problem("$id's end page lists ${(listed - made).sorted()} not made and leaves out ${(made - listed).sorted()}")
            for (w in made) {
                val first = reading.paragraphs.flatten().firstOrNull { it.wordId == w && it.kind == WordKind.WORD }?.lemma
                val met = repo.metWord(w)?.spelling
                if (met != first) problem("$id: word $w's card keeps $met, not $first as the chapter first spells it")
                if (setup.level != ReadLevel.NONE) {
                    val level = repo.dictionary.word(w)?.jlpt ?: 0
                    if (level >= setup.level) problem("$id made a card for ${metSpelling(w)}, an N$level word, for an N${setup.level} entrant (#1216)")
                }
            }
        }

        private fun count(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"

        private fun metSpelling(w: Long): String = repo.metWord(w)?.spelling ?: repo.dictionary.word(w)?.let { it.kanji ?: it.kana } ?: "$w"

        private fun started(): Set<Long> = repo.wordStatuses().filterValues { it.state != CardState.NEW }.keys

        // ------------------------------------------------------------ furigana and romaji

        /**
         * Over a chapter just opened: a story word under mastery 40 shows its furigana, and so does one a card
         * holds for a bare test (#1142); 時 and 中 as grammar hide theirs once read in ten chapters since the
         * point's lesson (#1240). Returns how many of its words with readings show them, for the transcript.
         */
        private fun checkFurigana(reading: StoryReading): String {
            var withRuby = 0
            var shown = 0
            val flagged = HashSet<String>()
            fun flag(s: String) {
                if (flagged.add(s)) problem("${reading.story.pathId}: $s")
            }
            for (w in reading.paragraphs.flatten()) {
                if (w.ruby.all { it.ruby == null }) continue
                withRuby++
                val shows = reading.showsFurigana(w)
                if (shows) shown++
                if (!shows && w.kind == WordKind.WORD && firstFade == null) firstFade = day
                val status = w.wordId?.let { reading.statuses[it] }
                if (w.kind == WordKind.WORD && w.wordId != null && (status?.mastery ?: 0) < MasteryRules.HIDE_AT && !shows) {
                    flag("${w.surface} hides its furigana at mastery ${status?.mastery ?: 0}")
                }
                if (status?.readingHeld == true && KanjiReading.of(w.ruby) != null && !shows) flag("${w.surface} hides furigana its card holds (#1142)")
                val token = GrammarReadings.wordOf(w)
                if (token == TOKI || token == CHUU) {
                    val read = w.grammar.map { it.point.id }.filter { (pointReads[it] ?: 0) >= GrammarReadings.READS }
                    if (read.isNotEmpty() && shows) flag("${w.surface} keeps its furigana after ${GrammarReadings.READS} chapters of ${read.joinToString()} (#1240)")
                }
            }
            return "$shown of $withRuby"
        }

        /** Romaji go over exactly the kana not practised yet, and over every kana in a warm-up (#1147). */
        private fun checkRomaji(reading: StoryReading): String? {
            val kana = repo.kanaState()
            val expected = if (reading.warmUp) KanaCourse.units.map { it.text }.toSet() else kana.toLearn.filter { kana.stage(it) == KanaStage.NEW }.toSet()
            if (reading.unreadKana != expected) {
                problem("${reading.story.pathId}: romaji over ${(reading.unreadKana - expected).sorted()} practised, and not over ${(expected - reading.unreadKana).sorted()}")
            }
            if (reading.warmUp || expected.isEmpty()) return null
            val inText = reading.paragraphs.flatten().flatMap { KanaCourse.inText(it.surface) }.filter { it in expected }.distinct()
            return "romaji over ${inText.size} kana not practised" + if (inText.isEmpty()) "" else " (${inText.joinToString(" ")})"
        }

        /**
         * The names and words of [Setup.kanaBy] read as kana from their day on, in the text and over a speaker's line:
         * no romaji over any of their kana, as the reader draws them ([pieces], [labelPieces]).
         */
        private fun checkKanaBy(reading: StoryReading) {
            if (setup.kanaBy.isEmpty()) return
            val uses = reading.paragraphs.flatMap { words ->
                words.indices.filter { words[it].surface in setup.kanaBy }.map { i -> words[i].surface to reading.pieces(words, i).any { it.romaji } }
            } + reading.labels.filterNotNull().distinct().mapNotNull { label ->
                label.joinToString("") { it.surface }.takeIf { it in setup.kanaBy }?.let { it to reading.labelPieces(label).any { (p, shown) -> p.romaji && shown } }
            }
            for ((word, romaji) in uses) {
                lastIn[word] = day
                if (!romaji) bareOn.putIfAbsent(word, day)
                else if (day >= setup.kanaBy.getValue(word)) problem("${reading.story.pathId}: $word still has romaji over it, though it reads as kana by day ${setup.kanaBy.getValue(word)} (#1374)")
            }
        }

        private fun countPointReads(reading: StoryReading, firstRead: Boolean) {
            if (!firstRead) return
            val learned = repo.seenGrammar()
            for (p in GrammarReadings.readIn(reading.paragraphs)) if (p in learned) pointReads[p] = (pointReads[p] ?: 0) + 1
        }

        // ------------------------------------------------------------ kana

        /** What a kana sitting brought in and asked. */
        private inner class Sitting {
            val lessons = mutableListOf<String>()
            val brought = mutableListOf<String>()
            /** Every kana a question asked, new or checked. */
            val practised = mutableSetOf<String>()
            var asked = 0
            var missed = 0
            var done: KanaStep.Done? = null

            fun describe(): String = listOfNotNull(
                lessons.takeIf { it.isNotEmpty() }?.let { "kana lesson ${it.joinToString(", ")}" },
                brought.takeIf { it.isNotEmpty() }?.let { "new kana ${it.joinToString(" ")}" },
                "$asked asked, $missed missed",
            ).joinToString(", ")
        }

        /**
         * Kana practice from Home's card, to its done page, then the cards when [thenCards] and they wait. The kana it
         * checked are the card's "N kana to check", and its questions about as many as its time counts ([counts] at
         * [pace], #1321).
         */
        private fun kanaThen(thenCards: Boolean, counts: KanaCounts, pace: SittingPace, start: () -> Unit) {
            start()
            settle()
            val s = vm.screen.value
            if (s !is Screen.Kana) return problem("kana practice opened ${s::class.simpleName}")
            // The sitting's header counts the new kana Home's card did, those it only comes to later too (#1641).
            if (s.newLeft != counts.new + counts.held) problem("Home said ${counts.new + counts.held} new kana; the sitting opened saying ${s.newLeft}")
            val sitting = sitting(s)
            var done = sitting.done ?: return problem("kana practice ended on ${vm.screen.value::class.simpleName}")
            val checked = (sitting.practised - sitting.brought.toSet()).size
            if (checked != counts.check) problem("Home said ${counts.check} kana to check; the sitting checked $checked")
            val counted = pace.kanaAnswers(counts)
            if (abs(sitting.asked - counted) > maxOf(3.0, 0.15 * sitting.asked)) problem("Home's time counted ${"%.1f".format(counted)} kana questions; the sitting asked ${sitting.asked}")
            line("    Kana: ${sitting.describe()}; done page: ${done.learned} learned, ${done.checked} checked" +
                (if (done.more > 0) ", offers ${done.more} more" else "") + (done.offer?.line?.let { " ($it)" } ?: ""))
            if (setup.moreKana && !tookMore && done.more > 0 && done.offer?.made != false) {
                // "Learn 5 more kana", once a day.
                tookMore = true
                vm.moreKana()
                settle()
                val again = vm.screen.value as? Screen.Kana ?: return problem("Learn more kana opened ${vm.screen.value::class.simpleName}")
                val more = sitting(again)
                done = more.done ?: return problem("Learn more kana ended on ${vm.screen.value::class.simpleName}")
                line("    More kana: ${more.describe()}; done page: ${done.learned} learned" +
                    (if (done.more > 0) ", offers ${done.more} more" else "") + (done.offer?.line?.let { " ($it)" } ?: ""))
            }
            if (done.cardsNext > 0) {
                if (!thenCards) problem("kana practice not started for cards goes on to ${done.cardsNext}")
                reviews("after kana") { vm.kanaThenReview() }
            } else {
                vm.closeKana()
                settle()
            }
        }

        /** Answers a kana sitting from [first] to its done page, or until it leaves for a warm-up's lines. */
        private fun sitting(first: Screen.Kana): Sitting {
            val out = Sitting()
            var s: Screen = first
            var miss = false
            while (true) {
                val k = s as? Screen.Kana ?: break
                val shown = s
                when (val step = k.step) {
                    is KanaStep.Lesson -> {
                        out.lessons += step.lesson.name.lowercase()
                        vm.kanaLessonDone()
                    }
                    is KanaStep.Intro -> {
                        out.brought += step.units.map { it.text }
                        load?.let { it.kanaSets++ }
                        // A set's pages, which the app doesn't time but counts a minute for: the walk's own count has them
                        // too, though its clock doesn't move for them.
                        active += (SittingPace.SET_PAGES_SECONDS * 1000).toLong()
                        miss = setup.missEachSet
                        vm.practiseKana()
                    }
                    is KanaStep.Ask -> {
                        val q = step.question
                        val mem = setup.kanaMemory
                        val today = repo.clock().dayOf(t)
                        val before = repo.kanaState().progress[q.unit.text]
                        val newToday = before == null || before.introducedDay == null || before.introducedDay == today
                        val scripted = miss && step.fresh
                        val wrong = if (mem == null || newToday) scripted else !mem.recalls(q.unit.text, t)
                        if (scripted) miss = false
                        load?.let { l ->
                            when {
                                newToday -> l.kanaNew++
                                before!!.stage == KanaStage.CLEAR -> l.kanaClear++
                                else -> l.kanaLearning++
                            }
                            if (wrong) l.kanaWrong++
                            if (wrong && !newToday && before!!.stage == KanaStage.CLEAR) {
                                l.kanaLapses++
                                lapsedAt[q.unit.text] = day
                            }
                        }
                        // The first-sight miss isn't a memory event: memory starts at the first right answer.
                        if (mem != null && !(scripted && newToday)) mem.answer(q.unit.text, t, !wrong)
                        spend(1_500)
                        vm.answerKana(if (wrong) q.options.first { it != q.answer } else q.answer)
                        settle()
                        val answered = vm.screen.value as? Screen.Kana ?: return out.also { problem("answering kana went to ${vm.screen.value::class.simpleName}") }
                        if ((answered.step as? KanaStep.Ask)?.result == null) return out.also { problem("kana ${q.unit.text}'s answer wasn't taken") }
                        out.asked++
                        load?.let { it.kanaAnswers++ }
                        out.practised += q.unit.text
                        if (wrong) out.missed++
                        if ((answered.step as KanaStep.Ask).result?.correct != !wrong) problem("kana ${q.unit.text} answered ${if (wrong) "wrong" else "right"} was marked otherwise")
                        // At Home's first rates ([SittingPace.DEFAULT]): about 4 s a kana, 5 s more to read a miss's answer, so
                        // the time today's practice took, which can stop the day (#1655), is a beginner's. The question's
                        // own 1.5 s keeps it quick (KanaRules' 3 s).
                        spend(((pace.kanaSeconds - 1.5 + if (wrong) SittingPace.MISS_SECONDS else 0.0) * 1000).toLong())
                        vm.nextKana()
                        settle()
                        s = vm.screen.value
                        if (s === answered) return out.also { problem("kana ${q.unit.text}: no way on after answering") }
                        continue
                    }
                    is KanaStep.Done -> {
                        out.done = step
                        break
                    }
                }
                settle()
                s = vm.screen.value
                if (s === shown) return out.also { problem("kana sitting stuck on ${shown.step::class.simpleName}") }
            }
            if (!quiet) checkKana(out)
            return out
        }

        /** The kana started are each script's sets in order, none split, none skipped (the scripts take turns, #1279). */
        private fun checkKana(sitting: Sitting) {
            val kana = repo.kanaState()
            val gaps = HashMap<Script, List<String>>()
            for (set in kana.sets) {
                val gap = gaps[set.script]
                val begun = set.kana.count { kana.stage(it) != KanaStage.NEW }
                if (begun in 1 until set.kana.size) problem("kana set ${set.kana.joinToString("")} is split: ${set.kana.filter { kana.stage(it) == KanaStage.NEW }.joinToString("")} not started")
                if (begun > 0 && gap != null) problem("kana set ${set.kana.joinToString("")} started before ${gap.joinToString("")}")
                if (begun < set.kana.size && gap == null) gaps[set.script] = set.kana
            }
            for (k in sitting.brought) if (kana.stage(k) == KanaStage.NEW) problem("kana $k brought in but not started")
        }

        // ------------------------------------------------------------ reviews

        /**
         * A review sitting to its end: every fifth answer Wrong, the rest Right. A wait screen ends it, as "Done for now".
         * No card is asked twice in a row (#1291): a missed last card waits for its step, ending the sitting here, and
         * one answered Right is left for a later sitting.
         */
        private fun reviews(how: String, start: () -> Unit) {
            val sp = repo.sittingPace(t)
            val steps = repo.cardSteps(t)
            val p0 = repo.pace(t)
            val shown = sp.seconds(null, p0.reviewsDue, steps) / 60
            // As Home timed it before #1782: one miss rate for every card, a word just met's included.
            val one = SittingPace.measure(emptyList(), repo.store.cardAnswers(repo.clock().dayOf(t) - SittingPace.DAYS).map { it.copy(newWord = false) })
                .let { sp.copy(cardMisses = it.cardMisses, newWordMisses = it.cardMisses) }
            val blended = one.seconds(null, p0.reviewsDue, steps.copy(knownFresh = 0, knownStepped = 0, ahead = steps.ahead?.copy(knownFresh = 0, knownStepped = 0))) / 60
            val began = t
            // Home's morning count, for the day's first card sitting (#1800): what the reading since changed, worked
            // out from what it saved, as the sitting begins.
            val morning = morningCards?.let { home ->
                morningCards = null
                val today = repo.clock().dayOf(t)
                // Cards due this morning that the reading counted as reviewed and moved past today: a level's filled word
                // read keeps its day, so it isn't one.
                // A read answering a card close to due counts so too (#1820).
                val readIds = repo.store.readableDatabase.rawQuery(
                    "SELECT DISTINCT card_id FROM review_log WHERE day = ? AND kind IN (?, ?) AND reviewed_at >= ?",
                    arrayOf("$today", "${LogKind.READ.value}", "${LogKind.READ_CREDIT.value}", "$morningAt"),
                ).use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }
                val read = (morningDue intersect readIds).let { ids -> dueToday().let { due -> ids.count { it !in due } } }
                val started = repo.store.count(
                    "SELECT COUNT(*) FROM card WHERE introduced_day = ? AND direction = ? AND start_source = ? AND state = ? AND suspended = 0",
                    today, Direction.RECOGNITION.value, StartSource.STORY.value, CardState.LEARNING.value,
                )
                MorningCount(day, home, read, started, 0)
            }
            var opened: ReviewCounts? = null
            start()
            settle()
            var right = 0
            var wrong = 0
            var ended = ""
            var lastId: Long? = null
            // Answers given once the day's time was used ([Pace.sittingEnds]): the one under way as it runs out may be
            // finished, never another (#1412).
            var past = 0
            while (true) {
                when (val s = vm.screen.value) {
                    is Screen.Review -> {
                        if (opened == null) opened = s.counts
                        if (!quiet) checkCard(s)
                        if (repo.pace(t).sittingEnds) past++
                        if (s.current.card.id == lastId) problem("card ${s.current.word.kanji ?: s.current.word.kana} asked twice in a row")
                        lastId = s.current.card.id
                        spend(3_000)
                        vm.reveal()
                        val revealed = vm.screen.value
                        val card = s.current.card
                        val firstStep = card.direction == Direction.RECOGNITION && (card.state == CardState.NEW || card.state == CardState.LEARNING && (card.step ?: 0) == 0)
                        val met = firstStep && (metMisses[card.id] ?: 0) < pace.metWrong
                        if (!met) reviewAnswers++
                        val ok = !met && reviewAnswers % pace.wrongEvery != 0
                        if (met) metMisses[card.id] = (metMisses[card.id] ?: 0) + 1
                        // A beginner's about 10 s a card, 5 s more for a Wrong, as Home's first rates are (#1655).
                        spend(((pace.cardSeconds - 3 + if (ok) 0.0 else pace.missSeconds) * 1000).toLong())
                        if (ok) right++ else wrong++
                        load?.let {
                            it.cardAnswers++
                            if (!ok) it.cardWrong++
                        }
                        vm.answer(ok)
                        settle()
                        if (vm.screen.value === revealed) {
                            problem("a review answer wasn't taken")
                            break
                        }
                    }
                    is Screen.Waiting -> {
                        if (!s.canUndo) problem("the wait screen after an answer has no Undo")
                        if (setup.missEachSet && !undoneAtWait && lastId != null) {
                            // Once, for the learner who misses: Undo brings the last card back, and the same answer lands
                            // here again. Only there, as the sitting's shuffle runs again and moves the rest of the walk.
                            undoneAtWait = true
                            // The answer taken back doesn't count; the one given again does.
                            load?.let {
                                it.cardAnswers--
                                if (reviewAnswers % pace.wrongEvery == 0) it.cardWrong--
                            }
                            vm.undoLast()
                            settle()
                            val back = vm.screen.value
                            if (back !is Screen.Review || back.current.card.id != lastId) {
                                problem("Undo on the wait screen didn't bring back the last card")
                                break
                            }
                            t += 300
                            vm.reveal()
                            t += 300
                            load?.let {
                                it.cardAnswers++
                                if (reviewAnswers % pace.wrongEvery == 0) it.cardWrong++
                            }
                            vm.answer(reviewAnswers % pace.wrongEvery != 0)
                            settle()
                            continue
                        }
                        ended = "waits ${(s.dueAt - t + MINUTE - 1) / MINUTE} min for ${s.counts.learning} learning"
                        break
                    }
                    is Screen.Done -> {
                        ended = if (s.later > 0) "done, ${s.later} learning left for later" else "done"
                        break
                    }
                    // The day's time used (#1412): Good for today, and this learner never keeps reviewing.
                    is Screen.DayEnd -> {
                        ended = "good for today at the day's time, ${s.left} left"
                        if (saidReason(s.line) == null) problem("a sitting's end at the day's time gives no reason: \"${s.line}\"")
                        if (setup.firstDays != null) sittingEnd(s)
                        break
                    }
                    else -> {
                        ended = "left for ${s::class.simpleName}"
                        break
                    }
                }
            }
            line("    Reviews${if (how.isEmpty()) "" else " ($how)"}: $right right, $wrong wrong; $ended")
            if (morning != null && opened != null) {
                val m = morning.copy(asked = opened!!.let { it.new + it.learning + it.review })
                mornings += m
                if (m.asked - m.started != m.home - m.read) {
                    val miss = "Home's morning said ${m.home} cards; the sitting opened with ${m.asked}, ${m.started} of them words read since and ${m.read} reviewed by reading (#1800)"
                    problem(miss)
                    if (!quiet) morningMisses += "$where: $miss"
                }
            }
            sittings += WalkSitting(day, shown, blended, p0.reviewsDue + p0.reviewsAhead, (t - began) / 60_000.0, right + wrong, wrong, sp.cardSeconds, sp.cardMisses, "$steps", ended)
            if (past > 1) {
                val miss = "$where: a review sitting${if (how.isEmpty()) "" else " ($how)"} ran $past cards past the day's time (#1412)"
                problem(miss.substringAfter(": "))
                if (!quiet) pastTime += miss
            }
            t += MINUTE
        }

        /** The word cards due before today ends, by id, in review or their learning steps. */
        private fun dueToday(): Map<Long, Long> = repo.store.cards(
            "state IN (?, ?, ?) AND suspended = 0 AND due_at < ?",
            arrayOf("${CardState.REVIEW.value}", "${CardState.LEARNING.value}", "${CardState.RELEARNING.value}", "${repo.endOfToday(t)}"),
            "id",
        ).associate { it.id to it.dueAt }

        /** A card's front shows furigana while its mastery is under 40. */
        private fun checkCard(s: Screen.Review) {
            val c = s.current
            if (c.mastery < MasteryRules.HIDE_AT && c.word.showsKanji && c.furigana != FuriganaMode.SHOWN) {
                problem("card ${c.word.kanji} at mastery ${c.mastery} hides its furigana")
            }
        }

        // ------------------------------------------------------------ waiting

        private fun settle() = vm.settle(where)

        private inline fun <reified T : Screen> await(what: String, crossinline also: (T) -> Boolean = { true }): T = vm.await(where, what, also)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        // Midnight UTC on Friday 2024-10-04; the walk pins the zone to UTC, so no daylight-saving change.
        const val START = 20_000 * DAY
        const val DAYS = 40
        const val PER_DAY = 3
        const val STEPS = 40
        const val FIRST_DAYS_STEPS = 120
        // Easy reads from under Good for today, a day, for a first days' learner who stops there ([Walk.stopReads]).
        const val STOP_READS = 2
        // The day by which the walk has read every story whose end pages are drawn (#1495).
        const val END_DAYS = 120
        val END_KINDS = setOf(StoryKind.PROLOGUE, StoryKind.FOUNDATION)
        // How many of the shortest end pages, and of the longest, are drawn again as the soft stop (#1503).
        const val STOP_PAGES = 3
        const val END_SHOT_COUNT = 8
        // The first days' walk (-PfirstDays=check): through day 7, the day a daily from-zero learner meets katakana's
        // first set (#1279, #1501: っ on day 6, ア on day 7).
        const val FIRST_DAYS = 7
        const val KATAKANA_DAY = 7
        // The review-load gauge (-PreviewLoad=write, #1412): a month, past #1412's day 21; -PloadDays=60 by hand.
        const val LOAD_DAYS = 30
        val loadDays get() = System.getProperty("jstudy.loadDays")?.toIntOrNull() ?: LOAD_DAYS
        /** On a day with a pile of reviews, the day's minutes by which its first chapter starts (#1412). */
        const val FIRST_READ_BY = 10.0
        const val LOAD_OUT = "build/review-load"
        val MINUTES = Regex("About[ \u00A0]\\d+[ \u00A0]minutes?")
        // A word crosses mastery 40 about day 4 with its reading shown, and is held until a bare Right (#1415). Lesson
        // Planner's day, 7, a day later since the day's reviews come after its first chapter (#1412): a word they take
        // over 40 fades from the next day's reading. The English → Japanese card that freed it the next day comes only
        // at 70 since #1820, so the answer that holds it brings a bare test within 3 days, and a hold lets go 4 days on.
        const val FADES_BY = 8
        // A learner who starts with no kana spends the first days on romaji over kana not taught yet, and their first
        // words cross later (#1820, Lesson Planner): a next-day bare test, which would have kept 8, gave back about 6.5
        // answers a day by week 4 (core FillLoadTest), and load is the point of #1820.
        const val FADES_BY_NO_KANA = 10
        // The day a daily from-zero learner's katakana practice makes each of the first stories' most used names and
        // words read as kana: core KatakanaWordsTest's days (#1374), and ドア's from #1413, whose chapter is why the
        // walk for this learner goes on through New Housemate; バイト's from #1418 (Alex asks Sora in New Housemate 23).
        val KANA_BY = mapOf("ユキ" to 9, "アレックス" to 13, "ケンタ" to 15, "ラーメン" to 17, "コーヒー" to 19, "ミホ" to 19, "ゲーム" to 23, "ゴミ" to 23, "コンビニ" to 25, "バイト" to 25, "ドア" to 27)
        const val TOKI = 1315840L
        const val CHUU = 1620400L
        // Walked until these are read, in path order after the warm-ups.
        val STORIES = listOf("arrival", "ramen-night", "share-house", "summer-to-snow")
        val GOLDEN = File("src/test/intro-path")
        val OUT = File("build/intro-path")

        /** Problems known and filed, each with its issue: reported, but not failed, until it's fixed. */
        val KNOWN: Map<String, String> = mapOf(
        )

        /** End pages known to hide their main button, as "chapter id@text size" ("@stop" after, for the soft stop) to its issue, until it's fixed. */
        val KNOWN_END: Map<String, String> = mapOf()
    }
}

/**
 * A chapter as the walk's log names it, by its place in its story, "Arrival 2 · Landed?": the log is read beside
 * the story files, so it keeps the numbers the app no longer shows out of a story's list (#1923).
 */
private fun logName(e: ChapterEntry) = when {
    e.warmUp -> "Warm-up ${e.chapter.number}"
    e.series.single -> e.series.title
    else -> "${e.series.title} ${e.chapter.number}"
}
