package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The kana Home shows as progress before any word is started (#1447). */
class KanaMetTest {
    private val day = 20_000L

    private fun met(kana: String, on: Long = day, stage: KanaStage = KanaStage.LEARNING) =
        kana.split(' ').associateWith { KanaProgress(it, stage, introducedDay = on) }

    @Test
    fun `kana met come the latest day first, in the course's order within a day`() {
        val state = KanaState(KanaKnown.NONE, met("か き く け こ") + met("あ い う え お", on = day - 1))
        assertEquals("か き く け こ あ い う え お".split(' '), state.met)
    }

    @Test
    fun `clear kana still count, and kana never practised don't`() {
        val state = KanaState(KanaKnown.NONE, met("あ い", stage = KanaStage.CLEAR) + mapOf("う" to KanaProgress("う")))
        assertEquals(listOf("あ", "い"), state.met)
    }

    @Test
    fun `kana read at setup aren't counted as met`() {
        val state = KanaState(KanaKnown.HIRAGANA, met("あ い") + met("ア イ"))
        assertEquals(listOf("ア", "イ"), state.met)
    }

    @Test
    fun `only the kana from a day on are recent`() {
        val state = KanaState(KanaKnown.NONE, met("か き") + met("あ い", on = day - 7))
        assertEquals(listOf("か", "き"), state.metSince(day - 6))
        assertEquals(4, state.met.size)
    }
}
