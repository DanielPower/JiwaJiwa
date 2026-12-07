package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NeedsFileTest {
    private fun catalog(vararg ids: String) = StoryCatalog(
        listOf(PathSeries("s", "S", "", emptyList(), ids.mapIndexed { i, id -> Chapter(PathStory(id, id, "", emptyList()), i + 1, null, emptyList()) })),
        emptyList(),
    )

    private val needs = mapOf(
        "s/1" to StepNeeds(
            listOf(StepWord(101, "猫"), StepWord(null, "ふ\"ん\\あ\n"), StepWord(103, "見る"), StepWord(5_000_000_000, "長い")),
            12, setOf("te", "ta"), emptySet(), packedLeads = "te:0:1:3", brings = listOf("te"),
        ),
        "s/2" to StepNeeds(listOf(StepWord(103, "見る"), StepWord(101, "ねこ")), 2, emptySet(), emptySet()),
        "s/3" to StepNeeds(emptyList(), 0, emptySet(), emptySet()),
    )

    @Test
    fun `needs read back as written, odd forms, large ids and empty chapters included`() {
        val read = StoryPath.parseNeeds(StoryPath.writeNeeds(needs), catalog("s/1", "s/2", "s/3"))
        assertEquals(needs, read)
        assertEquals(listOf("s/1", "s/2", "s/3"), read.keys.toList(), "in the catalog's order")
        assertEquals(listOf("ta", "te"), read.getValue("s/1").grammar.toList(), "grammar in point order")
    }

    @Test
    fun `each word and form is written once, and a chapter that writes a word differently keeps its own form`() {
        val written = StoryPath.writeNeeds(needs).decodeToString()
        assertEquals(1, Regex("見る").findAll(written).count())
        assertEquals(1, Regex("猫").findAll(written).count())
        val read = StoryPath.parseNeeds(StoryPath.writeNeeds(needs), catalog("s/1", "s/2", "s/3"))
        assertSame(read.getValue("s/1").words[2], read.getValue("s/2").words[0], "one StepWord for a word in every chapter")
        assertEquals(StepWord(101, "ねこ"), read.getValue("s/2").words[1])
    }

    @Test
    fun `what a chapter teaches comes from the catalog`() {
        val chapters = listOf(Chapter(PathStory("s/1", "s/1", "", emptyList(), teaches = listOf("count")), 1, "count", emptyList()))
        val read = StoryPath.parseNeeds(StoryPath.writeNeeds(needs.filterKeys { it == "s/1" }), StoryCatalog(listOf(PathSeries("s", "S", "", emptyList(), chapters)), emptyList()))
        assertEquals(setOf("count"), read.getValue("s/1").teaches)
    }

    @Test
    fun `new words read through the word table are the ones a plain list gives`() {
        val read = StoryPath.parseNeeds(StoryPath.writeNeeds(needs), catalog("s/1", "s/2", "s/3"))
        val asked = mutableListOf<Long>()
        val known = KnownWords { id -> asked += id; id == 101L || id == 5_000_000_000 }
        for ((id, n) in read) {
            assertTrue(n.words is TableWords)
            assertEquals(StoryPath.newWords(needs.getValue(id).words) { it == 101L || it == 5_000_000_000 }, StoryPath.newWords(n.words, known), id)
        }
        // Once for each word in the table, not each chapter that has it: 101 is there twice, with its two forms.
        assertEquals(listOf(101L, 101L, 103L, 5_000_000_000), asked.sorted())
        assertEquals(listOf(StepWord(null, "ふ\"ん\\あ\n"), StepWord(103, "見る")), StoryPath.gap(read.getValue("s/1"), known, emptySet()).words)
    }

    @Test
    fun `the catalog is asked for only once the file is read`() {
        val written = StoryPath.writeNeeds(needs)
        var asked = false
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds(written.copyOf(written.size - 3)) { asked = true; catalog("s/1", "s/2", "s/3") } }
        assertEquals(false, asked)
    }

    @Test
    fun `a chapter missing from needs, or a broken file, fails`() {
        val written = StoryPath.writeNeeds(needs)
        assertFailsWith<IllegalStateException> { StoryPath.parseNeeds(written, catalog("s/1", "s/2", "s/3", "s/4")) }
        for (cut in listOf(0, 3, 10, written.size / 2, written.size - 1)) {
            assertFailsWith<IllegalArgumentException>("cut at $cut") { StoryPath.parseNeeds(written.copyOf(cut), catalog("s/1")) }
        }
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds(written + byteArrayOf(0), catalog("s/1")) }
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds("{\"s/1\": {}}".encodeToByteArray(), catalog("s/1")) }
        // A count no file that size could hold, and a word past the end of the table.
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds(byteArrayOf('J'.code.toByte(), 'W'.code.toByte(), 'N'.code.toByte(), 1, -1, -1, -1, 7), catalog("s/1")) }
        val one = StoryPath.writeNeeds(mapOf("s/1" to StepNeeds(listOf(StepWord(1, "a")), 1, emptySet(), emptySet())))
        assertFailsWith<IllegalArgumentException> { StoryPath.parseNeeds(one.copyOf().also { it[it.size - 1] = 9 }, catalog("s/1")) }
    }
}
