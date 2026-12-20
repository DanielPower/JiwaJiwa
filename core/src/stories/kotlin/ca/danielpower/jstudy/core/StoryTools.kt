package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

// The story tools: the app's stories put together from tools/stories, and
// what's worked out from them with the real dictionary, so neither the app
// nor anyone writing a story has to read every chapter. Not part of the app.
//
//   ./gradlew -PcoreOnly=true :core:stories
//
// writes each story's summary and what's left of the most common words and
// grammar (core/build/reports/stories/<story>.md and coverage.md), and prints
// what's wrong with the stories (StoryCheck). The reports aren't committed
// (#742); CI publishes main's to the generated-docs branch. Needs the
// dictionary built first. To check the chapter you're writing:
//
//   ./gradlew -PcoreOnly=true :core:stories -Pchapter=new-housemate/through-the-wall
//
// What the app bundles isn't committed: the app build writes it
// (:core:storyAssets, StoryAssetsTool.kt). That's the path (path.json, put
// together by StorySource, as an index, with each story's chapters' text in
// text/, which the app reads only when one opens: StoryPath.split), the index of each chapter's words and grammar
// (needs.bin, which the app reads in place of reading every chapter) and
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
        val reports = StoryTools.reports(File(args[0]))
        // Emptied first, so a story that's gone leaves no summary behind.
        reports.deleteRecursively()
        reports.mkdirs()
        for ((file, text) in tools.outputs()) file.writeText(text)
        println("Read ${tools.catalog.chapters.size} chapters; wrote ${tools.catalog.series.size} summaries and the coverage report to ${reports.relativeTo(File(args[0]))}")
        val started = System.nanoTime()
        val check = StoryCheck(tools)
        println("Checked them in %.1f s".format((System.nanoTime() - started) / 1e9))
        val chapter = args.getOrNull(1)?.takeIf { it.isNotBlank() }
        // The line each lesson opens with, for a once-over: the shortest line can give its chapter away.
        val leads = File(args[0], "core/build/reports/lead-lines.md")
        leads.parentFile.mkdirs()
        leads.writeText(tools.leadReport())
        // Where each topic goes quiet, so a story can bring it back on purpose.
        val gaps = File(args[0], "core/build/reports/grammar-gaps.md")
        gaps.writeText(check.gapMarkdown())
        // Each library story's start, what it assumes and its room under the allowance (#684).
        val library = File(args[0], "core/build/reports/library.md")
        library.writeText(check.libraryMarkdown())
        // English saying more than its Japanese, to read through (#2106): never a problem or a warning.
        val extra = EnglishExtra.of(tools)
        val extraReport = File(args[0], "core/build/reports/english-extra.md")
        extraReport.writeText(EnglishExtra.report(extra))
        when {
            chapter != null -> {
                print(check.chapter(StoryCheck.pageId(chapter)))
                val own = extra.filter { it.line.chapter == StoryCheck.pageId(chapter) }
                if (own.isNotEmpty()) println("English that may say more than the Japanese:\n" + own.joinToString("\n") { "  line ${it.line.number} ${it.signal} ${it.detail}: ${it.line.japanese} ${it.line.english}" })
            }
            else -> {
                if (check.warnings.isNotEmpty()) println("Warnings:\n" + check.warnings.distinct().joinToString("\n"))
                // The long chapters, worst first, as a count to watch fall as they're split (#1747).
                val long = check.minutes.filterValues { it > ChapterTime.LONG_MINUTES }.entries.sortedByDescending { it.value }
                if (long.isNotEmpty()) println("%d foundation chapters over %.0f minutes at a beginner's pace; the longest: %s".format(long.size, ChapterTime.LONG_MINUTES, long.take(5).joinToString { "%s (%.1f)".format(it.key, it.value) }))
                println("Each lesson's lead line, to look over: ${leads.relativeTo(File(args[0]))}")
                println("Where each topic goes quiet: ${gaps.relativeTo(File(args[0]))}")
                println("Each library story's start and room to spare: ${library.relativeTo(File(args[0]))}")
                println("%d lines whose English may say more than the Japanese: %s".format(extra.distinctBy { it.line }.size, extraReport.relativeTo(File(args[0]))))
                println("Tightest main-line chapters, read with no side or library story:\n" + check.tightestMainLine().joinToString("\n") { "  $it" })
                if (check.problems.isEmpty()) println("No problems.")
                else println("Problems:\n" + check.problems.distinct().joinToString("\n"))
            }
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

    /** What [StoryReadings.of] needs of an entry: its kanji spelling, its kana and every kana spelling. */
    fun readingEntry(id: Long): StoryReadings.Entry? =
        query("SELECT kanji, kana FROM word WHERE id = ?", id.toString()) { getString(1) to getString(2) }.firstOrNull()?.let { (kanji, kana) ->
            StoryReadings.Entry(kanji, kana, spellings(id).filter { it.second }.map { it.first })
        }

    /** An entry's spellings, kanji and kana, each with whether it's kana; empty for no such entry. */
    fun spellings(id: Long): List<Pair<String, Boolean>> =
        query("SELECT text, is_kana FROM form WHERE word_id = ? ORDER BY ord", id.toString()) { getString(1) to (getInt(2) == 1) }

    /**
     * The most common N5 words, whose count opens gated grammar ([StoryPath.GATE]): JLPT N5 by the
     * levels the app reads (its dictionary's `levels()`), ranked [top] or better in the frequency
     * list. By id, smallest first.
     */
    fun commonN5(top: Int): List<Long> =
        query("SELECT id FROM word WHERE jlpt = 5 AND freq_rank <= ? ORDER BY id", top.toString()) { getLong(1) }

    /** An entry as the coverage chart counts it ([Coverage]): its JLPT level (0 for none) and whether it's ranked [Coverage.COMMON] or better. */
    data class Counted(val id: Long, val jlpt: Int, val common: Boolean)

    /** Every entry, as [Counted]. */
    fun coverageWords(): List<Counted> =
        query("SELECT id, jlpt, freq_rank IS NOT NULL AND freq_rank <= ? FROM word", Coverage.COMMON.toString()) { Counted(getLong(1), getInt(2), getInt(3) == 1) }

    /** Every word of JLPT [level] (5 for N5), by id: what a reading level fills in. */
    fun levelWords(level: Int): List<Long> =
        query("SELECT id FROM word WHERE jlpt = ? ORDER BY id", level.toString()) { getLong(1) }

    /** Each of an entry's senses' glosses, in order. */
    override fun senseGlosses(id: Long): List<List<String>> =
        query("SELECT gloss FROM sense WHERE word_id = ? ORDER BY ord", id.toString()) {
            Json.parseToJsonElement(getString(1)).jsonArray.map { it.jsonPrimitive.content }
        }

    override fun archaic(id: Long): Boolean = archaicIds.getOrPut(id) {
        query("SELECT misc FROM sense WHERE word_id = ?", id.toString()) { Json.parseToJsonElement(getString(1)).jsonArray.any { it.jsonPrimitive.content == "arch" } }
            .let { it.isNotEmpty() && it.all { arch -> arch } }
    }

    private val archaicIds = HashMap<Long, Boolean>()

    /** The spelling the app heads an entry with (its `Word.display`): its kanji, unless it's usually kana or has no furigana. */
    fun display(id: Long): String? =
        query("SELECT kanji, kana, usually_kana, furigana IS NOT NULL FROM word WHERE id = ?", id.toString()) {
            getString(1)?.takeIf { getInt(3) == 0 && getInt(4) != 0 } ?: getString(2)
        }.firstOrNull()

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

    /** path.json as tools/stories says it should be. Everything here is worked out from this, not the file. */
    val pathJson = StorySource.pathJson(root)
    val catalog = StoryPath.parse(pathJson)

    /** Each pinned entry's spellings: a pin holds for the word written in kana too, in any form. */
    private val pinnedSpellings: Map<Long, List<Pair<String, Boolean>>> by lazy {
        catalog.chapters.flatMap { it.second.story.entries.values }.distinct().associateWith { lexicon.spellings(it) }
    }

    private fun pinnedKana(id: Long) = pinnedSpellings[id].orEmpty().filter { it.second }.map { Kana.toHiragana(it.first) }

    // The reader keeps a pinned word in kana whole where the tokenizer splits it (なく・なった).
    val reader by lazy { Reader(lexicon, pinnedSpellings.keys.flatMap(::pinnedKana).toSet()) }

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
                val pinned = words.filter { pinnable(it, written, id) }
                EntryPin(c.story.id, written, id, pinned.filter { it.kind == WordKind.WORD }.mapNotNull { it.wordId }.toSet(), pinned.isNotEmpty())
            }
        }
    }

    // A pin holds for its spelling in every story, so a word reads the same wherever it's met.
    private val entries: Map<String, Long> by lazy { entryPins.associate { it.text to it.id } }

    /**
     * Whether a pin of entry [id] written [written] holds for [w]: the word written that way, or its
     * dictionary form is; or, when [id] is spelled [written], the word written in kana in any form
     * (なくなった for a pin of 無くなる). A word in kana the tokenizer takes for a name (なつ as Natsu)
     * can be pinned to the word it is.
     */
    fun pinnable(w: ReadingWord, written: String, id: Long) =
        (w.kind == WordKind.WORD && (w.surface == written || w.lemma == written)) ||
            (w.kind == WordKind.WORD && Kana.isKana(w.surface) && pinnedSpellings[id].orEmpty().any { it.first == written } && Kana.toHiragana(w.lemma) in pinnedKana(id)) ||
            (w.kind == WordKind.NAME && Kana.isKana(written) && w.surface == written)

    /** [paragraphs] with each word a chapter pins an entry for matched to that entry. */
    fun pinEntries(paragraphs: List<List<ReadingWord>>): List<List<ReadingWord>> =
        if (entries.isEmpty()) paragraphs
        else paragraphs.map { p -> p.map { w -> entries.entries.firstOrNull { pinnable(w, it.key, it.value) }?.let { w.copy(wordId = it.value, kind = WordKind.WORD) } ?: w } }

    /** Every chapter and grammar page, read, before the lines' sense pins. */
    private val entryPinned: Map<String, List<List<ReadingWord>>> by lazy { unpinned.mapValues { pinEntries(it.value) } }

    /**
     * A line's pin of the sense one word on it means (#888, [StorySource.LinePin]), placed: [uses] are the
     * word's uses on the line that it covers (all of them, or the one [use] names), as they read before the pin,
     * by their place in the chapter's read paragraph [paragraph] ([text]), none when no word on the line is
     * written [text] that many times (or the line can't be found, which the check reports), and [words] the
     * entries written so there.
     */
    data class LinePin(
        val page: String,
        val line: String,
        val text: String,
        val number: Int?,
        val gloss: String?,
        val words: Set<Long>,
        val placed: Boolean,
        val paragraph: Int? = null,
        val uses: Map<Int, ReadingWord> = emptyMap(),
        val use: Int? = null,
        /** English of the pin's own for the form as written ([StorySource.LinePin.en]), shown in place of a gloss. */
        val en: String? = null,
    ) {
        /** The pin as a chapter's would be, to check it the same way. */
        val asSense get() = SensePin(page, text, number, words, gloss)
    }

    /** Every line pin, placed in its chapter. StoryCheck says what's wrong with them. */
    val linePins: List<LinePin> by lazy {
        StorySource.linePins(root).map { pin ->
            val base = LinePin(pin.chapter, pin.sentence, pin.text, pin.number, pin.gloss, emptySet(), false, use = pin.use, en = pin.en)
            val paragraph = entryPinned[pin.chapter]?.getOrNull(pin.paragraph) ?: return@map base
            val starts = paragraph.runningFold(0) { at, w -> at + w.surface.length }
            val joined = paragraph.joinToString("") { it.surface }
            // Where the line starts in its paragraph's words: at its place, or the one place it's found.
            val from = when {
                joined.startsWith(pin.sentence, pin.at) -> pin.at
                else -> joined.indexOf(pin.sentence).takeIf { it >= 0 && joined.indexOf(pin.sentence, it + 1) < 0 }
            } ?: return@map base
            val on = paragraph.indices.filter { starts[it] >= from && starts[it] < from + pin.sentence.length }
                .filter { paragraph[it].kind == WordKind.WORD && (paragraph[it].surface == pin.text || paragraph[it].lemma == pin.text) }
                .let { all -> pin.use?.let { n -> listOfNotNull(all.getOrNull(n - 1)) } ?: all }
            base.copy(words = on.mapNotNull { paragraph[it].wordId }.toSet(), placed = true, paragraph = pin.paragraph, uses = on.associateWith { paragraph[it] })
        }
    }

    /**
     * Every chapter and grammar page, read: what the app shows (stories/read), by id. A line's pin sets
     * the sense and gloss of every use of its word on the line (#1629), or of the one it names, as a token
     * repair does ([Reader.sense]).
     */
    val text: Map<String, List<List<ReadingWord>>> by lazy {
        val pinned = linePins.flatMap { pin ->
            val sense = pinnedSenses(pin.asSense).singleOrNull()
            if (sense == null || pin.page in warmUps) emptyList()
            else pin.uses.keys.map { Triple(pin.page to pin.paragraph!!, it, Triple(sense - 1, pin.gloss, pin.en)) }
        }.groupBy({ it.first }, { it.second to it.third })
        entryPinned.mapValues { (page, paragraphs) ->
            paragraphs.mapIndexed { p, words ->
                val here = pinned[page to p]?.toMap() ?: return@mapIndexed words
                words.mapIndexed { w, word -> here[w]?.let { (sense, gloss, own) -> word.copy(sense = sense, gloss = gloss, linePin = true, own = own) } ?: word }
            }
        }
    }

    /** The kana warm-ups' chapter ids: their pins are their own, and their lines take none. */
    val warmUps: Set<String> by lazy { catalog.series.filter { it.prologue }.flatMap { s -> s.chapters.map { it.story.id } }.toSet() }

    /**
     * The Japanese in each grammar page's summary, notes and forms table, read
     * a run at a time ([Lessons.runs]) so it can be tapped, by the page's runs
     * id; and in each chapter's notes ([Lessons.noteRuns]), for their furigana.
     */
    val runs: Map<String, List<List<ReadingWord>>> by lazy {
        val senses = StorySource.runSenses(root)
        catalog.grammar.associate { t ->
            val own = senses[t.id].orEmpty()
            val read = Lessons.runs(t).map { pinEntries(reader.read(it, emptyMap(), t.page.names)).flatten() }
            val unused = own.keys - read.flatten().map { it.lemma }.toSet()
            require(unused.isEmpty()) { "grammar/${t.id}: run_senses names $unused, which its page doesn't say" }
            // As a line's pin does: the pane shows that gloss alone, as the meaning here.
            Lessons.runsId(t) to read.map { run ->
                run.map { w ->
                    val pin = own[w.lemma] ?: return@map w
                    require(pin.sense in 1..lexicon.senseCount(w.wordId!!)) { "grammar/${t.id}: run_senses gives ${w.lemma} sense ${pin.sense}, which it doesn't have" }
                    w.copy(sense = pin.sense - 1, gloss = pin.en, linePin = true)
                }
            }
        } +
            catalog.chapters.map { it.second.story }.filter { it.notes.isNotEmpty() }.associate { s ->
                Lessons.notesId(s) to Lessons.noteRuns(s).map { pinEntries(reader.read(it, s.readings, s.names)).flatten() }
            }
    }

    /**
     * Each grammar point's note and example, read, by [Lessons.pointId], for the word pane's grammar card (#1693). The
     * points are the app's own, not the stories', and the stories' check reads them as it does story text (#1712).
     */
    val pointRuns: Map<String, List<List<ReadingWord>>> by lazy {
        // The examples name the foundation's cast, whose kana names would otherwise read as words (ケンタ).
        val names = catalog.series.filter { it.kind == StoryKind.FOUNDATION }.flatMap { s -> s.chapters.flatMap { it.story.names } }.toSet()
        grammarPoints().associate { point -> Lessons.pointId(point) to Lessons.pointRuns(point).map { pinEntries(reader.read(it, emptyMap(), names)).flatten() } }
    }

    /**
     * Each page's speakers ([Speech.names]), read as its text is, with its
     * pinned readings and names, by [Speech.labelsId]: a run a speaker.
     */
    val labels: Map<String, List<List<ReadingWord>>> by lazy {
        (catalog.chapters.map { it.second.story } + catalog.grammar.map { it.page })
            .associate { s -> Speech.labelsId(s.id) to Speech.names(s.body).map { pinEntries(reader.read(it, s.readings, s.names)).flatten() } }
            .filterValues { it.isNotEmpty() }
    }

    /** The people met in each chapter, their names read as its speakers are ([labels]), by [StoryText.castId]. */
    val castNames: Map<String, List<List<ReadingWord>>> by lazy {
        catalog.chapters.map { it.second }.filter { it.meets.isNotEmpty() }
            .associate { c -> StoryText.castId(c.story.id) to c.meets.map { pinEntries(reader.read(it.name, c.story.readings, c.story.names)).flatten() } }
    }

    /** The lines chapters name to open a topic's lesson with, by chapter id and topic id (`leads`). */
    val leads: Map<String, Map<String, String>> by lazy { StorySource.leads(root) }

    /** Each later part of a split chapter to the chapter it was split from, by id ([StorySource.splitFrom], #1747). */
    val splitFrom: Map<String, String> by lazy { StorySource.splitFrom(root) }

    /** Each grammar topic's lines in the chapters (stories/lines.json). */
    val lines: Map<String, List<TopicLine>> by lazy { TopicLines.of(catalog, skipLines) { text.getValue(it) } }

    /** The chapter lines each topic's page leaves out of its lines ([StorySource.skipLines]). */
    val skipLines: Map<String, List<String>> by lazy { StorySource.skipLines(root) }

    /**
     * Each chapter's needs, from how it reads, with each topic's lead line there ([StoryPath.leads]).
     */
    val needs: Map<String, StepNeeds> by lazy {
        val read = catalog.chapters.associate { (_, c) ->
            val paragraphs = text.getValue(c.story.id)
            c.story.id to StoryPath.needs(c.story, paragraphs).copy(
                packedLeads = StoryPath.packLeads(StoryPath.leads(catalog, paragraphs, leads[c.story.id].orEmpty())),
            )
        }
        // The topic each chapter brings in on its own story's walk, so the app reads it rather than walking.
        val brings = catalog.series.filter { !it.prologue }.flatMap { catalog.brings(it, read).entries }.associate { it.key to it.value }
        read.mapValues { (id, n) -> n.copy(brings = brings[id].orEmpty()) }
    }

    /**
     * The most common N5 words by id ([JdbcLexicon.commonN5]), which open gated grammar (stories/common.json); not あ, which is
     * never started ([NotReviewed]), nor an entry learned as another ([LearnedAs]: 一緒 is 一緒に's), which never is either.
     */
    val common: List<Long> by lazy { lexicon.commonN5(COMMON) - NotReviewed.IDS - LearnedAs.WORDS.keys }

    /** [common] as the solver counts words, by [StepWord.key]. */
    val commonKeys: Set<String> by lazy { common.map { StepWord(it, "").key }.toSet() }

    /**
     * A chapter's pin of the sense it teaches for a word: [number] counts from 1, [words] are the entries
     * written [text] in it. A gloss pin gives one of a sense's glosses, [gloss], in place of its number.
     */
    data class SensePin(val page: String, val text: String, val number: Int?, val words: Set<Long>, val gloss: String? = null) {
        /** The pin as the chapter writes it: the sense's number, or its gloss quoted. */
        val label: String get() = gloss?.let { "\"$it\"" } ?: number.toString()
    }

    /** Every chapter's sense pins, with the words each names. StoryCheck says what's wrong with them. */
    val sensePins: List<SensePin> by lazy {
        catalog.chapters.flatMap { (_, c) ->
            val words = entryPinned.getValue(c.story.id).flatten().filter { it.kind == WordKind.WORD }
            fun named(written: String) = words.filter { it.surface == written || it.lemma == written }.mapNotNull { it.wordId }.toSet()
            c.story.senses.map { (written, number) -> SensePin(c.story.id, written, number, named(written)) } +
                c.story.glosses.map { (written, gloss) -> SensePin(c.story.id, written, null, named(written), gloss) }
        }
    }

    /** The pins of the stories proper, which hold for a word wherever its card shows. */
    val storyPins: List<SensePin> by lazy { sensePins.filter { it.page !in warmUps } }

    /** The senses, counting from 1, that have [pin]'s gloss ([Gloss.pinned]); for a number pin, that sense if the word has it. */
    fun pinnedSenses(pin: SensePin): List<Int> {
        val id = pin.words.singleOrNull() ?: return emptyList()
        val gloss = pin.gloss ?: return listOfNotNull(pin.number?.takeIf { it in 1..lexicon.senseCount(id) })
        return lexicon.senseGlosses(id).withIndex().filter { Gloss.pinned(it.value, gloss) != null }.map { it.index + 1 }
    }

    /** The sense and gloss each pinned word's card shows, from the stories' pins, by word id. */
    val cardPins: Map<Long, StorySenses.Use> by lazy {
        // Chapters count senses from 1, as the word's page numbers them; the app indexes them from 0.
        validPins.associate { (pin, number) -> pin.words.single() to StorySenses.Use(number - 1, pin.gloss) }
    }

    /** The stories' pins that name one word and one sense it has, with that sense. */
    private val validPins: List<Pair<SensePin, Int>> by lazy {
        storyPins.mapNotNull { pin -> pinnedSenses(pin).singleOrNull()?.let { pin to it } }
    }

    /**
     * The senses the stories teach, by word id, as the app reads them
     * (stories/senses.json): the index of each pinned sense, for pins
     * naming one word and a sense it has, a gloss pin's sense too, and for
     * a word no chapter pins, its first use's where a repair sets one. The
     * warm-ups' pins aren't among them ([StorySenses.inWarmUp]).
     */
    val senses: Map<Long, Int> by lazy { cards.mapValues { it.value.sense } }

    /**
     * The glosses the stories pin, by word id, as the app reads them (stories/glosses.json): each as the chapter
     * writes it, and for a word no chapter pins, the one its first use's repair shows with its sense (#861). A verb
     * in pairs.json has its card English there instead ([VerbPairs], #544).
     */
    val glosses: Map<Long, String> by lazy { cards.mapNotNull { (id, use) -> use.gloss?.let { id to it } }.toMap() + pairCards }

    /**
     * pairs.json's verbs ([VerbPairs]), each with the words the stories (not the warm-ups) have written so: one,
     * or none for a verb not met yet. StoryCheck says what's wrong with them.
     */
    val verbPairs: List<List<Pair<VerbPairs.Verb, Set<Long>>>> by lazy {
        val used = catalog.chapters.filter { !it.first.prologue }
            .flatMap { text.getValue(it.second.story.id).flatten() }
            .filter { it.kind == WordKind.WORD }.mapNotNull { it.wordId }.toSet()
        VerbPairs.read(root).map { pair ->
            pair.map { v ->
                v to used.filter { id ->
                    val forms = lexicon.spellings(id)
                    forms.any { it.first == v.written } && (v.reading == null || forms.any { it.second && Kana.toHiragana(it.first) == Kana.toHiragana(v.reading) })
                }.toSet()
            }
        }
    }

    /** The sense, from 0, each word's cards show ([cards]'s, else the first). */
    fun cardSense(id: Long): Int = cards[id]?.sense ?: 0

    /** The English pairs.json gives a met verb's cards, by word id, where its sense is the one they show. */
    private val pairCards: Map<Long, String> by lazy {
        verbPairs.flatten().mapNotNull { (v, ids) ->
            val id = ids.singleOrNull() ?: return@mapNotNull null
            v.card?.takeIf { it.sense - 1 == cardSense(id) }?.let { id to it.en }
        }.toMap()
    }

    /** What a word's English → Japanese card asks, as the app works it out ([StoryGloss.brief]). */
    fun cardQuestion(id: Long): String = cardGloss(id).brief(keepNotes = true)

    /** A word's meanings as its cards show them: the stories' sense and pins, and its [SenseNotes] note. */
    fun cardGloss(id: Long): StoryGloss =
        StoryGloss(lexicon.senseGlosses(id), cards[id]?.sense, glosses[id], SenseNotes.byWord[id], lexicon.entry(id)?.kana, others = SenseNotes.otherSenses[id].orEmpty())

    /**
     * The sense a word's card asks a learner who first met it as [met], as the app's `Word.asMet` works it out:
     * the sense met ([MetWord.senseIn]), else the stories' ([cardSense]).
     */
    fun metSense(id: Long, met: MetWord): Int {
        val display = lexicon.display(id) ?: return cardSense(id)
        return met.senseIn(lexicon.senseGlosses(id), cards[id] != null || id in glosses, display) ?: cardSense(id)
    }

    /** The sense and gloss each word's card shows, where the stories set them ([StorySenses.forCards]). */
    private val cards: Map<Long, StorySenses.Use> by lazy {
        // A line's pin is its line's alone (#888): 違う said as "no" in The name leaves its card "to differ".
        val chapters = catalog.chapters.filter { !it.first.prologue }.flatMap { entryPinned.getValue(it.second.story.id) }
        StorySenses.forCards(cardPins, StorySenses.firstUses(chapters))
    }

    /**
     * The reading the stories give each word whose entry heads it with another
     * of its readings, as the app reads them (stories/readings.json): the first
     * met, in path order. The kana prologue is left out, as for [Headword.storySpellings].
     */
    val readings: Map<Long, StoryReadings.Reading> by lazy {
        val chapters = catalog.chapters.filter { !it.first.prologue }.map { text.getValue(it.second.story.id) }
        StoryReadings.of(chapters, lexicon::readingEntry) { kanji, kana -> Reader.ruby(kanji, kana) }
    }

    /** The nouns each chapter uses as a verb with する, by chapter id ([SuruVerbs], stories/verbs.json). */
    val suruVerbs: Map<String, Set<Long>> by lazy {
        catalog.chapters.associate { (_, c) ->
            c.story.id to SuruVerbs.of(text.getValue(c.story.id)) { id -> lexicon.spellings(id).map { it.first } }
        }
    }

    private val bySeries = catalog.series.associateBy { it.id }

    /** The chapters read before [series], in order ([StoryCatalog.before]): for a library story, those up to its `from`. */
    fun before(series: PathSeries, missing: (String) -> Unit = {}): List<Chapter> = catalog.before(series, missing)

    /**
     * A chapter of a story read in order after the ones it follows, with what it adds: [topics] are the
     * topics it brings in, each a lesson before it (its word topic too), and [common] how many of the
     * most common N5 words ([StoryTools.common]) are met before it.
     */
    data class Step(
        val chapter: Chapter,
        val own: Boolean,
        val needs: StepNeeds,
        val gap: StepGap,
        val words: Set<Long>,
        val grammar: Set<String>,
        val topics: List<String> = emptyList(),
        val common: Int = 0,
    )

    /**
     * [series] read in order, after the stories it follows ([before]): each
     * chapter, what it has that's new by then, and the words and grammar known
     * after it. Each topic it brings in is met whole, as its lesson teaches it.
     * A walk is kept once worked out, and one that starts where another story's
     * walk reaches (a library story's `from`, or a story's one `after`) carries
     * on from that walk, so many stories off the same chapters don't each walk
     * them again.
     */
    fun walk(series: PathSeries): List<Step> = walks[series.id] ?: run {
        val prefix = prefix(series)
        val steps = walkOn(prefix ?: emptyList(), (if (prefix == null) before(series) else emptyList()) + series.chapters) { it in series.chapters }
        walks[series.id] = steps
        steps
    }

    private val walks = HashMap<String, List<Step>>()
    private val seriesOf = catalog.series.flatMap { s -> s.chapters.map { it.story.id to s } }.toMap()

    /**
     * The steps another story's walk has already taken up to where [series] starts, not [series]'s own:
     * through a library story's `from`, or a story's one `after` (a chapter, or a whole story). Null
     * when it starts elsewhere (several `after`s, or none), to walk from nothing.
     */
    private fun prefix(series: PathSeries): List<Step>? {
        val at = (series.from?.takeIf { series.kind == StoryKind.LIBRARY } ?: series.after.singleOrNull()) ?: return null
        val (story, last) = catalog.series.firstOrNull { it.id == at }?.let { it to it.chapters.last().story.id }
            ?: seriesOf[at]?.let { it to at } ?: return null
        if (story.id == series.id) return null
        val walked = walk(story)
        return walked.take(walked.indexOfFirst { it.chapter.story.id == last } + 1).map { it.copy(own = false) }
    }

    /** [chapters] read in order after [prefix], each its own when [own] says so. */
    private fun walkOn(prefix: List<Step>, chapters: List<Chapter>, own: (Chapter) -> Boolean): List<Step> {
        val words = LinkedHashSet(prefix.lastOrNull()?.words.orEmpty())
        val grammar = LinkedHashSet(prefix.lastOrNull()?.grammar.orEmpty())
        val counted = common.toHashSet()
        var met = words.count { it in counted }
        return prefix + chapters.map { c ->
            val n = needs.getValue(c.story.id)
            val gap = StoryPath.gap(n, { it in words }, grammar, catalog)
            val topics = (gap.topics + listOfNotNull(c.topic?.takeUnless { catalog.topic(it)?.points?.let(grammar::containsAll) == true })).distinct()
            val before = met
            for (id in n.words.mapNotNull { it.wordId }) if (words.add(id) && id in counted) met++
            grammar += n.grammar + n.teaches + topics.flatMap { catalog.topic(it)?.points.orEmpty() }
            Step(c, own(c), n, gap, words.toSet(), grammar.toSet(), topics, before)
        }
    }

    /**
     * The named checkpoints in stories.json (`foundation-end`), each to its chapter: a chapter id as
     * written, or a story's last chapter. [StorySource] fails one that names neither.
     */
    val points: Map<String, String> by lazy {
        StorySource.points(root).mapValues { (_, at) -> catalog.series.firstOrNull { it.id == at }?.chapters?.last()?.story?.id ?: at }
    }

    /** The zero-to-N5 plan (plan.json), which the check's PLAN rules hold the path to, if there is one. */
    val plan: StoryPlan? by lazy { StoryPlan.read(root) }

    /** The foundation's last chapter (the `foundation-end` checkpoint), if stories.json names it. */
    val foundationEnd: String? get() = points["foundation-end"]

    /** The chapters read up to [chapter], that one included, by id: the walk of its story that far. */
    fun upTo(chapter: String): List<String> {
        val story = seriesOf[chapter] ?: return emptyList()
        val ids = walk(story).map { it.chapter.story.id }
        return ids.take(ids.indexOf(chapter) + 1)
    }

    /**
     * Whether [series] is in the library's early tier: a library story from before the foundation's end with
     * a cast of its own, so not one set in the foundation's scenes ([StorySource.foundationSet], #684).
     */
    fun earlyTier(series: PathSeries) = startsEarly(series) && series.id !in foundationSet

    /** The library stories set in the foundation, by id. */
    val foundationSet: Set<String> by lazy { StorySource.foundationSet(root) }

    /** Whether [series] is a library story starting from a chapter before the foundation's end, which brings in no lesson (#684). */
    fun startsEarly(series: PathSeries): Boolean {
        val from = series.from?.takeIf { series.kind == StoryKind.LIBRARY } ?: return false
        val end = foundationEnd ?: return false
        return from != end && from in upTo(end)
    }

    /**
     * What a library story takes for granted ([assumes]): the [words] and grammar [topics] its chapters use that
     * it doesn't bring in itself, read from its `from`. A learner who knows them reads it as the check does.
     */
    data class Assumes(val words: List<Long>, val topics: List<String>)

    /**
     * Each library story's [Assumes], by story id: of the words and grammar its own chapters use, those known
     * at its start on its walk. The rest each chapter brings in, its new words and its lesson.
     */
    val assumes: Map<String, Assumes> by lazy {
        catalog.series.filter { it.kind == StoryKind.LIBRARY }.associate { s ->
            val walked = walk(s)
            val start = walked.lastOrNull { !it.own }
            val words = start?.words.orEmpty()
            val grammar = start?.grammar.orEmpty()
            val own = walked.filter { it.own }.map { it.needs }
            s.id to Assumes(
                words = own.flatMap { n -> n.words.mapNotNull { it.wordId } }.filter { it in words }.distinct().sorted(),
                topics = own.flatMap { it.grammar + it.teaches }.filter { it in grammar }.map { p -> catalog.topicOf(p)?.id ?: p }.distinct(),
            )
        }
    }

    /**
     * [assumes] as the app build writes it (stories/assumes.json): by story id, its word ids and topic ids. The app
     * doesn't parse it: reading a story's chapters' needs in order counts the same missing words ([StoryPath.readsInOrder]).
     */
    fun assumesJson(): String = buildJsonObject {
        for ((id, a) in assumes) putJsonObject(id) {
            putJsonArray("words") { a.words.forEach { add(it) } }
            putJsonArray("topics") { a.topics.forEach { add(it) } }
        }
    }.toString() + "\n"

    /** The chapters of the stories proper: the path, without the kana prologue, whose words aren't learned. */
    val pathChapters: List<Pair<PathSeries, Chapter>> by lazy { catalog.chapters.filter { !it.first.prologue } }

    /**
     * The kana each chapter of [series] introduces, by chapter id: read in order after the stories it
     * follows, those its text is the first to use, beyond the ones the kana prologue teaches
     * ([KanaCourse.prologue]).
     */
    fun newKana(series: PathSeries): Map<String, List<String>> {
        val known = HashSet(KanaCourse.prologue)
        val own = series.chapters.map { it.story.id }.toSet()
        return (before(series) + series.chapters).map { c ->
            val introduces = KanaCourse.inText(c.story.body).filter { it !in known }
            known += introduces
            c.story.id to introduces
        }.filter { it.first in own }.toMap()
    }

    /** [newKana] for every chapter, each read in its own story. */
    private val kana: Map<String, List<String>> by lazy { buildMap { catalog.series.forEach { putAll(newKana(it)) } } }

    /** Each word, as the stories first write it in its dictionary form: the prologue's kana only where no story has it. */
    private val lemmas: Map<Long, String> by lazy {
        val out = HashMap<Long, String>()
        for ((_, c) in pathChapters + catalog.chapters) for (w in needs.getValue(c.story.id).words) w.wordId?.let { out.putIfAbsent(it, w.lemma) }
        out
    }

    /** A new word as a summary lists it: 来る (くる, N5). */
    private fun summaryWord(w: StepWord) = w.wordId?.let(lexicon::entry)?.let { e ->
        if (Kana.isKana(w.lemma)) "${w.lemma} (${level(e.jlpt)})" else "${w.lemma} (${e.kana}, ${level(e.jlpt)})"
    } ?: "${w.lemma} (no entry)"

    /** What a story's summary says: enough to write its next chapter without reading the rest. */
    fun summary(series: PathSeries): String = buildString {
        val steps = walk(series)
        val own = steps.filter { it.own }
        appendLine("# ${series.title}")
        appendLine()
        // A story split off another lists its chapters by id, and their files stay in that story's folder.
        val folders = series.chapters.map { it.story.id.substringBefore('/') }.distinct().joinToString { "`tools/stories/series/$it`" }
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories` from the chapter files in $folders.")
        appendLine()
        appendLine(series.blurb)
        appendLine()
        appendLine("- Id `${series.id}`, ${series.chapters.size} chapter${if (series.chapters.size == 1) "" else "s"}.")
        if (series.after.isNotEmpty()) {
            appendLine("- Follows ${series.after.joinToString { id -> bySeries[id]?.let { "${it.title} (`$id`)" } ?: "`$id`" }}.")
        }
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
            appendLine("- ${s.needs.running} words; ${s.gap.words.size} new of ${s.gap.allowance} allowed.")
            for (topic in s.topics.mapNotNull(catalog::topic)) appendLine("- Teaches ${topic.title} (`${topic.id}`).")
            if (s.gap.words.isNotEmpty()) appendLine("- New: ${s.gap.words.joinToString(", ", transform = ::summaryWord)}.")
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
     * coverage.md: how much of the most common Japanese the stories cover,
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
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories` from the stories.")
        appendLine()
        appendLine("What the stories cover so far, and what's left to bring in: pick most of a chapter's new words, and its grammar, from here. A less common word that isn't listed is fine now and then when the scene needs it. A word counts once any chapter uses it, and a grammar point once a chapter uses it or teaches its topic.")
        appendLine()
        appendLine("The stories use ${used.size} words, ${common.size - left.size} of them among the ${"%,d".format(COMMON)} most common (Jiten's frequency list, from anime, drama, novels, manga and games).")
        appendLine()
        everyday(common.map { it.id })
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

    /**
     * coverage.md's everyday words (#684): how many of the most common words [common] (most common first) a
     * learner meets who reads the foundation, then the core, or one genre of the library. A guide with no
     * quotas: a genre teaches what its scenes need, so this only shows where a real gap opens.
     */
    private fun StringBuilder.everyday(common: List<Long>) {
        val end = foundationEnd
        val foundation = end?.let(::upTo) ?: catalog.chapters.filter { it.first.kind == StoryKind.FOUNDATION }.map { it.second.story.id }
        fun ids(kind: StoryKind, genre: String? = null) =
            catalog.series.filter { it.kind == kind && (genre == null || genre in it.genres) }.flatMap { s -> s.chapters.map { it.story.id } }
        fun words(chapters: List<String>) = chapters.flatMap { id -> needs.getValue(id).words.mapNotNull { it.wordId } }.toSet()
        val core = ids(StoryKind.CORE)
        val routes = buildList {
            add("The foundation${end?.let { " (to `$it`)" }.orEmpty()}" to foundation)
            if (core.isNotEmpty()) add("The foundation and the core" to foundation + core)
            for ((genre, label) in StorySource.genreLabels(root)) add("The foundation and ${label.lowercase()} stories" to foundation + ids(StoryKind.LIBRARY, genre))
            add("The foundation and every library story" to foundation + ids(StoryKind.LIBRARY))
        }
        val top = common.take(EVERYDAY)
        appendLine("## Everyday words")
        appendLine()
        appendLine("How many of the most common words a learner meets who reads the foundation, and then the core or one genre of the library. A guide, with no quotas: a genre story teaches whatever its scenes need, so this is here to show a real gap, not to set a target.")
        appendLine()
        appendLine("| Reading | Words | Of the ${"%,d".format(EVERYDAY)} most common | Of the ${"%,d".format(COMMON)} |")
        appendLine("| --- | --- | --- | --- |")
        for ((label, chapters) in routes) {
            val met = words(chapters)
            val stories = chapters.size - foundation.size
            val named = if (label.endsWith(" stories") && stories == 0) "$label (none yet)" else label
            appendLine("| $named | ${met.size} | ${top.count { it in met }} | ${common.count { it in met }} |")
        }
        appendLine()
    }

    /**
     * Every lead line ([StepNeeds.leads]) a lesson could open with, a topic at a time, for a once-over: the
     * shortest line can give a chapter away. Each chapter that uses the topic has one, so only those
     * that bring it in on their own story's walk are listed ([introductions]); over [TopicLines.SHORT]
     * is marked.
     */
    fun leadReport(): String = buildString {
        appendLine("# Lead lines")
        appendLine()
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories`. The line each lesson opens with, before the chapter that brings its topic in. A chapter can name another in its `leads`.")
        for (t in catalog.grammar) {
            val at = introductions[t.id].orEmpty()
            if (at.isEmpty()) continue
            appendLine()
            appendLine("## ${t.title} (`${t.id}`)")
            appendLine()
            for (id in at) {
                val line = needs.getValue(id).leads[t.id]
                if (line == null) {
                    // A topic about words (counting) has no line in the text, and one set to has none either: its lesson opens with its own.
                    val why = if (t.ownLead) "set to (`own_lead`)" else "no line of the text can show a topic about words"
                    appendLine("- `$id`: ${t.example?.first} (the lesson's own; $why)")
                    continue
                }
                val words = text.getValue(id)
                val n = StoryPath.counted(words, line)
                val jp = line.words.joinToString("") { words[line.p][it].surface }
                val own = paragraphs(t.page.body).any { Lessons.sameLine(it, jp) }
                appendLine("- `$id`: $jp ($n words${if (n > TopicLines.SHORT) ", long" else ""}${if (own) ", the lesson's own" else ""}${if (leads[id]?.containsKey(t.id) == true) ", named" else ""})")
            }
        }
    }

    /** The sentence [line] of chapter [id], as written. */
    fun sentence(id: String, line: LeadLine) = text.getValue(id)[line.p].let { p -> line.words.joinToString("") { p[it].surface } }

    /** [line]'s English in chapter [id], by its place among the chapter's sentences. */
    fun translation(id: String, line: LeadLine): String? {
        val text = text.getValue(id)
        val before = (0 until line.p).sumOf { sentenceRanges(text[it]).size } + sentenceRanges(text[line.p]).indexOfFirst { it.first == line.words.first }
        return chapter(id).story.translations.getOrNull(before)
    }

    private fun chapter(id: String) = catalog.chapters.first { it.second.story.id == id }.second

    /**
     * Minutes for a beginner to read chapter [id] in one sitting ([ChapterTime]): its pages and notes, and the
     * lesson of each of [topics], the ones it brings in on its story's walk ([Step.topics]), as each opens before
     * it, with the chapter's lead line. Only its paragraphs [from] until [to] when given, for a part of a split
     * ([SplitPlan]), its lead lines picked from those.
     */
    fun minutes(id: String, topics: List<String>, from: Int = 0, to: Int = text.getValue(id).size): Double {
        val story = chapter(id).story
        val all = text.getValue(id)
        val part = all.subList(from, to)
        val speakers = Speech.speakers(story.body)
        val leadLines = if (from == 0 && to == all.size) needs.getValue(id).leads
        else StoryPath.leads(catalog, part, leads[id].orEmpty()).mapValues { (_, line) -> line.copy(p = line.p + from) }
        val lessons = topics.mapNotNull(catalog::topic).map { t ->
            val lead = leadLines[t.id]?.let { line ->
                listOfNotNull(speakers.getOrNull(line.p)?.takeIf { t.speaker }?.let { "$it|" }.orEmpty() + sentence(id, line), translation(id, line))
            }
            ChapterTime.lesson(t, lead)
        }
        // A note shows after the paragraph before it.
        val notes = story.notes.filter { it.before in from + 1..to }.map { it.text }
        val scenes = story.sceneStarts.filter { it in from + 1 until to }.mapTo(HashSet()) { it - from }
        // A stage line before the part's first paragraph goes with it; one before the next part's, with that.
        val stages = story.stages.filter { it.before in from until to || (to == all.size && it.before >= to) }.map { it.copy(before = it.before - from) }
        return ChapterTime.minutes(part, story.shownSpeakers().drop(from).take(to - from), notes, lessons, scenes, stages)
    }

    /** Where each topic is first met ([StoryCatalog.introductions]). */
    val introductions: Map<String, List<String>> by lazy { catalog.introductions(needs) }

    /**
     * changes.json: each chapter's new words, lessons (by title), new kana and allowance, as its story's summary lists
     * them, by chapter id. The Story changes comment (.github/scripts/story_changes.py) compares these, not the
     * summaries' wording, and the plan (plan.json) as written. A chapter listed in two stories is in two summaries; it takes the later summary's, by file
     * name, as reading the summaries in order did.
     */
    fun changes(): String {
        val chapters = LinkedHashMap<String, JsonObject>()
        for (series in catalog.series.sortedBy { "${it.id}.md" }) for (s in walk(series).filter { it.own }) {
            chapters.remove(s.chapter.story.id)
            chapters[s.chapter.story.id] = buildJsonObject {
                putJsonArray("words") { s.gap.words.forEach { add(summaryWord(it)) } }
                putJsonArray("lessons") { s.topics.mapNotNull(catalog::topic).forEach { add(it.title) } }
                putJsonArray("kana") { kana[s.chapter.story.id].orEmpty().forEach { add(it) } }
                put("new", s.gap.words.size)
                put("allowed", s.gap.allowance)
            }
        }
        return buildJsonObject {
            putJsonObject("chapters") { chapters.forEach { (id, c) -> put(id, c) } }
            // The plan's file as written, so a pull request that changes it says so (#1350).
            plan?.let { put("plan", it.json) }
        }.toString() + "\n"
    }

    /** Every file the tools write, with what goes in it. */
    fun outputs(): Map<File, String> =
        mapOf(File(reports(root), "coverage.md") to coverage(), File(reports(root), "changes.json") to changes()) +
            catalog.series.associate { File(reports(root), "${it.id}.md") to summary(it) }

    override fun close() = conn.close()

    companion object {
        /** Where the summaries and the coverage report go. */
        fun reports(root: File) = File(root, "core/build/reports/stories")

        fun dictionary(root: File) = File(root, "app/src/main/assets/databases/dictionary.db")

        fun open(root: File): StoryTools {
            val db = dictionary(root)
            check(db.exists()) { "Build the dictionary first: python3 tools/dictionary/build_dictionary.py" }
            return StoryTools(root, DriverManager.getConnection("jdbc:sqlite:${db.path}"))
        }

        private fun level(jlpt: Int) = if (jlpt == 0) "not JLPT" else "N$jlpt"

        /** The most common words the everyday-word table counts first. */
        private const val EVERYDAY = 1000

        /** How far down the frequency list the coverage report looks. */
        private const val COMMON = 3000
    }
}
