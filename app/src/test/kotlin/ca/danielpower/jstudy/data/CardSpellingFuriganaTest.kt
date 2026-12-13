package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Furigana fades only over a spelling a card has shown (#2031): one entry spelled with other kanji (速い in 早い's, 空く
 * in 開く's) keeps its reading in stories, however well the card's own spelling is known, until a card shows that kanji.
 * Here 猫 stands for 早い and 貓, another spelling of the entry, for 速い.
 */
@RunWith(RobolectricTestRunner::class)
class CardSpellingFuriganaTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val cat = 101L

    private fun card(): Card = store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()

    /** Alpha 1 read, then 猫's card a review at mastery 50, due now, its card asking [metAs]. */
    private fun known(metAs: String) {
        repo.finishChapter(fixture.saved("alpha/one"), now - 15 * day, emptySet(), emptySet())
        store.writableDatabase.execSQL("UPDATE card SET state = 2, step = NULL, stability = 15.0, difficulty = 5.0, last_review_at = ${now - 15 * day}, due_at = $now, met_spelling = '$metAs' WHERE word_id = $cat AND direction = 0")
        store.writableDatabase.execSQL("INSERT OR REPLACE INTO word_progress (word_id, mastery, production_unlocked) VALUES ($cat, ${MasteryRules.fromStability(15.0)}, 0)")
        assertTrue(store.wordStatuses().getValue(cat).mastery >= MasteryRules.HIDE_AT)
    }

    /** Whether a story shows the furigana over 猫, and over it written 貓. */
    private fun shows(): Pair<Boolean, Boolean> {
        val reading = repo.readStory(fixture.saved("alpha/one").id)!!
        val neko = reading.paragraphs.flatten().first { it.wordId == cat }
        val other: ReadingWord = neko.copy(surface = "貓", lemma = "貓", ruby = listOf(Ruby("貓", "ねこ")))
        return reading.showsFurigana(neko) to reading.showsFurigana(other)
    }

    @Test
    fun `a kanji spelling the card doesn't show keeps its furigana, even after a bare right`() {
        known(metAs = "猫")
        assertFalse("the card's own kanji fade at known", shows().first)
        assertTrue("貓 was never shown on a card", shows().second)
        repo.answer(card(), correct = true, now = now, bare = true)
        assertFalse(shows().first)
        assertTrue("a Right on 猫 doesn't test 貓", shows().second)
    }

    @Test
    fun `a card in kana tests neither kanji spelling`() {
        known(metAs = "ねこ")
        repo.answer(card(), correct = true, now = now, bare = true)
        assertTrue(shows().first)
        assertTrue(shows().second)
    }

    @Test
    fun `a card that shows the other spelling fades it, and keeps the dictionary's`() {
        known(metAs = "貓")
        repo.answer(card(), correct = true, now = now, bare = true)
        assertFalse("貓, shown bare and answered Right, fades as usual", shows().second)
        assertTrue("猫 was never shown on this card", shows().first)
    }
}
