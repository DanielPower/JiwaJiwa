package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ChapterArtTest {
    @Test
    fun `a chapter's thumbnail is found by its id`() {
        assertEquals("art/chapter/arrival/out-the-window.webp", ChapterArt.chapter("arrival/out-the-window"))
    }

    @Test
    fun `a chapter that shares an image uses the earlier chapter's file`() {
        assertEquals("art/chapter/the-band/practice.webp", ChapterArt.chapter("the-band/after-practice", shared = "the-band/practice"))
    }

    @Test
    fun `a story's cover is found by the story's id`() {
        assertEquals("art/story/arrival.webp", ChapterArt.cover("arrival"))
    }
}
