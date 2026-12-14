package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLapse
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaResult
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.Recordings
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StudyClock

/**
 * Kana: which you read already, your progress and its clear day, practice sittings, a warm-up's row,
 * examples and clips, and your pace. [Repository] owns one and hands its callers through unchanged (#664); it shares the progress store, the catalog and the chapter reader
 * ([ChapterReader]) with it.
 */
internal class KanaStore(
    private val store: ProgressStore,
    private val catalogOf: () -> StoryCatalog,
    private val reader: ChapterReader,
    private val clock: () -> StudyClock,
) {
    private val catalog: StoryCatalog get() = catalogOf()

    // ------------------------------------------------------------ kana

    /** Which kana you read already (setup's Kana page, or Settings). Unset is both, as for installs from before kana practice. */
    fun kanaKnown(): KanaKnown = KanaKnown.of(store.getValue(SavedKeys.KANA_KNOWN))

    fun setKanaKnown(known: KanaKnown) = store.setValues(mapOf(SavedKeys.KANA_KNOWN to known.value))

    fun kanaState(): KanaState = KanaState(
        kanaKnown(),
        store.kanaProgress(),
        store.getValue(SavedKeys.KANA_SET_DAY)?.toLongOrNull(),
        kanaLessonsSeen(),
        store.kanaDays().toSet(),
        kanaLapse(),
        readOn = store.lastReadBetween(0, Long.MAX_VALUE)?.let(clock()::dayOf),
        // Learners who finished the course before hiragana's own day was kept have only the course's.
        hiraganaCleared = store.getValue(SavedKeys.HIRAGANA_CLEAR_DAY) != null || store.getValue(SavedKeys.KANA_CLEAR_DAY) != null,
    )

    /** The kana the last break left overdue, with the days each was answered right first time since (#1247). */
    private fun kanaLapse(): KanaLapse? {
        val (day, kana) = KanaLapse.parse(store.getValue(SavedKeys.KANA_LAPSE)) ?: return null
        return KanaLapse(day, kana, store.kanaFirstRight(day).filterKeys { it in kana })
    }

    /** The kana lessons gone on from, so each shows once (#1118). */
    private fun kanaLessonsSeen(): Set<KanaLesson> =
        store.getValue(SavedKeys.KANA_LESSONS).orEmpty().split(',').mapNotNull { name -> KanaLesson.entries.firstOrNull { it.name == name } }.toSet()

    /** [lesson] was read and gone on from, before its set. */
    fun kanaLessonSeen(lesson: KanaLesson) {
        store.writing {
            val seen = kanaLessonsSeen()
            if (lesson !in seen) store.setValues(mapOf(SavedKeys.KANA_LESSONS to (seen + lesson).joinToString(",") { it.name }))
        }
    }

    /** Your pace over the last [SittingPace.DAYS] days of answers (#927). */
    fun sittingPace(now: Long): SittingPace {
        val since = clock().dayOf(now) - SittingPace.DAYS
        return SittingPace.measure(store.kanaAnswers(since), store.cardAnswers(since))
    }

    /**
     * What kana practice would ask now, or null once every kana is clear and none has a check today. A clear kana's
     * check still comes when it falls due after that, offered and counted as any day's (#2132).
     */
    fun kanaCounts(now: Long, state: KanaState = kanaState()): KanaCounts? {
        val clock = clock()
        val today = clock.dayOf(now)
        return state.counts(today, now, clock.startOf(today + 1)).takeUnless { state.done && it.check == 0 }
    }

    /**
     * A sitting of kana practice: today's checks, and the first of today's sets while the day has room
     * for it and it isn't waiting on the checks ([KanaState.setOpens]); the sitting goes on to the next
     * one itself. With [more], the next set whatever the day; without [withSet], only the checks. Never a new set while
     * new kana wait after a break ([KanaState.away]), whatever asks for one. [state] is the progress as practice asks it.
     */
    fun kanaSession(now: Long, more: Boolean = false, withSet: Boolean = true, set: List<String>? = null, state: KanaState = kanaState()): KanaSession {
        val clock = clock()
        val today = clock.dayOf(now)
        val set = when {
            state.away(today) -> emptyList()
            set != null -> set
            more || (withSet && state.setOpens(today, now)) -> state.nextSet(today).orEmpty()
            else -> emptyList()
        }
        return KanaSession(
            state,
            today,
            now,
            set.mapNotNull { KanaCourse.unit(it) },
            canListen = { kanaClip(it) != null || hasJapaneseVoice },
            lateCheck = { KanaRules.lateCheckAt(it, clock) },
        )
    }

    /** Today's new set has been started on, so another comes in by itself only tomorrow. */
    fun kanaSetStarted(now: Long) = store.setValues(mapOf(SavedKeys.KANA_SET_DAY to clock().dayOf(now).toString()))

    /** Whether the phone has a Japanese voice to say a kana that has no recording; the view model says. */
    @Volatile var hasJapaneseVoice = true

    /**
     * The kana in [words], read in a chapter at [now] without a tap: a clear one whose check falls due within a few days
     * counts as checked ([KanaState.readCredits], #2049), and once the course is over, a learning one whose check is
     * due counts as a quick day (#2109), which can make it clear.
     */
    fun readKana(words: Collection<String>, now: Long) {
        store.writing {
            val before = kanaState()
            val credits = before.readCredits(words, clock().dayOf(now))
            if (credits.isNotEmpty()) {
                store.creditKana(credits)
                keepMilestones(before, clock().dayOf(now))
            }
        }
    }

    fun saveKana(result: KanaResult, now: Long, millis: Long) {
        store.writing {
            val before = kanaState()
            val day = clock().dayOf(now)
            // A day's first answer: what a break left overdue can't be told from the progress after it (#1247).
            before.lapsedOn(day).takeIf { it.isNotEmpty() }?.let { store.setValues(mapOf(SavedKeys.KANA_LAPSE to KanaLapse.format(day, it))) }
            store.saveKana(result.progress, now, day, result.correct, millis)
            keepMilestones(before, day)
        }
    }

    /** Hiragana's own milestone (#2051) and the course's, kept the [day] they're first reached since [before]. */
    private fun keepMilestones(before: KanaState, day: Long) {
        val after = kanaState()
        if (store.getValue(SavedKeys.HIRAGANA_CLEAR_DAY) == null && before.known == KanaKnown.NONE && after.hiraganaClear) {
            store.setValues(mapOf(SavedKeys.HIRAGANA_CLEAR_DAY to day.toString()))
        }
        if (!before.done && after.done) store.setValues(mapOf(SavedKeys.KANA_CLEAR_DAY to day.toString()))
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

    /** A kana's recorded sound, if the app has one. */
    fun kanaClip(text: String): Recording? {
        val (key, voice) = Recordings.kana(text)
        if ("$key.${Recordings.EXTENSION}" !in reader.bundledClips) return null
        return Recording(Recordings.file(key), catalog.voices.gains[voice]?.toFloat() ?: 0f, bundled = true)
    }

    /** A word with each kana in it, and what it means, for introducing a new set: "い in いえ, house". */
    fun kanaExamples(texts: Collection<String>): Map<String, KanaExample> =
        texts.mapNotNull { t -> KanaCourse.examples[t]?.let { (word, meaning) -> t to KanaExample(word, word, meaning) } }.toMap()

    /**
     * The row of kana a warm-up teaches before its lines, as practice brings in a new set: its kana you
     * haven't practised, with its lesson while none of them has been. Null once they all have been, and while new kana
     * wait after a break ([KanaState.away]): it goes straight to its lines then, from the Read tab too (#1987).
     */
    fun warmUpKana(story: StoryRef, now: Long): Pair<List<String>, KanaLesson?>? =
        warmUpRow(story)?.takeIf { !kanaState().away(clock().dayOf(now)) }

    /** The row [warmUpKana] brings in when new kana don't wait: what one more warm-up offers. */
    fun warmUpRow(story: StoryRef): Pair<List<String>, KanaLesson?>? {
        val chapter = catalog.chapter(story.pathId)?.takeIf { it.first.prologue }?.second ?: return null
        val state = kanaState()
        val set = state.warmUpSet(chapter.number) ?: return null
        return state.newIn(set).takeIf { it.isNotEmpty() }?.let { it to state.lessonFor(set) }
    }
}
