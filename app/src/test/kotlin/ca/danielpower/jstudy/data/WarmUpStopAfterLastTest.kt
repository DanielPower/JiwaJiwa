package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.ui.warmUpKanaNote
import ca.danielpower.jstudy.ui.warmUpStopLine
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
    private fun practise(at: Long, kana: String = FIFTEEN) {
        val on = repo.clock().dayOf(at)
        for (k in kana.split(' ')) {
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
    fun pastTheAllowanceTheStopStillWarnsOfMoreChecks() {
        // All five warm-ups' kana, 25 on day one (#1638).
        practise(now - 120_000, "$FIFTEEN た ち つ て と な に ぬ ね の")
        readWarmUps(now - 60_000)
        val stop = repo.endNext(now).warmUpsDone!!
        assertEquals(25, stop.newKana)
        assertEquals(KanaOffer.Kind.CAUTION, stop.offer.kind)
        assertEquals(stop, repo.dashboard(now).warmUpsDone)
        assertEquals(stop, repo.summary(now).warmUpsDone)
        assertEquals(
            "25 new kana is enough for one day. They'll stick better after a night's sleep. Each new kana adds checks over the next few days.",
            warmUpStopLine(stop.newKana, stop.offer.kind),
        )
        assertEquals("The words come back in the stories, to learn there.", warmUpKanaNote(stop.offer.kind))
    }

    @Test
    fun theNextDayTheStoriesBegin() {
        practise(now - day)
        readWarmUps(now - day)
        assertNull(repo.dashboard(now).warmUpsDone)
        assertNull(repo.endNext(now).warmUpsDone)
        assertNull(repo.summary(now).warmUpsDone)
    }

    private companion object {
        const val FIFTEEN = "あ い う え お か き く け こ さ し す せ そ"
    }
}
