package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.GrammarReadings
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Script
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanjiReading
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.Dictionary
import ca.danielpower.jstudy.data.DictionaryInstall
import ca.danielpower.jstudy.data.ProgressStore
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.StoryReading
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import java.time.Duration
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The intro path from a fresh install (#1267): setup, the kana warm-ups, Arrival, Ramen Night, The Share House and Summer to Snow (and New Housemate from zero), over the bundled
 * stories and the built dictionary, driven through [AppViewModel] as the screens drive it, on days the test steps.
 *
 * Each setup's learner opens the app at 9:00 and 19:00 and follows Home's card: kana practice when it leads, a
 * chapter (its kana sitting or lessons first, then the 読了 stamp) when it offers one, at most 3 a day, and
 * reviews when they lead or, with the day's reading done, from the "or" line. Kana are answered quickly and right
 * (or, for one learner, wrong once in each new set); every fifth review is Wrong.
 *
 * At each step it checks what Home offers, the order chapters open in, each chapter's allowance, the cards a
 * chapter makes, the kana brought in, and furigana and romaji over what's opened; for the from-zero learner, that the
 * first stories' katakana names and words read as kana by the day their kana are learned, and come back then. Those checks run wherever it
 * runs. What happened is also written as a transcript, and with -PintroPath=check (Check pull request) compared
 * with `app/src/test/intro-path/<setup>.txt`, so a change to the intro path shows as a diff on the PR that makes
 * it; release doesn't compare, so two content PRs merged one after the other can't stop a release.
 * `./gradlew -Pbundled=required :app:testDebugUnitTest --tests '*IntroPathBundledTest' -PintroPath=update` rewrites
 * them (without -Pbundled=required an unbuilt machine skips the test and writes nothing).
 *
 * The transcript is what the path does, not word for word what a learner reads: the kana card's line is the app's
 * own ([kanaCard]), but a reading card's is put together here from [Dashboard]. It leaves out the library story
 * Home mentions ("or New story"), which changes whenever the library grows; that's still checked. The kana
 * drill's own randomness (question order, options) isn't seeded, so nothing it decides is written down.
 *
 * Every prologue and foundation chapter's end page the from-zero learner meets is drawn on a small phone at text size
 * 1.0 and 2.0, to check its main button shows on the first screen ([endPageMisses], #1495). With -PendPages=all (the
 * nightly run, nightly.yml) the learner then walks on, writing and checking nothing more, to the foundation's end
 * (Kenta's Village), and those pages are drawn too; without it they stop with the transcript, at New Housemate, as the
 * walk on takes far longer than the drawing (#1504).
 * Skipped where the dictionary and stories aren't built, as the other bundled tests are.
 */
@RunWith(RobolectricTestRunner::class)
// For the end pages (Setup.endPages): a small phone, and real text sizes to measure.
@Config(qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IntroPathBundledTest {
    private class Setup(
        val name: String,
        val kana: KanaKnown,
        val level: Int = ReadLevel.NONE,
        val missEachSet: Boolean = false,
        /** The stories walked to their end. */
        val stories: List<String> = STORIES,
        /** The day by which a story first hides a word's reading, for a learner who starts from no words (#1415). */
        val fadesBy: Int? = FADES_BY,
        /**
         * The day each of these katakana names and words reads as kana: from then on no story puts romaji over it
         * (#1374), and some story uses it on that day or after, so it's read as kana before long (#1413).
         */
        val kanaBy: Map<String, Int> = emptyMap(),
        /**
         * Keeps each prologue and foundation chapter's end page as first read, and checks that its main button shows on
         * the first screen ([endPageMisses], #1495). With -PendPages=all, first walks on past [stories], quietly, to
         * the foundation's end.
         */
        val endPages: Boolean = false,
    )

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
    fun `no kana, every answer right`() = walk(Setup("neither", KanaKnown.NONE, stories = STORIES + "new-housemate", kanaBy = KANA_BY, endPages = true))

    @Test
    fun `no kana, one miss in each new kana set`() = walk(Setup("neither-misses", KanaKnown.NONE, missEachSet = true, stories = listOf("arrival")))

    @Test
    fun `hiragana only`() = walk(Setup("hiragana", KanaKnown.HIRAGANA))

    @Test
    fun `both kana, no level`() = walk(Setup("both", KanaKnown.BOTH))

    @Test
    fun `both kana, N5`() = walk(Setup("n5", KanaKnown.BOTH, level = 5, fadesBy = null))

    private fun walk(setup: Setup) {
        BundledAssets.assume()
        val walk = Walk(setup)
        walk.run()
        val known = walk.problems.filter { p -> KNOWN.keys.any { it in p } }
        val problems = (walk.problems - known.toSet()).toList()
        known.forEach { println("${setup.name}: known failure (${KNOWN.entries.first { e -> e.key in it }.value}): $it") }
        File(OUT, "${setup.name}.txt").apply { parentFile!!.mkdirs() }.writeText(walk.out.toString())
        // The checks first: they say what's wrong, where the transcript only says what changed.
        assertEquals("${setup.name}: ${problems.size} problem(s)\n" + problems.joinToString("\n"), emptyList<String>(), problems)
        if (setup.endPages) {
            val misses = endPageMisses(walk)
            assertEquals("${misses.size} end page(s) without their main button on the first screen\n" + misses.joinToString("\n"), emptyList<String>(), misses)
        }
        compare(setup.name, walk.out.toString())
    }

    /**
     * Every prologue and foundation chapter's end page the walk met (kana prologue through New Housemate, or through
     * Kenta's Village with -PendPages=all), as the from-zero learner first saw it (#1495), drawn in the real reader on a
     * small phone at text size 1.0 and 2.0:
     * 360 × 640 dp, less a 24 dp status bar and a 48 dp three-button navigation bar, as the reader sits inside
     * safeDrawing, in the app's own font. Each is a line naming the chapter, the text size and how far below the fold
     * its main button sits; [KNOWN_END] keeps filed ones from failing until they're fixed.
     *
     * What counts as seen: the page's main button (Next, or Review or "Good for today" when that leads) whole on the
     * first screen, unscrolled. Either the button in place lies wholly inside the scrolling page's view, or, when it
     * doesn't, its pinned copy ([END_PINNED]) is there and lies wholly above the bottom of the screen, with at least
     * [MIN_PAGE] dp of the page still in view above it, so the summary isn't left a strip too thin to read. Nothing
     * else is asked of the pinned copy: it's the same button, laid out under the page rather than over it, so it covers
     * nothing. A page with no main button at all is a miss too. A second button under a leading Review isn't asked to fit.
     *
     * The walk's learner never reaches the day's new-word limit (three chapters a day stay under it), so a few of the
     * pages are drawn again with the limit reached, as the soft stop: the reason line, "Good for today", then Next
     * outlined (#1487, #1503). They're held to the same rule, must really show "Good for today" as their main button,
     * and finding none to draw is a miss.
     *
     * Text size 2.0 is a linear font scale here; Android 14 and up grow large text less than that, so real phones
     * draw it smaller and this errs on the safe side.
     *
     * One composition draws them all, its state swapped from page to page, which keeps it to a few seconds. A miss's
     * screen is saved to app/build/end-pages.
     */
    private fun endPageMisses(walk: Walk): List<String> {
        if (walk.endsLeft.isNotEmpty()) return listOf("the walk didn't reach ${walk.endsLeft.joinToString()} by day $END_DAYS")
        val vm = walk.viewModel
        var shown by mutableStateOf<Screen.StoryReader?>(null)
        var scale by mutableFloatStateOf(1f)
        var view: View? = null
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                JStudyTheme(ThemeMode.LIGHT) {
                    WithAppFonts {
                        Box(Modifier.size(SCREEN_WIDTH.dp, SCREEN_HEIGHT.dp)) { shown?.let { StoryReaderScreen(it, vm) } }
                    }
                }
            }
        }
        val d = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        fun top(n: SemanticsNode) = n.positionInRoot.y / d
        fun bottom(n: SemanticsNode) = (n.positionInRoot.y + n.size.height) / d
        val misses = mutableListOf<String>()
        val stops = softStops(walk.ends)
        if (stops.isEmpty()) misses += "no end page could be drawn as the day's soft stop (#1503)"
        val pages = walk.ends.map { (name, end) -> EndPage(name, end) } + stops
        for (size in listOf(1f, 2f)) {
            for ((name, end, stop) in pages) {
                compose.runOnIdle {
                    scale = size
                    shown = end
                }
                compose.waitForIdle()
                fun one(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                val page = one(END_PAGE)
                val main = one(END_MAIN)
                val pinned = one(END_PINNED)
                val stopShown = !stop || compose.onAllNodes(hasText(GOOD_FOR_TODAY) and hasAnyAncestor(hasTestTag(END_MAIN)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                val miss = when {
                    !stopShown -> "its main button isn't \"$GOOD_FOR_TODAY\" at the day's new-word limit"
                    page == null || (main == null && pinned == null) -> "no main button"
                    main != null && top(main) >= top(page) && bottom(main) <= bottom(page) -> continue
                    pinned != null && bottom(pinned) > SCREEN_HEIGHT -> "its main button is ${(bottom(pinned) - SCREEN_HEIGHT).roundToInt()} dp below the fold"
                    pinned != null && bottom(page) - top(page) < MIN_PAGE -> "only ${(bottom(page) - top(page)).roundToInt()} dp of page left above the pinned button"
                    pinned != null -> continue
                    else -> "its main button is ${(bottom(main!!) - bottom(page)).roundToInt()} dp below the fold"
                }
                val id = end.reading.story.pathId
                val key = if (stop) "$id@$size@stop" else "$id@$size"
                val what = "$name ($id)${if (stop) " at the day's new-word limit" else ""} at text size $size: $miss"
                val issue = KNOWN_END[key]
                if (issue != null) {
                    println("known end page miss ($issue): $what")
                    continue
                }
                misses += what
                // The first few only: each takes a second or two.
                if (misses.size <= END_SHOT_COUNT) {
                    runCatching {
                        // Drawn straight from the view: Robolectric's PixelCopy, under captureToImage, never finishes.
                        val v = view!!
                        val px = (d * SCREEN_WIDTH).roundToInt() to (d * SCREEN_HEIGHT).roundToInt()
                        val shot = Bitmap.createBitmap(px.first, px.second, Bitmap.Config.ARGB_8888)
                        v.draw(Canvas(shot))
                        File(END_SHOTS, "${id.replace('/', '_')}-$size${if (stop) "-stop" else ""}.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }.onFailure { println("no screenshot of $id at $size: $it") }
                }
            }
        }
        println("drew ${walk.ends.size} end pages, and ${stops.size} again as the soft stop, at 2 text sizes, up to ${walk.ends.lastOrNull()?.first}")
        return misses
    }

    /** An end page to draw, named for its chapter; [stop] when it's drawn as the day's soft stop. */
    private data class EndPage(val name: String, val screen: Screen.StoryReader, val stop: Boolean = false)

    /**
     * A few of [ends] as they'd be with today's new words in: of those whose Next adds words, the ones listing the
     * least and the most, so the stop is drawn on a page it pushes down and on one already long. One review waits, as
     * it would, too few to lead.
     */
    private fun softStops(ends: List<Pair<String, Screen.StoryReader>>): List<EndPage> {
        val could = ends.filter { (_, end) -> end.pace != null && end.next?.let { it.newWords > 0 && it.warmUpsDone == null } == true }
            .sortedBy { (_, end) -> end.impact!!.run { seen.size + known.size + mastered.size + lookedUp.size } }
        return (could.take(STOP_PAGES) + could.takeLast(STOP_PAGES)).distinct().map { (name, end) ->
            val pace = end.pace!!
            EndPage(name, end.copy(pace = pace.copy(newToday = pace.limit, reviewsDue = 1)), stop = true)
        }
    }

    /** The transcript against its golden copy, or written over it with -PintroPath=update. */
    private fun compare(name: String, actual: String) {
        val golden = File(GOLDEN, "$name.txt")
        val mode = System.getProperty("jstudy.introPath")
        if (mode != "check" && mode != "update") return
        if (mode == "update") {
            golden.parentFile!!.mkdirs()
            golden.writeText(actual)
            return
        }
        val expected = if (golden.exists()) golden.readText() else ""
        if (expected == actual) return
        fail(
            "The intro path for $name changed: ${golden.path} no longer matches (this run's is app/build/intro-path/$name.txt).\n" +
                "If the change is meant, rewrite it with -PintroPath=update and commit the diff.\n" + diff(expected, actual),
        )
    }

    /** The first lines that differ, with a little context. */
    private fun diff(expected: String, actual: String): String {
        val a = expected.lines()
        val b = actual.lines()
        var i = 0
        while (i < a.size && i < b.size && a[i] == b[i]) i++
        var j = 0
        while (j < a.size - i && j < b.size - i && a[a.size - 1 - j] == b[b.size - 1 - j]) j++
        val from = (i - 3).coerceAtLeast(0)
        return buildString {
            for (k in from until i) append("  ${a[k]}\n")
            for (k in i until (a.size - j).coerceAtMost(i + 40)) append("- ${a[k]}\n")
            for (k in i until (b.size - j).coerceAtMost(i + 40)) append("+ ${b[k]}\n")
        }
    }

    private inner class Walk(private val setup: Setup) {
        val out = StringBuilder()
        val problems = LinkedHashSet<String>()

        private lateinit var vm: AppViewModel
        private lateinit var repo: Repository
        private var t = START
        private var day = 1
        private var where = "setup"
        private var chaptersToday = 0
        private var reviewAnswers = 0
        private var undoneAtWait = false
        // The day a story first hid a word's reading (#1415).
        private var firstFade: Int? = null
        // The day each of setup.kanaBy's names and words was first read in a story with no romaji over it (#1374).
        private val bareOn = HashMap<String, Int>()
        // The last day each was in a story, so a check that saw none of it from its day says so.
        private val lastIn = HashMap<String, Int>()
        // Chapters read for the first time with a point that uses 時 or 中, since its lesson: our own count for #1240.
        private val pointReads = HashMap<String, Int>()

        // Past the transcript's stories, the walk goes on for the end pages alone ([Setup.endPages]).
        private var quiet = false

        /** Each prologue and foundation chapter's end page as first read, with the chapter's name ([Setup.endPages]). */
        val ends = mutableListOf<Pair<String, Screen.StoryReader>>()

        /** The stories whose end pages are wanted but weren't read when the walk stopped, for [Setup.endPages]. */
        var endsLeft = emptyList<String>()
            private set

        val viewModel: AppViewModel get() = vm

        private fun line(s: String) {
            if (!quiet) out.append(s).append('\n')
        }

        private fun problem(s: String) {
            if (!quiet) problems += "$where: $s"
        }

        fun run() {
            install()
            setUp()
            while (day <= DAYS && !pathRead()) {
                chaptersToday = 0
                line("Day $day")
                for (hour in listOf(9, 19)) visit(hour)
                endOfDay()
                day++
            }
            val arrival = finishedOn["arrival"]
            line("")
            line(firstFade?.let { "First reading hidden in a story on day $it" } ?: "No reading hidden in a story in ${day - 1} days")
            setup.fadesBy?.let { by -> if ((firstFade ?: Int.MAX_VALUE) > by) problems += "no story hid a word's reading by day $by (#1415)" }
            if (setup.kanaBy.isNotEmpty()) line("Read as kana: " + setup.kanaBy.keys.joinToString { "$it " + (bareOn[it]?.let { d -> "day $d" } ?: "never") })
            for ((word, by) in setup.kanaBy) if ((lastIn[word] ?: 0) < by) problems += "no story used $word from day $by on, when it reads as kana (#1413): bring it back where a scene would say it, or remove it from KANA_BY with a reason"
            line(if (arrival != null) "Arrival read by day $arrival" else "Arrival not read in $DAYS days")
            for (id in setup.stories.drop(1)) line(finishedOn[id]?.let { "$id read by day $it" } ?: "$id not read in $DAYS days")
            if (!setup.endPages) return
            // With -PendPages=all, on to the foundation's end for its end pages, writing and checking nothing else: the
            // transcript and its checks stop where they did, so a story edit past them changes no golden copy. Without
            // it, the stories above are all that's wanted, and they're read already.
            val all = System.getProperty("jstudy.endPages") == "all"
            quiet = true
            while (day <= END_DAYS) {
                endsLeft = repo.storyPath().filter {
                    it.series.kind in END_KINDS && (all || it.series.kind == StoryKind.PROLOGUE || it.series.id in setup.stories) &&
                        !it.chapters.all { c -> c.read || c.atLevel }
                }.map { it.series.id }
                if (endsLeft.isEmpty()) break
                chaptersToday = 0
                for (hour in listOf(9, 19)) visit(hour)
                day++
            }
        }

        // The day each story walked was read to its end, or at your level.
        private val finishedOn = HashMap<String, Int>()

        private fun pathRead(): Boolean {
            val path = repo.storyPath()
            for (id in setup.stories) {
                val s = path.firstOrNull { it.series.id == id } ?: continue
                if (id !in finishedOn && s.chapters.all { it.read || it.atLevel }) finishedOn[id] = day - 1
            }
            return setup.stories.all { it in finishedOn }
        }

        /** A fresh install: the built dictionary copied in as on a first run, and the bundled stories. */
        private fun install() {
            val context: Context = ApplicationProvider.getApplicationContext()
            context.deleteDatabase(ProgressStore.NAME)
            context.deleteDatabase(Dictionary.NAME)
            BundledAssets.dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
            val identity = Dictionary.identity(
                bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
                updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
            )
            context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
            repo = Repository(context, { name ->
                if (name.startsWith("stories/")) File(BundledAssets.stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name)
            }, Random(1267))
            Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
            vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
            })[AppViewModel::class.java]
            vm.clock = { t }
        }

        /** Through setup's pages as a learner taps them: their kana, their level when asked, nothing else changed. */
        private fun setUp() {
            // Which levels open the library is worked out behind the first pages; it decides whether genres are asked.
            var s = await<Screen.Setup>("setup") { it.genres.isNotEmpty() }
            val seen = mutableListOf<String>()
            while (true) {
                seen += s.page.name.lowercase()
                when (s.page) {
                    SetupPage.KANA -> vm.editSetup { it.copy(kana = setup.kana) }
                    SetupPage.LEVEL -> vm.editSetup { it.copy(readLevel = setup.level) }
                    else -> {}
                }
                if (s.page == SetupPage.REMINDER) break
                val page = s.page
                vm.setupNext()
                s = await("setup after $page") { it.page != page }
            }
            line("Setup (${setup.name}): ${seen.joinToString(" → ")}")
            vm.finishSetup()
            await<Screen.Home>("Home after setup")
        }

        private fun visit(hour: Int) {
            t = START + (day - 1) * DAY + hour * HOUR
            where = "day $day %02d:00".format(hour)
            line("  %02d:00".format(hour))
            var orReviewed = false
            repeat(STEPS) {
                val d = home()
                val kana = kanaLeading(d.next, d.kana, d.warmUpsDone != null, d.warmUpRow > 0)
                if (d.warmUpsDone != null && kana == null) return
                if (kana != null) {
                    val card = kanaCard(kana, Suggest.kanaFirst(d.next, d.daysAway), d.sittingPace, d.cardsDue, d.warmUpsDone)
                    kanaThen(card.cards > 0, kana, d.sittingPace) { vm.startKana(thenCards = card.cards > 0) }
                    return@repeat
                }
                when (val next = d.next) {
                    is NextUp.Read -> when {
                        chaptersToday < PER_DAY -> read(next.chapter.item)
                        // The day's reading done, the "or" line's reviews.
                        next.orReview > 0 && !orReviewed -> {
                            orReviewed = true
                            reviews("from the \"or\" line") { vm.startReview() }
                        }
                        else -> return
                    }
                    is NextUp.Review -> reviews("") { vm.startReview() }
                    else -> return
                }
            }
            problem("still going after $STEPS steps")
        }

        private fun endOfDay() {
            val kana = repo.kanaState()
            val learning = kana.toLearn.count { kana.stage(it) == KanaStage.LEARNING }
            val clear = kana.toLearn.count { kana.stage(it) == KanaStage.CLEAR }
            val words = repo.wordStatuses().values.count { it.state != CardState.NEW }
            line("  End of day $day: " + listOfNotNull("kana $learning learning, $clear clear".takeIf { kana.toLearn.isNotEmpty() }, "$words words started").joinToString("; "))
        }

        // ------------------------------------------------------------ Home

        private fun home(): Dashboard {
            vm.goHome()
            settle()
            val d = (vm.screen.value as? Screen.Home ?: throw AssertionError("$where: Home went to ${vm.screen.value::class.simpleName}")).dashboard
            if (!quiet) {
                line("    Home: " + describe(d))
                checkHome(d)
            }
            return d
        }

        /** What Home's card offers, in a line: its kana card, warm-up stop or chapter, and its "or" line. */
        private fun describe(d: Dashboard): String {
            val kana = kanaLeading(d.next, d.kana, d.warmUpsDone != null, d.warmUpRow > 0)
            val w = d.warmUpsDone
            if (w != null && kana == null) {
                return "Good for today · ${shortName(w.next)} tomorrow" + (if (w.offer.made) " · or one more warm-up" else "") +
                    " (${w.newKana} new kana today)"
            }
            if (kana != null) {
                val card = kanaCard(kana, Suggest.kanaFirst(d.next, d.daysAway), d.sittingPace, d.cardsDue, w)
                return "${card.tag} · ${card.title} · ${card.sub.replace("\n", " · ")}" + (card.alt?.let { " · or $it" } ?: "")
            }
            val waits = d.pathWaits?.let { " [${it.chapter.series.title} waits for ${it.words} words]" } ?: ""
            return when (val next = d.next) {
                is NextUp.Read -> {
                    val e = next.chapter.item
                    val title = checksThenWarmUp(e, d.kana, d.warmUpRow > 0)?.let { "$it (${d.kana?.check} to check, ${d.warmUpRow} new)" }
                        ?: "${next.kind.name.lowercase()} ${storyChapter(e)} · ${e.chapter.story.title}"
                    val what = listOfNotNull(
                        count(next.chapter.newWords, "new word").takeIf { !e.warmUp },
                        e.lessons.joinToString(", ") { it.title }.takeIf { it.isNotEmpty() }?.let { "lesson $it" },
                    ).joinToString(", ")
                    val or = next.orRead?.let { " · or ${orReadLine(it)}" } ?: if (next.orReview > 0) " · or review ${next.orReview} due" else ""
                    "$title" + (if (what.isNotEmpty()) " ($what)" else "") + or + waits
                }
                is NextUp.Review -> "Review ${next.due} due" + (if (next.backlog) " (reviews first)" else "") +
                    (next.orRead?.let { " · or ${orKeepReadingLine(it)}" } ?: "") + waits
                is NextUp.Done -> "Done for today" + (next.tomorrow?.let { " · ${storyChapter(it.item)} tomorrow" } ?: "") + waits
                is NextUp.Waiting -> "Waiting · ${storyChapter(next.chapter)}"
                NextUp.AllRead -> "All read"
            }
        }

        /**
         * Nothing Home offers is out of reach: every chapter it names is open and its story's first unread one, and
         * no library story set in the foundation comes before the chapter it carries on from (#1183).
         */
        private fun checkHome(d: Dashboard) {
            val path = repo.storyPath()
            val offered = buildList {
                when (val next = d.next) {
                    is NextUp.Read -> {
                        add("Home's card" to next.chapter.item)
                        next.orRead?.let { add("Home's \"or\" line" to it.item) }
                    }
                    is NextUp.Review -> next.orRead?.let { add("Home's \"or\" line" to it.item) }
                    else -> {}
                }
            }
            for ((what, e) in offered) checkOffered(path, e, what)
            d.branch?.let { b -> b.next?.let { checkOffered(path, it, "Home's \"or New story\"") } ?: problem("Home's \"or New story\" ${b.series.id} has no open chapter") }
        }

        private fun checkOffered(path: List<SeriesEntry>, e: ChapterEntry, what: String) {
            val id = e.chapter.story.id
            if (!e.ready) problem("$what offers $id, which is locked")
            val series = path.firstOrNull { it.series.id == e.series.id } ?: return problem("$what offers $id, in no story")
            if (series.first?.chapter?.story?.id != id) problem("$what offers $id before ${series.first?.chapter?.story?.id}")
            sceneWait(path, series)?.let { problem("$what offers $id before $it is read (#1183)") }
        }

        /** The chapter a library story set in the foundation carries on from, while it's unread and the story isn't started. */
        private fun sceneWait(path: List<SeriesEntry>, s: SeriesEntry): String? {
            if (s.series.kind != StoryKind.LIBRARY || !s.series.setInFoundation || s.chapters.any { it.read }) return null
            val from = s.series.from ?: return null
            val passed = path.flatMap { it.chapters }.filter { it.read || it.atLevel }.any { it.chapter.story.id == from || it.series.id == from }
            return from.takeIf { !passed }
        }

        // ------------------------------------------------------------ chapters

        /** Opens [e] from Home, through its kana sitting or lessons, reads it to the 読了 stamp, and checks what it made. */
        private fun read(e: ChapterEntry) {
            val id = e.chapter.story.id
            vm.openStory(e.story.id)
            settle()
            val lessons = mutableListOf<String>()
            var kana: Sitting? = null
            val reader: Screen.StoryReader
            while (true) {
                val s = vm.screen.value
                if (vm.limit.value != null) {
                    problem("opening $id asked about the day's limit")
                    vm.closeLimit()
                    return
                }
                when {
                    s is Screen.Kana -> {
                        kana = sitting(s)
                        val after = vm.screen.value
                        if (after !is Screen.StoryReader) return problem("$id's kana sitting ended on ${after::class.simpleName}, not the warm-up")
                    }
                    s is Screen.StoryReader && s.reading.lesson != null -> {
                        lessons += s.reading.lesson!!.title
                        if (s.then == null) return problem("$id's lesson ${s.reading.lesson!!.title} has no way on to the chapter")
                        vm.readAfterLesson()
                        settle()
                    }
                    s is Screen.StoryReader -> {
                        reader = s
                        break
                    }
                    else -> return problem("opening $id went to ${s::class.simpleName}")
                }
            }
            if (reader.reading.story.pathId != id) return problem("opening $id opened ${reader.reading.story.pathId}")
            val entry = reader.chapter ?: return problem("$id opened with no chapter")
            if (quiet) {
                // Past the transcript, only its end page is kept.
                t += 5 * MINUTE
                vm.finishStory()
                val end = await<Screen.StoryReader>("$id's end page") { it.impact != null }
                keepEnd(entry)
                chaptersToday++
                t += MINUTE
                return
            }
            checkOpened(entry)
            val shown = checkFurigana(reader.reading)
            val romaji = checkRomaji(reader.reading)
            checkKanaBy(reader.reading)
            val before = started()
            t += 5 * MINUTE
            vm.finishStory()
            val end = await<Screen.StoryReader>("$id's end page") { it.impact != null }
            keepEnd(entry)
            chaptersToday++
            val made = started() - before
            checkMade(entry, reader.reading, made, end.impact!!)
            countPointReads(reader.reading, firstRead = !entry.read)

            val name = "${storyChapter(entry)} · ${entry.chapter.story.title}"
            val parts = listOfNotNull(
                kana?.describe(),
                lessons.takeIf { it.isNotEmpty() }?.let { "lesson ${it.joinToString(", ")}" },
                if (entry.warmUp) null else count(made.size, "new card") + if (made.isEmpty()) "" else ": " + made.map(::metSpelling).joinToString(" "),
                "furigana on $shown",
                romaji,
            )
            line("    Read $name ($id): ${parts.joinToString("; ")}")
            t += MINUTE
        }

        /**
         * Keeps a first read prologue or foundation chapter's end page for [Setup.endPages], once settled: the summary
         * lands with the Next worked out when the chapter opened, and the update after it puts in the one it has now.
         */
        private fun keepEnd(entry: ChapterEntry) {
            if (!setup.endPages || entry.read || entry.series.kind !in END_KINDS) return
            settle()
            val end = vm.screen.value as? Screen.StoryReader
            if (end?.impact == null) return problem("${entry.chapter.story.id}'s end page went to ${vm.screen.value::class.simpleName}")
            ends += "${storyChapter(entry)} · ${entry.chapter.story.title}" to end
        }

        /** A chapter opens only when it's open, after every earlier chapter of its story, within its allowance. */
        private fun checkOpened(entry: ChapterEntry) {
            if (entry.read) return
            val id = entry.chapter.story.id
            if (!entry.ready) problem("opened $id while it's locked")
            val series = repo.storyPath().firstOrNull { it.series.id == entry.series.id } ?: return problem("opened $id, in no story")
            val skipped = series.chapters.takeWhile { it.chapter.story.id != id }.filter { !it.read && !it.atLevel && !it.addedBehind }
            if (skipped.isNotEmpty()) problem("opened $id before ${skipped.joinToString { it.chapter.story.id }}")
            if (!entry.warmUp && !entry.unstuck && entry.gap.words.size > entry.gap.allowance) {
                problem("opened $id with ${entry.gap.words.size} new words, over its allowance of ${entry.gap.allowance}")
            }
            if (entry.warmUp) {
                val n = entry.chapter.number
                if (!(1..5).contains(n)) problem("warm-up $id is number $n")
            }
        }

        /**
         * Finishing a chapter starts exactly the words its gap counted as new (#1035: each kept as the chapter
         * spelled it), as its end page lists them; a warm-up starts none; an N5 entrant starts no N5 word (#1216).
         */
        private fun checkMade(entry: ChapterEntry, reading: StoryReading, made: Set<Long>, impact: ReadImpact) {
            val id = entry.chapter.story.id
            val expected = if (entry.warmUp || entry.read) emptySet() else entry.gap.words.mapNotNull { it.wordId }.toSet()
            if (made != expected) problem("finishing $id made cards ${(made - expected).sorted()} it didn't count, and not ${(expected - made).sorted()}")
            val listed = impact.seen.map { it.id }.toSet()
            if (listed != made) problem("$id's end page lists ${(listed - made).sorted()} not made and leaves out ${(made - listed).sorted()}")
            for (w in made) {
                val first = reading.paragraphs.flatten().firstOrNull { it.wordId == w && it.kind == WordKind.WORD }?.lemma
                val met = repo.metWord(w)?.spelling
                if (met != first) problem("$id: word $w's card keeps $met, not $first as the chapter first spells it")
                if (setup.level != ReadLevel.NONE) {
                    val level = repo.dictionary.word(w)?.jlpt ?: 0
                    if (level >= setup.level) problem("$id made a card for ${metSpelling(w)}, an N$level word, for an N${setup.level} entrant (#1216)")
                }
            }
        }

        private fun count(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"

        private fun metSpelling(w: Long): String = repo.metWord(w)?.spelling ?: repo.dictionary.word(w)?.let { it.kanji ?: it.kana } ?: "$w"

        private fun started(): Set<Long> = repo.wordStatuses().filterValues { it.state != CardState.NEW }.keys

        // ------------------------------------------------------------ furigana and romaji

        /**
         * Over a chapter just opened: a story word under mastery 40 shows its furigana, and so does one a card
         * holds for a bare test (#1142); 時 and 中 as grammar hide theirs once read in ten chapters since the
         * point's lesson (#1240). Returns how many of its words with readings show them, for the transcript.
         */
        private fun checkFurigana(reading: StoryReading): String {
            var withRuby = 0
            var shown = 0
            val flagged = HashSet<String>()
            fun flag(s: String) {
                if (flagged.add(s)) problem("${reading.story.pathId}: $s")
            }
            for (w in reading.paragraphs.flatten()) {
                if (w.ruby.all { it.ruby == null }) continue
                withRuby++
                val shows = reading.showsFurigana(w)
                if (shows) shown++
                if (!shows && w.kind == WordKind.WORD && firstFade == null) firstFade = day
                val status = w.wordId?.let { reading.statuses[it] }
                if (w.kind == WordKind.WORD && w.wordId != null && (status?.mastery ?: 0) < MasteryRules.HIDE_AT && !shows) {
                    flag("${w.surface} hides its furigana at mastery ${status?.mastery ?: 0}")
                }
                if (status?.readingHeld == true && KanjiReading.of(w.ruby) != null && !shows) flag("${w.surface} hides furigana its card holds (#1142)")
                val token = GrammarReadings.wordOf(w)
                if (token == TOKI || token == CHUU) {
                    val read = w.grammar.map { it.point.id }.filter { (pointReads[it] ?: 0) >= GrammarReadings.READS }
                    if (read.isNotEmpty() && shows) flag("${w.surface} keeps its furigana after ${GrammarReadings.READS} chapters of ${read.joinToString()} (#1240)")
                }
            }
            return "$shown of $withRuby"
        }

        /** Romaji go over exactly the kana not practised yet, and over every kana in a warm-up (#1147). */
        private fun checkRomaji(reading: StoryReading): String? {
            val kana = repo.kanaState()
            val expected = if (reading.warmUp) KanaCourse.units.map { it.text }.toSet() else kana.toLearn.filter { kana.stage(it) == KanaStage.NEW }.toSet()
            if (reading.unreadKana != expected) {
                problem("${reading.story.pathId}: romaji over ${(reading.unreadKana - expected).sorted()} practised, and not over ${(expected - reading.unreadKana).sorted()}")
            }
            if (reading.warmUp || expected.isEmpty()) return null
            val inText = reading.paragraphs.flatten().flatMap { KanaCourse.inText(it.surface) }.filter { it in expected }.distinct()
            return "romaji over ${inText.size} kana not practised" + if (inText.isEmpty()) "" else " (${inText.joinToString(" ")})"
        }

        /**
         * The names and words of [Setup.kanaBy] read as kana from their day on, in the text and over a speaker's line:
         * no romaji over any of their kana, as the reader draws them ([pieces], [labelPieces]).
         */
        private fun checkKanaBy(reading: StoryReading) {
            if (setup.kanaBy.isEmpty()) return
            val uses = reading.paragraphs.flatMap { words ->
                words.indices.filter { words[it].surface in setup.kanaBy }.map { i -> words[i].surface to reading.pieces(words, i).any { it.romaji } }
            } + reading.labels.filterNotNull().distinct().mapNotNull { label ->
                label.joinToString("") { it.surface }.takeIf { it in setup.kanaBy }?.let { it to reading.labelPieces(label).any { (p, shown) -> p.romaji && shown } }
            }
            for ((word, romaji) in uses) {
                lastIn[word] = day
                if (!romaji) bareOn.putIfAbsent(word, day)
                else if (day >= setup.kanaBy.getValue(word)) problem("${reading.story.pathId}: $word still has romaji over it, though it reads as kana by day ${setup.kanaBy.getValue(word)} (#1374)")
            }
        }

        private fun countPointReads(reading: StoryReading, firstRead: Boolean) {
            if (!firstRead) return
            val learned = repo.seenGrammar()
            for (p in GrammarReadings.readIn(reading.paragraphs)) if (p in learned) pointReads[p] = (pointReads[p] ?: 0) + 1
        }

        // ------------------------------------------------------------ kana

        /** What a kana sitting brought in and asked. */
        private inner class Sitting {
            val lessons = mutableListOf<String>()
            val brought = mutableListOf<String>()
            /** Every kana a question asked, new or checked. */
            val practised = mutableSetOf<String>()
            var asked = 0
            var missed = 0
            var done: KanaStep.Done? = null

            fun describe(): String = listOfNotNull(
                lessons.takeIf { it.isNotEmpty() }?.let { "kana lesson ${it.joinToString(", ")}" },
                brought.takeIf { it.isNotEmpty() }?.let { "new kana ${it.joinToString(" ")}" },
                "$asked asked, $missed missed",
            ).joinToString(", ")
        }

        /**
         * Kana practice from Home's card, to its done page, then the cards when [thenCards] and they wait. The kana it
         * checked are the card's "N kana to check", and its questions about as many as its time counts ([counts] at
         * [pace], #1321).
         */
        private fun kanaThen(thenCards: Boolean, counts: KanaCounts, pace: SittingPace, start: () -> Unit) {
            start()
            settle()
            val s = vm.screen.value
            if (s !is Screen.Kana) return problem("kana practice opened ${s::class.simpleName}")
            val sitting = sitting(s)
            val done = sitting.done ?: return problem("kana practice ended on ${vm.screen.value::class.simpleName}")
            val checked = (sitting.practised - sitting.brought.toSet()).size
            if (checked != counts.check) problem("Home said ${counts.check} kana to check; the sitting checked $checked")
            val counted = pace.kanaAnswers(counts)
            if (abs(sitting.asked - counted) > maxOf(3.0, 0.15 * sitting.asked)) problem("Home's time counted ${"%.1f".format(counted)} kana questions; the sitting asked ${sitting.asked}")
            line("    Kana: ${sitting.describe()}; done page: ${done.learned} learned, ${done.checked} checked" +
                (if (done.more > 0) ", offers ${done.more} more" else "") + (done.offer?.line?.let { " ($it)" } ?: ""))
            if (done.cardsNext > 0) {
                if (!thenCards) problem("kana practice not started for cards goes on to ${done.cardsNext}")
                reviews("after kana") { vm.kanaThenReview() }
            } else {
                vm.closeKana()
                settle()
            }
        }

        /** Answers a kana sitting from [first] to its done page, or until it leaves for a warm-up's lines. */
        private fun sitting(first: Screen.Kana): Sitting {
            val out = Sitting()
            var s: Screen = first
            var miss = false
            while (true) {
                val k = s as? Screen.Kana ?: break
                val shown = s
                when (val step = k.step) {
                    is KanaStep.Lesson -> {
                        out.lessons += step.lesson.name.lowercase()
                        vm.kanaLessonDone()
                    }
                    is KanaStep.Intro -> {
                        out.brought += step.units.map { it.text }
                        miss = setup.missEachSet
                        vm.practiseKana()
                    }
                    is KanaStep.Ask -> {
                        val q = step.question
                        val wrong = miss && step.fresh
                        if (wrong) miss = false
                        t += 1_500
                        vm.answerKana(if (wrong) q.options.first { it != q.answer } else q.answer)
                        settle()
                        val answered = vm.screen.value as? Screen.Kana ?: return out.also { problem("answering kana went to ${vm.screen.value::class.simpleName}") }
                        if ((answered.step as? KanaStep.Ask)?.result == null) return out.also { problem("kana ${q.unit.text}'s answer wasn't taken") }
                        out.asked++
                        out.practised += q.unit.text
                        if (wrong) out.missed++
                        if ((answered.step as KanaStep.Ask).result?.correct != !wrong) problem("kana ${q.unit.text} answered ${if (wrong) "wrong" else "right"} was marked otherwise")
                        t += if (wrong) 3_000 else 600
                        vm.nextKana()
                        settle()
                        s = vm.screen.value
                        if (s === answered) return out.also { problem("kana ${q.unit.text}: no way on after answering") }
                        continue
                    }
                    is KanaStep.Done -> {
                        out.done = step
                        break
                    }
                }
                settle()
                s = vm.screen.value
                if (s === shown) return out.also { problem("kana sitting stuck on ${shown.step::class.simpleName}") }
            }
            if (!quiet) checkKana(out)
            return out
        }

        /** The kana started are each script's sets in order, none split, none skipped (the scripts take turns, #1279). */
        private fun checkKana(sitting: Sitting) {
            val kana = repo.kanaState()
            val gaps = HashMap<Script, List<String>>()
            for (set in kana.sets) {
                val gap = gaps[set.script]
                val begun = set.kana.count { kana.stage(it) != KanaStage.NEW }
                if (begun in 1 until set.kana.size) problem("kana set ${set.kana.joinToString("")} is split: ${set.kana.filter { kana.stage(it) == KanaStage.NEW }.joinToString("")} not started")
                if (begun > 0 && gap != null) problem("kana set ${set.kana.joinToString("")} started before ${gap.joinToString("")}")
                if (begun < set.kana.size && gap == null) gaps[set.script] = set.kana
            }
            for (k in sitting.brought) if (kana.stage(k) == KanaStage.NEW) problem("kana $k brought in but not started")
        }

        // ------------------------------------------------------------ reviews

        /**
         * A review sitting to its end: every fifth answer Wrong, the rest Right. A wait screen ends it, as "Done for now".
         * No card is asked twice in a row (#1291): a missed last card waits for its step, ending the sitting here, and
         * one answered Right is left for a later sitting.
         */
        private fun reviews(how: String, start: () -> Unit) {
            start()
            settle()
            var right = 0
            var wrong = 0
            var ended = ""
            var lastId: Long? = null
            while (true) {
                when (val s = vm.screen.value) {
                    is Screen.Review -> {
                        if (!quiet) checkCard(s)
                        if (s.current.card.id == lastId) problem("card ${s.current.word.kanji ?: s.current.word.kana} asked twice in a row")
                        lastId = s.current.card.id
                        t += 3_000
                        vm.reveal()
                        val revealed = vm.screen.value
                        t += 2_000
                        reviewAnswers++
                        val ok = reviewAnswers % 5 != 0
                        if (ok) right++ else wrong++
                        vm.answer(ok)
                        settle()
                        if (vm.screen.value === revealed) {
                            problem("a review answer wasn't taken")
                            break
                        }
                    }
                    is Screen.Waiting -> {
                        if (!s.canUndo) problem("the wait screen after an answer has no Undo")
                        if (setup.missEachSet && !undoneAtWait && lastId != null) {
                            // Once, for the learner who misses: Undo brings the last card back, and the same answer lands
                            // here again. Only there, as the sitting's shuffle runs again and moves the rest of the walk.
                            undoneAtWait = true
                            vm.undoLast()
                            settle()
                            val back = vm.screen.value
                            if (back !is Screen.Review || back.current.card.id != lastId) {
                                problem("Undo on the wait screen didn't bring back the last card")
                                break
                            }
                            t += 300
                            vm.reveal()
                            t += 300
                            vm.answer(reviewAnswers % 5 != 0)
                            settle()
                            continue
                        }
                        ended = "waits ${(s.dueAt - t + MINUTE - 1) / MINUTE} min for ${s.counts.learning} learning"
                        break
                    }
                    is Screen.Done -> {
                        ended = if (s.later > 0) "done, ${s.later} learning left for later" else "done"
                        break
                    }
                    else -> {
                        ended = "left for ${s::class.simpleName}"
                        break
                    }
                }
            }
            line("    Reviews${if (how.isEmpty()) "" else " ($how)"}: $right right, $wrong wrong; $ended")
            t += MINUTE
        }

        /** A card's front shows furigana while its mastery is under 40. */
        private fun checkCard(s: Screen.Review) {
            val c = s.current
            if (c.mastery < MasteryRules.HIDE_AT && c.word.showsKanji && c.furigana != FuriganaMode.SHOWN) {
                problem("card ${c.word.kanji} at mastery ${c.mastery} hides its furigana")
            }
        }

        // ------------------------------------------------------------ waiting

        /**
         * Waits until the view model's taps' work has all run ([AppViewModel.busy]). It doesn't wait for work the view
         * model posts to the main thread for later, as the end page's summary after the stamp: [await] that.
         */
        private fun settle() {
            val until = System.nanoTime() + 30_000_000_000L
            while (true) {
                shadowOf(Looper.getMainLooper()).idle()
                if (!vm.busy) {
                    shadowOf(Looper.getMainLooper()).idle()
                    if (!vm.busy) return
                }
                if (System.nanoTime() > until) throw AssertionError("$where: the view model's work didn't settle, on ${vm.screen.value}")
                Thread.sleep(1)
            }
        }

        /**
         * Waits for the view model's next screen of type [T] that passes [also], running the main looper (the end
         * page's summary waits there for the stamp) while its taps' work runs on IO threads.
         */
        private inline fun <reified T : Screen> await(what: String, crossinline also: (T) -> Boolean = { true }): T {
            val until = System.nanoTime() + 30_000_000_000L
            while (true) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
                val s = vm.screen.value
                if (s is T && also(s)) return s
                if (T::class == Screen::class && vm.limit.value != null) return s as T
                if (System.nanoTime() > until) throw AssertionError("$where: waited for $what, still on $s")
                Thread.sleep(1)
            }
        }
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
        // Midnight UTC on Friday 2024-10-04; the walk pins the zone to UTC, so no daylight-saving change.
        const val START = 20_000 * DAY
        const val DAYS = 40
        const val PER_DAY = 3
        const val STEPS = 40
        // The day by which the walk has read every story whose end pages are drawn (#1495).
        const val END_DAYS = 120
        val END_KINDS = setOf(StoryKind.PROLOGUE, StoryKind.FOUNDATION)
        // A small phone's reader: 360 × 640 dp, less the status bar (24 dp) and three-button navigation (48 dp).
        const val SCREEN_WIDTH = 360
        const val SCREEN_HEIGHT = 640 - 24 - 48
        // The least of the end page left in view above its pinned button: about a quarter of that screen.
        const val MIN_PAGE = 120f
        // How many of the shortest end pages, and of the longest, are drawn again as the soft stop (#1503).
        const val STOP_PAGES = 3
        val END_SHOTS = File("build/end-pages")
        const val END_SHOT_COUNT = 8
        // A word crosses mastery 40 about day 4 with its reading shown, and its English → Japanese card frees it the
        // next day; failing that, a hold lets go a week on (#1415). Lesson Planner's day.
        const val FADES_BY = 7
        // The day a daily from-zero learner's katakana practice makes each of the first stories' most used names and
        // words read as kana: core KatakanaWordsTest's days (#1374), and ドア's from #1413, whose chapter is why the
        // walk for this learner goes on through New Housemate.
        val KANA_BY = mapOf("ユキ" to 9, "アレックス" to 13, "ケンタ" to 15, "ラーメン" to 17, "コーヒー" to 19, "ミホ" to 19, "ゲーム" to 23, "ゴミ" to 23, "コンビニ" to 25, "ドア" to 27)
        const val TOKI = 1315840L
        const val CHUU = 1620400L
        // Walked until these are read, in path order after the warm-ups.
        val STORIES = listOf("arrival", "ramen-night", "share-house", "summer-to-snow")
        val GOLDEN = File("src/test/intro-path")
        val OUT = File("build/intro-path")

        /** Problems known and filed, each with its issue: reported, but not failed, until it's fixed. */
        val KNOWN: Map<String, String> = mapOf()

        /** End pages known to hide their main button, as "chapter id@text size" ("@stop" after, for the soft stop) to its issue, until it's fixed. */
        val KNOWN_END: Map<String, String> = mapOf()
    }
}
