package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterItemTest {
    @Test
    fun `the first chapter comes after the story's header`() {
        assertEquals(1, chapterItem(0, folded = 0, foldOpen = false))
        assertEquals(4, chapterItem(3, folded = 0, foldOpen = false))
    }

    @Test
    fun `chapters at your level add their fold's row, and their own rows when it's open`() {
        assertEquals(3, chapterItem(1, folded = 2, foldOpen = false))
        assertEquals(5, chapterItem(1, folded = 2, foldOpen = true))
    }
}
