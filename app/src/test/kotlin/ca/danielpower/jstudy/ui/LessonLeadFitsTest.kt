package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Kinsoku
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dictionary
import ca.danielpower.jstudy.data.DictionaryInstall
import ca.danielpower.jstudy.data.ProgressStore
import ca.danielpower.jstudy.data.Repository
import java.io.File
import java.lang.reflect.Proxy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every real lesson, opened before the first chapter that leads with it, in the real reader on a 360 × 740 dp phone
 * (676 dp of it under the status bar and over the navigation bar), in the app's own font (#1100). At normal text the
 * lead's first line shows on the first screen. At large text a summary alone can be taller than the room under the
 * pane, so what must show is the summary's first sentence, where the rule starts. Skipped where the dictionary or the
 * stories aren't built.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LessonLeadFitsTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `at normal text every lesson's lead starts on the first screen`() {
        val misses = measure(1f).filter { it.leadTop + LINE > it.fold }
        assertEquals("leads under the fold", emptyList<String>(), misses.map { it.name })
    }

    @Test
    fun `at text size 1_3 every lesson's first sentence shows on the first screen`() {
        val misses = measure(1.3f).filter { it.sentenceBottom > it.fold }
        assertEquals("first sentences under the fold", emptyList<String>(), misses.map { it.name })
    }

    @Test
    fun `at text size 2 every lesson's first sentence shows on the first screen, but one that is the whole summary`() {
        val places = measure(2f)
        val misses = places.filter { it.sentenceBottom > it.fold }
        assertEquals("first sentences under the fold", ONE_LONG_SENTENCE, misses.map { it.id }.toSet())
        // It still shows its first lines, which say what the forms are for, above the fold.
        for (place in misses) assertTrue("${place.name}: ${place.fold - place.summaryTop} dp of summary", place.fold - place.summaryTop >= FIRST_LINES)
    }

    @Test
    fun `at normal text no lesson line runs past its box or starts with closing punctuation`() = linesFit(1f)

    @Test
    fun `at text size 1_3 no lesson line runs past its box or starts with closing punctuation`() = linesFit(1.3f)

    @Test
    fun `at text size 2 no lesson line runs past its box or starts with closing punctuation`() = linesFit(2f)

    /**
     * Each lesson's lines of Japanese as drawn, in the app's font (#1787): no word's right edge past its line's box (a
     * word too wide for a line is drawn shrunk, as the reader draws it, #1346), no closing mark hung past the line
     * drawing its ink past the card's edge (#1798: at 1.0 and 1.3 they once did on scores of leads), and no wrapped
     * line of only closing punctuation (。」 alone under 撮らないでください). LessonLayoutTest sweeps every line with
     * estimated widths; this measures the glyphs.
     */
    private fun linesFit(scale: Float) {
        val d = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        val bad = ArrayList<String>()
        measure(scale) { id ->
            for (tag in listOf(LESSON_LEAD, LESSON_LINE)) for (box in compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()) {
                val leaves = leaves(box).filter { it.size.width > 0 }
                val texts = leaves.map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.trim().orEmpty() }
                val right = box.boundsInRoot.right
                for (i in leaves.indices) {
                    val bounds = leaves[i].boundsInRoot
                    val hung = Kinsoku.mayHang(texts[i])
                    // A mark's blank right side may pass the card's edge; its ink may not.
                    val ink = if (hung) bounds.right - bounds.width * (1f - Kinsoku.inkShare(texts[i])) else bounds.right
                    val over = (ink - right) / d
                    if (over > 1f) bad += "$id: ${texts[i]} ${if (hung) "hangs" else "runs"} ${"%.1f".format(over)} dp past its ${if (hung) "card" else "box"}"
                }
                // A row is the leaves that end level; past the first, none may hold only closing punctuation.
                val rows = leaves.indices.groupBy { Math.round(leaves[it].boundsInRoot.bottom / (4 * d)) }.values.sortedBy { leaves[it.first()].boundsInRoot.top }
                for (row in rows.drop(1)) if (row.all { texts[it].isEmpty() || Kinsoku.mayHang(texts[it]) } && row.any { texts[it].isNotEmpty() }) {
                    bad += "$id: ${row.joinToString("") { texts[it] }} alone on a line"
                }
            }
        }
        assertEquals("lines at $scale", emptyList<String>(), bad.distinct())
    }

    private fun leaves(node: SemanticsNode): List<SemanticsNode> = node.children.flatMap { if (it.children.isEmpty()) listOf(it) else leaves(it) }

    /** Where things fall on a lesson's first screen, in dp from the top of the window. */
    private class Place(val id: String, val name: String, val summaryTop: Float, val sentenceBottom: Float, val leadTop: Float, val fold: Float)

    private fun measure(scale: Float, each: (String) -> Unit = {}): List<Place> {
        val built = File("../core/build/generated/storyAssets")
        val dictionary = File("../app/src/main/assets/databases/dictionary.db")
        BundledAssets.assume()
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        // The unit-test assets carry no xz parts, so the built dictionary is installed as the app would have.
        context.deleteDatabase(Dictionary.NAME)
        dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        val repo = Repository(context, { name -> if (name.startsWith("stories/")) File(built, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
        repo.setKanaKnown(KanaKnown.BOTH)
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]

        val catalog = StoryPath.parse(File(built, "path.json").readText())
        val needs = StoryPath.parseNeeds(File(built, "needs.bin").readBytes(), catalog)
        val order = catalog.chapters.map { it.second.story.id }
        repo.storyPath()
        val rows = repo.store.pathRows()
        var shown by mutableStateOf<Screen.StoryReader?>(null)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                JStudyTheme(ThemeMode.LIGHT) {
                    WithAppFonts {
                        Box(Modifier.size(360.dp, 676.dp)) { shown?.let { StoryReaderScreen(it, vm) } }
                    }
                }
            }
        }
        val d = context.resources.displayMetrics.density
        return catalog.grammar.map { topic ->
            // Before the first chapter in the stories' order that leads with it; one no line leads opens as from the list.
            val chapter = order.firstOrNull { needs[it]?.leads?.containsKey(topic.id) == true }
            val before: Long? = if (chapter == null) null else rows.getValue(chapter).id
            val reading = repo.readStory(rows.getValue(topic.page.id).id, before)!!
            // The note on ～ shows once, on the first lesson with one; every other opening has it seen.
            compose.runOnIdle { shown = Screen.StoryReader(reading, repo.readerStyle(), then = if (before == null) null else NextStep(before, "Read chapter"), tildeSeen = true) }
            compose.waitForIdle()
            each(topic.id)
            val summary = compose.onAllNodesWithTag(LESSON_SUMMARY, useUnmergedTree = true).fetchSemanticsNodes().single()
            val lead = compose.onAllNodesWithTag(LESSON_LEAD, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            val bar = compose.onAllNodesWithContentDescription("Read aloud", useUnmergedTree = true).fetchSemanticsNodes().first()
            val end = sentenceEnd(summary) ?: summary
            Place(
                id = topic.id,
                name = "${topic.id} (${topic.title})",
                summaryTop = summary.positionInRoot.y / d,
                sentenceBottom = (end.positionInRoot.y + end.size.height) / d,
                leadTop = (lead ?: summary).let { it.positionInRoot.y + if (lead == null) it.size.height else 0 } / d,
                fold = bar.boundsInRoot.top / d,
            ).also { println("LESSON\t${topic.id}\t$scale\t${it.sentenceBottom}\t${it.leadTop}\t${it.fold}") }
        }
    }

    /** The word of the summary its first sentence ends on: the first English word ending in a full stop, ! or ?. */
    private fun sentenceEnd(summary: SemanticsNode): SemanticsNode? {
        fun words(node: SemanticsNode): List<SemanticsNode> = node.children.flatMap { if (it.children.isEmpty()) listOf(it) else words(it) }
        return words(summary).firstOrNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.trim().orEmpty()
            text.isNotEmpty() && text.last() in ".!?" && text.none { it.code > 0x2FFF } && text !in ABBREVIATIONS
        }
    }

    private companion object {
        /** About a line of the lead's Japanese, with its reading. */
        const val LINE = 40f

        /** About three lines of a summary at text size 2. */
        const val FIRST_LINES = 150f

        /**
         * A lesson whose summary is one long sentence, taller at 2.0 than the room under the pane: ～始める / ～続ける /
         * ～終わる. Splitting its summary is the lesson text's call, not the layout's.
         */
        val ONE_LONG_SENTENCE = setOf("hajimeru")
        val ABBREVIATIONS = setOf("e.g.", "i.e.", "etc.")
    }
}

/**
 * The app's own Zen Kaku Gothic, read from its font files, for every family: unit tests can't load the font
 * resources, and the default typeface's sizes would put a lesson's lines where they never are on a phone.
 */
@Composable
internal fun WithAppFonts(content: @Composable () -> Unit) {
    val regular = remember { mutableStateOf<Any>(Typeface.createFromFile("src/main/res/font/zen_kaku_gothic_new_regular.ttf")) }
    val bold = remember { mutableStateOf<Any>(Typeface.createFromFile("src/main/res/font/zen_kaku_gothic_new_bold.ttf")) }
    val resolver = remember {
        Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
            when {
                method.name.startsWith("resolve") -> if (((args[1] as? FontWeight) ?: FontWeight.Normal) >= FontWeight.SemiBold) bold else regular
                method.name == "equals" -> self === args[0]
                method.name == "hashCode" -> System.identityHashCode(self)
                method.name == "toString" -> "AppFonts"
                else -> Unit // preload
            }
        } as FontFamily.Resolver
    }
    CompositionLocalProvider(LocalFontFamilyResolver provides resolver, content = content)
}
