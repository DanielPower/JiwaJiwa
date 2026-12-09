package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Before any word, Home shows the kana practised as its progress, then gives way to words (#1447). */
@RunWith(RobolectricTestRunner::class)
class HomeKanaTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun readsNoKana() = repo.setKanaKnown(KanaKnown.NONE)

    private fun practise(kana: String, at: Long) {
        val on = repo.clock().dayOf(at)
        for (k in kana.split(' ')) repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = on, lastDay = on), at, on, true, 900)
    }

    @Test
    fun beforeAnyWordTheKanaPractisedAreTheProgress() {
        practise("あ い う え お", now - 8 * day)
        practise("か き く け こ", now)
        val home = repo.dashboard(now)
        assertEquals(10, home.kanaSoFar)
        // Recent is the week's: the vowels from 8 days ago are counted but not shown.
        assertEquals("か き く け こ".split(' '), home.recentKana)
    }

    @Test
    fun withNoKanaPractisedThereIsNothingToShow() {
        val home = repo.dashboard(now)
        assertEquals(0, home.kanaSoFar)
        assertEquals(emptyList<String>(), home.recentKana)
    }

    @Test
    fun onceAWordIsStartedTheWordsTakeOver() {
        practise("あ い う え お", now)
        repo.finishChapter(fixture.saved("alpha/one"), now - 60_000, emptySet(), emptySet())
        val home = repo.dashboard(now)
        assertEquals(0, home.kanaSoFar)
        assertEquals(emptyList<String>(), home.recentKana)
    }
}
