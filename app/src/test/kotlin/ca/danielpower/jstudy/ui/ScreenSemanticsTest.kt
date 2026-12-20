package ca.danielpower.jstudy.ui

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Feedback
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.data.Summary
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * A smoke test of what TalkBack is given on each main screen (#739): every tappable thing has a
 * name, a story word is one stop, and choices say which is picked. It drives the real view model
 * over [RepositoryFixture]'s stories and checks properties, not whole trees, so a screen's layout
 * can change freely. Screen-specific behaviour has its own tests (ReviewSemanticsTest, WordSpeechTest).
 */
@RunWith(RobolectricTestRunner::class)
class ScreenSemanticsTest {
    @get:Rule val compose = composeRuleWithActivity()

    private lateinit var fixture: RepositoryFixture
    private lateinit var vm: AppViewModel
    // Cleared after each case, so the view model's jobs end with it.
    private val viewModels = ViewModelStore()
    // The screen last composed. The view model sets its screen on an IO thread, so the UI can lag it by a frame.
    private var composed: Screen? = null

    /** The app as it runs on a fresh install, on its first setup page; [extras] and [shelf] as for [RepositoryFixture]. */
    private fun launch(
        extras: Boolean = false,
        shelf: Boolean = false,
        fontScale: Float = 1f,
        setContent: (@Composable () -> Unit) -> Unit = compose::setContent,
        alphaNote: String? = null,
        alphaLines: Int = 1,
    ) {
        fixture = RepositoryFixture(extras, shelf = shelf, alphaNote = alphaNote, alphaLines = alphaLines)
        // The view model takes the app's repository from Repository.get: hand it the fixture's.
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        }
        vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
        setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    JStudyTheme(ThemeMode.LIGHT) {
                        val screen by vm.screen.collectOnMain()
                        App(vm, screen)
                        SideEffect { composed = screen }
                    }
                }
            }
        }
        await<Screen.Setup>()
    }

    /** The app as it runs, after setup with [kana] read already and the stories [vertical] or not. */
    private fun start(
        kana: KanaKnown = KanaKnown.BOTH,
        vertical: Boolean = false,
        readLevel: Int = ReadLevel.NONE,
        extras: Boolean = false,
        shelf: Boolean = false,
        fontScale: Float = 1f,
        setContent: (@Composable () -> Unit) -> Unit = compose::setContent,
        alphaNote: String? = null,
        alphaLines: Int = 1,
    ) {
        launch(extras, shelf, fontScale, setContent, alphaNote, alphaLines)
        vm.editSetup { it.copy(kana = kana, readLevel = readLevel, vertical = vertical) }
        vm.finishSetup()
        await<Screen.Home>()
    }

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private inline fun <reified T : Screen> await(crossinline also: (T) -> Boolean = { true }): T {
        try {
            // Until it's on screen too: waitForIdle alone can return before the new screen's frame is even
            // queued, leaving the last screen's nodes to check (as Home's for the Read tab's list).
            compose.waitUntil(5_000) { vm.screen.value.let { s -> (s as? T)?.let(also) == true && composed === s } }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Waited for a ${T::class.simpleName}, still on ${vm.screen.value}", e)
        }
        compose.waitForIdle()
        return vm.screen.value as T
    }

    // ------------------------------------------------------------------ what's checked

    private fun nodes(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher("any node") { true }).fetchSemanticsNodes(atLeastOneRootRequired = false)

    private fun SemanticsNode.said(): String = listOfNotNull(
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
        config.getOrNull(SemanticsProperties.Text)?.joinToString(" "),
        config.getOrNull(SemanticsProperties.EditableText)?.text,
    ).joinToString(" ").trim()

    private fun SemanticsNode.tappable() = SemanticsActions.OnClick in config &&
        SemanticsProperties.InvisibleToUser !in config

    /** Every tappable node has something to say: TalkBack reads a nameless one as "Unlabelled" (#678, #681). */
    private fun assertNoUnlabelledTaps(screen: String) {
        // A screen that drew nothing would pass otherwise.
        assertTrue("$screen: nothing tappable", nodes().any { it.tappable() })
        val unnamed = nodes().filter { it.tappable() && it.said().isEmpty() }
        assertTrue(
            "$screen: ${unnamed.size} tappable node(s) with no name: " +
                unnamed.take(5).joinToString { "${it.config.getOrNull(SemanticsProperties.Role) ?: "no role"} at ${it.boundsInRoot}" },
            unnamed.isEmpty(),
        )
    }

    /** Each story word is one stop, said by its reading, with nothing else saying it again (#674). */
    private fun assertOneStopPerWord(screen: String) {
        val all = nodes()
        val words = all.filter { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP }
        assertTrue("$screen: no story words to look up", words.isNotEmpty())
        // Alpha 1 is 猫犬見る。, a word apiece.
        for (reading in listOf("ねこ", "いぬ", "みる")) {
            val saying = all.filter { reading in it.said() }
            assertEquals("$screen: stops saying $reading: ${saying.map { it.said() }}", 1, saying.size)
            assertTrue("$screen: $reading isn't the word's own stop", saying.single() in words)
        }
        for (kanji in listOf("猫", "犬")) {
            assertTrue("$screen: $kanji is a stop of its own beside its reading", all.none { it.said() == kanji })
        }
    }

    private fun selected(node: SemanticsNode): Boolean? = node.config.getOrNull(SemanticsProperties.Selected)

    /** The bottom tabs say which is open (#680). */
    private fun assertTabSelected(open: String) {
        val tabs = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
        assertEquals("tabs", 4, tabs.size)
        for (tab in tabs) {
            val name = tab.said()
            assertEquals("$name tab's selected state", open in name, selected(tab))
        }
    }

    // ------------------------------------------------------------------ screens

    // The app hides the bar while the keyboard's up, and under Robolectric it counts as up, so the bar is drawn alone.
    @Ignore("#680: the bottom tabs don't say which is selected")
    @Test
    fun `the bottom tabs say which is open`() {
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { WashiNavBar(Tab.STORIES, mapOf(Tab.REVIEW to TabBadge(5))) {} } } }
        assertNoUnlabelledTaps("Tabs")
        assertTabSelected("Read")
    }

    @Test
    fun `Home names everything tappable`() {
        start()
        assertNoUnlabelledTaps("Home")
    }

    @Test
    fun `each setup page names everything tappable, and its choices have a selected state`() {
        // The shelf's library stories open at N5, so setup asks what you like to read.
        launchToGenres()
        // At N4, so setup asks the reading direction too (#2194).
        vm.editSetup { it.copy(readLevel = 4) }
        await<Screen.Setup> { SetupPage.DIRECTION in it.pages && SetupPage.GENRES in it.pages }
        val pages = (vm.screen.value as Screen.Setup).pages
        for (page in pages) {
            vm.editSetup { it.copy(page = page) }
            await<Screen.Setup> { it.page == page }
            assertNoUnlabelledTaps("Setup, $page")
            // The step and its total are one text, so TalkBack says them once (#841).
            val said = nodes().map { it.said() }.filter { it.startsWith("Step ") }
            val want = if (page == SetupPage.KANA) emptyList() else listOf("Step ${pages.indexOf(page) + 1} of ${pages.size}")
            assertEquals("Setup, $page: step", want, said)
            val choices = nodes().filter { SemanticsProperties.Selected in it.config }
            if (page in listOf(SetupPage.KANA, SetupPage.LEVEL, SetupPage.DIRECTION)) {
                assertTrue("Setup, $page: no choices with a selected state", choices.size >= 2)
                assertEquals("Setup, $page: picked", 1, choices.count { selected(it) == true })
            }
            if (page == SetupPage.GENRES) {
                // Checkboxes, each said with its genre and whether it's ticked: none to begin with (#656).
                val boxes = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox }
                assertEquals("Setup, genres", listOf("Food", "Mystery"), boxes.map { it.said().substringBefore(" ") })
                assertEquals("Setup, genres: ticked", listOf(ToggleableState.Off, ToggleableState.Off), boxes.map { it.config.getOrNull(SemanticsProperties.ToggleableState) })
                // Optional, and the last page since the reminder moved to its foot (#1862): Start isn't held.
                compose.onNodeWithText("Start").assertIsEnabled()
            }
        }
        assertEquals(SetupPage.entries, pages)
    }

    @Test
    fun `each setup page's title takes focus, so Next doesn't keep it on to Start`() {
        launch()
        // At N4, so setup asks the reading direction too (#2194).
        vm.editSetup { it.copy(kana = KanaKnown.BOTH, readLevel = 4) }
        compose.onNodeWithText("Welcome").assertIsFocused()
        val titles = mapOf(SetupPage.LEVEL to "Your level", SetupPage.DIRECTION to "Reading direction")
        for ((page, title) in titles) {
            vm.setupNext()
            await<Screen.Setup> { it.page == page }
            compose.onNodeWithText(title).assertIsFocused()
        }
    }

    @Test
    fun `setup's level page describes every level, and a picked level says its description once`() {
        launch()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH, readLevel = 4, page = SetupPage.LEVEL) }
        await<Screen.Setup> { it.page == SetupPage.LEVEL }
        val text = nodes().map { it.said() }
        for (level in 5 downTo 0) {
            assertTrue("level $level has a description on the page", text.any { LEVEL_BLURBS.getValue(level) in it })
            assertTrue("level $level has a name", text.any { LEVEL_NAMES.getValue(level) in it })
        }
        val chip = nodes().single { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton && it.said() == "N4" }
        val said = chip.config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals("Selected. Elementary. ${LEVEL_BLURBS.getValue(4)}", said)
        vm.editSetup { it.copy(readLevel = ReadLevel.NONE) }
        await<Screen.Setup> { it.readLevel == ReadLevel.NONE }
        val none = nodes().single { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton && it.said() == "None" }
        assertEquals("Selected. Just starting. ${LEVEL_BLURBS.getValue(ReadLevel.NONE)}", none.config.getOrNull(SemanticsProperties.StateDescription))
        vm.editSetup { it.copy(readLevel = 4) }
        await<Screen.Setup> { it.readLevel == 4 }
        // The others keep the plain "not selected", with no description to repeat.
        val others = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton && it.said() in listOf("N5", "N3", "N2", "N1", "None") }
        assertTrue(others.all { it.config.getOrNull(SemanticsProperties.StateDescription) == null })
    }

    @Test
    fun `picking a level shows what it does, at large text too`() {
        launch(fontScale = 2f)
        vm.editSetup { it.copy(kana = KanaKnown.BOTH, page = SetupPage.LEVEL) }
        await<Screen.Setup> { it.page == SetupPage.LEVEL }
        // The chips come before the descriptions, so the choice isn't at the foot of the page.
        val chip = compose.onNode(hasText("N5") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        assertTrue(chip.fetchSemanticsNode().positionInRoot.y < compose.onNodeWithText(LEVEL_BLURBS.getValue(5)).fetchSemanticsNode().positionInRoot.y)
        chip.performScrollTo().performClick()
        await<Screen.Setup> { it.readLevel == 5 }
        compose.onNodeWithText("They come back for review now and then", substring = true).assertIsDisplayed()
    }

    @Test
    fun `what a kana answer does is right under the answers, at large text too`() {
        launch(fontScale = 2f)
        vm.editSetup { it.copy(kana = KanaKnown.NONE, page = SetupPage.KANA) }
        await<Screen.Setup> { it.page == SetupPage.KANA }
        fun top(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().positionInRoot.y
        val plan = top(KanaKnown.NONE.plan!!.line)
        assertTrue(top("Neither") < plan)
        // Above the page's explanation, which fills a screen at this size (#1575).
        assertTrue(plan < top("Japanese is written with two sets"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `on a short phone the kana question and its plan come before the explanation`() {
        launch()
        vm.editSetup { it.copy(kana = KanaKnown.NONE, page = SetupPage.KANA) }
        await<Screen.Setup> { it.page == SetupPage.KANA }
        fun top(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().positionInRoot.y
        val plan = top(KanaKnown.NONE.plan!!.line)
        assertTrue(top("Neither") < plan)
        // Under the explanation, the answers and the plan they bring were below the fold.
        assertTrue(plan < top("Japanese is written with two sets"))
        compose.onNodeWithText(KanaKnown.NONE.plan!!.line, substring = true).assertIsDisplayed()
    }

    @Test
    fun `Start takes a learner new to kana straight into Warm-up 1, and closing it is Home`() {
        launch(extras = true)
        vm.editSetup { it.copy(kana = KanaKnown.NONE) }
        compose.onNodeWithText("Start").assertIsEnabled()
        // The reminder is on the one page, not a page of its own (#1862).
        compose.onNodeWithText("Daily reminder").assertExists()
        vm.finishSetup()
        // The vowels' lesson, as Home's Start here card would have opened.
        val kana = await<Screen.Kana>()
        assertTrue("opened on ${kana.step}", kana.step is KanaStep.Lesson)
        vm.closeKana()
        await<Screen.Home>()
    }

    @Test
    fun `a learner who reads both kana lands on Home after setup`() {
        launch(extras = true)
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        await<Screen.Home>()
    }

    /** Setup with both kana and N5 picked, once it has worked out that N5 opens the shelf's library stories. */
    private fun launchToGenres() {
        launch(shelf = true)
        await<Screen.Setup> { 5 in it.libraryLevels }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH, readLevel = 5) }
        await<Screen.Setup> { SetupPage.GENRES in it.pages }
    }

    @Test
    fun `a pick made in setup is ticked at the library's door, which doesn't ask again`() {
        launchToGenres()
        vm.editSetup { it.copy(page = SetupPage.GENRES) }
        await<Screen.Setup> { it.page == SetupPage.GENRES }
        compose.onNodeWithText("Mystery").performClick()
        await<Screen.Setup> { it.liked == listOf("mystery") }
        // The last page, so it starts; the reminder is at its foot.
        compose.onNodeWithText("Start").assertIsEnabled()
        compose.onNodeWithText("Daily reminder").assertExists()
        vm.finishSetup()
        await<Screen.Home>()
        assertEquals(setOf("mystery"), fixture.repo.likedGenres())
        vm.openStories()
        // The sheet ticks what's liked (GenreSheetTest); the Library's link names it.
        await<Screen.Stories> { it.liked == setOf("mystery") && !it.askGenres }
    }

    @Test
    fun `skipping in setup counts as asked, as Anything is fine does`() {
        launchToGenres()
        vm.finishSetup()
        await<Screen.Home>()
        assertTrue(fixture.repo.genresAsked())
        assertEquals(emptySet<String>(), fixture.repo.likedGenres())
        // The door doesn't ask again, but its link to pick stays under Library.
        vm.openStories()
        await<Screen.Stories> { !it.askGenres }
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("label:Library")
        compose.waitForIdle()
        assertTrue("no link to pick", nodes().any { it.said() == "Pick what you like" && it.tappable() })
    }

    @Ignore("#682: each reading direction's name comes after its sample, read a character at a time")
    @Test
    fun `setup's reading directions are read by name first`() {
        launch()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH, page = SetupPage.DIRECTION) }
        await<Screen.Setup> { it.page == SetupPage.DIRECTION }
        val names = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }.map { it.said() }
        assertEquals("directions: $names", 2, names.size)
        assertTrue("directions: $names", names[0].startsWith("Horizontal") && names[1].startsWith("Vertical"))
    }

    @Ignore("#680: 30 days and All don't say which is on")
    @Test
    fun `Home's chart says which range is on`() {
        start()
        for (range in listOf("30 days", "All")) {
            val node = compose.onNodeWithText(range).fetchSemanticsNode()
            assertTrue("$range has no selected state", selected(node) != null)
        }
    }

    @Test
    fun `Read names everything tappable`() {
        start()
        vm.openStories()
        await<Screen.Stories>()
        assertNoUnlabelledTaps("Read")
    }

    /** Past the foundation, with the fixture's eight library stories open: Alpha and Beta all read. */
    private fun startPastFoundation() {
        start(shelf = true)
        for (id in listOf("alpha/one", "alpha/two", "beta/one", "beta/two", "beta/three")) {
            fixture.repo.finishChapter(fixture.saved(id), System.currentTimeMillis(), emptySet(), emptySet())
        }
    }

    @Test
    fun `Read's library names everything tappable, its label a heading and its chips saying which is on`() {
        startPastFoundation()
        vm.likeGenres(listOf("food"))
        vm.openStories()
        await<Screen.Stories> { !it.picking && it.liked == setOf("food") }
        // Below the path, so scrolled to: the list composes only what's on screen.
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("label:Library")
        compose.waitForIdle()
        assertNoUnlabelledTaps("Read, library")
        assertTrue("Library is a heading", nodes().any { SemanticsProperties.Heading in it.config && it.said() == "LIBRARY" })
        val chips = listOf("For you", "Food", "Mystery", "All").map { name -> nodes().single { it.said() == name && selected(it) != null } }
        assertEquals(listOf(true, false, false, false), chips.map { selected(it) })
    }

    private fun openAlphaOne() {
        vm.openStory(fixture.saved("alpha/one").id)
        await<Screen.StoryReader>()
    }

    @Test
    fun `the reader names everything tappable, a word a stop`() {
        start()
        openAlphaOne()
        assertNoUnlabelledTaps("Reader")
        assertOneStopPerWord("Reader")
    }

    private fun openWarmUp(id: String) {
        vm.openStory(fixture.saved(id).id)
        await<Screen.StoryReader> { it.reading.story.pathId == id }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `warm-up 1 opens its first word on its own with the prompt, until you tap a word yourself`() {
        start(extras = true)
        openWarmUp("warm/one")
        // Its one word, 猫, open in the pane, the prompt under it, and nothing else tappable left unnamed.
        compose.waitUntil(5_000) { shows(TAP_INTRO) }
        assertTrue("the pane shows the word", shows("cat"))
        assertNoUnlabelledTaps("Warm-up 1, its word opened")
        // Said politely, never moving TalkBack's focus off the story (#675).
        assertTrue("no node takes focus", nodes().none { it.config.getOrNull(SemanticsProperties.Focused) == true })

        compose.onAllNodes(SemanticsMatcher("ねこ to look up") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && "ねこ" in it.said()
        }).onFirst().performClick()
        compose.waitUntil(5_000) { !shows(TAP_INTRO) }
        compose.waitUntil(5_000) { !fixture.repo.showsTapIntro(fixture.saved("warm/one")) }

        // Back again, it waits for a tap.
        vm.storyBackPressed()
        await<Screen> { it !is Screen.StoryReader }
        openWarmUp("warm/one")
        assertTrue("no prompt", !shows(TAP_INTRO))
        assertTrue("no word open", !shows("cat"))
    }

    /** Turns to the finish stamp, as a reader does, and waits for the end page. */
    private fun finishFromTheText() {
        // By the link, as a swipe at the middle of this short test window can land on the pane.
        compose.onNodeWithText("Finish", substring = true).performClick()
        compose.waitForIdle()
        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
    }

    @Test
    fun `a finish page stays as it was when the app is rebuilt, with no word in its pane (#1701)`() {
        val restoration = StateRestorationTester(compose)
        start(extras = true, setContent = restoration::setContent)
        // Warm-up 1, whose first word opens on its own, and a story's chapter.
        for (id in listOf("warm/one", "alpha/one")) {
            openWarmUp(id)
            finishFromTheText()
            compose.onNodeWithTag(READER_PANE, useUnmergedTree = true).assertExists()
            assertTrue("$id: a word in the finish page's pane", !shows(TAP_INTRO) && !shows("Full entry"))
            // A new theme or text size rebuilds the activity, keeping the view model.
            restoration.emulateSavedInstanceStateRestore()
            compose.waitForIdle()
            assertTrue("$id: a word in the pane after a rebuild", !shows(TAP_INTRO) && !shows("Full entry"))
            vm.storyBackPressed()
            await<Screen> { it !is Screen.StoryReader }
        }
    }

    @Test
    fun `a word pane that's open stays open when the app is rebuilt, and a closed one stays closed`() {
        val restoration = StateRestorationTester(compose)
        start(extras = true, setContent = restoration::setContent)
        openWarmUp("warm/one")
        compose.waitUntil(5_000) { shows(TAP_INTRO) }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertTrue("still open", shows(TAP_INTRO))
        // Tapped shut: tapping a word closes the intro, and a second tap the pane.
        val word = SemanticsMatcher("ねこ to look up") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && "ねこ" in it.said()
        }
        compose.onAllNodes(word).onFirst().performClick()
        compose.waitForIdle()
        assertTrue("closed", !shows("Full entry"))
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertTrue("still closed", !shows("Full entry") && !shows(TAP_INTRO))
    }

    @Test
    fun `an open note, the reader's settings or the speed stay open when the app is rebuilt (#1774)`() {
        val restoration = StateRestorationTester(compose)
        start(setContent = restoration::setContent, alphaNote = "Cats come first.")
        openAlphaOne()
        fun tap(label: String) = compose.onNode(SemanticsMatcher(label) { label in it.said() }).performClick()
        fun rebuilt() {
            // A new text size rebuilds the activity, keeping the view model.
            restoration.emulateSavedInstanceStateRestore()
            compose.waitForIdle()
        }
        tap("Note")
        compose.waitForIdle()
        assertTrue("the note opens", shows("Cats come first."))
        rebuilt()
        assertTrue("the note stays open", shows("Cats come first."))
        tap("Reader settings")
        compose.waitForIdle()
        assertTrue("the settings open", !shows("Cats come first.") && shows("Horizontal"))
        rebuilt()
        assertTrue("the settings stay open", shows("Horizontal"))
        // The speed, or what to do with no voice to read with.
        fun speed() = shows("Speed") || shows("speech settings")
        tap("Reading speed, ")
        compose.waitForIdle()
        assertTrue("the speed opens", speed() && !shows("Horizontal"))
        rebuilt()
        assertTrue("the speed stays open", speed() && !shows("Horizontal"))
    }

    @Test
    fun `no other chapter opens a word on its own`() {
        start(extras = true)
        for (id in listOf("warm/two", "alpha/one")) {
            openWarmUp(id)
            assertTrue("$id: no prompt", !shows(TAP_INTRO))
            assertEquals("$id: no word open", null, (vm.screen.value as Screen.StoryReader).tapIntro)
            vm.storyBackPressed()
            await<Screen> { it !is Screen.StoryReader }
        }
    }

    /** The node said [english] that comes after the story's word [reading], as TalkBack moves through the page. */
    private fun englishAfter(reading: String, english: String): List<SemanticsNode> {
        val all = nodes()
        val word = all.indexOfFirst { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && reading in it.said() }
        assertTrue("no word $reading", word >= 0)
        return all.drop(word + 1).filter { english in it.said() }
    }

    @Test
    fun `a warm-up's English is read once, after its sentence, and a story from Arrival on has none`() {
        start(extras = true)
        openWarmUp("warm/two")
        // Warm-up 2 is 犬。, its English the chapter's title, which also heads the page above the pane.
        assertEquals(1, englishAfter("いぬ", "The k row").size)
        vm.storyBackPressed()
        await<Screen> { it !is Screen.StoryReader }
        openWarmUp("alpha/one")
        assertEquals(0, englishAfter("ねこ", "One").size)
    }

    @Test
    fun `the vertical reader names everything tappable, a word a stop`() {
        // Placed at N4, so vertical text is open before the N5 stories are read (#2194).
        start(vertical = true, readLevel = 4)
        openAlphaOne()
        assertTrue((vm.screen.value as Screen.StoryReader).style.vertical)
        assertNoUnlabelledTaps("Vertical reader")
        assertOneStopPerWord("Vertical reader")
    }

    @Test
    fun `the word pane names everything tappable, and its word stays one stop`() {
        start()
        openAlphaOne()
        compose.onAllNodes(SemanticsMatcher("ねこ to look up") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && "ねこ" in it.said()
        }).onFirst().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("cat", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertNoUnlabelledTaps("Word pane")
        // The story's word is still one stop to look up; the pane says it apart from the story.
        val inStory = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && "ねこ" in it.said() }
        assertEquals("ねこ's stops in the story", 1, inStory.size)
    }

    @Test
    fun `the reader's settings say which are picked`() {
        start()
        openAlphaOne()
        compose.onNode(SemanticsMatcher("reader settings") { "Reader settings" in it.said() }).performClick()
        compose.waitForIdle()
        assertNoUnlabelledTaps("Reader settings")
        val choices = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }
        assertTrue("no radio buttons in the reader's settings", choices.isNotEmpty())
        assertTrue("a radio button without a selected state", choices.all { selected(it) != null })
        assertTrue("no choice is picked", choices.any { selected(it) == true })
    }

    /** What the reader's pane says once [open] has run (#1150). */
    private fun announcedBy(open: () -> Unit): List<String> {
        compose.mainClock.autoAdvance = false
        open()
        compose.runOnUiThread { Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(ANNOUNCE_GAP_MS + 100)
        val said = nodes().filter { it.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite }.map { it.said() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        return said
    }

    @Test
    fun `the reader says what opens in its pane`() {
        start()
        openAlphaOne()
        fun tap(label: String) = compose.onNode(SemanticsMatcher(label) { label in it.said() }).performClick()
        assertTrue("settings", "Reader settings" in announcedBy { tap("Reader settings") })
        assertTrue("speed", "Reading speed" in announcedBy { tap("Reading speed, ") })
        // The fixture gives a chapter its title as its sentence's English.
        val english = (vm.screen.value as Screen.StoryReader).reading.story.title
        val said = announcedBy {
            compose.onAllNodes(SemanticsMatcher("ねこ to hold") { SemanticsActions.OnLongClick in it.config && "ねこ" in it.said() })
                .onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
        }
        assertTrue("the sentence's English, not $said", english in said)
    }

    /** Taps "Report a problem" and returns the decoded fields of the page it opens in the browser (#2098). */
    private fun reportOpens(): Map<String, String> {
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        while (app.nextStartedActivity != null) Unit
        // Past the second a second tap is ignored for.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        compose.onNodeWithContentDescription(REPORT_PROBLEM).assertIsDisplayed().performClick()
        compose.waitUntil(5_000) { app.peekNextStartedActivity() != null }
        val intent = app.nextStartedActivity
        assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
        val uri = intent.data!!
        assertEquals("/DanielPower/JiwaJiwa/issues/new", uri.path)
        assertEquals(Feedback.TEMPLATE, uri.getQueryParameter("template"))
        return listOf("title", Feedback.BODY).associateWith { uri.getQueryParameter(it).orEmpty() }
    }

    @Test
    fun `Report a problem is a tap away on Home, the reader with its word pane, a lesson, the end page and a card`() {
        start(extras = true)
        assertEquals("Feedback: Home", reportOpens()["title"])

        openAlphaOne()
        compose.onAllNodes(SemanticsMatcher("ねこ to look up") { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP && "ねこ" in it.said() })
            .onFirst().performClick()
        compose.waitForIdle()
        val reader = reportOpens()
        assertEquals("Feedback: Alpha ch. 1", reader["title"])
        val context = reader[Feedback.BODY]!!
        for (line in listOf("Screen: Reader", "Chapter: ch. 1", "(alpha/one)", "Page: 1 of 1\n", "Line: 1 · ユキ|猫犬見る。", "Word: 猫 【ねこ】 · cat · JMdict 101", "Day: Study day 1 (", "Kana read at setup: Both")) {
            assertTrue("the report has $line: $context", line in context)
        }

        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        assertTrue("Screen: Chapter end page" in reportOpens()[Feedback.BODY]!!)

        vm.openGrammar(fixture.saved("grammar/made").id)
        await<Screen.StoryReader> { it.reading.lesson != null }
        val lesson = reportOpens()
        assertTrue("a lesson's title: ${lesson["title"]}", lesson["title"]!!.startsWith("Feedback: Lesson "))
        assertTrue("Lesson: " in lesson[Feedback.BODY]!!)

        vm.startReview()
        await<Screen.Review>()
        // Apart from Undo, beside which it read as "mark for later" (#2130).
        val flag = compose.onNodeWithContentDescription(REPORT_PROBLEM).getUnclippedBoundsInRoot()
        val undo = compose.onNodeWithContentDescription("Undo").getUnclippedBoundsInRoot()
        assertTrue("the flag at ${flag.left} to ${flag.right}, Undo at ${undo.left}", undo.left - flag.right > flag.right - flag.left)
        val card = reportOpens()
        assertTrue("a card's title: ${card["title"]}", card["title"]!!.startsWith("Feedback: Review card "))
        assertTrue("Card: " in card[Feedback.BODY]!! && "Japanese → English" in card[Feedback.BODY]!!)
    }

    /** The reader's page counter as a screen reader says it, "Page 2 of 5", or none on the Finish page. */
    private fun counter(): String? = nodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        .firstOrNull { it.matches(Regex("Page \\d+ of \\d+")) }

    private fun report(): String = reportOpens()[Feedback.BODY]!!.also { println("---- report\n$it") }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `a report gives the page the reader's counter shows, and names the Finish page (#2130)`() {
        start(alphaLines = 40)
        openAlphaOne()
        var pages = 0
        while (true) {
            val shown = counter() ?: break
            val context = report()
            assertTrue("the report says $shown: $context", "\n" + shown.replace("Page ", "Page: ") + "\n" in context)
            assertTrue("$shown: $context", "Screen: Reader" in context)
            pages++
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
        assertTrue("several pages, not $pages", pages > 2)
        val finish = report()
        assertTrue(finish, "Screen: Finish page" in finish && "Story: Alpha" in finish && "(alpha/one)" in finish)
        assertFalse(finish, "Page:" in finish || "Line:" in finish)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `a report from a lesson with no word open says what's on screen (#2130)`() {
        start(extras = true)
        vm.openGrammar(fixture.saved("grammar/made").id)
        await<Screen.StoryReader> { it.reading.lesson != null }
        val context = report()
        assertTrue(context, "On screen: Summary" in context)
    }

    @Test
    fun `the report opens in the browser, not an app that claims GitHub's links (#2130)`() {
        start()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val packages = shadowOf(app.packageManager)
        fun claims(name: String, host: String?) {
            val activity = android.content.ComponentName(name, "$name.Main")
            packages.addActivityIfNotPresent(activity)
            packages.addIntentFilterForActivity(
                activity,
                android.content.IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                    addCategory(android.content.Intent.CATEGORY_DEFAULT)
                    addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                    addDataScheme("https")
                    if (host != null) addDataAuthority(host, null)
                },
            )
        }
        claims("com.github.android", "github.com")
        claims("org.example.browser", null)
        shadowOf(app).let { shadow -> while (shadow.nextStartedActivity != null) Unit }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        compose.onNodeWithContentDescription(REPORT_PROBLEM).performClick()
        compose.waitUntil(5_000) { shadowOf(app).peekNextStartedActivity() != null }
        assertEquals("org.example.browser", shadowOf(app).nextStartedActivity.`package`)
    }

    @Test
    fun `holding the flag names it and reports nothing (#2130)`() {
        start()
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        while (app.nextStartedActivity != null) Unit
        compose.onNodeWithContentDescription(REPORT_PROBLEM).performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(REPORT_PROBLEM, ShadowToast.getTextOfLatestToast())
        assertEquals(null, app.peekNextStartedActivity())
    }

    @Test
    fun `a grammar lesson names everything tappable`() {
        // The extras give the grammar pages their text.
        start(extras = true)
        vm.openGrammar(fixture.saved("grammar/made").id)
        await<Screen.StoryReader> { it.reading.lesson != null }
        assertNoUnlabelledTaps("Grammar lesson")
    }

    private fun focusedSays(): String = nodes().filter { it.config.getOrNull(SemanticsProperties.Focused) == true }.joinToString { it.said() }

    @Test
    fun `the end page's heading takes focus, and I know this says what it did`() {
        start()
        openAlphaOne()
        vm.finishStory()
        // The summary waits on the main looper for the stamp to be seen.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitUntil(5_000) { "CHAPTER 1 DONE" in focusedSays() }
        assertTrue("the end page's label is a heading", nodes().any { SemanticsProperties.Heading in it.config && "CHAPTER 1 DONE" in it.said() })
        fun states() = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.StateDescription) }
        assertEquals(emptyList<String>(), states().filter { "known" in it })
        // The group's name and count are one stop, and each button names its word (#1574).
        assertTrue("the new words' count: ${nodes().map { it.said() }}", nodes().any { it.said() == "3 new words" })
        val buttons = nodes().map { it.said() }.filter { it.startsWith("I know ") }
        assertEquals("a button a word: $buttons", 3, buttons.distinct().size)
        compose.onAllNodes(hasText("I know ", substring = true)).onFirst().performScrollTo().performClick()
        compose.waitUntil(5_000) { "Marked as known" in states() }
        compose.onNode(hasText("Undo, I know ", substring = true)).performScrollTo().performClick()
        compose.waitUntil(5_000) { "Not marked as known" in states() }
    }

    @Test
    fun `the end page keeps its main button on screen when it's longer than the screen (#1425)`() {
        start(fontScale = 2f)
        openAlphaOne()
        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        // At twice the text size the page runs past the screen, so Next is pinned at its foot.
        compose.onNodeWithTag(END_PINNED).assertIsDisplayed()
        // TalkBack still has the button once, in place.
        val label = (composed as Screen.StoryReader).next!!.label
        assertEquals(1, nodes().count { it.said() == label })
        assertNoUnlabelledTaps("End page")
    }

    @Test
    fun `the end page's new-word meter stands apart, above the word list (#1765)`() {
        start()
        openAlphaOne()
        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        val label = compose.onNodeWithText("Your words", substring = true, ignoreCase = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val meter = compose.onNodeWithTag(END_METER, useUnmergedTree = true).getUnclippedBoundsInRoot()
        // Its own block above "Your words", never between the New row and its words, where it read as a second list.
        assertTrue("meter ends at ${meter.bottom}, Your words starts at ${label.top}", label.top - meter.bottom >= 8.dp)
    }

    @Test
    fun `at the day's new words the end page leads with Good for today, Next one tap under it (#1487)`() {
        start()
        // Alpha 1 brings in 3 words, the whole day's limit here, and Alpha 2 adds more.
        fixture.repo.saveSettings(fixture.repo.settings().copy(newPerDay = 3))
        openAlphaOne()
        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        val end = composed as Screen.StoryReader
        // The day is done, so the meter says what it gave, not a count against the guide (#1753).
        compose.onNodeWithText("TODAY: 3 NEW WORDS").assertExists()
        compose.onNodeWithText("3 new words is enough for one day. They'll stick better after a night's sleep.").assertExists()
        compose.onNodeWithText(GOOD_FOR_TODAY).assertExists()
        // Never a lock: Next still opens the chapter.
        val next = end.next!!
        compose.onNodeWithText(next.label).performScrollTo().performClick()
        await<Screen.StoryReader> { it.reading.story.id == next.storyId }
    }

    @Test
    fun `short of the day's new words the end page stops before Next passes them, and Home agrees (#1528, #1529)`() {
        start()
        // Alpha 1 brings in 3 words, and Alpha 2's 3 more would take the day past about 5.
        fixture.repo.saveSettings(fixture.repo.settings().copy(newPerDay = 5))
        openAlphaOne()
        vm.finishStory()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        val end = composed as Screen.StoryReader
        compose.onNodeWithText("TODAY: 3 NEW WORDS").assertExists()
        compose.onNodeWithText("3 of about 5 words today").assertDoesNotExist()
        compose.onNodeWithText(
            "3 new words is enough for one day. The next chapter would take you past about 5 new words today. They'll stick better after a night's sleep.",
        ).assertExists()
        // Next is still a button under Good for today, never a lock.
        compose.onNodeWithText(end.next!!.label).assertExists()
        compose.onNodeWithText(GOOD_FOR_TODAY).performScrollTo().performClick()
        // One tap later Home says the same, with the chapter for tomorrow, not "Next".
        val home = await<Screen.Home>()
        val done = home.dashboard.next as NextUp.Done
        assertEquals(end.next!!.storyId, done.tomorrow.item.story.id)
        compose.waitForIdle()
        compose.onNodeWithText(GOOD_FOR_TODAY.uppercase()).assertExists()
        compose.onNodeWithText("Alpha: Two tomorrow").assertExists()
        // And the Read tab's meter agrees (#1753).
        vm.openStories()
        await<Screen.Stories>()
        compose.waitForIdle()
        compose.onNodeWithText("3 new words today").assertExists()
        compose.onNodeWithText("3 of about 5 words today").assertDoesNotExist()
    }

    @Test
    fun `a review card names everything tappable, front and back`() {
        val airport = Word(
            1, "空港", "くうこう", false, listOf(FuriganaSegment("空", "くう"), FuriganaSegment("港", "こう")), 5,
            listOf(Sense(emptyList(), listOf("airport"), null)),
        )
        var state by mutableStateOf(
            Screen.Review(
                reviewCard(Card(1, airport.id, Direction.RECOGNITION), airport, 50, null, null),
                revealed = false, furiganaVisible = false, counts = ReviewCounts(1, 0, 0), canUndo = true,
            ),
        )
        val actions = ReviewActions(
            reveal = { state = state.copy(revealed = true) },
            toggleFurigana = { state = state.copy(furiganaVisible = !state.furiganaVisible) },
            answer = {}, say = {}, openWord = {}, close = {}, undo = {},
        )
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } } }
        assertNoUnlabelledTaps("Review card front")
        compose.onNodeWithText("Show answer").performClick()
        compose.waitForIdle()
        assertNoUnlabelledTaps("Review card back")
    }

    @Test
    fun `a sitting's end at the day's time names everything tappable, its title a heading (#1412)`() {
        val summary = Summary(
            newCards = 0, learning = 0, reviews = 0, streak = 3, activeToday = true, daysAhead = 0,
            reviewedToday = 40, correctToday = 34, today = 100, answersPerDay = emptyMap(), readDays = emptySet(),
            comingUp = List(7) { 0 }, started = true,
        )
        val end = Screen.DayEnd(summary, "You've done a full day's study. The other 12 cards keep for tomorrow.", left = 12)
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { DayEndScreen(end, {}, {}) } } }
        assertNoUnlabelledTaps("Sitting's end")
        val heading = nodes().filter { SemanticsProperties.Heading in it.config }.map { it.said() }
        assertEquals(listOf(GOOD_FOR_TODAY), heading)
    }

    @Test
    fun `the kana drill names everything tappable, and an answered question says how it went`() {
        start(kana = KanaKnown.NONE)
        vm.startKana(thenCards = false)
        // A lesson page and the set's intro come first; the questions follow.
        await<Screen.Kana>()
        if ((vm.screen.value as Screen.Kana).step is KanaStep.Lesson) {
            assertNoUnlabelledTaps("Kana lesson")
            vm.kanaLessonDone()
            await<Screen.Kana> { it.step !is KanaStep.Lesson }
        }
        assertNoUnlabelledTaps("Kana intro")
        vm.practiseKana()
        val ask = await<Screen.Kana> { it.step is KanaStep.Ask }.step as KanaStep.Ask
        assertNoUnlabelledTaps("Kana question")
        // A tap within 400 ms of the question showing is taken as a slip and ignored. A wrong answer
        // stays on screen until tapped, where a right one moves on by itself.
        Thread.sleep(450)
        vm.answerKana(ask.question.options.first { it != ask.question.answer })
        await<Screen.Kana> { (it.step as? KanaStep.Ask)?.result != null }
        assertNoUnlabelledTaps("Kana answered")
        val states = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.StateDescription) }
        assertTrue("the answers' states: $states", states.any { "Right" in it } && states.any { "Wrong" in it })
    }

    @Test
    fun `more kana are offered after the day's practice, not after the extra set`() {
        start(kana = KanaKnown.NONE)
        vm.startKana(thenCards = false)
        assertTrue(practiseToTheEnd().more > 0)
        compose.onNodeWithText("Learn 5 more kana").assertHasClickAction()
        vm.moreKana()
        assertEquals(0, practiseToTheEnd().more)
    }

    /** Today's new kana are on the done page as it opens, without scrolling to their row of the chart (#1434). */
    private fun assertNewKanaInView(fontScale: Float) {
        start(kana = KanaKnown.NONE, fontScale = fontScale)
        vm.startKana(thenCards = false)
        val done = practiseToTheEnd()
        val new = done.chart.state.newTodayRows(done.chart.today).flatten()
        assertEquals(listOf("あ", "い", "う", "え", "お"), new)
        compose.onNodeWithText("NEW TODAY").assertIsDisplayed()
        // The first of each is the one above the chart.
        for (kana in new) compose.onAllNodesWithText(kana, substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp")
    fun `the kana done page shows today's new kana without scrolling`() = assertNewKanaInView(1f)

    @Test
    @Config(qualifiers = "w360dp-h780dp")
    fun `the kana done page shows today's new kana without scrolling at text size 2`() = assertNewKanaInView(2f)

    /** Answers every question of a kana sitting right, to its done page. */
    private fun practiseToTheEnd(): KanaStep.Done {
        var step = await<Screen.Kana> { it.step !is KanaStep.Done }.step
        while (step !is KanaStep.Done) {
            when (val now = step) {
                is KanaStep.Lesson -> vm.kanaLessonDone()
                is KanaStep.Intro -> vm.practiseKana()
                is KanaStep.Ask -> {
                    // Taps within 400 ms of the question or the answer showing are ignored as slips.
                    Thread.sleep(450)
                    vm.answerKana(now.question.answer)
                    await<Screen.Kana> { (it.step as? KanaStep.Ask)?.result != null }
                    Thread.sleep(450)
                    vm.nextKana()
                }
                is KanaStep.Done -> Unit
            }
            step = await<Screen.Kana> { it.step !== step && (it.step as? KanaStep.Ask)?.result == null }.step
        }
        return step
    }

    private fun assertKanaLessonsReread(fontScale: Float) {
        start(kana = KanaKnown.NONE, fontScale = fontScale)
        val repo = Repository.get(ApplicationProvider.getApplicationContext<Application>())
        val before = repo.kanaState()
        vm.openDictionary(kana = true)
        await<Screen.Dictionary> { it.kana != null }
        compose.onNodeWithContentDescription("Hiragana lessons").performClick()
        compose.waitForIdle()
        assertNoUnlabelledTaps("Kana chart's lessons")
        val said = nodes().map { it.said() }.toString()
        assertTrue(said, "Voiced kana, dakuten" in said && "Small っ" in said)
        for (lesson in KanaLesson.entries) {
            vm.openKanaLesson(lesson)
            await<Screen.KanaReread> { it.step.lesson == lesson }
            assertNoUnlabelledTaps("$lesson read again")
            val page = nodes().map { it.said() }
            assertTrue(page.toString(), page.none { it == "Continue" || it == "Practice" || it == "I know these" })
            // A set's lesson names none of the next set's kana, which come on a later day (#1689).
            val own = KanaCourse.sets.first { it.lesson == lesson }
            val script = KanaCourse.sets.filter { it.script == own.script }
            val next = script.getOrNull(script.indexOf(own) + 1)
            if (lesson != KanaLesson.VOWELS && lesson != KanaLesson.KATAKANA && next != null) {
                for (kana in next.kana) assertTrue("$lesson names $kana: $page", page.none { kana in it })
            }
            vm.back()
            await<Screen.Dictionary> { it.kana != null }
        }
        // Reading them saved nothing: each still comes up before its set.
        assertEquals(before, repo.kanaState())
    }

    @Test
    fun `a kana lesson read again from the chart goes back to it and saves nothing`() = assertKanaLessonsReread(1f)

    @Test
    fun `kana lessons read again hold up at text size 2`() = assertKanaLessonsReread(2f)

    /** Home's kana card (#842): one stop, said once, with its one action, the kana it asks beside the time (#1198). */
    private fun assertKanaCard(fontScale: Float) {
        start(kana = KanaKnown.NONE, fontScale = fontScale)
        val all = nodes()
        val card = all.filter { it.tappable() && "About" in it.said() && "minute" in it.said() }
        assertEquals("Home's kana card: ${all.map { it.said() }}", 1, card.size)
        val said = card.single().said()
        assertTrue(said, said.startsWith("KANA PRACTICE Hiragana · the vowels 5 new kana · About"))
        // Nothing else says it again.
        assertEquals(1, all.count { "minute" in it.said() })
        assertEquals(1, all.count { "5 new" in it.said() })
        // It fits across the screen, however large the text.
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        assertTrue("${card.single().boundsInRoot} in $width", card.single().boundsInRoot.right <= width)
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertTrue(nodes().map { it.said() }.toString(), nodes().any { "5 new" in it.said() })
    }

    @Test
    fun `Home's kana card is one stop with one action, counting its kana beside the time`() = assertKanaCard(1f)

    @Test
    fun `Home's kana card holds up at text size 2`() = assertKanaCard(2f)

    @Test
    fun `the Review tab names everything tappable`() {
        start()
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertNoUnlabelledTaps("Review tab")
    }

    @Test
    fun `Stats names everything tappable`() {
        start()
        vm.openStats()
        await<Screen.StatsPage>()
        assertNoUnlabelledTaps("Stats")
    }

    @Test
    fun `Settings names everything tappable`() {
        start()
        vm.openSettings()
        await<Screen.Settings>()
        assertNoUnlabelledTaps("Settings")
    }

    @Test
    fun `Settings' switches and choices have a state`() {
        start()
        vm.openSettings()
        await<Screen.Settings>()
        val all = nodes()
        val switches = all.filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
        assertTrue("no switches in Settings", switches.isNotEmpty())
        assertTrue("a switch without on or off", switches.all { SemanticsProperties.ToggleableState in it.config })
        // Theme, kana and level are each one choice of several, and each has its pick: Auto, Both and None.
        assertEquals("picked", listOf("Auto", "Both", "None"), all.filter { selected(it) == true }.map { it.said() }.sorted())
    }

    @Test
    fun `Settings' backup result is announced when it appears`() {
        start()
        vm.openSettings()
        await<Screen.Settings>()
        assertTrue("a message before any backup", nodes().none { it.said().contains("backup", true) && SemanticsProperties.LiveRegion in it.config })
        vm.exportBackup(android.net.Uri.fromFile(java.io.File.createTempFile("backup", ".jstudy").apply { deleteOnExit() }))
        await<Screen.Settings> { it.backupMessage != null }
        compose.waitForIdle()
        val message = nodes().first { it.said() == "Backup saved." }
        assertEquals(LiveRegionMode.Polite, message.config.getOrNull(SemanticsProperties.LiveRegion))
    }
}
