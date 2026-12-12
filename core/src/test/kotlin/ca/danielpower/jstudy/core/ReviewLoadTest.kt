package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Review load per word (#1820): a word known both ways is answered on two cards, and each English → Japanese Right
 * answering the Japanese → English card too, with a new English → Japanese card starting from it, cut a fast learner's
 * carried pile. One word answered Right whenever due, each card at its due time, both ways.
 */
class ReviewLoadTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)
    private val start = LocalDateTime.parse("2026-10-01T09:00").atZone(zone).toInstant().toEpochMilli()

    private class Walk(val answers: Int, val production: Int, val mastery: Int)

    /** [days] of one word started at [start], answered Right whenever a card is due; [both] gives #1820's rules. */
    private fun walk(days: Int, both: Boolean): Walk {
        val end = clock.startOf(clock.dayOf(start) + days)
        var recognition = reviewer.introduce(Card(id = 1, wordId = 1, direction = Direction.RECOGNITION), start)
        var progress = WordProgress(1)
        var production: Card? = null
        var answers = 0
        var productionAnswers = 0
        while (true) {
            val p = production
            val onProduction = p != null && p.dueAt < recognition.dueAt
            val now = if (onProduction) p!!.dueAt else recognition.dueAt
            if (now >= end) break
            answers++
            if (onProduction) {
                productionAnswers++
                val answer = reviewer.answer(p!!, progress, correct = true, now = now, recognition = recognition.takeIf { both })
                production = answer.card
                if (both) {
                    reviewer.produced(p, correct = true, recognition = recognition, progress = progress, now = now)?.let {
                        recognition = it.card
                        progress = it.progress
                    }
                }
            } else {
                // The front hides the reading from known on, so that answer is bare.
                val answer = reviewer.answer(recognition, progress, correct = true, now = now, bare = progress.mastery >= MasteryRules.HIDE_AT)
                recognition = answer.card
                progress = answer.progress
                if (answer.unlockedProduction) {
                    production = Card(id = 2, wordId = 1, direction = Direction.PRODUCTION, dueAt = reviewer.productionDue(now))
                }
            }
        }
        return Walk(answers, productionAnswers, progress.mastery)
    }

    @Test
    fun `a word right every time takes fewer answers over its first 90 days, and is further on`() {
        val before = walk(90, both = false)
        val after = walk(90, both = true)
        assertEquals(BEFORE, before.answers, "both cards on their own ladders")
        assertEquals(AFTER, after.answers, "an English → Japanese Right answering both")
        assertTrue(after.answers <= before.answers * 3 / 4, "${after.answers} answers, ${before.answers} before")
        assertTrue(after.mastery >= before.mastery, "mastery ${after.mastery}, ${before.mastery} before")
    }

    private companion object {
        // 6 until #1820's hold test: the Right that takes the word across known with its reading shown holds the
        // reading, and brings a bare test within 3 days that lets it go.
        const val BEFORE = 10
        const val AFTER = 7
    }
}
