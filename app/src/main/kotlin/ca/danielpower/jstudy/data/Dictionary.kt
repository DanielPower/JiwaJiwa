package ca.danielpower.jstudy.data

import android.content.Context
import android.content.res.AssetManager
import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.SenseNotes
import ca.danielpower.jstudy.core.StoryGloss
import ca.danielpower.jstudy.core.StoryReadings
import ca.danielpower.jstudy.core.StorySenses
import org.json.JSONArray
import org.json.JSONObject
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One piece of a spelling: base text and the reading above it (null for kana). */
data class FuriganaSegment(val base: String, val ruby: String?)

data class Sense(val partsOfSpeech: List<String>, val glosses: List<String>, val info: String?)

data class Word(
    val id: Long,
    val kanji: String?,
    /** The reading the stories give the word (stories/readings.json), else the entry's own: 描く is かく, not えがく (#652). */
    val kana: String,
    val usuallyKana: Boolean,
    val furigana: List<FuriganaSegment>?,
    /** 5 to 1, or 0 for a word that isn't on the JLPT lists. */
    val jlpt: Int,
    val senses: List<Sense>,
    /** Which of [senses] the stories teach, when they pin one (stories/senses.json); null for the first. */
    val storySenseIndex: Int? = null,
    /**
     * The one gloss of [storySense] a chapter pins, where the sense's brief would mislead
     * (stories/glosses.json, #768): 浴びる is "to dash over oneself (e.g. water)", not
     * "to dash over oneself; to take; to bask in". Cards and the end page show it as pinned.
     * Or the English a verb's cards show to tell it from its transitive or intransitive partner
     * (tools/stories/pairs.json, #544): 起こす is "to wake (someone) up". The word's page keeps the dictionary's.
     */
    val storyGloss: String? = null,
) {
    /**
     * Every meaning a screen shows for the word, with the stories' pins ([StoryGloss], #808):
     * cards, the end page, the word's page, the pane, rows and kana examples all go through it.
     */
    val meanings: StoryGloss by lazy { StoryGloss(senses.map { it.glosses }, storySenseIndex, storyGloss, SenseNotes.byWord[id]) }

    /**
     * The sense the stories teach: the one a chapter pins (うまい, delicious,
     * not skillful), else the first. Null only for a word with no senses.
     */
    val storySense: Sense? get() = meanings.sense?.let(senses::get)

    /**
     * The reader pane's senses, at most [limit], each with its word-page number (from 0) or null for
     * none, and its glosses, a pinned one first ([StoryGloss.pane], [StoryGloss.glosses]); [alone], a line's
     * pinned gloss on a line of its own ([StoryGloss.paneLines]).
     */
    fun paneSenses(limit: Int = 3, alone: Boolean = false): List<Pair<Int?, List<String>>> = meanings.paneLines(limit, alone)

    /**
     * The meaning a card or a chapter's end page shows: the pinned [storyGloss], else
     * [storySense]'s brief, with its notes as an English → Japanese card's question ([StoryGloss.brief]).
     */
    fun briefGloss(keepNotes: Boolean = false): String = meanings.brief(keepNotes)

    /** Sense [index]'s glosses as the word's page lists them, the pinned [storyGloss] first ([StoryGloss.glosses]). */
    fun pageGlosses(index: Int): List<String> = meanings.glosses(index)

    /**
     * This word meaning its sense [index] (from 0) in place of the one the stories pin, as one use of it
     * does ([ReadingWord.sense]): もう in もう一回 is "more", not "already" (#835). The use's [gloss] is
     * that sense's pinned gloss, as a chapter's would be (#861): できる in 友達ができた is "to make (a friend)".
     * Itself for null.
     */
    fun meaning(index: Int?, gloss: String? = null): Word {
        val sense = index?.takeIf { it in senses.indices } ?: return this
        if (gloss == null && sense == storySenseIndex) return this
        return copy(storySenseIndex = sense, storyGloss = gloss)
    }


    /**
     * This word as its card shows it to a learner who first met it as [met] ([MetWord], #1035): headed with
     * the spelling it was written in when that's another kanji spelling of the entry (空く, read あく, not
     * 開く), and in the sense that use meant ("to be vacant", not "to open"). The stories' card pin
     * ([storySenseIndex], [storyGloss]) is for the entry's own spelling and wins there: もう first met in
     * もう一回 stays "already" (Lesson Planner, #1035). A kana spelling is the review card's own to head
     * ([Headword.onCard]). Itself for null, as before any meeting.
     */
    fun asMet(met: MetWord?): Word {
        if (met == null) return this
        val sense = met.senseIn(senses.map { it.glosses }, pinned = storySenseIndex != null || storyGloss != null, display)
        val meant = if (sense == null) this else meaning(sense, met.gloss)
        val ruby = MetWord.kanjiOnCard(met.spelling, display, kana) ?: return meant
        return meant.copy(kanji = met.spelling, usuallyKana = false, furigana = ruby.map { FuriganaSegment(it.base, it.ruby) })
    }

    /**
     * As [asMet], and headed in kana where it was met in kana ([Headword.onCard]: わかる, not 分かる), as the
     * review card's face is: what the word's page heads it with (#1076).
     */
    fun shownAsMet(met: MetWord?): Word {
        val word = asMet(met)
        val kana = Headword.onCard(met?.spelling, word.display) ?: return word
        return word.copy(kanji = null, kana = kana, furigana = null, usuallyKana = false)
    }

    /** Shown in kanji, with furigana available. */
    val showsKanji get() = kanji != null && !usuallyKana && furigana != null

    /** The spelling shown on cards. */
    val display get() = if (showsKanji) kanji!! else kana
}

/** A dictionary list row. */
data class Entry(
    val id: Long,
    /** The spelling shown on cards. */
    val display: String,
    /** The reading for a kanji spelling, or the occasional kanji for a kana word. */
    val secondary: String?,
    /** The word's reading, as [Word.kana]. */
    val kana: String,
    val jlpt: Int,
    /**
     * Its meanings, with the stories' pins ([StoryGloss.row]): every sense for a word a chapter pins,
     * else only the first, which is all a row shows.
     */
    val meanings: StoryGloss,
)

/** "N5" to "N1", or "Other" for a word that isn't on the JLPT lists. */
fun levelLabel(jlpt: Int) = if (jlpt in 1..5) "N$jlpt" else "Other"

/**
 * The read-only word database built by tools/dictionary and shipped in the
 * APK, xz-compressed (#468). It is unpacked to app storage when it's
 * installed and whenever an update brings a different dictionary, not on
 * every app update (#317).
 *
 * It holds every JMdict entry. The JLPT words have a level and a place in
 * the study order; the rest (level 0) are there to look up while reading.
 */
class Dictionary internal constructor(
    private val db: SQLiteDatabase,
    /** The dictionary's identity ([identity]): it changes when the dictionary does, not with every app update. */
    val version: String,
    private val assets: AssetManager,
    /** The stories' sense pins, for tests; null reads them from the assets. */
    private val pinnedSenses: Map<Long, Int>? = null,
    /** The stories' gloss pins, for tests; null reads them from the assets. */
    private val pinnedGlosses: Map<Long, String>? = null,
    /** The stories' readings, for tests; null reads them from the assets. */
    private val pinnedReadings: Map<Long, StoryReadings.Reading>? = null,
) {
    /** Closes the database; only [DictionaryInstall] does, once nothing reads it. */
    internal fun close() = db.close()

    fun word(id: Long): Word? = words(listOf(id))[id]

    /** The sense the stories teach for words whose first sense isn't it, by word id; empty if the build has none. */
    private val storySenses: Map<Long, Int> by lazy {
        pinnedSenses ?: runCatching { StorySenses.parse(assets.open("stories/senses.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap())
    }

    /** The gloss the stories pin for a few words (#768), by word id; empty if the build has none. */
    private val storyGlosses: Map<Long, String> by lazy {
        pinnedGlosses ?: runCatching { StorySenses.parseGlosses(assets.open("stories/glosses.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap())
    }

    /**
     * The reading the stories give words whose entry heads them with another of its readings (#652), by
     * word id; empty if the build has none. Cards, the end page and the word page read a word as it was met.
     */
    private val storyReadings: Map<Long, StoryReadings.Reading> by lazy {
        pinnedReadings ?: runCatching { StoryReadings.parse(assets.open("stories/readings.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap())
    }

    /** Several words with their senses, two queries for each 500; ids the dictionary doesn't have are left out. */
    fun words(ids: Collection<Long>): Map<Long, Word> {
        val found = HashMap<Long, Word>()
        for (chunk in ids.distinct().chunked(500)) {
            val list = chunk.joinToString(",")
            val senses = HashMap<Long, MutableList<Sense>>()
            db.rawQuery("SELECT word_id, pos, gloss, info FROM sense WHERE word_id IN ($list) ORDER BY word_id, ord", null).use { c ->
                while (c.moveToNext()) {
                    senses.getOrPut(c.getLong(0)) { ArrayList() }.add(
                        Sense(
                            partsOfSpeech = strings(c.getString(1)),
                            glosses = strings(c.getString(2)),
                            info = if (c.isNull(3)) null else c.getString(3),
                        ),
                    )
                }
            }
            db.rawQuery("SELECT id, kanji, kana, usually_kana, furigana, jlpt FROM word WHERE id IN ($list)", null).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val story = storyReadings[id]
                    found[id] = Word(
                        id = id,
                        kanji = if (c.isNull(1)) null else c.getString(1),
                        kana = story?.kana ?: c.getString(2),
                        usuallyKana = c.getInt(3) != 0,
                        // Only where the entry has furigana: a word the dictionary can't split stays in kana on cards.
                        furigana = if (c.isNull(4)) null else parseFurigana(story?.furigana ?: c.getString(4)),
                        jlpt = c.getInt(5),
                        senses = senses[id].orEmpty(),
                        storySenseIndex = storySenses[id],
                        storyGloss = storyGlosses[id],
                    )
                }
            }
        }
        return found
    }

    /** Word count per JLPT level (5 for N5 down to 1 for N1). */
    fun levelCounts(): Map<Int, Int> =
        db.rawQuery("SELECT jlpt, COUNT(*) FROM word WHERE jlpt > 0 GROUP BY jlpt", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getInt(0), c.getInt(1)) }
        }

    /** JLPT level of each word. */
    fun levels(): Map<Long, Int> =
        db.rawQuery("SELECT id, jlpt FROM word WHERE jlpt > 0", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) }
        }

    /** Each JLPT word's frequency rank, lower is more used; words without one are left out. */
    fun freqRanks(): Map<Long, Int> =
        db.rawQuery("SELECT id, freq_rank FROM word WHERE jlpt > 0 AND freq_rank IS NOT NULL", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) }
        }

    /** Every JLPT word in study order, for the dictionary list. */
    fun entries(): List<Entry> = entryRows("w.jlpt > 0", emptyArray())

    /** List rows for particular words, e.g. search hits that aren't on the JLPT lists. */
    fun entries(ids: Collection<Long>): List<Entry> =
        ids.chunked(500).flatMap { chunk -> entryRows("w.id IN (${chunk.joinToString(",")})", emptyArray()) }

    private fun entryRows(where: String, args: Array<String>): List<Entry> =
        db.rawQuery(
            """
            SELECT w.id, w.kanji, w.kana, w.usually_kana, w.furigana IS NOT NULL, w.jlpt,
                (SELECT gloss FROM sense s WHERE s.word_id = w.id ORDER BY s.ord LIMIT 1)
            FROM word w WHERE $where ORDER BY w.study_order IS NULL, w.study_order, w.id
            """,
            args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val kanji = if (c.isNull(1)) null else c.getString(1)
                    val kana = storyReadings[c.getLong(0)]?.kana ?: c.getString(2)
                    val showsKanji = kanji != null && c.getInt(3) == 0 && c.getInt(4) != 0
                    add(
                        Entry(
                            id = c.getLong(0),
                            display = if (showsKanji) kanji!! else kana,
                            secondary = if (showsKanji) kana else kanji,
                            kana = kana,
                            jlpt = c.getInt(5),
                            meanings = StoryGloss(listOfNotNull(c.getString(6)?.let(::strings))),
                        ),
                    )
                }
            }
        }.let(::withStoryGlosses)

    /** Each row's [Entry.meanings] with every sense and the pins, for words a chapter pins a sense or gloss of (#363, #808). */
    private fun withStoryGlosses(rows: List<Entry>): List<Entry> {
        val pinned = rows.mapNotNullTo(HashSet()) { row -> row.id.takeIf { storySenses.getOrDefault(it, 0) > 0 || it in storyGlosses } }
        if (pinned.isEmpty()) return rows
        val senses = HashMap<Long, MutableList<List<String>>>()
        for (chunk in pinned.chunked(500)) {
            db.rawQuery("SELECT word_id, gloss FROM sense WHERE word_id IN (${chunk.joinToString(",")}) ORDER BY word_id, ord", null).use { c ->
                while (c.moveToNext()) senses.getOrPut(c.getLong(0)) { ArrayList() }.add(strings(c.getString(1)))
            }
        }
        return rows.map { row ->
            senses[row.id]?.let { row.copy(meanings = StoryGloss(it, storySenses[row.id], storyGlosses[row.id])) } ?: row
        }
    }

    /**
     * [rows] as a learner who first met some of them in a story ([met]) sees them, as [Word.asMet] shows a card
     * (#1076): headed with the spelling met (ご飯, not the dictionary's 御飯; [MetWord.heading]), its reading
     * beside it, and leading with the sense met. Rows with no meeting are as they were. One query for each 500
     * rows met in a sense of their own, none otherwise.
     */
    fun asMet(rows: List<Entry>, met: Map<Long, MetWord>): List<Entry> {
        if (met.isEmpty()) return rows
        val withSense = rows.mapNotNull { row -> row.id.takeIf { met[it]?.let { m -> m.sense != null || m.gloss != null } == true } }
        val senses = HashMap<Long, MutableList<List<String>>>()
        for (chunk in withSense.chunked(500)) {
            db.rawQuery("SELECT word_id, gloss FROM sense WHERE word_id IN (${chunk.joinToString(",")}) ORDER BY word_id, ord", null).use { c ->
                while (c.moveToNext()) senses.getOrPut(c.getLong(0)) { ArrayList() }.add(strings(c.getString(1)))
            }
        }
        return rows.map { row ->
            val m = met[row.id] ?: return@map row
            val title = MetWord.heading(m, null, row.display, row.kana)
            val secondary = when {
                title == row.display -> row.secondary
                Kana.isKana(title) -> row.display.takeUnless { Kana.isKana(it) }
                else -> row.kana
            }
            val all = senses[row.id]
            val pinned = storySenses.getOrDefault(row.id, 0) > 0 || row.id in storyGlosses
            val sense = all?.let { m.senseIn(it, pinned, row.display) }
            val meanings = if (sense == null) row.meanings else StoryGloss(all, sense, m.gloss)
            row.copy(display = title, secondary = secondary, meanings = meanings)
        }
    }

    /**
     * Words matching [query] with a rank for each, lower is better: an exact
     * spelling, then a spelling that starts with it, then one containing it,
     * then English meanings. Romaji is matched as hiragana and katakana too.
     * A single letter matches English only as a whole word ("a little", "K"),
     * since nearly every meaning contains it. It stops when its coroutine is
     * cancelled, so a search the next keystroke replaced doesn't run on.
     */
    suspend fun search(query: String): Map<Long, Int> {
        val q = query.trim()
        if (q.isEmpty()) return emptyMap()
        val context = currentCoroutineContext()
        val ranks = HashMap<Long, Int>()
        fun hit(id: Long, rank: Int) {
            ranks.merge(id, rank) { a, b -> minOf(a, b) }
        }
        // Every spelling in one pass over the forms, rather than a scan each.
        val variants = Kana.searchVariants(q)
        // Romaji typed without its long vowels finds them too, a step after what was typed: tokyo, とうきょう.
        val long = Kana.longVowels(q)
        val longLikes = listOfNotNull(long?.like, long?.katakanaLike)
        // A spelling the long-vowel patterns already find (ときょ in %と%きょ%) needs no scan of its own (#426).
        val covered = longLikes.map { Regex(it.replace("%", ".*").replace("_", ".")) }
        val patterns = variants.filter { v -> covered.none { it.matches(v) } }.map { "%" + escapeLike(it) + "%" } + longLikes
        val exact = HashSet<Long>()
        val lengthened = HashSet<Long>()
        db.rawQuery(
            "SELECT word_id, text FROM form WHERE " + patterns.joinToString(" OR ") { "text LIKE ? ESCAPE '\\'" },
            patterns.toTypedArray(),
        ).use { c ->
            while (c.moveToNext()) {
                context.ensureActive()
                val id = c.getLong(0)
                val text = c.getString(1)
                for (variant in variants) {
                    // As LIKE matches: ignoring case in ASCII.
                    if (text.contains(variant, ignoreCase = true)) {
                        if (text == variant) exact += id
                        hit(id, if (text == variant) 0 else if (text.startsWith(variant)) 1 else 2)
                    }
                }
                if (long != null) {
                    val read = Kana.toHiragana(text)
                    if (long.regex.containsMatchIn(read)) {
                        val whole = long.regex.matches(read)
                        if (whole) lengthened += id
                        hit(id, if (whole) 1 else 2)
                    }
                }
            }
        }
        preferCommoner(ranks, exact, lengthened - exact)
        if (q.any { it in 'a'..'z' || it in 'A'..'Z' }) {
            val english = american(q.lowercase())
            val letter = english.length == 1 && english[0] in 'a'..'z'
            val word = Regex("(^|[^a-z])" + Regex.escape(english) + "($|[^a-z])")
            // For a letter, GLOB keeps only meanings with it standing alone, so
            // SQLite skips most rows before they're copied out and parsed. The
            // gloss column is a JSON array, so quotes bound the first and last
            // meanings ("K", "vitamin K") and the pattern always has a neighbour.
            val (sql, args) = if (letter) {
                "SELECT word_id, ord, gloss FROM sense WHERE gloss LIKE ? AND gloss GLOB ?" to
                    arrayOf("%$english%", "*[^a-zA-Z][$english${english.uppercase()}][^a-zA-Z]*")
            } else {
                "SELECT word_id, ord, gloss FROM sense WHERE gloss LIKE ? ESCAPE '\\'" to
                    arrayOf("%" + escapeLike(english) + "%")
            }
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) {
                    context.ensureActive()
                    val first = c.getInt(1) == 0
                    for (gloss in strings(c.getString(2))) {
                        val g = gloss.lowercase().replace(PARENTHESES, "").trim()
                        val rank = when {
                            g == english || g == "to $english" -> if (first) 3 else 4
                            word.containsMatchIn(g) -> if (first) 5 else 6
                            !letter && english in g -> 7
                            else -> continue
                        }
                        hit(c.getLong(0), rank)
                    }
                }
            }
        }
        return ranks
    }

    /**
     * What was typed exactly ranks first only while it's at least as common as a word its long
     * vowels spell: okasan leads with お母さん, not the rare 岡三, but obasan keeps おばさん first.
     * Otherwise the commoner long-vowel words take first place and the exact ones come next.
     */
    private fun preferCommoner(ranks: HashMap<Long, Int>, exact: Set<Long>, lengthened: Set<Long>) {
        if (exact.isEmpty() || lengthened.isEmpty()) return
        val freq = HashMap<Long, Int>()
        db.rawQuery("SELECT id, freq_rank FROM word WHERE freq_rank IS NOT NULL AND id IN (${(exact + lengthened).joinToString(",")})", null).use { c ->
            while (c.moveToNext()) freq[c.getLong(0)] = c.getInt(1)
        }
        val best = exact.minOf { freq[it] ?: Int.MAX_VALUE }
        val commoner = lengthened.filter { (freq[it] ?: Int.MAX_VALUE) < best }
        if (commoner.isEmpty()) return
        for (id in exact) ranks[id] = 1
        for (id in commoner) ranks[id] = 0
    }

    /** Every spelling of a word, kanji first. */
    fun forms(id: Long): List<String> =
        db.rawQuery("SELECT text FROM form WHERE word_id = ? ORDER BY is_kana, ord", arrayOf(id.toString())).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }

    /** [text] with the British spellings the dictionary build changed made American too, so "colour" finds color. */
    private fun american(text: String): String =
        Regex("[a-z]+").replace(text) { m ->
            db.rawQuery("SELECT american FROM spelling WHERE british = ?", arrayOf(m.value)).use { c ->
                if (c.moveToFirst()) c.getString(0) else m.value
            }
        }

    private fun escapeLike(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    fun wordIds(): Set<Long> =
        db.rawQuery("SELECT id FROM word", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getLong(0)) }
        }

    /** A kanji's entry, or null for a character KANJIDIC2 doesn't have. */
    fun kanji(literal: String): Kanji? = kanjiRows("literal = ?", arrayOf(literal)).firstOrNull()

    /** Entries for several kanji, in the order asked for. */
    fun kanji(literals: List<String>): List<Kanji> {
        if (literals.isEmpty()) return emptyList()
        val found = kanjiRows("literal IN (${literals.joinToString(",") { "?" }})", literals.toTypedArray())
            .associateBy { it.literal }
        return literals.mapNotNull { found[it] }
    }

    private fun kanjiRows(where: String, args: Array<String>): List<Kanji> =
        db.rawQuery(
            "SELECT literal, meanings, onyomi, kunyomi, strokes, grade, jlpt, stroke_paths FROM kanji WHERE $where",
            args,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Kanji(
                            literal = c.getString(0),
                            meanings = strings(c.getString(1)),
                            onyomi = strings(c.getString(2)),
                            kunyomi = strings(c.getString(3)),
                            strokeCount = c.getInt(4),
                            grade = if (c.isNull(5)) null else c.getInt(5),
                            jlpt = c.getInt(6),
                            strokes = if (c.isNull(7)) emptyList() else strings(c.getString(7)),
                        ),
                    )
                }
            }
        }

    /** Furigana for the words among [ids] that are shown in kanji. */
    fun kanjiSpellings(ids: Collection<Long>): Map<Long, List<Pair<String, String?>>> =
        ids.chunked(500).flatMap { chunk ->
            db.rawQuery(
                "SELECT id, furigana FROM word WHERE id IN (${chunk.joinToString(",")}) AND usually_kana = 0 " +
                    "AND kanji IS NOT NULL AND furigana IS NOT NULL",
                null,
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.getLong(0) to parseFurigana(c.getString(1)).map { it.base to it.ruby }) }
            }
        }.toMap()

    /**
     * Words shown with [kanji] in their spelling: JLPT words in study order,
     * then the rest by frequency. It reads the whole word table, so call it
     * for one page, not a list.
     */
    fun wordsWithKanji(kanji: String, limit: Int): List<Entry> {
        val ids = db.rawQuery(
            """
            SELECT id FROM word
            WHERE kanji LIKE ? ESCAPE '\' AND usually_kana = 0 AND furigana IS NOT NULL
            ORDER BY study_order IS NULL, study_order, freq_rank IS NULL, freq_rank, id LIMIT ?
            """,
            arrayOf("%" + escapeLike(kanji) + "%", limit.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        val rows = entries(ids).associateBy { it.id }
        return ids.mapNotNull { rows[it] }
    }

    /**
     * Common words written in kana with [kana] in their spelling, as id and
     * spelling: JLPT words first, then the rest, each by frequency. For an
     * example word when the stories have none a learner can read, so a
     * spelling another common word shares is left out: its frequency could
     * be either's, and its meaning a rare one (こく, "to expel").
     */
    fun kanaWords(kana: String, limit: Int): List<Pair<Long, String>> =
        db.rawQuery(
            """
            SELECT id, kana FROM word w
            WHERE kana LIKE ? ESCAPE '\' AND (kanji IS NULL OR usually_kana = 1) AND length(kana) > 1 AND freq_rank <= ?
                AND NOT EXISTS (SELECT 1 FROM form f JOIN word o ON o.id = f.word_id WHERE f.text = w.kana AND o.id != w.id AND o.freq_rank <= ?)
            ORDER BY jlpt = 0, freq_rank, id LIMIT ?
            """,
            arrayOf("%" + escapeLike(kana) + "%", COMMON_RANK.toString(), COMMON_RANK.toString(), limit.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) } }

    fun partOfSpeechNames(): Map<String, String> =
        db.rawQuery("SELECT code, description FROM tag", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    fun meta(key: String): String? =
        db.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun strings(json: String): List<String> {
        val array = JSONArray(json)
        return List(array.length()) { array.getString(it) }
    }

    companion object {
        /** The word table's furigana: "base|ruby" segments joined by ";", a segment without a reading bare (tools/dictionary). */
        internal fun parseFurigana(text: String): List<FuriganaSegment> =
            text.split(';').map {
                val bar = it.indexOf('|')
                if (bar < 0) FuriganaSegment(it, null) else FuriganaSegment(it.substring(0, bar), it.substring(bar + 1))
            }

        const val NAME = "dictionary.db"

        /**
         * The database as the APK carries it: in parts of [PART] bytes (the last shorter), each
         * xz-compressed by tools/dictionary and stored as it is (app/build.gradle.kts). That makes the
         * APK about 8 MB smaller than a deflated copy, and the parts unpack side by side (#468).
         */
        private val PACKED = Regex("""dictionary\.db\.(\d+)\.xz""")

        /** The bytes in every part but the last: tools/dictionary's PART. */
        internal const val PART = 16 shl 20

        /** Written beside it by tools/dictionary: the words at each JLPT level, as [levelCounts] would count them. */
        const val COUNTS = "dictionary.counts"

        /** Written next to the database by tools/dictionary: a digest of its rows and schema. */
        const val IDENTITY = "dictionary.version"

        /**
         * The bundled dictionary's identity, from the build. A database built
         * before the build wrote one has none, so the app update stands in.
         */
        private fun identity(context: Context): String = identity(
            bundled = { context.assets.open("databases/$IDENTITY").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )

        internal fun identity(bundled: () -> String, updatedAt: () -> Long): String =
            runCatching(bundled).getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: "app:${updatedAt()}"

        /**
         * The bundled database's [levelCounts], from the file beside it, so first-run setup can show
         * them while the database is still being unpacked; null if the build didn't write one.
         */
        fun bundledCounts(assets: AssetManager): Map<Int, Int>? = runCatching {
            parseCounts(assets.open("databases/$COUNTS").bufferedReader().use { it.readText() })
        }.getOrNull()

        internal fun parseCounts(json: String): Map<Int, Int> {
            val counts = JSONObject(json)
            return counts.keys().asSequence().associate { it.toInt() to counts.getInt(it) }
        }

        /**
         * The dictionary installed in app storage, unpacked from the APK when it's installed and
         * whenever an update brings a different one (#317), with the one before serving Home
         * meanwhile (#535).
         */
        internal fun install(context: Context): DictionaryInstall<Dictionary> = DictionaryInstall(
            target = context.getDatabasePath(NAME),
            prefs = context.getSharedPreferences("dictionary", Context.MODE_PRIVATE),
            identity = { identity(context) },
            copy = { copyFromAssets(context, it) },
            open = { file, version -> Dictionary(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY), version, context.assets) },
            close = { it.close() },
        )

        private fun copyFromAssets(context: Context, target: File) {
            val parts = context.assets.list("databases").orEmpty()
                .mapNotNull { name -> PACKED.matchEntire(name)?.let { it.groupValues[1].toInt() to name } }
                .sortedBy { it.first }
            check(parts.isNotEmpty() && parts.map { it.first } == parts.indices.toList()) { "the dictionary's parts are missing" }
            unpack(parts.map { (_, name) -> { context.assets.open("databases/$name") } }, target)
        }

        /**
         * Unpacks the xz [parts] to [target], several side by side, each at its place: into a .tmp
         * file first, synced to disk, then renamed into place, so nothing ever opens a half-written
         * database. A copy cut short by the process dying leaves only the .tmp, which the next one
         * starts again.
         */
        internal fun unpack(parts: List<() -> InputStream>, target: File, partSize: Int = PART) {
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            RandomAccessFile(tmp, "rw").use { file ->
                file.setLength(0)
                val pool = Executors.newFixedThreadPool(unpackThreads(parts.size, partSize))
                try {
                    parts.mapIndexed { i, open ->
                        pool.submit<Unit> { unpackPart(open(), file.channel, i.toLong() * partSize, partSize, last = i == parts.lastIndex) }
                    }.forEach { it.get() }
                } catch (e: ExecutionException) {
                    throw e.cause ?: e
                } finally {
                    pool.shutdownNow()
                }
                file.channel.force(true)
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "could not install the dictionary" }
            }
        }

        private fun unpackPart(packed: InputStream, out: FileChannel, from: Long, partSize: Int, last: Boolean) {
            var at = from
            val buffer = ByteArray(BUFFER)
            XZInputStream(BufferedInputStream(packed, BUFFER)).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    val bytes = ByteBuffer.wrap(buffer, 0, read)
                    while (bytes.hasRemaining()) at += out.write(bytes, at)
                }
            }
            val size = at - from
            check(if (last) size in 1..partSize else size == partSize.toLong()) { "a dictionary part unpacked to $size bytes" }
        }

        /** Each part holds a dictionary its size while it unpacks: as many at once as the cores and a quarter of the heap allow. */
        private fun unpackThreads(parts: Int, partSize: Int): Int {
            val runtime = Runtime.getRuntime()
            return minOf(parts, runtime.availableProcessors(), (runtime.maxMemory() / 4 / partSize).toInt()).coerceAtLeast(1)
        }

        private const val BUFFER = 1 shl 16

        private val PARENTHESES = Regex("\\([^)]*\\)")

        // Past this, an example word is too rare to help.
        private const val COMMON_RANK = 20_000
    }
}
