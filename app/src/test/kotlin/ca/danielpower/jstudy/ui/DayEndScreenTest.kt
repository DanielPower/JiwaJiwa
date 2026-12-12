package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.WayOn
import ca.danielpower.jstudy.core.KEEP_REVIEWING
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.data.Summary
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A sitting's end at the day's time (#1412): Good for today, the reason and what keeps for tomorrow, the day's tally,
 * then Home and the quieter Keep reviewing. Drawn on a small phone in the light theme, the page saved, with the done
 * screen a sitting ended on before, to app/build/sitting-end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DayEndScreenTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun summary(answers: Int, right: Int) = Summary(
        newCards = 0, learning = 0, reviews = 0, streak = 9, activeToday = true, daysAhead = 0,
        reviewedToday = answers, correctToday = right, today = 100, answersPerDay = emptyMap(), readDays = emptySet(),
        comingUp = List(7) { 0 }, started = true,
    )

    private val line = "You've done a full day's study. The other 34 cards keep for tomorrow."
    private val end = Screen.DayEnd(summary(64, 52), line, left = 34)

    private fun read(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::read)

    private var view: View? = null

    private fun draw(scale: Float = 1f, height: Int = 568, content: @Composable () -> Unit) = compose.setContent {
        view = LocalView.current
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
            JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(360.dp, height.dp)) { content() } } }
        }
    }

    private fun bottom(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().bottom.value

    @Test
    fun `at text size 2 on a 360 by 640 phone both buttons are on the first screen, the first-known line too`() {
        val known = Screen.DayEnd(summary(64, 52), line, left = 34, firstKnown = "Your first 5 words are known: 猫, 犬, 見る and 2 more.")
        draw(scale = 2f, height = 640) { DayEndScreen(known, onKeepReviewing = {}, onHome = {}) }
        for (button in listOf("Home", KEEP_REVIEWING)) assertTrue("$button below the fold: ${bottom(button)}", bottom(button) <= 640f)
        save("after-2.0")
    }

    @Test
    fun `the answer that crossed the day's time can be undone from the top right`() {
        var undone = 0
        draw { DayEndScreen(end.copy(canUndo = true), onKeepReviewing = {}, onHome = {}, onUndo = { undone++ }) }
        compose.onNodeWithContentDescription("Undo").performClick()
        assertEquals(1, undone)
    }

    @Test
    fun `with nothing to take back there's no Undo`() {
        draw { DayEndScreen(end, onKeepReviewing = {}, onHome = {}) }
        compose.onNodeWithContentDescription("Undo").assertDoesNotExist()
    }

    @Test
    fun `it says why the day's done and what keeps, then Home, then Keep reviewing`() {
        var kept = 0
        draw { DayEndScreen(end, onKeepReviewing = { kept++ }, onHome = {}) }
        assertEquals(listOf(GOOD_FOR_TODAY, line, "64 answers today, 81% right", "Home", KEEP_REVIEWING), read(compose.onRoot().fetchSemanticsNode()))
        compose.onNodeWithText(KEEP_REVIEWING).performClick()
        assertEquals(1, kept)
        save("after-1.0")
    }

    @Test
    fun `the done screen a sitting of a hundred answers ended on before`() {
        draw { DoneScreen(summary(110, 93), moreProduction = false, firstKnown = null, onStudyMore = {}, onHome = {}, wayOn = WayOn.None) }
        assertTrue(read(compose.onRoot().fetchSemanticsNode()).contains("Done for today"))
        save("before-1.0")
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val d = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        runCatching {
            val shot = Bitmap.createBitmap((d * 360).roundToInt(), (d * 568).roundToInt(), Bitmap.Config.ARGB_8888)
            view!!.draw(Canvas(shot))
            File("build/sitting-end/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("no screenshot $name: $it") }
    }
}
