package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Where the lines of a scrolling column are, so its foot never cuts one in half (#1732). */
internal class FoldLines {
    /** Each line's top and bottom, in pixels down the whole column. */
    val spans = mutableStateMapOf<Any, Pair<Int, Int>>()
    var column: LayoutCoordinates? = null
}

private val LocalFoldLines = staticCompositionLocalOf<FoldLines?> { null }

/**
 * Where to stop drawing a column whose view ends [fold] pixels down it: there, or above the highest
 * of its [lines] (top to bottom) that would be cut, going on up past any beside that one.
 */
internal fun foldCut(lines: Collection<Pair<Int, Int>>, fold: Int): Int {
    var cut = fold
    while (true) {
        cut = lines.filter { (top, bottom) -> top < cut && bottom > cut }.minOfOrNull { it.first } ?: return cut
    }
}

/**
 * How far down a view [height] pixels tall, scrolled [scrolled] down its column, to draw: above any of
 * [lines] the foot would cut, but never at or above the view's top, as a line taller than the view
 * (a landscape phone at large text) would otherwise leave it blank. Then the foot cuts as it falls.
 */
internal fun foldClip(lines: Collection<Pair<Int, Int>>, scrolled: Int, height: Int): Int =
    (foldCut(lines, scrolled + height) - scrolled).takeIf { it > 0 } ?: height

/** Lines marked [wholeAtFold] with the same group are one line to the foot: cut above all of them or none. */
internal class FoldGroup {
    internal val key = Any()
    internal val parts = HashMap<Any, Pair<Int, Int>>()
}

/** In a [FoldColumn], shown whole or, where the foot would cut it, not until it's scrolled up. */
@Composable
internal fun Modifier.wholeAtFold(group: FoldGroup? = null): Modifier {
    val fold = LocalFoldLines.current ?: return this
    val key = remember { Any() }
    DisposableEffect(fold) {
        onDispose {
            if (group == null) {
                fold.spans.remove(key)
            } else {
                group.parts.remove(key)
                if (group.parts.isEmpty()) fold.spans.remove(group.key)
                else fold.spans[group.key] = group.parts.values.minOf { it.first } to group.parts.values.maxOf { it.second }
            }
        }
    }
    return onGloballyPositioned { at ->
        val column = fold.column?.takeIf { it.isAttached } ?: return@onGloballyPositioned
        val bounds = column.localBoundingBoxOf(at, clipBounds = false)
        val span = bounds.top.roundToInt() to bounds.bottom.roundToInt()
        if (group == null) {
            fold.spans[key] = span
        } else {
            group.parts[key] = span
            fold.spans[group.key] = group.parts.values.minOf { it.first } to group.parts.values.maxOf { it.second }
        }
    }
}

/** A scrolling column that shows no half line at its foot: what's marked [wholeAtFold] waits below it. */
@Composable
internal fun FoldColumn(
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    lines: FoldLines = remember { FoldLines() },
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalFoldLines provides lines) {
        Column(
            modifier
                .drawWithContent {
                    val height = size.height.roundToInt()
                    val cut = if (scroll.value < scroll.maxValue) foldClip(lines.spans.values, scroll.value, height) else height
                    clipRect(bottom = cut.toFloat()) { this@drawWithContent.drawContent() }
                }
                .verticalScroll(scroll)
                .onPlaced { lines.column = it },
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

/**
 * Says there's more to scroll to, under a [FoldColumn]. It keeps its room when there isn't, so the
 * column above doesn't change height as you reach the end. A screen reader scrolls without it.
 */
@Composable
internal fun MoreBelow(scroll: ScrollState) {
    Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Text(
            "More below ↓",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alpha(if (scroll.value < scroll.maxValue) 1f else 0f),
        )
    }
}
