package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SittingPaceTest {
    private val kana = KanaCounts(new = 0, check = 40, clear = 0, total = 105)

    @Test
    fun `with too few answers to go by, the default pace counts a card's repeats, not just the card`() {
        val pace = SittingPace.measure(emptyList(), emptyList())
        assertEquals(SittingPace.DEFAULT, pace)
        // JWJ Student's slow day 14 (#927): 40 checks and 98 cards, which #842's estimate called 11 minutes.
        // 40 × 4 s + 98 × 1.6 × 7 s = 1258 s.
        assertEquals(21, pace.minutes(kana, 98))
    }

    @Test
    fun `your own pace is the median gap between answers in a sitting, with breaks left out`() {
        // 30 kana answers 3 s apart, then an hour's break, then 30 more 5 s apart.
        val kanaAt = (0 until 30).map { it * 3_000L } + (0 until 30).map { 3_600_000L + it * 5_000L }
        // 40 card answers 10 s apart over 25 cards on one day: 1.6 answers a card.
        val cards = (0 until 40).map { CardAnswer(at = it * 10_000L, card = (it % 25).toLong(), day = 1) }
        val pace = SittingPace.measure(kanaAt, cards)
        assertEquals(SittingPace(kanaSeconds = 4.0, cardSeconds = 10.0, answersPerCard = 1.6), pace)
    }

    @Test
    fun `answers a card are counted a day at a time, so a card seen on two days counts twice`() {
        val cards = (0 until 10).flatMap { c -> listOf(CardAnswer(c * 20_000L, c.toLong(), 1), CardAnswer(1_000_000L + c * 20_000L, c.toLong(), 2)) }
            .sortedBy { it.at } + (0 until 10).map { CardAnswer(2_000_000L + it * 20_000L, 0, 2) }
        // 30 answers over 10 + 10 card-days.
        assertEquals(1.5, SittingPace.measure(emptyList(), cards).answersPerCard)
    }

    @Test
    fun `a new set adds its three asks a kana and its pages, held back or not`() {
        val pace = SittingPace.DEFAULT
        val held = kana.copy(held = 5)
        assertEquals(40 * 4.0 + 15 * 4.0 + SittingPace.SET_PAGES_SECONDS, pace.seconds(held, 0))
        assertEquals(pace.seconds(held, 0), pace.seconds(kana.copy(new = 5), 0))
    }
}
