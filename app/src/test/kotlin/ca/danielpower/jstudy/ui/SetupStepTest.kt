package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStepTest {
    private fun labels(kana: KanaKnown, level: Int = ReadLevel.NONE, library: Set<Int> = emptySet()): List<String?> {
        val setup = Screen.Setup(
            levelCounts = emptyMap(), kana = kana, readLevel = level, reminderMinute = null,
            genres = listOf(Genre("food", "Food")), libraryLevels = library,
        )
        return setup.pages.map { setup.copy(page = it).stepLabel }
    }

    @Test
    fun `every numbered step says the total for the pages this learner will see`() {
        assertEquals(listOf(null, "Step 1 of 2", "Step 2 of 2"), labels(KanaKnown.HIRAGANA))
        assertEquals(listOf(null, "Step 1 of 2", "Step 2 of 2"), labels(KanaKnown.NONE))
        assertEquals(listOf(null, "Step 1", "Step 2 of 4", "Step 3 of 4", "Step 4 of 4"), labels(KanaKnown.BOTH, 5))
        assertEquals(
            listOf(null, "Step 1", "Step 2 of 5", "Step 3 of 5", "Step 4 of 5", "Step 5 of 5"),
            labels(KanaKnown.BOTH, 3, setOf(3, 2, 1)),
        )
    }

    @Test
    fun `the kana page names no total until an answer fixes it`() {
        val setup = Screen.Setup(levelCounts = emptyMap(), reminderMinute = null, page = SetupPage.KANA)
        assertEquals("Step 1", setup.stepLabel)
        assertEquals("Step 1", setup.copy(kana = KanaKnown.BOTH).stepLabel)
        // Neither and Hiragana only always have two pages, so the total is known (#1860); Both's changes with the level.
        assertEquals("Step 1 of 2", setup.copy(kana = KanaKnown.NONE).stepLabel)
        assertEquals("Step 1 of 2", setup.copy(kana = KanaKnown.HIRAGANA).stepLabel)
    }

    @Test
    fun `the total follows the level and stays the same on every page after it`() {
        val setup = Screen.Setup(
            levelCounts = emptyMap(), kana = KanaKnown.BOTH, readLevel = 5, reminderMinute = null,
            genres = listOf(Genre("food", "Food")), libraryLevels = setOf(3, 2, 1), page = SetupPage.LEVEL,
        )
        assertEquals("Step 2 of 4", setup.stepLabel)
        assertEquals("Step 2 of 5", setup.copy(readLevel = 3).stepLabel)
    }

    @Test
    fun `a level that opens the library adds what you like to read before the reminder`() {
        val setup = Screen.Setup(
            levelCounts = emptyMap(), kana = KanaKnown.BOTH, readLevel = 3, reminderMinute = null,
            genres = listOf(Genre("food", "Food")), libraryLevels = setOf(3, 2, 1),
        )
        assertEquals(listOf(SetupPage.WELCOME, SetupPage.KANA, SetupPage.LEVEL, SetupPage.DIRECTION, SetupPage.GENRES, SetupPage.REMINDER), setup.pages)
        assertEquals("Step 4 of 5", setup.copy(page = SetupPage.GENRES).stepLabel)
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
