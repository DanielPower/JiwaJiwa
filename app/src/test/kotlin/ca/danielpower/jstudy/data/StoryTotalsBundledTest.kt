package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A finished story's word total is the words its end pages added (#1553), for a learner from zero who reads the
 * warm-ups first: those use words the stories later start, but start none themselves.
 */
@RunWith(RobolectricTestRunner::class)
class StoryTotalsBundledTest {
    private var now = 20_000 * 86_400_000L + 15 * 3_600_000L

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
        val repo = Repository(context, { name ->
            if (name.startsWith("stories/")) File(BundledAssets.stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name)
        })
        repo.setKanaKnown(KanaKnown.NONE)
        return repo
    }

    @Test
    fun `each story's total is the words its end pages added, after the warm-ups`() {
        BundledAssets.assume()
        val repo = repo()
        // The path first: asking for it saves each chapter's row.
        val path = repo.storyPath()
        val rows = repo.store.pathRows()
        val added = LinkedHashMap<String, Int>()
        val totals = LinkedHashMap<String, Int>()
        for (id in listOf("kana-prologue", "arrival", "ramen-night", "share-house")) {
            val series = path.single { it.series.id == id }.series
            val words = series.chapters.sumOf {
                now += 60_000
                repo.finishChapter(repo.story(rows.getValue(it.story.id).id)!!, now, emptySet(), emptySet()).size
            }
            if (series.prologue) continue
            added[id] = words
            totals[id] = repo.totals(series).words
        }
        assertEquals(added, totals)
        // The N5 stories' end counts the same way, over all of them together.
        assertEquals(added.values.sum(), repo.foundationDone(repo.storyPath()).totals.words)
    }
}
