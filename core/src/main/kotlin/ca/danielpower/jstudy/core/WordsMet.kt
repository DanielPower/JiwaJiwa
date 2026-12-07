package ca.danielpower.jstudy.core

/**
 * How the learner first met a word in a story (#1035), which its card shows: one JMdict entry can be
 * spelled several ways with different meanings (開く "to open", 空く "to be vacant"; 会う "to meet",
 * 遭う "to have an accident"), and the card is one per entry. Kept the first time a chapter they finish
 * uses the word, and never changed by a later one: a card made before it existed shows as it did
 * until then.
 */
data class MetWord(
    /** The word's dictionary form as the chapter wrote it: 空く for 空いた. */
    val spelling: String,
    /**
     * The sense that use meant, from 0, where a token repair set one ([ReadingWord.sense]); null for the word's
     * usual sense. A line's pin (#888) isn't kept: it says what one line means, not the word.
     */
    val sense: Int? = null,
    /**
     * The one gloss of [sense] it showed ([ReadingWord.gloss]; a repair always names one), or null. It also finds
     * the sense again when a dictionary update has moved it, as [sense] is only its place then.
     */
    val gloss: String? = null,
) {
    companion object {
        /** Each word's first use in [paragraphs], by word id: a chapter's meetings. */
        fun firstIn(paragraphs: List<List<ReadingWord>>): Map<Long, MetWord> {
            val out = LinkedHashMap<Long, MetWord>()
            for (p in paragraphs) for (w in p) {
                if (w.kind != WordKind.WORD || w.wordId == null || w.wordId in out) continue
                val sense = w.sense.takeUnless { w.linePin }
                out[w.wordId] = MetWord(w.lemma, sense, w.gloss.takeIf { sense != null })
            }
            return out
        }

        /**
         * The kanji spelling a card heads a word with in place of the dictionary's [display], read [kana]:
         * [spelling], with its furigana, when it's another spelling with kanji (空く for 開く). Null for the
         * dictionary's own spelling, a kana one (the card heads those as the stories write them,
         * [Headword.onCard]), a noun met as a verb (緊張する, headed 緊張(する) by [Headword.shown]), or a
         * spelling [kana] doesn't fit, which keeps [display].
         */
        fun kanjiOnCard(spelling: String?, display: String, kana: String): List<Ruby>? {
            if (spelling == null || spelling == display || Kana.isKana(spelling) || spelling == display + "する") return null
            return fit(spelling, kana)
        }

        /**
         * [spelling]'s furigana for reading [kana]: each run of kanji over the kana it stands for, the
         * spelling's own kana matched as they are (空く, あく: 空 over あ, then く). Null when the
         * reading doesn't fit the spelling. Where a run could take more than one share of the reading,
         * the earlier runs take as little as they can.
         */
        fun fit(spelling: String, kana: String): List<Ruby>? {
            val runs = buildList<Pair<String, Boolean>> {
                for (c in spelling) {
                    val isKana = Kana.isKana(c.toString())
                    if (isNotEmpty() && last().second == isKana) set(size - 1, last().first + c to isKana) else add(c.toString() to isKana)
                }
            }
            if (runs.none { !it.second }) return null
            val pattern = runs.joinToString("", "^", "$") { (text, isKana) ->
                if (isKana) Regex.escape(Kana.toHiragana(text)) else "(.+?)"
            }
            val match = Regex(pattern).find(Kana.toHiragana(kana)) ?: return null
            var group = 1
            return runs.map { (text, isKana) -> if (isKana) Ruby(text, null) else Ruby(text, match.groupValues[group++]) }
        }
    }
}
