package ca.danielpower.jstudy.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The katakana order is for the stories (#1374): a beginner starts katakana on day 7, and the names and words
 * the first stories use most should read as kana soon after, not wait weeks for ー and ッ.
 */
class KatakanaWordsTest {
    private val day = 20_000L

    /** Each day's new kana for a Neither learner practising every morning, all quick and right, as in KanaDrillTest. */
    private fun days(count: Int): List<List<String>> {
        var state = KanaState(KanaKnown.NONE, emptyMap())
        val days = ArrayList<List<String>>()
        fun sit(on: Long, at: Long, set: List<String>, into: MutableList<String>) {
            val s = KanaSession(state, on, at, set.map { KanaCourse.unit(it)!! }, random = Random(on))
            while (true) {
                val q = s.next() ?: break
                s.answer(q, q.answer, 1000, at)
            }
            state = state.copy(progress = state.progress + s.practised.associateWith { s.progress(it) })
            into += set
        }
        for (n in 1..count) {
            val on = day + n
            val morning = on * 86_400_000L + 8 * 3_600_000L
            val today = ArrayList<String>()
            val warmUps = when (n) {
                1 -> 1..3
                2 -> 4..5
                else -> IntRange.EMPTY
            }
            for (w in warmUps) sit(on, morning, state.newIn(state.warmUpSet(w)!!), today)
            sit(on, morning, emptyList(), today)
            while (state.setOpens(on, morning)) sit(on, morning, state.nextSet(on)!!, today)
            sit(on, morning + KanaRules.LATE_CHECK_MILLIS, emptyList(), today)
            days += today
        }
        return days
    }

    /** The day [word] first reads as kana: every kana in it met by then. */
    private fun readsOn(word: String, days: List<List<String>>): Int? {
        val met = HashSet<String>()
        days.forEachIndexed { i, kana ->
            met += kana
            if (KanaCourse.unitsIn(word).all { it.text in met }) return i + 1
        }
        return null
    }

    @Test
    fun `the first stories' most used katakana words read as kana within katakana's first three weeks`() {
        val days = days(31)
        for ((i, kana) in days.withIndex()) if (kana.any { KanaCourse.unit(it)!!.script == Script.KATAKANA }) println("day ${i + 1}: ${kana.joinToString(" ")}")
        // The warm-ups', Arrival's, Ramen Night's and The Share House's ten most used, by how often they're seen.
        val words = listOf("アレックス", "ユキ", "ケンタ", "ラーメン", "ミホ", "コーヒー", "ゲーム", "コンビニ", "ゴミ", "ボン")
        val read = words.associateWith { readsOn(it, days) }
        for ((word, on) in read) println("$word: day $on")
        assertEquals(
            mapOf(
                "アレックス" to 13, "ユキ" to 9, "ケンタ" to 15, "ラーメン" to 17, "ミホ" to 19,
                "コーヒー" to 19, "ゲーム" to 23, "コンビニ" to 25, "ゴミ" to 23, "ボン" to 25,
            ),
            read,
        )
    }
}
