package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** Which kana get romaji at each stage, and the whole-word romaji a card's answer and the end page show. */
class RomajiRuleTest {
    private fun state(known: KanaKnown = KanaKnown.NONE, vararg stages: Pair<String, KanaStage>) =
        KanaState(known, stages.associate { (kana, stage) -> kana to KanaProgress(kana, stage) })

    @Test
    fun `a kana not practised yet is both unread and unclear`() {
        val s = state()
        assertTrue("れ" in s.unread)
        assertTrue("れ" in s.unclear)
    }

    @Test
    fun `a kana just reached is unclear but read`() {
        val s = state(stages = arrayOf("れ" to KanaStage.LEARNING))
        assertFalse("れ" in s.unread)
        assertTrue("れ" in s.unclear)
    }

    @Test
    fun `a clear kana is neither`() {
        val s = state(stages = arrayOf("れ" to KanaStage.CLEAR))
        assertFalse("れ" in s.unread)
        assertFalse("れ" in s.unclear)
    }

    @Test
    fun `a kana in a script read at setup is neither`() {
        val s = state(KanaKnown.HIRAGANA)
        assertFalse("れ" in s.unread)
        assertFalse("れ" in s.unclear)
        assertTrue("レ" in s.unread)
    }

    @Test
    fun `a word has a kana in a set when any of its units is in it`() {
        assertTrue(KanaCourse.anyIn("きれい", setOf("れ")))
        assertFalse(KanaCourse.anyIn("きれい", setOf("ろ")))
        // Kanji and punctuation have no units.
        assertFalse(KanaCourse.anyIn("駅。", setOf("え")))
    }

    @Test
    fun `the whole reading is romaji while a kana in it isn't clear`() {
        assertEquals("kirei", Romaji.whole("きれい", state().unclear))
        assertEquals("kirei", Romaji.whole("きれい", state(stages = arrayOf("れ" to KanaStage.LEARNING)).unclear))
        val clear = state(stages = arrayOf("き", "れ", "い").map { it to KanaStage.CLEAR }.toTypedArray())
        assertNull(Romaji.whole("きれい", clear.unclear))
        assertNull(Romaji.whole("きれい", state(KanaKnown.HIRAGANA).unclear))
    }

    @Test
    fun `a combination counts as itself, not as the kana it's built on`() {
        assertEquals("kyaku", Romaji.whole("きゃく", setOf("きゃ")))
        // き unclear says nothing about きゃ.
        assertNull(Romaji.whole("きゃく", setOf("き")))
        assertEquals("kiku", Romaji.whole("きく", setOf("き")))
    }
}
