package ca.danielpower.jstudy.core

/**
 * Grammar tags the text around them can't support (#1590): a pattern that looks like another on the surface,
 * such as the particle で after a noun read as ～て. Each rule looks only at the words as read and at what
 * the tokenizer makes of the word before, not at the patterns in Grammar.kt, so it catches a pattern that
 * matches where it shouldn't as well as one that fails to match. StoryCheck runs it over the foundation.
 */
internal object GrammarTags {
    /** A tag that doesn't fit, by its [rule] id, with what's wrong in a few words. */
    data class MisTag(val rule: String, val text: String)

    /** One grammar point used in a paragraph: [covered] is its part of the text, between [before] and [after]. */
    private class Use(val point: String, val covered: String, val before: String, val after: String, val first: ReadingWord, val prev: ReadingWord?)

    private val GOOD = listOf("いい", "良い", "よい", "よろし", "宜し")

    /** Ends of a verb's dictionary form, to tell a verb's て from an adjective's くて or だ's で. */
    private const val VERB_ENDS = "うくぐすつぬぶむる"

    fun find(paragraph: List<ReadingWord>): List<MisTag> {
        val text = paragraph.joinToString("") { it.surface }
        val starts = paragraph.runningFold(0) { at, w -> at + w.surface.length }
        val uses = paragraph.flatMap { it.grammar }.distinctBy { Triple(it.point.id, it.first, it.last) to it.from }.map { u ->
            val from = starts[u.first] + u.from
            val to = starts[u.last] + (u.to ?: paragraph[u.last].surface.length)
            Use(u.point.id, text.substring(from, to), text.substring(0, from), text.substring(to), paragraph[u.first], paragraph.getOrNull(u.first - 1))
        }
        return uses.mapNotNull(::misTag)
    }

    private fun misTag(u: Use): MisTag? {
        val line = "${u.before.takeLast(6)}【${u.covered}】${u.after.take(6)}"
        val verb = u.first.lemma.lastOrNull()?.let { it in VERB_ENDS } == true && u.first.lemma != u.first.surface
        return when {
            // ～て needs a verb or adjective before it; で standing alone after a noun links only before a pause or
            // いい (これでいい, this is fine), so 部屋でまた and 部屋では are the particle.
            u.point in setOf("te", "te-mo") && u.covered.startsWith("で") && u.first.surface.startsWith("で") && isNoun(u.prev) &&
                !u.after.startsWith("、") && !u.after.startsWith("ね") && !u.after.startsWith("。") && GOOD.none { u.after.startsWith(it) } ->
                MisTag("tag-de-as-te", "$line: で after a noun, before more of the sentence, is the particle (place or means), not ～て")
            // でいい after a noun or adverb is でもいい with its も dropped: これでいい, ゆっくりでいい, "… is fine".
            u.point == "te" && u.covered == "で" && u.first.surface == "で" && GOOD.any { u.after.startsWith(it) } && linksBeforeGood(u.prev) ->
                MisTag("tag-deii-as-te", "$line: でいい after a noun is ～てもいい's でもいい with its も dropped")
            // ので is ～ので, or the の of 安いの and で, never ～んだ: that needs だ or です after the の.
            u.point == "n-desu" && u.covered.startsWith("ので") && !u.covered.startsWith("のです") && !u.covered.startsWith("のでしょ") ->
                MisTag("tag-node-as-n-desu", "$line: ので isn't ～んだ; it's ～ので, or ～の (the one) and で")
            // ～ていい and ～なくていい after a verb are ～てもいい and ～なくてもいい with the も dropped.
            u.point == "te" && verb && GOOD.any { u.after.startsWith(it) } && !u.after.startsWith("よかっ") && !u.after.startsWith("良かっ") ->
                MisTag("tag-ii-as-te", "$line: ～ていい after a verb is ～てもいい (or ～なくてもいい) with its も dropped")
            // ～てます is ～ています with the い dropped.
            u.point == "te" && Regex("^[てで]ま[すしせ]").containsMatchIn(u.covered + u.after) ->
                MisTag("tag-temasu-as-te", "$line: ～てます is ～ています said casually, ～ている")
            // でもない is だ's で with も, "isn't … either", not the particle で.
            u.point == "de" && (u.after.startsWith("もない") || u.after.startsWith("もなかっ")) ->
                MisTag("tag-de-mo-nai", "$line: で before もない is だ's (isn't … either), not the particle")
            // でも inside a verb's て form (読んでも) is ～ても, "even if", not the particle でも.
            u.point == "demo" && u.first.surface != u.covered && verb ->
                MisTag("tag-demo-in-te", "$line: でも on a verb's て form is ～ても")
            // Opening a sentence, でも is "but", a word of its own, and では is "well then".
            (u.point == "demo" || u.point == "de") && (u.before.isEmpty() || u.before.last() in "「。！？…") ->
                MisTag("tag-opening", "$line: opening a sentence, ${u.covered} is a word of its own, not a particle after a noun")
            // ～のに follows a plain form or な, never a bare noun: 猫のに is 猫's one and に.
            u.point == "noni" && isNoun(u.prev) && !u.before.endsWith("な") ->
                MisTag("tag-noni-after-noun", "$line: のに after a bare noun is の and に, not ～のに")
            else -> null
        }
    }

    /** Whether でいい after [w] is "[w] is fine": after a noun, an adverb or 同じ, or the の of 安いの, not a な word. */
    private fun linksBeforeGood(w: ReadingWord?): Boolean {
        if (w == null) return false
        if (w.kind == WordKind.NAME) return true
        val last = Reader.tokenizer.tokenize(w.surface).lastOrNull() ?: return false
        return (last.partOfSpeechLevel1 == "名詞" && last.partOfSpeechLevel2 != "形容動詞語幹") || last.partOfSpeechLevel1 in setOf("副詞", "連体詞")
    }

    /** Whether [w] is a noun as the tokenizer reads it on its own: a plain noun, a name or a pronoun, not a な word or a suffix. */
    private fun isNoun(w: ReadingWord?): Boolean {
        if (w == null) return false
        if (w.kind == WordKind.NAME) return true
        if (w.kind != WordKind.WORD || w.conjugation.isNotEmpty()) return false
        val last = Reader.tokenizer.tokenize(w.surface).lastOrNull() ?: return false
        return last.partOfSpeechLevel1 == "名詞" && last.partOfSpeechLevel2 in setOf("一般", "固有名詞", "代名詞", "サ変接続")
    }
}
