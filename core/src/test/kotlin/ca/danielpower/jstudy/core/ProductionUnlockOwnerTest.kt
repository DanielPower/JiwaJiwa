package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Whether a word's English → Japanese card unlocks is decided in one place, `Reviewer.unlocksProduction` (#1925): an
 * answer, a read, a word marked known and a filled word met all ask it, so a change to the rule is made once.
 */
class ProductionUnlockOwnerTest {
    @Test
    fun `only the unlock rule and its constant read the mastery that unlocks English to Japanese`() {
        val comment = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
        // Core's sources and the app's, so a screen or the repository working it out again is caught too.
        val roots = listOf(File("src/main/kotlin"), File("../app/src/main/kotlin"))
        assertEquals(listOf(true, true), roots.map { it.isDirectory })
        val uses = roots.flatMap { it.walk() }.filter { it.extension == "kt" }
            .associate { f -> f.name to Regex("""\bPRODUCTION_AT\b""").findAll(f.readText().replace(comment, "")).count() }
            .filterValues { it > 0 }
        // Its definition, and the one read in Reviewer.unlocksProduction.
        assertEquals(mapOf("Mastery.kt" to 1, "Cards.kt" to 1), uses)
    }
}
