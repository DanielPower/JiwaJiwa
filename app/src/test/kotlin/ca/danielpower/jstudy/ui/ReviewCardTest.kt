package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewCardTest {
    private val achira = Word(1483185, null, "あちら", true, null, 5, listOf(Sense(emptyList(), listOf("that way"), null)))
    private val card = Card(1, achira.id, Direction.PRODUCTION)
    private val learningKana = KanaState(KanaKnown.NONE, emptyMap())

    @Test
    fun `a card headed as the stories write it reads that spelling in romaji`() {
        val shown = reviewCard(card, achira, 0, "あっち", learningKana)
        assertEquals("あっち", shown.written)
        assertEquals("acchi", shown.romaji)
    }

    @Test
    fun `a card with the dictionary's spelling reads the dictionary's reading`() {
        assertEquals("achira", reviewCard(card, achira, 0, null, learningKana).romaji)
    }

    @Test
    fun `a noun met as a verb with suru says so on its card, with its pinned sense`() {
        val unten = Word(
            1172830, "運転", "うんてん", false, null, 3,
            listOf(Sense(emptyList(), listOf("operation (of a machine)", "running", "working"), null), Sense(emptyList(), listOf("driving (a vehicle)"), null)),
            storySenseIndex = 1,
        )
        val shown = reviewCard(Card(2, unten.id, Direction.RECOGNITION), unten, 0, "運転", learningKana, asVerb = true)
        assertEquals(true, shown.asVerb)
        // Headed as the dictionary spells it, not as kana: the (する) follows the furigana word.
        assertNull(shown.written)
        assertEquals("driving", cardGloss(unten))
        assertEquals(false, reviewCard(Card(2, unten.id, Direction.RECOGNITION), unten, 0, "運転", learningKana).asVerb)
    }

    @Test
    fun `no romaji once every kana is clear`() {
        assertNull(reviewCard(card, achira, 0, "あっち", KanaState(KanaKnown.BOTH, emptyMap())).romaji)
    }

    @Test
    fun `a card's front has romaji over only the kana not practised yet`() {
        // Every kana practised but れ: きれい is き·re·い, never "kirei" (#1172).
        val kirei = Word(1, null, "きれい", false, null, 5, listOf(Sense(emptyList(), listOf("pretty"), null)))
        val practised = KanaState(KanaKnown.NONE, listOf("き", "い").associateWith { KanaProgress(it, KanaStage.LEARNING) })
        val shown = reviewCard(Card(3, kirei.id, Direction.RECOGNITION), kirei, 0, null, practised)
        assertEquals(listOf(FuriganaSegment("き", null) to null, FuriganaSegment("れ", null) to "re", FuriganaSegment("い", null) to null), shown.face)
        // The answer still has the whole reading.
        assertEquals("kirei", shown.romaji)
        assertNull(reviewCard(Card(3, kirei.id, Direction.RECOGNITION), kirei, 0, null, KanaState(KanaKnown.BOTH, emptyMap())).face)
    }

    @Test
    fun `a card's front says an unread small tsu with the kana it doubles`() {
        // Every kana in あっち practised but っ: "cchi" over っち, never a lone "c" (#1289).
        val practised = KanaState(KanaKnown.NONE, listOf("あ", "ち").associateWith { KanaProgress(it, KanaStage.LEARNING) })
        val shown = reviewCard(card, achira, 0, "あっち", practised)
        assertEquals(listOf(FuriganaSegment("あ", null) to null, FuriganaSegment("っち", null) to "cchi"), shown.face)
    }

    @Test
    fun `the front has romaji exactly while a kana in the word hasn't been practised`() {
        // A kanji word and a kana one, each with the kana new, just reached, clear, and read at setup.
        val eki = Word(2, "駅", "えき", false, listOf(FuriganaSegment("駅", "えき")), 5, listOf(Sense(emptyList(), listOf("station"), null)))
        val kirei = Word(1, null, "きれい", false, null, 5, listOf(Sense(emptyList(), listOf("pretty"), null)))
        for (word in listOf(eki, kirei)) {
            val kana = word.kana.map { it.toString() }
            val stages = listOf(
                KanaState(KanaKnown.NONE, emptyMap()) to true,
                KanaState(KanaKnown.NONE, kana.associateWith { KanaProgress(it, KanaStage.LEARNING) }) to false,
                KanaState(KanaKnown.NONE, kana.associateWith { KanaProgress(it, KanaStage.CLEAR) }) to false,
                KanaState(KanaKnown.HIRAGANA, emptyMap()) to false,
            )
            for ((state, unread) in stages) {
                val shown = reviewCard(Card(4, word.id, Direction.RECOGNITION), word, 0, null, state)
                assertEquals(shown.face != null, shown.romajiOnFront)
                assertEquals(unread, shown.romajiOnFront)
            }
        }
    }
}
