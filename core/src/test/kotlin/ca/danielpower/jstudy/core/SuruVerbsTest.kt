package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SuruVerbsTest {
    private fun word(surface: String, lemma: String, id: Long?, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, lemma, "", kind, id, emptyList(), emptyList())

    private val spellings = mapOf(1L to listOf("運転", "うんてん"), 2L to listOf("電話", "でんわ"), 3L to listOf("愛する", "あいする"), 4L to listOf("話", "はなし"))

    @Test
    fun `a noun written with する is used as a verb, conjugated or not`() {
        val paragraphs = listOf(
            listOf(word("運転した", "運転する", 1), word("電話", "電話", 2)),
            listOf(word("話す", "話す", 4), word("愛する", "愛する", 3), word("する", "する", 5)),
        )
        // 電話 only as a noun; 話す isn't 話 with する; 愛する is its own verb.
        assertEquals(setOf(1L), SuruVerbs.of(paragraphs) { spellings[it].orEmpty() })
    }

    @Test
    fun `verbs json round-trips, leaving out chapters with none`() {
        val verbs = mapOf("white-car/the-white-car" to setOf(1172830L, 1320140L), "arrival/one" to emptySet())
        val json = SuruVerbs.write(verbs)
        assertEquals("{\n \"white-car/the-white-car\": [1172830,1320140]\n}\n", json)
        assertEquals(mapOf("white-car/the-white-car" to setOf(1172830L, 1320140L)), SuruVerbs.parse(json))
        assertEquals(emptyMap(), SuruVerbs.parse(SuruVerbs.write(emptyMap())))
    }
}
