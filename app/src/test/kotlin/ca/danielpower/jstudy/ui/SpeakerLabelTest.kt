package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Speaker labels show readings as the text's words do, for each kana setting (#735). */
@RunWith(RobolectricTestRunner::class)
class SpeakerLabelTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(vararg ruby: Pair<String, String?>, id: Long? = null, kind: WordKind = WordKind.WORD) =
        ruby.joinToString("") { it.first }.let { surface ->
            ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, id, emptyList(), ruby.map { Ruby(it.first, it.second) })
        }

    // As the story tools read them: 男の人 is three words.
    private val man = listOf(word("男" to "おとこ", id = 1), word("の" to null, kind = WordKind.GRAMMAR), word("人" to "ひと", id = 2))
    private val manager = listOf(word("店" to "てん", "長" to "ちょう", id = 3))
    private val mother = listOf(word("母" to "はは", id = 4))
    private val yuki = listOf(word("ユキ" to null, kind = WordKind.NAME))
    private val labels = listOf(man, manager, mother, yuki)

    private fun reading(known: KanaKnown, statuses: Map<Long, WordStatus> = emptyMap()) = StoryReading(
        story = SavedStory(1, "ch1", "Ch", "男の人|「あ」\n店長|「あ」\n母|「あ」\nユキ|「あ」"),
        paragraphs = List(4) { listOf(word("「" to null, kind = WordKind.PUNCTUATION)) },
        speakers = listOf("男の人", "店長", "母", "ユキ"),
        words = emptyMap(),
        statuses = statuses,
        unreadKana = KanaCourse.units.filter { !known.covers(it.script) }.map { it.text }.toSet(),
        labels = labels,
    )

    /** Each label as drawn: each piece's text, and the reading over it, if one shows. */
    private fun StoryReading.drawn(label: List<ReadingWord>) = labelPieces(label).map { (piece, shown) -> piece.base to piece.ruby?.takeIf { shown } }

    @Test
    fun `reading no kana, a label has romaji over each kanji and kana`() {
        val r = reading(KanaKnown.NONE)
        assertEquals(listOf("男" to "otoko", "の" to "no", "人" to "hito"), r.drawn(man))
        assertEquals(listOf("店" to "ten", "長" to "chou"), r.drawn(manager))
        assertEquals(listOf("母" to "haha"), r.drawn(mother))
        assertEquals(listOf("ユ" to "yu", "キ" to "ki"), r.drawn(yuki))
        assertEquals(true, r.labelPieces(man).all { it.first.romaji })
    }

    @Test
    fun `reading hiragana only, a label has furigana over its kanji and romaji over katakana`() {
        val r = reading(KanaKnown.HIRAGANA)
        assertEquals(listOf("男" to "おとこ", "の" to null, "人" to "ひと"), r.drawn(man))
        assertEquals(listOf("店" to "てん", "長" to "ちょう"), r.drawn(manager))
        assertEquals(listOf("母" to "はは"), r.drawn(mother))
        assertEquals(listOf("ユ" to "yu", "キ" to "ki"), r.drawn(yuki))
    }

    @Test
    fun `reading both kana, a label's furigana fades with its words' mastery, as the text's does`() {
        val r = reading(KanaKnown.BOTH)
        assertEquals(listOf("男" to "おとこ", "の" to null, "人" to "ひと"), r.drawn(man))
        assertEquals(listOf("店" to "てん", "長" to "ちょう"), r.drawn(manager))
        assertEquals(listOf("ユキ" to null), r.drawn(yuki))
        // 母 mastered: no furigana over it, in the text or its label.
        val known = reading(KanaKnown.BOTH, mapOf(4L to WordStatus(CardState.REVIEW, suspended = false, mastery = 80)))
        assertEquals(listOf("母" to null), known.drawn(mother))
        assertEquals(listOf(RubyPiece("母", "はは")), known.labelPieces(mother).map { it.first })
    }

    @Test
    fun `a label's readings are set as a word's, overhanging its kana and hanging into the margin before it`() {
        // 女の人 with its furigana, each character 10 wide: おんな 24, ひと 16.
        val pieces = listOf(RubyPiece("女", "おんな") to true, RubyPiece("の", null) to false, RubyPiece("人", "ひと") to true)
        val (places, width) = labelPlaces(pieces, listOf(10, 10, 10), listOf(24, 0, 16), em = 10f)
        // おんな runs half the の's width over it, and ひと a little over it from the other side: no gap after 女.
        assertEquals(listOf(19f, 10f, 13f), places.map { it.width })
        // おんな's other overhang hangs before the label, so 女 starts at the margin, level with other names.
        assertEquals(7f, places.first().baseAt)
        assertEquals(19 + 10 + 13 - 7, width)
        // 店長 under てんちょう: no indent, the reading hangs both ways.
        val (_, manager) = labelPlaces(listOf(RubyPiece("店長", "てんちょう") to true), listOf(20), listOf(30), em = 10f)
        assertEquals(25, manager)
    }

    @Test
    fun `a speaker with no words read for them is drawn as written`() {
        val r = StoryReading(SavedStory(1, "ch1", "Ch", ""), listOf(emptyList()), listOf("ユキ"), emptyMap(), emptyMap())
        assertEquals(listOf(Speech.plainLabel("ユキ")), r.labels)
        assertEquals(Speech.plainLabel("店長"), r.label("店長"))
    }

    @Test
    fun `a label is one stop, its name said in Japanese by its reading, not its pieces and romaji`() {
        val r = reading(KanaKnown.NONE)
        compose.setContent { SpeakerLabel(man, r, TextStyle(fontSize = 15.sp), 10.sp, FontFamily.Default, Color.Black) }
        val said = compose.onAllNodes(SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null })
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single() }
        // By its reading, as the line's words are (#858): おとこのひと, not the kanji a newcomer can't read.
        assertEquals(listOf("おとこのひと"), said.map { it.text })
        assertEquals(LocaleList("ja"), said.single().spanStyles.single().item.localeList)
    }

    @Test
    fun `a label whose kanji you read is drawn bare but still said by its reading, as the line's words are`() {
        val known = WordStatus(CardState.REVIEW, suspended = false, mastery = 80)
        val r = reading(KanaKnown.BOTH, mapOf(1L to known, 2L to known))
        assertEquals(listOf("男" to null, "の" to null, "人" to null), r.drawn(man))
        compose.setContent { SpeakerLabel(man, r, TextStyle(fontSize = 15.sp), 10.sp, FontFamily.Default, Color.Black) }
        val said = compose.onAllNodes(SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null })
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single().text }
        assertEquals(listOf("おとこのひと"), said)
    }

    @Test
    fun `a label with a kanji word you haven't met is said by its reading, with furigana over it`() {
        // 店の人 for a newcomer reading both kana: furigana over 店 and 人, said みせのひと.
        val shop = listOf(word("店" to "みせ", id = 5), word("の" to null, kind = WordKind.GRAMMAR), word("人" to "ひと", id = 2))
        val r = reading(KanaKnown.BOTH)
        assertEquals(listOf("店" to "みせ", "の" to null, "人" to "ひと"), r.drawn(shop))
        assertEquals("みせのひと", WordSpeech.name(shop))
        assertEquals("ユキ", WordSpeech.name(yuki))
    }
}
