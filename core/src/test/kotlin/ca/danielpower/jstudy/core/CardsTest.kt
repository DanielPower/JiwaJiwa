package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CardsTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `stored values map back to the same enum`() {
        for (d in Direction.entries) assertEquals(d, Direction.of(d.value))
        for (s in CardState.entries) assertEquals(s, CardState.of(s.value))
        assertFailsWith<NoSuchElementException> { Direction.of(9) }
        assertFailsWith<NoSuchElementException> { CardState.of(9) }
        assertEquals(listOf(CardState.LEARNING, CardState.RELEARNING), CardState.entries.filter { it.inSteps })
    }

    @Test
    fun `mastery rises with stability and the inverse agrees`() {
        var last = 0
        var s = 0.5
        while (s < 200) {
            val m = MasteryRules.fromStability(s)
            assertTrue(m >= last, "mastery fell at stability $s")
            assertTrue(m in 0..MasteryRules.MAX)
            last = m
            s += 0.25
        }
        var lastDays = 0
        for (m in -5..105) {
            val days = MasteryRules.stabilityDays(m)
            assertTrue(days >= lastDays, "days fell at mastery $m")
            lastDays = days
        }
        assertEquals(MasteryRules.stabilityDays(0), MasteryRules.stabilityDays(-5))
        assertEquals(MasteryRules.stabilityDays(100), MasteryRules.stabilityDays(105))
    }

    @Test
    fun `a chapter's new words leave out words known, imported or filled in from your level, and names`() {
        val now = at("2026-10-10T20:00")
        fun card(id: Long) = Card(id = id, wordId = id, direction = Direction.RECOGNITION)
        val cards = listOf(
            reviewer.markKnown(card(1), WordProgress(1), 50, now, Random(1)).card,
            reviewer.markKnown(card(2), WordProgress(2), 50, now, Random(1), StartSource.IMPORT).card,
            reviewer.markKnownFor(card(3), WordProgress(3), 15, 30, now).card,
            reviewer.introduce(card(4), now),
            card(5),
        ).associateBy { it.wordId }
        val needs = StepNeeds((1L..6L).map { StepWord(it, "w$it") } + StepWord(null, "ユキ"), 100, emptySet(), emptySet())
        val gap = StoryPath.gap(needs, { id -> cards[id].let { StoryPath.started(it?.state, false) } }, emptySet())
        // 4 was started by a story; 5 has a card not started yet, 6 none.
        assertEquals(listOf(5L, 6L, null), gap.words.map { it.wordId })
        assertEquals(2, gap.newWords)
        assertTrue(StoryPath.started(CardState.NEW, suspended = true), "a suspended word isn't new either")
    }

    @Test
    fun `marking a word known at any mastery gives a card with that mastery`() {
        val now = at("2026-10-10T20:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        for (m in 0..MasteryRules.MAX) {
            val known = reviewer.markKnown(card, WordProgress(7), m, now, Random(1))
            assertEquals(m, known.progress.mastery)
            assertEquals(m, MasteryRules.fromStability(known.card.stability), "stability disagrees at mastery $m")
        }
    }

    /** A Japanese → English card in review at [mastery], last answered a stability ago so it's due today. */
    private fun knownFor(mastery: Int, now: Long, startSource: StartSource = StartSource.STORY): Pair<Card, WordProgress> {
        val stability = MasteryRules.stabilityFor(mastery)
        val last = now - (stability * 86_400_000).toLong()
        val card = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = stability, difficulty = 5.0,
            lastReviewAt = last, dueAt = clock.startOf(clock.dayOf(now)), reps = 6, startSource = startSource,
        )
        return card to WordProgress(7, mastery = mastery, productionUnlocked = mastery >= MasteryRules.PRODUCTION_AT)
    }

    @Test
    fun `one wrong takes about a third off a word's mastery, not all of it`() {
        // #2048: FSRS's post-lapse stability took a word at 63 to 6. The schedule still starts it over; the number doesn't.
        val now = at("2026-10-14T12:00")
        for ((before, after) in listOf(20 to 13, 40 to 27, 63 to 42, 90 to 60)) {
            val (card, progress) = knownFor(before, now)
            val missed = reviewer.answer(card, progress, correct = false, now = now)
            assertEquals(after, missed.progress.mastery, "one Wrong at $before")
            assertEquals(after, missed.log.masteryAfter)
            assertEquals(CardState.RELEARNING, missed.card.state, "the card still comes back soon")
            assertTrue(MasteryRules.fromStability(missed.card.stability) < after, "scheduling still takes FSRS's stability")
        }
    }

    @Test
    fun `two wrongs in a row fall further, and a right after a drop never lowers it`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now)
        val first = reviewer.answer(card, progress, correct = false, now = now)
        val second = reviewer.answer(first.card, first.progress, correct = false, now = now + 10 * 60_000)
        assertEquals(42, first.progress.mastery)
        assertEquals(28, second.progress.mastery)
        // Its relearning step's Right leaves stability under what 42 means: the number waits for it to catch up.
        val right = reviewer.answer(first.card, first.progress, correct = true, now = now + 10 * 60_000)
        assertTrue(MasteryRules.fromStability(right.card.stability) < 42)
        assertEquals(42, right.progress.mastery)
        // So does a read.
        val later = at("2026-10-16T12:00")
        assertEquals(42, reviewer.read(right.card, right.progress, later).progress.mastery)
        // Once stability passes it, mastery follows stability again.
        var a = right
        var t = later
        while (MasteryRules.fromStability(a.card.stability) <= 42) {
            t = maxOf(a.card.dueAt, t) + 3_600_000
            a = reviewer.answer(a.card, a.progress, correct = true, now = t)
            assertTrue(a.progress.mastery >= 42)
        }
        assertEquals(MasteryRules.fromStability(a.card.stability), a.progress.mastery)
    }

    @Test
    fun `a wrong never unlocks the english to japanese card, which still needs 70`() {
        val now = at("2026-10-14T12:00")
        for (before in listOf(69, 70, 90, 100)) {
            val (card, progress) = knownFor(before, now)
            val locked = progress.copy(productionUnlocked = false)
            val missed = reviewer.answer(card, locked, correct = false, now = now)
            assertTrue(missed.progress.mastery < MasteryRules.PRODUCTION_AT, "a Wrong at $before")
            assertFalse(missed.unlockedProduction)
            assertFalse(missed.progress.productionUnlocked)
        }
        assertEquals(70, MasteryRules.PRODUCTION_AT)
    }

    @Test
    fun `a wrong that leaves a word known holds its reading, and one that leaves it seen shows it by mastery`() {
        // #2021: a Wrong brings furigana back, whatever the number.
        val now = at("2026-10-14T12:00")
        val (high, highProgress) = knownFor(63, now)
        val held = reviewer.answer(high, highProgress, correct = false, now = now)
        assertEquals(42, held.progress.mastery)
        assertTrue(held.card.readingHeld)
        val (low, lowProgress) = knownFor(50, now)
        val seen = reviewer.answer(low, lowProgress, correct = false, now = now)
        assertTrue(seen.progress.mastery < MasteryRules.HIDE_AT)
        assertEquals(FuriganaMode.SHOWN, MasteryRules.furigana(seen.progress.mastery))
    }

    @Test
    fun `a filled word's first wrong drops to what fsrs says, as the level only guessed it`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now, StartSource.LEVEL)
        val filled = card.copy(reps = 0)
        val missed = reviewer.answer(filled, progress, correct = false, now = now)
        assertEquals(MasteryRules.fromStability(missed.card.stability), missed.progress.mastery)
        assertTrue(missed.progress.mastery < 20)
        // Once ordinary (answered), a Wrong is a setback like any other.
        val ordinary = reviewer.answer(card, progress, correct = false, now = now, filled = false)
        assertEquals(42, ordinary.progress.mastery)
    }

    @Test
    fun `a bare right lets a story hide the reading, a bare wrong holds it, and a right with it shown changes nothing past known`() {
        val now = at("2026-10-14T12:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 8.0, difficulty = 5.0, lastReviewAt = at("2026-10-06T12:00"), dueAt = at("2026-10-14T04:00"))
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(8.0))
        assertTrue(progress.mastery >= MasteryRules.HIDE_AT)
        val held = card.copy(readingHeld = true)
        assertFalse(reviewer.answer(held, progress, correct = true, now = now, bare = true).card.readingHeld)
        assertTrue(reviewer.answer(card, progress, correct = false, now = now, bare = true).card.readingHeld)
        assertFalse(reviewer.answer(card, progress, correct = true, now = now).card.readingHeld)
        assertTrue(reviewer.answer(held, progress, correct = true, now = now).card.readingHeld)
        // A Wrong with the reading shown that leaves the word below known holds nothing: its mastery shows the reading (#2021).
        assertFalse(reviewer.answer(card, progress, correct = false, now = now).card.readingHeld)
        // An English → Japanese card holds nothing of its own: its Right frees the Japanese → English card's ([Reviewer.freesReading]).
        assertTrue(reviewer.answer(held.copy(direction = Direction.PRODUCTION), progress, correct = true, now = now, bare = true).card.readingHeld)
    }

    @Test
    fun `an english to japanese right frees a held reading, and nothing else does it without testing the reading`() {
        // #1415: below 40 the Japanese → English card always shows the reading, so a reviewer's words all crossed held,
        // and only that card's next review, an interval on, freed them. The English → Japanese card comes the next day.
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION)
        assertTrue(reviewer.freesReading(production, correct = true))
        assertFalse(reviewer.freesReading(production, correct = false))
        assertFalse(reviewer.freesReading(production.copy(direction = Direction.RECOGNITION), correct = true))
    }

    @Test
    fun `an english to japanese miss brings the japanese to english card due at the next rollover, once, and changes no mastery`() {
        // #1751: a word missed only that way kept its furigana hidden however often it was missed (来年 at 77).
        val now = at("2026-10-14T12:00")
        val tomorrow = clock.startOf(clock.dayOf(now) + 1)
        val stability = MasteryRules.stabilityFor(77)
        val recognition = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = stability, difficulty = 5.0,
            lastReviewAt = at("2026-10-01T12:00"), dueAt = clock.startOf(clock.dayOf(now) + 20),
        )
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION, state = CardState.REVIEW, stability = 3.0, difficulty = 5.0, lastReviewAt = at("2026-10-11T12:00"))
        val progress = WordProgress(7, mastery = 77, productionUnlocked = true)

        val missed = reviewer.answer(production, progress, correct = false, now = now)
        assertEquals(progress, missed.progress)
        val retest = reviewer.retest(production, correct = false, recognition = recognition, now = now)!!
        assertEquals(tomorrow, retest.dueAt)
        assertEquals(recognition.copy(dueAt = tomorrow), retest)
        // A second miss before the rollover, or later that evening, changes nothing more.
        assertNull(reviewer.retest(production, correct = false, recognition = retest, now = at("2026-10-14T23:30")))
        assertNull(reviewer.retest(production, correct = false, recognition = retest, now = at("2026-10-15T02:00")))
        // A Right, or a miss on the Japanese → English card itself, moves nothing.
        assertNull(reviewer.retest(production, correct = true, recognition = recognition, now = now))
        assertNull(reviewer.retest(recognition, correct = false, recognition = recognition, now = now))
        // Already due today or by the rollover, or in its steps: left alone, never brought into the same day.
        assertNull(reviewer.retest(production, correct = false, recognition = recognition.copy(dueAt = clock.startOf(clock.dayOf(now))), now = now))
        assertNull(reviewer.retest(production, correct = false, recognition = recognition.copy(dueAt = tomorrow), now = now))
        val learning = recognition.copy(state = CardState.RELEARNING, step = 0, dueAt = now + 10 * 60_000)
        assertNull(reviewer.retest(production, correct = false, recognition = learning, now = now))
        assertNull(reviewer.retest(production, correct = false, recognition = learning.copy(state = CardState.LEARNING), now = now))
        // After Study more, a card due within its pull is in today's queue, so the retest goes past it.
        assertEquals(clock.startOf(clock.dayOf(now) + 2), reviewer.retest(production, correct = false, recognition = recognition, now = now, extraDays = 1)!!.dueAt)
        // A miss before the 4am rollover is on the day before: its retest is at 4am that morning, the next study day.
        val late = at("2026-10-15T02:00")
        assertEquals(at("2026-10-15T04:00"), reviewer.retest(production, correct = false, recognition = recognition, now = late)!!.dueAt)
    }

    @Test
    fun `an english to japanese right answers the japanese to english card too, logged apart, and frees its reading`() {
        // #1820: both cards climbed their own ladders, so a word known both ways came up about twice as often.
        val now = at("2026-10-14T12:00")
        val recognition = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 10.0, difficulty = 5.0,
            lastReviewAt = at("2026-10-06T12:00"), dueAt = at("2026-10-16T04:00"), readingHeld = true, heldAt = at("2026-10-06T12:00"),
        )
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION, state = CardState.REVIEW, stability = 3.0, difficulty = 5.0, lastReviewAt = at("2026-10-11T12:00"))
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(10.0), productionUnlocked = true)

        val produced = reviewer.produced(production, correct = true, recognition = recognition, progress = progress, now = now)!!
        val answered = reviewer.answer(recognition, progress, correct = true, now = now)
        assertEquals(answered.card.stability, produced.card.stability, "the same as a Right on the card itself")
        assertEquals(answered.progress.mastery, produced.progress.mastery)
        assertTrue(produced.progress.mastery > progress.mastery)
        assertEquals(LogKind.PRODUCED, produced.log.kind)
        assertEquals(recognition.id, produced.log.cardId)
        assertFalse(produced.card.readingHeld)
        assertNull(produced.card.heldAt)
        assertTrue(produced.card.dueAt > recognition.dueAt, "never sooner")
        assertFalse(produced.unlockedProduction)

        // A Wrong is the retest's (#1751); a card in its steps, or a Japanese → English answer, is left alone.
        assertNull(reviewer.produced(production, correct = false, recognition = recognition, progress = progress, now = now))
        assertNull(reviewer.produced(production, correct = true, recognition = recognition.copy(state = CardState.RELEARNING, step = 0), progress = progress, now = now))
        assertNull(reviewer.produced(recognition, correct = true, recognition = recognition, progress = progress, now = now))
        assertEquals(LogKind.PRODUCED, LogKind.of(3))
    }

    @Test
    fun `a right on an english to japanese card's steps answers only that card, so the miss's retest stands`() {
        // #2103: コーヒー's English → Japanese miss brought its Japanese → English card due the next morning, and the step's
        // Right a minute later, with the answer just shown, answered that card too: 35.6 days grew to 86, and no retest.
        val now = at("2026-10-14T12:00")
        val tomorrow = clock.startOf(clock.dayOf(now) + 1)
        val recognition = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 35.6, difficulty = 2.1,
            lastReviewAt = at("2026-09-30T12:00"), dueAt = clock.startOf(clock.dayOf(now) + 25), startSource = StartSource.STORY,
        )
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION, state = CardState.REVIEW, stability = 15.9, difficulty = 2.1, lastReviewAt = at("2026-09-30T12:00"))
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(35.6), productionUnlocked = true)

        val missed = reviewer.answer(production, progress, correct = false, now = now)
        assertEquals(CardState.RELEARNING, missed.card.state)
        val retest = reviewer.retest(production, correct = false, recognition = recognition, now = now)!!
        assertEquals(tomorrow, retest.dueAt)
        val step = missed.card.dueAt
        val stepRight = reviewer.answer(missed.card, missed.progress, correct = true, now = step, recognition = retest)
        assertEquals(CardState.REVIEW, stepRight.card.state)
        assertNull(reviewer.produced(missed.card, correct = true, recognition = retest, progress = missed.progress, now = step))
        assertEquals(35.6, retest.stability, "at the old stability, not grown")

        // Nor does it free a held reading: a bare test is due for that.
        assertFalse(reviewer.freesReading(missed.card, correct = true))

        // So does a new card's: its miss takes the steps, and their Right is a minute after the answer was shown.
        val fresh = Card(id = 3, wordId = 7, direction = Direction.PRODUCTION)
        val first = reviewer.answer(fresh, progress, correct = false, now = now, recognition = recognition).card
        assertEquals(CardState.LEARNING, first.state)
        assertNull(reviewer.produced(first, correct = true, recognition = recognition, progress = progress, now = first.dueAt))
        assertFalse(reviewer.freesReading(first, correct = true))
        // A Right from review, and a new card's first Right, seeded or not (#793), still answer it (#1820).
        assertNotNull(reviewer.produced(production, correct = true, recognition = recognition, progress = progress, now = now))
        assertNotNull(reviewer.produced(fresh, correct = true, recognition = recognition, progress = progress, now = now))
        assertNotNull(reviewer.produced(fresh, correct = true, recognition = recognition.copy(startSource = StartSource.LEVEL), progress = progress, now = now))
    }

    @Test
    fun `a new english to japanese card's first right starts in review from half its word's japanese to english stability`() {
        // #1820 (3c): the word is known by then, so its steps and first short intervals asked again what reading had shown.
        val now = at("2026-10-14T12:00")
        val recognition = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 12.0, difficulty = 4.2)
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION)
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(12.0), productionUnlocked = true)

        val right = reviewer.answer(production, progress, correct = true, now = now, recognition = recognition)
        assertEquals(CardState.REVIEW, right.card.state)
        assertEquals(6.0, right.card.stability)
        assertEquals(4.2, right.card.difficulty)
        assertEquals(clock.startOf(clock.dayOf(now) + Fsrs().nextInterval(6.0)), right.card.dueAt)
        assertEquals(clock.dayOf(now), right.card.introducedDay)
        assertEquals(1, right.card.reps)
        assertEquals(progress, right.progress, "mastery follows the Japanese → English card")
        assertEquals(CardState.NEW, right.log.stateBefore)
        assertEquals(CardState.REVIEW, right.log.stateAfter)
        assertEquals(LogKind.ANSWER, right.log.kind)

        // Never less than a new card's own first Right gives, as a lapsed word's stability may be small.
        val lapsed = reviewer.answer(production, progress, correct = true, now = now, recognition = recognition.copy(stability = 0.5))
        val plain = reviewer.answer(production, progress, correct = true, now = now)
        assertEquals(plain.card.stability, lapsed.card.stability)

        // A miss takes the learning steps, as before; so does a word whose Japanese → English card is in its own.
        assertEquals(CardState.LEARNING, reviewer.answer(production, progress, correct = false, now = now, recognition = recognition).card.state)
        val relearning = recognition.copy(state = CardState.RELEARNING, step = 0)
        assertEquals(CardState.LEARNING, reviewer.answer(production, progress, correct = true, now = now, recognition = relearning).card.state)
        // A word your level, an import or "I know this" started has a guessed stability: its card takes the steps (#793).
        for (source in listOf(StartSource.LEVEL, StartSource.IMPORT, StartSource.KNOWN)) {
            assertEquals(CardState.LEARNING, reviewer.answer(production, progress, correct = true, now = now, recognition = recognition.copy(startSource = source)).card.state)
        }
        // Only a new card: one in its steps goes on through them.
        val stepped = reviewer.answer(production, progress, correct = false, now = now, recognition = recognition).card
        assertEquals(CardState.LEARNING, reviewer.answer(stepped, progress, correct = true, now = stepped.dueAt, recognition = recognition).card.state)
    }

    @Test
    fun `an english to japanese miss leaves the word's furigana, and a miss on the japanese to english card it brings due shows it again`() {
        val now = at("2026-10-14T12:00")
        val word = ReadingWord("来年", "来年", "らいねん", WordKind.WORD, 7, emptyList(), listOf(Ruby("来年", "らいねん")))
        val met = ReadingsMet(emptySet(), mapOf(7L to listOf(Ruby("来年", "らいねん"))))
        fun shows(progress: WordProgress, card: Card) = Furigana.shows(word, progress.mastery, isNew = false, readings = met, held = card.readingHeld)
        val stability = MasteryRules.stabilityFor(77)
        val recognition = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = stability, difficulty = 5.0,
            lastReviewAt = at("2026-10-01T12:00"), dueAt = clock.startOf(clock.dayOf(now) + 20),
        )
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION, state = CardState.REVIEW, stability = 3.0, difficulty = 5.0, lastReviewAt = at("2026-10-11T12:00"))
        val progress = WordProgress(7, mastery = 77, productionUnlocked = true)
        assertFalse(shows(progress, recognition))

        val missed = reviewer.answer(production, progress, correct = false, now = now)
        val due = reviewer.retest(production, correct = false, recognition = recognition, now = now)!!
        assertFalse(shows(missed.progress, due), "an English → Japanese miss changes no furigana")
        assertFalse(due.readingHeld)

        // The next morning it's due, and a bare miss there brings the reading back as any miss does.
        val morning = at("2026-10-15T09:00")
        assertTrue(due.dueAt <= morning)
        val wrong = reviewer.answer(due, missed.progress, correct = false, now = morning, bare = true)
        // 77 falls to 51 (#2048), still known, so the miss holds the reading.
        assertEquals(51, wrong.progress.mastery)
        assertTrue(wrong.card.readingHeld)
        assertTrue(shows(wrong.progress, wrong.card))
        // A Right there is an ordinary review, with no penalty.
        val right = reviewer.answer(due, missed.progress, correct = true, now = morning, bare = true)
        assertTrue(right.progress.mastery >= MasteryRules.HIDE_AT)
        assertFalse(shows(right.progress, right.card))
    }

    @Test
    fun `a hold remembers when it was set, so a story lets it go 4 days on`() {
        val now = at("2026-10-14T12:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 5.0, difficulty = 5.0, lastReviewAt = at("2026-10-09T12:00"))
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(5.0))
        val across = reviewer.answer(card, progress, correct = true, now = now)
        assertTrue(across.card.readingHeld)
        assertEquals(now, across.card.heldAt)
        // A Right with the reading shown past 40 keeps the hold and its time; a bare miss starts it again; a bare Right clears it.
        val later = at("2026-10-16T12:00")
        assertEquals(now, reviewer.answer(across.card, across.progress, correct = true, now = later).card.heldAt)
        assertEquals(later, reviewer.answer(across.card, across.progress, correct = false, now = later, bare = true).card.heldAt)
        assertNull(reviewer.answer(across.card, across.progress, correct = true, now = later, bare = true).card.heldAt)
        assertEquals(4 * 24 * 3_600_000L, Reviewer.HOLD_MILLIS)
    }

    @Test
    fun `a right with the reading shown that takes a word past known holds it for a bare test`() {
        val now = at("2026-10-14T12:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = 5.0, difficulty = 5.0, lastReviewAt = at("2026-10-09T12:00"))
        val progress = WordProgress(7, mastery = MasteryRules.fromStability(5.0))
        assertTrue(progress.mastery < MasteryRules.HIDE_AT)
        val right = reviewer.answer(card, progress, correct = true, now = now)
        assertTrue(right.progress.mastery >= MasteryRules.HIDE_AT)
        assertTrue(right.card.readingHeld)
        // A bare Right across the line holds nothing: the card tested it bare.
        assertFalse(reviewer.answer(card, progress, correct = true, now = now, bare = true).card.readingHeld)
    }

    @Test
    fun `reading a word past known never holds its reading, and clears a hold when it crosses`() {
        var card = Card(1, 7, Direction.RECOGNITION, CardState.REVIEW, stability = 1.0, difficulty = 5.0, readingHeld = true)
        var progress = WordProgress(7, MasteryRules.fromStability(1.0))
        var now = at("2026-10-14T12:00")
        while (progress.mastery < MasteryRules.HIDE_AT) {
            val wasUnder = progress.mastery
            val read = reviewer.read(card, progress, now)
            card = read.card
            progress = read.progress
            assertEquals(progress.mastery < MasteryRules.HIDE_AT, card.readingHeld, "read from $wasUnder")
            now = card.dueAt + 1
        }
        val past = reviewer.read(card.copy(readingHeld = true), progress, now)
        assertTrue(past.card.readingHeld, "a read already past known doesn't cross")
    }

    @Test
    fun `a word marked known, imported or filled in by level isn't held`() {
        val now = at("2026-10-10T20:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION, readingHeld = true)
        assertFalse(reviewer.markKnown(card, WordProgress(7), 50, now, Random(1)).card.readingHeld)
        assertFalse(reviewer.markKnown(card, WordProgress(7), 50, now, Random(1), StartSource.IMPORT).card.readingHeld)
        assertFalse(reviewer.markKnownFor(card, WordProgress(7), 15, 3, now).card.readingHeld)
    }

    @Test
    fun `reading a due word in a story raises mastery less than a right answer`() {
        val now = at("2026-10-14T12:00")
        val card = Card(1, 7, Direction.RECOGNITION, CardState.REVIEW, stability = 10.0, difficulty = 5.0,
            dueAt = now - 1, lastReviewAt = at("2026-10-04T12:00"), reps = 3)
        val progress = WordProgress(7, MasteryRules.fromStability(10.0))
        val read = reviewer.read(card, progress, now)
        val right = reviewer.answer(card, progress, true, now)
        assertTrue(read.log.correct)
        assertEquals(LogKind.READ, read.log.kind, "logged as a read, not an answer")
        assertEquals(LogKind.ANSWER, right.log.kind)
        assertTrue(read.progress.mastery > progress.mastery)
        assertTrue(read.progress.mastery < right.progress.mastery)
        assertTrue(read.card.dueAt < right.card.dueAt)
        assertEquals(5.0, read.card.difficulty, "a read says nothing about how hard the word is")
        val halfway = 10.0 + (right.card.stability!! - 10.0) * Reviewer.READ_SHARE
        assertEquals(halfway, read.card.stability!!, 1e-9)
    }

    @Test
    fun `ten reads, counting the one that starts it, take a new word to known`() {
        val start = at("2026-10-14T12:00")
        var card = reviewer.introduce(Card(1, 7, Direction.RECOGNITION), start)
        var progress = WordProgress(7)
        assertFalse(reviewer.readCounts(card, start + 3_600_000), "not again the day it was started")
        val masteries = mutableListOf(progress.mastery)
        var now = start
        repeat(9) {
            // The next time it can count: the next study day while learning, then whenever it's due.
            now = if (card.state == CardState.LEARNING) clock.startOf(clock.dayOf(now) + 1) + 3_600_000 else card.dueAt
            assertTrue(reviewer.readCounts(card, now))
            val read = reviewer.read(card, progress, now)
            assertEquals(LogKind.READ, read.log.kind)
            card = read.card
            progress = read.progress
            masteries += progress.mastery
        }
        assertEquals(CardState.REVIEW, card.state)
        assertEquals(Fsrs().startingDifficulty(Rating.GOOD), card.difficulty)
        assertTrue(masteries[8] < MasteryRules.HIDE_AT, "nine reads: $masteries")
        assertTrue(masteries[9] >= MasteryRules.HIDE_AT, "ten reads: $masteries")
    }

    @Test
    fun `answers count reps and keep the first study day`() {
        val now = at("2026-10-10T20:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        val first = reviewer.answer(card, WordProgress(7), correct = true, now = now)
        val second = reviewer.answer(first.card, first.progress, correct = true, now = at("2026-10-11T20:00"))
        assertEquals(2, second.card.reps)
        assertEquals(clock.dayOf(now), second.card.introducedDay)
        assertEquals(at("2026-10-11T20:00"), second.card.lastReviewAt)
    }

    @Test
    fun `a word filled in by reading level starts that day, and relearning it doesn't change how`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 40, now)
        val missed = reviewer.answer(known.card, known.progress, correct = false, now = known.card.dueAt)
        assertEquals(CardState.RELEARNING, missed.card.state)
        val relearned = reviewer.answer(missed.card, missed.progress, correct = true, now = missed.card.dueAt)
        assertEquals(clock.dayOf(now), relearned.card.introducedDay)
        assertEquals(StartSource.LEVEL, relearned.card.startSource)
    }

    @Test
    fun `marking a word known starts it today, apart from the day's new words`() {
        val now = at("2026-10-10T20:00")
        val today = clock.dayOf(now)
        val fresh = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        val known = reviewer.markKnown(fresh, WordProgress(7), 50, now, Random(1))
        assertEquals(today, known.card.introducedDay)
        assertEquals(StartSource.KNOWN, known.card.startSource)
        // Logged as a mastery change for the words graph, not as an answer.
        assertEquals(LogKind.KNOWN, known.log.kind)
        assertEquals(0 to 50, known.log.masteryBefore to known.log.masteryAfter)
        assertEquals(today, known.log.day)
        val reviewed = reviewer.answer(known.card, known.progress, correct = true, now = known.card.dueAt)
        assertEquals(today, reviewed.card.introducedDay)
        assertEquals(StartSource.KNOWN, reviewed.card.startSource)

        // Started by a story today, then known: still today's, no longer one of its new words.
        val startedToday = reviewer.introduce(fresh, now)
        assertEquals(StartSource.KNOWN, reviewer.markKnown(startedToday, WordProgress(7), 50, now, Random(1)).card.startSource)

        // Started on an earlier day: that day stays, as one of its new words.
        val earlier = reviewer.introduce(fresh, at("2026-10-01T20:00"))
        val later = reviewer.markKnown(earlier, WordProgress(7), 50, now, Random(1)).card
        assertEquals(earlier.introducedDay, later.introducedDay)
        assertEquals(StartSource.STORY, later.startSource)

        // Imported: dated today too, as an import.
        val imported = reviewer.markKnown(fresh, WordProgress(7), 50, now, Random(1), StartSource.IMPORT).card
        assertEquals(today, imported.introducedDay)
        assertEquals(StartSource.IMPORT, imported.startSource)
        // Imported again a week later: the first import's day stays.
        val again = reviewer.markKnown(imported, WordProgress(7), 70, at("2026-10-17T20:00"), Random(1), StartSource.IMPORT).card
        assertEquals(today, again.introducedDay)
    }

    @Test
    fun `stored start sources map back and only stories and known words are recent`() {
        for (s in StartSource.entries) assertEquals(s, StartSource.of(s.value))
        assertEquals(listOf(StartSource.STORY, StartSource.KNOWN), StartSource.entries.filter { it.recent })
    }

    @Test
    fun `only a miss on a review card counts as a lapse`() {
        val now = at("2026-10-10T20:00")
        val learning = reviewer.answer(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), correct = false, now = now)
        assertEquals(CardState.LEARNING, learning.card.state)
        assertEquals(0, learning.card.lapses)
        assertFalse(learning.log.correct)
        assertEquals(CardState.NEW, learning.log.stateBefore)
        assertEquals(CardState.LEARNING, learning.log.stateAfter)
    }

    @Test
    fun `answers check the card belongs to the word`() {
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        assertFailsWith<IllegalArgumentException> { reviewer.answer(card, WordProgress(8), true, 0) }
        assertFailsWith<IllegalArgumentException> { reviewer.markKnown(card, WordProgress(8), 50, 0, Random(1)) }
        assertFailsWith<IllegalArgumentException> { reviewer.introduce(card.copy(state = CardState.REVIEW), 0) }
    }

    @Test
    fun `marking known for a stability puts the first review on the day given`() {
        val now = at("2026-10-10T20:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        val known = reviewer.markKnownFor(card, WordProgress(7), 15, 40, now)
        assertEquals(15.0, known.card.stability)
        assertEquals(50, known.progress.mastery)
        assertEquals(clock.startOf(clock.dayOf(now) + 40), known.card.dueAt)
    }

    @Test
    fun `a word filled in by level gets no English to Japanese card from its first answer or a read`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 40, now)
        assertFalse(known.unlockedProduction)
        assertFalse(known.progress.productionUnlocked)
        val right = reviewer.answer(known.card, known.progress, correct = true, now = known.card.dueAt)
        assertFalse(right.unlockedProduction)
        assertFalse(right.progress.productionUnlocked)
        val wrong = reviewer.answer(known.card, known.progress, correct = false, now = known.card.dueAt)
        assertFalse(wrong.unlockedProduction)
        assertFalse(reviewer.read(known.card, known.progress, now + 2 * 86_400_000, filled = true).progress.productionUnlocked)
        // An ordinary card, as a story word's, unlocks it the usual way.
        assertTrue(reviewer.answer(known.card, known.progress, correct = true, now = known.card.dueAt, filled = false).unlockedProduction)
    }

    @Test
    fun `a filled word's first answer settles it, and a chapter that brings it in or a look-up makes it ordinary`() {
        assertEquals(FillStatus.KNOWN, FillStatus.answered(correct = true))
        assertEquals(FillStatus.ORDINARY, FillStatus.answered(correct = false))
        assertEquals(FillStatus.KNOWN, FillStatus.read(FillStatus.KNOWN, lookedUp = false, bringsIn = false))
        assertNull(FillStatus.read(null, lookedUp = false, bringsIn = false))
        assertEquals(FillStatus.ORDINARY, FillStatus.read(FillStatus.KNOWN, lookedUp = true, bringsIn = false))
        assertEquals(FillStatus.ORDINARY, FillStatus.read(null, lookedUp = false, bringsIn = true))
        assertEquals(FillStatus.ORDINARY, FillStatus.read(FillStatus.ORDINARY, lookedUp = false, bringsIn = false))
        for (s in FillStatus.entries) assertEquals(s, FillStatus.of(s.value))
    }

    @Test
    fun `a word filled in by level becoming ordinary releases its English to Japanese card, once`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 30, 40, now)
        val met = reviewer.meet(known.card, known.progress)
        assertEquals(true, met?.productionUnlocked)
        assertNull(reviewer.meet(known.card, met!!))
        // Your own level's words (15 days, mastery 50) wait for mastery 70, as a story's do (#1820).
        val own = reviewer.markKnownFor(Card(id = 3, wordId = 9, direction = Direction.RECOGNITION), WordProgress(9), 15, 40, now)
        assertNull(reviewer.meet(own.card, own.progress))
        val low = reviewer.markKnown(Card(id = 2, wordId = 8, direction = Direction.RECOGNITION), WordProgress(8), 20, now, Random(1))
        assertNull(reviewer.meet(low.card, low.progress))
    }

    @Test
    fun `a word filled in by level counts as read before its first review, from the day after the fill, once`() {
        val fill = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 5, fill)
        assertFalse(reviewer.readCounts(known.card, fill + 3_600_000), "not the day it was filled in")
        val now = at("2026-10-12T20:00")
        assertTrue(reviewer.readCounts(known.card, now))
        val read = reviewer.read(known.card, known.progress, now)
        assertEquals(LogKind.READ, read.log.kind)
        assertEquals(1, read.card.reps)
        assertTrue(read.card.stability!! > 15.0)
        assertTrue(read.card.dueAt > known.card.dueAt, "its first review moves back")
        assertFalse(reviewer.readCounts(read.card, now + 86_400_000), "after that, only once it's due")
    }

    @Test
    fun `reading a filled word early never brings a review spread months out forward`() {
        val fill = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 200, fill)
        val read = reviewer.read(known.card, known.progress, at("2026-10-12T20:00"))
        assertEquals(known.card.dueAt, read.card.dueAt)
        assertEquals(known.card.dueAt, read.log.dueAt)
        assertTrue(read.card.stability!! > 15.0)
    }

    @Test
    fun `a word marked known by hand still waits until it's due to count as read`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnown(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 50, now, Random(1))
        assertFalse(reviewer.readCounts(known.card, known.card.dueAt - 1))
    }

    @Test
    fun `marking a word known below the production threshold keeps it locked`() {
        val now = at("2026-10-10T20:00")
        val card = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        val low = reviewer.markKnown(card, WordProgress(7), 20, now, Random(1))
        assertFalse(low.unlockedProduction)
        assertEquals(20, low.progress.mastery)

        val capped = reviewer.markKnown(card, WordProgress(7), 150, now, Random(1))
        assertEquals(100, capped.progress.mastery)
        assertEquals(90.0, capped.card.stability)

        val already = reviewer.markKnown(card, WordProgress(7, productionUnlocked = true), 80, now, Random(1))
        assertFalse(already.unlockedProduction, "reports only a new unlock")
        assertTrue(already.progress.productionUnlocked)
    }

    @Test
    fun `a filled-in word answered right on its first review is known for about a month`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 1, now)
        val reviewAt = known.card.dueAt + 3_600_000
        val day = clock.dayOf(reviewAt)
        // Left to FSRS, a check the next day would bring it back within three weeks.
        val story = reviewer.answer(known.card.copy(startSource = StartSource.STORY), known.progress, correct = true, now = reviewAt)
        assertTrue(story.card.dueAt < clock.startOf(day + 21), "FSRS alone gave ${story.card.stability}")

        val right = reviewer.answer(known.card, known.progress, correct = true, now = reviewAt)
        assertEquals(CardState.REVIEW, right.card.state)
        assertEquals(Reviewer.KNOWN_STABILITY, right.card.stability)
        assertEquals(clock.startOf(day + 29), right.card.dueAt)
        assertEquals(MasteryRules.OFF_AT - 1, right.progress.mastery)
        assertFalse(right.unlockedProduction)
        assertEquals(LogKind.ANSWER, right.log.kind)
        assertEquals(Reviewer.KNOWN_STABILITY to right.card.dueAt, right.log.stabilityAfter to right.log.dueAt)
        assertEquals(50 to 69, right.log.masteryBefore to right.log.masteryAfter)
        // Fuzz spreads it over one to two months (#545), never sooner.
        val fuzzed = reviewer.answer(known.card, known.progress, correct = true, now = reviewAt, fuzz = Random(3))
        assertTrue(clock.dayOf(fuzzed.card.dueAt) - day in 29..58)

        // From there on FSRS takes it further, as usual.
        val next = reviewer.answer(right.card, right.progress, correct = true, now = right.card.dueAt)
        assertTrue(next.card.stability!! > Reviewer.KNOWN_STABILITY)
    }

    @Test
    fun `filled-in words answered right come back spread evenly over one to two months`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 1, now)
        val reviewAt = known.card.dueAt + 3_600_000
        val day = clock.dayOf(reviewAt)
        val fuzz = Random(5)
        val answers = (1..600).map { reviewer.answer(known.card, known.progress, correct = true, now = reviewAt, fuzz = fuzz) }
        val out = answers.map { clock.dayOf(it.card.dueAt) - day }
        // From the month the floor gives to twice that: the level's first reviews, 15 a day for
        // about six weeks, no longer all come back a month on while the rest still arrive.
        assertEquals(29L..58L, out.min()..out.max())
        assertTrue(out.groupingBy { (it - 29) / 6 }.eachCount().values.all { it in 90..150 }, "spread evenly: $out")
        // Only the day moves: still known, not mastered, whenever it comes back.
        assertTrue(answers.all { it.card.stability == Reviewer.KNOWN_STABILITY && it.progress.mastery == MasteryRules.OFF_AT - 1 })
        assertTrue(answers.all { it.log.dueAt == it.card.dueAt })

        // A word that isn't filled in keeps FSRS's own fuzz, a few days either side.
        val story = reviewer.answer(answers.first().card.copy(startSource = StartSource.STORY, dueAt = reviewAt), known.progress, correct = true, now = reviewAt, fuzz = fuzz)
        val plain = reviewer.answer(answers.first().card.copy(startSource = StartSource.STORY, dueAt = reviewAt), known.progress, correct = true, now = reviewAt)
        assertTrue(clock.dayOf(story.card.dueAt) - day in Fsrs().fuzzRange((clock.dayOf(plain.card.dueAt) - day).toInt()))
    }

    @Test
    fun `a filled-in word read in stories before its first review still counts as known when answered right`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 20, now)
        val read = reviewer.read(known.card, known.progress, now + 2 * 86_400_000)
        val right = reviewer.answer(read.card, read.progress, correct = true, now = now + 3 * 86_400_000)
        assertEquals(Reviewer.KNOWN_STABILITY, right.card.stability)
    }

    @Test
    fun `a filled-in word further out than a month keeps what FSRS gives it`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 90, 10, now)
        val right = reviewer.answer(known.card, known.progress, correct = true, now = known.card.dueAt)
        val story = reviewer.answer(known.card.copy(startSource = StartSource.STORY), known.progress, correct = true, now = known.card.dueAt)
        assertEquals(story.card, right.card.copy(startSource = StartSource.STORY))
        assertTrue(right.card.stability!! > 90)
    }

    @Test
    fun `an English to Japanese card goes through its steps, whoever filled in its word, without its Japanese to English card`() {
        val now = at("2026-10-12T20:00")
        val card = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION)
        val progress = WordProgress(7, mastery = 70, productionUnlocked = true)
        // Only an ordinary card has one (#793), so it never jumps to a month as the first review does.
        for (filled in listOf(true, false)) {
            val right = reviewer.answer(card, progress, correct = true, now = now, filled = filled)
            assertEquals(CardState.LEARNING, right.card.state)
            assertEquals(progress, right.progress)
        }
    }

    @Test
    fun `a filled-in word missed first stays on the usual schedule`() {
        val now = at("2026-10-10T20:00")
        val known = reviewer.markKnownFor(Card(id = 1, wordId = 7, direction = Direction.RECOGNITION), WordProgress(7), 15, 3, now)
        val missed = reviewer.answer(known.card, known.progress, correct = false, now = known.card.dueAt)
        assertEquals(CardState.RELEARNING, missed.card.state)
        val relearned = reviewer.answer(missed.card, missed.progress, correct = true, now = missed.card.dueAt)
        assertEquals(CardState.REVIEW, relearned.card.state)
        assertTrue(relearned.card.stability!! < 7, "relearning gave ${relearned.card.stability}")
        // An ordinary card now ([FillStatus.ORDINARY]): its later Right answers climb the usual way too.
        val later = reviewer.answer(relearned.card, relearned.progress, correct = true, now = relearned.card.dueAt, filled = false)
        val usual = reviewer.answer(relearned.card.copy(startSource = StartSource.STORY), relearned.progress, correct = true, now = relearned.card.dueAt)
        assertEquals(usual.card.stability, later.card.stability)

        // So does its English to Japanese card, missed on its first answer.
        val production = Card(id = 2, wordId = 7, direction = Direction.PRODUCTION)
        val progress = WordProgress(7, mastery = 70, productionUnlocked = true)
        val wrong = reviewer.answer(production, progress, correct = false, now = now, filled = true)
        assertEquals(CardState.LEARNING, wrong.card.state)
        var card = wrong.card
        while (card.state == CardState.LEARNING) card = reviewer.answer(card, progress, correct = true, now = card.dueAt, filled = true).card
        assertTrue(card.stability!! < 7, "learning gave ${card.stability}")
    }
}
