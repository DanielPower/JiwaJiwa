package ca.danielpower.jstudy.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text

// A screen reader reads symbols by their names, "Rightwards Arrow" (#1154).

/** [written] as it's said: an arrow between two things is "to", and one pointing the way on, or back, isn't said. */
internal fun spokenSymbols(written: String): String =
    written.replace(Regex("\\s*[→›]\\s*$"), "").replace(Regex("^‹\\s*"), "")
        .replace(Regex("\\s*→\\s*"), " to ").replace("›", "").trim()

/** Has a text read as [spokenSymbols] says it, its Japanese marked as such; one with no symbols is left as it is, its language marks too. */
internal fun Modifier.saidPlainly(written: String): Modifier =
    if (written.none { it in "→›‹" }) this else clearAndSetSemantics { text = WordSpeech.marked(spokenSymbols(written)) }

/**
 * Has a line of English with Japanese in it read as [WordSpeech.spoken] says it, the Japanese in a Japanese voice and
 * no ～ read out, while it's drawn as written (#1793). One with no Japanese or ～ is left as it is.
 */
internal fun Modifier.saidJapanese(written: String): Modifier =
    if (WordSpeech.spoken(written).let { it.text == written && it.spanStyles.isEmpty() }) this
    else clearAndSetSemantics { text = WordSpeech.spoken(written) }
