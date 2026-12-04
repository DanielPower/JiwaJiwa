package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaKnown
import org.junit.Assert.assertEquals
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
}
