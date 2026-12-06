package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bundled stories for an N5 learner who reads where Home points (#828): at the end of every chapter, the end page's
 * Next names the chapter Home's card does, New Year at the House's last one included. The end page's old rule (the
 * first open other story) disagreed with Home five times on this walk, where Home passes over a story with nothing new. Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class EndPageNextBundledTest {
    private val day = 86_400_000L
    private var now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `an N5 learner's end page goes on to the chapter Home offers, all the way through the path`() {
        assumeTrue("dictionary not built", File("../app/src/main/assets/databases/dictionary.db").exists())
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        // The unit-test assets carry no xz parts, so the built dictionary is installed as the app would have.
        context.deleteDatabase(Dictionary.NAME)
        File("../app/src/main/assets/databases/dictionary.db").copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        // The built stories (:core:storyAssets), which the app packs under assets' stories/.
        val built = File("../core/build/generated/storyAssets")
        assumeTrue("stories not built", built.exists())
        val repo = Repository(context, { name -> if (name.startsWith("stories/")) File(built, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
        repo.setReadLevel(5, now)

        var finishedNewYear = false
        var next = repo.suggestedChapter(now)
        repeat(600) {
            val entry = next ?: return@repeat
            val id = entry.chapter.story.id
            val row = repo.store.pathRows().getValue(id)
            repo.finishChapter(repo.story(row.id)!!, now, emptySet(), emptySet())
            now += day
            val home = repo.suggestedChapter(now)
            assertEquals("after $id: end page Next vs Home", home?.story?.id, repo.nextAfter(now)?.story?.id)
            if (entry.series.id == "new-year" && entry.chapter.number == entry.series.chapters.last().number) finishedNewYear = true
            next = home
        }
        assertEquals("the walk passed New Year at the House's last chapter", true, finishedNewYear)
    }
}
