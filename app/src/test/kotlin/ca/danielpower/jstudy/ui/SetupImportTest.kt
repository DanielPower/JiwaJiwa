package ca.danielpower.jstudy.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.ImportPlan
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.data.RenshuuClient
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The two ways a learner brings progress in after setup (#1666): Settings' Import from Renshuu and
 * Restore. Setup itself offers neither. Each is driven by its own buttons over the real view model,
 * with Renshuu and the file picker answered by the test.
 */
@RunWith(RobolectricTestRunner::class)
class SetupImportTest {
    @get:Rule val compose = composeRuleWithActivity()

    private lateinit var fixture: RepositoryFixture
    private lateinit var vm: AppViewModel
    private val viewModels = ViewModelStore()
    private var composed: Screen? = null
    private val repo get() = fixture.repo
    private val store get() = fixture.store
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L

    /** The file the picker hands back, or null for a picker closed without one. */
    private var picked: Uri? = null
    private var pickers = 0

    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                pickers++
                val file = picked
                if (file == null) dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
                else dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(file))
            }
        }
    }

    /** The app after setup, on Settings. */
    @Before
    fun setUpAndOpenSettings() {
        fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        }
        vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
        vm.clock = { now }
        compose.setContent {
            val context = unmergedStrings()
            // A view of its own, so a dialog's window gets the same context.
            AndroidView(modifier = Modifier.fillMaxSize(), factory = {
                ComposeView(context).apply {
                    setContent {
                        WithDefaultFonts {
                            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                                JStudyTheme(ThemeMode.LIGHT) {
                                    val screen by vm.screen.collectOnMain()
                                    App(vm, screen)
                                    SideEffect { composed = screen }
                                }
                            }
                        }
                    }
                }
            })
        }
        await<Screen.Setup>()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        await<Screen.Home>()
        openSettings()
    }

    /**
     * The context, with an empty string where a library's isn't found: the key's text field and the
     * restore dialog ask for Material's, and unit tests don't merge resources.
     */
    @Composable
    private fun unmergedStrings(): Context {
        val context = LocalContext.current
        return remember(context) {
            @Suppress("DEPRECATION")
            val strings = object : Resources(context.assets, context.resources.displayMetrics, context.resources.configuration) {
                override fun getText(id: Int): CharSequence = try {
                    super.getText(id)
                } catch (e: NotFoundException) {
                    ""
                }
            }
            object : ContextWrapper(context) {
                override fun getResources(): Resources = strings
            }
        }
    }

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private inline fun <reified T : Screen> await(crossinline also: (T) -> Boolean = { true }): T {
        compose.waitUntil(5_000) { vm.screen.value.let { s -> (s as? T)?.let(also) == true && composed === s } }
        compose.waitForIdle()
        return vm.screen.value as T
    }

    private fun openSettings() {
        vm.openSettings()
        await<Screen.Settings>()
    }

    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        // A dialog's buttons and some screens' don't scroll.
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun assertShows(text: String) {
        assertTrue("\"$text\" isn't on screen", compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    // ------------------------------------------------------------------ Renshuu

    /** Renshuu's reply to each request: the status and the body. */
    private class Reply(url: URL, private val code: Int, private val body: String, private val hold: CountDownLatch?, private val closed: CountDownLatch) :
        HttpURLConnection(url) {
        override fun getResponseCode(): Int {
            hold?.await(5, TimeUnit.SECONDS)
            return code
        }
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun connect() {}
        override fun disconnect() = closed.countDown()
        override fun usingProxy() = false
    }

    private val requested = mutableListOf<String>()
    /** Counted down once a reply since the last [renshuuAnswers] has been read. */
    private var closed = CountDownLatch(1)

    private fun renshuuAnswers(vararg pages: String, code: Int = 200, hold: CountDownLatch? = null) {
        requested.clear()
        val read = CountDownLatch(1).also { closed = it }
        vm.renshuu = { key ->
            RenshuuClient(key) { url ->
                requested += url.toString()
                Reply(url, code, pages.getOrElse(requested.lastIndex) { "{}" }, hold, read)
            }
        }
    }

    /** A page of [total]; each term is a word's id and its mastery. */
    private fun page(vararg terms: Pair<Long, Int>, total: Int = 1) = terms.joinToString(",", """{"contents":{"total_pg":$total,"terms":[""", "]}}") {
        """{"edict_ent":"${it.first}","user_data":{"mastery_avg_perc":${it.second}}}"""
    }

    /** From Settings to Renshuu's reply to a key. */
    private fun checkMyWords() {
        tap("Import from Renshuu")
        await<Screen.RenshuuImport>()
        compose.onNode(hasSetTextAction()).performTextInput(" key ")
        tap("Check my words")
    }

    private fun preview(): ImportPlan = (await<Screen.RenshuuImport> { it.step is ImportStep.Preview }.step as ImportStep.Preview).plan

    private fun recognition(word: Long) = store.cards("word_id = $word AND direction = ${Direction.RECOGNITION.value}", emptyArray(), "id").single()

    private fun mastery(vararg words: Long) = repo.masteries(words.toList())

    @Test
    fun `a Renshuu import marks the words known, uses none of today's new words, and goes back to Settings`() {
        // Two pages, with a word jstudy hasn't got.
        renshuuAnswers(page(101L to 80, 102L to 20, total = 2), page(999L to 50, total = 2))
        checkMyWords()
        val plan = preview()
        assertEquals(ImportPlan(mapOf(101L to 80, 102L to 20), renshuuWords = 3, notInJstudy = 1, newWords = 2, raised = 0, unchanged = 0, suspended = 0), plan)
        assertEquals(listOf("pg=1", "pg=2"), requested.map { it.substringAfter('?') })
        // Nothing's written until it's asked for.
        assertEquals(0, store.count("SELECT COUNT(*) FROM card"))

        tap("Import 2 words")
        await<Screen.RenshuuImport> { it.step == ImportStep.Done(2) }
        assertShows("Imported 2 words.")
        assertEquals(mapOf(101L to 80, 102L to 20), mastery(101, 102))
        assertEquals(StartSource.IMPORT, recognition(101).startSource)
        assertEquals(StartSource.IMPORT, recognition(102).startSource)
        // English → Japanese unlocks only for the one past 40.
        assertEquals(1, store.count("SELECT COUNT(*) FROM card WHERE direction = ${Direction.PRODUCTION.value}"))
        // An importer's first day isn't stopped by what they brought with them.
        assertEquals(0, repo.pace(now).newToday)

        tap("Done")
        await<Screen.Settings>()
        vm.goHome()
        await<Screen.Home>()
        assertEquals(0, repo.pace(now).newToday)
    }

    @Test
    fun `a Renshuu import over words already here only raises them, and a second one has nothing to import`() {
        // 猫 犬 見る from a story yesterday, 本 水 山 from one today.
        repo.finishChapter(fixture.saved("alpha/one"), now - 86_400_000L, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("alpha/two"), now, emptySet(), emptySet())
        repo.importMastery(mapOf(102L to 70), now)
        store.writableDatabase.execSQL("UPDATE card SET suspended = 1 WHERE word_id = 103")
        assertEquals(3, repo.pace(now).newToday)
        val terms = page(101L to 60, 102L to 30, 103L to 90, 104L to 50, 107L to 20)

        renshuuAnswers(terms)
        checkMyWords()
        assertEquals(
            ImportPlan(mapOf(101L to 60, 104L to 50, 107L to 20), renshuuWords = 5, notInJstudy = 0, newWords = 1, raised = 2, unchanged = 1, suspended = 1),
            preview(),
        )
        tap("Import 3 words")
        await<Screen.RenshuuImport> { it.step == ImportStep.Done(3) }
        assertEquals(mapOf(101L to 60, 102L to 70, 104L to 50, 107L to 20), mastery(101, 102, 104, 107))
        assertTrue(store.wordStatuses().getValue(103).suspended)
        // Yesterday's stays the story's. Today's is one you turned out to know, so it's no longer one of today's new words.
        assertEquals(StartSource.STORY, recognition(101).startSource)
        assertEquals(StartSource.IMPORT, recognition(104).startSource)
        assertEquals(2, repo.pace(now).newToday)
        tap("Done")
        await<Screen.Settings>()

        val rows = fixture.dump()
        renshuuAnswers(terms)
        checkMyWords()
        assertTrue(preview().updates.isEmpty())
        assertShows("There's nothing to import.")
        tap("Close")
        await<Screen.Settings>()
        assertEquals(rows, fixture.dump())
    }

    @Test
    fun `an empty Renshuu account has nothing to import, and a failed request goes back to the key with why`() {
        val rows = fixture.dump()
        renshuuAnswers(page())
        checkMyWords()
        assertEquals(0, preview().renshuuWords)
        assertShows("There's nothing to import.")
        tap("Close")
        await<Screen.Settings>()
        tap("Import from Renshuu")
        await<Screen.RenshuuImport>()

        fun refused(why: String) {
            vm.fetchRenshuu("key")
            await<Screen.RenshuuImport> { it.step == ImportStep.EnterKey(why) }
            assertShows(why)
        }
        renshuuAnswers(code = 401)
        refused("Renshuu didn't accept that API key.")
        renshuuAnswers(code = 429)
        refused("Renshuu is limiting requests right now. Try again later.")
        renshuuAnswers(code = 500)
        refused("Renshuu returned an error (500). Try again later.")
        renshuuAnswers("<html>")
        refused("Renshuu sent a reply Jiwa Jiwa couldn't read.")
        vm.renshuu = { key -> RenshuuClient(key) { throw IOException("offline") } }
        refused("Couldn't reach Renshuu. Check your connection and try again.")
        assertEquals(rows, fixture.dump())
    }

    @Test
    fun `leaving a Renshuu import, at the preview or mid-download, goes back to Settings and writes nothing`() {
        val rows = fixture.dump()
        renshuuAnswers(page(101L to 80))
        checkMyWords()
        preview()
        tap("Cancel")
        await<Screen.Settings>()
        assertEquals(rows, fixture.dump())

        val hold = CountDownLatch(1)
        renshuuAnswers(page(101L to 80, total = 2), hold = hold)
        checkMyWords()
        compose.waitUntil(5_000) { requested.isNotEmpty() }
        compose.onNodeWithContentDescription("Back").performClick()
        await<Screen.Settings>()
        // The reply comes after: the second page is never asked for, and Settings stays.
        hold.countDown()
        assertTrue(closed.await(5, TimeUnit.SECONDS))
        // A moment for a cancelled download to be wrong in, if it's going to be.
        Thread.sleep(50)
        compose.waitForIdle()
        assertTrue(vm.screen.value is Screen.Settings)
        assertEquals(1, requested.size)
        assertEquals(rows, fixture.dump())
    }

    // ------------------------------------------------------------------ Restore

    private fun file(bytes: ByteArray): Uri =
        Uri.fromFile(File.createTempFile("backup", ".jstudy").apply { deleteOnExit(); writeBytes(bytes) })

    private fun restore() {
        tap("Restore")
        tap("Choose file")
    }

    @Test
    fun `restoring replaces the progress here with the file's, says so on Settings, and Home shows it`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val saved = java.io.ByteArrayOutputStream().also { repo.exportBackup(it, now) }.toByteArray()
        val rows = fixture.dump()
        // Something else done since, which the file doesn't have.
        repo.importMastery(mapOf(104L to 80), now)

        picked = file(saved)
        restore()
        val settings = await<Screen.Settings> { it.backupMessage != null }
        assertEquals("Backup restored." to false, settings.backupMessage to settings.backupFailed)
        compose.onNodeWithText("Backup restored.").performScrollTo().assertIsDisplayed()
        assertEquals(rows, fixture.dump())
        vm.goHome()
        await<Screen.Home>()
        assertTrue(fixture.entry("alpha/one").read)
        assertTrue(mastery(104).isEmpty())
    }

    @Test
    fun `an empty file, another kind of file or one that won't open is refused on Settings, and progress stays`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val rows = fixture.dump()
        fun refused(uri: Uri, why: String) {
            // A fresh Settings, so the last message isn't taken for this one.
            openSettings()
            picked = uri
            restore()
            val settings = await<Screen.Settings> { it.backupMessage != null }
            assertTrue(settings.backupMessage, settings.backupFailed && settings.backupMessage!!.startsWith(why))
            compose.onNodeWithText(settings.backupMessage!!).performScrollTo().assertIsDisplayed()
            assertEquals(rows, fixture.dump())
        }
        refused(file(ByteArray(0)), "That file isn't a Jiwa Jiwa backup.")
        refused(file("word,reading\n猫,ねこ\n".toByteArray()), "That file isn't a Jiwa Jiwa backup.")
        refused(Uri.fromFile(File(fixture.context.cacheDir, "gone.jstudy")), "Couldn't restore the backup: ")
    }

    @Test
    fun `cancelling a restore, at the question or in the file picker, changes nothing`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val rows = fixture.dump()
        openSettings()
        val before = vm.screen.value

        tap("Restore")
        tap("Cancel")
        assertEquals(0, pickers)
        compose.onNodeWithText("Restore a backup?").assertDoesNotExist()

        picked = null
        restore()
        assertEquals(1, pickers)
        assertEquals(before, vm.screen.value)
        assertEquals(rows, fixture.dump())
    }
}
