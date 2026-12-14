package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.StoryPath
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A lesson opened before a chapter that leads with one of its lines shows it as a plain sentence (#2139): no
 * speaker, no 「」 around its Japanese and no quote marks around its English, unless who says it is the topic's
 * point. Skipped where the dictionary or the stories aren't built.
 */
@RunWith(RobolectricTestRunner::class)
class LessonLeadPlainBundledTest {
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
    fun `a lesson's lead from a chapter shows no speaker or quote marks`() {
        val repo = repo()
        val catalog = StoryPath.parse(File(built, "path.json").readText())
        val needs = StoryPath.parseNeeds(File(built, "needs.bin").readBytes(), catalog)
        repo.storyPath()
        val rows = repo.store.pathRows()
        val english = HashMap<String, String>()
        for (topic in catalog.grammar.filter { !it.speaker }) {
            for ((chapter, n) in needs) {
                if (n.leads[topic.id] == null) continue
                val reading = repo.readStory(rows.getValue(topic.page.id).id, rows.getValue(chapter).id)!!
                val first = reading.paragraphs.first().joinToString("") { it.surface }
                val where = "${topic.id} before $chapter: $first"
                assertEquals(where, null, reading.speakers.first())
                // No 「」 around it; a quote inside a narrated line (…「東京より遠い？」を思い出した。) stays, and so do the 『』 of
                // words read out (「『五回で…』」 shows as 『五回で…』).
                assertFalse(where, first.first() == '「' && first.last() == '」')
                val en = reading.story.translations.first()
                assertEquals(where, en, Lessons.unquotedEnglish(en))
                english["${topic.id} $chapter"] = en
            }
        }
        // ～たい leads with Yuki's line, "Want some ramen?" in the chapter.
        assertEquals("Want some ramen?", english["tai arrival/ramen"])
    }
}
