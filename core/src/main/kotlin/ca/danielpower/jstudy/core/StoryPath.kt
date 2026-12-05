package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * English beside the Japanese, shown before paragraph [before] (after the
 * last one when it's the paragraph count). In a grammar topic's page, a
 * paragraph is a line, and the note sits between them; in a chapter, it
 * opens from a marker at the end of the paragraph before. On a grammar page,
 * [more] puts it under "More on …", folded.
 */
data class LessonNote(val before: Int, val text: String, val more: Boolean = false)

/**
 * Japanese that comes with the app: a chapter of a story, or a grammar
 * topic's page. Its [title] is English (or, for a grammar topic, the
 * pattern) and isn't read; only the [body] counts.
 */
data class PathStory(
    /** Stable across app updates, so a read chapter stays read. */
    val id: String,
    val title: String,
    val body: String,
    /** English for each sentence of the body, in order. */
    val translations: List<String>,
    /** The grammar points it teaches (ids from [grammarPoint]): a chapter's topic, before you read it. */
    val teaches: List<String> = emptyList(),
    /** English between the paragraphs: a grammar topic's explanations, or a chapter's culture notes. */
    val notes: List<LessonNote> = emptyList(),
    /** A grammar topic's page, rather than a chapter. */
    val lesson: Boolean = false,
    /** Words the reader gets wrong in it, as written, with their reading ([Reader.words]). */
    val readings: Map<String, String> = emptyMap(),
    /**
     * The sense it teaches for a word whose first dictionary sense isn't the
     * one it means: the word as written (or its dictionary form) to the
     * sense's number, counting from 1 as the word's page does (うまい: 2,
     * delicious). See [StorySenses].
     */
    val senses: Map<String, Int> = emptyMap(),
    /**
     * The dictionary entry it means for a word the reader matches to the
     * wrong one: the word as written (or its dictionary form) to the entry's
     * id (ベース: 2845313, the bass guitar, not "base"). It holds for that
     * spelling in every story.
     */
    val entries: Map<String, Long> = emptyMap(),
    /** Cast names written in katakana, read as names even where the dictionary has a word spelled the same (リン, not 燐). */
    val names: Set<String> = emptySet(),
)

/**
 * Someone in a story, as the chapter that introduces them describes them, and how they sound;
 * their name in [english] when it isn't just its romaji (アレックス: Alex).
 */
data class CastMember(val name: String, val about: String, val voice: CastVoice? = null, val english: String? = null)

/** One chapter of a story: [number] counts from 1. */
data class Chapter(
    val story: PathStory,
    val number: Int,
    /** The grammar topic it introduces before you read it, if any. */
    val topic: String?,
    /** The people you meet in it. */
    val meets: List<CastMember>,
    /** What happens in it, in a line, for the story tools' summaries. */
    val plot: String = "",
    /**
     * Kana its preview introduces ahead of the text that needs them (アレックス's
     * ア, レ, ク and ス a chapter before he's named). Any kana no chapter lists is
     * introduced by the first chapter whose text uses it ([StoryKana]).
     */
    val kana: List<String> = emptyList(),
)

/**
 * A story that comes with the app, as one or more chapters. Each chapter
 * opens on its own once its words and grammar are within reach.
 * Read in order, after the stories in [after], every chapter is.
 */
data class PathSeries(
    val id: String,
    /** English, with Japanese where it fits. */
    val title: String,
    val blurb: String,
    /** Story ids, or chapter ids for the chapters up to and including that one. */
    val after: List<String>,
    val chapters: List<Chapter>,
    /** Uses only what [after] teaches, so it's something new to read with nothing new to learn. */
    val side: Boolean = false,
    /** The Fish Audio voice its narration is recorded in, when it isn't the stories' usual one. */
    val narrator: String? = null,
    /**
     * A warm-up before the stories, for learners new to kana: chapter n
     * teaches the kana course's nth set and uses only kana taught by then.
     * Its words aren't learned, and no story follows it, so the path stands
     * without it.
     */
    val prologue: Boolean = false,
) {
    /** A one-chapter story opens straight to its chapter, with no chapter list. */
    val single get() = chapters.size == 1
}

/**
 * Grammar taught before the chapter that first needs it: one or more
 * related points (から and まで), a line or two on them, and a page to look
 * back at with the examples and fuller notes.
 */
data class GrammarTopic(
    val id: String,
    /** The pattern, as textbooks write it ("～て (ください)"). */
    val title: String,
    /** A few words of English ("Asking, linking"). */
    val titleEn: String,
    val points: List<String>,
    /** What it does, in a sentence or two. */
    val summary: String,
    /** Its full page: the examples, with notes between them. */
    val page: PathStory,
    /** The table of forms shown after the first example, for a topic that changes a word's form. */
    val forms: LessonForms? = null,
    /** The first of the page's examples folded under "More on …"; all of them are shown when it's their count. */
    val moreAt: Int = paragraphs(page.body).size,
) {
    /** The first example and its English, shown with the summary. */
    val example: Pair<String, String>? get() = page.body.lineSequence().firstOrNull()?.let { it to page.translations.first() }
}

/**
 * Where a story branches off another: [at] is that chapter's place among all the chapters in path order
 * (the latest, when it follows more than one), and [read] whether you've read all it follows. A branch opens by its words, not by that chapter, so [label] and
 * [short] say "After …" only once you have, and "Set after …" before. [short] leaves out the chapter's title.
 */
data class BranchPoint(val at: Int, val read: Boolean, val label: String, val short: String)

/** Every story and grammar topic that comes with the app. */
data class StoryCatalog(
    val series: List<PathSeries>,
    val grammar: List<GrammarTopic>,
    /** The voices the stories are recorded in. */
    val voices: RecordedVoices = RecordedVoices(),
    /** What each name in the stories that isn't one of the cast is, in a line (成田: Narita, Tokyo's main international airport), from tools/stories/names.json. */
    val names: Map<String, String> = emptyMap(),
) {
    /**
     * What the name [name] is, for the word pane: its line in [names], or the
     * `about` of the chapter that introduces them, capitalized as names.json
     * writes its lines. That's the first chapter met in reading order, so a
     * fuller `about` where they're met again can't give the story away.
     */
    fun nameGloss(name: String): String? =
        names[name] ?: introduction(name)?.about?.replaceFirstChar { it.uppercaseChar() }

    /**
     * [name] in English, in a word or two: a cast member's `english` (Alex),
     * else the head of its line in [names] (Narita). Null for a name that's
     * just its romaji (ケンタ) or isn't a name.
     */
    fun englishName(name: String): String? =
        chapters.firstNotNullOfOrNull { (_, c) -> c.meets.firstNotNullOfOrNull { m -> m.english?.takeIf { m.name == name } } }
            ?: names[name]?.substringBefore(", ")?.substringBefore(": ")

    /** [name] as the chapter that introduces them describes them: of the chapters that meet them, one no other is read before. */
    fun introduction(name: String): CastMember? {
        val meetings = chapters.filter { (_, c) -> c.meets.any { it.name == name } }
        val first = meetings.firstOrNull { m -> meetings.none { it != m && readBefore(it, m) } } ?: meetings.firstOrNull()
        return first?.second?.meets?.first { it.name == name }
    }

    /** Whether chapter [a] is read before [b]: earlier in the same story, or in the stories [b]'s story follows (`after`). */
    private fun readBefore(a: Pair<PathSeries, Chapter>, b: Pair<PathSeries, Chapter>): Boolean =
        if (a.first.id == b.first.id) a.second.number < b.second.number else a.second.story.id in earlier(b.first, HashSet())

    /** The ids of the chapters read before [series]: the stories it follows, or a story up to the chapter it names, and theirs. */
    private fun earlier(series: PathSeries, seen: MutableSet<String>): Set<String> = buildSet {
        if (!seen.add(series.id)) return@buildSet
        for (id in series.after) {
            val (s, upTo) = this@StoryCatalog.series.firstOrNull { it.id == id }?.let { it to it.chapters.size }
                ?: this@StoryCatalog.series.firstOrNull { s -> s.chapters.any { it.story.id == id } }?.let { s -> s to s.chapters.first { it.story.id == id }.number }
                ?: continue
            s.chapters.take(upTo).forEach { add(it.story.id) }
            addAll(earlier(s, seen))
        }
    }

    /**
     * How a branch point names the `after` [id]: a story's title ("Arrival"), or a chapter in one, by number
     * and title ("Ramen night 3 · Which one?"; a one-chapter story by its title alone).
     */
    fun branchesFrom(id: String): String? {
        series.firstOrNull { it.id == id }?.let { return it.title }
        val (s, c) = chapters.firstOrNull { it.second.story.id == id } ?: return null
        return if (s.single) s.title else "${s.title} ${c.number} · ${c.story.title}"
    }

    /**
     * Where [series] branches off, given the chapters you've [read] (by id): each `after` is the chapter it
     * names, or a whole story's last chapter, read once all of that story is. [BranchPoint.at] is the latest
     * of them, and the branch point is read once they all are. It's named for the latest, or until then the
     * latest you haven't read. Null when it follows nothing. Places are in path order, so a branch leaving
     * from inside another branch story needs that story listed in reading order.
     */
    fun branchPoint(series: PathSeries, read: Set<String>): BranchPoint? {
        val all = chapters
        val afters = series.after.mapNotNull { id ->
            val whole = this.series.firstOrNull { it.id == id }
            val at = all.indexOfFirst { it.second.story.id == (whole?.chapters?.lastOrNull()?.story?.id ?: id) }
            if (at < 0) null else id to at
        }
        val at = afters.maxOfOrNull { it.second } ?: return null
        val unread = afters.filterNot { isRead(it.first, read) }
        val (id, place) = unread.ifEmpty { afters }.maxBy { it.second }
        val from = branchesFrom(id) ?: return null
        val (s, c) = all[place]
        val name = if (this.series.any { it.id == id } || s.single) s.title else "${s.title} ${c.number}"
        return if (unread.isEmpty()) BranchPoint(at, true, "After $from", "After $name")
        else BranchPoint(at, false, "Set after $from · not read yet", "Set after $name")
    }

    /**
     * Whether [series] is off the main line: a side story, or one that follows a chapter rather than whole
     * stories, so it runs alongside that one. Open main-line stories are offered before these (#516).
     */
    fun isBranch(series: PathSeries) = series.side || series.after.any { a -> this.series.none { it.id == a } }

    /** Whether all that the `after` [id] asks for is in [read]: that chapter, or every chapter of that story. */
    private fun isRead(id: String, read: Set<String>) =
        series.firstOrNull { it.id == id }?.chapters?.all { it.story.id in read } ?: (id in read)

    /**
     * The stories finishing chapter [id] lets you go on to: those whose `after` names it, or its story
     * when it's that story's last chapter, and whose other `after`s are read too ([read]).
     */
    fun branchesAt(id: String, read: Set<String>): List<PathSeries> {
        val done = read + id
        fun names(after: String) = after == id || series.firstOrNull { it.id == after }?.chapters?.lastOrNull()?.story?.id == id
        return series.filter { s -> s.after.any(::names) && s.after.all { isRead(it, done) } }
    }

    /** Every chapter with its story, in path order. Kept, since much looks through it, once per story or more. */
    val chapters: List<Pair<PathSeries, Chapter>> by lazy { series.flatMap { s -> s.chapters.map { s to it } } }

    fun topic(id: String?): GrammarTopic? = grammar.firstOrNull { it.id == id }

    /** The topic a grammar point belongs to. */
    fun topicOf(point: String): GrammarTopic? = grammar.firstOrNull { point in it.points }

    /** The chapters that introduce [topic], in order. */
    fun teaching(topic: String): List<Pair<PathSeries, Chapter>> = chapters.filter { it.second.topic == topic }

    /**
     * The topic chapter [id] teaches as you read it, shown as new there: only
     * on a first reading ([read] holds the chapters you've finished), and
     * only while no other chapter that lists the topic is read, since
     * whichever you reach first teaches it. Nor is a topic you knew before
     * reading ([knew] holds those points, such as your reading level's),
     * whose lesson was skipped.
     */
    fun teaches(id: String, read: Set<String>, knew: Set<String> = emptySet()): GrammarTopic? {
        if (id in read) return null
        val topic = topic(chapters.firstOrNull { it.second.story.id == id }?.second?.topic) ?: return null
        if (knew.containsAll(topic.points)) return null
        return topic.takeIf { teaching(topic.id).none { it.second.story.id in read } }
    }

    /** Everyone in the stories, each once, in the order the stories list them. */
    val cast: List<CastMember> get() = chapters.flatMap { it.second.meets }.distinctBy { it.name }
}

/**
 * The first chapter with something new to you ([StoryPath.start]): chapter
 * [chapter] of story [story], both counted from 0. What comes before it is
 * already at your level: the first [story] stories whole, and that many
 * chapters of the next.
 */
data class PathStart(val story: Int, val chapter: Int) {
    /** Whether chapter [chapter] of story [story] comes before the start. */
    fun before(story: Int, chapter: Int) = story < this.story || (story == this.story && chapter < this.chapter)
}

/** A word a step counts: its dictionary entry, or only its dictionary form when it has none. */
data class StepWord(val wordId: Long?, val lemma: String) {
    /** Identifies the word for counting, as [ReadingWord.key] does. */
    val key: String get() = wordId?.toString() ?: lemma
}

/** What a step asks of you: the words and grammar its Japanese uses. */
data class StepNeeds(
    /** Each counted word once, in the order they first appear. */
    val words: List<StepWord>,
    /** How many counted words there are, repeats included. */
    val running: Int,
    /** The grammar points its Japanese uses. */
    val grammar: Set<String>,
    /** The grammar points it teaches, for a lesson. */
    val teaches: Set<String>,
) {
    /** How many new words it may have: 3% of its running words, and at least [StoryPath.MIN_NEW]. */
    val allowance get() = (running * 3 / 100).coerceAtLeast(StoryPath.MIN_NEW)
}

/** What a step's [needs] leave to learn, for someone who knows some of it. */
data class StepGap(val words: List<StepWord>, val grammar: List<String>, val allowance: Int) {
    /** Open to read: few enough new words, and no grammar that hasn't been taught. */
    val ready get() = words.size <= allowance && grammar.isEmpty()

    /** The words reading it would start as new cards: dictionary words only, not names. */
    val newWords get() = words.count { it.wordId != null }
}

/**
 * The bundled stories, whose chapters introduce new words and grammar in
 * place of the study queue. A chapter opens once it has few enough new
 * words and uses only grammar you've seen or it teaches. A chapter
 * teaches one grammar topic at most, before you read it.
 */
object StoryPath {
    const val MIN_NEW = 3

    fun parse(json: String): StoryCatalog {
        val root = Json.parseToJsonElement(json).jsonObject
        fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
        fun JsonObject.texts(key: String) = this[key]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        fun JsonObject.notes() = this["notes"]?.jsonArray.orEmpty().map { n ->
            val note = n.jsonObject
            LessonNote(note.getValue("before").jsonPrimitive.int, note.text("text"), note["more"]?.jsonPrimitive?.boolean ?: false)
        }
        val names = root.getValue("series").jsonArray.flatMap { e ->
            e.jsonObject.getValue("chapters").jsonArray.flatMap { c -> c.jsonObject["meets"]?.jsonArray.orEmpty() }
        }.map { it.jsonObject.text("name") }.filter { Kana.isKana(it) }.toSet()
        val grammar = root["grammar"]?.jsonArray.orEmpty().map { e ->
            val o = e.jsonObject
            val id = o.text("id")
            val page = PathStory(
                id = "grammar/$id",
                title = o.text("title"),
                body = o.text("body"),
                translations = o.texts("translations"),
                notes = o.notes(),
                lesson = true,
                names = names,
            )
            GrammarTopic(
                id = id,
                title = o.text("title"),
                titleEn = o.text("title_en"),
                points = o.texts("points"),
                summary = o.text("summary"),
                page = page,
                forms = o["forms"]?.jsonObject?.let { f ->
                    LessonForms(
                        head = f.texts("head"),
                        rows = f.getValue("rows").jsonArray.map { r ->
                            val cells = r.jsonArray.map { it.jsonPrimitive.content }
                            FormRow(cells.dropLast(1), cells.last())
                        },
                    )
                },
                moreAt = o["more_at"]?.jsonPrimitive?.int ?: paragraphs(page.body).size,
            )
        }
        val topics = grammar.associateBy { it.id }
        val series = root.getValue("series").jsonArray.map { e ->
            val o = e.jsonObject
            PathSeries(
                id = o.text("id"),
                title = o.text("title"),
                blurb = o["blurb"]?.jsonPrimitive?.content.orEmpty(),
                after = o.texts("after"),
                side = o["side"]?.jsonPrimitive?.boolean ?: false,
                narrator = o["narrator"]?.jsonPrimitive?.content?.ifBlank { null },
                prologue = o["prologue"]?.jsonPrimitive?.boolean ?: false,
                chapters = o.getValue("chapters").jsonArray.mapIndexed { i, c ->
                    val ch = c.jsonObject
                    val topic = ch["topic"]?.jsonPrimitive?.content
                    Chapter(
                        story = PathStory(
                            id = ch.text("id"),
                            title = ch.text("title"),
                            body = ch.text("body"),
                            translations = ch.texts("translations"),
                            teaches = topic?.let { topics[it]?.points }.orEmpty(),
                            notes = ch.notes(),
                            readings = ch["readings"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content },
                            senses = ch["senses"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.int },
                            entries = ch["entries"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.long },
                            names = names,
                        ),
                        number = i + 1,
                        topic = topic,
                        meets = ch["meets"]?.jsonArray.orEmpty().map { m ->
                            val member = m.jsonObject
                            val voice = member["voice"]?.jsonPrimitive?.content?.let { CastVoice.parse(it, member["pitch"]?.jsonPrimitive?.floatOrNull) }
                            CastMember(member.text("name"), member.text("about"), voice, member["english"]?.jsonPrimitive?.content)
                        },
                        plot = ch["plot"]?.jsonPrimitive?.content.orEmpty(),
                        kana = ch.texts("kana"),
                    )
                },
            )
        }
        val voices = root["voices"]?.jsonObject?.let { v ->
            RecordedVoices(
                model = v["model"]?.jsonPrimitive?.content.orEmpty(),
                narrator = v["narrator"]?.jsonPrimitive?.content.orEmpty(),
                cast = v["cast"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content },
                // Measured for one model; for another, they're measured again.
                gains = root["levels"]?.jsonObject
                    ?.takeIf { it["model"]?.jsonPrimitive?.content == v["model"]?.jsonPrimitive?.content }
                    ?.get("gains")?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.double },
                labels = v["labels"]?.jsonObject.orEmpty().mapNotNull { (k, id) ->
                    VoiceKind.entries.firstOrNull { it.name.equals(k, ignoreCase = true) }?.let { it to id.jsonPrimitive.content }
                }.toMap(),
            )
        } ?: RecordedVoices()
        val glosses = root["names"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content }
        return StoryCatalog(series, grammar, voices, glosses)
    }

    /**
     * Each chapter's needs, as the story tools write them to stories/needs.json
     * when the stories change, so the app doesn't read every chapter to find them.
     * A word is its entry id and dictionary form, or just the form when it has no entry.
     */
    fun writeNeeds(needs: Map<String, StepNeeds>): String =
        needs.entries.joinToString(",\n", "{\n", "\n}\n") { (id, n) ->
            val entry = buildJsonObject {
                put("running", n.running)
                putJsonArray("grammar") { n.grammar.sorted().forEach { add(it) } }
                putJsonArray("words") {
                    for (w in n.words) addJsonArray { w.wordId?.let { add(it) }; add(w.lemma) }
                }
            }
            // A chapter a line, so a change to one shows as a change to its line.
            " ${JsonPrimitive(id)}: $entry"
        }

    /** The needs [writeNeeds] wrote, with what each chapter teaches from [catalog]. */
    fun parseNeeds(json: String, catalog: StoryCatalog): Map<String, StepNeeds> {
        val root = Json.parseToJsonElement(json).jsonObject
        return catalog.chapters.associate { (_, c) ->
            val o = root[c.story.id]?.jsonObject ?: error("stories/needs.json has no ${c.story.id}")
            c.story.id to StepNeeds(
                words = o.getValue("words").jsonArray.map { w ->
                    val parts = w.jsonArray.map { it.jsonPrimitive }
                    StepWord(parts.first().longOrNull.takeIf { parts.size == 2 }, parts.last().content)
                },
                running = o.getValue("running").jsonPrimitive.int,
                grammar = o.getValue("grammar").jsonArray.map { it.jsonPrimitive.content }.toSet(),
                teaches = c.story.teaches.toSet(),
            )
        }
    }

    /** The words [paragraphs] count, each once, in the order they first appear. */
    fun words(paragraphs: List<List<ReadingWord>>): List<ReadingWord> =
        paragraphs.flatten().filter { it.kind == WordKind.WORD }.distinctBy { it.key }

    /** What reading [story] asks of you, from its [paragraphs] as the story tools read them. */
    fun needs(story: PathStory, paragraphs: List<List<ReadingWord>>): StepNeeds {
        val all = paragraphs.flatten()
        val counted = all.filter { it.kind == WordKind.WORD }
        return StepNeeds(
            words = counted.distinctBy { it.key }.map { StepWord(it.wordId, it.lemma) },
            running = counted.size,
            grammar = all.flatMap { w -> w.grammar.map { it.point.id } }.toSet(),
            teaches = story.teaches.toSet(),
        )
    }

    /** Of a story's [words], the ones still to learn. A word with no dictionary entry can't be learned, so it always counts. */
    /**
     * Whether a word with its recognition card in [state] (null for none) isn't new to a chapter: anything
     * past new, whether read, marked known, imported or filled in from your level, or suspended.
     */
    fun started(state: CardState?, suspended: Boolean) = state != null && (state != CardState.NEW || suspended)

    fun newWords(words: List<StepWord>, isKnown: (Long) -> Boolean): List<StepWord> =
        words.filter { w -> w.wordId?.let(isKnown) != true }

    /** What's left of [needs] to learn, given the words and grammar you know. */
    fun gap(needs: StepNeeds, isKnown: (Long) -> Boolean, seenGrammar: Set<String>) = StepGap(
        words = newWords(needs.words, isKnown),
        grammar = (needs.grammar - needs.teaches - seenGrammar).sorted(),
        allowance = needs.allowance,
    )

    /**
     * Whether a locked chapter opens with a lesson you can take now (#382): it's waiting only on grammar,
     * its new words already fit, and every point it's missing has a lesson that's open, its teaching
     * chapter open and unread ([lessonOpen]). The lesson comes before that chapter, so taking it opens this one.
     */
    fun opensWithLesson(gap: StepGap, lessonOpen: (String) -> Boolean): Boolean =
        !gap.ready && gap.words.size <= gap.allowance && gap.grammar.isNotEmpty() && gap.grammar.all(lessonOpen)

    /**
     * What opens [gaps], a story's locked chapters, in a few words: the main
     * thing missing. Grammar you haven't met comes first, since no words
     * open a chapter without it: the lesson for the first chapter's first
     * point that has one. [lesson] gives a point's topic title and, when
     * there's one, the chapter that teaches it in short ("Arrival 7"), since
     * that chapter is what opens the lesson. Else how many more of their
     * words to learn, the most any of them needs. Null when neither says.
     */
    fun opensAfter(gaps: List<StepGap>, lesson: (String) -> Pair<String, String?>?): String? {
        gaps.firstNotNullOfOrNull { g -> g.grammar.firstNotNullOfOrNull(lesson) }?.let { (title, where) ->
            return "after the $title lesson" + where?.let { " ($it)" }.orEmpty()
        }
        val words = gaps.maxOfOrNull { it.words.size - it.allowance } ?: return null
        val whose = if (gaps.size == 1) "its" else "their"
        return when {
            words <= 0 -> null
            words == 1 -> "after 1 more of $whose words"
            else -> "after $words more of $whose words"
        }
    }

    /**
     * Where you start on the path: the first chapter, in path order, with
     * something new to you: a word to learn, grammar you haven't met (its
     * own topic included) or a kana you haven't practised ([newKana], by
     * story and chapter index). [stories] holds each story's chapters'
     * needs. With nothing new anywhere, it's the very start: there's no
     * later place to begin. [isKnown] and [met] should be what you knew
     * before reading (your level, an import, words marked known), so reading
     * never moves the start.
     */
    fun start(stories: List<List<StepNeeds>>, isKnown: (Long) -> Boolean, met: Set<String>, newKana: (Int, Int) -> Boolean): PathStart {
        for ((s, chapters) in stories.withIndex()) {
            for ((c, n) in chapters.withIndex()) {
                val new = newWords(n.words, isKnown).any { it.wordId != null } || !met.containsAll(n.grammar + n.teaches) || newKana(s, c)
                if (new) return PathStart(s, c)
            }
        }
        return PathStart(0, 0)
    }

    /**
     * Reads every step that's open, learning what it teaches, until none is
     * left, starting from no words and no grammar. Returns the
     * indexes read, in order; any step missing can never be reached.
     *
     * Reading a step only adds to what you know, and knowing more never
     * closes a step, so this finds everything reachable. It also means no
     * order can get stuck: whatever you've read, the first step of this
     * order you haven't is open to you.
     */
    fun solve(steps: List<StepNeeds>): List<Int> {
        val words = HashSet<String>()
        val grammar = HashSet<String>()
        val order = ArrayList<Int>()
        val left = steps.indices.toMutableList()
        while (true) {
            val i = left.firstOrNull { i ->
                val s = steps[i]
                s.words.count { it.wordId == null || it.key !in words } <= s.allowance &&
                    grammar.containsAll(s.grammar - s.teaches)
            } ?: return order
            left.remove(i)
            order += i
            words += steps[i].words.map { it.key }
            grammar += steps[i].grammar + steps[i].teaches
        }
    }
}
