package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

/**
 * The quiet line under a count of reviews past today's limit that says why it fell with nothing reviewed (#1951):
 * [line] is `Pace.readCreditLine`, the one place that decides whether it shows, so a screen only draws what it's given.
 * Once drawn it counts as seen for the day ([onSeen]).
 */
@Composable
internal fun ReadCreditNote(line: String?, onSeen: () -> Unit, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    if (line == null) return
    Text(
        line,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        modifier = modifier.fillMaxWidth(),
    )
    LaunchedEffect(line) { onSeen() }
}
