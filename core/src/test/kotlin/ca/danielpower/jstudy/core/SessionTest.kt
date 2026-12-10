package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun newCard(id: Long) = Card(id = id, wordId = id, direction = Direction.RECOGNITION)

    @Test
    fun `a first session with only learning cards shows just that count`() {
        assertEquals(listOf(CardCount.LEARNING to 9), CardCount.shown(new = 0, learning = 9, due = 0))
    }

    @Test
    fun `counts above zero show in order, new then learning then due`() {
        assertEquals(listOf(CardCount.NEW to 2, CardCount.DUE to 5), CardCount.shown(new = 2, learning = 0, due = 5))
        assertEquals(
            listOf(CardCount.NEW to 1, CardCount.LEARNING to 2, CardCount.DUE to 3),
            CardCount.shown(new = 1, learning = 2, due = 3),
        )
    }

    @Test
    fun `all three counts show when every one is zero`() {
        assertEquals(
            listOf(CardCount.NEW to 0, CardCount.LEARNING to 0, CardCount.DUE to 0),
            CardCount.shown(new = 0, learning = 0, due = 0),
        )
    }

    private fun review(id: Long) = Card(
        id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.REVIEW,
        stability = 5.0, difficulty = 5.0, lastReviewAt = at("2026-10-05T09:00"),
    )

    @Test
    fun `a sitting's answers left count each learning step a card still has`() {
        val learning = newCard(3).copy(state = CardState.LEARNING, step = 1, dueAt = at("2026-10-05T09:00"))
        val relearning = review(4).copy(state = CardState.RELEARNING, step = 0, dueAt = at("2026-10-05T09:00"))
        val later = newCard(5).copy(state = CardState.LEARNING, step = 0, dueAt = at("2026-10-05T12:00"))
        val s = StudySession(listOf(review(1)), listOf(newCard(2)), listOf(learning, relearning, later))
        // A review 1, a new card its two steps, the learning card its last step, the relearning card its one;
        // not the card due hours on, past the learn-ahead window, which the sitting ends before.
        assertEquals(5, s.asksLeft(at("2026-10-05T09:05")))
    }

    @Test
    fun `a sitting's answers left are what Home's estimate counts with no misses`() {
        // The progress total (#1118) and "About N minutes" (#1114) count the same answers.
        val now = at("2026-10-05T09:05")
        fun learning(id: Long, step: Int, due: String) =
            newCard(id).copy(state = CardState.LEARNING, step = step, dueAt = at(due))
        val relearning = review(9).copy(state = CardState.RELEARNING, step = 0, dueAt = at("2026-10-05T09:00"))
        val s = StudySession(
            listOf(review(1), review(2)),
            listOf(newCard(3)),
            listOf(learning(4, 0, "2026-10-05T09:00"), learning(5, 1, "2026-10-05T09:20"), learning(6, 1, "2026-10-05T13:00"), relearning),
        )
        // As Repository.cardSteps sorts them: step 0 and new are fresh, a later step stepped, the rest settled;
        // card 6, hours off, in none.
        val due = CardsDue(fresh = 2, stepped = 1, settled = 3)
        val sure = SittingPace.DEFAULT.copy(cardMisses = 0.0)
        assertEquals(sure.cardAnswers(due), s.asksLeft(now).toDouble(), 1e-9)
    }

    // ------------------------------------------------------------ clock

    @Test
    fun `every study day starts and ends where dayOf says, through daylight saving changes`() {
        // St. John's springs forward on 2026-03-08 and falls back on 2026-11-01, both at 2am.
        val first = LocalDate.parse("2026-01-01").toEpochDay()
        val last = LocalDate.parse("2026-12-31").toEpochDay()
        for (hour in 0..23) {
            val c = StudyClock(zone, rolloverHour = hour)
            for (day in first..last) {
                val start = c.startOf(day)
                assertEquals(day, c.dayOf(start), "rollover $hour, day ${LocalDate.ofEpochDay(day)}")
                assertEquals(day - 1, c.dayOf(start - 1), "rollover $hour, just before ${LocalDate.ofEpochDay(day)}")
            }
        }
    }

    @Test
    fun `the day the clocks fall back is 25 hours long`() {
        val day = LocalDate.parse("2026-11-01").toEpochDay()
        assertEquals(25 * 3_600_000L, clock.startOf(day) - clock.startOf(day - 1))
        assertEquals(24 * 3_600_000L, clock.startOf(day + 1) - clock.startOf(day))
    }

    @Test
    fun `midnight rollover follows the calendar`() {
        val midnight = StudyClock(zone, rolloverHour = 0)
        assertEquals(LocalDate.parse("2026-10-10").toEpochDay(), midnight.dayOf(at("2026-10-10T00:00")))
        assertEquals(LocalDate.parse("2026-10-09").toEpochDay(), midnight.dayOf(at("2026-10-09T23:59")))
    }

    @Test
    fun `settings reject values the app can't use`() {
        assertFailsWith<IllegalArgumentException> { StudyClock(zone, rolloverHour = 24) }
        assertFailsWith<IllegalArgumentException> { StudySettings(newPerDay = -1) }
        assertFailsWith<IllegalArgumentException> { StudySettings(reviewNudge = -1) }
        assertFailsWith<IllegalArgumentException> { StudySettings(reviewCap = -1) }
        assertFailsWith<IllegalArgumentException> { StudySettings(rolloverHour = -1) }
        StudySettings(newPerDay = 0, reviewNudge = 0, reviewCap = 0, rolloverHour = 0)
    }

    // ------------------------------------------------------------ daily limits

    @Test
    fun `limits never go negative`() {
        val now = at("2026-10-10T20:00")
        val limits = DailyLimits.of(StudySettings(), StudyAhead(), clock, now, newIntroducedToday = 25, reviewsDoneToday = 500)
        assertEquals(0, limits.newCards)
        assertEquals(0, limits.reviews)
    }

    @Test
    fun `the daily limit only suggests, and counts what you'd add`() {
        val pace = Pace(newToday = 18, limit = 20, reviewsDue = 10, reviewNudge = 50)
        assertFalse(pace.nudge)
        assertFalse(pace.over(2))
        assertTrue(pace.over(3))
        assertFalse(pace.over(0), "nothing new never goes over")
        assertTrue(pace.copy(newToday = 20).atLimit)
        assertTrue(pace.copy(reviewsDue = 50).backlog)
        assertFalse(pace.copy(reviewsDue = 500, reviewNudge = 0).backlog, "0 turns the review nudge off")
    }

    @Test
    fun `past the limit a next chapter's label says how many new words it adds`() {
        val pace = Pace(newToday = 20, limit = 20, reviewsDue = 0, reviewNudge = 50)
        assertEquals("Next: 10. Manga · 3 new words", pace.withNew("Next: 10. Manga", 3))
        assertEquals("Next: 10. Manga · 1 new word", pace.withNew("Next: 10. Manga", 1))
        assertEquals("Next: 10. Manga", pace.withNew("Next: 10. Manga", 0), "nothing new needs no count")
        assertEquals("Next: 10. Manga", pace.copy(newToday = 5).withNew("Next: 10. Manga", 3), "within the limit it's left alone")
    }

    @Test
    fun `reviews lead the end page only with a backlog, not for the new-word limit alone`() {
        val pace = Pace(newToday = 25, limit = 20, reviewsDue = 49, reviewNudge = 50)
        assertFalse(pace.reviewsLead)
        assertTrue(pace.copy(reviewsDue = 50).reviewsLead)
        assertFalse(pace.copy(reviewsDue = 500, reviewNudge = 0).reviewsLead, "with the nudge off, Next always leads")
    }

    @Test
    fun `study more stacks within a day and the shift carries over`() {
        val today = clock.dayOf(at("2026-10-10T20:00"))
        val twice = StudyAhead().studyMore(today).studyMore(today)
        assertEquals(2, twice.daysAhead)
        assertEquals(2, twice.extraOn(today))
        assertEquals(0, twice.extraOn(today + 1))

        val tomorrow = twice.studyMore(today + 1)
        assertEquals(3, tomorrow.daysAhead)
        assertEquals(1, tomorrow.extraOn(today + 1), "yesterday's extra days don't carry over")
    }

    // ------------------------------------------------------------ session

    @Test
    fun `interleave handles empty lists`() {
        assertEquals(emptyList(), StudySession.interleave(emptyList<Int>(), emptyList()))
        assertEquals(listOf(1, 2), StudySession.interleave(listOf(1, 2), emptyList()))
        // A tie goes to the first list, so one review lands in the middle of three new cards.
        assertEquals(listOf("n1", "r1", "n2", "n3"), StudySession.interleave(listOf("r1"), listOf("n1", "n2", "n3")))
    }

    private fun order(session: StudySession): List<Long> = buildList {
        while (true) {
            val card = session.next(at("2026-10-10T20:00")) ?: break
            add(card.id)
            session.answered(card.copy(state = CardState.REVIEW), 0)
        }
    }

    @Test
    fun `a shuffled sitting mixes up reviews and new words`() {
        val reviews = (1L..20L).map(::review)
        val words = (21L..30L).map(::newCard)
        val orders = (1..5).map { seed ->
            order(StudySession(reviews, words, emptyList(), random = kotlin.random.Random(seed)))
        }
        for (o in orders) assertEquals((reviews + words).map { it.id }.toSet(), o.toSet())
        assertTrue(orders.any { o -> o.filter { it <= 20 } != reviews.map { it.id } })
        assertTrue(orders.any { o -> o.filter { it in 21..30 } != words.map { it.id } })
        assertTrue(orders.distinct().size > 1)
    }

    @Test
    fun `a shuffled sitting mixes up learning cards each pass, never early or twice in a row`() {
        // Twelve words from a chapter, met in order: their steps fall due in that order.
        val start = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(start) + 1)
        val metOrder = (1L..12L).toList()
        val passes = (1..5).map { seed ->
            val learning = metOrder.map { id ->
                Card(id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = start + id)
            }
            val session = StudySession(listOf(review(20)), emptyList(), learning, random = kotlin.random.Random(seed))
            var now = start + 100
            val shown = mutableListOf<Long>()
            while (true) {
                val card = session.next(now) ?: break
                assertTrue(card.dueAt <= now || session.reviewRemaining == 0, "a learning card waits until due while other cards wait")
                assertTrue(card.dueAt <= now + 20 * 60_000, "never shown before the learn-ahead window")
                assertTrue(shown.lastOrNull() != card.id || session.learningRemaining == 1, "not the same card twice in a row")
                shown += card.id
                // Right on the first pass moves a word on a step, ten minutes out; Right again graduates it.
                val updated = if (card.state == CardState.LEARNING && card.step == 0) {
                    card.copy(step = 1, dueAt = now + 10 * 60_000)
                } else {
                    card.copy(state = CardState.REVIEW, step = null, dueAt = endOfDay + 86_400_000L)
                }
                session.answered(updated, endOfDay)
                now += 10_000
            }
            assertTrue(session.isEmpty())
            val words = shown.filter { it in metOrder }
            words.take(12) to words.drop(12)
        }
        for ((first, second) in passes) {
            assertEquals(metOrder.toSet(), first.toSet())
            assertEquals(metOrder.toSet(), second.toSet())
        }
        assertTrue(passes.any { (first, _) -> first != metOrder }, "the first pass isn't the order they were met")
        assertTrue(passes.any { (first, second) -> second != first }, "the second pass isn't the first again")
        assertTrue(passes.map { it.first }.distinct().size > 1)
    }

    @Test
    fun `an unshuffled sitting takes learning cards by due time`() {
        val now = at("2026-10-10T20:00")
        val learning = (1L..3L).map { id ->
            Card(id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now - 10 + id)
        }
        val session = StudySession(emptyList(), emptyList(), learning.reversed())
        assertEquals(1, session.next(now)!!.id)
    }

    @Test
    fun `counts what's left in the sitting`() {
        val now = at("2026-10-10T20:00")
        val learning = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now + 5 * 60_000)
        val session = StudySession(listOf(review(1), review(2)), listOf(newCard(3)), listOf(learning))
        assertEquals(2, session.reviewRemaining)
        assertEquals(1, session.newRemaining)
        assertEquals(1, session.learningRemaining)
        assertEquals(learning.dueAt, session.nextLearningDue)
    }

    @Test
    fun `waits when the only learning card is due later than the learn-ahead window`() {
        val now = at("2026-10-10T20:00")
        val later = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now + 30 * 60_000)
        val session = StudySession(emptyList(), emptyList(), listOf(later))
        assertNull(session.next(now))
        assertEquals(later.dueAt, session.nextLearningDue)
        assertEquals(9, session.next(now + 11 * 60_000)!!.id)
    }

    @Test
    fun `a learning card isn't shown twice in a row while other cards wait`() {
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val step = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now - 1)
        val session = StudySession(emptyList(), listOf(newCard(1)), listOf(step))

        assertEquals(9, session.next(now)!!.id)
        session.answered(step.copy(dueAt = now - 1), endOfDay)
        assertEquals(1, session.next(now)!!.id)
        session.answered(newCard(1).copy(state = CardState.REVIEW, dueAt = endOfDay), endOfDay)
        // Nothing else is left, so the same card may come back.
        assertEquals(9, session.next(now)!!.id)
    }

    @Test
    fun `a missed last card waits for its step instead of coming straight back`() {
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val reviewer = Reviewer(Fsrs(), clock)
        val card = reviewer.introduce(newCard(1), now - 86_400_000L)
        val session = StudySession(emptyList(), emptyList(), listOf(card))

        val shown = session.next(now)!!
        val missed = reviewer.answer(shown, WordProgress(1), false, now + 5_000)
        session.answered(missed.card, endOfDay)
        // Due again in a minute, inside the learn-ahead window, but it was just shown: the sitting waits.
        assertNull(session.next(now + 6_000))
        assertEquals(missed.card.dueAt, session.nextLearningDue)
        assertEquals(1, session.learningRemaining)

        // Once its step falls due (the wait screen refreshes then), it comes back.
        val back = session.next(missed.card.dueAt)!!
        assertEquals(1, back.id)
        val right = reviewer.answer(back, missed.progress, true, missed.card.dueAt + 5_000)
        session.answered(right.card, endOfDay)
        // A Right that keeps it in learning isn't asked again either: it's left for the next sitting, which ends this one.
        assertTrue(right.card.state.inSteps)
        assertNull(session.next(missed.card.dueAt + 6_000))
        assertTrue(session.isEmpty())
        assertNull(session.nextLearningDue)
        assertEquals(1, session.leftForLater)
    }

    @Test
    fun `a new card answered right as the last card is left for the next sitting`() {
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val reviewer = Reviewer(Fsrs(), clock)
        val session = StudySession(emptyList(), listOf(newCard(1)), emptyList())
        val shown = session.next(now)!!
        session.answered(reviewer.answer(shown, WordProgress(1), true, now).card, endOfDay)
        assertNull(session.next(now + 1_000))
        assertTrue(session.isEmpty())
        assertEquals(1, session.leftForLater)
    }

    @Test
    fun `a new card missed as the last card waits for its step`() {
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val reviewer = Reviewer(Fsrs(), clock)
        val session = StudySession(emptyList(), listOf(newCard(1)), emptyList())
        val shown = session.next(now)!!
        val missed = reviewer.answer(shown, WordProgress(1), false, now).card
        session.answered(missed, endOfDay)
        assertNull(session.next(now + 1_000))
        assertEquals(missed.dueAt, session.nextLearningDue)
        assertEquals(0, session.leftForLater)
    }

    @Test
    fun `a right answer with another learning card further off waits for that card, then asks both`() {
        // Only the last card left is let go: with another still to come, the wait screen shows and both come back.
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val a = Card(id = 1, wordId = 1, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now)
        val b = Card(id = 2, wordId = 2, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now + 30 * 60_000)
        val session = StudySession(emptyList(), emptyList(), listOf(a, b))
        assertEquals(1, session.next(now)!!.id)
        session.answered(a.copy(step = 1, dueAt = now + 10 * 60_000), endOfDay)
        assertNull(session.next(now + 1_000))
        assertEquals(now + 10 * 60_000, session.nextLearningDue)
        assertEquals(0, session.leftForLater)
        assertEquals(1, session.next(now + 10 * 60_000)!!.id)
    }

    @Test
    fun `a missed card comes back after another card when one is there`() {
        val now = at("2026-10-10T20:00")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val a = Card(id = 1, wordId = 1, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now - 1)
        val b = Card(id = 2, wordId = 2, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 1, dueAt = now + 8 * 60_000)
        val session = StudySession(emptyList(), emptyList(), listOf(a, b))

        assertEquals(1, session.next(now)!!.id)
        // Missed: due in a minute, before b, but b goes between.
        session.answered(a.copy(dueAt = now + 60_000), endOfDay)
        assertEquals(2, session.next(now + 1_000)!!.id)
        session.answered(b.copy(state = CardState.REVIEW, step = null, dueAt = endOfDay + 86_400_000L), endOfDay)
        assertEquals(1, session.next(now + 2_000)!!.id, "with another card between, it's taken in the learn-ahead window as before")
    }

    @Test
    fun `a new session shows a learning card in the learn-ahead window at once`() {
        // "Done for now", then Review again: the learner asked, so the card that waited is shown.
        val now = at("2026-10-10T20:00")
        val soon = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now + 60_000)
        assertEquals(9, StudySession(emptyList(), emptyList(), listOf(soon)).next(now)!!.id)
    }

    @Test
    fun `steps that land after the end of the day leave the sitting`() {
        val now = at("2026-10-11T03:50")
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        val card = newCard(1)
        val session = StudySession(emptyList(), listOf(card), emptyList())
        session.next(now)
        session.answered(card.copy(state = CardState.LEARNING, step = 0, dueAt = endOfDay + 60_000), endOfDay)
        assertEquals(0, session.learningRemaining)
        assertTrue(session.isEmpty())
    }

    @Test
    fun `a dropped card leaves the sitting`() {
        val now = at("2026-10-10T20:00")
        val step = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now)
        val session = StudySession(listOf(review(1), review(2)), emptyList(), listOf(step))
        session.drop(9)
        session.drop(1)
        assertEquals(0, session.learningRemaining)
        assertEquals(1, session.reviewRemaining)
        assertEquals(2, session.next(now)!!.id)
    }

    @Test
    fun `undo puts a learning card back with the learning cards`() {
        val now = at("2026-10-10T20:00")
        val step = Card(id = 9, wordId = 9, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = now)
        val session = StudySession(listOf(review(1)), emptyList(), listOf(step))
        val shown = session.next(now)!!
        assertEquals(9, shown.id)
        session.answered(shown.copy(state = CardState.REVIEW, dueAt = now + 86_400_000L), Long.MAX_VALUE)
        assertEquals(0, session.learningRemaining)

        session.restore(shown)
        assertEquals(1, session.learningRemaining)
        assertEquals(1, session.reviewRemaining)
        assertEquals(9, session.next(now)!!.id, "the restored card is due, so it comes first")
    }

    @Test
    fun `the meter reads as a guide and never shows a count past it as of the limit`() {
        assertEquals("5 of about 20 words today", Pace(5, 20, 0, 50).todayLine)
        assertEquals("20 of about 20 words today", Pace(20, 20, 0, 50).todayLine)
        assertEquals("40 new words today", Pace(40, 20, 0, 50).todayLine)
    }

    @Test
    fun `the end page's line over Next agrees with the meter, and the day stops before Next would pass the limit`() {
        // 17 of about 20, with Next adding 4: the stop comes before the overshoot, not after it (#1529), and the line
        // says why without calling today's new words in under the meter's "17 of about 20" (#1472).
        val short = Pace(17, 20, 0, 50)
        assertEquals("17 of about 20 words today", short.todayLine)
        assertTrue(short.stopsBefore(4))
        assertEquals(
            "17 new words is enough for one day. The next chapter would take you past about 20 new words today. They'll stick better after a night's sleep.",
            short.endLine(4),
        )
        // Within the limit there's nothing to say: a day may still end at about 20 (17 + 3).
        assertFalse(short.stopsBefore(3))
        assertNull(short.endLine(3), "within the limit there's nothing to say")
        // At the limit, the soft stop (#1487), whatever this chapter taught.
        val at = Pace(20, 20, 0, 50)
        assertTrue(at.stopsBefore(4))
        assertEquals("20 new words is enough for one day. They'll stick better after a night's sleep.", at.endLine(4))
        assertEquals("23 new words is enough for one day. They'll stick better after a night's sleep.", Pace(23, 20, 0, 50).endLine(1))
        assertEquals("1 new word is enough for one day. They'll stick better after a night's sleep.", Pace(1, 1, 0, 50).endLine(1))
        // An Easy read adds nothing, so it's never a reason to stop.
        assertFalse(at.stopsBefore(0))
        assertNull(at.endLine(0))
    }

    @Test
    fun `the limit sheet says the meter's count until today's new words reach the limit`() {
        // 18 of about 20 and a chapter with 5: it would pass the limit, but 18 isn't more than a day needs (#1527).
        assertEquals("You've started 18 of about 20 new words today. This one adds 5, past today's new words.", Pace(18, 20, 0, 50).sheetLine(5))
        assertEquals("You've started 19 of about 20 new words today. This one adds 2, past today's new words.", Pace(19, 20, 0, 50).sheetLine(2))
        assertEquals("You've started 20 new words today, more than a day usually needs. This adds 5 more.", Pace(20, 20, 0, 50).sheetLine(5))
        assertEquals("You've started 23 new words today, more than a day usually needs. This adds 5 more.", Pace(23, 20, 0, 50).sheetLine(5))
        // Nothing started yet, and a chapter bigger than the whole day's limit: no "You've started 0".
        assertEquals("This one adds 27 new words, more than the usual 20 or so a day.", Pace(0, 20, 0, 50).sheetLine(27))
        // A limit of one word.
        assertEquals("You've started 1 new word today, more than a day usually needs. This adds 3 more.", Pace(1, 1, 0, 50).sheetLine(3))
    }

    @Test
    fun `Home and the end page stop for the day by one rule`() {
        // Home's card leaves the chapter you're on for tomorrow exactly when the end page's Good for today leads (#1529).
        // Today's reviews taking the day stop it by the same rule (#1611), and so does the stop held from earlier (#1620).
        for (newToday in 0..25) for (adding in 0..10) for (reviewed in listOf(0, 74, 75, 112)) for (shown in listOf(false, true)) {
            val pace = Pace(newToday, 20, 0, 50, reviewedToday = reviewed, stopShown = shown)
            val home = Suggest.next(pace, 0, Candidate("next", newWords = adding, teachesGrammar = false), null, anyRead = true)
            assertEquals(pace.stopsBefore(adding), home is NextUp.Done, "$newToday today, Next adds $adding, $reviewed answers, stop shown $shown")
        }
    }

    @Test
    fun `a day of reviews half again the review nudge stops the day before a chapter with new words`() {
        // One and a half times the nudge: 75 answers at the default 50 (#1611).
        val reviewed = Pace(0, 20, 0, 50, reviewedToday = 75)
        assertTrue(reviewed.reviewsTookDay)
        assertTrue(reviewed.stopsBefore(4))
        // An easy read is never held back.
        assertFalse(reviewed.stopsBefore(0))
        assertNull(reviewed.endLine(0))
        assertEquals("You've done a full day of reviews (75 answers). The next chapter will keep for tomorrow.", reviewed.endLine(4))
        assertEquals("You've done a full day of reviews (2 answers). The next chapter will keep for tomorrow.", Pace(0, 20, 0, 1, reviewedToday = 2).endLine(1))
        // Past the day's new words too, the new words are the reason given.
        assertEquals(
            "20 new words is enough for one day. They'll stick better after a night's sleep.",
            Pace(20, 20, 0, 50, reviewedToday = 75).endLine(4),
        )
        // Short of the nudge nothing changes, and a nudge of 0 is off.
        assertFalse(Pace(0, 20, 0, 50, reviewedToday = 74).stopsBefore(4))
        assertFalse(Pace(0, 20, 0, 0, reviewedToday = 500).stopsBefore(4))
    }

    @Test
    fun `once the day's stop has come it holds until tomorrow whatever Next adds`() {
        // 19 of about 20: The Band 20 adds 3, so Good for today. The easy read on its "or" line makes Mountain Day 2,
        // adding 1, Next; that fits, but the stop has come and holds (#1620).
        val before = Pace(19, 20, 0, 50)
        assertTrue(before.stopsBefore(3))
        assertFalse(before.stopsBefore(1), "before the stop has come, a chapter that fits is Next")
        val held = before.copy(stopShown = true)
        assertTrue(held.stopsBefore(1))
        assertTrue(held.stopsBefore(0), "an easy read as Next doesn't lift it either")
        assertTrue(held.stopsBefore(3))
        // Its line doesn't say Next would pass the guide, as it wouldn't.
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.endLine(1))
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.endLine(0))
        assertEquals(before.endLine(3), held.endLine(3), "past the guide it says so, as before")
        // Home leads with Good for today and tomorrow's chapter, and the easy read stays the "or" line.
        val next = Candidate("Mountain Day 2", newWords = 1, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(next, easy), Suggest.next(held, 0, next, easy, anyRead = true))
        // With reviews due, Home's card is them, as at any stop (#1542).
        assertTrue(Suggest.next(held, 5, next, easy, anyRead = true) is NextUp.Review)
        // A chapter you're on with nothing new is never held back: with no other easy read, it's the "or" line.
        val easyNext = Candidate("Mountain Day 3", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(easyNext, easyNext), Suggest.next(held, 0, easyNext, null, anyRead = true))
        assertEquals(NextUp.Done(easyNext, easy), Suggest.next(held, 0, easyNext, easy, anyRead = true))
    }

    @Test
    fun `a stop that came with no new words today doesn't hold`() {
        // Only a chapter bigger than the whole limit stops a day with none started; once it isn't Next, nothing holds.
        val none = Pace(0, 20, 0, 50, stopShown = true)
        assertTrue(none.stopsBefore(25))
        assertFalse(none.stopsBefore(4))
        assertNull(none.endLine(4))
    }

    @Test
    fun `a stop today's reviews brought holds too, with no new words and before an easy read`() {
        val reviews = Pace(0, 20, 0, 50, reviewedToday = 75)
        assertFalse(reviews.stopsBefore(0), "before it has come an easy read isn't held back (#1611)")
        val held = reviews.copy(stopShown = true)
        assertTrue(held.stopsBefore(0))
        assertTrue(held.stopsBefore(4))
        assertEquals("You've done a full day of reviews (75 answers). The next chapter will keep for tomorrow.", held.endLine(0))
    }

    private fun learningAt(id: Long, dueAt: Long) =
        Card(id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = 0, dueAt = dueAt)

    @Test
    fun `a first sitting says how many of its learning cards are still coming due`() {
        val now = at("2026-12-09T10:00")
        // Home counted the 14 from earlier chapters; the last chapter's 5 fall due a minute after it ends.
        val due = (1L..14L).map { learningAt(it, now - 60_000) }
        val coming = (15L..19L).map { learningAt(it, now + 60_000) }
        val session = StudySession(emptyList(), emptyList(), due + coming)
        assertEquals(StudySession.ComingDue(soon = 5, later = 0), session.comingDue(now))
        assertEquals(
            "14 due now, plus 5 coming due in the next few minutes.",
            StudySession.comingDueLine(session.learningRemaining, session.comingDue(now)),
        )
    }

    @Test
    fun `the coming-due line goes once a card is answered or when everything counted is due`() {
        val now = at("2026-12-09T10:00")
        val session = StudySession(emptyList(), emptyList(), listOf(learningAt(1, now), learningAt(2, now + 60_000)))
        val first = session.next(now)!!
        session.answered(first.copy(step = 1, dueAt = now + 10 * 60_000), at("2026-12-10T04:00"))
        assertEquals(0, session.comingDue(now).total)
        assertNull(StudySession.comingDueLine(9, StudySession.ComingDue(0, 0)))
    }

    @Test
    fun `the coming-due line words what's not due by when it comes`() {
        assertEquals("These 3 come due in the next few minutes.", StudySession.comingDueLine(3, StudySession.ComingDue(3, 0)))
        assertEquals("This one comes due in the next few minutes.", StudySession.comingDueLine(1, StudySession.ComingDue(1, 0)))
        assertEquals("2 due now, plus 2 coming due later today.", StudySession.comingDueLine(4, StudySession.ComingDue(1, 1)))
    }
}
