package ca.danielpower.jstudy.core

/**
 * A word's kanji with the reading they take in one written form, as a key:
 * "来:こ" for 来ない, "来:く" for 来る, "日本:にほん" for 日本. Furigana
 * pieces next to each other merge first, so 日[に]本[ほん] and 日本[にほん]
 * give the same key. Null when no kanji in it has a reading.
 */
object KanjiReading {
    fun of(ruby: List<Ruby>): String? = runs(ruby).takeIf { it.isNotEmpty() }?.joinToString("|") { (base, reading) -> "$base:$reading" }

    /** Just the kanji, "来" for both 来ない and 来る, to tell a reading that changed from a spelling that did. */
    fun spelling(ruby: List<Ruby>): String = runs(ruby).joinToString("|") { it.first }

    private fun runs(ruby: List<Ruby>): List<Pair<String, String>> = buildList {
        var open = false
        for (piece in ruby) {
            val reading = piece.ruby
            if (reading == null) {
                open = false
            } else if (open) {
                val (base, r) = removeLast()
                add(base + piece.base to r + Kana.toHiragana(reading))
            } else {
                add(piece.base to Kana.toHiragana(reading))
                open = true
            }
        }
    }
}

/** A reading of word [wordId]'s kanji ([KanjiReading]) that you've met in a story. */
data class MetReading(val wordId: Long, val reading: String)

/**
 * Which readings of your words you've met, so furigana fades a reading at a
 * time rather than a word at a time (#200): knowing 来る (く) doesn't mean
 * you can read 来ない (こ) or 来た (き).
 *
 * A word's dictionary form, its [dictionary] furigana, always counts as met:
 * its review card teaches that reading, and that's how a word filled in by
 * reading level or imported starts. Any other reading counts once it's in
 * [met], which a finished chapter fills with each of its words as written
 * there. A word with no dictionary furigana, or written with other kanji
 * than its dictionary form, can't be compared, so it counts as met, as
 * before readings were tracked.
 */
class ReadingsMet(
    private val met: Set<MetReading> = emptySet(),
    /** Each word's dictionary form as furigana, by word id. */
    private val dictionary: Map<Long, List<Ruby>> = emptyMap(),
) {
    /** Whether [word]'s kanji, as written here, have a reading you've met. */
    fun has(word: ReadingWord): Boolean {
        val key = KanjiReading.of(word.ruby) ?: return true
        val id = word.wordId ?: return true
        return MetReading(id, key) in met || isDictionaryReading(word)
    }

    /** Whether [word] reads its kanji as its dictionary form does, or can't be compared with it. */
    fun isDictionaryReading(word: ReadingWord): Boolean {
        val key = KanjiReading.of(word.ruby) ?: return true
        val form = word.wordId?.let { dictionary[it] } ?: return true
        if (KanjiReading.spelling(form) != KanjiReading.spelling(word.ruby)) return true
        return KanjiReading.of(form) == key
    }

    companion object {
        /** The readings a finished chapter's [words] meet: each word's kanji as written there. */
        fun meetIn(words: List<ReadingWord>): Set<MetReading> = words.mapNotNull { w ->
            val id = w.wordId?.takeIf { w.kind == WordKind.WORD } ?: return@mapNotNull null
            KanjiReading.of(w.ruby)?.let { MetReading(id, it) }
        }.toSet()
    }
}

object Furigana {
    /**
     * Whether a story shows [word]'s furigana: always on a word new to you
     * ([isNew]) and on names, and on a word below [MasteryRules.HIDE_AT]
     * ([mastery]); past that, while its card holds it until a bare test
     * ([held], [Card.readingHeld]: a Right with the reading shown took it
     * across, #1117, so a story isn't the first to hide it; reading alone
     * never holds it, #1142), or while its reading as written here is one
     * you haven't met ([readings]). The reader's furigana and the word pane's
     * "reading hidden" both come from here, so they never disagree.
     */
    fun shows(word: ReadingWord, mastery: Int, isNew: Boolean, readings: ReadingsMet, held: Boolean = false): Boolean =
        isNew || word.kind == WordKind.NAME || MasteryRules.furigana(mastery) == FuriganaMode.SHOWN ||
            (held && KanjiReading.of(word.ruby) != null) || !readings.has(word)
}
