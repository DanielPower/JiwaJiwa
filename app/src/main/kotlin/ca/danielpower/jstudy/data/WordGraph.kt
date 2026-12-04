package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.StartedWord
import ca.danielpower.jstudy.core.WordDay
import ca.danielpower.jstudy.core.WordHistory

/**
 * Home's words graph ([WordHistory.days]) and each started word's first day ([WordHistory.met]).
 * Building it replays the whole review log, most of a second after a few years (#405), so the last
 * one is kept until something it reads changes: the log, the started words, the first active day,
 * the study day, or the database itself (a restore or reset reopens it). Log rows are only ever
 * added or deleted, never edited, and their ids aren't reused (AUTOINCREMENT), so the log's count
 * and last id move with any change to it.
 */
internal class WordGraph(private val store: ProgressStore) {
    data class Graph(val firstDays: Map<Long, Long?>, val days: List<WordDay>)

    private data class Key(val opened: Int, val log: ProgressStore.LogStamp, val today: Long, val firstActive: Long?, val started: List<StartedWord>)
    private class Kept(val key: Key, val graph: Graph)
    @Volatile private var kept: Kept? = null

    /** The graph up to [today] for the [started] words, with [active] the days you studied. */
    fun of(started: List<StartedWord>, active: Set<Long>, today: Long): Graph {
        val key = Key(store.opened, store.logStamp(), today, active.minOrNull(), started)
        kept?.takeIf { it.key == key }?.let { return it.graph }
        return replay(started, key.firstActive, today).also { kept = Kept(key, it) }
    }

    /** The graph built from the whole log, as [of] does when nothing is kept. */
    fun replay(started: List<StartedWord>, firstActive: Long?, today: Long): Graph {
        val changes = store.masteryChanges()
        // Imported and level-filled words count once you first answer or read them here.
        val firstDays = WordHistory.met(started, changes)
        val firsts = listOfNotNull(firstDays.values.filterNotNull().minOrNull(), firstActive)
        val from = minOf(firsts.minOrNull() ?: today, today - MIN_DAYS + 1)
        return Graph(firstDays, WordHistory.days(firstDays, started.associate { it.wordId to it.mastery }, changes, from, today))
    }

    companion object {
        /** The words graph covers at least this many days, so a new start isn't a single point. */
        const val MIN_DAYS = 7
    }
}
