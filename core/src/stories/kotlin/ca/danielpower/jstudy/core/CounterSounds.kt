package ca.danielpower.jstudy.core

/**
 * How a number and the counter after it sound together (#1213), in one place: the number's sound before the counter
 * and the counter's after the number, where either changes. A counter on the h row takes p after a doubled number
 * (六本 ろっぽん) and b after 三, 千 and 何 (三本 さんぼん); 分 takes p after any ん (四分 よんぷん). One on the k row doubles
 * the number before it (一回 いっかい), and 階 takes g after 三 and 何 (三階 さんがい). 点, on the t row, doubles only
 * 一, 八 and 十 (十点 じゅってん, but 六点 ろくてん).
 *
 * The reader reads every number and counter a piece at a time by it (#1258): minutes (#1096), a counter after 何,
 * which the tokenizer reads plain (何本 なんぼん, #1211), and after any other number (十階 じゅっかい). A pair that's a
 * dictionary word of its own (六本) is read whole instead.
 */
internal object CounterSounds {
    /** Each number's own sound. */
    private val NUMBERS = mapOf(
        "一" to "いち", "二" to "に", "三" to "さん", "四" to "よん", "五" to "ご", "六" to "ろく", "七" to "なな",
        "八" to "はち", "九" to "きゅう", "十" to "じゅう", "百" to "ひゃく", "千" to "せん", "何" to "なん",
    )

    /** The numbers that double before a counter that changes, and how. */
    private val DOUBLED = mapOf("一" to "いっ", "六" to "ろっ", "八" to "はっ", "十" to "じゅっ", "百" to "ひゃっ")

    /**
     * A counter's sounds: plain, after a doubled number, after 三, 千 and 何 ([voiced] those it takes them after), and
     * after 四; [doubles] are the numbers that double before it.
     */
    private class Counter(
        val plain: String, val doubled: String, val voiced: String, val after: Set<String>, val afterFour: String = plain,
        val doubles: Set<String> = DOUBLED.keys,
    )

    private val H_ROW = setOf("三", "千", "何")

    private val COUNTERS = mapOf(
        "分" to Counter("ふん", "ぷん", "ぷん", H_ROW, afterFour = "ぷん"),
        "本" to Counter("ほん", "ぽん", "ぼん", H_ROW),
        "杯" to Counter("はい", "ぱい", "ばい", H_ROW),
        "匹" to Counter("ひき", "ぴき", "びき", H_ROW),
        "回" to Counter("かい", "かい", "かい", emptySet()),
        "階" to Counter("かい", "かい", "がい", setOf("三", "何")),
        "個" to Counter("こ", "こ", "こ", emptySet()),
        "曲" to Counter("きょく", "きょく", "きょく", emptySet()),
        "点" to Counter("てん", "てん", "てん", emptySet(), doubles = setOf("一", "八", "十")),
    )

    /** The counters it knows. */
    val counters: Set<String> get() = COUNTERS.keys

    /** Whether [number] or [counter] says something other than its own sound when they come together. */
    fun changes(number: String, counter: String): Boolean =
        of(number, counter) != null && of(number, counter) != (NUMBERS[number] to COUNTERS.getValue(counter).plain)

    /** [number]'s own sound, for a kanji numeral or 何. */
    fun sound(number: String): String? = NUMBERS[number]

    /** [number] (a kanji numeral, or 何) and [counter] as said together, number then counter, in hiragana; null for a pair it doesn't know. */
    fun of(number: String, counter: String): Pair<String, String>? {
        val c = COUNTERS[counter] ?: return null
        val said = NUMBERS[number] ?: return null
        return when {
            number in c.doubles -> DOUBLED.getValue(number) to c.doubled
            number in c.after -> said to c.voiced
            number == "四" -> said to c.afterFour
            else -> said to c.plain
        }
    }
}
