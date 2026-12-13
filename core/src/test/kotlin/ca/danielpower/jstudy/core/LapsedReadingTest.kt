package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A word's reading comes back in stories when its recognition lapses, its card overdue or last answered Wrong, and
 * fades again only after a bare Right on a card that shows it as the story writes it (#2021, Lesson Planner).
 */
class LapsedReadingTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)
    private val reviewer = Reviewer(Fsrs(), clock)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private val now = at("2026-10-14T12:00")

    /** 痛い in Spring Next Door 3: 痛[いた]い, a story word past mastered. */
    private val itai = ReadingWord("痛い", "痛い", "いたい", WordKind.WORD, 7, emptyList(), listOf(Ruby("痛", "いた"), Ruby("い", null)))
    private val readings = ReadingsMet(dictionary = mapOf(7L to itai.ruby))

    /** Mastered (a month's stability), last answered on the 1st, due on [due]. */
    private fun card(due: String) = Card(
        id = 1, wordId = 7, direction = Direction.RECOGNITION, state = CardState.REVIEW,
        stability = 40.0, difficulty = 5.0, dueAt = at(due), lastReviewAt = at("2026-09-01T12:00"),
    )

    private val progress = WordProgress(7, mastery = MasteryRules.fromStability(40.0))

    private fun shows(card: Card, mastery: Int = progress.mastery) = Furigana.shows(itai, mastery, isNew = false, readings = readings, held = card.readingHeld)

    @Test
    fun `an overdue card brings the reading back, a card due today or yesterday doesn't`() {
        assertTrue(progress.mastery >= MasteryRules.OFF_AT)
        val today = card("2026-10-14T04:00")
        assertFalse(shows(today))
        assertNull(reviewer.lapse(today, now))
        assertNull(reviewer.lapse(card("2026-10-13T04:00"), now), "kept for tomorrow by the day's time isn't a lapse")
        val overdue = reviewer.lapse(card("2026-10-12T04:00"), now)!!
        assertTrue(overdue.readingHeld)
        assertEquals(now, overdue.heldAt)
        assertTrue(shows(overdue))
    }

    @Test
    fun `a card in its steps or an english to japanese card doesn't lapse by its date`() {
        assertNull(reviewer.lapse(card("2026-10-01T04:00").copy(state = CardState.RELEARNING), now))
        assertNull(reviewer.lapse(card("2026-10-01T04:00").copy(direction = Direction.PRODUCTION), now))
    }

    @Test
    fun `a Wrong with the reading shown brings it back, as a bare Wrong does`() {
        for (stability in listOf(40.0, 400.0)) {
            val due = card("2026-10-14T04:00").copy(stability = stability)
            val known = WordProgress(7, MasteryRules.fromStability(stability))
            for (bare in listOf(true, false)) {
                val missed = reviewer.answer(due, known, correct = false, now = now, bare = bare)
                assertTrue(shows(missed.card, missed.progress.mastery), "stability $stability, bare $bare")
                // Below known its mastery shows it; still known after the miss, it's held.
                assertEquals(bare || missed.progress.mastery >= MasteryRules.HIDE_AT, missed.card.readingHeld)
            }
        }
    }

    @Test
    fun `an overdue card answered Right with the reading shown keeps it, answered bare lets it go`() {
        val overdue = card("2026-10-10T04:00")
        // Answered before the day's hold was set, the answer itself goes by the card's date.
        val shown = reviewer.answer(overdue, progress, correct = true, now = now)
        assertTrue(shown.card.readingHeld)
        assertTrue(shows(shown.card, shown.progress.mastery))
        assertTrue(shown.card.dueAt <= clock.startOf(clock.dayOf(now) + Reviewer.HOLD_TEST_DAYS), "its bare test comes soon")
        val bare = reviewer.answer(overdue, progress, correct = true, now = now, bare = true)
        assertFalse(bare.card.readingHeld)
        assertFalse(shows(bare.card, bare.progress.mastery))
    }

    @Test
    fun `a missed card fades again only after a bare Right`() {
        val missed = reviewer.answer(card("2026-10-14T04:00"), progress, correct = false, now = now)
        var card = missed.card
        var mastery = missed.progress.mastery
        assertTrue(mastery < MasteryRules.HIDE_AT)
        var at = now
        // Rights with the reading shown, as a card below known always shows it, never let it go: crossing known holds it.
        var answers = 0
        while (mastery < MasteryRules.HIDE_AT) {
            assertTrue(shows(card, mastery))
            at = maxOf(card.dueAt, at + 3_600_000L)
            val right = reviewer.answer(card, WordProgress(7, mastery), correct = true, now = at)
            card = right.card
            mastery = right.progress.mastery
            assertTrue(++answers < 30)
        }
        assertTrue(card.readingHeld)
        assertTrue(shows(card, mastery))
        val bare = reviewer.answer(card, WordProgress(7, mastery), correct = true, now = maxOf(card.dueAt, at + 3_600_000L), bare = true)
        assertFalse(bare.card.readingHeld)
    }

    @Test
    fun `reading an overdue word with its reading shown holds it for a bare test`() {
        val read = reviewer.read(card("2026-10-01T04:00"), progress, now)
        assertTrue(read.card.readingHeld)
        assertTrue(shows(read.card, read.progress.mastery))
    }

    @Test
    fun `a word whose card shows it in kana keeps its furigana over the kanji in stories`() {
        // わかる's card heads it in kana, as Arrival writes it; Handle with care writes 分かる, never tested by a card.
        val wakaru = ReadingWord("分かる", "分かる", "わかる", WordKind.WORD, 9, emptyList(), listOf(Ruby("分", "わ"), Ruby("かる", null)))
        val dictionary = mapOf(9L to wakaru.ruby)
        assertFalse(Furigana.shows(wakaru, 100, isNew = false, readings = ReadingsMet(dictionary = dictionary)))
        val inKana = ReadingsMet(dictionary = dictionary, cards = mapOf(9L to "わかる"))
        assertTrue(Furigana.shows(wakaru, 100, isNew = false, readings = inKana))
        // Written in kana, as its card is, there's nothing over it either way.
        val kana = wakaru.copy(surface = "わかる", lemma = "わかる", ruby = listOf(Ruby("わかる", null)))
        assertFalse(Furigana.shows(kana, 100, isNew = false, readings = inKana))
    }

    @Test
    fun `only a word's own kanji are matched with its card, not grammar's, and a word read as another entry by its own`() {
        // 使い方 is 使う with ～方, whose 方 no card asks; 使う's card shows 使, so it fades as before (#2031).
        val tsukaikata = ReadingWord("使い方", "使う", "つかいかた", WordKind.WORD, 5, emptyList(), listOf(Ruby("使", "つか"), Ruby("い", null), Ruby("方", "かた")))
        val met = ReadingsMet(cards = mapOf(5L to "使う", 6L to "いい"))
        assertTrue(met.has(tsukaikata))
        // 良い is its own entry learned as いい (#1442), whose card is in kana: no card has shown 良.
        val yoi = ReadingWord("良い", "いい", "よい", WordKind.WORD, 6, emptyList(), listOf(Ruby("良", "よ"), Ruby("い", null)), entry = 7)
        assertFalse(met.has(yoi))
        // よろしくお願いします, learned as よろしく (kana), reads 願 as お願いします's card shows it: once that card's reading
        // has faded, so does this one's (Lesson Planner on PR 2045); until then, or with no such card, it keeps it.
        val yoroshiku = ReadingWord("よろしくお願いします", "よろしく", "よろしくおねがいします", WordKind.WORD, 8, emptyList(), listOf(Ruby("よろしくお", null), Ruby("願", "ねが"), Ruby("いします", null)), entry = 9)
        val cards = mapOf(8L to "よろしく", 9L to "お願いします")
        assertFalse(ReadingsMet(cards = cards).has(yoroshiku))
        assertTrue(ReadingsMet(cards = cards, faded = setOf(9L)).has(yoroshiku))
        assertFalse(ReadingsMet(cards = mapOf(8L to "よろしく"), faded = setOf(9L)).has(yoroshiku))
        assertTrue(Furigana.faded(50, held = false))
        assertFalse(Furigana.faded(50, held = true))
        assertFalse(Furigana.faded(30, held = false))
    }

    @Test
    fun `a word the reading level confirmed known isn't held by a read once its old due date has passed`() {
        // Its first Right confirmed it known and it left reviews; the due date that answer gave it only counts if a story
        // makes it an ordinary card again (#545, #793). Reading keeps that day, so it falls behind and stays there.
        val known = card("2026-09-20T04:00").copy(startSource = StartSource.LEVEL, reps = 1)
        val read = reviewer.read(known, progress, now, filled = true)
        assertFalse(read.card.readingHeld, "a word that's left reviews has no bare test to let it go")
        assertFalse(shows(read.card))
    }

    @Test
    fun `a filled word's first answer isn't held for being overdue`() {
        // Waiting on the daily budget, its first review can fall due days before it's asked (#751); a Right settles it
        // known and it leaves reviews, so a hold could only end at the backstop.
        val waiting = card("2026-10-01T04:00").copy(startSource = StartSource.LEVEL)
        val answer = reviewer.answer(waiting, progress, correct = true, now = now, filled = true, bare = false)
        assertFalse(answer.card.readingHeld)
    }
}
