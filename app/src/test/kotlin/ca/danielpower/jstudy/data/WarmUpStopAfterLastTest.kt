package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Day one's kana stop holds past the last warm-up (#1597): the learner who read them all has done the most, and Home,
 * the finish page and the Review tab all say it's enough for today, with the chapter after them for tomorrow.
 */
@RunWith(RobolectricTestRunner::class)
class WarmUpStopAfterLastTest {
    private val fixture = RepositoryFixture(extras = true)
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun readsNoKana() = repo.setKanaKnown(KanaKnown.NONE)

    /** Today's warm-ups' kana, practised: 15, day one's allowance. */
    private fun practise(at: Long) {
        val on = repo.clock().dayOf(at)
        for (k in "あ い う え お か き く け こ さ し す せ そ".split(' ')) {
            repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = on, lastDay = on), at, on, true, 900)
        }
    }

    private fun readWarmUps(at: Long) {
        for (id in listOf("warm/one", "warm/two")) repo.finishChapter(fixture.saved(id), at, emptySet(), emptySet())
    }

    @Test
    fun everyWarmUpReadOnDayOneHomeAndTheFinishPageStillStop() {
        practise(now - 120_000)
        readWarmUps(now - 60_000)
        val home = repo.dashboard(now).warmUpsDone
        assertEquals("alpha/one", home?.next?.story?.pathId)
        assertEquals(15, home?.newKana)
        // The finish page's Next is the same chapter, behind the same stop.
        assertEquals(home, repo.endNext(now).warmUpsDone)
        assertEquals("alpha/one", repo.endNext(now).chapter?.story?.pathId)
        // And the Review tab doesn't push it either.
        assertEquals(home, repo.summary(now).warmUpsDone)
    }

    @Test
    fun theNextDayTheStoriesBegin() {
        practise(now - day)
        readWarmUps(now - day)
        assertNull(repo.dashboard(now).warmUpsDone)
        assertNull(repo.endNext(now).warmUpsDone)
        assertNull(repo.summary(now).warmUpsDone)
    }
}
