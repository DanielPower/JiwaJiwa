package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class HeadwordTest {
    private fun word(surface: String, lemma: String, id: Long?, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, lemma, surface, kind, id, emptyList(), emptyList())

    @Test
    fun `a word is headed as the story wrote it, with the dictionary spelling as also`() {
        assertEquals(Headword("ついに", "遂に"), Headword.of("ついに", "遂に"))
        assertEquals(Headword("あっち", "あちら"), Headword.of("あっち", "あちら"))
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
}
