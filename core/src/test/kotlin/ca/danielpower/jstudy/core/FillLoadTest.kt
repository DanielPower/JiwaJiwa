package ca.danielpower.jstudy.core

import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A month of reviews for an N5 learner who reads three chapters a day (#793), with the rules the app's
 * queue keeps: the fill's first reviews take what the day's other cards leave of [ReviewBudget], a first
 * answer settles a filled word ([FillStatus]), and only an ordinary card has an English → Japanese card,
 * a filled word's new one taking what's left of the fill's room.
 * Seeded and on a fixed clock, so it runs the same every time; the app's own month (app
 * `ReviewBudgetTest`) checks its queue against the same numbers.
 */
class FillLoadTest {
    private val clock = StudyClock(ZoneOffset.UTC)
    private val reviewer = Reviewer(Fsrs(), clock)
    private val start = 20_000L

    /** One learner's cards and where each filled word stands. */
    private inner class Learner(private val random: Random) {
        val recognition = HashMap<Long, Card>()
        val production = HashMap<Long, Card>()
        val progress = HashMap<Long, WordProgress>()
        val filled = HashSet<Long>()
        val status = HashMap<Long, FillStatus>()
        private var nextCard = 1L
        private var nextStoryWord = 1_000_000L
        val storyWords = ArrayList<Long>()

        /** Answers today. */
        var answers = 0

        fun fill(words: Int, at: Long) {
            val days = (0L until words).associateWith { MasteryRules.stabilityDays(ReadLevel.AT_LEVEL) }
            val firstDays = ReadLevel.firstDays(days, days.keys.associateWith { it.toInt() })
            for ((id, d) in days) {
                val known = reviewer.markKnownFor(Card(nextCard++, id, Direction.RECOGNITION), WordProgress(id), d, firstDays.getValue(id), at)
                recognition[id] = known.card
                progress[id] = known.progress
                filled += id
            }
        }

        /** Filled words answered at least once: their first review is behind them. */
        val answered = HashSet<Long>()

        private fun pending(id: Long) = id in filled && id !in answered
        private fun known(id: Long) = status[id] == FillStatus.KNOWN

        private fun due(card: Card, before: Long) = card.state == CardState.REVIEW && card.dueAt < before

        /** The morning's queue at [now]: fixed cards, then the fill's first reviews the room takes. */
        fun morning(now: Long): Morning {
            val end = clock.startOf(clock.dayOf(now) + 1)
            val reviews = recognition.values.filter { due(it, end) && !pending(it.wordId) && !known(it.wordId) } +
                production.values.filter { due(it, end) && !known(it.wordId) }
            val learning = (recognition.values + production.values).filter { it.state.inSteps }
            fun new(filled: Boolean) = production.values.filter { it.state == CardState.NEW && it.dueAt < end && (it.wordId in this.filled) == filled }.sortedBy { it.id }
            val story = new(false).take(NEW_PER_DAY)
            val fillNew = new(true)
            val waiting = recognition.values.filter { due(it, end) && pending(it.wordId) }.sortedWith(compareBy({ it.dueAt }, { it.id }))
            val fixed = reviews.size + learning.size + story.size
            val offer = ReviewBudget.fill(ReviewBudget.room(fixed), waiting.size, 0, fillNew.size, 0, ReviewBudget.productionCap(filled.count(::pending)))
            val fill = waiting.take(offer.reviews) + fillNew.take(offer.production)
            return Morning(reviews + story + fill + learning, fixed, fill.size, waiting.size - offer.reviews)
        }

        /** Answer [cards] at [now], and every learning step they lead to before the day ends. */
        fun study(cards: List<Card>, now: Long) {
            val end = clock.startOf(clock.dayOf(now) + 1)
            var t = now
            val queue = ArrayDeque(cards.map { it.id to (it.direction == Direction.RECOGNITION) to it.wordId })
            while (queue.isNotEmpty()) {
                val (key, word) = queue.removeFirst()
                val card = (if (key.second) recognition else production).getValue(word)
                t = maxOf(t, card.dueAt.takeIf { card.state.inSteps } ?: t)
                val after = answer(card, t)
                t += 10_000
                if (after.state.inSteps && after.dueAt < end) queue.addLast(key to word)
            }
        }

        private fun answer(card: Card, now: Long): Card {
            val word = card.wordId
            val first = card.direction == Direction.RECOGNITION && pending(word)
            val settles = first && word !in status
            val correct = random.nextInt(9) != 0
            // The front hides the reading from known on, so that answer is bare, and lets a held reading go.
            val bare = card.direction == Direction.RECOGNITION && progress.getValue(word).mastery >= MasteryRules.HIDE_AT
            val a = reviewer.answer(card, progress.getValue(word), correct, now, random, filled = settles, bare = bare)
            if (settles) status[word] = FillStatus.answered(correct)
            if (first) answered += word
            save(a, now)
            answers++
            return a.card
        }

        private fun save(a: Answer, now: Long) {
            if (a.card.direction == Direction.RECOGNITION) recognition[a.card.wordId] = a.card else production[a.card.wordId] = a.card
            progress[a.card.wordId] = a.progress
            if (a.unlockedProduction) unlock(a.card.wordId, now)
        }

        private fun unlock(word: Long, now: Long) {
            production.getOrPut(word) { Card(nextCard++, word, Direction.PRODUCTION, dueAt = reviewer.productionDue(now)) }
        }

        /**
         * A finished chapter at [now]: it uses [used] words, brings in [bringsIn] filled words and
         * [newWords] new ones, and you looked up [lookedUp]. As the app's `Repository.readWords` does.
         */
        fun read(used: Set<Long>, bringsIn: Set<Long>, lookedUp: Set<Long>, newWords: Int, now: Long) {
            val today = clock.dayOf(now)
            for (word in used + bringsIn + lookedUp) {
                var card = recognition[word] ?: continue
                var p = progress.getValue(word)
                val level = word in filled
                val before = status[word]
                val after = if (level) FillStatus.read(before, word in lookedUp, word in bringsIn) else null
                val stillFill = level && (after != FillStatus.ORDINARY || pending(word))
                if (level && after != before) {
                    status[word] = FillStatus.ORDINARY
                    val tomorrow = clock.startOf(today + 1)
                    if (word in lookedUp && card.state == CardState.REVIEW && card.dueAt > tomorrow) card = card.copy(dueAt = tomorrow).also { recognition[word] = it }
                    reviewer.meet(card, p)?.let { p = it; progress[word] = it; unlock(word, now) }
                }
                if (word in lookedUp) continue
                if (reviewer.readCounts(card, now)) save(reviewer.read(card, p, now, random, stillFill), now)
                else if (!stillFill) reviewer.meet(card, p)?.let { progress[word] = it; unlock(word, now) }
            }
            repeat(newWords) {
                val id = nextStoryWord++
                recognition[id] = reviewer.introduce(Card(nextCard++, id, Direction.RECOGNITION), now)
                progress[id] = WordProgress(id)
                storyWords += id
            }
        }

        /** Words a chapter uses: filled words, the common ones most, and recent story words. */
        fun chapterWords(fillSize: Int): Set<Long> {
            val words = HashSet<Long>()
            repeat(FILLED_PER_CHAPTER) {
                // Zipf-like: rank r drawn with weight about 1/r.
                val r = Math.exp(random.nextDouble() * Math.log(fillSize.toDouble())).toLong() - 1
                words += r.coerceIn(0, fillSize - 1L)
            }
            words += storyWords.takeLast(30).filter { random.nextBoolean() }
            return words
        }
    }

    /** A morning: every card it opens with, how many keep their schedule, the fill's, and the fill's left waiting. */
    private data class Morning(val cards: List<Card>, val fixed: Int, val fill: Int, val pile: Int) {
        val total get() = cards.size
    }

    private data class Day(val due: Int, val answers: Int, val fill: Int, val pile: Int)

    /** [days] days of an N5 learner with a fill of [words] words, reading three chapters a day. */
    private fun month(seed: Int, days: Int = 28, words: Int = 800): List<Day> {
        val random = Random(seed)
        val learner = Learner(random)
        learner.fill(words, clock.startOf(start - 1) + 12 * HOUR)
        var homes = 0L
        return (0 until days).map { d ->
            val morning = clock.startOf(start + d) + 6 * HOUR
            learner.answers = 0
            val queue = learner.morning(morning)
            learner.study(queue.cards, morning)
            // Three chapters, each bringing in two N5 words the fill holds, about one new word, and one look-up a day.
            val read = morning + 3 * HOUR
            repeat(3) { c ->
                val bringsIn = setOf(homes++, homes++).map { (it * 7919) % words }.toSet()
                val lookedUp = if (c == 0) setOf(random.nextLong(words.toLong())) else emptySet()
                learner.read(learner.chapterWords(words), bringsIn, lookedUp, newWords = if (random.nextInt(3) < 2) 1 else 0, now = read + c * HOUR)
            }
            // Whatever the chapters made due: the new words' first steps.
            val afternoon = read + 4 * HOUR
            learner.study(learner.recognition.values.filter { it.state.inSteps && it.dueAt < clock.startOf(start + d + 1) }, afternoon)
            Day(queue.total, learner.answers, queue.fill, queue.pile)
        }
    }

    /** Each week's average and highest due at the start of the day, answers a day, and the pile at its end. */
    private fun weeks(days: List<Day>): List<String> = days.chunked(7).mapIndexed { i, w ->
        "week ${i + 1}: due at start %.1f (max %d), answers %.1f, pile at the end %d".format(
            w.sumOf { it.due } / 7.0, w.maxOf { it.due }, w.sumOf { it.answers } / 7.0, w.last().pile,
        )
    }

    @Test
    fun `an N5 learner's month stays near 30 cards a day and the fill's pile stays small`() {
        val days = month(seed = 1)
        val table = weeks(days).joinToString("\n")
        println(table)
        println(days.mapIndexed { i, d -> "day ${i + 1}: due ${d.due}, answers ${d.answers}, fill ${d.fill}, pile ${d.pile}" }.joinToString("\n"))
        // Days stay at or under about 30 through week four, and the fill's first reviews keep up: before
        // (#822's first take), days ran 34 to 53 from day 14 and 39 first reviews were held back by day 28.
        assertTrue(days.all { it.due <= ReviewBudget.PER_DAY + ReviewBudget.FLOOR + 2 }, table)
        assertTrue(days.take(21).all { it.pile <= ReviewBudget.FLOOR }, table)
        assertTrue(days.maxOf { it.pile } <= 4 * ReviewBudget.FLOOR, table)
    }

    @Test
    fun `other seeds' months stay near 30 too`() {
        val months = (2..11).associateWith { month(it) }
        for ((seed, days) in months) println("seed $seed: " + weeks(days).joinToString(" | "))
        for ((seed, days) in months) {
            val table = "seed $seed: " + weeks(days).joinToString("\n")
            assertTrue(days.all { it.due <= ReviewBudget.PER_DAY + ReviewBudget.FLOOR + 5 }, table)
            assertTrue(days.takeLast(7).sumOf { it.due } <= 7 * (ReviewBudget.PER_DAY + ReviewBudget.FLOOR + 1), table)
            assertTrue(days.take(21).all { it.pile <= 2 * ReviewBudget.FLOOR }, table)
            assertTrue(days.maxOf { it.pile } <= 5 * ReviewBudget.FLOOR, table)
        }
    }

    companion object {
        private const val HOUR = 3_600_000L
        private const val NEW_PER_DAY = 20
        private const val FILLED_PER_CHAPTER = 60
    }
}
