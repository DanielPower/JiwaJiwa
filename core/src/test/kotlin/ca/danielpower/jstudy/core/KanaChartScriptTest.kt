package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The script every kana chart opens on, the done page's and the Dictionary's (#1990). */
class KanaChartScriptTest {
    private val today = 20_000L

    private fun met(kana: Collection<String>, on: Long, stage: KanaStage = KanaStage.LEARNING) =
        kana.associateWith { KanaProgress(it, stage, introducedDay = on, lastDay = on) }

    private val firstKatakana = KanaCourse.sets.first { it.script == Script.KATAKANA }.kana
    private val hiraganaDone = KanaState(KanaKnown.NONE, met(KanaCourse.plainHiragana, today - 1))

    @Test
    fun `a fresh learner's chart opens on hiragana`() {
        assertEquals(Script.HIRAGANA, KanaState(KanaKnown.NONE, emptyMap()).chartScript(today))
    }

    @Test
    fun `on katakana's turn it opens on katakana before any is practised`() {
        assertEquals(Script.KATAKANA, hiraganaDone.chartScript(today))
    }

    @Test
    fun `the day after a katakana day it opens on hiragana again`() {
        val state = KanaState(KanaKnown.NONE, met(KanaCourse.plainHiragana, today - 2) + met(firstKatakana, today - 1))
        assertEquals(Script.HIRAGANA, state.chartScript(today))
    }

    @Test
    fun `today's new kana pick the script`() {
        val state = hiraganaDone.copy(progress = hiraganaDone.progress + met(firstKatakana, today))
        assertEquals(Script.KATAKANA, state.chartScript(today))
    }

    @Test
    fun `a hiragana reader's chart opens on katakana`() {
        assertEquals(Script.KATAKANA, KanaState(KanaKnown.HIRAGANA, emptyMap()).chartScript(today))
    }

    @Test
    fun `someone who reads both opens on hiragana`() {
        assertEquals(Script.HIRAGANA, KanaState(KanaKnown.BOTH, emptyMap()).chartScript(today))
    }
}
