package ca.danielpower.jstudy.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import ca.danielpower.jstudy.core.CastMember
import ca.danielpower.jstudy.core.Answer
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.PartOfSpeech
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.sittingCards
import ca.danielpower.jstudy.core.DailyLimits
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.GrammarFirst
import ca.danielpower.jstudy.core.ImportPlan
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaDayBack
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.LocalWord
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.VerticalReading
import ca.danielpower.jstudy.core.RenshuuImport
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.ChapterLength
import ca.danielpower.jstudy.core.PageTime
import ca.danielpower.jstudy.core.ReadToday
import ca.danielpower.jstudy.core.ReadingPace
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StopBefore
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.RenshuuTerm
import ca.danielpower.jstudy.core.ReviewBudget
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StudyAhead
import ca.danielpower.jstudy.core.SuruVerbs
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.StudySettings
import ca.danielpower.jstudy.core.WordProgress
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.CastVoice
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.GrammarReadings
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.ReadingsMet
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.DayStop
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.ProgressStamp
import ca.danielpower.jstudy.core.FirstKnown
import ca.danielpower.jstudy.core.Recent
import ca.danielpower.jstudy.core.StartedWord
import ca.danielpower.jstudy.core.Streak
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordHistory
import ca.danielpower.jstudy.core.WordsWait
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.wordsTeacher
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StoryPath
import kotlin.random.Random
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.LockInfo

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
                newPerDay = int(SavedKeys.DAILY_NEW, d.newPerDay),
                dayMinutes = int(SavedKeys.DAY_MINUTES, d.dayMinutes),
                reviewCap = int(SavedKeys.REVIEW_CAP, d.reviewCap),
                rolloverHour = int(SavedKeys.ROLLOVER_HOUR, d.rolloverHour),
            )
        }.getOrDefault(d)
    }

    fun saveSettings(s: StudySettings) {
        store.writing {
            store.setValues(
                mapOf(
                    SavedKeys.DAILY_NEW to s.newPerDay.toString(),
                    SavedKeys.DAY_MINUTES to s.dayMinutes.toString(),
                    SavedKeys.REVIEW_CAP to s.reviewCap.toString(),
                    SavedKeys.ROLLOVER_HOUR to s.rolloverHour.toString(),
                ),
            )
            settingsSaves++
        }
    }

    private fun ahead(): StudyAhead = StudyAhead(
        day = store.getValue(SavedKeys.AHEAD_DAY)?.toLongOrNull() ?: 0,
        extraDaysToday = store.getValue(SavedKeys.AHEAD_EXTRA)?.toIntOrNull() ?: 0,
        at = store.getValue(SavedKeys.AHEAD_AT)?.toLongOrNull() ?: Long.MAX_VALUE,
        pastLimitDay = store.getValue(SavedKeys.PAST_LIMIT_DAY)?.toLongOrNull(),
    )

    private fun saveAhead(a: StudyAhead) {
        store.setValues(
            mapOf(
                SavedKeys.AHEAD_DAY to a.day.toString(),
                SavedKeys.AHEAD_EXTRA to a.extraDaysToday.toString(),
                SavedKeys.AHEAD_AT to a.at.toString(),
                SavedKeys.PAST_LIMIT_DAY to (a.pastLimitDay?.toString() ?: ""),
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
        store.getValue(SavedKeys.REVIEW_BUDGET)?.split(':')?.takeIf { it.size == 2 && it[0].toLongOrNull() == today }?.get(1)?.toIntOrNull()?.let { return it }
        return ReviewBudget.room(fixed).also { if (save) store.setValuesIfFree(mapOf(SavedKeys.REVIEW_BUDGET to "$today:$it")) }
    }

    /**
     * Today's queue: how many of each kind of card a session shows now ([DailyLimits]), with the
     * reading level's fill held to what's left of the day's review budget ([ReviewBudget], #751).
     */
    internal class Plan(
        val limits: DailyLimits,
        /** Reviews due that keep their schedule, and how many of them today's review limit takes. */
        val reviewsDue: Int,
        val reviews: Int,
        val learning: Int,
        /** The learning cards due by now ([learningCountedBy]). */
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

    /**
     * The one definition of a learning card counted as due, for Home, the Review badge, Today and the
     * forecast's first day: due by [now] (#1297). The learn-ahead window ([StudySession.LEARN_AHEAD_MILLIS])
     * only keeps a sitting going; outside one, a learning card due later today counts once its time comes,
     * so a card a sitting just left for later (#1291) isn't offered again straight away. Never further
     * off than a sitting shows, so a count never ends at the wait screen (#940).
     */
    private fun learningCountedBy(now: Long): Long = now

    private fun plan(settings: StudySettings, clock: StudyClock, now: Long, ahead: StudyAhead = ahead()): Plan {
        // Home asks for the same queue several times (its card, the pace, reviews past the limit, the badge): worked
        // out once for a moment while [onePath] runs (#980).
        val once = paths.once() ?: return planNow(settings, clock, now, ahead)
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
        val capped = minOf(limits.reviews, due)
        // Keep reviewing past today's limit takes every review due today (#1896); the fill's share stays as the limit left it.
        val reviews = if (ahead.pastLimitOn(today)) due else capped
        val learning = store.count(
            "SELECT COUNT(*) FROM card WHERE state IN (?, ?) AND suspended = 0",
            CardState.LEARNING.value,
            CardState.RELEARNING.value,
        )
        val learningNow = store.count(
            "SELECT COUNT(*) FROM card WHERE state IN (?, ?) AND suspended = 0 AND due_at <= ?",
            CardState.LEARNING.value,
            CardState.RELEARNING.value,
            learningCountedBy(now),
        )
        // New words come from the story path, so only unlocked production cards wait here.
        fun newWaiting(filled: Boolean) = store.count(
            "SELECT COUNT(*) FROM card WHERE ${newProduction(filled)}",
            CardState.NEW.value,
            Direction.PRODUCTION.value,
            *newDueArgs(limits).toTypedArray(),
        )
        val storyWaiting = newWaiting(false)
        // Reading comes first (#1412): before the day's first chapter, the words it will start have the first claim on
        // the day's new words, so the English → Japanese cards counted now are the ones a sitting after it asks (#1800).
        val firstRead = if (storyWaiting > 0 && limits.newCards > 0) firstReadWords(clock, today) else 0
        val story = minOf((limits.newCards - firstRead).coerceAtLeast(0), storyWaiting)
        val fillWaiting = reviewsDue(true)
        val fillNewWaiting = newWaiting(true)
        val fillLeft = store.count("SELECT COUNT(*) FROM card WHERE ${reviewsOf(fill = true)}")
        // Each Study more today adds a day's budget, as it adds a day's new cards.
        val room = budgetRoom(today, capped + learning + story, save = ahead == ahead()) + ReviewBudget.PER_DAY * ahead.extraOn(today)
        val filledDone = filledStarted(today)
        val fill = ReviewBudget.fill(
            room = room,
            reviewsWaiting = fillWaiting,
            reviewsDone = store.fillAnswered(today),
            productionWaiting = fillNewWaiting,
            productionDone = filledDone,
            productionCap = ReviewBudget.productionCap(fillLeft, limits.filledNewCards + filledDone),
            reviewsLeft = limits.reviews - capped,
        )
        return Plan(limits, due, reviews, learning, learningNow, storyWaiting, story, fillWaiting, fillNewWaiting, fill, fillLeft)
    }

    /**
     * The new words the day's first chapter will start, while none is read today ([Pace.readFirst]): the chapter Home's
     * card leads with then ([homeBasis]), as reading comes first (#1412) and reviews lead once it's read (#1714). Its
     * words take the day's new-word limit before any English → Japanese card does, whether a sitting comes before it or
     * after, so every screen counts the cards the sitting asks (#1800). A warm-up starts none.
     */
    private fun firstReadWords(clock: StudyClock, today: Long): Int {
        if (store.readBetween(clock.startOf(today), clock.startOf(today + 1)).isNotEmpty()) return 0
        return homeBasis().current?.takeIf { !it.warmUp }?.gap?.newWords ?: 0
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
            arrayOf(CardState.NEW.value.toString(), Direction.PRODUCTION.value.toString(), *newDueArgs(limits).map(Long::toString).toTypedArray()),
            "sort_key, id",
            limit,
        )
        val newWords = newWords(false, plan.story) + newWords(true, plan.fill.production)
        // Ordered by risk, so a sitting that ends at the day's time leaves the safest for tomorrow (#1412).
        return StudySession(reviews, newWords, learning, random = random, clock = clock, startedAt = now)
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
        val queue = queue(settings, clock, now)
        val due = queue.total
        val sitting = sittingPace(now)
        val steps = cardSteps(now)
        // The pile ([Pace.pile]) is timed as it was before the sitting's count took in learning cards due later today
        // (#1705): only the ones coming due in the next few minutes, so the count changing moves no decision.
        val pileSteps = cardSteps(now, now + StudySession.LEARN_AHEAD_MILLIS)
        val read = store.readBetween(clock.startOf(today), clock.startOf(today + 1))
        // Today's reading as the reader timed it; a chapter finished today with none of it timed is estimated (#1694).
        val timed = readToday(today)
        val readPace = readingPace()
        val untimed = read.filter { it !in timed.chapters }.map { chapterLength(it, readPace.secondsPerChar != null) }
        val answers = store.cardAnswers(today)
        val lastRead = store.lastReadBetween(clock.startOf(today), clock.startOf(today + 1))
        return Pace(
            newToday = store.count(
                "SELECT COUNT(*) FROM card WHERE introduced_day = ? AND start_source = 0 AND direction != ?",
                today,
                Direction.PRODUCTION.value,
            ),
            limit = settings.newPerDay,
            reviewsDue = due,
            dayMinutes = settings.dayMinutes,
            // Today's kana, word cards and reading as you spent them, each capped: the day's minutes used, with something
            // read, is a full day (#1611, #1655, #1694).
            minutesToday = sitting.spentToday(
                kana = store.kanaAnswers(today),
                cards = answers,
                sets = kanaState().setsOn(today),
                read = timed,
                untimed = untimed,
                readPace = readPace,
            ) / 60,
            stopShown = store.getValue(SavedKeys.STOP_DAY)?.toLongOrNull() == today,
            // Catching up is in minutes too, timed as Home's reviews card times them (#1547, #1655).
            dueMinutes = sitting.seconds(null, due, pileSteps) / 60,
            readToday = read.isNotEmpty(),
            reviewsAhead = steps.ahead?.words ?: 0,
            keepReviewing = store.getValue(SavedKeys.KEEP_REVIEWING_DAY)?.toLongOrNull() == today,
            cardSeconds = sitting.cardSeconds,
            // Reviews lead once after each chapter (#1714): a card answered since, and the next chapter leads again.
            reviewedSinceRead = lastRead != null && answers.any { it.at > lastRead },
            // Learning cards due past the next few minutes: Good for today says they come back later today (#1717).
            aheadLater = comingDue(now).later,
            // Reviews past today's limit, named apart where a line says what waits (#1826).
            reviewsOverLimit = queue.later,
            // Timed with the learning cards that sitting takes as well (#1942).
            overLimitMinutes = sitting.minutes(null, queue.later, steps),
            creditsLoweredToday = store.getValue(SavedKeys.CREDIT_LOWERED_DAY)?.toLongOrNull() == today,
            creditNoteSeenToday = store.getValue(SavedKeys.CREDIT_NOTE_DAY)?.toLongOrNull() == today,
        )
    }

    /** Today's reading as the reader timed it (#1694). */
    private fun readToday(today: Long): ReadToday = ReadToday.parse(store.getValue(SavedKeys.READ_TODAY))?.on(today) ?: ReadToday(today)

    /** How fast you read, from your last timed pages (#1694). */
    fun readingPace(): ReadingPace = ReadingPace.parse(store.getValue(SavedKeys.READ_PACE))

    /** Chapter [pathId]'s counted words, and its characters when [chars] (they're read from its text, so only when needed). */
    private fun chapterLength(pathId: String, chars: Boolean): ChapterLength {
        val words = needs[pathId]?.running ?: 0
        if (!chars) return ChapterLength(words, 0)
        val story = store.pathRows(listOf(pathId))[pathId]?.let { reader.story(it.id) } ?: return ChapterLength(words, 0)
        return ChapterLength(words, paragraphs(story).sumOf { p -> p.sumOf { it.surface.length } })
    }

    /**
     * A page the reader timed, [page] (#1694): added to today's reading and, a chapter's, to your reading pace. Written
     * straight away, so the app being stopped loses nothing.
     */
    fun addReadTime(page: PageTime, now: Long) {
        if (page.millis <= 0) return
        store.writing {
            val today = clock().dayOf(now)
            store.setValues(
                mapOf(
                    SavedKeys.READ_TODAY to readToday(today).plus(page, today).format(),
                    SavedKeys.READ_PACE to readingPace().plus(page).format(),
                ),
            )
        }
    }

    /**
     * Keeps that the day's soft stop came today, when [pace] says it comes before [next] ([DayStop.keep]), so it holds
     * until tomorrow, across a restart too (#1620). A read that keeps what it worked out: if a write is under way it's kept next time.
     */
    private fun keepStop(now: Long, at: StopBefore<ChapterEntry>?) {
        if (at == null || at.chapter.item.warmUp || !at.stop.keep) return
        store.setValuesIfFree(mapOf(SavedKeys.STOP_DAY to clock().dayOf(now).toString()))
    }

    /**
     * A review sitting ended at the day's time ([Pace.sittingEnds], #1412): the day's stop is kept, so it holds on Home
     * and every finish page for the rest of the day, as the stop a finish page shows does (#1620). Gives whether it
     * kept it just now, for an Undo to take back ([unkeepStop]).
     */
    fun sittingEnded(now: Long): Boolean {
        val day = clock().dayOf(now).toString()
        if (store.getValue(SavedKeys.STOP_DAY) == day) return false
        store.setValues(mapOf(SavedKeys.STOP_DAY to day))
        return true
    }

    /** The stop a sitting's end kept ([sittingEnded]) taken back, as Undo takes back the answer that crossed the time. */
    fun unkeepStop() = store.deleteValue(SavedKeys.STOP_DAY)

    /**
     * The line under a sitting's end at the day's time, [answered] whether it answered a card: the reason Home gives for its stop
     * before the chapter it's on, so the two agree ([Pace.sittingEndLine], #1649).
     */
    fun sittingEndLine(now: Long, answered: Boolean): String =
        pace(now).sittingEndLine(homePicks(now, daysAway = 0).second?.newWords ?: 0, answered)

    /** Keep reviewing, chosen at a sitting's end: the day's time ends no sitting for the rest of the day (#1412). */
    fun keepReviewing(now: Long) {
        store.setValues(mapOf(SavedKeys.KEEP_REVIEWING_DAY to clock().dayOf(now).toString()))
    }

    /** Word cards due before [at], learning ones too: what a day leaves for the next, for the review-load gauge (#1412). */
    internal fun dueBefore(at: Long): Int = store.count(
        "SELECT COUNT(*) FROM card WHERE state IN (?, ?, ?) AND suspended = 0 AND due_at < ?",
        CardState.REVIEW.value,
        CardState.LEARNING.value,
        CardState.RELEARNING.value,
        at,
    )

    fun endOfToday(now: Long): Long {
        val clock = clock()
        return clock.startOf(clock.dayOf(now) + 1)
    }

    // ------------------------------------------------------------ answers

    fun progress(wordId: Long): WordProgress = store.progress(wordId)

    /**
     * The line a Japanese → English card's back gives on the day a Wrong took the word's mastery down at [now], at
     * [mastery], else null ([Setback], #2075): never after a Right alone, nor on a day with no such miss.
     */
    fun missedTodayLine(wordId: Long, mastery: Int, now: Long): String? {
        val today = clock().dayOf(now)
        return setbackOf(store.logs(wordId), mastery)?.takeIf { it.on(today) }?.line(today)
    }

    /** Holds the readings of words whose cards have lapsed by being overdue ([Reviewer.lapsed], #2021). */
    internal fun holdLapsed(now: Long) = store.holdLapsed(Reviewer(Fsrs(), clock()).lapsedBefore(now), now)

    /** [bare]: the card's front showed no reading over the word ([Card.readingHeld]). */
    fun answer(card: Card, correct: Boolean, now: Long, bare: Boolean = false): Pair<Answer, Undo> = store.writing {
        val settings = settings()
        val reviewer = Reviewer(Fsrs(), clock(settings))
        val before = store.progress(card.wordId)
        // A filled word's first answer, while it's still the fill's, settles it: Right, it's known and leaves
        // reviews; Wrong, an ordinary card (#793). One a chapter made ordinary first is answered as one.
        val row = store.fillRow(card.wordId)
        val first = card.direction == Direction.RECOGNITION && card.startSource == StartSource.LEVEL && row?.answered == null
        val filled = first && row == null
        // A new English → Japanese card's first Right starts from its Japanese → English card (#1820).
        val recognition = if (card.direction == Direction.PRODUCTION && card.state == CardState.NEW) recognitionCard(card.wordId) else null
        save(card, before, reviewer.answer(card, before, correct, now, random, filled, bare, recognition), reviewer, now, first, row)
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
            // An English → Japanese answer can change the word's Japanese → English card: a Right answers it and frees its
            // reading for stories (#1820, #1415), a Wrong brings it due at the next rollover (#1751). Undo puts it back.
            val recognition = if (card.direction == Direction.PRODUCTION) recognitionCard(card.wordId) else null
            // A Right answers the Japanese → English card too, moving the word's mastery (#1820), and is logged apart; not
            // one on the card's steps, just after a Wrong showed the answer, so the Wrong's retest stands (#2103).
            val produced = recognition?.let { reviewer.produced(card, answer.log.correct, it, answer.progress, now, random) }
            produced?.let { store.saveProgress(db, it.progress) }
            val producedLogId = produced?.let { store.insertLog(db, it.log) }
            val changed = produced?.card ?: recognition?.let {
                if (reviewer.freesReading(card, answer.log.correct)) {
                    it.copy(readingHeld = false, heldAt = null).takeIf { _ -> it.readingHeld }
                } else {
                    reviewer.retest(card, answer.log.correct, it, now, ahead().extraOn(answer.log.day))
                }
            }
            changed?.let { store.updateCard(db, it) }
            val recognitionBefore = recognition?.takeIf { changed != null }
            val production = if (answer.unlockedProduction) {
                store.insertNewCard(db, card.wordId, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                    .takeIf { it > 0 }
            } else {
                null
            }
            (produced?.let { answer.copy(progress = it.progress) } ?: answer) to
                Undo(card, before, logId, production, first, fillBefore, recognitionBefore, producedLogId)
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
            undo.recognitionBefore?.let { store.updateCard(db, it) }
            undo.producedLogId?.let { store.deleteLog(db, it) }
        }
    }

    /**
     * The review done screen's line the first time words are known (#1433), or null. Asking for it
     * counts as showing it, so it comes back only while there's nothing to say yet ([FirstKnown]).
     */
    fun takeFirstKnownLine(now: Long): String? = store.writing {
        if (store.getValue(SavedKeys.FIRST_KNOWN) != null) return@writing null
        val first = FirstKnown.of(store.knownCrossings(), { store.progress(it).mastery >= MasteryRules.HIDE_AT }, clock().dayOf(now))
        if (first == FirstKnown.NotYet) return@writing null
        store.setValues(mapOf(SavedKeys.FIRST_KNOWN to "1"))
        if (first !is FirstKnown.Say) return@writing null
        // Each named as its card heads it.
        val named = first.wordIds.take(FirstKnown.NAMED)
        val words = dictionary.words(named)
        val met = store.metWords(named)
        val asVerbs = wordsMetAsVerb()
        FirstKnown.line(named.mapNotNull { id -> words[id]?.let { headword(it, asVerbs, met[id]) } }, first.wordIds.size)
    }

    fun studyMore(now: Long) {
        store.writing {
            val clock = clock()
            saveAhead(ahead().studyMore(clock.dayOf(now), now))
        }
    }

    /**
     * Keep reviewing past today's limit (#1896): for the rest of the day the review limit no longer holds back the
     * reviews due today ([StudyAhead.pastLimitDay]). Nothing moves forward from tomorrow, unlike [studyMore].
     */
    fun reviewPastLimit(now: Long) {
        store.writing { saveAhead(ahead().pastLimit(clock().dayOf(now))) }
    }

    /** Whether one more "Study more" would leave any English → Japanese cards to review. */
    fun studyMoreAddsProduction(now: Long): Boolean = studyAheadQueue(now).newCards > 0 && hasMetProduction()

    /**
     * Whether an English → Japanese card has been answered: until one has, the study-ahead line doesn't mention them,
     * as a learner who hasn't met one reads "with any English → Japanese cards waiting" as noise (newcomer pass 2, W6).
     */
    private fun hasMetProduction(): Boolean = store.count("SELECT COUNT(*) FROM card WHERE direction = ? AND reps > 0", Direction.PRODUCTION.value) > 0

    /** The queue one more "Study more" would leave: only unlocked production cards are new in reviews. */
    private fun studyAheadQueue(now: Long, settings: StudySettings = settings(), clock: StudyClock = clock(settings)): Queue =
        queue(settings, clock, now, ahead().studyMore(clock.dayOf(now), now))

    // ------------------------------------------------------------ dictionary

    fun wordStatuses(): Map<Long, WordStatus> = store.wordStatuses()

    fun wordDetail(wordId: Long): WordDetail? {
        val entry = dictionary.word(wordId) ?: return null
        // Headed as first met in a story, as its card is (#1076): ご飯, with 御飯 under "Also written", and わかる,
        // with 分かる there. The dictionary's reading isn't another spelling: あちら is a politer word than あっち.
        // A word of yours with no meeting kept, as the stories first write it, as its card asks it (#2021).
        val cards = store.cards("word_id = ?", arrayOf(wordId.toString()), "direction")
        val met = store.metWord(wordId).let { if (cards.isEmpty()) it else MetWord.asked(it, storySpelling(wordId)) }
        val word = entry.shownAsMet(met)
        val names = dictionary.partOfSpeechNames()
        val uses = storyUses(wordId)
        return WordDetail(
            word = word,
            forms = dictionary.forms(wordId).filter { it != entry.kana || it == word.kana },
            partsOfSpeech = word.senses.map { sense -> sense.partsOfSpeech.joinToString(", ") { PartOfSpeech.plain(it, names[it]) } },
            cards = cards,
            mastery = store.progress(wordId).mastery,
            suspended = store.isSuspended(wordId),
            history = store.logs(wordId),
            // A word met in kana keeps its kanji's links.
            kanji = kanjiIn(entry.asMet(met)),
            stories = uses,
            reading = if (uses.isEmpty()) null else reader.lineReading(uses.flatMap { u -> u.words + u.label.orEmpty() }.mapNotNull { it.wordId }),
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
        val reading = StoryReading(story, paragraphs, Speech.speakers(story.body), emptyMap(), emptyMap(), quoted = Speech.quoted(story.body))
        val sentence = reading.sentence(p, i) ?: return null
        val lines = reading.narration.indices.filter { reading.narration[it].p == p && reading.narration[it].words.first in sentence.words }
        val recorded = if (lines.isEmpty()) emptyList() else clips(story, reading.narration)
        return StoryUse(
            series = series,
            chapter = chapter,
            storyId = story.id,
            paragraph = p,
            index = i,
            words = paragraphs[p].slice(sentence.words),
            marked = sentence.words.filter { paragraphs[p][it].wordId == wordId }.map { it - sentence.words.first }.toSet(),
            speaker = reading.speakers.getOrNull(p),
            label = reader.labels(story.pathId, story.body).getOrNull(p),
            translation = sentence.translation,
            parts = lines.map { SpokenPart(reading.narration[it], recorded.getOrNull(it)) },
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
        // Each under the kanji of every spelling you met it in (#1110, #1141): 空く, met for 開く's entry, is on 空's
        // page and only on 開's once you've met 開く too; わかる is on 分's once you've met 分かる. A word met only in
        // kana is on none, and one with no meeting kept goes by the dictionary's.
        fillSpellingsMet()
        val metAll = store.metWords()
        val spellings = store.spellingsMet()
        // The card's first meeting leads, as the rows begin with it; it's there on its own in a database the backfill missed.
        fun meetings(id: Long): List<MetWord> {
            val first = metAll[id] ?: return spellings[id].orEmpty()
            return listOf(first) + spellings[id].orEmpty().filter { it.spelling != first.spelling }
        }
        val dictionarySpellings = dictionary.kanjiSpellings(started.keys)
        val candidates = started.keys.filter { id ->
            val all = meetings(id)
            if (all.isEmpty()) dictionarySpellings[id]?.any { literal in it.first } ?: false else all.any { literal in it.spelling }
        }
        val raw = dictionary.entries(candidates).associateBy { it.id }
        // Each with the meeting it's listed by: the spelling with this kanji, in the sense that spelling was met in.
        val mine = candidates.mapNotNull { id ->
            val entry = raw[id] ?: return@mapNotNull null
            val (meeting, segments) = MetWord.onKanji(meetings(id), literal, dictionarySpellings[id], entry.display, entry.kana) ?: return@mapNotNull null
            Kanjis.inWord(segments).firstOrNull { it.kanji == literal }?.let { Triple(id, meeting, it) }
        }
        // Headed and meant as met with this kanji (#1076, #1141): ご飯 on 飯's page, 空く "to be vacant" on 空's, and
        // 分かる on 分's though its card says わかる.
        val here = mine.mapNotNull { (id, meeting, _) -> meeting?.let { id to it } }.toMap()
        val entries = dictionary.asMet(mine.mapNotNull { raw[it.first] }, here).associateBy { it.id }
        val met = wordsMet()
        val yourWords = mine.mapNotNull { (id, _, use) ->
            val entry = entries[id] ?: return@mapNotNull null
            val reading = use.reading?.let { Kanjis.dictionaryReading(kanji, it, use.after) ?: it }
            // Met as the Dictionary counts it, in a chapter read or with a meeting kept, so the row leads with the sense met.
            KanjiWordRow(entry, started.getValue(id).mastery, reading, met = id in met || id in metAll)
        }.sortedByDescending { it.mastery }
        val yours = yourWords.mapTo(HashSet()) { it.entry.id }
        val spelledHere = dictionarySpellings.filterValues { segments -> segments.any { literal in it.first } }.keys
        return KanjiDetail(
            kanji = kanji,
            yourWords = yourWords,
            // Not a word you've started under another spelling: 開く's entry, met as 空く, isn't one to learn on 開's.
            moreWords = dictionary.wordsWithKanji(literal, MORE_WORDS + yours.size + spelledHere.size)
                .filter { it.id !in yours && it.id !in spelledHere }.take(MORE_WORDS),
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
            size = store.getValue(SavedKeys.STORY_TEXT_SIZE)?.toIntOrNull()?.takeIf { it in ReaderStyle.SIZES } ?: default.size,
            font = ReaderFont.entries.firstOrNull { it.name == store.getValue(SavedKeys.STORY_FONT) } ?: default.font,
            // A choice of vertical waits, kept, until it's offered and open (#2194).
            vertical = store.getValue(SavedKeys.STORY_VERTICAL) == "1" && verticalAllowed() && verticalOpen(),
        )
    }

    /**
     * Saves the reader's settings. While vertical text waits ([verticalAllowed], [verticalOpen]) the menu can't
     * choose it, so a saved choice of it stays, to come back once it opens.
     */
    fun setReaderStyle(style: ReaderStyle) {
        val kept = !style.vertical && store.getValue(SavedKeys.STORY_VERTICAL) == "1" && !(verticalAllowed() && verticalOpen())
        store.setValues(
            mapOf(
                SavedKeys.STORY_TEXT_SIZE to style.size.toString(),
                SavedKeys.STORY_FONT to style.font.name,
                SavedKeys.STORY_VERTICAL to if (style.vertical || kept) "1" else "0",
            ),
        )
    }

    /**
     * Whether vertical text is open, once the kana allow it (#2194): saved once the N5 stories are behind you
     * ([noteVerticalOpen]) or the reading level is past N5, and open from then on, so a chapter the stories add to
     * the foundation, or a lower level, never closes it again. A saved value, as it's read on every page turn.
     */
    fun verticalOpen(): Boolean {
        if (store.getValue(SavedKeys.VERTICAL_OPEN) == "1") return true
        if (!VerticalReading.opens(readLevel()) { false }) return false
        store.setValues(mapOf(SavedKeys.VERTICAL_OPEN to "1"))
        return true
    }

    /**
     * Saves vertical text as open once [path] has the N5 stories behind you, the library's own checkpoint
     * ([pastFoundation]): noted where a chapter opens or finishes, which work the path out anyway.
     */
    fun noteVerticalOpen(path: List<SeriesEntry>) {
        if (store.getValue(SavedKeys.VERTICAL_OPEN) == "1") return
        if (VerticalReading.opens(readLevel()) { pastFoundation(path) }) store.setValues(mapOf(SavedKeys.VERTICAL_OPEN to "1"))
    }

    fun speechSettings(): SpeechSettings {
        val default = SpeechSettings()
        return SpeechSettings(
            rate = store.getValue(SavedKeys.SPEECH_RATE)?.toFloatOrNull()?.takeIf { it in SpeechSettings.RATES } ?: default.rate,
        )
    }

    fun setSpeechSettings(settings: SpeechSettings) {
        store.setValues(mapOf(SavedKeys.SPEECH_RATE to settings.rate.toString()))
    }

    fun castVoices(): List<Pair<String, CastVoice>> = reader.castVoices()

    fun story(id: Long): SavedStory? = reader.story(id)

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
                if (moved != first) store.setValues(mapOf(SavedKeys.GRAMMAR_FIRST to GrammarFirst.format(moved)))
            }
            store.markStoryRead(id, now)
        }
    }

    fun readStory(id: Long, before: Long? = null): StoryReading? = reader.readStory(id, before)
    fun saveKanaNotes(save: KanaNotesSave) = reader.saveKanaNotes(save)
    fun topicOfPage(story: StoryRef): GrammarTopic? = reader.topicOfPage(story)
    private fun withText(row: StoryRow): SavedStory? = reader.withText(row)
    private fun clips(story: StoryRef, lines: List<NarrationLine>): List<Recording?> = reader.clips(story, lines)
    private fun paragraphs(story: StoryRef): List<List<ReadingWord>> = reader.paragraphs(story)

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

    /**
     * The story path, its locks, the grammar list, added chapters and branches ([StoryPathStore], #664). The
     * functions below hand through to it unchanged, so callers keep asking Repository.
     */
    private val paths = StoryPathStore(
        store,
        catalogOf = { catalog },
        needsOf = { needs },
        dictionaryOf = { dictionary },
        assetText = ::assetText,
        clock = { clock() },
        readLevel = ::readLevel,
        kanaKnown = ::kanaKnown,
        kanaState = ::kanaState,
        readerPlace = ::readerPlace,
        hasKana = ::hasKana,
        readingsIn = ::readingsIn,
    )

    /**
     * [block], with the story path worked out at most once however often it's asked for: for a screen
     * that asks several things of it. Only for reading, as anything [block] saves won't show in the path.
     * One per thread, shared with [StoryPathStore.onePath], so a call nested in either keeps the same.
     */
    fun <T> onePath(block: () -> T): T = paths.onePath(block)
    private fun savedPath(): Map<String, StoryRow> = paths.savedPath()
    private fun wordCards(): WordCards = paths.wordCards()
    private fun grammarFirst(): Map<String, String> = paths.grammarFirst()
    private fun grammarKnewBefore(): Set<String> = paths.grammarKnewBefore()
    private fun grammarDays(): Map<String, Long> = paths.grammarDays()
    fun storyPath(): List<SeriesEntry> = paths.storyPath()
    fun warmUpsAside(): SeriesEntry? = paths.warmUpsAside()
    fun surfaceAdded(chapters: Collection<ChapterEntry>) = paths.surfaceAdded(chapters)
    fun isWarmUp(story: StoryRef): Boolean = paths.isWarmUp(story)
    fun chapterEntry(story: StoryRef): ChapterEntry? = paths.chapterEntry(story)
    fun stepToLearn(story: StoryRef): StepToLearn? = paths.stepToLearn(story)
    fun lessonsBefore(story: StoryRef): List<GrammarTopic> = paths.lessonsBefore(story)
    fun lockInfo(chapterId: String): LockInfo? = paths.lockInfo(chapterId)
    fun grammarRows(): List<GrammarRow> = paths.grammarRows()
    fun grammarPageId(topic: GrammarTopic): Long? = paths.grammarPageId(topic)
    fun seenGrammar(): Set<String> = paths.seenGrammar()
    fun learnGrammar(topic: GrammarTopic, now: Long, before: Long) = paths.learnGrammar(topic, now, before)
    fun totals(series: PathSeries): StoryTotals = paths.totals(series, kanaKnown() == KanaKnown.NONE)

    /** What finishing the foundation says (#1486), from [path] as it is now: what it did for you and what comes next. */
    fun foundationDone(path: List<SeriesEntry>): FoundationDone =
        FoundationDone(paths.foundationTotals(path), FoundationDone.nextStory(path), readLevel() != ReadLevel.NONE)

    /** A chapter finished the foundation ([Finished.FOUNDATION]): Home says so once ([foundationNote]). */
    fun markFoundationDone() = store.setValues(mapOf(SavedKeys.FOUNDATION_DONE to FOUNDATION_HOME))

    /** Written when Home's note shows, so it gives way on the next visit. */
    fun foundationNoteShown(now: Long) {
        if (store.getValue(SavedKeys.FOUNDATION_DONE) != FOUNDATION_HOME) return
        store.setValues(mapOf(SavedKeys.FOUNDATION_DONE to NOTE_SEEN, SavedKeys.FOUNDATION_DONE_DAY to clock().dayOf(now).toString()))
    }

    /**
     * What the Read tab's path bar says of the foundation just finished (#1533): "N5 stories done" while Home is still
     * to say so, and for the rest of the study day it did. Else null.
     */
    fun foundationHeading(now: Long): String? {
        val fresh = store.getValue(SavedKeys.FOUNDATION_DONE) == FOUNDATION_HOME ||
            store.getValue(SavedKeys.FOUNDATION_DONE_DAY)?.toLongOrNull() == clock().dayOf(now)
        return if (fresh) FoundationDone.title(readLevel() != ReadLevel.NONE) else null
    }

    /** Home's one note that the foundation is done, while it's still to show. */
    private fun foundationNote(path: List<SeriesEntry>): FoundationDone? =
        if (store.getValue(SavedKeys.FOUNDATION_DONE) == FOUNDATION_HOME) foundationDone(path) else null
    fun follows(path: List<SeriesEntry>): Map<String, String> = paths.follows(path)
    fun sceneWaitNotes(path: List<SeriesEntry>): Map<String, String> = paths.sceneWaitNotes(path)
    fun isBranch(series: PathSeries) = paths.isBranch(series)
    fun branchesOpenedBy(chapter: ChapterEntry): List<SeriesEntry> = paths.branchesOpenedBy(chapter)
    fun mentionBranch(open: List<SeriesEntry>, card: String, today: Long): SeriesEntry? = paths.mentionBranch(open, card, today)
    fun libraryOpened(path: List<SeriesEntry>, now: Long): Map<String, Long> = paths.libraryOpened(path, now)
    fun atLibraryDoor(series: PathSeries) = paths.atLibraryDoor(series)
    fun libraryLevels(): Set<Int> = paths.libraryLevels()

    /**
     * Reading a chapter or grammar page into words, with its notes, lines and clips, and the reader's place
     * ([ChapterReader], #664). The functions in "stories" above and the reader place below hand through to it.
     */
    private val reader = ChapterReader(
        appContext,
        store,
        catalogOf = { catalog },
        needsOf = { needs },
        dictionaryOf = { dictionary },
        paths = paths,
        assetText = ::assetText,
        kanaState = ::kanaState,
        verticalAllowed = ::verticalAllowed,
        verticalOpen = { verticalOpen() },
        readerStyle = ::readerStyle,
        storySpelling = ::storySpelling,
    )

    /** How the stories first write each word, for a card or list to head it the same way ([Headword.shown]). */
    private val storySpellings: Map<Long, String> by lazy { Headword.storySpellings(catalog, needs) }

    fun storySpelling(wordId: Long): String? = storySpellings[wordId]

    /**
     * What heads [word] outside the reader: the spelling you first met it in ([met], [MetWord.heading]; ご飯,
     * not the dictionary's 御飯, #1076), else ついに as the stories write it, not the dictionary's 遂に, and
     * 運転(する) once you've met it as a verb ([metAsVerb], from [wordsMetAsVerb]; #808).
     */
    fun headword(word: Word, metAsVerb: Set<Long> = emptySet(), met: MetWord? = null): String =
        MetWord.heading(met, storySpelling(word.id), word.display, word.kana, metAsVerb = word.id in metAsVerb)

    /** How each of [ids] was first met in a story ([ProgressStore.metWords]), in one query; every word met for null. */
    fun metWords(ids: Collection<Long>? = null): Map<Long, MetWord> = store.metWords(ids)

    /** The nouns each chapter uses as a verb with する (stories/verbs.json, [SuruVerbs]); none if the build has no list. */
    private val suruVerbs: Map<String, Set<Long>> by lazy {
        runCatching { assetText("stories/verbs.json") }.getOrNull()?.let(SuruVerbs::parse).orEmpty()
    }

    /** Nouns you've met as a verb with する in a chapter you've read (運転する), so cards head them 運転(する). */
    fun wordsMetAsVerb(): Set<Long> {
        val read = savedPath().filterValues { it.readAt != null }.keys
        return read.flatMapTo(HashSet()) { suruVerbs[it].orEmpty() }
    }

    private fun readingsIn(story: StoryRef): Set<MetReading> = reader.readingsIn(story)
    fun showsTapIntro(story: StoryRef): Boolean = reader.showsTapIntro(story)
    fun wordTapped() = reader.wordTapped()

    /** Whether no card has been answered yet: the first card ever says how to answer it (#1863). */
    fun reviewIntroPending(): Boolean = !store.anyAnswer()

    /**
     * Whether today is one of the first [FIRST_STUDY_DAYS] days a Japanese → English card was shown, today counted (UX's
     * days 15-28 pass, W4): a front's faint "What does it mean?" line is for a newcomer who doesn't know to say the
     * meaning, then tap. Days of kana or reading alone don't use one up.
     */
    fun inFirstStudyDays(now: Long): Boolean {
        val clock = clock()
        return (store.recognitionDays() + clock.dayOf(now)).size <= FIRST_STUDY_DAYS
    }

    /** Whether the first English → Japanese card still needs its line saying what it asks (#1329). */
    fun productionIntroPending(): Boolean = store.getValue(SavedKeys.PRODUCTION_INTRO) == null

    /** The first English → Japanese card's line has been seen: it doesn't come back. */
    fun productionIntroSeen() {
        if (productionIntroPending()) store.setValues(mapOf(SavedKeys.PRODUCTION_INTRO to "1"))
    }
    private fun hasKana(id: String, kana: Collection<String>): Boolean = reader.hasKana(id, kana)
    fun warmUpKana(story: StoryRef, now: Long): Pair<List<String>, KanaLesson?>? = kanaStore.warmUpKana(story, now)

    fun firstLines(chapters: List<ChapterEntry>): Map<String, LinePreview> = reader.firstLines(chapters)

    fun castNames(cast: List<CastMember>): CastNames = reader.castNames(cast)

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
     *
     * A review card due within three days whose word you read untapped is answered Right instead, once a day at most:
     * with its furigana shown somewhere in the chapter, as a Right with the reading shown, which holds a reading it takes
     * across known; it never frees a hold ([Reviewer.readCredits], [Reviewer.readCredit], #1820, #1881).
     */
    fun readWords(story: SavedStory, lookedUp: Set<Long>, now: Long) {
        val clock = clock()
        val reviewer = Reviewer(Fsrs(), clock)
        val today = clock.dayOf(now)
        val paragraphs = paragraphs(story)
        val ids = StoryPath.words(paragraphs).mapNotNull { it.wordId }
        val pastLimitBefore = pastLimitCount(now)
        var credited = false
        // As the reader drew them, before this chapter moves any card or meets its readings.
        val aided = reader.aidedWords(paragraphs)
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
                if (reviewer.readCredits(card, now, tapped = false, filled = filled)) {
                    credited = true
                    save(card, before, reviewer.readCredit(card, before, now, aided = id in aided, fuzz = random), reviewer, now)
                } else if (reviewer.readCounts(card, now)) {
                    save(card, before, reviewer.read(card, before, now, random, filled), reviewer, now)
                } else if (!filled) {
                    val met = reviewer.meet(card, before) ?: continue
                    store.saveProgress(db, met)
                    store.insertNewCard(db, id, Direction.PRODUCTION, now / 1000, dueAt = reviewer.productionDue(now))
                }
            }
        }
        // Reading's credits took some of the reviews past today's limit inside it, with nothing answered (#1951).
        if (credited && pastLimitCount(now) < pastLimitBefore) store.setValues(mapOf(SavedKeys.CREDIT_LOWERED_DAY to today.toString()))
    }

    private fun pastLimitCount(now: Long): Int = settings().let { queue(it, clock(it), now) }.later

    /** The line saying reading lowered the reviews past today's limit was shown ([Pace.readCreditLine]): not again today (#1951). */
    fun readCreditNoteSeen(now: Long) = store.setValues(mapOf(SavedKeys.CREDIT_NOTE_DAY to clock().dayOf(now).toString()))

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
            // Counted at the finish so a chapter's opening reads only the total (#1240).
            if (story.readAt == null) paths.readGrammar(GrammarReadings.readIn(paragraphs(story)))
            // A warm-up's words aren't learned there: they come back when the stories meet them.
            if (isWarmUp(story)) {
                emptyList()
            } else {
                readWords(story, lookedUp, now)
                // Its clear kana read without a tap can count as their checks (#2049). Only practised kana are drawn
                // without romaji, and only clear ones count.
                kanaStore.readKana(paragraphs(story).flatten().filter { w -> w.wordId == null || w.wordId !in lookedUp }.map { it.surface }, now)
                forgetWords(forgotten, now)
                store.meetReadings(readingsIn(story))
                startStoryWords(story, now).also { meetWords(story, now) }
            }
        }
    }

    /**
     * Each word with a card that chapter [story] uses keeps how it first met it there, if it had no
     * meeting yet ([ProgressStore.meetWords], #1035): its card shows that spelling and sense from now on.
     */
    private fun meetWords(story: SavedStory, now: Long) {
        val spellings = MetWord.spellingsIn(paragraphs(story), reader::ownSpelling)
        store.transaction { db ->
            store.meetWords(db, spellings.mapValues { it.value.first() })
            // Every spelling, for kanji pages (#1141): わかる here and 分かる in a later chapter put it on 分's.
            store.meetSpellings(db, spellings, now)
        }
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

    /**
     * The reading level, its fill and the catch-up after an update ([LevelFill], #664). The functions below
     * hand through to it unchanged.
     */
    private val levelFill = LevelFill(
        store,
        catalogOf = { catalog },
        dictionaryOf = { dictionary },
        paths = paths,
        clock = { clock() },
        recognitionCard = ::recognitionCard,
    )

    fun readLevel(): Int = levelFill.readLevel()
    fun setReadLevel(level: Int, now: Long) {
        levelFill.setReadLevel(level, now)
        // A level past N5 opens vertical text for good, so lowering it later doesn't close it (#2194).
        verticalOpen()
    }
    fun catchUpLevelGrammar() = levelFill.catchUpLevelGrammar()
    fun catchUpReadLevel(now: Long) = levelFill.catchUpReadLevel(now)

    /** True on a fresh install, before you've been through setup. Existing progress counts as set up. */
    fun needsSetup(): Boolean {
        if (store.getValue(SavedKeys.SETUP_DONE) == "1") return false
        val started = store.count("SELECT COUNT(*) FROM card WHERE state != ?", CardState.NEW.value) +
            store.count("SELECT COUNT(*) FROM review_log")
        if (started > 0) {
            store.setValues(mapOf(SavedKeys.SETUP_DONE to "1"))
            return false
        }
        return true
    }

    /**
     * The words to learn at each level, for setup and Settings ([NotReviewed.counted]): from the counts the
     * dictionary's build bundles, so setup doesn't wait for its copy.
     */
    fun levelCounts(): Map<Int, Int> = NotReviewed.counted(Dictionary.bundledCounts(appContext.assets) ?: dictionary.levelCounts())

    /** Finish the first run: the level you read at, filled in, and the reminder. */
    fun finishSetup(readLevel: Int, kana: KanaKnown, vertical: Boolean, reminderMinute: Int?, now: Long) {
        // Wait for the dictionary's copy (#468) before storing anything: closed during that wait, setup
        // runs again in full, rather than with the level saved and its words never filled in.
        dictionary
        store.writing {
            if (reminderMinute != null) saveReminder(Reminder(enabled = true, minuteOfDay = reminderMinute))
            setKanaKnown(kana)
            // Written as chosen: the level that opens it is saved just after (#2194).
            store.setValues(mapOf(SavedKeys.STORY_VERTICAL to if (vertical && kana == KanaKnown.BOTH) "1" else "0"))
            levelFill.setReadLevelNow(readLevel, now)
            verticalOpen()
            store.setValues(mapOf(SavedKeys.SETUP_DONE to "1"))
        }
    }

    // ------------------------------------------------------------ kana

    /**
     * Kana progress, practice and clips, and the clear day vertical text waits on
     * ([KanaStore], #664). The functions below hand through to it unchanged.
     */
    private val kanaStore = KanaStore(
        store,
        catalogOf = { catalog },
        reader = reader,
        clock = { clock() },
    )

    fun kanaKnown(): KanaKnown = kanaStore.kanaKnown()
    fun setKanaKnown(known: KanaKnown) = kanaStore.setKanaKnown(known)
    fun kanaState(): KanaState = kanaStore.kanaState()
    fun sittingPace(now: Long): SittingPace = kanaStore.sittingPace(now)

    /** About how long [pace]'s reviews due take, in minutes, as Home's reviews card times them (#1547, #1852); null with none due. */
    fun reviewMinutes(pace: Pace, now: Long): Int? =
        pace.reviewsDue.takeIf { it > 0 }?.let { sittingPace(now).minutes(null, it, cardSteps(now)) }

    /**
     * The cards due now, by learning step ([CardsDue]): yesterday's new words are answered at each step,
     * so they take more answers than a review (#1114). With them, apart, the learning cards not due yet
     * that a sitting takes as well, as the words just read are (#1635): every one, as the sitting holds
     * them all, later today too (#1705), or with [aheadBy] only those due by then.
     */
    fun cardSteps(now: Long, aheadBy: Long = Long.MAX_VALUE): CardsDue {
        val settings = settings()
        val queue = queue(settings, clock(settings), now)
        fun learning(state: CardState, steps: String, after: Long, by: Long) = store.count(
            "SELECT COUNT(*) FROM card WHERE state = ? AND $steps AND suspended = 0 AND due_at > ? AND due_at <= ?",
            state.value,
            after,
            by,
        )
        val counted = learningCountedBy(now)
        val stepped = learning(CardState.LEARNING, "step >= 1", Long.MIN_VALUE, counted)
        val relearning = learning(CardState.RELEARNING, "1", Long.MIN_VALUE, counted)
        val taken = aheadBy
        val steppedAhead = learning(CardState.LEARNING, "step >= 1", counted, taken)
        // English → Japanese cards in their steps are a known word's, missed as reviews are (#1782); the new ones in the
        // queue are all English → Japanese, as words start in a chapter.
        val known = "direction = ${Direction.PRODUCTION.value}"
        val knownStepped = learning(CardState.LEARNING, "$known AND step >= 1", Long.MIN_VALUE, counted)
        val knownSteppedAhead = learning(CardState.LEARNING, "$known AND step >= 1", counted, taken)
        return CardsDue(
            fresh = queue.newCards + queue.learning - stepped - relearning,
            stepped = stepped,
            settled = queue.reviews + relearning,
            ahead = CardsDue(
                fresh = learning(CardState.LEARNING, "1", counted, taken) - steppedAhead,
                stepped = steppedAhead,
                settled = learning(CardState.RELEARNING, "1", counted, taken),
                knownFresh = learning(CardState.LEARNING, known, counted, taken) - knownSteppedAhead,
                knownStepped = knownSteppedAhead,
            ),
            knownFresh = queue.newCards + learning(CardState.LEARNING, known, Long.MIN_VALUE, counted) - knownStepped,
            knownStepped = knownStepped,
            knownNew = queue.newCards,
        )
    }
    fun kanaCounts(now: Long, state: KanaState = kanaState()): KanaCounts? = kanaStore.kanaCounts(now, kanaAsked(now, state))
    fun kanaSession(now: Long, more: Boolean = false, withSet: Boolean = true, set: List<String>? = null): KanaSession =
        kanaStore.kanaSession(now, more, withSet, set, kanaAsked(now))

    /**
     * [state] as practice asks it at [now]: on the day back after a break ([KanaState.dayBack], #2001), with what it lets
     * practice check, so Home, the Review tab and the sitting itself count the same kana. Before the day's first chapter,
     * those of the chapter Home's card leads with, as the reader shows them; after it, as many as the day's time left takes.
     */
    fun kanaAsked(now: Long, state: KanaState = kanaState()): KanaState {
        if (!state.dayBack(clock().dayOf(now))) return state
        val pace = pace(now)
        val chapter = onePath { homeBasis().current }?.let { e ->
            KanaDayBack.used(reader.paragraphs(e.story).flatten().flatMap { w -> w.ruby.map { it.ruby ?: it.base } })
        }
        // Once read, the sitting goes on to the word cards, unless the day's time has ended it: a set must leave room for
        // them, timed as Home's card times them (#2088).
        val sitting = sittingPace(now)
        val reviews = if (pace.readToday && !pace.sittingEnds && pace.reviewsDue > 0) sitting.seconds(null, pace.reviewsDue, cardSteps(now)) else 0.0
        val today = clock().dayOf(now)
        // Once decided, the day's new kana stay decided (#2134).
        val decided = store.getValue(SavedKeys.KANA_BACK_NEW)?.split(':')?.takeIf { it.size == 2 && it[0].toLongOrNull() == today }?.let { it[1] == "1" }
        return state.copy(back = KanaDayBack(chapter, pace.secondsLeft, sitting, reviews, decided))
    }
    fun kanaSetStarted(now: Long) = kanaStore.kanaSetStarted(now)
    fun kanaLessonSeen(lesson: KanaLesson) = kanaStore.kanaLessonSeen(lesson)
    /** Whether the phone has a Japanese voice to say a kana that has no recording; the view model says. */
    var hasJapaneseVoice: Boolean
        get() = kanaStore.hasJapaneseVoice
        set(value) { kanaStore.hasJapaneseVoice = value }
    fun saveKana(result: KanaResult, now: Long, millis: Long) {
        // The day back's first answer after its chapter decides its new kana, as Home's card named them (#2134).
        val today = clock().dayOf(now)
        kanaAsked(now).backNewDecision(today)?.let { store.setValues(mapOf(SavedKeys.KANA_BACK_NEW to "$today:${if (it) 1 else 0}")) }
        kanaStore.saveKana(result, now, millis)
    }
    fun verticalAllowed(kana: KanaState = kanaState()): Boolean = kanaStore.verticalAllowed(kana)
    fun verticalNew(): Boolean = kanaStore.verticalNew() && verticalOpen()
    fun markVerticalSeen() = kanaStore.markVerticalSeen()
    fun kanaClip(text: String): Recording? = kanaStore.kanaClip(text)
    fun kanaExamples(texts: Collection<String>): Map<String, KanaExample> = kanaStore.kanaExamples(texts)

    /** Whether a grammar page has shown what ～ means in its title (#832): the first one does, later ones fold it. */
    fun tildeNoteSeen(): Boolean = store.getValue(SavedKeys.TILDE_NOTE) != null

    /** Written when the page shows it, never when it's built, so a page made off screen doesn't use it up. */
    fun markTildeNoteSeen() = store.setValues(mapOf(SavedKeys.TILDE_NOTE to "1"))

    // ------------------------------------------------------------ backup and reset

    /** Saving, restoring and erasing your progress ([Backup], #664). The functions below hand through to it unchanged. */
    private val backup = Backup(appContext, store, wordGraph, paths)

    fun exportBackup(out: OutputStream, now: Long) = backup.exportBackup(out, now)
    fun lastBackup(): Long? = backup.lastBackup()
    fun <T> settled(block: () -> T): T = backup.settled(block)
    fun importBackup(input: InputStream) = backup.importBackup(input)
    fun resetAll() = backup.resetAll()

    // ------------------------------------------------------------ reminder

    fun reminder(): Reminder = Reminder(
        enabled = store.getValue(SavedKeys.REMINDER_ENABLED) == "1",
        minuteOfDay = store.getValue(SavedKeys.REMINDER_MINUTE)?.toIntOrNull()?.coerceIn(0, 24 * 60 - 1),
    )

    fun saveReminder(r: Reminder) {
        store.setValues(
            mapOf(
                SavedKeys.REMINDER_ENABLED to if (r.enabled) "1" else "0",
            ) + (r.minuteOfDay?.let { mapOf(SavedKeys.REMINDER_MINUTE to it.toString()) } ?: emptyMap()),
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
            studyDays = activeDays(clock).size,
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

    /**
     * Once after the update to progress version 19: every spelling met in the chapters already read
     * ([ProgressStore.backfillSpellings], #1141). Only a kanji page reads them, so it's left out of the cold start
     * (a quarter of a second for a 3-year learner): called once Home is showing, and by [kanjiDetail] first.
     */
    fun fillSpellingsMet() = store.backfillSpellings(reader::spellingsIn)

    private fun home(now: Long): Dashboard {
        // Readings held a week let go (#1415), and those of overdue cards come back (#2021), so Recent and the next
        // chapter show them as stories will.
        store.releaseHolds(now)
        holdLapsed(now)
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
        // Within a day the latest card leads, so the chapter read last shows its words first (#1398).
        val recentWords = ownWords.filter { it.introducedDay!! >= recentFrom }.sortedWith(compareByDescending<StartedWord> { it.introducedDay }.thenByDescending { it.cardId })
        // Words you've started, for their spelling: the dictionary before an update's has them (#535).
        val entries = dictionaries.serving { it.words(recentWords.map { w -> w.wordId }) }
        val asVerbs = wordsMetAsVerb()
        // One query for the week's words, as Home is on the cold start's path.
        val met = store.metWords(recentWords.map { it.wordId })
        val statuses = wordCards().statuses
        val unread = kanaState().unread
        val newWords = recentWords.mapNotNull { w ->
            entries[w.wordId]?.let { entry ->
                val title = headword(entry, asVerbs, met[w.wordId])
                // Its kanji with furigana as the reader gives a word of that mastery, romaji over kana not practised (#1290).
                val spelling = entry.asMet(met[w.wordId])
                val word = Headword.chip(title, spelling.display, spelling.furigana?.takeIf { spelling.showsKanji }?.map { Ruby(it.base, it.ruby) }, entry.id)
                val status = statuses[entry.id]
                val furigana = Furigana.shows(word, status?.mastery ?: 0, false, ReadingsMet(), status?.readingHeld ?: false)
                val pieces = romajiPieces(word, unread) ?: word.ruby.map { RubyPiece(it.base, it.ruby) }
                RecentItem.NewWord(entry, title, pieces, furigana) to w.introducedDay!!
            }
        }
        val newGrammar = seenTopics.filter { it.second >= recentFrom }.map { (row, day) -> RecentItem.NewGrammar(row.topic, row.pageId) to day }
        val recent = Recent.pick<RecentItem>(newWords, newGrammar, Int.MAX_VALUE).first
        // Before any word, the kana practised are the progress to show (#1447).
        val earlyKana = if ((words.lastOrNull()?.seen ?: 0) == 0) kanaState() else null
        val away = Suggest.daysAway(active, today)
        val next = nextUp(now, away)
        // Once Home's card is worked out, as it keeps the day's stop ([keepStop]): the card's lines and the warm-ups' stop
        // read this one, which is on the cold start's path.
        val pace = pace(now)
        val settings = settings()
        val path = storyPath()
        val start = startOf(path)
        return Dashboard(
            today = today,
            next = next,
            pace = pace,
            activeDays = active,
            streak = Streak.current(active, today),
            words = words,
            waiting = waiting,
            afterWarmUps = afterWarmUps(path),
            recent = recent,
            kanaSoFar = earlyKana?.met?.size ?: 0,
            recentKana = earlyKana?.let { k -> k.metSince(Recent.from(k.met.mapNotNull { k.progress[it]?.introducedDay }, today, RECENT_DAYS)) }.orEmpty(),
            readAgain = if (next is NextUp.AllRead) readAgain(now) else null,
            kana = kanaCounts(now),
            sittingPace = sittingPace(now),
            cardsDue = cardSteps(now),
            daysAway = away,
            start = start,
            startAfter = path.filter { it.atLevel }.singleOrNull()?.series?.title,
            pathAtLevel = path.isNotEmpty() && start.story >= path.size,
            pathWaits = pathWaits(path, next),
            foundationDone = foundationNote(path),
            unreadKana = if (recent.isNotEmpty() || next is NextUp.Read && next.kind == ReadKind.LESSON) kanaState().unread else emptySet(),
            warmUpsDone = warmUpsDone(next, path, today, pace),
            warmUpRow = warmUpRow(next, now),
            returning = if (away >= Suggest.AWAY_DAYS) returning(path, words.lastOrNull()?.seen ?: 0) else null,
        )
    }

    /** What Home's card is worked out from, its chapter ([HomeBasis.current]) before the pace: [homePicks], and [firstReadWords]. */
    private data class HomeBasis(
        val path: List<SeriesEntry>,
        val chapters: List<ChapterEntry>,
        val place: ReaderPlace?,
        val current: ChapterEntry?,
        val left: ChapterEntry?,
        val resumed: ChapterEntry?,
        val lastSeries: String?,
        val unread: Set<String>,
        val liked: Set<String>,
        val order: List<Int>,
        val onPath: ChapterEntry?,
    )

    private fun homeBasis(): HomeBasis {
        val path = storyPath()
        val chapters = path.flatMap { it.chapters }
        val place = readerPlace()
        val bySeries = path.associateBy { it.series.id }
        // A story waiting on the scene it carries on from is never suggested ([SeriesEntry.waitsOnScene]).
        fun ready(c: ChapterEntry) = c.ready && bySeries[c.series.id]?.waitsOnScene != true
        val left = resumed(chapters, place)
        fun library(c: ChapterEntry) = c.series.kind == StoryKind.LIBRARY
        // A library chapter opened and left, its story not started, is a look: the story you were reading leads (#952).
        val resumed = left?.takeIf { Suggest.carriesOn(it, ::library) { c -> bySeries.getValue(c.series.id).readCount > 0 } }
        val lastSeries = chapters.filter { it.read }.maxByOrNull { it.story.readAt ?: 0 }?.series?.id
        // Kana you haven't practised count as something new, as they do for where the path starts.
        val unread = kanaState().unread
        val liked = likedGenres()
        val order = suggestOrder(path, liked, place)
        // The story on your path waiting on new words alone takes its turn with the chapter that teaches the most of them (#1428).
        val onPath = pathWaitsOnWords(path, path.filter { isBranch(it.series) }.mapTo(HashSet()) { it.series.id }, reading(path, place))?.chapter
        // The chapter you left part way, else the next kana warm-up while there is one, else as Suggest.current picks.
        val current = Suggest.current(
            path.map { it.chapters },
            start = startOf(path),
            open = ::ready,
            read = { it.read },
            last = path.indexOfFirst { it.series.id == lastSeries }.takeIf { it >= 0 },
            // A chapter added behind you comes next once, so it isn't missed (#374).
            resumed = resumed ?: chapters.firstOrNull { it.warmUp && !it.read } ?: chapters.firstOrNull { it.added },
            new = { !it.nothingToLearn || unread.isNotEmpty() && hasKana(it.chapter.story.id, unread) },
            branch = { isBranch(path[it].series) },
            waits = { waitsOnGrammar(it) || it === onPath },
            via = { lessonFor(it, chapters) ?: wordsTeacher(it, path, ::ready) },
            // Past the foundation and core, the library's best for you (#707).
            order = order,
            passed = { it.passed },
        ) // Else a chapter at your level, read for the story: any open one is its story's first unread (#800).
            ?: chapters.firstOrNull { ready(it) && !it.read }
        return HomeBasis(path, chapters, place, current, left, resumed, lastSeries, unread, liked, order, onPath)
    }

    /** What a learner back after a break had done, and the chapter they read last (#1248, #1249). */
    private fun returning(path: List<SeriesEntry>, words: Int): Returning {
        val read = path.flatMap { it.chapters }.filter { it.read && !it.warmUp }
        return Returning(read.size, words, read.maxByOrNull { it.story.readAt!! })
    }

    /** [Dashboard.warmUpRow] for Home's pick [next]. */
    private fun warmUpRow(next: NextUp<ChapterEntry>, now: Long): Int =
        (next as? NextUp.Read)?.chapter?.item?.takeIf { it.warmUp && next.kind != ReadKind.CONTINUE }?.let { warmUpKana(it.story, now) }?.first?.size ?: 0

    /** Home's pick and whether it's the warm-ups' stop, for the tabs that say what Home says (#1777, #1779). */
    private data class HomeWarmUps(val next: NextUp<ChapterEntry>, val done: WarmUpsDone?)

    /** [HomeWarmUps], while a warm-up is left to read or one was read today; null past that, or with no warm-ups. */
    private fun homeWarmUps(now: Long, path: List<SeriesEntry>): HomeWarmUps? {
        val clock = clock()
        val today = clock.dayOf(now)
        val current = path.any { s -> s.series.prologue && s.chapters.any { !it.read || it.story.readAt?.let(clock::dayOf) == today } }
        if (!current) return null
        return onePath {
            val next = nextUp(now, Suggest.daysAway(activeDays(clock), today))
            HomeWarmUps(next, warmUpsDone(next, path, today, pace(now)))
        }
    }

    /** The warm-ups' stop when Home's card shows it, so the Read tab does too (#1777). Not while kana due lead the card. */
    fun warmUpStop(now: Long): KanaDayStop? = onePath {
        val done = homeWarmUps(now, storyPath())?.done ?: return@onePath null
        val kana = kanaCounts(now)
        KanaDayStop(done, kana).takeIf { (kana?.due ?: 0) == 0 }
    }

    /** Whether today's warm-ups are done, [next] offering another ([Suggest.warmUpsDone], #1147). */
    private fun warmUpsDone(next: NextUp<ChapterEntry>, path: List<SeriesEntry>, today: Long, pace: Pace): WarmUpsDone? {
        val clock = clock()
        val readToday = path.sumOf { s -> s.chapters.count { it.warmUp && it.story.readAt?.let(clock::dayOf) == today } }
        val kana = kanaState()
        val newKana = kana.newOn(today)
        val warmUp = Suggest.warmUpsDone(next, { it.warmUp }, readToday, pastAllowance = kana.warmUpsStop(today), pile = pace.backlog)
            ?: return null
        // One more warm-up is an offer of its row's new kana, with "Learn 5 more"'s stop (#1198), cautioning only past the allowance.
        return WarmUpsDone(warmUp, newKana, kana.stopOffer(today, kanaStore.warmUpRow(warmUp.story)?.first?.size ?: 0))
    }

    /** The path story waiting on words while Home's card [next] offers another story to read ([pathWaitsOnWords], #946). */
    private fun pathWaits(path: List<SeriesEntry>, next: NextUp<ChapterEntry>): WordsWait? {
        val offered = when (next) {
            is NextUp.Read -> next.chapter.item
            is NextUp.Review -> next.offers?.item
            is NextUp.Done -> next.orRead.item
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

    /**
     * The learner's day in a problem report (#2098): which study day today is, by the one definition below, counting
     * today whether or not anything's been studied yet, and its date.
     */
    fun feedbackDay(now: Long): String {
        val clock = clock()
        val today = clock.dayOf(now)
        val day = activeDays(clock).count { it < today } + 1
        return "Study day $day (${java.time.LocalDate.ofEpochDay(today)})"
    }

    /**
     * The one definition of a study day, for the streak, the Review tab and Stats (#1250): a word card answered,
     * a chapter finished or kana practised.
     */
    private fun activeDays(clock: StudyClock): Set<Long> =
        (store.studyDays() + store.storyReadTimes().map(clock::dayOf) + store.kanaDays()).toSet()

    /**
     * The chapter Read leads with as "Next on your path": the finish page's Next ([nextAfter]), so the two never
     * disagree. That's the chapter Home's card offers, but at the day's stop it's the chapter you're on, not the
     * easy read Home's "or" line offers, which isn't on your path (#1662).
     */
    fun suggestedChapter(now: Long): ChapterEntry? = nextAfter(now)

    private fun pickedChapter(next: NextUp<ChapterEntry>): ChapterEntry? = when (next) {
        is NextUp.Read -> next.chapter.item
        is NextUp.Review -> next.offers?.item
        // At the day's stop, the easy read Home's "or" line offers (#1528).
        is NextUp.Done -> next.orRead.item
        is NextUp.Waiting, NextUp.AllRead -> null
    }

    /**
     * Where a chapter's end page goes on to: the chapter Home's card offers, so the end page's Next
     * and Home always name the same one (#828). Home takes its story's next chapter first, passes over stories with
     * nothing new, and stops at a grammar lock for the lesson's chapter, so the end page does too.
     *
     * At the day's stop Home leads with reviews or Good for today instead, but the end page's Next stays the chapter
     * you're on, the path's next (#282, #994); the chapter Home still offers, if another, is [EndNext.nothingNew].
     */
    fun nextAfter(now: Long): ChapterEntry? = endNext(now).chapter

    /**
     * The chapter today's reviews wait for, as Home's card leads with it ([Suggest.readsBeforeReviews], #1944): the Review
     * tab leads with it and its badge stays quiet. Null once a chapter is read today, with nothing due, or past the day's
     * time, so Home's pick is only worked out when it can matter.
     */
    fun readsBeforeReviews(now: Long, pace: Pace = pace(now)): ChapterEntry? {
        if (!waitsOnReading(pace)) return null
        return onePath { readsBeforeReviews(nextUp(now, daysAway = 0), pace) }
    }

    /**
     * The same, from Home's card [next] already worked out ([dashboard]), so Home's Review badge doesn't build the path
     * and Home's pick a second time (#1973). A day back after a break picks the same chapter, only welcomed back.
     */
    fun readsBeforeReviews(next: NextUp<ChapterEntry>, pace: Pace): ChapterEntry? =
        if (waitsOnReading(pace)) Suggest.readsBeforeReviews(next, pace)?.item else null

    private fun waitsOnReading(pace: Pace) = pace.readFirst && !pace.sittingEnds && pace.sittingCards > 0

    /** The end page's Next ([nextAfter]) and, at the day's stop, Home's pick with nothing new. */
    fun endNext(now: Long): EndNext = onePath {
        val (up, current, nothingNew) = homePicks(now, daysAway = 0)
        val home = pickedChapter(up)
        // The easy read Home's Good for today offers: past the day's time only a short one (#1882), so the finish page's
        // quiet link names what Home does, not a long read Home left out.
        val homeEasy = if (up is NextUp.Done) (up.easyRead ?: up.shortRead)?.item else home
        val pace = pace(now)
        // At the day's stop, for new words or for today's reviews (#1611), Next stays the chapter it's checked before,
        // as Home works it out ([Suggest.stopBefore], #1928).
        val at = Suggest.stopBefore(pace, pace.reviewsDue, current, nothingNew)
        if (at != null && at.stop.stopped) {
            EndNext(
                at.chapter.item,
                overLimit = at.stop.passes,
                nothingNew = homeEasy?.takeIf { it.story.id != at.chapter.item.story.id },
                easyRead = Suggest.easyRead(at.chapter, nothingNew)?.item,
                stop = at.stop,
            )
        } else {
            EndNext(home, overLimit = false, nothingNew = null, warmUpsDone = warmUpsDone(up, storyPath(), clock().dayOf(now), pace), stop = at?.stop)
        }
    }

    /**
     * Where a chapter's end page goes ([endNext]): [chapter], past today's limit when [overLimit], with [nothingNew]
     * as another way on at the day's stop.
     * [warmUpsDone] when it's a warm-up and today's are done, as Home's card says (#1147). [easyRead] at the day's
     * stop, the one Home offers ([Suggest.easyRead]); it may be [chapter] itself. [stop] is the day's stop before the
     * chapter you're on, as the finish page and Home work it out, for the Read tab's nudge (#1741); null with none.
     */
    data class EndNext(
        val chapter: ChapterEntry?,
        val overLimit: Boolean,
        val nothingNew: ChapterEntry?,
        val warmUpsDone: WarmUpsDone? = null,
        val easyRead: ChapterEntry? = null,
        val stop: DayStop? = null,
    )

    /** The quiet line over a finish page's Next when it's the story that carries on from [chapter]'s ([StoryCatalog.continuesLine]). */
    fun continuesLine(chapter: ChapterEntry, next: ChapterEntry): String? = catalog.continuesLine(chapter.series, chapter.chapter, next.series)

    /** The library's genres, in the order Read shows them (#684). */
    fun genres(): List<Genre> = catalog.genres

    /** The genres you said you like ([Library.parseLiked]): they come first, and nothing is hidden. Empty when skipped or not asked yet. */
    fun likedGenres(): Set<String> = Library.parseLiked(store.getValue(SavedKeys.GENRES_LIKED))

    /** Whether you've been asked what you like to read, and answered or skipped. */
    fun genresAsked(): Boolean = store.getValue(SavedKeys.GENRES_LIKED) != null

    fun setLikedGenres(ids: Collection<String>) = store.setValues(mapOf(SavedKeys.GENRES_LIKED to Library.formatLiked(ids)))

    /**
     * Decides once, at launch, whether Read tells you side stories and branches became the library: only
     * someone who'd read a chapter before this app. A [fresh] install has nothing to be told.
     */
    fun decideLibraryNote(fresh: Boolean) {
        if (store.getValue(SavedKeys.LIBRARY_NOTE) != null) return
        val show = !fresh && store.storyReadTimes().isNotEmpty()
        store.setValues(mapOf(SavedKeys.LIBRARY_NOTE to if (show) NOTE_SHOW else NOTE_SEEN))
    }

    /** Whether Read's one note about the library is still to show ([decideLibraryNote]). */
    fun libraryNote(): Boolean = store.getValue(SavedKeys.LIBRARY_NOTE) == NOTE_SHOW

    /** Whether the end page has already said what the Library is (#1358). */
    fun libraryIntroSeen(): Boolean = store.getValue(SavedKeys.LIBRARY_INTRO) != null

    /** Written when the line shows, so one built off screen isn't used up. */
    fun markLibraryIntroSeen() = store.setValues(mapOf(SavedKeys.LIBRARY_INTRO to "1"))

    fun libraryNoteSeen() = store.setValues(mapOf(SavedKeys.LIBRARY_NOTE to NOTE_SEEN))

    /** What Home suggests: see [Suggest.next]. */
    private fun nextUp(now: Long, daysAway: Int): NextUp<ChapterEntry> = homePicks(now, daysAway).first

    /** How many times Home's pick has been worked out ([homePicks]), for a test that a screen works it out once (#1973). */
    internal var homePicksMade = 0
        private set

    /**
     * Home's card ([nextUp]), the chapter it would lead with within today's limit ([Suggest.current]) and the
     * best other chapter with nothing new.
     */
    private fun homePicks(now: Long, daysAway: Int): Triple<NextUp<ChapterEntry>, Candidate<ChapterEntry>?, Candidate<ChapterEntry>?> {
        homePicksMade++
        val (path, chapters, place, current, left, resumed, lastSeries, unread, liked, order, onPath) = homeBasis()
        val bySeries = path.associateBy { it.series.id }
        // A story waiting on the scene it carries on from is never suggested ([SeriesEntry.waitsOnScene]).
        fun ready(c: ChapterEntry) = c.ready && bySeries[c.series.id]?.waitsOnScene != true
        fun library(c: ChapterEntry) = c.series.kind == StoryKind.LIBRARY
        // Any story's next chapter with nothing new for you, worked out from what you know (#705), best first (#707).
        val pace = pace(now)
        val nothingNew = quickRead(nothingNew(path, liked, place).filter { it.story.id != current?.story?.id }, pace)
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
                new = { !it.nothingToLearn || unread.isNotEmpty() && hasKana(it.chapter.story.id, unread) },
                branch = { isBranch(path[it].series) },
                waits = { waitsOnGrammar(it) || it === onPath },
                via = { (lessonFor(it, chapters) ?: wordsTeacher(it, path) { c -> ready(c) && !library(c) })?.takeIf { c -> !library(c) } },
                order = order.filter { !path[it].library },
                passed = { it.passed },
            )
        }
        val currentCandidate = current?.let { candidate(it, place, path) }
        val easyCandidate = nothingNew?.let { candidate(it, place, path) }
        keepStop(now, Suggest.stopBefore(pace, pace.reviewsDue, currentCandidate, easyCandidate))
        val up = Suggest.next(
            pace,
            due = pace.reviewsDue,
            current = currentCandidate,
            nothingNew = easyCandidate,
            anyRead = chapters.any { it.read },
            daysAway = daysAway,
            overdue = overdue(now),
            // With nothing to offer, the story that waits, in the order Home tries them, so Home says why (#800): one of
            // the foundation or core, or one you've started; a library story you haven't is left to "Opens as you learn".
            // keptOpen, not SeriesEntry.started, agrees here: a story kept open only by its words (#706) fits in order,
            // gated topics included, so its first unread chapter is ready and never waits (pinned by StartedStoryTest).
            waiting = if (current != null) null else order.firstNotNullOfOrNull { i ->
                path[i].takeIf { s -> s.series.kind == StoryKind.FOUNDATION || s.series.kind == StoryKind.CORE || s.chapters.any { it.read || it.keptOpen } }
                    ?.first?.takeIf { c -> !c.ready && !c.warmUp }
            },
            alongside = alongside?.let { candidate(it, place, path) },
        )
        return Triple(up, currentCandidate, easyCandidate)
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

    /**
     * The one easy read Home's "Time left?" and the finish page name, of [ranked] ([nothingNew]'s order): the first
     * that fits what's left of the day at your reading pace, else the shortest ([Library.quickRead], #1828).
     */
    fun quickRead(ranked: List<ChapterEntry>, pace: Pace): ChapterEntry? {
        val perChar = readingPace().secondsPerChar
        return Library.quickRead(ranked, Library.quickReadBudget(pace), { c -> readSeconds(c, perChar) }, ::running)
    }

    /**
     * Whether an easy read [c] is short: it fits [Library.QUICK_READ_SECONDS] at your reading pace. The one rule behind
     * Home's and the finish page's past-the-day's-time offer ([Candidate.short]) and the Read tab's order there (#1929).
     */
    fun isShortRead(c: ChapterEntry): Boolean = readSeconds(c) <= Library.QUICK_READ_SECONDS

    /** The ids of the chapters of [easy] that are short ([isShortRead]), for the Read tab. */
    fun shortReadIds(easy: List<ChapterEntry>): Set<String> = easy.filter(::isShortRead).mapTo(HashSet()) { it.chapter.story.id }

    private fun running(c: ChapterEntry) = needs[c.chapter.story.id]?.running ?: 0

    /** About how long reading [c] takes, at your reading pace ([perChar] seconds a character), else at Home's rate a word. */
    private fun readSeconds(c: ChapterEntry, perChar: Double? = readingPace().secondsPerChar): Double =
        perChar?.let { chapterChars(c.chapter.story.id) * it } ?: (running(c) * SittingPace.READ_SECONDS_PER_WORD)

    /** Each chapter's characters, read from its text once ([chapterLength]): Home asks of several at each build. */
    private val charsOf = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun chapterChars(pathId: String): Int = charsOf.getOrPut(pathId) { chapterLength(pathId, chars = true).chars }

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

    /**
     * Whether a review has waited more than a day: due before yesterday, so it slipped past a whole study day. Only then
     * is it catching up (#1715): yesterday's, kept for today at the day's end ("34 cards keep for tomorrow"), aren't.
     */
    fun overdue(now: Long): Boolean {
        val clock = clock()
        return store.count(
            // The level fill's first reviews wait on the budget, so they're never overdue.
            "SELECT EXISTS (SELECT 1 FROM card WHERE state = ? AND due_at < ? AND ${reviewsOf(fill = false)})",
            CardState.REVIEW.value,
            clock.startOf(clock.dayOf(now) - 1),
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

    private fun candidate(entry: ChapterEntry, place: ReaderPlace?, path: List<SeriesEntry>) = Candidate(
        entry,
        // The words reading it starts as cards, as the finish page's Next and the over-limit sheet count them, so the
        // day's stop ([Pace.today]) is worked out from one count everywhere. A word with no dictionary entry would differ,
        // and the story check allows none in a chapter.
        newWords = entry.gap.newWords,
        teachesGrammar = entry.newTopic != null,
        // A place saved under another text size or font has pages that no longer line up (#955): only the chapter is known.
        resumePage = place?.takeIf { it.storyId == entry.story.id }?.let { if (pagesStillFit()) it.page else -1 } ?: 0,
        pages = place?.takeIf { it.storyId == entry.story.id && pagesStillFit() }?.pages ?: 0,
        opened = place?.storyId == entry.story.id,
        added = entry.isNew,
        storyRead = path.any { it.series.id == entry.series.id && it.readCount > 0 },
        // Past the day's time only a short easy read is offered (#1882); worked out for easy reads alone, as it reads the text.
        short = entry.gap.newWords > 0 || entry.newTopic != null || isShortRead(entry),
    )

    /** The chapter you left part way, as Home suggests finishing it: see [Suggest.unfinished]. */
    private fun unfinished(): Candidate<ChapterEntry>? {
        val place = readerPlace()
        // A warm-up adds no words to review, so the Review tab doesn't wait on one.
        val path = storyPath()
        return Suggest.unfinished(resumed(path.flatMap { it.chapters }, place)?.takeIf { !it.warmUp }?.let { candidate(it, place, path) })
    }

    /** The first warm-up not read yet, once one has been: Review's button names it rather than "your first story" (#1229). */
    private fun nextWarmUp(path: List<SeriesEntry>): ChapterEntry? {
        val warmUps = path.firstOrNull { it.series.prologue }?.chapters ?: return null
        return warmUps.firstOrNull { !it.read }?.takeIf { warmUps.any { it.read } }
    }

    private fun afterWarmUps(path: List<SeriesEntry>): AfterWarmUps? {
        val warmUps = path.firstOrNull { it.series.prologue } ?: return null
        val chapter = path.firstOrNull { !it.series.prologue }?.chapters?.firstOrNull() ?: return null
        return AfterWarmUps(chapter, warmUps.chapters.all { it.read })
    }

    fun readerPlace(): ReaderPlace? = reader.readerPlace()
    fun saveReaderPlace(place: ReaderPlace) = reader.saveReaderPlace(place)
    fun readerLayout(): String = reader.readerLayout()
    private fun pagesStillFit(): Boolean = reader.pagesStillFit()
    fun clearReaderPlace() = reader.clearReaderPlace()

    // ------------------------------------------------------------ summary

    /** What a review session would show now: the one count behind the Review badge, the Read tab and Home. */
    internal data class Queue(val newCards: Int, val learning: Int, val reviews: Int, val reviewsDue: Int) {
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
        // Study more moves today's reviews' due days ([StudyAhead.extraOn]), not later days' nor new cards'.
        for (c in store.upcoming(clock.startOf(today + days + ahead.extraOn(today)), clock.startOf(today + days))) {
            if (c.review) {
                val day = if (limits.isDue(c.dueAt, c.lastReviewAt)) 0 else (clock.dayOf(c.dueAt) - today).toInt().coerceIn(1, days - 1)
                (if (c.fill) fill else reviews)[day]++
            } else {
                val day = if (limits.isNewDue(c.dueAt, c.unlockedAt)) 0 else (clock.dayOf(c.dueAt) - today).toInt().coerceIn(1, days - 1)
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

    /**
     * The cards a review sitting started now takes ([sittingCards]): the due count and the learning cards it takes ahead,
     * counted from [cardSteps] as [pace] counts them ([Pace.sittingCards]), so every screen gives one number (#1696, #1762).
     */
    fun sittingCardsNow(now: Long): Int = cardSteps(now).let { sittingCards(it.words, it.ahead?.words ?: 0) }

    /**
     * The learning cards not due yet that a sitting started now takes as well, mostly the words just read: [cardSteps]'s
     * [CardsDue.ahead], counted alone. The sitting holds every learning card ([session]), so these are all of them,
     * [StudySession.ComingDue.soon] in the next few minutes ([StudySession.LEARN_AHEAD_MILLIS]) and
     * [StudySession.ComingDue.later] after, as its header counts them (#1705).
     */
    fun comingDue(now: Long): StudySession.ComingDue {
        fun count(after: Long, by: Long) = store.count(
            "SELECT COUNT(*) FROM card WHERE state IN (?, ?) AND suspended = 0 AND due_at > ? AND due_at <= ?",
            CardState.LEARNING.value,
            CardState.RELEARNING.value,
            after,
            by,
        )
        val soon = now + StudySession.LEARN_AHEAD_MILLIS
        return StudySession.ComingDue(count(learningCountedBy(now), soon), count(soon, Long.MAX_VALUE))
    }

    fun summary(now: Long): Summary {
        val settings = settings()
        val clock = clock(settings)
        val today = clock.dayOf(now)
        val queue = queue(settings, clock, now)
        val kana = kanaState()
        val active = activeDays(clock)
        val started = store.count("SELECT COUNT(*) FROM card WHERE state != ?", CardState.NEW.value) > 0
        // Only asked before the first word, so the path isn't worked out for them after that.
        val path = if (started) emptyList() else storyPath()
        val nextWarmUp = nextWarmUp(path)
        // Home's own pick, so the tab and Home's card point the same way (#1779) and agree on when that's enough for a
        // day, past the last warm-up too, while the stop holds for the chapter after them (#1597).
        val home = homeWarmUps(now, path)
        return Summary(
            newCards = queue.newCards,
            learning = queue.learning,
            reviews = queue.reviews,
            learningAhead = comingDue(now),
            streak = Streak.current(active, today),
            activeToday = today in active,
            daysAhead = ahead().extraOn(today),
            reviewedToday = store.count("SELECT COUNT(*) FROM review_log WHERE day = ? AND kind = 0", today),
            correctToday = store.count("SELECT COUNT(*) FROM review_log WHERE day = ? AND correct = 1 AND kind = 0", today),
            today = today,
            answersPerDay = store.answersPerDay(today - 370),
            readDays = store.storyReadTimes().map(clock::dayOf).toSet(),
            kanaDays = store.kanaDays().toSet(),
            comingUp = forecast(settings, clock, now, 8).drop(1),
            started = started,
            kana = kanaCounts(now, kana),
            kanaLearned = if (kana.done) kana.toLearn.size else 0,
            kanaClearToday = kana.done && store.getValue(SavedKeys.KANA_CLEAR_DAY)?.toLongOrNull() == today,
            unfinished = unfinished(),
            afterWarmUps = afterWarmUps(path),
            nextWarmUp = nextWarmUp,
            warmUpsDone = home?.done,
            homeNext = home?.next,
            warmUpRow = home?.next?.let { warmUpRow(it, now) } ?: 0,
            // Asked only with nothing left today, the one time the tab offers it (#1851).
            studyAhead = if (queue.total == 0) studyAheadQueue(now, settings, clock).let { StudyAheadOffer(it.total, it.newCards > 0 && hasMetProduction()) } else null,
        )
    }

    /** The arguments for [REVIEW_DUE], in order. */
    private fun reviewDueArgs(limits: DailyLimits) =
        listOf(limits.endOfToday, limits.reviewDueBefore, limits.answeredSince)

    /** [NEW_DUE]'s arguments, as [DailyLimits.isNewDue] reads them: unlocked before, in whole seconds, rounded up. */
    private fun newDueArgs(limits: DailyLimits) = limits.unlockedBefore.let { at ->
        listOf(limits.endOfToday, limits.newDueBefore, at / 1000 + if (at % 1000 != 0L) 1 else 0)
    }

    companion object {
        /** How many study days a card front keeps its "What does it mean?" line (W4). */
        const val FIRST_STUDY_DAYS = 3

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
         * state, direction and [newDueArgs].
         */
        private fun newProduction(filled: Boolean) =
            "state = ? AND direction = ? AND $NEW_DUE AND suspended = 0 AND NOT ${ProgressStore.FILL_KNOWN} AND ${if (filled) "" else "NOT "}$FILLED"


        /** Set once you've tapped a word in a story yourself ([showsTapIntro]); see [SavedKeys.WORD_TAPPED]. */
        internal const val WORD_TAPPED = SavedKeys.WORD_TAPPED
        /** Values of [SavedKeys.LIBRARY_NOTE]: still to show, or shown. */
        private const val NOTE_SHOW = "show"
        private const val NOTE_SEEN = "seen"
        private const val FOUNDATION_HOME = "home"

        /** [LevelFill.fillKey], where tests ask for it. */
        internal fun fillKey(level: Int, dictionary: String) = LevelFill.fillKey(level, dictionary)

        /** [DailyLimits.isNewDue] in SQL: a card's sort key is when it was unlocked, in seconds ([newDueArgs]). */
        private const val NEW_DUE = "(due_at < ? OR (due_at < ? AND sort_key < ?))"

        /** DailyLimits.isDue in SQL. */
        private const val REVIEW_DUE =
            "(due_at < ? OR (due_at < ? AND (last_review_at IS NULL OR last_review_at < ?)))"

        private const val FORECAST_DAYS = 30
        private const val HISTORY_DAYS = 30

        /** Words started within this many days are new on Home. */
        private const val RECENT_DAYS = 7

        /** Words you haven't started to list on a kanji's page. */
        private const val MORE_WORDS = 12

        @Volatile private var instance: Repository? = null

        fun get(context: Context): Repository =
            instance ?: synchronized(this) {
                instance ?: Repository(context.applicationContext).also { instance = it }
            }
    }
}
