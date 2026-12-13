package ca.danielpower.jstudy.ui

import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/**
 * Takes focus as this node appears, and again when [key] changes, so a screen reader reads it: where
 * new content takes the place of what was focused, it would otherwise stay put or land on Close or
 * Back, with the new content unread (#673, #1151). Its contents are read as one. Nothing is drawn.
 * It's input focus, so a keyboard or D-pad moves there too and carries on from the new content.
 * Called where the node is composed, since asking for focus before the node is there throws.
 *
 * Where what was focused is gone altogether, TalkBack picks a node of its own once it hears of the
 * change; [after] lets it, so this isn't overridden by Back.
 *
 * Once per appearance: a switch between light and dark, or any other change that rebuilds the screen, doesn't
 * take it again, as focus brings its node into view and a page scrolled to its buttons went back to its top (#1815).
 */
@Composable
internal fun Modifier.takesFocus(key: Any? = Unit, after: Long = 0): Modifier {
    val focus = remember { FocusRequester() }
    var taken by rememberSaveable(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (taken) return@LaunchedEffect
        if (after > 0) delay(after)
        // Inside a BoxWithConstraints (a review card) a change of room can compose the node again a frame before it's
        // attached, and asking then throws: wait a frame or two for it rather than crash.
        repeat(FOCUS_TRIES) {
            if (runCatching { focus.requestFocus() }.isSuccess) {
                taken = true
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }
    return focusRequester(focus).focusable().semantics(mergeDescendants = true) {}
}

/** Frames [takesFocus] waits for its node to be attached before giving up. */
private const val FOCUS_TRIES = 5
