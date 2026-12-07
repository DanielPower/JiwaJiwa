package ca.danielpower.jstudy.core

/**
 * Repairs to tokens the tokenizer gets wrong in everyday speech, before the
 * reader puts them into words. Each is a pattern IPADIC misreads the same way
 * every time, so a story can be written naturally rather than around it. The
 * repairs themselves are the lists in TokenRepairs.kt; this is how they're
 * applied, and the tokenizer helpers some of them use.
 */
internal object Tokens {
    /**
     * Tries [TokenRepairs.SPLIT_REPAIRS] at each token, then, if none fits, [TokenRepairs.WORD_REPAIRS]: the first
     * that fits wins, so a list's order matters. Each repair looks at the tokens as the tokenizer gave them.
     * [fired] hears of each repair that changed something, for the test that every repair fires on its example.
     */
    fun repair(tokens: List<Morpheme>, fired: ((Repair<*>) -> Unit)? = null): List<Morpheme> {
        val out = ArrayList<Morpheme>(tokens.size + 2)
        // One window for the whole paragraph, moved along it, so a token costs no allocation of its own.
        val w = Window(tokens)
        while (w.i < tokens.size) {
            val split = first(TokenRepairs.SPLIT_REPAIRS, w, fired)
            if (split != null) {
                out += split.tokens
                w.i += split.replaces
                continue
            }
            out += first(TokenRepairs.WORD_REPAIRS, w, fired) ?: w.t
            w.i++
        }
        return out
    }

    /** What the first of [repairs] that fits at [w] makes of it, or null when none does. */
    private fun <R : Any> first(repairs: List<Repair<R>>, w: Window, fired: ((Repair<*>) -> Unit)?): R? {
        var k = 0
        while (k < repairs.size) {
            val r = repairs[k++]
            val result = r.apply(w) ?: continue
            fired?.invoke(r)
            return result
        }
        return null
    }

    /**
     * [t], a noun such as 作り方, as the verb's stem and 方, when what comes
     * before 方 is a stem: the tokenizer reads it as one before ます. Null when it isn't (夕方, 両方).
     */
    internal fun howTo(t: Morpheme): List<Morpheme>? {
        val stem = t.surface.dropLast(1)
        val tokens = Reader.tokenizer.tokenize(stem + "ます").map { it.morpheme() }
        val verb = tokens.firstOrNull()?.takeIf { it.surface == stem && it.pos == "動詞" && it.form == "連用形" } ?: return null
        if (tokens.getOrNull(1)?.base != "ます") return null
        val reading = t.readingOrSurface.dropLast(2)
        return listOf(verb.copy(reading = reading), Morpheme("方", "名詞", "接尾", "特殊", "*", "*", "方", "カタ"))
    }

    /**
     * Set phrases the dictionary has as words of their own, which the tokenizer splits into their pieces
     * (お願い, し and ます; 一緒 and に): each spelling with its reading, the part of speech it's read as, and
     * when it's that phrase, given the tokens before and after it. A phrase is one token from here on, so
     * no grammar point finds its pieces.
     */
    private class Phrase(
        val spellings: Map<String, String>,
        val pos: String,
        val pos2: String = "一般",
        val fits: (prev: Morpheme?, next: Morpheme?) -> Boolean = { _, _ -> true },
    ) {
        val longest = spellings.keys.maxOf { it.length }
        val starts = spellings.keys.map { it.first() }.toSet()
    }

    /** Words before which 一人で is one person and で (一人で十分, one is enough), not "alone". */
    private val ENOUGH = setOf("十分", "充分", "じゅうぶん", "足りる", "たりる")

    private val PHRASES = listOf(
        Phrase(mapOf("よろしくお願いします" to "よろしくおねがいします", "よろしくおねがいします" to "よろしくおねがいします"), "感動詞", "*"),
        Phrase(mapOf("お願いします" to "おねがいします", "おねがいします" to "おねがいします"), "感動詞", "*"),
        Phrase(mapOf("一緒に" to "いっしょに", "いっしょに" to "いっしょに"), "副詞"),
        Phrase(mapOf("すぐに" to "すぐに"), "副詞"),
        // "Someone", but not 誰 and かな, "I wonder who" (誰かな), nor 誰 and the か of a question inside a sentence
        // before 分からない (誰か分からない, "I don't know who"). Before 分かる (誰か分かる人, someone who knows) or 知る
        // (誰か知ってる？) it's asked both ways, so it stays "someone".
        Phrase(mapOf("誰か" to "だれか", "だれか" to "だれか"), "名詞", "代名詞") { _, next ->
            next?.surface !in setOf("な", "なあ", "なぁ", "しら") && !(next?.base in setOf("分かる", "わかる") && next?.form == "未然形")
        },
        // "Alone", but "with one person" before 十分 (一人で十分), and part of a bigger number after one (十一人で,
        // eleven people).
        Phrase(mapOf("一人で" to "ひとりで", "ひとりで" to "ひとりで"), "副詞") { prev, next -> prev?.isNumber != true && next?.base !in ENOUGH },
        // "If you like", opening a sentence as an offer (or after もし or もしも); after a noun (天気が良かったら) it's 良い's
        // "if it's good".
        Phrase(mapOf("良かったら" to "よかったら", "よかったら" to "よかったら"), "副詞") { prev, _ ->
            prev == null || prev.pos == "記号" || prev.surface in setOf("もし", "もしも")
        },
        Phrase(mapOf("男の人" to "おとこのひと", "女の人" to "おんなのひと"), "名詞"),
    )

    /** The phrases in [PHRASES] by their first character, so a token that can't start one costs a lookup. */
    private val PHRASE_STARTS: Map<Char, List<Phrase>> =
        PHRASES.flatMap { p -> p.starts.map { it to p } }.groupBy({ it.first }, { it.second })

    /** The phrase in [PHRASES] at [i], as one token, and how many tokens it replaces. */
    internal fun phrase(tokens: List<Morpheme>, i: Int): Pair<Morpheme, Int>? {
        val candidates = tokens[i].surface.firstOrNull()?.let { PHRASE_STARTS[it] } ?: return null
        for (p in candidates) {
            var end = i
            val text = StringBuilder()
            while (end < tokens.size && text.length < p.longest && text.toString() !in p.spellings) text.append(tokens[end++].surface)
            val reading = p.spellings[text.toString()] ?: continue
            if (end - i < 2 || !p.fits(tokens.getOrNull(i - 1), tokens.getOrNull(end))) continue
            return Morpheme(text.toString(), p.pos, p.pos2, "*", "*", "*", text.toString(), reading) to end - i
        }
        return null
    }

    /** Nouns ending in 中 read ちゅう or じゅう that aren't a noun and ～中, though they look it. */
    private val NOT_DURING = setOf("真っ最中", "世界中央")

    /**
     * [t], a noun such as 仕事中 or 一日中, as the noun and ～中 ("during", "all through"), when
     * what comes before 中 is a word of two characters or more: 途中, 夢中 and 集中 are words of their own.
     */
    internal fun during(t: Morpheme): List<Morpheme>? {
        val head = t.surface.dropLast(1)
        val said = Kana.toHiragana(t.readingOrSurface)
        val end = when {
            said.endsWith("ちゅう") -> "ちゅう"
            said.endsWith("じゅう") -> "じゅう"
            else -> return null
        }
        if (head.length < 2 || t.surface in NOT_DURING) return null
        val tokens = Reader.tokenizer.tokenize(head).map { it.morpheme() }
        if (tokens.any { it.pos != "名詞" }) return null
        return tokens + Morpheme("中", "名詞", "接尾", "副詞可能", "*", "*", "中", end)
    }

    /** [t], a noun such as 急ぎ, as the verb's stem it is, when the tokenizer reads it as one before ます. */
    internal fun stem(t: Morpheme): Morpheme? {
        val tokens = Reader.tokenizer.tokenize(t.surface + "ます").map { it.morpheme() }
        val verb = tokens.firstOrNull()?.takeIf { it.surface == t.surface && it.pos == "動詞" && it.form == "連用形" } ?: return null
        return verb.takeIf { tokens.getOrNull(1)?.base == "ます" }?.copy(reading = t.readingOrSurface)
    }

    /** [t], a ～て the tokenizer reads as an adverb (並べて), as the verb's stem and て, as it reads them before よ. */
    internal fun teForm(t: Morpheme): List<Morpheme>? {
        val tokens = Reader.tokenizer.tokenize(t.surface + "よ").map { it.morpheme() }
        val verb = tokens.firstOrNull()?.takeIf { it.pos == "動詞" && it.form == "連用形" } ?: return null
        val te = tokens.getOrNull(1)?.takeIf { it.base == "て" && it.pos == "助詞" && verb.surface + it.surface == t.surface } ?: return null
        return listOf(verb, te)
    }

    /**
     * [t], a name of two nouns joined by の (山の上, a surname), as the two nouns and the の they are in
     * everyday speech, "on top of the hill". Null unless each side is one ordinary noun on its own.
     */
    internal fun nounsOfName(t: Morpheme): List<Morpheme>? {
        if (t.pos2 != "固有名詞") return null
        val at = t.surface.indexOf('の')
        if (at < 1 || at == t.surface.length - 1) return null
        fun noun(text: String) = Reader.tokenizer.tokenize(text).map { it.morpheme() }.singleOrNull()
            ?.takeIf { it.pos == "名詞" && it.pos2 == "一般" && it.surface == text }
        val head = noun(t.surface.substring(0, at)) ?: return null
        val tail = noun(t.surface.substring(at + 1)) ?: return null
        return listOf(head, Morpheme("の", "助詞", "連体化", "*", "*", "*", "の", "の"), tail)
    }

    /** Whether the tokenizer's dictionary reads [word] whole as an adjective (赤い, 黄色い). */
    internal fun isAdjective(word: String): Boolean =
        Reader.tokenizer.tokenize(word).map { it.morpheme() }.singleOrNull()?.let { it.pos == "形容詞" && it.base == word } == true
}

/** The tokens around [t], the one at [i], as a repair sees them. */
internal class Window(val tokens: List<Morpheme>) {
    var i = 0
    val t: Morpheme get() = tokens[i]
    val prev: Morpheme? get() = tokens.getOrNull(i - 1)
    val before: Morpheme? get() = tokens.getOrNull(i - 2)
    val next: Morpheme? get() = tokens.getOrNull(i + 1)
    val after: Morpheme? get() = tokens.getOrNull(i + 2)

    /** The token [offset] from [t], or null past either end. */
    fun at(offset: Int): Morpheme? = tokens.getOrNull(i + offset)
}

/** [tokens] in place of the [replaces] tokens from the window's. */
internal class Replacement(val tokens: List<Morpheme>, val replaces: Int)

internal infix fun List<Morpheme>.replacing(count: Int) = Replacement(this, count)

/**
 * One repair: [name] says what it reads, [example] is a sentence it fires on (a test checks it does), and
 * [apply] gives what it makes of a window, or null when it doesn't fit there.
 */
internal class Repair<R : Any>(val name: String, val example: String, val apply: Window.() -> R?) {
    override fun toString() = name
}
