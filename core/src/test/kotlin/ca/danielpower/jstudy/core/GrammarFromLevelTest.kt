package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GrammarFromLevelTest {
    private fun line(level: Int, point: String, learned: Boolean = false, filled: Set<String> = emptySet()) =
        GrammarFromLevel.line(level, point, listOf(point), learned, filled)

    @Test
    fun `a topic your level met says which level`() {
        assertEquals("From your N5 level", line(5, "made"))
        assertEquals("From your N4 level", line(4, "made"))
    }

    @Test
    fun `a topic you learned from its lesson isn't the level's`() {
        assertNull(line(5, "made", learned = true, filled = setOf("made")))
    }

    @Test
    fun `a topic harder than your level is the level's only if a fill covered it`() {
        assertNull(line(5, "shika"))
        assertNull(line(ReadLevel.NONE, "made"))
        assertEquals("From your level", line(5, "shika", filled = setOf("shika")))
        assertEquals("From your level", line(ReadLevel.NONE, "made", filled = setOf("made")))
    }
}
