package ca.danielpower.jstudy.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Script
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.StoryReading
import java.io.File
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Read tab's Easy reads for a learner new to kana, on days either side of the hiragana fade (#1949): every card
 * has its romaji line while any hiragana is still to be practised, and none does once every hiragana has been, as
 * Lesson Planner chose. On day 12 Hokkaido Snow had one (今日's ょ) and Konbini Run none, which read as random. The
 * reader keeps its own romaji, over the kana not practised: wherever it puts romaji over a hiragana of a card's line,
 * the card has its romaji line, and with none, it's over katakana alone. Each day's Read tab, Easy reads first, is
 * saved to app/build/easy-read-romaji, on a phone tall enough to show the whole list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EasyReadRomajiBundledTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val zone: TimeZone = TimeZone.getDefault()

    // The Read tab as drawn, set once: a test may set its content only once.
    private var shown: MutableState<Screen.Stories>? = null
    private var view: View? = null

    @Before
    fun utc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        TimeZone.setDefault(zone)
    }

    @Test
    fun `a learner new to kana sees romaji under every easy read or none, by the hiragana still to practise`() {
        BundledAssets.assume()
        val (repo, vm) = bundledApp(viewModels, Random(1949))
        var now = START
        vm.clock = { now }
        vm.await<Screen.Setup>(WHERE, "setup")
        vm.editSetup { it.copy(kana = KanaKnown.NONE) }
        vm.finishSetup()
        vm.await<Screen>(WHERE, "after setup") { it !is Screen.Setup && it !is Screen.Loading }
        val hiragana = KanaCourse.units.filter { it.script == Script.HIRAGANA }.mapTo(HashSet()) { it.text }

        // Each day brings in the sets the course gives it, each practised once, quickly and right, so its romaji goes:
        // on days 1 and 2 the warm-ups' five rows, three then two, as the intro path reads them.
        fun practise(day: Int) {
            val at = START + (day - 1) * DAY
            val today = repo.clock().dayOf(at)
            val sets = when (day) {
                1 -> KanaCourse.sets.take(3)
                2 -> KanaCourse.sets.subList(3, 5)
                else -> repo.kanaState().todaysSets(today)
            }
            for (k in sets.flatMap { it.kana }) {
                repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = today, lastDay = today, checkDue = today + 1, lastMillis = 900), at, today, true, 900)
            }
        }
        val chapters = repo.storyPath().flatMap { it.chapters }.associateBy { it.chapter.story.id }
        val topics = repo.grammarRows().associate { it.topic.id to it.topic }
        val met = HashSet<String>()
        fun hiraganaLeft() = repo.kanaState().unread.any { it in hiragana }

        // Day 12, read on as far as the issue's learner, then on until the last hiragana is practised, then a day after every kana is.
        for (day in 1..12) practise(day)
        repo.store.transaction {
            for (id in READ) {
                val c = chapters.getValue(id)
                for (t in c.gap.topics + listOfNotNull(c.chapter.topic)) if (met.add(t)) repo.learnGrammar(topics.getValue(t), now, c.story.id)
                repo.finishChapter(repo.story(c.story.id)!!, now, emptySet(), emptySet())
                now += DAY / 3
            }
        }
        val checked = ArrayList<Int>()
        fun check(day: Int) {
            now = START + (day - 1) * DAY + 20 * HOUR
            checkDay(repo, vm, "day-$day", hiraganaLeft(), hiragana)
            checked += day
        }
        check(12)
        var day = 12
        while (hiraganaLeft()) {
            day++
            // The evening before the day that brings in the last hiragana, then that day's.
            val left = repo.kanaState().unread.filter { it in hiragana }
            val sets = repo.kanaState().todaysSets(repo.clock().dayOf(START + (day - 1) * DAY)).flatMap { it.kana }
            val last = sets.containsAll(left)
            if (last) check(day - 1)
            practise(day)
            if (last) check(day)
        }
        while (repo.kanaState().unread.isNotEmpty() && day < 200) practise(++day)
        check(day + 1)
        assertTrue("checked $checked", checked.size == 4)
        println("Easy read romaji checked on days $checked")
    }

    /**
     * The Read tab's Easy reads on [name]'s day: each card's romaji line there by the rule ([withRomaji]), and the
     * reader's romaji over the card's line agreeing with it.
     */
    private fun checkDay(repo: Repository, vm: AppViewModel, name: String, withRomaji: Boolean, hiragana: Set<String>) {
        vm.openStories()
        // Back from the last reader left the old Read tab showing: wait for this day's.
        vm.settle(WHERE)
        val stories = vm.await<Screen.Stories>(WHERE, "the Read tab on $name")
        save(stories, vm, name)
        val easy = stories.nothingNew
        assertTrue("$name: no easy reads to check", easy.isNotEmpty())
        // Every preview on the tab goes by the rule, Easy reads and story cards alike.
        val cards = stories.lines.map { (id, line) -> id to line.romaji }
        println("$name, hiragana left: $withRomaji; ${cards.joinToString { (id, r) -> "$id ${if (r == null) "–" else "\"$r\""}" }}")
        val wrong = cards.filter { (_, romaji) -> (romaji != null) != withRomaji }.map { it.first }
        assertTrue("$name: ${if (withRomaji) "no romaji line under" else "a romaji line under"} $wrong of ${cards.map { it.first }}", wrong.isEmpty())
        for (e in easy) {
            vm.openStory(e.story.id)
            val reader = vm.await<Screen.StoryReader>(WHERE, "${e.chapter.story.id} in the reader") { it.reading.lesson == null && it.reading.story.pathId == e.chapter.story.id }
            val reading = reader.reading
            val line = reading.paragraphs.first()
            val label = reading.labels.firstOrNull()
            val overHiragana = romajiWords(reading, line).any { w -> kanaOf(w).any { it in reading.unreadKana && it in hiragana } } ||
                label != null && romajiWords(reading, label).any { w -> kanaOf(w).any { it in reading.unreadKana && it in hiragana } }
            val card = stories.lines[e.chapter.story.id]?.romaji
            assertTrue("$name: the reader puts romaji over ${e.chapter.story.id}'s first line's hiragana, but its card has no romaji line", !overHiragana || card != null)
            vm.back()
            vm.settle(WHERE)
        }
    }

    /** The words of [line] the reader draws romaji over. */
    private fun romajiWords(reading: StoryReading, line: List<ReadingWord>): List<ReadingWord> =
        line.indices.filter { i -> reading.pieces(line, i).any { it.romaji } }.map { line[it] }

    /** Every kana a word is said with: in its text, and in its kanji's readings. */
    private fun kanaOf(word: ReadingWord): List<String> = word.ruby.flatMap { KanaCourse.inText(it.ruby ?: it.base) }

    /** Draws [stories] on a small phone at text size 1.0 to app/build/easy-read-romaji/[name].png, with Easy reads at the top. */
    private fun save(stories: Screen.Stories, vm: AppViewModel, name: String) {
        if (shown == null) {
            shown = mutableStateOf(stories)
            compose.setContent {
                view = LocalView.current
                JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(WIDTH.dp, HEIGHT.dp)) { StoriesScreen(shown!!.value.copy(nothingNewFirst = true), vm) } } }
            }
        }
        shown!!.value = stories
        compose.waitForIdle()
        runCatching {
            val d = view!!.resources.displayMetrics.density
            val shot = Bitmap.createBitmap((d * WIDTH).toInt(), (d * HEIGHT).toInt(), Bitmap.Config.ARGB_8888)
            view!!.draw(Canvas(shot))
            File("build/easy-read-romaji/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("no screenshot $name: $it") }
    }

    private companion object {
        const val WHERE = "Easy read romaji"
        const val WIDTH = 411
        const val HEIGHT = 2400
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val START = 20_000 * DAY + 9 * HOUR

        /**
         * The chapters intro-path/neither.txt reads, in its order, up to New Housemate's The way home: by then Konbini
         * Run and Hokkaido Snow, the issue's two cards, are open. A learner reading on past each day's stop gets there
         * on about day 12, as the issue's did.
         */
        val READ: List<String> by lazy {
            val read = Regex("""^    Read .*\(([a-z0-9-]+/[a-z0-9-]+)\)""")
            val ids = File("src/test/intro-path/neither.txt").readLines().mapNotNull { read.find(it)?.groupValues?.get(1) }.filter { !it.startsWith("kana-prologue/") }
            ids.subList(0, ids.indexOf("new-housemate/the-way-home") + 1)
        }
    }
}
