package ca.danielpower.jstudy.core

import ca.danielpower.jstudy.core.Tokens.during
import ca.danielpower.jstudy.core.Tokens.howTo
import ca.danielpower.jstudy.core.Tokens.isAdjective
import ca.danielpower.jstudy.core.Tokens.nounsOfName
import ca.danielpower.jstudy.core.Tokens.phrase
import ca.danielpower.jstudy.core.Tokens.stem
import ca.danielpower.jstudy.core.Tokens.teForm

/**
 * The tokenizer's mistakes the reader repairs ([Tokens.repair]), each a named rule with a sentence it fires
 * on, which TokenRepairsTest checks. A new repair goes at the end of its list unless it must come before
 * another: the first that fits wins.
 */
internal object TokenRepairs {
    /** Particles after which じゃ or では before ない or ある is the negative of だ: 好きだからじゃない, お金だけではない. */
    private val AFTER_ONLY = setOf("から", "だけ")

    /** Verbs a quote goes with. */
    private val SAYING = setOf("言う", "聞く", "思う", "話す", "書く")

    /** Nouns ending in 方 read かた that aren't a verb's stem and ～方, though they look it. */
    private val NOT_HOW_TO = setOf("仕方")

    /**
     * Phrases the dictionary has whole whose last word conjugates (年を取った, 口が悪かった, 気になった), so no fixed
     * spelling finds them: the noun and particle as written, then any form of the verb or adjective, read as one word.
     * Each is a repair of its own, which fires on its example.
     */
    private val ACROSS = listOf(
        Across(setOf("年", "歳"), "を", setOf("取る", "とる"), "年を取った。"),
        Across(setOf("口"), "が", setOf("悪い"), "口が悪かった。"),
        Across(setOf("気"), "に", setOf("なる"), "気になるんだよ。"),
        Across(setOf("気"), "を", setOf("つける", "付ける"), "『気をつけて』って。"),
        Across(setOf("力"), "を", setOf("抜く"), "体の力を抜いてください。"),
    )

    /**
     * Counters of time and age: もう before one is "already" (もう九時だよ, もう三日), unless the number is one
     * (もう一日, one more day).
     */
    private val TIME_COUNTERS = setOf("時", "時間", "分", "秒", "日", "週", "週間", "月", "ヶ月", "か月", "カ月", "年", "歳", "才", "年生")

    /** 分 the counter of minutes, as the tokenizer reads it after a number. */
    private val MINUTE = Morpheme("分", "名詞", "接尾", "助数詞", "*", "*", "分", "フン")

    /** A number written in kanji, read [reading]. */
    private fun numeral(surface: String, reading: String) = Morpheme(surface, "名詞", "数", "*", "*", "*", surface, reading)

    /** Minutes the tokenizer keeps whole as nouns of parts (二分 にぶん, 九分 くぶ), and their numbers. */
    private val PARTS = mapOf("二分" to numeral("二", "ニ"), "九分" to numeral("九", "キュウ"))

    /** Counters of the hour, after which 十分 is ten minutes past it (四時十分, 一時間十分). */
    private val HOURS = setOf("時", "時間")

    /** What follows a stretch of time, before which 十分 is ten minutes (十分後, 十分くらい), not "enough". */
    private val AFTER_MINUTES = setOf("後", "前", "間", "以内", "おき", "ごと", "くらい", "ぐらい", "ほど", "ごろ", "頃")

    /** Grandparents a ひい before makes great-grandparents, one word each (ひいおじいちゃん), not ひく's ひい and the grandparent. */
    private val GRANDPARENTS = setOf("おじいちゃん", "おばあちゃん", "おじいさん", "おばあさん")

    /**
     * Counters a note names on their own, as the run of Japanese it explains (「万 is ten thousand」), read as the
     * counter: the tokenizer, with nothing around them, takes 万 for ばん, "completely", and 時 for とき, "time".
     */
    private val NAMED_ALONE = mapOf(
        "万" to Morpheme("万", "名詞", "数", "*", "*", "*", "万", "まん"),
        "時" to Morpheme("時", "名詞", "接尾", "助数詞", "*", "*", "時", "じ"),
    )

    /** Name suffixes, as a note names them on their own (see the repair), with their readings. */
    private val NAME_SUFFIXES = mapOf("さん" to "さん", "ちゃん" to "ちゃん", "くん" to "くん", "さま" to "さま", "様" to "さま")

    /** Counted nouns the tokenizer keeps whole, a number and its counter in one token: 一つ, ひとり. */
    private val COUNTED = setOf("一つ", "二つ", "三つ", "1つ", "１つ", "2つ", "２つ", "ひとつ", "ふたつ", "一人", "二人", "ひとり", "ふたり")

    /**
     * 来る's causative, which the tokenizer reads as [misread] (written [surface]) and せる: 来る's stem [come]
     * and させる, as する's さ and せる read (勉強させる), so the reader sees 来る and the causative.
     */
    private fun comeCausative(t: Morpheme, next: Morpheme?, surface: String, misread: String, come: Morpheme) =
        if (t.surface == surface && t.base == misread && next?.pos == "動詞" && next.pos2 == "接尾" && next.base == "せる") {
            listOf(come, next.copy(surface = "さ" + next.surface, base = "させる", reading = "さ" + next.readingOrSurface)) replacing 2
        } else {
            null
        }

    /** Whether [t] is できる, which the stories pin "to be able to do". */
    private fun dekiru(t: Morpheme) = t.pos == "動詞" && t.base in setOf("できる", "出来る")

    /** Who or what the word at [w] is said of: the noun before it, past a が, は or も, a comma and an adverb (お菓子も、もうできた). */
    private fun saidOf(w: Window): Morpheme? {
        for (k in 1..4) {
            val t = w.at(-k) ?: return null
            val skipped = (t.pos == "助詞" && t.base in setOf("が", "は", "も")) || (t.pos == "記号" && t.pos2 == "読点") || t.pos == "副詞"
            if (!skipped) return t
        }
        return null
    }

    /** What you come to have, which makes できる "to make (a friend)" or "to get": 友達ができた, 彼女はできた？, お金ができた. */
    private val GOTTEN = setOf("友達", "友だち", "彼女", "彼氏", "恋人", "家族", "子供", "赤ちゃん", "お金", "時間")

    /** Things that get ready rather than finished: ご飯ができた, お風呂、できてるよ, it's ready. */
    private val READY = setOf("ご飯", "料理", "弁当", "準備", "お風呂", "風呂")

    /**
     * Things that get made or get ready, so できた said of one is "to be made" (曲ができた) or ready. Any other noun
     * keeps "can": 日本語ができた is "could speak Japanese", not "Japanese was made".
     */
    private val MADE = READY + setOf(
        "お菓子", "ケーキ", "カレー", "パン", "曲", "歌", "言葉", "店", "家", "建物", "部屋", "バンド", "動画", "写真",
        "ポスター", "プレゼント", "絵", "地図",
    )

    /** Whether [w]'s next tokens count something more: a number and a counter (一回, 三本, 1つ), or one token of both (一つ). */
    private fun moreOf(w: Window): Boolean {
        val number = w.next ?: return false
        if (number.surface in COUNTED) return !alone(number.surface, w.after)
        if (!number.isNumber) return false
        val counter = w.after ?: return false
        // The tokenizer takes the つ of 1つ for an ending.
        if (!counter.isCounter && counter.surface != "つ") return false
        if (alone(number.surface + counter.surface, w.at(3))) return false
        return number.surface in setOf("一", "1", "１") || counter.surface !in TIME_COUNTERS
    }

    /** What ends a statement: a question word and か before it is asked (これは何か。, "what is it?"), not "something". */
    private val STATEMENT_END = setOf("。", "．")

    /**
     * Whether [w]'s token and the か after it, a question word and か (何か, どこか), are the word "some-": not
     * before かな or かしら, "I wonder what" (何かな), nor a question asked inside a sentence before 分からない
     * (何か分からない, "I don't know what"), nor a question ending a statement (これは何か。).
     */
    private fun some(w: Window, words: Set<String>): Boolean {
        val t = w.t
        val ka = w.next ?: return false
        if (t.surface !in words || t.pos != "名詞" || t.pos2 != "代名詞" || ka.surface != "か" || ka.pos != "助詞") return false
        val after = w.after ?: return false
        return after.surface !in setOf("な", "なあ", "なぁ", "しら") && after.surface !in STATEMENT_END &&
            !(after.base in setOf("分かる", "わかる") && after.form == "未然形")
    }

    /** Whether a から comes before [w]'s token in its clause: 朝から今まで is from the morning until now, a から…まで pair. */
    private fun fromEarlier(w: Window): Boolean {
        for (j in w.i - 1 downTo 0) {
            val t = w.tokens[j]
            if (t.pos == "記号") return false
            if (t.surface == "から" && t.pos == "助詞") return true
        }
        return false
    }

    /** [w]'s token and the next as the one word they spell, read [reading]: 何 and か as 何か. */
    private fun joined(w: Window, reading: String, pos: String, pos2: String = "一般"): Replacement {
        val text = w.t.surface + w.next!!.surface
        return listOf(Morpheme(text, pos, pos2, "*", "*", "*", text, reading)) replacing 2
    }

    /** Whether [counted] and the [rest] after it are 一人じゃない: もう一人じゃない is "not alone any more". */
    private fun alone(counted: String, rest: Morpheme?) = counted in setOf("一人", "ひとり") && rest?.surface in setOf("じゃ", "では")

    /** Whether [w]'s でも (its next two tokens, で and も) comes before a verb that invites: 飲みませんか, 行こう, 飲まない？ */
    private fun suggests(w: Window): Boolean {
        if (w.at(3)?.pos != "動詞") return false
        var tail = ""
        var k = 4
        var invites = false
        while (true) {
            val m = w.at(k++) ?: break
            if (m.pos == "記号") {
                if (m.surface in setOf("？", "?") && (tail.endsWith("ない") || tail.endsWith("ないか"))) invites = true
                break
            }
            if (m.pos == "助動詞" && (m.base in setOf("う", "よう") || m.surface == "ましょ")) invites = true
            tail += m.surface
        }
        return invites || tail.endsWith("ませんか")
    }

    /** Verbs' ～て the tokenizer reads as adverbs of the same spelling, which everyday writing spells otherwise. */
    private val TE_NOT_ADVERB = setOf("並べて", "始めて", "締めて")

    /** Tokens the tokenizer split wrong, as they should be, and how many of them that replaces. */
    val SPLIT_REPAIRS: List<Repair<Replacement>> = listOf(
        Repair("set phrases", "よろしくお願いします。") { phrase(tokens, i)?.let { listOf(it.first) replacing it.second } },
    ) + ACROSS.map { p ->
        Repair("${p.nouns.first()}${p.particle}${p.last.first()} across its particle", p.example) { p.read(this)?.let { listOf(it) replacing 3 } }
    } + listOf(
        // 山の上, "on top of the hill", is 山, の and 上, not the surname the tokenizer knows it as.
        Repair("a name of two nouns and の", "山の上の、小さい村だよ。") { nounsOfName(t)?.let { it replacing 1 } },
        // いい before 所 is "good" and 所 ところ, "a place" (どこでもいい所, anywhere's fine), not 言う's stem and the
        // suffix 所 しょ of 研究所, which the reader then took for a name (#1089).
        Repair("いい所, a good place", "どこでもいい所。") {
            val next = next
            if (t.surface == "いい" && t.base == "いう" && next?.surface == "所" && next.pos2 == "接尾") {
                listOf(
                    Morpheme("いい", "形容詞", "自立", "*", "基本形", "形容詞・イイ", "いい", "いい"),
                    Morpheme("所", "名詞", "非自立", "副詞可能", "*", "*", "所", "ところ"),
                ) replacing 2
            } else {
                null
            }
        },
        // どうやって, "how", is one word, not どう and やる's ～て, and a 行く or 来る after it is the verb of its
        // own, not ～ていく's "go on doing".
        Repair("どうやって is one word", "どうやって行くの？") {
            if (t.surface == "どう" && next?.surface == "やっ" && next?.base == "やる" && after?.surface == "て" && after?.pos == "助詞") {
                val verb = at(3)
                val how = Morpheme("どうやって", "副詞", "一般", "*", "*", "*", "どうやって", "どうやって")
                if (verb?.pos == "動詞" && verb.pos2 == "非自立" && verb.base in setOf("行く", "いく", "来る", "くる")) {
                    listOf(how, verb.copy(pos2 = "自立")) replacing 4
                } else {
                    listOf(how) replacing 3
                }
            } else {
                null
            }
        },
        // どうやって来た is どうやって and 来る, not どう and やって来る, "come along", which the tokenizer knows as one verb.
        Repair("どうやって before 来る", "どうやって来たの？") {
            val next = next
            if (t.surface == "どう" && next != null && next.pos == "動詞" && next.base in setOf("やって来る", "やってくる")) {
                listOf(
                    Morpheme("どうやって", "副詞", "一般", "*", "*", "*", "どうやって", "どうやって"),
                    next.copy(
                        surface = next.surface.removePrefix("やって"),
                        base = next.base.removePrefix("やって"),
                        reading = next.readingOrSurface.removePrefix("やって"),
                    ),
                ) replacing 2
            } else {
                null
            }
        },
        // ありがとうって is ありがとう and って, not ありがと and 売って.
        Repair("ありがとうって", "ありがとうって言った。") {
            if (t.surface == "ありがと" && next?.surface == "うっ" && next?.base == "うる" && after?.surface == "て") {
                listOf(
                    Morpheme("ありがとう", "感動詞", "*", "*", "*", "*", "ありがとう", "ありがとう"),
                    Morpheme("って", "助詞", "格助詞", "連語", "*", "*", "って", "って"),
                ) replacing 3
            } else {
                null
            }
        },
        // A stem the tokenizer files as a noun before すぎ (急ぎすぎ), with すぎ as a name, is the verb's stem and
        // ～すぎる cut short, as 飲みすぎ is.
        Repair("a noun-filed stem before すぎ", "急ぎすぎ。") {
            if (t.pos == "名詞" && next?.surface == "すぎ" && next?.pos == "名詞") {
                stem(t)?.let { listOf(it, Morpheme("すぎ", "動詞", "非自立", "*", "連用形", "一段", "すぎる", "すぎ")) replacing 2 }
            } else {
                null
            }
        },
        // 並べて, 始めて and 締めて are the verb's ～て (並べてね, "line them up"; 始めてから, "after starting"), not the
        // adverbs なべて, はじめて and しめて ("generally", "for the first time", "in all") the tokenizer reads before ね
        // or から (#523). The stories write "for the first time" 初めて and "in all" in kana.
        Repair("～て read as an adverb", "全部、並べてね。") {
            if (t.pos == "副詞" && t.surface in TE_NOT_ADVERB) teForm(t)?.let { it replacing 1 } else null
        },
        // 赤い服 and 黄色い服 are an adjective and 服, not 赤 or 黄色 and い服, an old spelling of 衣服 the
        // tokenizer sometimes prefers (after 「). Only where the noun and い is an adjective: 犬い isn't.
        Repair("an adjective before 服", "「赤い服を着た。」") {
            if (t.pos == "名詞" && next?.surface == "い服" && isAdjective(t.surface + "い")) {
                listOf(
                    Morpheme(t.surface + "い", "形容詞", "自立", "*", "基本形", "形容詞・アウオ段", t.surface + "い", t.readingOrSurface + "い"),
                    Morpheme("服", "名詞", "一般", "*", "*", "*", "服", "ふく"),
                ) replacing 2
            } else {
                null
            }
        },
        // えっと on its own (えっと…, えっと、コーヒー) is "um", not えっ and the quoting と.
        Repair("えっと", "えっと、コーヒー、飲む？") {
            if (t.surface == "えっ" && next?.surface == "と" && after.let { it == null || it.pos == "記号" }) {
                listOf(Morpheme("えっと", "感動詞", "*", "*", "*", "*", "えっと", "えっと")) replacing 2
            } else {
                null
            }
        },
        // 来たそうだ, "I hear they came", is 来る's past and the そう of hearsay, not 来たす, "to bring about", which
        // the tokenizer prefers before う.
        Repair("来たそう is not 来たす", "来たそうだ。") {
            if (t.surface == "来たそ" && t.base == "来たす" && next?.surface == "う" && next?.pos == "助動詞") {
                listOf(
                    Morpheme("来", "動詞", "自立", "*", "連用形", "カ変・来ル", "来る", "き"),
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("そう", "名詞", "特殊", "助動詞語幹", "*", "*", "そう", "そう"),
                ) replacing 2
            } else {
                null
            }
        },
        // だし after a noun, ending the clause (近くだし。, 雨だし、), is だ and the listing し, not 出汁, soup stock.
        Repair("だし after a noun", "ここは部屋の近くだし。") {
            if (t.surface == "だし" && t.pos == "名詞" && prev?.pos == "名詞" && next.let { it == null || it.pos == "記号" || it.pos2 == "終助詞" }) {
                listOf(
                    Morpheme("だ", "助動詞", "*", "*", "基本形", "特殊・ダ", "だ", "だ"),
                    Morpheme("し", "助詞", "接続助詞", "*", "*", "*", "し", "し"),
                ) replacing 1
            } else {
                null
            }
        },
        // ゲームやろう！ is やる's "let's", not the listing や and ろう, wax: a noun ending the clause after や never does.
        Repair("やろう", "夜、ここでゲームやろう！") {
            if (t.surface == "や" && t.pos2 == "並立助詞" && next?.surface == "ろう" && next?.pos == "名詞" &&
                after.let { it == null || it.pos == "記号" || it.pos2 == "終助詞" }
            ) {
                listOf(
                    Morpheme("やろ", "動詞", "自立", "*", "未然ウ接続", "五段・ラ行", "やる", "やろ"),
                    Morpheme("う", "助動詞", "*", "*", "基本形", "不変化型", "う", "う"),
                ) replacing 2
            } else {
                null
            }
        },
        // ～なきゃ before だめなんだって is ～なきゃ and the rest read on their own, not なき and an unknown ゃだめなんだって.
        Repair("～なきゃ before an unknown word", "家にいなきゃだめなんだって。") {
            val next = next
            if (t.surface == "なき" && t.base == "ない" && t.pos == "助動詞" && next?.unknown == true && next.surface.startsWith("ゃ") && next.surface.length > 1) {
                listOf(t.copy(surface = "なきゃ", form = "仮定縮約２", reading = "なきゃ")) +
                    Reader.tokenizer.tokenize(next.surface.drop(1)).map { it.morpheme() } replacing 2
            } else {
                null
            }
        },
        // やった！ said on its own (opening a line, after another sentence or after a name called out: ユキさん、やった！)
        // is the cry "hooray", an interjection the dictionary has whole, not やる's past, "did" (#1603). 宿題、やった！
        // after anything but a name stays the verb.
        Repair("やった on its own", "ダイチ|「やった！」") {
            if (t.surface == "やっ" && t.base == "やる" && next?.surface == "た" && next?.pos == "助動詞" && after?.surface in CRIES && opensSaying(this)) {
                listOf(Morpheme("やった", "感動詞", "*", "*", "*", "*", "やった", "やった")) replacing 2
            } else {
                null
            }
        },
        // 本当は, "actually", is 本当 and は, which the tokenizer knows as one conjunction the dictionary doesn't have.
        Repair("本当は", "本当は、行きたい。") {
            if (t.surface == "本当は" && t.pos == "接続詞") {
                listOf(
                    Morpheme("本当", "名詞", "形容動詞語幹", "*", "*", "*", "本当", "ほんとう"),
                    Morpheme("は", "助詞", "係助詞", "*", "*", "*", "は", "は"),
                ) replacing 1
            } else {
                null
            }
        },
        // 木の下, "under the tree", is 木, の and 下 (き の した), not the old compound このした the tokenizer knows.
        Repair("木の下", "木の下で、待った。") {
            if (t.surface == "木の下" && t.pos == "名詞") {
                listOf(
                    Morpheme("木", "名詞", "一般", "*", "*", "*", "木", "き"),
                    Morpheme("の", "助詞", "連体化", "*", "*", "*", "の", "の"),
                    Morpheme("下", "名詞", "一般", "*", "*", "*", "下", "した"),
                ) replacing 1
            } else {
                null
            }
        },
        // ひいおじいちゃん, "great-grandpa", is one word, not ひく's ひい and おじいちゃん; おばあちゃん may come as お and ばあちゃん.
        Repair("ひい before a grandparent", "ひいおじいちゃんの店。") {
            if (t.surface == "ひい" && t.pos == "動詞") {
                (1..2).firstNotNullOfOrNull { k ->
                    val text = (1..k).joinToString("") { at(it)?.surface.orEmpty() }
                    if (text in GRANDPARENTS && at(k) != null) listOf(Morpheme("ひい$text", "名詞", "一般", "*", "*", "*", "ひい$text", "ひい$text")) replacing k + 1 else null
                }
            } else {
                null
            }
        },
        // いつ opening a sentence (いつ、結婚するの？) is "when", not いる and the old perfect つ.
        Repair("いつ opening a sentence", "いつ、結婚するの？") {
            if (t.surface == "い" && t.base == "いる" && next?.surface == "つ" && next?.pos == "助動詞") {
                listOf(Morpheme("いつ", "名詞", "代名詞", "一般", "*", "*", "いつ", "いつ")) replacing 2
            } else {
                null
            }
        },
        // いただきます said on its own before a meal is the greeting, not いただく, "receive", made polite
        // (これ、いただきます stays the verb).
        Repair("いただきます on its own", "みんなで、「いただきます！」") {
            if (t.surface == "いただき" && t.base == "いただく" && next?.base == "ます" && next?.surface == "ます" &&
                prev.let { it == null || (it.pos == "記号" && it.surface != "、") } && after.let { it == null || it.pos == "記号" }
            ) {
                listOf(Morpheme("いただきます", "感動詞", "*", "*", "*", "*", "いただきます", "いただきます")) replacing 2
            } else {
                null
            }
        },
        // かしこまりました is staff's "certainly", a set phrase the dictionary has whole, not かしこまる,
        // "to sit up straight", made polite.
        Repair("かしこまりました", "平田さん|「かしこまりました。」") {
            if (t.surface == "かしこまり" && t.base == "かしこまる" && next?.surface == "まし" && after?.surface == "た") {
                listOf(Morpheme("かしこまりました", "感動詞", "*", "*", "*", "*", "かしこまりました", "かしこまりました")) replacing 3
            } else {
                null
            }
        },
        // 申し訳ございません is the set apology "I'm terribly sorry", which the dictionary has whole; ござる
        // has no point of its own.
        Repair("申し訳ございません", "チサト|「申し訳ございません。」") {
            if (t.surface == "申し訳" && next?.surface == "ござい" && after?.surface == "ませ" && at(3)?.surface == "ん") {
                listOf(Morpheme("申し訳ございません", "感動詞", "*", "*", "*", "*", "申し訳ございません", "もうしわけございません")) replacing 4
            } else {
                null
            }
        },
        // ～てたんだ is ～てた and ん, not て and 歎: the い of ～ていた dropped.
        Repair("～てたん", "会社に行ってたんだって。") {
            if (t.pos == "助詞" && t.pos2 == "接続助詞" && t.base in setOf("て", "で") && next?.surface == "たん" && next?.pos == "名詞") {
                listOf(
                    Morpheme(t.surface, "動詞", "非自立", "*", "連用形", "一段", t.surface + "る", t.surface),
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("ん", "名詞", "非自立", "一般", "*", "*", "ん", "ん"),
                ) replacing 2
            } else {
                null
            }
        },
        // よさそう, "looks good", is よ and さ before そう (楽しそう's 楽し), not よ and 誘う, "invite".
        Repair("よさそう", "天気がよさそう。") {
            if (t.pos == "形容詞" && t.form == "ガル接続" && next?.surface == "さ" && next?.pos2 == "接尾" && after?.base == "そう" && after?.pos2 == "接尾") {
                listOf(t.copy(surface = t.surface + "さ", reading = t.readingOrSurface + "さ")) replacing 2
            } else {
                null
            }
        },
        // 飲んじゃう is ～でしまう said short, as 死んじゃう reads: not じゃ and う, "yes".
        Repair("～じゃう", "ビール、飲んじゃう。") {
            if (t.pos == "動詞" && t.form == "連用タ接続" && next?.surface == "じゃ" && next?.pos == "助詞" &&
                after?.surface == "う" && after.let { it?.pos == "感動詞" || it?.pos == "助動詞" }
            ) {
                listOf(t, Morpheme("じゃう", "動詞", "非自立", "*", "基本形", "五段・ワ行促音便", "じゃう", "じゃう")) replacing 3
            } else {
                null
            }
        },
        // じゃありません after anything but a verb's ～て (ゲームだけじゃありません, いいじゃありませんか) is じゃ, the
        // では of the negative of だ, and ある, as じゃない reads: not the じゃ of 飲んじゃ (飲んでは).
        Repair("じゃありません", "ゲームだけじゃありません。") {
            val next = next
            if (t.surface == "じゃ" && t.pos2 == "接続助詞" && prev?.form != "連用タ接続" && next?.base == "ある" && next.pos == "動詞") {
                listOf(
                    t.copy(pos2 = "副助詞"),
                    next.copy(pos = "助動詞", pos2 = "*", type = "五段・ラ行アル"),
                ) replacing 2
            } else {
                null
            }
        },
        // じゃ after から or だけ before ない or ある (好きだからじゃありません, お金だけじゃ、ない) is the じゃ of じゃない, "it
        // isn't", not the じゃ that opens a sentence, "well then", nor the じゃ of 飲んじゃ (飲んでは), which the tokenizer
        // takes it for before ありません or a comma.
        Repair("じゃ after から or だけ", "好きだからじゃありません。") {
            val prev = prev
            val next = next
            val then = if (next?.pos == "記号" && next.pos2 == "読点") after else next
            if (t.surface == "じゃ" && (t.pos == "接続詞" || t.pos2 == "接続助詞") && prev?.pos == "助詞" && prev.base in AFTER_ONLY && then != null && then.base in setOf("ない", "ある")) {
                val ja = t.copy(pos = "助詞", pos2 = "副助詞")
                // Straight after it, ある goes with it as in じゃありません, one tap.
                if (then === next && next.base == "ある" && next.pos == "動詞") {
                    listOf(ja, next.copy(pos = "助動詞", pos2 = "*", type = "五段・ラ行アル")) replacing 2
                } else {
                    listOf(ja) replacing 1
                }
            } else {
                null
            }
        },
        // 来られる is 来る's "can come" (or passive), not a form of 来る read きたる, "coming".
        Repair("来られる", "明日、来られますか？") {
            val next = next
            if (t.surface == "来ら" && t.base == "来る" && next?.pos == "動詞" && next.pos2 == "接尾" && next.base == "れる") {
                listOf(
                    Morpheme("来", "動詞", "自立", "*", "未然形", "カ変・来ル", "来る", "こ"),
                    next.copy(surface = "ら" + next.surface, base = "られる", reading = "ら" + next.readingOrSurface),
                ) replacing 2
            } else {
                null
            }
        },
        // こられる in kana is 来る's "can come" (or passive) too, not the passive of こる, "to be stiff".
        Repair("こられる in kana", "明日、こられる？") {
            val next = next
            if (t.surface == "こら" && t.base == "こる" && next?.pos == "動詞" && next.pos2 == "接尾" && next.base == "れる") {
                listOf(
                    Morpheme("こ", "動詞", "自立", "*", "未然形", "カ変・クル", "くる", "こ"),
                    next.copy(surface = "ら" + next.surface, base = "られる", reading = "ら" + next.readingOrSurface),
                ) replacing 2
            } else {
                null
            }
        },
        // 来させる is 来る's causative, "make or let come", as する's is させる: not 来す, "to bring about", and せる.
        Repair("来させる", "弟を来させた。") {
            comeCausative(t, next, "来さ", "来す", Morpheme("来", "動詞", "自立", "*", "未然形", "カ変・来ル", "来る", "こ"))
        },
        // And in kana, こさせる, not こす, "to cross", and せる.
        Repair("こさせる in kana", "弟をこさせた。") {
            comeCausative(t, next, "こさ", "こす", Morpheme("こ", "動詞", "自立", "*", "未然形", "カ変・クル", "くる", "こ"))
        },
        // 作り方, 使い方 and the like, which the tokenizer knows as nouns of their own, are a verb's stem and ～方,
        // "how to": the verb is the word to learn, and 方 the grammar, as in 行き方, which it reads that way already.
        Repair("～方 the tokenizer knows whole", "カレーの作り方を教えて。") {
            if (t.pos == "名詞" && t.surface.length > 1 && t.surface.endsWith("方") && t.surface !in NOT_HOW_TO &&
                Kana.toHiragana(t.readingOrSurface).endsWith("かた")
            ) {
                howTo(t)?.let { it replacing 1 }
            } else {
                null
            }
        },
        // 洗い and 方 apart (「洗い方は…), the tokenizer's noun 洗い and the suffix 方, are a verb's stem and ～方 too.
        Repair("～方 after a noun-filed stem", "「洗い方は、上から。」") {
            if (t.pos == "名詞" && next?.surface == "方" && next?.pos2 == "接尾" && t.surface + "方" !in NOT_HOW_TO) {
                howTo(t.copy(surface = t.surface + "方", reading = t.readingOrSurface + "カタ"))?.let { it replacing 2 }
            } else {
                null
            }
        },
        // 仕事中, 電話中 and 一日中, which the tokenizer knows as nouns of their own, are the noun and ～中,
        // as 練習中 reads already: the noun is the word to learn, and 中 the grammar.
        Repair("～中 the tokenizer knows whole", "一年中暑い。") {
            if (t.pos == "名詞" && t.pos2 != "接尾" && t.surface.length > 2 && t.surface.endsWith("中")) during(t)?.let { it replacing 1 } else null
        },
        // 五時半 is 五時 and 半, "half past five", not 時半, a word of its own the tokenizer knows.
        Repair("時半", "五時半に起きた。") {
            if (t.surface == "時半" && t.isCounter) {
                listOf(
                    Morpheme("時", "名詞", "接尾", "助数詞", "*", "*", "時", "じ"),
                    Morpheme("半", "名詞", "一般", "*", "*", "*", "半", "はん"),
                ) replacing 1
            } else {
                null
            }
        },
        // 分の after a number is minutes and の (四時五十分の、一番のバス), not the fraction 分の, "-th", which the tokenizer
        // keeps whole: that's only before another number (三分の一, a third) (#1096).
        Repair("分の after a number is minutes", "四時五十分の、一番のバスだ。") {
            if (t.surface == "分の" && t.isCounter && prev?.isNumber == true && next?.isNumber != true) {
                listOf(MINUTE, Morpheme("の", "助詞", "連体化", "*", "*", "*", "の", "の")) replacing 1
            } else {
                null
            }
        },
        // 何分 is なんぷん, "how many minutes", not the formal なにぶん ("anyhow") the tokenizer reads, except in 何分にも.
        Repair("何分 asking the minutes", "何分かかる？") {
            if (t.surface == "何分" && t.pos == "副詞" && next?.surface != "にも") listOf(numeral("何", "ナン"), MINUTE) replacing 1 else null
        },
        // ははは opening a line is a laugh, the interjection, not three topic markers.
        Repair("ははは is a laugh", "「ははは。それでいいよ。」") {
            val prev = prev
            if (t.surface == "は" && next?.surface == "は" && after?.surface == "は" && at(3)?.surface != "は" && (prev == null || prev.pos == "記号")) {
                listOf(Morpheme("ははは", "感動詞", "*", "*", "*", "*", "ははは", "ハハハ")) replacing 3
            } else {
                null
            }
        },
        // 二分 and 九分 are two and nine minutes, not the tokenizer's words にぶん, "halving", and くぶ, "nine parts in
        // ten", unless a verb (二分する, to halve), の and a number (二分の一), 九厘 or 通り follows.
        Repair("二分 and 九分 are minutes", "二分。") {
            val number = PARTS[t.surface]
            val parts = next?.pos == "動詞" || next?.surface in setOf("九厘", "通り") || (next?.surface == "の" && after?.isNumber == true)
            if (number != null && t.pos == "名詞" && t.pos2 != "接尾" && !parts) listOf(number, MINUTE) replacing 1 else null
        },
        // 十分 is "enough" (一人で十分, もう十分だ) to the tokenizer, but after an hour (四時十分) or あと, before what
        // follows a stretch of time (十分後, 十分くらい) or かかる, or before で of how long (十分で着く, not 十分では)
        // it's ten minutes, じゅっぷん.
        Repair("十分 of a time is ten minutes", "十分後に来る。") {
            val taking = next?.base in setOf("かかる", "掛かる") || (next?.surface == "で" && after?.surface !in setOf("は", "も"))
            val time = prev?.isCounter == true && prev?.surface in HOURS || prev?.surface == "あと" || next?.surface in AFTER_MINUTES || taking
            if (t.surface == "十分" && t.pos == "名詞" && time) {
                listOf(numeral("十", "ジュウ"), MINUTE) replacing 1
            } else {
                null
            }
        },
        // ～たって after a past, ending the sentence or before 聞く or 言う, is ～た and the quoting って ("they say it changed").
        Repair("～たって quoting", "店が変わったって聞いた。") {
            if (t.surface == "たって" && t.pos2 == "接続助詞" && prev?.form == "連用タ接続" &&
                next.let { it == null || it.pos == "記号" || it.pos2 == "終助詞" || it.base in SAYING }
            ) {
                listOf(
                    Morpheme("た", "助動詞", "*", "*", "基本形", "特殊・タ", "た", "た"),
                    Morpheme("って", "助詞", "格助詞", "連語", "*", "*", "って", "って"),
                ) replacing 1
            } else {
                null
            }
        },
        // Words the dictionary has whole that the tokenizer splits into pieces a learner already knows, so they'd
        // never be met (#855): 何か is "something", not 何 and か. Each is a word apart from the ones inside it.
        Repair("何か is one word", "何か、飲む？") {
            if (some(this, setOf("何", "なに"))) joined(this, "なにか", "名詞", "代名詞") else null
        },
        Repair("どこか is one word", "どこかで、鳥の声がする。") {
            if (some(this, setOf("どこ"))) joined(this, "どこか", "名詞", "代名詞") else null
        },
        // 今まで, "until now", but not where a から earlier in the clause pairs with its まで (朝から今まで).
        Repair("今まで is one word", "今まで、ありがとう。") {
            if (t.surface == "今" && t.pos == "名詞" && next?.surface == "まで" && next?.pos == "助詞" && !fromEarlier(this)) {
                joined(this, "いままで", "名詞", "副詞可能")
            } else {
                null
            }
        },
        Repair("今から is one word", "今から、作ります。") {
            if (t.surface == "今" && t.pos == "名詞" && next?.surface == "から" && next?.pos == "助詞") joined(this, "いまから", "副詞") else null
        },
        // 急に, "suddenly", and 確かに, "certainly", but not before なる: 急になる is 急 turning steep or sudden.
        Repair("急に is one word", "前の車が、急に止まった。") {
            if (t.surface == "急" && t.pos2 == "形容動詞語幹" && next?.surface == "に" && after?.base != "なる") joined(this, "きゅうに", "副詞") else null
        },
        Repair("確かに is one word", "確かに、そうだね。") {
            if (t.surface == "確か" && t.pos2 == "形容動詞語幹" && next?.surface == "に" && after?.base != "なる") joined(this, "たしかに", "副詞") else null
        },
        // たまに, "now and then", which the tokenizer reads as 玉, "ball", and に.
        Repair("たまに is one word", "たまに行く。") {
            if (t.surface == "たま" && t.pos == "名詞" && next?.surface == "に" && next?.pos == "助詞") joined(this, "たまに", "副詞") else null
        },
        // 何でも, "anything, whatever", not 何 and でも, "even", whether the tokenizer has でも (何でもいい) or で and も
        // (何でもある).
        Repair("何でも is one word", "ここは、何でもある。") {
            val next = next
            val after = after
            if (t.surface != "何" || t.pos != "名詞" || t.pos2 != "代名詞" || next?.pos != "助詞") {
                null
            } else if (next.surface == "でも") {
                joined(this, "なんでも", "副詞")
            } else if (next.surface == "で" && after?.surface == "も" && after.pos == "助詞") {
                listOf(Morpheme("何でも", "副詞", "一般", "*", "*", "*", "何でも", "なんでも")) replacing 3
            } else {
                null
            }
        },
        // お茶でも飲みませんか, "tea or something?", is お茶 and でも softening a suggestion, not で and も ("with tea
        // too"), which the tokenizer reads before ～ませんか, ～ましょう, the "let's" form or a ない question. 誰でも and
        // コーヒーでも飲む？ it already reads right.
        Repair("でも softening a suggestion", "お茶でも飲みませんか。") {
            if (t.pos == "名詞" && next?.surface == "で" && next?.pos2 == "格助詞" && after?.surface == "も" && after?.pos2 == "係助詞" && suggests(this)) {
                listOf(t, Morpheme("でも", "助詞", "副助詞", "*", "*", "*", "でも", "でも")) replacing 3
            } else {
                null
            }
        },
        // あの家はね、 and 私はね、 are は and the particle ね, not the verb はねる, "to splash": a noun then はね with a
        // pause or the end after it. が, も, で, に and と before ね it already reads right; 水がはねた and はねて
        // have a verb ending after them, so they stay.
        Repair("はね after a noun as は and ね", "あの家はね、いい家だよ。") {
            if (t.surface == "はね" && t.pos == "動詞" && prev?.pos == "名詞" && next.let { it == null || it.pos == "記号" }) {
                listOf(
                    Morpheme("は", "助詞", "係助詞", "*", "*", "*", "は", "は", pronunciation = "ワ"),
                    Morpheme("ね", "助詞", "終助詞", "*", "*", "*", "ね", "ね"),
                ) replacing 1
            } else {
                null
            }
        },
        // もの after a count (何年もの間, 三時間もの) is も and の, "as many as", not the suffix もの the tokenizer takes it for.
        Repair("もの after a count as も and の", "何年もの間、住んだ。") {
            if (t.surface == "もの" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.isCounter == true) {
                listOf(
                    Morpheme("も", "助詞", "係助詞", "*", "*", "*", "も", "も"),
                    Morpheme("の", "助詞", "連体化", "*", "*", "*", "の", "の"),
                ) replacing 1
            } else {
                null
            }
        },
    )

    /** A token read as the wrong word, given the tokens around it. */
    val WORD_REPAIRS: List<Repair<Morpheme>> = listOf(
        // おります after て (しております, 伺っております) is the humble いる, the word the 敬語 lesson teaches, read as a
        // word of its own rather than as the ～ている ending of the verb before it (#1159). Only before
        // ます: a plain 住んでおる isn't speaking up to anyone.
        Repair("おります after て is a word", "支配人を、しております。") {
            if (t.pos == "動詞" && t.pos2 == "非自立" && t.base == "おる" && prev?.let { it.pos == "助詞" && it.base in setOf("て", "で") } == true &&
                next?.let { it.pos == "助動詞" && it.base == "ます" } == true
            ) {
                t.copy(pos2 = "自立")
            } else {
                null
            }
        },
        // 行っ(た) is 行く, "went", far more often than 行う, "carried out", which the tokenizer sometimes picks.
        Repair("行っ is 行く", "一人で行った。") {
            if (t.base == "行う" && t.surface == "行っ") t.copy(base = "行く", reading = "いっ", type = "五段・カ行促音便") else null
        },
        // 勝っ(たら) is 勝つ, "win", not 勝る, "surpass", which the tokenizer picks opening a sentence.
        Repair("勝っ is 勝つ", "勝ったら、ラーメンだ！") {
            if (t.base == "勝る" && t.surface == "勝っ") t.copy(base = "勝つ", reading = "かっ", type = "五段・タ行") else null
        },
        // 早く standing alone (早く起きた, 早く！) is the adverb, "early, soon", a word of its own, not just 早い's
        // く: but not before て, ない, なる and the rest, which make it 早い's form (早くない).
        Repair("早く the adverb", "早くして！") {
            if (t.surface in setOf("早く", "はやく") && t.pos == "形容詞" && t.form == "連用テ接続" &&
                next?.base !in setOf("て", "ない", "ある", "なる", "は", "も")
            ) {
                Morpheme(t.surface, "副詞", "一般", "*", "*", "*", t.surface, "はやく")
            } else {
                null
            }
        },
        // 間 after の (二人の間, 夏休みの間) is あいだ, "between, during", not ま, "room, pause".
        Repair("間 after の", "二人の間に座った。") {
            val prev = prev
            if (t.surface == "間" && t.pos == "名詞" && t.pos2 == "一般" && t.readingOrSurface == "ま" && prev?.surface == "の" && prev.pos == "助詞") {
                t.copy(reading = "あいだ")
            } else {
                null
            }
        },
        // 間 after a word that describes it (長い間, 待っている間, いない間) is あいだ, "a while, while", not ま, "room,
        // pause", which the tokenizer reads after anything but の. Not before も (寝る間もない, "no time to sleep"), nor in
        // あっと言う間, "in an instant", both ま.
        Repair("間 after a word that describes it", "長い間、待った。") {
            val prev = prev
            val describes = prev != null && prev.form == "基本形" && prev.pos in setOf("形容詞", "動詞", "助動詞")
            val instant = prev?.base in setOf("言う", "いう") && before?.surface == "と"
            if (t.surface == "間" && t.pos == "名詞" && t.pos2 == "一般" && t.readingOrSurface == "ま" && describes && !instant && next?.surface != "も") {
                t.copy(reading = "あいだ")
            } else {
                null
            }
        },
        // And after a count's もの (何年もの間), which the tokenizer reads as the suffix 間, かん, "for (a stretch)".
        Repair("間 after a count's もの", "何年もの間、住んだ。") {
            val prev = prev
            if (t.surface == "間" && t.pos2 == "接尾" && prev?.surface == "もの" && prev.pos2 == "接尾" && before?.isCounter == true) {
                t.copy(pos2 = "一般", pos3 = "*", reading = "あいだ")
            } else {
                null
            }
        },
        // 後 after の (仕事の後で) is あと; the tokenizer says のち.
        Repair("後 after の", "仕事の後で、会った。") {
            if (t.surface == "後" && t.pos2 == "非自立") t.copy(reading = "あと") else null
        },
        // 下 after の before で (机の下で) is した, "under", not the written もと, "under someone's guidance", and its で is
        // "at", not だ.
        Repair("下 after の before で", "机の下で、寝た。") {
            if (t.surface == "下" && t.pos2 == "非自立" && prev?.surface == "の" && next?.surface == "で") t.copy(pos2 = "一般", pos3 = "*", reading = "した") else null
        },
        Repair("で after の下", "机の下で、寝た。") {
            val prev = prev
            if (t.surface == "で" && t.pos == "助動詞" && prev?.surface == "下" && prev.pos2 == "非自立" && before?.surface == "の") {
                Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
            } else {
                null
            }
        },
        // で after a count (二人で、, 三日で終わる, 一回では) is the particle, "as, in, with", not だ's ～て: a count is
        // how something is done, not what something is.
        Repair("で after a count", "三日で、終わる。") {
            if (t.surface == "で" && t.pos == "助動詞" && prev?.isCounter == true && before?.isNumber == true) {
                Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
            } else {
                null
            }
        },
        // で between a place or thing and a verb, adverb or また (部屋でまた弾いた) is the particle, "in, at, with", not
        // だ's ～て, which the tokenizer reads before また: "it's a room, and" says nothing there (#1590). A な word
        // (静かで), 中 (仕事中で) and a pause (、) keep だ's.
        Repair("で between a noun and a verb", "帰って、部屋でまたベースを弾いた。") {
            val prev = prev
            val next = next
            if (t.surface == "で" && t.pos == "助動詞" && t.type == "特殊・ダ" && prev?.pos == "名詞" && prev.pos2 in setOf("一般", "固有名詞", "代名詞") &&
                next?.pos in setOf("動詞", "副詞", "接続詞")
            ) {
                Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "で")
            } else {
                null
            }
        },
        // 方 after あの, この, その or どの is a person (あの方), not ～のほう.
        Repair("方 after あの", "あの方は先生です。") {
            val prev = prev
            if (t.surface == "方" && prev?.pos == "連体詞" && prev.base in setOf("あの", "この", "その", "どの")) t.copy(pos2 = "一般", pos3 = "*", reading = "かた") else null
        },
        // いい standing alone (すごい！いい！) is "good", not the stem of 言う, and so is いい before です (はい！いいですよ！)
        // or じゃん and じゃない (いいじゃん！): a verb's stem never takes either.
        Repair("いい is good", "すごい！いい！") {
            val prev = prev
            val next = next
            if (t.surface == "いい" && t.base == "いう" &&
                (((prev == null || prev.pos == "記号") && (next == null || next.pos == "記号" || next.pos2 == "終助詞")) ||
                    next?.base == "です" || next?.surface?.startsWith("じゃ") == true)
            ) {
                Morpheme("いい", "形容詞", "自立", "*", "基本形", "形容詞・イイ", "いい", "いい")
            } else {
                null
            }
        },
        // よし standing alone (よし、行こう！) is "all right!", not old-fashioned よい.
        Repair("よし standing alone", "よし、行こう！") {
            val prev = prev
            val next = next
            if (t.surface == "よし" && t.pos == "形容詞" && (prev == null || prev.pos == "記号") && (next == null || next.pos == "記号")) {
                Morpheme("よし", "感動詞", "*", "*", "*", "*", "よし", "よし")
            } else {
                null
            }
        },
        // ない straight after は, も or が (ことはない, お金もない) is the adjective "there isn't", not the negative
        // ending, but ではない and じゃない are "isn't", after から or だけ too (好きだからではない).
        Repair("ない after は, も or が", "行ったことはない。") {
            val prev = prev
            if (t.pos == "助動詞" && t.base == "ない" && prev?.pos == "助詞" && prev.surface in setOf("は", "も", "が") && before?.base != "で" &&
                !(before?.surface == "で" && at(-3)?.base in AFTER_ONLY)
            ) {
                t.copy(pos = "形容詞", pos2 = "自立", type = "形容詞・アウオ段")
            } else {
                null
            }
        },
        // すぎ after a stem (大きすぎ！, 練習しすぎ) is ～すぎる cut short, not the noun 過ぎ.
        Repair("すぎ after a stem", "大きすぎ！") {
            val prev = prev
            if (t.surface == "すぎ" && t.pos == "名詞" && prev != null &&
                ((prev.pos == "形容詞" && prev.form == "ガル接続") || (prev.pos == "動詞" && prev.form == "連用形"))
            ) {
                Morpheme("すぎ", "動詞", "非自立", "*", "連用形", "一段", "すぎる", "すぎ")
            } else {
                null
            }
        },
        // あれ that isn't asked or cried out on its own (あれ、ビール？, a table's あれ) is "that one", not "huh?" (あれ？).
        Repair("あれ the interjection as that one", "あれ、ビール？") {
            if (t.surface == "あれ" && t.pos == "感動詞" && next?.surface !in setOf("？", "！", "?", "!", "っ")) {
                Morpheme("あれ", "名詞", "代名詞", "一般", "*", "*", "あれ", "あれ")
            } else {
                null
            }
        },
        // あれ asked after a pause (…あれ？) is "huh?", not ある's old command "be!".
        Repair("あれ asked after a pause", "…あれ？軽いね。") {
            if (t.surface == "あれ" && t.pos == "動詞" && t.base == "ある" && t.form.startsWith("命令") && next?.surface in setOf("？", "！", "?", "!")) {
                Morpheme("あれ", "感動詞", "*", "*", "*", "*", "あれ", "あれ")
            } else {
                null
            }
        },
        // あれ ending a statement (昔から、ずっとあれ。) is "that", not ある's old command "be!", which casual speech never uses.
        Repair("あれ ending a statement", "昔から、ずっとあれ。") {
            if (t.surface == "あれ" && t.pos == "動詞" && t.base == "ある" && t.form.startsWith("命令") && next?.surface !in setOf("？", "！", "?", "!")) {
                Morpheme("あれ", "名詞", "代名詞", "一般", "*", "*", "あれ", "あれ")
            } else {
                null
            }
        },
        // あの on its own, with nothing before or after it (a table's あの), is "that", not the "um" of a pause, and so is
        // あの before an adjective (あの黒いかばん, あの大きな店): a pause comes before what's said, not inside it.
        Repair("あの as that", "また、あの黒いかばん。") {
            if (t.surface == "あの" && t.pos == "フィラー" && ((prev == null && next == null) || next?.pos in setOf("形容詞", "連体詞"))) {
                Morpheme("あの", "連体詞", "*", "*", "*", "*", "あの", "あの")
            } else {
                null
            }
        },
        // あの before a pause (あの、すみません。, あの…それは…, あの？, あの。) or at the end of a line is the filler, "um", not
        // "that": nothing follows it to point at. An opening bracket isn't a pause (あの「…」 points at what's quoted).
        Repair("あの before a pause", "あの、すみません。") {
            val next = next
            if (t.surface == "あの" && t.pos == "連体詞" && (next == null || (next.pos == "記号" && next.pos2 != "括弧開"))) {
                Morpheme("あの", "フィラー", "*", "*", "*", "*", "あの", "あの")
            } else {
                null
            }
        },
        // そう with nothing it could attach to before it (…そう。, いつもそう) is the adverb, "so, like that", not ～そう's
        // "looks like", and after a plain form (高いそうです, 来るそうな) it's what you heard, ～そうだ: "looks like" takes a
        // stem (高そう, 来そう).
        Repair("そう the adverb", "いつもそう。") {
            val prev = prev
            if (t.surface == "そう" && t.pos == "名詞" && t.pos2 == "接尾" && (prev == null || prev.pos in setOf("記号", "副詞"))) {
                Morpheme("そう", "副詞", "助詞類接続", "*", "*", "*", "そう", "そう")
            } else {
                null
            }
        },
        Repair("そう of hearsay", "高いそうです。") {
            val prev = prev
            if (t.surface == "そう" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.form == "基本形" && prev.pos in setOf("形容詞", "動詞", "助動詞")) {
                t.copy(pos2 = "特殊")
            } else {
                null
            }
        },
        // 半 after a counter (一時間半, 五時半) is the word "half", which the tokenizer sometimes files as a suffix.
        Repair("半 after a counter", "一時間半。") {
            if (t.surface == "半" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.isCounter == true) t.copy(pos2 = "一般", pos3 = "*") else null
        },
        // 中 after a counted stretch of time (一日中, 一年中) is じゅう, "all through it", not ちゅう.
        Repair("中 after a counted stretch", "一日中走った。") {
            if (t.isDuring && t.readingOrSurface == "ちゅう" && prev?.isCounter == true && before?.isNumber == true) t.copy(reading = "じゅう") else null
        },
        // で after ない (押さないで。) is ～ないで's, "don't", not the sentence-ending で the tokenizer sometimes files it as.
        Repair("で after ない", "押さないで。横に引くの。") {
            val prev = prev
            if (t.surface == "で" && t.pos == "助詞" && t.pos2 == "終助詞" && prev?.pos == "助動詞" && prev.base == "ない") t.copy(pos2 = "接続助詞", pos3 = "*") else null
        },
        // すい after お腹 (お腹すいてる, お腹がすいてる) is すく, "be hungry", not 吸う, "breathe in".
        Repair("すい after お腹", "お腹すいてるかな。") {
            if (t.surface == "すい" && t.base == "すう" && (prev?.base == "お腹" || (prev?.surface == "が" && before?.base == "お腹"))) {
                t.copy(base = "すく", type = "五段・カ行イ音便", reading = "すい")
            } else {
                null
            }
        },
        // A color before の standing for a thing (茶色のがいい, 茶色のと黄色いの) is the noun 茶色, "the brown one", not the
        // stem of 茶色い, which only comes before がる or さ.
        Repair("a color before の", "茶色のがいい。") {
            val next = next
            if (t.pos == "形容詞" && t.form == "ガル接続" && next?.surface == "の" && next.pos == "名詞" && next.pos2 == "非自立") {
                Morpheme(t.surface, "名詞", "一般", "*", "*", "*", t.surface, t.readingOrSurface)
            } else {
                null
            }
        },
        // 物 after an adjective or verb (欲しい物, つまらないもの, 買ったもの) is the word "thing", not grammar, but the
        // もの of だもの ("because") and of ～ものだ ending a sentence ("that's what one does", 早く寝るものだ) stays
        // as it is. つまらない物だけど goes on past the だ, so it's still the thing.
        Repair("物 the word thing", "欲しい物がある。") {
            val prev = prev
            val next = next
            val after = after
            if ((t.surface == "物" || t.surface == "もの") && t.pos == "名詞" && t.pos2 == "非自立" &&
                (prev?.pos == "形容詞" || prev?.pos == "動詞" || (prev?.pos == "助動詞" && prev.base in setOf("た", "ない"))) &&
                !(next?.pos == "助動詞" && next.base in setOf("だ", "です") && (after == null || after.pos == "記号" || after.pos2 == "終助詞"))
            ) {
                t.copy(pos2 = "一般", pos3 = "*")
            } else {
                null
            }
        },
        // こと after a word like 同じ, その or どんな, after an adjective (いいこと, 大事なこと) or after の (猫のこと) is the
        // word 事, "thing", not grammar. After a verb (食べること, 見たこと) it's still the こと that makes a verb a noun.
        Repair("事 the word thing", "同じことを言った。") {
            val prev = prev
            val namesThing = prev != null && (
                prev.pos == "連体詞" || prev.pos == "形容詞" ||
                    (prev.surface == "な" && prev.pos == "助動詞" && before?.pos2 == "形容動詞語幹") ||
                    (prev.surface == "の" && prev.pos == "助詞" && prev.pos2 == "連体化")
                )
            if ((t.surface == "こと" || t.surface == "事") && t.pos == "名詞" && t.pos2 == "非自立" && namesThing) {
                t.copy(pos2 = "一般", pos3 = "*")
            } else {
                null
            }
        },
        // では after から or だけ before ない or ある (好きだからではない, 先生のためだけでは、ありません) is the では of ではない,
        // "it isn't", as じゃ is: the tokenizer takes its で for だ's ～て, which だけ or から then takes in. Before anything
        // else (話だけでは、届かない, "talk alone won't reach") it's で, "with", and stays.
        Repair("では after から or だけ", "好きだからではない。") {
            val prev = prev
            val then = at(2)?.let { if (it.pos == "記号" && it.pos2 == "読点") at(3) else it }
            if (t.surface == "で" && t.pos == "助動詞" && t.base == "だ" && prev?.pos == "助詞" && prev.base in AFTER_ONLY &&
                next?.surface == "は" && next?.pos == "助詞" && then != null && then.base in setOf("ない", "ある")
            ) {
                Morpheme("で", "助詞", "格助詞", "一般", "*", "*", "で", "デ")
            } else {
                null
            }
        },
        // 足り before ません (お金が足りません) is 足りる, "to be enough", as 足りない and 足ります read, not the older 足る.
        Repair("足りる, not 足る", "お金が足りません。") {
            if (t.surface == "足り" && t.pos == "動詞" && t.base == "足る") t.copy(type = "一段", base = "足りる", reading = "タリ") else null
        },
        // たち after a noun (男の人たち, 学生たち) is the word ～達, more than one, not a name's suffix. Where the
        // dictionary has the whole (人たち, 子供たち), the reader still reads it whole.
        Repair("たち after a noun", "学生たちが来た。") {
            if (t.surface == "たち" && t.pos == "名詞" && t.pos2 == "接尾" && prev?.pos == "名詞") t.copy(pos2 = "一般", pos3 = "*", base = "達", reading = "タチ") else null
        },
        // もう before a number and a counter (もう一回, もう一つ, もう三本) means "more, another", not the "already" the
        // stories pin it to (#835). It stays もう, a word you know, and only its sense changes: read whole, もう一回
        // would be a new word. Before a time or an age it's "already" (もう九時だよ), unless the number is one.
        Repair("もう before a number and a counter", "もう一回！") {
            if (t.surface == "もう" && t.pos == "副詞" && moreOf(this)) t.copy(sense = "more") else null
        },
        // So is もう before ちょっと or すこし, "a little more" (もうちょっとだ). The tokenizer keeps もう少し whole, a word of its own.
        Repair("もう before a little", "もうちょっと頑張ろう。") {
            if (t.surface == "もう" && t.pos == "副詞" && next?.surface in setOf("ちょっと", "すこし", "少し")) t.copy(sense = "more") else null
        },
        // ちょっと before 待って (ちょっと待って, ちょっと、待ってください) is "just a minute", not the "a little" it says
        // elsewhere (#1934), so no line has to pin it. Only the て form asks someone to wait: ちょっと待った is
        // "waited a little".
        Repair("ちょっと before 待って", "ちょっと待ってください！") {
            val wait = if (next?.surface == "、") 2 else 1
            val waits = at(wait)?.let { it.pos == "動詞" && it.base == "待つ" && it.surface == "待っ" } == true && at(wait + 1)?.surface == "て"
            if (t.surface == "ちょっと" && waits) t.copy(sense = "just a minute") else null
        },
        // 時間 after a number or 何 (三時間, 十三時間, 何時間) is how long, "hour", not the "time" its card asks (#1970),
        // so no line has to pin it.
        Repair("時間 after a number", "三時間くらい練習した。") {
            if (t.surface == "時間" && prev?.let { it.isNumber || it.surface == "何" } == true) t.copy(sense = "hour") else null
        },
        // 全然 before 違う in any form (全然違う, 全然、違います) is "completely": its pane would lead with "(not) at all" over
        // a sentence with no negative in it (#1959). Its 13 lines need no pins.
        Repair("全然 before 違う", "全然、違う。") {
            val differs = if (next?.surface == "、") 2 else 1
            if (t.surface == "全然" && at(differs)?.let { it.pos == "動詞" && it.base == "違う" } == true) t.copy(sense = "completely") else null
        },
        // できる is pinned "to be able to do", what most of the stories mean by it. What it's said of gives its other
        // everyday senses: a friend (友達、できたよ) is made, something made (ご飯ができた, 曲ができた) is made or ready, and
        // できている is done (まだ、できていない, not finished yet).
        Repair("できる of a friend", "友達、できたよ。") {
            val of = saidOf(this)?.base
            when {
                !dekiru(t) || of !in GOTTEN -> null
                of in setOf("友達", "友だち") -> t.copy(sense = "to make (a friend)")
                else -> t.copy(sense = "to get (a girlfriend, free time, etc.)")
            }
        },
        Repair("できている, done", "まだ、できていない。") {
            val next = next
            val done = (next?.surface == "て" && next.pos == "助詞" && after?.base == "いる") ||
                (next?.pos == "動詞" && next.pos2 == "非自立" && next.base == "てる")
            // 木でできている is what it's made of, not done.
            val madeOf = prev?.surface == "で" && prev?.pos == "助詞"
            if (dekiru(t) && done && !madeOf) t.copy(sense = if (saidOf(this)?.base in READY) "to be ready" else "to be finished") else null
        },
        Repair("できた of a thing", "ご飯ができた。") {
            // Past, plain or polite: できた, できました.
            val past = next?.pos == "助動詞" && (next?.base == "た" || (next?.base == "ます" && after?.base == "た"))
            val of = saidOf(this)?.base
            if (dekiru(t) && past && of in MADE) t.copy(sense = if (of in READY) "to be ready" else "to be made") else null
        },
        // 下 and 上 after 一番 (階段の一番下, 一番上の箱) are the nouns した and うえ, "the very bottom, the very top", not
        // the suffixes か and じょう the tokenizer files them as (which then read as a name).
        Repair("下 or 上 after 一番", "階段の一番下の木。") {
            val said = mapOf("下" to "した", "上" to "うえ")[t.surface]
            if (said != null && t.pos == "名詞" && t.pos2 == "接尾" && prev?.surface == "一番") t.copy(pos2 = "一般", pos3 = "*", reading = said) else null
        },
        // A counter a note names on its own (万 is ten thousand; 時 is the hour), the whole of its run of Japanese. A
        // note about 時 the word, とき, can't name it alone: line pins don't reach a note, so it says it in a phrase (その時).
        Repair("a counter named on its own", "万") {
            if (tokens.all { it === t || it.pos == "記号" }) NAMED_ALONE[t.surface] else null
        },
        // A name's suffix a note names on its own (ちゃん is a friendly さん), the whole of its run of Japanese, is the
        // suffix, as it is after a name: alone, the tokenizer takes it for a noun, so ちゃん read as the obsolete
        // 父 "dad", さん as 三 and 様 as よう (#1023).
        Repair("a name's suffix named on its own", "ちゃん") {
            val said = NAME_SUFFIXES[t.surface]
            if (said != null && t.pos == "名詞" && tokens.all { it === t || it.pos == "記号" }) t.copy(pos2 = "接尾", pos3 = "人名", base = t.surface, reading = said) else null
        },
        // ます quoted with です (「です、ます」) is the ending, not 鱒, a trout.
        Repair("ます quoted with です", "「です、ます」は大事。") {
            if (t.surface == "ます" && t.pos == "名詞" && prev?.pos == "記号" && before?.base == "です") {
                Morpheme("ます", "助動詞", "*", "*", "基本形", "特殊・マス", "ます", "ます")
            } else {
                null
            }
        },
        // 空く is あく, "to become free" (a room, a seat), unless a stomach is what's empty (お腹が空いた), which is
        // すく. The tokenizer reads it by its form, not its sense: the plain 空く is always すく to it, and 空き or
        // 空い always あ (#969). Uncrowded (電車が空いてる) is すいてる too, which needs a line's pin.
        // あく's entry is 開く's too, and JMdict ties none of its senses to a spelling, so its first, "to open (e.g.
        // doors)", would lead for a room that comes free: written 空く, it's "to be vacant" (#1021).
        Repair("空く is あく unless it's a stomach", "家の部屋が一つ、空く。") {
            val said = t.readingOrSurface
            val hungry = (1..3).any { at(-it)?.base in STOMACH }
            val wanted = (if (hungry) "す" else "あ") + said.drop(1)
            if (t.base != "空く" || t.pos != "動詞" || said.first() !in "あす") null
            else if (hungry) t.copy(reading = wanted).takeIf { said != wanted }
            else t.copy(reading = wanted, sense = VACANT)
        },
        // ある is the verb, "to be, to have", not 或る, "a certain", when something makes it a predicate: a subject or
        // place right before it (駅にある自転車, 理由がある時), or no noun after it for 或る to name, as before はず,
        // こと or よう (あるはずだ, あることはある), or ending the clause. The tokenizer reads it 或る whenever a noun
        // follows and nothing before it in the sentence says otherwise. ある日 and ある時 after a topic (私は、ある日)
        // stay 或る.
        Repair("ある the verb, not 或る", "あるはずだ。") {
            if (t.surface == "ある" && t.pos == "連体詞" && aruIsVerb(this)) ARU else null
        },
        // And 或る, not the verb, before a time after a topic: 彼はある日 is "one day", not "the day he has".
        Repair("ある日 after a topic is 或る", "彼はある日、来た。") {
            if (t.surface == "ある" && t.pos == "動詞" && t.form == "基本形" && prev?.surface == "は" && prev?.pos == "助詞" && next?.let(::isTime) == true) {
                Morpheme("ある", "連体詞", "*", "*", "*", "*", "ある", "ある")
            } else {
                null
            }
        },
        // さ ending a sentence or a phrase after a noun (猫さ、昨日さ、) is the casual particle, "you know", not the
        // suffix of 寒さ, "-ness", which the tokenizer files it as and the reader then finds a name for (#1064). After
        // a na-adjective too (大丈夫さ、), but not after の or この: there, and before a particle (便利さが), it's -ness (この静かさ、).
        Repair("さ after a noun", "猫さ、かわいいよ。") {
            val prev = prev
            val next = next
            val ends = next == null || next.pos == "記号"
            val adjective = prev?.pos2 == "形容動詞語幹"
            if (t.surface == "さ" && t.pos == "名詞" && t.pos2 == "接尾" && t.pos3 == "特殊" && ends && prev?.pos == "名詞" &&
                (!adjective || (before?.surface != "の" && before?.pos != "連体詞"))
            ) {
                t.copy(pos = "助詞", pos2 = "終助詞", pos3 = "*")
            } else {
                null
            }
        },
        // すごく before what it says more of (すごく暑い, すごく、うるさい) is the adverb "awfully, very", a sense of its own,
        // not "amazing", which the stories pin すごい to (#1603). So is any adjective's く form whose entry has an adverb
        // sense ([ADVERB_SENSES]); the rest keep their own sense, as JMdict has nothing else for them.
        Repair("an adjective's く form as an adverb", "外は、すごく暑い。") {
            adverbSense(t, next)?.let { t.copy(sense = it) }
        },
        // 大きい or 小さい said of a voice or a sound (大きい声で, 声が小さい, 音を小さくして) is loud or quiet, not big or small.
        Repair("an adjective said of a sound", "大きい声で笑った。") {
            ofSound(this)?.let { t.copy(sense = it) }
        },
        // 一番 before what it's the most of (一番暑い日, 一番好き, 一番前) is "most", not the noun "number one", which it is
        // on its own (一番だから, 一番になる, 一番に来る).
        Repair("一番 before what it's the most of", "一番暑い日だ。") {
            if (t.surface == "一番" && t.pos == "名詞" && most(this)) t.copy(sense = "most") else null
        },
        // 最後 is "the end" (最後まで, 最後に, ゲームの最後で), but "the last" before の (最後の日) or said of something (最後だね).
        Repair("最後 the end", "最後まで読んだ。") {
            if (t.surface == "最後" && t.pos == "名詞" && !last(this)) t.copy(sense = "end") else null
        },
    )

    /** What ends a cry: やった！ */
    private val CRIES = setOf("！", "!", "！！")

    /**
     * Whether [w]'s token opens what's said: at the start, after a 「, a speaker's label or the end of another sentence, or
     * after a name called out and its comma (ユキさん、やった！).
     */
    private fun opensSaying(w: Window): Boolean {
        val prev = w.prev ?: return true
        if (prev.pos == "記号" && prev.pos2 != "読点") return true
        if (prev.surface.endsWith("「")) return true
        val called = w.before ?: return false
        return prev.pos2 == "読点" && (called.pos3 == "人名" || called.pos2 == "代名詞" && called.surface in setOf("君", "お前"))
    }

    /**
     * Adjectives whose entry has a sense of its own as an adverb (JMdict's adv), by the gloss that names it: すごく暑い is
     * "awfully hot", not "amazing". Only すごい and えらい among the common adjectives have one; any other's く form is the
     * adjective's own sense ([adverbSense]).
     */
    private val ADVERB_SENSES = mapOf("すごい" to "awfully", "凄い" to "awfully", "えらい" to "very", "偉い" to "very")

    /**
     * The adverb sense of the adjective [t] in its く form, used as an adverb: before a predicate, a comma or the end
     * (すごく暑い, すごく、うるさい, はい。すごく。), not before なる, ない, て or a particle (すごくなった, すごくない).
     */
    private fun adverbSense(t: Morpheme, next: Morpheme?): String? {
        val sense = ADVERB_SENSES[t.base] ?: return null
        if (t.pos != "形容詞" || t.form != "連用テ接続") return null
        if (next == null) return sense
        val adverbial = when (next.pos) {
            "記号", "形容詞", "副詞", "連体詞" -> next.base != "ない"
            "動詞" -> next.base !in setOf("なる", "する")
            "名詞" -> next.pos2 != "非自立"
            else -> false
        }
        return sense.takeIf { adverbial }
    }

    /**
     * Adjectives said of a sound or a voice, and the sense that has them loud or quiet, by its gloss, with the gloss
     * shown for a voice and for a sound: 大きい声 is "loud", 小さい音 "low". 大きな and 小さな have one sense, "big"
     * and "small", so they stay it.
     */
    private val OF_SOUND = mapOf("大きい" to Pair("loud", "loud"), "小さい" to Pair("soft (e.g. voice)", "low (e.g. sound)"))

    /** Sounds and voices, which an adjective's size makes loud or quiet. */
    private val SOUNDS = setOf("声", "音")

    /**
     * The gloss [w]'s adjective shows when it's said of a sound: right before it (大きい声で), or with the sound as
     * what it's said of, back past が, は, も, を or より, a comma and an adverb (声が小さい, 音、大きくしていい,
     * 雨の音が、すごく大きい, 私の声より、大きい).
     */
    private fun ofSound(w: Window): String? {
        val (voice, sound) = OF_SOUND[w.t.base]?.takeIf { w.t.pos == "形容詞" } ?: return null
        val next = w.next
        if (w.t.form == "基本形" && next?.surface in SOUNDS && next?.pos == "名詞") return if (next?.surface == "声") voice else sound
        for (k in 1..5) {
            val m = w.at(-k) ?: return null
            if (m.surface in SOUNDS && m.pos == "名詞") return if (m.surface == "声") voice else sound
            val skipped = (m.pos == "助詞" && m.base in setOf("が", "は", "も", "を", "より")) || (m.pos == "記号" && m.pos2 == "読点") ||
                m.pos == "副詞" || adverbSense(m, w.at(-k + 1)) != null
            if (!skipped) return null
        }
        return null
    }

    /** Places 一番 puts something at the very end of: 一番前, the very front; 一番下, the very bottom. */
    private val PLACES = setOf("前", "後ろ", "うしろ", "下", "上", "奥", "向こう", "先", "端", "横", "右", "左", "近く", "遠く", "外", "中", "隅")

    /** Firsts and lasts 一番 makes the very first or last: 一番最初, 一番初め. */
    private val ENDS = setOf("最初", "初め", "はじめ", "最後")

    /**
     * Whether 一番 at [w] is "most", before (past a comma) what it's the most of: an adjective (一番暑い, 一番大きな), a
     * な-adjective or a noun that takes する (一番好き, 一番大事, 一番心配), an adverb (一番よく), a verb (一番疲れている), a
     * place (一番前) or a first or last (一番最初). Anywhere else it's the noun "number one", first place: 一番だ, 一番に来る,
     * 一番は, 一番になる.
     */
    private fun most(w: Window): Boolean {
        val next = w.next?.let { if (it.pos == "記号" && it.pos2 == "読点") w.after else it } ?: return false
        return when (next.pos) {
            "形容詞", "副詞" -> true
            "連体詞" -> next.surface in setOf("大きな", "小さな")
            "動詞" -> next.pos2 == "自立" && next.base != "なる"
            "名詞" -> next.pos2 in setOf("形容動詞語幹", "サ変接続") || next.pos3 == "形容動詞語幹" || next.surface in PLACES || next.surface in ENDS
            else -> false
        }
    }

    /**
     * Whether 最後 at [w] is "the last" one: before の (最後の日), after で (明日で最後), or said of something, before だ,
     * じゃ or かも with no の before it (最後だね, 最後じゃない, 最後かもしれない). Anywhere else it's "the end": 最後まで,
     * 最後に, ゲームの最後で, and 今年の最後だ, the end of the year.
     */
    private fun last(w: Window): Boolean {
        val next = w.next
        if (next?.surface == "の" && next.pos == "助詞") return true
        val prev = w.prev
        if (prev?.surface == "で" && prev.pos == "助詞") return true
        val said = next != null && ((next.pos == "助動詞" && next.base in setOf("だ", "です")) || next.surface in setOf("じゃ", "じゃあ", "かも"))
        val of = if (prev?.pos == "記号" && prev.pos2 == "読点") w.before else prev
        return said && !(of?.surface == "の" && of.pos == "助詞")
    }

    /** ある the verb, in its plain form. */
    private val ARU = Morpheme("ある", "動詞", "自立", "*", "基本形", "五段・ラ行アル", "ある", "ある")

    /** Particles that, right before ある, make it the verb: its subject or its place (理由が, 駅に, お金も). */
    private val ARU_SUBJECT = setOf("が", "は", "も", "に", "で", "には", "にも", "でも")

    /** Words before which ある is the verb ending a clause, not 或る naming a noun: あるはず, あること, あるよう. */
    private val ARU_ENDINGS = setOf("はず", "の", "こと", "よう", "わけ", "ため", "みたい", "らしい")

    /** Whether [m] is a time ある before is 或る after a topic: 日, 時, 朝, the nouns the tokenizer files as adverbial. */
    private fun isTime(m: Morpheme) = m.pos == "名詞" && (m.pos2 == "副詞可能" || m.pos3 == "副詞可能")

    /** Whether the 連体詞 ある at [w] is the verb ([Repair] "ある the verb, not 或る"). */
    private fun aruIsVerb(w: Window): Boolean {
        val next = w.next
        if (next == null || next.pos != "名詞" || next.surface in ARU_ENDINGS) return true
        val prev = w.prev ?: return false
        if (prev.pos != "助詞" || prev.surface !in ARU_SUBJECT) return false
        // A topic before a time (私はある日) is the sentence's, and ある日 "one day".
        return !(prev.surface == "は" && isTime(next))
    }

    /** 空く's sense when it's あく: a room, a seat or the bath comes free. */
    private const val VACANT = "to be vacant"

    /** Words for a stomach, whose 空く is "to be hungry", すく. */
    private val STOMACH = setOf("お腹", "腹", "おなか")
}

/**
 * A phrase of [nouns], [particle] and [last], a verb or adjective in any form, which the dictionary has as one
 * word (年を取る); [example] uses it conjugated.
 */
internal class Across(val nouns: Set<String>, val particle: String, val last: Set<String>, val example: String) {
    /** The phrase starting at [w]'s token as one token, conjugated as its last word is, or null when it isn't there. */
    fun read(w: Window): Morpheme? {
        val noun = w.t
        val particle = w.next ?: return null
        val last = w.after ?: return null
        if (noun.pos != "名詞" || noun.surface !in nouns) return null
        if (particle.pos != "助詞" || particle.surface != this.particle) return null
        if (!last.isInflectingHead || last.base !in this.last) return null
        val head = noun.surface + particle.surface
        return Morpheme(
            head + last.surface, last.pos, last.pos2, last.pos3, last.form, last.type, head + last.base,
            noun.readingOrSurface + particle.readingOrSurface + last.readingOrSurface,
        )
    }
}
