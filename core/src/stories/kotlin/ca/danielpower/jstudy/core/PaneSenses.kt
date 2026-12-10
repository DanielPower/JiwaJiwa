package ca.danielpower.jstudy.core

/**
 * The sense the reader's pane shows where what follows a word decides it (#1603): すごく暑い is "awfully", 大きい声
 * "loud", 一番好き "most", 最後まで "the end", and やった！ on its own is "hooray". Each rule reads only the words as
 * read, not the token repairs that give the sense (TokenRepairs), so it catches a repair that fires where it shouldn't
 * as well as one that misses. StoryCheck runs it over the stories; a line's own pin is the author's call, so it's left be.
 */
internal object PaneSenses {
    /** A use whose sense doesn't fit, by its [rule] id, with what's wrong in a few words. */
    data class Miss(val rule: String, val text: String)

    /**
     * A rule: for a use of one of [lemmas], the gloss the pane shows ([ReadingWord.gloss]) where it [fits], given
     * the line's words and the use's place; where it doesn't, the use keeps the stories' sense, with no gloss of its own.
     */
    private class Rule(val id: String, val lemmas: Set<String>, val gloss: (List<ReadingWord>, Int) -> String?)

    private val RULES = listOf(
        // すごく as an adverb, before anything but なる, is "awfully; very" (JMdict's adv sense), not "amazing".
        Rule("sense-sugoku", setOf("すごい", "凄い")) { words, i -> "awfully".takeIf { words[i].surface == "すごく" && words.getOrNull(i + 1)?.lemma != "なる" } },
        // 大きい and 小さい of a voice or a sound: loud, or soft and low.
        Rule("sense-loud", setOf("大きい")) { words, i -> soundOf(words, i)?.let { "loud" } },
        Rule("sense-soft", setOf("小さい")) { words, i -> soundOf(words, i)?.let { if (it == "声") "soft (e.g. voice)" else "low (e.g. sound)" } },
        // 一番 before a word, past a comma, other than なる, is "most": 一番好き, 一番前, 一番、楽しかった日. Before
        // grammar it's first place: 一番だ, 一番に, 一番は, 一番の.
        Rule("sense-most", setOf("一番")) { words, i ->
            val next = words.getOrNull(i + 1)?.let { if (it.surface == "、") words.getOrNull(i + 2) else it }
            "most".takeIf { next != null && next.kind == WordKind.WORD && next.lemma != "なる" }
        },
        // 最後 is "the end", unless it's "the last": before の, after で (今日で最後), or said of something with no の
        // before it (最後だね, 最後じゃない, 最後かもしれない).
        Rule("sense-end", setOf("最後")) { words, i ->
            val next = words.getOrNull(i + 1)?.surface.orEmpty()
            val prev = words.getOrNull(i - 1)?.let { if (it.surface == "、") words.getOrNull(i - 2) else it }
            val said = SAID.containsMatchIn(next) && prev?.surface != "の"
            "end".takeIf { next != "の" && words.getOrNull(i - 1)?.surface != "で" && !said }
        },
    )

    /** だ, です or じゃ after 最後 (最後だね, 最後じゃない, 最後かも), not だけ or the particle で. */
    private val SAID = Regex("^(だ(?!け)|です|でし|じゃ|かも)")

    /** Voices and sounds, which make an adjective of size loud or quiet. */
    private val SOUNDS = setOf("声", "音")

    /** Particles between a sound and what's said of it: 声が小さい, 音を小さくして, 私の声より、大きい. */
    private val BETWEEN = setOf("が", "は", "も", "を", "より")

    /** Words that only say how much, between a sound and its size: 声が、すごく大きい, 声がとても大きい. */
    private val HOW_MUCH = setOf("すごい", "凄い", "とても", "本当に", "少し", "もっと", "ずっと", "だんだん", "どんどん", "やっぱり", "いつも", "こんなに")

    /** The sound the adjective at [i] is said of, 声 or 音: right after it in its plain form, or before it past [BETWEEN], a comma and [HOW_MUCH]. */
    private fun soundOf(words: List<ReadingWord>, i: Int): String? {
        val next = words.getOrNull(i + 1)
        if (words[i].surface == words[i].lemma && next?.lemma in SOUNDS) return next!!.lemma
        for (j in i - 1 downTo maxOf(0, i - 5)) {
            val w = words[j]
            if (w.lemma in SOUNDS && w.kind == WordKind.WORD) return w.lemma
            val skipped = (w.kind == WordKind.GRAMMAR && w.surface in BETWEEN) || w.surface == "、" || w.lemma in HOW_MUCH
            if (!skipped) return null
        }
        return null
    }

    /** Cries that end a やった said on its own. */
    private val CRIES = setOf("！", "！！", "!")

    fun find(paragraph: List<ReadingWord>): List<Miss> = paragraph.indices.mapNotNull { i -> miss(paragraph, i) }

    private fun miss(words: List<ReadingWord>, i: Int): Miss? {
        val w = words[i]
        if (w.kind != WordKind.WORD || w.linePin) return null
        val line = words.subList(maxOf(0, i - 4), i).joinToString("") { it.surface } + "【${w.surface}】" + words.drop(i + 1).take(4).joinToString("") { it.surface }
        if (w.surface == "やった") {
            val alone = words.getOrNull(i + 1)?.surface in CRIES && words.getOrNull(i - 1).let { p ->
                p == null || (p.kind == WordKind.PUNCTUATION && p.surface != "、") || (p.surface == "、" && words.getOrNull(i - 2)?.kind == WordKind.NAME)
            }
            return when {
                alone && w.lemma != "やった" -> Miss("sense-yatta", "$line: やった！ on its own is the cry やった, \"hooray\", not やる's past")
                !alone && w.lemma == "やった" -> Miss("sense-yatta", "$line: やった inside a sentence is やる's past, not the cry \"hooray\"")
                else -> null
            }
        }
        val rule = RULES.firstOrNull { w.lemma in it.lemmas } ?: return null
        val wanted = rule.gloss(words, i)
        return when {
            wanted == w.gloss -> null
            wanted == null -> Miss(rule.id, "$line: shows \"${w.gloss}\" here, where it should keep the stories' sense")
            else -> Miss(rule.id, "$line: should show \"$wanted\", not ${w.gloss?.let { "\"$it\"" } ?: "the stories' sense"}")
        }
    }
}
