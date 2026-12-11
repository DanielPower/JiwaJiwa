package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLookNote
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Kana and the words they spell are marked as Japanese for TalkBack on the kana
 * pages and a chapter's end page, so a Japanese voice says them and the English
 * around them stays in the phone's own: an English voice skips kana or names them.
 */
@RunWith(RobolectricTestRunner::class)
class KanaVoiceTest {
    @get:Rule val compose = composeRuleWithActivity()

    /** The parts of [text] marked as Japanese. */
    private fun japanese(text: AnnotatedString) =
        text.spanStyles.filter { it.item.localeList == WordSpeech.JAPANESE }.map { text.text.substring(it.start, it.end) }

    private fun said(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        .config[SemanticsProperties.Text].single()

    @Test
    fun `only the kana and kanji in a line are marked, the word joiners between kana kept in`() {
        assertEquals(listOf("か⁠お"), japanese(WordSpeech.marked("in か⁠お (kao), “face”")))
        assertEquals(listOf("日本", "ついに"), japanese(WordSpeech.marked("日本 nihon, ついに tsuini")))
        assertEquals(emptyList<String>(), japanese(WordSpeech.marked("ka → ga")))
    }

    @Test
    fun `a lesson row's kana and its example are said in Japanese, its sound in English`() {
        val (word, meaning) = KanaCourse.examples.getValue("か")
        val line = KanaCourse.exampleLine("か", word, word, meaning)
        compose.setContent { MaterialTheme { WithDefaultFonts { Box(Modifier.width(312.dp)) { KanaRow("か", "ka", listOf(line), onSay = {}) } } } }
        assertEquals(listOf("か"), japanese(said("か")))
        assertEquals(listOf("か⁠お"), japanese(said(wholeWords(line))))
        assertEquals(emptyList<String>(), japanese(said("ka")))
        compose.onNodeWithContentDescription("Say ka").assertExists()
    }

    @Test
    fun `a lookalike's kana are said in Japanese and each is a full-size target`() {
        compose.setContent { MaterialTheme { WithDefaultFonts { LookAlike(listOf(KanaLookNote("お", listOf("あ"), "お has a short stroke; あ doesn't.")), onSay = {}) } } }
        for (kana in listOf("お", "あ")) {
            assertEquals(listOf(kana), japanese(said(kana)))
            val tile = compose.onNodeWithText(kana).getUnclippedBoundsInRoot()
            assertTrue("$kana's tile is ${tile.right - tile.left} wide", tile.right - tile.left >= 48.dp)
        }
        assertEquals(listOf("お", "あ"), japanese(said("お has a short stroke; あ doesn't.")))
    }

    @Test
    fun `a sound to kana question's answers are said in Japanese, a kana to sound question's in English`() {
        val kana = listOf("あ", "い", "う", "え")
        val sounds = listOf("a", "i", "u", "e")
        val bySound = KanaQuestion(KanaCourse.unit("あ")!!, true, "a", kana, "あ", kana)
        val byKana = KanaQuestion(KanaCourse.unit("あ")!!, false, "あ", sounds, "a", kana)
        var question by mutableStateOf(bySound)
        compose.setContent {
            MaterialTheme {
                val step = KanaStep.Ask(question, 0, false)
                KanaQuestionPage(Screen.Kana(step), step, {}, {}, {}, {}, {}, FontFamily.Default)
            }
        }
        for (k in kana) assertEquals(listOf(k), japanese(said(k)))
        question = byKana
        compose.waitForIdle()
        for (s in sounds) assertEquals(emptyList<String>(), japanese(said(s)))
    }

    @Test
    fun `an end page's new word and its reading are said in Japanese`() {
        val word = Word(5, "日本", "にほん", false, null, 5, listOf(Sense(emptyList(), listOf("Japan"), null)))
        compose.setContent { MaterialTheme { WithDefaultFonts { Column { ImpactWord(word, "日本", setOf("ほ"), {}, knew = false) } } } }
        assertEquals(listOf("日本"), japanese(said("日本")))
        assertEquals(listOf("にほん"), japanese(said("にほん")))
        compose.onAllNodesWithText("Japan", useUnmergedTree = true).fetchSemanticsNodes().single()
    }
}
