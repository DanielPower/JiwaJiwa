package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The first-week accessibility pass's findings (#1792 to #1796), as TalkBack and a finger meet them. */
@RunWith(RobolectricTestRunner::class)
class FirstWeekA11yTest {
    @get:Rule val compose = composeRuleWithActivity()

    /** The parts of [text] marked as Japanese. */
    private fun japanese(text: AnnotatedString) =
        text.spanStyles.filter { it.item.localeList == WordSpeech.JAPANESE }.map { text.text.substring(it.start, it.end) }

    private fun said(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsProperties.Text].single()

    /** [content] at text size 1.0 and 2.0, one under the other, or at [scale] alone. */
    private fun at(vararg scales: Float, content: @Composable () -> Unit) = compose.setContent {
        val density = LocalDensity.current
        Column {
            for (scale in scales) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) { MaterialTheme { WithDefaultFonts { content() } } }
            }
        }
    }

    private fun texts() = compose.onAllNodes(SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null })
        .fetchSemanticsNodes()

    @Test
    fun `a word's speaker is said with its kana in a Japanese voice, a kana's by its sound as before`() {
        at(1f) {
            Column {
                SayButton(label = "Say にほん") {}
                SayButton(label = "Say ka") {}
            }
        }
        assertEquals(listOf("にほん"), japanese(said("Say にほん")))
        // Romaji has nothing to mark, so it stays a description, said by an English voice.
        compose.onNodeWithContentDescription("Say ka").assertExists()
    }

    @Test
    fun `a speaker drawn 36 dp still takes a tap past what's drawn, as Compose gives it 48 dp to touch`() {
        var taps = 0
        at(1f) {
            Column(Modifier.padding(20.dp)) {
                SayButton(label = "Say にほん") { taps++ }
                Box(Modifier.size(10.dp).testTag("under speaker"))
            }
        }
        val speaker = compose.onNodeWithText("Say にほん").getUnclippedBoundsInRoot()
        assertEquals(36.dp, speaker.height)
        assertEquals(20.dp + 36.dp, compose.onNodeWithTag("under speaker").getUnclippedBoundsInRoot().top)
        // 5 dp above and left of it: within 48 dp of its centre.
        compose.onNodeWithText("Say にほん").performTouchInput { click(Offset(-5.dp.toPx(), -5.dp.toPx())) }
        assertEquals(1, taps)
    }

    @Test
    fun `Home's card title says its Japanese in a Japanese voice and no ～, drawn as written`() {
        at(1f, 2f) { Box(Modifier.width(320.dp)) { CardTitle("～た (past), then Landed?", emptySet()) } }
        val titles = texts().map { it.config[SemanticsProperties.Text].single() }
        assertEquals(2, titles.size)
        for (title in titles) {
            assertEquals("た (past), then Landed?", title.text)
            assertEquals(listOf("た"), japanese(title))
        }
    }

    @Test
    fun `a title with kana not practised yet is said without its romaji`() {
        at(1f) { Box(Modifier.width(320.dp)) { CardTitle("～ている, then Ch. 3", setOf("て", "い", "る")) } }
        val title = texts().single().config[SemanticsProperties.Text].single()
        assertEquals("ている, then Ch. 3", title.text)
        assertEquals(listOf("ている"), japanese(title))
    }

    @Test
    fun `a warm-up's kana line is said in a Japanese voice`() {
        val line = WordSpeech.spoken("Kana warm-ups · あ い う え お, then a short read")
        assertEquals(listOf("あ", "い", "う", "え", "お"), japanese(line))
    }

    @Test
    fun `a note about 。 and 、 names them, in Japanese`() {
        val said = spokenText("。 ends a sentence, like a period, and 、 is a comma.")
        assertEquals("まる ends a sentence, like a period, and てん is a comma.", said.text)
        assertEquals(listOf("まる", "てん"), japanese(said))
        assertEquals("A line in かぎかっこ with no name", spokenText("A line in 「」 with no name").text)
        assertEquals("A line in かぎかっこ with no name", spokenText("A line in 「 」 with no name").text)
        assertEquals("A title goes in にじゅうかぎかっこ", spokenText("A title goes in 『』").text)
        // Punctuation in a Japanese line is said with it, as before.
        assertEquals("行けたら、行く", spokenText("行けたら、行く").text)
    }

    @Test
    fun `section labels are headings, held at large text or not`() {
        // One drawn as written, one with its dot held to the word before it, which TalkBack reads from another node.
        at(1f, 2f) { Column { SectionLabel("Streak"); SectionLabel("Read · 31") } }
        val nodes = texts()
        assertEquals(listOf("STREAK", "READ · 31", "STREAK", "READ · 31"), nodes.map { it.config[SemanticsProperties.Text].single().text })
        for (node in nodes) assertTrue(SemanticsProperties.Heading in node.config)
    }
}
