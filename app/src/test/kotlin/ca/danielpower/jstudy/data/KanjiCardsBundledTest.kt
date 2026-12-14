package ca.danielpower.jstudy.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.ui.DrawnRuby
import ca.danielpower.jstudy.ui.JStudyTheme
import ca.danielpower.jstudy.ui.ReviewActions
import ca.danielpower.jstudy.ui.ReviewCounts
import ca.danielpower.jstudy.ui.ReviewScreen
import ca.danielpower.jstudy.ui.Screen
import ca.danielpower.jstudy.ui.ThemeMode
import ca.danielpower.jstudy.ui.WithDefaultFonts
import ca.danielpower.jstudy.ui.composeRuleWithActivity
import ca.danielpower.jstudy.ui.reviewCard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word the stories write in kanji is asked in kanji on its Japanese → English card (#2021): 痛い, read in Spring Next
 * Door 3, and 飛行機, in Sora hears from Alex. The scenario tester's notes had them as kana because a screen reader reads a
 * word with its furigana showing as its reading alone ([ca.danielpower.jstudy.ui.FuriganaText]). Below known the card
 * shows their furigana; from known, while a story holds the reading, the front is the bare test that lets it go.
 */
@RunWith(RobolectricTestRunner::class)
class KanjiCardsBundledTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val itai = 1432680L
    private val hikouki = 1485470L

    @Before
    fun built() = BundledAssets.assume()

    private fun repo(): Repository {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        BundledAssets.dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        val stories = BundledAssets.stories
        return Repository(context, { name -> if (name.startsWith("stories/")) File(stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
            .also { it.setKanaKnown(KanaKnown.HIRAGANA) }
    }

    @Test
    fun `痛い and 飛行機 are asked in the kanji the stories write, with furigana until known and bare while held`() {
        val repo = repo()
        for ((id, kanji) in listOf(itai to "痛い", hikouki to "飛行機")) {
            val spelling = repo.storySpelling(id)
            assertEquals(kanji, spelling)
            val word = repo.dictionary.word(id)!!
            for (mastery in listOf(10, MasteryRules.HIDE_AT + 5)) {
                val card = reviewCard(Card(1, id, Direction.RECOGNITION), word, mastery, spelling, repo.kanaState())
                assertNull("$kanji isn't headed in kana", card.written)
                assertTrue(card.word.showsKanji)
                assertEquals(kanji, card.word.display)
                assertNull("no romaji over a hiragana reader's word", card.face)
                val front = Screen.Review(card, revealed = false, furiganaVisible = card.furigana == FuriganaMode.SHOWN, counts = ReviewCounts(0, 0, 1), canUndo = false)
                if (mastery < MasteryRules.HIDE_AT) {
                    assertEquals(FuriganaMode.SHOWN, card.furigana)
                    assertFalse(front.frontBare)
                } else {
                    // The kanji alone, the reading a tap away: a Right untapped is the bare test of the story's form.
                    assertEquals(FuriganaMode.HIDDEN, card.furigana)
                    assertTrue(front.frontBare)
                }
            }
        }
    }

    /**
     * What the card draws, not what a screen reader says: TalkBack reads a word with its furigana showing as its reading
     * alone (いたい), which is how the scenario tester saw kana (#2021). Below known the front draws the kanji with their
     * reading; held from known (a story keeps its reading until a bare Right), the kanji alone, the reading a tap away,
     * as Lesson Planner chose on PR 2027: "a bare Right has to be possible".
     */
    @Test
    fun `痛い and 飛行機 are drawn in kanji on the card, with their reading below known and a tap away while held`() {
        val repo = repo()
        val tried = listOf(itai to listOf("痛" to "いた", "い" to null), hikouki to listOf("飛" to "ひ", "行" to "こう", "機" to "き"))
        val state = mutableStateOf<Screen.Review?>(null)
        val actions = ReviewActions(
            reveal = {}, toggleFurigana = { state.value = state.value?.let { it.copy(furiganaVisible = !it.furiganaVisible) } },
            answer = {}, say = {}, openWord = {}, close = {}, undo = {},
        )
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { state.value?.let { ReviewScreen(it, actions) } } } }
        val drawn = SemanticsMatcher.keyIsDefined(DrawnRuby)
        fun front() = compose.onNode(drawn).fetchSemanticsNode().config[DrawnRuby]
        for ((id, withReading) in tried) {
            val word = repo.dictionary.word(id)!!
            val spelling = repo.storySpelling(id)
            for ((mastery, held) in listOf(10 to false, MasteryRules.HIDE_AT + 5 to true)) {
                val card = reviewCard(Card(1, id, Direction.RECOGNITION, readingHeld = held), word.asMet(MetWord.asked(null, spelling)), mastery, spelling, repo.kanaState())
                state.value = Screen.Review(card, revealed = false, furiganaVisible = card.furigana == FuriganaMode.SHOWN, counts = ReviewCounts(0, 0, 1), canUndo = false)
                compose.waitForIdle()
                if (!held) {
                    assertEquals(withReading, front())
                } else {
                    assertEquals(withReading.map { it.first to null }, front())
                    // The reading is a tap on the word away.
                    compose.onNode(drawn).performClick()
                    compose.waitForIdle()
                    assertEquals(withReading, front())
                }
            }
        }
    }

    /**
     * A word of yours with no meeting kept (here started by "Learn this word", as a level or an import starts one) is
     * headed on its page as its card asks it: 家, not the dictionary's うち, which the page keeps among its other
     * spellings (Lesson Planner on PR 2030). A word you haven't started keeps the dictionary's heading.
     */
    @Test
    fun `an unmet word's page is headed as its card asks it`() {
        val repo = repo()
        val uchi = 1191740L
        assertEquals("うち", repo.wordDetail(uchi)!!.word.display)
        repo.startWord(uchi, System.currentTimeMillis())
        val page = repo.wordDetail(uchi)!!
        assertEquals("家", page.word.display)
        assertTrue(page.word.showsKanji)
        assertTrue("うち" in page.forms)
    }

    /**
     * Every word a foundation or N5 story writes in kanji is asked in kanji on its Japanese → English card, in the
     * spelling the learner first met it in (#1035), or before any meeting is kept (a word your level filled in, or
     * imported) as the stories first write it (#2021, Lesson Planner: where the stories write a word in kanji, its
     * card shows the kanji). Each such use is tried as the learner's first meeting, and the path's first one too.
     */
    @Test
    fun `every word a foundation or N5 story writes in kanji is asked in kanji`() {
        val repo = repo()
        val catalog = StoryPath.parse(File(BundledAssets.stories, "path.json").readText())
        val needs = StoryPath.parseNeeds(File(BundledAssets.stories, "needs.bin").readBytes()) { catalog }
        val kana = repo.kanaState()
        val misses = sortedSetOf<String>()
        var tried = 0
        for ((series, chapter) in catalog.chapters) {
            if (series.kind != StoryKind.FOUNDATION && series.level != "N5") continue
            for (use in needs[chapter.story.id]?.words.orEmpty()) {
                val id = use.wordId ?: continue
                if (Kanjis.inText(use.lemma).isEmpty() || id in KANA_CARDS) continue
                val word = repo.dictionary.word(id) ?: continue
                val first = repo.storySpelling(id)
                // Met here first, met first where the path first writes it, and no meeting kept.
                for ((met, expected) in listOf(MetWord(use.lemma) to use.lemma, first?.let(::MetWord) to first, null to first)) {
                    tried++
                    val card = reviewCard(Card(1, id, Direction.RECOGNITION), word.asMet(MetWord.asked(met, first)), MasteryRules.HIDE_AT, met?.spelling ?: first, kana)
                    val asked = card.written ?: card.word.display
                    val kanji = card.written == null && card.word.showsKanji
                    if (!kanji || asked != expected?.removeSuffix("する")) {
                        misses += "$id ${use.lemma} (${series.id}/${chapter.number}) met as ${met?.spelling ?: "nothing"}: asked $asked"
                    }
                }
            }
        }
        assertTrue(tried > 1000)
        if (misses.isNotEmpty()) fail("Cards not asked in the kanji first met:\n" + misses.joinToString("\n"))
    }

    private companion object {
        /**
         * Words whose card heads them in kana though a story writes them in kanji, each with why. The reader keeps their
         * kanji's furigana instead ([ca.danielpower.jstudy.core.ReadingsMet]'s cards). Lesson Planner on PR 2027:
         * "Keeping furigana over 分かる and お休み, whose cards are kana, follows the rule."
         */
        val KANA_CARDS = mapOf(
            // The stories write わかる in kana everywhere but one N4 library chapter (Handle with care: The piano); #286, #1076.
            1606560L to "わかる",
            // おやすみ is kana until Strings: The broken arm, an N4 library chapter, writes お休み.
            1612680L to "おやすみ",
        )
    }
}
