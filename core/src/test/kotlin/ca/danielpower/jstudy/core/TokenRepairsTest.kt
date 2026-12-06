package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Each of the reader's token repairs (TokenRepairs.kt) fires on its own example, so a repair can't land
 * without one, nor stay once nothing reads that way any more. Needs only the tokenizer, not the dictionary.
 */
class TokenRepairsTest {
    private val all = TokenRepairs.SPLIT_REPAIRS + TokenRepairs.WORD_REPAIRS

    private fun fired(text: String): Set<Repair<*>> {
        val fired = HashSet<Repair<*>>()
        Tokens.repair(Reader.tokenizer.tokenize(text).map { it.morpheme() }) { fired += it }
        return fired
    }

    @Test
    fun `every repair fires on its own example`() {
        val silent = all.filter { it !in fired(it.example) }
        assertTrue(silent.isEmpty(), "these don't fire on their example: " + silent.joinToString { "${it.name} (${it.example})" })
    }

    @Test
    fun `each repair has a name of its own`() {
        assertEquals(all.size, all.map { it.name }.toSet().size, "two repairs share a name")
    }
}
