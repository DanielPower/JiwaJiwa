package ca.danielpower.jstudy.ui

import android.content.Context
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dictionary
import ca.danielpower.jstudy.data.DictionaryInstall
import ca.danielpower.jstudy.data.ProgressStore
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.StoryTexts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every headword the word pane can show in a foundation chapter stays whole on the narrowest phone at text size 1.0
 * and 2.0 (#1980). Each is measured in the app's font, and the widest are laid out in the pane itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp")
class WholeHeadwordBundledTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Before
    fun built() = BundledAssets.assume()

    private fun repo(): Repository {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        BundledAssets.dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        return Repository(context, { name ->
            if (name.startsWith("stories/")) File(BundledAssets.stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name)
        })
    }

    @Test
    fun `every foundation headword stays whole in the pane`() {
        val catalog = StoryPath.parse(File(BundledAssets.stories, "path.json").readText())
        val texts = StoryTexts { file -> File(BundledAssets.stories, "read/$file").readText() }
        val words = catalog.chapters.filter { (series, _) -> series.kind == StoryKind.FOUNDATION }
            .flatMap { (_, chapter) -> texts[chapter.story.id].flatten() }
            .filter { it.kind != WordKind.NAME && it.kind != WordKind.GRAMMAR }
            .distinctBy { Triple(it.surface, it.lemma, it.wordId to it.entry) }
        val ids = words.flatMap { listOfNotNull(it.wordId, it.entry) }.toSet()
        val reading = StoryReading(SavedStory(1, "s", "S", "", emptyList()), emptyList(), words = repo().dictionary.words(ids), statuses = emptyMap())
        // The widest headwords in the pane's own font, at its size.
        val measurer = TextMeasurer(gothicResolver(), Density(1f), LayoutDirection.Ltr)
        val style = TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = HEADWORD_SIZE)
        val widths = words.associateWith { measurer.measure(reading.paneHead(it).title, style, softWrap = false, density = Density(1f), layoutDirection = LayoutDirection.Ltr).size.width }
        assertTrue("foundation words read: ${widths.size}", widths.size > 1000)
        val widest = widths.entries.sortedByDescending { it.value }.distinctBy { reading.paneHead(it.key).title }.take(WIDEST)
        println("Widest foundation headwords: " + widest.joinToString { "${reading.paneHead(it.key).title} ${it.value}dp" })
        assertEquals(emptyList<String>(), compose.headwordProblems(widest.map { it.key to reading }))
    }

    private companion object {
        /** How many of the widest are laid out in the pane: each takes about a tenth of a second at two sizes. */
        const val WIDEST = 12
    }
}
