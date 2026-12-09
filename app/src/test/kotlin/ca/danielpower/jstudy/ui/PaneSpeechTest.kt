package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import ca.danielpower.jstudy.core.GrammarPoint
import ca.danielpower.jstudy.core.GrammarUse
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a screen reader hears from the reader's word pane (#675). */
@RunWith(RobolectricTestRunner::class)
class PaneSpeechTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val ta = GrammarPoint("ta", "～た", 5, "did (plain past)", "", "", "")
    private val teshimau = GrammarPoint("teshimau", "～てしまう", 4, "end up doing", "", "", "")
    private val kita = ReadingWord(
        "来た", "来る", "きた", WordKind.WORD, 1, listOf("past"), listOf(Ruby("来", "き"), Ruby("た", null)),
        grammar = listOf(GrammarUse(ta, 0, 0, 1)),
    )
    private val da = ReadingWord("だ", "だ", "だ", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("だ", null)),
        grammar = listOf(GrammarUse(GrammarPoint("desu", "だ / です", 5, "is", "", "", ""), 0, 0)))

    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
    private fun texts() = compose.onAllNodes(hasAnyText).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].joinToString("") { t -> t.text } }

    @Test
    fun `an opened word is said by its reading and the meaning the pane shows first`() {
        val said = WordSpeech.opened(kita, "to come; to approach")
        assertEquals("きた, to come; to approach", said.text)
        // The reading in a Japanese voice, the English in the phone's own.
        assertEquals(LocaleList("ja"), said.spanStyles.single().item.localeList)
        assertEquals("きた", said.text.substring(said.spanStyles.single().start, said.spanStyles.single().end))
    }

    @Test
    fun `an opened particle or ending is said as its grammar point`() {
        assertEquals("だ / です, is", WordSpeech.opened(da, null).text)
    }

    @Test
    fun `the pane is a polite live region while a word is open, and silent otherwise`() {
        compose.setContent { Box(Modifier.paneSpeech(WordSpeech.opened(kita, "to come"))) }
        val node = compose.onNode(hasAnyText).fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
        assertEquals(listOf("きた, to come"), texts())
        // It sits on top of the card, so there's nothing a double tap on it could do.
        assertEquals(null, node.config.getOrNull(SemanticsActions.OnClick))
    }

    @Test
    fun `an empty pane has no live region`() {
        compose.setContent { Box(Modifier.paneSpeech(null)) }
        val live = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes()
        assertEquals(0, live.size)
    }

    @Test
    fun `the same reading opened again is said again`() {
        // 人、人、人: three words with one text, each opened in turn.
        var place by mutableStateOf(0)
        val said = WordSpeech.opened(kita, "to come")
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.paneSpeech(announced(place, said))) }
        compose.mainClock.advanceTimeBy(ANNOUNCE_GAP_MS + 50)
        assertEquals(listOf("きた, to come"), texts())
        compose.runOnUiThread { place = 1; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(50)
        // Cleared for a moment, so the same text is a change the live region speaks.
        assertEquals(emptyList<String>(), texts())
        compose.mainClock.advanceTimeBy(ANNOUNCE_GAP_MS)
        assertEquals(listOf("きた, to come"), texts())
    }

    @Test
    fun `what's said is cleared once heard, so it isn't left as a stop`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.paneSpeech(announced("note", AnnotatedString("Note: hello")))) }
        compose.mainClock.advanceTimeBy(ANNOUNCE_GAP_MS + 50)
        assertEquals(listOf("Note: hello"), texts())
        compose.mainClock.advanceTimeBy(ANNOUNCE_HOLD_MS)
        assertEquals(emptyList<String>(), texts())
    }

    private val period = ReadingWord("。", "。", "。", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("。", null)))
    private val kitaRun = listOf(kita, period)
    private val notes = listOf(
        listOf(LessonPiece.Japanese("来た。", 0), LessonPiece.English(" means "), LessonPiece.English("here.")),
        listOf(LessonPiece.English("A second paragraph.")),
    )

    @Test
    fun `an opened note is said whole, its Japanese by its readings`() {
        val said = WordSpeech.note(notes, listOf(kitaRun))
        assertEquals("Note: きた。 means here. A second paragraph.", said.text)
        val japanese = said.spanStyles.single()
        assertEquals(LocaleList("ja"), japanese.item.localeList)
        assertEquals("きた。", said.text.substring(japanese.start, japanese.end))
    }

    @Test
    fun `a note is read a paragraph at a time, not a word or mark at a time`() {
        val reading = StoryReading(
            story = SavedStory(1, "s", "S", "", emptyList()),
            paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap(), noteRuns = listOf(kitaRun),
        )
        compose.setContent { WithDefaultFonts { NoteCard(notes, reading, FontFamily.Default) } }
        assertEquals(listOf("注 · NOTE", "きた。 means here.", "A second paragraph."), texts())
    }

    @Test
    fun `each grammar point in a word's line is a button that opens it`() {
        val kicchatta = kita.copy(surface = "切れちゃった", grammar = listOf(GrammarUse(teshimau, 0, 0), GrammarUse(ta, 0, 0)), conjugation = listOf("past"))
        val opened = mutableListOf<String>()
        compose.setContent { GrammarLinks(kicchatta, title = "切れる", points = listOf(teshimau, ta), onOpen = { opened += it.id }) }
        compose.waitForIdle()
        // One stop a part, in reading order: not one line of text with its links unread.
        assertEquals(listOf("切れちゃった:", "てしまう, end up doing", "た, did (plain past)"), texts())
        val buttons = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).fetchSemanticsNodes()
        assertEquals(2, buttons.size)
        for (button in buttons) {
            assertEquals(WordSpeech.OPEN_GRAMMAR, button.config[SemanticsActions.OnClick].label)
            assertEquals(LocaleList("ja"), button.config[SemanticsProperties.Text].single().spanStyles.first().item.localeList)
            button.config[SemanticsActions.OnClick].action!!()
        }
        assertEquals(listOf("teshimau", "ta"), opened)
    }

    @Test
    fun `a grammar card's title is one stop with its English, however much romaji is over it`() {
        val reading = StoryReading(
            story = SavedStory(1, "s", "S", "", emptyList()), paragraphs = listOf(listOf(da)),
            words = emptyMap(), statuses = emptyMap(), unclearKana = setOf("で", "す", "だ"),
        )
        compose.setContent { MaterialTheme { WithDefaultFonts { WordCard(da, reading, emptySet(), {}, {}, {}, {}, null, {}) } } }
        // No romaji, no pattern a piece at a time, and the English only in the title's stop.
        assertEquals(listOf("だ / です, is", "Grammar  ·  N5"), texts().take(2))
        assertEquals(emptyList<String>(), texts().filter { it in listOf("de", "su", "da", " ", "is") })
    }
}
