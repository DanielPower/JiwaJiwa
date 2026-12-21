package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.Setback
import ca.danielpower.jstudy.core.SpeakerLabels
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.ReadingsMet
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.sentenceRanges
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.GrammarReadings

/**
 * Where you left a chapter: the page and how many pages of text it had then, for Home, and the first
 * word on that page ([at], by paragraph and index), so it reopens there however the pages fall now.
 */
data class ReaderPlace(val storyId: Long, val page: Int, val pages: Int, val at: Pair<Int, Int>?)

data class WordDetail(
    val word: Word,
    val forms: List<String>,
    /** Part-of-speech names for each sense, in order. */
    val partsOfSpeech: List<String>,
    val cards: List<Card>,
    val mastery: Int,
    val suspended: Boolean,
    val history: List<Pair<Direction, ReviewEntry>>,
    /** The kanji in the word's spelling, in order. */
    val kanji: List<Kanji>,
    /** Sentences with it from chapters you've read, the last read first. */
    val stories: List<StoryUse> = emptyList(),
    /** What draws [stories]' lines as the reader does for you: furigana by mastery, romaji over kana not practised. */
    val reading: StoryReading? = null,
) {
    /** The Wrong that took its mastery down, while the number is still under where it stood (#2075). */
    val setback: Setback? get() = setbackOf(history, mastery)
}

/** A sentence from a chapter you've read, for a word's page: where it is, its words, and how to hear it. */
data class StoryUse(
    val series: PathSeries,
    val chapter: Chapter,
    val storyId: Long,
    /** The word's place in the chapter, for the reader to open at. */
    val paragraph: Int,
    val index: Int,
    val words: List<ReadingWord>,
    /** Which of [words] are the word. */
    val marked: Set<Int>,
    val speaker: String?,
    /** The speaker's name as words, so it takes furigana or romaji as the line does. */
    val label: List<ReadingWord>? = null,
    val translation: String?,
    /** The sentence as it's read aloud, a part a voice, each with its recording if it has one. */
    val parts: List<SpokenPart>,
)

/** A line of narration with its recording, null for the phone to read it. */
data class SpokenPart(val line: NarrationLine, val clip: Recording?)

/** A kanji's page: its entry and the words written with it. */
data class KanjiDetail(
    val kanji: Kanji,
    /** Words you've started that are written with it, best known first. */
    val yourWords: List<KanjiWordRow>,
    /** Other common words written with it, in study order. */
    val moreWords: List<Entry>,
    /** The dictionary readings your words use. */
    val readingsMet: Set<String>,
)

/**
 * One of your words on a kanji's page, with the kanji's reading in it (its dictionary form when it has one);
 * [met] when a chapter you've read has it, so its row leads with the stories' sense, as the Dictionary's does.
 */
data class KanjiWordRow(val entry: Entry, val mastery: Int, val reading: String?, val met: Boolean = false)

/** A chapter's first line as a list previews it: in [kana] where the reader would show furigana, and in [romaji] under it; null for as written. */
data class LinePreview(
    val kana: String?,
    val romaji: String?,
    /** What a screen reader says for it: the speaker and each word by its reading, as in the reader (#858). */
    val said: String,
)

/**
 * The people on a story page's "People so far": each one's name as words, so it shows the furigana and romaji a
 * speaker's label would for you, as [reading] decides them (#1450).
 */
data class CastNames(val names: List<List<ReadingWord>>, val reading: StoryReading)

/** A saved story split into words, with what's needed to show each one. Its English title isn't read. */
data class StoryReading(
    val story: SavedStory,
    val paragraphs: List<List<ReadingWord>>,
    /** Who says each paragraph, when it's a line of dialogue. */
    val speakers: List<String?> = paragraphs.map { null },
    /** Dictionary entries for the story's words. */
    val words: Map<Long, Word>,
    val statuses: Map<Long, WordStatus>,
    /** For a grammar topic's page: the topic, with its notes, forms and what's folded under More. */
    val lesson: GrammarTopic? = null,
    /**
     * A chapter's English notes, by the paragraph whose end has their marker:
     * each note's pieces, its Japanese read as the run of [noteRuns] it names.
     */
    val notes: Map<Int, List<List<LessonPiece>>> = emptyMap(),
    /** The Japanese in a chapter's notes, read ([Lessons.noteRuns]), so it shows furigana and romaji as the story does. */
    val noteRuns: List<List<ReadingWord>> = emptyList(),
    /**
     * The Japanese in the note and example of each grammar point the text's words carry, by point id, read
     * ([Lessons.pointRuns]): the word pane's grammar card shows them with furigana and romaji as the story does (#1693).
     */
    val pointRuns: Map<String, List<List<ReadingWord>>> = emptyMap(),
    /** The `kana_notes` change to save once this chapter is opened ([Repository.saveKanaNotes]), or null when it's current. */
    val kanaNotes: KanaNotesSave? = null,
    /** The saved page of the grammar topic each grammar point belongs to, by point id. */
    val lessons: Map<String, Long> = emptyMap(),
    /** Each line of [narration]'s recording, or null for the phone to read it. */
    val clips: List<Recording?> = emptyList(),
    /**
     * Words shown outside the text, numbered on from [paragraphs]: a grammar
     * page's runs of Japanese in its English ([Lessons.runs]), then the
     * words of each of [fromStories].
     */
    val extra: List<List<ReadingWord>> = emptyList(),
    /** For a grammar page: lines using its topic from the chapters you've read, the latest read first. */
    val fromStories: List<StoryLine> = emptyList(),
    /** For a chapter that teaches a grammar topic, on a first reading: the topic, drawn in indigo wherever it's used ([StoryCatalog.teaches]). */
    val teaches: GrammarTopic? = null,
    /** A kana warm-up: its words don't join your reviews; the stories bring them back. */
    val warmUp: Boolean = false,
    /** Kana you've never practised, with romaji over them. */
    val unreadKana: Set<String> = emptySet(),
    /** Kana that aren't clear yet, whose words' panes show their romaji. */
    val unclearKana: Set<String> = emptySet(),
    /** Whether vertical text can be picked yet, as far as the kana go: once every kana you learn has come clear ([Repository.verticalAllowed]). */
    val verticalAllowed: Boolean = true,
    /** Whether vertical text is open to you once offered: after the N5 stories, or a level past N5 ([VerticalReading], #2194). */
    val verticalOpen: Boolean = true,
    /** Its stage lines (#2194), by the paragraph each is drawn before: the paragraph count for those after the last ([stagesBefore]). */
    val stages: Map<Int, List<String>> = emptyMap(),
    /** What each name in the text is, for its word pane ([StoryCatalog.nameGloss]): 成田, Narita, Tokyo's main international airport. */
    val names: Map<String, String> = emptyMap(),
    /** Readings of your words you've met in stories, beyond their dictionary forms ([ReadingsMet]). */
    val metReadings: Set<MetReading> = emptySet(),
    /** Your words as their cards head them, so a story keeps furigana over kanji no card has shown ([ReadingsMet], #2031). */
    val cards: Map<Long, String> = emptyMap(),
    /** Each of [speakers] as words, read as the text is ([Speech.labels]), so a label shows furigana or romaji as the text does. */
    val labels: List<List<ReadingWord>?> = speakers.map { it?.let(Speech::plainLabel) },
    /**
     * Grammar points whose 時 (とき) and 中 (ちゅう) you read without furigana ([Furigana.shows]): your
     * level's (#1215), and those met in ten chapters since their lesson (#1240).
     */
    val grammarReadable: Set<String> = emptySet(),
    /** How [speakers]' names are drawn, and the paragraphs a new scene starts at for it ([PathStory.speakerLabels]). */
    val speakerLabels: SpeakerLabels = SpeakerLabels.SHOWN,
    val sceneStarts: Set<Int> = emptySet(),
    /** Who says the 「」 in each narration paragraph marked for them ([Speech.quoted]). */
    val quoted: List<String?> = emptyList(),
) {
    private val newPoints = teaches?.points.orEmpty().toSet()

    /** Which of the text's readings you've met, so furigana fades a reading at a time ([Furigana.shows]). */
    val readings: ReadingsMet by lazy {
        ReadingsMet(metReadings, words.mapValues { (_, w) -> w.furigana?.map { Ruby(it.base, it.ruby) }.orEmpty() }.filterValues { it.isNotEmpty() }, cards, fadedWords(statuses))
    }

    /**
     * The dictionary entry [word] is read as, whose meanings the pane shows: its own where it's learned as another
     * (一緒 in 一緒だね, learned as 一緒に; [ReadingWord.entry], #1362), else its word's.
     */
    fun shownEntry(word: ReadingWord): Word? = (word.entry ?: word.wordId)?.let { words[it] }

    /**
     * The senses the word pane lists for [entry] ([Word.paneSenses]), tapped as [word], which may mean
     * another sense than the stories pin (もう in もう一回, "more"); in a warm-up, only the one its line uses.
     * A line's pin to one gloss (the cat's 足, "paw") shows that gloss alone as "Here:", over the senses (#1025).
     */
    fun paneSenses(entry: Word, word: ReadingWord? = null): List<Pair<Int?, List<String>>> {
        // A word read as an entry it isn't learned as (一緒 for 一緒に, #1362) shows that entry's own senses, which no pin is for.
        val own = word?.entry != null && entry.id == word.entry
        // A line's English of its own for the form (走ってきた, "came running", #2118) is shown here alone.
        val meant = if (own) entry.meaning(null, null) else entry.meaning(word?.sense, word?.own ?: word?.gloss)
        val alone = word?.linePin == true && (word.own ?: word.gloss) != null
        return if (warmUp) listOfNotNull(meant.meanings.sense).map { null to meant.meanings.paneGlosses(it) } else meant.paneSenses(alone = alone)
    }

    /** Whether word [id] is one you've started (or set aside), rather than new to you. */
    fun isKnown(id: Long?): Boolean {
        val s = id?.let { statuses[it] }
        return StoryPath.started(s?.state, s?.suspended == true)
    }

    /**
     * A word to learn that you haven't started: drawn in vermilion and underlined. A warm-up's words aren't to learn,
     * so they're plain ink, as is あ, which never becomes a card ([ReadingWord.counts], #1116).
     */
    fun isUnknown(word: ReadingWord) = word.counts && !warmUp && !isKnown(word.wordId)

    /**
     * Furigana follows each word's mastery, as on cards, and stays over a reading you haven't met yet, or one
     * a card holds for a bare test; a grammar token's follows its kanji's word ([Furigana.shows]).
     */
    fun showsFurigana(word: ReadingWord): Boolean {
        // A grammar token (時 in その時) goes by its kanji's word ([GrammarReadings]).
        val status = (word.wordId ?: GrammarReadings.wordOf(word))?.let { statuses[it] }
        return Furigana.shows(word, status?.mastery ?: 0, isUnknown(word), readings, status?.readingHeld ?: false, grammarReadable)
    }

    /** Whether any word of the text is one you haven't started, so the empty pane says what the red means. */
    val hasNewWords: Boolean by lazy { paragraphs.any { words -> words.any(::isUnknown) } }

    /** How the text writes each word, for the end page to list it as you read it ([Headword]). */
    val spellings: Map<Long, String> by lazy { Headword.spellings(paragraphs) }

    /** The sense the text first uses each word in, and its gloss, where a repair sets them, for the end page to list it so ([StorySenses.firstUses]). */
    val senses: Map<Long, StorySenses.Use> by lazy { StorySenses.firstUses(paragraphs) }

    /**
     * A chapter with nothing new for you: no words you haven't started and no
     * grammar topic to learn, so there's no red or blue and the pane says why.
     */
    val nothingNew: Boolean get() = lesson == null && teaches == null && !hasNewWords

    /** How many different words of the text you've started, for the end page of a chapter with nothing new. */
    val knownWords: Int by lazy { paragraphs.flatten().filter { it.counts }.mapNotNull { it.wordId }.distinct().count(::isKnown) }

    /** Whether every word the text counts has reached known (mastery 40+), so the end page may say you already know them, not only that you've met them. */
    val allWordsKnown: Boolean by lazy {
        paragraphs.flatten().filter { it.counts }.mapNotNull { it.wordId }.distinct().all { (statuses[it]?.mastery ?: 0) >= MasteryRules.HIDE_AT }
    }

    /**
     * The characters of word [i] in paragraph [p] that are the grammar this
     * chapter teaches, if any. A new word that is all pattern (なる in
     * 暑くなる, when なる is new) has none, so it stays a new word.
     */
    fun newGrammar(p: Int, i: Int): IntRange? {
        if (newPoints.isEmpty() || p >= paragraphs.size) return null
        val word = word(p, i) ?: return null
        val chars = word.grammarChars(i, newPoints) ?: return null
        return chars.takeUnless { it.first == 0 && it.last == word.surface.length - 1 && isUnknown(word) }
    }

    /** The text of each use of the grammar this chapter teaches, as drawn in indigo. */
    private val teachingSpans: List<String> by lazy {
        if (newPoints.isEmpty()) return@lazy emptyList()
        paragraphs.flatMap { words ->
            words.mapIndexedNotNull { i, word -> word.grammarChars(i, newPoints)?.let { word.surface.substring(it) } }
        }
    }

    /** Each of those with the pattern of the point it's drawn for, as ほうが is for ～のほうが. */
    private val teachingUses: List<Pair<String, String>> by lazy {
        if (newPoints.isEmpty()) return@lazy emptyList()
        paragraphs.flatMap { words ->
            words.flatMapIndexed { i, word ->
                word.grammar.map { it.point }.filter { it.id in newPoints }.distinct().mapNotNull { point ->
                    word.grammarChars(i, setOf(point.id))?.let { word.surface.substring(it) to point.pattern }
                }
            }
        }
    }

    /**
     * Whether any of the text is drawn as the grammar this chapter teaches. A
     * lesson-only topic (counting) has nothing to draw, so the pane mustn't promise blue.
     */
    val marksGrammar: Boolean get() = teachingSpans.isNotEmpty()

    /** The forms of [teaches]' title this chapter uses, for the pane to name: だ, not "だ / です", in a chapter with no です. */
    val teachesForms: String by lazy {
        val topic = teaches ?: return@lazy ""
        Lessons.formsUsed(topic, teachingSpans, teachingUses)
    }

    /** The English for [teachesForms], so the pane gives no meaning for a form it didn't name. */
    val teachesMeaning: String by lazy { teaches?.let { Lessons.meaningUsed(it, teachingSpans, teachingUses) }.orEmpty() }

    /** Which paragraphs are text messages, drawn on a tint with a phone mark after the name ([Speech.messages], #2117). */
    val messages: List<Boolean> by lazy { Speech.messagesIn(speakers, paragraphs) }

    /** [name] as words, as it's labelled where it first speaks here, else as a plain name. */
    fun label(name: String): List<ReadingWord> =
        speakers.indexOf(name).takeIf { it >= 0 }?.let { labels.getOrNull(it) } ?: Speech.plainLabel(name)

    /** The text as sentences to read aloud. */
    val narration: List<NarrationLine> by lazy { Narration.lines(paragraphs, speakers, quoted) }

    /** Each paragraph's speaker as their name is drawn over it: null for narration and for a name left out. */
    val shownSpeakers: List<String?> by lazy { speakerLabels.shown(speakers, messages, sceneStarts) }

    /** Whether paragraph [p] is a line whose speaker's name is left out, so the pane says whose it is. */
    fun hidesName(p: Int): Boolean = speakers.getOrNull(p) != null && shownSpeakers[p] == null

    /** The word at [i] in paragraph [p], or in [extra] past the paragraphs. */
    fun word(p: Int, i: Int): ReadingWord? = (paragraphs.getOrNull(p) ?: extra.getOrNull(p - paragraphs.size))?.getOrNull(i)

    /** Where [fromStories]' line [n] is in [extra]. */
    fun storyLineAt(n: Int) = paragraphs.size + extra.size - fromStories.size + n

    /** Each paragraph's sentences; the translations follow this order. */
    private val sentences = paragraphs.map(::sentenceRanges)

    /**
     * Whether each sentence has its English on a line under it (#843): a kana warm-up's, read
     * before Arrival by someone who knows no Japanese yet. From Arrival on, a sentence's
     * English is a hold away. Warm-ups are always set horizontally, so the line sits under its sentence.
     */
    val glossed: Boolean get() = warmUp && lesson == null

    /** Paragraph [p]'s sentences, each with its English, where the text has it. */
    fun sentencesOf(p: Int): List<StorySentence> {
        val ranges = sentences.getOrNull(p) ?: return emptyList()
        val translations = story.translations.takeIf { it.size == sentences.sumOf { s -> s.size } }
        val before = sentences.take(p).sumOf { it.size }
        return ranges.mapIndexed { j, r -> StorySentence(r, translations?.get(before + j)?.takeIf { it.isNotBlank() }) }
    }

    /** The sentence holding word [i] of paragraph [p]; a line of [fromStories] is one sentence. */
    fun sentence(p: Int, i: Int): StorySentence? {
        val n = p - storyLineAt(0)
        if (n >= 0) return fromStories.getOrNull(n)?.let { StorySentence(it.words.indices, it.english) }
        val j = sentences.getOrNull(p)?.indexOfFirst { i in it }?.takeIf { it >= 0 } ?: return null
        val translations = story.translations.takeIf { it.size == sentences.sumOf { s -> s.size } }
        return StorySentence(sentences[p][j], translations?.get(sentences.take(p).sumOf { it.size } + j))
    }
}

/**
 * A sentence of a chapter you've read: where it's from (The Band 5 · If we win), who says it, its
 * words (their grammar spans counted from its first), its English, and its
 * text and recording to play.
 */
data class StoryLine(
    val chapter: String,
    val speaker: String?,
    val words: List<ReadingWord>,
    val english: String?,
    val text: String,
    val clip: Recording?,
    /** [speaker] as words, read as the chapter's text is ([Speech.labels]). */
    val label: List<ReadingWord>? = speaker?.let(Speech::plainLabel),
    /** Who says the 「」 where it's narration with a quote in it ([Speech.quoted]). */
    val quoted: String? = null,
    /** [text] as it's read aloud, a part a voice, when that's more than one. */
    val parts: List<SpokenPart> = listOf(SpokenPart(NarrationLine(0, words.indices, text, emptyList(), speaker), clip)),
)

/** The story reader's typefaces: two sans serifs and a serif, all bundled under the OFL. */
enum class ReaderFont { SANS, SERIF, ROUNDED }

/** How stories are set: text size in sp, typeface, and whether columns run top to bottom. */
data class ReaderStyle(
    val size: Int = 26,
    val font: ReaderFont = ReaderFont.SANS,
    /** Set top to bottom, right to left, as Japanese books are. */
    val vertical: Boolean = false,
) {
    companion object {
        val SIZES = listOf(22, 26, 30, 34)
    }
}

/** How stories are read aloud: the speed. */
data class SpeechSettings(val rate: Float = 1f) {
    companion object {
        val RATES = listOf(0.6f, 0.8f, 1f, 1.2f)
    }
}

/** A sentence of a story: its words in their paragraph, and its English if the story has translations. */
data class StorySentence(val words: IntRange, val translation: String?)
