package ca.danielpower.jstudy.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.AssetManager
import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.Kanji
import ca.danielpower.jstudy.core.StorySenses
import org.json.JSONArray
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One piece of a spelling: base text and the reading above it (null for kana). */
data class FuriganaSegment(val base: String, val ruby: String?)

data class Sense(val partsOfSpeech: List<String>, val glosses: List<String>, val info: String?)

data class Word(
    val id: Long,
    val kanji: String?,
    val kana: String,
    val usuallyKana: Boolean,
    val furigana: List<FuriganaSegment>?,
    /** 5 to 1, or 0 for a word that isn't on the JLPT lists. */
    val jlpt: Int,
    val senses: List<Sense>,
    /** Which of [senses] the stories teach, when they pin one (stories/senses.json); null for the first. */
    val storySenseIndex: Int? = null,
) {
    /**
     * The sense the stories teach: the one a chapter pins (うまい, delicious,
     * not skillful), else the first. Null only for a word with no senses.
     */
    val storySense: Sense? get() = storySenseIndex?.let(senses::getOrNull) ?: senses.firstOrNull()

    /**
     * Every sense with its place on the word page (from 0), the story's first:
     * the reader leads with the meaning the chapter uses, numbered as the
     * word page numbers it, so the two never disagree.
     */
    val sensesStoryFirst: List<IndexedValue<Sense>> get() {
        val all = senses.withIndex().toList()
        val pinned = storySenseIndex?.takeIf { it in senses.indices } ?: return all
        return listOf(all[pinned]) + all.filterIndexed { i, _ -> i != pinned }
    }

    /**
     * The reader pane's senses, at most [limit], each with its word-page
     * number (from 0) or null for none. A story sense that isn't the first
     * leads with no number, since a leading "2." reads as a missing 1; the
     * rest keep the word page's numbers. A single sense has no number.
     */
    fun paneSenses(limit: Int = 3): List<Pair<Int?, Sense>> {
        val lead = storySenseIndex?.takeIf { it in senses.indices && it != 0 }
        return sensesStoryFirst.take(limit).map { (i, sense) ->
            (if (senses.size < 2 || i == lead) null else i) to sense
        }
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
    /** The first sense. */
    val gloss: String,
    val jlpt: Int,
    /** The sense the stories teach, when a chapter pins one other than the first. */
    val storyGloss: String? = null,
)

/** "N5" to "N1", or "Other" for a word that isn't on the JLPT lists. */
fun levelLabel(jlpt: Int) = if (jlpt in 1..5) "N$jlpt" else "Other"

/**
 * The read-only word database built by tools/dictionary and shipped in the
 * APK. It is copied to app storage when it's installed and whenever an
 * update brings a different dictionary, not on every app update (#317).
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
) {
    private constructor(context: Context, version: String) : this(install(context, version), version, context.assets)
    constructor(context: Context) : this(context, identity(context))

    fun word(id: Long): Word? = words(listOf(id))[id]

    /** The sense the stories teach for words whose first sense isn't it, by word id; empty if the build has none. */
    private val storySenses: Map<Long, Int> by lazy {
        pinnedSenses ?: runCatching { StorySenses.parse(assets.open("stories/senses.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap())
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
                    found[id] = Word(
                        id = id,
                        kanji = if (c.isNull(1)) null else c.getString(1),
                        kana = c.getString(2),
                        usuallyKana = c.getInt(3) != 0,
                        furigana = if (c.isNull(4)) null else parseFurigana(c.getString(4)),
                        jlpt = c.getInt(5),
                        senses = senses[id].orEmpty(),
                        storySenseIndex = storySenses[id],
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
                    val kana = c.getString(2)
                    val showsKanji = kanji != null && c.getInt(3) == 0 && c.getInt(4) != 0
                    add(
                        Entry(
                            id = c.getLong(0),
                            display = if (showsKanji) kanji!! else kana,
                            secondary = if (showsKanji) kana else kanji,
                            gloss = c.getString(6)?.let { strings(it).joinToString("; ") }.orEmpty(),
                            jlpt = c.getInt(5),
                        ),
                    )
                }
            }
        }.let(::withStoryGlosses)

    /** Each row's [Entry.storyGloss], for words a chapter pins to a sense other than the first (#363). */
    private fun withStoryGlosses(rows: List<Entry>): List<Entry> {
        val pinned = rows.mapNotNull { row -> storySenses[row.id]?.takeIf { it > 0 }?.let { row.id to it } }.toMap()
        if (pinned.isEmpty()) return rows
        val glosses = HashMap<Long, String>()
        for (chunk in pinned.keys.chunked(500)) {
            db.rawQuery("SELECT word_id, ord, gloss FROM sense WHERE word_id IN (${chunk.joinToString(",")})", null).use { c ->
                while (c.moveToNext()) {
                    if (pinned[c.getLong(0)] == c.getInt(1)) glosses[c.getLong(0)] = strings(c.getString(2)).joinToString("; ")
                }
            }
        }
        return rows.map { row -> glosses[row.id]?.let { row.copy(storyGloss = it) } ?: row }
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

        /** Copies the bundled database to app storage unless the copy there is already this one, and opens it. */
        private fun install(context: Context, identity: String): SQLiteDatabase {
            val target = context.getDatabasePath(NAME)
            val prefs = context.getSharedPreferences("dictionary", Context.MODE_PRIVATE)
            copyIfChanged(target, prefs, identity) { copyFromAssets(context, it) }
            return SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
        }

        /**
         * Runs [copy] to [target] when it's missing or holds another dictionary
         * than [identity], and says whether it did. Installs from before #317
         * kept the app's update time ("copied_for") instead, so they copy once.
         */
        internal fun copyIfChanged(target: File, prefs: SharedPreferences, identity: String, copy: (File) -> Unit): Boolean {
            if (target.exists() && prefs.getString(COPIED, null) == identity) return false
            copy(target)
            prefs.edit().putString(COPIED, identity).remove("copied_for").apply()
            return true
        }

        private const val COPIED = "copied_version"

        private fun copyFromAssets(context: Context, target: File) {
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            context.assets.open("databases/$NAME").use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                check(tmp.renameTo(target)) { "could not install the dictionary" }
            }
        }

        private val PARENTHESES = Regex("\\([^)]*\\)")

        // Past this, an example word is too rare to help.
        private const val COMMON_RANK = 20_000
    }
}
