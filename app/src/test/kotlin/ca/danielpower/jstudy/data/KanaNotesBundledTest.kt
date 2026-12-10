package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.LessonPiece
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A learner from zero gets no は or を kana note in the bundled chapter whose lesson they've just read
 * (#1466), but does without the lesson. Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class KanaNotesBundledTest {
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
        repo.setKanaKnown(KanaKnown.NONE)
        return repo
    }

    /** The English of the notes [chapter] shows, after reading the lesson [lesson] before it, if one's given. */
    private fun notes(chapter: String, lesson: String? = null): List<String> {
        val repo = repo()
        repo.storyPath()
        val rows = repo.store.pathRows()
        val id = rows.getValue(chapter).id
        if (lesson != null) repo.learnGrammar(repo.topicOfPage(repo.story(rows.getValue("grammar/$lesson").id)!!)!!, now, id)
        return repo.readStory(id)!!.notes.values.flatten().map { note -> note.filterIsInstance<LessonPiece.English>().joinToString("") { it.text } }
    }

    private val wa = "は is ha; as a particle it's said wa."
    private val o = "を is said o, like お. It's only used as a particle."

    @Test
    fun `Arrival 5 leaves は to its lesson`() {
        assertFalse(wa in notes("arrival/tokyo", lesson = "wa"))
    }

    @Test
    fun `Arrival 5 without the lesson still says how は is said`() {
        assertTrue(wa in notes("arrival/tokyo"))
    }

    @Test
    fun `Ramen Night 1 leaves を to its lesson`() {
        assertFalse(o in notes("ramen-night/the-ticket-machine", lesson = "wo"))
    }

    @Test
    fun `Ramen Night 1 without the lesson still says how を is said`() {
        assertTrue(o in notes("ramen-night/the-ticket-machine"))
    }
}
