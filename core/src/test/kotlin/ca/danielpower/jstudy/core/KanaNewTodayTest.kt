package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Today's new kana as the kana done page lays them out above the chart (#1434). */
class KanaNewTodayTest {
    private val day = 20_000L

    private fun met(kana: String, on: Long = day, stage: KanaStage = KanaStage.LEARNING) =
        kana.split(' ').associateWith { KanaProgress(it, stage, introducedDay = on) }

    private fun rows(progress: Map<String, KanaProgress>, known: KanaKnown = KanaKnown.NONE) =
        KanaState(known, progress).newTodayRows(day)

    @Test
    fun `today's new kana come a row of the chart at a time, in the course's order`() {
        val progress = met("ワ ヲ ン ラ リ ル レ ロ") + met("ア イ ウ エ オ", on = day - 1)
        assertEquals(listOf(listOf("ラ", "リ", "ル", "レ", "ロ"), listOf("ワ", "ヲ", "ン")), rows(progress, KanaKnown.HIRAGANA))
    }

    @Test
    fun `a set of combinations is three to a row, as the chart has them`() {
        assertEquals(listOf(listOf("きゃ", "きゅ", "きょ"), listOf("しゃ", "しゅ", "しょ")), rows(met("きゃ きゅ きょ しゃ しゅ しょ")))
    }

    @Test
    fun `kana from another day, or already clear, aren't new today`() {
        assertEquals(emptyList(), rows(met("あ い", on = day - 1) + met("う", stage = KanaStage.CLEAR)))
    }
}
