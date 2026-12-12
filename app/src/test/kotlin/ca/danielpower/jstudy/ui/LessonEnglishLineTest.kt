package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getAlignmentLinePosition
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A lesson's English with a lone kana in it ("だ ends a sentence", "It's written は but said wa") at large text,
 * where its Japanese is drawn smaller than the English: the kana sits on the English's baseline, and a space that
 * starts a wrapped line isn't drawn there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LessonEnglishLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun `a lone kana in a lesson's English sits on the English's baseline at text size 2`() {
        // The lesson's body text (bodyLarge's 16 sp on a 24 sp line), its Japanese two points larger and capped at 2.0.
        val style = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                ProvideTextStyle(style) {
                    KinsokuFlow(Modifier.width(320.dp)) {
                        EnglishWithKana("だ ", style, Color.Black, (18 * japaneseCap(2f)).sp, FontFamily.Default, 9.sp, emptySet(), Modifier.flowText("だ "))
                        Text("ends", style = style, modifier = Modifier.flowText("ends").testTag("english"))
                    }
                }
            }
        }
        val kana = compose.onNode(hasText("だ"))
        val english = compose.onNodeWithTag("english")
        val kanaBaseline = kana.getUnclippedBoundsInRoot().top + kana.getAlignmentLinePosition(LastBaseline)
        val englishBaseline = english.getUnclippedBoundsInRoot().top + english.getAlignmentLinePosition(LastBaseline)
        // It floated about 10 dp above it, centred in the English's taller line.
        assertEquals(englishBaseline.value, kanaBaseline.value, 1f)
    }

    @Test
    fun `a space that starts a wrapped line isn't drawn, so the line starts at the margin`() {
        compose.setContent {
            KinsokuFlow(Modifier.width(100.dp)) {
                Box(Modifier.size(97.dp, 20.dp).flowText("written"))
                Box(Modifier.size(5.dp, 20.dp).flowText(" "))
                Box(Modifier.size(40.dp, 20.dp).testTag("but").flowText("but"))
            }
        }
        val but = compose.onNodeWithTag("but").getUnclippedBoundsInRoot()
        assertEquals(0.dp to 20.dp, but.left to but.top)
    }
}
