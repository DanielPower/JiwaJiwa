package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.HomeBuilt
import ca.danielpower.jstudy.core.HomeRefresh
import ca.danielpower.jstudy.core.ImportPlan
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLookNote
import ca.danielpower.jstudy.core.KanaLooks
import ca.danielpower.jstudy.core.KanaPreview
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.KanaUnit
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PhoneVoice
import ca.danielpower.jstudy.core.PreviewKana
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.data.BackupException
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.LinePreview
import ca.danielpower.jstudy.data.Entry
import ca.danielpower.jstudy.data.GrammarRow
import ca.danielpower.jstudy.data.KanaExample
import ca.danielpower.jstudy.data.KanjiDetail
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.SpeechSettings
import ca.danielpower.jstudy.audio.Clips
import ca.danielpower.jstudy.audio.SpokenLine
import ca.danielpower.jstudy.audio.StoryVoice
import ca.danielpower.jstudy.core.Voices
import ca.danielpower.jstudy.data.Reminder
import ca.danielpower.jstudy.data.Stats
import ca.danielpower.jstudy.reminder.DailyReminder
import ca.danielpower.jstudy.data.RenshuuClient
import ca.danielpower.jstudy.data.RenshuuException
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.StoryUse
import ca.danielpower.jstudy.data.Summary
import ca.danielpower.jstudy.data.Undo
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.WordDetail
import ca.danielpower.jstudy.data.WordStatus
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ca.danielpower.jstudy.core.gateHeld

data class ReviewCard(
    val card: Card,
    val word: Word,
    /** Furigana on the front, from the word's mastery. */
    val furigana: FuriganaMode,
    val mastery: Int,
    /** The stories' kana spelling, heading the card in place of the dictionary's kanji (ついに, not 遂に). */
    val written: String? = null,
    /** The reading in romaji, while a kana in it isn't clear yet: on the answer side. */
    val romaji: String? = null,
    /** And on the front too, while a kana in it hasn't been practised at all. */
    val romajiOnFront: Boolean = false,
    /** A noun you've met as a verb with する in a story: headed 運転(する), so its gloss reads as the verb too (#808). */
    val asVerb: Boolean = false,
)

/**
 * A review card for [word], headed as the stories write it ([Headword.onCard]), with (する) once you've
 * met it [asVerb]. Its romaji reads the kana the card shows: あっち is acchi, not the dictionary's あちら.
 */
internal fun reviewCard(card: Card, word: Word, mastery: Int, storySpelling: String?, kanaState: KanaState?, asVerb: Boolean = false): ReviewCard {
    val written = Headword.onCard(storySpelling, word.display)
    val reading = written ?: word.kana
    val kana = KanaCourse.unitsIn(reading).map { it.text }
    val unclear = kanaState?.unclear.orEmpty()
    return ReviewCard(
        card, word, MasteryRules.furigana(mastery), mastery,
        written = written,
        romaji = Romaji.of(reading).takeIf { kana.any { it in unclear } },
        romajiOnFront = kanaState?.unread.orEmpty().let { unread -> kana.any { it in unread } },
        asVerb = asVerb,
    )
}

data class ReviewCounts(val new: Int, val learning: Int, val review: Int)

enum class StatusFilter(val label: String) {
    ALL("All"),
    NOT_STARTED("Not started"),
    STUDYING("Studying"),
    SUSPENDED("Suspended"),
    ;

    fun matches(status: WordStatus?): Boolean {
        val started = status != null && status.state != CardState.NEW
        val suspended = status?.suspended == true
        return when (this) {
            ALL -> true
            NOT_STARTED -> !started && !suspended
            STUDYING -> started && !suspended
            SUSPENDED -> suspended
        }
    }
}

/** A dictionary list row; [met] when a chapter you've read has the word, so it leads with the stories' sense. */
data class DictionaryRow(val entry: Entry, val status: WordStatus?, val met: Boolean = false) {
    /** The meaning the row leads with, and the first sense after it when that's another one (#363). */
    val glosses: Pair<String, String?> get() = entry.meanings.row(met)
}

sealed interface Screen {
    data object Loading : Screen
    data class Home(val dashboard: Dashboard) : Screen

    /** The Review tab: today's cards, study days, and the way into a session. */
    data class ReviewTab(val summary: Summary) : Screen
    data class Review(
        val current: ReviewCard,
        val revealed: Boolean,
        /** Whether furigana is currently visible on the front. */
        val furiganaVisible: Boolean,
        val counts: ReviewCounts,
        val canUndo: Boolean,
        /** Say under the counts that learning words come back, while their count looks stuck. */
        val comesBackHint: Boolean = false,
        /** When the answer showed, so a double tap on Show answer can't grade the card (#461). */
        val revealedAt: Long? = null,
    ) : Screen

    /** Only learning steps remain and none is due yet. */
    data class Waiting(val dueAt: Long, val counts: ReviewCounts) : Screen
    /** [moreProduction]: whether "Study more" would bring in English → Japanese cards. */
    data class Done(val summary: Summary, val moreProduction: Boolean) : Screen
    data class Settings(
        val settings: StudySettings,
        val attribution: String,
        /** The JLPT level you can already read, or [ReadLevel.NONE]. */
        val readLevel: Int,
        val levelCounts: Map<Int, Int>,
        val reminder: Reminder,
        /** The result of the last backup export or import. */
        val backupMessage: String? = null,
        /** Whether that export or import failed. */
        val backupFailed: Boolean = false,
        /** When a backup was last saved, if ever. */
        val lastBackup: Long? = null,
        /** Which kana you read already. */
        val kana: KanaKnown = KanaKnown.BOTH,
    ) : Screen

    /** First run, a page at a time: the kana and level you can already read, reading direction, and the reminder. */
    data class Setup(
        val levelCounts: Map<Int, Int>,
        /**
         * Which kana you can read already: none picked until you tap one, since
         * anything but Both skips the level page and Next shouldn't decide that (#656).
         */
        val kana: KanaKnown? = null,
        val readLevel: Int = ReadLevel.NONE,
        /** Whether stories are set vertically, as in the reader's settings menu. */
        val vertical: Boolean = false,
        /** The daily reminder's time, if you chose one. */
        val reminderMinute: Int?,
        val page: SetupPage = SetupPage.WELCOME,
        /** The library's genres, for "What do you like to read?"; none until they're read in the background. */
        val genres: List<Genre> = emptyList(),
        /** The reading levels that open the library's door ([Repository.libraryLevels]); none until worked out. */
        val libraryLevels: Set<Int> = emptySet(),
        /** The genres ticked, in the library's order: none to begin with, as on the Kana page (#656). */
        val liked: List<String> = emptyList(),
    ) : Screen {
        /**
         * The pages this setup shows. Your level and the reading direction
         * only for someone who reads both kana: anyone still learning kana
         * starts from the first story, and vertical text waits until they're done.
         * What you like to read only when your level opens the library already;
         * anyone else is asked at its door (#684).
         */
        val pages: List<SetupPage> get() = SetupPage.entries.filter {
            when (it) {
                SetupPage.LEVEL, SetupPage.DIRECTION -> kana == KanaKnown.BOTH
                SetupPage.GENRES -> asksGenres
                else -> true
            }
        }

        /** Whether setup asks what you like to read: your level has the library's door open (#684). */
        val asksGenres: Boolean get() = startLevel in libraryLevels && genres.isNotEmpty()

        /**
         * The counter over each page: "Step 2 of 5". The welcome page is a greeting, so it has
         * none and the kana page is step 1. Which pages follow depends on the kana answer and the
         * level, so the total is only worked out once kana is answered; before that the
         * page says just "Step 1", and never a total that could turn out wrong (#335, #841).
         * The level can still change the total (the genre page), live, on the page you pick it.
         */
        val stepLabel: String? get() {
            if (page == SetupPage.WELCOME) return null
            val counted = pages.filter { it != SetupPage.WELCOME }
            val step = counted.indexOf(page) + 1
            if (step == 0) return null
            return if (kana == null) "Step $step" else "Step $step of ${counted.size}"
        }

        /** Whether Next can leave this page: not the kana page until one is picked. */
        val canGoOn: Boolean get() = page != SetupPage.KANA || kana != null

        /** The level setup saves: none while kana are still to learn, even if one was picked before going back. */
        val startLevel: Int get() = if (kana == KanaKnown.BOTH) readLevel else ReadLevel.NONE
    }

    /** Kana practice: a new set's intro, its questions, then how you did. */
    data class Kana(
        val step: KanaStep,
        /** New kana and kana to check still to get right, as the header counts show. */
        val newLeft: Int = 0,
        val checkLeft: Int = 0,
        /** How far through the sitting, from 0 to 1. */
        val progress: Float = 0f,
    ) : Screen

    data class StatsPage(val stats: Stats) : Screen

    data class Dictionary(
        val query: String,
        /** JLPT levels to show; empty shows all. */
        val levels: Set<Int>,
        val status: StatusFilter,
        val rows: List<DictionaryRow>,
        /** The grammar topics, while the Grammar tab is showing in place of the words. */
        val grammar: List<GrammarRow>? = null,
        /** The kana chart, while the Kana tab is showing. */
        val kana: KanaChart? = null,
    ) : Screen

    data class WordPage(
        val detail: WordDetail,
        val clock: StudyClock,
        /** Opened from a locked chapter's sheet, so the page offers "Learn this word" (#938). */
        val fromLock: Boolean = false,
    ) : Screen

    data class KanjiPage(val detail: KanjiDetail) : Screen

    data class RenshuuImport(val step: ImportStep) : Screen

    data class Stories(
        /** The stories that come with the app, in order, ready or not. */
        val path: List<SeriesEntry>,
        /** The kana warm-ups a learner who read neither kana skipped ahead of, listed below the stories (#224). */
        val aside: SeriesEntry? = null,
        /** Today's new words against the daily limit, and reviews waiting. */
        val pace: Pace? = null,
        /** Open chapters you haven't read that have nothing new to learn. */
        val nothingNew: List<ChapterEntry> = emptyList(),
        /** Where you left a chapter part way, for its story's bar. */
        val place: ReaderPlace? = null,
        /** Why a story under Locked for now is locked, once you tap it. */
        val lock: LockInfo? = null,
        /** Each listed chapter's first line: in kana or with romaji under it where it isn't shown as written, and as it's said ([Repository.firstLines]), by chapter id. */
        val lines: Map<String, LinePreview> = emptyMap(),
        /** The chapter Home suggests, whose story leads the list as "Next on your path". */
        val next: ChapterEntry? = null,
        /** What each open main-line story follows that you haven't read, by story id ([Repository.follows]). */
        val follows: Map<String, String> = emptyMap(),
        /** Stories set in the foundation waiting on the chapter they carry on from, by id, with that chapter: "Opens after …". */
        val sceneWaits: Map<String, String> = emptyMap(),
        /** The ids of the stories off the main line ([Repository.isBranch]), as Home counts them. */
        val offMain: Set<String> = emptySet(),
        /** The story you're reading, by id ([Repository.reading]): Read's headline stays on it while Home offers something else (#875). */
        val reading: String? = null,
        /** Asked for from the limit sheet: the chapters with nothing new lead, as they do past the limit (#311). */
        val nothingNewFirst: Boolean = false,
        /** The library's genres, in the order its chips show them. */
        val genres: List<Genre> = emptyList(),
        /** The genre ids you like ([Repository.likedGenres]): ranked first, nothing hidden. */
        val liked: Set<String> = emptySet(),
        /** Whether you've said what you like or skipped it, so the library door doesn't ask again. */
        val genresAsked: Boolean = true,
        /** "What do you like to read?" is open over the list. */
        val picking: Boolean = false,
        /** The one note telling someone who read before the library that it's new ([Repository.libraryNote]). */
        val libraryNote: Boolean = false,
        /** Whether a card says a story's JLPT level: only once a reading level is picked (#90). */
        val showLevel: Boolean = false,
        /** When each library story first opened for you ([Repository.libraryOpened]), by id, and the time now, for the "New" mark (#904). */
        val opened: Map<String, Long> = emptyMap(),
        val now: Long = 0,
        /**
         * Which time you came to Read: the list's scroll, folds and view last as long as this does, and so do the
         * lock sheet's, per chapter ([rememberLockFolds]; #973).
         */
        val visit: Long = 0,
    ) : Screen

    /** A story with more than one chapter: its chapters, and why one is locked once you tap it. */
    /** [lines] and [visit] as for [Stories]. */
    data class Series(val entry: SeriesEntry, val lock: LockInfo? = null, val lines: Map<String, LinePreview> = emptyMap(), val visit: Long = 0) : Screen

    data class StoryReader(
        val reading: StoryReading,
        val style: ReaderStyle,
        /** For a chapter, where it sits in its story. */
        val chapter: ChapterEntry? = null,
        /** For a chapter, what to read next: the story's next open chapter, or the next story on the path. */
        val next: NextStep? = null,
        /** For a path story, once read: what reading it did for your words. */
        val impact: ReadImpact? = null,
        /** For a path story, once read: today's pace, and something with nothing new to read when there's no [next]. */
        val pace: Pace? = null,
        val rest: NextStep? = null,
        /** For a chapter, once read: why its story's next chapter isn't open, when the gate on N4 grammar holds it ([gateHeld]). */
        val held: String? = null,
        /** For a chapter read for the first time: the story it finished, or the whole path with it (#951). */
        val finished: Finished? = null,
        /** For a grammar page opened before a chapter: that chapter, to read once it's done. */
        val then: NextStep? = null,
        /** The page to open on, when coming back from a grammar page. */
        val startPage: Int = 0,
        /** Or a word to open on the page of, with its sentence shown: from a word's page. */
        val startAt: Pair<Int, Int>? = null,
        /** Or the first word of the page you left the chapter on, to open on the page that has it now. */
        val resumeAt: Pair<Int, Int>? = null,
        /** Words you said you forgot: each gets a Wrong review when you finish. */
        val forgotten: Set<Long> = emptySet(),
        /** Words the finished story started that you said you already know. */
        val knewNew: Set<Long> = emptySet(),
        /** Vertical text just came back, with every kana clear: the reader's gear marks it until its menu is opened. */
        val verticalNew: Boolean = false,
        /** Once read: the cast met in other chapters you'd read, so the end page's "New faces" leaves them out (#684). */
        val metBefore: Set<String> = emptySet(),
        /** On warm-up 1, until you've tapped a word yourself: its first word, whose pane opens on its own (#843). */
        val tapIntro: Pair<Int, Int>? = null,
        /** Whether a grammar page has already explained ～ (#832): later pages fold it under a row instead of opening with it. */
        val tildeSeen: Boolean = false,
    ) : Screen {
        /**
         * What to reopen after Android stops the app in the background (#462): the chapter being read, or the grammar
         * page, with the chapter it leads into; not a finished chapter's end page.
         */
        val reopens: Reopen? get() = if (impact != null) null else Reopen(reading.story.id, then?.storyId)
    }
}

/** What kana practice shows. */
sealed interface KanaStep {
    /**
     * A new set: its row's [line], each kana, its sound, and a word from the
     * stories with it in, by kana, then any lookalikes to tell apart. Or, as
     * a chapter's [preview], the kana in it you haven't practised, each in its word,
     * then any listed ahead for a later word, under [comingUp]'s line for that word.
     */
    data class Intro(
        val units: List<KanaUnit>,
        val examples: Map<String, KanaExample>,
        val set: Int,
        val line: String,
        val looks: List<KanaLookNote>,
        val preview: Boolean = false,
        val comingUp: List<Pair<String, List<String>>> = emptyList(),
        /** "like あ" for a katakana whose hiragana you've met, by kana. */
        val likes: Map<String, String> = emptyMap(),
    ) : KanaStep

    /** A page on what's new in a set, before its [intro]; [examples] for the borrowed sounds' rows, by kana. */
    data class Lesson(val lesson: KanaLesson, val intro: Intro, val examples: Map<String, KanaExample>) : KanaStep

    /**
     * A question, shown at [shownAt], about a kana from this sitting's new set
     * or not ([fresh]); once answered (at [answeredAt]), what you [picked] and how it went.
     */
    data class Ask(
        val question: KanaQuestion,
        val shownAt: Long,
        val fresh: Boolean,
        val picked: String? = null,
        val result: KanaResult? = null,
        val answeredAt: Long? = null,
    ) : KanaStep

    /**
     * The end: how many kana were new and how many checked, the chart, how
     * many of today's new kana have their second look later, how many kana
     * the next set has ([more], none once they're all in), and the word cards
     * waiting next when Start studying began it.
     */
    data class Done(val learned: Int, val checked: Int, val chart: KanaChart, val later: Int, val more: Int, val cardsNext: Int) : KanaStep
}

/** The kana chart: every kana's stage, and today, to pick out the ones met today. */
data class KanaChart(val state: KanaState, val today: Long)

/** Past today's limit, a story that would add [adding] new words, before it opens. */
data class LimitPrompt(
    val storyId: Long,
    val title: String,
    /** "Chapter 2", for a story with more than one. */
    val chapter: String?,
    val adding: Int,
    val newToday: Int,
    /** Whether anything with nothing new is open to read instead. */
    val nothingNewOpen: Boolean,
)

/**
 * What reading a path story did: the words you first saw for it, and the
 * ones that crossed into known (mastery 40, where furigana hides) or
 * mastered (70, where it's gone).
 */
data class ReadImpact(
    val seen: List<Word>,
    val known: List<Word>,
    val mastered: List<Word>,
    /** The grammar topic it teaches, learned on its page before the chapter; only the first time it's read. */
    val topic: GrammarTopic? = null,
    /** The words you tapped while reading it, the new ones aside, in story order. */
    val lookedUp: List<Word> = emptyList(),
)

/** The next chapter to read, and how to name it on the button. */
/** A chapter to go to, and its button's label; [back] is a quieter link to pick up at your first unread chapter. */
/** [branch] is a quieter link to a new story finishing the chapter opened. */
/**
 * A way on from a chapter's end page. A library story it opened ([libraryStory], by story id) is a link to that
 * story's page under the line "Now open in your Library", with its [label] the story's name (#904).
 */
/**
 * A way on from a chapter's end page. [overLimit] when reading it goes past today's new-word limit, with [nothingNew],
 * Home's pick then, as a quiet second way on (#994).
 */
data class NextStep(
    val storyId: Long,
    val label: String,
    val branch: NextStep? = null,
    val libraryStory: String? = null,
    val overLimit: Boolean = false,
    val nothingNew: NextStep? = null,
)

/** A chapter or grammar page ([id]) to reopen, and the chapter a grammar page leads into ([then]). */
data class Reopen(val id: Long, val then: Long? = null)



enum class SetupPage { WELCOME, KANA, LEVEL, DIRECTION, GENRES, REMINDER }

sealed interface ImportStep {
    data class EnterKey(val error: String? = null) : ImportStep
    data class Fetching(val page: Int, val pages: Int) : ImportStep
    data class Preview(val plan: ImportPlan) : ImportStep
    data object Applying : ImportStep
    data class Done(val updated: Int) : ImportStep
}

class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val _screen = MutableStateFlow<Screen>(Screen.Loading)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    // Kept outside the database so the theme is right from the first frame.
    private val display = app.getSharedPreferences("display", Context.MODE_PRIVATE)
    private val _theme = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == display.getString("theme", null) } ?: ThemeMode.AUTO,
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    /** Shown over the screen you tapped a story on. */
    private val _limit = MutableStateFlow<LimitPrompt?>(null)
    val limit: StateFlow<LimitPrompt?> = _limit.asStateFlow()

    /** Cards a review session would show now, for the Review tab's badge. */
    private val _due = MutableStateFlow(TabBadge(0))
    val due: StateFlow<TabBadge> = _due.asStateFlow()

    /** Whether JLPT levels are shown: once you've said which you can read ([LocalShowLevels]). */
    private val _showLevels = MutableStateFlow(false)
    val showLevels: StateFlow<Boolean> = _showLevels.asStateFlow()

    /** How stories are read aloud. */
    private val _speech = MutableStateFlow(SpeechSettings())
    val speech: StateFlow<SpeechSettings> = _speech.asStateFlow()

    // The stories' recordings, downloaded as chapters open.
    private val clips = Clips(app)

    // The phone's speech engine, started the first time something is read aloud or a reader opens.
    private var voiceEngine: StoryVoice? = null
    private val voice: StoryVoice get() = voiceEngine ?: StoryVoice(getApplication(), clips).also { voiceEngine = it }
    val voiceState: StateFlow<StoryVoice.State> get() = voice.state

    private lateinit var repo: Repository
    private var session: StudySession? = null
    // Where Back goes from a grammar page: the screen it was opened from.
    private var beforeGrammar: Screen? = null
    // The page the open story is on, and its first word, set from the main thread.
    @Volatile private var readerPage = 0
    @Volatile private var readerFirst: Pair<Int, Int>? = null
    private var undo: Undo? = null
    private val lock = Mutex()
    // The Home on screen and what it was built from, so a resume moments later keeps it (#315).
    private var homeBuilt: Pair<Screen.Home, HomeBuilt>? = null

    /** The JLPT words. Other words join the list when a search finds them or you've started them. */
    private var entries: List<Entry>? = null
    private var entryIds: Set<Long> = emptySet()
    private var statuses: Map<Long, WordStatus> = emptyMap()
    private var met: Set<Long> = emptySet()
    private var lastDictionary: Screen.Dictionary? = null

    /** Where Back goes from kanji pages and the words opened from them, most recent last. */
    private val trail = ArrayDeque<Screen>()
    /**
     * Counts the times Read or a story's page was come to afresh, so Back to one keeps its place and a new visit
     * starts at the top. Saved, as [App]'s holder keeps each visit's state across process death: counting from
     * 0 again would hand a new visit an old one's scroll and folds.
     */
    private var visits: Long
        get() = saved.get<Long>(VISITS) ?: 0L
        set(value) { saved[VISITS] = value }
    private var searchJob: Job? = null
    private var importJob: Job? = null

    // Whether the open story's end has been reached.
    private var readingFinished = false
    // For the open path story: your mastery when it opened, and the words you
    // looked up, which reading doesn't credit.
    private var masteryAtOpen: Map<Long, Int> = emptyMap()
    // Tapped on the main thread, read when the story ends.
    private val lookedUpWords: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    // The chapter end page a review was started from, for closing it.
    private var reviewFrom: Screen.StoryReader? = null
    // Home or the Review tab, when the open chapter was started there: Back goes back to it, not to the story's list.
    private var chapterFrom: Screen? = null
    // Kana practice: the sitting, whether word cards follow it, and the tab it was started from.
    private var kanaSession: KanaSession? = null
    /** "Can't listen now" was tapped this sitting: no more questions by sound until it ends. */
    private var kanaNoSound = false
    // The new set's lesson or intro, held until the checks before it are done.
    private var kanaIntro: KanaStep? = null

    /** Lessons still to show after the one open, before a preview's kana (#299). */
    private var kanaLessonsAfter: List<KanaLesson> = emptyList()
    private var kanaThenCards = false
    // A kana warm-up's chapter, opened once its row's practice is done.
    private var kanaThenStory: Long? = null
    private var kanaFromReviewTab = false
    // Today's set waited for the sitting's checks (#842): it goes on to it once they're done (#927).
    private var kanaSetHeld = false
    // Kana checked earlier in the sitting, before it went on to a held set, for the done page's count.
    private var kanaCheckedBefore = 0
    // How far the sitting's progress line has got: it never goes back when a miss adds a question.
    private var kanaProgressShown = 0f
    // The study day a new set's intro was closed on: Start studying leaves that set out then, so it still reaches the cards.
    private var kanaSetPutOff: Long? = null
    // The chapter a kana preview is before, with its step to learn: it opens once the preview's done or skipped.
    private var kanaPreviewFor: Pair<SavedStory, StepToLearn?>? = null
    // The kana not clear yet as the review session began, for its cards' romaji.
    private var reviewKana: KanaState? = null
    // The nouns met as a verb with する as the session began, so its cards head them 運転(する) (#808).
    private var reviewVerbs: Set<Long> = emptySet()

    init {
        // The chapter open when Android stopped the app in the background, and its page's first word (#462). Saved
        // state outlives that but not closing the app, so a launch from the icon still starts on Home.
        val reopen = saved.get<Long>(READER)?.let { Reopen(it, saved.get<Long>(READER_THEN)) }
        val reopenAt = saved.get<IntArray>(READER_AT)?.let { it[0] to it[1] }
        viewModelScope.launch {
            _screen.collect { screen ->
                val reopens = (screen as? Screen.StoryReader)?.reopens
                if (reopens != saved.get<Long>(READER)?.let { Reopen(it, saved.get<Long>(READER_THEN)) }) {
                    saved[READER] = reopens?.id
                    saved[READER_THEN] = reopens?.then
                    saved.remove<IntArray>(READER_AT)
                }
            }
        }
        launchIo {
            repo = Repository.get(getApplication())
            // Copied out of the app on a fresh install or a new dictionary: a first run has it ready by the time
            // setup is done; after an update Home uses the old one meanwhile (#535).
            repo.prepareDictionary()
            repo.prepareStories()
            _speech.value = repo.speechSettings()
            DailyReminder.schedule(getApplication(), repo.reminder())
            repo.decideLibraryNote(fresh = repo.needsSetup())
            if (repo.needsSetup()) {
                _screen.value = Screen.Setup(repo.levelCounts(), reminderMinute = null)
                findLibraryLevels()
            } else {
                // The level catch-up's words need the new dictionary's levels: while it unpacks, Home shows first and
                // they follow it. Its grammar doesn't, so Home never offers a lesson for a topic at your level.
                if (repo.dictionaryUpdating()) {
                    repo.catchUpLevelGrammar()
                    catchUpAfterUnpack()
                } else {
                    repo.catchUpReadLevel(now())
                }
                if (reopen != null && repo.story(reopen.id) != null) {
                    refreshBadge()
                    val then = reopen.then?.let { repo.story(it) }?.let { afterLesson(it, repo.story(reopen.id)?.let(repo::topicOfPage)) }
                    showStory(reopen.id, then = then, resume = reopenAt)
                } else {
                    showHome()
                }
            }
        }
    }

    /** Fills in words that joined your level once the update's dictionary is in, then Home again if it changed. */
    private fun catchUpAfterUnpack() {
        viewModelScope.launch(Dispatchers.IO) {
            // Waits outside [lock], so nothing else waits on it; a failure is the next to ask's to report.
            if (runCatching { repo.dictionary }.isFailure) return@launch
            // Beside the taps, not in their queue: the store lets one write at a time (#665).
            repo.catchUpReadLevel(now())
            launchIo { (_screen.value as? Screen.Home)?.let { if (!homeCurrent(it)) showHome() } }
        }
    }

    /**
     * Runs [block] on an IO thread after every one started before it, holding [lock], which keeps the
     * view model's own state to one at a time and taps in order. It's taken in call order, on the
     * caller's thread, and let go on the IO thread as soon as [block] ends, so the next never waits for
     * the main thread to come free (#665: a tap right after launch queued behind Home's first frame).
     * Progress writes keep to one at a time in the store ([ProgressStore.writing]).
     */
    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
            lock.withLock {
                // Taken without waiting, it's still on the caller's thread: on to an IO thread.
                yield()
                block()
            }
        }
    }

    private fun now() = System.currentTimeMillis()

    /** Recount the Review tab's badge. Most screens do this on the way in. */
    private fun refreshBadge(at: Long = now()) {
        _due.value = TabBadge(repo.cardsDue(at), (repo.kanaCounts(at)?.due ?: 0) > 0)
        _showLevels.value = repo.readLevel() != ReadLevel.NONE
    }


    private fun showHome() {
        reviewFrom = null
        trail.clear()
        session = null
        undo = null
        // The badge and Home counted at one moment, so they share the queue and the path's reads (#980).
        val at = now()
        val home = Screen.Home(
            repo.onePath {
                refreshBadge(at)
                repo.dashboard(at).let { d -> homeBranch(d).let { b -> d.copy(branch = b, branchGenre = b?.let(::primaryGenre)) } }
            },
        )
        // A chapter added behind you is pointed out once (#374): this Home shows it, the next won't.
        (home.dashboard.next as? NextUp.Read)?.chapter?.takeIf { it.item.added }?.let { repo.surfaceAdded(listOf(it.item)) }
        homeBuilt = home to HomeBuilt(home.dashboard.today, now(), repo.progressStamp())
        _screen.value = home
        viewModelScope.launch(Dispatchers.IO) { repo.saveWordGraph() }
    }

    private fun homeBranch(d: Dashboard): SeriesEntry? = homeBranch(repo, d)

    /** [entry]'s first genre by its label, if it has one. */
    private fun primaryGenre(entry: SeriesEntry): String? =
        entry.series.genres.firstOrNull()?.let { id -> repo.genres().firstOrNull { it.id == id }?.label }

    /** Whether [screen] is the Home last built, moments ago, today, with nothing written since. */
    private fun homeCurrent(screen: Screen.Home): Boolean {
        val (home, built) = homeBuilt ?: return false
        val now = now()
        return home === screen && !HomeRefresh.needed(built, repo.clock().dayOf(now), now, repo.progressStamp())
    }

    fun goHome() = launchIo { showHome() }

    /**
     * Back in the app: counts change with the clock (cards fall due, the day rolls over at 4am), so a
     * tab shows them afresh, and the Review badge with it. A review, a chapter or kana practice is left as it is.
     */
    fun onResume() = launchIo {
        when (val screen = _screen.value) {
            // Not the Home a cold start has only just built: see HomeRefresh.
            is Screen.Home -> if (!homeCurrent(screen)) showHome()
            is Screen.ReviewTab -> showReviewTab()
            // Unless a locked story's sheet is open over it.
            is Screen.Stories -> if (screen.lock == null) showStories(screen.nothingNewFirst) else refreshBadge()
            is Screen.Series, is Screen.Dictionary -> refreshBadge()
            else -> {}
        }
    }

    /** Leave a review: back to the chapter end page it started from, else Home. */
    fun closeReview() = launchIo {
        val from = reviewFrom ?: return@launchIo showHome()
        reviewFrom = null
        session = null
        undo = null
        refreshBadge()
        _screen.value = from.copy(pace = from.pace?.let { repo.pace(now()) })
    }

    fun openReviewTab() = launchIo { showReviewTab() }

    private fun showReviewTab() {
        refreshBadge()
        trail.clear()
        session = null
        undo = null
        _screen.value = Screen.ReviewTab(repo.summary(now()))
    }

    /**
     * The system back button: word page to where it was opened, import to
     * settings, story to stories, stats to the Review tab, a review to the
     * chapter end page it started from, anything else home.
     */
    fun back() {
        when (_screen.value) {
            is Screen.Review, is Screen.Waiting, is Screen.Done -> closeReview()
            is Screen.WordPage -> closeWord()
            is Screen.KanjiPage -> goBack()
            is Screen.RenshuuImport -> closeImport()
            is Screen.StoryReader, is Screen.Series -> storyBack()
            is Screen.Setup -> setupBack()
            is Screen.Kana -> closeKana()
            is Screen.StatsPage -> openReviewTab()
            else -> goHome()
        }
    }

    fun startReview() = launchIo { beginReview() }

    private fun beginReview() {
        // From a chapter's end page, closing the review comes back to it.
        reviewFrom = (_screen.value as? Screen.StoryReader)?.takeIf { it.impact != null }
        session = repo.session(now())
        reviewKana = repo.kanaState()
        reviewVerbs = repo.wordsMetAsVerb()
        undo = null
        advance()
    }

    fun studyMore() = launchIo {
        repo.studyMore(now())
        session = repo.session(now())
        reviewKana = repo.kanaState()
        reviewVerbs = repo.wordsMetAsVerb()
        undo = null
        advance()
    }

    /** Show the next card, or the waiting or done screen. */
    private fun advance() {
        val s = session ?: return showHome()
        refreshBadge()
        val counts = ReviewCounts(s.newRemaining, s.learningRemaining, s.reviewRemaining)
        val card = s.next(now())
        if (card == null) {
            val due = s.nextLearningDue
            _screen.value = if (due != null) Screen.Waiting(due, counts) else Screen.Done(repo.summary(now()), repo.studyMoreAddsProduction(now()))
            return
        }
        val word = repo.dictionary.word(card.wordId)
        if (word == null) {
            // A word removed from the dictionary in an update; skip it.
            s.drop(card.id)
            return advance()
        }
        val current = reviewCard(card, word, repo.progress(card.wordId).mastery, repo.storySpelling(word.id), reviewKana, asVerb = word.id in reviewVerbs)
        _screen.value = Screen.Review(
            current = current,
            revealed = false,
            furiganaVisible = current.furigana == FuriganaMode.SHOWN,
            counts = counts,
            canUndo = undo != null,
            comesBackHint = s.comesBackHint,
        )
    }

    fun reveal() = _screen.update { if (it is Screen.Review && !it.revealed) it.copy(revealed = true, revealedAt = now()) else it }

    fun toggleFurigana() = _screen.update {
        if (it is Screen.Review && it.current.furigana != FuriganaMode.OFF && it.current.word.showsKanji) {
            it.copy(furiganaVisible = !it.furiganaVisible)
        } else {
            it
        }
    }

    fun answer(correct: Boolean) = launchIo {
        val state = _screen.value as? Screen.Review ?: return@launchIo
        val now = now()
        if (!gradeTapCounts(state.revealedAt, now)) return@launchIo
        val s = session ?: return@launchIo
        val (answer, u) = repo.answer(state.current.card, correct, now)
        s.answered(answer.card, repo.endOfToday(now))
        undo = u
        advance()
    }

    fun undoLast() = launchIo {
        val u = undo ?: return@launchIo
        repo.undo(u)
        session?.restore(u.cardBefore)
        undo = null
        advance()
    }

    /** Re-check the queue, e.g. when a learning step falls due. */
    fun refresh() = launchIo { if (session != null) advance() }

    fun openSettings() = launchIo {
        trail.clear()
        showSettings(null)
    }

    private fun showSettings(backupMessage: String?, backupFailed: Boolean = false) {
        refreshBadge()
        val attribution = repo.dictionary.meta("attribution").orEmpty()
        _screen.value = Screen.Settings(
            settings = repo.settings(),
            attribution = attribution,
            readLevel = repo.readLevel(),
            levelCounts = repo.levelCounts(),
            reminder = repo.reminder(),
            backupMessage = backupMessage,
            backupFailed = backupFailed,
            lastBackup = repo.lastBackup(),
            kana = repo.kanaKnown(),
        )
    }

    /** Which kana you read already, from Settings: ones you read are never practised, and the rest are. */
    fun setKanaKnown(known: KanaKnown) = launchIo {
        repo.setKanaKnown(known)
        refreshBadge()
        _screen.update { if (it is Screen.Settings) it.copy(kana = known) else it }
    }

    /** Read at [level] from now on; raising it fills in that level's words and the easier ones. */
    fun setReadLevel(level: Int) = launchIo {
        repo.setReadLevel(level, now())
        refreshBadge()
        _screen.update { if (it is Screen.Settings) it.copy(readLevel = repo.readLevel()) else it }
    }

    fun setReminder(reminder: Reminder) = launchIo {
        repo.saveReminder(reminder)
        DailyReminder.schedule(getApplication(), reminder)
        _screen.update { if (it is Screen.Settings) it.copy(reminder = reminder) else it }
    }

    // ------------------------------------------------------------ backup

    fun exportBackup(uri: Uri) = launchIo {
        val (message, failed) = try {
            val out = getApplication<Application>().contentResolver.openOutputStream(uri) ?: error("no stream")
            out.use { repo.exportBackup(it, now()) }
            "Backup saved." to false
        } catch (e: Exception) {
            "Couldn't save the backup: ${e.message}" to true
        }
        _screen.update { if (it is Screen.Settings) it.copy(backupMessage = message, backupFailed = failed, lastBackup = repo.lastBackup()) else it }
    }

    fun importBackup(uri: Uri) = launchIo {
        val (message, failed) = try {
            val input = getApplication<Application>().contentResolver.openInputStream(uri) ?: error("no stream")
            input.use { repo.importBackup(it) }
            forgetProgress()
            DailyReminder.schedule(getApplication(), repo.reminder())
            "Backup restored." to false
        } catch (e: BackupException) {
            e.message to true
        } catch (e: Exception) {
            "Couldn't restore the backup: ${e.message}" to true
        }
        showSettings(message, failed)
    }

    /** After a restore or reset: everything kept here came from the old progress. */
    private fun forgetProgress() {
        session = null
        undo = null
        statuses = emptyMap()
        met = emptySet()
        lastDictionary = null
        // Back from the screens these lead to would show the old progress.
        trail.clear()
        reviewFrom = null
        beforeGrammar = null
        kanaSession = null
        kanaThenCards = false
        kanaThenStory = null
        kanaFromReviewTab = false
        kanaPreviewFor = null
        reviewKana = null
        reviewVerbs = emptySet()
        _speech.value = repo.speechSettings()
        _showLevels.value = repo.readLevel() != ReadLevel.NONE
    }

    // ------------------------------------------------------------ reset

    /** Wipe all progress, settings and stories read, and start again at first-run setup. */
    fun resetAll() {
        importJob?.cancel()
        searchJob?.cancel()
        launchIo {
            _screen.value = Screen.Loading
            repo.resetAll()
            forgetProgress()
            entries = null
            entryIds = emptySet()
            display.edit().clear().commit()
            _theme.value = ThemeMode.AUTO
            DailyReminder.schedule(getApplication(), repo.reminder())
            refreshBadge()
            _screen.value = Screen.Setup(repo.levelCounts(), reminderMinute = null)
            findLibraryLevels()
        }
    }

    // ------------------------------------------------------------ first run

    fun editSetup(change: (Screen.Setup) -> Screen.Setup) = _screen.update { if (it is Screen.Setup) change(it) else it }

    fun setupNext() = editSetup { s -> s.pages.getOrNull(s.pages.indexOf(s.page) + 1)?.takeIf { s.canGoOn }?.let { s.copy(page = it) } ?: s }

    fun setupBack() = editSetup { s -> s.pages.getOrNull(s.pages.indexOf(s.page) - 1)?.let { s.copy(page = it) } ?: s }

    /**
     * Works out, behind setup's first pages, which reading levels open the library (it waits for the
     * dictionary's copy), so picking one of them adds "What do you like to read?". Not done by the
     * time you pass the reading direction, setup goes on without it, and the library's door asks.
     */
    private fun findLibraryLevels() = launchIo {
        val genres = repo.genres()
        val levels = repo.libraryLevels()
        editSetup { s ->
            val found = s.copy(genres = genres, libraryLevels = levels)
            // Never a page behind you.
            if (found.asksGenres && s.page > SetupPage.DIRECTION) s else found
        }
    }

    fun finishSetup() = launchIo {
        val setup = _screen.value as? Screen.Setup ?: return@launchIo
        _screen.value = Screen.Loading
        repo.finishSetup(setup.startLevel, setup.kana ?: KanaKnown.NONE, setup.vertical, setup.reminderMinute, now())
        // Asked once: nothing ticked is skipped, as "Anything is fine" at the library's door, which then doesn't ask again.
        if (setup.asksGenres) repo.setLikedGenres(setup.liked)
        DailyReminder.schedule(getApplication(), repo.reminder())
        showHome()
    }

    // ------------------------------------------------------------ kana

    /** Start studying, on the Review tab: any kana due first, then the word cards. */
    fun startStudy() = launchIo {
        val now = now()
        val kana = repo.kanaCounts(now)
        // A new set closed at its intro today waits for Home's card, unless there's nothing else to do.
        val putOff = kanaSetPutOff == repo.clock().dayOf(now)
        when {
            kana == null -> beginReview()
            kana.check > 0 -> beginKana(thenCards = true, withSet = !putOff)
            kana.new > 0 && (!putOff || repo.cardsDue(now) == 0) -> beginKana(thenCards = true)
            else -> beginReview()
        }
    }

    /** Kana practice from Home's Next card, going on to the cards ([thenCards]) when the card says so. */
    fun startKana(thenCards: Boolean) = launchIo { beginKana(thenCards) }

    /** "5 new kana" at the end of kana practice: the next set, now. */
    fun moreKana() = launchIo { beginKana(thenCards = kanaThenCards, more = true) }

    /**
     * A sitting of kana practice. A kana warm-up passes its row ([warmUp]: the kana to bring in, and the
     * lesson before them, if any), and its chapter opens when the sitting's done.
     */
    private fun beginKana(thenCards: Boolean, more: Boolean = false, withSet: Boolean = true, warmUp: Pair<List<String>, KanaLesson?>? = null) {
        if (!more) {
            kanaFromReviewTab = _screen.value is Screen.ReviewTab
            kanaCheckedBefore = 0
        }
        if (warmUp == null) kanaThenStory = null
        kanaThenCards = thenCards
        startKanaSitting()
        val at = now()
        val s = repo.kanaSession(at, more, withSet, warmUp?.first)
        kanaSession = s
        kanaSetHeld = withSet && !more && warmUp == null && repo.kanaState().setHeld(repo.clock().dayOf(at), at)
        kanaIntro = null
        kanaLessonsAfter = emptyList()
        if (s.newSet.isEmpty()) return askKana()
        val state = repo.kanaState()
        val texts = s.newSet.map { it.text }
        val intro = KanaStep.Intro(
            s.newSet,
            repo.kanaExamples(texts),
            state.setNumber(texts.first()),
            state.introLine(texts.first()),
            KanaLooks.notesFor(texts),
            likes = likes(state, texts),
        )
        val lesson = if (warmUp != null) warmUp.second else state.nextLesson()
        kanaIntro = if (lesson == null) intro else KanaStep.Lesson(lesson, intro, if (lesson == KanaLesson.BORROWED) repo.kanaExamples(BORROWED_ROWS) else emptyMap())
        askKana()
    }

    private fun startKanaSitting() {
        kanaPreviewFor = null
        kanaProgressShown = 0f
        kanaNoSound = false
        // Until the phone's speech engine says, assume it has a Japanese voice; it's started here, for the sounds.
        val phone = voiceEngine?.state?.value
        repo.hasJapaneseVoice = phone == null || !phone.ready || !phone.missing
        if (voiceEngine == null) viewModelScope.launch { voice.state }
    }

    /** Before [story]: [kana] it uses that you haven't practised, each in its word, with a quick check of each. */
    private fun beginKanaPreview(story: SavedStory, learn: StepToLearn?, kana: List<PreviewKana>) {
        startKanaSitting()
        kanaPreviewFor = story to learn
        kanaThenCards = false
        kanaFromReviewTab = false
        val s = repo.kanaPreviewSession(now(), kana)
        kanaSession = s
        val examples = repo.previewExamples(story, kana)
        // Kana listed ahead for a word in a later chapter go under their own line, naming the word once.
        val (here, later) = KanaPreview.groups(kana)
        val comingUp = later.map { g -> examples[g.first().kana].let { e -> KanaPreview.laterLine(g.first(), e?.meaning.orEmpty(), e?.of, e?.from) } to g.map { it.kana } }
        val line = if (here.isEmpty()) PREVIEW_LATER_LINE else PREVIEW_LINE
        val state = repo.kanaState()
        val texts = s.newSet.map { it.text }
        val intro = KanaStep.Intro(s.newSet, examples, 0, line, emptyList(), preview = true, comingUp = comingUp, likes = likes(state, texts))
        // The first ゛ or katakana gets its lesson first, as a set's would (#299).
        val lessons = state.previewLessons(texts)
        kanaIntro = lessons.firstOrNull()?.let { KanaStep.Lesson(it, intro, emptyMap()) } ?: intro
        kanaLessonsAfter = lessons.drop(1)
        askKana()
    }

    private fun likes(state: KanaState, texts: List<String>): Map<String, String> =
        texts.mapNotNull { t -> state.likeLine(t)?.let { t to it } }.toMap()

    /** The preview's done or skipped: on to its chapter, its grammar page first. */
    private fun endKanaPreview(): Boolean {
        val (story, learn) = kanaPreviewFor ?: return false
        kanaPreviewFor = null
        kanaSession = null
        continueChapter(story, learn, preview = false)
        return true
    }

    /** On from a set's lesson to its intro. */
    fun kanaLessonDone() {
        val s = _screen.value as? Screen.Kana ?: return
        val step = s.step as? KanaStep.Lesson ?: return
        val next = kanaLessonsAfter.firstOrNull()
        kanaLessonsAfter = kanaLessonsAfter.drop(1)
        _screen.value = s.copy(step = next?.let { step.copy(lesson = it) } ?: step.intro)
    }

    /** On from a new set's intro; with [know], "I know these": each is asked once, and quick and right is clear. */
    fun practiseKana(know: Boolean = false) = launchIo {
        if (know) kanaSession?.checkKnown()
        askKana()
    }

    private fun askKana() {
        val s = kanaSession ?: return showHome()
        val q = s.next(canHear()) ?: return kanaDone()
        val fresh = s.newSet.any { it.text == q.unit.text }
        // The session asks due checks first; the new set's pages come just before its first kana,
        // or before a missed check's retry, as the gap after the miss.
        kanaIntro?.takeIf { fresh || q.opensSet }?.let { intro ->
            kanaIntro = null
            _screen.value = Screen.Kana(intro, s.newRemaining, s.checkRemaining, kanaProgress(s))
            return
        }
        _screen.value = Screen.Kana(KanaStep.Ask(q, now(), fresh), s.newRemaining, s.checkRemaining, kanaProgress(s))
        // Asked by sound, the sound plays as the question opens.
        if (q.listen) sayKana(q.unit.text)
    }

    /** Whether a kana can be asked by sound: not with the media volume at 0, or after "Can't listen now". */
    private fun canHear(): Boolean {
        val audio = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return !kanaNoSound && audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    /** "Can't listen now": the open sound question becomes the same kana by sight, with no miss, and the rest of the sitting too. */
    fun cantListen() = launchIo {
        val ask = (_screen.value as? Screen.Kana)?.step as? KanaStep.Ask ?: return@launchIo
        if (ask.result != null || !ask.question.listen) return@launchIo
        kanaNoSound = true
        askKana()
    }

    private fun kanaProgress(s: KanaSession): Float {
        val done = s.answered.toFloat() / (s.answered + s.asksLeft).coerceAtLeast(1)
        kanaProgressShown = maxOf(kanaProgressShown, done)
        return kanaProgressShown
    }

    /** Answer the open kana question with [choice]: timed from when it opened, and saved straight away. */
    fun answerKana(choice: String) = launchIo {
        val state = _screen.value as? Screen.Kana ?: return@launchIo
        val ask = state.step as? KanaStep.Ask ?: return@launchIo
        val at = now()
        if (kanaTap(ask.shownAt, ask.answeredAt, at) != KanaTap.ANSWER) return@launchIo
        val s = kanaSession ?: return@launchIo
        val millis = at - ask.shownAt
        val result = s.answer(ask.question, choice, millis, at)
        repo.saveKana(result, at, millis)
        // A preview's kana aren't the day's set, which still comes in by itself.
        if (ask.fresh && kanaPreviewFor == null) repo.kanaSetStarted(at)
        _screen.value = Screen.Kana(ask.copy(picked = choice, result = result, answeredAt = at), s.newRemaining, s.checkRemaining, kanaProgress(s))
        // Right or wrong, the right answer's sound: after a miss, it's the one to hear.
        sayKanaAnswer(ask.question)
    }

    /** On from an answered question: a right one goes by itself, a wrong one on a tap, and either on a tap anywhere. */
    fun nextKana() = launchIo {
        val ask = (_screen.value as? Screen.Kana)?.step as? KanaStep.Ask ?: return@launchIo
        val sound = voice.state.value
        val wrong = ask.result?.correct == false
        if (kanaTap(ask.shownAt, ask.answeredAt, now(), wrong, sound.playing && sound.key == KANA_KEY) == KanaTap.GO_ON) askKana()
    }

    private fun kanaDone() {
        if (endKanaPreview()) return
        val s = kanaSession ?: return showHome()
        // A warm-up goes straight on to its lines, which are the row's first read.
        kanaThenStory?.let { id ->
            kanaThenStory = null
            kanaSession = null
            return repo.onePath { showStory(id) }
        }
        val at = now()
        val state = repo.kanaState()
        val clock = repo.clock()
        val today = clock.dayOf(at)
        val counts = state.counts(today, at, clock.startOf(today + 1))
        val brought = s.newSet.map { it.text }.toSet()
        val practised = s.practised
        // The checks are done, so the set they held opens: on to it in the same sitting, as Home's card promised (#927).
        if (kanaSetHeld && state.setOpens(today, at) && !state.nextSet().isNullOrEmpty()) {
            kanaSetHeld = false
            kanaCheckedBefore = practised.size
            return beginKana(thenCards = kanaThenCards, more = true)
        }
        kanaSetHeld = false
        val before = kanaCheckedBefore
        kanaCheckedBefore = 0
        _screen.value = Screen.Kana(
            KanaStep.Done(
                learned = practised.count { it in brought },
                checked = before + practised.count { it !in brought },
                chart = KanaChart(state, today),
                later = counts.later,
                more = state.nextSet()?.size ?: 0,
                cardsNext = if (kanaThenCards) repo.cardsDue(at) else 0,
            ),
            progress = 1f,
        )
    }

    /** After kana practice started from Start studying: on to the word cards. */
    fun kanaThenReview() = launchIo {
        kanaSession = null
        beginReview()
    }

    /** Leave kana practice: what's answered is saved already. */
    fun closeKana() = launchIo {
        if (endKanaPreview()) return@launchIo
        val step = (_screen.value as? Screen.Kana)?.step
        if (step is KanaStep.Intro || step is KanaStep.Lesson) kanaSetPutOff = repo.clock().dayOf(now())
        kanaSession = null
        kanaThenStory = null
        if (kanaFromReviewTab) showReviewTab() else showHome()
    }

    /** A kana's sound: its recording, else the phone's voice. */
    fun sayKana(text: String) {
        viewModelScope.launch {
            val clip = withContext(Dispatchers.IO) { repo.kanaClip(text) }
            val rate = _speech.value.rate
            if (clip == null) {
                voice.say(text, rate) { voices -> Voices.narrator(voices, null) }
            } else {
                voice.play(KANA_KEY, 0, rate, single = true) { voices -> listOf(SpokenLine(text, Voices.narrator(voices, null), clip)) }
            }
        }
    }

    /** Kana one after the other, as a lesson's か → が row says both. */
    fun sayKanas(texts: List<String>) {
        viewModelScope.launch {
            val clips = withContext(Dispatchers.IO) { texts.map { repo.kanaClip(it) } }
            voice.play(KANA_KEY, 0, _speech.value.rate) { voices -> texts.mapIndexed { i, text -> SpokenLine(text, Voices.narrator(voices, null), clips[i]) } }
        }
    }

    /** Waits, up to [max] ms, while a kana's recording is still playing, so the next question's sound doesn't cut it off. */
    suspend fun awaitKanaSound(max: Long) {
        withTimeoutOrNull(max) { voice.state.first { !(it.playing && it.key == KANA_KEY) } }
    }

    /** The sound of a right answer: the kana's, or for a mark, the word it's in. */
    private fun sayKanaAnswer(question: KanaQuestion) {
        if (question.unit.mark) viewModelScope.launch { voice.say(question.prompt, _speech.value.rate) { Voices.narrator(it, null) } } else sayKana(question.unit.text)
    }

    // ------------------------------------------------------------ stats

    fun openStats() = launchIo { _screen.value = Screen.StatsPage(repo.stats(now())) }

    fun saveSettings(settings: StudySettings) = launchIo {
        repo.saveSettings(settings)
        _screen.update { if (it is Screen.Settings) it.copy(settings = settings) else it }
    }

    fun setTheme(mode: ThemeMode) {
        display.edit().putString("theme", mode.name).apply()
        _theme.value = mode
    }

    fun setReaderStyle(style: ReaderStyle) {
        // Turned the other way, the text opens again on the page with the word you were at.
        val first = readerFirst
        _screen.update {
            when {
                it is Screen.StoryReader && first != null -> it.copy(style = style, startAt = null, resumeAt = first)
                it is Screen.StoryReader -> it.copy(style = style)
                else -> it
            }
        }
        launchIo { repo.setReaderStyle(style) }
    }

    /** A grammar page showed what ～ means: the next one folds it. The page in view keeps it open. */
    fun tildeNoteShown() {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (state.tildeSeen) return
        launchIo { repo.markTildeNoteSeen() }
    }

    /** The reader's settings menu opened: vertical text is no longer new. */
    fun readerMenuOpened() {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (!state.verticalNew) return
        _screen.update { if (it is Screen.StoryReader) it.copy(verticalNew = false) else it }
        launchIo { repo.markVerticalSeen() }
    }

    // ------------------------------------------------------------ renshuu import

    fun openImport() {
        _screen.value = Screen.RenshuuImport(ImportStep.EnterKey())
    }

    fun closeImport() {
        importJob?.cancel()
        importJob = null
        openSettings()
    }

    private fun importStep(step: ImportStep) =
        _screen.update { if (it is Screen.RenshuuImport) Screen.RenshuuImport(step) else it }

    /** Download your studied words and show what importing them would change. Nothing is written yet. */
    fun fetchRenshuu(apiKey: String) {
        val key = apiKey.trim()
        if (key.isEmpty()) return
        importJob?.cancel()
        importStep(ImportStep.Fetching(0, 0))
        // Not under the lock: the download can take a while and shouldn't block leaving the screen.
        importJob = viewModelScope.launch {
            try {
                val terms = withContext(Dispatchers.IO) {
                    RenshuuClient(key).studiedVocab { page, pages ->
                        ensureActive()
                        importStep(ImportStep.Fetching(page, pages))
                    }
                }
                lock.withLock {
                    val plan = withContext(Dispatchers.IO) { repo.renshuuPlan(terms) }
                    importStep(ImportStep.Preview(plan))
                }
            } catch (e: RenshuuException) {
                importStep(ImportStep.EnterKey(e.message))
            }
        }
    }

    fun applyImport() = launchIo {
        val step = (_screen.value as? Screen.RenshuuImport)?.step as? ImportStep.Preview ?: return@launchIo
        importStep(ImportStep.Applying)
        repo.importMastery(step.plan.updates, now())
        importStep(ImportStep.Done(step.plan.updates.size))
    }

    // ------------------------------------------------------------ stories

    fun openStories() = launchIo {
        trail.clear()
        showStories()
    }

    /**
     * [visit] and [lock] are the Read tab's Back returns to, set with the rest at once so the sheet never closes
     * in between (#973); else a refresh keeps the visit showing, and coming from elsewhere starts one.
     */
    private fun showStories(nothingNewFirst: Boolean = false, visit: Long? = null, lock: LockInfo? = null) = repo.onePath {
        val path = repo.storyPath()
        // Worked out once: Nothing new ranks it first, and the path bar's line names it.
        val reading = repo.reading(path)
        val nothingNew = repo.nothingNew(path, reading = reading)
        val next = repo.suggestedChapter(now())
        // The chapters whose first line the Read tab shows: each story's next, and those with nothing new.
        val aside = repo.warmUpsAside()
        val lines = path.filter { it.shown }.map { it.next ?: it.chapters.first() } + nothingNew + listOfNotNull(next, aside?.let { it.next ?: it.chapters.first() })
        // A chapter added behind you is pointed out once (#374), on its story's card; not one folded away at your level, unless it leads.
        repo.surfaceAdded(path.filter { !it.atLevel || it.series.id == next?.series?.id }.mapNotNull { s -> s.next?.takeIf { it.added } })
        val at = now()
        val opened = repo.libraryOpened(path, at)
        val asked = repo.genresAsked()
        val asking = !asked && libraryDoorOpen(path)
        // Showing the question is asking it (#874): leaving without answering, by tab or swipe, never brings it back; all genres until picked.
        if (asking) repo.setLikedGenres(emptyList())
        _screen.value = Screen.Stories(
            path = path,
            aside = aside,
            pace = repo.pace(now()),
            nothingNew = nothingNew,
            place = repo.readerPlace(),
            lines = repo.firstLines(lines),
            next = next,
            follows = repo.follows(path),
            sceneWaits = repo.sceneWaitNotes(path),
            offMain = path.filter { repo.isBranch(it.series) }.mapTo(HashSet()) { it.series.id },
            reading = reading,
            nothingNewFirst = nothingNewFirst,
            genres = repo.genres(),
            liked = repo.likedGenres(),
            genresAsked = asked,
            // Once library stories past the early tier are open, the library door asks what you like, once (#684).
            picking = asking,
            libraryNote = repo.libraryNote(),
            showLevel = repo.readLevel() != ReadLevel.NONE,
            opened = opened,
            now = at,
            visit = visit ?: (_screen.value as? Screen.Stories)?.visit ?: ++visits,
            lock = lock,
        )
    }

    /**
     * Whether the library's door has opened for you: a library story written for it, past the early tier, is
     * open. That's when it first asks what you like to read (#684).
     */
    private fun libraryDoorOpen(path: List<SeriesEntry>) =
        path.any { repo.atLibraryDoor(it.series) && it.shown && !it.atLevel }

    /** Opens "What do you like to read?" over the Read tab. */
    fun pickGenres() = _screen.update { if (it is Screen.Stories) it.copy(picking = true) else it }

    /** Keeps the genres you like ([ids], none to skip) and closes the question, the list ranked by them. */
    fun likeGenres(ids: List<String>) = launchIo {
        repo.setLikedGenres(ids)
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(picking = false, liked = ids.toSet(), genresAsked = true, libraryNote = false) else it }
    }

    /**
     * Closes "What do you like to read?". Closing counts as an answer, all genres, so it asks once (#798); a
     * sheet reopened from "Change" keeps the picks you had.
     */
    fun closeGenres() = launchIo {
        if (!repo.genresAsked()) repo.setLikedGenres(emptyList())
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(picking = false, genresAsked = true, libraryNote = false) else it }
    }

    /** "Got it" on the library's note: it doesn't show again. */
    fun libraryNoteSeen() = launchIo {
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(libraryNote = false) else it }
    }

    /** Each story's next chapter when it has nothing new to learn, best first ([Repository.nothingNew]). */
    private fun nothingNew(path: List<SeriesEntry>): List<ChapterEntry> = repo.nothingNew(path)

    /** A story from the path: one chapter opens straight away, more show their chapters. */
    fun openPathStory(entry: SeriesEntry) {
        if (entry.series.single) entry.chapters.firstOrNull()?.let { openStory(it.story.id) } else openSeries(entry.series.id)
    }

    fun openSeries(id: String) = launchIo { showSeries(id) }

    /** A library story's page, from the end page's "Now open in your Library" (#904); a one-chapter story opens straight to it. */
    fun openLibraryStory(id: String) = launchIo {
        val entry = repo.storyPath().firstOrNull { it.series.id == id } ?: return@launchIo
        if (entry.series.single) entry.chapters.firstOrNull()?.let { beginStory(it.story.id) } else showSeries(id)
    }

    private fun showSeries(id: String, visit: Long? = null, lock: LockInfo? = null) {
        val entry = repo.warmUpsAside()?.takeIf { it.series.id == id } ?: repo.storyPath().firstOrNull { it.series.id == id } ?: return showStories()
        val kept = visit ?: (_screen.value as? Screen.Series)?.takeIf { it.entry.series.id == id }?.visit ?: ++visits
        _screen.value = Screen.Series(entry, lines = repo.firstLines(entry.chapters.filter { it.ready || it.read }), visit = kept, lock = lock)
    }

    /** Home's Waiting card (#800): the story's page, or Read for a one-chapter story, with why [chapter] is locked. */
    fun showWaiting(chapter: ChapterEntry) = launchIo {
        if (chapter.series.single) showStories() else showSeries(chapter.series.id)
        val lock = repo.lockInfo(chapter.chapter.story.id) ?: return@launchIo
        _screen.update {
            when (it) {
                is Screen.Series -> it.copy(lock = lock)
                is Screen.Stories -> it.copy(lock = lock)
                else -> it
            }
        }
    }

    /** Tapping a locked chapter, or a story under Locked for now: what it's missing, and where to find it. */
    fun showLock(chapterId: String) = launchIo {
        val lock = repo.lockInfo(chapterId) ?: return@launchIo
        _screen.update {
            when (it) {
                is Screen.Series -> it.copy(lock = lock)
                is Screen.Stories -> it.copy(lock = lock)
                else -> it
            }
        }
    }

    fun closeLock() = _screen.update {
        when (it) {
            is Screen.Series -> it.copy(lock = null)
            is Screen.Stories -> it.copy(lock = null)
            else -> it
        }
    }

    /**
     * Back from a story screen: a grammar page to where it was opened, a chapter to Home or the Review tab when it
     * was opened there, else to its story's list, the rest to the stories.
     */
    private fun storyBack() = launchIo {
        val screen = _screen.value
        val grammarFrom = beforeGrammar
        val chapter = when (screen) {
            // A grammar page before a chapter goes back to its chapters.
            is Screen.StoryReader -> if (screen.reading.lesson == null) screen.chapter else screen.then?.let { repo.story(it.storyId) }?.let { repo.chapterEntry(it) }
            else -> null
        }
        when {
            screen is Screen.Series && screen.lock != null -> closeLock()
            screen is Screen.StoryReader && screen.reading.lesson != null && grammarFrom != null -> {
                beforeGrammar = null
                if (grammarFrom is Screen.Dictionary) _screen.value = grammarFrom.copy(grammar = repo.grammarRows()) else returnTo(grammarFrom)
            }
            // A chapter opened from a word's page goes back to it.
            screen is Screen.StoryReader && trail.lastOrNull() is Screen.WordPage -> returnTo(trail.removeLastOrNull())
            screen is Screen.StoryReader && chapterFrom is Screen.Home -> showHome()
            screen is Screen.StoryReader && chapterFrom is Screen.ReviewTab -> showReviewTab()
            chapter != null && !chapter.series.single -> showSeries(chapter.series.id)
            else -> showStories()
        }
    }

    /** The back arrow on story screens. */
    fun storyBackPressed() = storyBack()

    /**
     * Open a story. A chapter's new grammar's page comes first, then the
     * chapter; its new words you learn by reading.
     * Past today's limit, a chapter that adds more asks first, unless [anyway].
     */
    fun openStory(id: Long, anyway: Boolean = false) = launchIo {
        // From a chapter (its end page's Next), it keeps where the first was opened from.
        when (val from = _screen.value) {
            is Screen.StoryReader -> {}
            is Screen.Home, is Screen.ReviewTab -> chapterFrom = from
            else -> chapterFrom = null
        }
        beginStory(id, anyway)
    }

    // Opening a chapter asks several things of the story path, so it's worked out once for them.
    // What's open in the library is noted first, so the stories the chapter's end opens are the ones called new (#904).
    private fun beginStory(id: Long, anyway: Boolean = false) = repo.onePath {
        repo.libraryOpened(repo.storyPath(), now())
        startChapter(id, anyway)
    }

    private fun startChapter(id: Long, anyway: Boolean) {
        _limit.value = null
        val story = repo.story(id) ?: return showStories()
        val learn = repo.stepToLearn(story)
        val adding = learn?.newWords ?: 0
        val pace = repo.pace(now())
        if (!anyway && pace.over(adding)) {
            val chapter = repo.chapterEntry(story)
            _limit.value = LimitPrompt(
                id, story.title, chapter?.takeIf { !it.series.single }?.let { "Chapter ${it.chapter.number}" },
                adding, pace.newToday, nothingNew(repo.storyPath()).isNotEmpty(),
            )
            return
        }
        continueChapter(story, learn)
    }

    /**
     * On towards reading [story]: a kana warm-up's row of kana, or for any other chapter a preview of kana
     * in it you haven't practised; then its new grammar's page, then the story.
     */
    private fun continueChapter(story: SavedStory, learn: StepToLearn?, preview: Boolean = true) {
        repo.warmUpKana(story)?.let { kana ->
            kanaThenStory = story.id
            return beginKana(thenCards = false, warmUp = kana)
        }
        if (preview && !repo.isWarmUp(story)) repo.kanaPreview(story).takeIf { it.isNotEmpty() }?.let { return beginKanaPreview(story, learn, it) }
        val page = learn?.topic?.let { repo.grammarPageId(it) } ?: return showStory(story.id)
        beforeGrammar = null
        showStory(page, then = afterLesson(story, learn.topic))
    }

    /**
     * Where the button at the end of [lesson]'s page before [story] goes, and what it says: on to the next lesson
     * the chapter takes first ("Next: the だ / です lesson"), else into the chapter.
     */
    private fun afterLesson(story: SavedStory, lesson: GrammarTopic?): NextStep {
        val next = repo.lessonsBefore(story).firstOrNull { it.id != lesson?.id }
        return NextStep(story.id, next?.let { "Next: the ${it.title} lesson" } ?: readLabel(story))
    }

    /** The button at the end of a grammar page before [story]. */
    private fun readLabel(story: SavedStory): String {
        val chapter = repo.chapterEntry(story)
        return "Read " + if (chapter != null && !chapter.series.single) "chapter ${chapter.chapter.number}: ${chapter.chapter.story.title}" else story.title
    }

    /** The button at the end of a grammar page before a chapter: the grammar counts as seen, and the chapter opens. */
    fun readAfterLesson() = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        val then = state.then ?: return@launchIo
        repo.topicOfPage(state.reading.story)?.let { repo.learnGrammar(it, now(), then.storyId) }
        // A chapter open because nothing else would open it takes every lesson it's missing first, in turn (#800).
        val story = repo.story(then.storyId) ?: return@launchIo
        val next = repo.lessonsBefore(story).firstOrNull()
        val page = next?.let(repo::grammarPageId)
        if (page != null) showStory(page, then = afterLesson(story, next)) else showStory(then.storyId)
    }

    /** Past today's limit, before a chapter: the stories with nothing new, or reviews if none are open. */
    fun readNothingNew() {
        val prompt = _limit.value
        _limit.value = null
        if (prompt?.nothingNewOpen == false) startReview() else launchIo {
            trail.clear()
            showStories(nothingNewFirst = true)
        }
    }

    fun closeLimit() {
        _limit.value = null
    }

    /**
     * A grammar topic's page, from the Grammar list or a grammar point in a
     * story; Back returns there, to the same page of the story. From one
     * grammar page to another, Back skips the first.
     */
    fun openGrammar(pageId: Long) = launchIo {
        val screen = _screen.value
        if (screen !is Screen.StoryReader || screen.reading.lesson == null) {
            beforeGrammar = if (screen is Screen.StoryReader) screen.copy(startPage = readerPage, startAt = null, resumeAt = null) else screen
        }
        showStory(pageId)
    }

    /**
     * The page the open story has settled on, of [pages] counting the finish stamp's, and its [first] word
     * (none on the stamp's page). For an unfinished chapter it's kept, so Home can come back to it.
     */
    fun readerAt(page: Int, pages: Int, first: Pair<Int, Int>?) {
        readerPage = page
        readerFirst = first
        val state = _screen.value as? Screen.StoryReader ?: return
        if (state.reading.lesson == null && state.reopens != null && first != null) saved[READER_AT] = intArrayOf(first.first, first.second)
        if (state.reading.lesson != null || state.impact != null || state.reading.story.readAt != null) return
        // The stamp's page isn't a place to come back to: the last page of text, seen just before it, is.
        if (first == null) return
        val place = ReaderPlace(state.reading.story.id, page, pages - 1, first)
        viewModelScope.launch(Dispatchers.IO) { repo.saveReaderPlace(place) }
    }

    /** A sentence on a word's page: its chapter opens on that page with the sentence shown, and Back comes back to the word. */
    fun openStoryAt(use: StoryUse) = launchIo {
        val page = _screen.value as? Screen.WordPage ?: return@launchIo
        trail.addLast(page)
        showStory(use.storyId, startAt = use.paragraph to use.index)
    }

    /** Open a story, or a grammar page; a grammar page leaves the story it was opened from as it was. */
    private fun showStory(id: Long, then: NextStep? = null, startAt: Pair<Int, Int>? = null, resume: Pair<Int, Int>? = null) {
        val reading = repo.readStory(id, before = then?.storyId) ?: return showStories()
        reading.kanaNotes?.let(repo::saveKanaNotes)
        val style = repo.readerStyle()
        var startPage = 0
        var resumeAt: Pair<Int, Int>? = null
        readerFirst = null
        if (reading.lesson == null) {
            readingFinished = false
            masteryAtOpen = repo.masteries(reading.words.keys)
            lookedUpWords.clear()
            // Back on the page with the word you'd got to, however the pages are laid out now.
            // A place saved before words were kept has only its page.
            // A chapter reopened after Android stopped the app has its own place, read or not.
            val place = repo.readerPlace()?.takeIf { it.storyId == id && resume == null }
            resumeAt = resume ?: place?.at
            startPage = place?.takeIf { it.at == null }?.page ?: 0
            readerPage = startPage
        }
        val chapter = repo.chapterEntry(reading.story)
        _screen.value = Screen.StoryReader(
            reading, style, chapter = chapter, next = chapter?.let(::nextStep), then = then, startPage = startPage, startAt = startAt,
            resumeAt = resumeAt, verticalNew = repo.verticalNew(),
            tapIntro = if (reading.lesson == null && startAt == null && repo.showsTapIntro(reading.story)) firstWord(reading) else null,
            tildeSeen = reading.lesson != null && repo.tildeNoteSeen(),
        )
        getClips(reading)
    }

    // ------------------------------------------------------------ recordings

    /** Downloads [reading]'s recordings that aren't on the phone yet; a chapter's are a few hundred KB. */
    private fun getClips(reading: StoryReading) {
        clips.fetch(reading.clips.filterNotNull().filter { !it.bundled && clips.local(it) == null })
    }

    /** The next chapter's recordings, fetched as one ends so it plays offline too. */
    private fun prefetchClips(next: NextStep?) {
        next?.let { repo.readStory(it.storyId) }?.let { clips.fetch(it.clips) }
    }

    /**
     * After [chapter]: the chapter Home's card offers ([Repository.endNext]), so the two never disagree (#828). It's
     * its story's next chapter you haven't read unless Home sends you elsewhere, as past a grammar lock or a story
     * with nothing new. Past today's limit it's still the path's next, with Home's nothing-new pick under it (#994).
     */
    private fun nextStep(chapter: ChapterEntry): NextStep? = repo.onePath {
        val end = repo.endNext(now())
        val next = end.chapter ?: return@onePath null
        // It's the next in order whatever the daily limit (#282); past it, the label says how many new words it adds.
        val pace = repo.pace(now())
        fun adds(c: ChapterEntry) = if (repo.isWarmUp(c.story)) 0 else c.gap.newWords
        // A library story is named as one, so it isn't taken for the path's next story (#951).
        val label = when {
            next.series.id == chapter.series.id -> "Next: ${next.chapter.number}. ${next.chapter.story.title}"
            next.series.kind == StoryKind.LIBRARY -> "Library: ${next.series.title}"
            else -> "Next story: ${next.series.title}"
        }
        val nothingNew = end.nothingNew?.let {
            val name = if (it.series.single) it.series.title else "${it.series.title} ${it.chapter.number}"
            NextStep(it.story.id, "or read $name · nothing new")
        }
        val step = NextStep(next.story.id, pace.withNew(label, adds(next)), overLimit = end.overLimit, nothingNew = nothingNew)
        // A story that branches off here, as a quiet second way on (#295); Next stays the main one.
        val branch = repo.branchesOpenedBy(chapter).firstOrNull { it.next!!.story.id != step.storyId }
        // A library story isn't Next (#904): the end page points to its page in the library instead.
        step.copy(
            branch = branch?.let {
                if (it.series.kind == StoryKind.LIBRARY) NextStep(it.next!!.story.id, it.series.title, libraryStory = it.series.id)
                else NextStep(it.next!!.story.id, "New story open: ${it.series.title}")
            },
        )
    }

    /**
     * The finish stamp at the end of the text marks the story read, timed from when it was opened. It's saved
     * straight away, so leaving while the stamp lands still finishes it; the summary follows once the stamp's been seen.
     */
    fun finishStory() {
        val summaryAt = now() + stampShown(getApplication())
        launchIo { finish(summaryAt) }
    }

    private fun finish(summaryAt: Long) {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (readingFinished) return
        readingFinished = true
        val at = now()
        val story = state.reading.story
        val lookedUp = lookedUpWords.toSet()
        val started = repo.finishChapter(story, at, lookedUp, state.forgotten)
        // The words read and started change what's due.
        refreshBadge()
        val after = repo.masteries(state.reading.words.keys)
        fun crossed(line: Int) = after.filter { (id, m) -> (masteryAtOpen[id] ?: 0) < line && m >= line }.keys
        val words = state.reading.words
        val impact = ReadImpact(
            seen = started.mapNotNull { words[it] },
            known = crossed(MasteryRules.HIDE_AT).mapNotNull { words[it] },
            mastered = crossed(MasteryRules.OFF_AT).mapNotNull { words[it] },
            // Worked out from what's saved, so leaving the chapter and coming back keeps it.
            topic = state.reading.teaches?.takeIf { story.readAt == null && repo.seenGrammar().containsAll(it.points) },
            lookedUp = state.reading.paragraphs.flatten().mapNotNull { it.wordId }.distinct()
                .filter { it in lookedUp && it !in started }.mapNotNull { words[it] },
        )
        val pace = repo.pace(at)
        // One path for all three, worked out after finishing, so the gate's count has this chapter's words.
        val (steps, metBefore) = repo.onePath {
            // The library stories this chapter opened are noted as opened now, for the library's "New" (#904).
            repo.libraryOpened(repo.storyPath(), at)
            val next = state.chapter?.let(::nextStep)
            // With no next chapter, something with nothing new to read.
            val rest = if (next != null) null else nothingNew(repo.storyPath()).firstOrNull { it.story.id != story.id }?.let {
                val name = if (it.series.single) it.series.title else "${it.series.title} ${it.chapter.number}"
                NextStep(it.story.id, "Next: $name · nothing new")
            }
            val held = state.chapter?.let { c -> repo.storyPath().firstOrNull { it.series.id == c.series.id } }?.chapters?.let(::gateHeld)
            // A cameo in a library story is met again there so it stands alone; someone who knows them isn't told so.
            val metBefore = repo.storyPath().flatMap { it.chapters }
                .filter { it.read && it.story.id != story.id }
                .flatMapTo(HashSet()) { c -> c.chapter.meets.map { it.name } }
            val finished = state.chapter?.let { c -> Finished.of(repo.storyPath(), c.chapter.story.id, firstRead = !c.read) }
            Triple(next, rest, held to finished) to metBefore
        }
        val (next, rest, heldFinished) = steps
        val (held, finished) = heldFinished
        viewModelScope.launch {
            delay(summaryAt - now())
            launchIo {
                // Unless you've left it by now.
                val open = _screen.value as? Screen.StoryReader
                if (open == null || open.reading.story.id != story.id || open.impact != null) return@launchIo
                _screen.value = open.copy(impact = impact, pace = pace, rest = rest, held = held, finished = finished, metBefore = metBefore)
                refreshStory()
                prefetchClips(open.next)
            }
        }
    }

    /** "Read it again" on a story's end page: it opens again on its first page. */
    fun readAgain() = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        showStory(state.reading.story.id)
    }

    /** "I know this" on a word the finished story started, or its Undo: it stops counting against today's new words. */
    fun toggleKnewNew(wordId: Long) = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        if (state.impact == null) return@launchIo
        val at = now()
        val knew = wordId in state.knewNew
        if (knew) repo.unknowStartedWord(wordId, at) else repo.knowStartedWord(wordId, at)
        val pace = repo.pace(at)
        _screen.update {
            if (it !is Screen.StoryReader) it
            else it.copy(knewNew = if (knew) it.knewNew - wordId else it.knewNew + wordId, pace = pace)
        }
    }

    /** "I forgot this" on a word in the open story, or its Undo. */
    fun toggleForgot(wordId: Long) {
        _screen.update {
            if (it !is Screen.StoryReader) it
            else it.copy(forgotten = if (wordId in it.forgotten) it.forgotten - wordId else it.forgotten + wordId)
        }
    }

    /** A word tapped in the open story: you looked it up, so reading it doesn't count as recalling it. */
    fun lookedUp(wordId: Long) {
        lookedUpWords += wordId
    }

    /** A word in a story tapped by you, not opened on its own: warm-up 1 stops opening one for you (#843). */
    fun wordTapped() = launchIo { repo.wordTapped() }

    /** The text's first word to tap, by paragraph and index. */
    private fun firstWord(reading: StoryReading): Pair<Int, Int>? = reading.paragraphs.withIndex().firstNotNullOfOrNull { (p, words) ->
        words.indexOfFirst { it.tappable() }.takeIf { it >= 0 }?.let { p to it }
    }

    // ------------------------------------------------------------ reading aloud

    /** The open story read aloud from line [from] of its narration, or only that line when [single]. */
    fun play(from: Int, single: Boolean = false) {
        val state = _screen.value as? Screen.StoryReader ?: return
        val reading = state.reading
        voice.play(reading.story.id, from, _speech.value.rate, single, spokenLines(reading.narration, reading.speakers, reading.clips))
    }

    /** Only the open story's sentence at line [line], as the sentence card's play button does. */
    fun playLine(line: Int) = play(line, single = true)

    /** A sentence on a word's page, from its recording, or the phone's voice for its speaker. */
    fun playStoryUse(use: StoryUse) {
        val line = use.line ?: return
        voice.play(null, 0, _speech.value.rate, single = true, spokenLines(listOf(line), listOf(use.speaker), listOf(use.clip)))
    }

    /**
     * [lines] to read aloud: from their recordings, or where a line has none,
     * the phone's voices, each of the cast in their own and the rest in the phone's first.
     */
    private fun spokenLines(lines: List<NarrationLine>, speakers: List<String?>, clips: List<Recording?>): (List<PhoneVoice>) -> List<SpokenLine> {
        val cast = repo.castVoices()
        return { voices ->
            val narrator = Voices.narrator(voices, null)
            val named = cast.map { it.first }.toSet()
            val others = speakers.filterNotNull().distinct().filter { it !in named }.map { it to Voices.forLabel(it) }
            val voiceOf = Voices.assign(voices, narrator.name, cast + others)
            lines.mapIndexed { i, line -> SpokenLine(line.text, line.speaker?.let(voiceOf::get) ?: narrator, clips.getOrNull(i)) }
        }
    }

    /** A grammar page's line [n] from your stories, on its own: its recording, or its speaker's phone voice. */
    fun playStoryLine(n: Int) {
        val state = _screen.value as? Screen.StoryReader ?: return
        val line = state.reading.fromStories.getOrNull(n) ?: return
        val cast = repo.castVoices()
        // Not the page's own narration, so the reader marks no line of it as playing.
        voice.play(STORY_LINE_KEY, 0, _speech.value.rate) { voices ->
            val narrator = Voices.narrator(voices, null)
            val spoken = line.speaker?.let { speaker ->
                val others = if (cast.any { it.first == speaker }) emptyList() else listOf(speaker to Voices.forLabel(speaker))
                Voices.assign(voices, narrator.name, cast + others)[speaker]
            }
            listOf(SpokenLine(line.text, spoken ?: narrator, line.clip))
        }
    }

    fun pausePlayback() = voice.pause()

    /** Leaving the reader stops it reading. */
    fun stopPlayback() {
        voiceEngine?.stop()
    }

    /** A new page, while not reading: the next play starts from it, not where reading last stopped. */
    fun forgetPlaybackPlace() {
        voiceEngine?.forgetPlace()
    }

    fun setSpeechRate(rate: Float) {
        setSpeech(_speech.value.copy(rate = rate))
        // Carries on at the new speed from the line it's on.
        val state = voice.state.value
        if (state.playing) state.line?.let(::play)
    }

    private fun setSpeech(settings: SpeechSettings) {
        _speech.value = settings
        launchIo { repo.setSpeechSettings(settings) }
    }

    /** A word's speaker button: its reading, in the phone's voice. */
    fun sayWord(kana: String) {
        voice.say(kana, _speech.value.rate) { voices -> Voices.narrator(voices, null) }
    }

    override fun onCleared() {
        voiceEngine?.shutdown()
    }

    private fun refreshStory() {
        val state = _screen.value as? Screen.StoryReader ?: return
        val reading = repo.readStory(state.reading.story.id, before = state.then?.storyId) ?: return
        val chapter = repo.chapterEntry(reading.story)
        val next = chapter?.let(::nextStep)
        _screen.update { if (it is Screen.StoryReader) it.copy(reading = reading, chapter = chapter, next = next) else it }
    }

    // ------------------------------------------------------------ dictionary

    /** The Dictionary tab, filtered to [status], or with its Grammar list showing when [grammar]. */
    fun openDictionary(status: StatusFilter = StatusFilter.ALL, grammar: Boolean = false, kana: Boolean = false) = launchIo {
        trail.clear()
        if (entries == null) {
            entries = repo.dictionary.entries()
            entryIds = entries!!.mapTo(HashSet()) { it.id }
        }
        statuses = repo.wordStatuses()
        met = repo.wordsMet()
        val state = Screen.Dictionary("", emptySet(), status, emptyList(), if (grammar) repo.grammarRows() else null, if (kana) kanaChart() else null)
        _screen.value = state.copy(rows = rows(state))
    }

    /** Words matching the query and filters, best match first; stops once its search is superseded. */
    private suspend fun rows(state: Screen.Dictionary): List<DictionaryRow> {
        val jlpt = entries ?: return emptyList()
        val ranks = if (state.query.isBlank()) null else repo.dictionary.search(state.query)
        currentCoroutineContext().ensureActive()
        val others = if (ranks == null) {
            statuses.keys.filter { it !in entryIds }
        } else {
            ranks.keys.filter { it !in entryIds }.sortedBy { ranks.getValue(it) }.take(MAX_OTHER_HITS)
        }
        val all = jlpt + repo.dictionary.entries(others)
        currentCoroutineContext().ensureActive()
        val matching = all.filter { e ->
            (ranks == null || e.id in ranks) &&
                (state.levels.isEmpty() || e.jlpt in state.levels) &&
                state.status.matches(statuses[e.id])
        }
        // Entries are in study order, and the sort is stable.
        val sorted = if (ranks == null) matching else matching.sortedBy { ranks.getValue(it.id) }
        return sorted.map { DictionaryRow(it, statuses[it.id], it.id in met) }
    }

    private fun filterDictionary(debounce: Long, change: (Screen.Dictionary) -> Screen.Dictionary) {
        val current = _screen.value as? Screen.Dictionary ?: return
        val next = change(current)
        _screen.value = next
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(debounce)
            val rows = withContext(Dispatchers.IO) { rows(next) }
            _screen.update {
                val same = it is Screen.Dictionary && it.query == next.query && it.levels == next.levels && it.status == next.status
                if (same) (it as Screen.Dictionary).copy(rows = rows) else it
            }
        }
    }

    /** The Dictionary tab's Grammar list in place of the words, or back to the words. */
    fun showGrammar(show: Boolean) = launchIo {
        val rows = if (show) repo.grammarRows() else null
        _screen.update { if (it is Screen.Dictionary) it.copy(grammar = rows, kana = null) else it }
    }

    /** The Dictionary tab's Kana chart in place of the words, or back to the words. */
    fun showKana(show: Boolean) = launchIo {
        val chart = if (show) kanaChart() else null
        _screen.update { if (it is Screen.Dictionary) it.copy(kana = chart, grammar = null) else it }
    }

    private fun kanaChart() = KanaChart(repo.kanaState(), repo.clock().dayOf(now()))

    fun search(query: String) = filterDictionary(150) { it.copy(query = query) }

    fun toggleLevel(level: Int) = filterDictionary(0) {
        it.copy(levels = if (level in it.levels) it.levels - level else it.levels + level)
    }

    fun setStatusFilter(status: StatusFilter) = filterDictionary(0) { it.copy(status = status) }

    fun openWord(wordId: Long, fromLock: Boolean = false) = launchIo {
        when (val current = _screen.value) {
            is Screen.Dictionary -> lastDictionary = current
            // A story comes back on the page you were reading.
            is Screen.StoryReader -> trail.addLast(current.copy(startPage = readerPage, startAt = null, resumeAt = null))
            // Anywhere else (Home's Recent words, a kanji page) is where Back returns.
            else -> trail.addLast(current)
        }
        showWord(wordId, fromLock)
    }

    private fun showWord(wordId: Long, fromLock: Boolean = false) {
        refreshBadge()
        val detail = repo.wordDetail(wordId) ?: return
        val settings = repo.settings()
        _screen.value = Screen.WordPage(detail, repo.clock(settings), fromLock)
    }

    fun closeWord() = launchIo {
        trail.removeLastOrNull()?.let { return@launchIo returnTo(it) }
        val state = lastDictionary
        if (state == null) {
            showHome()
            return@launchIo
        }
        statuses = repo.wordStatuses()
        _screen.value = state.copy(rows = rows(state))
    }

    private fun wordAction(action: (wordId: Long) -> Unit) = launchIo {
        val page = _screen.value as? Screen.WordPage ?: return@launchIo
        val wordId = page.detail.word.id
        action(wordId)
        showWord(wordId, page.fromLock)
    }

    // ------------------------------------------------------------ kanji

    /** Open a kanji's page; Back returns to the screen it was opened from. */
    fun openKanji(literal: String) = launchIo {
        val detail = repo.kanjiDetail(literal) ?: return@launchIo
        trail.addLast(_screen.value)
        _screen.value = Screen.KanjiPage(detail)
    }

    fun goBack() = launchIo { returnTo(trail.removeLastOrNull()) }

    /** Show a screen from the trail again, reloading the ones whose progress may have changed meanwhile. */
    private fun returnTo(screen: Screen?) {
        when (screen) {
            null, is Screen.Home -> showHome()
            is Screen.WordPage -> showWord(screen.detail.word.id, screen.fromLock)
            // A lock sheet comes back as the words you've learned since leave it; once the chapter opens it goes (#938).
            is Screen.Stories -> if (screen.lock == null) _screen.value = screen else repo.onePath {
                showStories(visit = screen.visit, lock = lockStill(screen.lock.entry.chapter.story.id))
            }
            is Screen.Series -> if (screen.lock == null) _screen.value = screen else repo.onePath {
                showSeries(screen.entry.series.id, visit = screen.visit, lock = lockStill(screen.lock.entry.chapter.story.id))
            }
            is Screen.KanjiPage -> repo.kanjiDetail(screen.detail.kanji.literal)?.let { _screen.value = Screen.KanjiPage(it) }
            is Screen.StatsPage -> _screen.value = Screen.StatsPage(repo.stats(now()))
            is Screen.Review -> resumeReview(screen)
            else -> _screen.value = screen
        }
    }

    /** Back from a word's page to the card it was opened from, unless the word was reset or suspended there. */
    private fun resumeReview(state: Screen.Review) {
        val s = session ?: return showHome()
        if (repo.unchanged(state.current.card)) {
            _screen.value = state
            return
        }
        s.drop(state.current.card.id)
        undo = null
        advance()
    }

    /** The lock sheet [chapterId] had, as the words you've learned since leave it; none once the chapter opens. */
    private fun lockStill(chapterId: String): LockInfo? = repo.lockInfo(chapterId)?.takeUnless { it.entry.ready }

    /** "Learn this word" on a word page opened from a lock sheet. */
    fun learnWord() = wordAction { repo.startWord(it, now()) }

    fun resetWord() = wordAction { repo.reset(it) }

    fun setSuspended(suspended: Boolean) = wordAction { repo.setSuspended(it, suspended) }

    companion object {
        private const val READER = "reader"
        private const val READER_AT = "reader_at"
        private const val READER_THEN = "reader_then"
        private const val VISITS = "visits"

        /** Search hits beyond the JLPT words to list, best first. */
        private const val MAX_OTHER_HITS = 200

        /** What's read when a grammar page plays a line from your stories: no story's id. */
        private const val STORY_LINE_KEY = -1L

        /** What's played for a kana's sound. */
        private const val KANA_KEY = -2L
    }
}
