package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderReopensTest {
    private val reading = StoryReading(story = SavedStory(7, "ch7", "The stalls", "店"), paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap())
    private val lesson = StoryReading(story = SavedStory(90, "grammar-da", "だ / です", ""), paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap())

    @Test
    fun `a chapter being read reopens after the app is stopped`() {
        assertEquals(Reopen(7), Screen.StoryReader(reading, ReaderStyle()).reopens)
    }

    @Test
    fun `a grammar lesson before a chapter reopens, still leading into the chapter`() {
        assertEquals(Reopen(90, then = 7), Screen.StoryReader(lesson, ReaderStyle(), then = NextStep(7, "Read The stalls")).reopens)
    }

    @Test
    fun `a finished chapter's end page does not`() {
        assertNull(Screen.StoryReader(reading, ReaderStyle(), impact = ReadImpact(emptyList(), emptyList(), emptyList())).reopens)
    }
}
