package ca.danielpower.jstudy.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whether the Review tab and its badge lead with reading is Home's call (#1944): they read
 * [ca.danielpower.jstudy.data.Repository.readsBeforeReviews], which reads Home's card through core
 * `Suggest.readsBeforeReviews`, and nothing in the app works out reading first on its own, so the tab can't pull one way
 * while Home pulls the other. Comments are left out.
 */
class ReadsFirstSourceTest {
    @Test
    fun `no screen works out reading first apart from Home's card`() {
        val sources = File("src/main/kotlin/ca/danielpower/jstudy").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no app sources found", sources.size > 20)
        val comment = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
        val calls = mutableListOf<String>()
        for (f in sources) {
            val code = f.readText().replace(comment, "")
            // The one line that reads it, Repository's waitsOnReading behind both readsBeforeReviews; stripping exactly that
            // line keeps every other function in the file checked (a block match once ran on through endNext).
            val own = Regex("""private fun waitsOnReading\([^\n]*\n""")
            if (f.name == "Repository.kt") assertEquals("Repository.waitsOnReading isn't one line", 1, own.findAll(code).count())
            val outside = if (f.name == "Repository.kt") code.replace(own, "") else code
            assertTrue("${f.name} reads Pace.readFirst outside Repository.waitsOnReading", "readFirst" !in outside)
            repeat(Regex("""Suggest\.readsBeforeReviews\(""").findAll(code).count()) { calls += f.name }
        }
        // Home's card is read in one place, so the check above has something to check.
        assertEquals(listOf("Repository.kt"), calls)
    }
}
