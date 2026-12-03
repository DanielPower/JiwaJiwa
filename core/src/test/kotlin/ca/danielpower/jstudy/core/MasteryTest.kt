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

    @Test
    fun `a stage gives its mastery on a scale, except at 0 and once mastered`() {
        assertEquals("", MasteryRules.stageDetail(0))
        assertEquals(" · mastery 20 of 100", MasteryRules.stageDetail(20))
        assertEquals(" · mastery 40 of 100", MasteryRules.stageDetail(MasteryRules.HIDE_AT))
        assertEquals(" · mastery 85", MasteryRules.stageDetail(85))
    }

    @Test
    fun `only a known word says its reading is hidden, and only when it is`() {
        assertEquals(" · mastery 61 of 100 · reading hidden", MasteryRules.stageDetail(61, readingHidden = true))
        assertEquals(" · mastery 61 of 100", MasteryRules.stageDetail(61, readingHidden = false))
        assertEquals(" · mastery 20 of 100", MasteryRules.stageDetail(20, readingHidden = true))
        assertEquals(" · mastery 85", MasteryRules.stageDetail(85, readingHidden = true))
    }
}
