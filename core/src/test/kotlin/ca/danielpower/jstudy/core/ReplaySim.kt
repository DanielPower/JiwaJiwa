package ca.danielpower.jstudy.core

import java.io.File
import java.time.ZoneOffset
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * MODEL BRANCH ONLY (#1820): replays JWJ Returning Student's fresh learner from its day-28 save on core's own scheduler
 * (Reviewer, Fsrs, StudySession), at the bot's pace: reading first, then a sitting after each chapter, 7 s an answer,
 * 0.30 s a character (counted with punctuation, fitted to the bot's days 15-42) and a minute a lesson, until 20 counted minutes. Chapters come in the bot's own order (days 1-42),
 * then the path's. The app's queue rules are copied from Repository (new English → Japanese cards fill what today's new
 * words leave of 20, 200 reviews at most, learning cards shown 20 minutes ahead).
 *
 * Grading is the bot's driver (`learn.py`): a word not yet known (never read untapped, under two Wrongs) is Wrong;
 * every 8th answer to a known word is Wrong; taps by its T1-T4 rules. Or, with "mem", the #1820 model's learner
 * (FSRS-6 memory, k, q, g), so misses answer to the schedule.
 *
 * Run: ./gradlew -PcoreOnly=true :core:replaySim -Pruns="base,new,..." (see [SimConfig.parse]).
 */
data class SimConfig(
    val name: String,
    /** #1820 option 5: an English → Japanese Right answers the Japanese → English card ([Reviewer.produced]). */
    val produced: Boolean = true,
    /** #1820 option 3c as built: a new English → Japanese card's first Right seeds it from its J→E card. */
    val seedFirstRight: Boolean = true,
    /** The model's 3c: the E→J card starts in review at unlock, at half the J→E stability, never asked new. */
    val seedAtUnlock: Boolean = false,
    /** Lever: a word read untapped in a chapter counts as a J→E Right (a review card not answered today). */
    val readRight: Boolean = false,
    /** With [readRight]: only cards due within this many days (0: any). */
    val readRightWithin: Int = 0,
    /** Reading as review as PR #1881 builds it: Reviewer.readCredits and readCredit, in place of [readRight]'s rule. */
    val built: Boolean = false,
    /** Lever: the E→J card unlocks at this mastery (40 today). */
    val productionAt: Int = 40,
    /** Lever: cards whose stability before the answer is under [earlyUpTo] days are scheduled at this retention. */
    val earlyRetention: Double = 0.9,
    val earlyUpTo: Double = 21.0,
    /** Lever: the day's new-word guide (20). */
    val newPerDay: Int = 20,
    /** Lever: the new-word guide applies only on days up to this (then 20). */
    val guideUntil: Int = 10_000,
    val memory: Boolean = false,
    val k: Double = 0.8,
    val q: Double = 0.3,
    val g: Double = 0.5,
    val seed: Int = 1,
    val from: Int = 28,
    val to: Int = 42,
    val dayMinutes: Double = 20.0,
    val secondsPerAnswer: Double = 7.0,
    val secondsPerChar: Double = 0.30,
    /** Fixed pace: read about this many minutes a day (chapters until it's reached), review everything due, no 20-minute cap. */
    val fixedRead: Double = 0.0,
) {
    companion object {
        /** "new+rr+pa55+er0.85+n10+mem+seed2+to84": flags after the base ("old" = before PR 1823, "new" = with it, "model" = the model's 3c). */
        fun parse(spec: String): SimConfig {
            val parts = spec.split('+')
            var c = when (parts[0]) {
                "old" -> SimConfig(spec, produced = false, seedFirstRight = false)
                "new" -> SimConfig(spec)
                "model" -> SimConfig(spec, seedFirstRight = false, seedAtUnlock = true)
                "nop" -> SimConfig(spec, produced = false)
                "no3c" -> SimConfig(spec, seedFirstRight = false)
                else -> error("base $spec")
            }
            for (p in parts.drop(1)) {
                fun num(prefix: String) = p.removePrefix(prefix).toDouble()
                c = when {
                    p == "rr" -> c.copy(readRight = true)
                    p == "built" -> c.copy(built = true)
                    p.startsWith("rrw") -> c.copy(readRight = true, readRightWithin = num("rrw").toInt())
                    p.startsWith("pa") -> c.copy(productionAt = num("pa").toInt())
                    p.startsWith("er") -> c.copy(earlyRetention = num("er"))
                    p.startsWith("eu") -> c.copy(earlyUpTo = num("eu"))
                    p.startsWith("nu") -> c.copy(guideUntil = num("nu").toInt())
                    p.startsWith("n") && p.drop(1).toDoubleOrNull() != null -> c.copy(newPerDay = num("n").toInt())
                    p == "mem" -> c.copy(memory = true)
                    p.startsWith("k") -> c.copy(k = num("k"))
                    p.startsWith("q") -> c.copy(q = num("q"))
                    p.startsWith("g") -> c.copy(g = num("g"))
                    p.startsWith("seed") -> c.copy(seed = num("seed").toInt())
                    p.startsWith("from") -> c.copy(from = num("from").toInt())
                    p.startsWith("to") -> c.copy(to = num("to").toInt())
                    p.startsWith("spa") -> c.copy(secondsPerAnswer = num("spa"))
                    p.startsWith("spc") -> c.copy(secondsPerChar = num("spc"))
                    p.startsWith("fx") -> c.copy(fixedRead = num("fx"))
                    else -> error("flag $p")
                }
            }
            return c
        }
    }
}

class SimDay(val day: Int) {
    var due = 0
    var home = 0
    var answers = 0
    var rec = 0
    var recWrong = 0
    var recReview = 0
    var recReviewWrong = 0
    var prod = 0
    var prodWrong = 0
    var prodReview = 0
    var prodReviewWrong = 0
    var produced = 0
    var reads = 0
    var readRights = 0
    var taps = 0
    var reviewSec = 0.0
    var readSec = 0.0
    var newWords = 0
    var chapters = 0
    var lessons = 0
    var kept = 0
    var week = 0
    var seen = 0
    var known = 0
    var mastered = 0

    companion object {
        const val HEAD = "day,due,home,answers,rec,recWrong,recReview,recReviewWrong,prod,prodWrong,prodReview,prodReviewWrong,produced,reads,readRights,taps,reviewMin,readMin,newWords,chapters,lessons,kept,week,seen,known,mastered"
    }

    fun csv() = listOf(day, due, home, answers, rec, recWrong, recReview, recReviewWrong, prod, prodWrong, prodReview, prodReviewWrong, produced, reads, readRights, taps,
        "%.2f".format(reviewSec / 60), "%.2f".format(readSec / 60), newWords, chapters, lessons, kept, week, seen, known, mastered).joinToString(",")
}

class SimChapter(val day: Int, val id: String, val chars: Int, val lesson: Boolean, val words: List<Long>)

/** The bot's driver (learn.py), word by word. */
class SimDriver(file: File?) {
    class W(var met: Int = 0, var untapped: Boolean = false, var answers: Int = 0, var wrongs: Int = 0, var nocard: Boolean = false)

    val words = HashMap<Long, W>()
    var knownAnswers = 0
    var remeet = 0

    init {
        if (file != null) {
            val text = file.readText()
            knownAnswers = Regex("\"known_answers\": (\\d+)").find(text)!!.groupValues[1].toInt()
            remeet = Regex("\"remeet\": (\\d+)").find(text)!!.groupValues[1].toInt()
            for (m in Regex("\"(\\d+)\": \\{([^}]*)\\}").findAll(text)) {
                val body = m.groupValues[2]
                fun int(k: String) = Regex("\"$k\": (\\d+)").find(body)?.groupValues?.get(1)?.toInt() ?: 0
                words[m.groupValues[1].toLong()] = W(int("met"), "\"untapped\": true" in body, int("answers"), int("wrongs"), "\"nocard\": true" in body)
            }
        }
    }

    private fun w(id: Long) = words.getOrPut(id) { W() }

    fun known(id: Long) = w(id).let { it.untapped || it.wrongs >= 2 }

    fun tap(id: Long): Boolean {
        val w = w(id)
        if (w.met == 0) return true
        if (w.nocard) return false
        if (known(id)) return false
        if (w.answers == 0) return true
        remeet++
        return remeet % 4 == 0
    }

    fun chapterDone(seen: Map<Long, Boolean>) {
        for ((id, tapped) in seen) {
            val w = w(id)
            w.met++
            if (!tapped) w.untapped = true
            if (NotReviewed.has(id)) w.nocard = true
        }
    }

    /** True: answer Wrong. */
    fun wrong(id: Long): Boolean {
        if (!known(id)) return true
        knownAnswers++
        return knownAnswers % 8 == 0
    }

    fun answered(id: Long, wrong: Boolean) {
        val w = w(id)
        w.answers++
        if (wrong) w.wrongs++
    }
}

/** The #1820 model's learner (TrueLearner), ported. */
class SimMemory(seed: Int, val k: Double, val q: Double, val g: Double) {
    private val random = Random(seed * 7919 + 13)
    private val w = Fsrs.DEFAULT_PARAMETERS
    private val decay = -w[20]
    private val factor = 0.9.pow(1.0 / decay) - 1.0

    class M(var s: Double?, var d: Double?, var last: Long)

    private val memory = HashMap<Pair<Long, Direction>, M>()
    private val metMisses = HashMap<Long, Int>()

    private fun days(from: Long, to: Long) = (to - from) / 86_400_000.0
    fun r(s: Double, elapsed: Double) = (1.0 + factor * max(0.0, elapsed) / (s * k)).pow(decay)

    /** Seeds memory from the scheduler's state at the save: the learner's memory is what the schedule believes. */
    fun seed(card: Card) {
        if (card.state == CardState.NEW || card.stability == null) return
        memory[card.wordId to card.direction] = M(card.stability, card.difficulty, card.lastReviewAt ?: return)
        if (card.direction == Direction.RECOGNITION) metMisses[card.id] = 2
    }

    fun answer(card: Card, now: Long): Boolean {
        val key = card.wordId to card.direction
        val firstStep = card.direction == Direction.RECOGNITION && (card.state == CardState.NEW || card.state == CardState.LEARNING && (card.step ?: 0) == 0)
        if (firstStep && (metMisses[card.id] ?: 0) < 2) {
            metMisses[card.id] = (metMisses[card.id] ?: 0) + 1
            val m = memory.getOrPut(key) { M(null, null, now) }
            update(m, false, now)
            return false
        }
        var m = memory[key]
        if (m?.s == null) {
            if (card.direction == Direction.PRODUCTION) {
                val rec = memory[card.wordId to Direction.RECOGNITION]
                m = M(rec?.s?.let { it * q } ?: w[2], rec?.d ?: d0(3), rec?.last ?: now)
                memory[key] = m
            } else {
                val fresh = m ?: M(null, null, now).also { memory[key] = it }
                update(fresh, true, now)
                return true
            }
        }
        val ok = random.nextDouble() < r(m.s!!, days(m.last, now))
        update(m, ok, now)
        if (ok && card.direction == Direction.PRODUCTION) memory[card.wordId to Direction.RECOGNITION]?.let { boost(it, now) }
        return ok
    }

    /** True if the learner taps (looks up) the word. */
    fun read(wordId: Long, now: Long): Boolean {
        val m = memory[wordId to Direction.RECOGNITION]
        if (m?.s == null) return true
        val ok = random.nextDouble() < r(m.s!!, days(m.last, now))
        if (!ok) {
            update(m, false, now)
            return true
        }
        boost(m, now)
        return false
    }

    private fun boost(m: M, now: Long) {
        val s = m.s ?: return
        val elapsed = days(m.last, now)
        val good = if (elapsed < 0.75) shortTerm(s, 3) else next(m.d!!, s, r(s, elapsed), 3)
        m.s = s + (good - s) * g
        m.last = now
    }

    private fun update(m: M, right: Boolean, now: Long) {
        val gr = if (right) 3 else 1
        val s = m.s
        val d = m.d
        if (s == null || d == null) {
            m.s = w[gr - 1]
            m.d = d0(gr).coerceIn(1.0, 10.0)
        } else {
            val elapsed = days(m.last, now)
            m.s = if (elapsed < 0.75) shortTerm(s, gr) else next(d, s, r(s, elapsed), gr)
            m.d = nextD(d, gr)
        }
        m.last = now
    }

    private fun d0(gr: Int) = w[4] - exp(w[5] * (gr - 1)) + 1.0
    private fun nextD(d: Double, gr: Int): Double {
        val delta = -(w[6] * (gr - 3))
        val damped = d + (10.0 - d) * delta / 9.0
        return (w[7] * d0(4) + (1 - w[7]) * damped).coerceIn(1.0, 10.0)
    }

    private fun shortTerm(s: Double, gr: Int): Double {
        var inc = exp(w[17] * (gr - 3 + w[18])) * s.pow(-w[19])
        if (gr != 1) inc = max(inc, 1.0)
        return max(s * inc, 0.001)
    }

    private fun next(d: Double, s: Double, r: Double, gr: Int): Double = max(
        0.001,
        if (gr == 1) min(w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp((1 - r) * w[14]), s / exp(w[17] * w[18]))
        else s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp((1 - r) * w[10]) - 1)),
    )
}

class ReplaySim(val cfg: SimConfig, val dir: File) {
    private val clock = StudyClock(ZoneOffset.UTC, 4)
    private val random = Random(cfg.seed)
    private val reviewer = Reviewer(Fsrs(), clock)
    private val early = Reviewer(Fsrs(desiredRetention = cfg.earlyRetention), clock)
    private val cards = LinkedHashMap<Long, Card>()
    private val byWord = HashMap<Pair<Long, Direction>, Long>()
    private val progress = HashMap<Long, WordProgress>()
    private var nextId = 1L
    private val chapters = File(dir, "chapters.tsv").readLines().filter { it.isNotBlank() }.map { l ->
        val p = l.split('\t')
        SimChapter(p[0].toInt(), p[1], p[2].toInt(), p[3] == "1", p[4].split(',').filter { it.isNotBlank() }.map { it.toLong() })
    }
    private var pos = 0
    private val driver: SimDriver
    private val memory = if (cfg.memory) SimMemory(cfg.seed, cfg.k, cfg.q, cfg.g) else null
    private val dayZero = 20798L
    val rows = ArrayList<SimDay>()
    private var t = 0L
    private lateinit var row: SimDay
    private var spent = 0.0
    private var today = 0L

    init {
        if (cfg.from == 0) {
            driver = SimDriver(null)
        } else {
            require(cfg.from == 28) { "saves: day 28" }
            for (l in File(dir, "d28-cards.tsv").readLines()) {
                if (l.isBlank()) continue
                val p = l.split('\t')
                fun s(i: Int) = p[i].takeIf { it.isNotEmpty() }
                val c = Card(
                    id = p[0].toLong(), wordId = p[1].toLong(), direction = Direction.of(p[2].toInt()), state = CardState.of(p[3].toInt()),
                    step = s(4)?.toInt(), stability = s(5)?.toDouble(), difficulty = s(6)?.toDouble(), dueAt = p[7].toLong(), lastReviewAt = s(8)?.toLong(),
                    reps = p[9].toInt(), lapses = p[10].toInt(), introducedDay = s(11)?.toLong(), startSource = StartSource.of(p[12].toInt()),
                    readingHeld = p[14] == "1", heldAt = s(15)?.toLong(),
                )
                put(c)
                nextId = max(nextId, c.id + 1)
                memory?.seed(c)
            }
            for (l in File(dir, "d28-progress.tsv").readLines()) {
                if (l.isBlank()) continue
                val p = l.split('\t')
                progress[p[0].toLong()] = WordProgress(p[0].toLong(), p[1].toInt(), p[2] == "1")
            }
            driver = SimDriver(File(dir, "d28-learner.json"))
            // Every chapter the bot read by day 28 is behind us.
            pos = chapters.indexOfFirst { it.day == 0 || it.day > 28 }
        }
    }

    private fun put(c: Card) {
        cards[c.id] = c
        byWord[c.wordId to c.direction] = c.id
    }

    private fun prog(word: Long) = progress.getOrPut(word) { WordProgress(word, 0, false) }
    private fun rec(word: Long) = byWord[word to Direction.RECOGNITION]?.let { cards[it] }
    private fun endOfToday() = clock.startOf(today + 1)
    private fun limit() = if (cfg.fixedRead > 0) 1e9 else cfg.dayMinutes * 60

    fun run(): List<SimDay> {
        for (d in cfg.from + 1..cfg.to) day(d)
        return rows
    }

    private fun day(d: Int) {
        today = dayZero + d
        t = clock.startOf(today) + 3_600_000
        spent = 0.0
        reviewsToday = 0
        row = SimDay(d).also { rows += it }
        row.due = cards.values.count { it.state != CardState.NEW && it.dueAt < endOfToday() }
        // Home's morning count: reviews, learning due now, and the E→J cards the day's new words leave room for once
        // the first chapter's are counted (#1800).
        row.home = min(200, cards.values.count { it.state == CardState.REVIEW && it.dueAt < endOfToday() }) +
            cards.values.count { it.state.inSteps && it.dueAt <= t } +
            min((20 - (chapters.getOrNull(pos)?.let { newIn(it) } ?: 0)).coerceAtLeast(0), newWaiting().size)
        var readToday = false
        var reviewedSinceRead = false
        var stopped = false
        var guard = 0
        while (guard++ < 200) {
            val timeUp = if (cfg.fixedRead > 0) row.readSec >= cfg.fixedRead * 60 else spent >= limit()
            val ch = chapters.getOrNull(pos)
            val chNew = ch?.let { newIn(it) } ?: 0
            val newGuide = if (d <= cfg.guideUntil) cfg.newPerDay else 20
            // The day's new-word stop: never before the day's first chapter.
            if (readToday && ch != null && row.newWords + chNew > newGuide) stopped = true
            if (!readToday) {
                if (ch == null || timeUp) break
                readChapter(ch)
                readToday = true
                reviewedSinceRead = false
                continue
            }
            val due = dueNow()
            if (due > 0 && (!reviewedSinceRead || stopped || ch == null || cfg.fixedRead > 0 && timeUp) && spent < limit()) {
                val n = sitting()
                reviewedSinceRead = true
                if (n == 0) {
                    if (stopped || ch == null || timeUp) break
                }
                continue
            }
            if (!stopped && !timeUp && ch != null) {
                readChapter(ch)
                reviewedSinceRead = false
                continue
            }
            break
        }
        row.kept = cards.values.count { it.state != CardState.NEW && it.dueAt < endOfToday() }
        row.week = cards.values.count { it.state != CardState.NEW && it.dueAt >= endOfToday() && it.dueAt < clock.startOf(today + 8) } +
            cards.values.count { it.state == CardState.NEW && it.direction == Direction.PRODUCTION }
        val st = cards.values.filter { it.direction == Direction.RECOGNITION && it.state != CardState.NEW }
        row.seen = st.size
        row.known = st.count { MasteryRules.fromStability(it.stability) >= MasteryRules.HIDE_AT }
        row.mastered = st.count { MasteryRules.fromStability(it.stability) >= MasteryRules.OFF_AT }
        if (d == dumpDay) dump?.writeText(cards.values.joinToString("") { c ->
            listOf(c.id, c.wordId, c.direction.value, c.state.value, c.step ?: "", c.stability ?: "", c.difficulty ?: "", c.dueAt, c.lastReviewAt ?: "", c.reps, c.lapses, c.introducedDay ?: "").joinToString("\t") + "\n"
        })
    }

    var dumpDay = -1
    var dump: File? = null

    private fun newIn(ch: SimChapter) = ch.words.count { rec(it) == null && !NotReviewed.has(it) }

    private fun newIntroducedToday() = cards.values.count { it.introducedDay == today && it.startSource == StartSource.STORY }

    private fun reviewsDoneToday() = reviewsToday

    private var reviewsToday = 0

    private fun newWaiting() = cards.values.filter { it.state == CardState.NEW && it.direction == Direction.PRODUCTION && it.dueAt < endOfToday() }

    private fun dueNow(): Int {
        val newRoom = (20 - newIntroducedToday()).coerceAtLeast(0)
        return cards.values.count { it.state == CardState.REVIEW && it.dueAt < endOfToday() } +
            cards.values.count { it.state.inSteps && it.dueAt <= t } + min(newRoom, newWaiting().size)
    }

    private fun sitting(): Int {
        val reviews = cards.values.filter { it.state == CardState.REVIEW && it.dueAt < endOfToday() }.sortedWith(compareBy({ it.dueAt }, { it.id }))
            .take((200 - reviewsDoneToday()).coerceAtLeast(0))
        val newRoom = (20 - newIntroducedToday()).coerceAtLeast(0)
        val news = newWaiting().sortedBy { it.id }.take(newRoom)
        val learning = cards.values.filter { it.state.inSteps }
        val session = StudySession(reviews, news, learning, random = random, clock = clock, startedAt = t)
        var n = 0
        while (true) {
            val card = session.next(t, limit() - spent, cfg.secondsPerAnswer) ?: break
            val updated = answer(card)
            session.answered(updated, endOfToday())
            n++
            t += (cfg.secondsPerAnswer * 1000).toLong()
            spent += cfg.secondsPerAnswer
            row.reviewSec += cfg.secondsPerAnswer
            if (spent >= limit()) break
        }
        return n
    }

    /** One answer to [shown], the sitting's copy, as Repository.answer and save do. Returns the card after it. */
    private fun answer(shown: Card): Card {
        val wrong = if (memory != null) !memory.answer(shown, t) else driver.wrong(shown.wordId)
        if (memory == null) driver.answered(shown.wordId, wrong)
        val correct = !wrong
        val before = prog(shown.wordId)
        val recognition = if (cfg.seedFirstRight && shown.direction == Direction.PRODUCTION && shown.state == CardState.NEW) rec(shown.wordId) else null
        val r = if ((shown.stability ?: 0.0) < cfg.earlyUpTo && cfg.earlyRetention != 0.9) early else reviewer
        // The front hides the reading from known on, as the app's card does, so that answer is bare (it lets a held reading go).
        val bare = shown.direction == Direction.RECOGNITION && before.mastery >= MasteryRules.HIDE_AT
        val a = r.answer(shown, before, correct, t, random, recognition = recognition, bare = bare)
        put(a.card)
        progress[shown.wordId] = a.progress
        row.answers++
        if (shown.state == CardState.REVIEW) reviewsToday++
        if (shown.direction == Direction.PRODUCTION) {
            row.prod++
            if (wrong) row.prodWrong++
            if (shown.state == CardState.REVIEW) { row.prodReview++; if (wrong) row.prodReviewWrong++ }
            val recCard = rec(shown.wordId)
            if (recCard != null) {
                val produced = if (cfg.produced) reviewer.produced(shown, correct, recCard, a.progress, t, random) else null
                if (produced != null) {
                    put(produced.card)
                    progress[shown.wordId] = produced.progress
                    row.produced++
                    unlocked(produced.progress, shown.wordId, produced.unlockedProduction)
                } else if (!correct) {
                    reviewer.retest(shown, false, recCard, t)?.let { put(it) }
                }
            }
        } else {
            row.rec++
            if (wrong) row.recWrong++
            if (shown.state == CardState.REVIEW) { row.recReview++; if (wrong) row.recReviewWrong++ }
        }
        unlocked(a.progress, shown.wordId, a.unlockedProduction)
        return cards[a.card.id]!!
    }

    /** After an answer or read that may unlock the E→J card (at [MasteryRules.PRODUCTION_AT] as built): a lower lever threshold can't bring it earlier. */
    private fun unlocked(p: WordProgress, word: Long, unlockedNow: Boolean) {
        if (!unlockedNow) return
        if (p.mastery < cfg.productionAt) {
            progress[word] = p.copy(productionUnlocked = false)
            return
        }
        newProduction(word)
    }

    private fun newProduction(word: Long) {
        if (byWord.containsKey(word to Direction.PRODUCTION)) return
        val id = nextId++
        val r = rec(word)!!
        if (cfg.seedAtUnlock && r.stability != null) {
            val st = r.stability!! * Reviewer.PRODUCTION_SEED
            put(Card(id, word, Direction.PRODUCTION, CardState.REVIEW, null, st, r.difficulty, clock.startOf(today + Fsrs().nextInterval(st)), t, introducedDay = null))
        } else {
            put(Card(id, word, Direction.PRODUCTION, dueAt = reviewer.productionDue(t)))
        }
    }

    private val texts = HashMap<String, Map<String, List<List<ReadingWord>>>>()

    /**
     * Words of [ch] the reader would draw with furigana over their kanji ([Furigana.aided]), as ChapterReader.aidedWords:
     * a credit for one is a Right with the reading shown. Reads the stories as `:core:storyAssets` writes them
     * (`stories/read/`), from -PstoryRead, by default `../storyread/read` beside core.
     */
    private fun aidedIn(ch: SimChapter): Set<Long> {
        val file = StoryText.file(ch.id)
        val pages = texts.getOrPut(file) { StoryText.parse(File(System.getProperty("storyRead") ?: "../storyread/read", file).readText()) }
        val words = pages[ch.id] ?: error("no text for ${ch.id}")
        return Furigana.aided(words.flatten()) { w ->
            val id = w.wordId!!
            val c = rec(id)
            val held = c?.readingHeld == true && (c.heldAt ?: 0) > t - Reviewer.HOLD_MILLIS
            // No dictionary here, so every reading counts as met (ReadingsMet with no dictionary forms).
            Furigana.shows(w, prog(id).mastery, c == null || c.state == CardState.NEW, ReadingsMet(), held)
        }
    }

    private fun readChapter(ch: SimChapter) {
        pos++
        row.chapters++
        if (ch.lesson) row.lessons++
        val seen = LinkedHashMap<Long, Boolean>()
        for (w in ch.words) {
            if (w in seen) continue
            val card = rec(w)
            seen[w] = if (memory != null) {
                if (card == null || card.state == CardState.NEW) true else memory.read(w, t)
            } else {
                driver.tap(w)
            }
        }
        val sec = ch.chars * cfg.secondsPerChar + if (ch.lesson) 60.0 else 0.0
        t += (sec * 1000).toLong()
        spent += sec
        row.readSec += sec
        row.taps += seen.values.count { it }
        // Repository.readWords: each word read untapped counts as a read when due, else may unlock its E→J card.
        val aided = if (cfg.built) aidedIn(ch) else emptySet()
        for ((w, tapped) in seen) {
            val card = rec(w) ?: continue
            if (tapped) continue
            val before = prog(w)
            if (cfg.built && reviewer.readCredits(card, t, tapped = false)) {
                val a = reviewer.readCredit(card, before, t, aided = w in aided, fuzz = random)
                put(a.card)
                progress[w] = a.progress
                row.readRights++
                unlocked(a.progress, w, a.unlockedProduction)
            } else if (!cfg.built && cfg.readRight && card.state == CardState.REVIEW && clock.dayOf(card.lastReviewAt ?: 0) < today &&
                (cfg.readRightWithin == 0 || card.dueAt < clock.startOf(today + cfg.readRightWithin + 1))
            ) {
                val r = if ((card.stability ?: 0.0) < cfg.earlyUpTo && cfg.earlyRetention != 0.9) early else reviewer
                val a = r.answer(card, before, true, t, random)
                put(a.card)
                progress[w] = a.progress
                row.readRights++
                unlocked(a.progress, w, a.unlockedProduction)
            } else if (reviewer.readCounts(card, t)) {
                val a = reviewer.read(card, before, t, random)
                put(a.card)
                progress[w] = a.progress
                row.reads++
                unlocked(a.progress, w, a.unlockedProduction)
            } else {
                reviewer.meet(card, before)?.let { met ->
                    if (met.mastery >= cfg.productionAt) {
                        progress[w] = met
                        newProduction(w)
                    }
                }
            }
        }
        // startStoryWords: the chapter's words not started yet.
        for (w in seen.keys) {
            if (rec(w) != null || NotReviewed.has(w)) continue
            val c = Card(nextId++, w, Direction.RECOGNITION)
            put(reviewer.introduce(c, t))
            row.newWords++
        }
        if (memory == null) driver.chapterDone(seen)
    }
}

fun main(args: Array<String>) {
    val dir = File(args[0])
    val out = File(args[1]).apply { mkdirs() }
    for (spec in args[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
        val cfg = SimConfig.parse(spec)
        val sim = ReplaySim(cfg, dir)
        sim.dumpDay = 35
        sim.dump = File(out, "$spec.d35.tsv")
        val rows = sim.run()
        File(out, "$spec.csv").writeText(SimDay.HEAD + "\n" + rows.joinToString("\n") { it.csv() } + "\n")
        println("$spec: " + rows.joinToString(" ") { "${it.day}:${it.due}/${it.answers}" })
    }
}
