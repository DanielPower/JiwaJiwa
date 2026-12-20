package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.SheetLead
import ca.danielpower.jstudy.core.SittingCue
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.ImportPlan
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLookNote
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.KanaUnit
import ca.danielpower.jstudy.core.DayStop
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.WayOn
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.KanaDayStop
import ca.danielpower.jstudy.data.CastNames
import ca.danielpower.jstudy.data.WarmUpsDone
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.LinePreview
import ca.danielpower.jstudy.data.Entry
import ca.danielpower.jstudy.data.GrammarRow
import ca.danielpower.jstudy.data.KanaExample
import ca.danielpower.jstudy.data.KanjiDetail
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.Reminder
import ca.danielpower.jstudy.data.Stats
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.VerticalReading
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Summary
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.WordDetail
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.WordStatus
import kotlinx.coroutines.flow.first
import ca.danielpower.jstudy.core.NextHeld
import ca.danielpower.jstudy.core.nextHeld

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
    /**
     * The word as the card draws it, with romaji over only the kana not practised yet (きれい is
     * き·re·い, never "kirei" on the front, #1172), else null: [ReviewCard.written]'s or the word's spelling.
     */
    val face: List<Pair<FuriganaSegment, String?>>? = null,
    /** A noun you've met as a verb with する in a story: headed 運転(する), so its gloss reads as the verb too (#808). */
    val asVerb: Boolean = false,
    /** The reading in kana, as the card spells it: said on the answer where the row over the word is all romaji already (#1326). */
    val kana: String? = null,
) {
    /** The row over the word is romaji throughout, so the line under it saying the same in romaji adds nothing (#1326). */
    val rowIsRomaji: Boolean get() = face?.let { f -> f.isNotEmpty() && f.all { it.second != null } } == true

    /**
     * What the answer's line under the word says: the kana reading where the row over it is all
     * romaji, else the whole romaji. A word written in kana only has the reading in the word
     * already, so the line is left out (ビル's "ビル" under ビル, #1403).
     */
    val answerReading: String? get() = when {
        !rowIsRomaji || kana == null -> romaji
        face?.joinToString("") { it.first.base } == kana -> null
        else -> kana
    }

    /** Romaji on the front too, while a kana in it hasn't been practised at all: whenever [face] has some. */
    val romajiOnFront: Boolean get() = face != null

    /** Whether the front shows kanji, whose reading furigana gives: not a word headed in kana ([written]) or written in kana only. */
    val asksKanji: Boolean get() = written == null && word.showsKanji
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

    /** Whether the row draws a mastery bar: a started word past 0, not suspended (a bare 0 is on no card back). */
    val showsMastery: Boolean get() = status != null && !status.suspended && status.state != CardState.NEW && status.mastery > 0
}

sealed interface Screen {
    data object Loading : Screen
    data class Home(val dashboard: Dashboard) : Screen

    /** The Review tab: today's cards, study days, and the way into a session. */
    /**
     * [pace] counts the cards ([ca.danielpower.jstudy.core.Pace.sittingCards], #1762) and says whether the day's time is
     * used: then they keep for tomorrow and Keep reviewing is the quieter way on ([ca.danielpower.jstudy.core.Pace.keepReviewingLabel], #1412, #1761).
     */
    /**
     * [readOn]: with nothing left to review, the chapter still on offer today, short of the day's stop (#1851).
     * [readsFirst]: with cards due, the chapter they wait for, as Home leads with it before the day's first chapter
     * ([ca.danielpower.jstudy.data.Repository.readsBeforeReviews], #1944): it's the main button, the reviews the quieter one.
     */
    data class ReviewTab(val summary: Summary, val pace: Pace, val readOn: ChapterEntry? = null, val readsFirst: ChapterEntry? = null) : Screen
    data class Review(
        val current: ReviewCard,
        val revealed: Boolean,
        /** Whether furigana is currently visible on the front. */
        val furiganaVisible: Boolean,
        val counts: ReviewCounts,
        val canUndo: Boolean,
        /** Say under the counts why this card is back after a Right: only on the first card that is (#1470). */
        val comesBackHint: Boolean = false,
        /** Before the first answer, why the counts are more than Home's due count: "14 due now, plus 5 coming due …" (#1397). */
        val comingDue: String? = null,
        /** When the answer showed, so a double tap on Show answer can't grade the card (#461). */
        val revealedAt: Long? = null,
        /** How far through the sitting, kana before the cards included (#1118). */
        val progress: SittingCue = SittingCue.NONE,
        /** Whether the front had no reading over the word when the answer showed, so a Right lets stories hide it (#1117). */
        val shownBare: Boolean = false,
        /** The first English → Japanese card ever: its front says what it asks, once (#1329). */
        val productionIntro: Boolean = false,
        /** The first card ever answered: it says how to answer it, until it's answered (#1863). */
        val reviewIntro: Boolean = false,
        /** A Japanese → English front in the learner's first study days says what to do with it (W4). */
        val askMeaning: Boolean = false,
        /** Before the first answer, whether new words here come back more than once in this sitting (#1863). */
        val stepsAhead: Boolean = false,
        /** On the back, under the mastery bar, the day a Wrong took it down: "Missed today, so it comes back sooner." (#2075). */
        val missedLine: String? = null,
    ) : Screen {
        /**
         * Whether the front shows the word with nothing over it to read it by: no furigana, and no romaji. A word with no
         * kanji on its front (ちょっと, or わかる as the stories write it) has no reading to show, so it's always bare: a
         * Right there holds nothing for a story and brings no early test ([ca.danielpower.jstudy.core.Reviewer.answer]).
         * Romaji over a kanji is drawn only with its furigana ([FuriganaText]'s `drawnOver`), so with the reading hidden
         * a front's romaji is over kana alone (痛い's い) and its kanji are still read bare (#2032).
         */
        val frontBare: Boolean get() = !current.asksKanji || !furiganaVisible
    }

    /** Only learning steps remain and none is due yet. */
    data class Waiting(val dueAt: Long, val counts: ReviewCounts, val summary: Summary, val canUndo: Boolean = false) : Screen
    /** [moreProduction]: whether "Study more" would bring in English → Japanese cards. */
    /** [later]: learning cards the sitting left due for the next one, answered Right as the last card (#1291). */
    /** [firstKnown]: the one-time line saying your first words are known (#1433). */
    /** [carriedOver]: the day's time is used, so any learning cards left keep for tomorrow (#1720, #1725). */
    /** [readOn]: the chapter Home still offers today, as on the Review tab once its cards are done (#1851, #1883). */
    data class Done(
        val summary: Summary,
        val moreProduction: Boolean,
        val later: Int = 0,
        val firstKnown: String? = null,
        val carriedOver: Boolean = false,
        val readOn: ChapterEntry? = null,
        /** What's left ([Pace.leftLine]), closed with a full stop, as the Review tab gives it (#1887). */
        val left: String? = null,
        /** Keep reviewing past today's limit or Study ahead ([reviewTabWayOn], #1896, #1926). */
        val wayOn: WayOn = WayOn.None,
        /** Why the reviews past today's limit fell ([Pace.readCreditLine], #1951). */
        val creditLine: String? = null,
    ) : Screen

    /**
     * A sitting ended at the day's time (core `Pace.sittingEnds`, #1412): Good for today, with Keep reviewing the
     * quieter way on. [line] gives the reason and the [left] cards that keep for tomorrow; [firstKnown] as on [Done].
     */
    data class DayEnd(val summary: Summary, val line: String, val left: Int, val firstKnown: String? = null, val canUndo: Boolean = false, val creditLine: String? = null) : Screen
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
        /** Whether every kana you learn has been clear, once: the kana course is done ([Repository.verticalAllowed]). */
        val kanaDone: Boolean = false,
        /** What you read now, from your kana progress ([KanaState.reads], #2051): Hiragana once those are clear. */
        val kanaReads: KanaKnown = kana,
        /** Hiragana's clear count over its total while it's all practised but not all clear ([KanaState.hiraganaProgress], #2051). */
        val hiraganaProgress: Pair<Int, Int>? = null,
    ) : Screen {
        /** Whether the kana row shows: not once a course you took is done, as then you read both and it has nothing to change (#2051). */
        val asksKana: Boolean get() = kana == KanaKnown.BOTH || !kanaDone

        /** Whether the level row shows: as setup asks it ([Setup.asksLevel], #1988). */
        val asksLevel: Boolean get() = Setup.asksLevel(kana, kanaDone)
    }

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
        val page: SetupPage = SetupPage.KANA,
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
         * starts from the first story, and vertical text waits until they're done;
         * the direction only for a level past N5, as vertical text waits for the N5 stories too.
         * What you like to read only when your level opens the library already;
         * anyone else is asked at its door (#684). The welcome is on the first page and the daily
         * reminder on the last, so neither is a tap of its own (#1862).
         */
        val pages: List<SetupPage> get() = SetupPage.entries.filter {
            when (it) {
                SetupPage.LEVEL -> asksLevel(kana)
                // Vertical text opens after the N5 stories, so only a level past N5 has it to choose (#2194).
                SetupPage.DIRECTION -> kana == KanaKnown.BOTH && VerticalReading.opens(startLevel) { false }
                SetupPage.GENRES -> asksGenres
                else -> true
            }
        }

        /** Whether setup asks what you like to read: your level has the library's door open (#684). */
        val asksGenres: Boolean get() = startLevel in libraryLevels && genres.isNotEmpty()

        /**
         * The counter over each page after the first: "Step 2 of 4". The first page is the welcome and the kana
         * question, so it has none: which pages follow depends on its answer, and Hiragana only and Neither have
         * no others (#1862). The level can still change the total (the genre page), live, on the page you pick it.
         */
        val stepLabel: String? get() {
            val step = pages.indexOf(page) + 1
            if (step <= 1) return null
            return "Step $step of ${pages.size}"
        }

        /** Whether Next can leave this page: not the kana page until one is picked. */
        val canGoOn: Boolean get() = page != SetupPage.KANA || kana != null

        /** The level setup saves: none while kana are still to learn, even if one was picked before going back. */
        val startLevel: Int get() = if (asksLevel(kana)) readLevel else ReadLevel.NONE

        companion object {
            /**
             * Whether you're asked the level you can already read, in setup and in Settings alike (#1988): only once you read
             * both kana, said so ([kana]) or by finishing the kana course ([kanaDone]). Anyone still learning kana starts from
             * the first story, and a level would fill its words in while they're on Warm-up 2.
             */
            fun asksLevel(kana: KanaKnown?, kanaDone: Boolean = false): Boolean = kana == KanaKnown.BOTH || kanaDone
        }
    }

    /** Kana practice: a new set's intro, its questions, then how you did. */
    data class Kana(
        val step: KanaStep,
        /** New kana (those the sitting only comes to later too) and kana to check still to get right, as the header counts show. */
        val newLeft: Int = 0,
        val checkLeft: Int = 0,
        /** How far through the sitting, the word cards after it included (#1118). */
        val progress: SittingCue = SittingCue.NONE,
    ) : Screen

    /** A kana lesson reopened from the kana chart, only to read: nothing is practised or saved (#1127). */
    data class KanaReread(val step: KanaStep.Lesson) : Screen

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
        /** The word with romaji over the kana not practised yet, as its card draws it ([wordFace]). */
        val face: List<Pair<FuriganaSegment, String?>>? = null,
        /** Its reading a sound at a time while a kana in it isn't clear, as the reader's pane gives it ("ni · ho · n"). */
        val romaji: String? = null,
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
        /**
         * The day's stop before the chapter you're on, when it has come ([Repository.EndNext.stop]): the one the finish
         * page and Home show, so the Read tab's nudge says Good for today's reason too (#1741). Null with no stop.
         */
        val stop: DayStop? = null,
        /** The kana warm-ups' stop, when Home's card shows it (#1777); it takes [stop]'s nudge's place. */
        val warmUpStop: KanaDayStop? = null,
        /** Whether a review has waited more than a day ([Repository.overdue]): only then does the nudge say to catch up (#1697, #1715). */
        val overdue: Boolean = false,
        /** Open chapters you haven't read that have nothing new to learn. */
        val nothingNew: List<ChapterEntry> = emptyList(),
        /** Past the day's time, the chapters of [nothingNew] that are short ([Repository.isShortRead]): they lead the list (#1929). */
        val shortReads: Set<String> = emptySet(),
        /** Where you left a chapter part way, for its story's bar. */
        val place: ReaderPlace? = null,
        /** Why a story under Locked for now is locked, once you tap it. */
        val lock: LockInfo? = null,
        /** Each listed chapter's first line: in kana or with romaji under it where it isn't shown as written, and as it's said ([Repository.firstLines]), by chapter id. */
        val lines: Map<String, LinePreview> = emptyMap(),
        /** The finish page's Next ([Repository.suggestedChapter]), whose story leads the list as "Next on your path". */
        val next: ChapterEntry? = null,
        /** What each open main-line story follows that you haven't read, by story id ([Repository.follows]). */
        val follows: Map<String, String> = emptyMap(),
        /** The note under "Opens as you learn" for each story [SeriesEntry.waitsOnScene], by id: "Opens after …". */
        val sceneWaits: Map<String, String> = emptyMap(),
        /** The ids of the stories off the main line ([Repository.isBranch]), as Home counts them. */
        val offMain: Set<String> = emptySet(),
        /** The story you're reading, by id ([Repository.reading]): Read's headline stays on it while Home offers something else (#875). */
        val reading: String? = null,
        /** "N5 stories done", over the path bar's line just after they are ([Repository.foundationHeading]). */
        val foundationHeading: String? = null,
        /** Asked for from the limit sheet: the chapters with nothing new lead, as they do past the limit (#311). */
        val nothingNewFirst: Boolean = false,
        /** The library's genres, in the order its chips show them. */
        val genres: List<Genre> = emptyList(),
        /** The genre ids you like ([Repository.likedGenres]): ranked first, nothing hidden. */
        val liked: Set<String> = emptySet(),
        /** The library's door has opened and you haven't answered yet: a card under Library asks what you like (#1426). */
        val askGenres: Boolean = false,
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
    data class Series(val entry: SeriesEntry, val lock: LockInfo? = null, val lines: Map<String, LinePreview> = emptyMap(), val visit: Long = 0, val cast: CastNames? = null) : Screen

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
        /** With [pace]: about how long its reviews due take, in minutes, as Home's card gives them (#1852). */
        val reviewMinutes: Int? = null,
        val rest: NextStep? = null,
        /** For a chapter, once read: why its story's next chapter isn't open, when it's locked ([nextHeld], #1425). */
        val held: NextHeld? = null,
        /** For a chapter read for the first time: the story it finished, or the whole path with it (#951). */
        val finished: Finished? = null,
        /** For one that [finished] its story: what the whole story brought (#1322). */
        val totals: StoryTotals? = null,
        /** For the chapter that [finished] the foundation: the N5 stories done and what comes next (#1486). */
        val foundation: FoundationDone? = null,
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
        /** Once read: the chapter's `meets` names as words, in their order, so "New faces" shows each one's reading (#1636). */
        val faces: CastNames? = null,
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
     * stories with it in, by kana, then any lookalikes to tell apart.
     */
    data class Intro(
        val units: List<KanaUnit>,
        val examples: Map<String, KanaExample>,
        val set: Int,
        val line: String,
        val looks: List<KanaLookNote>,
        /** "said like あ" for a katakana whose hiragana you've met, by kana. */
        val likes: Map<String, String> = emptyMap(),
    ) : KanaStep

    /** A page on what's new in a set, before its [intro]. */
    data class Lesson(
        val lesson: KanaLesson,
        val intro: Intro,
        val carryLine: String = "",
        val rowsLine: String = "",
    ) : KanaStep {
        /**
         * Whether the page is its set's intro too and goes on to practice: the vowels' and the borrowed
         * sounds', which show their rows and lookalikes themselves (#1689), while their intro would say
         * only its row; and っ's and ー's while their intro would be only the row (#1669).
         */
        val goesToPractice: Boolean
            get() = when {
                lesson == KanaLesson.VOWELS -> true
                !lesson.isSetIntro -> false
                lesson == KanaLesson.BORROWED -> intro.line.isEmpty() || intro.line == KanaCourse.sets.firstOrNull { it.lesson == lesson }?.let(KanaCourse::introLine)
                else -> intro.line.isEmpty() && intro.looks.isEmpty()
            }
    }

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
     * [more] would bring in (none unless this sitting finished the day's new kana), and the word cards
     * waiting next when Start studying began it.
     */
    /**
     * How the sitting went, and [more] kana "Learn more" would bring in, with what that [offer] says past the day's
     * allowance (#1198); none offered is 0 and no offer.
     */
    data class Done(val learned: Int, val checked: Int, val chart: KanaChart, val laterAt: Long?, val more: Int, val cardsNext: Int, val offer: KanaOffer? = null) : KanaStep
}

/** The kana chart: every kana's stage, and today, to pick out the ones met today. */
data class KanaChart(val state: KanaState, val today: Long)

/** A story whose new words would take you past today's limit, before it opens. */
data class LimitPrompt(
    val storyId: Long,
    val title: String,
    /** "Front row" or "Warm-up 2" ([ChapterEntry.tag]), for a story with more than one. */
    val chapter: String?,
    /** Today's count and what the story adds to it ([DayStop.sheet]). */
    val line: String,
    /** The main button: an easy read, the reviews due, or Good for today with neither, never a dead end (#1626). */
    val lead: SheetLead,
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
    /** The first chapter with words you've finished, which started words and moved none: its page says they come back as cards (#1328). */
    val firstWords: Boolean = false,
    /** The first chapter with words you've finished, with new words: its page says what "I know this" does (#1863). */
    val knowNote: Boolean = false,
)

/**
 * A way on from a chapter's end page: a chapter to go to, and how to name it on the button. [branch] is a quieter link
 * to a new story finishing the chapter opened; a library story ([libraryStory], by story id) is a link to that story's
 * page under the line "Now open in your Library", with its [label] the story's name (#904). At the day's stop
 * [nothingNew] is Home's pick, as a quiet second way on (#994), and [easyRead] the chapter with no new words offered
 * under it (#1634), which may be this one. [warmUpsDone] when today's warm-ups are done (#1147, #1597): Home is the
 * main way on, "Good for today", and the warm-up the quiet one.
 */
/** A chapter's title, scene and picture, as the finish page's pane shows what Next leads to (#2187). */
data class ChapterPreview(val title: String, val description: String, val art: String)

data class NextStep(
    val storyId: Long,
    val label: String,
    val branch: NextStep? = null,
    val libraryStory: String? = null,
    /** The new words reading it would start, for the line over it and the day's soft stop ([DayStop.line], #1487). */
    val newWords: Int = 0,
    val nothingNew: NextStep? = null,
    val warmUpsDone: WarmUpsDone? = null,
    val easyRead: NextStep? = null,
    /** Next is the story that carries on from this one's: the line saying so (#1356). */
    val continues: String? = null,
    /** A library story's first link: a line says what the Library is and that its stories are optional (#1358). */
    val libraryIntro: Boolean = false,
    /** Home's short easy read, which past the day's time leads Next ([DayStop.stopButton], #1967). */
    val shortRead: NextStep? = null,
    /** The chapter it opens, as the finish page's pane previews it (#2187): only an open chapter with a description. */
    val preview: ChapterPreview? = null,
)

/** A chapter or grammar page ([id]) to reopen, and the chapter a grammar page leads into ([then]). */
data class Reopen(val id: Long, val then: Long? = null)



enum class SetupPage { KANA, LEVEL, DIRECTION, GENRES }

sealed interface ImportStep {
    data class EnterKey(val error: String? = null) : ImportStep
    data class Fetching(val page: Int, val pages: Int) : ImportStep
    data class Preview(val plan: ImportPlan) : ImportStep
    data object Applying : ImportStep
    data class Done(val updated: Int) : ImportStep
}
