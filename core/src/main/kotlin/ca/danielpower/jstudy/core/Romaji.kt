package ca.danielpower.jstudy.core

/**
 * Romaji for kana you can't read yet, the way the reader shows it: a sound
 * over each kana, so it can drop away one kana at a time as they're learned.
 */
object Romaji {
    /**
     * [text] in kana units, each with its sound, or null for anything that
     * isn't kana. A small っ takes the next sound's first consonant (きって is
     * ki t te, あっち a c chi), ー the vowel before it (コーヒー is ko o hi i).
     * A は or へ at one of [particles] (places in [text]) is the particle, said "wa" or "e".
     * [next] is the text straight after, in the same word or the next, so a
     * small っ at the end still doubles what follows (なっ before た is na t).
     */
    fun split(text: String, particles: Collection<Int> = particlesIn(text), next: String? = null): List<Pair<String, String?>> {
        val segments = KanaCourse.segments(text)
        val sounds = segments.map { KanaCourse.unit(it)?.takeIf { u -> !u.mark }?.romaji }.toMutableList()
        var at = 0
        for (i in segments.indices) {
            if (at in particles) {
                when (segments[i]) {
                    "は" -> sounds[i] = "wa"
                    "へ" -> sounds[i] = "e"
                }
            }
            at += segments[i].length
        }
        for (i in segments.indices) {
            when (segments[i]) {
                "っ", "ッ" -> sounds[i] = doubling(if (i < segments.lastIndex) sounds[i + 1] else next?.let(::firstSound))
                "ー" -> sounds[i] = sounds.getOrNull(i - 1)?.lastOrNull { it in VOWELS }?.toString() ?: "-"
            }
        }
        return segments.zip(sounds)
    }

    /**
     * [text] as one word of romaji, with anything that isn't kana left as it
     * is: にほん is nihon. ん before a vowel or y takes an apostrophe, so
     * こんや is kon'ya, not ko-nya, but only within a word: a ん at the end
     * never takes one (食券を is shokken o). [particles] and [next] are as for
     * [split]; [sameWord] says [next] is the rest of this word (金 before 曜 is kin').
     */
    fun of(text: String, particles: Collection<Int> = particlesIn(text), next: String? = null, sameWord: Boolean = false): String {
        val pieces = split(text, particles, next)
        val out = StringBuilder()
        pieces.forEachIndexed { i, (piece, sound) ->
            out.append(sound ?: piece)
            if (piece == "ん" || piece == "ン") {
                val after = if (i < pieces.lastIndex) pieces[i + 1].second else next?.takeIf { sameWord }?.let(::firstSound)
                if (after != null && (after.first() in VOWELS || after.first() == 'y')) out.append('\'')
            }
        }
        return out.toString()
    }

    /**
     * [text]'s sounds as a learner says them, a small っ joined to the sound it
     * doubles: あっち is a, cchi, as it is over the text ([romajiPieces]). A っ
     * at the very end keeps its own mark.
     */
    fun sounds(text: String): List<String> {
        val out = ArrayList<String>()
        var tsu = false
        for ((piece, sound) in split(text)) {
            if (sound == null) continue
            if (tsu) out[out.lastIndex] += sound else out += sound
            tsu = isSmallTsu(piece)
        }
        return out
    }

    /**
     * The word pane's romaji for a word read [reading], a sound at a time
     * (tsu · i · ni), while a kana in it is in [unclear]. A changed form leads
     * with the dictionary form it comes from, read [from]: ku · ru → ki · ta,
     * so the ki over 来た meets the ku of 来る.
     */
    fun pane(reading: String, unclear: Set<String>, from: String? = null): String? {
        val forms = listOfNotNull(from?.takeIf { Kana.toHiragana(it) != Kana.toHiragana(reading) }, reading)
        if (forms.none { KanaCourse.anyIn(it, unclear) }) return null
        return forms.joinToString(" → ") { sounds(it).joinToString(" · ") }
    }

    /**
     * The whole of [reading] in romaji ("kirei"), while a kana in it is in [unclear], else null: a
     * review card's answer and a chapter's end page.
     */
    fun whole(reading: String, unclear: Set<String>): String? = of(reading).takeIf { KanaCourse.anyIn(reading, unclear) }

    internal fun isSmallTsu(piece: String) = piece == "っ" || piece == "ッ"

    /**
     * The sound a small っ at the end of a word doubles, said after its doubling letter, so the pair reads
     * whole ("ccha" over 言っ's っ before ちゃ); empty when nothing follows to double (あっ。).
     */
    internal fun doubled(next: String?, nextIsKanji: Boolean = false): String =
        if (nextIsKanji) "" else next?.let(::firstSound)?.takeIf { it.first() !in VOWELS }.orEmpty()

    /**
     * Where a word written all in kana ends in the topic particle, said "wa":
     * the greetings and set phrases the dictionary has as one word
     * (こんばんは, じつは). Words read in a story know their own particles
     * ([ReadingWord.particles]); this is for a word on its own, as on a card.
     */
    fun particlesIn(text: String): List<Int> = if (text in ENDS_IN_WA) listOf(text.lastIndex) else emptyList()

    private val ENDS_IN_WA = setOf("こんにちは", "こんばんは", "じつは", "では", "それでは", "とは", "または", "あるいは", "もしくは")

    /** The sound [text] starts with, if it starts with kana. */
    private fun firstSound(text: String): String? =
        KanaCourse.segments(text).firstOrNull()?.let { KanaCourse.unit(it) }?.takeIf { !it.mark }?.romaji

    /**
     * The consonant a small っ doubles before [next], nothing at the end of a
     * word (an apostrophe shows the stop). Before ch it's c, as the kana
     * lessons write it: あっち is acchi.
     */
    private fun doubling(next: String?): String = when {
        next == null || next.first() in VOWELS -> "'"
        else -> next.first().toString()
    }

    private const val VOWELS = "aiueo"
}

/**
 * A piece of a word as the reader draws it: its text, and the furigana or ([romaji]) romaji above it. [runsOn] is a
 * small っ at the end of a word whose romaji says the kana starting the next word too ("ccha" over 言っ's っ before
 * ちゃ), so it may run on over that kana (#1289).
 */
data class RubyPiece(val base: String, val ruby: String?, val romaji: Boolean = false, val runsOn: Boolean = false)

/**
 * [text] as it's written, with no reading of its own (a lesson's bare た or
 * ～ている, a topic's title), with romaji over its kana in [unread] as a word
 * gets it; null when it has none. A kanji in it stays bare. A は or へ named on
 * its own (～は／～が, ～に行く / へ) is the particle, said "wa" or "e"; inside
 * kana (はず) it's the kana.
 */
fun romajiPieces(text: String, unread: Set<String>): List<RubyPiece>? {
    val particles = NAMED_PARTICLE.findAll(text).map { it.range.first }.toList()
    return romajiPieces(ReadingWord(text, text, text, WordKind.GRAMMAR, null, emptyList(), listOf(Ruby(text, null)), particles = particles), unread)
}

// を needs no help: it's "o" wherever it is.
private val NAMED_PARTICLE = Regex("(?<![ぁ-ゖァ-ヺー])[はへ](?![ぁ-ゖァ-ヺー])")

/**
 * [word]'s pieces with romaji over the kana in [unread] (kana not practised
 * yet), or null when it has none. Kana get a sound each; furigana over a
 * kanji turns to romaji as a whole if any of its kana is unread (日本 is
 * "nihon", never "niほん"). Only the kana you haven't practised get romaji,
 * never the kana beside them, so a word you can almost read stays kana (#1172,
 * #1176), with one exception: an unread small っ has no sound of its own, so it
 * shares its romaji with the sound it doubles, "cchi" over っち, even when you
 * can read ち. A lone "c" over っ didn't read as anything (#1289). The pair is
 * one sound, as a combination (きゃ) is: all romaji or none. Before a kanji
 * the pair takes in the kanji's reading ("kko" over っ越 in 引っ越し). A read っ
 * before an unread kana stays kana, and the kana has its own sound.
 * [next] is the text after the word, for a small っ at its very end: it takes
 * the whole pair's sound too (言っ before ちゃ is i, ccha). [before] is the
 * text before the word: when that ends in an unread small っ, this word's first
 * kana is already said in the っ's romaji, so it has none of its own, and the
 * っ's romaji may run over it as a reading runs over bare kana. [nextIsKanji]
 * says [next] is a kanji's reading: the っ doubles its consonant but never
 * says the sound, as the kanji keeps its own reading (#1305).
 */
fun romajiPieces(word: ReadingWord, unread: Set<String>, next: String? = null, before: String? = null, nextIsKanji: Boolean = false): List<RubyPiece>? {
    if (unread.isEmpty()) return null
    val needs = word.ruby.any { piece -> KanaCourse.anyIn(piece.ruby ?: piece.base, unread) }
    if (!needs) return null
    // The word a kana at a time with its sound; a kanji piece is drawn as [kanji] says.
    val parts = ArrayList<Pair<String, String?>>()
    val kanji = HashMap<Int, RubyPiece>()
    // Each kanji piece's reading in romaji, for an unread small っ before it to take in.
    val kanjiSounds = HashMap<Int, String>()
    val starts = HashSet<Int>()
    var at = 0
    word.ruby.forEachIndexed { n, piece ->
        val start = at
        at += piece.base.length
        starts += parts.size
        // What's said after this piece: the rest of the word, else the next word.
        val rest = word.ruby.getOrNull(n + 1)?.let { it.ruby ?: it.base }
        val after = rest ?: next
        val reading = piece.ruby
        if (reading != null) {
            val sound = Romaji.of(reading, emptyList(), after, sameWord = rest != null)
            kanjiSounds[parts.size] = sound
            kanji[parts.size] = if (KanaCourse.anyIn(reading, unread)) RubyPiece(piece.base, sound, romaji = true) else RubyPiece(piece.base, reading)
            parts += piece.base to null
            return@forEachIndexed
        }
        val particles = word.particles.filter { it >= start && it < at }.map { it - start }
        parts += Romaji.split(piece.base, particles, after)
    }
    // Said in the small っ that ends the word before, so it has no romaji of its own.
    val saidBefore = if (before != null && Romaji.isSmallTsu(before.takeLast(1)) && before.takeLast(1) in unread && 0 !in kanji) 0 else -1
    val out = ArrayList<RubyPiece>()
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) out += RubyPiece(plain.toString(), null).also { plain.clear() }
    }
    var i = 0
    while (i < parts.size) {
        val (segment, sound) = parts[i]
        val pieceAfter = parts.getOrNull(i + 1)
        if (i in starts) flush()
        when {
            i in kanji -> { flush(); out += kanji.getValue(i) }
            i == saidBefore || sound == null || segment !in unread -> plain.append(segment)
            Romaji.isSmallTsu(segment) && i + 1 in kanji -> {
                flush()
                out += RubyPiece(segment + pieceAfter!!.first, sound + kanjiSounds.getValue(i + 1), romaji = true)
                i++
            }
            Romaji.isSmallTsu(segment) && pieceAfter?.second != null -> {
                flush()
                out += RubyPiece(segment + pieceAfter.first, sound + pieceAfter.second, romaji = true)
                i++
            }
            Romaji.isSmallTsu(segment) && pieceAfter == null -> {
                flush()
                val pair = Romaji.doubled(next, nextIsKanji)
                out += RubyPiece(segment, sound + pair, romaji = true, runsOn = pair.isNotEmpty())
            }
            else -> { flush(); out += RubyPiece(segment, sound, romaji = true) }
        }
        i++
    }
    flush()
    return out.takeIf { pieces -> pieces.any { it.romaji } }
}

/**
 * A card face's [segments] (its spelling, a kanji's furigana over it) cut as the reader cuts a word
 * for romaji ([romajiPieces]): each piece with its furigana kept, so the card can still hide it or say
 * it, and the romaji drawn over it, or null for none. Null when none of its kana is in [unread]. A
 * card front shows romaji only over the kana you haven't practised, as the reader does, never the
 * whole reading: きれい with れ unread is き·re·い, not "kirei" (#1172).
 */
fun cardRomaji(segments: List<Ruby>, unread: Set<String>): List<Pair<Ruby, String?>>? {
    val surface = segments.joinToString("") { it.base }
    val particles = if (segments.all { it.ruby == null }) Romaji.particlesIn(surface) else emptyList()
    val pieces = romajiPieces(ReadingWord(surface, surface, surface, WordKind.WORD, null, emptyList(), segments, particles = particles), unread) ?: return null
    // A piece takes the furigana of the segment it's in. Only an unread small っ joined to the kanji after it
    // (っ越 in 引っ越し) crosses into another: its reading is the っ and the kanji's, so it's hidden and said with it.
    val starts = segments.runningFold(0) { at, s -> at + s.base.length }
    var at = 0
    return pieces.map { piece ->
        val first = starts.indexOfLast { it <= at }.coerceAtMost(segments.lastIndex)
        val end = at + piece.base.length
        val last = starts.indexOfLast { it < end }.coerceAtMost(segments.lastIndex)
        val ruby = if (first == last) segments[first].ruby else (first..last).joinToString("") { n ->
            val segment = segments[n]
            segment.ruby ?: segment.base.substring(maxOf(0, at - starts[n]), minOf(segment.base.length, end - starts[n]))
        }
        at = end
        Ruby(piece.base, ruby) to piece.ruby?.takeIf { piece.romaji }
    }
}

/**
 * A line of [words] (a chapter's first paragraph, as a preview shows it) in
 * romaji, a space between words: 成田だ。日本だ！ is "narita da. nihon da!".
 * A verb keeps its endings (the tokenizer reads 行った as one word, itta), and
 * a word the tokenizer cut after a small っ or before a contracted ちゃ joins
 * what follows: 言っちゃだめ is iccha dame, 行かなくちゃ ikanakucha. Particles
 * stay apart: watashi wa. [speaker] (its words, [Speech.labels]) goes
 * first, as a script prints it: otoko no hito: for 男の人. Null once
 * [previewsShowRomaji] says no preview has its romaji, whatever its own kana.
 */
fun romajiLine(words: List<ReadingWord>, unread: Set<String>, speaker: List<ReadingWord>? = null): String? {
    if (!previewsShowRomaji(unread)) return null
    val said = words.map(::said)
    val out = StringBuilder(speaker?.let { labelRomaji(it) + ": " }.orEmpty())
    // Words take a space before them, except straight after an opening quote or as part of the word before.
    var opened = false
    said.forEachIndexed { i, (text, particles) ->
        val mark = PUNCTUATION[text]
        if (mark == null || text == "「") {
            val joined = mark == null && i > 0 && joinsBefore(words[i - 1], words[i])
            if (out.isNotEmpty() && !out.endsWith(' ') && !opened && !joined) out.append(' ')
            out.append(mark ?: Romaji.of(text, particles, said.getOrNull(i + 1)?.first))
        } else {
            out.append(mark)
        }
        opened = text == "「"
    }
    return out.toString().trim()
}

/**
 * A line of [words] after its [speaker]'s (a chapter's first paragraph, as a
 * list previews it) with each word whose furigana the reader would show
 * ([shows]: the reader's own rule, [Furigana.shows]) written in its reading
 * instead, since a one-line preview is too small for furigana over it:
 * 春の朝だ。 is はるのあさだ。 before you've met 春 or 朝 (#858). Null when
 * every word shows as written, so the line stays as the story writes it.
 */
fun kanaLine(words: List<ReadingWord>, shows: (ReadingWord) -> Boolean, speaker: List<ReadingWord>? = null): String? {
    var changed = false
    fun written(w: ReadingWord): String {
        if (w.ruby.all { it.ruby == null } || !shows(w)) return w.surface
        changed = true
        return w.ruby.joinToString("") { piece -> piece.ruby?.let(Kana::toHiragana) ?: piece.base }
    }
    val line = speaker.orEmpty().joinToString("", transform = ::written) + words.joinToString("", transform = ::written)
    return line.takeIf { changed }
}

/**
 * Whether a list's first-line previews have their romaji line ([romajiLine]), with [unread] the kana not practised
 * yet: every one while any hiragana is, none once every hiragana has been (#1949, Lesson Planner). One rule for every
 * card on a day, as each line's own kana had given Hokkaido Snow one (今日's ょ) and Konbini Run none on the same day,
 * which read as random. Katakana doesn't keep it on: a katakana word is easy to glance past on one line, and the
 * reader still puts romaji over it, as it does over every kana not practised; a line of romaji under every card for
 * weeks would teach reading the romaji, not the kana.
 */
fun previewsShowRomaji(unread: Set<String>): Boolean = unread.any { it in KanaCourse.hiragana }

/** Whether any of [words] has a kana in [unread], in its text or its kanji's reading, so it's shown in romaji. */
fun needsRomaji(words: List<ReadingWord>, unread: Set<String>): Boolean =
    words.any { w -> w.ruby.any { piece -> KanaCourse.anyIn(piece.ruby ?: piece.base, unread) } }

/**
 * A speaker's label ([Speech.labels]) in romaji, said as written, a space
 * between words: 男の人 is "otoko no hito", 木村さん "kimura san", never
 * 男no人 with its kanji left in (#735).
 */
fun labelRomaji(label: List<ReadingWord>): String =
    label.map(::said).joinToString(" ") { (text, particles) -> Romaji.of(text, particles) }

// A word as said: a kanji's reading, its kana as written (so は can be the particle).
private fun said(w: ReadingWord): Pair<String, List<Int>> =
    if (w.ruby.all { it.ruby == null }) w.surface to w.particles else w.ruby.joinToString("") { it.ruby ?: it.base } to emptyList()

/** Whether [word] is said as one with [before]: after a small っ, or a contracted ちゃ / じゃ on a conjugated word (なくちゃ). */
private fun joinsBefore(before: ReadingWord, word: ReadingWord): Boolean =
    before.kind != WordKind.PUNCTUATION && (Romaji.isSmallTsu(before.surface.takeLast(1)) ||
        (word.kind == WordKind.GRAMMAR && before.conjugated && (word.surface.startsWith("ちゃ") || word.surface.startsWith("じゃ"))))

private val PUNCTUATION = mapOf("。" to ".", "、" to ",", "！" to "!", "？" to "?", "「" to "\"", "」" to "\"", "…" to "...", "……" to "...", "・" to " ")
