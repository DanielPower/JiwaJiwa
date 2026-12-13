package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #2075: why a word's mastery fell after a Wrong, said only while it's true. */
class SetbackTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    /** A Japanese → English card in review at [mastery], due today. */
    private fun knownFor(mastery: Int, now: Long, startSource: StartSource = StartSource.STORY): Pair<Card, WordProgress> {
        val stability = MasteryRules.stabilityFor(mastery)
        val card = Card(
            id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW, stability = stability, difficulty = 5.0,
            lastReviewAt = now - (stability * 86_400_000).toLong(), dueAt = clock.startOf(clock.dayOf(now)), reps = 6, startSource = startSource,
        )
        return card to WordProgress(7, mastery = mastery)
    }

    @Test
    fun `a wrong that drops a word from 63 to 42 says it was missed today`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now)
        val missed = reviewer.answer(card, progress, correct = false, now = now)
        val setback = assertNotNull(Setback.of(listOf(missed.log.answered), missed.progress.mastery))
        assertEquals(Setback(clock.dayOf(now), 63, 42), setback)
        val today = clock.dayOf(now)
        assertTrue(setback.on(today))
        assertEquals("Missed today, so it comes back sooner.", setback.line(today))
        assertFalse(setback.on(today + 1))
        assertEquals("Missed yesterday, so it comes back sooner.", setback.line(today + 1))
        assertEquals("Missed 5 days ago, so it comes back sooner.", setback.line(today + 5))
    }

    @Test
    fun `it stands through rights that leave the number held up, and goes once it climbs back`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now)
        var a = reviewer.answer(card, progress, correct = false, now = now)
        val logs = mutableListOf(a.log)
        var t = now
        // Rights after the drop: mastery waits at 42, then follows stability up past 63.
        while (a.progress.mastery < 63) {
            t = maxOf(a.card.dueAt, t) + 3_600_000
            a = reviewer.answer(a.card, a.progress, correct = true, now = t)
            logs.add(0, a.log)
            val setback = Setback.of(logs.map { it.answered }, a.progress.mastery)
            if (a.progress.mastery < 63) assertEquals(63, assertNotNull(setback).before) else assertNull(setback)
        }
    }

    @Test
    fun `a right never says it, nor a wrong that took nothing`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now)
        val right = reviewer.answer(card, progress, correct = true, now = now)
        assertNull(Setback.of(listOf(right.log.answered), right.progress.mastery))
        // A new word's first Wrong: 0 before, 0 after.
        val fresh = Card(id = 2, wordId = 8, direction = Direction.RECOGNITION)
        val missed = reviewer.answer(fresh, WordProgress(8), correct = false, now = now)
        assertEquals(0, missed.progress.mastery)
        assertNull(Setback.of(listOf(missed.log.answered), missed.progress.mastery))
        assertNull(Setback.of(emptyList(), 42))
    }

    @Test
    fun `a second wrong is the one it names`() {
        val now = at("2026-10-14T12:00")
        val (card, progress) = knownFor(63, now)
        val first = reviewer.answer(card, progress, correct = false, now = now)
        val later = at("2026-10-16T12:00")
        val second = reviewer.answer(first.card, first.progress, correct = false, now = later)
        val setback = assertNotNull(Setback.of(listOf(second.log.answered, first.log.answered), second.progress.mastery))
        assertEquals(Setback(clock.dayOf(later), 42, 28), setback)
    }
}
