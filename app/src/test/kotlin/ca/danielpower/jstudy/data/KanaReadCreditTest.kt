package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.KanaStage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finishing a chapter counts a clear kana read untapped as its check when that's due within a few days (#2049). */
@RunWith(RobolectricTestRunner::class)
class KanaReadCreditTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun logged(): Int = store.readableDatabase.rawQuery("SELECT COUNT(*) FROM kana_log", null).use { c -> c.moveToFirst(); c.getInt(0) }

    /** る, in Alpha 1's 見る, clear since a week ago and due [inDays] days after [now]. */
    private fun clearRu(inDays: Int) {
        repo.setKanaKnown(KanaKnown.NONE)
        val today = repo.clock().dayOf(now)
        store.saveKana(
            KanaProgress("る", KanaStage.CLEAR, introducedDay = today - 14, passDays = KanaRules.CLEAR_DAYS, lastDay = today - 7, checkDue = today + inDays),
            now - 7 * day, today - 7, correct = true, millis = 1500,
        )
    }

    @Test
    fun `a clear kana read untapped close to its check counts as the check, with no answer logged`() {
        clearRu(inDays = 2)
        val before = logged()
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val today = repo.clock().dayOf(now)
        val ru = repo.kanaState().progress.getValue("る")
        assertEquals(1, ru.checks)
        assertEquals(today + KanaRules.clearGap(1), ru.checkDue)
        assertEquals(before, logged())
    }

    @Test
    fun `a kana whose check is further off, or whose word was looked up, isn't counted`() {
        clearRu(inDays = KanaRules.READ_CREDIT_DAYS + 1)
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals(0, repo.kanaState().progress.getValue("る").checks)

        clearRu(inDays = 1)
        repo.finishChapter(fixture.saved("alpha/one"), now, setOf(103L), emptySet())
        assertEquals(0, repo.kanaState().progress.getValue("る").checks)
    }
}
