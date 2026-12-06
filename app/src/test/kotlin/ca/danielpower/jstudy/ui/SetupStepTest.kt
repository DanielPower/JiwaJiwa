package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStepTest {
    private fun labels(kana: KanaKnown): List<String> {
        val setup = Screen.Setup(levelCounts = emptyMap(), kana = kana, reminderMinute = null)
        return setup.pages.map { setup.copy(page = it).stepLabel }
    }

    @Test
    fun `no total until the kana answer settles it, so it never changes`() {
        assertEquals(listOf("Step 1", "Step 2", "Step 3 of 5", "Step 4 of 5", "Step 5 of 5"), labels(KanaKnown.BOTH))
        assertEquals(listOf("Step 1", "Step 2", "Step 3 of 3"), labels(KanaKnown.HIRAGANA))
        assertEquals(listOf("Step 1", "Step 2", "Step 3 of 3"), labels(KanaKnown.NONE))
    }

    @Test
    fun `a level that opens the library adds what you like to read before the reminder`() {
        val setup = Screen.Setup(
            levelCounts = emptyMap(), kana = KanaKnown.BOTH, readLevel = 3, reminderMinute = null,
            genres = listOf(Genre("food", "Food")), libraryLevels = setOf(3, 2, 1),
        )
        assertEquals(listOf(SetupPage.WELCOME, SetupPage.KANA, SetupPage.LEVEL, SetupPage.DIRECTION, SetupPage.GENRES, SetupPage.REMINDER), setup.pages)
        assertEquals("Step 5 of 6", setup.copy(page = SetupPage.GENRES).stepLabel)
        // Nothing ticked never holds Next: the page is optional.
        assertTrue(setup.copy(page = SetupPage.GENRES).canGoOn)
        // A beginner's level, none, or kana still to learn: the library's door asks later.
        assertFalse(SetupPage.GENRES in setup.copy(readLevel = 5).pages)
        assertFalse(SetupPage.GENRES in setup.copy(readLevel = ReadLevel.NONE).pages)
        assertFalse(SetupPage.GENRES in setup.copy(kana = KanaKnown.HIRAGANA).pages)
        // Not worked out yet: setup goes on without it.
        assertFalse(SetupPage.GENRES in setup.copy(libraryLevels = emptySet()).pages)
    }

    @Test
    fun `next waits on a kana answer, so it never skips the level page unasked`() {
        val setup = Screen.Setup(levelCounts = emptyMap(), reminderMinute = null, page = SetupPage.KANA)
        assertEquals(null, setup.kana)
        assertFalse(setup.canGoOn)
        assertTrue(setup.copy(kana = KanaKnown.NONE).canGoOn)
        assertTrue(setup.copy(page = SetupPage.WELCOME).canGoOn)
    }
}
