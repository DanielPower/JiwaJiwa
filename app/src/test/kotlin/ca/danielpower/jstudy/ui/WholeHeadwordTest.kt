package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Word
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The word pane's headword is never broken inside (#1980): お願いします had お願いしま on one line and す on the next,
 * its reading beside it. Laid out in the app's own Zen Kaku Gothic New, on the narrowest phone, at text size 1.0 and 2.0.
 */
@RunWith(RobolectricTestRunner::class)
// Real text layout: Robolectric's default never wraps a line.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp")
class WholeHeadwordTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun pane(surface: String, kana: String, id: Long = 1): Pair<ReadingWord, StoryReading> {
        val word = ReadingWord(surface, surface, kana, WordKind.WORD, id, emptyList(), listOf(Ruby(surface, null)))
        val entry = Word(id, surface, kana, false, null, 5, listOf(Sense(listOf("exp"), listOf("please"), null)))
        return word to StoryReading(SavedStory(1, "s", "S", "", emptyList()), listOf(listOf(word)), words = mapOf(id to entry), statuses = emptyMap())
    }

    @Test
    fun `お願いします and よろしくお願いします stay whole at text size 1 and 2`() {
        val words = listOf("お願いします" to "おねがいします", "よろしくお願いします" to "よろしくおねがいします", "店" to "みせ")
        assertEquals(emptyList<String>(), compose.headwordProblems(words.mapIndexed { i, (surface, kana) -> pane(surface, kana, i + 1L) }))
    }
}

/** The narrowest phone the app supports (app/AGENTS.md, "Large text"). */
internal val NARROWEST = 360.dp

/**
 * What's wrong with each word's pane, in the reader's pane on the narrowest phone at text size 1.0 and 2.0: its headword
 * laid out on more than one line or cut off ([WholeLine]), or anything in the pane reaching past the phone's right edge.
 * Empty when every one is whole.
 */
internal fun ComposeContentTestRule.headwordProblems(words: List<Pair<ReadingWord, StoryReading>>): List<String> {
    var shown by mutableStateOf<Triple<ReadingWord, StoryReading, Float>?>(null)
    setContent {
        shown?.let { (word, reading, scale) ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MaterialTheme { WithGothic {
                    Box(Modifier.width(NARROWEST).height(paneHeight(lesson = false, fontScale = scale))) {
                        WordCard(word, reading, emptySet(), {}, {}, {}, {}, null, {})
                    }
                } }
            }
        }
    }
    val edge = with(density) { NARROWEST.toPx() } + 1f
    val problems = mutableListOf<String>()
    for ((word, reading) in words) for (scale in listOf(1f, 2f)) {
        runOnIdle { shown = Triple(word, reading, scale) }
        waitForIdle()
        val title = "${reading.paneHead(word).title} at $scale"
        val heads = onAllNodes(SemanticsMatcher.keyIsDefined(WholeLine), useUnmergedTree = true).fetchSemanticsNodes()
        if (heads.size != 1) problems += "$title: ${heads.size} headwords marked whole or not"
        if (heads.any { !it.config[WholeLine] }) problems += "$title: broken or cut off"
        fun walk(node: SemanticsNode) {
            if (node.boundsInRoot.right > edge) problems += "$title: ${node.config} reaches ${node.boundsInRoot.right}px, past $edge"
            node.children.forEach(::walk)
        }
        walk(onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }
    return problems
}

/** The app's Zen Kaku Gothic New for every family, regular and bold, as the unit tests can't load the app's fonts. */
@Composable
internal fun WithGothic(content: @Composable () -> Unit) {
    val resolver = remember { gothicResolver() }
    CompositionLocalProvider(LocalFontFamilyResolver provides resolver, content = content)
}

/** A font resolver giving Zen Kaku Gothic New, bold from semi-bold up, for any family. */
internal fun gothicResolver(): FontFamily.Resolver {
    val dir = File("../app/src/main/res/font")
    val regular = mutableStateOf<Any>(Typeface.createFromFile(File(dir, "zen_kaku_gothic_new_regular.ttf")))
    val bold = mutableStateOf<Any>(Typeface.createFromFile(File(dir, "zen_kaku_gothic_new_bold.ttf")))
    return Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
        when {
            method.name.startsWith("resolve") -> if ((args?.getOrNull(1) as? FontWeight ?: FontWeight.Normal) >= FontWeight.SemiBold) bold else regular
            method.name == "equals" -> self === args[0]
            method.name == "hashCode" -> System.identityHashCode(self)
            method.name == "toString" -> "Gothic"
            else -> Unit // preload
        }
    } as FontFamily.Resolver
}
