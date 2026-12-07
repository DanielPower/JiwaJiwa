package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.MetWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A card keeps how its word was first met in a story (#1035), saved as chapters are finished. */
@RunWith(RobolectricTestRunner::class)
class WordsMetTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `finishing a chapter meets each of its words on its card`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals(MetWord("猫"), repo.metWord(101))
        assertEquals(MetWord("見る"), repo.metWord(103))
        // A word the chapter doesn't have isn't met.
        assertNull(repo.metWord(104))
    }

    @Test
    fun `a card from before meetings were kept shows as it did, and the next chapter fills it in`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        // As an older version left it: the card, with no meeting.
        store.writableDatabase.execSQL("UPDATE card SET met_spelling = NULL, met_sense = NULL, met_gloss = NULL")
        assertNull(repo.metWord(101))
        val cat = repo.dictionary.word(101)!!
        assertEquals(cat, cat.asMet(repo.metWord(101)))

        repo.finishChapter(fixture.saved("alpha/two"), now + day, emptySet(), emptySet())
        assertEquals(MetWord("猫"), repo.metWord(101))
        assertEquals(MetWord("本"), repo.metWord(104))
        // Alpha 1's 見る isn't in Alpha 2, so it waits for a chapter that has it.
        assertNull(repo.metWord(103))
    }

    @Test
    fun `a later chapter never changes the first meeting`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        // As though Alpha 1 had written 猫 as ねこ in a sense of its own.
        store.writableDatabase.execSQL("UPDATE card SET met_spelling = 'ねこ', met_sense = 0 WHERE word_id = 101")
        repo.finishChapter(fixture.saved("alpha/two"), now + day, emptySet(), emptySet())
        assertEquals(MetWord("ねこ", 0), repo.metWord(101))
    }

    @Test
    fun `undoing I know this on the end page keeps the meeting`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.knowStartedWord(101, now)
        repo.unknowStartedWord(101, now)
        assertEquals(MetWord("猫"), repo.metWord(101))
    }
}
