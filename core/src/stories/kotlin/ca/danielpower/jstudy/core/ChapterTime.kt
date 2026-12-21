package ca.danielpower.jstudy.core

import kotlin.math.roundToInt

/**
 * A chapter's pages as the horizontal reader sets them, and how long a from-zero beginner takes to read them: the
 * long-chapter warning and the split planner both go by it, so they agree (#1747). It counts what the learner
 * reads in that sitting: every character the pages show, speakers' names too, the chapter's notes, and the lesson
 * that opens before it ([lesson]). The line is StoryLayoutTest's, whose numbers are these: a phone's reading area in
 * dp, widths estimated (a full-width character one em, others half, furigana at the reader's ratio), so it's close
 * to a real page, not a font's exact fit.
 */
object ChapterTime {
    /** The emulator's 411 dp wide less PAGE_PADDING_H on each side and the 2 dp spare, as StoryPages takes it. */
    const val WIDTH = 411f - 2 * 24f - 2f

    /** A taller phone's page, which StoryLayoutTest sets pages on beside [PAGE_HEIGHT] and [LARGE_PAGE_HEIGHT]. */
    const val HEIGHT = 640f

    /**
     * The height pages are timed at: the reader's page on that emulator (411 × 914 dp) under its title and the word
     * pane, less PAGE_PADDING above and below and the page number's 28 dp, measured from the JWJ Student's screens
     * (#1747: Daichi is 10 pages there, as here, where [HEIGHT] made it 7).
     */
    const val PAGE_HEIGHT = 508f

    /**
     * That page with the system's text at 2.0 (#1812): the title is 16 dp taller, the pane 1.4 times as tall (224 dp)
     * and the page number's line 38 dp, though the margins above and below are halved. Measured on the same emulator.
     */
    const val LARGE_PAGE_HEIGHT = 434f

    /** RUBY_RATIO. */
    const val RUBY_RATIO = 10f / 22f

    /** NAME_RATIO and NAME_GAP: a speaker's name, and the space after it where a lesson sets it beside its quote, in ems. */
    const val NAME_RATIO = 0.7f
    const val NAME_GAP = 0.25f

    /** PAGE_PADDING (vertical pages, and above and below horizontal ones) and PARAGRAPH_GAP. */
    const val PAGE_PADDING = 16f
    const val PARAGRAPH_GAP = 16f

    /** The reader's default text size (ReaderStyle), with the system's text at 1.0 and furigana on. */
    const val DEFAULT_SIZE = 26f

    /**
     * A from-zero beginner's pace: JWJ Student's model, 1.2 s a character and 10 s a page, the walk's
     * `WalkPace.BEGINNER` in IntroPathBundledTest (#1655), agreed with Lesson Planner for #1747. Not the app's
     * `StudyTime.pageCap` (20 s and 3 s a character), which is the most a page may count, not an estimate.
     */
    const val SECONDS_PER_CHAR = 1.2
    const val SECONDS_PER_PAGE = 10.0

    /**
     * English read in that sitting (a lesson's summary, notes and lines' English, a chapter's notes): the JWJ Student's
     * model, as for the pages, which reads Japanese written in it at [SECONDS_PER_CHAR].
     */
    const val ENGLISH_WORDS_PER_MINUTE = 170.0

    /** A stage line's reading time (#2194, Lesson Planner on #2195): a short line of English, glanced at. */
    const val STAGE_SECONDS = 1.5

    /**
     * How tall a stage line is on a page [width] wide at text size [em]: its lines at [StageRoom.RATIO] of the size,
     * each [StageRoom.LINE] of that, its characters estimated as [textWidth] does, wrapped at the page's width.
     */
    fun stageHeight(text: String, em: Float, width: Float = WIDTH): Float {
        val size = em * StageRoom.RATIO
        val lines = maxOf(1, kotlin.math.ceil(textWidth(text, size) / width).toInt())
        return lines * size * StageRoom.LINE
    }

    /** A foundation chapter over this many minutes at [SECONDS_PER_CHAR] is a warning: look for a scene break to split at. */
    const val LONG_MINUTES = 12.0

    fun charWidth(c: Int, em: Float) = if (c < 0x2000 || c in 0xff61..0xff9f) em * 0.55f else em

    fun textWidth(text: String, em: Float) = text.codePoints().toArray().sumOf { charWidth(it, em).toDouble() }.toFloat()

    /**
     * A word's pieces as boxes: its base, and its furigana when [ruby]. [rubyEm] is the furigana's size: [RUBY_RATIO]
     * of the text's, but with the system's text large, Android grows small text more than large, so it's more (#1812).
     */
    fun boxes(word: ReadingWord, em: Float, ruby: Boolean, rubyEm: Float = em * RUBY_RATIO) = word.ruby.map { part ->
        val reading = part.ruby?.takeIf { ruby }
        RubyBox(textWidth(part.base, em), reading?.let { it.codePointCount(0, it.length) * rubyEm } ?: 0f, bare = part.ruby == null)
    }

    /**
     * Each paragraph's words as the reader flows them, the furigana [rubyEm] as in [boxes]. With [unread] kana, as for a
     * learner who hasn't practised them, romaji goes over them as the reader puts it ([romajiPieces], #1812), each
     * letter half a character of its [rubyEm], and the words are flowed as the reader flows them ([RubyFit.flow]),
     * keeping two words' romaji apart.
     */
    fun flows(
        paragraphs: List<List<ReadingWord>>,
        em: Float,
        ruby: Boolean,
        rubyEm: Float = em * RUBY_RATIO,
        unread: Set<String> = emptySet(),
    ): List<List<FlowWord>> = paragraphs.map { words ->
        if (unread.isNotEmpty()) {
            val boxes = words.mapIndexed { i, word ->
                val next = words.getOrNull(i + 1)?.ruby?.firstOrNull()
                val before = words.getOrNull(i - 1)?.ruby?.lastOrNull()?.takeIf { it.ruby == null }?.base
                val pieces = romajiPieces(word, unread, next?.let { it.ruby ?: it.base }, before, next?.ruby != null)
                    ?: word.ruby.map { RubyPiece(it.base, it.ruby) }
                pieces.map { piece ->
                    val reading = piece.ruby.orEmpty()
                    val wide = textWidth(reading, rubyEm)
                    // TIGHT_SPACING closes each letter up by a quarter of the reading's size.
                    val tight = wide + reading.codePointCount(0, reading.length) * RubyFit.TIGHT_SPACING * rubyEm
                    piece.box(textWidth(piece.base, em).roundToInt(), wide.roundToInt(), ruby, tight.roundToInt())
                }
            }
            return@map RubyFit.flow(boxes, em).mapIndexed { i, fit -> FlowWord(words[i].surface, fit.width.toFloat(), overhang = fit.overhang) }
        }
        words.mapIndexed { i, word ->
            val boxes = boxes(word, em, ruby, rubyEm)
            val after = RubyFit.after(words.getOrNull(i + 1)?.let { boxes(it, em, ruby, rubyEm).firstOrNull() })
            FlowWord(word.surface, RubyFit.places(boxes, em, after).sumOf { it.width.toDouble() }.toFloat(), overhang = RubyFit.overhang(boxes, em, after))
        }
    }

    /**
     * [flows] with each word too wide for its line on a page [width] wide in pieces, as the reader breaks it ([WideWords]): each piece's box as [flows] estimates a word's, the furigana
     * [rubyEm], with romaji over [unread] kana. [speakers] are each paragraph's speaker as drawn. Each with its lines,
     * as [WideWords.story] sets them.
     */
    fun wrap(
        paragraphs: List<List<ReadingWord>>,
        flows: List<List<FlowWord>>,
        speakers: List<String?>,
        em: Float,
        ruby: Boolean,
        rubyEm: Float = em * RUBY_RATIO,
        unread: Set<String> = emptySet(),
        width: Float = WIDTH,
    ): List<Pair<SplitFlow, StoryLines>> = flows.mapIndexed { p, flow ->
        val words = paragraphs[p]
        val boxOf = { piece: RubyPiece -> box(piece, em, ruby, rubyEm) }
        WideWords.story(flow, width, em, speakers.getOrNull(p) != null, Speech.opensQuote(words), margin = 24f) { i ->
            val parts = wordParts(pieces(words, i, unread), ruby)
            val after = words.getOrNull(i + 1)?.let { RubyFit.after(pieces(words, i + 1, unread).firstOrNull()?.let(boxOf)) } ?: 0f
            val fit = RubyFit.word(parts.map(boxOf), em, after)
            parts.mapIndexed { n, part -> FlowWord(part.base, fit.places[n].width, overhang = if (n == parts.lastIndex) flow[i].overhang else 0f) }
        }
    }

    /** Word [i] of [words] in pieces, with romaji over [unread] kana as the reader puts it. */
    private fun pieces(words: List<ReadingWord>, i: Int, unread: Set<String>): List<RubyPiece> {
        val word = words[i]
        if (unread.isEmpty()) return word.ruby.map { RubyPiece(it.base, it.ruby) }
        val next = words.getOrNull(i + 1)?.ruby?.firstOrNull()
        val before = words.getOrNull(i - 1)?.ruby?.lastOrNull()?.takeIf { it.ruby == null }?.base
        return romajiPieces(word, unread, next?.let { it.ruby ?: it.base }, before, next?.ruby != null) ?: word.ruby.map { RubyPiece(it.base, it.ruby) }
    }

    /** A piece's box at [em], its reading [rubyEm], romaji a letter at a time and furigana a character, when [ruby]. */
    private fun box(piece: RubyPiece, em: Float, ruby: Boolean, rubyEm: Float): RubyBox {
        val reading = piece.ruby.orEmpty()
        val wide = if (piece.romaji) textWidth(reading, rubyEm) else reading.codePointCount(0, reading.length) * rubyEm
        val tight = wide + reading.codePointCount(0, reading.length) * RubyFit.TIGHT_SPACING * rubyEm
        return piece.box(textWidth(piece.base, em).roundToInt(), wide.roundToInt(), ruby, tight.roundToInt())
    }

    /**
     * How tall each paragraph's speaker's name row is, [wrapped] as [wrap] sets them, as the reader sets it ([nameHeight]):
     * taller where a reading on the quote's first line sits under the name ([HorizontalText.readsUnderName], #2165), but
     * for a text message's, which sits up off its tinted line.
     */
    fun nameHeights(
        paragraphs: List<List<ReadingWord>>,
        wrapped: List<Pair<SplitFlow, StoryLines>>,
        speakers: List<String?>,
        em: Float,
        rubyEm: Float = em * RUBY_RATIO,
        ruby: Boolean = true,
        unread: Set<String> = emptySet(),
    ): (Int) -> Float {
        val messages = Speech.messagesIn(speakers, paragraphs)
        val heights = paragraphs.indices.map { p ->
            val name = speakers.getOrNull(p) ?: return@map 0f
            val (split, set) = wrapped[p]
            val first = set.lines.getOrNull(1)?.takeIf { set.lines.first().isEmpty() }
            // The name's bare width, and a slack of a quarter em: the reader measures the drawn label (a kanji name's
            // furigana where wider than it, `labelWidth`) and a quarter of its measured character. They agree on the
            // cast, named in kana; a kanji label with a wide reading can make the reader's row taller than this one.
            val under = first != null && !messages.getOrElse(p) { false } && HorizontalText.readsUnderName(
                textWidth(name, em * NAME_RATIO), set.start(first),
                first.map { k ->
                    val part = split.parts[k]
                    val whole = pieces(paragraphs[p], part.word, unread)
                    val drawn = if (part.whole) whole else listOf(wordParts(whole, ruby)[part.part])
                    split.words[k].width to drawn.map { box(it, em, ruby, rubyEm) }
                },
                em * HorizontalText.NAME_RUBY_SLACK,
            )
            nameHeight(name, em, rubyEm, ruby, under)
        }
        return { p -> heights.getOrElse(p) { 0f } }
    }

    /**
     * The room [stages] take beside [lines], as the reader gives it: each [stageHeight] tall at [em] on a page [width] wide,
     * and room under a paragraph's last one where a speaker's name row follows ([StageRoom.nameClear], #2200).
     */
    fun stageRoom(stages: List<StageLine>, lines: List<List<IntRange>>, speakers: List<String?>, em: Float, width: Float = WIDTH): StageRoom =
        StageRoom.of(stages, lines, PARAGRAPH_GAP, { p -> if (speakers.getOrNull(p) != null) StageRoom.nameClear(em * NAME_RATIO) else 0f }) { stageHeight(it, em, width) }

    /** The height of a line of text with its furigana: RUBY_LINE and TEXT_LINE, the furigana [rubyEm] as in [boxes]. */
    fun lineHeight(em: Float, rubyEm: Float = em * RUBY_RATIO) = rubyEm * 1.2f + em * 1.5f

    /**
     * The height of the short row a speaker's [name] has above its line, as the reader sets it (#2146): the name, and
     * furigana over it where it has kanji and [ruby] shows, and room for the readings [under] it ([HorizontalText.nameClearance]).
     */
    fun nameHeight(name: String, em: Float, rubyEm: Float = em * RUBY_RATIO, ruby: Boolean = true, under: Boolean = false): Float {
        val kanji = name.any { it in '\u4e00'..'\u9fff' }
        return em * NAME_RATIO * Speech.NAME_ROW + (if (ruby && kanji) rubyEm * 1.2f else 0f) +
            if (under) HorizontalText.nameClearance(em * NAME_RATIO, rubyEm * 1.2f) else 0f
    }

    /**
     * How many characters each page of [paragraphs] shows, set horizontally at [em] with furigana, [speakers] each
     * paragraph's speaker as drawn ([PathStory.shownSpeakers]), as the reader sets it: its text, punctuation and quote marks, and
     * each speaker's name on the page where their line starts. Furigana isn't counted: it's a reading of a character
     * already counted. A paragraph in [scenes] starts a new scene, after a blank line ([PathStory.sceneStarts]). The
     * [stages] take room ([stageHeight]), but their English isn't counted: it isn't the Japanese the pace is for.
     */
    fun pages(
        paragraphs: List<List<ReadingWord>>, speakers: List<String?>, em: Float = DEFAULT_SIZE, scenes: Set<Int> = emptySet(),
        stages: List<StageLine> = emptyList(),
    ): List<Int> {
        if (paragraphs.isEmpty()) return emptyList()
        val wrapped = wrap(paragraphs, flows(paragraphs, em, ruby = true), speakers, em, ruby = true)
        val flows = wrapped.map { it.first.words }
        val lines = wrapped.map { it.second.lines }
        val named = HashSet<Int>()
        val names = nameHeights(paragraphs, wrapped, speakers, em)
        val room = stageRoom(stages, lines, speakers, em)
        return HorizontalText.pages(flows, lines, lineHeight(em), PARAGRAPH_GAP, PAGE_HEIGHT, scenes, room, names).map { page ->
            page.sumOf { line ->
                val name = speakers.getOrNull(line.paragraph)?.takeIf { named.add(line.paragraph) }
                line.words.sumOf { flows[line.paragraph][it].text.length } + (name?.length ?: 0)
            }
        }
    }

    /** Minutes to read pages of [pages] characters at a beginner's pace. */
    fun minutes(pages: List<Int>): Double = pages.sumOf { it * SECONDS_PER_CHAR + SECONDS_PER_PAGE } / 60

    /** Minutes for a beginner to read [paragraphs], [speakers] each one's speaker, with its [stages], each [STAGE_SECONDS]. */
    fun minutes(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, scenes: Set<Int> = emptySet(), stages: List<StageLine> = emptyList()): Double =
        minutes(pages(paragraphs, speakers, scenes = scenes, stages = stages)) + stages.size * STAGE_SECONDS / 60

    /**
     * Minutes for a beginner to read a chapter in one sitting: its pages and [stages], the [notes] it shows (each a tap on its 注
     * away), and [lessons], each lesson that opens before it ([lesson]).
     */
    fun minutes(
        paragraphs: List<List<ReadingWord>>, speakers: List<String?>, notes: List<String>, lessons: List<List<String>>, scenes: Set<Int> = emptySet(),
        stages: List<StageLine> = emptyList(),
    ): Double = minutes(paragraphs, speakers, scenes, stages) + (notes + lessons.flatten()).sumOf(::seconds) / 60

    /** Whether [c] is Japanese as the reader counts it: kana, kanji, and Japanese punctuation and marks (～ 「 」 、). */
    fun japanese(c: Int) = c in 0x3000..0x30ff || c in 0x3400..0x4dbf || c in 0x4e00..0x9fff || c in 0xff00..0xffef

    /**
     * Seconds for a beginner to read [text]: each Japanese character at [SECONDS_PER_CHAR], and the English between
     * at [ENGLISH_WORDS_PER_MINUTE].
     */
    fun seconds(text: String): Double {
        val chars = text.codePoints().toArray()
        val english = String(chars.map { if (japanese(it)) ' '.code else it }.toIntArray(), 0, chars.size)
            .split(Regex("\\s+")).count { word -> word.any { it.isLetterOrDigit() } }
        return chars.count(::japanese) * SECONDS_PER_CHAR + english * 60 / ENGLISH_WORDS_PER_MINUTE
    }

    /**
     * What [topic]'s lesson shows before a chapter, above "More on …", a piece at a time: its pattern and English,
     * its summary, [lead] (the chapter's lead line and its English, with its speaker) in place of its first line, the
     * forms table, and its other lines (with their English) and notes. A topic about words has no lead and opens with
     * its own first line.
     */
    fun lesson(topic: GrammarTopic, lead: List<String>?): List<String> = buildList {
        add(topic.title)
        add(topic.titleEn)
        add(topic.summary)
        val lines = paragraphs(topic.page.body)
        for (i in 0 until minOf(topic.moreAt, lines.size)) {
            if (i == 0 && lead != null) addAll(lead)
            else {
                add(Speech.of(lines[i]).toString())
                topic.page.translations.getOrNull(i)?.let(::add)
            }
        }
        topic.forms?.let { f -> addAll(f.head); for (row in f.rows) { addAll(row.cells); add(row.english) } }
        addAll(topic.page.notes.filter { !it.more }.map { it.text })
    }
}
