package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.ui.branchCard
import ca.danielpower.jstudy.ui.homeBranch
import ca.danielpower.jstudy.ui.openLibrary
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bundled stories for an N5 learner past the foundation who reads 3 chapters a day where Home points (#937):
 * every day Home's card can carry the "or" line and a library story is open, the line names one, and
 * `branch_mention` only ever holds stories Home named. Before, the day one was named recorded every open one
 * as named, and the line went quiet for good once nothing new opened. Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryMentionBundledTest {
    private val day = 86_400_000L
    private var now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `past the foundation, Home names a library story every day it can, and records only those it named`() {
        BundledAssets.assume()
        val built = File("../core/build/generated/storyAssets")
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
        repo.setReadLevel(5, now)
        // The line is under a reading card; this learner's daily reviews would pass one and a half times the nudge and stop the day (#1611).
        repo.saveSettings(repo.settings().copy(reviewNudge = 0))
        // Each day's reviews first, as the line waits for them (#937).
        fun review() = repeat(2_000) {
            val card = repo.session(now).next(now) ?: return
            repo.answer(card, correct = true, now = now)
            now += 5_000
        }

        fun read() {
            val d = repo.dashboard(now)
            val entry = (d.next as? NextUp.Read)?.chapter?.item ?: repo.suggestedChapter(now) ?: return
            repo.finishChapter(repo.story(repo.store.pathRows().getValue(entry.chapter.story.id).id)!!, now, emptySet(), emptySet())
            now += 60_000
        }

        // Up to the foundation's end, three chapters a day.
        var guard = 0
        while (!pastFoundation(repo.storyPath()) && guard++ < 300) {
            read()
            if (guard % 3 == 0) now += day
        }
        assertTrue("past the foundation", pastFoundation(repo.storyPath()))

        val named = mutableSetOf<String>()
        val daily = mutableListOf<String?>()
        var openCount = 0
        val log = mutableListOf<String>()
        val problems = mutableListOf<String>()
        for (n in 1..14) {
            now += day
            review()
            val d = repo.dashboard(now)
            val shown = homeBranch(repo, d)?.series?.id
            val card = branchCard(d)
            val open = openLibrary(repo.storyPath(), repo.likedGenres(), repo.readerPlace()).map { it.series.id }.filter { it != card?.series?.id }
            shown?.let { named += it }
            daily += shown
            if (n == 1) openCount = open.size
            log += "day $n: card ${card?.chapter?.story?.id ?: d.next::class.simpleName}, or ${shown ?: "-"}, ${open.size} open"
            if (card == null) problems += "day $n: with the reviews done, Home's card can't carry the line"
            if (card != null && open.isNotEmpty() && shown == null) problems += "day $n names no library story"
            // Home again after each chapter: the same story, for the rest of the day.
            repeat(3) {
                read()
                val again = homeBranch(repo, repo.dashboard(now))?.series?.id
                if (again != null && shown != null && again != shown) problems += "day $n changed its pick to $again"
                again?.let { named += it }
            }
            val record = BranchMention.Record.parse(repo.store.getValue("branch_mention"))
            val unshown = record?.covered.orEmpty() - named
            if (unshown.isNotEmpty()) problems += "day $n: branch_mention holds ${unshown.size} stories Home never named"
        }
        // A different story each day until every open one has had its day.
        val first = daily.take(minOf(openCount, daily.size)).filterNotNull()
        if (first.toSet().size != first.size) problems += "a story came round again before every open one had a day: $first"
        println(log.joinToString("\n"))
        assertEquals((log + problems).joinToString("\n"), emptyList<String>(), problems)
    }
}
