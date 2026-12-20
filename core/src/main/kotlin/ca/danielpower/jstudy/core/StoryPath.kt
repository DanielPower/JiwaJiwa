package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import java.time.Instant

/**
 * English beside the Japanese, shown before paragraph [before] (after the
 * last one when it's the paragraph count). In a grammar topic's page, a
 * paragraph is a line, and the note sits between them; in a chapter, it
 * opens from a marker at the end of the paragraph before. On a grammar page,
 * [more] puts it under "More on …", folded.
 */
data class LessonNote(val before: Int, val text: String, val more: Boolean = false)

/**
 * A stage line (#2194): a short line of English narration in an N5 foundation story ("Yuki points at the ticket
 * machine."), drawn on a line of its own before paragraph [before], or after the last where [before] is the paragraph
 * count. It isn't Japanese to read: no words, no voice, no translation, nothing counted.
 */
data class StageLine(val before: Int, val text: String)

/** [stages] by the paragraph each is drawn before, in order. */
fun stagesBefore(stages: List<StageLine>): Map<Int, List<String>> = stages.groupBy({ it.before }, { it.text })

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
    /**
     * The grammar points it teaches (ids from [grammarPoint]) whatever you know: a chapter's word topic
     * (counting, これ / それ), whose points no text uses, so no gap can bring it in.
     */
    val teaches: List<String> = emptyList(),
    /** English between the paragraphs: a grammar topic's explanations, or a chapter's culture notes. */
    val notes: List<LessonNote> = emptyList(),
    /** Its stage lines, in order (#2194). */
    val stages: List<StageLine> = emptyList(),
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
     * The gloss it teaches for a word, where the sense's brief would mislead:
     * the word as written (or its dictionary form) to one of a sense's
     * glosses, with or without its notes (浴びる: "to dash over oneself (e.g.
     * water)", #768). Written in `senses` in place of a number. See [StorySenses].
     */
    val glosses: Map<String, String> = emptyMap(),
    /**
     * The dictionary entry it means for a word the reader matches to the
     * wrong one: the word as written (or its dictionary form) to the entry's
     * id (ベース: 2845313, the bass guitar, not "base"). It holds for that
     * spelling in every story.
     */
    val entries: Map<String, Long> = emptyMap(),
    /** Names written in kana, the cast's and those a story's `names` lists, read as names even where the dictionary has a word spelled the same (リン, not 燐; マル, not 丸). */
    val names: Set<String> = emptySet(),
    /**
     * Its first paragraph, as written: a chapter's preview. The app's index (path.json) has only this
     * of the text, and the rest comes with the chapter's story's file when it's read ([StoryPath.split]).
     */
    val first: String = paragraphs(body).firstOrNull().orEmpty(),
    /** How its speakers' names are drawn: the chapter's own setting, else its story's. */
    val speakerLabels: SpeakerLabels = SpeakerLabels.SHOWN,
    /** The paragraphs a new scene starts at, for [SpeakerLabels.FIRST]: where the chapter has a scene marker. */
    val sceneStarts: Set<Int> = emptySet(),
) {
    /** Each paragraph's speaker as the reader draws it: null for narration and for a name left out. */
    fun shownSpeakers(): List<String?> {
        val speakers = Speech.speakers(body)
        val texts = paragraphs(body).map { Speech.of(it).text }
        return speakerLabels.shown(speakers, Speech.messages(speakers, texts), sceneStarts)
    }
}

/** Someone in a story, as the chapter that introduces them describes them, and how they sound. */
data class CastMember(
    val name: String,
    val about: String,
    val voice: CastVoice? = null,
    /** Someone from the foundation met again in a library story, so it stands alone (#684); a learner who knows them isn't told they met them. */
    val cameo: Boolean = false,
    /** Introduced by their story's [PathSeries.premise] (Alex, who tells Arrival), so no end page calls them a new face (#1286). */
    val premise: Boolean = false,
)

/** One chapter of a story: [number] counts from 1. */
data class Chapter(
    val story: PathStory,
    val number: Int,
    /**
     * A word topic it teaches before you read it (counting, これ / それ): one whose points no text
     * uses, so it can't be brought in by its text the way every other lesson is ([StepGap.lesson]).
     */
    val topic: String?,
    /** The people you meet in it. */
    val meets: List<CastMember>,
    /** What happens in it, in a line, for the story tools' summaries. */
    val plot: String = "",
    /** The scene, set for a learner about to read it, without the ending (#2169). Empty where it isn't written yet. */
    val description: String = "",
    /** The brief its thumbnail is drawn from (#2169): the setting, who's there and what's worth showing. */
    val image: String = "",
    /** The id of an earlier chapter whose thumbnail this one shares, in place of an [image] of its own; rare. */
    val imageShared: String = "",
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
    /** The Fish Audio voice its narration is recorded in, when it isn't the stories' usual one. */
    val narrator: String? = null,
    /**
     * A warm-up before the stories, for learners new to kana: chapter n
     * teaches the kana course's nth set and uses only kana taught by then.
     * Its words aren't learned, and no story follows it, so the path stands
     * without it.
     */
    val prologue: Boolean = false,
    /**
     * Chapters moved in from a story of their own that are new to anyone who'd already passed this one:
     * each one's id, and when the app that moved it came out, in epoch milliseconds ([StoryCatalog.movedPast]).
     */
    val moved: Map<String, Long> = emptyMap(),
    /** Its place in the library (#684): a library story is off the main line ([StoryCatalog.isBranch]). */
    val kind: StoryKind = if (prologue) StoryKind.PROLOGUE else StoryKind.FOUNDATION,
    /** For a library story, the foundation or core chapter it starts from. */
    val from: String? = null,
    /** A library story's genres from tools/stories/genres.json, its primary first. */
    val genres: List<String> = emptyList(),
    /** The JLPT level it reads at ("N5"), shown only to learners who picked a level. */
    val level: String? = null,
    /** A library story from before the foundation's end with a cast of its own (StoryTools.earlyTier, #684). */
    val earlyTier: Boolean = false,
    /** A library story set in the foundation's scenes with its cast (`"setting": "foundation"`). */
    val setInFoundation: Boolean = false,
    /**
     * Who the story is about and why, shown at its opening, over its first chapter the first time it's read
     * (#1286), so a beginner knows who "I" is. Most stories have none: their blurb is enough.
     */
    val premise: String? = null,
    /** The [premise] in a sentence, for Home's card offering the story's first chapter. */
    val premiseShort: String? = null,
    /**
     * The story id this one carries on from, when it's one story split in two (Summer to Snow from The Share House,
     * #1356): the finish page of that story's last chapter says so. Set by hand, as most stories that follow another
     * start a new one, so saying "the story carries on" there would be wrong.
     */
    val continues: String? = null,
    /**
     * What that finish page says in place of "The story carries on in …", for a hand-off the title alone doesn't
     * tell: Goodbye ends Alex's year, and New Housemate starts the next spring with a new narrator (#1468).
     */
    val continuesLine: String? = null,
) {
    /** A one-chapter story opens straight to its chapter, with no chapter list. */
    val single get() = chapters.size == 1
}

/** Where a story sits: the shared foundation, the optional N4 core, the library by genre, or the kana warm-ups. */
enum class StoryKind(val id: String) {
    FOUNDATION("foundation"),
    CORE("core"),
    LIBRARY("library"),
    PROLOGUE("prologue");

    companion object {
        fun parse(id: String) = entries.firstOrNull { it.id == id }
    }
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
    /**
     * Taught before the N4 gate existed, so not held to it, though its first point is N4 or harder
     * ([gated]). Only the topics taught by then have it (#534).
     */
    val early: Boolean = false,
    /**
     * What each form in [title] means, where [titleEn] gives them different ones, so a chapter
     * that uses only some of them is told only theirs ([Lessons.meaningUsed]).
     */
    val formsEn: List<String>? = null,
    /**
     * Opens with its own first line before every chapter, never the chapter's ([StoryPath.leads]): where the
     * chapter's lines would pull the eye off the point with a word not met yet or a hard name, as は's before
     * Tokyo, 下北沢は、わかる？, did (#2139).
     */
    val ownLead: Boolean = false,
    /**
     * A chapter's line it leads with keeps its speaker's name, as who says it is the point: polite or casual.
     * Every other lesson shows the line plain, with no name or quote marks (#2139).
     */
    val speaker: Boolean = false,
) {
    /**
     * Opens only once you've started [StoryPath.GATE] of the most common N5 words: a topic whose first
     * point is N4 or harder, unless it's [early].
     */
    val gated: Boolean get() = !early && (points.firstOrNull()?.let(::grammarPoint)?.level ?: 5) <= 4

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
/** A library genre: its id as stories name it, and its English label. */
data class Genre(val id: String, val label: String)

data class StoryCatalog(
    val series: List<PathSeries>,
    val grammar: List<GrammarTopic>,
    /** The voices the stories are recorded in. */
    val voices: RecordedVoices = RecordedVoices(),
    /** What each name in the stories that isn't one of the cast is, in a line (成田: Narita, Tokyo's main international airport), from tools/stories/names.json. */
    val names: Map<String, String> = emptyMap(),
    /** The library's genres in the order Read shows them (tools/stories/genres.json); a library story's `genres` ids are among them. */
    val genres: List<Genre> = emptyList(),
) {
    /**
     * What the name [name] is, for the word pane: its line in [names], or the
     * `about` of the chapter that introduces them, capitalized as names.json
     * writes its lines. That's the first chapter met in reading order, so a
     * fuller `about` where they're met again can't give the story away.
     */
    fun nameGloss(name: String): String? =
        names[name] ?: introduction(name)?.about?.replaceFirstChar { it.uppercaseChar() }

    /** [name] as the chapter that introduces them describes them: of the chapters that meet them, one no other is read before. */
    fun introduction(name: String): CastMember? {
        val meetings = chapters.filter { (_, c) -> c.meets.any { it.name == name } }
        val first = meetings.firstOrNull { m -> meetings.none { it != m && readBefore(it, m) } } ?: meetings.firstOrNull()
        return first?.second?.meets?.first { it.name == name }
    }

    /** Whether chapter [a] is read before [b]: earlier in the same story, or in the stories [b]'s story follows (`after`). */
    private fun readBefore(a: Pair<PathSeries, Chapter>, b: Pair<PathSeries, Chapter>): Boolean =
        if (a.first.id == b.first.id) a.second.number < b.second.number else a.second.story.id in earlier(b.first)

    private val firstSeries by lazy { HashMap<String, PathSeries>().apply { series.forEach { putIfAbsent(it.id, it) } } }

    /** What an `after` [id] names: a story and all its chapters, or a story up to the chapter it names. */
    private fun afterOf(id: String): Pair<PathSeries, Int>? =
        firstSeries[id]?.let { it to it.chapters.size } ?: byChapter[id]?.let { (s, c) -> s to c.number }

    /** The ids of the chapters read before [series]: the stories it follows, or a story up to the chapter it names, and theirs. */
    private fun earlier(series: PathSeries, seen: MutableSet<String> = HashSet()): Set<String> = buildSet {
        if (!seen.add(series.id)) return@buildSet
        for (id in series.after) {
            val (s, upTo) = afterOf(id) ?: continue
            s.chapters.take(upTo).forEach { add(it.story.id) }
            addAll(earlier(s, seen))
        }
    }

    // Each story's `after` as the stories it names, and the other way round, for [followingPast].
    private val afters by lazy { series.associate { r -> r.id to r.after.mapNotNull(::afterOf) } }
    private val followedBy by lazy {
        HashMap<String, MutableList<String>>().apply { for ((r, to) in afters) for ((s, _) in to) getOrPut(s.id, ::ArrayList) += r }
    }
    private val following = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /**
     * The ids of the stories that have chapter [id] among their [earlier] ones: those naming it in their `after`,
     * and every story that follows one of those. Worked out once a chapter: every chapter's row asks it of each moved
     * chapter ([movedPast]), and walking every story's [earlier] for that grew with the square of the stories (#980).
     */
    private fun followingPast(id: String): Set<String> = following.getOrPut(id) {
        val out = HashSet<String>()
        val todo = ArrayDeque(afters.filter { (_, to) -> to.any { (s, upTo) -> s.chapters.take(upTo).any { it.story.id == id } } }.keys)
        while (todo.isNotEmpty()) {
            val r = todo.removeFirst()
            if (out.add(r)) followedBy[r]?.let(todo::addAll)
        }
        out
    }

    /**
     * How a branch point names the `after` [id]: a story's title ("Arrival"), or a chapter in one, by number
     * and title ("Ramen Night 3 · Which one?"; a one-chapter story by its title alone).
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
     * Whether [series] is off the main line: a library story, or one that follows a chapter rather than whole
     * stories, so it runs alongside that one. Open main-line stories are offered before these (#516).
     */
    fun isBranch(series: PathSeries) = series.kind == StoryKind.LIBRARY || series.after.any { a -> this.series.none { it.id == a } }

    /**
     * What a finish page says over Next when Next is [to], a story that [PathSeries.continues] [from], and [chapter]
     * is [from]'s last (#1356). Null for anything else; built from the title so no story needs words of its own.
     */
    fun continuesLine(from: PathSeries, chapter: Chapter, to: PathSeries): String? =
        if (to.continues == from.id && to.id != from.id && chapter.number == from.chapters.size) to.continuesLine ?: "The story carries on in ${to.title}." else null

    /**
     * Whether [chapter] was moved into [series] ([PathSeries.moved]) after you'd passed it: before the
     * move you'd read a later chapter of the story, or a chapter of a story that follows past it. The
     * chapters saved as read can't tell, since a moved chapter keeps its id. [readAt] is when chapter
     * [id] was last read, if it was.
     */
    fun movedPast(series: PathSeries, chapter: Chapter, readAt: (String) -> Long?): Boolean {
        val at = series.moved[chapter.story.id] ?: return false
        val later = series.chapters.drop(chapter.number) +
            followingPast(chapter.story.id).let { past -> this.series.filter { it.id in past } }.flatMap { it.chapters }
        return later.any { c -> readAt(c.story.id)?.let { it < at } == true }
    }

    /**
     * What a card says of a main-line story whose earlier one you haven't read, so opening it out of order
     * is a choice (#585): "Follows Yuki's Song · not read yet", naming the latest in path order of the
     * stories it follows with a chapter neither in [read] nor [passed] (at your level, or added behind you).
     * With some of that story [read], it's "not finished yet" (#1507): you may be on its last chapter.
     * Once you've read some of both, you aren't told: that story likely gained chapters since you passed it.
     * Null for a branch, which has its [branchPoint].
     */
    fun follows(series: PathSeries, read: Set<String>, passed: Set<String> = emptySet()): String? {
        if (isBranch(series)) return null
        val started = series.chapters.any { it.story.id in read }
        val unread = this.series.lastOrNull { s ->
            s.id in series.after &&
                s.chapters.any { it.story.id !in read && it.story.id !in passed } &&
                !(started && s.chapters.any { it.story.id in read })
        } ?: return null
        val begun = unread.chapters.any { it.story.id in read }
        return "Follows ${unread.title} · ${if (begun) "not finished yet" else "not read yet"}"
    }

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

    // The first chapter with an id wins, as a scan through [chapters] would find it.
    private val byChapter by lazy { HashMap<String, Pair<PathSeries, Chapter>>().apply { chapters.forEach { putIfAbsent(it.second.story.id, it) } } }
    private val byPage by lazy { grammar.associateBy { it.page.id } }

    /** Chapter [id] with its story, if it's one. */
    fun chapter(id: String): Pair<PathSeries, Chapter>? = byChapter[id]

    /** The grammar topic whose page is story [id], if it's one. */
    fun topicOfPage(id: String): GrammarTopic? = byPage[id]

    private val topics by lazy { grammar.associateBy { it.id } }
    private val byPoint by lazy { grammar.flatMap { t -> t.points.map { it to t } }.toMap() }

    fun topic(id: String?): GrammarTopic? = id?.let(topics::get)

    /** The topic a grammar point belongs to. */
    fun topicOf(point: String): GrammarTopic? = byPoint[point]

    /**
     * [seen] grammar points with every point of a topic any of them is in: a topic is met whole, by its lesson or
     * a reading level, so a point added to a topic later (～たらいいな to ～たら, #2118) is met by whoever met the topic,
     * not asked of them again as a lesson.
     */
    fun wholeTopics(seen: Set<String>): Set<String> =
        if (seen.isEmpty()) seen else seen + seen.mapNotNull(::topicOf).distinct().flatMap { it.points }

    /**
     * The topic [lesson] chapter [id] brings in, shown as new there as you
     * read it: only on a first reading ([read] holds the chapters you've
     * finished), and not a topic you knew before reading ([knew] holds those
     * points, such as your reading level's), whose lesson was skipped.
     * [lesson] is the topic its gap was missing before you took the lesson
     * ([StepGap.lesson]), or its word topic ([Chapter.topic]).
     */
    fun teaches(id: String, read: Set<String>, knew: Set<String> = emptySet(), lesson: String?): GrammarTopic? {
        if (id in read) return null
        val topic = topic(lesson) ?: return null
        return topic.takeUnless { knew.containsAll(it.points) }
    }

    private val bySeries by lazy { series.associateBy { it.id } }
    private fun seriesOf(id: String) = byChapter[id]?.first

    /**
     * The chapters read before [series], in order: the stories it follows
     * (`after`), or a story up to the chapter it names, and the ones they
     * follow. A library story is read after its `from` chapter instead, with
     * everything before it (#684). [missing] hears of an `after` that names
     * no story or chapter.
     */
    fun before(series: PathSeries, missing: (String) -> Unit = {}): List<Chapter> =
        (series.from?.takeIf { series.kind == StoryKind.LIBRARY }?.let(::listOf) ?: series.after).flatMap { id ->
            bySeries[id]?.let { before(it, missing) + it.chapters }
                ?: seriesOf(id)?.let { s -> before(s, missing) + s.chapters.takeWhile { it.story.id != id } + s.chapters.first { it.story.id == id } }
                ?: emptyList<Chapter>().also { missing(id) }
        }.distinct()

    /** The topics a chapter with [needs] uses: those of its grammar points, and its word topic. */
    fun topicsIn(chapter: Chapter, needs: StepNeeds): List<String> =
        (needs.grammar.mapNotNull { topicOf(it)?.id } + listOfNotNull(chapter.topic)).distinct()

    /**
     * [series] read in order, after the stories it follows ([before]): each
     * chapter with the topics new there, the ones none before it on this walk
     * uses. The lesson for each comes before it. [needs] are every chapter's.
     */
    fun broughtIn(series: PathSeries, needs: Map<String, StepNeeds>): List<Pair<Chapter, List<String>>> {
        val met = HashSet<String>()
        return (before(series) + series.chapters).map { c ->
            val new = topicsIn(c, needs.getValue(c.story.id)).filter { it !in met }
            met += new
            c to new
        }
    }

    /**
     * Where each topic is first met, by topic id: the chapters that bring it
     * in on their own story's walk ([StepNeeds.brings], which the story tools
     * work out with [broughtIn]), in path order. Read in path order, the first
     * is where its lesson opens, and its line opens the lesson's page in the
     * Grammar list. The kana warm-ups are left out.
     */
    fun introductions(needs: Map<String, StepNeeds>): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        for ((s, c) in chapters) {
            if (s.prologue) continue
            for (t in needs[c.story.id]?.brings.orEmpty()) out.getOrPut(t, ::ArrayList) += c.story.id
        }
        return out
    }

    /** The topics each chapter of [series] brings in on its own walk ([broughtIn]), by chapter id. */
    fun brings(series: PathSeries, needs: Map<String, StepNeeds>): Map<String, List<String>> =
        broughtIn(series, needs).filter { (c, _) -> c in series.chapters }.associate { (c, new) -> c.story.id to new }

    /** Everyone in the stories, each once, in the order the stories list them. */
    val cast: List<CastMember> get() = chapters.flatMap { it.second.meets }.distinctBy { it.name }
}

/**
 * The first chapter with something new to you ([StoryPath.start]): chapter
 * [chapter] of story [story], both counted from 0. What comes before it is
 * already at your level: the first [story] stories whole, and that many
 * chapters of the next.
 */
data class PathStart(
    val story: Int,
    val chapter: Int,
    /** The library stories, by index: the start over the foundation and core never folds one (#707). */
    val library: Set<Int> = emptySet(),
) {
    /** Whether chapter [chapter] of story [story] comes before the start. */
    fun before(story: Int, chapter: Int) =
        story !in library && (story < this.story || (story == this.story && chapter < this.chapter))
}

/** A word a step counts: its dictionary entry, or only its dictionary form when it has none. */
data class StepWord(val wordId: Long?, val lemma: String) {
    /** Identifies the word for counting, as [ReadingWord.key] does. */
    val key: String get() = wordId?.toString() ?: lemma
}

/**
 * The line a lesson opens with when it comes before a chapter: words [words] of the chapter's paragraph
 * [p], one sentence, as the story tools read it (stories/read/).
 */
data class LeadLine(val p: Int, val words: IntRange)

/** What a step asks of you: the words and grammar its Japanese uses. */
data class StepNeeds(
    /** Each counted word once, in the order they first appear. */
    val words: List<StepWord>,
    /** How many counted words there are, repeats included. */
    val running: Int,
    /** The grammar points its Japanese uses. */
    val grammar: Set<String>,
    /** The grammar points it teaches whatever you know: a chapter's word topic ([PathStory.teaches]). */
    val teaches: Set<String>,
    /** [leads] as stories/needs.bin writes them ([StoryPath.packLeads]). */
    val packedLeads: String = "",
    /**
     * The topics it brings in on its own story's walk ([StoryCatalog.broughtIn]): at most one, whose lesson
     * comes before it when you read the story in order. Worked out by the story tools, so the app needn't walk.
     */
    val brings: List<String> = emptyList(),
) {
    /**
     * For each topic its Japanese uses, by id, the line that topic's lesson opens with when it comes before it
     * ([StoryPath.leads]). Split from [packedLeads] only when asked for: a lesson wants one chapter's, and
     * making every chapter's at once slowed the app's start (#567).
     */
    val leads: Map<String, LeadLine> by lazy { StoryPath.unpackLeads(packedLeads) }

    /** How many new words it may have: 3% of its running words, and at least [StoryPath.MIN_NEW]. */
    val allowance get() = (running * 3 / 100).coerceAtLeast(StoryPath.MIN_NEW)
}

/**
 * What a step's [needs] leave to learn, for someone who knows some of it: new [words], the [grammar]
 * points not met, and their [topics], of which the [gated] ones can't open yet ([GrammarTopic.gated]).
 */
data class StepGap(
    val words: List<StepWord>,
    val grammar: List<String>,
    val allowance: Int,
    /** The topics of [grammar], by id: each a lesson to take. */
    val topics: List<String> = grammar,
    val gated: List<String> = emptyList(),
) {
    /**
     * Open to read: few enough new words, and at most one topic not met, whose lesson comes before it,
     * and that one not gated. Any chapter can bring in one (#705).
     */
    val ready get() = words.size <= allowance && topics.size <= 1 && gated.isEmpty()

    /** The topic whose lesson comes before it, when it's open and brings one in. */
    val lesson: String? get() = topics.singleOrNull()?.takeIf { ready }

    /**
     * Whether grammar is what holds it back: more than one topic not met, or a gated one. One topic it
     * brings in itself never locks it; its words can.
     */
    val grammarLocked: Boolean get() = topics.size > 1 || gated.isNotEmpty()

    /**
     * The topics that lock it, for its row and lock sheet: none unless [grammarLocked], and never [own],
     * the topic it brings in itself, while another is missing (its lesson comes with it), unless gated.
     * [topics] is in point order, so without this Arrival 3 waited on its own が, not on ～た.
     */
    fun locking(own: String?): List<String> =
        if (!grammarLocked) emptyList() else topics.filter { it != own || it in gated || topics.size == 1 }

    /**
     * The lesson before it when it's kept open whatever its gap says (a saved place in it, or its lesson
     * already read): [lesson] when it's ready, else [own] (the topic it brings in itself) when it's
     * missing and not gated, else the first topic it's missing that isn't. Any other topic it misses is
     * read unmet, explained in the word pane as any point is.
     */
    fun keptOpenLesson(own: String?): String? =
        lesson ?: own?.takeIf { it in topics && it !in gated } ?: topics.firstOrNull { it !in gated }

    /**
     * The lessons it waits on while [grammarLocked], for its row, story card and lock sheet to say
     * alike: [locking] are its locking topics ([locking]), each named as the caller shows it. Meeting
     * any topic it misses counts, so with two missing and one lesson to bring in, either opens it
     * (UX review on #534: "Needs 2 lessons first" sent learners after both). Null when nothing locks it
     * or there's nothing to name.
     */
    fun <T> waits(locking: List<T>): Waits<T>? {
        if (!grammarLocked) return null
        if (gated.isNotEmpty()) return Waits.Gate
        if (locking.isEmpty()) return null
        val needed = topics.size - 1
        return when {
            needed == 1 && locking.size == 1 -> Waits.One(locking.single())
            needed == 1 && locking.size == 2 -> Waits.Either(locking[0], locking[1])
            else -> Waits.Some(needed, topics.size)
        }
    }

    /** The words reading it would start as new cards: dictionary words only, not names. */
    val newWords get() = words.count { it.wordId != null }
}

/** What a grammar-locked chapter waits on ([StepGap.waits]). */
sealed interface Waits<out T> {
    /** A gated topic: the common words it opens at ([StoryPath.GATE]). */
    data object Gate : Waits<Nothing>

    /** The one lesson it waits on. */
    data class One<T>(val topic: T) : Waits<T>

    /** Either of two lessons: the other comes with it. */
    data class Either<T>(val a: T, val b: T) : Waits<T>

    /** [needed] of the [of] topics it misses, any of them. */
    data class Some<T>(val needed: Int, val of: Int) : Waits<T>
}

/**
 * The bundled stories, whose chapters introduce new words and grammar in
 * place of the study queue. A chapter opens once it has few enough new
 * words and uses at most one grammar topic you haven't met, whose lesson
 * comes before it: a lesson opens where you first meet its topic, in
 * whichever story that is (#534).
 */
object StoryPath {
    const val MIN_NEW = 3

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.texts(key: String) = this[key]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
    private fun JsonObject.notes() = this["notes"]?.jsonArray.orEmpty().map { n ->
        val note = n.jsonObject
        LessonNote(note.getValue("before").jsonPrimitive.int, note.text("text"), note["more"]?.jsonPrimitive?.boolean ?: false)
    }

    /** A chapter's fields that only reading it needs: kept out of the app's index, in its story's text file ([split]). */
    private val TEXT = listOf("body", "translations", "notes", "stages", "readings", "senses", "entries", "plot", "image")

    /** [story] with the text in [o], a chapter as path.json or a text file has it; what [o] leaves out stays as it was. */
    private fun text(story: PathStory, o: JsonObject): PathStory {
        val body = o["body"]?.jsonPrimitive?.content
        return story.copy(
            body = body ?: story.body,
            translations = if ("translations" in o) o.texts("translations") else story.translations,
            notes = if ("notes" in o) o.notes() else story.notes,
            stages = if ("stages" in o) o["stages"]!!.jsonArray.map { StageLine(it.jsonObject.getValue("before").jsonPrimitive.int, it.jsonObject.text("text")) } else story.stages,
            readings = o["readings"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content } ?: story.readings,
            // A sense pin is a number; a gloss pin, text.
            senses = o["senses"]?.jsonObject?.filterValues { !it.jsonPrimitive.isString }?.mapValues { it.value.jsonPrimitive.int } ?: story.senses,
            glosses = o["senses"]?.jsonObject?.filterValues { it.jsonPrimitive.isString }?.mapValues { it.value.jsonPrimitive.content } ?: story.glosses,
            entries = o["entries"]?.jsonObject?.mapValues { it.value.jsonPrimitive.long } ?: story.entries,
            first = o["first"]?.jsonPrimitive?.content ?: body?.let { paragraphs(it).firstOrNull().orEmpty() } ?: story.first,
        )
    }

    /**
     * path.json as the story tools write it, split for the app (#710): an index of the stories and
     * grammar, each chapter with its first paragraph but none of its other text, and the text of
     * each story's chapters by file name (as stories/read groups them, [StoryText.file]). The app
     * reads the index at start and a story's file only when one of its chapters is read, so starting
     * it doesn't grow with the stories' text.
     */
    fun split(json: String): Pair<String, Map<String, String>> {
        val root = Json.parseToJsonElement(json).jsonObject
        val texts = LinkedHashMap<String, MutableMap<String, JsonElement>>()
        val series = root.getValue("series").jsonArray.map { s ->
            val o = s.jsonObject
            val chapters = o.getValue("chapters").jsonArray.map { c ->
                val ch = c.jsonObject
                val id = ch.text("id")
                texts.getOrPut(StoryText.file(id)) { LinkedHashMap() }[id] = JsonObject(ch.filterKeys { it in TEXT })
                val first = paragraphs(ch["body"]?.jsonPrimitive?.content.orEmpty()).firstOrNull().orEmpty()
                JsonObject(ch.filterKeys { it !in TEXT } + ("first" to JsonPrimitive(first)))
            }
            JsonObject(o + ("chapters" to JsonArray(chapters)))
        }
        val index = JsonObject(root + ("series" to JsonArray(series)))
        return index.toString() to texts.mapValues { JsonObject(it.value).toString() }
    }

    /** The chapters in one text file [split] wrote, by id, each as [catalog] has it with its text filled in. */
    fun parseText(json: String, catalog: StoryCatalog): Map<String, PathStory> =
        Json.parseToJsonElement(json).jsonObject.mapNotNull { (id, o) ->
            catalog.chapter(id)?.let { id to text(it.second.story, o.jsonObject) }
        }.toMap()

    fun parse(json: String): StoryCatalog {
        val root = Json.parseToJsonElement(json).jsonObject
        val glosses = root["names"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content }
        // Kana names are always names: the cast's, and those a story lists in its "names" (マル the dog, not 丸).
        // Not every kana key in names.json: that's a glossary, and バン there is a sound, not a van.
        val seriesJson = root.getValue("series").jsonArray.map { it.jsonObject }
        val listed = seriesJson.flatMap { it.texts("names") }.filter { Kana.isKana(it) }.toSet()
        val castNames = seriesJson.associate { s ->
            s.text("id") to s.getValue("chapters").jsonArray.map { c ->
                c.jsonObject.text("id") to c.jsonObject["meets"]?.jsonArray.orEmpty().map { it.jsonObject.text("name") }.filter { Kana.isKana(it) }
            }
        }
        val afterOf = seriesJson.associate { it.text("id") to it.texts("after") }
        // A cast member's name is a name in their own story and in the stories read after the chapter that
        // introduces them (ユキ everywhere past Arrival), not in every story: in another, おばあちゃん is "grandma" (#1094).
        fun walkCast(series: String, seen: MutableSet<String> = HashSet()): Set<String> = buildSet {
            if (!seen.add(series)) return@buildSet
            for (id in afterOf[series].orEmpty()) {
                val (s, chapters) = castNames[id]?.let { id to it }
                    ?: castNames.entries.firstNotNullOfOrNull { (s, cs) ->
                        cs.indexOfFirst { it.first == id }.takeIf { it >= 0 }?.let { s to cs.take(it + 1) }
                    } ?: continue
                chapters.forEach { addAll(it.second) }
                addAll(walkCast(s, seen))
            }
        }
        val seriesNames = castNames.mapValues { (id, chapters) -> chapters.flatMap { it.second }.toSet() + walkCast(id) + listed }
        // A lesson isn't in one story, so it reads every story's names, as before.
        val names = seriesNames.values.flatten().toSet()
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
                early = o["early"]?.jsonPrimitive?.boolean ?: false,
                formsEn = o["forms_en"]?.let { o.texts("forms_en") },
                ownLead = o["own_lead"]?.jsonPrimitive?.boolean ?: false,
                speaker = o["speaker"]?.jsonPrimitive?.boolean ?: false,
            )
        }
        val topics = grammar.associateBy { it.id }
        val series = root.getValue("series").jsonArray.map { e ->
            val o = e.jsonObject
            PathSeries(
                id = o.text("id"),
                title = o.text("title"),
                blurb = o["blurb"]?.jsonPrimitive?.content.orEmpty(),
                premise = o["premise"]?.jsonPrimitive?.content,
                premiseShort = o["premise_short"]?.jsonPrimitive?.content,
                continues = o["continues"]?.jsonPrimitive?.content,
                continuesLine = o["continues_line"]?.jsonPrimitive?.content,
                after = o.texts("after"),
                narrator = o["narrator"]?.jsonPrimitive?.content?.ifBlank { null },
                prologue = o["prologue"]?.jsonPrimitive?.boolean ?: false,
                moved = o["moved"]?.jsonObject.orEmpty().mapValues { Instant.parse(it.value.jsonPrimitive.content).toEpochMilli() },
                kind = o["kind"]?.jsonPrimitive?.content?.let { StoryKind.parse(it) }
                    ?: if (o["prologue"]?.jsonPrimitive?.boolean == true) StoryKind.PROLOGUE else StoryKind.FOUNDATION,
                from = o["from"]?.jsonPrimitive?.content,
                genres = o.texts("genres"),
                level = o["level"]?.jsonPrimitive?.content,
                earlyTier = o["early_tier"]?.jsonPrimitive?.boolean ?: false,
                setInFoundation = o["set_in_foundation"]?.jsonPrimitive?.boolean ?: false,
                chapters = o.getValue("chapters").jsonArray.mapIndexed { i, c ->
                    val ch = c.jsonObject
                    val topic = ch["topic"]?.jsonPrimitive?.content
                    Chapter(
                        story = text(
                            PathStory(
                                id = ch.text("id"),
                                title = ch.text("title"),
                                body = "",
                                translations = emptyList(),
                                teaches = topic?.let { topics[it]?.points }.orEmpty(),
                                names = seriesNames.getValue(o.text("id")),
                                speakerLabels = ch["speakerLabels"]?.jsonPrimitive?.content?.let(SpeakerLabels::parse) ?: SpeakerLabels.SHOWN,
                                sceneStarts = ch["scenes"]?.jsonArray.orEmpty().mapTo(HashSet()) { it.jsonPrimitive.int },
                            ),
                            ch,
                        ),
                        number = i + 1,
                        topic = topic,
                        meets = ch["meets"]?.jsonArray.orEmpty().map { m ->
                            val member = m.jsonObject
                            val voice = member["voice"]?.jsonPrimitive?.content?.let { CastVoice.parse(it, member["pitch"]?.jsonPrimitive?.floatOrNull) }
                            CastMember(
                                member.text("name"),
                                member.text("about"),
                                voice,
                                cameo = member["cameo"]?.jsonPrimitive?.boolean ?: false,
                                premise = member["premise"]?.jsonPrimitive?.boolean ?: false,
                            )
                        },
                        plot = ch["plot"]?.jsonPrimitive?.content.orEmpty(),
                        description = (ch["description"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
                        image = (ch["image"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
                        imageShared = (ch["image_shared"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty(),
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
        val genres = root["genres"]?.jsonArray.orEmpty().map { Genre(it.jsonObject.text("id"), it.jsonObject.text("label")) }
        return StoryCatalog(series, grammar, voices, glosses, genres)
    }

    /**
     * Each chapter's needs, as the story tools write them to stories/needs.bin ([NeedsFile]) when the stories
     * change, so the app doesn't read every chapter to find them. The app reads the whole file as it starts,
     * and it grows with every chapter (#710, #980).
     */
    fun writeNeeds(needs: Map<String, StepNeeds>): ByteArray = NeedsFile.write(needs)

    /** The needs [writeNeeds] wrote, with what each chapter teaches from [catalog]. */
    fun parseNeeds(bytes: ByteArray, catalog: StoryCatalog): Map<String, StepNeeds> = parseNeeds(bytes) { catalog }

    /**
     * [parseNeeds], with [catalog] asked for only once the file is read: the app reads the two beside each
     * other as it starts, one after the other having been most of the wait for Home (#980).
     */
    fun parseNeeds(bytes: ByteArray, catalog: () -> StoryCatalog): Map<String, StepNeeds> {
        val read = NeedsFile.read(bytes)
        return catalog().chapters.associate { (_, c) ->
            val o = read[c.story.id] ?: error("stories/needs.bin has no ${c.story.id}")
            c.story.id to StepNeeds(
                words = o.words,
                running = o.running,
                grammar = o.grammar,
                teaches = c.story.teaches.toSet(),
                brings = o.brings,
                packedLeads = o.leads,
            )
        }
    }

    /**
     * A chapter's lead lines as one string, "topic:paragraph:first:last" joined by ';', in topic order.
     * Fails, and with it the build, on a topic id that has either mark.
     */
    fun packLeads(leads: Map<String, LeadLine>): String =
        leads.toSortedMap().entries.joinToString(";") { (topic, lead) ->
            require(':' !in topic && ';' !in topic) { "grammar topic id '$topic' can't have ':' or ';': stories/needs.bin separates lead lines with them" }
            "$topic:${lead.p}:${lead.words.first}:${lead.words.last}"
        }

    /** The lead lines [packLeads] packed. */
    fun unpackLeads(packed: String): Map<String, LeadLine> =
        if (packed.isEmpty()) emptyMap() else packed.split(';').associate { entry ->
            val (topic, p, first, last) = entry.split(':')
            topic to LeadLine(p.toInt(), first.toInt()..last.toInt())
        }

    /**
     * The line each topic's lesson opens with, before a chapter that brings it in: for each topic the
     * chapter's [text] uses, by id, the line [named] gives (the sentence as written: a chapter's
     * `leads`), else one of the lesson's own lines where the chapter has it, the first of them, else its
     * shortest sentence in [counted] words using the topic's first point, else any of its points, the first
     * of those. The story tools write them to stories/needs.bin, so a lesson opens without reading more.
     * None for a topic that leads with its own line ([GrammarTopic.ownLead]).
     */
    fun leads(catalog: StoryCatalog, text: List<List<ReadingWord>>, named: Map<String, String> = emptyMap()): Map<String, LeadLine> {
        val found = LinkedHashMap<GrammarTopic, MutableList<Triple<LeadLine, String, List<String>>>>()
        text.forEachIndexed { p, words ->
            for (range in sentenceRanges(words)) {
                val used = range.flatMap { i -> words[i].grammar.map { it.point.id } }.distinct()
                val sentence = range.joinToString("") { words[it].surface }
                for (t in used.mapNotNull(catalog::topicOf).distinct()) found.getOrPut(t, ::ArrayList) += Triple(LeadLine(p, range), sentence, used)
            }
        }
        return found.entries.filterNot { it.key.ownLead }.associate { (t, lines) ->
            val examples = paragraphs(t.page.body)
            val lead = named[t.id]?.let { want -> lines.firstOrNull { Lessons.sameLine(want, it.second) } }
                ?: examples.firstNotNullOfOrNull { e -> lines.firstOrNull { Lessons.sameLine(e, it.second) } }
                ?: lines.filter { t.points.first() in it.third }.ifEmpty { lines }.minBy { counted(text, it.first) }
            t.id to lead.first
        }
    }

    /** How many words of [line] count, as a chapter's words do: not grammar, names or punctuation. */
    fun counted(paragraphs: List<List<ReadingWord>>, line: LeadLine) = line.words.count { paragraphs[line.p][it].kind == WordKind.WORD }

    /** The words [paragraphs] count, each once, in the order they first appear: not the ones never reviewed ([NotReviewed]). */
    fun words(paragraphs: List<List<ReadingWord>>): List<ReadingWord> =
        paragraphs.flatten().filter { it.counts }.distinctBy { it.key }

    /** What reading [story] asks of you, from its [paragraphs] as the story tools read them. */
    fun needs(story: PathStory, paragraphs: List<List<ReadingWord>>): StepNeeds {
        val all = paragraphs.flatten()
        val counted = all.filter { it.kind == WordKind.WORD }
        return StepNeeds(
            // Running words still count あ: it's read, only never new ([NotReviewed]).
            words = counted.filter { it.counts }.distinctBy { it.key }.map { StepWord(it.wordId, it.lemma) },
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
        // A chapter read from needs.bin, by a learner the path asks about, looks each word up once for every chapter (#980).
        if (words is TableWords && isKnown is KnownWords) words.unknown(isKnown) else words.filter { w -> w.wordId?.let(isKnown) != true }

    /**
     * What's left of [needs] to learn, given the words and grammar you know: every point not met, with
     * its topic in [catalog] (each point its own topic without one). Gated topics hold it back unless
     * [gateOpen] ([gateOpen] for a count of words).
     */
    fun gap(needs: StepNeeds, isKnown: (Long) -> Boolean, seenGrammar: Set<String>, catalog: StoryCatalog? = null, gateOpen: Boolean = true): StepGap {
        val grammar = (needs.grammar - seenGrammar).sorted()
        val topics = grammar.map { p -> catalog?.topicOf(p)?.id ?: p }.distinct()
        return StepGap(
            words = newWords(needs.words, isKnown),
            grammar = grammar,
            allowance = needs.allowance,
            topics = topics,
            gated = if (gateOpen) emptyList() else topics.filter { catalog?.topic(it)?.gated == true },
        )
    }

    /**
     * Whether a library story opens for you (#684, #706): reading [steps], its unread chapters, in order, each
     * would be open ([StepGap.ready]) when you reach it, knowing what you know ([isKnown], [seenGrammar],
     * [gateOpen]) and what the chapters before it taught. A word it assumes that you don't know counts as new
     * in the first chapter that uses it, as any new word does, so this is the story's assumes set checked
     * against what you know, chapter by chapter.
     */
    fun readsInOrder(steps: List<StepNeeds>, isKnown: (Long) -> Boolean, seenGrammar: Set<String>, catalog: StoryCatalog? = null, gateOpen: Boolean = true): Boolean =
        gapsInOrder(steps, isKnown, seenGrammar, catalog, gateOpen).all { it.ready }

    /**
     * Each of [steps] read in order, as [readsInOrder] counts them: its gap when you reach it, knowing what you
     * know and what the chapters before it taught, whether or not they fit. Lazy, so a caller that stops at
     * the first chapter that doesn't fit never works out the rest.
     */
    fun gapsInOrder(steps: List<StepNeeds>, isKnown: (Long) -> Boolean, seenGrammar: Set<String>, catalog: StoryCatalog? = null, gateOpen: Boolean = true): Sequence<StepGap> = sequence {
        val learned = HashSet<Long>()
        val grammar = HashSet(seenGrammar)
        for (s in steps) {
            val gap = gap(s, { isKnown(it) || it in learned }, grammar, catalog, gateOpen)
            yield(gap)
            s.words.mapNotNullTo(learned) { it.wordId }
            gap.lesson?.let { t -> grammar += catalog?.topic(t)?.points ?: listOf(t) }
            grammar += s.grammar
            grammar += s.teaches
        }
    }

    /** How many of the most common N5 words you need to have started before a gated topic opens ([GrammarTopic.gated]). */
    const val GATE = 400

    /** Whether gated topics are open to someone who's started [common] of the most common N5 words. */
    fun gateOpen(common: Int) = common >= GATE

    /**
     * For each topic, the open chapters of [chapters] (in path order, each with its [gap]) whose only
     * missing topic it is, in that order: reading any of them brings it in, lesson first. Built once per
     * path, for a locked chapter's sheet to point to and Next to stop at.
     */
    fun <T> lessonChapters(chapters: List<T>, gap: (T) -> StepGap): Map<String, List<T>> {
        val out = LinkedHashMap<String, MutableList<T>>()
        for (c in chapters) gap(c).lesson?.let { out.getOrPut(it, ::ArrayList) += c }
        return out
    }

    /**
     * What opens [gaps], a story's locked chapters, in a few words: the main thing missing. Grammar comes
     * first where it's what locks a chapter ([StepGap.grammarLocked]), since no words open it without it:
     * for the first such chapter, the lessons it waits on ([waits]), [lessons] giving that chapter's
     * locking topics ([StepGap.locking]) by its index in [gaps], each as its [topicLabel] and, when an open
     * chapter brings it in, that chapter in short ("Arrival 7"). Each chapter names its own, so a later
     * one's lesson is never put on the first. Else how many more of their words to learn, the most any
     * of them needs. Null when neither says.
     */
    fun opensAfter(gaps: List<StepGap>, lessons: (Int) -> List<Pair<String, String?>>): String? {
        val locked = gaps.indexOfFirst { it.grammarLocked }
        if (locked >= 0) {
            val named = lessons(locked)
            val phrase = when (val w = gaps[locked].waits(named.map { it.first })) {
                is Waits.Gate -> "at $GATE common words"
                is Waits.One -> "after the ${w.topic} lesson" + named.first().second?.let { " in $it" }.orEmpty()
                is Waits.Either -> "after the ${w.a} or ${w.b} lesson"
                is Waits.Some -> "after ${w.needed} of ${w.of} lessons"
                null -> null
            }
            // It needs both, so the words it waits on too are named beside the lessons (#1130).
            val more = gaps[locked].let { it.words.size - it.allowance }
            val words = if (more == 1) " and 1 more of its words" else " and $more more of its words"
            if (phrase != null) return if (more > 0 && gaps[locked].gated.isEmpty()) phrase + words else phrase
        }
        val words = gaps.maxOfOrNull { it.words.size - it.allowance } ?: return null
        val whose = if (gaps.size == 1) "its" else "their"
        return when {
            words <= 0 -> null
            words == 1 -> "when you've learned 1 more of $whose words"
            else -> "when you've learned $words more of $whose words"
        }
    }

    /**
     * How many of [gaps], a story's locked chapters, one [opensAfter] line can name truthfully: the first
     * and those after it locked the same way. A lesson never opens a chapter only its words lock, and words
     * never open one grammar locks, so Yuki's Song 1 (words) isn't promised Yuki's Song 2's lesson (#655).
     */
    fun lockRun(gaps: List<StepGap>): Int {
        val first = gaps.firstOrNull() ?: return 0
        return gaps.takeWhile { it.grammarLocked == first.grammarLocked }.size
    }

    /** "A", "A and B", "A, B and C". */
    fun andList(items: List<String>): String =
        if (items.size <= 1) items.joinToString() else items.dropLast(1).joinToString(", ") + " and " + items.last()

    /**
     * Where you start on the path: the first chapter, in path order, with
     * something new to you: a word to learn, grammar you haven't met (its
     * own topic included) or a kana you haven't practised ([newKana], by
     * story and chapter index). [stories] holds each story's chapters'
     * needs. With nothing new anywhere, it's the very start: there's no
     * later place to begin. [isKnown] and [met] should be what you knew
     * before reading (your level, an import, words marked known), so reading
     * never moves the start.
     *
     * Only the foundation and core set it, and a [library] story never folds: it's read for its story, so
     * it opens at its first chapter, and one with nothing new stays a read with nothing new. With nothing
     * new on the foundation and core but something in the library, they fold whole, as the library is where
     * you'd start (#707).
     */
    fun start(
        stories: List<List<StepNeeds>>,
        isKnown: (Long) -> Boolean,
        met: Set<String>,
        library: (Int) -> Boolean = { false },
        newKana: (Int, Int) -> Boolean,
    ): PathStart {
        fun new(s: Int, c: Int, n: StepNeeds) =
            newWords(n.words, isKnown).any { it.wordId != null } || !met.containsAll(n.grammar + n.teaches) || newKana(s, c)
        val (shelf, spine) = stories.indices.partition(library)
        val books = shelf.toSet()
        for (s in spine) {
            for ((c, n) in stories[s].withIndex()) if (new(s, c, n)) return PathStart(s, c, books)
        }
        val inLibrary = shelf.any { s -> stories[s].withIndex().any { (c, n) -> new(s, c, n) } }
        return PathStart(if (inLibrary && spine.isNotEmpty()) stories.size else 0, 0, books)
    }

    /**
     * Reads every step that's open, learning what it teaches, until none is
     * left, starting from no words and no grammar. A step is open as
     * [StepGap.ready] says: its words fit, and it's missing at most one topic
     * of [catalog], which its lesson brings in whole
     * first, and not a gated one until [gate] of [common] (the most common N5
     * words, by [StepWord.key]) are known. Returns the indexes read, in order;
     * any step missing can never be reached.
     *
     * Reading a step only adds to what you know, and knowing more never
     * closes a step, so this finds everything reachable. It also means no
     * order can get stuck: whatever you've read, the first step of this
     * order you haven't is open to you.
     */
    fun solve(steps: List<StepNeeds>, catalog: StoryCatalog? = null, common: Set<String> = emptySet(), gate: Int = GATE): List<Int> {
        val words = HashSet<String>()
        val grammar = HashSet<String>()
        var known = 0
        val order = ArrayList<Int>()
        val left = steps.indices.toMutableList()
        while (true) {
            var gap: StepGap? = null
            val i = left.firstOrNull { i ->
                val s = steps[i]
                s.words.count { it.wordId == null || it.key !in words } <= s.allowance &&
                    gap(s, { true }, grammar, catalog, known >= gate).takeIf { it.ready }?.also { gap = it } != null
            } ?: return order
            left.remove(i)
            order += i
            for (w in steps[i].words) if (w.wordId != null && words.add(w.key) && w.key in common) known++
            // The one topic it was missing comes in whole, with its lesson.
            gap?.lesson?.let { t -> grammar += catalog?.topic(t)?.points ?: listOf(t) }
            grammar += steps[i].grammar + steps[i].teaches
        }
    }
}
