package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which answers count as a card's bare test of a reading (#1117): only a front with nothing over the word to read it by. */
class FrontBareTest {
    private val eki = Word(1, "駅", "えき", false, listOf(FuriganaSegment("駅", "えき")), 5, emptyList())

    private fun review(mastery: Int, romajiOnFront: Boolean = false): Screen.Review {
        val current = reviewCard(Card(1, 1, Direction.RECOGNITION), eki, mastery, null, null).copy(face = if (romajiOnFront) listOf(FuriganaSegment("駅", "えき") to "eki") else null)
        return Screen.Review(current, revealed = false, furiganaVisible = current.furigana == ca.danielpower.jstudy.core.FuriganaMode.SHOWN, counts = ReviewCounts(0, 0, 1), canUndo = false)
    }

    @Test
    fun `past known the front is bare until you tap for the reading`() {
        assertTrue(review(50).frontBare)
        assertTrue(review(80).frontBare)
        assertFalse(review(50).copy(furiganaVisible = true).frontBare)
    }

    @Test
    fun `below known the reading shows, unless you hide it`() {
        assertFalse(review(30).frontBare)
        assertTrue(review(30).copy(furiganaVisible = false).frontBare)
    }

    /**
     * A word with no kanji on its front has no reading to show or hide, so a Right there is bare: it holds nothing for a
     * story, and brings no early test (#1142: only a Right with the reading shown waits for a bare test). Below known
     * its front's furigana mode says shown, which made every kana word that crossed known held, its card pulled to
     * within 3 days for a test of nothing.
     */
    @Test
    fun `a word in kana has nothing over it to read it by, so its front is bare at any mastery`() {
        val chotto = Word(2, null, "ちょっと", false, null, 5, emptyList())
        for (mastery in listOf(10, 50)) {
            val card = reviewCard(Card(1, 2, Direction.RECOGNITION), chotto, mastery, null, null)
            assertTrue(Screen.Review(card, revealed = false, furiganaVisible = card.furigana == ca.danielpower.jstudy.core.FuriganaMode.SHOWN, counts = ReviewCounts(0, 0, 1), canUndo = false).frontBare)
        }
    }

    @Test
    fun `a word headed in kana as the stories write it is bare too`() {
        val card = reviewCard(Card(1, 1, Direction.RECOGNITION), eki, 10, "えき", null)
        assertTrue(Screen.Review(card, revealed = false, furiganaVisible = true, counts = ReviewCounts(0, 0, 1), canUndo = false).frontBare)
    }

    @Test
    fun `romaji over the kanji reads the word for you, while its reading shows`() {
        assertFalse(review(50, romajiOnFront = true).copy(furiganaVisible = true).frontBare)
    }

    /**
     * Romaji over a kanji goes with its furigana, so with the reading hidden only the kana not practised have any (痛い, い
     * not practised: "i" over い, nothing over 痛). The kanji are read bare, so a Right there is the bare test (#2032).
     */
    @Test
    fun `romaji over only the kana leaves the kanji bare`() {
        val itai = Word(3, "痛い", "いたい", false, listOf(FuriganaSegment("痛", "いた"), FuriganaSegment("い", null)), 5, emptyList())
        val card = reviewCard(Card(1, 3, Direction.RECOGNITION), itai, 50, null, null)
            .copy(face = listOf(FuriganaSegment("痛", "いた") to null, FuriganaSegment("い", null) to "i"))
        val front = Screen.Review(card, revealed = false, furiganaVisible = false, counts = ReviewCounts(0, 0, 1), canUndo = false)
        assertTrue(front.frontBare)
        assertFalse(front.copy(furiganaVisible = true).frontBare)
        // Romaji over the kanji too (痛's kana not practised either) is drawn only with the reading, so hidden it's bare as well.
        val whole = front.copy(current = card.copy(face = listOf(FuriganaSegment("痛", "いた") to "ita", FuriganaSegment("い", null) to "i")))
        assertTrue(whole.frontBare)
    }

    @Test
    fun `the answer says the kana where the row over the word is all romaji, else the whole romaji`() {
        val base = reviewCard(Card(1, 1, Direction.RECOGNITION), eki, 0, null, null)
        val allRomaji = base.copy(face = listOf(FuriganaSegment("駅", "えき") to "eki"), romaji = "eki", kana = "えき")
        assertTrue(allRomaji.answerReading == "えき")
        val mixed = base.copy(face = listOf(FuriganaSegment("駅", "えき") to null), romaji = "eki", kana = "えき")
        assertTrue(mixed.answerReading == "eki")
        assertTrue(base.copy(face = null, romaji = "eki", kana = "えき").answerReading == "eki")
    }

    @Test
    fun `a word written in kana only has no reading line to repeat it`() {
        val base = reviewCard(Card(1, 1, Direction.RECOGNITION), eki, 0, null, null)
        val bill = base.copy(face = listOf(FuriganaSegment("ビル", null) to "bi ru"), romaji = "bi ru", kana = "ビル")
        assertTrue(bill.answerReading == null)
        // Where only some of the row is romaji the line still says the romaji.
        val partly = base.copy(face = listOf(FuriganaSegment("ビ", null) to "bi", FuriganaSegment("ル", null) to null), romaji = "bi ru", kana = "ビル")
        assertTrue(partly.answerReading == "bi ru")
    }
}
