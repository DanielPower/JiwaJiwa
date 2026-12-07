package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.sceneWaits
import ca.danielpower.jstudy.ui.homeBranch
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bundled stories from every setup, reading 3 chapters a day where Home points for 3 days (#1183): a library
 * story set in the foundation never opens before the chapter it carries on from is read or at your level, however
 * well your words cover it. At N5, The Last Night (Alex's last night in the share house) was open from day 1, as
 * opening whole by its words (#706) counted as having started it. Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class SceneWaitsBundledTest {
    private val day = 86_400_000L

    private class Setup(val name: String, val kana: KanaKnown, val level: Int?)

    private val setups = listOf(
        Setup("Neither", KanaKnown.NONE, null),
        Setup("Hiragana only", KanaKnown.HIRAGANA, null),
        Setup("Both", KanaKnown.BOTH, null),
    ) + (5 downTo 1).map { Setup("N$it", KanaKnown.BOTH, it) }

    @Test
    fun `no story set in the foundation opens before the chapter it carries on from, from any setup`() {
        assumeTrue("dictionary not built", File("../app/src/main/assets/databases/dictionary.db").exists())
        val built = File("../core/build/generated/storyAssets")
        assumeTrue("stories not built", built.exists())
        val problems = setups.flatMap(::leaks)
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }

    private fun leaks(setup: Setup): List<String> {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        File("../app/src/main/assets/databases/dictionary.db").copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        val built = File("../core/build/generated/storyAssets")
        val repo = Repository(context, { name -> if (name.startsWith("stories/")) File(built, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
        var now = 20_000 * day + 15 * 3_600_000L
        repo.setKanaKnown(setup.kana)
        setup.level?.let { repo.setReadLevel(it, now) }
        // Each leak, with the step it was first seen at.
        val problems = LinkedHashMap<String, String>()

        fun check(step: String) {
            val path = repo.storyPath()
            val passed = path.flatMap { it.chapters }.filter { it.read || it.atLevel }.mapTo(HashSet()) { it.chapter.story.id }
            val waiting = path.filter { e ->
                e.series.kind == StoryKind.LIBRARY && e.series.setInFoundation && e.series.from?.let { it !in passed } == true && e.chapters.none { it.read }
            }.mapTo(HashSet()) { it.series.id }
            fun flag(id: String?, where: String) {
                if (id != null && id in waiting) problems.putIfAbsent("${setup.name}: $id, before ${path.single { it.series.id == id }.series.from} is read, $where", step)
            }
            // The Read tab lists a library story as open when it isn't waiting on its scene and has a chapter to read.
            val scenes = sceneWaits(path)
            path.filter { e: SeriesEntry -> e.series.id !in scenes && e.chapters.any { it.ready } }.forEach { flag(it.series.id, "is open on Read") }
            val d = repo.dashboard(now)
            (d.next as? NextUp.Read)?.let { r ->
                flag(r.chapter.item.series.id, "is Home's card")
                flag(r.orRead?.item?.series?.id, "is on Home's \"or\" line")
            }
            flag(homeBranch(repo, d)?.series?.id, "is Home's \"or New story\"")
            flag(repo.suggestedChapter(now)?.series?.id, "is the chapter Home suggests")
        }

        check("day 1")
        for (n in 1..3) {
            repeat(3) { k ->
                val d = repo.dashboard(now)
                val entry = (d.next as? NextUp.Read)?.chapter?.item ?: repo.suggestedChapter(now) ?: return problems.map { (leak, step) -> "$leak (first at $step)" }
                repo.finishChapter(repo.story(repo.store.pathRows().getValue(entry.chapter.story.id).id)!!, now, emptySet(), emptySet())
                now += 60_000
                check("day $n, chapter ${k + 1}")
            }
            now += day
        }
        return problems.map { (leak, step) -> "$leak (first at $step)" }
    }
}
