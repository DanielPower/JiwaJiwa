package ca.danielpower.jstudy.core

/**
 * The kana said other than the chart's pattern suggests: は and へ as
 * particles, を and a small っ. Not し, ち and つ: their set's intro already
 * says "except し, said shi", and until then romaji is over them (#1317). The first chapter you read that uses
 * one, while that kana isn't clear for you yet, gets a one-line note where it first
 * occurs (#182), as a chapter's own notes are shown. Each is noted in one
 * chapter only, whichever you opened first ([KanaNotes.pick]). Not clear
 * rather than not practised, since a kana met in practice a day or two
 * before is still slow to read.
 */
enum class KanaNote(val id: String, val kana: List<String>, internal val topic: String? = null) {
    /** [topic] is the grammar lesson that says how the kana's said, so the note isn't needed straight after it (#1466). */
    WA("wa", listOf("は"), topic = "wa"),
    E("e", listOf("へ")),
    O("o", listOf("を"), topic = "wo"),
    SMALL_TSU("small-tsu", listOf("っ", "ッ")),
    ;

    /** The kana of this note's that [word] shows, word [i] of [words], or null; は and へ only as particles. */
    internal fun find(words: List<ReadingWord>, i: Int): String? {
        val word = words[i]
        return when (this) {
            WA, E -> word.particles.mapNotNull { word.surface.getOrNull(it)?.toString() }.firstOrNull { it in kana }
            else -> kana.firstOrNull { it in word.surface }
        }
    }

    /** The note's line, for [k], one of [kana], first seen in word [i] of [words]. */
    internal fun text(k: String, words: List<ReadingWord>, i: Int): String = when (this) {
        WA -> "は is ha; as a particle it's said wa."
        E -> "へ is he; as a particle it's said e."
        O -> "を is said o, like お. It's only used as a particle."
        SMALL_TSU -> {
            // A っ at a word's end doubles the next word's sound (行っ before た), so the example takes both.
            val word = words[i]
            val next = words.getOrNull(i + 1)?.takeIf { word.surface.endsWith(k) }
            val written = word.surface + next?.surface.orEmpty()
            "A small $k doubles the next sound: $written is ${Romaji.of(word.reading + next?.reading.orEmpty(), emptyList())}."
        }
    }

    /** What a chapter's own note says when it already explains this (the konbini's "A small っ doubles the next sound"). */
    internal val told: String? get() = if (this == SMALL_TSU) "small っ doubles" else null

    companion object {
        fun of(id: String): KanaNote? = entries.firstOrNull { it.id == id }
    }
}

/** A kana note to show after paragraph [p] of a chapter; no [text] when its own note or lesson already says it. */
data class KanaNoteAt(val note: KanaNote, val p: Int, val text: String?)

object KanaNotes {
    /**
     * The kana notes chapter [chapter] shows, in the order they come: each
     * note whose kana isn't clear for you yet ([learning], [KanaState.unclear]), at the first
     * paragraph of [paragraphs] that uses one, unless [shown] (each note's
     * id with the chapter it was shown in) gives another chapter. A note the
     * chapter's own [notes] already give is left to them, with no text, as is
     * one whose grammar lesson you read just before this chapter
     * ([grammarFirst], as [GrammarFirst] saves it). Save every note returned
     * as shown in [chapter], so later chapters don't repeat them.
     */
    fun pick(
        paragraphs: List<List<ReadingWord>>,
        learning: Set<String>,
        shown: Map<String, String>,
        chapter: String,
        notes: List<String> = emptyList(),
        grammarFirst: Map<String, String> = emptyMap(),
    ): List<KanaNoteAt> = KanaNote.entries.mapNotNull { note ->
        if (shown[note.id].let { it != null && it != chapter }) return@mapNotNull null
        for ((p, words) in paragraphs.withIndex()) {
            for (i in words.indices) {
                val k = note.find(words, i) ?: continue
                if (k !in learning) continue
                val told = note.told
                val said = note.topic?.let { grammarFirst[it] } == chapter || told != null && notes.any { told in it }
                return@mapNotNull KanaNoteAt(note, p, if (said) null else note.text(k, words, i))
            }
        }
        null
    }.sortedBy { it.p }

    /**
     * The notes chapters read before kana notes came in would have shown, for [pick]'s
     * `shown`, so they aren't shown again: [read] is each chapter's id, paragraphs and
     * own notes, in the order they were read. No more of [read] is taken once every
     * note that can show has, so its text needn't be parsed (#488).
     */
    fun shownBefore(read: Sequence<Triple<String, List<List<ReadingWord>>, List<String>>>, learning: Set<String>): Map<String, String> {
        // Only a note with a kana you're learning can show, and each shows once: later chapters add nothing after that.
        val possible = KanaNote.entries.filter { note -> note.kana.any { it in learning } }.map { it.id }
        var shown = emptyMap<String, String>()
        val chapters = read.iterator()
        while (!shown.keys.containsAll(possible) && chapters.hasNext()) {
            val (id, paragraphs, notes) = chapters.next()
            shown = shown + pick(paragraphs, learning, shown, id, notes).associate { it.note.id to id }
        }
        return shown
    }

    /** [shown] as saved: `id=chapter` pairs, comma-separated. */
    fun parse(saved: String?): Map<String, String> =
        saved.orEmpty().split(',').mapNotNull { pair -> pair.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    fun format(shown: Map<String, String>): String = shown.entries.joinToString(",") { "${it.key}=${it.value}" }
}
