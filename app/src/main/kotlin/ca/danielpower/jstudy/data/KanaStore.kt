package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Gloss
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
import ca.danielpower.jstudy.core.WordKind

/**
 * Kana: which you read already, your progress and its clear day, practice sittings, a warm-up's row,
 * examples and clips, and your pace. [Repository] owns one and hands its callers through unchanged (#664); it shares the progress store, the catalog, the dictionary and the chapter reader
 * ([ChapterReader]) with it.
 */
internal class KanaStore(
    private val store: ProgressStore,
    private val catalogOf: () -> StoryCatalog,
    private val dictionaryOf: () -> Dictionary,
    private val reader: ChapterReader,
    private val clock: () -> StudyClock,
) {
    private val catalog: StoryCatalog get() = catalogOf()
    private val dictionary: Dictionary get() = dictionaryOf()

    // ------------------------------------------------------------ kana

    /** Which kana you read already (setup's Kana page, or Settings). Unset is both, as for installs from before kana practice. */
    fun kanaKnown(): KanaKnown = KanaKnown.of(store.getValue(SavedKeys.KANA_KNOWN))

    fun setKanaKnown(known: KanaKnown) = store.setValues(mapOf(SavedKeys.KANA_KNOWN to known.value))

    fun kanaState(): KanaState =
        KanaState(kanaKnown(), store.kanaProgress(), store.getValue(SavedKeys.KANA_SET_DAY)?.toLongOrNull(), kanaLessonsSeen(), store.kanaDays().toSet(), kanaLapse())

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

    /** What kana practice would ask now, or null once every kana is clear. */
    /** Your pace over the last [SittingPace.DAYS] days of answers (#927). */
    fun sittingPace(now: Long): SittingPace {
        val since = clock().dayOf(now) - SittingPace.DAYS
        return SittingPace.measure(store.kanaAnswers(since), store.cardAnswers(since))
    }

    fun kanaCounts(now: Long, state: KanaState = kanaState()): KanaCounts? {
        if (state.done) return null
        val clock = clock()
        val today = clock.dayOf(now)
        return state.counts(today, now, clock.startOf(today + 1))
    }

    /**
     * A sitting of kana practice: today's checks, and the first of today's sets while the day has room
     * for it and it isn't waiting on the checks ([KanaState.setOpens]); the sitting goes on to the next
     * one itself. With [more], the next set whatever the day; without [withSet], only the checks.
     */
    fun kanaSession(now: Long, more: Boolean = false, withSet: Boolean = true, set: List<String>? = null): KanaSession {
        val state = kanaState()
        val clock = clock()
        val today = clock.dayOf(now)
        val set = set ?: if (more || (withSet && state.setOpens(today, now))) state.nextSet(today).orEmpty() else emptyList()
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

    fun saveKana(result: KanaResult, now: Long, millis: Long) {
        store.writing {
            val before = kanaState()
            val wasDone = before.done
            val day = clock().dayOf(now)
            // A day's first answer: what a break left overdue can't be told from the progress after it (#1247).
            before.lapsedOn(day).takeIf { it.isNotEmpty() }?.let { store.setValues(mapOf(SavedKeys.KANA_LAPSE to KanaLapse.format(day, it))) }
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

    /** A kana's recorded sound, if the app has one. */
    fun kanaClip(text: String): Recording? {
        val (key, voice) = Recordings.kana(text)
        if ("$key.${Recordings.EXTENSION}" !in reader.bundledClips) return null
        return Recording(Recordings.file(key), catalog.voices.gains[voice]?.toFloat() ?: 0f, bundled = true)
    }

    /**
     * A word with each kana in it, and what it means, for introducing a new
     * set: "い in いえ, house". The plain kana and every kana from the ゜
     * rows on have hand-picked words, or none ([KanaCourse.handPicked]);
     * for the ゛ rows' kana, only a word a learner
     * can read with this set and the kana they've practised, and never one
     * of [KanaCourse.notExamples]: from the first stories if one is, else a
     * common word from the dictionary, else none.
     */
    fun kanaExamples(texts: Collection<String>): Map<String, KanaExample> {
        val kana = kanaState()
        val out = HashMap<String, KanaExample>()
        // Most kana have hand-picked words (or none); the ゛ rows' come from the stories or the dictionary.
        for (t in texts) KanaCourse.examples[t]?.let { (word, meaning) -> out[t] = KanaExample(word, word, meaning) }
        val left = texts.filterTo(HashSet()) { it !in out && !KanaCourse.handPicked(it) }
        // Before the learner has met the word: its core meaning, not a story's pin (#808).
        fun gloss(id: Long) = dictionary.word(id)?.meanings?.unmet()
        for ((_, chapter) in catalog.chapters.take(KANA_EXAMPLE_CHAPTERS)) {
            if (left.isEmpty()) break
            for (word in reader.text(chapter.story.id).flatten()) {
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

    companion object {
        /** How far into the stories to look for a word to show a new kana in. */
        private const val KANA_EXAMPLE_CHAPTERS = 120
        private const val KANA_EXAMPLE_WORDS = 200
        private const val KANA_EXAMPLE_GLOSS = 25
    }
}
