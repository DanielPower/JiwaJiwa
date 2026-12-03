package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class HeadwordTest {
    private fun word(surface: String, lemma: String, id: Long?, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, lemma, surface, kind, id, emptyList(), emptyList())

    @Test
    fun `a word is headed as the story wrote it, with the dictionary's kanji spelling as also`() {
        assertEquals(Headword("ついに", "遂に"), Headword.of("ついに", "遂に"))
    }

    @Test
    fun `a kana spelling of another kana form isn't offered as also`() {
        // あちら is a politer word than あっち, not the same word written another way.
        assertEquals(Headword("あっち", null), Headword.of("あっち", "あちら"))
    }

    @Test
    fun `a word written as the dictionary spells it has no also`() {
        assertEquals(Headword("日本", null), Headword.of("日本", "日本"))
    }

    @Test
    fun `without the story's spelling the dictionary's heads the word`() {
        assertEquals(Headword("遂に", null), Headword.of(null, "遂に"))
        assertEquals(Headword("遂に", null), Headword.of("*", "遂に"))
    }

    @Test
    fun `spellings take each word's dictionary form, the first time it's used`() {
        val paragraphs = listOf(
            listOf(word("来た", "来る", 1), word("ついに", "ついに", 2), word("アレックス", "アレックス", null, WordKind.NAME)),
            listOf(word("きた", "くる", 1), word("は", "は", 9, WordKind.GRAMMAR)),
        )
        assertEquals(mapOf(1L to "来る", 2L to "ついに"), Headword.spellings(paragraphs))
    }

    private fun conjugated(surface: String, lemma: String, reading: String) =
        ReadingWord(surface, lemma, reading, WordKind.WORD, 1, listOf("past"), emptyList())

    @Test
    fun `a conjugated word's card leads with the form on the page and how it's read there`() {
        // 来た is きた, not the く of 来る: the card mustn't leave only くる to go by.
        assertEquals(
            WordHead("来た", "きた", null, "来る", "くる"),
            Headword.card(conjugated("来た", "来る", "きた"), "来る", "くる"),
        )
    }

    @Test
    fun `a dictionary form in kana isn't read twice, and its kanji spelling stays with it`() {
        assertEquals(
            WordHead("わかった", "わかった", "分かる", "わかる", null),
            Headword.card(conjugated("わかった", "わかる", "わかった"), "分かる", "わかる"),
        )
    }

    @Test
    fun `a word in its dictionary form is headed by it alone`() {
        assertEquals(WordHead("来る", "くる", null, null, null), Headword.card(word("来る", "来る", 1), "来る", "くる"))
        assertEquals(WordHead("ついに", "ついに", "遂に", null, null), Headword.card(word("ついに", "ついに", 2), "遂に", "ついに"))
        assertEquals(WordHead("あっち", "あっち", null, null, null), Headword.card(word("あっち", "あっち", 3), "あちら", "あちら"))
    }

    @Test
    fun `a word with no dictionary entry keeps the form's reading and leaves the dictionary form unread`() {
        assertEquals(
            WordHead("来た", "きた", null, "来る", null),
            Headword.card(conjugated("来た", "来る", "きた"), null, null),
        )
    }
}
