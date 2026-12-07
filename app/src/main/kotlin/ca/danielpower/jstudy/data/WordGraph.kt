package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.StartedWord
import ca.danielpower.jstudy.core.WordDay
import ca.danielpower.jstudy.core.WordReplay
import java.io.File
import java.nio.ByteBuffer

/**
 * Home's words graph ([WordReplay.days]) and each started word's first day ([WordReplay.met]).
 * Building it replays the whole review log, most of a second after a few years (#405), so the last
 * one is kept until something it reads changes: the log, the started words, the first active day,
 * the study day, or the database itself (a restore or reset reopens it). Log rows are only ever
 * added or deleted, never edited, and their ids aren't reused (AUTOINCREMENT), so the log's count
 * and last id move with any change to it.
 *
 * The replay behind it is saved to [file] too, so a cold start reads only the rows logged since
 * (#480). Any row deleted since (an undo, a word reset) or a started word dropped means a full replay.
 */
internal class WordGraph(private val store: ProgressStore, private val file: File) {
    data class Graph(val firstDays: Map<Long, Long?>, val days: List<WordDay>)

    private data class Key(val opened: Int, val log: ProgressStore.LogStamp, val today: Long, val firstActive: Long?, val started: List<StartedWord>)
    private class Kept(val key: Key, val graph: Graph)
    /** The replay as of [log], and whether that's what [file] holds. */
    private class Replayed(val replay: WordReplay, val opened: Int, val log: ProgressStore.LogStamp, val saved: Boolean)
    private var kept: Kept? = null
    private var replayed: Replayed? = null
    /** How many times the whole log was replayed, for tests. */
    var fullReplays = 0
        private set

    /** The graph up to [today] for the [started] words, with [active] the days you studied. */
    @Synchronized
    fun of(started: List<StartedWord>, active: Set<Long>, today: Long): Graph {
        // The stamp and the rows in one transaction, so no row is logged between them. Not under the writer
        // lock, which a restore takes before this graph's own (#665); the transaction still holds writes back.
        val (key, replay) = store.snapshot {
            val key = Key(store.opened, store.logStamp(), today, active.minOrNull(), started)
            key to if (kept?.key == key) null else replayTo(started, key.log)
        }
        replay ?: return kept!!.graph
        return draw(replay, started, key.firstActive, today).also { kept = Kept(key, it) }
    }

    /** The graph built from the whole log, as [of] does when nothing is kept or saved. */
    fun replay(started: List<StartedWord>, firstActive: Long?, today: Long): Graph =
        draw(WordReplay.of(started, store.masteryChanges()), started, firstActive, today)

    private fun draw(replay: WordReplay, started: List<StartedWord>, firstActive: Long?, today: Long): Graph {
        // Imported words count once you first answer or read them here, level-filled ones once you answer them.
        val firstDays = replay.met()
        val firsts = listOfNotNull(firstDays.values.filterNotNull().minOrNull(), firstActive)
        val from = minOf(firsts.minOrNull() ?: today, today - MIN_DAYS + 1)
        return Graph(firstDays, replay.days(started.associate { it.wordId to it.mastery }, from, today))
    }

    /** The replay up to [log]: the kept or saved one carried on when it can be, else the whole log. */
    private fun replayTo(started: List<StartedWord>, log: ProgressStore.LogStamp): WordReplay {
        val from = replayed?.takeIf { it.opened == store.opened } ?: load()
        if (from != null) {
            val (newer, lastAt) = store.logAfter(from.log.lastId)
            val intact = log.count == from.log.count + newer && lastAt == from.log.lastAt
            if (intact && from.replay.take(started) && from.replay.apply(store.masteryChanges(after = from.log.lastId))) {
                replayed = Replayed(from.replay, store.opened, log, saved = from.saved && log == from.log)
                return from.replay
            }
        }
        fullReplays++
        return WordReplay.of(started, store.masteryChanges()).also { replayed = Replayed(it, store.opened, log, saved = false) }
    }

    private fun load(): Replayed? = runCatching {
        val b = ByteBuffer.wrap(file.readBytes())
        check(b.int == FORMAT)
        val log = ProgressStore.LogStamp(b.long, b.long, b.long.takeIf { it >= 0 })
        Replayed(WordReplay.fromBytes(ByteArray(b.remaining()).also(b::get))!!, store.opened, log, saved = true)
    }.getOrNull()

    /** Saves the replay behind the last graph for the next cold start, if it has moved on. Slow: not on Home's way in. */
    @Synchronized
    fun save() {
        val r = replayed?.takeIf { !it.saved && it.opened == store.opened } ?: return
        val header = ByteBuffer.allocate(28).putInt(FORMAT).putLong(r.log.count).putLong(r.log.lastId).putLong(r.log.lastAt ?: -1)
        val temp = File(file.path + ".new")
        runCatching {
            temp.outputStream().use { it.write(header.array()); it.write(r.replay.toBytes()) }
            check(temp.renameTo(file))
            replayed = Replayed(r.replay, r.opened, r.log, saved = true)
        }.onFailure { temp.delete() }
    }

    /** Drops what's kept and saved, for a database restored or erased. */
    @Synchronized
    fun forget() {
        kept = null
        replayed = null
        file.delete()
    }

    companion object {
        /** The words graph covers at least this many days, so a new start isn't a single point. */
        const val MIN_DAYS = 7
        /** Bump it when [WordReplay] counts differently or saves another way, so older saves are replayed afresh. */
        private const val VERSION = 2
        /** The save's format, with the mastery that counts as known and mastered, which its steps are built on. */
        private val FORMAT = listOf(VERSION, MasteryRules.HIDE_AT, MasteryRules.OFF_AT).hashCode()
    }
}
