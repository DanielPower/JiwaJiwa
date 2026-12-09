package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The katakana page says only what's true of the hiragana you've met (#1402). */
class KatakanaCarryTest {
    private fun met(vararg lessons: KanaLesson): KanaState {
        val kana = KanaCourse.sets.filter { it.script == Script.HIRAGANA && it.lesson in lessons }.flatMap { it.kana }
        return KanaState(KanaKnown.NONE, kana.associateWith { KanaProgress(it, KanaStage.LEARNING) })
    }

    @Test
    fun `a learner who hasn't met the marks is told they come later`() {
        assertEquals(
            "Small ッ works just as っ does. ゛, ゜ and small ャ ュ ョ come later, and work the same way in both.",
            met(KanaLesson.SMALL_TSU).katakanaCarryLine(),
        )
    }

    @Test
    fun `a learner part way through names what carries over and what comes later`() {
        assertEquals(
            "Small ッ and ゛ work just as they do in hiragana. ゜ and small ャ ュ ョ come later, and work the same way in both.",
            met(KanaLesson.SMALL_TSU, KanaLesson.DAKUTEN).katakanaCarryLine(),
        )
    }

    @Test
    fun `a learner who knows all of hiragana keeps the full sentence`() {
        val line = "Everything else carries over: ゛ and ゜, small ャ ュ ョ and small ッ work just as they do in hiragana."
        assertEquals(line, KanaState(KanaKnown.HIRAGANA, emptyMap()).katakanaCarryLine())
        assertEquals(line, KanaState(KanaKnown.BOTH, emptyMap()).katakanaCarryLine())
        assertEquals(line, met(KanaLesson.SMALL_TSU, KanaLesson.DAKUTEN, KanaLesson.HANDAKUTEN, KanaLesson.SMALL_YA).katakanaCarryLine())
    }
}
