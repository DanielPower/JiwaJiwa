package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import org.junit.Assert.assertEquals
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
