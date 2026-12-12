package ca.danielpower.jstudy.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Repository
import java.io.File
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
 * The Read tab's Easy reads for two learners built from the bundled stories (#1828): one just past the foundation,
 * whose list had led with the first beginner library chapters, now led by the stories written for the end of the
 * foundation; and a beginner on day 10 of the intro path, for whom the nearest `from` points are the early ones, so
 * the list is as before. Each saves its Read tab, Easy reads first, to app/build/easy-reads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EasyReadsBundledTest {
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
    fun `just past the foundation, easy reads lead with the stories written for its end`() {
        BundledAssets.assume()
        val (repo, vm) = bundledApp(viewModels, Random(1828))
        val foundation = repo.storyPath().filter { it.series.kind == StoryKind.FOUNDATION }.flatMap { it.chapters }.map { it.chapter.story.id }
        val easy = easyReads(repo, vm, foundation, "past-foundation")
        assertEquals(
            // Before #1828: The Wait, Rush Hour, Day Off, The Missing Manga, Sora's Coffee, The Last Night, from the
            // foundation's first stories on. Now New Year's, then the end of Yuki's Song's.
            listOf(
                "alexs-first-morning/alexs-first-morning", "all-of-it/the-snowy-park", "new-strings/new-strings",
                "soras-secret/soras-secret", "tanakas-lesson/tanakas-lesson", "past-my-stop/past-my-stop",
            ),
            easy.take(6),
        )
    }

    @Test
    fun `a beginner on day 10 has the same easy reads as before`() {
        BundledAssets.assume()
        val (repo, vm) = bundledApp(viewModels, Random(1828))
        val easy = easyReads(repo, vm, DAY_10, "day-10")
        assertEquals(listOf("the-wait/the-wait", "rush-hour/rush-hour"), easy.take(6))
    }

    /**
     * A learner who knows both kana and has finished [read], in order, a few a day, each with the lessons it brings
     * in, as the intro path's walk would: their Read tab's Easy reads, by chapter id, its screen saved as [name].
     */
    private fun easyReads(repo: Repository, vm: AppViewModel, read: List<String>, name: String): List<String> {
        var now = START
        vm.clock = { now }
        vm.await<Screen.Setup>(WHERE, "setup")
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.await<Screen.Home>(WHERE, "Home")
        val chapters = repo.storyPath().flatMap { it.chapters }.associateBy { it.chapter.story.id }
        val topics = repo.grammarRows().associate { it.topic.id to it.topic }
        val met = HashSet<String>()
        repo.store.transaction {
            for (id in read) {
                val c = chapters.getValue(id)
                for (t in c.gap.topics + listOfNotNull(c.chapter.topic)) if (met.add(t)) repo.learnGrammar(topics.getValue(t), now, c.story.id)
                repo.finishChapter(repo.story(c.story.id)!!, now, emptySet(), emptySet())
                now += DAY / 3
            }
        }
        now += DAY
        vm.openStories()
        val stories = vm.await<Screen.Stories>(WHERE, "the Read tab")
        val easy = stories.nothingNew.map { it.chapter.story.id }
        println("$name easy reads: ${easy.take(6)}")
        save(stories, vm, name)
        return easy
    }

    /**
     * Draws [stories] on a small phone at text size 1.0 to app/build/easy-reads/[name].png, with Easy reads at the top
     * as when asked for from the over-limit sheet: short of the day's stop and with no pile of reviews, Read doesn't list them.
     */
    private fun save(stories: Screen.Stories, vm: AppViewModel, name: String) {
        var view: View? = null
        compose.setContent {
            view = LocalView.current
            JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(WIDTH.dp, HEIGHT.dp)) { StoriesScreen(stories.copy(nothingNewFirst = true), vm) } } }
        }
        compose.waitForIdle()
        runCatching {
            val d = view!!.resources.displayMetrics.density
            val shot = Bitmap.createBitmap((d * WIDTH).toInt(), (d * HEIGHT).toInt(), Bitmap.Config.ARGB_8888)
            view!!.draw(Canvas(shot))
            File("build/easy-reads/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("no screenshot $name: $it") }
    }

    private companion object {
        const val WHERE = "Easy reads"

        /** A small phone, less its status and navigation bars, as the end pages are drawn on. */
        const val WIDTH = 360
        const val HEIGHT = 568
        const val DAY = 86_400_000L
        const val START = 20_000 * DAY

        /** What intro-path/both.txt has read by the end of day 10. */
        val DAY_10 = listOf(
            "arrival/im-here", "arrival/narita", "arrival/which-way", "arrival/out-the-window", "arrival/tokyo",
            "tokyo-mountains/tokyo-mountains", "arrival/lost", "arrival/the-konbini", "arrival/the-house", "arrival/yuki",
            "arrival/the-room", "wrong-room/wrong-room", "arrival/hungry", "arrival/ramen", "midnight-konbini/midnight-konbini",
            "ramen-night/the-ticket-machine", "ramen-night/hand-it-over", "ramen-night/which-one", "ramen-night/slurp",
            "ramen-night/the-manager", "seconds/seconds", "share-house/morning", "share-house/all-night", "share-house/coffee",
            "alexs-coffee/alexs-coffee", "share-house/trash-day", "share-house/the-interview", "share-house/first-shift",
            "share-house/game-night", "kentas-side/kentas-side",
        )
    }
}
