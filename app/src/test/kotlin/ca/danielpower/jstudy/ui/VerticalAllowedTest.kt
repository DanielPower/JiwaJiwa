package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.VerticalReading
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * When vertical text is offered (#1666): once every kana you learn is clear, or ever has been
 * ([Repository.verticalAllowed]), and what the reader then shows.
 */
@RunWith(RobolectricTestRunner::class)
class VerticalAllowedTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val fixture = RepositoryFixture(extras = true)
    private val repo = fixture.repo
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L
    private val viewModels = ViewModelStore()
    private var composed: Screen? = null

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    /** Every kana still to learn, but [except], clear: written straight in, as no answer made the last one so. */
    private fun clearAll(except: String? = null) {
        for (k in repo.kanaState().toLearn) {
            if (k != except) repo.store.saveKana(KanaProgress(k, KanaStage.CLEAR, introducedDay = 1), now, 1, true, 900)
        }
    }

    /** An answer that leaves [kana] at [stage], as practice saves one. */
    private fun answer(kana: String, stage: KanaStage) =
        repo.saveKana(KanaResult(stage == KanaStage.CLEAR, true, KanaProgress(kana, stage, introducedDay = 1), null), now, 900)

    /** Whether vertical text is offered, whether a saved choice of it holds, and whether it's marked new. */
    private fun vertical() = Triple(repo.verticalAllowed(), repo.readerStyle().vertical, repo.verticalNew())

    private val waits = Triple(false, false, false)
    private val offered = Triple(true, true, false)
    private val justBack = Triple(true, true, true)

    @Test
    fun `vertical text waits until every kana you learn is clear, and then stays`() {
        // Past the N5 stories, so only the kana hold it back (#2194; VerticalLockTest has that).
        fixture.readFoundation(now)
        repo.setReaderStyle(repo.readerStyle().copy(vertical = true))
        // Both read already: nothing to learn.
        repo.setKanaKnown(KanaKnown.BOTH)
        assertEquals(offered, vertical())
        // Settings changed to a script still to learn, with no day they were all clear: it waits again.
        repo.setKanaKnown(KanaKnown.HIRAGANA)
        assertEquals(waits, vertical())
        repo.setKanaKnown(KanaKnown.NONE)
        assertEquals(waits, vertical())

        // One kana short.
        val last = repo.kanaState().toLearn.last()
        clearAll(except = last)
        assertEquals(waits, vertical())
        // The answer that clears it brings vertical text back, marked new until the reader's menu is opened.
        answer(last, KanaStage.CLEAR)
        assertEquals(justBack, vertical())
        repo.markVerticalSeen()
        assertEquals(offered, vertical())
        // A missed weekly check doesn't take it away.
        answer(last, KanaStage.LEARNING)
        assertTrue(!repo.kanaState().done)
        assertEquals(offered, vertical())

        // Offered isn't chosen.
        repo.setReaderStyle(repo.readerStyle().copy(vertical = false))
        assertEquals(Triple(true, false, false), vertical())
    }

    @Test
    fun `knowing hiragana, clearing the katakana is enough, whether or not the day was saved`() {
        fixture.readFoundation(now)
        repo.setReaderStyle(repo.readerStyle().copy(vertical = true))
        repo.setKanaKnown(KanaKnown.HIRAGANA)
        // All clear with no day saved, as Settings changing what you know can leave it.
        clearAll()
        assertEquals(offered, vertical())
    }

    @Test
    fun `setup keeps a choice of vertical text only from someone who reads both`() {
        fixture.readFoundation(now)
        for (kana in KanaKnown.entries) {
            repo.finishSetup(0, kana, vertical = true, reminderMinute = null, now = now)
            val both = kana == KanaKnown.BOTH
            assertEquals(kana.name, both to both, repo.verticalAllowed() to repo.readerStyle().vertical)
        }
        // Not kept for later either: the others start horizontal once their kana are clear.
        repo.finishSetup(0, KanaKnown.NONE, vertical = true, reminderMinute = null, now = now)
        clearAll()
        assertEquals(true to false, repo.verticalAllowed() to repo.readerStyle().vertical)
    }

    @Test
    fun `the reader offers the Direction row and sets text vertically only once it's allowed, never on a warm-up`() {
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        repo.finishSetup(0, KanaKnown.HIRAGANA, vertical = false, reminderMinute = null, now = now)
        fixture.readFoundation(now)
        repo.setReaderStyle(repo.readerStyle().copy(vertical = true))
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        }
        val vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    val screen by vm.screen.collectOnMain()
                    App(vm, screen)
                    SideEffect { composed = screen }
                }
            }
        }
        fun await(what: (Screen) -> Boolean) {
            compose.waitUntil(5_000) { vm.screen.value.let { what(it) && composed === it } }
            compose.waitForIdle()
        }
        await { it is Screen.Home }

        /** Opens [chapter] afresh and then its settings menu. */
        fun open(chapter: String): Screen.StoryReader {
            vm.goHome()
            await { it is Screen.Home }
            vm.openStory(fixture.saved(chapter).id)
            await { it is Screen.StoryReader }
            return vm.screen.value as Screen.StoryReader
        }
        fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        fun menu() {
            compose.onNodeWithContentDescription("Reader settings").performClick()
            compose.waitForIdle()
        }
        /** Whether the story's first two words, 猫 and 犬, run down the page rather than across it. */
        fun runsDown(): Boolean {
            val words = compose.onAllNodes(SemanticsMatcher("a story word") { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP })
                .fetchSemanticsNodes()
            val (first, second) = words[0].boundsInRoot to words[1].boundsInRoot
            return second.top >= first.bottom
        }

        // Katakana still to learn: the saved choice waits; the row shows, Vertical unpickable with why (#2200).
        open("alpha/one").let { assertTrue(!it.reading.verticalAllowed && !it.style.vertical && !it.verticalNew) }
        assertTrue("set vertically", !runsDown())
        menu()
        assertTrue(shows("Font"))
        assertTrue("a locked Direction row", shows("Direction") && shows("Vertical") && !shows("New") && shows(VerticalReading.KANA_LINE))

        // The last katakana comes clear: the saved choice holds, and the row says it's new, this once.
        val last = repo.kanaState().toLearn.last()
        clearAll(except = last)
        answer(last, KanaStage.CLEAR)
        open("alpha/one").let { assertTrue(it.reading.verticalAllowed && it.style.vertical && it.verticalNew) }
        assertTrue("not set vertically", runsDown())
        menu()
        assertTrue(shows("Direction") && shows("Vertical") && shows("New"))
        compose.waitUntil(5_000) { !repo.verticalNew() }

        // A kana missed since: still offered, no longer new.
        answer(last, KanaStage.LEARNING)
        open("alpha/one").let { assertTrue(it.reading.verticalAllowed && it.style.vertical && !it.verticalNew) }
        menu()
        assertTrue(shows("Direction") && !shows("New"))

        // A warm-up has English under each sentence, so it's across the page, with no row, allowed or not.
        repo.setKanaKnown(KanaKnown.BOTH)
        open("warm/one").let { assertTrue(it.reading.verticalAllowed && it.reading.glossed) }
        menu()
        assertTrue(shows("Font"))
        assertTrue("a Direction row on a warm-up", !shows("Direction"))
    }
}
