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
import ca.danielpower.jstudy.core.PreviewKana
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.Kanjis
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
import ca.danielpower.jstudy.core.Genre
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.ProgressStamp
import ca.danielpower.jstudy.core.Recent
import ca.danielpower.jstudy.core.Streak
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordHistory
import ca.danielpower.jstudy.core.WordsWait
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.romajiLine
import ca.danielpower.jstudy.core.kanaLine
import ca.danielpower.jstudy.core.sentenceRanges
import kotlin.random.Random
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.StoryText
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.sceneWaits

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
                reviewNudge = int(SavedKeys.REVIEW_NUDGE, d.reviewNudge),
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
                    SavedKeys.REVIEW_NUDGE to s.reviewNudge.toString(),
                    SavedKeys.REVIEW_CAP to s.reviewCap.toString(),
                    SavedKeys.ROLLOVER_HOUR to s.rolloverHour.toString(),
                ),
            )
            settingsSaves++
        }
    }

    private fun ahead(): StudyAhead = StudyAhead(
        daysAhead = store.getValue(SavedKeys.DAYS_AHEAD)?.toIntOrNull() ?: 0,
        day = store.getValue(SavedKeys.AHEAD_DAY)?.toLongOrNull() ?: 0,
        extraDaysToday = store.getValue(SavedKeys.AHEAD_EXTRA)?.toIntOrNull() ?: 0,
    )

    private fun saveAhead(a: StudyAhead) {
        store.setValues(
            mapOf(
                SavedKeys.DAYS_AHEAD to a.daysAhead.toString(),
                SavedKeys.AHEAD_DAY to a.day.toString(),
                SavedKeys.AHEAD_EXTRA to a.extraDaysToday.toString(),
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
        val entry = dictionary.word(wordId) ?: return null
        // Headed as first met in a story, as its card is (#1076): ご飯, with 御飯 under "Also written", and わかる,
        // with 分かる there. The dictionary's reading isn't another spelling: あちら is a politer word than あっち.
        val met = store.metWord(wordId)
        val word = entry.shownAsMet(met)
        val names = dictionary.partOfSpeechNames()
        return WordDetail(
            word = word,
            forms = dictionary.forms(wordId).filter { it != entry.kana || it == word.kana },
            partsOfSpeech = word.senses.map { sense -> sense.partsOfSpeech.joinToString(", ") { PartOfSpeech.plain(it, names[it]) } },
            cards = store.cards("word_id = ?", arrayOf(wordId.toString()), "direction"),
            mastery = store.progress(wordId).mastery,
            suspended = store.isSuspended(wordId),
            history = store.logs(wordId),
            // A word met in kana keeps its kanji's links.
            kanji = kanjiIn(entry.asMet(met)),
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
        // Your words headed as you met them (#1076), where that spelling has this kanji: ご飯 on 飯's page, but 空く
        // met for 開く stays 開く on 開's.
        val metHere = store.metWords(mine.map { it.first }).filterValues { literal in it.spelling }
        val entries = dictionary.asMet(dictionary.entries(mine.map { it.first }), metHere).associateBy { it.id }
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
            size = store.getValue(SavedKeys.STORY_TEXT_SIZE)?.toIntOrNull()?.takeIf { it in ReaderStyle.SIZES } ?: default.size,
            font = ReaderFont.entries.firstOrNull { it.name == store.getValue(SavedKeys.STORY_FONT) } ?: default.font,
            vertical = store.getValue(SavedKeys.STORY_VERTICAL) == "1" && verticalAllowed(),
        )
    }

    fun setReaderStyle(style: ReaderStyle) {
        store.setValues(
            mapOf(
                SavedKeys.STORY_TEXT_SIZE to style.size.toString(),
                SavedKeys.STORY_FONT to style.font.name,
                SavedKeys.STORY_VERTICAL to if (style.vertical) "1" else "0",
            ),
        )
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

    /** The stories' cast with their voices, in the order the stories meet them, so each keeps theirs as stories are added. */
    fun castVoices(): List<Pair<String, CastVoice>> = catalog.cast.mapNotNull { m -> m.voice?.let { m.name to it } }

    /** Saved chapter or grammar page [id], with its text from the bundled stories. */
    fun story(id: Long): SavedStory? = store.row(id)?.let(::withText)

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
        val saved = store.getValue(SavedKeys.KANA_NOTES)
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
        store.writing { if (store.getValue(SavedKeys.KANA_NOTES) == save.from) store.setValues(mapOf(SavedKeys.KANA_NOTES to save.to)) }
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
    fun follows(path: List<SeriesEntry>): Map<String, String> = paths.follows(path)
    fun sceneWaitNotes(path: List<SeriesEntry>): Map<String, String> = paths.sceneWaitNotes(path)
    fun isBranch(series: PathSeries) = paths.isBranch(series)
    fun branchesOpenedBy(chapter: ChapterEntry): List<SeriesEntry> = paths.branchesOpenedBy(chapter)
    fun mentionBranch(open: List<SeriesEntry>, card: String, today: Long): SeriesEntry? = paths.mentionBranch(open, card, today)
    fun libraryOpened(path: List<SeriesEntry>, now: Long): Map<String, Long> = paths.libraryOpened(path, now)
    fun atLibraryDoor(series: PathSeries) = paths.atLibraryDoor(series)
    fun libraryLevels(): Set<Int> = paths.libraryLevels()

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

    /** Whether [story] is a kana warm-up. */
    /**
     * The readings finishing chapter [story] meets: each word's kanji as written there, so its furigana
     * can fade with the word (#200). None for a grammar page or a warm-up, whose words aren't learned there.
     */
    private fun readingsIn(story: StoryRef): Set<MetReading> =
        if (catalog.chapter(story.pathId) == null || isWarmUp(story)) emptySet() else ReadingsMet.meetIn(paragraphs(story).flatten())

    /**
     * Whether chapter [story] is the first kana warm-up and you've never tapped a word: its
     * first word's pane then opens on its own, to show what a tap does (#843).
     */
    fun showsTapIntro(story: StoryRef): Boolean {
        val (series, chapter) = catalog.chapter(story.pathId) ?: return false
        return series.prologue && chapter.number == 1 && store.getValue(SavedKeys.WORD_TAPPED) == null
    }

    /** You've tapped a word in a story yourself, so no pane opens on its own again. */
    fun wordTapped() {
        if (store.getValue(SavedKeys.WORD_TAPPED) == null) store.setValues(mapOf(SavedKeys.WORD_TAPPED to "1"))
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
    fun readLevel(): Int = store.getValue(SavedKeys.READ_LEVEL)?.toIntOrNull()?.takeIf { it in 1..5 } ?: ReadLevel.NONE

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
        store.setValues(mapOf(SavedKeys.READ_LEVEL to level.toString()))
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
     * they cost one look at [SavedKeys.LEVEL_FILL]. Grammar comes with the app's code, not the dictionary, so it's
     * checked on every start against the topics a fill has covered ([SavedKeys.LEVEL_TOPICS]): two looks at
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
        if (store.getValue(SavedKeys.LEVEL_FILL) == fillKey(level)) return
        val levels = dictionary.levels()
        val recorded = store.getValue(SavedKeys.LEVEL_WORDS)?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
        fillWords(ReadLevel.added(level, levels, recorded, store.wordStatuses().keys).toList(), now)
        recordFill(level, levels)
    }

    /**
     * Count the grammar topics of [level] and easier as met, with no day learned, so they stay out of
     * Recent: [all] of them for a fill, else only those no fill has covered yet ([ReadLevel.grammarMet]).
     */
    private fun meetLevelGrammar(level: Int, all: Boolean = false) {
        val seen = seenGrammar()
        val covered = store.getValue(SavedKeys.LEVEL_TOPICS)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
        val fill = ReadLevel.grammarMet(level, catalog.grammar.associate { it.id to it.points }, seen, covered.takeIf { !all })
        val changes = buildMap {
            if (fill.seen != seen) put(SavedKeys.GRAMMAR_SEEN, fill.seen.sorted().joinToString(","))
            if (fill.covered != covered) put(SavedKeys.LEVEL_TOPICS, fill.covered.sorted().joinToString(","))
        }
        if (changes.isNotEmpty()) store.setValues(changes)
    }

    private fun fillKey(level: Int) = fillKey(level, dictionary.version)

    private fun recordFill(level: Int, levels: Map<Long, Int>) = store.setValues(
        mapOf(SavedKeys.LEVEL_WORDS to ReadLevel.covered(level, levels).sorted().joinToString(","), SavedKeys.LEVEL_FILL to fillKey(level)),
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
        if (store.getValue(SavedKeys.SETUP_DONE) == "1") return false
        val started = store.count("SELECT COUNT(*) FROM card WHERE state != ?", CardState.NEW.value) +
            store.count("SELECT COUNT(*) FROM review_log")
        if (started > 0) {
            store.setValues(mapOf(SavedKeys.SETUP_DONE to "1"))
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
            store.setValues(mapOf(SavedKeys.SETUP_DONE to "1"))
        }
    }

    // ------------------------------------------------------------ kana

    /** Which kana you read already (setup's Kana page, or Settings). Unset is both, as for installs from before kana practice. */
    fun kanaKnown(): KanaKnown = KanaKnown.of(store.getValue(SavedKeys.KANA_KNOWN))

    fun setKanaKnown(known: KanaKnown) = store.setValues(mapOf(SavedKeys.KANA_KNOWN to known.value))

    fun kanaState(): KanaState =
        KanaState(kanaKnown(), store.kanaProgress(), store.getValue(SavedKeys.KANA_SET_DAY)?.toLongOrNull())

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
    fun kanaSetStarted(now: Long) = store.setValues(mapOf(SavedKeys.KANA_SET_DAY to clock().dayOf(now).toString()))

    /** Whether the phone has a Japanese voice to say a kana that has no recording; the view model says. */
    @Volatile var hasJapaneseVoice = true

    fun saveKana(result: KanaResult, now: Long, millis: Long) {
        store.writing {
            val wasDone = kanaState().done
            val day = clock().dayOf(now)
            store.saveKana(result.progress, now, day, result.correct, millis)
            if (!wasDone && kanaState().done) store.setValues(mapOf(SavedKeys.KANA_CLEAR_DAY to day.toString()))
        }
    }

    /**
     * Vertical text waits until every kana you learn is clear, since romaji
     * doesn't sit well beside a column. Once they've all been clear it stays,
     * whatever a later check does.
     */
    fun verticalAllowed(kana: KanaState = kanaState()): Boolean = kana.done || store.getValue(SavedKeys.KANA_CLEAR_DAY) != null

    /** Whether the reader's gear should mark vertical text as new: it came back when the last kana you learned came clear. */
    fun verticalNew(): Boolean = store.getValue(SavedKeys.KANA_CLEAR_DAY) != null && store.getValue(SavedKeys.VERTICAL_SEEN) == null

    fun markVerticalSeen() = store.setValues(mapOf(SavedKeys.VERTICAL_SEEN to "1"))

    /** Whether a grammar page has shown what ～ means in its title (#832): the first one does, later ones fold it. */
    fun tildeNoteSeen(): Boolean = store.getValue(SavedKeys.TILDE_NOTE) != null

    /** Written when the page shows it, never when it's built, so a page made off screen doesn't use it up. */
    fun markTildeNoteSeen() = store.setValues(mapOf(SavedKeys.TILDE_NOTE to "1"))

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
                paths.pathSynced = false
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
            paths.pathSynced = false
            store.count("SELECT COUNT(*) FROM card")
        } }
    }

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
        // One query for the week's words, as Home is on the cold start's path.
        val met = store.metWords(recentWords.map { it.wordId })
        val newWords = recentWords.mapNotNull { w ->
            entries[w.wordId]?.let { RecentItem.NewWord(it, headword(it, asVerbs, met[w.wordId])) to w.introducedDay!! }
        }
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

    fun libraryNoteSeen() = store.setValues(mapOf(SavedKeys.LIBRARY_NOTE to NOTE_SEEN))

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
        val parts = store.getValue(SavedKeys.READER_PLACE)?.split(':') ?: return null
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
        store.setValues(mapOf(SavedKeys.READER_PLACE to "${place.storyId}:${place.page}:${place.pages}$at", SavedKeys.READER_LAYOUT to readerLayout()))
    }

    /** What decides how a chapter divides into pages: the reader's size, font and direction, and the system's text scale (pages are counted at it, so a saved count only holds at the same one, #955). */
    fun readerLayout(): String = readerStyle().let { "${it.size}/${it.font.name}/${it.vertical}/${appContext.resources.configuration.fontScale}" }

    /** Whether the saved reader place was counted under the layout in use now; one saved before layouts were kept can't say, so it doesn't. */
    private fun pagesStillFit(): Boolean = store.getValue(SavedKeys.READER_LAYOUT) == readerLayout()

    fun clearReaderPlace() = store.deleteValue(SavedKeys.READER_PLACE)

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
            kanaClearToday = kana.done && store.getValue(SavedKeys.KANA_CLEAR_DAY)?.toLongOrNull() == today,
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


        /** Set once you've tapped a word in a story yourself ([showsTapIntro]); see [SavedKeys.WORD_TAPPED]. */
        internal const val WORD_TAPPED = SavedKeys.WORD_TAPPED
        /** Values of [SavedKeys.LIBRARY_NOTE]: still to show, or shown. */
        private const val NOTE_SHOW = "show"
        private const val NOTE_SEEN = "seen"

        /**
         * The level and dictionary ([Dictionary.version]) the words of [SavedKeys.LEVEL_WORDS] were last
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
