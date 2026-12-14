package ca.danielpower.jstudy.core

/** One piece of a written word and the reading above it (null for kana). */
data class Ruby(val base: String, val ruby: String?)

enum class WordKind {
    /** A content word: counted as known or new, and tappable. */
    WORD,

    /** A content word that isn't vocabulary to learn: a name, or a number in digits. Tappable, never counted. */
    NAME,

    /** A particle, auxiliary or other grammar on its own. */
    GRAMMAR,
    PUNCTUATION,
}

/** The sound of a particle は or へ, for [ReadingWord.said]. */
private val PARTICLE_SOUNDS = mapOf('は' to 'わ', 'へ' to 'え')

/**
 * A word as it appears in a story: a dictionary word with any conjugation
 * attached, so 食べさせられた is one word whose dictionary form is 食べる.
 */
data class ReadingWord(
    val surface: String,
    /** The dictionary form, e.g. 食べる for 食べさせられた. */
    val lemma: String,
    /** The reading of [surface] in hiragana. */
    val reading: String,
    val kind: WordKind,
    val wordId: Long?,
    /** What the conjugation does, e.g. ["causative", "passive", "past"]. Empty when not conjugated. */
    val conjugation: List<String>,
    val ruby: List<Ruby>,
    /** Grammar points this word is part of, in the order they appear. */
    val grammar: List<GrammarUse> = emptyList(),
    /** Where in [surface] a は or へ is the particle, said "wa" or "e": 0 in は, 4 in こんばんは, 0 in はいけない. */
    val particles: List<Int> = emptyList(),
    /**
     * The sense this use means (an index into the word's senses, from 0), where a token repair says it
     * isn't the one the stories pin: もう in もう一回 is "more", though the stories pin "already" (#835).
     * Null for the word's usual sense.
     */
    val sense: Int? = null,
    /**
     * The one gloss of [sense] this use shows, as the repair names it (#861): できる in 友達ができた is
     * "to make (a friend)", not its sense's "to come into existence; to form". Screens take it as they
     * take a chapter's gloss pin ([StoryGloss.pin]). Null with [sense].
     */
    val gloss: String? = null,
    /**
     * Whether [sense] comes from a pin on this one line (#888), not a token repair: it says what one line
     * means, so a card takes it from a first meeting only in another kanji spelling of the entry
     * ([MetWord.meeting], #1035, #1583).
     */
    val linePin: Boolean = false,
    /**
     * The dictionary entry this use is read as, where it's learned as another ([LearnedAs], #1362): 一緒に read
     * whole, its own meanings in the pane, while [wordId] is 一緒, the word it counts as and the card it makes.
     * Null for a word read as its own entry.
     */
    val entry: Long? = null,
    /**
     * English of a line's own for this form as written, which no sense has (#2118): 走ってきた, "came running". Only
     * the word pane shows it, as the meaning here; the end page and cards keep [sense]'s own English.
     */
    val own: String? = null,
) {
    val conjugated get() = conjugation.isNotEmpty()

    /** A word to learn: counted as known or new, and made a card ([StoryPath.words]). Not a name, grammar or [NotReviewed] word. */
    val counts get() = kind == WordKind.WORD && !NotReviewed.has(wordId)

    /** A verb or adjective stem on its own, waiting for what follows it: 見 in 見に行く, 暑く in 暑くなる. */
    val stem get() = conjugation.singleOrNull() in setOf("stem (continuing)", "stem", "adverb (-ly)")

    /** [conjugation] as the pane shows it, each label in the lessons' words ([shownLabel]). */
    val shownConjugation get() = conjugation.map(::shownLabel)

    /**
     * How the word is said: its kana, the reading of its kanji, and a particle は or へ as わ or え,
     * so a voice reads it right, whether or not its furigana shows.
     */
    fun said(): String = buildString {
        var at = 0
        for (part in ruby) {
            if (part.ruby != null) append(part.ruby)
            else part.base.forEachIndexed { k, c -> append(if (at + k in particles) PARTICLE_SOUNDS[c] ?: c else c) }
            at += part.base.length
        }
    }.ifEmpty { surface }

    /**
     * The characters of this word, word [i] of its paragraph, that are part
     * of any of [points]: たら in 勝ったら for ～たら. Null when there are none.
     */
    fun grammarChars(i: Int, points: Set<String>): IntRange? {
        var start = surface.length
        var end = 0
        for (use in grammar) {
            if (use.point.id !in points || i !in use.first..use.last) continue
            start = minOf(start, if (i == use.first) use.from else 0)
            end = maxOf(end, if (i == use.last) use.to ?: surface.length else surface.length)
        }
        return if (start < end) start until end else null
    }

    /** Identifies the word for counting: its dictionary entry, or its dictionary form if it has none. */
    val key: String get() = wordId?.toString() ?: lemma
}

/**
 * A conjugation label as the learner sees it, in the lessons' words (#1981): a verb's continuing form is "form before
 * ます" (起き in 朝起き、), an adjective's stem "without its い" (高 in 高そう) and a te-form "て form"; the other labels
 * are shown as they are. The names stay as they were inside, where [ReadingWord.stem] and the grammar points match on them.
 */
fun shownLabel(label: String): String = when (label) {
    "stem (continuing)" -> "form before ます"
    "stem" -> "without its い"
    "te-form" -> "て form"
    else -> label
}

/** A story's paragraphs as written: blank lines and single line breaks both start a new one. */
fun paragraphs(text: String): List<String> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * A paragraph, and who says it when it's a line of dialogue. A story marks
 * the speaker with their name and a bar: ユキ|「でしょ？」. The name isn't
 * part of the text, so it's never read as a word. A name and ">" instead
 * (ケンタ>「行こう」とケンタが言った。) makes it narration with a quote in it
 * ([inNarration]): never labelled, its 「」 said in the speaker's voice.
 */
data class Speech(val speaker: String?, val text: String, val inNarration: Boolean = false) {
    /** As a script prints it, the name straight before the quote: ユキ「でしょ？」. Narration is as written. */
    override fun toString() = if (inNarration) text else (speaker ?: "") + text

    companion object {
        fun of(paragraph: String): Speech {
            val mark = paragraph.indexOfFirst { it == '|' || it == '>' }
            if (mark <= 0) return Speech(null, paragraph)
            return Speech(paragraph.substring(0, mark).trim(), paragraph.substring(mark + 1).trim(), inNarration = paragraph[mark] == '>')
        }

        /**
         * Which paragraphs are text messages (#2104, #2117): a named line whose own text opens with 『
         * (ユキ|『着いた？』). An unnamed 『』 is a sign or written words, a named 「」 line is speech (a phone
         * call too), and a 『』 quoted inside speech (ユキ|「…『夏の雪』です。」) leaves it speech. A text whose 』
         * comes in a later paragraph takes the unnamed paragraphs up to it along, as one message. [texts] are
         * the paragraphs without their names ([Speech.text]).
         */
        fun messages(text: String): List<Boolean> = paragraphs(text).map(::of).let { lines -> messages(lines.map { it.speaker }, lines.map { it.text }) }

        /** [messages] from each paragraph's speaker and its words, as the story tools read them. */
        fun messagesIn(speakers: List<String?>, paragraphs: List<List<ReadingWord>>): List<Boolean> =
            messages(speakers, paragraphs.map { words -> words.joinToString("") { it.surface } })

        /** [messages] from each paragraph's speaker and its text without the name. */
        fun messages(speakers: List<String?>, texts: List<String>): List<Boolean> {
            val out = MutableList(texts.size) { false }
            // How many 『 the message has left open, past the paragraph before.
            var open = 0
            for (p in texts.indices) {
                val text = texts[p].trimStart()
                val starts = speakers.getOrNull(p) != null && text.startsWith('『')
                if (!starts && (open == 0 || speakers.getOrNull(p) != null)) {
                    open = 0
                    continue
                }
                out[p] = true
                open = ((if (starts) 0 else open) + text.count { it == '『' } - text.count { it == '』' }).coerceAtLeast(0)
            }
            return out
        }

        /** A story's opening paragraph, for a preview, with its speaker as a script prints it. */
        fun firstLine(text: String): String = paragraphs(text).firstOrNull()?.let { of(it).toString() }.orEmpty()

        /** Each paragraph's speaker, or null for narration: who a name can be drawn over it for. */
        fun speakers(text: String): List<String?> = paragraphs(text).map { p -> of(p).takeUnless { it.inNarration }?.speaker }

        /** Who says the 「」 in each narration paragraph marked for them ([inNarration]), else null. */
        fun quoted(text: String): List<String?> = paragraphs(text).map { p -> of(p).takeIf { it.inNarration }?.speaker }

        /** Everyone with something to say in each paragraph, a line of their own or a quote in narration. */
        fun voices(text: String): List<String?> = paragraphs(text).map { of(it).speaker }

        /** Each speaker in [text] once, in the order they first speak: what [labelsId]'s runs are, in order. */
        fun names(text: String): List<String> = speakers(text).filterNotNull().distinct()

        /** The id the story tools give page [pageId]'s speakers, read, beside it (arrival/narita/speakers). */
        fun labelsId(pageId: String) = "$pageId/speakers"

        /**
         * Each paragraph's speaker as words, null for narration, from [runs]:
         * [names] read by the story tools as the text is, so a label shows
         * furigana or romaji as the story's words do (男の人 is three words
         * with a reading each, #735). A name with no run is one plain name.
         */
        fun labels(text: String, runs: List<List<ReadingWord>>): List<List<ReadingWord>?> {
            val read = names(text).zip(runs).toMap()
            return speakers(text).map { name -> name?.let { read[it]?.takeIf { w -> w.isNotEmpty() } ?: plainLabel(it) } }
        }

        /** [name] as one word with no reading of its own, for a speaker the story tools didn't read. */
        fun plainLabel(name: String): List<ReadingWord> =
            listOf(ReadingWord(name, name, Kana.toHiragana(name), WordKind.NAME, null, emptyList(), listOf(Ruby(name, null))))

        /**
         * The most of a line, or of a vertical column, a speaker's name takes
         * beside its quote, with the gap after it: モモのばあちゃん left her
         * words half the page (#1184).
         */
        const val MAX_NAME = 0.375f

        /**
         * A text message's phone mark after its sender's name in horizontal text, with the gap before it, in ems of
         * the name (#2117): the name column is that much wider, as the mark goes beside the name.
         */
        const val MESSAGE_MARK = 0.8f

        /** The same mark under the name at the top of a vertical column, in cells: the quote starts that much lower. */
        const val MESSAGE_MARK_DOWN = 0.9f

        /**
         * The longest a speaker's name, with [gap] after it, may be beside its
         * quote in a line or column [room] long. Every layout decides with
         * this (#1184).
         */
        fun longestName(room: Float, gap: Float = 0f): Float = room * MAX_NAME - gap

        /** Whether a name [name] long goes above its quote, in a line or column [room] long; see [longestName]. */
        fun nameAbove(name: Float, room: Float, gap: Float = 0f): Boolean = name > longestName(room, gap)

        /**
         * For each paragraph, the widest speaker name in its run of dialogue:
         * the paragraphs around it with speakers, unbroken by narration. A
         * run's quotes all start in line, and a long name only widens its own
         * run. Null for narration. A name wider than [max] ([longestName])
         * widens nothing: its paragraph gets its own width, so a page knows
         * to set it apart, and the others line up without it (#1184).
         */
        fun columns(speakers: List<String?>, max: Float = Float.MAX_VALUE, width: (String) -> Float): List<Float?> =
            columnsOf(speakers.map { it?.let(width) }, max)

        /**
         * [columns] with each text message's name ([messages]) wider by [mark], its phone mark and the gap before it
         * ([MESSAGE_MARK] of the name's size across, [MESSAGE_MARK_DOWN] cells down), as the reader draws it (#2117).
         */
        fun columns(speakers: List<String?>, messages: List<Boolean>, mark: Float, max: Float = Float.MAX_VALUE, width: (String) -> Float): List<Float?> =
            columnsOf(speakers.mapIndexed { p, name -> name?.let { width(it) + if (messages.getOrElse(p) { false }) mark else 0f } }, max)

        /**
         * [columns] from each paragraph's own name width, null for narration: a text message's name is wider by
         * its phone mark than the same speaker's spoken line's (#2117).
         */
        fun columnsOf(names: List<Float?>, max: Float = Float.MAX_VALUE): List<Float?> {
            val out = MutableList<Float?>(names.size) { null }
            var start = 0
            while (start < names.size) {
                if (names[start] == null) {
                    start++
                    continue
                }
                var end = start
                while (end < names.size && names[end] != null) end++
                val widths = (start until end).map { names[it]!! }
                val widest = widths.filter { it <= max }.maxOrNull()
                for (i in start until end) out[i] = widths[i - start].let { if (it > max) it else widest }
                start = end
            }
            return out
        }
    }
}

/**
 * How a story's speaker names are drawn (story.json's or a chapter's `speakerLabels`), so later stories read as
 * prose. The names stay in the text either way, for voices and the story check.
 */
enum class SpeakerLabels(val id: String) {
    SHOWN("shown"),
    /** On a speaker's first line of each scene. */
    FIRST("first"),
    HIDDEN("hidden");

    /**
     * [speakers] ([Speech.speakers]) as drawn: null where the name is left out. A text message ([messages]) always
     * keeps its name. A new scene starts at each of [sceneStarts], where a chapter marks one.
     */
    fun shown(speakers: List<String?>, messages: List<Boolean>, sceneStarts: Set<Int> = emptySet()): List<String?> {
        if (this == SHOWN) return speakers
        val seen = HashSet<String>()
        return speakers.mapIndexed { p, name ->
            if (p in sceneStarts) seen.clear()
            val first = name != null && seen.add(name)
            name?.takeIf { messages.getOrElse(p) { false } || (this == FIRST && first) }
        }
    }

    companion object {
        fun parse(id: String) = entries.firstOrNull { it.id == id }
    }
}

/**
 * One Kuromoji token with its IPADIC features named. [Reader] repairs the
 * odd token the tokenizer gets wrong, so a morpheme can also be made up.
 */
internal class Morpheme(
    val surface: String,
    val pos: String,
    val pos2: String,
    val pos3: String,
    val form: String,
    val type: String,
    val base: String,
    reading: String?,
    val unknown: Boolean = false,
    /** How it's said, in katakana, where that's more than its reading: は the particle is ワ, こんばんは コンバンワ. */
    val pronunciation: String? = null,
    /** A gloss of the sense this use means, where a repair says it isn't the word's usual one: "more" for もう in もう一回. */
    val sense: String? = null,
    /**
     * The gloss of that sense this use shows, where it isn't [sense] itself, which names the sense and
     * is shown otherwise (#861). Like a chapter's gloss pin, one of the sense's glosses, with its notes or without.
     */
    val gloss: String? = null,
) {
    private val reading: String? = reading?.let(Kana::toHiragana)

    /** The reading in hiragana, or the surface if the tokenizer has none. */
    val readingOrSurface: String get() = reading ?: Kana.toHiragana(surface)

    val isInflectingHead get() = (pos == "動詞" || pos == "形容詞") && pos2 == "自立"
    val isSuruNoun get() = pos == "名詞" && pos2 == "サ変接続"
    val isSuru get() = pos == "動詞" && base == "する"
    val isNumber get() = pos == "名詞" && pos2 == "数"
    /** A counter after a number: 時, 円, 人, つ. */
    val isCounter get() = pos == "名詞" && pos2 == "接尾" && pos3 == "助数詞"
    /** ごろ (or 頃) after a time: 七時ごろ, "around seven". */
    val isAround get() = pos == "名詞" && pos2 == "接尾" && (base == "ごろ" || base == "頃") && readingOrSurface == "ごろ"
    /** ～中 after a noun: 練習中 (ちゅう), "during practice", or 一日中 (じゅう), "all day". */
    val isDuring get() = pos == "名詞" && pos2 == "接尾" && base == "中" && (readingOrSurface == "ちゅう" || readingOrSurface == "じゅう")

    fun copy(
        surface: String = this.surface,
        pos: String = this.pos,
        pos2: String = this.pos2,
        pos3: String = this.pos3,
        form: String = this.form,
        type: String = this.type,
        base: String = this.base,
        reading: String? = this.reading,
        sense: String? = this.sense,
        gloss: String? = this.gloss,
    ) = Morpheme(surface, pos, pos2, pos3, form, type, base, reading, unknown, pronunciation.takeIf { surface == this.surface }, sense, gloss)

    override fun toString() = "$surface($pos,$pos2,$pos3,$form,$type,$base,$readingOrSurface)"
}

/**
 * How a word was written in a story, beside its dictionary spelling: ついに
 * in the text is 遂に in the dictionary, あっち is あちら. A beginner looks
 * for what they read, so that's the [title], and the dictionary's spelling
 * is [alsoWritten] when it's a different one with kanji. A kana one is left
 * out: あちら is a politer word than あっち, not another way to write it.
 */
data class Headword(val title: String, val alsoWritten: String?) {
    companion object {
        /** [written] is how the story wrote the word (its dictionary form), [display] the dictionary's spelling. */
        fun of(written: String?, display: String): Headword {
            val title = (written?.takeIf { it.isNotBlank() && it != "*" } ?: display)
                .let { if (suruOf(it, display)) asVerb(display) else it }
            // Only a kanji spelling is the same word written another way; あちら beside あっち is a different, politer word.
            // Nor is 緊張 beside 緊張(する): it's the same spelling, with the する.
            return Headword(title, display.takeIf { it != title && !Kana.isKana(it) && !suruOf(title, it) })
        }

        /**
         * A noun the dictionary lists with する, as a heading where the learner met it as a verb (#808):
         * 運転(する), so its gloss, the noun's "driving", reads as the verb too. The dictionary has
         * no "to drive" to show, and the (する) teaches the pattern: a noun with する is a verb.
         */
        fun asVerb(display: String): String = display + SURU

        private const val SURU = "(する)"

        /**
         * Home's Recent chip for a word headed [title] ([shown]) as a word the reader could draw (#1290): its
         * kanji set over [furigana] (the dictionary's, or those of the spelling met, a run of kanji as one piece) when [title] is
         * [display] and has them, else bare, as a card heads a word met in kana. The (する) of a noun met as
         * a verb is kana of its own. [Furigana.shows] and [romajiPieces] then give the chip its readings as
         * they give a story word's, and a card's face its own.
         */
        fun chip(title: String, display: String, furigana: List<Ruby>?, wordId: Long): ReadingWord {
            val verb = title.endsWith(SURU)
            val spelling = title.removeSuffix(SURU)
            val segments = if (spelling == display && furigana != null) furigana else listOf(Ruby(spelling, null))
            // Kanji side by side are read as one run (がっこう over 学校, not がっ and こう apart): a chip's text is too
            // small for a reading wider than its kanji to sit over one of them without gaps.
            val ruby = segments.fold(emptyList<Ruby>()) { out, s ->
                val last = out.lastOrNull()
                if (last?.ruby != null && s.ruby != null) out.dropLast(1) + Ruby(last.base + s.base, last.ruby + s.ruby) else out + s
            } + if (verb) listOf(Ruby(SURU, null)) else emptyList()
            // A word all in kana, written out whole, has its particles like a card's face (こんにちは).
            val particles = if (ruby.all { it.ruby == null }) Romaji.particlesIn(spelling) else emptyList()
            return ReadingWord(title, title, title, WordKind.WORD, wordId, emptyList(), ruby, particles = particles)
        }

        /**
         * The reading of [title], how the story wrote a word whose dictionary spelling is [display], read
         * [kana]: a する verb the dictionary has as its noun (緊張(する), 緊張) is read with the する too
         * (きんちょうする). A kana title is its own reading.
         */
        fun reading(title: String, display: String, kana: String): String = when {
            Kana.isKana(title) -> title
            suruOf(title, display) -> kana + "する"
            else -> kana
        }

        /**
         * Whether [title] is [display] with する after it: 緊張する written for the dictionary's 緊張, or
         * headed 緊張(する). Only する: another tail (話す for 話) is a different word, not the noun's verb.
         */
        private fun suruOf(title: String, display: String): Boolean =
            display.isNotEmpty() && (title == display + "する" || title == asVerb(display))

        /**
         * A tapped word's card heading. A conjugated word is headed as the page
         * shows it, read as it's said there (来た, きた), with its dictionary
         * form (来る, くる) on the line under it: once furigana fades, the card
         * is where a learner checks how to read what's in front of them, and
         * 来る's く would have them read 来た "kuta". [display] and [kana] are
         * the dictionary entry's spelling and reading, null without one.
         */
        fun card(word: ReadingWord, display: String?, kana: String?): WordHead {
            val head = display?.let { of(word.lemma, it) }
            val base = head?.title ?: word.lemma
            // A spelling in kana is its own reading: あっち, not the dictionary's あちら.
            val baseKana = if (Kana.isKana(base)) base else kana?.let { reading(base, display ?: base, it) }
            val also = head?.alsoWritten?.takeIf { it != baseKana }
            if (!word.conjugated || word.surface == base) {
                // Read as the text reads it (九 く in 九時, 何 なん in 何だ), and the dictionary's reading beside it, as also きゅう.
                val read = word.reading.takeIf { word.surface == base && !Kana.isKana(base) && Kana.isKana(it) }
                // Read the everyday way (明後日 あさって), the formal reading beside it, as also みょうごにち.
                val other = baseKana?.takeIf { read != null && Kana.toHiragana(it) != read }
                    ?: StoryReadings.EVERYDAY[base]?.takeIf { read != null && it.kana == read }?.also
                return WordHead(base, if (other != null) read!! else baseKana ?: word.reading, also, null, null, other)
            }
            return WordHead(word.surface, word.reading, also, base, baseKana?.takeIf { it != base })
        }

        /**
         * How the stories first write each word, by its dictionary entry, from each chapter's [needs] in
         * the [catalog]'s order. The kana prologue is left out: it writes 高い as たかい because its reader
         * knows only kana, its words never become cards, and the stories bring them back in their usual spelling.
         */
        fun storySpellings(catalog: StoryCatalog, needs: Map<String, StepNeeds>): Map<Long, String> {
            val out = mutableMapOf<Long, String>()
            for ((series, chapter) in catalog.chapters) {
                if (series.prologue) continue
                for (w in needs[chapter.story.id]?.words.orEmpty()) if (w.wordId != null) out.putIfAbsent(w.wordId, w.lemma)
            }
            return out
        }

        /**
         * The spelling a review card heads a word with in place of the dictionary's [display]: the stories'
         * when they write it in kana only (ついに, not 遂に), else null. A different kanji spelling keeps
         * [display], since the card's furigana is for that one.
         */
        fun onCard(written: String?, display: String): String? =
            of(written, display).title.takeIf { it != display && Kana.isKana(it) }

        /**
         * What a word is headed with outside the reader (cards, Home's Recent, a locked chapter's words): [onCard],
         * else [display], with (する) after it once the learner has met it as a verb in a chapter they've read
         * ([metAsVerb], [SuruVerbs]; #808).
         */
        fun shown(written: String?, display: String, metAsVerb: Boolean = false): String =
            (onCard(written, display) ?: display).let { if (metAsVerb) asVerb(it) else it }

        /**
         * How [paragraphs] first write each word, by its dictionary entry; a noun they also use as a verb
         * with する (運転, then 運転する) as the verb, so the end page heads it 運転(する) (#808).
         */
        fun spellings(paragraphs: List<List<ReadingWord>>): Map<Long, String> {
            val out = mutableMapOf<Long, String>()
            for (p in paragraphs) for (w in p) {
                if (w.kind != WordKind.WORD || w.wordId == null) continue
                val first = out.putIfAbsent(w.wordId, w.lemma)
                if (first != null && w.lemma == first + "する") out[w.wordId] = w.lemma
            }
            return out
        }
    }
}

/**
 * What heads a word's card: its [title] and [reading], and for a conjugated
 * word the [dictionary] form it comes from and that form's reading
 * ([dictionaryReading], null when the form is kana). [alsoWritten] belongs
 * to the dictionary form.
 */
data class WordHead(
    val title: String,
    val reading: String,
    val alsoWritten: String?,
    val dictionary: String?,
    val dictionaryReading: String?,
    /** The dictionary's reading when the text reads the word another way (きゅう for 九 read く), or a formal reading of a word read the everyday way (みょうごにち for 明後日, [StoryReadings.EVERYDAY]). */
    val alsoRead: String? = null,
)
