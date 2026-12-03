package ca.danielpower.jstudy.core

/** The usual Japanese line-breaking rules (kinsoku shori), shared by both writing directions. */
object Kinsoku {
    /** May hang past the end of a full vertical column (burasage). */
    internal val HANGING = setOf("、", "。", "，", "．")

    /**
     * Never start a line: closing brackets and punctuation (・ too, as in ダイチ・バンド) belong with the word before them,
     * small kana and ー with the sound they're part of. The ASCII ones are for a lesson's
     * English, where a full stop or comma can follow a Japanese word.
     */
    internal val CLOSING = setOf(
        "、", "。", "，", "．", "」", "』", "）", "】", "〕", "！", "？", "!", "?", "…", "‥", "・",
        "ぁ", "ぃ", "ぅ", "ぇ", "ぉ", "っ", "ゃ", "ゅ", "ょ", "ゎ",
        "ァ", "ィ", "ゥ", "ェ", "ォ", "ッ", "ャ", "ュ", "ョ", "ヮ", "ヵ", "ヶ", "ー",
        ".", ",", ")", ":", ";",
    )

    /** Never end a line. */
    internal val OPENING = setOf("「", "『", "（", "【", "〔", "(")

    /** Whether a line may break between [before] and [after]. */
    fun mayBreak(before: String, after: String): Boolean =
        after.take(1) !in CLOSING && before.takeLast(1) !in OPENING
}
