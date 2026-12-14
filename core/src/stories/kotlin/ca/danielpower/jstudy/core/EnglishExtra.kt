package ca.danielpower.jstudy.core

/**
 * Lines whose English may say more than their Japanese (#2106): details the word allowance couldn't fit, moved
 * into the translation. A heuristic for a person to read through, never a problem or a warning of the check's:
 * natural differences in translation are fine, and only a reader can tell them apart.
 */
object EnglishExtra {
    /** A chapter's sentence, [number] counting from 1 as they're written in the chapter. */
    data class Line(val chapter: String, val number: Int, val japanese: String, val english: String, val words: List<ReadingWord>) {
        val story get() = chapter.substringBefore('/')
    }

    enum class Signal { QUOTE, NAME, LENGTH }

    data class Hit(val line: Line, val signal: Signal, val detail: String)

    /** A line is long when its English has this many times its story's usual words a mora… */
    const val TIMES = 1.6

    /** …and this many words more than that usual rate would give it, so はい "Yes, that's right." passes. */
    const val OVER = 5

    /**
     * …and this many of its words are ones nothing on the line glosses: a long translation whose every word is
     * there is only wordy.
     */
    const val UNSAID = 2

    /**
     * Every hit, in the lines' order. [glosses] are a word's dictionary glosses, [cast] the romaji of everyone in any
     * story's cast ([castName]), and [names] names.json.
     */
    fun find(lines: List<Line>, glosses: (ReadingWord) -> List<String>, cast: Set<String>, names: Map<String, String>): List<Hit> {
        val usual = lines.groupBy { it.story }.mapValues { (_, own) -> usual(own) }
        return lines.flatMap { line ->
            val new = newNames(line, glosses, cast, names)
            listOfNotNull(
                outsideQuote(line)?.let { Hit(line, Signal.QUOTE, it) },
                new.takeIf { it.isNotEmpty() }?.let { Hit(line, Signal.NAME, it.joinToString()) },
                tooLong(line, glosses, usual.getValue(line.story))?.let { Hit(line, Signal.LENGTH, it) },
            )
        }
    }

    /**
     * The English outside the quotation marks of a line whose Japanese is all one quote: who's saying it, or what
     * they do meanwhile ("A message from Yuki: …").
     */
    fun outsideQuote(line: Line): String? {
        if (!QUOTED.matches(Speech.of(line.japanese).text)) return null
        val outside = line.english.replace(SPOKEN, " ").trim()
        return outside.takeIf { it != line.english.trim() && it.any(Char::isLetter) }
    }

    /** The median English words a mora over [lines]. */
    fun usual(lines: List<Line>): Double {
        val rates = lines.mapNotNull { l -> morae(l.words).takeIf { it > 0 }?.let { english(l.english).size.toDouble() / it } }.sorted()
        return if (rates.isEmpty()) 0.0 else (rates[(rates.size - 1) / 2] + rates[rates.size / 2]) / 2
    }

    private fun tooLong(line: Line, glosses: (ReadingWord) -> List<String>, usual: Double): String? {
        val count = english(line.english).size
        val expected = usual * morae(line.words)
        if (count < expected * TIMES || count - expected < OVER) return null
        val unsaid = unsaid(line, glosses).takeIf { it.size >= UNSAID } ?: return null
        return "$count words for ${morae(line.words)} morae, about ${Math.round(expected)} usual; unsaid: ${unsaid.joinToString()}"
    }

    /**
     * The words of [line]'s English, grammar's and the lightest verbs aside, that no word of the line reads or
     * glosses as. Loose on purpose: any sense of a word covers it.
     */
    fun unsaid(line: Line, glosses: (ReadingWord) -> List<String>): List<String> {
        val said = line.words.filter { it.kind != WordKind.PUNCTUATION }
        val romaji = fold(said.joinToString("") { Romaji.of(it.reading.ifEmpty { it.surface }) })
        val meant = said.flatMap { glosses(it) }.flatMap { g -> english(g).map { it.value.lowercase() } }.toSet()
        return english(line.english).map { it.value.lowercase().removeSuffix("'s").removeSuffix("’s") }.filter { word ->
            val base = IRREGULAR[word] ?: word
            // A contraction is a pronoun or an auxiliary.
            word !in LIGHT && '\'' !in word && '’' !in word && !(base.length >= 3 && fold(base) in romaji) &&
                meant.none { it == base || it.length >= 3 && base.length >= 3 && (base.startsWith(it.dropLast(1)) || it.startsWith(base.dropLast(1))) }
        }.distinct()
    }

    /** The morae read in [words]: a kana each, small ゃ ゅ ょ and vowels going with the one before. */
    fun morae(words: List<ReadingWord>): Int =
        words.filter { it.kind != WordKind.PUNCTUATION }.sumOf { w -> w.reading.ifEmpty { w.surface }.count { Kana.isKana(it.toString()) && it !in SMALL } }

    /** [text]'s English words, with where each starts. */
    private fun english(text: String): List<MatchResult> = WORD.findAll(text).toList()

    /**
     * The capitalized words of [line]'s English that nothing in its Japanese accounts for: not a word's reading in
     * romaji or its dictionary gloss, not a name names.json gives it, nor anyone in a cast. A sentence's first word is
     * capitalized whatever it is, so only a name names.json knows from elsewhere counts there.
     */
    fun newNames(line: Line, glosses: (ReadingWord) -> List<String>, cast: Set<String>, names: Map<String, String>): List<String> {
        val candidates = english(line.english).mapNotNull { m ->
            val word = m.value.removeSuffix("'s").removeSuffix("’s")
            if (word.length < 2 || !word[0].isUpperCase() || word.substringBefore('\'').substringBefore('’') in COMMON) return@mapNotNull null
            if (fold(word) in cast) return@mapNotNull null
            if (opens(line.english, m.range.first) && names.values.none { word in nameIn(it) }) return@mapNotNull null
            word
        }
        if (candidates.isEmpty()) return emptyList()
        val said = line.words.filter { it.kind != WordKind.PUNCTUATION }
        val romaji = fold(said.joinToString("") { Romaji.of(it.reading.ifEmpty { it.surface }) })
        val meant = buildSet {
            for (w in said) for (g in glosses(w)) addAll(english(g).map { fold(it.value) })
            for ((japanese, about) in names) if (japanese in line.japanese) addAll(nameIn(about).map(::fold))
        }
        fun known(part: String) = part in cast || part in meant || (part.length >= 3 && part in romaji) ||
            // Japanese from Japan, Canadian from Canada.
            meant.any { it.length >= 4 && part.startsWith(it.dropLast(1)) }
        return candidates.filter { word ->
            val name = fold(word)
            // Split at a hyphen too, so Okada-san is 岡田 and さん.
            !known(name.replace("-", "")) && !name.split('-').all { it in HONORIFICS || known(it) }
        }.distinct()
    }

    /** Whether a word at [at] opens a sentence or a quote. */
    private fun opens(text: String, at: Int): Boolean {
        val before = text.substring(0, at).trimEnd()
        val bare = before.trimEnd('"', '“', '\'', '‘', '(')
        return bare.isEmpty() || bare.length < before.length && (bare.last().isWhitespace() || bare.last() in "—(") ||
            bare.trimEnd('"', '”', '’', ')').lastOrNull()?.let { it in ".!?…:—" } == true
    }

    /** The name a names.json line starts with: "Narita, Tokyo's main…" is Narita. */
    private fun nameIn(about: String): List<String> =
        english(about.substringBefore(',').substringBefore(':').substringBefore('(').substringBefore(';')).map { it.value }.filter { it[0].isUpperCase() && it !in ARTICLES }

    /** A cast member's name, as a chapter's `meets` writes it and reads ([words]), in romaji as English spells it. */
    fun castName(written: String, words: List<ReadingWord>): Set<String> {
        val own = words.filter { it.surface !in TITLES }
        return setOfNotNull(
            ENGLISH[written],
            own.joinToString("") { Romaji.of(it.reading.ifEmpty { it.surface }) }.takeIf { it.isNotEmpty() }?.let(::fold),
        )
    }

    /** Lowercased, long vowels short and hyphens kept: ゆうた is yuuta here and Yuta in English. */
    fun fold(word: String): String = word.lowercase().replace("'", "").replace("’", "")
        .replace("ou", "o").replace("oo", "o").replace("uu", "u").replace("ee", "e").replace("aa", "a")

    /** The hits as a file to read through: a count a story, then each story's lines. */
    fun report(hits: List<Hit>): String = buildString {
        appendLine("# Lines whose English may say more than the Japanese")
        appendLine()
        appendLine("A heuristic to read through (#2106), not a problem: many of these are fine translations.")
        appendLine("QUOTE is English outside the quotation marks, where the Japanese is all one quote. NAME is a capitalized word nothing in the line accounts for. LENGTH is English at least $TIMES times")
        appendLine("its story's usual words a mora and $OVER words over, with $UNSAID or more words nothing on the line glosses (unsaid).")
        appendLine()
        appendLine("| Story | Lines | QUOTE | NAME | LENGTH |")
        appendLine("| --- | --- | --- | --- | --- |")
        val stories = hits.groupBy { it.line.story }
        fun row(label: String, own: List<Hit>) =
            appendLine("| $label | ${own.distinctBy { it.line }.size} | ${Signal.entries.joinToString(" | ") { s -> own.count { it.signal == s }.toString() }} |")
        for ((story, own) in stories) row(story, own)
        row("All", hits)
        for ((story, own) in stories) {
            appendLine()
            appendLine("## $story")
            appendLine()
            for ((line, both) in own.groupBy { it.line }) {
                appendLine("- ${line.chapter} line ${line.number}: ${both.joinToString("; ") { "${it.signal} ${it.detail}" }}")
                appendLine("  - ${line.japanese}")
                appendLine("  - ${line.english}")
            }
        }
    }

    /** [tools]' chapters' hits, the stories in path order and then as listed. */
    fun of(tools: StoryTools): List<Hit> {
        val written = StorySource.sentences(tools.root)
        val lines = tools.catalog.chapters.flatMap { (_, c) ->
            val id = c.story.id
            val read = tools.text.getValue(id).flatMap { p -> sentenceRanges(p).map { p.slice(it) } }
            // Lined up as written, which the check holds the reader to (page-sentences); the writing keeps the speaker.
            read.zip(c.story.translations).mapIndexed { i, (words, english) ->
                Line(id, i + 1, written[id]?.getOrNull(i) ?: words.joinToString("") { it.surface }, english, words)
            }
        }
        val cast = tools.catalog.chapters.flatMap { (_, c) ->
            val read = tools.castNames[StoryText.castId(c.story.id)].orEmpty()
            c.meets.zip(read).flatMap { (m, words) -> castName(m.name, words) }
        }.toSet()
        val glosses = HashMap<Long, List<String>>()
        return find(
            lines,
            { w -> listOfNotNull(w.entry, w.wordId).flatMap { id -> glosses.getOrPut(id) { tools.lexicon.senseGlosses(id).flatten() } } },
            cast,
            StorySource.names(tools.root),
        )
    }

    private val WORD = Regex("""\p{L}+(?:['’\-]\p{L}+)*|\d+""")

    private const val SMALL = "ゃゅょぁぃぅぇぉゎャュョァィゥェォヮ"

    private val ARTICLES = setOf("A", "An", "The")

    /** English that Japanese says with its grammar, or not at all. */
    private val LIGHT = (
        "a an the i you he she it we they me him her us them my your his its our their this that these those there here " +
            "is am are was were be been being do does did done have has had will would can could may might must should shall " +
            "not no yes and or but so if then than as at by for from in into of off on onto out over to up down with without " +
            "about just very too also again still even now ever never already really quite some any all every each one two " +
            "what who when where why how which lot more most much many little bit get got getting go going went come came " +
            "make made take took put want used able oh ah well"
        ).split(" ").toSet()

    private val IRREGULAR = mapOf(
        "wrote" to "write", "sat" to "sit", "lay" to "lie", "lying" to "lie", "stood" to "stand", "held" to "hold",
        "saw" to "see", "felt" to "feel", "told" to "tell", "said" to "say", "knew" to "know", "thought" to "think",
        "found" to "find", "gave" to "give", "ran" to "run", "ate" to "eat", "drank" to "drink", "slept" to "sleep",
        "bought" to "buy", "brought" to "bring", "heard" to "hear", "met" to "meet", "sang" to "sing", "broke" to "break",
        "broken" to "break",
    )

    private val HONORIFICS = setOf("san", "kun", "chan", "sama", "sensei")

    private val QUOTED = Regex("""[「『][^「」『』]*[」』]""")

    private val SPOKEN = Regex("""["“].*["”]""")

    private val TITLES = setOf("さん", "くん", "ちゃん", "様", "先生", "店長")

    /** Cast names whose English isn't their romaji. */
    private val ENGLISH = mapOf("アレックス" to "alex", "ジョイ" to "joy", "ルカ" to "luka", "ロクゴウ" to "rokugo", "ナナゴウ" to "seven")

    /** Capitalized words that add nothing: I, and how people are addressed or cry out. */
    private val COMMON = setOf(
        "I", "OK", "Okay", "Mr", "Ms", "Mrs", "Dr", "Mom", "Dad", "Mum", "Grandma", "Grandpa", "Granny", "Gran",
        "Auntie", "Aunt", "Uncle", "Sir", "Ma'am", "Sensei", "Number", "Oh", "Ah", "Uh", "Um", "Hey", "TV", "God",
    )
}
