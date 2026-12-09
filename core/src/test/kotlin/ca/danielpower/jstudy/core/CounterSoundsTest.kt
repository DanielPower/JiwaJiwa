package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CounterSoundsTest {
    private val numbers = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "百", "千", "何")

    /** Each counter after each number, as said: number then counter. */
    private fun said(counter: String) = numbers.joinToString(" ") { n -> CounterSounds.of(n, counter)!!.let { (a, b) -> a + b } }

    @Test
    fun `分 takes p after a doubled number and after ん, so minutes read as #1096 had them`() {
        assertEquals("いっぷん にふん さんぷん よんぷん ごふん ろっぷん ななふん はっぷん きゅうふん じゅっぷん ひゃっぷん せんぷん なんぷん", said("分"))
    }

    @Test
    fun `本 takes p after a doubled number and b after 三, 千 and 何`() {
        assertEquals("いっぽん にほん さんぼん よんほん ごほん ろっぽん ななほん はっぽん きゅうほん じゅっぽん ひゃっぽん せんぼん なんぼん", said("本"))
    }

    @Test
    fun `杯 changes as 本 does`() {
        assertEquals("いっぱい にはい さんばい よんはい ごはい ろっぱい ななはい はっぱい きゅうはい じゅっぱい ひゃっぱい せんばい なんばい", said("杯"))
    }

    @Test
    fun `匹 changes as 本 does`() {
        assertEquals("いっぴき にひき さんびき よんひき ごひき ろっぴき ななひき はっぴき きゅうひき じゅっぴき ひゃっぴき せんびき なんびき", said("匹"))
    }

    @Test
    fun `回 doubles the number before it and keeps its own sound`() {
        assertEquals("いっかい にかい さんかい よんかい ごかい ろっかい ななかい はっかい きゅうかい じゅっかい ひゃっかい せんかい なんかい", said("回"))
    }

    @Test
    fun `階 doubles the number before it and takes g after 三 and 何`() {
        assertEquals("いっかい にかい さんがい よんかい ごかい ろっかい ななかい はっかい きゅうかい じゅっかい ひゃっかい せんかい なんがい", said("階"))
    }

    @Test
    fun `個 doubles the number before it`() {
        assertEquals("いっこ にこ さんこ よんこ ごこ ろっこ ななこ はっこ きゅうこ じゅっこ ひゃっこ せんこ なんこ", said("個"))
    }

    @Test
    fun `曲 doubles the number before it`() {
        assertEquals("いっきょく にきょく さんきょく よんきょく ごきょく ろっきょく ななきょく はっきょく きゅうきょく じゅっきょく ひゃっきょく せんきょく なんきょく", said("曲"))
    }

    @Test
    fun `点 doubles only 一, 八 and 十`() {
        assertEquals("いってん にてん さんてん よんてん ごてん ろくてん ななてん はってん きゅうてん じゅってん ひゃくてん せんてん なんてん", said("点"))
    }

    @Test
    fun `every counter it knows is tested above, and a pair it doesn't know has no sound`() {
        assertEquals(setOf("分", "本", "杯", "匹", "回", "階", "個", "曲", "点"), CounterSounds.counters)
        assertNull(CounterSounds.of("三", "人"))
        assertNull(CounterSounds.of("万", "本"))
        assertEquals(listOf("分", "本", "杯", "匹", "階"), CounterSounds.counters.filter { CounterSounds.changes("何", it) })
        assertEquals(false, CounterSounds.changes("二", "本"))
        assertEquals(false, CounterSounds.changes("六", "点"))
        assertEquals("せん", CounterSounds.sound("千"))
    }
}
