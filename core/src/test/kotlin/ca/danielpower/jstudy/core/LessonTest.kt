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

    private val endings = topic("よ / ね / な / でしょ").copy(titleEn = "You know / right? / huh", formsEn = listOf("you know", "right?", "huh", "right?"))

    @Test
    fun `a chapter's hint gives only the meanings of the forms it names`() {
        assertEquals("you know / huh", Lessons.meaningUsed(endings, listOf("よ", "なあ")))
        assertEquals("right?", Lessons.meaningUsed(endings, listOf("ね", "でしょ")))
    }

    @Test
    fun `the whole English stays with the whole title, or with no meaning for each form`() {
        assertEquals("You know / right? / huh", Lessons.meaningUsed(endings, listOf("よ", "ね", "な", "でしょ")))
        assertEquals("You know / right? / huh", Lessons.meaningUsed(endings, emptyList()))
        assertEquals("Is", Lessons.meaningUsed(topic("だ / です"), listOf("だ")))
    }

    @Test
    fun `a written ending is found inside a longer use`() {
        assertEquals("～てる", Lessons.formsUsed(topic("～てる / ～ている"), listOf("てるの")))
    }

    private val comparing = topic("より / ～のほうが").copy(titleEn = "Than; the … one", formsEn = listOf("than", "the … one"))

    @Test
    fun `a use written without part of its form is still named`() {
        val uses = listOf("より" to "より", "ほうが" to "～のほうが")
        val spans = uses.map { it.first }
        assertEquals("より / ～のほうが", Lessons.formsUsed(comparing, spans, uses))
        assertEquals("Than; the … one", Lessons.meaningUsed(comparing, spans, uses))
        assertEquals("～のほうが", Lessons.formsUsed(comparing, listOf("ほうが"), uses.drop(1)))
        assertEquals("the … one", Lessons.meaningUsed(comparing, listOf("ほうが"), uses.drop(1)))
    }

    @Test
    fun `a use written as one form isn't also named by its point's pattern`() {
        assertEquals("～てる", Lessons.formsUsed(topic("～てる / ～ている"), listOf("てる"), listOf("てる" to "～ている")))
    }

    @Test
    fun `written kana get romaji over the ones not practised yet, and ～ stays bare`() {
        assertEquals(listOf(RubyPiece("～", null), RubyPiece("た", "ta", romaji = true)), romajiPieces("～た", setOf("た")))
        assertEquals(listOf(RubyPiece("～", null), RubyPiece("て", "te", romaji = true), RubyPiece("る", null)), romajiPieces("～てる", setOf("て")))
        assertNull(romajiPieces("～た", setOf("る")))
        assertNull(romajiPieces("～た", emptySet()))
    }

    private fun withForms(title: String, vararg rows: Pair<String, String>) = topic(title).copy(forms = LessonForms(listOf("Verb", "Form"), rows.map { FormRow(it.first, it.second, "") }))

    @Test
    fun `the ～ note shows its ending on the table's own example`() {
        val topic = withForms("～た", "来る" to "来た")
        val note = Lessons.tildeNote(topic)!!
        assertEquals("～ marks where the word goes: ～た means a word with た on the end, like 来た.", note.joinToString("") { (it as? LessonPiece.English)?.text ?: (it as LessonPiece.Japanese).text })
        // The example is the table's cell, so it reads as that run.
        assertEquals(Lessons.blocks(topic).filterIsInstance<LessonBlock.Forms>().single().rows[0].cells[1], note.filterIsInstance<LessonPiece.Japanese>().single())
    }

    @Test
    fun `the ～ note picks the form its example ends with, and does without one`() {
        val te = Lessons.tildeNote(withForms("～て / ～てください", "待つ" to "待ってください"))!!
        assertEquals("～てください", (te[1] as LessonPiece.English).text)
        val none = Lessons.tildeNote(topic("～とき"))!!
        assertEquals(" means a word with とき on the end", (none[2] as LessonPiece.English).text)
        assertEquals(0, none.filterIsInstance<LessonPiece.Japanese>().size)
        assertNull(Lessons.tildeNote(topic("だ / です")))
    }

    @Test
    fun `a grammar point's note is read a run of Japanese at a time, and its example after them`() {
        val point = GrammarPoint("ni", "に", 5, "at", "Where you go (駅に来る, come to the station). After a な word, きれいに.", "店に来た。", "I came to the shop.")
        val note = Lessons.pointNote(point)
        assertEquals(listOf("駅に来る", "きれいに"), note.filterIsInstance<LessonPiece.Japanese>().map { it.text })
        assertEquals(listOf(0, 1), note.filterIsInstance<LessonPiece.Japanese>().map { it.run })
        assertEquals(listOf("駅に来る", "きれいに", "店に来た。"), Lessons.pointRuns(point))
    }

    @Test
    fun `a kana a grammar point's note names as itself stays in its English, one piece with it`() {
        val point = GrammarPoint("wo", "を", 5, "object", "Written を but read お.", "食券を買う。", "We buy meal tickets.")
        assertEquals(listOf(LessonPiece.English("Written を but read お.")), Lessons.pointNote(point))
        assertEquals(listOf("食券を買う。"), Lessons.pointRuns(point))
    }
}
