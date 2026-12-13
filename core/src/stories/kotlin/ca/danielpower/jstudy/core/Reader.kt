package ca.danielpower.jstudy.core

import com.atilika.kuromoji.ipadic.Token
import com.atilika.kuromoji.ipadic.Tokenizer

/**
 * A dictionary entry matched to a word, and the entry's reading of that
 * spelling in hiragana. [jlpt] is its level (0 for none) and [classes] what
 * kinds of word its senses are, when the dictionary says.
 */
data class LexiconMatch(val wordId: Long, val reading: String, val jlpt: Int = 0, val classes: Set<WordClass> = emptySet())

/** What kind of word a dictionary entry is, as far as telling homographs apart goes. */
enum class WordClass(vararg val codes: String) {
    NOUN("n", "pn", "adj-no", "num", "ctr"),
    VERB("v"),
    I_ADJECTIVE("adj-i", "adj-ix"),
    NA_ADJECTIVE("adj-na"),
    ADVERB("adv", "n-adv", "n-t"),
    INTERJECTION("int"),
    PRENOUN("adj-pn"),
    CONJUNCTION("conj"),
    SUFFIX("suf"),
    ;

    companion object {
        /** The classes of the JMdict part-of-speech codes [codes] (n, v5k, adj-i, …). */
        fun of(codes: Collection<String>): Set<WordClass> =
            codes.flatMap { code -> entries.filter { c -> c.codes.any { code == it || (code.startsWith(it) && it in PREFIXES) } } }.toSet()

        private val PREFIXES = setOf("v", "adv", "n")

        /** The class IPADIC gives [m], when it's one a dictionary entry can have. */
        internal fun of(m: Morpheme): WordClass? = when (m.pos) {
            "名詞" -> when (m.pos2) {
                "形容動詞語幹" -> NA_ADJECTIVE
                // Suffixes (さん, 時) and dependent nouns are filed every which way.
                "接尾", "非自立" -> null
                // A noun that works as an adverb: いつか "someday", not 五日.
                "副詞可能" -> ADVERB
                else -> NOUN
            }
            "動詞" -> VERB
            "形容詞" -> I_ADJECTIVE
            "副詞" -> ADVERB
            "感動詞" -> INTERJECTION
            "連体詞" -> PRENOUN
            "接続詞" -> CONJUNCTION
            else -> null
        }
    }
}

/** Finds dictionary entries for the words in a story. */
fun interface Lexicon {
    /**
     * The entry best matching a word spelled [text], or null. [reading] is the
     * word's reading in hiragana when known, to choose between homographs.
     */
    fun find(text: String, reading: String?): LexiconMatch?

    /** As [find], preferring an entry of the kind of word [wordClass] says (五日 is a noun, いつか "someday" an adverb). */
    fun find(text: String, reading: String?, wordClass: WordClass?): LexiconMatch? = find(text, reading)

    /** The verbs spelled [text], for telling a potential form (話せる) from a verb of its own (売れる). See [verbEntries]. */
    fun verbs(text: String): List<VerbEntry> = emptyList()

    /** Each of entry [id]'s senses' glosses, in order, for a token repair's sense ([Morpheme.sense]). */
    fun senseGlosses(id: Long): List<List<String>> = emptyList()

    /** Whether every sense of entry [id] is archaic (JMdict's arch): 二十年 read はたとせ. */
    fun archaic(id: Long): Boolean = false
}

/**
 * A dictionary entry for a verb. [potential] when the dictionary says it's a
 * potential form itself: its first meaning is "to be able to …" (話せる,
 * 読める), or a sense notes it (取れる, 撮れる).
 */
data class VerbEntry(val id: Long, val kana: String, val godan: Boolean, val usuallyKana: Boolean, val potential: Boolean, val jlpt: Int = 0)

/** Every sense of the entries with a spelling (the one argument), for [verbEntries]. */
const val VERBS_SQL =
    "SELECT w.id, w.kana, w.usually_kana, s.pos, s.gloss, s.info, w.jlpt FROM form f JOIN word w ON w.id = f.word_id " +
        "JOIN sense s ON s.word_id = w.id WHERE f.text = ? ORDER BY w.id, s.ord"

/** One row of [VERBS_SQL]: parts of speech and glosses as the JSON arrays the dictionary stores. */
data class SenseRow(val id: Long, val kana: String, val usuallyKana: Boolean, val pos: String, val gloss: String, val info: String?, val jlpt: Int = 0)

/** The verbs among the entries [rows] (from [VERBS_SQL]) describe. */
fun verbEntries(rows: List<SenseRow>): List<VerbEntry> = rows.groupBy { it.id }.values.mapNotNull { senses ->
    val first = senses.first()
    if (!first.pos.contains("\"v")) return@mapNotNull null
    val able = first.gloss.startsWith("[\"to be able to") || first.gloss.startsWith("[\"to be possible to") ||
        senses.any { it.info?.contains("potential") == true }
    VerbEntry(first.id, first.kana, first.pos.contains("\"v5"), first.usuallyKana, able, first.jlpt)
}

/** A dictionary entry with a spelling a word was written in, for [bestHomograph]. [classes] are its senses' kinds of word. */
data class Homograph(val id: Long, val kana: String, val jlpt: Int, val rank: Int, val classes: Set<WordClass> = emptySet())

/**
 * The entries that have a spelling (the one argument), for [bestHomograph]: id, kana, JLPT level, frequency rank,
 * and every sense's parts of speech (JSON arrays joined by |).
 */
const val HOMOGRAPHS_SQL =
    "SELECT w.id, w.kana, w.jlpt, COALESCE(w.freq_rank, 1000000000), (SELECT group_concat(s.pos, '|') FROM sense s WHERE s.word_id = w.id) " +
        "FROM form f JOIN word w ON w.id = f.word_id WHERE f.text = ?"

/**
 * The entry for a word among the [homographs] spelled the way it is. One with
 * a kana spelling matching [reading] wins, then one of the kind of word
 * [wordClass] says (いつか the adverb, not 五日), then JLPT words, then the
 * more frequent. JLPT only breaks ties here: the frequency list ranks
 * spellings, not entries, so a rare homograph shares a common word's rank
 * (右舞 has うまい's), and the JLPT lists name the entry learners mean.
 * [forms] gives an entry's spellings.
 */
fun bestHomograph(homographs: List<Homograph>, reading: String?, wordClass: WordClass? = null, forms: (Long) -> List<String>): LexiconMatch? {
    val candidates = homographs.distinctBy { it.id }
    if (candidates.isEmpty()) return null
    val wanted = reading?.let(Kana::toHiragana)
    val readingMatches = if (wanted == null) emptySet() else candidates.filter { cand ->
        Kana.toHiragana(cand.kana) == wanted || forms(cand.id).any { Kana.isKana(it) && Kana.toHiragana(it) == wanted }
    }.map { it.id }.toSet()
    val best = candidates.minWith(
        compareBy<Homograph>({ it.id !in readingMatches }, { wordClass != null && wordClass !in it.classes }, { it.jlpt == 0 }, { it.rank }, { it.id }),
    )
    return LexiconMatch(best.id, if (best.id in readingMatches) wanted!! else Kana.toHiragana(best.kana), best.jlpt, best.classes)
}

/** Splits Japanese text into words with Kuromoji (IPADIC) and matches them to the dictionary. */
/**
 * [whole] are kana verbs and adjectives, in their dictionary form, that a chapter pins an entry for
 * (StoryTools' entry pins): read as one word where the tokenizer splits them, see [keepWhole].
 */
class Reader(private val lexicon: Lexicon, private val whole: Set<String>) {
    constructor(lexicon: Lexicon) : this(lexicon, emptySet())

    /**
     * Paragraphs of words. Blank lines and single line breaks both start a new paragraph.
     * [readings] pins a word the reader gets wrong to the right one; see [words].
     */
    fun read(text: String, readings: Map<String, String> = emptyMap(), names: Set<String> = emptySet()): List<List<ReadingWord>> =
        paragraphs(text).map { words(Speech.of(it).text, readings, names) }

    /**
     * [readings] maps a word, written as the text writes it, to its reading,
     * for the odd word the reader gets wrong: 方 in あの方 is かた, not the
     * ほう of ～のほうが. A pinned word is looked up by that reading, and
     * left as it was if the dictionary doesn't have it. A pinned dictionary
     * form pins its conjugations too: 描く read かく makes 描いた かいた.
     * [names] are always names, never words: リン the guitarist, not 燐.
     */
    fun words(paragraph: String, readings: Map<String, String> = emptyMap(), names: Set<String> = emptySet()): List<ReadingWord> {
        val tokens = purposeStems(kanaNouns(loanwords(joinNames(keepWhole(Tokens.repair(tokenizer.tokenize(paragraph).map { it.morpheme() })), names), names)))
        val out = ArrayList<ReadingWord>()
        // The tokens each word was made from, for placing grammar points.
        val spans = ArrayList<IntRange>()
        var i = 0
        while (i < tokens.size) {
            val from = i
            val t = tokens[i]
            val compound = compound(tokens, i) ?: counterSounds(tokens, i) ?: counted(tokens, i) ?: greeting(tokens, i) ?: setPhrase(tokens, i) ?: ness(tokens, i)
            when {
                compound != null -> {
                    out += compound.first
                    i = compound.second
                }
                t.pos == "記号" || t.surface.none(Char::isLetterOrDigit) -> {
                    out += plain(listOf(t), WordKind.PUNCTUATION, null)
                    i++
                }
                t.isInflectingHead || comesWithout(tokens, i) || (t.isSuruNoun && tokens.getOrNull(i + 1)?.isSuru == true) -> {
                    val end = chainEnd(tokens, i + if (t.isSuruNoun) 2 else 1)
                    out += bareStem(t, tokens.getOrNull(end), end == i + 1) ?: inflected(tokens.subList(i, end), tokens.getOrNull(end))
                    i = end
                }
                t.pos == "名詞" && t.pos2 == "形容動詞語幹" -> {
                    // A na-adjective takes the copula as its conjugation (きれいだった),
                    // but plain だ or な is grammar of its own.
                    val end = chainEnd(tokens, i + 1)
                    val group = tokens.subList(i, end)
                    if (end > i + 1 && labels(group).isNotEmpty()) {
                        out += inflected(group, tokens.getOrNull(end))
                        i = end
                    } else {
                        out += content(t)
                        i++
                    }
                }
                // でも, けど and だって opening a sentence join it to the one before ("But, …"):
                // a word, though the tokenizer sometimes takes them for particles after ！.
                t.pos == "助詞" && t.base in CONJUNCTIONS && (i == 0 || tokens[i - 1].pos == "記号") -> {
                    out += content(t)
                    i++
                }
                // The そう of hearsay after a plain form (来るそうだ, 雨だそうだ) is grammar, not the word そう.
                t.pos == "助詞" || t.pos == "助動詞" || (t.pos == "動詞" && t.pos2 == "非自立") ||
                    (t.pos == "名詞" && t.pos2 == "非自立") || (t.pos == "名詞" && t.pos2 == "特殊" && t.pos3 == "助動詞語幹") ||
                    t.pos == "フィラー" || t.isAround || t.isDuring -> {
                    out += plain(listOf(t), WordKind.GRAMMAR, null)
                    i++
                }
                else -> {
                    out += content(t)
                    i++
                }
            }
            spans += from until i
        }
        val pins = DEFAULT_READINGS + readings
        val said = out.mapIndexed { w, word -> if (saidNan(word, tokens.getOrNull(spans[w].last + 1), tokens.getOrNull(spans[w].last + 2))) word.copy(reading = "なん", ruby = ruby(word.surface, "なん")) else word }
        val read = said.map { w -> if (w.surface in names) w.copy(kind = WordKind.NAME, wordId = null) else pinned(w, pins) }
        // A repair marks the token it reads: a changed verb's (できた) is its first.
        val meant = read.mapIndexed { w, word ->
            val marked = spans[w].singleOrNull() ?: spans[w].firstOrNull()?.takeIf { tokens[it].isInflectingHead }
            marked?.let(tokens::get)?.let { t -> t.sense?.let { sense(word, it, t.gloss) } } ?: handwriting(read, w)?.let { sense(word, it, null) }
                ?: dayWord(read, w, tokens.getOrNull(spans[w].last + 1))?.let { sense(word, it, null) }
                ?: onePerson(read, w, tokens.getOrNull(spans[w].last + 1))?.let { sense(word, it, null) } ?: word
        }
        return stutters(joinGrammar(withGrammar(meant, spans, tokens))).map(::learnedAs)
    }

    /**
     * [word] as the word it's learned as ([LearnedAs], #1362), when its entry is one of those: 一緒 in 一緒だね is
     * read as written, with its own entry kept for the pane's meanings, but counts as 一緒に. A changed form isn't one,
     * unless the word [LearnedAs.Word.conjugates] (よかった, 良い's past).
     * Its own entry's sense, if a repair gave one, isn't the other entry's, so it goes.
     */
    private fun learnedAs(word: ReadingWord): ReadingWord {
        if (word.kind != WordKind.WORD) return word
        val own = word.wordId ?: return word
        val learned = LearnedAs.WORDS[own] ?: return word
        if (word.conjugated && !learned.conjugates) return word
        return word.copy(wordId = learned.id, lemma = learned.spelledLike(word.surface), entry = own, sense = null, gloss = null, linePin = false)
    }

    /**
     * [word] meaning its sense with the gloss [named], as a token repair says it does (もう in もう一回 is "more").
     * A repair names a gloss rather than a number so a dictionary update can't move it to another sense
     * unnoticed: one no sense has, or more than one does, stops the build. The use shows [shown], another
     * gloss of that sense, else [named] (#861): 友達ができた is "to make (a friend)". Either must be one of
     * the sense's glosses as the dictionary writes it, or without its notes, as a chapter's gloss pin is (#775).
     */
    internal fun sense(word: ReadingWord, named: String, shown: String?): ReadingWord {
        val id = word.wordId ?: return word
        val glosses = lexicon.senseGlosses(id)
        fun choices() = glosses.withIndex().joinToString(" ") { (i, g) -> "${i + 1}. ${g.joinToString("; ")}" }
        val senses = glosses.withIndex().filter { Gloss.pinned(it.value, named) != null }
        val sense = senses.singleOrNull()
            ?: error("A token repair gives ${word.surface} ($id) the gloss \"$named\", which ${senses.size} of its senses have, not one; name one of a sense's glosses, with its notes or without them: ${choices()}")
        val gloss = shown ?: named
        if (Gloss.pinned(sense.value, gloss) == null)
            error("A token repair shows ${word.surface} ($id) as \"$gloss\", which isn't a gloss of its sense ${sense.index + 1}; show one of its glosses, with its notes or without them: ${choices()}")
        return word.copy(sense = sense.index, gloss = gloss)
    }

    /**
     * Someone's 字 (僕の字, ユキの字, 木村さんの字) is their handwriting, not a
     * character or letter. It's read here, not as a token repair, since only
     * the reader knows the cast's names (ソラ is 空 to the tokenizer).
     */
    private fun handwriting(words: List<ReadingWord>, w: Int): String? {
        val whose = words.getOrNull(w - 2) ?: return null
        if (words[w].lemma != "字" || words[w - 1].surface != "の") return null
        // The cast are named in kana and anyone else with さん: 大阪の字 is a place's name written out.
        val person = whose.kind == WordKind.NAME && (Kana.isKana(whose.surface) || whose.surface == "さん")
        return "handwriting".takeIf { person || whose.lemma in WRITERS }
    }

    /**
     * Grammar pieces side by side in the same grammar points are one tap:
     * でした, not でし and た, both explaining だ / です. Pieces of different
     * points stay apart (だっ and たら). The word keeps its first piece's
     * dictionary form (です for でした).
     */
    private fun joinGrammar(words: List<ReadingWord>): List<ReadingWord> {
        val runs = ArrayList<MutableList<ReadingWord>>()
        val newIndex = IntArray(words.size)
        words.forEachIndexed { w, word ->
            val last = runs.lastOrNull()?.last()
            if (last != null && word.kind == WordKind.GRAMMAR && last.kind == WordKind.GRAMMAR && word.grammar.isNotEmpty() && word.grammar == last.grammar) {
                runs.last() += word
            } else {
                runs += mutableListOf(word)
            }
            newIndex[w] = runs.size - 1
        }
        if (runs.size == words.size) return words
        return runs.map { run ->
            val first = run.first()
            first.copy(
                surface = run.joinToString("") { it.surface },
                reading = run.joinToString("") { it.reading },
                ruby = run.flatMap { it.ruby },
                particles = run.runningFold(0) { at, w -> at + w.surface.length }.zip(run).flatMap { (at, w) -> w.particles.map { at + it } },
                // Joined, the last word's end is no longer where a point ends inside it.
                grammar = first.grammar.map { it.copy(first = newIndex[it.first], last = newIndex[it.last], to = it.to.takeIf { _ -> runs[newIndex[it.last]].size == 1 }) },
            )
        }
    }

    /**
     * The gloss of the sense a day word (二十日, 三日) means: a count of days or a date. あと二十日 is "20 days"
     * left, not the 20th, though the dictionary gives the date first (#1023). After a month (三月三日, 十月二十日)
     * it's always the date, which a chapter's pin to the count would otherwise show (#1040); else it counts
     * after あと or もう, before ぐらい, ほど, も, だけ, 前 or 後, or straight before a verb (二日走って, 三日かかる),
     * which a date wouldn't be without に. Null where nothing says which: the dictionary's or the chapter's.
     */
    private fun dayWord(words: List<ReadingWord>, w: Int, next: Morpheme?): String? {
        val (count, date) = DAY_WORDS[words[w].surface]?.takeIf { words[w].wordId != null } ?: return null
        val before = words.getOrNull(w - 1)
        if (before?.surface?.endsWith("月") == true) return date
        val counts = before?.lemma in setOf("あと", "もう") || next?.base in AFTER_COUNT ||
            (next?.pos == "動詞" && next.pos2 == "自立")
        return count.takeIf { counts }
    }

    /**
     * The gloss of 一人's "one person" where it counts people: after もう (もう一人, one more person) or before だけ (一人だけ,
     * only one person). Its card asks "alone", as 一人で is learned as 一人 (#1362), which every other 一人 shows unless a
     * line pins it (#2023). After もう it can still be alone: もう一人じゃない is "not alone any more", もう一人で行ける "can go
     * alone now" and 僕は、もう一人だ。 "I'm alone now". Read here, as [dayWord] is, since the tokenizer gives 一 and 人 apart
     * and a token repair marks one token.
     */
    private fun onePerson(words: List<ReadingWord>, w: Int, next: Morpheme?): String? {
        if (words[w].surface !in setOf("一人", "ひとり") || words[w].wordId == null) return null
        val after = words.getOrNull(w + 1)
        val endsOnDa = next?.surface == "だ" && words.getOrNull(w + 2)?.kind.let { it == null || it == WordKind.PUNCTUATION }
        val alone = next?.surface in setOf("じゃ", "では", "で") || after?.surface?.startsWith("で") == true || endsOnDa
        val more = words.getOrNull(w - 1)?.lemma == "もう" && !alone
        return "one person".takeIf { more || next?.base == "だけ" }
    }

    /**
     * A stuttered start (ご、ごめん) is the word to come, not a word of its
     * own: it's left as plain text, neither counted nor explained. It starts
     * a sentence or follows a pause, so the も of 手も、もう is still a particle.
     */
    private fun stutters(words: List<ReadingWord>): List<ReadingWord> = words.mapIndexed { k, w ->
        val next = words.getOrNull(k + 2)
        val starts = k == 0 || words[k - 1].kind == WordKind.PUNCTUATION
        if (starts && w.kind != WordKind.PUNCTUATION && w.surface.length <= 2 && Kana.isKana(w.surface) && words.getOrNull(k + 1)?.surface == "、" &&
            next != null && next.surface.length > w.surface.length && next.surface.startsWith(w.surface)
        ) {
            ReadingWord(w.surface, w.surface, w.reading, WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby(w.surface, null)))
        } else {
            w
        }
    }

    /**
     * A verb's stem on its own at the end of a clause (終わり。, 休みは) is
     * the noun the dictionary has for it: "the end", not "ending, and…".
     */
    private fun bareStem(t: Morpheme, next: Morpheme?, alone: Boolean): ReadingWord? {
        if (!alone || t.pos != "動詞" || t.form != "連用形") return null
        val ends = next == null || (next.pos == "記号" && next.pos2 != "読点") ||
            (next.pos == "助詞" && next.base in setOf("は", "が", "も", "を", "の")) || (next.pos == "助動詞" && next.base in setOf("だ", "です"))
        if (!ends) return null
        val noun = lexicon.find(t.surface, t.readingOrSurface, WordClass.NOUN)?.takeIf { WordClass.NOUN in it.classes } ?: return null
        return plain(listOf(t), WordKind.WORD, noun.wordId).copy(lemma = t.surface, reading = noun.reading, ruby = ruby(t.surface, noun.reading))
    }

    /**
     * A verb's stem the tokenizer takes for its noun before ～に行く (送りに
     * 行く, "go to see off"): the verb, so ～に行く explains it, unless the
     * noun is a word learners know.
     */
    private fun purposeStems(tokens: List<Morpheme>): List<Morpheme> = tokens.mapIndexed { k, t ->
        val after = tokens.getOrNull(k + 2)
        if (t.pos != "名詞" || t.pos2 != "一般" || tokens.getOrNull(k + 1)?.base != "に" || after?.pos != "動詞" || after.base !in MOVING) return@mapIndexed t
        val u = I_TO_U[t.surface.last()] ?: return@mapIndexed t
        val verb = t.surface.dropLast(1) + u
        // A noun of its own is where you go (祭りに行く); only a rare one is the stem (送りに行く).
        val godan = lexicon.verbs(verb).filter { it.godan }.maxOfOrNull { it.jlpt } ?: return@mapIndexed t
        if (godan == 0 || (lexicon.find(t.surface, t.readingOrSurface, WordClass.NOUN)?.jlpt ?: 0) > 0) return@mapIndexed t
        t.copy(pos = "動詞", pos2 = "自立", pos3 = "*", form = "連用形", type = "五段", base = verb)
    }

    /**
     * Whether [word] is 何 said なん, before [next] and then [after]: before
     * だ and です, の, quoting と, って and なんて, and でも (何ですか, 何の仕事,
     * 何でもない). The tokenizer says なに everywhere but before a counter;
     * 何を, 何が, 何か and 何も are なに. It stays the word 何 (なに), "what",
     * so it's one card, not two: the dictionary's なん is the same word.
     */
    private fun saidNan(word: ReadingWord, next: Morpheme?, after: Morpheme?): Boolean {
        if (word.surface != "何" || word.kind != WordKind.WORD || word.reading != "なに" || next == null) return false
        return when {
            next.pos == "助動詞" -> next.base in setOf("だ", "です")
            next.pos != "助詞" -> false
            next.base == "で" -> after?.base == "も"
            next.base == "と" -> next.pos3 == "引用"
            else -> next.base in setOf("の", "って", "て", "でも", "じゃ")
        }
    }

    /**
     * A noun written in hiragana that the tokenizer breaks into pieces, because it only knows it in kanji:
     * 『としょかん』 comes out as と, しょ and かん. A run of hiragana pieces that spells a noun on the JLPT
     * lists, with a small ゃ, ゅ or ょ in it, is that noun. The small kana keeps it to words IPADIC splits
     * oddly; ordinary runs of kana (でも, はい) are left as the tokenizer reads them. The small kana must
     * come from a piece that isn't a particle or an ending: じゃ in じゃない and the ょ of でしょう or
     * ～ましょう are the commonest ones, and a run they make isn't a noun. Each join is kept in [joins].
     */
    /**
     * A pinned kana word in [whole] the tokenizer splits, as the one verb or adjective it is: なくなった after
     * a noun comes as なく (ない) and なった (なる). It ends in a piece that inflects, whose dictionary form
     * ends the word, and starts on a word of its own, not an ending: the なく of いなくなった is ない "not".
     */
    private fun keepWhole(tokens: List<Morpheme>): List<Morpheme> {
        if (whole.isEmpty()) return tokens
        fun starts(t: Morpheme) = t.pos !in setOf("助詞", "助動詞", "記号") && t.pos2 != "非自立" && t.pos2 != "接尾" && Kana.isKana(t.surface)
        val out = ArrayList<Morpheme>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            val end = if (!starts(tokens[i])) null else (i + 1 until minOf(tokens.size, i + 4)).firstOrNull { j ->
                val last = tokens[j]
                last.isInflectingHead && Kana.isKana(last.surface) &&
                    tokens.subList(i, j).joinToString("") { it.surface } + last.base in whole
            }
            if (end == null) {
                out += tokens[i++]
                continue
            }
            val last = tokens[end]
            val pieces = tokens.subList(i, end + 1)
            out += Morpheme(
                pieces.joinToString("") { it.surface }, last.pos, last.pos2, last.pos3, last.form, last.type,
                tokens.subList(i, end).joinToString("") { it.surface } + last.base, pieces.joinToString("") { it.readingOrSurface },
            )
            i = end + 1
        }
        return out
    }

    /** Every run of kana [kanaNouns] has made one word, with the pieces the tokenizer gave: としょかん to と・しょ・かん. */
    val joins = sortedMapOf<String, String>()

    private fun kanaNouns(tokens: List<Morpheme>): List<Morpheme> {
        fun piece(t: Morpheme) = t.pos != "記号" && t.surface.isNotEmpty() && t.surface.all { it in 'ぁ'..'ゖ' || it == 'ー' }
        val out = ArrayList<Morpheme>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            var end = i
            while (end < tokens.size && piece(tokens[end])) end++
            val stop = (end downTo i + 2).firstOrNull { stop ->
                val text = tokens.subList(i, stop).joinToString("") { it.surface }
                tokens.subList(i, stop).any { it.pos != "助詞" && it.pos != "助動詞" && it.surface.any { c -> c in "ゃゅょ" } } &&
                    lexicon.find(text, text, WordClass.NOUN)?.let { it.reading == text && it.jlpt > 0 && WordClass.NOUN in it.classes } == true
            }
            if (stop == null) {
                out += tokens[i++]
                continue
            }
            val text = tokens.subList(i, stop).joinToString("") { it.surface }
            joins[text] = tokens.subList(i, stop).joinToString("・") { it.surface }
            out += Morpheme(text, "名詞", "一般", "*", "*", "*", text, text)
            i = stop
        }
        return out
    }

    /**
     * A katakana name the tokenizer splits into pieces it knows (ナナミ as
     * ナ・ナミ): one token again, so it's read as the name it is. A name
     * straight before more katakana (ケンタカフェ, read as one unknown word,
     * or カズキー as カズ・キー) is cut at the name's end and the rest read
     * on its own; a ー or ッ drawing the name out (ケンター！) stays with it.
     * A name that starts a longer word the dictionary has (マイク, セラー,
     * ハナビ) is left alone, and so is a name the tokenizer gives whole,
     * though a shorter name starts it (ナナゴウ is not ナナ and ゴウ).
     */
    private fun joinNames(tokens: List<Morpheme>, names: Set<String>): List<Morpheme> {
        fun katakana(t: Morpheme) = t.surface.isNotEmpty() && t.surface.all { it in 'ァ'..'ヺ' || it == 'ー' }
        // As written or in hiragana: ハナビ is 花火, which the dictionary spells only はなび.
        fun isWord(text: String) = Kana.toHiragana(text).let { lexicon.find(text, it)?.reading == it || lexicon.find(it, it)?.reading == it }
        val out = ArrayList<Morpheme>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            var end = i
            while (end < tokens.size && katakana(tokens[end])) end++
            val run = tokens.subList(i, end).joinToString("") { it.surface }
            if (end - i == 1 && run in names) {
                out += tokens[i++]
                continue
            }
            val name = names.filter { it.length < run.length || (it == run && end - i > 1) }
                .filter { run.startsWith(it) }.maxByOrNull { it.length }
            // The token the name ends in, and how far the run reaches by its end.
            var last = i
            var reach = tokens[i].surface.length
            while (name != null && reach < name.length) reach += tokens[++last].surface.length
            val longer = name != null && (last + 1..end).any { stop ->
                val text = tokens.subList(i, stop).joinToString("") { it.surface }
                text != name && isWord(text)
            }
            if (name == null || longer || (reach == name.length && last == i)) {
                out += tokens[i++]
                continue
            }
            val tail = tokens[last].surface.takeLast(reach - name.length)
            val drawn = tail.isNotEmpty() && tail.all { it == 'ー' || it == 'ッ' }
            val text = if (drawn) name + tail else name
            out += Morpheme(text, "名詞", "固有名詞", "人名", "*", "*", text, text)
            if (tail.isNotEmpty() && !drawn) out += Tokens.repair(tokenizer.tokenize(tail).map { it.morpheme() })
            i = last + 1
        }
        return out
    }

    /**
     * A loanword newer than the tokenizer, which it sometimes splits into
     * pieces it does know (スマホで、 as スマ・ホ・で, though スマホで見た
     * comes whole): one token, as the tokenizer gives a word it doesn't know,
     * when the dictionary has it. The で after it is then the particle, as
     * the tokenizer reads it after any noun it knows (電話で、), not だ.
     */
    private fun loanwords(tokens: List<Morpheme>, names: Set<String>): List<Morpheme> {
        fun piece(t: Morpheme) = t.pos == "名詞" && t.surface.all { it in 'ァ'..'ヺ' || it == 'ー' } && t.surface !in names
        val out = ArrayList<Morpheme>(tokens.size)
        var i = 0
        while (i < tokens.size) {
            var end = i
            while (end < tokens.size && piece(tokens[end])) end++
            // Only a run with a piece the tokenizer shouldn't have found there (a name, a dependent noun);
            // runs of ordinary nouns are compounds, joined later.
            val stop = (end downTo i + 2).firstOrNull { stop ->
                val run = tokens.subList(i, stop)
                val text = run.joinToString("") { it.surface }
                run.any { it.pos2 == "固有名詞" || it.pos2 == "非自立" || it.unknown } &&
                    lexicon.find(text, Kana.toHiragana(text))?.reading == Kana.toHiragana(text)
            }
            if (stop == null) {
                out += tokens[i++]
                continue
            }
            val text = tokens.subList(i, stop).joinToString("") { it.surface }
            out += Morpheme(text, "名詞", "一般", "*", "*", "*", text, null, unknown = true)
            val next = tokens.getOrNull(stop)
            i = stop
            if (next != null && next.surface == "で" && next.pos == "助動詞") {
                out += Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
                i++
            }
        }
        return out
    }

    /** [word] as [readings] reads it, if it pins it and the dictionary has it with that reading. */
    private fun pinned(word: ReadingWord, readings: Map<String, String>): ReadingWord {
        val reading = readings[word.surface] ?: return conjugationPinned(word, readings)
        val match = (lexicon.find(word.surface, reading) ?: lexicon.find(word.lemma, reading))?.takeIf { it.reading == reading }
            ?: return word
        return word.copy(kind = WordKind.WORD, wordId = match.wordId, reading = reading, ruby = ruby(word.surface, reading))
    }

    /**
     * A conjugated [word] whose dictionary form [readings] pins, read the pinned way: 描いた as かいた for 描く read
     * かく, and 描き方 ("how to") as かきかた (#1422).
     */
    private fun conjugationPinned(word: ReadingWord, readings: Map<String, String>): ReadingWord {
        if (word.kind != WordKind.WORD || word.lemma == word.surface) return word
        val reading = readings[word.lemma] ?: return word
        val match = lexicon.find(word.lemma, reading)?.takeIf { it.reading == reading } ?: return word
        // The kanji the two share keep the pinned reading; the kana after them are read as written, and a ～方 after them かた.
        val stem = word.lemma.takeWhile { !Kana.isKana(it.toString()) }
        val lemmaTail = Kana.toHiragana(word.lemma.drop(stem.length))
        val tail = word.surface.removePrefix(stem)
        val howTo = "how to" in word.conjugation && tail.endsWith("方")
        val kana = if (howTo) tail.dropLast(1) else tail
        if (stem.isEmpty() || tail == word.surface || kana.isEmpty() || !Kana.isKana(kana) || !reading.endsWith(lemmaTail)) return word
        val surfaceReading = reading.dropLast(lemmaTail.length) + Kana.toHiragana(kana) + if (howTo) "かた" else ""
        return word.copy(wordId = match.wordId, reading = surfaceReading, ruby = ruby(word.surface, surfaceReading))
    }

    /**
     * Where a point starts in [word], [at] characters in by its tokens: where
     * one token is both the word and its form (話せる, 行け), after what it
     * shares with its dictionary form (話す, 行く), so the word itself isn't
     * counted as the grammar.
     */
    private fun from(word: ReadingWord, at: Int): Int =
        if (at == 0 && word.kind == WordKind.WORD && word.conjugated) word.surface.commonPrefixWith(word.lemma).length else at

    private fun withGrammar(words: List<ReadingWord>, spans: List<IntRange>, tokens: List<Morpheme>): List<ReadingWord> {
        val wordOf = IntArray(tokens.size)
        spans.forEachIndexed { w, span -> for (k in span) wordOf[k] = w }
        // A set phrase or compound read whole (いってきます) has no grammar inside it.
        val whole = words.indices.filter { words[it].kind == WordKind.WORD && words[it].lemma == words[it].surface && spans[it].count() > 1 }.toSet()
        // How far into word [w] its tokens before [until] reach, in characters.
        fun reach(w: Int, until: Int) = (spans[w].first until until).sumOf { tokens[it].surface.length }.coerceAtMost(words[w].surface.length)
        val found = Grammar.find(tokens).map { m ->
            val first = wordOf[m.start]
            val last = wordOf[m.end - 1]
            // A word of 敬語 is the point whole (おります, 申します), not a form after its stem (#1168).
            val at = when {
                m.point.id in WHOLE_WORD_POINTS -> reach(first, m.start)
                // A form of the word starts where it leaves its dictionary form: the こ of 行こう, not its う (#1757).
                m.point.id in FORM_POINTS && m.start > spans[first].first -> reach(first, m.start) - changedTail(tokens[m.start - 1])
                else -> from(words[first], reach(first, m.start))
            }
            GrammarUse(m.point, first, last, from = at, to = reach(last, m.end).takeIf { it < words[last].surface.length })
        }
            .filterNot { it.first == it.last && it.first in whole }
        // A bare stem is there for what follows it, so it joins that point: 見 in 見に行く, 暑く in 暑くなる.
        val stems = words.indices.filter { words[it].stem }.toSet()
        val joined = found.map { u ->
            // The stem is the word it belongs to, so the point still starts after it.
            if (u.first - 1 in stems && found.none { o -> u.first - 1 in o.first..o.last }) u.copy(first = u.first - 1, from = words[u.first - 1].surface.length) else u
        }
        // The tokenizer takes a う verb's potential for a verb of its own (話せる), so no pattern finds it.
        val potential = grammarPoint("potential")!!
        val uses = (
            joined + words.indices.filter { w ->
                "potential" in words[w].conjugation && joined.none { it.point == potential && w in it.first..it.last }
            }.map { w ->
                // It ends where the word's next point starts: け in 弾けて is "can", て is ～て.
                val from = from(words[w], 0)
                GrammarUse(potential, w, w, from = from, to = joined.filter { it.first == w && it.from > from }.minOfOrNull { it.from })
            }
            ).sortedBy { it.first }
        return words.mapIndexed { w, word ->
            val mine = uses.filter { w in it.first..it.last }
            when {
                // A comma inside a point (だけでは、ありません) isn't part of it.
                word.kind == WordKind.PUNCTUATION -> word
                // しれない in ～かもしれない is part of the point, not a word to learn.
                mine.any { it.point.id == "kamoshirenai" } && word.lemma in setOf("しれる", "知れる") ->
                    word.copy(kind = WordKind.GRAMMAR, wordId = null, grammar = mine)
                mine.isNotEmpty() -> word.copy(grammar = mine)
                word.conjugated && !word.stem -> phrase(word)
                // A noun the tokenizer files with grammar but no point explains is a word: 日 in 休みの日, 物 in 中の物.
                word.kind == WordKind.GRAMMAR && word.surface.any(::isKanji) &&
                    (tokens[spans[w].first].pos3 == "副詞可能" || word.lemma in WORD_NOUNS) ->
                    lexicon.find(word.lemma, word.reading)?.let { word.copy(kind = WordKind.WORD, wordId = it.wordId) } ?: word
                // 方 that no point explains is ほう, "direction, side", a word: after の (駅の方に, 山の方を見た) and after
                // an adjective or verb (大きい方を取った, the bigger one) alike. Comparing (～のほうが, ～たほうがいい) has a point,
                // and 方 read かた (あの方, 作り方) isn't grammar here.
                word.kind == WordKind.GRAMMAR && word.surface in setOf("方", "ほう") ->
                    lexicon.find("方", "ほう")?.let { word.copy(kind = WordKind.WORD, wordId = it.wordId, reading = it.reading, ruby = ruby(word.surface, it.reading)) } ?: word
                // ころ in kana (子供のころ, "when I was a kid") is the word 頃, as it is in kanji.
                word.kind == WordKind.GRAMMAR && word.surface == "ころ" ->
                    lexicon.find("頃", "ころ")?.let { word.copy(kind = WordKind.WORD, wordId = it.wordId) } ?: word
                else -> word
            }
        }
    }

    /**
     * A conjugated word no grammar point explains, as a set phrase when the
     * dictionary has it whole: いらっしゃいませ is "welcome", not a form of
     * いらっしゃる.
     */
    private fun phrase(word: ReadingWord): ReadingWord {
        val match = lexicon.find(word.surface, word.reading) ?: return word
        return word.copy(lemma = word.surface, wordId = match.wordId, reading = match.reading, conjugation = emptyList(), ruby = ruby(word.surface, match.reading))
    }

    /** An interjection and the polite ending the dictionary has with it as one phrase: ありがとうございます. */
    private fun greeting(tokens: List<Morpheme>, start: Int): Pair<ReadingWord, Int>? {
        if (tokens[start].pos != "感動詞") return null
        var end = start + 1
        while (end < tokens.size && tokens[end].pos == "助動詞") end++
        for (stop in end downTo start + 2) {
            val group = tokens.subList(start, stop)
            val text = group.joinToString("") { it.surface }
            val match = lexicon.find(text, group.joinToString("") { it.readingOrSurface }) ?: continue
            return plain(group, WordKind.WORD, match.wordId).copy(reading = match.reading, ruby = ruby(text, match.reading)) to stop
        }
        return null
    }

    /**
     * An everyday set phrase the tokenizer splits or misreads, as its
     * dictionary entry: ただいま (not ただ + いま before ！), いってきます (not a
     * form of 言う), もしもし (not もしも + し), お大事に (not お + 大事 + に),
     * あけましておめでとう (not 開ける, "open", and おめでとう), and そうですね
     * (not そう + です + ね) where そう is the adverb, not the ～そう of
     * おいしそうですね.
     */
    private fun setPhrase(tokens: List<Morpheme>, start: Int): Pair<ReadingWord, Int>? {
        for (phrase in SET_PHRASES) {
            if (phrase in ADVERB_PHRASES && tokens[start].pos != "副詞") continue
            var end = start
            var text = ""
            while (end < tokens.size && text.length < phrase.length) text += tokens[end++].surface
            if (text != phrase || end == start) continue
            val whole = SHORT_PHRASES[phrase] ?: phrase
            val match = lexicon.find(whole, Kana.toHiragana(whole)) ?: continue
            val reading = match.reading.removeSuffix(whole.removePrefix(phrase))
            return plain(tokens.subList(start, end), WordKind.WORD, match.wordId).copy(reading = reading, ruby = ruby(phrase, reading)) to end
        }
        return null
    }

    /** A run of nouns the dictionary knows as one word (図書館員, 魔導士), longest first. */
    private fun compound(tokens: List<Morpheme>, start: Int): Pair<ReadingWord, Int>? {
        val first = tokens[start]
        if (!(first.pos == "名詞" || first.pos == "接頭詞") || first.pos2 == "数") return null
        var end = start
        while (end < tokens.size && end - start < MAX_COMPOUND &&
            (tokens[end].pos == "名詞" || (end == start && tokens[end].pos == "接頭詞")) &&
            tokens[end].pos2 != "数" && tokens[end].pos2 != "非自立" &&
            // ～中 and ごろ are grammar after a noun (仕事中, not the entry 仕事中), and 半 after an hour is half past (五時半).
            !tokens[end].isDuring && !tokens[end].isAround && !(tokens[end].surface == "半" && tokens.getOrNull(end - 1)?.isCounter == true) &&
            // 一番上 is 一番 and 上, as 一番下 is (#968): two words already learned, not the entry 一番上.
            !(end > start && tokens[end].surface in setOf("上", "下") && tokens[end - 1].surface == "一番")
        ) {
            end++
        }
        for (stop in end downTo start + 2) {
            val group = tokens.subList(start, stop)
            val text = group.joinToString("") { it.surface }
            val reading = group.joinToString("") { it.readingOrSurface }
            val match = lexicon.find(text, reading) ?: continue
            // The tokenizer reads unfamiliar compounds piece by piece (魔導士 as ま・しるべ・し),
            // so the dictionary's reading wins.
            return plain(group, WordKind.WORD, match.wordId).copy(reading = match.reading, ruby = ruby(text, match.reading)) to stop
        }
        return null
    }

    /**
     * An adjective's stem and the suffix さ, "-ness", as the noun the dictionary has for them: 高さ "height",
     * 寒さ "coldness" (#1068). Null where it has none (楽しさ): the stem is then the adjective, and さ the
     * suffix (see [content]). よさそう and なさそう are the "looks" point's, not -ness.
     */
    private fun ness(tokens: List<Morpheme>, start: Int): Pair<ReadingWord, Int>? {
        val stem = tokens[start]
        val sa = tokens.getOrNull(start + 1) ?: return null
        if (stem.pos != "形容詞" || stem.form != "ガル接続" || !sa.isNess) return null
        if (tokens.getOrNull(start + 2)?.let { it.pos2 == "接尾" && it.base == "そう" } == true) return null
        val text = stem.surface + sa.surface
        val reading = stem.readingOrSurface + sa.readingOrSurface
        val match = lexicon.find(text, reading, WordClass.NOUN)?.takeIf { it.reading == reading } ?: return null
        return plain(tokens.subList(start, start + 2), WordKind.WORD, match.wordId).copy(ruby = ruby(text, reading)) to start + 2
    }

    /**
     * A number with its counter that's a word of its own: a dictionary word
     * whose reading isn't its pieces read in turn (一つ, 二人, 一回, 六本,
     * 二十歳). Others (三時, 三人, 五百円) are read a piece at a time, so you
     * learn 三 and 時 rather than every pair, and so is one whose only entry
     * is archaic: 二十年 is にじゅうねん, not はたとせ (#1017). An hour is always read that
     * way, the number taking the sound it has before 時 (九時 is 九 read く
     * and 時), so 九 is learned rather than a word for each hour.
     */
    private fun counted(tokens: List<Morpheme>, start: Int): Pair<ReadingWord, Int>? {
        if (!tokens[start].isNumber || tokens.getOrNull(start - 1)?.isNumber == true) return null
        var end = start
        while (end < tokens.size && tokens[end].isNumber) end++
        if (tokens.getOrNull(end)?.isCounter == true) end++
        if (end == start + 1 || tokens[end - 1].isMinute) return null
        val group = tokens.subList(start, end)
        val text = group.joinToString("") { it.surface }
        if (text.any(Char::isDigit)) return null
        // The tokenizer reads each piece on its own (二人 as に・にん), which is
        // exactly what these words don't do, so the dictionary's reading wins.
        val pieces = Kana.toHiragana(group.joinToString("") { it.readingOrSurface })
        // 一日 is two words: the 1st of a month after one (九月一日, ついたち), else "one day" (いちにち),
        // read as its pieces but a word to learn all the same.
        if (text == "一日") {
            val month = tokens.getOrNull(start - 1)?.let { it.surface.endsWith("月") && it.surface.length > 1 } == true
            val day = lexicon.find(text, if (month) "ついたち" else "いちにち") ?: return null
            return plain(group, WordKind.WORD, day.wordId).copy(reading = day.reading, ruby = ruby(text, day.reading)) to end
        }
        val match = lexicon.find(text, null)?.takeIf { it.reading != pieces && !lexicon.archaic(it.wordId) } ?: return null
        if (group.size == 2 && group[1].surface == "時" && match.reading.endsWith("じ")) {
            val number = content(group[0])
            val said = match.reading.dropLast(1)
            return number.copy(reading = said, ruby = ruby(number.surface, said)) to start + 1
        }
        return plain(group, WordKind.WORD, match.wordId).copy(reading = match.reading, ruby = ruby(text, match.reading)) to end
    }

    /**
     * A number and its counter read a piece at a time, each with the sound they take together ([CounterSounds],
     * #1213), so the counter is learned once rather than a word for each number. Minutes, as an hour is (#1096): the
     * number takes the sound it has before 分 (六分 is 六 read ろっ), and 分 is the word "minute", read ふん or ぷん
     * after it (五十分 is 五, 十 read じゅっ and 分 read ぷん), so 一分 isn't いちぶ, "one tenth". The tokenizer's 分の
     * before a number, the fraction (三分の一), is a different token. And any other counter whose sound changes after
     * the number before it, which the tokenizer reads plain (何本 is 何 and 本 read ぼん, #1211; 十階 is 十 read じゅっ
     * and 階, #1258). A pair the dictionary has as a word of its own (六本, 一回) is left to [counted], which reads it
     * whole, except after 何 (何階 is 何 and 階, as 何本 is). Each piece is looked up as the tokenizer reads it (本 ほん),
     * so it's the counter's own entry.
     */
    private fun counterSounds(tokens: List<Morpheme>, i: Int): Pair<ReadingWord, Int>? {
        val t = tokens[i]
        val next = tokens.getOrNull(i + 1)
        val prev = tokens.getOrNull(i - 1)
        val said = when {
            t.isNumber && next?.isMinute == true -> CounterSounds.of(t.surface, "分")?.first ?: return null
            t.isMinute -> prev?.takeIf { it.isNumber }?.let { CounterSounds.of(it.surface, "分")?.second ?: "ふん" } ?: return null
            next != null && next.isCounter && next.surface != "分" && changes(t, next) && (t.surface == "何" || counted(tokens, i) == null) ->
                CounterSounds.of(t.surface, next.surface)!!.first
            prev != null && t.isCounter && t.surface != "分" && changes(prev, t) -> CounterSounds.of(prev.surface, t.surface)!!.second
            else -> return null
        }
        return content(t).copy(reading = said, ruby = ruby(t.surface, said)) to i + 1
    }

    /**
     * Whether number [n] (or 何) and [counter] change each other's sound, and [n] is read with its own sound, so the
     * pair's can stand in for it. 何 before a counter is always なん, though the tokenizer sometimes has なに (何杯).
     */
    private fun changes(n: Morpheme, counter: Morpheme): Boolean =
        (n.surface == "何" || n.isNumber && Kana.toHiragana(n.readingOrSurface) == CounterSounds.sound(n.surface)) &&
            CounterSounds.changes(n.surface, counter.surface)

    /** 分 counting minutes after a number written in kanji. */
    private val Morpheme.isMinute get() = surface == "分" && isCounter && readingOrSurface in setOf("ふん", "ぷん")

    /** 来る after ～ないで, "come without doing": a verb of its own, though the tokenizer takes it for ～てくる's. */
    private fun comesWithout(tokens: List<Morpheme>, i: Int): Boolean =
        tokens[i].pos == "動詞" && tokens[i].base in setOf("くる", "来る") && tokens.getOrNull(i - 1)?.base == "で" &&
            tokens.getOrNull(i - 2)?.base == "ない"

    /** Where the conjugation attached to a verb or adjective at [from] - 1 ends. */
    private fun chainEnd(tokens: List<Morpheme>, from: Int): Int {
        var i = from
        while (i < tokens.size) {
            val t = tokens[i]
            val prev = tokens[i - 1]
            val attaches = when {
                t.pos == "助動詞" -> true
                t.pos == "動詞" && t.pos2 == "接尾" -> true
                t.pos == "助詞" && t.pos2 == "接続助詞" && t.base in CONNECTIVES -> true
                t.pos == "助詞" && t.pos2 == "並立助詞" && t.base == "たり" -> true
                // 忘れちゃいます: the tokenizer cuts ちゃ and い off, where 忘れちゃいました it keeps whole.
                t.isShrunkTe && prev.pos == "動詞" && tokens.getOrNull(i + 1)?.let { it.pos == "動詞" && it.pos2 == "非自立" && it.base == "いる" } == true &&
                    tokens.getOrNull(i + 2)?.let { it.pos == "助動詞" && it.base == "ます" } == true -> true
                comesWithout(tokens, i) -> false
                t.pos == "動詞" && t.pos2 == "非自立" ->
                    prev.base in setOf("て", "で", "ば") || t.base in CONTRACTIONS || (t.base == "いる" && prev.isShrunkTe)
                // The tokenizer sometimes takes ちゃう for a verb of its own (帰っちゃう).
                t.pos == "動詞" && t.base in CONTRACTIONS -> prev.form == "連用タ接続"
                t.pos == "形容詞" && t.pos2 == "非自立" -> true
                t.pos == "名詞" && t.base == "そう" && (t.pos3 == "助動詞語幹" || t.pos2 == "接尾") ->
                    prev.form.startsWith("連用") || prev.form == "ガル接続"
                t.isHowTo -> prev.pos == "動詞" && prev.form == "連用形"
                else -> false
            }
            if (!attaches) break
            i++
            // ～方 makes a noun: nothing after it is the verb's.
            if (t.isHowTo) break
        }
        return i
    }

    private fun inflected(group: List<Morpheme>, after: Morpheme?): ReadingWord {
        val head = group[0]
        val suru = head.isSuruNoun && group.getOrNull(1)?.isSuru == true
        val lemma = if (suru) head.surface else head.base
        val reading = if (suru) head.readingOrSurface else baseReading(head)
        val id = if (suru) {
            lexicon.find(head.surface + "する", reading + "する") ?: lexicon.find(head.surface, reading)
        } else {
            lexicon.find(head.base, reading, WordClass.of(head))
        }?.wordId
        val word = ReadingWord(
            surface = group.joinToString("") { it.surface },
            lemma = if (suru) lemma + "する" else lemma,
            reading = group.joinToString("") { it.readingOrSurface },
            kind = WordKind.WORD,
            wordId = id,
            conjugation = labels(group, after),
            ruby = group.flatMap { ruby(it.surface, it.readingOrSurface) },
            particles = particles(group),
        )
        if (suru || !head.type.startsWith("一段")) return word
        val (verb, verbText) = potential(head.base, reading) ?: return word
        val potential = word.copy(lemma = verbText, wordId = verb.wordId, conjugation = (listOf("potential") + word.conjugation).distinct())
        // Read as that verb's potential: 弾ける as ひける, not はじける.
        val stem = reading.dropLast(1)
        val wanted = verb.reading.dropLast(1) + (U_TO_E[verb.reading.last()] ?: return potential)
        if (stem == wanted || verbText == "来る" || !potential.reading.startsWith(stem)) return potential
        val read = wanted + potential.reading.removePrefix(stem)
        val headRead = wanted + head.readingOrSurface.removePrefix(stem)
        return potential.copy(reading = read, ruby = ruby(head.surface, headRead) + group.drop(1).flatMap { ruby(it.surface, it.readingOrSurface) })
    }

    /**
     * The う verb an ichidan verb [base], read [reading], is the potential form
     * of, with its spelling: 話す for 話せる, since the tokenizer takes 話せる
     * and 行ける for verbs of their own. Null when there's no such verb, or
     * when the dictionary has [base] as a verb with a meaning of its own (売れる
     * sells well, 開ける opens). A verb usually written in kana but written
     * here in kanji is the potential: 行ける is "can go", not いける "to be good at".
     */
    private fun potential(base: String, reading: String): Pair<LexiconMatch, String>? {
        // 来れる, the spoken potential of 来る ("can come"), the one irregular verb with one.
        if (base == "来れる" || base == "これる") return lexicon.find("来る", "くる")?.let { it to "来る" }
        // しれる of ～かもしれない is grammar, not "can know".
        if (base == "しれる" || base == "知れる") return null
        val godan = godanOf(base) ?: return null
        val read = godanOf(reading) ?: return null
        val verbs = lexicon.verbs(godan).filter { it.godan }
        // An entry has one kana of its own, but a pinned reading may be another of its readings (描く read かく).
        val godanReading = DEFAULT_READINGS[godan]?.takeIf { r -> verbs.any { Kana.toHiragana(it.kana) == r } } ?: read
        val verb = verbs.firstOrNull { Kana.toHiragana(it.kana) == godanReading } ?: return null
        val own = lexicon.verbs(base).filter { Kana.toHiragana(it.kana) == reading }
        // A rare verb of its own loses to a common verb's potential: a story's 休めない is "can't rest", not 休める "to rest something".
        val rare = verb.jlpt > 0 && own.all { it.jlpt == 0 || it.jlpt < verb.jlpt - 2 }
        if (!rare && own.any { !it.potential && !(it.usuallyKana && base.any(::isKanji)) }) return null
        return LexiconMatch(verb.id, godanReading) to godan
    }

    private fun content(t: Morpheme): ReadingWord {
        // Numbers written in kanji (三, 百, 何) and counters (時, 円, 人) are words to learn; digits aren't.
        // Katakana the tokenizer doesn't know is a name, unless the dictionary has it: a loanword newer than
        // the tokenizer (スマホ). Cast names are read as names before this. A suffix (さん) is part of a name,
        // but not a na-adjective the tokenizer takes for one: 好き in ゲーム好き？, "like games?", is the word.
        // Nor is the そう of いつもそう, nor a verb's すぎ standing alone, nor the -ness of 静かさ: that さ is the
        // suffix's own entry, not 差 "difference" (#1068).
        val newWord = t.unknown && Kana.isKana(t.surface) && lexicon.find(t.surface, t.surface) != null
        val name = t.pos2 == "固有名詞" && !newWord || (t.isNumber && t.surface.any(Char::isDigit)) ||
            (t.pos == "名詞" && t.pos2 == "接尾" && !t.isCounter && !t.isNess && t.pos3 !in setOf("形容動詞語幹", "助動詞語幹")) ||
            (t.unknown && Kana.isKana(t.surface) && !newWord)
        val match = if (t.unknown && name) null else lexicon.find(t.base, t.readingOrSurface, if (t.isNess) WordClass.SUFFIX else WordClass.of(t))
        // The tokenizer files some everyday words as names (毎日 the newspaper, 日本 the country, カレー a place before a comma):
        // a word on the JLPT lists is a word. In katakana that holds for places only, so a cast name stays a name.
        val word = t.pos2 == "固有名詞" && (t.surface.any(::isKanji) || (t.pos3 == "地域" && Kana.isKana(t.surface))) && (match?.jlpt ?: 0) > 0
        return plain(listOf(t), if (name && !word) WordKind.NAME else WordKind.WORD, match?.wordId)
    }

    private fun plain(group: List<Morpheme>, kind: WordKind, id: Long?): ReadingWord {
        val surface = group.joinToString("") { it.surface }
        return ReadingWord(
            surface = surface,
            lemma = if (group.size == 1) group[0].base else surface,
            reading = group.joinToString("") { it.readingOrSurface },
            kind = kind,
            wordId = id,
            conjugation = emptyList(),
            ruby = if (kind == WordKind.PUNCTUATION) listOf(Ruby(surface, null)) else group.flatMap { ruby(it.surface, it.readingOrSurface) },
            particles = particles(group),
        )
    }

    /**
     * Where in [group]'s text a は or へ is said "wa" or "e", as the particle
     * is: a token ending in one that the tokenizer pronounces ending in ワ or
     * エ (は on its own, こんばんは, 実は). The particle always ends its token.
     */
    private fun particles(group: List<Morpheme>): List<Int> {
        val out = ArrayList<Int>()
        var at = 0
        for (t in group) {
            at += t.surface.length
            val said = t.pronunciation?.lastOrNull()
            when (t.surface.last()) {
                'は' -> if (said == 'ワ') out += at - 1
                'へ' -> if (said == 'エ') out += at - 1
            }
        }
        return out
    }

    companion object {
        private const val MAX_COMPOUND = 4
        private val CONNECTIVES = setOf("て", "で", "ば", "ながら", "つつ")
        private val CONJUNCTIONS = setOf("でも", "けど", "だけど", "だって")

        /** Whose 字 is their handwriting, beside the cast and anyone named: see [handwriting]. */
        private val WRITERS = setOf("僕", "私", "俺", "彼", "彼女", "母", "父", "お母さん", "お父さん", "子供", "生徒", "先生", "友達")
        /**
         * Nouns the tokenizer sometimes files as dependent (grammar) nouns, though they're words: 日 in 最後の日です,
         * 物 in 大事な物. Kanji only: kana もの with no point (寝るものだ) stays grammar.
         */
        private val WORD_NOUNS = setOf("日", "物")

        /** [StoryReadings.EVERYDAY]'s readings, read unless a chapter pins them otherwise (see [words]). */
        val DEFAULT_READINGS = StoryReadings.EVERYDAY.mapValues { it.value.kana }

        /** Day words, each with the glosses of its senses that count days and name a date ([dayWord]). */
        private val DAY_WORDS = mapOf(
            "二日" to ("two days" to "2nd day of the month"), "三日" to ("three days" to "3rd day of the month"),
            "四日" to ("four days" to "4th day of the month"), "五日" to ("five days" to "5th day of the month"),
            "六日" to ("six days" to "6th day of the month"), "七日" to ("seven days" to "7th day of the month"),
            "八日" to ("eight days" to "8th day of the month"), "九日" to ("nine days" to "9th day of the month"),
            "十日" to ("ten days" to "10th day of the month"), "二十日" to ("20 days" to "20th day of the month"),
        )

        /** What after a day word makes it a count of days: 二十日ぐらい, 三日も, 十日前. */
        private val AFTER_COUNT = setOf("ぐらい", "くらい", "ほど", "も", "だけ", "前", "後", "以上")

        /** Verbs of going or coming that a purpose (～に行く) goes with. */
        private val MOVING = setOf("行く", "来る", "帰る", "戻る", "出る", "出かける")
        private val I_TO_U = mapOf('い' to 'う', 'き' to 'く', 'し' to 'す', 'ち' to 'つ', 'に' to 'ぬ', 'び' to 'ぶ', 'み' to 'む', 'り' to 'る', 'ぎ' to 'ぐ')

        private val SET_PHRASES = listOf(
            "あけましておめでとうございます", "あけましておめでとう",
            "お大事に", "もしもし", "ただいま", "おかえりなさい", "おかえり", "いってきます", "いってらっしゃい",
            "そうですね",
        )

        /** Set phrases read whole only when they start with an adverb, as そうですね does, not おいしそうですね. */
        private val ADVERB_PHRASES = setOf("そうですね")

        /** Set phrases friends say short, which the dictionary has only whole: あけましておめでとう(ございます). */
        private val SHORT_PHRASES = mapOf("あけましておめでとう" to "あけましておめでとうございます")
        private val CONTRACTIONS = setOf("ちゃう", "じゃう", "ちまう", "とく", "てる", "でる")
        private val U_TO_E by lazy { E_TO_U.entries.associate { it.value to it.key } }
        private val E_TO_U = mapOf('え' to 'う', 'け' to 'く', 'せ' to 'す', 'て' to 'つ', 'ね' to 'ぬ', 'べ' to 'ぶ', 'め' to 'む', 'れ' to 'る', 'げ' to 'ぐ')

        /** The う verb whose potential [text] would be: 話せる to 話す. Null when it can't be one. */
        private fun godanOf(text: String): String? {
            if (text.length < 2 || !text.endsWith("る")) return null
            val u = E_TO_U[text[text.length - 2]] ?: return null
            return text.dropLast(2) + u
        }

        /** Loading the IPADIC dictionary takes a moment, so it happens once, on first use. */
        internal val tokenizer: Tokenizer by lazy { Tokenizer() }

        /**
         * What a conjugated word's attached pieces do, in order and without
         * repeats. [after] is what follows the word, if anything.
         */
        internal fun labels(group: List<Morpheme>, after: Morpheme? = null): List<String> {
            val out = LinkedHashSet<String>()
            val head = group[0]
            val rest = group.drop(1)
            val chain = rest.joinToString("") { it.surface }
            // A bare なきゃ or なくちゃ is "must" where it ends the clause (もう行かなきゃ。),
            // and "if not" before more of it (行かなきゃわからない).
            val unless = CONTRACTED_MUST.any { chain.endsWith(it) } && after != null &&
                after.pos != "記号" && after.pos2 != "終助詞" && after.base !in MUST_AFTER
            if (unless) out += listOf("negative", "conditional (if)")
            if (MUST.any { chain.contains(it) } && !unless) out += "must"
            for ((i, t) in rest.withIndex()) {
                val next = rest.getOrNull(i + 1)
                when {
                    "must" in out && t.base in setOf("ない", "ば", "なる", "いける", "ぬ", "ん", "ちゃ", "て", "は") &&
                        MUST.any { chain.contains(it) } -> {}
                    t.pos == "動詞" && t.pos2 == "接尾" -> when (t.base) {
                        "させる", "せる", "す", "さす" -> out += "causative"
                        // On る verbs (and 来る) it's "can": 食べられる, and 食べれる in speech.
                        "れる", "られる" -> (if (i == 0) head else rest[i - 1]).let { prev ->
                            out += if (prev.pos2 != "接尾" && (prev.type.startsWith("一段") || prev.type.startsWith("カ変"))) "potential" else "passive"
                        }
                    }
                    t.pos == "助動詞" -> when (t.base) {
                        "ます" -> out += "polite"
                        "ない", "ぬ", "ん" -> out += "negative"
                        "た", "だ" -> when {
                            // The copula だ (of na-adjectives) only matters in だろう; its past comes from た.
                            t.type != "特殊・タ" -> if (t.form.startsWith("未然") && next?.base == "う") out += "probably"
                            t.form == "仮定形" -> out += "conditional (if/when)"
                            else -> out += "past"
                        }
                        "たい" -> out += "want to"
                        "う", "よう" -> (if (i == 0) head else rest[i - 1]).let { prev ->
                            when {
                                // だろう and でしょう
                                prev.form.startsWith("未然") && prev.base in setOf("だ", "です") -> {}
                                // An adjective's or a negative's presumptive: 高かろう, 行かなかろう.
                                prev.pos == "形容詞" || (prev.pos == "助動詞" && prev.base in setOf("ない", "たい")) -> out += "probably"
                                else -> out += "volitional (let's)"
                            }
                        }
                        "まい" -> out += "negative volitional"
                        "です" -> {
                            out += "polite"
                            if (t.form.startsWith("未然") && next?.base == "う") out += "probably"
                        }
                        "らしい" -> out += "seems"
                    }
                    t.pos == "助詞" -> when (t.base) {
                        "て", "で" -> when {
                            next == null -> out += "te-form"
                            // ～てた, ～ていた with the い dropped.
                            next.pos == "助動詞" && next.type == "特殊・タ" -> out += "ongoing or resulting state"
                        }
                        "ば" -> out += "conditional (if)"
                        "ちゃ", "じゃ" -> if (next?.base == "いる") out += "completely or regrettably"
                        "ながら" -> out += "while"
                        "つつ" -> out += "while"
                        "たり" -> out += "things like"
                    }
                    t.pos == "動詞" && (t.pos2 == "非自立" || t.base in CONTRACTIONS) -> {
                        // The い of ちゃいます is the ちゃ's, not ～ている.
                        val meaning = if (t.base == "いる" && (if (i == 0) head else rest[i - 1]).isShrunkTe) null else AUXILIARY_VERBS[t.base]
                        if (meaning != null) out += meaning
                        if (t.form.startsWith("命令") && t.base != "くださる") out += "imperative"
                    }
                    t.pos == "形容詞" && t.pos2 == "非自立" -> when (t.base) {
                        "やすい" -> out += "easy to"
                        "にくい", "づらい" -> out += "hard to"
                        "ほしい" -> out += "want someone to"
                    }
                    t.pos == "名詞" && t.base == "そう" -> out += "looks like"
                    t.isHowTo -> out += "how to"
                }
            }
            if (head.form.startsWith("命令")) out.add("imperative")
            if (rest.isEmpty()) {
                when {
                    head.pos == "形容詞" && head.form == "連用テ接続" -> out += "adverb (-ly)"
                    head.pos == "形容詞" && head.form == "ガル接続" -> out += "stem"
                    head.pos == "動詞" && head.form == "連用形" -> out += "stem (continuing)"
                }
            }
            return out.toList()
        }

        private val MUST = listOf("なければなら", "なければいけ", "なくてはなら", "なくてはいけ", "なきゃ", "なくちゃ")
        private val CONTRACTED_MUST = listOf("なきゃ", "なくちゃ")
        /** Words after a bare なきゃ that still make it "must": ～なきゃいけない, ～なきゃだめ. */
        private val MUST_AFTER = setOf("いける", "なる", "だめ", "ダメ", "駄目")

        /** Points that are a word itself, not a form of it: none of the word is left out of them as its stem. */
        private val WHOLE_WORD_POINTS = setOf("keigo")

        /**
         * Points that are a form of the word, which the tokenizer splits into a changed stem and an ending (行こ|う,
         * 行け|ば, 行か|れる): they start where the word leaves its dictionary form, as the potential and imperative,
         * one token each, do. An ending added to a stem (～て, ～た, ～ない, ～ます) starts at the ending.
         */
        private val FORM_POINTS = setOf("volitional", "you-to-omou", "ba", "passive", "causative")

        /**
         * How many characters at the end of stem token [t] its form changed from the dictionary form: the vowel
         * of a う verb (行こ, 行か, 行け), what a る verb adds (食べよ, 食べれ; 食べ adds nothing), what する
         * and 来る put after their first kana (しよ, すれ, 来よ; する's さ and し whole), and an adjective's けれ (高けれ).
         */
        private fun changedTail(t: Morpheme): Int = when {
            t.pos !in setOf("動詞", "形容詞", "助動詞") -> 0
            t.form.startsWith("仮定形") -> if (t.surface.endsWith("けれ")) 2 else 1
            t.type.startsWith("五段") -> 1
            // される and させる share nothing with する, so they're the form whole; しよう is よう, as 来よう is.
            t.type.startsWith("サ変") && !t.form.startsWith("未然ウ") -> t.surface.length
            t.type.startsWith("サ変") || t.type.startsWith("カ変") -> t.surface.length - 1
            t.type.startsWith("一段") -> if (t.form.startsWith("未然ウ")) 1 else 0
            else -> 0
        }.coerceIn(0, t.surface.length)

        private val AUXILIARY_VERBS = mapOf(
            "いる" to "ongoing or resulting state",
            "おる" to "ongoing (humble)",
            "ある" to "has been done",
            "おく" to "in advance",
            "とく" to "in advance",
            "しまう" to "completely or regrettably",
            "ちゃう" to "completely or regrettably",
            "じゃう" to "completely or regrettably",
            "ちまう" to "completely or regrettably",
            "みる" to "try",
            "くる" to "toward now",
            "いく" to "from now on",
            "もらう" to "get someone to",
            "いただく" to "get someone to (humble)",
            "くれる" to "for me",
            "くださる" to "please",
            "あげる" to "for someone",
            "やる" to "for someone",
            "てる" to "ongoing or resulting state",
            "でる" to "ongoing or resulting state",
        )

        /**
         * The reading of a conjugated word's dictionary form, from the reading of
         * its conjugated stem: 読ん (よん) and 読む give よむ. Only used to choose
         * between homographs, so an occasional miss (来る) does no harm.
         */
        internal fun baseReading(t: Morpheme): String {
            val reading = t.readingOrSurface
            if (t.surface == t.base) return reading
            val common = t.surface.commonPrefixWith(t.base).length
            val surfaceTail = t.surface.length - common
            if (surfaceTail > reading.length) return reading
            return reading.dropLast(surfaceTail) + Kana.toHiragana(t.base.substring(common))
        }

        /**
         * Furigana for one written piece: kana in the spelling is matched against
         * the reading so only the kanji get a reading above them (食べ -> 食[た]べ).
         */
        fun ruby(surface: String, reading: String): List<Ruby> {
            if (!surface.any(::isKanji)) return listOf(Ruby(surface, null))
            val runs = ArrayList<Pair<String, Boolean>>()
            for (c in surface) {
                val kanji = isKanji(c)
                if (runs.isNotEmpty() && runs.last().second == kanji) {
                    runs[runs.size - 1] = runs.last().first + c to kanji
                } else {
                    runs += c.toString() to kanji
                }
            }
            val pattern = runs.joinToString("", "^", "$") { (text, kanji) ->
                if (kanji) "(.+?)" else "(" + Regex.escape(Kana.toHiragana(text)) + ")"
            }
            val match = Regex(pattern).find(Kana.toHiragana(reading)) ?: return listOf(Ruby(surface, reading))
            return runs.mapIndexed { i, (text, kanji) -> Ruby(text, if (kanji) match.groupValues[i + 1] else null) }
        }

        private fun isKanji(c: Char) = c in '一'..'鿿' || c in '㐀'..'䶿' || c == '々'
    }
}

/** [token] as a [Morpheme], its IPADIC features named. */
internal fun Token.morpheme(): Morpheme {
    val unknown = baseForm == "*"
    return Morpheme(
        surface = surface,
        pos = partOfSpeechLevel1,
        pos2 = partOfSpeechLevel2,
        pos3 = partOfSpeechLevel3,
        form = conjugationForm,
        type = conjugationType,
        base = if (unknown) surface else baseForm,
        reading = reading.takeIf { it != "*" },
        unknown = unknown,
        pronunciation = pronunciation.takeIf { it != "*" },
    )
}

/** The ちゃ or じゃ of ～ちゃう and ～じゃう, which the tokenizer cuts off before い in ～ちゃいます. */
internal val Morpheme.isShrunkTe: Boolean get() = pos == "助詞" && pos2 == "接続助詞" && base in setOf("ちゃ", "じゃ")

/** The suffix さ of 寒さ, "-ness", as the tokenizer gives it. */
internal val Morpheme.isNess: Boolean get() = surface == "さ" && pos == "名詞" && pos2 == "接尾" && pos3 == "特殊"

/** The 方 of ～方 ("how to"), as the tokenizer gives it after a verb's stem (行き方) and [Tokens] splits it off (作り方). */
internal val Morpheme.isHowTo: Boolean get() = pos == "名詞" && pos2 == "接尾" && base == "方" && Kana.toHiragana(readingOrSurface) == "かた"
