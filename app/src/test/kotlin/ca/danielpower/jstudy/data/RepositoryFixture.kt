package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.LearnedAs
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.StoryText
import ca.danielpower.jstudy.core.WordKind
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.ChapterEntry

/**
 * A [Repository] over a fresh progress database, a dictionary of ten words and a small set of
 * stories in place of the generated assets, which unit tests don't have:
 *
 * - Alpha 1 (alpha/one): 猫 犬 見る. Open from the start.
 * - Alpha 2 (alpha/two): 猫 犬 本 水 山. Five new words at first, so locked until Alpha 1 is read.
 * - Beta 1 (beta/one), after Alpha: 川 空 花 and まで, which it brings in, its lesson first.
 * - Beta 2 (beta/two): 猫 with まで and しか, an N4 topic gated at 400 common words, which it brings in.
 * - Beta 3 (beta/three): 猫 with まで and だけ, which it brings in; missing まで too, so locked.
 *
 * Each chapter has 20 running words, so at most 3 new ones ([StoryPath.MIN_NEW]).
 *
 * With [extras], also: two kana warm-ups (warm/one, warm/two) before Alpha, Alpha 1 and the first warm-up as ユキ's lines,
 * まで's lesson leading with a line of Beta 1, lines from Alpha 1, Beta 1 and Beta 2 for "From your
 * stories", 見る's る as kana, and the grammar pages' text. Off by default, so the other tests keep the stories above.
 *
 * With [library], also Gamma, a library story from Alpha 1 written as a side story was before #705 (`"side": true`
 * beside its kind, which today's app ignores and an older one read):
 * - Gamma 1 (gamma/one): 猫 犬 with まで and だけ, two topics, so it needs one met elsewhere before it opens.
 * - Gamma 2 (gamma/two): 猫 犬 見る, nothing new once Alpha 1 is read.
 * With [libraryBetween], it's listed between Alpha and Beta.
 *
 * With [assumes], also Delta, a library story from Alpha 2 that assumes Alpha's words (#706):
 * - Delta 1 (delta/one): 猫 犬 本 水 山 雨 川, bringing in 雨 and 川: 2 new once Alpha is read, 5 more without Alpha 2.
 * - Delta 2 (delta/two): 雨 川 空 花, 4 new until Delta 1 is read, so locked by its own words, and 2 after.
 *
 * With [gatedLibrary], also Epsilon, a library story from Alpha 1 whose first chapter waits on しか's gate:
 * - Epsilon 1 (epsilon/one): 猫 雨 with しか, which it brings in, so it waits for the gate.
 * - Epsilon 2 (epsilon/two): 雨 川 空 花, 4 new until Epsilon 1 is read, so locked by its own words, and 3 after.
 *
 * With [easy], also Easy, a core story after Alpha listed before Beta, of four chapters of Alpha 1's words, so nothing
 * new in any of them once Alpha 1 is read (#1264).
 *
 * With [waitsOnWords], also Zeta, a foundation story after Alpha listed before Beta, and four more words (月 星 海 風):
 * - Zeta 1 (zeta/one): 猫 本, nothing new once Alpha is read.
 * - Zeta 2 (zeta/two): 月 星 海 風, four new, so it waits on one more word (#1428).
 * With [teacher] as well, Theta, a library story from Alpha 1 that teaches three of them:
 * - Theta 1 (theta/one): 猫 月 星 海.
 * With [teacherLater], Theta 1 has 川 空 too, so it opens only once Beta 1 is read: nothing open teaches them till then.
 *
 * With [shelf], also eight one-chapter library stories (lib1/one to lib8/one) of Alpha 1's words, so open from
 * the start, alternately Food and Mystery, and the genres Food and Mystery; each with [shelfFlag] set, if any.
 */
class RepositoryFixture(
    private val extras: Boolean = false,
    private val library: Boolean = false,
    /** Gamma listed between Alpha and Beta, as library stories sit between foundation ones in stories.json. */
    private val libraryBetween: Boolean = false,
    private val assumes: Boolean = false,
    private val shelf: Boolean = false,
    private val gatedLibrary: Boolean = false,
    /** Epsilon set in the foundation's scenes, so it waits for Alpha 1 ([ca.danielpower.jstudy.core.sceneWaits]). */
    private val epsilonInFoundation: Boolean = false,
    private val easy: Boolean = false,
    private val waitsOnWords: Boolean = false,
    private val teacher: Boolean = false,
    private val teacherLater: Boolean = false,
    /** A flag set on each shelf story, such as `early_tier` or `set_in_foundation`, or none. */
    private val shelfFlag: String? = null,
    /** Story text files served in place of the built ones (a broken one, say), by file name. */
    private val texts: Map<String, String> = emptyMap(),
    /** How many times Alpha 1's line is said, a paragraph each: enough of them fill several pages. */
    private val alphaLines: Int = 1,
    /** A note in English after Alpha 1's paragraph, its 注 marker there to open it. */
    private val alphaNote: String? = null,
    /** Alpha 1's `speakerLabels`, or none, which shows them. */
    private val speakerLabels: String? = null,
    /** Alpha 1's stage lines (#2194), each before the paragraph it gives. */
    private val alphaStages: List<Pair<Int, String>> = emptyList(),
    /** Story text files that can't be read, by file name. */
    private val unreadable: Set<String> = emptySet(),
    /** あ in the dictionary too ([AH]), and the entries learned as another ([LEARNED_AS]). */
    private val ah: Boolean = false,
    /** The repository's shuffle and interval fuzz: seeded for a simulation that must run the same each time. */
    random: Random = Random.Default,
) {
    val context: Context = ApplicationProvider.getApplicationContext()

    init {
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        context.getSharedPreferences("backup", Context.MODE_PRIVATE).edit().clear().commit()
        writeDictionary()
    }

    val repo = Repository(context, ::asset, random)

    /** A new repository over the same saved progress, as the app has after a restart. */
    fun reopened() = Repository(context, ::asset)

    /** The repository's progress database, for checking what was saved. */
    val store = repo.store

    /** The saved chapter or grammar page [pathId], as the path saved it, with its text. */
    fun saved(pathId: String): SavedStory {
        val row = store.pathRows()[pathId] ?: run {
            repo.storyPath()
            store.pathRows().getValue(pathId)
        }
        return repo.story(row.id)!!
    }

    /**
     * Every foundation chapter read, so the N5 stories are behind the learner ([pastFoundation]), and [noted] as the
     * chapter that finishes them notes it ([Repository.noteVerticalOpen]).
     */
    fun readFoundation(now: Long, noted: Boolean = true) {
        for (e in repo.storyPath().filter { it.series.kind == ca.danielpower.jstudy.core.StoryKind.FOUNDATION }) for (c in e.chapters) repo.markStoryRead(saved(c.chapter.story.id).id, now)
        if (noted) repo.noteVerticalOpen(repo.storyPath())
    }

    fun entry(pathId: String): ChapterEntry = repo.storyPath().flatMap { it.chapters }.single { it.chapter.story.id == pathId }

    fun topic(id: String) = repo.grammarRows().single { it.topic.id == id }.topic

    /** Every row of every table in the progress database, to compare one state with another. */
    fun dump(): Map<String, List<String>> {
        val db = store.readableDatabase
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT IN ('android_metadata', 'sqlite_sequence') ORDER BY name", null)
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        return tables.associateWith { table ->
            db.rawQuery("SELECT * FROM $table", null).use { c ->
                buildList { while (c.moveToNext()) add((0 until c.columnCount).joinToString("|") { c.getString(it) ?: "null" }) }.sorted()
            }
        }
    }

    // ------------------------------------------------------------ dictionary

    /** A word in the dictionary: its id, kanji, reading and English. */
    class Entry(val id: Long, val kanji: String, val kana: String, val gloss: String, val jlpt: Int = 5)

    private fun writeDictionary() {
        val file = context.getDatabasePath(Dictionary.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE word (id INTEGER NOT NULL PRIMARY KEY, kanji TEXT, kana TEXT NOT NULL, usually_kana INTEGER NOT NULL, furigana TEXT, jlpt INTEGER NOT NULL, freq_rank INTEGER, study_order INTEGER)")
            db.execSQL("CREATE TABLE form (word_id INTEGER NOT NULL, ord INTEGER NOT NULL, text TEXT NOT NULL, is_kana INTEGER NOT NULL, PRIMARY KEY (word_id, ord))")
            db.execSQL("CREATE TABLE sense (word_id INTEGER NOT NULL, ord INTEGER NOT NULL, pos TEXT NOT NULL, misc TEXT NOT NULL, gloss TEXT NOT NULL, info TEXT, PRIMARY KEY (word_id, ord))")
            db.execSQL("CREATE TABLE kanji (literal TEXT NOT NULL PRIMARY KEY, meanings TEXT NOT NULL, onyomi TEXT NOT NULL, kunyomi TEXT NOT NULL, strokes INTEGER NOT NULL, grade INTEGER, jlpt INTEGER NOT NULL, freq_rank INTEGER, stroke_paths TEXT)")
            db.execSQL("CREATE TABLE tag (code TEXT NOT NULL PRIMARY KEY, description TEXT NOT NULL)")
            db.execSQL("CREATE TABLE spelling (british TEXT NOT NULL PRIMARY KEY, american TEXT NOT NULL)")
            db.execSQL("CREATE TABLE meta (key TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL)")
            for ((i, w) in ((if (ah) WORDS + AH + LEARNED_AS else WORDS) + if (waitsOnWords) MORE else emptyList()).withIndex()) {
                db.execSQL(
                    "INSERT INTO word VALUES (?, ?, ?, 0, ?, ?, ?, ?)",
                    arrayOf<Any>(w.id, w.kanji, w.kana, "${w.kanji}|${w.kana}", w.jlpt, i + 1, i + 1),
                )
                db.execSQL("INSERT INTO form VALUES (?, 0, ?, 0)", arrayOf<Any>(w.id, w.kanji))
                db.execSQL("INSERT INTO form VALUES (?, 1, ?, 1)", arrayOf<Any>(w.id, w.kana))
                db.execSQL("INSERT INTO sense VALUES (?, 0, '[\"n\"]', '[]', ?, NULL)", arrayOf<Any>(w.id, JSONArray(listOf(w.gloss)).toString()))
            }
        }
        // Recorded as installed, so the repository opens it rather than unpacking the APK's.
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
    }

    // ------------------------------------------------------------ stories

    /** A chapter: its id, title, words (by id) and the grammar points its text uses, and the topic it brings in. */
    class Page(
        val id: String,
        val title: String,
        val words: List<Long>,
        val grammar: List<String> = emptyList(),
        val brings: String? = null,
        val speaker: String? = null,
        val leads: String = "",
    )

    private val alpha get() = if (extras) listOf(ALPHA[0].let { Page(it.id, it.title, it.words, speaker = "ユキ") }, ALPHA[1]) else ALPHA
    private val beta get() = if (extras) listOf(BETA[0].let { Page(it.id, it.title, it.words, it.grammar, it.brings, leads = "made:0:0:3") }) + BETA.drop(1) else BETA
    private val warmUps get() = if (extras) WARM_UPS else emptyList()
    private val gamma get() = if (library) GAMMA else emptyList()
    private val delta get() = if (assumes) DELTA else emptyList()
    private val epsilon get() = if (gatedLibrary) EPSILON else emptyList()
    private val easyPages get() = if (easy) EASY else emptyList()
    private val zeta get() = if (waitsOnWords) ZETA else emptyList()
    private val theta get() = when {
        !waitsOnWords -> emptyList()
        teacherLater -> listOf(THETA[0].let { Page(it.id, it.title, it.words + listOf(107, 108)) })
        teacher -> THETA
        else -> emptyList()
    }
    private val shelved get() = if (shelf) (1..8).map { Page("lib$it/one", "Shelf $it", listOf(101, 102, 103)) } else emptyList()
    private val chapters get() = warmUps + alpha + easyPages + zeta + beta + gamma + delta + epsilon + theta + shelved

    private fun asset(name: String): java.io.InputStream {
        if (name.removePrefix("stories/text/") in unreadable) throw java.io.IOException("Can't read $name")
        if (name == "stories/needs.bin") return ByteArrayInputStream(needsBin())
        val text = when {
            // As the app bundles them: an index, and each story's text in a file of its own (#710).
            name == "stories/path.json" -> StoryPath.split(pathJson()).first
            name.startsWith("stories/text/") -> name.removePrefix("stories/text/").let { texts[it] ?: StoryPath.split(pathJson()).second[it] }
            name == "stories/common.json" -> COMMON.joinToString(",", "[", "]")
            name == "stories/lines.json" -> if (extras) LINES else "{}"
            name.startsWith("stories/read/") -> readJson(name.removePrefix("stories/read/"))
            else -> null
        } ?: throw FileNotFoundException(name)
        return ByteArrayInputStream(text.toByteArray())
    }

    /** The text the app bundles for chapter [pathId]. */
    fun bundledBody(pathId: String): String = body(chapters.single { it.id == pathId })

    private fun lines(pathId: String) = if (pathId == "alpha/one") alphaLines else 1

    private fun body(page: Page) = (page.words.joinToString("") { id -> ALL.single { it.id == id }.kanji } + "。")
        .let { if (page.speaker == null) it else "${page.speaker}|「$it」" }

    private fun pathJson(): String {
        fun chapter(p: Page) = JSONObject().put("id", p.id).put("title", p.title).put("body", List(lines(p.id)) { body(p) }.joinToString("\n"))
            .put("translations", JSONArray(List(lines(p.id)) { p.title }))
            .apply { if (p.id == "alpha/one" && alphaNote != null) put("notes", JSONArray(listOf(JSONObject().put("before", 1).put("text", alphaNote)))) }
            .apply { if (p.id == "alpha/one" && speakerLabels != null) put("speakerLabels", speakerLabels) }
            .apply { if (p.id == "alpha/one" && alphaStages.isNotEmpty()) put("stages", JSONArray(alphaStages.map { (before, text) -> JSONObject().put("before", before).put("text", text) })) }
        fun series(id: String, title: String, pages: List<Page>, after: List<String>, prologue: Boolean = false) = JSONObject()
            .put("id", id).put("title", title).put("after", JSONArray(after)).put("prologue", prologue)
            .put("chapters", JSONArray(pages.map(::chapter)))
        fun onShelf(i: Int, page: Page) = series("lib${i + 1}", "Shelf ${i + 1}", listOf(page), emptyList())
            .put("kind", "library").put("from", "alpha/one").put("genres", JSONArray(listOf(if (i % 2 == 0) "food" else "mystery"))).put("level", "N4")
            .apply { if (shelfFlag != null) put(shelfFlag, true) }
        fun gammaSeries() = series("gamma", "Gamma", gamma, listOf("alpha/one")).put("kind", "library").put("from", "alpha/one").put("side", true)
        val grammar = TOPICS.map { (id, title) ->
            JSONObject().put("id", id).put("title", title).put("title_en", title).put("points", JSONArray(listOf(id)))
                .put("summary", "$title in a line.").put("body", "$title。").put("translations", JSONArray(listOf(title)))
        }
        return JSONObject()
            .put("series", JSONArray(listOfNotNull(
                if (extras) series("warm", "Warm-ups", warmUps, emptyList(), prologue = true) else null,
                series("alpha", "Alpha", alpha, emptyList()),
                if (library && libraryBetween) gammaSeries() else null,
                if (easy) series("easy", "Easy", easyPages, listOf("alpha")) else null,
                if (waitsOnWords) series("zeta", "Zeta", zeta, listOf("alpha")) else null,
                series("beta", "Beta", beta, listOf("alpha")),
                if (library && !libraryBetween) gammaSeries() else null,
                if (assumes) series("delta", "Delta", delta, emptyList()).put("kind", "library").put("from", "alpha/two") else null,
                if (gatedLibrary) series("epsilon", "Epsilon", epsilon, listOf("alpha/one")).put("kind", "library").put("from", "alpha/one")
                    .apply { if (epsilonInFoundation) put("set_in_foundation", true) } else null,
                if (theta.isNotEmpty()) series("theta", "Theta", theta, listOf("alpha/one")).put("kind", "library").put("from", "alpha/one") else null,
            ) + shelved.mapIndexed(::onShelf)))
            .put("genres", JSONArray(if (shelf) listOf(JSONObject().put("id", "food").put("label", "Food"), JSONObject().put("id", "mystery").put("label", "Mystery")) else emptyList()))
            .put("grammar", JSONArray(grammar))
            .toString()
    }

    private fun needsBin(): ByteArray = StoryPath.writeNeeds(
        chapters.associate { p ->
            p.id to StepNeeds(
                words = p.words.map { id -> StepWord(id, ALL.single { it.id == id }.kanji) },
                running = RUNNING,
                grammar = p.grammar.toSet(),
                teaches = emptySet(),
                packedLeads = p.leads,
                brings = listOfNotNull(p.brings),
            )
        },
    )

    private fun readJson(file: String): String? {
        val all = chapters.associate { p -> p.id to List(lines(p.id)) { p.words.map(::word) + period } }
        // Every chapter's first paragraph, kept again for the lists' previews.
        if (file == StoryText.file(StoryText.firstId(""))) return StoryText.write(StoryText.firstLines(all.keys, all, emptyMap())).getValue(file)
        val pages = all.filterKeys { StoryText.file(it) == file }
        // まで's page, read as its own text: まで。
        val grammar = if (extras && file == "grammar.json") TOPICS.associate { (id, title) -> "grammar/$id" to listOf(listOf(ReadingWord(title, title, title, WordKind.WORD, null, emptyList(), listOf(Ruby(title, null))), period)) } else emptyMap()
        if (pages.isEmpty() && grammar.isEmpty()) return null
        return StoryText.write(pages + grammar).getValue(file)
    }

    private fun word(id: Long): ReadingWord {
        val w = ALL.single { it.id == id }
        // With the extras, 見る's る is written as kana, as the reader shows its okurigana.
        val ruby = if (extras && w.kanji == "見る") listOf(Ruby("見", "み"), Ruby("る", null)) else listOf(Ruby(w.kanji, w.kana))
        return ReadingWord(w.kanji, w.kanji, w.kana, WordKind.WORD, w.id, emptyList(), ruby)
    }

    private val period = ReadingWord("。", "。", "。", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("。", null)))

    companion object {
        const val RUNNING = 20

        val WORDS = listOf(
            Entry(101, "猫", "ねこ", "cat"),
            Entry(102, "犬", "いぬ", "dog"),
            Entry(103, "見る", "みる", "to see"),
            Entry(104, "本", "ほん", "book"),
            Entry(105, "水", "みず", "water"),
            Entry(106, "山", "やま", "mountain"),
            Entry(107, "川", "かわ", "river"),
            Entry(108, "空", "そら", "sky"),
            Entry(109, "花", "はな", "flower"),
            Entry(110, "雨", "あめ", "rain", jlpt = 4),
        )

        /** The words [waitsOnWords] adds. */
        val MORE = listOf(
            Entry(111, "月", "つき", "moon"),
            Entry(112, "星", "ほし", "star"),
            Entry(113, "海", "うみ", "sea"),
            Entry(114, "風", "かぜ", "wind"),
        )

        private val ALL = WORDS + MORE

        /** An N5 word that's never a card ([NotReviewed], #1116), in the dictionary with [ah]. */
        val AH = Entry(NotReviewed.IDS.first(), "あ", "あ", "ah", jlpt = 5)

        /** Entries on the JLPT lists that are learned as another ([LearnedAs], #1362: 一緒 is 一緒に's), in the dictionary with [ah]. */
        val LEARNED_AS = LearnedAs.LEVELS.map { (id, level) -> Entry(id, "語$id", "ご", "learned as another", jlpt = level) }

        val ALPHA = listOf(
            Page("alpha/one", "One", listOf(101, 102, 103)),
            Page("alpha/two", "Two", listOf(101, 102, 104, 105, 106)),
        )
        val BETA = listOf(
            Page("beta/one", "Until", listOf(107, 108, 109), listOf("made"), brings = "made"),
            Page("beta/two", "Only", listOf(101), listOf("made", "shika"), brings = "shika"),
            Page("beta/three", "Just", listOf(101), listOf("made", "dake"), brings = "dake"),
        )

        /** The story [easy] adds. */
        val EASY = (1..4).map { Page("easy/$it", "Easy $it", listOf(101, 102, 103)) }

        /** The library story [library] adds. */
        val GAMMA = listOf(
            Page("gamma/one", "Both", listOf(101, 102), listOf("made", "dake")),
            Page("gamma/two", "Again", listOf(101, 102, 103)),
        )

        /** The library story [assumes] adds. */
        val DELTA = listOf(
            Page("delta/one", "Rain", listOf(101, 102, 104, 105, 106, 110, 107)),
            Page("delta/two", "Sky", listOf(110, 107, 108, 109)),
        )

        /** The foundation story [waitsOnWords] adds. */
        val ZETA = listOf(Page("zeta/one", "Moon", listOf(101, 104)), Page("zeta/two", "Stars", listOf(111, 112, 113, 114)))

        /** The library story [teacher] adds. */
        val THETA = listOf(Page("theta/one", "Sea", listOf(101, 111, 112, 113)))

        /** The library story [gatedLibrary] adds. */
        val EPSILON = listOf(
            Page("epsilon/one", "Gate", listOf(101, 110), listOf("shika"), brings = "shika"),
            Page("epsilon/two", "After", listOf(110, 107, 108, 109)),
        )

        /** The kana warm-ups the extras add: ユキ saying 猫, then 犬. */
        val WARM_UPS = listOf(Page("warm/one", "Vowels", listOf(101), speaker = "ユキ"), Page("warm/two", "The k row", listOf(102)))

        /** Lines using まで, for "From your stories" (core TopicLines). */
        const val LINES = """{"made": [["alpha/one",0,0,3,4,[0]],["beta/one",0,0,3,4,[0]],["beta/two",0,0,1,2,[0]]]}"""

        /** Grammar topics, each of one point with the same id: まで (N5), だけ (N5) and しか (N4, gated). */
        val TOPICS = listOf("made" to "まで", "dake" to "だけ", "shika" to "しか")

        /**
         * The "most common N5 words" for the gate on N4 grammar, [StoryPath.GATE] of them: Alpha 1's three, and
         * others no chapter has (nor the dictionary, which the count doesn't need) for a test to start.
         */
        val COMMON = listOf(101L, 102L, 103L) + (1L..StoryPath.GATE - 3L).map { 10_000 + it }
    }
}
