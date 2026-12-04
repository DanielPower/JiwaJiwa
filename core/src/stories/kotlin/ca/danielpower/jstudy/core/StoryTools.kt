package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

// The story tools: the app's stories put together from tools/stories, and
// what's worked out from them with the real dictionary, written next to them
// so neither the app nor anyone writing a story has to read every chapter.
// Not part of the app.
//
//   ./gradlew -PcoreOnly=true :core:stories
//
// writes each story's SUMMARY.md and what's left of the most common words
// and grammar (tools/stories/COVERAGE.md), and prints what's wrong with the
// stories (StoryCheck). StoryPathTest checks they're up to date. Needs the
// dictionary built first. To check the chapter you're writing:
//
//   ./gradlew -PcoreOnly=true :core:stories -Pchapter=new-housemate/through-the-wall
//
// What the app bundles isn't committed: the app build writes it
// (:core:storyAssets, StoryAssetsTool.kt). That's the path (path.json, put
// together by StorySource), the index of each chapter's words and grammar
// (needs.json, which the app reads in place of reading every chapter) and
// every chapter and grammar page split into words (read/, which the app shows),
// with each grammar page's Japanese outside its examples, where each
// grammar topic is used in the chapters (lines.json), and the sense the
// stories teach for words whose first sense isn't it (senses.json).

/**
 * Writes the stories' summaries and the coverage report for the repository
 * at the first argument, then says what's wrong with them: everything, or, given a
 * chapter as the second argument, all about that one.
 */
fun main(args: Array<String>) {
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    StoryTools.open(File(args[0])).use { tools ->
        for ((file, text) in tools.outputs()) file.writeText(text)
        println("Read ${tools.catalog.chapters.size} chapters; wrote ${tools.catalog.series.size} summaries and the coverage report")
        val check = StoryCheck(tools)
        val chapter = args.getOrNull(1)?.takeIf { it.isNotBlank() }
        when {
            chapter != null -> print(check.chapter(StoryCheck.pageId(chapter)))
            check.problems.isEmpty() -> println("No problems.")
            else -> println("Problems:\n" + check.problems.distinct().joinToString("\n"))
        }
    }
}

/** The dictionary the app is built with, read over JDBC, looking words up as the app does. */
class JdbcLexicon(private val conn: Connection) : Lexicon {
    override fun find(text: String, reading: String?): LexiconMatch? = find(text, reading, null)

    override fun find(text: String, reading: String?, wordClass: WordClass?): LexiconMatch? =
        bestHomograph(homographs(text), reading, wordClass) { id -> forms.getOrPut(id) { query("SELECT text FROM form WHERE word_id = ?", id.toString()) { getString(1) } } }

    override fun verbs(text: String): List<VerbEntry> = verbs.getOrPut(text) {
        verbEntries(query(VERBS_SQL, text) { SenseRow(getLong(1), getString(2), getInt(3) == 1, getString(4), getString(5), getString(6), getInt(7)) })
    }

    // The stories look the same words up thousands of times.
    private val homographCache = HashMap<String, List<Homograph>>()
    private val forms = HashMap<Long, List<String>>()
    private val verbs = HashMap<String, List<VerbEntry>>()

    private fun homographs(text: String) = homographCache.getOrPut(text) {
        query(HOMOGRAPHS_SQL, text) {
            val pos = getString(5).orEmpty().split('|').filter { it.isNotBlank() }.flatMap { arr -> Json.parseToJsonElement(arr).jsonArray.map { it.jsonPrimitive.content } }
            Homograph(getLong(1), getString(2), getInt(3), getInt(4), WordClass.of(pos))
        }
    }

    /** An entry's kana and JLPT level (0 for none). */
    data class Entry(val kana: String, val jlpt: Int)

    fun entry(id: Long): Entry? =
        query("SELECT kana, jlpt FROM word WHERE id = ?", id.toString()) { Entry(getString(1), getInt(2)) }.firstOrNull()

    /** An entry's spellings, kanji and kana, each with whether it's kana; empty for no such entry. */
    fun spellings(id: Long): List<Pair<String, Boolean>> =
        query("SELECT text, is_kana FROM form WHERE word_id = ? ORDER BY ord", id.toString()) { getString(1) to (getInt(2) == 1) }

    /** How many senses an entry has. */
    fun senseCount(id: Long): Int =
        query("SELECT COUNT(*) FROM sense WHERE word_id = ?", id.toString()) { getInt(1) }.first()

    /** An entry in a line of the StoryPathTest report: 来る/くる N5, with "kana" when it's usually written in kana. */
    fun describe(id: Long?): String = id?.let {
        query("SELECT COALESCE(kanji, kana), kana, jlpt, usually_kana FROM word WHERE id = ?", it.toString()) {
            "${getString(1)}/${getString(2)} N${getInt(3)}${if (getInt(4) == 1) " kana" else ""}"
        }.firstOrNull()
    }.orEmpty()

    /**
     * Entries written [text] a learner more likely means than [id], when [id]
     * isn't on the JLPT lists and they are, read differently: 弦 read つる, a
     * bowstring, where げん, a guitar string, is the N1 word.
     */
    fun likelier(text: String, id: Long): List<Homograph> {
        val all = homographs(text).distinctBy { it.id }
        val chosen = all.firstOrNull { it.id == id }?.takeIf { it.jlpt == 0 } ?: return emptyList()
        return all.filter { it.jlpt != 0 && Kana.toHiragana(it.kana) != Kana.toHiragana(chosen.kana) }
    }

    /** A word as the coverage report shows it: 言う (いう), its first meaning, and its JLPT level (0 for none). */
    data class Listed(val id: Long, val label: String, val gloss: String, val jlpt: Int)

    /**
     * The words ranked [top] or better in the frequency list the reader can
     * count, most frequent first. The list ranks spellings, so entries
     * written the same way share a rank (ん "yes" and ン "some"); each rank
     * keeps the entry the reader would pick for it ([bestHomograph]).
     * Particles and auxiliaries are left out, along with whatever shares
     * their rank (蛾 has が's): the reader treats them as grammar.
     */
    fun common(top: Int): List<Listed> = query(
        """SELECT w.id, w.kanji, w.kana, w.usually_kana, s.pos, s.gloss, w.jlpt, w.freq_rank FROM word w JOIN sense s ON s.word_id = w.id AND s.ord = 0
           WHERE w.freq_rank <= ? ORDER BY w.freq_rank, w.jlpt = 0, w.id""",
        top.toString(),
    ) {
        val kanji = getString(2)
        val kana = getString(3)
        val label = if (kanji == null || getInt(4) == 1) kana else "$kanji ($kana)"
        val pos = Json.parseToJsonElement(getString(5)).jsonArray.map { it.jsonPrimitive.content }
        val gloss = Json.parseToJsonElement(getString(6)).jsonArray.first().jsonPrimitive.content
        Triple(getInt(8), Listed(getLong(1), label, gloss, getInt(7)), pos.any { it == "prt" || it.startsWith("aux") || it == "cop" })
    }.groupBy { it.first }.values.filter { rank -> rank.none { it.third } }.map { it.first().second }

    private fun <T> query(sql: String, arg: String, row: ResultSet.() -> T): List<T> =
        conn.prepareStatement(sql).use { st ->
            st.setString(1, arg)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.row()) } }
        }
}

class StoryTools(val root: File, private val conn: Connection) : AutoCloseable {
    val lexicon = JdbcLexicon(conn)
    val reader = Reader(lexicon)

    /** path.json as tools/stories says it should be. Everything here is worked out from this, not the file. */
    val pathJson = StorySource.pathJson(root)
    val catalog = StoryPath.parse(pathJson)

    /** Every chapter and grammar page as the reader reads it, before the chapters' entry pins. */
    private val unpinned: Map<String, List<List<ReadingWord>>> by lazy {
        (catalog.chapters.map { it.second.story } + catalog.grammar.map { it.page }).associate { it.id to reader.read(it.body, it.readings, it.names) }
    }

    /**
     * A chapter's pin of the dictionary entry for a word: [found] are the entries the reader picks for [text] there,
     * unpinned, and [written] whether it's written there at all (as a word, or a name with no entry).
     */
    data class EntryPin(val page: String, val text: String, val id: Long, val found: Set<Long>, val written: Boolean)

    /** Every chapter's entry pins. StoryCheck says what's wrong with them. */
    val entryPins: List<EntryPin> by lazy {
        catalog.chapters.flatMap { (_, c) ->
            val words = unpinned.getValue(c.story.id).flatten()
            c.story.entries.map { (written, id) ->
                val pinned = words.filter { pinnable(it, written) }
                EntryPin(c.story.id, written, id, pinned.filter { it.kind == WordKind.WORD }.mapNotNull { it.wordId }.toSet(), pinned.isNotEmpty())
            }
        }
    }

    // A pin holds for its spelling in every story, so a word reads the same wherever it's met.
    private val entries: Map<String, Long> by lazy { entryPins.associate { it.text to it.id } }

    // A word in kana the tokenizer takes for a name (なつ as Natsu) can be pinned to the word it is.
    private fun pinnable(w: ReadingWord, written: String) =
        (w.kind == WordKind.WORD && (w.surface == written || w.lemma == written)) || (w.kind == WordKind.NAME && Kana.isKana(written) && w.surface == written)

    /** [paragraphs] with each word a chapter pins an entry for matched to that entry. */
    fun pinEntries(paragraphs: List<List<ReadingWord>>): List<List<ReadingWord>> =
        if (entries.isEmpty()) paragraphs
        else paragraphs.map { p -> p.map { w -> entries.entries.firstOrNull { pinnable(w, it.key) }?.let { w.copy(wordId = it.value, kind = WordKind.WORD) } ?: w } }

    /** Every chapter and grammar page, read: what the app shows (stories/read), by id. */
    val text: Map<String, List<List<ReadingWord>>> by lazy { unpinned.mapValues { pinEntries(it.value) } }

    /**
     * The Japanese in each grammar page's summary, notes and forms table, read
     * a run at a time ([Lessons.runs]) so it can be tapped, by the page's runs
     * id; and in each chapter's notes ([Lessons.noteRuns]), for their furigana.
     */
    val runs: Map<String, List<List<ReadingWord>>> by lazy {
        catalog.grammar.associate { t -> Lessons.runsId(t) to Lessons.runs(t).map { pinEntries(reader.read(it, emptyMap(), t.page.names)).flatten() } } +
            catalog.chapters.map { it.second.story }.filter { it.notes.isNotEmpty() }.associate { s ->
                Lessons.notesId(s) to Lessons.noteRuns(s).map { pinEntries(reader.read(it, s.readings, s.names)).flatten() }
            }
    }

    /** Each grammar topic's lines in the chapters (stories/lines.json). */
    val lines: Map<String, List<TopicLine>> by lazy { TopicLines.of(catalog) { text.getValue(it) } }

    /** Each chapter's needs, from how it reads. */
    val needs: Map<String, StepNeeds> by lazy {
        catalog.chapters.associate { (_, c) -> c.story.id to StoryPath.needs(c.story, text.getValue(c.story.id)) }
    }

    /** A chapter's pin of the sense it teaches for a word: [number] counts from 1, [words] are the entries written [text] in it. */
    data class SensePin(val page: String, val text: String, val number: Int, val words: Set<Long>)

    /** Every chapter's sense pins, with the words each names. StoryCheck says what's wrong with them. */
    val sensePins: List<SensePin> by lazy {
        catalog.chapters.flatMap { (_, c) ->
            val words = text.getValue(c.story.id).flatten().filter { it.kind == WordKind.WORD }
            c.story.senses.map { (written, number) ->
                SensePin(c.story.id, written, number, words.filter { it.surface == written || it.lemma == written }.mapNotNull { it.wordId }.toSet())
            }
        }
    }

    /**
     * The senses the stories teach, by word id, as the app reads them
     * (stories/senses.json): the index of each pinned sense, for pins
     * naming one word and a sense it has.
     */
    val senses: Map<Long, Int> by lazy {
        sensePins.filter { it.words.size == 1 && it.number in 1..lexicon.senseCount(it.words.single()) }
            // Chapters count senses from 1, as the word's page numbers them; the app indexes them from 0.
            .associate { it.words.single() to it.number - 1 }
    }

    private val bySeries = catalog.series.associateBy { it.id }
    private val seriesOf = catalog.series.flatMap { s -> s.chapters.map { it.story.id to s } }.toMap()

    /**
     * The chapters read before [series], in order: the stories it follows
     * (`after`), and the ones they follow. [missing] hears of an `after` that
     * names no story or chapter.
     */
    fun before(series: PathSeries, missing: (String) -> Unit = {}): List<Chapter> = series.after.flatMap { id ->
        bySeries[id]?.let { before(it, missing) + it.chapters }
            ?: seriesOf[id]?.let { s -> before(s, missing) + s.chapters.takeWhile { it.story.id != id } + s.chapters.first { it.story.id == id } }
            ?: emptyList<Chapter>().also { missing(id) }
    }.distinct()

    /** A chapter of a story read in order after the ones it follows, with what it adds. */
    data class Step(val chapter: Chapter, val own: Boolean, val needs: StepNeeds, val gap: StepGap, val words: Set<Long>, val grammar: Set<String>)

    /**
     * [series] read in order, after the stories it follows: each chapter, what
     * it has that's new by then, and the words and grammar known after it.
     */
    fun walk(series: PathSeries, missing: (String) -> Unit = {}): List<Step> {
        val words = LinkedHashSet<Long>()
        val grammar = LinkedHashSet<String>()
        return (before(series, missing) + series.chapters).map { c ->
            val n = needs.getValue(c.story.id)
            val gap = StoryPath.gap(n, { it in words }, grammar)
            words += n.words.mapNotNull { it.wordId }
            grammar += n.grammar + n.teaches
            Step(c, c in series.chapters, n, gap, words.toSet(), grammar.toSet())
        }
    }

    /** The chapters of the stories proper: the path, without the kana prologue, whose words aren't learned. */
    val pathChapters: List<Pair<PathSeries, Chapter>> by lazy { catalog.chapters.filter { !it.first.prologue } }

    /**
     * A chapter read in order with the kana it introduces ([StoryKana]); [late] are kana it lists that are in by then,
     * and [known] every kana in once it's read.
     */
    data class KanaStep(val chapter: Chapter, val own: Boolean, val introduces: List<String>, val late: List<String>, val known: Set<String>)

    /** [series] read in order after the stories it follows, from the kana prologue's kana, with what each chapter introduces. */
    fun kanaWalk(series: PathSeries): List<KanaStep> {
        val known = HashSet(StoryKana.prologue)
        return (before(series) + series.chapters).map { c ->
            val late = c.kana.filter { it in known }
            val introduces = (c.kana + StoryKana.inText(c.story.body)).distinct().filter { it !in known }
            known += introduces
            KanaStep(c, c in series.chapters, introduces, late, known.toSet())
        }
    }

    /** The kana each chapter introduces, read in its own story (stories/kana.json). */
    val kana: Map<String, List<String>> by lazy {
        catalog.series.flatMap { s -> kanaWalk(s).filter { it.own }.map { it.chapter.story.id to it.introduces } }.toMap()
    }

    /** Each word, as the stories first write it in its dictionary form: the prologue's kana only where no story has it. */
    private val lemmas: Map<Long, String> by lazy {
        val out = HashMap<Long, String>()
        for ((_, c) in pathChapters + catalog.chapters) for (w in needs.getValue(c.story.id).words) w.wordId?.let { out.putIfAbsent(it, w.lemma) }
        out
    }

    /** What a story's SUMMARY.md says: enough to write its next chapter without reading the rest. */
    fun summary(series: PathSeries): String = buildString {
        fun word(w: StepWord) = w.wordId?.let(lexicon::entry)?.let { e ->
            if (Kana.isKana(w.lemma)) "${w.lemma} (${level(e.jlpt)})" else "${w.lemma} (${e.kana}, ${level(e.jlpt)})"
        } ?: "${w.lemma} (no entry)"
        val steps = walk(series)
        val own = steps.filter { it.own }
        appendLine("# ${series.title}")
        appendLine()
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories` from the chapter files here. Don't edit it by hand.")
        appendLine()
        appendLine(series.blurb)
        appendLine()
        appendLine("- Id `${series.id}`, ${series.chapters.size} chapter${if (series.chapters.size == 1) "" else "s"}.")
        if (series.after.isNotEmpty()) {
            appendLine("- Follows ${series.after.joinToString { id -> bySeries[id]?.let { "${it.title} (`$id`)" } ?: "`$id`" }}.")
        }
        if (series.side) appendLine("- A side story: it has nothing new to learn, no new words and no grammar topic.")
        if (series.prologue) appendLine("- A prologue for learners new to kana: chapter n teaches the kana course's nth set. Its words aren't learned, and no story depends on it.")
        // Someone introduced again later keeps their first chapter and takes the later description.
        val met = (before(series) + series.chapters).flatMap { c -> c.meets.map { c to it } }
            .groupBy { it.second.name }.values.map { it.first().first to it.last().second }
        if (met.isNotEmpty()) {
            appendLine()
            appendLine("## Cast")
            appendLine()
            appendLine("Everyone met by the end, in the chapter that introduces them.")
            appendLine()
            for ((c, m) in met) appendLine("- **${m.name}** (`${c.story.id}`): ${m.about}")
        }
        appendLine()
        appendLine("## Chapters")
        for (s in own) {
            val c = s.chapter
            appendLine()
            appendLine("### ${c.number}. ${c.story.title} (`${c.story.id}`)")
            appendLine()
            appendLine(c.plot)
            appendLine()
            val topic = catalog.topic(c.topic)
            appendLine("- ${s.needs.running} words; ${s.gap.words.size} new of ${s.gap.allowance} allowed.")
            if (topic != null) appendLine("- Teaches ${topic.title} (`${topic.id}`).")
            if (s.gap.words.isNotEmpty()) appendLine("- New: ${s.gap.words.joinToString(", ", transform = ::word)}.")
            kana[c.story.id]?.takeIf { it.isNotEmpty() }?.let { appendLine("- New kana: ${it.joinToString(" ")}.") }
        }
        val last = steps.last()
        appendLine()
        appendLine("## Known at the end")
        appendLine()
        appendLine("Read in order after the stories it follows, a reader knows these by the end of the last chapter.")
        appendLine()
        // In the order they're met.
        val grammar = last.grammar.map { p -> catalog.topicOf(p)?.let { "${it.title} (`${it.id}`)" } ?: "`$p`" }.distinct()
        appendLine("Grammar: ${grammar.joinToString(", ")}.")
        appendLine()
        appendLine("${last.words.size} words: ${last.words.joinToString(" ") { lemmas[it] ?: it.toString() }}")
    }

    /**
     * COVERAGE.md: how much of the most common Japanese the stories cover,
     * and what's left, to pick new words and grammar from. A word counts once
     * a chapter uses it, and a grammar point once a chapter uses it or teaches
     * its topic. Words go by how common they are; JLPT levels are only a hint.
     */
    fun coverage(): String = buildString {
        // The prologue's words aren't learned there, so they're left for the stories to cover.
        val path = pathChapters.map { needs.getValue(it.second.story.id) }
        val used = path.flatMap { n -> n.words.mapNotNull { it.wordId } }.toSet()
        val grammar = path.flatMap { it.grammar + it.teaches }.toSet()
        val common = lexicon.common(COMMON)
        val left = common.filter { it.id !in used }
        appendLine("# What's left to cover")
        appendLine()
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories` from the stories. Don't edit it by hand.")
        appendLine()
        appendLine("What the stories cover so far, and what's left to bring in: pick a chapter's new words and grammar from here. A word counts once any chapter uses it, and a grammar point once a chapter uses it or teaches its topic.")
        appendLine()
        appendLine("The stories use ${used.size} words, ${common.size - left.size} of them among the ${"%,d".format(COMMON)} most common (Jiten's frequency list, from anime, drama, novels, manga and games).")
        appendLine()
        appendLine("## Kana read as one word")
        appendLine()
        appendLine("Runs of hiragana the tokenizer splits that the reader reads as one noun (see `Reader.kanaNouns`), with the pieces it split them into and the pages that use them. Check a new one here is the word the text means.")
        appendLine()
        val pages = unpinned
        if (reader.joins.isEmpty()) appendLine("None yet.")
        for ((word, pieces) in reader.joins) {
            val on = pages.filterValues { p -> p.any { line -> line.any { it.surface == word } } }.keys
            appendLine("- $word ($pieces): ${on.joinToString(", ") { "`$it`" }.ifEmpty { "only in a lesson's notes or lines" }}")
        }
        appendLine()
        appendLine("## Words left")
        appendLine()
        appendLine("The most common words the stories don't use yet, most common first, with their first meaning and their JLPT level as a rough guide. The list ranks spellings, so a few are grammar the reader handles itself (だろう), or a rarer word written the same way as a common one (ところ as a yam).")
        for ((i, chunk) in left.chunked(50).withIndex()) {
            appendLine()
            appendLine("${i * 50 + 1}–${i * 50 + chunk.size}: " + chunk.joinToString(" · ") { w: JdbcLexicon.Listed ->
                w.label + (if (w.jlpt > 0) " N${w.jlpt}" else "") + " " + w.gloss
            })
        }
        appendLine()
        appendLine("## Grammar left")
        appendLine()
        appendLine("The grammar points the reader knows that the stories don't use yet, by JLPT level as a rough guide. A chapter can only use a point once a topic in grammar.json has it; the ones in a topic already name it.")
        for ((level, points) in grammarPoints().filter { it.inText && it.id !in grammar }.groupBy { it.level }.toSortedMap(reverseOrder())) {
            appendLine()
            appendLine("### N$level")
            appendLine()
            for (p in points) {
                val topic = catalog.topicOf(p.id)?.let { " (topic `${it.id}`)" }.orEmpty()
                appendLine("- `${p.id}` ${p.pattern}: ${p.meaning}$topic")
            }
        }
    }

    /** Every file the tools write, with what goes in it. */
    fun outputs(): Map<File, String> =
        mapOf(File(root, "tools/stories/COVERAGE.md") to coverage()) +
            catalog.series.associate { File(root, "tools/stories/series/${it.id}/SUMMARY.md") to summary(it) }

    override fun close() = conn.close()

    companion object {
        fun dictionary(root: File) = File(root, "app/src/main/assets/databases/dictionary.db")

        fun open(root: File): StoryTools {
            val db = dictionary(root)
            check(db.exists()) { "Build the dictionary first: python3 tools/dictionary/build_dictionary.py" }
            return StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}"))
        }

        private fun level(jlpt: Int) = if (jlpt == 0) "not JLPT" else "N$jlpt"

        /** How far down the frequency list the coverage report looks. */
        private const val COMMON = 3000
    }
}
