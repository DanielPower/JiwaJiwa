package ca.danielpower.jstudy.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The line saying reading lowered the reviews past today's limit is `Pace.readCreditLine`'s call (#1951): every screen
 * that names that count draws what the one function gives it, and none words or decides the line itself.
 */
class ReadCreditNoteSourceTest {
    private val sources = File("src/main/kotlin/ca/danielpower/jstudy").walkTopDown().filter { it.extension == "kt" }.toList()
    private val comment = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
    private fun code(f: File) = f.readText().replace(comment, "")

    @Test
    fun `every screen that names the count past today's limit draws the line from Pace readCreditLine`() {
        assertTrue("no app sources found", sources.size > 20)
        val names = Regex("""overLimitCount|reviewsOverLimit|pastLimitLabel|\.pastLimit\b|reviewTabLeftLine|endPastLimit|orPastLimitLine|sittingEndLine""")
        // The screens draw; the rest build their text and state.
        val builders = setOf("Repository.kt", "AppViewModel.kt", "ScreenState.kt")
        val drawers = sources.filter { names.containsMatchIn(code(it)) && it.name !in builders }.map { it.name }.toSortedSet()
        assertEquals(setOf("HomeScreen.kt", "Screens.kt", "StoryEnd.kt"), drawers)
        for (name in drawers) {
            val f = sources.single { it.name == name }
            assertTrue("$name names the count but draws no ReadCreditNote", "ReadCreditNote(" in code(f))
            assertTrue("$name doesn't take the line from Pace.readCreditLine", "readCreditLine" in code(f))
        }
        // And the Done and DayEnd screens are handed it by the view model that builds them.
        assertEquals(2, Regex("""creditLine = pace\.readCreditLine""").findAll(code(sources.single { it.name == "AppViewModel.kt" })).count())
    }

    @Test
    fun `nothing but core words or decides the line`() {
        for (f in sources) {
            val c = code(f)
            assertFalse("${f.name} words the line itself", "counted as reviews" in c)
            if (f.name != "Repository.kt") {
                assertFalse("${f.name} decides whether the line shows", "creditsLoweredToday" in c || "creditNoteSeenToday" in c)
            }
        }
    }
}
