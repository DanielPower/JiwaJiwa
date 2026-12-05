package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FormsFitTest {
    /** Columns of 4, 6 and 7 characters. */
    private fun columns(size: Float) = listOf(4 * size, 6 * size, 7 * size)

    private fun plan(width: Float, columns: (Float) -> List<Float> = ::columns) =
        FormsFit.plan(width, gap = 10f, englishLeast = 60f, englishLine = 70f, minSize = 6f, minBeside = 13f, maxSize = 20f, columns = columns)

    @Test
    fun `a table with room to spare keeps the largest size and spreads across the width`() {
        val plan = plan(500f)
        assertEquals(20f, plan.size)
        assertFalse(plan.stacked)
        assertEquals(500f, plan.columns.sum() + plan.english + 30f, 0.01f)
        assertTrue(plan.english >= 70f)
    }

    @Test
    fun `text shrinks only until every column and a gap before the English fit`() {
        val plan = plan(346f)
        assertEquals(15f, plan.size)
        assertFalse(plan.stacked)
        assertTrue(plan.columns.zip(columns(15f)).all { (w, natural) -> w >= natural })
        assertTrue(plan.columns.sum() + plan.english + 30f <= 346.01f)
    }

    @Test
    fun `a column is as wide as a reading wider than its kanji needs`() {
        val plan = plan(346f) { size -> listOf(maxOf(2 * size, 40f), 6 * size, 7 * size) }
        assertTrue(plan.columns[0] >= 40f)
    }

    @Test
    fun `the English goes under its row when beside it the text would be too small`() {
        val plan = plan(276f)
        assertTrue(plan.stacked)
        assertEquals(15f, plan.size)
        assertEquals(276f, plan.english)
        assertEquals(276f, plan.columns.sum() + 20f, 0.01f)
    }

    @Test
    fun `the English goes under its row when that makes the text much bigger`() {
        fun gaining(width: Float) = FormsFit.plan(width, gap = 10f, englishLeast = 60f, englishLine = 70f, minSize = 6f, minBeside = 8f, maxSize = 20f, stackGain = 1.3f, columns = ::columns)
        // Beside the English the text is 12.5, under it 17.
        assertTrue(gaining(310f).stacked)
        // Where both reach about the same size, the English stays beside.
        assertFalse(gaining(430f).stacked)
    }

    @Test
    fun `columns too wide at the smallest size give way in proportion`() {
        val plan = plan(80f)
        assertEquals(6f, plan.size)
        assertTrue(plan.stacked)
        assertEquals(80f, plan.columns.sum() + 20f, 0.01f)
    }
}
