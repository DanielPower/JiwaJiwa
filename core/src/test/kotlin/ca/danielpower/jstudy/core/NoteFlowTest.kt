package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoteFlowTest {
    /** [children] broken as a note is, each 10 wide a character, into lines [width] wide, as text. */
    private fun lines(children: List<String>, width: Float) =
        HorizontalText.lines(children.map { FlowWord(it, it.length * 10f) }, width).map { line -> line.joinToString("") { children[it] } }

    private fun note(vararg pieces: LessonPiece, read: Set<Int> = emptySet()) = NoteFlow.note(pieces.toList()) { it in read }.map { it.shown }

    @Test
    fun `a lone 。 or 、 named in a note never starts a wrapped line, the word before going down with it`() {
        val children = note(LessonPiece.English("。 ends a sentence, like a period, and 、 is a comma."))
        assertEquals("。 ", children.first())
        // "、 " would start the second line at 380: "and " goes down with it.
        val set = lines(children, 380f)
        assertEquals(listOf("。 ends a sentence, like a period, ", "and 、 is a comma."), set)
        // Where 。 would start the next line, the word before goes down with it.
        assertEquals(listOf("A full ", "stop: 。 ends ", "it."), lines(listOf("A ", "full ", "stop: ", "。 ", "ends ", "it."), 130f))
    }

    @Test
    fun `a 」 or a small っ never starts a wrapped line of a note`() {
        // A run of Japanese read as words, as a lesson's note draws it: 」 goes with 待って.
        assertEquals(listOf("say ", "「待って」"), lines(listOf("say ", "「", "待って", "」"), 70f))
        // A small っ named in English: "small " goes down with it.
        val children = note(LessonPiece.English("A small っ doubles the sound after it."))
        assertEquals(listOf("A ", "small っ ", "doubles ", "the ", "sound ", "after it."), lines(children, 90f))
        // Wherever it falls, once a line has room for the word before it too.
        for (width in 80..400 step 10) for (line in lines(children, width.toFloat()).drop(1)) assertTrue(Kinsoku.mayBreak("", line), "$width: $line")
    }

    @Test
    fun `Japanese in a note keeps the bracket before it and the punctuation after it on its line`() {
        val children = NoteFlow.note(
            listOf(LessonPiece.English("A sign ("), LessonPiece.Japanese("出口", 0), LessonPiece.English("), the exit.")),
        ) { it == 1 }
        assertEquals(listOf("A ", "sign ", "(出口), ", "the ", "exit."), children.map { it.shown })
        assertEquals("出口", children[2].text)
    }

    @Test
    fun `only a word that is all Japanese marks is a named mark`() {
        assertTrue(NoteFlow.namedMark("。 "))
        assertTrue(NoteFlow.namedMark("「」 "))
        assertTrue(!NoteFlow.namedMark("…"))
        assertTrue(!NoteFlow.namedMark("(『』"))
        assertTrue(!NoteFlow.namedMark("word, "))
    }
}
