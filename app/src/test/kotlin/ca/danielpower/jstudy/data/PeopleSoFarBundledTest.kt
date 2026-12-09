package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.ui.chips
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Summer to Snow's "People so far" for a reader who has read the stories before it (#1450): everyone met on the way,
 * ユキ from Arrival included, and each name with the reading they need, 木村さん among them.
 */
@RunWith(RobolectricTestRunner::class)
class PeopleSoFarBundledTest {
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L

    private fun repo(kana: KanaKnown): Repository {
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
        repo.setKanaKnown(kana)
        return repo
    }

    private fun peopleAfterReading(repo: Repository) = run {
        // The path first: asking for it saves each chapter's row.
        val path = repo.storyPath()
        val rows = repo.store.pathRows()
        val before = setOf("arrival", "ramen-night", "share-house")
        path.filter { it.series.id in before }.flatMap { it.chapters }
            .forEach { repo.finishChapter(repo.story(rows.getValue(it.chapter.story.id).id)!!, now, emptySet(), emptySet()) }
        val entry = repo.storyPath().single { it.series.id == "summer-to-snow" }
        entry.cast.map { it.name } to repo.castNames(entry.cast).chips()
    }

    @Test
    fun `Summer to Snow lists everyone met on the way to it, Yuki included`() {
        BundledAssets.assume()
        val (names, _) = peopleAfterReading(repo(KanaKnown.BOTH))
        assertEquals(listOf("アレックス", "ユキ", "店長", "ケンタ", "木村さん", "ミホ", "母"), names)
    }

    @Test
    fun `a name in kanji has its reading over it`() {
        BundledAssets.assume()
        val (names, chips) = peopleAfterReading(repo(KanaKnown.BOTH))
        val kimura = chips[names.indexOf("木村さん")]
        assertEquals("きむら", kimura.pieces.flatten().single { it.base == "木村" }.ruby)
        assertEquals("きむらさん", kimura.said)
    }

    @Test
    fun `a reader without kana gets romaji over the names`() {
        BundledAssets.assume()
        val (names, chips) = peopleAfterReading(repo(KanaKnown.NONE))
        val yuki = chips[names.indexOf("ユキ")].pieces.flatten()
        assertTrue("$yuki", yuki.all { it.romaji })
        val kimura = chips[names.indexOf("木村さん")].pieces.flatten()
        assertTrue("$kimura", kimura.all { it.romaji })
    }
}
