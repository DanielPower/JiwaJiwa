package ca.danielpower.jstudy.core

/**
 * A kana a chapter's preview brings in, shown in a word from the stories:
 * [word] as written, [reading] in kana as the reader shows it (日本, にほん).
 * For a kana met only as a word of its own (だ, を, は), the short phrase
 * it's in (日本だ), with its [sound] ("nihon da"), the index of its
 * [sentence] in the chapter when the phrase is most of it, for the
 * sentence's English, else the [wordId] of the word beside it, for its
 * gloss; and, for a particle said otherwise than the kana's own sound
 * (は said wa, へ said e), how it's [said]. A kana listed ahead of the
 * text that needs it is shown in a word from a chapter [ahead] (アレックス).
 *
 * Its meaning must fit exactly what's shown (#609), so when the gloss is
 * another word's, that word is the [base]: a changed form's dictionary form
 * ([changed], わかる for わからない), or the word beside a particle (食券 in
 * 食券を); a dictionary form in kanji has its [baseReading] (来る, くる).
 */
data class PreviewKana(
    val kana: String,
    val word: String,
    val reading: String,
    val wordId: Long? = null,
    val sound: String? = null,
    val sentence: Int? = null,
    val said: String? = null,
    /** How many chapters on the word is: 0 for this chapter's own, else 1 or 2 (a preview looks at most two ahead). */
    val ahead: Int = 0,
    val base: String? = null,
    val baseReading: String? = null,
    val changed: Boolean = false,
    /** A plain negative (わからない, 来ない): its meaning is turned to match, "don't understand" ([negate]). */
    val negative: Boolean = false,
    /** A grammar piece's meaning, from its grammar point, when it has no dictionary entry: すぎだ, "too much". */
    val grammar: String? = null,
) {
    val later: Boolean get() = ahead > 0

    /**
     * What an example line says before the meaning, when the meaning is
     * [base]'s: "from わかる," for a changed form, "食券 is" for a word with
     * a particle. Null when the meaning is the shown word's own.
     */
    val meaningOf: String? get() {
        val base = base ?: return null
        if (negative) return null
        return if (changed) "from ${written(base)}," else "${written(base)} is"
    }

    /**
     * What an example line says after the meaning: a negative's dictionary form,
     * "from わかる", once the meaning says what the form does ("don't understand").
     */
    val meaningFrom: String? get() = base?.takeIf { negative }?.let { "from ${written(it)}" }

    private fun written(base: String) = if (baseReading != null && baseReading != base) "$base ($baseReading)" else base
}

/**
 * The few kana you haven't practised that a chapter's preview shows before it
 * opens, each with one quick check. Answered, they count as started in the
 * kana course, so their romaji goes and the course doesn't teach them again.
 */
object KanaPreview {
    /** At most this many, hiragana and katakana together. */
    const val MAX = 4

    /** Room for a meaning on an example line, which the Japanese and its romaji have mostly filled. */
    const val MEANING_CHARS = 25

    /** The longest gloss kept on one line: about what the narrow column holds, quoted, at a large font size. */
    private const val UNBROKEN_CHARS = 16

    /**
     * [p]'s meaning on its example line, from one sense's [glosses]: shorter than
     * a card's ([Gloss.brief]), for a learner still on kana. At most two glosses,
     * within [MEANING_CHARS] and always the first; only the first beside a
     * dictionary form, which fills the line already. A negative's is turned
     * ([negate]). A gloss up to [UNBROKEN_CHARS] never breaks across lines.
     */
    fun meaning(p: PreviewKana, glosses: List<String>): String {
        val brief = Gloss.brief(glosses, chars = MEANING_CHARS, count = if (p.changed) 1 else 2)
        if (brief.isEmpty()) return ""
        return (if (p.negative) negate(brief) else brief).split("; ").joinToString("; ") {
            // A longer one may have to wrap: better between its words than inside one.
            if (it.length > UNBROKEN_CHARS) it else it.replace(' ', '\u00A0')
        }
    }

    /** A sentence's English as an example line quotes it: without the story's own quote marks or a full stop. */
    fun lineMeaning(translation: String): String = translation.removeSurrounding("\"").removeSuffix(".")

    /**
     * The kana in [unread] to preview before a chapter of [paragraphs]: only
     * the ones it introduces, [own] (the story data's list for it), else, with
     * no list, the ones its text uses in the order they first appear; at most
     * [MAX]. None on a [reread] of a chapter you've finished, and none you've
     * [seen] in one already: a kana skipped or missed before isn't carried
     * forward, but comes back through the kana course. Each is shown in this
     * chapter's first word with it, else, when it's only met as a word of its
     * own, in the short phrase it's in ([phrase]), else in [elsewhere]'s (a
     * name a chapter or two on, アレックス, with how many chapters on).
     *
     * A word that's a set expression ([setPhrase]) and that the chapter also says
     * by itself takes that line's English: よろしく！ is "Nice to meet you!", where its
     * gloss, "best regards", misleads. Not any word: for most, such a line means
     * something else (食べたい？ 食べたい！, "Yes!").
     */
    fun pick(
        paragraphs: List<List<ReadingWord>>,
        unread: Set<String>,
        own: List<String>? = null,
        reread: Boolean = false,
        seen: Set<String> = emptySet(),
        setPhrase: (ReadingWord) -> Boolean = { false },
        elsewhere: (String) -> Pair<ReadingWord, Int>? = { null },
    ): List<PreviewKana> {
        if (reread || unread.isEmpty()) return emptyList()
        return (own ?: kanaIn(paragraphs)).filter { it in unread && it !in seen }.distinct().take(MAX).map { kana ->
            wordWith(kana, paragraphs, alone = false)?.let { preview(kana, it).copy(sentence = if (setPhrase(it)) ownSentence(it.surface, paragraphs) else null) }
                ?: phrase(kana, paragraphs)
                ?: elsewhere(kana)?.let { (word, ahead) -> preview(kana, word).copy(ahead = ahead) }
                ?: PreviewKana(kana, kana, kana)
        }
    }

    /** The first word of [paragraphs] with [kana] in it as the reader shows it; without [alone], not one that's [kana] by itself. */
    fun wordWith(kana: String, paragraphs: List<List<ReadingWord>>, alone: Boolean = true): ReadingWord? {
        val all = paragraphs.asSequence().flatten().filter { w -> has(w, kana) && (alone || spoken(w) != kana) }
        // A word or name comes before a grammar piece, which has no meaning to give: すぎだ (#609).
        return all.firstOrNull { it.kind != WordKind.GRAMMAR } ?: all.firstOrNull()
    }

    /** The index of the first sentence of [paragraphs] that's [surface] and nothing more (よろしく！), if there is one. */
    private fun ownSentence(surface: String, paragraphs: List<List<ReadingWord>>): Int? = paragraphs
        .flatMap { words -> sentenceRanges(words).map { range -> range.map(words::get).filter { it.kind != WordKind.PUNCTUATION } } }
        .indexOfFirst { it.singleOrNull()?.surface == surface }
        .takeIf { it >= 0 }

    /**
     * [kana] in the first short phrase of [paragraphs] that has it as a word
     * of its own: with the word before it in its sentence (日本だ, 本を, 私は),
     * else the word after it. Null when it isn't met that way, or has nothing beside it.
     */
    fun phrase(kana: String, paragraphs: List<List<ReadingWord>>): PreviewKana? {
        var sentencesBefore = 0
        for (words in paragraphs) {
            val ranges = sentenceRanges(words)
            for ((n, range) in ranges.withIndex()) {
                val at = range.firstOrNull { has(words[it], kana) && spoken(words[it]) == kana } ?: continue
                val beside = range.lastOrNull { it < at && words[it].kind != WordKind.PUNCTUATION }?.let { it..at }
                    ?: range.firstOrNull { it > at && words[it].kind != WordKind.PUNCTUATION }?.let { at..it }
                    ?: return null
                val pieces = beside.map { words[it] }
                val other = words[if (beside.first == at) beside.last else beside.first]
                val length = range.count { words[it].kind != WordKind.PUNCTUATION }
                val said = Romaji.of(kana, words[at].particles).takeIf { it != Romaji.of(kana, emptyList()) }
                return PreviewKana(
                    kana,
                    pieces.joinToString("") { it.surface },
                    pieces.joinToString("") { spoken(it) },
                    wordId = other.wordId,
                    sound = sound(pieces),
                    // Its English fits only a sentence that's the phrase and nothing more: 日本だ, not 食券を in 食券を買った (#609).
                    sentence = (sentencesBefore + n).takeIf { pieces.size == length },
                    said = said,
                ).let { p -> if (p.sentence != null) p else glossedBy(p, other) }
            }
            sentencesBefore += ranges.size
        }
        return null
    }

    /**
     * The [preview] split for its page: the kana this chapter uses, then the
     * ones for a word in a later chapter, a group for each word in the order
     * they're first listed, so each word is named once (ア レ ク ス, in アレックス).
     */
    fun groups(preview: List<PreviewKana>): Pair<List<PreviewKana>, List<List<PreviewKana>>> {
        val (later, here) = preview.partition { it.later }
        return here to later.groupBy { it.word }.values.toList()
    }

    /**
     * The line over a later word's kana: "For アレックス (arekkusu, Alex), in the next chapter" (or "in 2 chapters"),
     * its [meaning] (a name in English, else a short gloss) in the brackets, or just its romaji without one.
     */
    fun laterLine(p: PreviewKana, meaning: String, of: String? = p.meaningOf, from: String? = p.meaningFrom): String {
        // A meaning that's another word's says whose, quoted to keep it apart: "from 食べる, “to eat”", "“don't understand”, from わかる".
        val glossed = meaning.ifEmpty { null }?.let { m ->
            when {
                of != null -> "$of “$m”"
                from != null -> "“$m”, $from"
                else -> m
            }
        }
        val said = listOfNotNull(p.reading.takeIf { it != p.word }, p.sound ?: Romaji.of(p.reading), glossed)
        val where = if (p.ahead <= 1) "the next chapter" else "${p.ahead} chapters"
        return "For ${p.word} (${said.joinToString(", ")}), in $where"
    }

    /**
     * A plain negative's meaning, from its dictionary form's (#609): its first gloss
     * alone, since "don't understand; don't comprehend; don't grasp" reads as a list.
     * "to understand" is "don't understand"; anything else, an adjective's
     * "expensive", is "not expensive".
     */
    fun negate(meaning: String): String =
        meaning.substringBefore("; ").let { if (it.startsWith("to ")) "don't " + it.removePrefix("to ") else "not $it" }

    /**
     * A phrase's romaji, a space between its words, except after a small っ,
     * which doubles the next word's first sound: 入っちゃ is haiccha, not hai' cha.
     */
    private fun sound(pieces: List<ReadingWord>): String = buildString {
        pieces.forEachIndexed { i, w ->
            val kana = spoken(w)
            val tsu = Romaji.isSmallTsu(kana.takeLast(1))
            if (i > 0 && !Romaji.isSmallTsu(spoken(pieces[i - 1]).takeLast(1))) append(' ')
            append(Romaji.of(kana, w.particles, next = pieces.getOrNull(i + 1)?.let(::spoken)?.takeIf { tsu }))
        }
    }

    /** "は is ha; as a particle it's said wa", for a kana [PreviewKana.said] otherwise. */
    fun saidLine(p: PreviewKana): String? = p.said?.let { "${p.kana} is ${Romaji.of(p.kana, emptyList())}; as a particle it's said $it" }

    private fun has(word: ReadingWord, kana: String) =
        word.kind != WordKind.PUNCTUATION && KanaCourse.unitsIn(spoken(word)).any { it.text == kana }

    /** The kana [paragraphs] use as the reader shows them, each once, in the order they first appear. */
    fun kanaIn(paragraphs: List<List<ReadingWord>>): List<String> =
        paragraphs.flatten().filter { it.kind != WordKind.PUNCTUATION }.flatMap { w -> KanaCourse.unitsIn(spoken(w)).map { it.text } }.distinct()

    /** The word as the reader shows it in kana: furigana over its kanji, its own kana elsewhere. */
    private fun spoken(word: ReadingWord) = if (word.ruby.isEmpty()) word.surface else word.ruby.joinToString("") { it.ruby ?: it.base }

    private fun preview(kana: String, word: ReadingWord) = glossedBy(PreviewKana(kana, word.surface, spoken(word), word.wordId), word)

    /**
     * [p] glossed by [word]'s meaning: a changed form (わからない), any word
     * not in its dictionary form, by its
     * dictionary form's, named as such; a word other than the one shown (食券
     * beside を), named too.
     */
    private fun glossedBy(p: PreviewKana, word: ReadingWord): PreviewKana = when {
        // A grammar piece with no entry (すぎだ) means what its point does: "too much".
        word.wordId == null && word.grammar.isNotEmpty() && word.surface == p.word -> p.copy(grammar = word.grammar.first().point.meaning)
        // Not only a conjugation: 読ん, いいじゃん and 入っ are changed forms of 読む, いい and 入る too.
        word.lemma.isNotEmpty() && word.lemma != word.surface ->
            p.copy(base = word.lemma, baseReading = null, changed = true, negative = word.conjugation == listOf("negative"))
        // Its reading is in the phrase's already: "in 食券を (しょっけんを, shokken o), 食券 is …".
        word.surface != p.word -> p.copy(base = word.surface)
        else -> p
    }
}
