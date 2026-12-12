package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #1820's next lever: reading as review (rrw3) and English → Japanese at mastery 70 (pa70). */
class ReadCreditTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private val now = at("2026-10-10T20:00")
    private val today = clock.dayOf(now)

    /** A word in review, last answered a week ago, due [inDays] study days from today. */
    private fun card(inDays: Int, mastery: Int = 50) = Card(
        id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW,
        stability = MasteryRules.stabilityFor(mastery), difficulty = 5.0,
        dueAt = clock.startOf(today + inDays), lastReviewAt = at("2026-10-03T09:00"),
    )

    private fun credits(card: Card, tapped: Boolean = false, at: Long = now) = reviewer.readCredits(card, at, tapped = tapped)

    private val neko = ReadingWord("猫", "猫", "ねこ", WordKind.WORD, 7, emptyList(), listOf(Ruby("猫", "ねこ")))
    private val sugoi = ReadingWord("すごい", "すごい", "すごい", WordKind.WORD, 8, emptyList(), listOf(Ruby("すごい", null)))

    @Test
    fun `the English to Japanese card unlocks at mastery 70, not 69`() {
        assertEquals(70, MasteryRules.PRODUCTION_AT)
        val new = Card(id = 1, wordId = 7, direction = Direction.RECOGNITION)
        val random = kotlin.random.Random(1)
        assertFalse(reviewer.markKnown(new, WordProgress(7), 69, now, random).unlockedProduction)
        assertTrue(reviewer.markKnown(new, WordProgress(7), 70, now, random).unlockedProduction)
        val inReview = card(inDays = 0)
        assertNull(reviewer.meet(inReview, WordProgress(7, mastery = 69)))
        assertNotNull(reviewer.meet(inReview, WordProgress(7, mastery = 70)))
    }

    @Test
    fun `a Right that takes a word to known no longer unlocks its English to Japanese card`() {
        val known = reviewer.answer(card(inDays = 0, mastery = 30), WordProgress(7, mastery = 30), correct = true, now = now)
        assertTrue(known.progress.mastery in MasteryRules.HIDE_AT until MasteryRules.PRODUCTION_AT, "${known.progress.mastery}")
        assertFalse(known.unlockedProduction)
        val solid = reviewer.answer(card(inDays = 0, mastery = 60), WordProgress(7, mastery = 60), correct = true, now = now)
        assertTrue(solid.progress.mastery >= MasteryRules.PRODUCTION_AT, "${solid.progress.mastery}")
        assertTrue(solid.unlockedProduction)
    }

    @Test
    fun `reading counts as a Right on a review card due in 3 days, not 4`() {
        assertTrue(credits(card(inDays = 3)))
        assertTrue(credits(card(inDays = 0)), "due today")
        assertTrue(credits(card(inDays = -2)), "overdue")
        assertFalse(credits(card(inDays = 4)))
        // After a break: overdue by 3 study days still counts, by 4 takes the read share as before.
        assertTrue(credits(card(inDays = -3)))
        assertFalse(credits(card(inDays = -4)))
        assertTrue(reviewer.readCounts(card(inDays = -4), now))
        // Due late on the third day counts: within 3 days is by its end.
        assertTrue(credits(card(inDays = 3).let { it.copy(dueAt = clock.startOf(today + 4) - 1) }))
    }

    @Test
    fun `the credit is a Right with FSRS, logged apart`() {
        val before = card(inDays = 2)
        val progress = WordProgress(7, mastery = 50)
        val credit = reviewer.readCredit(before, progress, now, aided = false)
        val right = reviewer.answer(before, progress, correct = true, now = now, bare = true)
        assertEquals(right.card, credit.card)
        assertEquals(right.progress, credit.progress)
        assertTrue(credit.card.dueAt > before.dueAt, "a Right moves it on")
        assertTrue(credit.log.correct)
        assertEquals(LogKind.READ_CREDIT, credit.log.kind)
    }

    @Test
    fun `no credit for a word tapped in the chapter`() {
        assertFalse(credits(card(inDays = 1), tapped = true))
    }

    @Test
    fun `a held card waits for its bare test, not a read credit`() {
        val held = card(inDays = 1).copy(readingHeld = true, heldAt = at("2026-10-08T09:00"))
        assertFalse(credits(held))
        assertTrue(reviewer.readCounts(held.copy(dueAt = now - 1), now), "due, a read still counts its share")
    }

    @Test
    fun `a read credit alone never lets a held reading go`() {
        val held = card(inDays = 1).copy(readingHeld = true, heldAt = at("2026-10-08T09:00"))
        for (aided in listOf(true, false)) {
            val credit = reviewer.readCredit(held, WordProgress(7, mastery = 50), now, aided = aided)
            assertTrue(credit.card.readingHeld, "read with the reading shown: $aided")
            assertEquals(held.heldAt, credit.card.heldAt)
            assertTrue(credit.card.dueAt > held.dueAt, "it still moves the card on")
        }
        val credit = reviewer.readCredit(held, WordProgress(7, mastery = 50), now, aided = false)
        // A bare answer still frees it.
        assertFalse(reviewer.answer(credit.card, credit.progress, correct = true, now = now + 86_400_000L, bare = true).card.readingHeld)
    }

    @Test
    fun `a read credit across known without the reading shown holds nothing`() {
        val before = card(inDays = 0, mastery = 30)
        val credit = reviewer.readCredit(before, WordProgress(7, mastery = 30), now, aided = false)
        assertTrue(credit.progress.mastery >= MasteryRules.HIDE_AT, "${credit.progress.mastery}")
        assertFalse(credit.card.readingHeld, "read bare, as a bare Right")
        assertNull(credit.card.heldAt)
    }

    @Test
    fun `a read credit across known with the reading shown holds it for a bare test`() {
        val before = card(inDays = 0, mastery = 30)
        val credit = reviewer.readCredit(before, WordProgress(7, mastery = 30), now, aided = true)
        assertTrue(credit.progress.mastery >= MasteryRules.HIDE_AT, "${credit.progress.mastery}")
        assertTrue(credit.card.readingHeld, "a Right with the reading shown waits for a bare test (#1142)")
        assertEquals(now, credit.card.heldAt)
        assertTrue(credit.card.dueAt <= clock.startOf(today + Reviewer.HOLD_TEST_DAYS), "its bare test comes soon")
        assertEquals(LogKind.READ_CREDIT, credit.log.kind)
        // Below known, a story shows the reading: that read is aided.
        val readings = ReadingsMet(emptySet(), mapOf(7L to listOf(Ruby("猫", "ねこ"))))
        assertEquals(setOf(7L), Furigana.aided(listOf(neko)) { Furigana.shows(it, 30, false, readings) })
        // Once its furigana has faded it isn't, and one use with furigana is enough to be.
        assertEquals(emptySet(), Furigana.aided(listOf(neko)) { Furigana.shows(it, 50, false, readings) })
        assertEquals(setOf(7L), Furigana.aided(listOf(neko, neko.copy(surface = "猫"))) { w -> w !== neko || Furigana.shows(w, 50, false, readings) })
        // A word written in kana has nothing over kanji.
        assertEquals(emptySet(), Furigana.aided(listOf(sugoi)) { Furigana.shows(it, 10, false, ReadingsMet()) })
    }

    @Test
    fun `at most once a card a day`() {
        val before = card(inDays = 1)
        val credit = reviewer.readCredit(before, WordProgress(7, mastery = 50), now, aided = false)
        assertFalse(credits(credit.card.copy(dueAt = before.dueAt), at = now + 60_000), "read again the same day")
        assertFalse(credits(before.copy(lastReviewAt = at("2026-10-10T09:00"))), "answered earlier today")
        assertTrue(credits(before.copy(lastReviewAt = at("2026-10-10T03:59"))), "answered before the rollover")
    }

    @Test
    fun `only a Japanese to English card past its steps, and not a word still the fill's`() {
        assertFalse(credits(card(inDays = 1).copy(direction = Direction.PRODUCTION)))
        assertFalse(credits(card(inDays = 0).copy(state = CardState.LEARNING)))
        assertFalse(credits(card(inDays = 0).copy(state = CardState.RELEARNING)))
        assertFalse(credits(card(inDays = 0).copy(state = CardState.NEW)))
        assertFalse(reviewer.readCredits(card(inDays = 1), now, tapped = false, filled = true))
    }

    @Test
    fun `the credit's log kind is kept apart from answers`() {
        val credit = reviewer.readCredit(card(inDays = 1), WordProgress(7, mastery = 50), now, aided = false)
        assertNotEquals(LogKind.ANSWER, credit.log.kind)
        assertFalse(credit.log.kind.isAnswer)
        assertEquals(listOf(LogKind.ANSWER), LogKind.entries.filter { it.isAnswer })
        assertEquals(LogKind.READ_CREDIT, LogKind.of(4))
    }
}
