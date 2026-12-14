package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Today's new kana as the kana done page lays them out above the chart (#1434). */
class KanaNewTodayTest {
    private val day = 20_000L

    private fun met(kana: String, on: Long = day, stage: KanaStage = KanaStage.LEARNING) =
        kana.split(' ').associateWith { KanaProgress(it, stage, introducedDay = on) }

    private fun rows(progress: Map<String, KanaProgress>, known: KanaKnown = KanaKnown.NONE) =
        KanaState(known, progress).newTodayRows(day)

    @Test
    fun `the last new kana are in only on the day they arrive`() {
        // A hiragana reader learns katakana alone: everything but the last set, weeks ago.
        val toLearn = KanaState(KanaKnown.HIRAGANA, emptyMap()).toLearn
        val last = KanaState(KanaKnown.HIRAGANA, emptyMap()).sets.last().kana
        val before = met((toLearn - last.toSet()).joinToString(" "), on = day - 1)
        fun ends(progress: Map<String, KanaProgress>, on: Long = day) = KanaState(KanaKnown.HIRAGANA, progress).lastNewKanaOn(on)

        assertFalse(ends(before))
        assertFalse(ends(before + met(last.dropLast(1).joinToString(" "))), "one still to meet")
        val all = before + met(last.joinToString(" "))
        assertTrue(ends(all))
        // "I know these" clears them the same day, which is still the day they came in.
        assertTrue(ends(before + met(last.joinToString(" "), stage = KanaStage.CLEAR)))
        assertFalse(ends(all, on = day + 1))
    }

    @Test
    fun `someone who reads both scripts never has a last new kana`() {
        assertFalse(KanaState(KanaKnown.BOTH, emptyMap()).lastNewKanaOn(day))
    }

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
