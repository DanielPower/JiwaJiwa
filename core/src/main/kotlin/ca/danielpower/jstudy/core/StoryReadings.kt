package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The reading the stories give a word whose dictionary entry heads it with
 * another of its readings (#652): JMdict has 描く as one entry, えがく first,
 * but the stories read it かく. The story tools write them to the app's
 * stories/readings.json, so cards, the end page and the word page read a
 * word as the learner met it, the way [StorySenses] does for its meaning.
 *
 * A word met with more than one reading keeps the first, in path order: the
 * one a learner on the main path reads first, which its first review drills.
 * Only a kanji spelling's reading counts: a word written in kana (あっち for
 * あちら) is a spelling, which [Headword] heads cards with already. Nor does a
 * one-kanji word's before another kanji, where a number takes the counter's
 * sound (九 く in 九時, 四 よ in 四時): the card shows the word on its own.
 * The numbers with two everyday readings always show the one said when
 * counting ([COUNTING]: 四 よん, 七 なな, 九 きゅう), whatever the stories read.
 */
object StoryReadings {
    /** A word's story [kana], with [furigana] for its kanji spelling ("描|か;く", as the dictionary stores it), null for a kana one. */
    data class Reading(val kana: String, val furigana: String?)

    /** What [of] needs to know of an entry: its kanji spelling (null for none), its own kana and all its kana spellings. */
    data class Entry(val kanji: String?, val kana: String, val readings: List<String>)

    /**
     * The reading of [word]'s dictionary form as the story reads it: its own
     * reading when it isn't conjugated, else the kanji the two share read as
     * the text reads them and the dictionary form's kana after (描いて, かいて:
     * かく). Null for a word with no kanji, or a form that doesn't share them.
     */
    fun dictionaryForm(word: ReadingWord): String? {
        if (word.lemma.none(Kanjis::isKanji)) return null
        if (word.surface == word.lemma) return Kana.toHiragana(word.reading)
        val stem = word.lemma.takeWhile { !Kana.isKana(it.toString()) }
        val tail = word.surface.removePrefix(stem)
        if (stem.isEmpty() || tail == word.surface || (tail.isNotEmpty() && !Kana.isKana(tail))) return null
        val reading = Kana.toHiragana(word.reading)
        val said = Kana.toHiragana(tail)
        if (!reading.endsWith(said)) return null
        return reading.dropLast(said.length) + Kana.toHiragana(word.lemma.drop(stem.length))
    }

    /**
     * The story reading of each word whose entry's own kana isn't the one it's
     * first met with, from [chapters] in path order: of each word, the first
     * use whose dictionary form reads as one of its entry's kana spellings
     * ([Entry.readings]). [entry] looks an entry up; [ruby] splits a kanji
     * spelling over a reading, as the reader does.
     */
    fun of(
        chapters: List<List<List<ReadingWord>>>,
        entry: (Long) -> Entry?,
        ruby: (String, String) -> List<Ruby>,
    ): Map<Long, Reading> {
        val first = LinkedHashMap<Long, String>()
        for (paragraphs in chapters) for (p in paragraphs) for ((i, w) in p.withIndex()) {
            val id = w.wordId ?: continue
            if (w.kind != WordKind.WORD || id in first) continue
            val counting = COUNTING[w.lemma]?.let { c -> entry(id)?.readings?.firstOrNull { Kana.toHiragana(it) == c } }
            if (counting != null) {
                first[id] = counting
                continue
            }
            if (w.surface.length == 1 && p.getOrNull(i + 1)?.surface?.firstOrNull()?.let(Kanjis::isKanji) == true) continue
            val read = dictionaryForm(w) ?: continue
            val e = entry(id) ?: continue
            val kana = e.readings.firstOrNull { Kana.toHiragana(it) == read } ?: continue
            first[id] = if (Kana.toHiragana(kana) == Kana.toHiragana(e.kana)) e.kana else kana
        }
        return buildMap {
            for ((id, kana) in first) {
                val e = entry(id) ?: continue
                if (kana == e.kana) continue
                val furigana = e.kanji?.let { k -> ruby(k, kana).joinToString(";") { r -> r.ruby?.let { "${r.base}|$it" } ?: r.base } }
                put(id, Reading(kana, furigana))
            }
        }
    }

    /** The reading a card for a bare number shows: the one said when counting (Lesson Planner, #652). */
    val COUNTING = mapOf("四" to "よん", "七" to "なな", "九" to "きゅう")

    /** A spelling's everyday [kana], and the formal one the word pane names beside it ([also]), if any. */
    data class Everyday(val kana: String, val also: String? = null)

    /**
     * Spellings the stories' tokenizer reads the formal or rarer way, read
     * the everyday way unless a chapter pins them otherwise (#781): the
     * reader's furigana, so the card, the end page and the word page too.
     * [Everyday.also] is a formal reading of the same word, which the pane
     * keeps as "also みょうごにち"; a reading that's another word (大勢
     * たいせい, 米 べい) has none.
     */
    val EVERYDAY = mapOf(
        "何時" to Everyday("なんじ"),
        "描く" to Everyday("かく"),
        "弦" to Everyday("げん"),
        "弾く" to Everyday("ひく"),
        "日本" to Everyday("にほん"),
        "明後日" to Everyday("あさって", "みょうごにち"),
        "一昨年" to Everyday("おととし", "いっさくねん"),
        "昨夜" to Everyday("ゆうべ", "さくや"),
        "鶏肉" to Everyday("とりにく", "けいにく"),
        "大勢" to Everyday("おおぜい"),
        "米" to Everyday("こめ"),
        // この間, "the other day", and その間, "meanwhile", which the tokenizer reads the written way (#1013).
        "この間" to Everyday("このあいだ", "このかん"),
        "その間" to Everyday("そのあいだ", "そのかん"),
        // The tokenizer reads 甘かっ(た) as うまかった, an old spelling of うまい; every other form あまい (#969).
        "甘い" to Everyday("あまい"),
    )

    fun write(readings: Map<Long, Reading>): String =
        if (readings.isEmpty()) "{}\n"
        else readings.entries.sortedBy { it.key }.joinToString(",\n", "{\n", "\n}\n") { (id, r) ->
            val fields = buildMap { put("kana", JsonPrimitive(r.kana)); r.furigana?.let { put("furigana", JsonPrimitive(it)) } }
            " ${JsonPrimitive(id.toString())}: ${JsonObject(fields)}"
        }

    fun parse(json: String): Map<Long, Reading> =
        Json.parseToJsonElement(json).jsonObject.entries.associate { (id, value) ->
            val o = value.jsonObject
            id.toLong() to Reading(o.getValue("kana").jsonPrimitive.content, o["furigana"]?.jsonPrimitive?.contentOrNull)
        }
}
