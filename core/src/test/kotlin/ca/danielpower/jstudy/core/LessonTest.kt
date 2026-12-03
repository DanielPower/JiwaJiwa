package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LessonTest {
    private fun topic(title: String) = GrammarTopic("t", title, "Is", listOf("desu"), "", PathStory("grammar/t", title, "日本だ。", listOf("It's Japan.")))

    @Test
    fun `a chapter's hint names only the forms of the title it uses`() {
        assertEquals("だ", Lessons.formsUsed(topic("だ / です"), listOf("だ")))
        assertEquals("です", Lessons.formsUsed(topic("だ / です"), listOf("です")))
    }

    @Test
    fun `the whole title stays when the chapter uses all of it or none`() {
        assertEquals("だ / です", Lessons.formsUsed(topic("だ / です"), listOf("だ", "です")))
        assertEquals("だ / です", Lessons.formsUsed(topic("だ / です"), emptyList()))
        assertEquals("～た", Lessons.formsUsed(topic("～た"), listOf("だ")))
    }

    @Test
    fun `a written ending is found inside a longer use`() {
        assertEquals("～てる", Lessons.formsUsed(topic("～てる / ～ている"), listOf("てるの")))
    }

    @Test
    fun `written kana get romaji over the ones not practised yet, and ～ stays bare`() {
        assertEquals(listOf(RubyPiece("～", null), RubyPiece("た", "ta", romaji = true)), romajiPieces("～た", setOf("た")))
        assertEquals(listOf(RubyPiece("～", null), RubyPiece("て", "te", romaji = true), RubyPiece("る", null)), romajiPieces("～てる", setOf("て")))
        assertNull(romajiPieces("～た", setOf("る")))
        assertNull(romajiPieces("～た", emptySet()))
    }
}
