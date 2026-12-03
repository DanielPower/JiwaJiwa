package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class MasteryTest {
    @Test
    fun `a word is seen until furigana hides, known until it goes, then mastered`() {
        assertEquals(WordStage.SEEN, MasteryRules.stage(0))
        assertEquals(WordStage.SEEN, MasteryRules.stage(MasteryRules.HIDE_AT - 1))
        assertEquals(WordStage.KNOWN, MasteryRules.stage(MasteryRules.HIDE_AT))
        assertEquals(WordStage.KNOWN, MasteryRules.stage(MasteryRules.OFF_AT - 1))
        assertEquals(WordStage.MASTERED, MasteryRules.stage(MasteryRules.OFF_AT))
        assertEquals(WordStage.MASTERED, MasteryRules.stage(MasteryRules.MAX))
    }

    @Test
    fun `each stage has a plain name to show beside its colour`() {
        assertEquals(listOf("Seen", "Known", "Mastered"), WordStage.entries.map { it.label })
    }
}
