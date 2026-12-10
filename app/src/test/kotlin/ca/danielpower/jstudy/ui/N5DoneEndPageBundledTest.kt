package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.ViewModelStore
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Repository
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The page every learner on the intro path ends on, the foundation's last chapter's, keeps its main button on the
 * first screen ([EndPageGuard]). IntroPathBundledTest walks that far only nightly (#1504), so here the learner is
 * built instead: every earlier foundation chapter finished and its lessons met, straight through the repository,
 * then the last one read in the app. Skipped where the dictionary and stories aren't built.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class N5DoneEndPageBundledTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val zone: TimeZone = TimeZone.getDefault()

    @Before
    fun utc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        TimeZone.setDefault(zone)
    }

    @Test
    fun `finishing the foundation shows the mark and the main button on the first screen`() {
        BundledAssets.assume()
        val (repo, vm) = bundledApp(viewModels, Random(1504))
        val end = foundationEnd(repo, vm)
        val guard = EndPageGuard(compose, vm)
        // With Next leading, and with a backlog's Review leading as on the issue's phone (#1530).
        val backlog = end.copy(pace = end.pace!!.copy(reviewsDue = 260))
        val misses = listOf(end, backlog).flatMap { page ->
            listOf(1f, 2f).flatMap { size ->
                listOfNotNull(guard.miss(page, size), guard.markMiss(page, size)).map {
                    val name = "n5-done-${page.pace!!.reviewsDue}-due-$size"
                    guard.save(name)
                    "$name: $it"
                }
            }
        }
        assertEquals("The N5-done page (${end.reading.story.pathId}) hides its mark or main button", emptyList<String>(), misses)
        // The mark takes the story header's place, so it's said once.
        val done = end.foundation!!
        compose.onAllNodesWithText(done.title).assertCountEquals(1)
        compose.onAllNodesWithText(done.line).assertCountEquals(1)
        compose.onAllNodesWithText(done.nextLine).assertCountEquals(1)
        compose.onAllNodesWithText(endLabel(end.chapter!!.series.title).uppercase()).assertCountEquals(0)

        // Said that once: the chapter read and finished again has an ordinary end page.
        vm.readAgain()
        vm.await<Screen.StoryReader>(WHERE, "the chapter again") { it.impact == null }
        vm.finishStory()
        val again = vm.await<Screen.StoryReader>(WHERE, "its second end page") { it.impact != null }
        assertEquals(null, again.foundation)
    }

    /**
     * The end page of the foundation's last chapter, for a learner who's read all the others, a few a day, and is
     * up to date with reviews, so Next leads, as on the walk.
     */
    private fun foundationEnd(repo: Repository, vm: AppViewModel): Screen.StoryReader {
        var now = START
        vm.clock = { now }
        vm.await<Screen.Setup>(WHERE, "setup")
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.await<Screen.Home>(WHERE, "Home")

        val chapters = repo.storyPath().filter { it.series.kind == StoryKind.FOUNDATION }.flatMap { it.chapters }
        val topics = repo.grammarRows().associate { it.topic.id to it.topic }
        val met = HashSet<String>()
        // One transaction, or each chapter's writes are saved on their own and this takes far longer.
        repo.store.transaction {
            for (c in chapters.dropLast(1)) {
                // A new learner's path lists every topic a chapter uses as new, so each lesson goes with the first to
                // use it; the topics about words, which no text uses, with the chapter that names them.
                for (id in c.gap.topics + listOfNotNull(c.chapter.topic)) if (met.add(id)) repo.learnGrammar(topics.getValue(id), now, c.story.id)
                repo.finishChapter(repo.story(c.story.id)!!, now, emptySet(), emptySet())
                now += DAY / 3
            }
        }
        now += DAY

        vm.openStory(chapters.last().story.id, anyway = true)
        vm.settle(WHERE)
        while ((vm.screen.value as? Screen.StoryReader)?.reading?.lesson != null) {
            vm.readAfterLesson()
            vm.settle(WHERE)
        }
        vm.await<Screen.StoryReader>(WHERE, "the last chapter")
        vm.finishStory()
        vm.await<Screen.StoryReader>(WHERE, "its end page") { it.impact != null }
        vm.settle(WHERE)
        val end = vm.screen.value as Screen.StoryReader
        // Or this draws some other page.
        assertEquals("finishing ${end.reading.story.pathId} finishes the foundation", Finished.FOUNDATION, end.finished)
        return end.copy(pace = end.pace!!.copy(reviewsDue = 0))
    }

    private companion object {
        const val WHERE = "N5 done"
        const val DAY = 86_400_000L
        const val START = 20_000 * DAY
    }
}
