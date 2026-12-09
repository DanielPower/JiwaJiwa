package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bundled chapter that teaches より / ～のほうが draws both より and ほうが blue, so the reader's pane
 * names both (#1449). Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class ReaderHintBundledTest {
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L
    private val built = File("../core/build/generated/storyAssets")

    @Before
    fun built() {
        assumeTrue("dictionary not built", File("../app/src/main/assets/databases/dictionary.db").exists())
        assumeTrue("stories not built", built.exists())
    }

    private fun repo(): Repository {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        File("../app/src/main/assets/databases/dictionary.db").copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        val repo = Repository(context, { name -> if (name.startsWith("stories/")) File(built, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
        repo.setKanaKnown(KanaKnown.BOTH)
        return repo
    }

    @Test
    fun `the pane names ほうが as well as より where both are blue`() {
        val repo = repo()
        repo.storyPath()
        val rows = repo.store.pathRows()
        val chapter = repo.story(rows.getValue("share-house/a-call-from-home").id)!!
        val topic = repo.topicOfPage(repo.story(rows.getValue("grammar/yori").id)!!)!!
        repo.learnGrammar(topic, now, chapter.id)
        val reading = repo.readStory(chapter.id)!!
        assertEquals("より / ～のほうが", reading.teachesForms)
        assertEquals("Than; the … one", reading.teachesMeaning)
    }
}
