package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NeedsReaderTest {
    private fun catalog(vararg ids: String) = StoryCatalog(
        listOf(PathSeries("s", "S", "", emptyList(), ids.mapIndexed { i, id -> Chapter(PathStory(id, id, "", emptyList()), i + 1, null, emptyList()) })),
        emptyList(),
    )

    @Test
    fun `needs read back as any JSON parser reads them, spaces, escapes and fields it doesn't know included`() {
        val json = """
            { "s/1" : { "running" : 12, "grammar" : [ "te", "ta" ], "extra": {"a": [1, -2.5, true, null, "x"]},
                        "words" : [ [ 101, "猫" ], ["ふ\"ん\\あ\n"], [ 102 , "見る" ] ], "leads": "te:0:1:3", "brings": ["te"] },
              "s/2": {"running":0,"grammar":[],"words":[]} }
        """
        val read = StoryPath.parseNeeds(json, catalog("s/1", "s/2"))
        assertEquals(
            StepNeeds(listOf(StepWord(101, "猫"), StepWord(null, "ふ\"ん\\あ\n"), StepWord(102, "見る")), 12, setOf("te", "ta"), emptySet(), packedLeads = "te:0:1:3", brings = listOf("te")),
            read.getValue("s/1"),
        )
        assertEquals(StepNeeds(emptyList(), 0, emptySet(), emptySet()), read.getValue("s/2"))
    }

    @Test
    fun `a word's form is written once, and a chapter that writes it differently keeps its own`() {
        val needs = mapOf(
            "s/1" to StepNeeds(listOf(StepWord(101, "猫"), StepWord(null, "ふん"), StepWord(103, "見る")), 3, emptySet(), emptySet()),
            "s/2" to StepNeeds(listOf(StepWord(103, "見る"), StepWord(101, "ねこ")), 2, emptySet(), emptySet()),
        )
        val written = StoryPath.writeNeeds(needs)
        assertEquals(1, Regex("見る").findAll(written).count(), written)
        assertEquals(needs, StoryPath.parseNeeds(written, catalog("s/1", "s/2")))
        // The table may come last.
        val last = "{\n" + written.lines().drop(2).dropLast(2).joinToString("\n") + ",\n" + written.lines()[1].removeSuffix(",") + "\n}\n"
        assertEquals(needs, StoryPath.parseNeeds(last, catalog("s/1", "s/2")), last)
    }

    @Test
    fun `a chapter missing from needs, or a broken file, fails`() {
        assertFailsWith<IllegalStateException> { StoryPath.parseNeeds("""{"s/1": {"running": 1, "grammar": [], "words": []}}""", catalog("s/1", "s/2")) }
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds("""{"s/1": {"running": 1 "grammar": []}}""", catalog("s/1")) }
        val whole = """{"s/1": {"running": 1, "grammar": [], "words": [[5, "猫"]]}}"""
        for (cut in listOf(10, 22, whole.length - 3)) {
            assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds(whole.take(cut), catalog("s/1")) }
        }
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds("$whole {}", catalog("s/1")) }
    }
}
