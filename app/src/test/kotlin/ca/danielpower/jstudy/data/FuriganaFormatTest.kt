package ca.danielpower.jstudy.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The dictionary's compact furigana reads as the same segments the JSON before it did (#472). */
@RunWith(RobolectricTestRunner::class)
class FuriganaFormatTest {
    @Test
    fun `compact furigana reads back segments with and without a reading`() {
        assertEquals(
            listOf(FuriganaSegment("お", null), FuriganaSegment("母", "かあ"), FuriganaSegment("さん", null)),
            Dictionary.parseFurigana("お;母|かあ;さん"),
        )
        assertEquals(listOf(FuriganaSegment("今日", "きょう")), Dictionary.parseFurigana("今日|きょう"))
    }

    @Test
    fun `thousands of real words read the same as from their old JSON`() {
        val rows = javaClass.getResourceAsStream("/furigana_sample.tsv")!!.bufferedReader().readLines()
            .filterNot { it.startsWith("#") }
            .map { it.split('\t') }
        assertTrue(rows.size >= 2000)
        assertTrue(rows.any { (_, compact) -> compact == "Ａ|エー;Ｂ|ビー;Ｃ|シー;順|じゅん" })
        for ((json, compact) in rows) assertEquals(compact, fromJson(json), Dictionary.parseFurigana(compact))
    }

    /** How the app read the column before. */
    private fun fromJson(json: String): List<FuriganaSegment> {
        val array = JSONArray(json)
        return List(array.length()) {
            val segment = array.getJSONArray(it)
            FuriganaSegment(segment.getString(0), if (segment.isNull(1)) null else segment.getString(1))
        }
    }
}
