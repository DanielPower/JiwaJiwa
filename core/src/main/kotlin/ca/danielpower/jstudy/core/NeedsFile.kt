package ca.danielpower.jstudy.core

import java.io.ByteArrayOutputStream

/**
 * stories/needs.bin: each chapter's needs ([StepNeeds]) as the story tools work them out, in a form the app
 * reads in a few milliseconds as it starts. It reads the whole file before Home shows, and the file grows with
 * every chapter: as JSON, reading it was most of the wait for Home at 2.5 times the stories (#710, #980).
 *
 * Every string (chapter ids, grammar points, word forms, lead lines) is written once in a table, and every word
 * (its entry id and dictionary form) once in another; a chapter is numbers into those tables, each an unsigned
 * varint. Read back, each word is one [StepWord] however many chapters have it, and a chapter's words are a
 * view of the word table ([TableWords]), so [StoryPath.newWords] can look each word up once ([KnownWords]).
 */
object NeedsFile {
    private val MAGIC = byteArrayOf('J'.code.toByte(), 'W'.code.toByte(), 'N'.code.toByte(), 1)

    /** [needs] as needs.bin, chapters in their order. */
    fun write(needs: Map<String, StepNeeds>): ByteArray {
        val strings = LinkedHashMap<String, Int>().apply { put("", 0) }
        fun string(s: String) = strings.getOrPut(s) { strings.size }
        val words = LinkedHashMap<StepWord, Int>()
        val chapters = needs.map { (id, n) ->
            listOf(string(id), n.running, n.grammar.size) + n.grammar.sorted().map(::string) +
                n.brings.size + n.brings.map(::string) + string(n.packedLeads) +
                n.words.size + n.words.map { w -> words.getOrPut(w) { words.size } }
        }
        val table = words.keys.map { w -> (w.wordId?.let { it + 1 } ?: 0L) to string(w.lemma) }
        val out = ByteArrayOutputStream()
        fun varint(value: Long) {
            require(value >= 0) { "needs.bin writes no negative numbers: $value" }
            var v = value
            while (v >= 0x80) {
                out.write(((v and 0x7f) or 0x80).toInt())
                v = v ushr 7
            }
            out.write(v.toInt())
        }
        out.write(MAGIC)
        varint(strings.size.toLong())
        for (s in strings.keys) {
            val bytes = s.encodeToByteArray()
            varint(bytes.size.toLong())
            out.write(bytes)
        }
        varint(table.size.toLong())
        for ((id, lemma) in table) {
            varint(id)
            varint(lemma.toLong())
        }
        varint(chapters.size.toLong())
        for (c in chapters) for (n in c) varint(n.toLong())
        return out.toByteArray()
    }

    /** One chapter as written, by its id; [teaches] comes from the catalog ([StoryPath.parseNeeds]). */
    class Chapter(val running: Int, val grammar: Set<String>, val brings: List<String>, val leads: String, val words: List<StepWord>)

    /** Every chapter [write] wrote, by id. A file cut short or not as written fails with [IllegalArgumentException]. */
    fun read(bytes: ByteArray): Map<String, Chapter> = Reader(bytes).read()

    private class Reader(private val b: ByteArray) {
        private var i = 0

        fun read(): Map<String, Chapter> {
            try {
                for (m in MAGIC) if (b[i++] != m) fail()
                val strings = Array(size()) {
                    val n = count()
                    if (i + n > b.size) fail()
                    String(b, i, n, Charsets.UTF_8).also { i += n }
                }
                fun string() = strings[count()]
                val table = WordTable(Array(size()) { long().let { id -> StepWord(if (id == 0L) null else id - 1, string()) } })
                val out = HashMap<String, Chapter>()
                repeat(size()) {
                    val id = string()
                    val running = count()
                    val grammar = Array(size()) { string() }.toSet()
                    val brings = List(size()) { string() }
                    val leads = string()
                    val at = IntArray(size()) { count().also { if (it >= table.size) fail() } }
                    out[id] = Chapter(running, grammar, brings, leads, TableWords(table, at))
                }
                if (i != b.size) fail()
                return out
            } catch (e: IndexOutOfBoundsException) {
                throw IllegalArgumentException("stories/needs.bin is cut short or isn't as written: at $i", e)
            }
        }

        private fun long(): Long {
            var shift = 0
            var v = 0L
            while (true) {
                val byte = b[i++].toInt()
                v = v or ((byte and 0x7f).toLong() shl shift)
                if (byte and 0x80 == 0) return v
                shift += 7
                if (shift > 63) fail()
            }
        }

        private fun count(): Int = long().also { if (it > Int.MAX_VALUE) fail() }.toInt()

        // How many of something follow, each at least a byte: never more than the bytes left, so a broken file can't ask for a huge array.
        private fun size(): Int = count().also { if (it > b.size - i) fail() }

        private fun fail(): Nothing = throw IllegalArgumentException("stories/needs.bin isn't as written: at $i")
    }
}

/** Every word needs.bin has, each once ([NeedsFile]). */
class WordTable(private val words: Array<StepWord>) {
    val size get() = words.size
    operator fun get(i: Int) = words[i]
}

/** A chapter's words as needs.bin has them: places in its [table], in order. A list like any other. */
class TableWords(val table: WordTable, private val at: IntArray) : AbstractList<StepWord>(), RandomAccess {
    override val size get() = at.size
    override fun get(index: Int) = table[at[index]]

    /** The words [known] doesn't know, in order, each looked up in its table once for every chapter. */
    fun unknown(known: KnownWords): List<StepWord> {
        val k = known.of(table)
        val out = ArrayList<StepWord>()
        for (w in at) if (!k[w]) out += table[w]
        return out
    }
}

/**
 * [isKnown], remembering what it said for each word of a [WordTable]: the path works out every chapter's gap,
 * and the same few thousand words come up again in chapter after chapter (#980). For one thread, as one path build is.
 */
class KnownWords(private val isKnown: (Long) -> Boolean) : (Long) -> Boolean {
    private var table: WordTable? = null
    private var known = BooleanArray(0)

    override fun invoke(id: Long) = isKnown(id)

    /** For each word of [table], by its place there, whether it's known: a word with no entry never is. */
    fun of(table: WordTable): BooleanArray {
        if (this.table !== table) {
            known = BooleanArray(table.size) { table[it].wordId?.let(isKnown) == true }
            this.table = table
        }
        return known
    }
}
