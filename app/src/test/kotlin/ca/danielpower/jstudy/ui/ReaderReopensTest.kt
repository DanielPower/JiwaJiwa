package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderReopensTest {
    private val reading = StoryReading(story = SavedStory(7, "ch7", "The stalls", "店"), paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap())

    @Test
    fun `a chapter being read reopens after the app is stopped`() {
        assertEquals(7L, Screen.StoryReader(reading, ReaderStyle()).reopens)
    }

    @Test
    fun `a finished chapter's end page does not`() {
        assertNull(Screen.StoryReader(reading, ReaderStyle(), impact = ReadImpact(emptyList(), emptyList(), emptyList())).reopens)
    }
}
