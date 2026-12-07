package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class LessonPaneHeightTest {
    @Test
    fun `a lesson's pane is the reader's regular size at normal text`() {
        assertEquals(paneHeight(lesson = false, fontScale = 1f), paneHeight(lesson = true, fontScale = 1f))
    }

    @Test
    fun `a lesson's pane keeps the usual height at large text`() {
        // #577: a grammar page scrolls as one long page and needs the room more.
        assertEquals(paneHeight(lesson = true, fontScale = 1f), paneHeight(lesson = true, fontScale = 1.5f))
    }

    @Test
    fun `the pane's height never animates, so opening a word moves nothing (#1016)`() {
        // The height takes no open state, so empty and open are the same; this keeps it from being animated again.
        val source = listOf("ReadTab", "SeriesScreen", "LockSheet", "StoryReader", "LessonPage", "StoryWords", "ReaderPane", "StoryEnd")
            .joinToString("\n") { File("src/main/kotlin/ca/danielpower/jstudy/ui/$it.kt").readText() }
        assertFalse(Regex("""paneHeight\s+by\s+animate""").containsMatchIn(source))
        assertFalse(source.contains("PANE_SLIM_HEIGHT"))
    }
}
