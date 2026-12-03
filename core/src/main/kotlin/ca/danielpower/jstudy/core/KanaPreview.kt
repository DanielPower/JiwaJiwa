package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A kana a chapter's preview brings in, shown in a word from the stories:
 * [word] as written, [reading] in kana as the reader shows it (日本, にほん).
 */
data class PreviewKana(val kana: String, val word: String, val reading: String, val wordId: Long? = null)

/**
 * The few kana you haven't practised that a chapter's preview shows before it
 * opens, each with one quick check. Answered, they count as started in the
 * kana course, so their romaji goes and the course doesn't teach them again.
 */
object KanaPreview {
    /** At most this many, hiragana and katakana together. */
    const val MAX = 4

    /** The course's sets the kana prologue teaches before the stories: the vowels and the か, さ, た and な rows. */
    const val PROLOGUE_SETS = 5

    /**
     * The kana in [unread] to preview before a chapter of [paragraphs], at most
     * [MAX], nearest first: the chapter's [own] (the kana the story data says it
     * introduces, else the ones its text uses, in the order they first appear),
     * then [earlier] ones you skipped, the most recently scheduled first
     * ([before]), then any other its text uses. The rest stay romaji, for the
     * next chapters' previews. Each is shown in this chapter's first word with
     * it, else in [elsewhere]'s (a name a chapter or two on: アレックス).
     */
    fun pick(
        paragraphs: List<List<ReadingWord>>,
        unread: Set<String>,
        own: List<String>? = null,
        earlier: List<List<String>> = emptyList(),
        elsewhere: (String) -> ReadingWord? = { null },
    ): List<PreviewKana> {
        if (unread.isEmpty()) return emptyList()
        val text = inText(paragraphs)
        val order = (own ?: text) + earlier.flatten() + text
        return order.filter { it in unread }.distinct().take(MAX).map { kana ->
            val word = wordWith(kana, paragraphs) ?: elsewhere(kana)
            word?.let { preview(kana, it) } ?: PreviewKana(kana, kana, kana)
        }
    }

    /**
     * The kana scheduled before chapter [id], nearest first: each earlier
     * chapter's in [schedule] (chapter id to the kana it introduces), going
     * back through the path's [order], then the prologue's sets. None without a schedule.
     */
    fun before(id: String, order: List<String>, schedule: Map<String, List<String>>?): List<List<String>> {
        if (schedule == null) return emptyList()
        val at = order.indexOf(id).takeIf { it >= 0 } ?: return emptyList()
        return order.take(at).asReversed().mapNotNull { schedule[it] } + KanaCourse.sets.take(PROLOGUE_SETS).asReversed().map { it.kana }
    }

    /** The story tools' stories/kana.json: chapter id to the kana it introduces, in order. */
    fun parseSchedule(json: String): Map<String, List<String>> =
        Json.parseToJsonElement(json).jsonObject.mapValues { (_, k) -> k.jsonArray.map { it.jsonPrimitive.content } }

    /** The first word of [paragraphs] with [kana] in it as the reader shows it. */
    fun wordWith(kana: String, paragraphs: List<List<ReadingWord>>): ReadingWord? =
        paragraphs.asSequence().flatten().firstOrNull { w -> w.kind != WordKind.PUNCTUATION && KanaCourse.unitsIn(spoken(w)).any { it.text == kana } }

    /** The kana [paragraphs] use, each once, in the order they first appear. */
    private fun inText(paragraphs: List<List<ReadingWord>>): List<String> =
        paragraphs.flatten().filter { it.kind != WordKind.PUNCTUATION }.flatMap { w -> KanaCourse.unitsIn(spoken(w)).map { it.text } }.distinct()

    /** The word as the reader shows it in kana: furigana over its kanji, its own kana elsewhere. */
    private fun spoken(word: ReadingWord) = if (word.ruby.isEmpty()) word.surface else word.ruby.joinToString("") { it.ruby ?: it.base }

    private fun preview(kana: String, word: ReadingWord) = PreviewKana(kana, word.surface, spoken(word), word.wordId)
}
