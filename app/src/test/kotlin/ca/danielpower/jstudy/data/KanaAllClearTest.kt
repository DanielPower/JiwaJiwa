package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.ui.kanaCardCount
import ca.danielpower.jstudy.ui.kanaLeading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Once every kana is clear, a clear kana's check still comes when it falls due (#2132): #2049's checks go on, 7, 18, 44
 * days apart and further, offered as any day's are, on Home's kana card, the Review tab's Kana section and its badge,
 * and in practice.
 */
@RunWith(RobolectricTestRunner::class)
class KanaAllClearTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** Every kana clear since weeks ago, [due] with its check due yesterday and the rest a month off. */
    private fun allClear(due: String?) {
        repo.setKanaKnown(KanaKnown.NONE)
        val today = repo.clock().dayOf(now)
        for (text in KanaState(KanaKnown.NONE, emptyMap()).toLearn) {
            store.saveKana(
                KanaProgress(text, KanaStage.CLEAR, introducedDay = today - 60, passDays = KanaRules.CLEAR_DAYS, lastDay = today - 20,
                    checkDue = if (text == due) today - 1 else today + 30, checks = 1),
                now - 20 * day, today - 20, correct = true, millis = 1500,
            )
        }
    }

    @Test
    fun `once every kana is clear, a check that falls due is still offered and counted everywhere`() {
        allClear(due = "あ")
        assertTrue(repo.kanaState().done)
        // Practice and the Review tab's badge read the same counts.
        val counts = assertNotNull(repo.kanaCounts(now))
        assertEquals(1, counts.check)
        assertTrue("the Review tab's badge lights for it", counts.checkDue)
        assertEquals("あ", repo.kanaSession(now).next()?.unit?.text)
        // The Review tab's Kana section, and Home's kana card.
        assertEquals(1, repo.summary(now).kana?.check)
        val home = repo.dashboard(now)
        val leading = assertNotNull(kanaLeading(home.next, home.kana, home.warmUpsDone != null, home.warmUpRow > 0))
        assertEquals("1 kana to check", kanaCardCount(leading))
    }

    @Test
    fun `once every kana is clear with none due, there's nothing to practise`() {
        allClear(due = null)
        assertNull(repo.kanaCounts(now))
        assertNull(repo.summary(now).kana)
        assertNull(repo.dashboard(now).kana)
    }

    private fun <T> assertNotNull(value: T?): T = value.also { org.junit.Assert.assertNotNull(it) }!!
}
