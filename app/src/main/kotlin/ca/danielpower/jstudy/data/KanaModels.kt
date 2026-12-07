package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.PreviewKana

/** A word showing a kana: as written, as read (the kana may be in a kanji's reading), and what it means. */
/**
 * A word with a kana in, for its row; a phrase from a story ([PreviewKana]) brings its own [sound], and [of]
 * says whose the meaning is when it isn't the shown word's own ("from 食べる,", "食券 is", [PreviewKana.meaningOf]);
 * a negative's comes after it, as [from] ("from わかる", [PreviewKana.meaningFrom]).
 */
data class KanaExample(val word: String, val reading: String, val meaning: String, val sound: String? = null, val note: String? = null, val of: String? = null, val from: String? = null)

/** A new `kana_notes` value [to], worked out from the value [from] (null when unset). */
data class KanaNotesSave(val from: String?, val to: String)
