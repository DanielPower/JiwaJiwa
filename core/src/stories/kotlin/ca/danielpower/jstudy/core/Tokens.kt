package ca.danielpower.jstudy.core

/**
 * Repairs to tokens the tokenizer gets wrong in everyday speech, before the
 * reader puts them into words. Each is a pattern IPADIC misreads the same way
 * every time, so a story can be written naturally rather than around it.
 * ReaderTrapsTest has an example of each.
 */
internal object Tokens {
    /** Verbs a quote goes with. */
    private val SAYING = setOf("言う", "聞く", "思う", "話す", "書く")

    /** Nouns ending in 方 read かた that aren't a verb's stem and ～方, though they look it. */
    private val NOT_HOW_TO = setOf("仕方")

    /**
     * [t], a noun such as 作り方, as the verb's stem and 方, when what comes
     * before 方 is a stem: the tokenizer reads it as one before ます. Null when it isn't (夕方, 両方).
     */
    private fun howTo(t: Morpheme): List<Morpheme>? {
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
    private fun phrase(tokens: List<Morpheme>, i: Int): Pair<Morpheme, Int>? {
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
    private fun during(t: Morpheme): List<Morpheme>? {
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
    private fun stem(t: Morpheme): Morpheme? {
        val tokens = Reader.tokenizer.tokenize(t.surface + "ます").map { it.morpheme() }
        val verb = tokens.firstOrNull()?.takeIf { it.surface == t.surface && it.pos == "動詞" && it.form == "連用形" } ?: return null
        return verb.takeIf { tokens.getOrNull(1)?.base == "ます" }?.copy(reading = t.readingOrSurface)
    }

    /**
     * [t], a name of two nouns joined by の (山の上, a surname), as the two nouns and the の they are in
     * everyday speech, "on top of the hill". Null unless each side is one ordinary noun on its own.
     */
    private fun nounsOfName(t: Morpheme): List<Morpheme>? {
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
    private fun isAdjective(word: String): Boolean =
        Reader.tokenizer.tokenize(word).map { it.morpheme() }.singleOrNull()?.let { it.pos == "形容詞" && it.base == word } == true

    fun repair(tokens: List<Morpheme>): List<Morpheme> {
        val out = ArrayList<Morpheme>(tokens.size + 2)
        var i = 0
        while (i < tokens.size) {
            val split = split(tokens, i)
            if (split != null) {
                out += split.first
                i += split.second
                continue
            }
            out += word(tokens[i], tokens.getOrNull(i - 1), tokens.getOrNull(i + 1), tokens.getOrNull(i - 2), tokens.getOrNull(i + 2))
            i++
        }
        return out
    }

    /** A token read as the wrong word, given the tokens around it. */
    private fun word(t: Morpheme, prev: Morpheme?, next: Morpheme?, before: Morpheme?, after: Morpheme?): Morpheme = when {
        // 行っ(た) is 行く, "went", far more often than 行う, "carried out", which the tokenizer sometimes picks.
        t.base == "行う" && t.surface == "行っ" -> t.copy(base = "行く", reading = "いっ", type = "五段・カ行促音便")
        // 勝っ(たら) is 勝つ, "win", not 勝る, "surpass", which the tokenizer picks opening a sentence.
        t.base == "勝る" && t.surface == "勝っ" -> t.copy(base = "勝つ", reading = "かっ", type = "五段・タ行")
        // 早く standing alone (早く起きた, 早く！) is the adverb, "early, soon", a word of its own, not just 早い's
        // く: but not before て, ない, なる and the rest, which make it 早い's form (早くない).
        t.surface in setOf("早く", "はやく") && t.pos == "形容詞" && t.form == "連用テ接続" &&
            next?.base !in setOf("て", "ない", "ある", "なる", "は", "も") ->
            Morpheme(t.surface, "副詞", "一般", "*", "*", "*", t.surface, "はやく")
        // 間 after の (二人の間, 夏休みの間) is あいだ, "between, during", not ま, "room, pause".
        t.surface == "間" && t.pos == "名詞" && t.pos2 == "一般" && t.readingOrSurface == "ま" && prev?.surface == "の" && prev.pos == "助詞" ->
            t.copy(reading = "あいだ")
        // 後 after の (仕事の後で) is あと; the tokenizer says のち.
        t.surface == "後" && t.pos2 == "非自立" -> t.copy(reading = "あと")
        // 下 after の before で (机の下で) is した, "under", not the written もと, "under someone's guidance", and its で is
        // "at", not だ.
        t.surface == "下" && t.pos2 == "非自立" && prev?.surface == "の" && next?.surface == "で" ->
            t.copy(pos2 = "一般", pos3 = "*", reading = "した")
        t.surface == "で" && t.pos == "助動詞" && prev?.surface == "下" && prev.pos2 == "非自立" && before?.surface == "の" ->
            Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
        // で after a count (二人で、, 三日で終わる, 一回では) is the particle, "as, in, with", not だ's ～て: a count is
        // how something is done, not what something is.
        t.surface == "で" && t.pos == "助動詞" && prev?.isCounter == true && before?.isNumber == true ->
            Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
        // 方 after あの, この, その or どの is a person (あの方), not ～のほう.
        t.surface == "方" && prev?.pos == "連体詞" && prev.base in setOf("あの", "この", "その", "どの") ->
            t.copy(pos2 = "一般", pos3 = "*", reading = "かた")
        // いい standing alone (すごい！いい！) is "good", not the stem of 言う, and so is いい before です (はい！いいですよ！)
        // or じゃん and じゃない (いいじゃん！): a verb's stem never takes either.
        t.surface == "いい" && t.base == "いう" &&
            (((prev == null || prev.pos == "記号") && (next == null || next.pos == "記号" || next.pos2 == "終助詞")) ||
                next?.base == "です" || next?.surface?.startsWith("じゃ") == true) ->
            Morpheme("いい", "形容詞", "自立", "*", "基本形", "形容詞・イイ", "いい", "いい")
        // よし standing alone (よし、行こう！) is "all right!", not old-fashioned よい.
        t.surface == "よし" && t.pos == "形容詞" && (prev == null || prev.pos == "記号") && (next == null || next.pos == "記号") ->
            Morpheme("よし", "感動詞", "*", "*", "*", "*", "よし", "よし")
        // ない straight after は, も or が (ことはない, お金もない) is the adjective "there isn't", not the negative
        // ending, but ではない and じゃない are "isn't".
        t.pos == "助動詞" && t.base == "ない" && prev?.pos == "助詞" && prev.surface in setOf("は", "も", "が") && before?.base != "で" ->
            t.copy(pos = "形容詞", pos2 = "自立", type = "形容詞・アウオ段")
        // すぎ after a stem (大きすぎ！, 練習しすぎ) is ～すぎる cut short, not the noun 過ぎ.
        t.surface == "すぎ" && t.pos == "名詞" && prev != null &&
            ((prev.pos == "形容詞" && prev.form == "ガル接続") || (prev.pos == "動詞" && prev.form == "連用形")) ->
            Morpheme("すぎ", "動詞", "非自立", "*", "連用形", "一段", "すぎる", "すぎ")
        // あれ that isn't asked or cried out on its own (あれ、ビール？, a table's あれ) is "that one", not "huh?" (あれ？).
        t.surface == "あれ" && t.pos == "感動詞" && next?.surface !in setOf("？", "！", "?", "!", "っ") ->
            Morpheme("あれ", "名詞", "代名詞", "一般", "*", "*", "あれ", "あれ")
        // あれ asked after a pause (…あれ？) is "huh?", not ある's old command "be!".
        t.surface == "あれ" && t.pos == "動詞" && t.base == "ある" && t.form.startsWith("命令") &&
            next?.surface in setOf("？", "！", "?", "!") ->
            Morpheme("あれ", "感動詞", "*", "*", "*", "*", "あれ", "あれ")
        // あれ ending a statement (昔から、ずっとあれ。) is "that", not ある's old command "be!", which casual speech never uses.
        t.surface == "あれ" && t.pos == "動詞" && t.base == "ある" && t.form.startsWith("命令") &&
            next?.surface !in setOf("？", "！", "?", "!") ->
            Morpheme("あれ", "名詞", "代名詞", "一般", "*", "*", "あれ", "あれ")
        // あの on its own, with nothing before or after it (a table's あの), is "that", not the "um" of a pause, and so is
        // あの before an adjective (あの黒いかばん, あの大きな店): a pause comes before what's said, not inside it.
        t.surface == "あの" && t.pos == "フィラー" && ((prev == null && next == null) || next?.pos in setOf("形容詞", "連体詞")) ->
            Morpheme("あの", "連体詞", "*", "*", "*", "*", "あの", "あの")
        // そう with nothing it could attach to before it (…そう。, いつもそう) is the adverb, "so, like that", not ～そう's
        // "looks like", and after a plain form (高いそうです, 来るそうな) it's what you heard, ～そうだ: "looks like" takes a
        // stem (高そう, 来そう).
        t.surface == "そう" && t.pos == "名詞" && t.pos2 == "接尾" && (prev == null || prev.pos in setOf("記号", "副詞")) ->
            Morpheme("そう", "副詞", "助詞類接続", "*", "*", "*", "そう", "そう")
        t.surface == "そう" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.form == "基本形" && prev.pos in setOf("形容詞", "動詞", "助動詞") ->
            t.copy(pos2 = "特殊")
        // 半 after a counter (一時間半, 五時半) is the word "half", which the tokenizer sometimes files as a suffix.
        t.surface == "半" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.isCounter == true -> t.copy(pos2 = "一般", pos3 = "*")
        // 中 after a counted stretch of time (一日中, 一年中) is じゅう, "all through it", not ちゅう.
        t.isDuring && t.readingOrSurface == "ちゅう" && prev?.isCounter == true && before?.isNumber == true -> t.copy(reading = "じゅう")
        // で after ない (押さないで。) is ～ないで's, "don't", not the sentence-ending で the tokenizer sometimes files it as.
        t.surface == "で" && t.pos == "助詞" && t.pos2 == "終助詞" && prev?.pos == "助動詞" && prev.base == "ない" ->
            t.copy(pos2 = "接続助詞", pos3 = "*")
        // すい after お腹 (お腹すいてる, お腹がすいてる) is すく, "be hungry", not 吸う, "breathe in".
        t.surface == "すい" && t.base == "すう" && (prev?.base == "お腹" || (prev?.surface == "が" && before?.base == "お腹")) ->
            t.copy(base = "すく", type = "五段・カ行イ音便", reading = "すい")
        // A color before の standing for a thing (茶色のがいい, 茶色のと黄色いの) is the noun 茶色, "the brown one", not the
        // stem of 茶色い, which only comes before がる or さ.
        t.pos == "形容詞" && t.form == "ガル接続" && next?.surface == "の" && next.pos == "名詞" && next.pos2 == "非自立" ->
            Morpheme(t.surface, "名詞", "一般", "*", "*", "*", t.surface, t.readingOrSurface)
        // 物 after an adjective or verb (欲しい物, つまらないもの, 買ったもの) is the word "thing", not grammar, but the
        // もの of だもの ("because") and of ～ものだ ending a sentence ("that's what one does", 早く寝るものだ) stays
        // as it is. つまらない物だけど goes on past the だ, so it's still the thing.
        (t.surface == "物" || t.surface == "もの") && t.pos == "名詞" && t.pos2 == "非自立" &&
            (prev?.pos == "形容詞" || prev?.pos == "動詞" || (prev?.pos == "助動詞" && prev.base in setOf("た", "ない"))) &&
            !(next?.pos == "助動詞" && next.base in setOf("だ", "です") && (after == null || after.pos == "記号" || after.pos2 == "終助詞")) ->
            t.copy(pos2 = "一般", pos3 = "*")
        // たち after a noun (男の人たち, 学生たち) is the word ～達, more than one, not a name's suffix. Where the
        // dictionary has the whole (人たち, 子供たち), the reader still reads it whole.
        t.surface == "たち" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.pos == "名詞" ->
            t.copy(pos2 = "一般", pos3 = "*", base = "達", reading = "タチ")
        // ます quoted with です (「です、ます」) is the ending, not 鱒, a trout.
        t.surface == "ます" && t.pos == "名詞" && prev?.pos == "記号" && before?.base == "です" ->
            Morpheme("ます", "助動詞", "*", "*", "基本形", "特殊・マス", "ます", "ます")
        else -> t
    }

    /** Tokens at [i] the tokenizer split wrong, as they should be, and how many of them that replaces. */
    private fun split(tokens: List<Morpheme>, i: Int): Pair<List<Morpheme>, Int>? {
        val t = tokens[i]
        val next = tokens.getOrNull(i + 1)
        val after = tokens.getOrNull(i + 2)
        // A stem the tokenizer files as a noun before すぎ (急ぎすぎ), with すぎ as a name, is the verb's stem and
        // ～すぎる cut short, as 飲みすぎ is. Worked out once: stem runs the tokenizer.
        val verbStem = if (t.pos == "名詞" && next?.surface == "すぎ" && next.pos == "名詞") stem(t) else null
        phrase(tokens, i)?.let { return listOf(it.first) to it.second }
        val nouns = nounsOfName(t)
        return when {
            // 山の上, "on top of the hill", is 山, の and 上, not the surname the tokenizer knows it as.
            nouns != null -> nouns to 1
            // どうやって, "how", is one word, not どう and やる's ～て, and a 行く or 来る after it is the verb of its
            // own, not ～ていく's "go on doing".
            t.surface == "どう" && next?.surface == "やっ" && next.base == "やる" && after?.surface == "て" && after.pos == "助詞" -> {
                val verb = tokens.getOrNull(i + 3)
                val how = Morpheme("どうやって", "副詞", "一般", "*", "*", "*", "どうやって", "どうやって")
                if (verb?.pos == "動詞" && verb.pos2 == "非自立" && verb.base in setOf("行く", "いく", "来る", "くる")) {
                    listOf(how, verb.copy(pos2 = "自立")) to 4
                } else {
                    listOf(how) to 3
                }
            }
            // どうやって来た is どうやって and 来る, not どう and やって来る, "come along", which the tokenizer knows as one verb.
            t.surface == "どう" && next != null && next.pos == "動詞" && next.base in setOf("やって来る", "やってくる") ->
                listOf(
                    Morpheme("どうやって", "副詞", "一般", "*", "*", "*", "どうやって", "どうやって"),
                    next.copy(
                        surface = next.surface.removePrefix("やって"),
                        base = next.base.removePrefix("やって"),
                        reading = next.readingOrSurface.removePrefix("やって"),
                    ),
                ) to 2
            // ありがとうって is ありがとう and って, not ありがと and 売って.
            t.surface == "ありがと" && next?.surface == "うっ" && next.base == "うる" && after?.surface == "て" ->
                listOf(
                    Morpheme("ありがとう", "感動詞", "*", "*", "*", "*", "ありがとう", "ありがとう"),
                    Morpheme("って", "助詞", "格助詞", "連語", "*", "*", "って", "って"),
                ) to 3
            verbStem != null ->
                listOf(verbStem, Morpheme("すぎ", "動詞", "非自立", "*", "連用形", "一段", "すぎる", "すぎ")) to 2
            // 赤い服 and 黄色い服 are an adjective and 服, not 赤 or 黄色 and い服, an old spelling of 衣服 the
            // tokenizer sometimes prefers (after 「). Only where the noun and い is an adjective: 犬い isn't.
            t.pos == "名詞" && next?.surface == "い服" && isAdjective(t.surface + "い") ->
                listOf(
                    Morpheme(t.surface + "い", "形容詞", "自立", "*", "基本形", "形容詞・アウオ段", t.surface + "い", t.readingOrSurface + "い"),
                    Morpheme("服", "名詞", "一般", "*", "*", "*", "服", "ふく"),
                ) to 2
            // えっと on its own (えっと…, えっと、コーヒー) is "um", not えっ and the quoting と.
            t.surface == "えっ" && next?.surface == "と" && (after == null || after.pos == "記号") ->
                listOf(Morpheme("えっと", "感動詞", "*", "*", "*", "*", "えっと", "えっと")) to 2
            // 来たそうだ, "I hear they came", is 来る's past and the そう of hearsay, not 来たす, "to bring about", which
            // the tokenizer prefers before う.
            t.surface == "来たそ" && t.base == "来たす" && next?.surface == "う" && next.pos == "助動詞" ->
                listOf(
                    Morpheme("来", "動詞", "自立", "*", "連用形", "カ変・来ル", "来る", "き"),
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("そう", "名詞", "特殊", "助動詞語幹", "*", "*", "そう", "そう"),
                ) to 2
            // だし after a noun, ending the clause (近くだし。, 雨だし、), is だ and the listing し, not 出汁, soup stock.
            t.surface == "だし" && t.pos == "名詞" && tokens.getOrNull(i - 1)?.pos == "名詞" &&
                (next == null || next.pos == "記号" || next.pos2 == "終助詞") ->
                listOf(
                    Morpheme("だ", "助動詞", "*", "*", "基本形", "特殊・ダ", "だ", "だ"),
                    Morpheme("し", "助詞", "接続助詞", "*", "*", "*", "し", "し"),
                ) to 1
            // ゲームやろう！ is やる's "let's", not the listing や and ろう, wax: a noun ending the clause after や never does.
            t.surface == "や" && t.pos2 == "並立助詞" && next?.surface == "ろう" && next.pos == "名詞" &&
                (after == null || after.pos == "記号" || after.pos2 == "終助詞") ->
                listOf(
                    Morpheme("やろ", "動詞", "自立", "*", "未然ウ接続", "五段・ラ行", "やる", "やろ"),
                    Morpheme("う", "助動詞", "*", "*", "基本形", "不変化型", "う", "う"),
                ) to 2
            // ～なきゃ before だめなんだって is ～なきゃ and the rest read on their own, not なき and an unknown ゃだめなんだって.
            t.surface == "なき" && t.base == "ない" && t.pos == "助動詞" && next?.unknown == true && next.surface.startsWith("ゃ") && next.surface.length > 1 ->
                listOf(t.copy(surface = "なきゃ", form = "仮定縮約２", reading = "なきゃ")) +
                    Reader.tokenizer.tokenize(next.surface.drop(1)).map { it.morpheme() } to 2
            // 本当は, "actually", is 本当 and は, which the tokenizer knows as one conjunction the dictionary doesn't have.
            t.surface == "本当は" && t.pos == "接続詞" ->
                listOf(
                    Morpheme("本当", "名詞", "形容動詞語幹", "*", "*", "*", "本当", "ほんとう"),
                    Morpheme("は", "助詞", "係助詞", "*", "*", "*", "は", "は"),
                ) to 1
            // 木の下, "under the tree", is 木, の and 下 (き の した), not the old compound このした the tokenizer knows.
            t.surface == "木の下" && t.pos == "名詞" ->
                listOf(
                    Morpheme("木", "名詞", "一般", "*", "*", "*", "木", "き"),
                    Morpheme("の", "助詞", "連体化", "*", "*", "*", "の", "の"),
                    Morpheme("下", "名詞", "一般", "*", "*", "*", "下", "した"),
                ) to 1
            // いつ opening a sentence (いつ、結婚するの？) is "when", not いる and the old perfect つ.
            t.surface == "い" && t.base == "いる" && next?.surface == "つ" && next.pos == "助動詞" ->
                listOf(Morpheme("いつ", "名詞", "代名詞", "一般", "*", "*", "いつ", "いつ")) to 2
            // いただきます said on its own before a meal is the greeting, not いただく, "receive", made polite
            // (これ、いただきます stays the verb).
            t.surface == "いただき" && t.base == "いただく" && next?.base == "ます" && next.surface == "ます" &&
                tokens.getOrNull(i - 1).let { it == null || (it.pos == "記号" && it.surface != "、") } && (after == null || after.pos == "記号") ->
                listOf(Morpheme("いただきます", "感動詞", "*", "*", "*", "*", "いただきます", "いただきます")) to 2
            // ～てたんだ is ～てた and ん, not て and 歎: the い of ～ていた dropped.
            t.pos == "助詞" && t.pos2 == "接続助詞" && t.base in setOf("て", "で") && next?.surface == "たん" && next.pos == "名詞" ->
                listOf(
                    Morpheme(t.surface, "動詞", "非自立", "*", "連用形", "一段", t.surface + "る", t.surface),
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("ん", "名詞", "非自立", "一般", "*", "*", "ん", "ん"),
                ) to 2
            // よさそう, "looks good", is よ and さ before そう (楽しそう's 楽し), not よ and 誘う, "invite".
            t.pos == "形容詞" && t.form == "ガル接続" && next?.surface == "さ" && next.pos2 == "接尾" && after?.base == "そう" && after.pos2 == "接尾" ->
                listOf(t.copy(surface = t.surface + "さ", reading = t.readingOrSurface + "さ")) to 2
            // 飲んじゃう is ～でしまう said short, as 死んじゃう reads: not じゃ and う, "yes".
            t.pos == "動詞" && t.form == "連用タ接続" && next?.surface == "じゃ" && next.pos == "助詞" &&
                after?.surface == "う" && (after.pos == "感動詞" || after.pos == "助動詞") ->
                listOf(t, Morpheme("じゃう", "動詞", "非自立", "*", "基本形", "五段・ワ行促音便", "じゃう", "じゃう")) to 3
            // じゃありません after anything but a verb's ～て (ゲームだけじゃありません, いいじゃありませんか) is じゃ, the
            // では of the negative of だ, and ある, as じゃない reads: not the じゃ of 飲んじゃ (飲んでは).
            t.surface == "じゃ" && t.pos2 == "接続助詞" && tokens.getOrNull(i - 1)?.form != "連用タ接続" &&
                next?.base == "ある" && next.pos == "動詞" ->
                listOf(
                    t.copy(pos2 = "副助詞"),
                    next.copy(pos = "助動詞", pos2 = "*", type = "五段・ラ行アル"),
                ) to 2
            // 来られる is 来る's "can come" (or passive), not a form of 来る read きたる, "coming".
            t.surface == "来ら" && t.base == "来る" && next?.pos == "動詞" && next.pos2 == "接尾" && next.base == "れる" ->
                listOf(
                    Morpheme("来", "動詞", "自立", "*", "未然形", "カ変・来ル", "来る", "こ"),
                    next.copy(surface = "ら" + next.surface, base = "られる", reading = "ら" + next.readingOrSurface),
                ) to 2
            // 作り方, 使い方 and the like, which the tokenizer knows as nouns of their own, are a verb's stem and ～方,
            // "how to": the verb is the word to learn, and 方 the grammar, as in 行き方, which it reads that way already.
            t.pos == "名詞" && t.surface.length > 1 && t.surface.endsWith("方") && t.surface !in NOT_HOW_TO &&
                Kana.toHiragana(t.readingOrSurface).endsWith("かた") -> howTo(t)?.let { it to 1 }
            // 洗い and 方 apart (「洗い方は…), the tokenizer's noun 洗い and the suffix 方, are a verb's stem and ～方 too.
            t.pos == "名詞" && next?.surface == "方" && next.pos2 == "接尾" && t.surface + "方" !in NOT_HOW_TO ->
                howTo(t.copy(surface = t.surface + "方", reading = t.readingOrSurface + "カタ"))?.let { it to 2 }
            // 仕事中, 電話中 and 一日中, which the tokenizer knows as nouns of their own, are the noun and ～中,
            // as 練習中 reads already: the noun is the word to learn, and 中 the grammar.
            t.pos == "名詞" && t.pos2 != "接尾" && t.surface.length > 2 && t.surface.endsWith("中") -> during(t)?.let { it to 1 }
            // 五時半 is 五時 and 半, "half past five", not 時半, a word of its own the tokenizer knows.
            t.surface == "時半" && t.isCounter ->
                listOf(
                    Morpheme("時", "名詞", "接尾", "助数詞", "*", "*", "時", "じ"),
                    Morpheme("半", "名詞", "一般", "*", "*", "*", "半", "はん"),
                ) to 1
            // ～たって after a past, ending the sentence or before 聞く or 言う, is ～た and the quoting って ("they say it changed").
            t.surface == "たって" && t.pos2 == "接続助詞" && tokens.getOrNull(i - 1)?.form == "連用タ接続" &&
                (next == null || next.pos == "記号" || next.pos2 == "終助詞" || next.base in SAYING) ->
                listOf(
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("って", "助詞", "格助詞", "連語", "*", "*", "って", "って"),
                ) to 1
            else -> null
        }
    }
}
