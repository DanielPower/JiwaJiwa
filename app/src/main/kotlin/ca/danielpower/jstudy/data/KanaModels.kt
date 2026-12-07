package ca.danielpower.jstudy.data

/** A word showing a kana, for its row: as written, as read (the kana may be in a kanji's reading), and what it means. */
data class KanaExample(val word: String, val reading: String, val meaning: String)

/** A new `kana_notes` value [to], worked out from the value [from] (null when unset). */
data class KanaNotesSave(val from: String?, val to: String)
