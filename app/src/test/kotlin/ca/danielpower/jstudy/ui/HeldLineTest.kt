package ca.danielpower.jstudy.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import ca.danielpower.jstudy.core.KanaCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's card lines at large text (#1132). */
@RunWith(RobolectricTestRunner::class)
class HeldLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun aChapterNumberStaysWithTheTitleAndADotWithTheTextBeforeIt() {
        assertEquals("or read The Umbrella Thief\u00a03", heldLine("or read The Umbrella Thief 3"))
        assertEquals("or read Arrival\u00a09 first", heldLine("or read Arrival 9 first"))
        assertEquals("Arrival\u00a0· 4\u00a0new\u00a0words", heldLine("Arrival · 4 new words"))
        assertEquals("or review 41 due", heldLine("or review 41 due"))
    }

    @Test
    fun aCountOfCardsStaysWhole() {
        // At text size 2.0 the Review tab's button and Read's nudge broke "29 / cards".
        assertEquals("Keep reviewing\u00a0· 29\u00a0cards", heldLine("Keep reviewing · 29 cards"))
        assertEquals("Review\u00a0· 1\u00a0card", heldLine("Review · 1 card"))
        assertEquals("cards to go", heldLine("cards to go"))
    }

    @Test
    fun everyCountStaysWithItsUnit() {
        // At text size 2.0 the finish page's Next broke "3 / new words" (#1814) and Home's kana card "About / 1 minute" (#1813).
        assertEquals("Next: 8. The konbini\u00a0· 3\u00a0new\u00a0words", heldLine("Next: 8. The konbini · 3 new words"))
        assertEquals("15\u00a0kana to check\u00a0· About\u00a01\u00a0minute", heldLine("15 kana to check · About 1 minute"))
        assertEquals("25\u00a0kana to check, 5\u00a0new\u00a0· About\u00a04\u00a0minutes", heldLine("25 kana to check, 5 new · About 4 minutes"))
        assertEquals("Kana, then 12\u00a0word\u00a0cards", heldLine("Kana, then 12 word cards"))
        assertEquals("5 of about\u00a020\u00a0words today", heldLine("5 of about 20 words today"))
        assertEquals("Sora's First Term continues: 3\u00a0new\u00a0chapters", heldLine("Sora's First Term continues: 3 new chapters"))
        // Not a count: a chapter's number, or a word that only starts like a unit.
        assertEquals("Next: 8. The konbini", heldLine("Next: 8. The konbini"))
        assertEquals("3 newer things", heldLine("3 newer things"))
    }

    @Test
    fun homesTimeIsWholeAtAnySize() {
        // The kana card's time holds itself, as the review card's always has (#1813).
        val line = checksThenWarmUpLine(KanaCounts(new = 0, check = 15, clear = 0, total = 46), row = 0)
        assertTrue(line, line.substringAfter("· ").matches(Regex("About\u00a0\\d+\u00a0minutes?")))
    }

    @Test
    fun noLineCanStartWithADot() {
        assertEquals("52 today\u00a0· 512 more\u00a0· About 13 minutes", heldDots("52 today · 512 more · About 13 minutes"))
        // The reader's pane spaces its dots wider.
        assertEquals("from 来る\u00a0\u00a0·  N5\u00a0\u00a0·  New", heldDots("from 来る  ·  N5  ·  New"))
        assertEquals("N5 stories done\u00a0· ", heldDots("N5 stories done · "))
        assertEquals("き·re·い", heldDots("き·re·い"))
    }

    @Test
    fun aDotIsHeldAtOrdinaryTextTooAndReadAsWritten() {
        var drawn = ""
        compose.setContent {
            WithDefaultFonts { HeldLine("Next: 10. Title · 3 new words") { shown, _ -> drawn = shown; Text(shown) } }
        }
        compose.onNodeWithText("Next: 10. Title · 3 new words").assertExists()
        assertEquals("Next: 10. Title\u00a0· 3 new words", drawn)
    }

    @Test
    fun talkBackReadsTheOrLineAsWritten() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { WithDefaultFonts { OrLine("read Arrival 9 first") {} } }
        }
        compose.onNodeWithText("or read Arrival 9 first").assertExists()
    }
}
