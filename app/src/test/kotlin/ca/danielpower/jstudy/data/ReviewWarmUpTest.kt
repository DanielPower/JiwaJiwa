package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.ui.beforeFirstHeading
import ca.danielpower.jstudy.ui.reviewTabStop
import ca.danielpower.jstudy.ui.reviewsStartLine
import ca.danielpower.jstudy.ui.warmUpButton
import ca.danielpower.jstudy.ui.warmUpLead
import ca.danielpower.jstudy.ui.warmUpTomorrow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Review names the next warm-up once one's been read, and stops when Home does (#1229). */
@RunWith(RobolectricTestRunner::class)
class ReviewWarmUpTest {
    private val fixture = RepositoryFixture(extras = true)
    private val repo = fixture.repo
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L

    @Before
    fun readsNoKana() = repo.setKanaKnown(KanaKnown.NONE)

    private fun read(pathId: String) = repo.finishChapter(fixture.saved(pathId), now - 60_000, emptySet(), emptySet())

    @Test
    fun onDayOneTheButtonOpensTheWarmUpHomeLeadsWith() {
        val summary = repo.summary(now)
        val lead = summary.warmUpLead!!
        assertEquals((repo.dashboard(now).next as NextUp.Read).chapter.item.story.id, lead.chapter.item.story.id)
        assertEquals("Read Warm-up 1", warmUpButton(lead, summary.kana, summary.warmUpRow))
    }

    @Test
    fun withChecksDueTheButtonNamesThemBeforeTheWarmUpAsHomeDoes() {
        val yesterday = repo.clock().dayOf(now) - 1
        for (k in listOf("あ", "い", "う", "え", "お")) {
            repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = yesterday, lastDay = yesterday), now - 86_400_000L, yesterday, true, 900)
        }
        repo.finishChapter(fixture.saved("warm/one"), now - 86_400_000L, emptySet(), emptySet())
        val summary = repo.summary(now)
        assertEquals("Kana check, then Warm-up 2", warmUpButton(summary.warmUpLead!!, summary.kana, summary.warmUpRow))
    }

    @Test
    fun atTheStopTheReadTabHasHomesCard() {
        val today = repo.clock().dayOf(now)
        // Day one's 15 new kana, met just now: their quick check is still hours off.
        for (k in "あ い う え お さ し す せ そ た ち つ て と".split(' ')) {
            repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = today, lastDay = today), now - 120_000, today, true, 900)
        }
        read("warm/one")
        val home = repo.dashboard(now).warmUpsDone
        assertEquals("warm/two", home?.next?.story?.pathId)
        assertEquals(home, repo.warmUpStop(now)?.done)
        assertNull(repo.summary(now).warmUpLead)
    }

    @Test
    fun atTheStopTheDaysStateHeadsTheReviewTabWithWhenWordReviewsStartUnderIt() {
        // Day 1 before anything: the Kana section is the day's state, so nothing else heads the tab.
        assertNull(beforeFirstHeading(repo.summary(now)))
        val today = repo.clock().dayOf(now)
        for (k in "あ い う え お さ し す せ そ た ち つ て と".split(' ')) {
            repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = today, lastDay = today), now - 120_000, today, true, 900)
        }
        read("warm/one")
        val summary = repo.summary(now)
        val stop = summary.reviewTabStop!!
        // "Good for today · Warm-up 2 tomorrow" heads it, as "Done for now" does on later days (#1857).
        assertEquals(warmUpTomorrow(stop), beforeFirstHeading(summary))
        assertNotEquals(reviewsStartLine(summary), beforeFirstHeading(summary))
    }

    @Test
    fun shortOfTheStopTheReadTabSaysNothingOfIt() {
        read("warm/one")
        assertNull(repo.warmUpStop(now))
    }

    @Test
    fun beforeAnyReadingNoWarmUpIsNamed() {
        assertNull(repo.summary(now).nextWarmUp)
    }

    @Test
    fun aWarmUpReadNamesTheNext() {
        read("warm/one")
        val summary = repo.summary(now)
        assertEquals("warm/two", summary.nextWarmUp?.chapter?.story?.id)
        assertEquals(repo.dashboard(now).warmUpsDone, summary.warmUpsDone)
    }

    @Test
    fun withThemAllReadTheChapterAfterThemTakesOver() {
        read("warm/one")
        read("warm/two")
        val summary = repo.summary(now)
        assertNull(summary.nextWarmUp)
        assertEquals(true, summary.afterWarmUps?.warmUpsRead)
    }
}
