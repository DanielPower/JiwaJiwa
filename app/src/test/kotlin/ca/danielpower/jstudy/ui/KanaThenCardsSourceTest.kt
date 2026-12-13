package ca.danielpower.jstudy.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A kana sitting that goes on to word cards is named one way, with one count, on Home's card and the Review tab (#1996):
 * both say core `kanaThenCards`, and Home's count comes through core `Suggest.kanaFirst` from the [ca.danielpower.jstudy.core.Pace]
 * the Review tab and its badge count with ([ca.danielpower.jstudy.core.Pace.sittingCards]). Home had said "Kana, then 22
 * word cards" from the cards due now while the tab said "Kana first, then 25 cards" with the 3 coming due. Comments are
 * left out.
 */
class KanaThenCardsSourceTest {
    private val comment = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
    private val sources = File("src/main/kotlin/ca/danielpower/jstudy").walkTopDown().filter { it.extension == "kt" }
        .associate { it.name to it.readText().replace(comment, "") }

    @Test
    fun `no screen words a kana sitting's cards apart from kanaThenCards`() {
        assertTrue("no app sources found", sources.size > 20)
        for ((name, code) in sources) {
            assertTrue("$name words \"Kana first\" itself", "\"Kana first" !in code)
            assertTrue("$name words \"Kana, then\" itself", "\"Kana, then" !in code)
        }
        val calls = sources.flatMap { (name, code) -> List(Regex("""\bkanaThenCards\(""").findAll(code).count()) { name } }.sorted()
        // Home's card and the Review tab's Start studying, so the check above has something to check.
        assertEquals(listOf("HomeScreen.kt", "Screens.kt"), calls)
    }

    @Test
    fun `Home's kana card counts its cards with the pace the Review tab counts with`() {
        val calls = sources.flatMap { (name, code) -> Regex("""Suggest\.kanaFirst\(([^()]*)\)""").findAll(code).map { name to it.groupValues[1] }.toList() }
        assertEquals(listOf("HomeScreen.kt" to "d.next, d.daysAway, d.pace"), calls)
        // The card's title takes the sitting's count from it, not the cards due alone.
        val home = sources.getValue("HomeScreen.kt")
        assertTrue("Home's kana card doesn't count KanaFirst.cards", "val cards = first.cards" in home)
        // The Review tab's Today, its Start studying line and its badge count Pace.sittingCards.
        assertTrue("the Review tab doesn't count Pace.sittingCards", "val due = pace.sittingCards" in sources.getValue("Screens.kt"))
        assertTrue("the badge doesn't count Pace.sittingCards", "pace.sittingCards," in sources.getValue("AppViewModel.kt"))
    }
}
