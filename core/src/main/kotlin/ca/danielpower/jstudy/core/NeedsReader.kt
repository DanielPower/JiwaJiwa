package ca.danielpower.jstudy.core

/**
 * Reads stories/needs.json ([StoryPath.writeNeeds]) straight into each chapter's fields, without
 * building a tree of JSON objects first: the file grows with every chapter, and the app reads it all
 * before Home shows, where a general parser took most of the time (#710). It reads any JSON, but
 * keeps only the fields needs.json has. Each word is the same [StepWord] in every chapter that has it.
 */
internal class NeedsReader(private val s: String) {
    /** One chapter's fields as written. */
    class Raw(var running: Int = 0, var grammar: List<String> = emptyList(), var brings: List<String> = emptyList(), var leads: String = "", var words: List<StepWord> = emptyList())

    private var i = 0

    // Each word's dictionary form by id, where a chapter's words give only the id ([StoryPath.writeNeeds]).
    private var lemmas: Map<Long, String> = emptyMap()
    private val bare = ArrayList<Pair<MutableList<StepWord>, Int>>()
    private val shared = HashMap<Long, StepWord>()

    /** Every chapter's fields, by id. */
    fun read(): Map<String, Raw> {
        val out = HashMap<String, Raw>()
        // A file cut short runs off the end, which the scanner doesn't check for at every step.
        try {
            obj { id ->
                if (id == StoryPath.LEMMAS) lemmas = HashMap<Long, String>().apply { obj { put(it.toLong(), string()) } }
                else out[id] = chapter()
            }
            ws()
            if (i < s.length) fail()
        } catch (e: IndexOutOfBoundsException) {
            throw IllegalArgumentException("stories/needs.json is cut short", e)
        } catch (e: NumberFormatException) {
            throw IllegalArgumentException("stories/needs.json isn't as written: at $i", e)
        }
        // The table may come after the chapters, so the ids alone are filled in once it's read.
        for ((words, at) in bare) {
            val w = words[at]
            words[at] = StepWord(w.wordId, lemmas[w.wordId] ?: throw IllegalArgumentException("stories/needs.json has no form for ${w.wordId}"))
        }
        return out
    }

    private fun chapter(): Raw {
        val raw = Raw()
        obj { key ->
            when (key) {
                "running" -> raw.running = number().toInt()
                "grammar" -> raw.grammar = strings()
                "brings" -> raw.brings = strings()
                "leads" -> raw.leads = string()
                "words" -> raw.words = ArrayList<StepWord>().also { words ->
                    array {
                        when (peek()) {
                            '[' -> words.add(word())
                            '"' -> words.add(StepWord(null, string()))
                            else -> {
                                val id = number()
                                words.add(lemmas[id]?.let { shared.getOrPut(id) { StepWord(id, it) } } ?: StepWord(id, "").also { bare += words to words.size })
                            }
                        }
                    }
                }
                else -> skip()
            }
        }
        return raw
    }

    // A word is its entry id and dictionary form, or just the form when it has no entry.
    private fun word(): StepWord {
        var id: Long? = null
        var lemma = ""
        var n = 0
        array {
            if (peek() == '"') lemma = string() else id = number()
            n++
        }
        return StepWord(id.takeIf { n == 2 }, lemma)
    }

    private fun strings(): List<String> = buildList { array { add(string()) } }

    private inline fun obj(entry: (String) -> Unit) {
        expect('{')
        if (peek() == '}') { i++; return }
        while (true) {
            val key = string()
            expect(':')
            entry(key)
            when (next()) {
                ',' -> continue
                '}' -> return
                else -> fail()
            }
        }
    }

    private inline fun array(item: () -> Unit) {
        expect('[')
        if (peek() == ']') { i++; return }
        while (true) {
            item()
            when (next()) {
                ',' -> continue
                ']' -> return
                else -> fail()
            }
        }
    }

    private fun string(): String {
        expect('"')
        val start = i
        while (true) {
            val c = s[i]
            if (c == '"') return s.substring(start, i).also { i++ }
            if (c == '\\') break
            i++
        }
        // Escapes are rare: build it a character at a time from here.
        val b = StringBuilder().append(s, start, i)
        while (true) {
            val c = s[i++]
            when (c) {
                '"' -> return b.toString()
                '\\' -> when (val e = s[i++]) {
                    'n' -> b.append('\n')
                    't' -> b.append('\t')
                    'r' -> b.append('\r')
                    'b' -> b.append('\b')
                    'f' -> b.append('\u000c')
                    'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> b.append(e)
                }
                else -> b.append(c)
            }
        }
    }

    private fun number(): Long {
        ws()
        val start = i
        if (s[i] == '-') i++
        while (i < s.length && s[i].isDigit()) i++
        return s.substring(start, i).toLong()
    }

    // Any value, for a field needs.json doesn't use.
    private fun skip() {
        when (peek()) {
            '{' -> obj { skip() }
            '[' -> array { skip() }
            '"' -> string()
            else -> { ws(); while (i < s.length && s[i] !in ",}] \n\r\t") i++ }
        }
    }

    private fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
    private fun peek(): Char { ws(); return s[i] }
    private fun next(): Char { ws(); return s[i++] }
    private fun expect(c: Char) { if (next() != c) fail() }
    private fun fail(): Nothing = throw IllegalArgumentException("stories/needs.json isn't as written: at ${i - 1}")
}
