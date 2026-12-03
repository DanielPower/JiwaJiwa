package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StoryKanaTest {
    @Test
    fun `a text's kana are the course's units, each once, with no kanji or punctuation`() {
        assertEquals(listOf("だ", "つ", "い", "に"), StoryKana.inText("日本だ。ついに、日本だ！"))
        assertEquals(listOf("ア", "レ", "ッ", "ク", "ス", "しゃ", "い", "ま", "せ"), StoryKana.inText("アレックス|「しゃいませ」"))
    }

    @Test
    fun `the prologue gives the vowels and the か, さ, た and な rows`() {
        val prologue = StoryKana.prologue
        assertEquals(25, prologue.size)
        assertTrue("に" in prologue && "の" in prologue && "だ" !in prologue && "は" !in prologue)
    }

    @Test
    fun `chapters' kana are written and read back, leaving out the ones with none`() {
        val kana = mapOf("arrival/narita" to listOf("ア", "レ"), "arrival/the-room" to emptyList())
        val json = StoryKana.write(kana)
        assertEquals(mapOf("arrival/narita" to listOf("ア", "レ")), StoryKana.parse(json))
        assertEquals("{}\n", StoryKana.write(emptyMap()))
    }
}
