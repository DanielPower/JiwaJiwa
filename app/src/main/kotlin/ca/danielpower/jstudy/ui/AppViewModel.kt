package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ca.danielpower.jstudy.BuildConfig
import ca.danielpower.jstudy.core.Feedback
import ca.danielpower.jstudy.core.FeedbackContext
import ca.danielpower.jstudy.core.SheetLead
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.HomeBuilt
import ca.danielpower.jstudy.core.HomeRefresh
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.cardRomaji
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.SittingProgress
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.data.BackupException
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.Entry
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.SpeechSettings
import ca.danielpower.jstudy.audio.Clips
import ca.danielpower.jstudy.audio.StoryVoice
import ca.danielpower.jstudy.core.Voices
import ca.danielpower.jstudy.data.Reminder
import ca.danielpower.jstudy.reminder.DailyReminder
import ca.danielpower.jstudy.data.RenshuuClient
import ca.danielpower.jstudy.data.RenshuuException
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.Summary
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.data.StoryUse
import ca.danielpower.jstudy.data.Undo
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.WordStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext

/**
 * A review card for [word], headed as the stories write it ([Headword.onCard]), with (する) once you've
 * met it [asVerb]. Its romaji reads the kana the card shows: あっち is acchi, not the dictionary's あちら.
 */
internal fun reviewCard(card: Card, word: Word, mastery: Int, storySpelling: String?, kanaState: KanaState?, asVerb: Boolean = false): ReviewCard {
    val written = Headword.onCard(storySpelling, word.display)
    val reading = written ?: word.kana
    val spelling = if (written == null && word.showsKanji) word.furigana!!.map { Ruby(it.base, it.ruby) } else listOf(Ruby(reading, null))
    val face = wordFace(spelling, kanaState)
    return ReviewCard(
        card, word, MasteryRules.furigana(mastery), mastery,
        written = written,
        romaji = Romaji.whole(reading, kanaState?.unclear.orEmpty()),
        face = face,
        asVerb = asVerb,
        kana = reading,
    )
}

/** [spelling] cut for romaji over the kana not practised yet, as a review card draws its word and a word's page does. */
internal fun wordFace(spelling: List<Ruby>, kanaState: KanaState?): List<Pair<FuriganaSegment, String?>>? =
    cardRomaji(spelling, kanaState?.unread.orEmpty())?.map { (piece, romaji) -> FuriganaSegment(piece.base, piece.ruby) to romaji }

/** What [KanaPractice] and [ReaderFlow] share with the [AppViewModel] that owns them (#662). */
internal interface FlowHost {
    val app: Application
    val repo: Repository
    val screen: MutableStateFlow<Screen>
    val limit: MutableStateFlow<LimitPrompt?>
    val speech: MutableStateFlow<SpeechSettings>
    val scope: CoroutineScope
    val clips: Clips
    /** The phone's speech engine, started the first time it's asked for. */
    val voice: StoryVoice
    /** The phone's speech engine if it's started, without starting it. */
    val voiceEngine: StoryVoice?
    val kana: KanaPractice
    val reader: ReaderFlow
    /** [AppViewModel]'s queue for taps' work: one at a time, in order, on an IO thread. */
    fun launchIo(block: suspend () -> Unit)
    fun now(): Long
    fun refreshBadge()
    fun showHome()
    fun showReviewTab()
    fun showStories()
    /** The word cards; [goingOn] when they follow kana practice in the same sitting, so its progress carries on. */
    fun beginReview(goingOn: Boolean = false)
    /** How far through the sitting, kana and word cards alike (#1118). */
    val sitting: SittingProgress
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

    /** The sitting whose first card was the first ever, so its once-only header lines wait a card (#1863). */
    private var introSession: StudySession? = null
    /** Whether a sitting is in the learner's first study days, worked out once a sitting (W4). */
    private var firstDays: Pair<StudySession, Boolean>? = null
    // One progress cue for a sitting, its kana and the word cards after them.
    private val sitting = SittingProgress()
    private var undo: Undo? = null
    private val lock = Mutex()
    // The Home on screen and what it was built from, so a resume moments later keeps it (#315).
    private var homeBuilt: Pair<Screen.Home, HomeBuilt>? = null

    /** The JLPT words. Other words join the list when a search finds them or you've started them. */
    private var entries: List<Entry>? = null
    private var entryIds: Set<Long> = emptySet()
    private var statuses: Map<Long, WordStatus> = emptyMap()
    private var met: Set<Long> = emptySet()
    /** How each word was first met, for the Dictionary's rows to head it as its card does (#1076). */
    private var metWords: Map<Long, MetWord> = emptyMap()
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

    // The chapter end page a review was started from, for closing it.
    private var reviewFrom: Screen.StoryReader? = null
    // The kana not clear yet as the review session began, for its cards' romaji.
    private var reviewKana: KanaState? = null
    // The nouns met as a verb with する as the session began, so its cards head them 運転(する) (#808).
    private var reviewVerbs: Set<Long> = emptySet()

    // What the reader and kana practice share with this view model (#662).
    private val host: FlowHost = object : FlowHost {
        override val app: Application get() = getApplication()
        override val repo: Repository get() = this@AppViewModel.repo
        override val screen: MutableStateFlow<Screen> get() = _screen
        override val limit: MutableStateFlow<LimitPrompt?> get() = _limit
        override val speech: MutableStateFlow<SpeechSettings> get() = _speech
        override val scope: CoroutineScope get() = viewModelScope
        override val clips: Clips get() = this@AppViewModel.clips
        override val voice: StoryVoice get() = this@AppViewModel.voice
        override val voiceEngine: StoryVoice? get() = this@AppViewModel.voiceEngine
        override val kana: KanaPractice get() = kanaPractice
        override val reader: ReaderFlow get() = readerFlow
        override fun launchIo(block: suspend () -> Unit): Unit = this@AppViewModel.launchIo(block)
        override fun now(): Long = this@AppViewModel.now()
        override fun refreshBadge(): Unit = this@AppViewModel.refreshBadge()
        override fun showHome(): Unit = this@AppViewModel.showHome()
        override fun showReviewTab(): Unit = this@AppViewModel.showReviewTab()
        override fun showStories(): Unit = this@AppViewModel.showStories()
        override fun beginReview(goingOn: Boolean): Unit = this@AppViewModel.beginReview(goingOn)
        override val sitting: SittingProgress get() = this@AppViewModel.sitting
    }
    private val kanaPractice: KanaPractice = KanaPractice(host)
    // Made before anything is shown: it reads the chapter to reopen from [saved] before it's cleared.
    private val readerFlow: ReaderFlow = ReaderFlow(host, saved)

    /**
     * The time everything here goes by: the phone's, or a test's that steps through days (IntroPathBundledTest,
     * #1267). Declared before [init] on purpose: its IO coroutine can reach [now] before the constructor has run
     * on past it, and a clock not yet set is null (#1340).
     */
    internal var clock: () -> Long = System::currentTimeMillis

    /** Renshuu, read with an API key; a test answers in its place (SetupImportTest, #1666). */
    internal var renshuu: (String) -> RenshuuClient = { RenshuuClient(it) }

    init {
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
                if (!readerFlow.resume()) showHome()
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

    private fun now() = clock()

    /**
     * Whether a tap's work is still queued or running. Each takes [lock] on the caller's thread as it's called
     * ([launchIo]) and hands it straight to the next, so free means none is left; IntroPathBundledTest waits on it.
     */
    internal val busy: Boolean get() = lock.isLocked

    /** Recount the Review tab's badge. Most screens do this on the way in. */
    private fun refreshBadge(
        at: Long = now(),
        pace: Pace = repo.pace(at),
        reads: ChapterEntry? = repo.readsBeforeReviews(at, pace),
    ) {
        // Past the day's time the cards keep for tomorrow, as Home and the Review tab say, so the badge doesn't count them (#1761).
        // Kana light it only with a check due now: new kana and a check later today aren't there to review (#1859).
        // While Home leads with the day's first chapter, the cards wait for it, so the count is quiet, not a call (#1944).
        _due.value = TabBadge(
            if (pace.sittingEnds) 0 else pace.sittingCards,
            repo.kanaCounts(at)?.checkDue == true,
            waits = reads != null,
        )
        _showLevels.value = repo.readLevel() != ReadLevel.NONE
    }


    private fun showHome() {
        reviewFrom = null
        trail.clear()
        session = null
        undo = null
        // The badge and Home counted at one moment, so they share the queue and the path's reads (#980), and the badge
        // takes Home's own pick and pace: working them out again cost the cold start 5 to 10 ms (#567, #1973).
        val at = now()
        val home = Screen.Home(
            repo.onePath {
                val d = repo.dashboard(at)
                refreshBadge(at, d.pace, repo.readsBeforeReviews(d.next, d.pace))
                homeBranch(d).let { b -> d.copy(branch = b, branchGenre = b?.let(::primaryGenre)) }
            },
        )
        // A chapter added behind you is pointed out once (#374): this Home shows it, the next won't.
        (home.dashboard.next as? NextUp.Read)?.chapter?.takeIf { it.item.added }?.let { repo.surfaceAdded(listOf(it.item)) }
        homeBuilt = home to HomeBuilt(home.dashboard.today, now(), repo.progressStamp())
        _screen.value = home
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveWordGraph()
            repo.fillSpellingsMet()
        }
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
        val at = now()
        val pace = from.pace?.let { repo.pace(at) }
        _screen.value = from.copy(pace = pace, reviewMinutes = pace?.let { repo.reviewMinutes(it, at) })
    }

    fun openReviewTab() = launchIo { showReviewTab() }

    private fun showReviewTab() {
        trail.clear()
        session = null
        undo = null
        val at = now()
        // One path and one Home pick for the badge and the tab: each worked out alone, the path was built twice (#1973).
        _screen.value = repo.onePath {
            val pace = repo.pace(at)
            val reads = repo.readsBeforeReviews(at, pace)
            refreshBadge(at, pace, reads)
            val summary = repo.summary(at)
            Screen.ReviewTab(summary, pace, chapterOnOffer(at, summary, pace), reads)
        }
    }

    /**
     * With today's cards done, the chapter Home's card still offers today, unless the day's stop has come: the Review
     * tab's way on (#1851), and a sitting's done screen's, so neither says "Done for today" while Home has a chapter
     * for today (#1883). Null with none, or with cards or kana still to do.
     */
    private fun chapterOnOffer(at: Long, summary: Summary, pace: Pace): ChapterEntry? =
        if (summary.started && summary.studyAhead != null && pace.sittingCards == 0 && (summary.kana?.due ?: 0) == 0) {
            repo.endNext(at).takeIf { it.stop?.stopped != true && it.warmUpsDone == null }?.chapter
        } else {
            null
        }

    /**
     * The system back button: word page to where it was opened, import to
     * settings, story to stories, stats to the Review tab, a review to the
     * chapter end page it started from, anything else home.
     */
    fun back() {
        when (_screen.value) {
            is Screen.Review, is Screen.Waiting, is Screen.Done, is Screen.DayEnd -> closeReview()
            is Screen.WordPage -> closeWord()
            is Screen.KanjiPage, is Screen.KanaReread -> goBack()
            is Screen.RenshuuImport -> closeImport()
            is Screen.StoryReader, is Screen.Series -> storyBack()
            is Screen.Setup -> setupBack()
            is Screen.Kana -> closeKana()
            is Screen.StatsPage -> openReviewTab()
            else -> goHome()
        }
    }

    /** Any way into reviews; past the day's time it's Keep reviewing, as each one then says ([Pace.keepReviewingLabel], #1412). */
    fun startReview() = launchIo {
        if (repo.pace(now()).sittingEnds) repo.keepReviewing(now())
        beginReview()
    }

    private fun beginReview(goingOn: Boolean = false) {
        // From a chapter's end page, closing the review comes back to it.
        reviewFrom = (_screen.value as? Screen.StoryReader)?.takeIf { it.impact != null }
        if (!goingOn) sitting.start()
        session = repo.session(now())
        reviewKana = repo.kanaState()
        reviewVerbs = repo.wordsMetAsVerb()
        undo = null
        advance()
    }

    /** Keep reviewing past today's limit (#1896): today's own reviews the limit held back, nothing of tomorrow's. */
    fun reviewPastLimit() = launchIo {
        // Past the day's time it's keeping on, as Study more is: its sitting doesn't end at once (#1412).
        if (repo.pace(now()).sittingEnds) repo.keepReviewing(now())
        repo.reviewPastLimit(now())
        beginReview()
    }

    fun studyMore() = launchIo {
        // Past the day's time, Study more is keeping on reviewing: its sitting doesn't end at once (#1412).
        if (repo.pace(now()).sittingEnds) repo.keepReviewing(now())
        repo.studyMore(now())
        sitting.start()
        session = repo.session(now())
        reviewKana = repo.kanaState()
        reviewVerbs = repo.wordsMetAsVerb()
        undo = null
        advance()
    }

    /** Keep reviewing, at a sitting's end at the day's time: the sitting carries on, as any started today will (#1412). */
    fun keepReviewing() = launchIo {
        repo.keepReviewing(now())
        if (session == null) beginReview() else advance()
    }

    /**
     * Show the next card, or the waiting or done screen. [undone] shows the card an Undo has just put back, which the
     * day's time never ends a sitting before: it was answerable when it was answered.
     */
    private fun advance(undone: Boolean = false) {
        val s = session ?: return showHome()
        // One pace for the badge and the next card. The day's end line reads its own, after [Repository.sittingEnded] keeps the stop.
        val at = now()
        val pace = repo.pace(at)
        refreshBadge(at, pace)
        val counts = ReviewCounts(s.newRemaining, s.learningRemaining, s.reviewRemaining)
        // The day's time used, the sitting ends after the card just answered, or before its first (#1412): on Good for
        // today, the stop kept, also when that card was its last, which had ended on the plain done screen.
        if (pace.sittingEnds && !undone && (!s.isEmpty() || undo != null)) {
            endKeptStop = repo.sittingEnded(now())
            // The answer that crossed the day's time can still be taken back, as on the wait screen (#1295).
            _screen.value = Screen.DayEnd(
                repo.summary(now()),
                repo.sittingEndLine(now(), answered = undo != null),
                pace.reviewsLeft,
                repo.takeFirstKnownLine(now()),
                canUndo = undo != null,
                creditLine = pace.readCreditLine,
            )
            return
        }
        val card = s.next(now(), pace.secondsLeft.takeUnless { undone }, pace.cardSeconds)
        if (card == null) {
            val due = s.nextLearningDue
            _screen.value = if (due != null) {
                Screen.Waiting(due, counts, repo.summary(now()), canUndo = undo != null)
            } else {
                val summary = repo.summary(now())
                Screen.Done(
                    summary, repo.studyMoreAddsProduction(now()), s.leftForLater, repo.takeFirstKnownLine(now()), pace.sittingEnds,
                    readOn = chapterOnOffer(now(), summary, pace),
                    left = reviewTabLeftLine(pace),
                    wayOn = reviewTabWayOn(pace, summary),
                    creditLine = pace.readCreditLine,
                )
            }
            return
        }
        val word = repo.dictionary.word(card.wordId)
        if (word == null) {
            // A word removed from the dictionary in an update; skip it.
            s.drop(card.id)
            return advance()
        }
        // As first met in a story (#1035): 空く "to be vacant", where the entry's own heading is 開く "to open". Before
        // a meeting is kept, as the stories first write it: 家, not the dictionary's うち (#2021).
        val met = MetWord.asked(repo.metWord(word.id), repo.storySpelling(word.id))
        val mastery = repo.progress(card.wordId).mastery
        val current = reviewCard(card, word.asMet(met), mastery, met?.spelling, reviewKana, asVerb = word.id in reviewVerbs)
        val reviewIntro = card.direction != Direction.PRODUCTION && repo.reviewIntroPending()
        if (reviewIntro) introSession = s
        // The first card ever has its own line under the header; the sitting's lines come on the card after.
        val after = if (introSession === s) 1 else 0
        // One line at a time (#1863): the steps line, else the coming-due line ([StudySession.startLine]).
        val start = s.startLine(now(), after)
        val steps = start == StudySession.STEPS_LINE
        _screen.value = Screen.Review(
            current = current,
            revealed = false,
            furiganaVisible = current.furigana == FuriganaMode.SHOWN,
            counts = counts,
            canUndo = undo != null,
            comesBackHint = s.comesBackHint,
            comingDue = start.takeUnless { steps },
            progress = sitting.at(s.asksLeft(now())),
            productionIntro = card.direction == Direction.PRODUCTION && repo.productionIntroPending(),
            reviewIntro = reviewIntro,
            askMeaning = card.direction != Direction.PRODUCTION && (firstDays?.takeIf { it.first === s }?.second ?: repo.inFirstStudyDays(now()).also { firstDays = s to it }),
            stepsAhead = steps,
            // Only the Japanese → English card's own miss: the other card's Wrong takes no mastery.
            missedLine = if (card.direction == Direction.RECOGNITION) repo.missedTodayLine(card.wordId, mastery, now()) else null,
        )
    }

    fun reveal() {
        val intro = (_screen.value as? Screen.Review)?.takeIf { !it.revealed }?.productionIntro == true
        if (intro) launchIo { repo.productionIntroSeen() }
        revealCard()
    }

    private fun revealCard() = _screen.update {
        if (it is Screen.Review && !it.revealed) it.copy(revealed = true, revealedAt = now(), shownBare = it.frontBare) else it
    }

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
        val (answer, u) = repo.answer(state.current.card, correct, now, bare = state.shownBare)
        s.answered(answer.card, repo.endOfToday(now))
        sitting.answer()
        undo = u
        advance()
    }

    /** The sitting's end at the day's time kept the day's stop just now ([Repository.sittingEnded]), for Undo. */
    private var endKeptStop = false

    fun undoLast() = launchIo {
        val u = undo ?: return@launchIo
        // From the sitting's end, the stop it kept goes with the answer, so leaving from the card keeps nothing (#1412).
        if (_screen.value is Screen.DayEnd && endKeptStop) repo.unkeepStop()
        endKeptStop = false
        repo.undo(u)
        session?.restore(u.cardBefore)
        sitting.unanswer()
        undo = null
        advance(undone = true)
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
            kanaDone = repo.verticalAllowed(),
            kanaReads = repo.kanaState().reads,
            hiraganaProgress = repo.kanaState().hiraganaProgress,
        )
    }

    /** Which kana you read already, from Settings: ones you read are never practised, and the rest are. */
    fun setKanaKnown(known: KanaKnown) = launchIo {
        // What the chips already show: stored Neither with hiragana done reads Hiragana only, and saving that would stop its checks (#2051).
        if (known == repo.kanaState().reads) return@launchIo
        repo.setKanaKnown(known)
        val done = repo.verticalAllowed()
        // Setup saves no level for someone it doesn't ask one (Setup.startLevel), so a switch away from Both clears it the same way.
        if (!Screen.Setup.asksLevel(known, done)) repo.setReadLevel(ReadLevel.NONE, now())
        refreshBadge()
        val level = repo.readLevel()
        _screen.update { if (it is Screen.Settings) it.copy(kana = known, kanaDone = done, kanaReads = repo.kanaState().reads, hiraganaProgress = repo.kanaState().hiraganaProgress, readLevel = level) else it }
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
        readerFlow.beforeGrammar = null
        kanaPractice.forget()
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

    /** The story id of Warm-up 1 when Home's card starts with it, as on a new learner's first open; null for anything else. */
    internal fun firstWarmUp(d: Dashboard?): Long? {
        val next = d?.next as? NextUp.Read ?: return null
        val e = next.chapter.item
        return e.story.id.takeIf { next.kind == ReadKind.START && e.warmUp && e.chapter.number == 1 && !e.read }
    }

    fun finishSetup() = launchIo {
        val setup = _screen.value as? Screen.Setup ?: return@launchIo
        _screen.value = Screen.Loading
        repo.finishSetup(setup.startLevel, setup.kana ?: KanaKnown.NONE, setup.vertical && SetupPage.DIRECTION in setup.pages, setup.reminderMinute, now())
        // Asked once: nothing ticked is skipped, as "Anything is fine" at the library's door, which then doesn't ask again.
        if (setup.asksGenres) repo.setLikedGenres(setup.liked)
        DailyReminder.schedule(getApplication(), repo.reminder())
        // Start starts: a learner new to kana goes straight into Warm-up 1, which Home's card would only
        // have named, one more tap (#1862). Back from it is Home, which isn't shown first.
        val d = repo.onePath { repo.dashboard(now()) }
        val warmUp = firstWarmUp(d) ?: return@launchIo showHome()
        readerFlow.chapterFrom = Screen.Home(d)
        readerFlow.beginStory(warmUp)
    }

    // ------------------------------------------------------------ kana

    /** Start studying, on the Review tab: any kana due first, then the word cards. */
    fun startStudy() = kanaPractice.startStudy()

    /** Kana practice from Home's Next card, going on to the cards ([thenCards]) when the card says so. */
    fun startKana(thenCards: Boolean) = kanaPractice.startKana(thenCards)

    /** "5 new kana" at the end of kana practice: the next set, now. */
    fun moreKana() = kanaPractice.moreKana()

    /** On from a set's lesson to its intro. */
    fun kanaLessonDone() = kanaPractice.kanaLessonDone()

    /** On from a new set's intro; with [know], "I know these": each is asked once, and quick and right is clear. */
    fun practiseKana(know: Boolean = false) = kanaPractice.practiseKana(know)

    /** "Can't listen now": the open sound question becomes the same kana by sight, with no miss, and the rest of the sitting too. */
    fun cantListen() = kanaPractice.cantListen()

    /** Answer the open kana question with [choice]: timed from when it opened, and saved straight away. */
    fun answerKana(choice: String) = kanaPractice.answerKana(choice)

    /** On from an answered question: a right one goes by itself, a wrong one on a tap, and either on a tap anywhere. */
    fun nextKana() = kanaPractice.nextKana()

    /** After kana practice started from Start studying: on to the word cards. */
    fun kanaThenReview() = kanaPractice.kanaThenReview()

    /** Leave kana practice: what's answered is saved already. */
    fun closeKana() = kanaPractice.closeKana()

    /** A kana's sound: its recording, else the phone's voice. */
    fun sayKana(text: String) = kanaPractice.sayKana(text)

    /** Kana one after the other, as a lesson's か → が row says both. */
    fun sayKanas(texts: List<String>) = kanaPractice.sayKanas(texts)

    /** Waits, up to [max] ms, while a kana's recording is still playing, so the next question's sound doesn't cut it off. */
    suspend fun awaitKanaSound(max: Long) = kanaPractice.awaitKanaSound(max)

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

    fun setReaderStyle(style: ReaderStyle) = readerFlow.setReaderStyle(style)

    /** A grammar page showed what ～ means: the next one folds it. The page in view keeps it open. */
    fun tildeNoteShown() = readerFlow.tildeNoteShown()
    fun libraryIntroShown() = readerFlow.libraryIntroShown()

    /** A screen drew the line saying reading lowered the reviews past today's limit (#1951): not again today. */
    fun readCreditNoteSeen() = launchIo { repo.readCreditNoteSeen(now()) }

    /** Home showed that the foundation is done (#1486): the next visit doesn't. */
    fun foundationNoteShown() = launchIo { repo.foundationNoteShown(now()) }

    /** The reader's settings menu opened: vertical text is no longer new. */
    fun readerMenuOpened() = readerFlow.readerMenuOpened()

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
                    renshuu(key).studiedVocab { page, pages ->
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
        // The finish page's Next, and the day's stop before the chapter you're on, worked out as the finish page and Home do (#1741).
        val end = repo.endNext(now())
        val next = end.chapter
        val at = now()
        // The chapters whose first line the Read tab shows: each story's next, and those with nothing new.
        val aside = repo.warmUpsAside()
        val lines = path.filter { it.shown }.map { it.next ?: it.chapters.first() } + nothingNew + listOfNotNull(next, aside?.let { it.next ?: it.chapters.first() })
        // A chapter added behind you is pointed out once (#374), on its story's card; not one folded away at your level, unless it leads.
        repo.surfaceAdded(path.filter { !it.atLevel || it.series.id == next?.series?.id }.mapNotNull { s -> s.next?.takeIf { it.added } })
        val opened = repo.libraryOpened(path, at)
        val pace = repo.pace(at)
        _screen.value = Screen.Stories(
            path = path,
            aside = aside,
            pace = pace,
            stop = end.stop?.takeIf { it.stopped },
            warmUpStop = repo.warmUpStop(at),
            overdue = pace.backlog && repo.overdue(at),
            nothingNew = nothingNew,
            shortReads = if (pace.reviewsTookDay) repo.shortReadIds(nothingNew) else emptySet(),
            place = repo.readerPlace(),
            lines = repo.firstLines(lines),
            next = next,
            follows = repo.follows(path),
            sceneWaits = repo.sceneWaitNotes(path),
            offMain = path.filter { repo.isBranch(it.series) }.mapTo(HashSet()) { it.series.id },
            reading = reading,
            foundationHeading = repo.foundationHeading(at),
            nothingNewFirst = nothingNewFirst,
            genres = repo.genres(),
            liked = repo.likedGenres(),
            // Once library stories past the early tier are open, the library door asks what you like (#684): in a card,
            // which covers nothing and stays until you answer or dismiss it (#1426).
            askGenres = !repo.genresAsked() && libraryDoorOpen(path),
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

    /** Opens "What do you like to read?" over the Read tab, from the library's card, note or link. */
    fun pickGenres() = _screen.update { if (it is Screen.Stories) it.copy(picking = true) else it }

    /** Keeps the genres you like ([ids], none to skip) and closes the question, the list ranked by them. */
    fun likeGenres(ids: List<String>) = launchIo {
        repo.setLikedGenres(ids)
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(picking = false, liked = ids.toSet(), askGenres = false, libraryNote = false) else it }
    }

    /**
     * Closes "What do you like to read?". Closing counts as an answer, all genres, so it asks once (#798); a
     * sheet reopened from "Change" keeps the picks you had.
     */
    fun closeGenres() = launchIo {
        if (!repo.genresAsked()) repo.setLikedGenres(emptyList())
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(picking = false, askGenres = false, libraryNote = false) else it }
    }

    /** "Got it" on the library's note: it doesn't show again. */
    fun libraryNoteSeen() = launchIo {
        repo.libraryNoteSeen()
        _screen.update { if (it is Screen.Stories) it.copy(libraryNote = false) else it }
    }


    /** A story from the path: one chapter opens straight away, more show their chapters. */
    fun openPathStory(entry: SeriesEntry) {
        if (entry.series.single) entry.chapters.firstOrNull()?.let { openStory(it.story.id) } else openSeries(entry.series.id)
    }

    fun openSeries(id: String) = launchIo { showSeries(id) }

    /** A library story's page, from the end page's "Now open in your Library" (#904); a one-chapter story opens straight to it. */
    fun openLibraryStory(id: String) = launchIo {
        val entry = repo.storyPath().firstOrNull { it.series.id == id } ?: return@launchIo
        if (entry.series.single) entry.chapters.firstOrNull()?.let { readerFlow.beginStory(it.story.id) } else showSeries(id)
    }

    private fun showSeries(id: String, visit: Long? = null, lock: LockInfo? = null) {
        val entry = repo.warmUpsAside()?.takeIf { it.series.id == id } ?: repo.storyPath().firstOrNull { it.series.id == id } ?: return showStories()
        val kept = visit ?: (_screen.value as? Screen.Series)?.takeIf { it.entry.series.id == id }?.visit ?: ++visits
        _screen.value = Screen.Series(entry, lines = repo.firstLines(entry.chapters.filter { it.ready || it.read }), visit = kept, lock = lock, cast = repo.castNames(entry.cast))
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
        val grammarFrom = readerFlow.beforeGrammar
        val chapter = when (screen) {
            // A grammar page before a chapter goes back to its chapters.
            is Screen.StoryReader -> if (screen.reading.lesson == null) screen.chapter else screen.then?.let { repo.story(it.storyId) }?.let { repo.chapterEntry(it) }
            else -> null
        }
        when {
            screen is Screen.Series && screen.lock != null -> closeLock()
            screen is Screen.StoryReader && screen.reading.lesson != null && grammarFrom != null -> {
                readerFlow.beforeGrammar = null
                if (grammarFrom is Screen.Dictionary) _screen.value = grammarFrom.copy(grammar = repo.grammarRows()) else returnTo(grammarFrom)
            }
            // A chapter opened from a word's page goes back to it.
            screen is Screen.StoryReader && trail.lastOrNull() is Screen.WordPage -> returnTo(trail.removeLastOrNull())
            screen is Screen.StoryReader && readerFlow.chapterFrom is Screen.Home -> showHome()
            screen is Screen.StoryReader && readerFlow.chapterFrom is Screen.ReviewTab -> showReviewTab()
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
    fun openStory(id: Long, anyway: Boolean = false) = readerFlow.openStory(id, anyway)

    /** The button at the end of a grammar page before a chapter: the grammar counts as seen, and the chapter opens. */
    fun readAfterLesson() = readerFlow.readAfterLesson()

    /** The over-limit sheet's main button ([LimitPrompt.lead]): the stories with nothing new, the reviews due, or Home. */
    fun limitLead(prompt: LimitPrompt) {
        _limit.value = null
        when (prompt.lead) {
            SheetLead.EASY_READ -> launchIo {
                trail.clear()
                showStories(nothingNewFirst = true)
            }
            SheetLead.REVIEWS -> startReview()
            SheetLead.GOOD_FOR_TODAY -> goHome()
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
    fun openGrammar(pageId: Long) = readerFlow.openGrammar(pageId)

    /**
     * "Report a problem" (#2098): the new-issue page for [about], with the app's version and commit, the learner's day
     * and the kana setup said they read added, and for a lesson the chapter it [leadsInto], by story id. Only read, so
     * it doesn't wait in line behind the taps' work.
     */
    suspend fun feedbackUrl(about: FeedbackContext, leadsInto: Long? = null): String = withContext(Dispatchers.IO) {
        val kana = when (repo.kanaKnown()) {
            KanaKnown.BOTH -> "Both"
            KanaKnown.HIRAGANA -> "Hiragana only"
            KanaKnown.NONE -> "Neither"
        }
        val then = leadsInto?.let { repo.story(it) }?.let { "${it.title} (${it.pathId})" }
        Feedback.url(about.copy(version = BuildConfig.VERSION_NAME, commit = BuildConfig.COMMIT, day = repo.feedbackDay(now()), kana = kana, leadsInto = then))
    }

    /**
     * The page the open story has settled on, of [pages] counting the finish stamp's, and its [first] word
     * (none on the stamp's page). For an unfinished chapter it's kept, so Home can come back to it.
     */
    fun readerAt(page: Int, pages: Int, first: Pair<Int, Int>?, chars: Int = 0) = readerFlow.readerAt(page, pages, first, chars)
    fun readerPaused() = readerFlow.readerPaused()
    fun readerResumed() = readerFlow.readerResumed()
    fun readerLeft() = readerFlow.readerLeft()

    /** A sentence on a word's page: its chapter opens on that page with the sentence shown, and Back comes back to the word. */
    fun openStoryAt(use: StoryUse) = launchIo {
        val page = _screen.value as? Screen.WordPage ?: return@launchIo
        trail.addLast(page)
        readerFlow.showStory(use.storyId, startAt = use.paragraph to use.index)
    }

    /** The finish stamp at the end of the text marks the story read; the summary follows once the stamp's been seen. */
    fun finishStory() = readerFlow.finishStory()

    /** "Read it again" on a story's end page: it opens again on its first page. */
    fun readAgain() = readerFlow.readAgain()

    /** "I know this" on a word the finished story started, or its Undo: it stops counting against today's new words. */
    fun toggleKnewNew(wordId: Long) = readerFlow.toggleKnewNew(wordId)

    /** "I forgot this" on a word in the open story, or its Undo. */
    fun toggleForgot(wordId: Long) = readerFlow.toggleForgot(wordId)

    /** A word tapped in the open story: you looked it up, so reading it doesn't count as recalling it. */
    fun lookedUp(wordId: Long) = readerFlow.lookedUp(wordId)

    /** A word in a story tapped by you, not opened on its own: warm-up 1 stops opening one for you (#843). */
    fun wordTapped() = readerFlow.wordTapped()

    // ------------------------------------------------------------ reading aloud

    /** The open story read aloud from line [from] of its narration, or only that line when [single]. */
    fun play(from: Int, single: Boolean = false) = readerFlow.play(from, single)

    /** Only the open story's sentence at line [line], as the sentence card's play button does. */
    fun playLine(lines: IntRange) = readerFlow.playLine(lines)

    /** A sentence on a word's page, from its recording, or the phone's voice for its speaker. */
    fun playStoryUse(use: StoryUse) = readerFlow.playStoryUse(use)

    /** A grammar page's line [n] from your stories, on its own: its recording, or its speaker's phone voice. */
    fun playStoryLine(n: Int) = readerFlow.playStoryLine(n)

    fun pausePlayback() = readerFlow.pausePlayback()

    /** Leaving the reader stops it reading. */
    fun stopPlayback() = readerFlow.stopPlayback()

    /** A new page, while not reading: the next play starts from it, not where reading last stopped. */
    fun forgetPlaybackPlace() = readerFlow.forgetPlaybackPlace()

    fun setSpeechRate(rate: Float) = readerFlow.setSpeechRate(rate)

    /** A word's speaker button: its reading, in the phone's voice. */
    fun sayWord(kana: String) {
        voice.say(kana, _speech.value.rate) { voices -> Voices.narrator(voices, null) }
    }

    override fun onCleared() {
        voiceEngine?.shutdown()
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
        metWords = repo.metWords()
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
        // Your words headed and meant as you first met them, as their cards are (#1076); one with no meeting kept as the
        // stories first write it, as its card asks it (#2021).
        val asked = sorted.mapNotNull { e ->
            if (statuses[e.id] == null) return@mapNotNull null
            MetWord.asked(metWords[e.id], repo.storySpelling(e.id))?.let { e.id to it }
        }.toMap()
        return repo.dictionary.asMet(sorted, asked).map { DictionaryRow(it, statuses[it.id], it.id in met || it.id in metWords) }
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

    /** A kana lesson from the chart, to read again; Back returns to the chart. */
    fun openKanaLesson(lesson: KanaLesson) = launchIo {
        trail.addLast(_screen.value)
        _screen.value = Screen.KanaReread(kanaPractice.reread(lesson))
    }

    fun search(query: String) = filterDictionary(150) { it.copy(query = query) }

    fun toggleLevel(level: Int) = filterDictionary(0) {
        it.copy(levels = if (level in it.levels) it.levels - level else it.levels + level)
    }

    fun setStatusFilter(status: StatusFilter) = filterDictionary(0) { it.copy(status = status) }

    fun openWord(wordId: Long, fromLock: Boolean = false) = launchIo {
        when (val current = _screen.value) {
            is Screen.Dictionary -> lastDictionary = current
            // A story comes back on the page you were reading.
            is Screen.StoryReader -> trail.addLast(readerFlow.left(current))
            // Anywhere else (Home's Recent words, a kanji page) is where Back returns.
            else -> trail.addLast(current)
        }
        showWord(wordId, fromLock)
    }

    private fun showWord(wordId: Long, fromLock: Boolean = false) {
        refreshBadge()
        val detail = repo.wordDetail(wordId) ?: return
        val settings = repo.settings()
        val word = detail.word
        val kana = repo.kanaState()
        val spelling = if (word.showsKanji && word.furigana != null) word.furigana!!.map { Ruby(it.base, it.ruby) } else listOf(Ruby(word.kana, null))
        _screen.value = Screen.WordPage(
            detail, repo.clock(settings), fromLock,
            face = wordFace(spelling, kana),
            romaji = Romaji.pane(word.kana, kana.unclear),
        )
    }

    fun closeWord() = launchIo {
        trail.removeLastOrNull()?.let { return@launchIo returnTo(it) }
        val state = lastDictionary
        if (state == null) {
            showHome()
            return@launchIo
        }
        statuses = repo.wordStatuses()
        metWords = repo.metWords()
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
        private const val VISITS = "visits"

        /** Search hits beyond the JLPT words to list, best first. */
        private const val MAX_OTHER_HITS = 200

    }
}
