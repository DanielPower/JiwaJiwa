package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A held reading's bare test comes within 3 days (#1820, Lesson Planner), as its English → Japanese card now waits for 70. */
class HoldTestTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private val now = at("2026-10-10T20:00")
    private val today = clock.dayOf(now)
    private val within = clock.startOf(today + Reviewer.HOLD_TEST_DAYS)

    /** Under known (stability 5), last answered 9 days ago: a Right with the reading shown takes it across 40. */
    private val nearly = Card(
        id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW,
        stability = 5.0, difficulty = 5.0, dueAt = at("2026-10-06T04:00"), lastReviewAt = at("2026-10-01T09:00"),
    )
    private val nearlyProgress = WordProgress(7, mastery = MasteryRules.fromStability(5.0))

    @Test
    fun `a Right that holds the reading brings the card due within 3 days`() {
        val unheld = reviewer.answer(nearly, nearlyProgress, correct = true, now = now, bare = true)
        assertTrue(unheld.card.dueAt > within, "FSRS alone would wait longer")
        val held = reviewer.answer(nearly, nearlyProgress, correct = true, now = now)
        assertTrue(held.card.readingHeld)
        assertTrue(held.progress.mastery >= MasteryRules.HIDE_AT)
        assertEquals(within, held.card.dueAt)
        assertEquals(within, held.log.dueAt)
        assertEquals(unheld.card.stability, held.card.stability, "only the date moves")
    }

    @Test
    fun `the bare test's Right lets the reading go and FSRS's interval stand`() {
        val held = reviewer.answer(nearly, nearlyProgress, correct = true, now = now).let { it.card to it.progress }
        val test = at("2026-10-13T09:00")
        val freed = reviewer.answer(held.first, held.second, correct = true, now = test, bare = true)
        assertFalse(freed.card.readingHeld)
        assertTrue(freed.card.dueAt > clock.startOf(clock.dayOf(test) + Reviewer.HOLD_TEST_DAYS))
    }

    @Test
    fun `the bare test's Wrong keeps the reading held`() {
        val held = reviewer.answer(nearly, nearlyProgress, correct = true, now = now).let { it.card to it.progress }
        val missed = reviewer.answer(held.first, held.second, correct = false, now = at("2026-10-13T09:00"), bare = true)
        assertTrue(missed.card.readingHeld)
    }

    @Test
    fun `a held card below known isn't brought forward, as its front shows the reading anyway`() {
        val low = nearly.copy(stability = 1.0, lastReviewAt = at("2026-10-09T09:00"), readingHeld = true, heldAt = at("2026-10-05T09:00"))
        val answer = reviewer.answer(low, WordProgress(7, mastery = 0), correct = true, now = now)
        assertTrue(answer.card.readingHeld)
        assertTrue(answer.progress.mastery < MasteryRules.HIDE_AT)
        assertEquals(reviewer.answer(low.copy(readingHeld = false, heldAt = null), WordProgress(7, mastery = 0), correct = true, now = now).card.dueAt, answer.card.dueAt)
    }

    @Test
    fun `a Right with the reading shown on a card still held keeps FSRS's date`() {
        val held = reviewer.answer(nearly, nearlyProgress, correct = true, now = now)
        val later = at("2026-10-13T09:00")
        val shown = reviewer.answer(held.card, held.progress, correct = true, now = later)
        assertTrue(shown.card.readingHeld)
        assertTrue(shown.card.dueAt > clock.startOf(clock.dayOf(later) + Reviewer.HOLD_TEST_DAYS))
    }

    @Test
    fun `the backstop lets a hold go after 4 days`() {
        assertEquals(3, Reviewer.HOLD_TEST_DAYS)
        assertEquals(4 * 24 * 60 * 60 * 1000L, Reviewer.HOLD_MILLIS)
    }
}
