package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.SittingCue

/**
 * How far through the sitting, kana and the word cards after them as one (#1118): a thin line and
 * "12 of about 50". TalkBack reads the count when it's focused, and says each quarter passed once
 * ([SittingCue.say]), never every answer. Without [count], the line alone: a review card's header has its own one count,
 * the cards left, and answers beside it were a second number that didn't add up (#1995).
 */
@Composable
internal fun SittingBar(cue: SittingCue, modifier: Modifier = Modifier, count: Boolean = true) {
    val view = LocalView.current
    LaunchedEffect(cue.say, cue.done) {
        // Compose has no announcement of its own; a live region here would speak at every answer.
        @Suppress("DEPRECATION")
        cue.say?.let { view.announceForAccessibility(it) }
    }
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {
            if (count) contentDescription = "${cue.line} answered"
            progressBarRangeInfo = ProgressBarRangeInfo(cue.fraction, 0f..1f)
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(3.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(cue.fraction.coerceIn(0f, 1f)).height(3.dp).background(MaterialTheme.colorScheme.onSurface))
        }
        if (count && cue.total > 0) {
            Text(cue.line, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
