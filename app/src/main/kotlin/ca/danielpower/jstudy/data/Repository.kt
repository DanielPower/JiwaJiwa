package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import ca.danielpower.jstudy.core.Answer
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.PartOfSpeech
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.DailyLimits
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.GrammarFirst
import ca.danielpower.jstudy.core.ImportPlan
import ca.danielpower.jstudy.core.Gloss
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaNotes
import ca.danielpower.jstudy.core.KanaPreview
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.PreviewKana
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.KnownWords
import ca.danielpower.jstudy.core.LocalWord
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.RenshuuImport
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StoryKana
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.RenshuuTerm
import ca.danielpower.jstudy.core.ReviewBudget
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StudyAhead
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.SuruVerbs
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.WordProgress
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.ReadingsMet
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.CastMember
import ca.danielpower.jstudy.core.CastVoice
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.Recordings
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.TopicLines
import ca.danielpower.jstudy.core.AddedChapters
import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.ProgressStamp
import ca.danielpower.jstudy.core.Recent
import ca.danielpower.jstudy.core.Streak
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordDay
import ca.danielpower.jstudy.core.WordHistory
import ca.danielpower.jstudy.core.WordsWait
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.romajiLine
import ca.danielpower.jstudy.core.kanaLine
import ca.danielpower.jstudy.core.sentenceRanges
import kotlin.random.Random
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.StoryText
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.LockTopic
import ca.danielpower.jstudy.core.sceneWaits
import ca.danielpower.jstudy.core.commonSources
import ca.danielpower.jstudy.core.LockWord
import ca.danielpower.jstudy.core.taughtEarlier
import ca.danielpower.jstudy.core.toLearnFirst
import ca.danielpower.jstudy.core.followNotes
import ca.danielpower.jstudy.core.inOrder
import ca.danielpower.jstudy.core.lastResort
import ca.danielpower.jstudy.core.neverOpen

data class Summary(
    val newCards: Int,
    val learning: Int,
    val reviews: Int,
    val streak: Int,
    /** Whether today already counts towards the streak: a review answered, a chapter finished or kana practised. */
    val activeToday: Boolean,
    val daysAhead: Int,
    val reviewedToday: Int,
    val correctToday: Int,
    val today: Long,
    /** Cards answered per study day over the last year. */
    val answersPerDay: Map<Long, Int>,
    /** Study days a chapter was finished on. */
    val readDays: Set<Long>,
    /** Cards each of the next week's days opens with, tomorrow first: reviews and new English → Japanese cards (#752). */
    val comingUp: List<Int>,
    /** Whether any word has been started, so there's ever been anything to review. */
    val started: Boolean = true,
    /** Kana practice, while any kana isn't clear; null once they all are. */
    val kana: KanaCounts? = null,
    /** Once all are clear, how many kana you learned here (none if you read them all already). */
    val kanaLearned: Int = 0,
    /** Whether the last of them came clear today. */
    val kanaClearToday: Boolean = false,
    /** A chapter you opened and left before finishing: its new words join reviews when you do. */
    val unfinished: Candidate<ChapterEntry>? = null,
) {
    val anythingDue get() = newCards + learning + reviews > 0
}

/** Everything Home shows: what to do next, and how far you've come. */
data class Dashboard(
    val today: Long,
    val next: NextUp<ChapterEntry>,
    val pace: Pace,
    /** Study days with a review answered or a chapter finished. */
    val activeDays: Set<Long>,
    val streak: Int,
    /** Words seen, known and mastered at the end of each day, up to today. */
    val words: List<WordDay>,
    /** "Plus 667 from your N5 level": level-filled and imported words [words] leaves out until you meet them; null with none. */
    val waiting: String? = null,
    /** Words started and grammar learned in the week up to the last day anything was ([Recent.from]), newest first ([Recent.pick]). */
    val recent: List<RecentItem>,
    /** Reviews due past today's review limit, which wait for the days after. */
    val reviewsLater: Int = 0,
    /** Once every chapter's read and nothing is due, one to read again. */
    val readAgain: ReadAgain? = null,
    /** Kana practice, while any kana isn't clear. */
    val kana: KanaCounts? = null,
    /** How long your sittings take, for the kana card's time ([SittingPace.measure]). */
    val sittingPace: SittingPace = SittingPace.DEFAULT,
    /** Days since you last studied before today ([Suggest.daysAway]). */
    val daysAway: Int = 0,
    /** Where the path starts, past what's already at your level. */
    val start: PathStart = PathStart(0, 0),
    /** The title of the story before [start], when it's the one story folded whole. */
    val startAfter: String? = null,
    /** Every foundation and core story is at your level, so you start in the library ([StoryPath.start]). */
    val pathAtLevel: Boolean = false,
    /** A library story for the card's "or" line this study day ([BranchMention], [Library.offers]). */
    val branch: SeriesEntry? = null,
    /** [branch]'s primary genre, as the line names it ("New story: The Bakery on the Hill · Food"). */
    val branchGenre: String? = null,
    /** The story on your path, when its next chapter waits on new words and Home offers another ([pathWaitsOnWords], #946). */
    val pathWaits: WordsWait? = null,
)

/** A word showing a kana: as written, as read (the kana may be in a kanji's reading), and what it means. */
/**
 * A word with a kana in, for its row; a phrase from a story ([PreviewKana]) brings its own [sound], and [of]
 * says whose the meaning is when it isn't the shown word's own ("from 食べる,", "食券 is", [PreviewKana.meaningOf]);
 * a negative's comes after it, as [from] ("from わかる", [PreviewKana.meaningFrom]).
 */
data class KanaExample(val word: String, val reading: String, val meaning: String, val sound: String? = null, val note: String? = null, val of: String? = null, val from: String? = null)

/** A chapter you've read to read again, and how many of its words reading it would review. */
data class ReadAgain(val entry: ChapterEntry, val due: Int)

/** A word or grammar topic on Home's Recent row. */
sealed interface RecentItem {
    data class NewWord(val word: Word, val title: String) : RecentItem
    data class NewGrammar(val topic: GrammarTopic, val pageId: Long) : RecentItem
}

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
)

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
    val translation: String?,
    /** The sentence as it's read aloud, and its recording if it has one. */
    val line: NarrationLine?,
    val clip: Recording?,
)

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

/** Everything needed to take back the last answer. */
data class Undo(
    val cardBefore: Card,
    val progressBefore: WordProgress,
    val logId: Long,
    val productionCardId: Long?,
    /** It was a filled word's first answer ([ProgressStore.answerFirst]), with the word's row before it. */
    val firstFill: Boolean = false,
    val fillBefore: ProgressStore.FillRow? = null,
)

/** A new `kana_notes` value [to], worked out from the value [from] (null when unset). */
data class KanaNotesSave(val from: String?, val to: String)

/** A chapter's first line as a list previews it: in [kana] where the reader would show furigana, and in [romaji] under it; null for as written. */
data class LinePreview(
    val kana: String?,
    val romaji: String?,
    /** What a screen reader says for it: the speaker and each word by its reading, as in the reader (#858). */
    val said: String,
)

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
    /** Whether the reader offers vertical text: once every kana you learn has come clear ([Repository.verticalAllowed]). */
    val verticalAllowed: Boolean = true,
    /** What each name in the text is, for its word pane ([StoryCatalog.nameGloss]): 成田, Narita, Tokyo's main international airport. */
    val names: Map<String, String> = emptyMap(),
    /** Readings of your words you've met in stories, beyond their dictionary forms ([ReadingsMet]). */
    val metReadings: Set<MetReading> = emptySet(),
    /** Each of [speakers] as words, read as the text is ([Speech.labels]), so a label shows furigana or romaji as the text does. */
    val labels: List<List<ReadingWord>?> = speakers.map { it?.let(Speech::plainLabel) },
) {
    private val newPoints = teaches?.points.orEmpty().toSet()

    /** Which of the text's readings you've met, so furigana fades a reading at a time ([Furigana.shows]). */
    val readings: ReadingsMet by lazy {
        ReadingsMet(metReadings, words.mapValues { (_, w) -> w.furigana?.map { Ruby(it.base, it.ruby) }.orEmpty() }.filterValues { it.isNotEmpty() })
    }

    /**
     * The senses the word pane lists for [entry] ([Word.paneSenses]), tapped as [word], which may mean
     * another sense than the stories pin (もう in もう一回, "more"); in a warm-up, only the one its line uses.
     */
    fun paneSenses(entry: Word, word: ReadingWord? = null): List<Pair<Int?, List<String>>> {
        val meant = entry.meaning(word?.sense, word?.gloss)
        return if (warmUp) listOfNotNull(meant.meanings.sense).map { null to meant.meanings.paneGlosses(it) } else meant.paneSenses()
    }

    /** Whether word [id] is one you've started (or set aside), rather than new to you. */
    fun isKnown(id: Long?): Boolean {
        val s = id?.let { statuses[it] }
        return StoryPath.started(s?.state, s?.suspended == true)
    }

    /** A word to learn that you haven't started: drawn in vermilion and underlined. A warm-up's words aren't to learn, so they're plain ink. */
    fun isUnknown(word: ReadingWord) = word.kind == WordKind.WORD && !warmUp && !isKnown(word.wordId)

    /** Furigana follows each word's mastery, as on cards, and stays over a reading you haven't met yet ([Furigana.shows]). */
    fun showsFurigana(word: ReadingWord): Boolean =
        Furigana.shows(word, word.wordId?.let { statuses[it]?.mastery } ?: 0, isUnknown(word), readings)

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
    val knownWords: Int by lazy { paragraphs.flatten().filter { it.kind == WordKind.WORD }.mapNotNull { it.wordId }.distinct().count(::isKnown) }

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

    /**
     * Whether any of the text is drawn as the grammar this chapter teaches. A
     * lesson-only topic (counting) has nothing to draw, so the pane mustn't promise blue.
     */
    val marksGrammar: Boolean get() = teachingSpans.isNotEmpty()

    /** The forms of [teaches]' title this chapter uses, for the pane to name: だ, not "だ / です", in a chapter with no です. */
    val teachesForms: String by lazy {
        val topic = teaches ?: return@lazy ""
        Lessons.formsUsed(topic, teachingSpans)
    }

    /** The English for [teachesForms], so the pane gives no meaning for a form it didn't name. */
    val teachesMeaning: String by lazy { teaches?.let { Lessons.meaningUsed(it, teachingSpans) }.orEmpty() }

    /** [name] as words, as it's labelled where it first speaks here, else as a plain name. */
    fun label(name: String): List<ReadingWord> =
        speakers.indexOf(name).takeIf { it >= 0 }?.let { labels.getOrNull(it) } ?: Speech.plainLabel(name)

    /** The text as sentences to read aloud. */
    val narration: List<NarrationLine> by lazy { Narration.lines(paragraphs, speakers) }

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
 * A sentence of a chapter you've read: where it's from (The Band 4 · If we win), who says it, its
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
)

/** A grammar topic for the Dictionary tab's Grammar list: whether you've met it, where it's taught, and its page. */
data class GrammarRow(val topic: GrammarTopic, val seen: Boolean, val taughtIn: ChapterEntry?, val pageId: Long, val opensIn: ChapterEntry? = null)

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

/** Numbers for the stats screen. */
data class Stats(
    val today: Long,
    /** Cards waiting on each of the next 30 days: today's queue now, then as each day would open (#752). */
    val forecast: List<Int>,
    /** Answers and right answers on each of the last 30 days, oldest first. */
    val answers: List<Pair<Int, Int>>,
    /** Right and total answers on cards in review, over the last 30 days and ever. */
    val recall30: Pair<Int, Int>,
    val recallAll: Pair<Int, Int>,
    /** N5 to N1, or none until a reading level is picked. */
    val levels: List<LevelStats>,
    val wordsStarted: Int,
    val totalAnswers: Int,
    val studyDays: Int,
)

/** Words of one JLPT level by how far along they are. Each count includes the ones after it. */
data class LevelStats(val label: String, val total: Int, val started: Int, val known: Int, val mastered: Int)

/** N5 to N1: of each level's [counts] words, how many of your [statuses] have started, are known and are mastered. */
internal fun levelStats(levelOf: Map<Long, Int>, counts: Map<Int, Int>, statuses: Map<Long, WordStatus>): List<LevelStats> =
    (5 downTo 1).map { level ->
        val mine = statuses.filter { (id, st) -> levelOf[id] == level && st.state != CardState.NEW && !st.suspended }.values
        LevelStats(
            label = "N$level",
            total = counts[level] ?: 0,
            started = mine.size,
            known = mine.count { it.mastery >= MasteryRules.HIDE_AT },
            mastered = mine.count { it.mastery >= MasteryRules.OFF_AT },
        )
    }

/** The daily reminder. There's no default time: [minuteOfDay] is null until you pick one. */
data class Reminder(val enabled: Boolean, val minuteOfDay: Int?) {
    val time: Int? get() = minuteOfDay?.takeIf { enabled }
}

class BackupException(message: String) : Exception(message)

/**
 * Your progress and the dictionary. There's one per process ([get]), so the
 * app and the reminder receivers never copy the dictionary at the same time
 * or open the progress database twice.
 */
class Repository internal constructor(
    context: Context,
    /** Opens a file in the app's assets; tests hand it a small set of stories in their place. */
    private val asset: (String) -> InputStream = context.applicationContext.assets::open,
    /** Shuffles a sitting and fuzzes intervals; tests seed it so a simulated month runs the same each time. */
    private val random: Random = Random.Default,
) {
    private val appContext = context.applicationContext
    // Opened (and after an update, copied out of the app) when first asked for, so the reminder's
    // receivers, which only read progress, never spend their few seconds copying the dictionary.
    // The app starts it early on a thread of its own ([prepareDictionary]); anything else that asks
    // waits for that one copy to finish, never starts a second.
    private val dictionaries = Dictionary.install(appContext)
    private val dictionaryStarted = AtomicBoolean()

    /** The bundled dictionary: after an update that brings a new one, this waits for it to unpack. */
    val dictionary: Dictionary get() = dictionaries.current()

    /**
     * Copy the dictionary out of the app, if it needs it, and open it, on a thread of its own: on a
     * first run that's done while you go through setup, which never needs it ([levelCounts]), so
     * only finishing setup can wait for it (#468); after an update, the old one serves Home
     * meanwhile (#535). A failure is left for the next to ask to report.
     */
    fun prepareDictionary() {
        if (dictionaryStarted.getAndSet(true)) return
        dictionaries.starting()
        thread(name = "dictionary") { runCatching { dictionaries.current() } }
    }

    private val storiesStarted = AtomicBoolean()

    /**
     * Reads the stories' index and each chapter's needs on threads of their own, as the app starts, so
     * Home's first path finds them read while it was busy with your progress (#710): the index on one and
     * the needs beside it ([StoryPath.parseNeeds]), as one after the other was most of Home's wait (#980).
     * Whoever asks for them first reads them; the other waits for it.
     */
    fun prepareStories() {
        if (storiesStarted.getAndSet(true)) return
        thread(name = "stories") { runCatching { catalog } }
        thread(name = "needs") { runCatching { needs } }
    }

    /** A text file in the app's assets, decoded in one go, which is quicker than through a reader for the stories' larger files. */
    private fun assetText(name: String): String = asset(name).use { it.readBytes().decodeToString() }

    /** Whether an update's new dictionary is still unpacking; [dictionary] waits for it, Home doesn't. */
    fun dictionaryUpdating(): Boolean = dictionaries.updating()
    /** Your progress; internal so tests can check what was saved. */
    internal val store = ProgressStore(context)
    private val wordGraph = WordGraph(store, File(appContext.noBackupFilesDir, "word_graph"))

    // ------------------------------------------------------------ settings

    // Asked for many times a screen, so kept until they're saved or the database is reopened (as a
    // restore or reset does), whichever thread asks.
    private class KeptSettings(val opened: Int, val saves: Int, val settings: StudySettings)
    @Volatile private var keptSettings: KeptSettings? = null
    @Volatile private var settingsSaves = 0

    fun settings(): StudySettings {
        val opened = store.opened
        val saves = settingsSaves
        keptSettings?.takeIf { it.opened == opened && it.saves == saves }?.let { return it.settings }
        return loadSettings().also { keptSettings = KeptSettings(opened, saves, it) }
    }

    private fun loadSettings(): StudySettings {
        val d = StudySettings()
        fun int(key: String, default: Int) = store.getValue(key)?.toIntOrNull() ?: default
        return runCatching {
            StudySettings(
                newPerDay = int("daily_new", d.newPerDay),
                reviewNudge = int("review_nudge", d.reviewNudge),
                reviewCap = int("review_cap", d.reviewCap),
                rolloverHour = int("rollover_hour", d.rolloverHour),
            )
        }.getOrDefault(d)
    }

    fun saveSettings(s: StudySettings) {
        store.writing {
            store.setValues(
                mapOf(
                    "daily_new" to s.newPerDay.toString(),
                    "review_nudge" to s.reviewNudge.toString(),
                    "review_cap" to s.reviewCap.toString(),
                    "rollover_hour" to s.rolloverHour.toString(),
                ),
            )
            settingsSaves++
        }
    }

    private fun ahead(): StudyAhead = StudyAhead(
        daysAhead = store.getValue("days_ahead")?.toIntOrNull() ?: 0,
        day = store.getValue("ahead_day")?.toLongOrNull() ?: 0,
        extraDaysToday = store.getValue("ahead_extra")?.toIntOrNull() ?: 0,
    )

    private fun saveAhead(a: StudyAhead) {
        store.setValues(
            mapOf(
                "days_ahead" to a.daysAhead.toString(),
                "ahead_day" to a.day.toString(),
                "ahead_extra" to a.extraDaysToday.toString(),
            ),
        )
    }

    fun clock(settings: StudySettings = settings()) = StudyClock(rolloverHour = settings.rolloverHour)

    // ------------------------------------------------------------ queue

    private fun limits(settings: StudySettings, clock: StudyClock, now: Long, ahead: StudyAhead = ahead()): DailyLimits {
        val today = clock.dayOf(now)
        return DailyLimits.of(
            settings = settings,
            ahead = ahead,
            clock = clock,
            now = now,
            // Production cards fill what today's new words leave of the daily limit; filled-in words' have their own.
            newIntroducedToday = store.count(
                "SELECT COUNT(*) FROM card WHERE introduced_day = ? AND start_source = 0 AND NOT (direction = ? AND $FILLED)",
                today,
                Direction.PRODUCTION.value,
            ),
            reviewsDoneToday = store.count(
                "SELECT COUNT(*) FROM review_log WHERE day = ? AND state_before = ? AND kind = 0",
                today,
                CardState.REVIEW.value,
            ),
            filledIntroducedToday = filledStarted(today),
        )
    }

    /** Filled-in words' English → Japanese cards first answered on [day]. */
    private fun filledStarted(day: Long) = store.count(
        "SELECT COUNT(*) FROM card WHERE introduced_day = ? AND direction = ? AND $FILLED",
        day,
        Direction.PRODUCTION.value,
    )

    /**
     * What the day's budget leaves for the level's fill ([ReviewBudget.room]), from its [fixed] cards
     * when the day began: kept for the day, so answering cards doesn't bring more in. Only [save]
     * keeps it, so a question about a Study more not yet taken doesn't. Home and the badge read
     * this while a write may be under way, so it's kept only if nothing is writing; the next look
     * keeps it, and nothing can have been answered meanwhile.
     */
    private fun budgetRoom(today: Long, fixed: Int, save: Boolean): Int {
        store.getValue(BUDGET)?.split(':')?.takeIf { it.size == 2 && it[0].toLongOrNull() == today }?.get(1)?.toIntOrNull()?.let { return it }
        return ReviewBudget.room(fixed).also { if (save) store.setValuesIfFree(mapOf(BUDGET to "$today:$it")) }
    }

    /**
     * Today's queue: how many of each kind of card a session shows now ([DailyLimits]), with the
     * reading level's fill held to what's left of the day's review budget ([ReviewBudget], #751).
     */
    private class Plan(
        val limits: DailyLimits,
        /** Reviews due that keep their schedule, and how many of them today's review limit takes. */
        val reviewsDue: Int,
        val reviews: Int,
        val learning: Int,
        /** The learning cards due now or within the learn-ahead window: the ones a sitting would show (#940). */
        val learningNow: Int,
        /** Story words' English → Japanese cards waiting, and how many today's new-word limit takes. */
        val storyWaiting: Int,
        val story: Int,
        /** The fill's first reviews and English → Japanese cards waiting, and what the budget takes of each. */
        val fillWaiting: Int,
        val fillNewWaiting: Int,
        val fill: ReviewBudget.Fill,
        /** The fill's first reviews still to come, due or not, which hold its English → Japanese cards back. */
        val fillLeft: Int,
    ) {
        val queue get() = Queue(story + fill.production, learningNow, reviews + fill.reviews, reviewsDue + fill.reviews)
    }

    private fun plan(settings: StudySettings, clock: StudyClock, now: Long, ahead: StudyAhead = ahead()): Plan {
        // Home asks for the same queue several times (its card, the pace, reviews past the limit, the badge): worked
        // out once for a moment while [onePath] runs (#980).
        val once = pathOnce.get() ?: return planNow(settings, clock, now, ahead)
        val plans = once.plans ?: HashMap<Triple<StudySettings, Long, StudyAhead>, Plan>().also { once.plans = it }
        return plans.getOrPut(Triple(settings, now, ahead)) { planNow(settings, clock, now, ahead) }
    }

    private fun planNow(settings: StudySettings, clock: StudyClock, now: Long, ahead: StudyAhead): Plan {
        val today = clock.dayOf(now)
        val limits = limits(settings, clock, now, ahead)
        fun reviewsDue(fill: Boolean) = store.count(
            "SELECT COUNT(*) FROM card WHERE state = ? AND $REVIEW_DUE AND ${reviewsOf(fill)}",
            CardState.REVIEW.value,
            *reviewDueArgs(limits).toTypedArray(),
        )
        val due = reviewsDue(false)
        val reviews = minOf(limits.reviews, due)
        val learning = store.count(
            "SELECT COUNT(*) FROM card WHERE state IN (?, ?) AND suspended = 0",
            CardState.LEARNING.value,
            CardState.RELEARNING.value,
        )
        val learningNow = store.count(
            "SELECT COUNT(*) FROM card WHERE state IN (?, ?) AND suspended = 0 AND due_at <= ?",
            CardState.LEARNING.value,
            CardState.RELEARNING.value,
            now + StudySession.LEARN_AHEAD_MILLIS,
        )
        // New words come from the story path, so only unlocked production cards wait here.
        fun newWaiting(filled: Boolean) = store.count(
            "SELECT COUNT(*) FROM card WHERE ${newProduction(filled)}",
            CardState.NEW.value,
            Direction.PRODUCTION.value,
            limits.newDueBefore,
        )
        val storyWaiting = newWaiting(false)
        val story = minOf(limits.newCards, storyWaiting)
        val fillWaiting = reviewsDue(true)
        val fillNewWaiting = newWaiting(true)
        val fillLeft = store.count("SELECT COUNT(*) FROM card WHERE ${reviewsOf(fill = true)}")
        // Each Study more today adds a day's budget, as it adds a day's new cards.
        val room = budgetRoom(today, reviews + learning + story, save = ahead == ahead()) + ReviewBudget.PER_DAY * ahead.extraOn(today)
        val filledDone = filledStarted(today)
        val fill = ReviewBudget.fill(
            room = room,
            reviewsWaiting = fillWaiting,
            reviewsDone = store.fillAnswered(today),
            productionWaiting = fillNewWaiting,
            productionDone = filledDone,
            productionCap = ReviewBudget.productionCap(fillLeft, limits.filledNewCards + filledDone),
            reviewsLeft = limits.reviews - reviews,
        )
        return Plan(limits, due, reviews, learning, learningNow, storyWaiting, story, fillWaiting, fillNewWaiting, fill, fillLeft)
    }

    fun session(now: Long): StudySession {
        val settings = settings()
        val clock = clock(settings)
        val plan = plan(settings, clock, now)
        val limits = plan.limits
        val learning = store.cards(
            "state IN (?, ?) AND suspended = 0",
            arrayOf(CardState.LEARNING.value.toString(), CardState.RELEARNING.value.toString()),
            "due_at",
        )
        // The level fill's first reviews only take what the day's budget gives it ([plan]).
        fun reviews(fill: Boolean, limit: Int) = store.cards(
            "state = ? AND $REVIEW_DUE AND ${reviewsOf(fill)}",
            arrayOf(CardState.REVIEW.value.toString(), *reviewDueArgs(limits).map(Long::toString).toTypedArray()),
            "due_at, id",
            limit,
        )
        val reviews = reviews(false, plan.reviews) + reviews(true, plan.fill.reviews)
        // New words come from the story path, not reviews; only unlocked production cards are new here,
        // filled-in words' under their own cap and the budget.
        fun newWords(filled: Boolean, limit: Int) = store.cards(
            newProduction(filled),
            arrayOf(CardState.NEW.value.toString(), Direction.PRODUCTION.value.toString(), limits.newDueBefore.toString()),
            "sort_key, id",
            limit,
        )
        val newWords = newWords(false, plan.story) + newWords(true, plan.fill.production)
        return StudySession(reviews, newWords, learning, random = random)
    }

    /**
     * The new words you've started today, against the daily limit,
     * and the cards a review session would show now. Words marked known,
     * imported or filled in by level don't count against the limit.
     */
    fun pace(now: Long): Pace {
        val settings = settings()
        val clock = clock(settings)
        val today = clock.dayOf(now)
        return Pace(
            newToday = store.count(
                "SELECT COUNT(*) FROM card WHERE introduced_day = ? AND start_source = 0 AND direction != ?",
                today,
                Direction.PRODUCTION.value,
            ),
            limit = settings.newPerDay,
            reviewsDue = queue(settings, clock, now).total,
            reviewNudge = settings.reviewNudge,
        )
    }

    fun endOfToday(now: Long): Long {
        val clock = clock()
        return clock.startOf(clock.dayOf(now) + 1)
    }

    // ------------------------------------------------------------ answers

    fun progress(wordId: Long): WordProgress = store.progress(wordId)

    fun answer(card: Card, correct: Boolean, now: Long): Pair<Answer, Undo> = store.writing {
        val settings = settings()
        val reviewer = Reviewer(Fsrs(), clock(settings))
        val before = store.progress(card.wordId)
        // A filled word's first answer, while it's still the fill's, settles it: Right, it's known and leaves
        // reviews; Wrong, an ordinary card (#793). One a chapter made ordinary first is answered as one.
        val row = store.fillRow(card.wordId)
        val first = card.direction == Direction.RECOGNITION && card.startSource == StartSource.LEVEL && row?.answered == null
        val filled = first && row == null
        save(card, before, reviewer.answer(card, before, correct, now, random, filled), reviewer, now, first, row)
    }

    /** Saves [answer]; [first] says it was a filled word's first answer ([ProgressStore.answerFirst]), its row [fillBefore]. */
    private fun save(
        card: Card,
        before: WordProgress,
        answer: Answer,
        reviewer: Reviewer,
        now: Long,
        first: Boolean = false,
        fillBefore: ProgressStore.FillRow? = null,
    ): Pair<Answer, Undo> =
        store.transaction { db ->
            store.updateCard(db, answer.card)
            store.saveProgress(db, answer.progress)
            val logId = store.insertLog(db, answer.log)
            if (first) store.answerFirst(db, card.wordId, FillStatus.answered(answer.log.correct), answer.log.day)
            val production = if (answer.unlockedProduction) {
                store.insertNewCard(db, card.wordId, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                    .takeIf { it > 0 }
            } else {
                null
            }
            answer to Undo(card, before, logId, production, first, fillBefore)
        }

    /** First sight of a word you don't know yet: start learning it, ungraded. */
    private fun introduce(card: Card, now: Long) {
        val reviewer = Reviewer(Fsrs(), clock(settings()))
        store.transaction { db -> store.updateCard(db, reviewer.introduce(card, now)) }
    }

    /** Mark a word you already know at [mastery]. */
    private fun markKnown(card: Card, mastery: Int, now: Long) {
        store.writing {
            val settings = settings()
            val reviewer = Reviewer(Fsrs(), clock(settings))
            val before = store.progress(card.wordId)
            val known = reviewer.markKnown(card, before, mastery, now, random)
            store.transaction { db ->
                store.updateCard(db, known.card)
                store.saveProgress(db, known.progress)
                store.insertLog(db, known.log)
                if (known.unlockedProduction) {
                    store.insertNewCard(db, card.wordId, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                }
            }
        }
    }

    fun undo(undo: Undo) {
        store.transaction { db ->
            store.updateCard(db, undo.cardBefore)
            store.saveProgress(db, undo.progressBefore)
            store.deleteLog(db, undo.logId)
            undo.productionCardId?.let { store.deleteCard(db, it) }
            if (undo.firstFill) store.unanswerFirst(db, undo.cardBefore.wordId, undo.fillBefore)
        }
    }

    fun studyMore(now: Long) {
        store.writing {
            val clock = clock()
            saveAhead(ahead().studyMore(clock.dayOf(now)))
        }
    }

    /** Whether one more "Study more" would leave any English → Japanese cards to review. */
    fun studyMoreAddsProduction(now: Long): Boolean {
        val settings = settings()
        val clock = clock(settings)
        // Only unlocked production cards are new in reviews.
        return queue(settings, clock, now, ahead().studyMore(clock.dayOf(now))).newCards > 0
    }

    // ------------------------------------------------------------ dictionary

    fun wordStatuses(): Map<Long, WordStatus> = store.wordStatuses()

    fun wordDetail(wordId: Long): WordDetail? {
        val word = dictionary.word(wordId) ?: return null
        val names = dictionary.partOfSpeechNames()
        return WordDetail(
            word = word,
            forms = dictionary.forms(wordId),
            partsOfSpeech = word.senses.map { sense -> sense.partsOfSpeech.joinToString(", ") { PartOfSpeech.plain(it, names[it]) } },
            cards = store.cards("word_id = ?", arrayOf(wordId.toString()), "direction"),
            mastery = store.progress(wordId).mastery,
            suspended = store.isSuspended(wordId),
            history = store.logs(wordId),
            kanji = kanjiIn(word),
            stories = storyUses(wordId),
        )
    }

    /** Words in the chapters you've read: you've met them in a story. */
    fun wordsMet(): Set<Long> {
        val read = savedPath().filterValues { it.readAt != null }.keys
        return read.flatMapTo(HashSet()) { id -> needs[id]?.words.orEmpty().mapNotNull { it.wordId } }
    }

    /** Up to [limit] sentences with [wordId], one from each chapter you've read that has it, the last read first. */
    private fun storyUses(wordId: Long, limit: Int = 3): List<StoryUse> {
        val saved = savedPath()
        return catalog.chapters
            .mapNotNull { (series, chapter) ->
                val story = saved[chapter.story.id]?.takeIf { it.readAt != null } ?: return@mapNotNull null
                val has = needs[chapter.story.id]?.words?.any { it.wordId == wordId } == true
                if (has) Triple(series, chapter, story) else null
            }
            .sortedByDescending { it.third.readAt }
            .asSequence()
            // A chapter's text is read only for the few shown.
            .mapNotNull { (series, chapter, row) -> withText(row)?.let { storyUse(series, chapter, it, wordId) } }
            .take(limit)
            .toList()
    }

    /** The first sentence of [story] with [wordId]. */
    private fun storyUse(series: PathSeries, chapter: Chapter, story: SavedStory, wordId: Long): StoryUse? {
        val paragraphs = paragraphs(story)
        val p = paragraphs.indexOfFirst { words -> words.any { it.wordId == wordId } }.takeIf { it >= 0 } ?: return null
        val i = paragraphs[p].indexOfFirst { it.wordId == wordId }
        // Only its text is needed, not its words' entries or progress.
        val reading = StoryReading(story, paragraphs, Speech.speakers(story.body), emptyMap(), emptyMap())
        val sentence = reading.sentence(p, i) ?: return null
        val line = Narration.lineOf(reading.narration, p, i)
        return StoryUse(
            series = series,
            chapter = chapter,
            storyId = story.id,
            paragraph = p,
            index = i,
            words = paragraphs[p].slice(sentence.words),
            marked = sentence.words.filter { paragraphs[p][it].wordId == wordId }.map { it - sentence.words.first }.toSet(),
            speaker = reading.speakers.getOrNull(p),
            translation = sentence.translation,
            line = line?.let(reading.narration::get),
            clip = line?.let { clips(story, reading.narration).getOrNull(it) },
        )
    }

    /** The card mastery follows. */
    private fun recognitionCard(wordId: Long): Card? =
        store.cards(
            "word_id = ? AND direction = ?",
            arrayOf(wordId.toString(), Direction.RECOGNITION.value.toString()),
            "id",
        ).firstOrNull()

    /** Mark a word as known at [mastery], starting it if needed. */
    private fun markKnown(wordId: Long, mastery: Int, now: Long) {
        store.writing {
            store.transaction { db ->
                store.setSuspended(db, wordId, false)
                if (recognitionCard(wordId) == null) {
                    store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
                }
            }
            markKnown(recognitionCard(wordId) ?: return, mastery, now)
        }
    }

    /** Whether [card] is still as stored and its word isn't suspended, e.g. after a look at the word's page mid-review. */
    fun unchanged(card: Card): Boolean = !store.isSuspended(card.wordId) && store.card(card.id) == card

    /** Forget a word: its cards, mastery and history. */
    fun reset(wordId: Long) {
        store.transaction { db -> store.deleteWord(db, wordId) }
    }

    fun setSuspended(wordId: Long, suspended: Boolean) {
        store.transaction { db ->
            if (suspended && recognitionCard(wordId) == null) {
                // Suspension lives on the card, so an unstarted word gets one.
                store.insertNewCard(db, wordId, Direction.RECOGNITION, 0, suspended = true)
            }
            store.setSuspended(db, wordId, suspended)
            if (!suspended) {
                // An unstarted word goes back to having no card.
                val card = recognitionCard(wordId)
                if (card != null && card.state == CardState.NEW && card.reps == 0) store.deleteCard(db, card.id)
            }
        }
    }

    // ------------------------------------------------------------ kanji

    /** The kanji in a word's spelling, in order; none for a word shown in kana. */
    fun kanjiIn(word: Word): List<Kanji> =
        if (word.showsKanji) dictionary.kanji(Kanjis.inText(word.display)) else emptyList()

    fun kanjiDetail(literal: String): KanjiDetail? {
        val kanji = dictionary.kanji(literal) ?: return null
        // Words you've started and not set aside that are written with it.
        val started = store.wordStatuses().filter { (_, st) -> st.state != CardState.NEW && !st.suspended }
        val mine = dictionary.kanjiSpellings(started.keys).mapNotNull { (id, segments) ->
            Kanjis.inWord(segments).firstOrNull { it.kanji == literal }?.let { id to it }
        }
        val entries = dictionary.entries(mine.map { it.first }).associateBy { it.id }
        val met = wordsMet()
        val yourWords = mine.mapNotNull { (id, use) ->
            val entry = entries[id] ?: return@mapNotNull null
            val reading = use.reading?.let { Kanjis.dictionaryReading(kanji, it, use.after) ?: it }
            KanjiWordRow(entry, started.getValue(id).mastery, reading, met = id in met)
        }.sortedByDescending { it.mastery }
        val yours = yourWords.mapTo(HashSet()) { it.entry.id }
        return KanjiDetail(
            kanji = kanji,
            yourWords = yourWords,
            moreWords = dictionary.wordsWithKanji(literal, MORE_WORDS + yours.size).filter { it.id !in yours }.take(MORE_WORDS),
            readingsMet = yourWords.mapNotNullTo(HashSet()) { it.reading },
        )
    }

    // ------------------------------------------------------------ renshuu

    /** What importing [terms] would change. */
    fun renshuuPlan(terms: List<RenshuuTerm>): ImportPlan {
        val ids = dictionary.wordIds()
        val local = store.wordStatuses().mapValues { (_, s) ->
            LocalWord(s.mastery, started = s.state != CardState.NEW, suspended = s.suspended)
        }
        return RenshuuImport.plan(terms, { it in ids }, local)
    }

    /** Mark each word known at its mastery, in one transaction. */
    fun importMastery(updates: Map<Long, Int>, now: Long) {
        val settings = settings()
        val reviewer = Reviewer(Fsrs(), clock(settings))
        store.transaction { db ->
            for ((wordId, mastery) in updates) {
                if (recognitionCard(wordId) == null) {
                    store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
                }
                val card = recognitionCard(wordId) ?: continue
                val known = reviewer.markKnown(card, store.progress(wordId), mastery, now, random, StartSource.IMPORT)
                store.updateCard(db, known.card)
                store.saveProgress(db, known.progress)
                store.insertLog(db, known.log)
                if (known.unlockedProduction) {
                    store.insertNewCard(db, wordId, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                }
            }
        }
    }

    // ------------------------------------------------------------ stories

    /** How the story reader sets text, chosen in its own settings menu. */
    fun readerStyle(): ReaderStyle {
        val default = ReaderStyle()
        return ReaderStyle(
            size = store.getValue("story_text_size")?.toIntOrNull()?.takeIf { it in ReaderStyle.SIZES } ?: default.size,
            font = ReaderFont.entries.firstOrNull { it.name == store.getValue("story_font") } ?: default.font,
            vertical = store.getValue("story_vertical") == "1" && verticalAllowed(),
        )
    }

    fun setReaderStyle(style: ReaderStyle) {
        store.setValues(
            mapOf(
                "story_text_size" to style.size.toString(),
                "story_font" to style.font.name,
                "story_vertical" to if (style.vertical) "1" else "0",
            ),
        )
    }

    fun speechSettings(): SpeechSettings {
        val default = SpeechSettings()
        return SpeechSettings(
            rate = store.getValue("speech_rate")?.toFloatOrNull()?.takeIf { it in SpeechSettings.RATES } ?: default.rate,
        )
    }

    fun setSpeechSettings(settings: SpeechSettings) {
        store.setValues(mapOf("speech_rate" to settings.rate.toString()))
    }

    /** The stories' cast with their voices, in the order the stories meet them, so each keeps theirs as stories are added. */
    fun castVoices(): List<Pair<String, CastVoice>> = catalog.cast.mapNotNull { m -> m.voice?.let { m.name to it } }

    /** Saved chapter or grammar page [id], with its text from the bundled stories. */
    fun story(id: Long): SavedStory? = store.row(id)?.let(::withText)

    /** Words you've started, or suspended to leave alone, count as known while reading. */
    private fun known(statuses: Map<Long, WordStatus>): (Long) -> Boolean = { id ->
        statuses[id].let { StoryPath.started(it?.state, it?.suspended == true) }
    }

    /**
     * Marks chapter [id] read. A topic whose lesson you read before a chapter you haven't finished, and
     * met here first, is now met here ([GrammarFirst.moved]).
     */
    fun markStoryRead(id: Long, now: Long) {
        store.writing {
            val story = store.row(id)
            val first = grammarFirst()
            val uses = story?.let { needs[it.pathId] }
            if (story != null && uses != null && first.isNotEmpty()) {
                val topics = uses.grammar.mapNotNull { catalog.topicOf(it)?.id }.toSet()
                // Only the chapters those topics were met before can matter.
                val read = store.pathRows(topics.mapNotNull { first[it] }.toSet()).filterValues { it.readAt != null }.keys
                val moved = GrammarFirst.moved(first, story.pathId, topics, read)
                if (moved != first) store.setValues(mapOf(GRAMMAR_FIRST to GrammarFirst.format(moved)))
            }
            store.markStoryRead(id, now)
        }
    }

    /**
     * A chapter or a grammar page, read into words. A grammar page opened before chapter [before] (a saved
     * story id) leads with that chapter's line for its topic in place of its own first ([leadLine]).
     */
    fun readStory(id: Long, before: Long? = null): StoryReading? {
        val page = story(id) ?: return null
        val topic = topicOfPage(page)
        // Before a chapter, only that chapter's row is needed: the page has no "From your stories" then.
        val saved = when {
            topic == null -> emptyMap()
            before != null -> store.row(before)?.let { mapOf(it.pathId to it) }.orEmpty()
            else -> savedPath()
        }
        val lead = topic?.let { leadLine(it, before, saved) }
        // The lead line, with its speaker, English and clip, stands in for the page's first.
        val story = if (lead == null) page else page.copy(translations = listOf(lead.line.english.orEmpty()) + page.translations.drop(1))
        val paragraphs = paragraphs(page).let { if (lead == null) it else listOf(lead.line.words) + it.drop(1) }
        val runs = topic?.let { text(Lessons.runsId(it)) }.orEmpty()
        // Not before a chapter, where the page has none; never the line it leads with.
        val fromStories = if (before != null) emptyList() else topic?.let { storyLines(it, lead, saved) }.orEmpty()
        val extra = runs + fromStories.map { it.words }
        val ids = (paragraphs + extra).flatten().mapNotNull { it.wordId }.toSet()
        val statuses = store.wordStatuses()
        val kana = kanaState()
        val warmUp = isWarmUp(story)
        val notes = notes(story, paragraphs, kana)
        return StoryReading(
            story = story,
            paragraphs = paragraphs,
            speakers = Speech.speakers(story.body).let { if (lead == null) it else listOf(lead.line.speaker) + it.drop(1) },
            labels = labels(page.pathId, page.body).let { if (lead == null) it else listOf(lead.line.label) + it.drop(1) },
            words = dictionary.words(ids).let { if (warmUp) warmUpWords(story, paragraphs, it) else it },
            statuses = statuses,
            lesson = topic,
            notes = notes.first,
            kanaNotes = notes.second,
            noteRuns = chapterOf(story)?.let { text(Lessons.notesId(it)) }.orEmpty(),
            lessons = lessons(),
            extra = extra,
            fromStories = fromStories,
            teaches = if (story.readAt != null) null else shownIn(story),
            warmUp = warmUp,
            // A warm-up is the first read of kana met minutes before, so it keeps romaji over every one.
            unreadKana = if (warmUp) KanaCourse.units.map { it.text }.toSet() else kana.unread,
            unclearKana = kana.unclear,
            verticalAllowed = verticalAllowed(kana),
            names = (paragraphs + extra).flatten().filter { it.kind == WordKind.NAME }.map { it.surface }.distinct()
                .mapNotNull { name -> catalog.nameGloss(name)?.let { name to it } }.toMap(),
            metReadings = store.metReadings(ids),
        ).let { r -> r.copy(clips = clips(story, r.narration).mapIndexed { i, clip -> if (lead != null && r.narration[i].p == 0) lead.line.clip else clip }) }
    }

    /** The grammar topic chapter [story] shows as new on a first reading ([GrammarFirst.shownIn]). */
    private fun shownIn(story: StoryRef): GrammarTopic? {
        val first = grammarFirst()
        val uses = needs[story.pathId] ?: return null
        val topics = uses.grammar.mapNotNull { catalog.topicOf(it)?.id }.distinct() + listOfNotNull(catalog.chapter(story.pathId)?.second?.topic)
        val read = store.pathRows(topics.mapNotNull { first[it] }.toSet()).filterValues { it.readAt != null }.keys
        return catalog.teaches(story.pathId, emptySet(), grammarKnewBefore(), GrammarFirst.shownIn(first, story.pathId, topics, read))
    }

    /** A line a lesson leads with: where it's from, and the line as "From your stories" shows one. */
    private class Lead(val chapter: String, val p: Int, val words: IntRange, val line: StoryLine)

    /**
     * The line [topic]'s lesson leads with in place of its page's first (#534): before chapter [before],
     * that chapter's ([StepNeeds.leads]); opened any other time, the line from the chapter you met it in
     * ([GrammarFirst]). Null for the page's own: from the Grammar list before you've met it, for a
     * topic met by your level, or for a word topic, which no line uses.
     */
    private fun leadLine(topic: GrammarTopic, before: Long?, saved: Map<String, StoryRow>): Lead? {
        val chapter = if (before != null) saved.values.firstOrNull()?.pathId else grammarFirst()[topic.id]
        val at = chapter?.let { needs[it]?.leads?.get(topic.id) } ?: return null
        return storyLine(saved, chapter, at.p, at.words)?.let { Lead(chapter, at.p, at.words, it) }
    }

    /** Kana's recordings, which come with the app, by file name. */
    private val bundledClips: Set<String> by lazy { appContext.assets.list(Recordings.DIR).orEmpty().toSet() }

    /**
     * Each of [lines]' recording, when it has a voice to be recorded in: in
     * its story's narrator's voice, and each of the cast's own, played at its
     * voice's gain. It's downloaded when wanted, and a line not recorded yet
     * is read by the phone.
     */
    private fun clips(story: StoryRef, lines: List<NarrationLine>): List<Recording?> {
        val narrator = catalog.chapter(story.pathId)?.first?.narrator
        val voices = catalog.voices
        return Recordings.clips(lines, voices, catalog.cast.associateBy { it.name }, narrator).map { clip ->
            clip?.let { (key, voice) -> Recording(Recordings.file(key), voices.gains[voice]?.toFloat() ?: 0f) }
        }
    }

    /** The bundled chapter [story] was saved from, with its text, if it's one. */
    private fun chapterOf(story: StoryRef): PathStory? = chapterTexts[story.pathId]

    /** The bundled chapters' text, read a story at a time as they're wanted (#710). */
    private val chapterTexts = ChapterTexts({ catalog }) { file ->
        try {
            assetText("stories/text/$file")
        } catch (_: java.io.FileNotFoundException) {
            null
        }
    }

    /** The bundled chapter or grammar page [id], with its text. */
    private fun bundled(id: String): PathStory? = catalog.topicOfPage(id)?.page ?: chapterTexts[id]

    /** [row] with the text of the bundled chapter or grammar page it was saved for; null for one the app no longer has. */
    private fun withText(row: StoryRow): SavedStory? =
        bundled(row.pathId)?.let { SavedStory(row.id, row.pathId, it.title, it.body, it.translations, row.readAt) }

    /** A warm-up's [words], each with the sense its lines use where the chapter pins one ([StorySenses.inWarmUp]). */
    private fun warmUpWords(story: StoryRef, paragraphs: List<List<ReadingWord>>, words: Map<Long, Word>): Map<Long, Word> {
        val pins = StorySenses.inWarmUp(chapterOf(story)?.senses.orEmpty(), paragraphs)
        return words.mapValues { (id, word) -> pins[id]?.let { word.copy(storySenseIndex = it, storyGloss = null) } ?: word }
    }

    /**
     * A chapter's notes, each shown from the end of the paragraph before it; two after one paragraph share its marker.
     * Then its kana notes ([KanaNotes]), after the paragraph each kana first comes in, with the `kana_notes`
     * value to save for them, or null when it's already right. A read: [saveKanaNotes] writes it when the chapter opens.
     */
    private fun notes(story: StoryRef, paragraphs: List<List<ReadingWord>>, kana: KanaState): Pair<Map<Int, List<List<LessonPiece>>>, KanaNotesSave?> {
        val chapter = chapterOf(story) ?: return emptyMap<Int, List<List<LessonPiece>>>() to null
        val own = chapter.notes.zip(Lessons.notes(chapter)).groupBy({ it.first.before - 1 }, { it.second })
        val saved = store.getValue(KANA_NOTES)
        // Unset before kana notes came in: the chapters already read had their chance to show them.
        val shown = saved?.let(KanaNotes::parse) ?: run {
            val read = store.pathRows().values.filter { it.readAt != null }.sortedBy { it.readAt }
                .asSequence().mapNotNull { s -> chapterOf(s)?.let { s to it } }
            val text = texts.once()
            // A sequence: the pass stops as soon as it can, and only the chapters it reaches are parsed.
            KanaNotes.shownBefore(read.map { (s, c) -> Triple(c.id, text(s.pathId), c.notes.map { n -> n.text }) }, kana.unclear)
        }
        val picked = KanaNotes.pick(paragraphs, kana.unclear, shown, chapter.id, chapter.notes.map { it.text })
        val toSave = if (saved == null || picked.any { it.note.id !in shown }) {
            KanaNotesSave(from = saved, to = KanaNotes.format(shown + picked.associate { it.note.id to chapter.id }))
        } else null
        val added = picked.filter { it.text != null }.groupBy({ it.p }, { listOf<LessonPiece>(LessonPiece.English(it.text!!)) })
        return (own.keys + added.keys).associateWith { own[it].orEmpty() + added[it].orEmpty() } to toSave
    }

    /** Saves the kana notes [StoryReading.kanaNotes] says an opened chapter showed, so later chapters don't repeat them. */
    fun saveKanaNotes(save: KanaNotesSave) {
        // Only if the value is still the one the reading was worked out from, so a restore in between isn't overwritten.
        store.writing { if (store.getValue(KANA_NOTES) == save.from) store.setValues(mapOf(KANA_NOTES to save.to)) }
    }

    private val texts = StoryTexts { file -> assetText("stories/read/$file") }

    /** [story]'s paragraphs of words. */
    private fun paragraphs(story: StoryRef): List<List<ReadingWord>> = text(story.pathId)

    /** Page [pathId]'s speakers in its [body] as words, a paragraph each ([Speech.labels]). */
    private fun labels(pathId: String, body: String): List<List<ReadingWord>?> = Speech.labels(body, text(Speech.labelsId(pathId)))

    /** The paragraphs of words the story tools read for [id]: a page, or a grammar page's runs. */
    private fun text(id: String): List<List<ReadingWord>> = texts[id]

    /** Where each grammar topic is used in the chapters, worked out by the story tools (core [TopicLines]). */
    private val topicLines by lazy {
        TopicLines.parse(assetText("stories/lines.json"))
    }

    /**
     * A few lines using [topic] in the chapters you've read, the chapter read last first, as core
     * [TopicLines.pick] picks them, [leaving] out the line its lesson leads with.
     */
    private fun storyLines(topic: GrammarTopic, leaving: Lead?, saved: Map<String, StoryRow>): List<StoryLine> {
        val readAt = saved.mapNotNull { (id, story) -> story.readAt?.let { id to it } }.toMap()
        val lines = topicLines[topic.id].orEmpty().filterNot { leaving != null && it.chapter == leaving.chapter && it.p == leaving.p && it.words == leaving.words }
        return TopicLines.pick(lines, readAt, topic.points.size).mapNotNull { storyLine(saved, it.chapter, it.p, it.words) }
    }

    /**
     * Words [range] of paragraph [p] of chapter [chapterId], one sentence, as a lesson shows it: its grammar
     * spans counted from its first word, its speaker, English and clip. Null when the chapter isn't in [saved].
     */
    private fun storyLine(saved: Map<String, StoryRow>, chapterId: String, p: Int, range: IntRange): StoryLine? {
        val row = saved[chapterId] ?: return null
        val chapter = catalog.chapter(chapterId) ?: return null
        val story = withText(row) ?: return null
        val paragraphs = paragraphs(story)
        val words = paragraphs.getOrNull(p) ?: return null
        val narration = Narration.lines(paragraphs, Speech.speakers(story.body)).firstOrNull { it.p == p && it.words == range } ?: return null
        val sentence = paragraphs.take(p).sumOf { sentenceRanges(it).size } + sentenceRanges(words).indexOf(range)
        val start = range.first
        val end = range.last - start
        return StoryLine(
            chapter = chapter.let { (series, c) -> "${series.title} ${c.number} · ${c.story.title}" },
            speaker = narration.speaker,
            label = labels(story.pathId, story.body).getOrNull(p),
            words = range.map { i ->
                val w = words[i]
                w.copy(grammar = w.grammar.map { it.copy(first = (it.first - start).coerceIn(0, end), last = (it.last - start).coerceIn(0, end)) })
            },
            english = story.translations.getOrNull(sentence),
            text = narration.text,
            clip = clips(story, listOf(narration)).single(),
        )
    }

    /** Each grammar point's topic page, saved when the path was. */
    private fun lessons(): Map<String, Long> {
        val saved = store.pathRows()
        return catalog.grammar.flatMap { t -> saved[t.page.id]?.id?.let { id -> t.points.map { it to id } }.orEmpty() }.toMap()
    }

    /** The grammar topic whose page [story] is, if it's one. */
    fun topicOfPage(story: StoryRef): GrammarTopic? = catalog.topicOfPage(story.pathId)

    // ------------------------------------------------------------ story path

    /** The stories and grammar topics that come with the app. */
    private val catalog by lazy {
        StoryPath.parse(assetText("stories/path.json"))
    }

    /**
     * What each chapter asks of you, by its id. The story tools work it out
     * when the stories change (core StoryTools), so the app doesn't read every chapter.
     */
    private val needs: Map<String, StepNeeds> by lazy {
        StoryPath.parseNeeds(asset("stories/needs.bin").use { it.readBytes() }) { catalog }
    }
    @Volatile private var pathSynced = false

    /** Where each topic is first met, by topic id: the chapters that bring it in on their own story's walk, in path order. */
    private val introductions: Map<String, List<String>> by lazy { catalog.introductions(needs) }

    /** The topic each chapter brings in on its own story's walk, by chapter id. */
    private val introduces: Map<String, String> by lazy {
        introductions.flatMap { (topic, ids) -> ids.map { it to topic } }.toMap()
    }

    /**
     * For each topic, the open, unread chapters of [chapters] (in path order) whose only missing topic it is
     * ([StoryPath.lessonChapters]): reading one brings it in, lesson first.
     */
    private fun lessonChapters(chapters: List<ChapterEntry>): Map<String, List<ChapterEntry>> =
        StoryPath.lessonChapters(chapters.filter { !it.read && !it.warmUp && it.waitsFor == 0 }) { it.gap }

    /** The chapters that bring in [topic] on their own story's walk, in path order. */
    private fun introducing(topic: String, chapters: List<ChapterEntry>): List<ChapterEntry> {
        val ids = introductions[topic].orEmpty()
        return ids.mapNotNull { id -> chapters.firstOrNull { it.chapter.story.id == id } }
    }

    /** [introducing], from [byId]: each chapter by its id, the first in path order where a story lists another's ([firstById]). */
    private fun introducing(topic: String, byId: Map<String, ChapterEntry>): List<ChapterEntry> =
        introductions[topic].orEmpty().mapNotNull { byId[it] }

    /** [chapters] by id, each the first with it in path order, as [introducing] finds them; for every topic at once. */
    private fun firstById(chapters: List<ChapterEntry>): Map<String, ChapterEntry> =
        HashMap<String, ChapterEntry>(chapters.size * 2).apply { for (c in chapters) putIfAbsent(c.chapter.story.id, c) }

    /** How the stories first write each word, for a card or list to head it the same way ([Headword.shown]). */
    private val storySpellings: Map<Long, String> by lazy { Headword.storySpellings(catalog, needs) }

    fun storySpelling(wordId: Long): String? = storySpellings[wordId]

    /**
     * What heads [word] outside the reader: ついに as the stories write it, not the dictionary's 遂に, and
     * 運転(する) once you've met it as a verb ([metAsVerb], from [wordsMetAsVerb]; #808).
     */
    fun headword(word: Word, metAsVerb: Set<Long> = emptySet()): String =
        Headword.shown(storySpelling(word.id), word.display, metAsVerb = word.id in metAsVerb)

    /** The nouns each chapter uses as a verb with する (stories/verbs.json, [SuruVerbs]); none if the build has no list. */
    private val suruVerbs: Map<String, Set<Long>> by lazy {
        runCatching { assetText("stories/verbs.json") }.getOrNull()?.let(SuruVerbs::parse).orEmpty()
    }

    /** Nouns you've met as a verb with する in a chapter you've read (運転する), so cards head them 運転(する). */
    fun wordsMetAsVerb(): Set<Long> {
        val read = savedPath().filterValues { it.readAt != null }.keys
        return read.flatMapTo(HashSet()) { suruVerbs[it].orEmpty() }
    }

    // The saved chapters and the path, kept while [onePath] runs on this thread.
    private class PathOnce {
        var saved: Map<String, StoryRow>? = null
        var path: List<SeriesEntry>? = null
        var gateCount: Int? = null
        var cards: WordCards? = null
        var plans: MutableMap<Triple<StudySettings, Long, StudyAhead>, Plan>? = null
    }
    private val pathOnce = ThreadLocal<PathOnce>()

    /**
     * [block], with the story path worked out at most once however often it's asked for: for a screen
     * that asks several things of it. Only for reading, as anything [block] saves won't show in the path.
     */
    fun <T> onePath(block: () -> T): T {
        if (pathOnce.get() != null) return block()
        pathOnce.set(PathOnce())
        try {
            return block()
        } finally {
            pathOnce.remove()
        }
    }

    /** Saves the chapters and grammar pages on first use, so they can be opened like any story. */
    private fun savedPath(): Map<String, StoryRow> {
        val once: PathOnce? = pathOnce.get()
        once?.saved?.let { return it }
        if (!pathSynced) store.writing {
            if (pathSynced) return@writing
            val stories = catalog.chapters.map { it.second.story } + catalog.grammar.map { it.page }
            store.syncPathStories(stories.associate { it.id to it.title })
            store.backfillReadings(::readingsIn)
            val respread = clock().let { c -> store.respreadLevelFill(c.dayOf(System.currentTimeMillis()), c::startOf) { dictionary.freqRanks() } }
            // Cards read and queues worked out before the spread moved them would be from before it.
            if (respread) once?.apply { cards = null; plans = null }
            pathSynced = true
        }
        return store.pathRows().also { once?.saved = it }
    }

    /**
     * Every word's recognition card ([ProgressStore.wordCards]), read once while [onePath] runs: Home, the
     * path's start and its gaps each want them, and reading them was a large part of a long-time learner's
     * cold start (#980). Only for reading, as [onePath] is.
     */
    private fun wordCards(): WordCards {
        val once = pathOnce.get() ?: return store.wordCards()
        return once.cards ?: store.wordCards().also { once.cards = it }
    }

    /** What you know, for working out what's left of a step to learn ([gap]) and whether a library story opens ([readsInOrder]). */
    private inner class Learner {
        private val statuses = wordCards().statuses
        private val isKnown = KnownWords(known(statuses))
        private val grammar = seenGrammar()
        private val gateOpen = grammarGateOpen(catalog.grammar, grammar) { countGate(statuses) }

        /** What's left of a step to learn: words you haven't started, and grammar you haven't seen. */
        fun gap(needs: StepNeeds): StepGap = StoryPath.gap(needs, isKnown, grammar, catalog, gateOpen)

        /** Whether [steps] read in order each open as you reach them ([StoryPath.readsInOrder]). */
        fun readsInOrder(steps: List<StepNeeds>): Boolean = StoryPath.readsInOrder(steps, isKnown, grammar, catalog, gateOpen)
    }

    /** The most common N5 words, by id: read only once the count of them is wanted. */
    private val commonWords: LongArray by lazy {
        parseCommonWords(assetText("stories/common.json"))
    }

    private val commonSet: Set<Long> by lazy { commonWords.toHashSet() }

    private fun countGate(statuses: Map<Long, WordStatus>): Int =
        startedCommon(commonWords, statuses).also { pathOnce.get()?.gateCount = it }

    /**
     * Every story that comes with the app, in order, with each chapter and what you haven't learned of it.
     * The kana warm-ups are only for someone who read neither kana at the start, and are always open:
     * their words aren't learned, so they have none to learn. Those you haven't read leave once you've
     * moved past them ([KanaState.warmUpShown]); see [warmUpsAside] for those a learner skipped.
     */
    fun storyPath(): List<SeriesEntry> {
        val once: PathOnce? = pathOnce.get()
        once?.path?.let { return it }
        // In onePath, so the gate's count is shared between the gaps and the lock copy.
        return onePath { path(aside = false) }.also { once?.path = it }
    }

    /**
     * The kana warm-ups, for someone who read neither kana at the start and skipped ahead into the stories
     * with some unread whose rows they haven't practised (#224): those, with any read, or null when there
     * are none. They're off [storyPath], so they aren't unread progress and Home doesn't suggest them; Read
     * lists them below the stories.
     */
    fun warmUpsAside(): SeriesEntry? =
        onePath { path(aside = true) }.firstOrNull { it.series.prologue }?.takeIf { e -> e.chapters.any { !it.read } }

    /** The path, with the warm-ups a learner skipped ([KanaState.warmUpAside]) in place of the rest, when [aside]. */
    private fun path(aside: Boolean): List<SeriesEntry> {
        val saved = savedPath()
        val learner = Learner()
        val seen = seenGrammar()
        val warmUps = kanaKnown() == KanaKnown.NONE
        val kana = if (warmUps) kanaState() else null
        val mainRead = catalog.chapters.any { (s, c) -> !s.prologue && saved[c.story.id]?.readAt != null }
        val listed = catalog.series.filter { !it.prologue || warmUps }
        val start = pathStart(listed)
        // A chapter you've opened stays open: the one you left part way, and those whose lesson you've read.
        val placed = readerPlace()?.storyId
        val lessonRead = grammarFirst().values.toHashSet()
        val entries = listed.mapIndexed { i, series ->
            val gaps = series.chapters.map { c ->
                val n = needs.getValue(c.story.id)
                if (series.prologue) StepGap(emptyList(), emptyList(), n.allowance) else learner.gap(n)
            }
            val opened = series.chapters.map { c -> saved[c.story.id]?.let { it.readAt != null || it.id == placed } == true || c.story.id in lessonRead }
            // A library story opens whole once you've opened it, or once you could read it all in order (#706).
            val storyOpen = series.kind == StoryKind.LIBRARY && (opened.any { it } || series.chapters.indices.let { all ->
                val unread = all.filter { saved[series.chapters[it].story.id]?.readAt == null }
                unread.any { !gaps[it].ready } && learner.readsInOrder(unread.map { needs.getValue(series.chapters[it].story.id) })
            })
            SeriesEntry(series, series.chapters.mapIndexedNotNull { j, c ->
                val story = saved[c.story.id] ?: return@mapIndexedNotNull null
                val read = story.readAt != null
                val keep = if (aside) kana?.warmUpAside(c.number, read, mainRead) == true || read else kana?.warmUpShown(c.number, read, mainRead) == true
                if (series.prologue && !keep) return@mapIndexedNotNull null
                val left = gaps[j]
                // An open library story's chapters stay open, but a gated topic still waits for its count.
                val kept = !read && !series.prologue && !left.ready && (opened[j] || storyOpen && left.gated.isEmpty())
                // A word topic it names, or else the one topic it's missing, whose lesson comes before it.
                val lesson = if (kept) left.keptOpenLesson(introduces[c.story.id]) else left.lesson
                val topic = catalog.topic(c.topic)?.takeIf { !seen.containsAll(it.points) } ?: lesson?.let(catalog::topic)
                val movedIn = !read && catalog.movedPast(series, c) { saved[it]?.readAt }
                ChapterEntry(series, c, story, left, topic, atLevel = start.before(i, j), movedIn = movedIn, keptOpen = kept)
            })
        }.filter { !it.series.prologue || it.chapters.isNotEmpty() }
        val added = addedChapters(entries)
        val behind = addedBehind(entries)
        // A story's chapters come in order (#800): each waits for the first unread one before it, so only that
        // one can open, and a lesson is only ever pointed to at a chapter its story would offer.
        val ordered = entries.map { s ->
            s.copy(chapters = inOrder(s.chapters.map { c ->
                val marked = if (c.story.pathId in behind) c.copy(addedBehind = true) else c
                added[c.story.pathId]?.let { marked.copy(added = true, continues = it) } ?: marked
            }))
        }
        val common by lazy { gateCount() }
        // A story whose first unread chapter nothing you can reach would open isn't stuck for good: it opens, lessons first.
        // Kept open by a lesson read before it doesn't count, so one opened this way stays so through its lessons.
        fun firstUnread(s: SeriesEntry) = s.chapters.filter { !it.read && (!it.atLevel || it.added) && !it.passed }
        val stuck = neverOpen(
            ordered.filter { !it.series.prologue }.map(::firstUnread),
            { it.gap }, { it.gap.ready || it.keptOpen && it.chapter.story.id !in lessonRead }, commonSet, common,
        ).toMutableSet()
        // Home never offers a scene that waits on its chapter, which neverOpen reads: with nothing else open, the first
        // story Home could offer that may wait (as its Waiting card would have named) opens too.
        val scenes = sceneWaits(ordered)
        lastResort(
            ordered.filter { !it.series.prologue && it.series.id !in scenes }.mapNotNull { firstUnread(it).firstOrNull() },
            { it.gap.ready || it.keptOpen || it in stuck },
            { c -> c.series.kind == StoryKind.FOUNDATION || c.series.kind == StoryKind.CORE || ordered.any { s -> s.series.id == c.series.id && s.chapters.any { it.read || it.keptOpen } } },
        )?.let(stuck::add)
        val opened = if (stuck.isEmpty()) ordered else ordered.map { s ->
            s.copy(chapters = s.chapters.map { c ->
                if (c !in stuck) c else {
                    val first = c.newTopic ?: c.gap.keptOpenLesson(introduces[c.story.pathId])?.let(catalog::topic)
                    val more = c.gap.topics.filter { it !in c.gap.gated && it != first?.id }.mapNotNull(catalog::topic)
                    c.copy(unstuck = true, newTopic = first, moreLessons = more)
                }
            })
        }
        val bringing = lessonChapters(opened.flatMap { it.chapters })
        return opened.map { s ->
            s.copy(chapters = s.chapters.map { c ->
                val missing = lockingTopics(c).map { t -> t to bringing[t.id]?.firstOrNull()?.let { it.series to it.chapter } }
                if (missing.isNotEmpty()) c.copy(missingTopics = missing, common = if (c.gap.gated.isEmpty()) 0 else common) else c
            })
        }
    }

    /**
     * The topics that lock [entry] ([StepGap.locking]): only grammar it can't bring in itself, as a topic
     * it brings in comes as its lesson. Gated ones first, as they're what holds it longest; only those
     * when the rest would leave it open, so nothing points to a lesson that wouldn't help.
     */
    private fun lockingTopics(entry: ChapterEntry): List<GrammarTopic> {
        val gap = entry.gap
        val ungated = gap.copy(topics = gap.topics - gap.gated.toSet(), gated = emptyList())
        val ids = if (gap.gated.isNotEmpty() && !ungated.grammarLocked) gap.gated else gap.locking(introduces[entry.chapter.story.id]).sortedBy { it !in gap.gated }
        return ids.mapNotNull(catalog::topic)
    }

    /**
     * How many of the most common N5 words you've started, for a gated chapter's lock: gated grammar
     * opens at [StoryPath.GATE] ([startedCommon]). The path has already counted them when it asks.
     */
    private fun gateCount(): Int = pathOnce.get()?.gateCount ?: countGate(wordCards().statuses)

    /** How many words the most common list holds, for the lock sheet. */
    private fun commonTotal(): Int = commonWords.size

    /** Where you met each grammar topic, by topic id: the chapter its lesson came before ([GrammarFirst]). */
    private fun grammarFirst(): Map<String, String> = GrammarFirst.parse(store.getValue(GRAMMAR_FIRST))

    /**
     * The chapters the stories added behind where you'd read to that haven't been pointed out yet
     * ([AddedChapters]), by path id, keeping the record ([CHAPTERS_LISTED]) up to date: it's written
     * only when the stories gain a chapter, so it costs one stored value most of the time. Each maps to
     * [ChapterEntry.continues]: a story you'd finished that gained chapters has only its first open one.
     */
    private fun addedChapters(path: List<SeriesEntry>): Map<String, Int> =
        addedChapters(path, locked = false) ?: store.writing { addedChapters(path, locked = true)!! }

    /**
     * The chapters, by path id, added behind where you'd read to ([AddedChapters.behind]): not on the record of
     * chapters you'd passed ([CHAPTERS_LISTED]), or pointed out as added ([CHAPTERS_PASSED]). Unlike
     * [addedChapters], it counts locked ones and keeps those pointed out, as none of them holds its story up.
     */
    private fun addedBehind(path: List<SeriesEntry>): Set<String> {
        val listed = store.getValue(CHAPTERS_LISTED)?.split(',')?.toHashSet().orEmpty()
        val passed = store.getValue(CHAPTERS_PASSED)?.split(',')?.toHashSet().orEmpty()
        return path.filter { !it.series.prologue }
            .flatMap { s -> AddedChapters.behind(s.chapters) { it.read } }
            .map { it.story.pathId }
            .filter { it !in listed || it in passed }
            .toHashSet()
    }

    /** [addedChapters], or null when the record needs writing and the writer lock isn't held ([locked]), so a path that writes nothing never waits for a write. */
    private fun addedChapters(path: List<SeriesEntry>, locked: Boolean): Map<String, Int>? {
        val chapters = path.filter { !it.series.prologue }.map { it.chapters }
        // A chapter of one story listed in another (alexs-coffee/… in The Share House) is often skipped on purpose.
        fun own(c: ChapterEntry) = c.story.pathId.startsWith(c.series.id + "/")
        val behind = chapters.flatMap { c -> AddedChapters.behind(c) { it.read } }.filter(::own)
        val listed = store.getValue(CHAPTERS_LISTED)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
        val appended = chapters.map { c -> AddedChapters.appended(c.filter(::own), { it.story.pathId }, { it.read }, listed) }.filter { it.isNotEmpty() }
        val opens = { c: ChapterEntry -> c.ready && !c.atLevel }
        // A story you'd finished carrying on is worth telling you about even when you know every word: an easy read (#430).
        val result = AddedChapters.of(
            chapters.flatten().map { it.story.pathId },
            behind.map { it.story.pathId }.toSet(),
            (behind.filter(opens) + appended.flatten().filter { it.ready }).map { it.story.pathId }.toSet(),
            listed,
            appended.flatten().map { it.story.pathId }.toSet(),
        )
        if (result.listed != listed) {
            if (!locked) return null
            store.setValues(mapOf(CHAPTERS_LISTED to result.listed.sorted().joinToString(",")))
        }
        val continues = appended.mapNotNull { a -> a.firstOrNull { it.ready }?.let { it.story.pathId to a.size } }.toMap()
        return result.added.filter { id -> appended.none { a -> a.any { it.story.pathId == id } } }.associateWith { 0 } + continues
    }

    /**
     * [chapters], added behind you, have been pointed out on Home or the Read tab, so they won't be again;
     * for a story that carries on, all its chapters, so the rest of the new ones aren't pointed out one by one.
     */
    fun surfaceAdded(chapters: Collection<ChapterEntry>) {
        store.writing {
            if (chapters.isEmpty()) return
            val listed = store.getValue(CHAPTERS_LISTED)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
            val ids = chapters.flatMap { c -> if (c.continues > 0) c.series.chapters.map { it.story.id } else listOf(c.story.pathId) }
            val passed = store.getValue(CHAPTERS_PASSED)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
            val behind = chapters.filter { it.addedBehind }.map { it.story.pathId }
            store.setValues(
                mapOf(CHAPTERS_LISTED to AddedChapters.surfaced(listed, ids).sorted().joinToString(",")) +
                    (if (behind.isEmpty()) emptyMap() else mapOf(CHAPTERS_PASSED to (passed + behind).sorted().joinToString(","))),
            )
        }
    }

    /** Whether [story] is a kana warm-up. */
    /**
     * The readings finishing chapter [story] meets: each word's kanji as written there, so its furigana
     * can fade with the word (#200). None for a grammar page or a warm-up, whose words aren't learned there.
     */
    private fun readingsIn(story: StoryRef): Set<MetReading> =
        if (catalog.chapter(story.pathId) == null || isWarmUp(story)) emptySet() else ReadingsMet.meetIn(paragraphs(story).flatten())

    fun isWarmUp(story: StoryRef): Boolean = catalog.chapter(story.pathId)?.first?.prologue == true

    /**
     * Whether chapter [story] is the first kana warm-up and you've never tapped a word: its
     * first word's pane then opens on its own, to show what a tap does (#843).
     */
    fun showsTapIntro(story: StoryRef): Boolean {
        val (series, chapter) = catalog.chapter(story.pathId) ?: return false
        return series.prologue && chapter.number == 1 && store.getValue(WORD_TAPPED) == null
    }

    /** You've tapped a word in a story yourself, so no pane opens on its own again. */
    fun wordTapped() {
        if (store.getValue(WORD_TAPPED) == null) store.setValues(mapOf(WORD_TAPPED to "1"))
    }

    /** Whether chapter [id]'s text has any of [kana]: read only for the chapters asked about, which have nothing else new. */
    private fun hasKana(id: String, kana: Collection<String>): Boolean = chapterTexts[id]?.body?.let { body -> kana.any { it in body } } == true

    /**
     * The row of kana a warm-up teaches before its lines, as practice brings in a new set: its kana you
     * haven't practised, with its lesson while none of them has been. Null once they all have been.
     */
    fun warmUpKana(story: StoryRef): Pair<List<String>, KanaLesson?>? {
        val chapter = catalog.chapter(story.pathId)?.takeIf { it.first.prologue }?.second ?: return null
        val state = kanaState()
        val set = state.warmUpSet(chapter.number) ?: return null
        return state.newIn(set).takeIf { it.isNotEmpty() }?.let { it to state.lessonFor(set) }
    }

    /**
     * The first chapter with something new to you: see [StoryPath.start].
     * Only what you knew before reading counts (words from your level, an
     * import or marked known, your level's grammar and the kana you read at
     * setup), so the start stays put as you read.
     */
    private fun pathStart(series: List<PathSeries>): PathStart {
        val known = wordCards().started.filter { it.source != StartSource.STORY }.map { it.wordId }.toSet()
        val level = readLevel()
        val met = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
        // The kana you read at setup, not those practised since, so practising doesn't move the start either.
        val unread = KanaState(kanaKnown(), emptyMap()).toLearn
        return StoryPath.start(
            series.map { s -> s.chapters.map { needs.getValue(it.story.id) } },
            { it in known },
            met,
            newKana = { s, c -> unread.isNotEmpty() && hasKana(series[s].chapters[c].story.id, unread) },
            library = { series[it].kind == StoryKind.LIBRARY },
        )
    }

    /**
     * The first lines of [chapters] as a list previews them, by chapter id: in
     * kana where the reader would show furigana (core [kanaLine], #858), with
     * romaji under them while they have a kana you haven't practised (core
     * [romajiLine]), and said by their reading, as the reader says its words.
     * Read from the one small file the build keeps every chapter's first
     * paragraph in ([StoryText.firstLines]).
     */
    fun firstLines(chapters: List<ChapterEntry>): Map<String, LinePreview> {
        val lines = chapters.associate { c ->
            val id = StoryText.firstId(c.chapter.story.id)
            c.chapter.story.id to (text(id).firstOrNull().orEmpty() to labels(id, c.chapter.story.first).firstOrNull())
        }
        val unread = kanaState().unread
        val ids = lines.values.flatMap { (words, label) -> words + label.orEmpty() }.mapNotNullTo(HashSet()) { it.wordId }
        // The reader's own furigana rule, over these lines' words.
        val reading = StoryReading(
            story = SavedStory(0, "", "", ""),
            paragraphs = emptyList(),
            words = dictionary.words(ids),
            statuses = store.wordStatuses(),
            metReadings = store.metReadings(ids),
        )
        return lines.mapValues { (_, line) ->
            val (words, label) = line
            val said = (label.orEmpty() + words).joinToString("") { it.said() }
            LinePreview(kanaLine(words, reading::showsFurigana, label), romajiLine(words, unread, label), said)
        }.filterValues { it.said.isNotEmpty() }
    }

    /** The story a saved chapter belongs to, and the chapter. */
    fun chapterEntry(story: StoryRef): ChapterEntry? =
        storyPath().flatMap { it.chapters }.firstOrNull { it.chapter.story.id == story.pathId }
            ?: if (isWarmUp(story)) warmUpsAside()?.chapters?.firstOrNull { it.chapter.story.id == story.pathId } else null

    /** How many words in a chapter you haven't learned yet, and its new grammar, or null off the path. */
    fun stepToLearn(story: StoryRef): StepToLearn? {
        val entry = chapterEntry(story) ?: return null
        return StepToLearn(entry.gap.newWords, entry.newTopic)
    }

    /**
     * The lessons still to read before [story], in order: an open chapter's one, or every one an [ChapterEntry.unstuck]
     * chapter takes. None for a chapter kept open, which takes one lesson and reads the rest unmet (#534).
     */
    fun lessonsBefore(story: StoryRef): List<GrammarTopic> {
        val entry = chapterEntry(story) ?: return emptyList()
        return if (entry.unstuck || entry.gap.ready) entry.lessons else emptyList()
    }

    /** Why [chapterId] is locked: what it's missing, and where to pick that up. */
    fun lockInfo(chapterId: String): LockInfo? {
        val path = storyPath()
        val chapters = path.flatMap { it.chapters }
        val entry = chapters.firstOrNull { it.chapter.story.id == chapterId } ?: return null
        val missing = entry.gap.words.mapNotNull { it.wordId }.toSet()
        // Grammar it can't bring in itself, each with the nearest open chapter that would bring it in, as its row has
        // it, else the story that brings it in later.
        val grammar = entry.missingTopics.map { (topic, bringing) ->
            val gated = topic.id in entry.gap.gated
            val open = bringing?.takeUnless { gated }?.let { (_, c) -> chapters.firstOrNull { it.chapter.story.id == c.story.id } }
            // Never its own story: its later chapters wait for this one.
            val later = introducing(topic.id, chapters).firstOrNull { it !== entry && it.series.id != entry.series.id }?.series?.title
            LockTopic(topic, gated, open, later, open?.let(chapters::indexOf) ?: 0)
        }
        val sources = chapters
            .filter { it.ready && !it.read && it !== entry }
            .map { c -> c to needs.getValue(c.chapter.story.id).words.count { it.wordId in missing } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(3)
        val story = path.first { s -> s.chapters.any { it === entry } }.chapters
        val earlier = taughtEarlier(entry, story)
        val found = dictionary.words(missing)
        return LockInfo(
            entry = entry,
            words = toLearnFirst(entry.gap.words, earlier).mapNotNull { w ->
                w.wordId?.let { found[it] }?.let { word ->
                    val title = Headword.shown(w.lemma, word.display)
                    LockWord(word.id, title, word.kana.takeUnless { Kana.isKana(title) }, word.briefGloss())
                }
            },
            grammar = grammar,
            sources = sources,
            earlier = earlier,
            commonOf = if (entry.gap.gated.isEmpty()) null else entry.common to commonTotal(),
            own = introduces[entry.chapter.story.id]?.takeIf { it in entry.gap.topics }?.let(catalog::topic),
            commonSources = if (entry.gap.gated.isEmpty()) emptyList() else commonSources(entry, chapters, commonWords.toHashSet()),
            first = story.firstOrNull { it.chapter.number == entry.waitsFor }.takeIf { entry.waitsFor != 0 },
        )
    }

    /**
     * Every grammar topic, the ones you've met first by the day you learned them, newest first (#956; a day's topics and
     * those with no day, from a level's fill or before days were kept, in reverse catalog order, undated last), then the
     * ones you haven't, in the order they come.
     */
    fun grammarRows(): List<GrammarRow> {
        val saved = savedPath()
        val seen = seenGrammar()
        val chapters = storyPath().flatMap { it.chapters }
        // Where an unmet topic's lesson opens: the first open chapter that brings it in, as the lock sheets and Next have it.
        val bringing = lessonChapters(chapters)
        val byId = firstById(chapters)
        val rows = catalog.grammar.mapNotNull { topic ->
            val page = saved[topic.page.id] ?: return@mapNotNull null
            val taughtIn = introducing(topic.id, byId).let { c -> c.firstOrNull { it.read } ?: c.firstOrNull() }
            val met = seen.containsAll(topic.points)
            GrammarRow(topic, met, taughtIn, page.id, opensIn = if (met) null else bringing[topic.id]?.firstOrNull())
        }
        val (met, unmet) = rows.partition { it.seen }
        val days = grammarDays()
        return met.reversed().sortedByDescending { days[it.topic.id] ?: Long.MIN_VALUE } + unmet
    }

    /** The saved story holding [topic]'s page. */
    fun grammarPageId(topic: GrammarTopic): Long? = savedPath()[topic.page.id]?.id

    /**
     * Grammar points you knew before reading, whose lessons are skipped: your
     * level's ([ReadLevel.knowsGrammar]), and those seen with no day learned,
     * which a level's fill left, so lowering the level later doesn't bring
     * them back as new.
     */
    private fun grammarKnewBefore(): Set<String> {
        val level = readLevel()
        val seen = seenGrammar()
        val days = grammarDays()
        return catalog.grammar.filter { t ->
            ReadLevel.knowsGrammar(level, t.points) || (t.id !in days && seen.containsAll(t.points))
        }.flatMap { it.points }.toSet()
    }

    /** Grammar points you've been taught, or said you knew. */
    fun seenGrammar(): Set<String> =
        store.getValue("grammar_seen")?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    /**
     * Marks [topic]'s points seen, and the study day it was learned, unless it already has one. Its
     * lesson came before chapter [before] (a saved story id), where it's met ([GrammarFirst]).
     */
    fun learnGrammar(topic: GrammarTopic, now: Long, before: Long) {
        store.writing {
            val days = grammarDays().toMutableMap()
            days.putIfAbsent(topic.id, clock().dayOf(now))
            val chapter = store.row(before)?.pathId
            store.setValues(
                listOfNotNull(
                    "grammar_seen" to (seenGrammar() + topic.points).sorted().joinToString(","),
                    "grammar_days" to days.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" },
                    chapter?.let { GRAMMAR_FIRST to GrammarFirst.format(grammarFirst() + (topic.id to it)) },
                ).toMap(),
            )
        }
    }

    /**
     * The study day each grammar topic was learned, by topic id. Topics
     * learned before the app kept these have none.
     */
    private fun grammarDays(): Map<String, Long> =
        store.getValue("grammar_days")?.split(',').orEmpty().mapNotNull { entry ->
            val (id, day) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            day.toLongOrNull()?.let { id to it }
        }.toMap()

    /**
     * Finishing a path story: each word due for review that you read without
     * looking it up counts as a lighter review than a Right answer ([Reviewer.read]),
     * as does one the reading level filled in before its first review ([Reviewer.readCounts]).
     * A filled word you looked up, or one this chapter brings in ([bringsIn]), becomes an ordinary
     * card ([FillStatus.ORDINARY], #793), with its English-to-Japanese card ([Reviewer.meet]), which
     * waits until the fill's first reviews are in; one looked up whose review is further off has it
     * tomorrow, though a first review still waits on the budget. Any other filled word stays as it was:
     * still the fill's, or known and out of reviews. Any other word unlocks its English-to-Japanese
     * card when it's due one ([Reviewer.meet]).
     */
    fun readWords(story: SavedStory, lookedUp: Set<Long>, now: Long) {
        val clock = clock()
        val reviewer = Reviewer(Fsrs(), clock)
        val today = clock.dayOf(now)
        val ids = StoryPath.words(paragraphs(story)).mapNotNull { it.wordId }
        // One commit for the chapter, not one a word: after a big fill a chapter can release hundreds.
        store.transaction { db ->
            for (id in ids.distinct()) {
                var card = recognitionCard(id) ?: continue
                if (store.isSuspended(id)) continue
                val level = card.startSource == StartSource.LEVEL
                val row = if (level) store.fillRow(id) else null
                val after = if (level) FillStatus.read(row?.status, id in lookedUp, bringsIn(story.pathId, id)) else null
                // Still the fill's, known, or awaiting its first review: no English-to-Japanese card from a read, and its day kept.
                val filled = level && (after != FillStatus.ORDINARY || row?.answered == null)
                var before = store.progress(id)
                if (level && after != row?.status) {
                    store.makeOrdinary(db, id, today)
                    val tomorrow = clock.startOf(today + 1)
                    if (id in lookedUp && card.state == CardState.REVIEW && card.dueAt > tomorrow) {
                        card = card.copy(dueAt = tomorrow)
                        store.updateCard(db, card)
                    }
                    reviewer.meet(card, before)?.let { met ->
                        store.saveProgress(db, met)
                        store.insertNewCard(db, id, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                        before = met
                    }
                }
                if (id in lookedUp) continue
                if (reviewer.readCounts(card, now)) {
                    save(card, before, reviewer.read(card, before, now, random, filled), reviewer, now)
                } else if (!filled) {
                    val met = reviewer.meet(card, before) ?: continue
                    store.saveProgress(db, met)
                    store.insertNewCard(db, id, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                }
            }
        }
    }

    /**
     * Each word's first chapter in path order, the one that brings it in: it's new there to someone
     * with no reading level. Warm-ups don't count; their words come back in the stories.
     */
    private val wordHomes: Map<Long, String> by lazy {
        HashMap<Long, String>().apply {
            for ((series, chapter) in catalog.chapters) {
                if (series.kind == StoryKind.PROLOGUE) continue
                for (w in needs[chapter.story.id]?.words.orEmpty()) w.wordId?.let { putIfAbsent(it, chapter.story.id) }
            }
        }
    }

    /** Whether chapter [pathId] brings in word [wordId] ([wordHomes]). */
    private fun bringsIn(pathId: String, wordId: Long) = wordHomes[wordId] == pathId

    /** Finishing a story: each of [ids] you said you forgot gets a Wrong review. */
    fun forgetWords(ids: Set<Long>, now: Long) {
        store.writing {
            for (id in ids) {
                val card = recognitionCard(id) ?: continue
                if (card.state != CardState.REVIEW || store.isSuspended(id)) continue
                answer(card, false, now)
            }
        }
    }

    /**
     * Finish a chapter in one transaction: mark it read, credit the words read
     * and forgotten, and start its new words. Returns the words started. Done
     * apart, a failure part way left a chapter read whose words never started.
     */
    fun finishChapter(story: SavedStory, now: Long, lookedUp: Set<Long>, forgotten: Set<Long>): List<Long> {
        // Waited for before writing, so other writes don't wait on an update's unpacking.
        if (!isWarmUp(story)) dictionary
        return store.transaction {
            markStoryRead(story.id, now)
            if (readerPlace()?.storyId == story.id) clearReaderPlace()
            // A warm-up's words aren't learned there: they come back when the stories meet them.
            if (isWarmUp(story)) {
                emptyList()
            } else {
                readWords(story, lookedUp, now)
                forgetWords(forgotten, now)
                store.meetReadings(readingsIn(story))
                startStoryWords(story, now).also { meetWords(story) }
            }
        }
    }

    /**
     * Each word with a card that chapter [story] uses keeps how it first met it there, if it had no
     * meeting yet ([ProgressStore.meetWords], #1035): its card shows that spelling and sense from now on.
     */
    private fun meetWords(story: SavedStory) {
        store.transaction { db -> store.meetWords(db, MetWord.firstIn(paragraphs(story))) }
    }

    /** How word [wordId] was first met in a story, which its card shows ([Word.asMet]); null before a chapter met it. */
    fun metWord(wordId: Long): MetWord? = store.metWord(wordId)

    /**
     * Finishing a story: its words you haven't started, or said you know,
     * start as cards, as though just shown. Returns their ids.
     */
    fun startStoryWords(story: SavedStory, now: Long): List<Long> {
        // Waited for before writing, so other writes don't wait on an update's unpacking.
        dictionary
        return store.writing { startStoryWordsNow(story, now) }
    }

    private fun startStoryWordsNow(story: SavedStory, now: Long): List<Long> {
        val isKnown = known(store.wordStatuses())
        val unknown = StoryPath.words(paragraphs(story)).mapNotNull { it.wordId }.distinct().filter { !isKnown(it) }
        val found = dictionary.words(unknown)
        val ids = unknown.filter { it in found }
        for (id in ids) start(id, now)
        return ids
    }

    /**
     * A word a story just started that you already know: known now, still
     * started today, but no longer counted against today's new words.
     */
    fun knowStartedWord(wordId: Long, now: Long) = markKnown(wordId, MasteryRules.HIDE_AT, now)

    /** Undo [knowStartedWord]: new again, as the story started it. */
    fun unknowStartedWord(wordId: Long, now: Long) {
        store.writing {
            // The chapter just met it, and that meeting stays with its card.
            val met = store.metWord(wordId)
            reset(wordId)
            start(wordId, now)
            if (met != null) store.transaction { db -> store.meetWords(db, mapOf(wordId to met)) }
        }
    }

    /** "Learn this word" on a word's page opened from a lock sheet: starts it as a story's finish would. */
    fun startWord(wordId: Long, now: Long) {
        if (dictionary.word(wordId) != null) start(wordId, now)
    }

    private fun start(wordId: Long, now: Long) {
        store.writing {
            store.transaction { db -> if (recognitionCard(wordId) == null) store.insertNewCard(db, wordId, Direction.RECOGNITION, 0) }
            recognitionCard(wordId)?.takeIf { it.state == CardState.NEW }?.let { introduce(it, now) }
        }
    }

    /** Mastery of each of [ids] you've started. */
    fun masteries(ids: Collection<Long>): Map<Long, Int> {
        val statuses = store.wordStatuses()
        return ids.mapNotNull { id -> statuses[id]?.takeIf { it.state != CardState.NEW }?.let { id to it.mastery } }.toMap()
    }

    // ------------------------------------------------------------ first run

    /** The JLPT level you can already read: 5 for N5 down to 1 for N1, or [ReadLevel.NONE]. */
    fun readLevel(): Int = store.getValue("read_level")?.toIntOrNull()?.takeIf { it in 1..5 } ?: ReadLevel.NONE

    /**
     * Read at [level] from now on. Raising it fills in its words and every
     * easier level's ([ReadLevel]); lowering it changes nothing else.
     */
    fun setReadLevel(level: Int, now: Long) {
        // The fill needs the dictionary: waited for before writing, so other writes don't wait on its unpacking.
        if (level != ReadLevel.NONE) dictionary
        store.writing { setReadLevelNow(level, now) }
    }

    private fun setReadLevelNow(level: Int, now: Long) {
        val before = readLevel()
        store.setValues(mapOf("read_level" to level.toString()))
        val raised = level != ReadLevel.NONE && (before == ReadLevel.NONE || level < before)
        if (raised) fillReadLevel(level, now)
    }

    /**
     * Start the words of [level] and easier as known, each at its
     * [ReadLevel] stability, and count the grammar topics of [level] and
     * easier as met (with no day learned, so they stay out of Recent). Words you've studied keep their progress where
     * it's higher, and suspended words are left alone ([fillWords]).
     */
    private fun fillReadLevel(level: Int, now: Long) {
        meetLevelGrammar(level, all = true)
        val statuses = store.wordStatuses()
        val storyWords = store.startedWords().filter { it.source == StartSource.STORY }.mapTo(HashSet()) { it.wordId } +
            store.filledWords(FillStatus.ORDINARY)
        val levels = dictionary.levels()
        val fill = levels.mapNotNull { (id, jlpt) ->
            val days = ReadLevel.stabilityDays(level, jlpt) ?: return@mapNotNull null
            val status = statuses[id]
            // A word a story started, or a filled word that's an ordinary card now, keeps its own schedule (#793).
            val skip = status != null && (status.suspended || id in storyWords || status.mastery >= MasteryRules.fromStability(days.toDouble()))
            if (skip) null else id to days
        }
        fillWords(fill, now)
        recordFill(level, levels)
    }

    /**
     * [catchUpReadLevel]'s grammar alone: topics come with the app's code, not the dictionary, so
     * they're met before Home even while an update's dictionary unpacks (#535).
     */
    fun catchUpLevelGrammar() {
        store.writing {
            val level = readLevel()
            if (level != ReadLevel.NONE) meetLevelGrammar(level)
        }
    }

    /**
     * Fill in the words that joined your level's lists since it was filled (#318: greetings moved to
     * N5 stayed new to N5 readers), as the fill does, leaving every word you have a card for as it is,
     * and meet the grammar topics of your level the stories added since (#362: a new N5 topic sent
     * N5 readers to its lesson). Words are checked once per dictionary update: with nothing changed
     * they cost one look at [LEVEL_FILL]. Grammar comes with the app's code, not the dictionary, so it's
     * checked on every start against the topics a fill has covered ([LEVEL_TOPICS]): two looks at
     * stored values and the topics already in memory, and a write only when the stories add one.
     */
    fun catchUpReadLevel(now: Long) {
        // Read as the writer: run beside the taps, this could otherwise read the store while a restore swaps it.
        if (store.writing { readLevel() } == ReadLevel.NONE) return
        // Waited for before writing, so other writes don't wait on an update's unpacking.
        dictionary
        // One transaction, so a path built meanwhile never sees the level's grammar met but its words not filled.
        store.transaction { catchUpNow(now) }
    }

    private fun catchUpNow(now: Long) {
        val level = readLevel()
        if (level == ReadLevel.NONE) return
        meetLevelGrammar(level)
        if (store.getValue(LEVEL_FILL) == fillKey(level)) return
        val levels = dictionary.levels()
        val recorded = store.getValue(LEVEL_WORDS)?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
        fillWords(ReadLevel.added(level, levels, recorded, store.wordStatuses().keys).toList(), now)
        recordFill(level, levels)
    }

    /**
     * Count the grammar topics of [level] and easier as met, with no day learned, so they stay out of
     * Recent: [all] of them for a fill, else only those no fill has covered yet ([ReadLevel.grammarMet]).
     */
    private fun meetLevelGrammar(level: Int, all: Boolean = false) {
        val seen = seenGrammar()
        val covered = store.getValue(LEVEL_TOPICS)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
        val fill = ReadLevel.grammarMet(level, catalog.grammar.associate { it.id to it.points }, seen, covered.takeIf { !all })
        val changes = buildMap {
            if (fill.seen != seen) put("grammar_seen", fill.seen.sorted().joinToString(","))
            if (fill.covered != covered) put(LEVEL_TOPICS, fill.covered.sorted().joinToString(","))
        }
        if (changes.isNotEmpty()) store.setValues(changes)
    }

    private fun fillKey(level: Int) = fillKey(level, dictionary.version)

    private fun recordFill(level: Int, levels: Map<Long, Int>) = store.setValues(
        mapOf(LEVEL_WORDS to ReadLevel.covered(level, levels).sorted().joinToString(","), LEVEL_FILL to fillKey(level)),
    )

    /**
     * Start each of [fill] as known at its stability in days. First reviews trickle in, your own
     * level's words first ([ReadLevel.firstDays]), and English-to-Japanese cards wait until each
     * word is answered right or met in a story ([Reviewer.markKnownFor]), so the batch doesn't
     * crowd reviews (#325).
     */
    private fun fillWords(fill: List<Pair<Long, Int>>, now: Long) {
        if (fill.isEmpty()) return
        val reviewer = Reviewer(Fsrs(), clock())
        val firstDays = ReadLevel.firstDays(fill.toMap(), dictionary.freqRanks())
        store.transaction { db ->
            for ((id, days) in fill) {
                if (recognitionCard(id) == null) store.insertNewCard(db, id, Direction.RECOGNITION, 0)
                val card = recognitionCard(id) ?: continue
                val known = reviewer.markKnownFor(card, store.progress(id), days, firstDays.getValue(id), now)
                store.updateCard(db, known.card)
                store.saveProgress(db, known.progress)
                store.insertLog(db, known.log)
            }
        }
    }

    /** True on a fresh install, before you've been through setup. Existing progress counts as set up. */
    fun needsSetup(): Boolean {
        if (store.getValue("setup_done") == "1") return false
        val started = store.count("SELECT COUNT(*) FROM card WHERE state != ?", CardState.NEW.value) +
            store.count("SELECT COUNT(*) FROM review_log")
        if (started > 0) {
            store.setValues(mapOf("setup_done" to "1"))
            return false
        }
        return true
    }

    /** Setup's words at each level: from the counts the dictionary's build bundles, so setup doesn't wait for its copy. */
    fun levelCounts(): Map<Int, Int> = Dictionary.bundledCounts(appContext.assets) ?: dictionary.levelCounts()

    /** Finish the first run: the level you read at, filled in, and the reminder. */
    fun finishSetup(readLevel: Int, kana: KanaKnown, vertical: Boolean, reminderMinute: Int?, now: Long) {
        // Wait for the dictionary's copy (#468) before storing anything: closed during that wait, setup
        // runs again in full, rather than with the level saved and its words never filled in.
        dictionary
        store.writing {
            if (reminderMinute != null) saveReminder(Reminder(enabled = true, minuteOfDay = reminderMinute))
            setKanaKnown(kana)
            setReaderStyle(readerStyle().copy(vertical = vertical && kana == KanaKnown.BOTH))
            setReadLevelNow(readLevel, now)
            store.setValues(mapOf("setup_done" to "1"))
        }
    }

    // ------------------------------------------------------------ kana

    /** Which kana you read already (setup's Kana page, or Settings). Unset is both, as for installs from before kana practice. */
    fun kanaKnown(): KanaKnown = KanaKnown.of(store.getValue("kana_known"))

    fun setKanaKnown(known: KanaKnown) = store.setValues(mapOf("kana_known" to known.value))

    fun kanaState(): KanaState =
        KanaState(kanaKnown(), store.kanaProgress(), store.getValue("kana_set_day")?.toLongOrNull())

    /** What kana practice would ask now, or null once every kana is clear. */
    /** Your pace over the last [SittingPace.DAYS] days of answers (#927). */
    fun sittingPace(now: Long): SittingPace {
        val since = clock().dayOf(now) - SittingPace.DAYS
        return SittingPace.measure(store.kanaAnswerTimes(since), store.cardAnswers(since))
    }

    fun kanaCounts(now: Long, state: KanaState = kanaState()): KanaCounts? {
        if (state.done) return null
        val clock = clock()
        val today = clock.dayOf(now)
        return state.counts(today, now, clock.startOf(today + 1))
    }

    /**
     * A sitting of kana practice: today's checks, and today's new set if none
     * has been started on yet today ([kanaSetStarted]) and it isn't waiting on the checks ([KanaState.setOpens]). With [more], the next set whatever the day;
     * without [withSet], only the checks.
     */
    fun kanaSession(now: Long, more: Boolean = false, withSet: Boolean = true, set: List<String>? = null): KanaSession {
        val state = kanaState()
        val clock = clock()
        val today = clock.dayOf(now)
        val set = set ?: if (more || (withSet && state.setOpens(today, now))) state.nextSet().orEmpty() else emptyList()
        return KanaSession(
            state,
            today,
            now,
            set.mapNotNull { KanaCourse.unit(it) },
            canListen = { kanaClip(it) != null || hasJapaneseVoice },
            lateCheck = { KanaRules.lateCheckAt(it, clock) },
        )
    }

    /**
     * The kana you haven't practised to preview before [story], each in a word
     * from the stories ([KanaPreview]); empty for a grammar page, or once you've practised them all.
     */
    fun kanaPreview(story: StoryRef): List<PreviewKana> {
        val unread = kanaState().unread
        if (unread.isEmpty()) return emptyList()
        val order = catalog.chapters.map { it.second.story.id }
        val at = order.indexOf(story.pathId).takeIf { it >= 0 } ?: return emptyList()
        val finished = store.pathRows().filterValues { it.readAt != null }.keys
        // A kana listed ahead of the text that needs it is shown in the first word to use it after, the word it's for (アレックス).
        val after = order.asSequence().drop(at + 1)
        return KanaPreview.pick(
            paragraphs(story),
            unread,
            own = kanaSchedule?.let { it[story.pathId].orEmpty() },
            reread = story.pathId in finished,
            seen = if (story.pathId in finished) emptySet() else finished.flatMapTo(HashSet()) { KanaPreview.kanaIn(text(it)) },
            // JMdict's "exp", for the sense the stories teach: よろしく, すみません.
            setPhrase = { w -> w.wordId?.let { dictionary.word(it)?.storySense }?.partsOfSpeech?.contains("exp") == true },
        ) { kana -> after.withIndex().firstNotNullOfOrNull { (i, id) -> KanaPreview.wordWith(kana, text(id))?.let { it to i + 1 } } }
    }

    /** The kana each chapter introduces, as the story tools schedule them (stories/kana.json, [StoryKana]). */
    private val kanaSchedule: Map<String, List<String>>? by lazy {
        runCatching { assetText("stories/kana.json") }.getOrNull()?.let(StoryKana::parse)
    }

    /** A chapter's preview as a sitting: one quick check of each of [kana], and nothing else. */
    fun kanaPreviewSession(now: Long, kana: List<PreviewKana>): KanaSession {
        val clock = clock()
        return KanaSession(
            kanaState(),
            clock.dayOf(now),
            now,
            kana.mapNotNull { KanaCourse.unit(it.kana) },
            canListen = { kanaClip(it) != null || hasJapaneseVoice },
            lateCheck = { KanaRules.lateCheckAt(it, clock) },
            preview = true,
        )
    }

    /** [story]'s preview's words with their meanings, by kana, for its rows: "in 日本 (にほん, nihon), “Japan”"; none for a kana shown by itself. */
    fun previewExamples(story: SavedStory, kana: List<PreviewKana>): Map<String, KanaExample> = kana.filter { it.reading != it.kana }.associate { p ->
        // A phrase that's its whole sentence (日本だ), or a set expression said alone (よろしく！), means what the sentence does; else the gloss of its word,
        // the sense the stories teach, said to be the dictionary form's or the word beside the particle's (#609).
        // A name says who or what it is in English (アレックス: Alex), not a gloss of a word spelled the same.
        val word = p.wordId?.let { dictionary.word(it) }
        val name = catalog.englishName(p.word)
        val line = if (name == null) p.sentence?.let { story.translations.getOrNull(it) }?.let(KanaPreview::lineMeaning) else null
        val gloss = word?.meanings?.toBrief()?.let { KanaPreview.meaning(p, it) }?.ifEmpty { null }
        // A negative says what it means: わからない is "don't understand".
        val meaning = name ?: line ?: gloss ?: p.grammar
        // A dictionary form in kanji (来る) gives its reading: the learner may not know the kanji.
        val glossed = when {
            name != null || line != null || gloss == null -> p.copy(base = null)
            p.changed && word != null && p.base?.let(Kana::isKana) == false -> p.copy(baseReading = word.kana)
            else -> p
        }
        p.kana to KanaExample(p.word, p.reading, meaning.orEmpty(), p.sound, KanaPreview.saidLine(p), glossed.meaningOf, glossed.meaningFrom)
    }

    /** Today's new set has been started on, so another comes in by itself only tomorrow. */
    fun kanaSetStarted(now: Long) = store.setValues(mapOf("kana_set_day" to clock().dayOf(now).toString()))

    /** Whether the phone has a Japanese voice to say a kana that has no recording; the view model says. */
    @Volatile var hasJapaneseVoice = true

    fun saveKana(result: KanaResult, now: Long, millis: Long) {
        store.writing {
            val wasDone = kanaState().done
            val day = clock().dayOf(now)
            store.saveKana(result.progress, now, day, result.correct, millis)
            if (!wasDone && kanaState().done) store.setValues(mapOf("kana_clear_day" to day.toString()))
        }
    }

    /**
     * Vertical text waits until every kana you learn is clear, since romaji
     * doesn't sit well beside a column. Once they've all been clear it stays,
     * whatever a later check does.
     */
    fun verticalAllowed(kana: KanaState = kanaState()): Boolean = kana.done || store.getValue("kana_clear_day") != null

    /** Whether the reader's gear should mark vertical text as new: it came back when the last kana you learned came clear. */
    fun verticalNew(): Boolean = store.getValue("kana_clear_day") != null && store.getValue("vertical_seen") == null

    fun markVerticalSeen() = store.setValues(mapOf("vertical_seen" to "1"))

    /** Whether a grammar page has shown what ～ means in its title (#832): the first one does, later ones fold it. */
    fun tildeNoteSeen(): Boolean = store.getValue(TILDE_NOTE) != null

    /** Written when the page shows it, never when it's built, so a page made off screen doesn't use it up. */
    fun markTildeNoteSeen() = store.setValues(mapOf(TILDE_NOTE to "1"))

    /** A kana's recorded sound, if the app has one. */
    fun kanaClip(text: String): Recording? {
        val (key, voice) = Recordings.kana(text)
        if ("$key.${Recordings.EXTENSION}" !in bundledClips) return null
        return Recording(Recordings.file(key), catalog.voices.gains[voice]?.toFloat() ?: 0f, bundled = true)
    }

    /**
     * A word with each kana in it, and what it means, for introducing a new
     * set: "い in いえ, house". The plain kana have hand-picked words, or
     * none ([KanaCourse.handPicked]); for the rest, only a word a learner
     * can read with this set and the kana they've practised, and never one
     * of [KanaCourse.notExamples]: from the first stories if one is, else a
     * common word from the dictionary, else none.
     */
    fun kanaExamples(texts: Collection<String>): Map<String, KanaExample> {
        val kana = kanaState()
        val out = HashMap<String, KanaExample>()
        // The plain kana and a few others have hand-picked words; the rest come from the stories or the dictionary.
        for (t in texts) KanaCourse.examples[t]?.let { (word, meaning) -> out[t] = KanaExample(word, word, meaning) }
        val left = texts.filterTo(HashSet()) { it !in out && !KanaCourse.handPicked(it) }
        // Before the learner has met the word: its core meaning, not a story's pin (#808).
        fun gloss(id: Long) = dictionary.word(id)?.meanings?.unmet()
        for ((_, chapter) in catalog.chapters.take(KANA_EXAMPLE_CHAPTERS)) {
            if (left.isEmpty()) break
            for (word in text(chapter.story.id).flatten()) {
                val id = word.wordId ?: continue
                // A conjugated word's meaning is its dictionary form's, and a は said "wa" would teach the wrong sound.
                if (word.kind != WordKind.WORD || word.conjugated || word.lemma != word.surface || word.particles.isNotEmpty()) continue
                if (!kana.canRead(word.surface, texts) || word.surface in KanaCourse.notExamples) continue
                val found = KanaCourse.unitsIn(word.surface).map { it.text }.filter { it in left }
                if (found.isEmpty()) continue
                val gloss = gloss(id) ?: continue
                for (t in found) {
                    out[t] = KanaExample(word.surface, word.surface, Gloss.plain(gloss))
                    left.remove(t)
                }
            }
        }
        for (t in left) {
            // A long first meaning ("sillago (any fish of genus Sillago, …)") is a word too rare to help.
            out[t] = dictionary.kanaWords(t, KANA_EXAMPLE_WORDS).firstNotNullOfOrNull { (id, spelled) ->
                if (!kana.canRead(spelled, texts) || spelled in KanaCourse.notExamples) return@firstNotNullOfOrNull null
                gloss(id)?.takeIf { it.length <= KANA_EXAMPLE_GLOSS }?.let { KanaExample(spelled, spelled, Gloss.plain(it)) }
            } ?: continue
        }
        return out
    }

    // ------------------------------------------------------------ backup

    /** Write a copy of all your progress, settings and stories. */
    fun exportBackup(out: OutputStream, now: Long) {
        store.writing {
            store.checkpoint()
            appContext.getDatabasePath(ProgressStore.NAME).inputStream().use { it.copyTo(out) }
            backups.edit().putLong("last_saved", now).apply()
        }
    }

    // Outside the progress database, so restoring an older backup doesn't turn the date back.
    private val backups = appContext.getSharedPreferences("backup", Context.MODE_PRIVATE)

    /** When a backup was last saved, if ever. */
    fun lastBackup(): Long? = backups.getLong("last_saved", 0).takeIf { it > 0 }

    // Held while a restore or reset swaps the progress database, and by the reminder's receivers,
    // which don't go through the app's own lock, so they never read it closed or half-copied. Taken
    // before the store's writer lock ([ProgressStore.writing]), never after.
    private val swapping = Any()

    /** [block], once no restore or reset is swapping the progress database: for the reminder's receivers. */
    fun <T> settled(block: () -> T): T = synchronized(swapping) { block() }

    /** Replace all progress with a backup. The file is checked before anything is replaced. */
    fun importBackup(input: InputStream) {
        val incoming = File(appContext.cacheDir, "import.db")
        try {
            incoming.outputStream().use { input.copyTo(it) }
            checkBackup(incoming)
            synchronized(swapping) { store.writing {
                store.close()
                wordGraph.forget()
                val target = appContext.getDatabasePath(ProgressStore.NAME)
                for (suffix in listOf("-wal", "-shm", "-journal")) File(target.path + suffix).delete()
                incoming.copyTo(target, overwrite = true)
                // The backup's chapters may be older than the app's.
                pathSynced = false
                // The next query reopens the database, upgrading an older backup's schema.
                store.count("SELECT COUNT(*) FROM card")
            } }
        } finally {
            incoming.delete()
        }
    }

    private fun checkBackup(file: File) {
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw BackupException("That file isn't a Jiwa Jiwa backup.")
        }
        db.use {
            // SQLite reads the header at the first statement, so a file that isn't a database fails here, not at the open.
            val tables: Set<String> = try {
                it.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                    buildSet<String> { while (c.moveToNext()) add(c.getString(0)) }
                }
            } catch (e: SQLiteException) {
                throw BackupException("That file isn't a Jiwa Jiwa backup.")
            }
            if (!tables.containsAll(listOf("card", "word_progress", "review_log", "kv"))) {
                throw BackupException("That file isn't a Jiwa Jiwa backup.")
            }
            if (it.version > ProgressStore.VERSION) {
                throw BackupException("That backup is from a newer version of Jiwa Jiwa. Update the app first.")
            }
        }
    }

    // ------------------------------------------------------------ reset

    /**
     * Erase everything you've done here: cards, mastery, history, settings
     * and stories read. The next query recreates an empty database, so the
     * app starts again at first-run setup.
     */
    fun resetAll() {
        synchronized(swapping) { store.writing {
            store.close()
            wordGraph.forget()
            val target = appContext.getDatabasePath(ProgressStore.NAME)
            SQLiteDatabase.deleteDatabase(target)
            pathSynced = false
            store.count("SELECT COUNT(*) FROM card")
        } }
    }

    // ------------------------------------------------------------ reminder

    fun reminder(): Reminder = Reminder(
        enabled = store.getValue("reminder_enabled") == "1",
        minuteOfDay = store.getValue("reminder_minute")?.toIntOrNull()?.coerceIn(0, 24 * 60 - 1),
    )

    fun saveReminder(r: Reminder) {
        store.setValues(
            mapOf(
                "reminder_enabled" to if (r.enabled) "1" else "0",
            ) + (r.minuteOfDay?.let { mapOf("reminder_minute" to it.toString()) } ?: emptyMap()),
        )
    }

    // ------------------------------------------------------------ stats

    fun stats(now: Long): Stats {
        val settings = settings()
        val clock = clock(settings)
        val today = clock.dayOf(now)
        val forecast = forecast(settings, clock, now, FORECAST_DAYS)
        val perDay = store.answersAndRightPerDay(today - (HISTORY_DAYS - 1))
        val answers = (0 until HISTORY_DAYS).map { perDay[today - (HISTORY_DAYS - 1) + it] ?: (0 to 0) }

        val statuses = store.wordStatuses()
        // Like the level seals, only once a reading level is picked (#610).
        val levels = if (readLevel() == ReadLevel.NONE) emptyList()
        else levelStats(dictionary.levels(), dictionary.levelCounts(), statuses)
        return Stats(
            today = today,
            forecast = forecast,
            answers = answers,
            recall30 = store.reviewRecall(today - (HISTORY_DAYS - 1)),
            recallAll = store.reviewRecall(Long.MIN_VALUE),
            levels = levels,
            wordsStarted = statuses.values.count { it.state != CardState.NEW },
            totalAnswers = store.count("SELECT COUNT(*) FROM review_log WHERE kind = 0"),
            studyDays = store.studyDays().size,
        )
    }

    // ------------------------------------------------------------ home

    /** Moves with every write to your progress, for keeping a Home nothing has changed ([HomeRefresh]). */
    fun progressStamp(): ProgressStamp {
        val changes = store.changes()
        return ProgressStamp(store.opened, changes)
    }

    /** Everything Home shows, with the story path worked out once for it. */
    fun dashboard(now: Long): Dashboard = onePath { home(now) }

    /** Saves the words graph's replay for the next cold start ([WordGraph.save]): call it once Home is showing. */
    fun saveWordGraph() = wordGraph.save()

    private fun home(now: Long): Dashboard {
        val clock = clock()
        val today = clock.dayOf(now)
        val active = activeDays(clock)
        val started = wordCards().started
        val (firstDays, words) = wordGraph.of(started, active, today)
        val waiting = WordHistory.waiting(started, firstDays).line(readLevel())
        // Words met by answering or reading aren't the week's new words either.
        val ownWords = started.filter { it.source.recent && it.introducedDay != null }
        val rows = grammarRows()
        val learned = grammarDays()
        val seenTopics = rows.mapNotNull { row -> learned[row.topic.id]?.takeIf { row.seen }?.let { row to it } }
        val recentFrom = Recent.from(ownWords.map { it.introducedDay!! } + seenTopics.map { it.second }, today, RECENT_DAYS)
        val recentWords = ownWords.filter { it.introducedDay!! >= recentFrom }.sortedByDescending { it.introducedDay }
        // Words you've started, for their spelling: the dictionary before an update's has them (#535).
        val entries = dictionaries.serving { it.words(recentWords.map { w -> w.wordId }) }
        val asVerbs = wordsMetAsVerb()
        val newWords = recentWords.mapNotNull { w -> entries[w.wordId]?.let { RecentItem.NewWord(it, headword(it, asVerbs)) to w.introducedDay!! } }
        val newGrammar = seenTopics.filter { it.second >= recentFrom }.map { (row, day) -> RecentItem.NewGrammar(row.topic, row.pageId) to day }
        val recent = Recent.pick<RecentItem>(newWords, newGrammar, Int.MAX_VALUE).first
        val away = Suggest.daysAway(active, today)
        val next = nextUp(now, away)
        val settings = settings()
        val path = storyPath()
        val start = startOf(path)
        return Dashboard(
            today = today,
            next = next,
            pace = pace(now),
            activeDays = active,
            streak = Streak.current(active, today),
            words = words,
            waiting = waiting,
            recent = recent,
            reviewsLater = queue(settings, clock(settings), now).later,
            readAgain = if (next is NextUp.AllRead) readAgain(now) else null,
            kana = kanaCounts(now),
            sittingPace = sittingPace(now),
            daysAway = away,
            start = start,
            startAfter = path.filter { it.atLevel }.singleOrNull()?.series?.title,
            pathAtLevel = path.isNotEmpty() && start.story >= path.size,
            pathWaits = pathWaits(path, next),
        )
    }

    /** The path story waiting on words while Home's card [next] offers another story to read ([pathWaitsOnWords], #946). */
    private fun pathWaits(path: List<SeriesEntry>, next: NextUp<ChapterEntry>): WordsWait? {
        val offered = when (next) {
            is NextUp.Read -> next.chapter.item
            is NextUp.Review -> next.orRead?.item
            else -> null
        } ?: return null
        val offMain = path.filter { isBranch(it.series) }.mapTo(HashSet()) { it.series.id }
        return pathWaitsOnWords(path, offMain, reading(path), offered.series.id)
    }

    /** The chapter you've read with the most words reading it would review, else the one read longest ago. */
    private fun readAgain(now: Long): ReadAgain? {
        val read = storyPath().flatMap { it.chapters }.filter { it.read && !it.warmUp }
        if (read.isEmpty()) return null
        val reviewer = Reviewer(Fsrs(), clock())
        val due = store.cards("direction = ? AND suspended = 0", arrayOf(Direction.RECOGNITION.value.toString()), "id")
            .filter { reviewer.readCounts(it, now) }
            .map { it.wordId }
            .toSet()
        return read
            .map { e -> ReadAgain(e, needs.getValue(e.chapter.story.id).words.count { it.wordId in due }) }
            .maxWith(compareBy<ReadAgain> { it.due }.thenByDescending { it.entry.story.readAt ?: 0 })
    }

    /** Study days with a review answered or a chapter finished. */
    private fun activeDays(clock: StudyClock): Set<Long> =
        (store.studyDays() + store.storyReadTimes().map(clock::dayOf) + store.kanaDays()).toSet()

    /**
     * The chapter Home suggests reading, which Read leads with as "Next on your path": the same pick
     * ([nextUp]), so the two never disagree. Days away only decide whether reviews come first, not the chapter.
     */
    fun suggestedChapter(now: Long): ChapterEntry? = onePath { pickedChapter(nextUp(now, daysAway = 0)) }

    private fun pickedChapter(next: NextUp<ChapterEntry>): ChapterEntry? = when (next) {
        is NextUp.Read -> next.chapter.item
        is NextUp.Review -> next.orRead?.item
        is NextUp.Done -> next.tomorrow?.item
        is NextUp.Waiting, NextUp.AllRead -> null
    }

    /**
     * Where a chapter's end page goes on to: the chapter Home's card offers ([suggestedChapter]), so the end page's Next
     * and Home always name the same one (#828). Home takes its story's next chapter first, passes over stories with
     * nothing new, and stops at a grammar lock for the lesson's chapter, so the end page does too.
     *
     * Past today's new-word limit Home offers something with nothing new instead, but the end page keeps to the
     * chapter Home would lead with within it, the path's next (#282, #994), and says the limit is reached; Home's
     * pick is then [EndNext.nothingNew].
     */
    fun nextAfter(now: Long): ChapterEntry? = endNext(now).chapter

    /** The end page's Next ([nextAfter]) and, when it's past today's limit, Home's pick with nothing new. */
    fun endNext(now: Long): EndNext = onePath {
        val (up, current) = homePicks(now, daysAway = 0)
        val home = pickedChapter(up)
        if (current != null && pace(now).over(current.newWords)) {
            EndNext(current.item, overLimit = true, nothingNew = home?.takeIf { it.story.id != current.item.story.id })
        } else {
            EndNext(home, overLimit = false, nothingNew = null)
        }
    }

    /** Where a chapter's end page goes ([endNext]): [chapter], past today's limit when [overLimit], or [nothingNew] instead. */
    data class EndNext(val chapter: ChapterEntry?, val overLimit: Boolean, val nothingNew: ChapterEntry?)

    /** What each open main-line story in [path] says it follows, by story id, while that's unread ([followNotes]). */
    fun follows(path: List<SeriesEntry>): Map<String, String> = catalog.followNotes(path)

    /** Each story in [path] waiting on its scene ([sceneWaits]), by id, with the chapter it waits on: "Opens after New Housemate 1 · First day". */
    fun sceneWaitNotes(path: List<SeriesEntry>): Map<String, String> {
        val waits = sceneWaits(path)
        return path.filter { it.series.id in waits }.associate { e ->
            e.series.id to (e.series.from?.let(catalog::branchesFrom)?.let { "Opens after $it" } ?: "Opens later on your path")
        }
    }

    /** Whether [series] is off the main line ([StoryCatalog.isBranch]). */
    fun isBranch(series: PathSeries) = catalog.isBranch(series)

    /** The new stories finishing [chapter] opened ([StoryCatalog.branchesAt]): open, none of them read yet, main stories first. */
    fun branchesOpenedBy(chapter: ChapterEntry): List<SeriesEntry> {
        val path = storyPath()
        val read = path.flatMap { it.chapters }.filter { it.read }.mapTo(HashSet()) { it.chapter.story.id }
        if (chapter.chapter.story.id !in read) return emptyList()
        val ids = catalog.branchesAt(chapter.chapter.story.id, read).mapTo(HashSet()) { it.id }
        return path.filter { it.series.id in ids && it.next != null && it.readCount == 0 }.sortedBy { isBranch(it.series) }
    }

    /** Of the [open] branches, the one Home names under the [card] story today ([BranchMention]), keeping the record of it. */
    fun mentionBranch(open: List<SeriesEntry>, card: String, today: Long): SeriesEntry? {
        // Worked out again as the writer only when the record changes, so most Homes don't wait for a write.
        fun mention(locked: Boolean): Pair<SeriesEntry?, Boolean> {
            val record = BranchMention.Record.parse(store.getValue(BRANCH_MENTION))
            val result = BranchMention.of(open.map { it.series.id }, card, today, record)
            val changed = result.record != null && result.record != record
            if (changed && !locked) return null to false
            if (changed) store.setValues(mapOf(BRANCH_MENTION to result.record!!.format()))
            return open.firstOrNull { it.series.id == result.shown } to true
        }
        val (shown, done) = mention(locked = false)
        return if (done) shown else store.writing { mention(locked = true).first }
    }

    /**
     * When each library story's first chapter opened for you, by story id (#904), noting any open now that
     * isn't on the record yet as opened at [now]. The first time there's no record, everything already open is
     * noted as opened long ago (0), so an update or a fresh setup doesn't call the whole library new.
     */
    fun libraryOpened(path: List<SeriesEntry>, now: Long): Map<String, Long> {
        fun read(value: String?) = value.orEmpty().split(',').mapNotNull { p ->
            val (id, at) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            at.toLongOrNull()?.let { id to it }
        }.toMap()
        val waits = sceneWaits(path)
        val open = path.filter { it.library && it.shown && !it.atLevel && it.series.id !in waits }.map { it.series.id }
        val saved = store.getValue(LIBRARY_OPENED)
        val known = read(saved)
        if (saved != null && open.all { it in known }) return known
        return store.writing {
            val value = store.getValue(LIBRARY_OPENED)
            val had = read(value)
            val all = had + open.filter { it !in had }.associateWith { if (value == null) 0L else now }
            store.setValues(mapOf(LIBRARY_OPENED to all.entries.joinToString(",") { "${it.key}:${it.value}" }))
            all
        }
    }

    /** The library's genres, in the order Read shows them (#684). */
    fun genres(): List<Genre> = catalog.genres

    /** The genres you said you like ([Library.parseLiked]): they come first, and nothing is hidden. Empty when skipped or not asked yet. */
    fun likedGenres(): Set<String> = Library.parseLiked(store.getValue(GENRES_LIKED))

    /** Whether you've been asked what you like to read, and answered or skipped. */
    fun genresAsked(): Boolean = store.getValue(GENRES_LIKED) != null

    fun setLikedGenres(ids: Collection<String>) = store.setValues(mapOf(GENRES_LIKED to Library.formatLiked(ids)))

    /** Whether [series] is at the library's door: written for the library, past the early tier. The first to open asks what you like (#684). */
    fun atLibraryDoor(series: PathSeries) = series.kind == StoryKind.LIBRARY && !series.earlyTier && !series.setInFoundation

    /**
     * The reading levels at which a learner fresh from setup, with both kana, finds the library's door
     * open: a story [atLibraryDoor] open and not all at their level, as Read would show it. Setup asks
     * them what they like to read; anyone else is asked at the door (#684). Worked out as [path] would
     * after the level's fill, from the dictionary's levels, so it waits for its copy: setup asks it in the background.
     */
    fun libraryLevels(): Set<Int> {
        val levels = dictionary.levels()
        val listed = catalog.series.filter { !it.prologue }
        val steps = listed.map { s -> s.chapters.map { needs.getValue(it.story.id) } }
        return (5 downTo 1).filterTo(HashSet()) { level ->
            val words = ReadLevel.covered(level, levels)
            val known = { id: Long -> id in words }
            val met = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toSet()
            val gateOpen = grammarGateOpen(catalog.grammar, met) { commonWords.count { it in words } }
            val start = StoryPath.start(steps, known, met, library = { listed[it].kind == StoryKind.LIBRARY }) { _, _ -> false }
            listed.indices.any { i ->
                if (!atLibraryDoor(listed[i]) || steps[i].indices.all { start.before(i, it) }) return@any false
                val gaps = steps[i].map { StoryPath.gap(it, known, met, catalog, gateOpen) }
                // Open as a chapter's own gap would, or whole once it reads in order (#706), as [path] has it.
                gaps.any { it.ready } || gaps.any { it.gated.isEmpty() } && StoryPath.readsInOrder(steps[i], known, met, catalog, gateOpen)
            }
        }
    }

    /**
     * Decides once, at launch, whether Read tells you side stories and branches became the library: only
     * someone who'd read a chapter before this app. A [fresh] install has nothing to be told.
     */
    fun decideLibraryNote(fresh: Boolean) {
        if (store.getValue(LIBRARY_NOTE) != null) return
        val show = !fresh && store.storyReadTimes().isNotEmpty()
        store.setValues(mapOf(LIBRARY_NOTE to if (show) NOTE_SHOW else NOTE_SEEN))
    }

    /** Whether Read's one note about the library is still to show ([decideLibraryNote]). */
    fun libraryNote(): Boolean = store.getValue(LIBRARY_NOTE) == NOTE_SHOW

    fun libraryNoteSeen() = store.setValues(mapOf(LIBRARY_NOTE to NOTE_SEEN))

    /** What Home suggests: see [Suggest.next]. */
    private fun nextUp(now: Long, daysAway: Int): NextUp<ChapterEntry> = homePicks(now, daysAway).first

    /** Home's card ([nextUp]) and the chapter it would lead with within today's limit ([Suggest.current]). */
    private fun homePicks(now: Long, daysAway: Int): Pair<NextUp<ChapterEntry>, Candidate<ChapterEntry>?> {
        val path = storyPath()
        val chapters = path.flatMap { it.chapters }
        val place = readerPlace()
        // A story waiting on the scene it carries on from is never suggested ([sceneWaits]).
        val waits = sceneWaits(path)
        fun ready(c: ChapterEntry) = c.ready && c.series.id !in waits
        val left = resumed(chapters, place)
        val bySeries = path.associateBy { it.series.id }
        fun library(c: ChapterEntry) = c.series.kind == StoryKind.LIBRARY
        // A library chapter opened and left, its story not started, is a look: the story you were reading leads (#952).
        val resumed = left?.takeIf { Suggest.carriesOn(it, ::library) { c -> bySeries.getValue(c.series.id).readCount > 0 } }
        val lastSeries = chapters.filter { it.read }.maxByOrNull { it.story.readAt ?: 0 }?.series?.id
        // Kana you haven't practised count as something new, as they do for where the path starts.
        val unread = kanaState().unread
        val liked = likedGenres()
        val order = suggestOrder(path, liked, place)
        // The chapter you left part way, else the next kana warm-up while there is one, else as Suggest.current picks.
        val current = Suggest.current(
            path.map { it.chapters },
            start = startOf(path),
            open = ::ready,
            read = { it.read },
            last = path.indexOfFirst { it.series.id == lastSeries }.takeIf { it >= 0 },
            // A chapter added behind you comes next once, so it isn't missed (#374).
            resumed = resumed ?: chapters.firstOrNull { it.warmUp && !it.read } ?: chapters.firstOrNull { it.added },
            new = { !it.nothingNew || unread.isNotEmpty() && hasKana(it.chapter.story.id, unread) },
            branch = { isBranch(path[it].series) },
            waits = ::waitsOnGrammar,
            via = { lessonFor(it, chapters) },
            // Past the foundation and core, the library's best for you (#707).
            order = order,
            passed = { it.passed },
        ) // Else a chapter at your level, read for the story: any open one is its story's first unread (#800).
            ?: chapters.firstOrNull { ready(it) && !it.read }
        // Any story's next chapter with nothing new for you, worked out from what you know (#705), best first (#707).
        val nothingNew = nothingNew(path, liked, place).firstOrNull { it.story.id != current?.story?.id }
        // The "or" line (#952): under a library story, the main line's next; under the main line, the library story
        // you looked into and left, else the one you read last while it has more to read.
        val lastLibrary = path.filter { it.library && it.readCount > 0 && !it.finished }
            .maxByOrNull { e -> e.chapters.maxOf { it.story.readAt ?: 0 } }?.next?.takeIf(::ready)
        val alongside = Suggest.alongside(current, ::library, aside = left?.takeIf { it !== resumed } ?: lastLibrary) {
            Suggest.current(
                path.map { it.chapters },
                start = startOf(path),
                open = ::ready,
                read = { it.read },
                last = path.indexOfFirst { it.series.id == lastSeries && !it.library }.takeIf { it >= 0 },
                resumed = null,
                new = { !it.nothingNew || unread.isNotEmpty() && hasKana(it.chapter.story.id, unread) },
                branch = { isBranch(path[it].series) },
                waits = ::waitsOnGrammar,
                via = { lessonFor(it, chapters)?.takeIf { c -> !library(c) } },
                order = order.filter { !path[it].library },
                passed = { it.passed },
            )
        }
        val pace = pace(now)
        val currentCandidate = current?.let { candidate(it, place) }
        return Suggest.next(
            pace,
            due = pace.reviewsDue,
            current = currentCandidate,
            nothingNew = nothingNew?.let { candidate(it, place) },
            anyRead = chapters.any { it.read },
            daysAway = daysAway,
            overdue = pace.backlog && overdue(now),
            // With nothing to offer, the story that waits, in the order Home tries them, so Home says why (#800): one of
            // the foundation or core, or one you've started; a library story you haven't is left to "Opens as you learn".
            waiting = if (current != null) null else order.firstNotNullOfOrNull { i ->
                path[i].takeIf { s -> s.series.kind == StoryKind.FOUNDATION || s.series.kind == StoryKind.CORE || s.chapters.any { it.read || it.keptOpen } }
                    ?.first?.takeIf { c -> !c.ready && !c.warmUp }
            },
            alongside = alongside?.let { candidate(it, place) },
        ) to currentCandidate
    }

    /**
     * Each open story's next chapter with nothing new to learn, best first ([rankNothingNew]): the story you're
     * reading (the one you left part way, else read last), then others started, then genres you like, then the shortest.
     */
    fun nothingNew(
        path: List<SeriesEntry>,
        liked: Set<String> = likedGenres(),
        place: ReaderPlace? = readerPlace(),
        reading: String? = reading(path, place),
    ): List<ChapterEntry> {
        return rankNothingNew(path, liked, reading) { needs.getValue(it.chapter.story.id).running }
    }

    /** The story you're reading, by id: the one you left part way, else the one you read last. */
    fun reading(path: List<SeriesEntry>, place: ReaderPlace? = readerPlace()): String? {
        val chapters = path.flatMap { it.chapters }
        // A library story only looked into isn't the one you're reading (#952).
        return chapters.firstOrNull { it.story.id == place?.storyId && !it.read }?.series?.id
            ?.takeIf { id -> path.first { it.series.id == id }.let { !it.library || it.readCount > 0 } }
            ?: chapters.filter { it.read }.maxByOrNull { it.story.readAt ?: 0 }?.series?.id
    }

    /** Whether grammar locks [entry], so its story stops there rather than skip it ([Suggest.after]). */
    fun waitsOnGrammar(entry: ChapterEntry) = !entry.ready && !entry.read && entry.waitsFor == 0 && entry.gap.grammarLocked

    /**
     * The open chapter of [chapters] that brings in what [entry] waits on, as its lock sheet leads with ([LockInfo.grammar]),
     * when it's the first of its story you haven't read: Next never offers a later one first (#800).
     */
    fun lessonFor(entry: ChapterEntry, chapters: List<ChapterEntry>): ChapterEntry? =
        entry.missingTopics.firstNotNullOfOrNull { it.second }?.let { (_, c) -> chapters.firstOrNull { it.chapter.story.id == c.story.id } }
            ?.takeIf { c -> chapters.firstOrNull { it.series.id == c.series.id && !it.read && (!it.atLevel || it.added) && !(it.passed && !it.ready) } === c }

    /** Whether a review was due before today, so it slipped past a study day. */
    private fun overdue(now: Long): Boolean {
        val clock = clock()
        return store.count(
            // The level fill's first reviews wait on the budget, so they're never overdue.
            "SELECT EXISTS (SELECT 1 FROM card WHERE state = ? AND due_at < ? AND ${reviewsOf(fill = false)})",
            CardState.REVIEW.value,
            clock.startOf(clock.dayOf(now)),
        ) > 0
    }

    /** Where [path] starts: past its stories and chapters already at your level. */
    private fun startOf(path: List<SeriesEntry>): PathStart {
        // The foundation and core set the start; a library story never folds ([StoryPath.start]).
        val library = path.indices.filterTo(HashSet()) { path[it].library }
        val spine = path.indices.filter { it !in library }
        // All of them at your level, the library is where you start.
        val stories = spine.firstOrNull { !path[it].atLevel } ?: return PathStart(if (spine.isEmpty()) 0 else path.size, 0, library)
        return PathStart(stories, path[stories].atLevelCount, library)
    }

    /** The open chapter [place] was left on, if it's still unread. */
    private fun resumed(chapters: List<ChapterEntry>, place: ReaderPlace?): ChapterEntry? =
        place?.let { p -> chapters.firstOrNull { it.ready && !it.read && it.story.id == p.storyId } }

    private fun candidate(entry: ChapterEntry, place: ReaderPlace?) = Candidate(
        entry,
        newWords = entry.gap.words.size,
        teachesGrammar = entry.newTopic != null,
        // A place saved under another text size or font has pages that no longer line up (#955): only the chapter is known.
        resumePage = place?.takeIf { it.storyId == entry.story.id }?.let { if (pagesStillFit()) it.page else -1 } ?: 0,
        pages = place?.takeIf { it.storyId == entry.story.id && pagesStillFit() }?.pages ?: 0,
        opened = place?.storyId == entry.story.id,
        added = entry.isNew,
    )

    /** The chapter you left part way, as Home suggests finishing it: see [Suggest.unfinished]. */
    private fun unfinished(): Candidate<ChapterEntry>? {
        val place = readerPlace()
        // A warm-up adds no words to review, so the Review tab doesn't wait on one.
        return Suggest.unfinished(resumed(storyPath().flatMap { it.chapters }, place)?.takeIf { !it.warmUp }?.let { candidate(it, place) })
    }

    fun readerPlace(): ReaderPlace? {
        val parts = store.getValue("reader_place")?.split(':') ?: return null
        if (parts.size < 3) return null
        // One saved before the first word was (with the reader style in its place) has only its page.
        val p = parts.getOrNull(3)?.toIntOrNull()
        val i = parts.getOrNull(4)?.toIntOrNull()
        return ReaderPlace(
            parts[0].toLongOrNull() ?: return null,
            parts[1].toIntOrNull() ?: return null,
            parts[2].toIntOrNull() ?: return null,
            if (p != null && i != null) p to i else null,
        )
    }

    fun saveReaderPlace(place: ReaderPlace) {
        val at = place.at?.let { (p, i) -> ":$p:$i" } ?: ""
        store.setValues(mapOf("reader_place" to "${place.storyId}:${place.page}:${place.pages}$at", "reader_layout" to readerLayout()))
    }

    /** What decides how a chapter divides into pages: the reader's size, font and direction, and the system's text scale (pages are counted at it, so a saved count only holds at the same one, #955). */
    fun readerLayout(): String = readerStyle().let { "${it.size}/${it.font.name}/${it.vertical}/${appContext.resources.configuration.fontScale}" }

    /** Whether the saved reader place was counted under the layout in use now; one saved before layouts were kept can't say, so it doesn't. */
    private fun pagesStillFit(): Boolean = store.getValue("reader_layout") == readerLayout()

    fun clearReaderPlace() = store.deleteValue("reader_place")

    // ------------------------------------------------------------ summary

    /** What a review session would show now: the one count behind the Review badge, the Read tab and Home. */
    private data class Queue(val newCards: Int, val learning: Int, val reviews: Int, val reviewsDue: Int) {
        val total get() = newCards + learning + reviews

        /** Reviews due past today's limit. */
        val later get() = reviewsDue - reviews
    }

    private fun queue(settings: StudySettings, clock: StudyClock, now: Long, ahead: StudyAhead = ahead()): Queue =
        plan(settings, clock, now, ahead).queue

    /**
     * Cards each of [days] days opens with, today's as its queue stands now (#752): the later ones as
     * they'd open if every day's cards were done that day, by the queue's own rules, new English →
     * Japanese cards and the level fill's budget too ([ReviewBudget.forecast]). Tomorrow's is exact:
     * done today, it's tomorrow's queue, unless you read or answer something more.
     */
    private fun forecast(settings: StudySettings, clock: StudyClock, now: Long, days: Int): List<Int> {
        val today = clock.dayOf(now)
        val ahead = ahead()
        val plan = plan(settings, clock, now, ahead)
        val limits = plan.limits
        val reviews = IntArray(days)
        val fill = IntArray(days)
        val story = IntArray(days)
        val fillNew = IntArray(days)
        // Study more moves reviews' due days ([StudyAhead.daysAhead]) but not new cards'.
        for (c in store.upcoming(clock.startOf(today + days + ahead.daysAhead), clock.startOf(today + days))) {
            if (c.review) {
                val day = if (limits.isDue(c.dueAt, c.lastReviewAt)) 0 else (clock.dayOf(c.dueAt) - ahead.daysAhead - today).toInt().coerceIn(1, days - 1)
                (if (c.fill) fill else reviews)[day]++
            } else {
                val day = if (c.dueAt < limits.newDueBefore) 0 else (clock.dayOf(c.dueAt) - today).toInt().coerceIn(1, days - 1)
                (if (c.fill) fillNew else story)[day]++
            }
        }
        // What today's limits and budget hold back waits for tomorrow; learning cards stay learning.
        val later = (1 until days).map { d ->
            val tomorrow = d == 1
            ReviewBudget.Day(
                reviews = reviews[d] + if (tomorrow) plan.reviewsDue - plan.reviews else 0,
                learning = if (tomorrow) plan.learning else 0,
                storyProduction = story[d] + if (tomorrow) plan.storyWaiting - plan.story else 0,
                fill = fill[d] + if (tomorrow) plan.fillWaiting - plan.fill.reviews else 0,
                production = fillNew[d] + if (tomorrow) plan.fillNewWaiting - plan.fill.production else 0,
            )
        }
        return listOf(plan.queue.total) + ReviewBudget.forecast(later, settings.newPerDay, settings.reviewCap, ReviewBudget.productionCap(plan.fillLeft))
    }

    /** Word cards waiting now. */
    fun cardsDue(now: Long): Int {
        val settings = settings()
        return queue(settings, clock(settings), now).total
    }

    fun summary(now: Long): Summary {
        val settings = settings()
        val clock = clock(settings)
        val today = clock.dayOf(now)
        val queue = queue(settings, clock, now)
        val kana = kanaState()
        val active = activeDays(clock)
        val started = store.count("SELECT COUNT(*) FROM card WHERE state != ?", CardState.NEW.value) > 0
        return Summary(
            newCards = queue.newCards,
            learning = queue.learning,
            reviews = queue.reviews,
            streak = Streak.current(active, today),
            activeToday = today in active,
            daysAhead = ahead().daysAhead,
            reviewedToday = store.count("SELECT COUNT(*) FROM review_log WHERE day = ? AND kind = 0", today),
            correctToday = store.count("SELECT COUNT(*) FROM review_log WHERE day = ? AND correct = 1 AND kind = 0", today),
            today = today,
            answersPerDay = store.answersPerDay(today - 370),
            readDays = store.storyReadTimes().map(clock::dayOf).toSet(),
            comingUp = forecast(settings, clock, now, 8).drop(1),
            started = started,
            kana = kanaCounts(now, kana),
            kanaLearned = if (kana.done) kana.toLearn.size else 0,
            kanaClearToday = kana.done && store.getValue("kana_clear_day")?.toLongOrNull() == today,
            unfinished = unfinished(),
        )
    }

    /** The arguments for [REVIEW_DUE], in order. */
    private fun reviewDueArgs(limits: DailyLimits) =
        listOf(limits.endOfToday, limits.reviewDueBefore, limits.answeredSince)

    companion object {
        /**
         * Review cards not suspended that are the level fill's first reviews ([ProgressStore.FILL_FIRST]),
         * else the rest that come up: never a word confirmed known ([ProgressStore.FILL_KNOWN]).
         */
        private fun reviewsOf(fill: Boolean) =
            if (fill) "suspended = 0 AND ${ProgressStore.FILL_FIRST}" else "suspended = 0 AND NOT ${ProgressStore.FILL_FIRST} AND NOT ${ProgressStore.FILL_KNOWN}"

        /** A card whose word was filled in by reading level: its Japanese → English card began that way. */
        private val FILLED = ProgressStore.FILLED_WORD

        /**
         * An unlocked English → Japanese card waiting, a [filled] word's or a story word's: args its
         * state, direction and the instant it's due before.
         */
        private fun newProduction(filled: Boolean) =
            "state = ? AND direction = ? AND due_at < ? AND suspended = 0 AND NOT ${ProgressStore.FILL_KNOWN} AND ${if (filled) "" else "NOT "}$FILLED"

        /** "day:room": what the day's review budget left for the level fill when the day began ([budgetRoom]). */
        private const val BUDGET = "review_budget"

        /** The words the last level fill covered, so a later one fills only words new to the lists. */
        private const val LEVEL_WORDS = "level_words"
        /** The grammar topics a level fill has covered, so a later one meets only topics new to the stories. */
        private const val LEVEL_TOPICS = "level_topics"
        /** When [LEVEL_WORDS] was last checked against the lists ([fillKey]). */
        private const val LEVEL_FILL = "level_fill"
        /** The chapters, by path id, that aren't new to you: every one not behind you, and those pointed out ([AddedChapters]). */
        private const val CHAPTERS_LISTED = "chapters_listed"
        /** The chapters, by path id, pointed out as added behind you: they stay [ChapterEntry.addedBehind] once [CHAPTERS_LISTED] has them. */
        private const val CHAPTERS_PASSED = "chapters_passed"
        /** The branch story Home last named, its day, and those it won't name again ([BranchMention.Record]). */
        private const val BRANCH_MENTION = "branch_mention"
        /** The library genres you like, as comma-separated ids; empty once asked and skipped (#684). */
        private const val GENRES_LIKED = "genres_liked"
        /** When each library story first opened for you, `id:millis` pairs ([libraryOpened], #904). */
        private const val LIBRARY_OPENED = "library_opened"
        /** Whether Read's note about the library is still to show: [NOTE_SHOW] or [NOTE_SEEN]. */
        private const val TILDE_NOTE = "tilde_note"
        private const val LIBRARY_NOTE = "library_note"
        /** Set once you've tapped a word in a story yourself ([showsTapIntro]). */
        internal const val WORD_TAPPED = "word_tapped"
        private const val NOTE_SHOW = "show"
        private const val NOTE_SEEN = "seen"
        /** The kana notes shown, each with the chapter it's shown in ([KanaNotes.format]). */
        private const val KANA_NOTES = "kana_notes"
        /** Where you met each grammar topic: the chapter its lesson came before ([GrammarFirst]). */
        private const val GRAMMAR_FIRST = "grammar_first"

        /**
         * The level and dictionary ([Dictionary.version]) the words of [LEVEL_WORDS] were last
         * checked for: an app update that keeps the dictionary keeps it, so the catch-up is skipped.
         * It covers the dictionary's words only; grammar topics come from the app's code, not the
         * dictionary, so a change to them needs its own check.
         */
        internal fun fillKey(level: Int, dictionary: String) = "$level:$dictionary"

        /** DailyLimits.isDue in SQL. */
        private const val REVIEW_DUE =
            "(due_at < ? OR (due_at < ? AND (last_review_at IS NULL OR last_review_at < ?)))"

        private const val FORECAST_DAYS = 30
        private const val HISTORY_DAYS = 30

        /** Words started within this many days are new on Home. */
        private const val RECENT_DAYS = 7

        /** Words you haven't started to list on a kanji's page. */
        private const val MORE_WORDS = 12

        /** How far into the stories to look for a word to show a new kana in. */
        private const val KANA_EXAMPLE_CHAPTERS = 120
        private const val KANA_EXAMPLE_WORDS = 200
        private const val KANA_EXAMPLE_GLOSS = 25

        @Volatile private var instance: Repository? = null

        fun get(context: Context): Repository =
            instance ?: synchronized(this) {
                instance ?: Repository(context.applicationContext).also { instance = it }
            }
    }
}
