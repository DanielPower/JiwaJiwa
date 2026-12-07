package ca.danielpower.jstudy.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString

// A screen reader reads symbols by their names, "Rightwards Arrow" (#1154).

/** [written] as it's said: an arrow between two things is "to", and one pointing the way on, or back, isn't said. */
internal fun spokenSymbols(written: String): String =
    written.replace(Regex("\\s*[→›]\\s*$"), "").replace(Regex("^‹\\s*"), "")
        .replace(Regex("\\s*→\\s*"), " to ").replace("›", "").trim()

/** Has a text read as [spokenSymbols] says it; one with no symbols is left as it is, its language marks too. */
internal fun Modifier.saidPlainly(written: String): Modifier =
    if (written.none { it in "→›‹" }) this else clearAndSetSemantics { text = AnnotatedString(spokenSymbols(written)) }
