package ca.danielpower.jstudy.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.ReadingWord

// A grammar lesson lays each word out on its own, so lines can break around
// furigana. A screen reader would stop on every one, so each paragraph, line
// and table cell is read as one, with its words to look up as actions (#676).
// A chapter's note is drawn the same way, and each of its paragraphs is read as one.

/** A word a screen reader can look up from the stop it's part of: word [key] (paragraph, index), written [surface] and read [said]. */
internal data class LookUp(val surface: String, val said: String, val key: Pair<Int, Int>)

/** The words of place [p] that a tap would open. */
internal fun lookUps(p: Int, words: List<ReadingWord>): List<LookUp> =
    words.mapIndexedNotNull { i, word -> if (word.tappable()) LookUp(word.surface, WordSpeech.said(word), p to i) else null }

/**
 * Japanese read as words, said by the readings the lesson pins ([WordSpeech.said]),
 * so a voice can't read 方 or 間 as some other word, and marked as Japanese.
 */
internal fun spokenWords(words: List<ReadingWord>): AnnotatedString = japanese(words.joinToString("") { WordSpeech.said(it) })

/** A lesson's written text, its Japanese (a lone る, ～た) marked as Japanese. */
internal fun spokenText(written: String): AnnotatedString = buildAnnotatedString {
    for ((isJapanese, part) in Lessons.split(written)) {
        if (isJapanese) append(japanese(part)) else appendNamingPunctuation(part.replace("→", "to"))
    }
}

/**
 * English, with Japanese punctuation it talks about on its own said by its name in Japanese, as a voice says
 * nothing for a lone 。 (#1795): "。 ends a sentence, like a period, and 、 is a comma." is said "まる ends a
 * sentence, like a period, and てん is a comma.", and "in 「」" is "in かぎかっこ".
 */
private fun AnnotatedString.Builder.appendNamingPunctuation(english: String) {
    var at = 0
    for (m in LONE_PUNCTUATION.findAll(english)) {
        append(english.substring(at, m.range.first))
        append(japanese(PUNCTUATION_NAMES.getValue(m.value.filterNot(Char::isWhitespace))))
        at = m.range.last + 1
    }
    append(english.substring(at))
}

private val PUNCTUATION_NAMES = mapOf(
    "。" to "まる", "、" to "てん",
    "「」" to "かぎかっこ", "「" to "かぎかっこ", "」" to "かぎかっこ",
    "『』" to "にじゅうかぎかっこ", "『" to "にじゅうかぎかっこ", "』" to "にじゅうかぎかっこ",
)

// A pair of brackets is named once, spaced (「 」) or not.
private val LONE_PUNCTUATION = Regex("「\\s*」|『\\s*』|[。、「」『』]")

/** A line of Japanese as it's said, after its speaker's name. */
internal fun spokenLine(speaker: String?, words: List<ReadingWord>): AnnotatedString = buildAnnotatedString {
    speaker?.let {
        append(spokenText(it))
        append(": ")
    }
    append(spokenWords(words))
}

/**
 * A chapter's note as it's said (#1150): its English with the Japanese in it
 * said by its readings, [runs], as the note shows them.
 */
internal fun spokenNote(pieces: List<LessonPiece>, runs: List<List<ReadingWord>>): AnnotatedString = buildAnnotatedString {
    for (piece in pieces) when (piece) {
        is LessonPiece.English -> append(spokenText(piece.text))
        is LessonPiece.Japanese -> append(runs.getOrNull(piece.run)?.takeIf { it.isNotEmpty() }?.let(::spokenWords) ?: spokenText(piece.text))
    }
}

/** The state of a line with new words in it, naming them, since the line is one stop and its words aren't: "New word: くうこう". */
internal fun newWords(words: List<ReadingWord>): String? {
    val new = words.map { WordSpeech.said(it) }.distinct()
    return if (new.isEmpty()) null else "New ${if (new.size == 1) "word" else "words"}: ${new.joinToString("、")}"
}

private fun japanese(text: String) = AnnotatedString(text, SpanStyle(localeList = WordSpeech.JAPANESE))

/**
 * Reads a grammar title as one stop, its Japanese then its English. Romaji
 * over it splits the title into a text a kana, which a screen reader would
 * stop on one at a time and out of order (#1152).
 */
internal fun Modifier.readAsTitle(pattern: String, meaning: String): Modifier =
    clearAndSetSemantics { text = WordSpeech.grammarName(pattern, meaning) }

/**
 * Reads everything under this as the one sentence [said], with an action to
 * look up each of [words], once for a word written and read the same twice.
 * [state] says which are new ([newWords]), as their colour shows. [onSentence]
 * is what holding a word does, where the English isn't already on the page.
 */
internal fun Modifier.readAsOne(
    said: AnnotatedString,
    words: List<LookUp>,
    onLookUp: (Pair<Int, Int>) -> Unit,
    state: String? = null,
    onSentence: (() -> Unit)? = null,
): Modifier = clearAndSetSemantics {
    text = said
    state?.let { stateDescription = it }
    val actions = words.distinctBy { it.surface to it.said }.map { word ->
        CustomAccessibilityAction("${WordSpeech.LOOK_UP} ${word.said}") { onLookUp(word.key); true }
    } + listOfNotNull(onSentence?.let { show -> CustomAccessibilityAction(WordSpeech.SHOW_ENGLISH) { show(); true } })
    if (actions.isNotEmpty()) customActions = actions
}
