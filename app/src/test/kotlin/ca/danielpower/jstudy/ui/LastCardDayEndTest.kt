package ca.danielpower.jstudy.ui

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.PageTime
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The answer that uses up the day's time ends the sitting on Good for today with the stop's reason (#1412), and the
 * stop is kept for Home and every finish page, also when it was the sitting's last card: that sitting had ended on
 * the plain done screen, with no reason and the stop not kept (IntroPathBundledTest's first days, day 3).
 */
@RunWith(RobolectricTestRunner::class)
class LastCardDayEndTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val day = 86_400_000L
    private val minute = 60_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private var t = now

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `the day's time used on the sitting's last card ends it on Good for today, the stop kept`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        vm.clock = { t }
        vm.waitFor { it is Screen.Setup }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.waitFor { it is Screen.Home }
        // Alpha 1 read for 18 minutes and finished; its three words review cards due now, each a Right away from done.
        for (i in 0 until 3) repo.addReadTime(PageTime("alpha/one", 150, 6 * minute), now + i * 6 * minute)
        repo.finishChapter(fixture.saved("alpha/one"), now + 18 * minute, emptySet(), emptySet())
        repo.store.writableDatabase.execSQL("UPDATE card SET state = 2, step = NULL, stability = 10.0, difficulty = 5.0, last_review_at = ${now - 10 * day}, due_at = $now WHERE direction = 0")
        t = now + 19 * minute
        // About a minute of the day left: two quick answers fit, the third, under a minute on, takes it past.
        val left = repo.pace(t).secondsLeft!!
        assertTrue("$left s left", left > 100)
        repo.addReadTime(PageTime("alpha/two", 150, ((left - 60) * 1000).toLong()), t)
        vm.startReview()
        vm.waitFor { it is Screen.Review }
        for (i in 0 until 3) {
            assertTrue("answer ${i + 1} of 3 on ${vm.screen.value::class.simpleName}", vm.screen.value is Screen.Review)
            val secondsLeft = repo.pace(t).secondsLeft!!
            // The last answer a minute's gap at most, which counts whole (StudyTime), past what's left.
            if (i == 2) assertTrue("$secondsLeft s left before the last card", secondsLeft < 55)
            t += if (i == 2) ((secondsLeft + 3) * 1000).toLong() else 5_000L
            vm.reveal()
            assertFalse("answer ${i + 1} of 3 came after the day's time", repo.pace(t).sittingEnds)
            // A grade tapped with the reveal doesn't count (#461).
            t += 300
            vm.answer(true)
            vm.waitFor { !vm.busy }
        }
        assertTrue("${repo.pace(t).secondsLeft} s left after the last card", repo.pace(t).sittingEnds)
        val end = vm.screen.value
        assertTrue("ended on ${end::class.simpleName}", end is Screen.DayEnd)
        end as Screen.DayEnd
        assertEquals(0, end.left)
        assertEquals("You've done a full day's study.", end.line)
        assertTrue("the stop is kept", repo.pace(t).stopShown)
    }

    private fun AppViewModel.waitFor(also: (Screen) -> Boolean) = compose.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        also(screen.value)
    }
}
