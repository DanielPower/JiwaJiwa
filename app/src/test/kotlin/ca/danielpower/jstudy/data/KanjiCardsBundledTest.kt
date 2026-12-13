package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.ui.Screen
import ca.danielpower.jstudy.ui.ReviewCounts
import ca.danielpower.jstudy.ui.reviewCard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word the stories write in kanji is asked in kanji on its Japanese → English card (#2021): 痛い, read in Spring Next
 * Door 3, and 飛行機, in Sora: The box. The scenario tester's notes had them as kana because a screen reader reads a
 * word with its furigana showing as its reading alone ([ca.danielpower.jstudy.ui.FuriganaText]). Below known the card
 * shows their furigana; from known, while a story holds the reading, the front is the bare test that lets it go.
 */
@RunWith(RobolectricTestRunner::class)
class KanjiCardsBundledTest {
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
}
