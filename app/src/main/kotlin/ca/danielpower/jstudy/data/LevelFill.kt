package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.LearnedAs
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StudyClock

/**
 * The reading level: the level you read at, the fill that starts its words as known and meets its grammar,
 * and the catch-up after an update. [Repository] owns one and hands its callers through unchanged (#664);
 * it shares the progress store, the catalog, the dictionary and the story path ([StoryPathStore]) with it.
 */
internal class LevelFill(
    private val store: ProgressStore,
    private val catalogOf: () -> StoryCatalog,
    private val dictionaryOf: () -> Dictionary,
    private val paths: StoryPathStore,
    private val clock: () -> StudyClock,
    /** The card mastery follows ([Repository.recognitionCard]). */
    private val recognitionCard: (Long) -> Card?,
) {
    private val catalog: StoryCatalog get() = catalogOf()
    private val dictionary: Dictionary get() = dictionaryOf()

    // ------------------------------------------------------------ reading level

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

    internal fun setReadLevelNow(level: Int, now: Long) {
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
        val levels = levels()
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
     * N5 stayed new to N5 readers), as the fill does, leaving every word you have a card for as it is
     * but one a story started ([ReadLevel.takenOver], #1216: counters the lists left out), and meet
     * the grammar topics of your level the stories added since (#362: a new N5 topic sent N5 readers
     * to its lesson). Words are checked once per dictionary update: with nothing changed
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
        val levels = levels()
        val recorded = store.getValue(SavedKeys.LEVEL_WORDS)?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
        val cards = store.wordCards()
        // Story words that joined the lists are marked known too, keeping their reviews (#1216).
        val story = cards.started.filter { it.source == StartSource.STORY && cards.statuses[it.wordId]?.suspended == false }
            .associate { it.wordId to it.mastery }
        val fill = ReadLevel.added(level, levels, recorded, cards.statuses.keys) + ReadLevel.takenOver(level, levels, recorded, story)
        fillWords(fill.toList(), now)
        recordFill(level, levels)
    }

    /**
     * Count the grammar topics of [level] and easier as met, with no day learned, so they stay out of
     * Recent: [all] of them for a fill, else only those no fill has covered yet ([ReadLevel.grammarMet]).
     */
    private fun meetLevelGrammar(level: Int, all: Boolean = false) {
        val seen = paths.seenGrammar()
        val covered = store.getValue(SavedKeys.LEVEL_TOPICS)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
        val fill = ReadLevel.grammarMet(level, catalog.grammar.associate { it.id to it.points }, seen, covered.takeIf { !all })
        val changes = buildMap {
            if (fill.seen != seen) put(SavedKeys.GRAMMAR_SEEN, fill.seen.sorted().joinToString(","))
            if (fill.covered != covered) put(SavedKeys.LEVEL_TOPICS, fill.covered.sorted().joinToString(","))
        }
        if (changes.isNotEmpty()) store.setValues(changes)
    }

    /**
     * Each word's JLPT level, as the fill reads it: not one never reviewed ([NotReviewed], #1116: あ is N5), nor one learned as
     * another ([LearnedAs], #1362: 一緒 is 一緒に's), which would be a second card for one word.
     */
    private fun levels(): Map<Long, Int> = dictionary.levels() - NotReviewed.IDS - LearnedAs.WORDS.keys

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

    companion object {
        /**
         * The level and dictionary ([Dictionary.version]) the words of [SavedKeys.LEVEL_WORDS] were last
         * checked for: an app update that keeps the dictionary keeps it, so the catch-up is skipped.
         * It covers the dictionary's words only; grammar topics come from the app's code, not the
         * dictionary, so a change to them needs its own check.
         */
        internal fun fillKey(level: Int, dictionary: String) = "$level:$dictionary"
    }
}
