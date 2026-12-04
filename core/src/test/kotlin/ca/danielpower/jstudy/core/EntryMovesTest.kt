package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EntryMovesTest {
    @Test
    fun `every link override in the dictionary build moves its cards`() {
        val links = File("../tools/dictionary/overrides.csv").readLines()
            .filter { !it.startsWith("#") }
            .map { it.split(",") }
            .filter { it.size == 3 && it[1].trim() == "link" }
            .map { it[0].trim().toLong() to it[2].trim().toLong() }
        assertTrue(links.isNotEmpty())
        assertEquals(emptyList(), links.filter { it !in EntryMoves.ALL })
    }

    @Test
    fun `no entry moves to itself or moves twice`() {
        assertTrue(EntryMoves.ALL.none { (from, to) -> from == to })
        assertEquals(EntryMoves.ALL.size, EntryMoves.ALL.map { it.first }.distinct().size)
    }
}
