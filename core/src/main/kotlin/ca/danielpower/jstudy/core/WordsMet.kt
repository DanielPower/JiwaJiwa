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
     * usual sense. A line's pin (#888) is kept only for another kanji spelling of the entry ([otherSpelling], #1583):
     * in the entry's own spelling it says what one line means, not the word.
     */
    val sense: Int? = null,
    /**
     * The one gloss of [sense] it showed ([ReadingWord.gloss]; a repair always names one), or null. It also finds
     * the sense again when a dictionary update has moved it, as [sense] is only its place then.
     */
    val gloss: String? = null,
) {
    /**
     * The sense of [senses] (each sense's glosses, in the dictionary's order) this meeting meant, found by its
     * [gloss]: a dictionary update can reorder the senses, so [sense] is only tried first. Null when no sense
     * has the gloss any more, or for a [pinned] entry met in its own spelling [display], or in kana, or with some
     * of its kanji in kana (not [otherSpelling]): the stories' card pin is for that spelling and wins there (もう
     * first met in もう一回 stays "already", Lesson Planner, #1035; できる, shown 出来る, first met in 友達、できた？
     * stays "can", #2010).
     */
    fun senseIn(senses: List<List<String>>, pinned: Boolean, display: String): Int? {
        if (pinned && !otherSpelling(spelling, display)) return null
        val gloss = gloss ?: return sense?.takeIf { it in senses.indices }
        fun has(i: Int) = Gloss.pinned(senses[i], gloss) != null
        return sense?.takeIf { it in senses.indices && has(it) } ?: senses.indices.firstOrNull(::has)
    }

    companion object {
        /**
         * The meeting a learner's word is asked and headed by: the one a chapter kept ([met]), else, with none kept (a
         * word your level filled in, or imported), how the stories first write it ([written]). Its card then asks 家,
         * not the dictionary's うち, and ご飯, not 御飯, as the reader fades that kanji's furigana as if the card had
         * tested it (#2021); its page and the Dictionary's rows head it the same way (Lesson Planner on PR 2030).
         */
        fun asked(met: MetWord?, written: String?): MetWord? = met ?: written?.let { MetWord(it) }

        /**
         * What heads a learner's word anywhere outside the reader (#1076): Home's Recent, the Dictionary's rows,
         * the word's page, a kanji page's own words, as the card does. Another kanji spelling of the entry they
         * met it in ([kanjiOnCard]: ご飯, not the dictionary's 御飯), else [Headword.shown], both from the spelling
         * met, or [written] (how the stories first write it) before a chapter has kept one ([asked]), else [display].
         */
        fun heading(met: MetWord?, written: String?, display: String, kana: String, metAsVerb: Boolean = false): String {
            val spelling = asked(met, written)?.spelling
            val kanji = spelling?.takeIf { kanjiOnCard(it, display, kana) != null }
                ?: return Headword.shown(spelling, display, metAsVerb)
            return if (metAsVerb) Headword.asVerb(kanji) else kanji
        }

        /**
         * The spelling a kanji page reads a learner's word by, as furigana segments (text, reading over it), so
         * the word is listed only under kanji they met it with (#1110): another kanji spelling of the entry met
         * ([kanjiOnCard]: 空く on 空's page, not 開's), none for a word met in kana (わかる is under no kanji),
         * else the dictionary's own segments, [dictionary], as for a word with no meeting kept (marked known,
         * imported or filled by reading level). A spelling [kana] doesn't fit keeps its kanji, with no readings.
         */
        fun kanjiSpelling(met: MetWord?, dictionary: List<Pair<String, String?>>?, display: String, kana: String): List<Pair<String, String?>>? {
            val spelling = met?.spelling ?: return dictionary
            if (spelling == display || spelling == display + "する") return dictionary
            if (Kanjis.inText(spelling).isEmpty()) return null
            return fit(spelling, kana)?.map { it.base to it.ruby } ?: listOf(spelling to null)
        }

        /**
         * Which of a word's meetings ([met], every spelling the learner met it in, the first first; #1141) a kanji
         * page for [literal] lists it by, and that spelling's segments ([kanjiSpelling]): the first met with
         * [literal] in it, so わかる met first and 分かる later is on 分's page as 分かる, and 空く and 開く (one
         * entry) are on 空's and 開's, each as met. Null when no spelling met has it (a word met only in kana is
         * on no kanji page). A word with no meeting kept goes by [dictionary], as before, with a null meeting.
         */
        fun onKanji(
            met: List<MetWord>,
            literal: String,
            dictionary: List<Pair<String, String?>>?,
            display: String,
            kana: String,
        ): Pair<MetWord?, List<Pair<String, String?>>>? {
            if (met.isEmpty()) return dictionary?.takeIf { s -> s.any { literal in it.first } }?.let { null to it }
            for (m in met) {
                val segments = kanjiSpelling(m, dictionary, display, kana) ?: continue
                if (segments.any { literal in it.first }) return m to segments
            }
            return null
        }

        /**
         * Each word's first use of each spelling in [paragraphs], by word id, in the order met: every spelling a
         * chapter meets, which kanji pages go by (#1141). The first of each is [firstIn]'s, with the same [own].
         */
        fun spellingsIn(paragraphs: List<List<ReadingWord>>, own: (Long) -> String? = { null }): Map<Long, List<MetWord>> {
            val out = LinkedHashMap<Long, MutableList<MetWord>>()
            for (p in paragraphs) for (w in p) {
                if (w.kind != WordKind.WORD || w.wordId == null) continue
                val list = out.getOrPut(w.wordId) { ArrayList(1) }
                if (list.any { it.spelling == w.lemma }) continue
                list.add(meeting(w, own))
            }
            return out
        }

        /** Each word's first use in [paragraphs], by word id: a chapter's meetings ([meeting]). */
        fun firstIn(paragraphs: List<List<ReadingWord>>, own: (Long) -> String? = { null }): Map<Long, MetWord> {
            val out = LinkedHashMap<Long, MetWord>()
            for (p in paragraphs) for (w in p) {
                if (w.kind != WordKind.WORD || w.wordId == null || w.wordId in out) continue
                out[w.wordId] = meeting(w, own)
            }
            return out
        }

        /**
         * Use [w] as a meeting: its spelling, and the sense a token repair gave it. A line's pin (#888) says what
         * one line means, so it's kept only where the line is written in another spelling of the entry than
         * its own ([otherSpelling]), [own] (the dictionary's display spelling, by word id; null when unknown): the card is then
         * headed with that spelling, and a card pin is for the entry's own (#1583: 速い shares 早い's entry, whose
         * cards ask "early; soon", and every 速い line pins "fast"). Looked up only for a line-pinned use.
         */
        fun meeting(w: ReadingWord, own: (Long) -> String?): MetWord {
            val keep = !w.linePin || w.wordId?.let { id -> own(id)?.let { otherSpelling(w.lemma, it) } } == true
            val sense = w.sense.takeIf { keep }
            return MetWord(w.lemma, sense, w.gloss.takeIf { sense != null })
        }

        /** Whether [spelling] is another spelling of an entry shown as [display] that has kanji (速い for 早い), not a kana one or a noun met as a verb. */
        fun otherKanji(spelling: String, display: String): Boolean =
            spelling != display && !Kana.isKana(spelling) && spelling != display + "する"

        /**
         * Whether [spelling] writes an entry shown as [display] with other kanji, which can mean another sense
         * (速い "fast", 早い "early"). One that only writes some of [display]'s kanji in kana (ご飯 for 御飯,
         * 子ども for 子供) is the entry's own spelling to a line's pin (#1629). JMdict can't tell the two apart:
         * ご飯 and 速い are both ordinary spellings there, with no tag.
         */
        fun otherSpelling(spelling: String, display: String): Boolean =
            otherKanji(spelling, display) && !someInKana(spelling, display)

        /** Whether [spelling] is [display] with each kanji either kept or written in kana. */
        private fun someInKana(spelling: String, display: String): Boolean {
            val pattern = display.map { c ->
                val own = Regex.escape(c.toString())
                if (Kana.isKana(c.toString())) own else "(?:$own|[ぁ-ゖァ-ヺー]+)"
            }
            return Regex(pattern.joinToString("")).matches(spelling)
        }

        /**
         * The kanji spelling a card heads a word with in place of the dictionary's [display], read [kana]:
         * [spelling], with its furigana, when it's another spelling with kanji (空く for 開く). Null for the
         * dictionary's own spelling, a kana one (the card heads those as the stories write them,
         * [Headword.onCard]), a noun met as a verb (緊張する, headed 緊張(する) by [Headword.shown]), or a
         * spelling [kana] doesn't fit, which keeps [display].
         */
        fun kanjiOnCard(spelling: String?, display: String, kana: String): List<Ruby>? {
            if (spelling == null || !otherKanji(spelling, display)) return null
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
