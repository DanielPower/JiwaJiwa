package ca.danielpower.jstudy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Furigana, speakers' names and the lesson's tap cue stay quiet but readable, in both themes (#679). */
@RunWith(RobolectricTestRunner::class)
class FadedTextTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private class Faded(val surfaces: List<Color>, val ruby: Map<String, Color>, val speaker: Color, val cue: Color)

    private val themes by lazy {
        val faded = mutableMapOf<ThemeMode, Faded>()
        compose.setContent {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) JStudyTheme(mode) {
                val s = MaterialTheme.colorScheme
                faded[mode] = Faded(
                    s.readingSurfaces(),
                    mapOf(
                        "ink" to s.onSurface,
                        "grey" to s.onSurfaceVariant,
                        "vermilion" to s.primary,
                        "indigo" to s.secondary,
                    ).mapValues { it.value.softened(RUBY_FADE) },
                    speakerColor(),
                    s.onSurface.softened(CUE, CUE_CONTRAST),
                )
            }
        }
        compose.waitForIdle()
        faded
    }

    private fun inTheme(mode: ThemeMode): Faded = themes.getValue(mode)

    private fun worst(color: Color, surfaces: List<Color>) = surfaces.minOf { contrast(color.compositeOver(it), it) }

    @Test
    fun `furigana reads at 4_5 to 1 in every colour, on the page and on a card`() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val f = inTheme(mode)
            for ((name, color) in f.ruby) {
                assertTrue("$name furigana in $mode: ${worst(color, f.surfaces)}", worst(color, f.surfaces) >= TEXT_CONTRAST)
            }
        }
    }

    @Test
    fun `furigana over ink keeps its fade, and over vermilion only as much as it can`() {
        val light = inTheme(ThemeMode.LIGHT)
        assertEquals(RUBY_FADE, light.ruby.getValue("ink").alpha, 0.001f)
        assertTrue(light.ruby.getValue("vermilion").alpha in 0.9f..0.99f)
    }

    @Test
    fun `speakers' names are quieter than grey in light theme and still read at 4_5 to 1`() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val f = inTheme(mode)
            assertTrue("$mode: ${worst(f.speaker, f.surfaces)}", worst(f.speaker, f.surfaces) >= TEXT_CONTRAST)
        }
        assertTrue(inTheme(ThemeMode.LIGHT).speaker.alpha < 1f)
    }

    @Test
    fun `the line under a tappable lesson word stands out at 3 to 1, no more`() {
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
            val f = inTheme(mode)
            assertTrue("$mode: ${worst(f.cue, f.surfaces)}", worst(f.cue, f.surfaces) >= CUE_CONTRAST)
            assertTrue("$mode: ${f.cue.alpha}", f.cue.alpha < 0.6f)
        }
    }

    @Test
    fun `a colour that can't reach the ratio at any fade is drawn at full strength`() {
        assertEquals(1f, legibleAlpha(Color(0xFFCCCCCC), 0.5f, TEXT_CONTRAST, listOf(Color.White)), 0f)
    }
}
