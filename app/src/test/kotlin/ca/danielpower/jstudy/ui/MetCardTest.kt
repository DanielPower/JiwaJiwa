package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A card shows the spelling and sense the learner first met in a story (#1035). */
class MetCardTest {
    private fun sense(vararg glosses: String) = Sense(emptyList(), glosses.toList(), null)

    /**
     * JMdict 1586270: 開く, 空く and 明く read あく, headed 開く, its first sense "to open (e.g. doors)", with
     * the card English pairs.json gives 開く (#544): "to open; to be open".
     */
    private val aku = Word(
        1586270, "開く", "あく", false, listOf(FuriganaSegment("開", "あ"), FuriganaSegment("く", null)), 5,
        listOf(
            sense("to open (e.g. doors)"), sense("to open (e.g. business, etc.)"), sense("to be empty"),
            sense("to be vacant", "to be available", "to be free"),
        ),
        storySenseIndex = 0,
        storyGloss = "to open; to be open",
    )

    /** JMdict 1198180: 会う, 逢う and 遭う; 合う is an entry of its own (1284430). */
    private val au = Word(
        1198180, "会う", "あう", false, listOf(FuriganaSegment("会", "あ"), FuriganaSegment("う", null)), 5,
        listOf(sense("to meet", "to encounter", "to see"), sense("to have an accident", "to have a bad experience")),
    )
    private val fit = Word(
        1284430, "合う", "あう", false, listOf(FuriganaSegment("合", "あ"), FuriganaSegment("う", null)), 5,
        listOf(sense("to come together", "to merge", "to unite", "to meet"), sense("to fit", "to match", "to suit")),
    )

    private val kana = KanaState(KanaKnown.BOTH, emptyMap())

    @Test
    fun `a 空く card is headed 空く and means to be vacant, as The Interview 1 used it`() {
        val met = MetWord("空く", 3, "to be vacant")
        val shown = reviewCard(Card(1, aku.id, Direction.RECOGNITION), aku.asMet(met), 0, met.spelling, kana)
        assertEquals("空く", shown.word.display)
        assertEquals(listOf(FuriganaSegment("空", "あ"), FuriganaSegment("く", null)), shown.word.furigana)
        assertEquals("あく", shown.word.kana)
        // The card's own kanji spelling, so no kana heading in its place.
        assertNull(shown.written)
        assertEquals("to be vacant", cardGloss(shown.word))
        // The English → Japanese card asks for the same sense.
        assertEquals("to be vacant", shown.word.briefGloss(keepNotes = true))
        // The other senses stay below, as the word's page has them.
        assertEquals(aku.senses, shown.word.senses)
    }

    @Test
    fun `a 開く card met as 開く keeps its heading and its pinned English`() {
        val shown = aku.asMet(MetWord("開く"))
        assertEquals("開く", shown.display)
        assertEquals("to open; to be open", cardGloss(shown))
    }

    /** JMdict 1012480, もう: the stories pin sense 1, "already", for its card (#844). */
    private val mou = Word(
        1012480, null, "もう", true, null, 5,
        listOf(sense("already", "yet", "by now"), sense("soon", "shortly"), sense("more", "further", "again", "another", "the other")),
        storySenseIndex = 0,
    )

    @Test
    fun `the stories' pin wins over a first meeting in another sense of the same spelling`() {
        // First met in Game night's もう一回, "more": the card stays on the pin, the sense the stories mostly mean.
        val met = MetWord("もう", 2, "more")
        val shown = reviewCard(Card(3, mou.id, Direction.RECOGNITION), mou.asMet(met), 0, met.spelling, kana)
        // Its note names the "more" it was met in (#1631).
        assertEquals("already; yet; by now (also: more, as in once more)", cardGloss(shown.word))
        assertNull(shown.written)
    }

    @Test
    fun `a repair's sense in another spelling takes the card, as no pin is for that spelling`() {
        // 開く's pinned English is 開く's; 空く, repaired to "to be vacant", isn't held to it.
        assertEquals("to be vacant", cardGloss(aku.asMet(MetWord("空く", 3, "to be vacant"))))
        // With no pin at all, a repair's sense takes the card too.
        val plain = aku.copy(storySenseIndex = null, storyGloss = null)
        assertEquals("to be vacant", cardGloss(plain.asMet(MetWord("空く", 3, "to be vacant"))))
    }

    @Test
    fun `a sense a dictionary update moved is found again by its gloss`() {
        // Kept as sense 3; the update put two senses before it, so it's sense 5 now.
        val moved = aku.copy(senses = listOf(aku.senses[0], sense("to open (a shop)"), sense("to be ajar")) + aku.senses.drop(1))
        val shown = moved.asMet(MetWord("空く", 3, "to be vacant"))
        assertEquals(5, shown.storySenseIndex)
        assertEquals("to be vacant", cardGloss(shown))
        // No sense has the gloss any more: the card shows the entry's own meaning, with the spelling met.
        val gone = aku.copy(senses = aku.senses.take(3)).asMet(MetWord("空く", 3, "to be vacant"))
        assertEquals("空く", gone.display)
        assertEquals("to open; to be open", cardGloss(gone))
    }

    @Test
    fun `会う met as 遭う is headed 遭う, and 合う's card is its own`() {
        val atta = au.asMet(MetWord("遭う", 1))
        assertEquals("遭う", atta.display)
        assertEquals(listOf(FuriganaSegment("遭", "あ"), FuriganaSegment("う", null)), atta.furigana)
        assertEquals(true, cardGloss(atta)!!.startsWith("to have an accident"))
        // Met in its usual sense: the spelling alone changes, and the sense keeps its note (#1580).
        assertEquals("to meet; to encounter; to see (a person)", cardGloss(au.asMet(MetWord("遭う"))))
        // 合う is another entry, met as it's headed: as before.
        assertEquals(fit, fit.asMet(MetWord("合う")))
        assertEquals("会う", au.asMet(MetWord("会う")).display)
    }

    @Test
    fun `a card no story has met yet shows as it always has`() {
        assertSame(aku, aku.asMet(null))
        val shown = reviewCard(Card(1, aku.id, Direction.RECOGNITION), aku.asMet(null), 0, null, kana)
        assertEquals("開く", shown.word.display)
        assertEquals("to open; to be open", cardGloss(shown.word))
    }

    @Test
    fun `a spelling met in kana heads the card in kana, and one the reading doesn't fit keeps the dictionary's`() {
        val met = MetWord("あく")
        val shown = reviewCard(Card(1, aku.id, Direction.RECOGNITION), aku.asMet(met), 0, met.spelling, kana)
        assertEquals("あく", shown.written)
        // A spelling the card's reading doesn't fit: no furigana to give it, so 開く stays.
        assertEquals("開く", aku.asMet(MetWord("空き")).display)
    }
}
