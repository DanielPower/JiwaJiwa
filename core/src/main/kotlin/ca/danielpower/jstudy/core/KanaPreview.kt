package ca.danielpower.jstudy.core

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

    /**
     * The kana in [unread] to preview before a chapter of [paragraphs]: only
     * the ones it introduces, [own] (the story data's list for it), else, with
     * no list, the ones its text uses in the order they first appear; at most
     * [MAX]. None on a [reread] of a chapter you've finished, and none you've
     * [seen] in one already: a kana skipped or missed before isn't carried
     * forward, but comes back through the kana course. Each is shown in this
     * chapter's first word with it, else in [elsewhere]'s (a name a chapter
     * or two on: アレックス).
     */
    fun pick(
        paragraphs: List<List<ReadingWord>>,
        unread: Set<String>,
        own: List<String>? = null,
        reread: Boolean = false,
        seen: Set<String> = emptySet(),
        elsewhere: (String) -> ReadingWord? = { null },
    ): List<PreviewKana> {
        if (reread || unread.isEmpty()) return emptyList()
        return (own ?: kanaIn(paragraphs)).filter { it in unread && it !in seen }.distinct().take(MAX).map { kana ->
            val word = wordWith(kana, paragraphs) ?: elsewhere(kana)
            word?.let { preview(kana, it) } ?: PreviewKana(kana, kana, kana)
        }
    }

    /** The first word of [paragraphs] with [kana] in it as the reader shows it. */
    fun wordWith(kana: String, paragraphs: List<List<ReadingWord>>): ReadingWord? =
        paragraphs.asSequence().flatten().firstOrNull { w -> w.kind != WordKind.PUNCTUATION && KanaCourse.unitsIn(spoken(w)).any { it.text == kana } }

    /** The kana [paragraphs] use as the reader shows them, each once, in the order they first appear. */
    fun kanaIn(paragraphs: List<List<ReadingWord>>): List<String> =
        paragraphs.flatten().filter { it.kind != WordKind.PUNCTUATION }.flatMap { w -> KanaCourse.unitsIn(spoken(w)).map { it.text } }.distinct()

    /** The word as the reader shows it in kana: furigana over its kanji, its own kana elsewhere. */
    private fun spoken(word: ReadingWord) = if (word.ruby.isEmpty()) word.surface else word.ruby.joinToString("") { it.ruby ?: it.base }

    private fun preview(kana: String, word: ReadingWord) = PreviewKana(kana, word.surface, spoken(word), word.wordId)
}
