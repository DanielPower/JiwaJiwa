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
 *
 * Furigana fades only over kanji a card has shown (#2021, #2031): a spelling whose kanji aren't those of the
 * word's card ([cards]) is never met, so its furigana stays. わかる's card is in kana, so 分かる keeps it; 早い's
 * card asks 早い, so 速い (one entry, both はやい) keeps it too, while 早かった, its kanji shown, fades as usual.
 * A card that asks 速い, first met so, fades 速い and keeps 早い's.
 */
class ReadingsMet(
    private val met: Set<MetReading> = emptySet(),
    /** Each word's dictionary form as furigana, by word id. */
    private val dictionary: Map<Long, List<Ruby>> = emptyMap(),
    /** Each of your words as its review card heads it (the app's `Word.shownAsMet`): わかる, 早い, 空く; by word id. */
    private val cards: Map<Long, String> = emptyMap(),
    /** Your words whose own reading has faded ([Furigana.faded]), by word id. */
    private val faded: Set<Long> = emptySet(),
) {
    /** Whether [word]'s kanji, as written here, have a reading you've met. */
    fun has(word: ReadingWord): Boolean {
        val key = KanjiReading.of(word.ruby) ?: return true
        val id = word.wordId ?: return true
        if (!cardShows(id, word) && !entryShows(word)) return false
        return MetReading(id, key) in met || isDictionaryReading(word)
    }

    /**
     * Whether [word]'s card, if it has one, shows the kanji [word] is written with here: those of its dictionary form
     * as written, as 使い方's 方 and 急いで来た's 来 are grammar or another word. A use read as its own entry, learned
     * as another ([ReadingWord.entry]: 良い as いい, #1442), has the learned word's form, so its own kanji count.
     */
    private fun cardShows(id: Long, word: ReadingWord): Boolean {
        val card = cards[id] ?: return true
        val written = (if (word.entry != null) word.surface else word.lemma).filter(Kanjis::isKanji)
        return card.filter(Kanjis::isKanji) == written
    }

    /**
     * Whether [word], a use read as its own entry ([ReadingWord.entry]: よろしくお願いします, learned as よろしく), is
     * written with kanji that entry's own card shows (お願いします's 願), and that card's reading has faded: you've
     * read them bare there (Lesson Planner on PR 2045).
     */
    private fun entryShows(word: ReadingWord): Boolean {
        val entry = word.entry?.takeIf { it in faded } ?: return false
        return cards[entry]?.filter(Kanjis::isKanji) == word.surface.filter(Kanjis::isKanji)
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
     * never holds it, #1142; a Wrong or an overdue card holds it too, as its
     * recognition has lapsed, #2021, [Reviewer.lapsed]), or while its reading
     * as written here is one you haven't met ([readings]). The reader's furigana and the word pane's
     * "reading hidden" both come from here, so they never disagree.
     *
     * A grammar token (時 in その時, 後 in 雨の後) goes by its kanji's own word ([GrammarReadings]): the
     * caller passes that word's [mastery] and [held]. 時 (とき) and 中 (ちゅう), which the stories only
     * use as grammar, also hide once you can read a point they're part of ([readablePoints]: your
     * level's, #1215, or one met in [GrammarReadings.READS] chapters since its lesson, #1240).
     */
    fun shows(word: ReadingWord, mastery: Int, isNew: Boolean, readings: ReadingsMet, held: Boolean = false, readablePoints: Set<String> = emptySet()): Boolean {
        if (GrammarReadings.readable(word, readablePoints)) return false
        return isNew || word.kind == WordKind.NAME || MasteryRules.furigana(mastery) == FuriganaMode.SHOWN ||
            (held && KanjiReading.of(word.ruby) != null) || !readings.has(word)
    }

    /** Whether a word's own reading has faded: known by [MasteryRules.furigana] and not held for a bare test. */
    fun faded(mastery: Int, held: Boolean): Boolean = MasteryRules.furigana(mastery) != FuriganaMode.SHOWN && !held

    /**
     * The words of a chapter's [words] read at least once with furigana (or romaji) over their kanji, as [shows] says
     * the reader drew each use: a read credited as a review that takes one across known holds its reading for a bare
     * test, as a Right with the reading shown does ([Reviewer.readCredit], #1142, #1881). A use written in kana alone
     * has nothing over kanji, so a kana-only word is never here.
     */
    fun aided(words: Iterable<ReadingWord>, shows: (ReadingWord) -> Boolean): Set<Long> =
        words.mapNotNullTo(HashSet()) { w -> w.wordId?.takeIf { KanjiReading.of(w.ruby) != null && shows(w) } }
}

/**
 * The word a grammar token's kanji are read as (#1215): 時 in 返す時 is the word 時 (とき), 後 in
 * 仕事の後で is 後 (あと), 始め in 食べ始めた is 始める. The tokens carry no word id, so their furigana
 * follows that word's, as a word's own does. Only these readings are grammar tokens in the stories.
 */
object GrammarReadings {
    private const val TOKI = 1315840L
    private const val CHUU = 1620400L

    // JMdict ids by the token's kanji reading ([KanjiReading.of]).
    private val WORDS = mapOf(
        "時:とき" to TOKI,
        "中:ちゅう" to CHUU,
        "後:あと" to 1269320L,
        "始:はじ" to 1307550L,
        "続:つづ" to 1405800L,
        "終:お" to 1589600L,
        "方:ほう" to 1516930L,
        "出:だ" to 1338180L,
    )

    /** Words no story uses as a word, only as grammar (～とき, 勉強中), so reading can never teach them. */
    private val GRAMMAR_ONLY = setOf(TOKI, CHUU)

    /** The word grammar token [word]'s kanji are read as, or null for a word or another token. */
    fun wordOf(word: ReadingWord): Long? =
        if (word.kind == WordKind.GRAMMAR) KanjiReading.of(word.ruby)?.let(WORDS::get) else null

    /** All the ids, for checking them against the dictionary. */
    val ids: Map<String, Long> get() = WORDS

    /**
     * Whether [word] is 時 (とき) or 中 (ちゅう) in a point of [points]: one your level knew (a level that
     * knows ～とき reads 時 as とき), or one you've met in [READS] chapters since its lesson. No story
     * teaches them as words, so their reading can't wait on a card.
     */
    fun readable(word: ReadingWord, points: Set<String>): Boolean =
        wordOf(word) in GRAMMAR_ONLY && word.grammar.any { it.point.id in points }

    /** How many chapters using 時 or 中 in a point, finished since its lesson, until their reading hides (#1240). */
    const val READS = 10

    /** The points chapter [paragraphs] uses 時 (とき) or 中 (ちゅう) in, for counting towards [READS]. */
    fun readIn(paragraphs: List<List<ReadingWord>>): Set<String> =
        paragraphs.flatten().filter { wordOf(it) in GRAMMAR_ONLY }.flatMap { w -> w.grammar.map { it.point.id } }.toSet()

    /** The points of [reads] (chapters read by point) met in enough chapters to read 時 and 中 there. */
    fun readEnough(reads: Map<String, Int>): Set<String> = reads.filterValues { it >= READS }.keys
}
