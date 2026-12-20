package ca.danielpower.jstudy.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * Something wrong with the stories, on a page (a chapter or grammar page id) or the path as a whole. [rule] names the
 * rule that found it ("cast-no-voice"), for tests to match on rather than its wording; it isn't printed.
 */
data class Problem(val rule: String, val page: String?, val text: String) {
    override fun toString() = page?.let { "$it: $text" } ?: text
}

/**
 * The stories checked against the real dictionary: every chapter and grammar
 * page has English for each sentence, every counted word is in the
 * dictionary, topics name real grammar points, each story read in order
 * (after the stories it follows) opens chapter by chapter, with its cast
 * speaking only once introduced and no chapter under half the length of
 * those before it, the path read in order from each setup opens chapter
 * by chapter too, and the solver reaches every chapter from knowing
 * nothing. `:core:stories` prints what it finds, StoryPathTest fails on it,
 * and [chapter] is what a writer reads about the chapter they're writing.
 */
class StoryCheck(private val tools: StoryTools, private val groups: Set<Group>? = null) {
    /**
     * The rule groups, in the order they run, each with its rules' ids. [groups] runs only some, for a test of one
     * group: [LESSON_WORDS] reads the steps [WALK] fills, so it needs both. A group that finds something under an id it
     * doesn't list fails the check, so every rule is in the full check under its group.
     */
    enum class Group(vararg rules: String) {
        CHAPTER(
            "page-sentences", "page-unexplained", "chapter-no-entry", "chapter-no-topic", "chapter-named-topic",
            "reading-unwritten", "reading-no-reading", "reading-needless",
        ),
        PIN(
            "entry-unwritten", "entry-no-entry", "entry-spelling", "entry-reading", "entry-needless", "entry-differs",
            "sense-unwritten", "sense-ambiguous", "sense-warm-up-gloss", "sense-no-gloss", "sense-gloss-ambiguous",
            "sense-no-sense", "sense-differs", "line-warm-up", "line-unplaced", "line-unwritten", "line-ambiguous",
            "line-no-gloss", "line-gloss-ambiguous", "line-no-sense", "line-needless",
        ),
        PAIR("pair-ambiguous", "pair-twice", "pair-empty", "pair-gloss-pinned", "pair-sense", "pair-alike"),
        LESSON_PAGE(
            "page-sentences", "page-unexplained", "lesson-no-point", "lesson-unused", "lesson-layout",
            "lesson-note-no-entry", "lesson-misread", "lesson-skip-line", "lesson-speaker",
        ),
        NOTE("note-no-entry", "note-reading", "note-no-reading"),
        SPELLING("spelling"),
        NAME("name-unglossed", "name-unused"),
        BARE("bare-speech", "bare-narration-needless"),
        SPEAKER("attributed-no-quote", "attributed-name", "speaker-hidden-run"),
        STAGE("stage-outside", "stage-japanese", "stage-long", "stage-many", "stage-blank", "stage-echo"),
        ART("art-description", "art-image", "art-image-shared", "art-cover", "art-type"),
        CAST("cast-no-voice", "cast-voice-differs", "cast-unknown-voice", "cast-premise", "cast-continues"),
        WALK(
            "walk-after", "walk-speaks-early", "walk-short", "walk-allowance", "walk-topics", "walk-gate",
            "walk-topics-adjacent", "walk-plot", "walk-example-words", "walk-lead", "walk-lead-words", "grammar-pace", "grammar-gap",
        ),
        NAMED_LEAD("named-lead"),
        PROLOGUE("prologue-follows", "prologue-chapter", "prologue-followed", "prologue-sets"),
        KANA_PACE("kana-pace"),
        LIBRARY(
            "library-from", "library-followed", "library-cameo-outside", "library-early-lesson", "library-cameo-unmet",
            "library-cameo-unmarked", "library-speaks-unmet", "library-headroom",
        ),
        PATH_ORDER("path-order"),
        MAIN_LINE("main-line"),
        LESSON_WORDS("lesson-words-why", "lesson-words", "lesson-words-unused", "lesson-words-pending"),
        POPUP_WORDS("popup-words", "popup-words-unused"),
        LEAD_POINT("lead-point", "lead-point-put-off"),
        LESSON_POINTS("lesson-points"),
        TAGS("tag-de-as-te", "tag-deii-as-te", "tag-node-as-n-desu", "tag-ii-as-te", "tag-temasu-as-te", "tag-de-mo-nai", "tag-demo-in-te", "tag-opening", "tag-noni-after-noun"),
        SENSES("sense-sugoku", "sense-loud", "sense-soft", "sense-most", "sense-end", "sense-yatta"),
        PLAN("plan-file", "plan-n5-late", "plan-n4-early", "plan-lessons", "plan-ramp", "plan-known"),
        SPLIT("chapter-long", "split-from", "split-ref", "split-reading", "split-meets"),
        SOLVER("solver");

        /** The ids of the rules the group checks, which its problems and warnings name. */
        val rules: Set<String> = rules.toSet()
    }

    private val catalog = tools.catalog
    private val reader = tools.reader
    private val lexicon = tools.lexicon

    /** Every word the chapters use. */
    private val storyWords: Set<Long> by lazy { tools.needs.values.flatMap { n -> n.words.mapNotNull { it.wordId } }.toSet() }

    /** Each chapter's own step: read in order in its story, after the stories it follows. */
    val steps = LinkedHashMap<String, StoryTools.Step>()
    val problems = ArrayList<Problem>()

    /** The groups that ran, in order: every one unless [groups] picked some. */
    val ran = ArrayList<Group>()

    /** What a writer should look at but the check lets pass: a long lead line, a fast grammar pace (#513 rule 3), a topic gone quiet. */
    val warnings = ArrayList<Problem>()

    /**
     * How many sentences of each chapter use each topic, by chapter id and topic id. A topic about words
     * (counting, これ / それ) has no point in the text, so it's the sentences with a word from its forms table.
     */
    private val topicUses: Map<String, Map<String, Int>> by lazy {
        val topicOf = catalog.grammar.flatMap { t -> t.points.map { it to t.id } }.toMap()
        val wordTopics = catalog.grammar.filter { t -> t.points.none { grammarPoint(it)?.inText == true } }
            .associate { t -> t.id to t.forms?.rows.orEmpty().flatMap { it.cells }.toSet() }
        catalog.chapters.associate { (_, c) ->
            val counts = HashMap<String, Int>()
            for (words in tools.text.getValue(c.story.id)) for (range in sentenceRanges(words)) {
                val used = range.flatMap { i -> words[i].grammar.mapNotNull { topicOf[it.point.id] } }.toMutableSet()
                for ((t, cells) in wordTopics) if (range.any { words[it].lemma in cells || words[it].surface in cells }) used += t
                for (t in used) counts.merge(t, 1, Int::plus)
            }
            c.story.id to counts
        }
    }

    /** Each story's part of the grammar gap report ([gaps]), by story id, in catalog order. */
    val gapReport = LinkedHashMap<String, List<GapRow>>()

    /** Words the reader may have looked up wrong, by page: entries off the JLPT lists where one on them is written the same. */
    val readings = LinkedHashMap<String, List<String>>()

    /**
     * The foundation and core chapters in path order read by someone who knows nothing, has read no side or
     * library story and learns each chapter's words as they go ([mainLineMargins]).
     */
    val mainLine: List<MainLineMargin> by lazy {
        mainLineMargins(tools.pathChapters.filter { it.first.kind != StoryKind.LIBRARY }.map { (_, c) -> c.story.id to tools.needs.getValue(c.story.id) })
    }

    /** What the solver can't reach. */
    val stuck: List<String>

    /** Each page's sentences as written, to name one the reader splits differently. */
    private val writtenSentences by lazy { StorySource.sentences(tools.root) }

    /** The library story each library chapter is in, by chapter id. */
    private val libraryOf: Map<String, PathSeries> by lazy {
        catalog.chapters.filter { it.first.kind == StoryKind.LIBRARY }.associate { (s, c) -> c.story.id to s }
    }

    /** Where each word is first met in path order, to say where to borrow a word from. */
    private val firstMet: Map<Long, String> by lazy {
        HashMap<Long, String>().also { first ->
            for ((_, c) in pathOrder()) for (w in tools.needs.getValue(c.story.id).words) w.wordId?.let { first.putIfAbsent(it, c.story.id) }
        }
    }

    /**
     * Each foundation chapter's minutes at a beginner's pace ([StoryTools.minutes]), by id, in catalog order: its
     * pages and notes, and the lessons it brings in on its story's walk.
     */
    val minutes: Map<String, Double> by lazy {
        catalog.series.filter { it.kind == StoryKind.FOUNDATION }.flatMap { s -> tools.walk(s).filter { it.own } }.associate { step ->
            step.chapter.story.id to tools.minutes(step.chapter.story.id, step.topics)
        }
    }

    // The checks, a function a rule group ([Group]), run in the order their problems are listed. A new rule goes in
    // the group it fits, or in a new function called from here, and its problems name it by a rule id of its own.
    //   chapterProblems     each chapter's page (pageProblems), dictionary misses, named topic, readingPinProblems
    //   pinProblems         entry and sense pins, a chapter's and a line's
    //   pairProblems        pairs.json: transitive and intransitive verbs' card English
    //   lessonPageProblems  each grammar topic's page (pageProblems), points, lesson layout, notes
    //   noteProblems        chapters' notes, and grammar popups'
    //   spellingProblems    American English
    //   nameProblems        names.json
    //   bareSpeechProblems  lines with no speaker and no 「」 that the English gives as said or texted (#2104)
    //   speakerProblems     quotes attributed inside narration (Name>), and runs of lines whose hidden names leave who's who unclear
    //   stageProblems       stage lines: N5 foundation and warm-ups only, English, short, few, not saying what a line beside them says
    //   castProblems        voices
    //   walkProblems        each story read in order: speakers, length, new words and grammar, leads, pace, gaps
    //   namedLeadProblems   the leads chapters name
    //   prologueProblems    the kana prologue
    //   kanaPaceProblems    new kana a chapter
    //   libraryProblems     library stories: where they start, the early tier, cameos, room under the allowance
    //   pathOrderProblems   the path read in order from each setup
    //   mainLineProblems    the main line alone, from nothing, each chapter within its allowance (#946)
    //   lessonWordProblems  lessons' words (after walkProblems, whose steps it reads)
    //   popupWordProblems   the words in foundation grammar popups, met by the time they can open
    //   leadPointProblems   what a lesson shows of its lead lines
    //   lessonPointProblems the grammar a lesson shows above More, met by the time it opens
    //   tagProblems         grammar tags the text can't support (GrammarTags), grammar popups' too
    //   senseProblems       senses the pane shows that what follows the word doesn't fit (PaneSenses), popups' too
    //   planProblems        the zero-to-N5 plan (plan.json) along the foundation in path order (#1350)
    //   splitProblems       long foundation chapters, and what splitting one at a scene break leaves to do by hand (#1747)
    //   solverProblems      every chapter reached from knowing nothing
    init {
        group(Group.CHAPTER) { chapterProblems() }
        group(Group.PIN) { pinProblems() }
        group(Group.PAIR) { pairProblems() }
        group(Group.LESSON_PAGE) { lessonPageProblems() }
        group(Group.NOTE) { noteProblems() }
        group(Group.SPELLING) { spellingProblems() }
        group(Group.NAME) { nameProblems() }
        group(Group.BARE) { bareSpeechProblems() }
        group(Group.SPEAKER) { speakerProblems() }
        group(Group.STAGE) { stageProblems() }
        group(Group.ART) { artProblems() }
        // Anyone in a story's cast. Any other speaker is a description (店員, 男の人), fine anywhere.
        val cast = catalog.chapters.flatMap { it.second.meets.map { m -> m.name } }.toSet()
        group(Group.CAST) { castProblems(cast) }
        group(Group.WALK) { walkProblems(cast) }
        group(Group.NAMED_LEAD) { namedLeadProblems() }
        group(Group.PROLOGUE) { prologueProblems() }
        group(Group.KANA_PACE) { kanaPaceProblems() }
        group(Group.LIBRARY) { libraryProblems(cast) }

        // Read as the app leads a learner, every chapter opens once the ones before it are read (#238).
        // The walks above read each story after its own `after`, which covers this while every `after` points back
        // along the path; this also checks the path's order and each setup, from where its path starts.
        group(Group.PATH_ORDER) { for ((setup, problems) in pathOrderProblems()) for (p in problems) problem("path-order", p.page, "read in path order ($setup): ${p.text}") }

        // A reader who follows only the main line meets no side or library word, so no chapter may lean on one (#946).
        group(Group.MAIN_LINE) { for (m in mainLine.filter { !it.fits }) problem("main-line", m.id, "read on the main line alone, ${m.id} has ${m.count} new words, ${m.allowance} allowed: ${m.words.joinToString()}") }

        // A lesson opens just before the chapter that teaches it, so its lines are words met by then (#284).
        group(Group.LESSON_WORDS) { problems += lessonWordProblems() }

        // A grammar popup opens from a word in a chapter, so its Japanese is words met by then (#1690).
        group(Group.POPUP_WORDS) { problems += popupWordProblems() }

        // A lesson can open before any chapter that uses its topic, led by that chapter's line (#575), so the
        // part above More explains every point a lead line uses, and promises nothing for later.
        group(Group.LEAD_POINT) { problems += leadPointProblems() }

        // What a lesson shows before More is read before its chapter, so it uses no grammar a reader hasn't met (#1590).
        group(Group.LESSON_POINTS) { problems += lessonPointProblems() }

        // A tag the text can't support sends the word pane to the wrong lesson (#1590).
        group(Group.TAGS) { problems += tagProblems() }

        // What follows すごく, 大きい, 一番 or 最後 says which sense the pane shows, and やった！ alone is a cry (#1603).
        group(Group.SENSES) { problems += senseProblems() }

        // The plan Daniel approved for the first months (#1273), read along the path a learner takes, which no
        // story's own walk is: Kenta's First Job is read before The Band, but isn't on The Band's walk.
        group(Group.PLAN) { tools.plan?.let(::planProblems) }

        // A long chapter takes a beginner's whole day; one split at a scene break leaves references to it to move (#1747).
        group(Group.SPLIT) { splitProblems() }

        stuck = group(Group.SOLVER) { solverProblems() } ?: emptyList()
    }

    /** The [n] main-line chapters with the least room under their allowance, tightest first, as a line each. */
    fun tightestMainLine(n: Int = 3): List<String> = mainLine.sortedWith(compareBy({ it.allowance - it.count }, { it.id })).take(n)
        .map { "${it.id}: ${it.count} new of ${it.allowance} allowed" }

    private fun problem(rule: String, page: String?, text: String) { problems += Problem(rule, page, text) }

    /** Runs [group]'s rules with [block], unless [groups] leaves it out, and holds what it finds to the rules it lists. */
    private fun <T> group(group: Group, block: () -> T): T? {
        if (groups != null && group !in groups) return null
        val (p, w) = problems.size to warnings.size
        val result = block()
        val strays = (problems.drop(p) + warnings.drop(w)).map { it.rule }.filter { it !in group.rules }.distinct()
        check(strays.isEmpty()) { "$group found ${strays.joinToString()}, which it doesn't list in StoryCheck.Group" }
        ran += group
        return result
    }

    /** A chapter or grammar page's sentences against its English, grammar nothing explains, and words perhaps looked up wrong ([readings]). */
    private fun pageProblems(s: PathStory) {
        val text = tools.text.getValue(s.id)
        val count = text.sumOf { sentenceRanges(it).size }
        if (count != s.translations.size) {
            // Name the sentence the reader splits differently from how it's written.
            val split = writtenSentences[s.id].orEmpty().map { it to reader.read(it).sumOf { p -> sentenceRanges(p).size } }.firstOrNull { it.second != 1 }
            problem("page-sentences", s.id, split?.let { (jp, n) -> "「$jp」 reads as $n sentences, with one translation: split it, or rejoin it with its neighbour" }
                ?: "$count sentences, ${s.translations.size} translations")
        }
        // Grammar the reader can't explain would go untaught and unchecked: a particle or ending
        // with no grammar point, or a form of a word that no point covers and the dictionary
        // doesn't have whole (いらっしゃいませ is a word; いいじゃん needs じゃん).
        val unexplained = text.flatten().filter { it.grammar.isEmpty() && (it.kind == WordKind.GRAMMAR || it.conjugated) }
        if (unexplained.isNotEmpty()) problem("page-unexplained", s.id, "no grammar point explains " + unexplained.joinToString { it.surface } + " (add one to Grammar.kt)")
        // A counter after a number (三人) is read as a counter, rightly.
        val doubtful = text.flatMap { p -> p.filterIndexed { i, w -> p.getOrNull(i - 1)?.surface?.all { it in NUMERALS } != true && w.kind == WordKind.WORD } }
            .filter { it.wordId != null && it.surface.any(Kanjis::isKanji) }
            .distinctBy { it.wordId }
            .mapNotNull { w ->
                lexicon.likelier(w.lemma, w.wordId!!).takeIf { it.isNotEmpty() }?.let { others ->
                    "${w.lemma} is read ${w.reading} (${lexicon.describe(w.wordId)}), not " +
                        others.joinToString(" or ") { "${it.kana} (N${it.jlpt})" }
                }
            }
        if (doubtful.isNotEmpty()) readings[s.id] = doubtful
    }

    private fun bareSpeechProblems() {
        for (l in StorySource.writtenLines(tools.root)) {
            val bare = !l.quoted && Speech.of(l.jp).speaker == null
            val speech = bare && BareSpeech.reads(l.en)
            if (speech && !l.narration) problem(
                "bare-speech", l.chapter,
                "「${l.jp}」 has no speaker or 「」, but its English reads as speech (${l.en}): write it name|「…」, " +
                    "or if it really is narration or a thought, add {\"narration\": true} after its English",
            )
            if (l.narration && !speech) problem("bare-narration-needless", l.chapter, "「${l.jp}」: \"narration\": true isn't needed, take it out")
        }
    }

    /**
     * Chapter descriptions and image briefs, and each story's cover (#2186, #2169): required of every story but the
     * kinds in [ART_EXEMPT]; a field that is there must be a string in any story, as the loader assumes.
     */
    private fun artProblems() {
        val art = StorySource.art(tools.root)
        fun text(v: JsonElement?) = (v as? JsonPrimitive)?.takeIf { it.isString }?.content
        val own = HashSet<String>()
        for ((series, c) in catalog.chapters) {
            val id = c.story.id
            val fields = art.chapters[id].orEmpty()
            var typed = true
            for ((key, v) in fields) if (v != null && text(v) == null) { typed = false; problem("art-type", id, "\"$key\" must be a string") }
            val required = series.kind !in ART_EXEMPT
            val description = text(fields["description"])
            val image = text(fields["image"])
            val shared = text(fields["image_shared"])
            if (required && typed) {
                when {
                    description == null -> problem("art-description", id, "no \"description\": every foundation chapter has one (\"Descriptions and image briefs\" in tools/stories/AGENTS.md)")
                    description.isBlank() -> problem("art-description", id, "\"description\" is blank")
                    description.codePointCount(0, description.length) > DESCRIPTION_MAX ->
                        problem("art-description", id, "\"description\" is ${description.codePointCount(0, description.length)} characters; at most $DESCRIPTION_MAX")
                    JAPANESE.containsMatchIn(description) -> problem("art-description", id, "\"description\" has kana or kanji: write it in plain English")
                }
                when {
                    image != null && shared != null -> problem("art-image", id, "has both \"image\" and \"image_shared\": give it one")
                    image == null && shared == null -> problem("art-image", id, "has neither \"image\" nor \"image_shared\": give it one")
                    image != null && image.isBlank() -> problem("art-image", id, "\"image\" is blank")
                    image != null && !BRIEF_SEASON.containsMatchIn(image) -> problem("art-image", id, "\"image\" should open with the season (Spring, Summer, Autumn or Winter)")
                    image != null && "Key objects:" !in image -> problem("art-image", id, "\"image\" has no \"Key objects:\" line")
                }
                if (shared != null && image == null) {
                    if (shared !in own) problem("art-image-shared", id, "\"image_shared\" is $shared, which isn't an earlier chapter with its own \"image\"")
                    else if (shared.substringBefore('/') != id.substringBefore('/'))
                        problem("art-image-shared", id, "\"image_shared\" is $shared, in another story: it names an earlier chapter of this one")
                }
            }
            if (!image.isNullOrBlank()) own += id
        }
        for (series in catalog.series) {
            val cover = art.covers[series.id]
            when {
                cover != null && text(cover) == null -> problem("art-type", series.id, "story.json \"image\" must be a string")
                series.kind in ART_EXEMPT -> {}
                cover == null -> problem("art-cover", series.id, "story.json has no \"image\" for its cover")
                text(cover)!!.isBlank() -> problem("art-cover", series.id, "story.json \"image\" is blank")
            }
        }
    }

    private fun speakerProblems() {
        for (page in catalog.chapters.map { it.second.story } + catalog.grammar.map { it.page }) {
            val lines = paragraphs(page.body).map(Speech::of)
            for (l in lines.filter { it.inNarration }) {
                if (!QUOTE.containsMatchIn(l.text)) problem("attributed-no-quote", page.id, "「${l.text}」 is marked ${l.speaker}> but has no 「」: take the name and > off, or quote what they say")
                // Japanese may drop the subject, or name a role (と母が言った), so this is only to look at.
                else if (l.speaker!! !in QUOTE.replace(l.text, "")) warnings += Problem("attributed-name", page.id, "「${l.text}」 is marked ${l.speaker}> but doesn't name them: check it's them")
            }
            if (page.speakerLabels != SpeakerLabels.HIDDEN) continue
            val messages = Speech.messages(Speech.speakers(page.body), lines.map { it.text })
            val quote = lines.mapIndexed { p, l -> !l.inNarration && !messages[p] && l.text.startsWith('「') }
            // A stage line between two lines is narration between them (#2194).
            val staged = page.stages.mapTo(HashSet()) { it.before }
            var p = 0
            while (p < lines.size) {
                var end = p
                while (end < lines.size && quote[end] && (end == p || end !in staged)) end++
                val run = lines.subList(p, end)
                if (run.size >= HIDDEN_RUN && run.mapNotNull { it.speaker }.distinct().size >= HIDDEN_RUN)
                    warnings += Problem("speaker-hidden-run", page.id, "${run.size} lines from ${run.mapNotNull { it.speaker }.distinct().joinToString()} with their names hidden and no narration between, from ${run.first().text}: who's who may be lost")
                p = if (end > p && end < lines.size && quote[end]) end else end + 1
            }
        }
    }

    /**
     * Stage lines (#2194, #2195): short English narration, for the N5 foundation and the kana warm-ups only
     * ([STAGE_KINDS]), English, at most [STAGE_CHARS] characters each and [STAGE_LINES] a chapter. One that says what a
     * line beside it in its paragraph says in its English is a warning ([StageEcho]).
     */
    private fun stageProblems() {
        val kinds = catalog.chapters.associate { (s, c) -> c.story.id to s.kind }
        for ((chapter, stages) in StorySource.stages(tools.root).groupBy { it.chapter }) {
            val kind = kinds[chapter]
            if (kind !in STAGE_KINDS) problem("stage-outside", chapter, "stage lines are for the N5 foundation and the kana warm-ups only, not a ${kind?.name?.lowercase() ?: "unlisted"} story: say it in Japanese")
            if (stages.size > STAGE_LINES) problem("stage-many", chapter, "${stages.size} stage lines, at most $STAGE_LINES a chapter: say more of it in Japanese")
            for (stage in stages) {
                val text = stage.text
                val length = text.codePointCount(0, text.length)
                when {
                    text.isBlank() -> problem("stage-blank", chapter, "a stage line is empty")
                    text.codePoints().anyMatch(ChapterTime::japanese) -> problem("stage-japanese", chapter, "stage line \"$text\" has Japanese in it: stage lines are English only")
                    length > STAGE_CHARS -> problem("stage-long", chapter, "stage line \"$text\" is $length characters, at most $STAGE_CHARS")
                }
                val echoed = listOfNotNull(stage.before, stage.after).firstOrNull { StageEcho.echoes(text, it) }
                if (echoed != null) warnings += Problem("stage-echo", chapter, "stage line \"$text\" says what the line beside it says (\"$echoed\"): it may not be needed")
            }
        }
    }

    private fun chapterProblems() {
        for ((_, c) in catalog.chapters) {
            val s = c.story
            pageProblems(s)
            for (w in tools.needs.getValue(s.id).words.filter { it.wordId == null }) problem("chapter-no-entry", s.id, "${w.lemma} isn't in the dictionary")
            if (c.topic != null) {
                val topic = catalog.topic(c.topic)
                // A lesson opens before the chapter whose text first uses its topic; only a topic no text can use is named.
                if (topic == null) problem("chapter-no-topic", s.id, "no grammar topic ${c.topic}")
                else if (topic.points.any { grammarPoint(it)?.inText != false })
                    problem("chapter-named-topic", s.id, "topic: ${c.topic} is brought in by the first chapter that uses it; only a topic no text uses (counting, これ / それ) is named")
            }
            readingPinProblems(s)
        }
    }

    private fun readingPinProblems(s: PathStory) {
        // A pinned reading must be needed, and must take: the reader agrees once it's pinned.
        for ((text, reading) in s.readings) {
            // A dictionary form pins its conjugations too (描く pins 描いた).
            fun read(pins: Map<String, String>) = reader.read(s.body, pins, s.names).flatten().filter { it.surface == text || (it.kind == WordKind.WORD && it.lemma == text) }
            val pinned = read(s.readings)
            if (pinned.isEmpty()) problem("reading-unwritten", s.id, "readings: no word written $text")
            else if (pinned.any { (it.surface == text && it.reading != reading) || it.wordId == null }) problem("reading-no-reading", s.id, "readings: the dictionary has no $text read $reading")
            else if (read(emptyMap()) == pinned) problem("reading-needless", s.id, "readings: $text is already read $reading")
        }
    }

    /**
     * pairs.json ([VerbPairs], #544): each verb names one word the stories have, and its card English rewords the
     * sense its cards show. Both verbs of a pair met with cards that share a meaning is a warning: an English →
     * Japanese card for one takes the other as a fair answer.
     */
    private fun pairProblems() {
        val seen = HashMap<Long, VerbPairs.Verb>()
        for (pair in tools.verbPairs) {
            for ((v, ids) in pair) {
                val id = ids.singleOrNull()
                val card = v.card
                when {
                    ids.size > 1 -> problem("pair-ambiguous", "pairs.json", "${v.key} is more than one word in the stories: ${ids.joinToString { lexicon.describe(it) }}; give its reading, as 開く (あく)")
                    id == null -> {}
                    seen[id]?.let { it.card != card } == true -> problem("pair-twice", "pairs.json", "${v.key} is in two pairs with different card English")
                    card == null -> {}
                    card.en.isBlank() -> problem("pair-empty", "pairs.json", "${v.key}: its card English is empty")
                    tools.cardPins[id]?.gloss != null -> problem("pair-gloss-pinned", "pairs.json", "${v.key}: a chapter pins its gloss too; give its card English in one place")
                    card.sense - 1 != tools.cardSense(id) ->
                        problem("pair-sense", "pairs.json", "${v.key}: its card English rewords sense ${card.sense}, but its cards show sense ${tools.cardSense(id) + 1} (${lexicon.senseGlosses(id)[tools.cardSense(id)].joinToString("; ")})")
                }
                if (id != null) seen.putIfAbsent(id, v)
            }
            val met = pair.mapNotNull { (_, ids) -> ids.singleOrNull() }
            if (met.size == 2) {
                val (a, b) = met.map(tools::cardQuestion)
                if (VerbPairs.alike(a, b)) warnings += Problem("pair-alike", "pairs.json", "${pair[0].first.key} \"$a\" and ${pair[1].first.key} \"$b\": an English → Japanese card takes either; give one or both card English that tells them apart")
            }
        }
    }

    private fun pinProblems() {
        // An entry pin names a word in its chapter and an entry written that way and read as the word is,
        // other than the one the reader already picks, and each spelling is pinned one way.
        for (pin in tools.entryPins) {
            val spellings = lexicon.spellings(pin.id)
            // A conjugated word is read as the entry up to its ending: なくなった as なくなる.
            val words = tools.text.getValue(pin.page).flatten().filter { it.kind == WordKind.WORD && it.wordId == pin.id && tools.pinnable(it, pin.text, pin.id) }
            fun readAs(w: ReadingWord, kana: String) = if (w.lemma == w.surface) kana == Kana.toHiragana(w.reading) else Kana.toHiragana(w.reading).startsWith(kana.dropLast(1))
            val readings = words.filter { w -> spellings.none { it.second && readAs(w, Kana.toHiragana(it.first)) } }.map { it.reading }.toSet()
            when {
                !pin.written -> problem("entry-unwritten", pin.page, "entries: no word written ${pin.text}")
                spellings.isEmpty() -> problem("entry-no-entry", pin.page, "entries: the dictionary has no entry ${pin.id}")
                spellings.none { it.first == pin.text } -> problem("entry-spelling", pin.page, "entries: ${lexicon.describe(pin.id)} isn't written ${pin.text}")
                readings.isNotEmpty() ->
                    problem("entry-reading", pin.page, "entries: ${lexicon.describe(pin.id)} isn't read ${readings.joinToString(" or ")}")
                pin.found == setOf(pin.id) -> problem("entry-needless", pin.page, "entries: ${pin.text} is already ${lexicon.describe(pin.id)}")
            }
        }
        for ((text, pins) in tools.entryPins.groupBy { it.text }) {
            if (pins.map { it.id }.distinct().size > 1)
                problem("entry-differs", null, "entries: $text is pinned to different entries: " + pins.joinToString { "${it.id} in ${it.page}" })
        }
        // A sense pin names one word in its chapter and a sense it has, and each word is pinned one way.
        // A gloss pin names one of a sense's glosses, as the dictionary writes it or without its notes,
        // so a card never says what the dictionary doesn't; a warm-up pins its senses by number.
        val warmUps = tools.sensePins.toSet() - tools.storyPins.toSet()
        for (pin in tools.sensePins) {
            val id = pin.words.singleOrNull()
            val number = pin.number
            when {
                pin.words.isEmpty() -> problem("sense-unwritten", pin.page, "senses: no word written ${pin.text}")
                id == null -> problem("sense-ambiguous", pin.page, "senses: ${pin.text} is more than one word here: ${pin.words.joinToString { lexicon.describe(it) }}")
                pin.gloss != null && pin in warmUps -> problem("sense-warm-up-gloss", pin.page, "senses: a warm-up pins ${pin.text}'s sense by its number, not a gloss")
                pin.gloss != null -> {
                    val found = tools.pinnedSenses(pin)
                    if (found.isEmpty()) {
                        val senses = lexicon.senseGlosses(id).withIndex().joinToString(" ") { (i, g) -> "${i + 1}. ${g.joinToString("; ")}" }
                        problem("sense-no-gloss", pin.page, "senses: ${lexicon.describe(id)} has no gloss ${pin.label}; pin one of a sense's glosses, with its notes or without them: $senses")
                    } else if (found.size > 1) {
                        problem("sense-gloss-ambiguous", pin.page, "senses: ${lexicon.describe(id)} has the gloss ${pin.label} in senses ${found.joinToString(" and ")}; pin the sense's number")
                    }
                }
                number == null || number !in 1..lexicon.senseCount(id) ->
                    problem("sense-no-sense", pin.page, "senses: ${lexicon.describe(id)} has no sense $number (it has ${lexicon.senseCount(id)}, counting from 1)")
            }
        }
        for ((id, pins) in tools.storyPins.filter { tools.pinnedSenses(it).size == 1 }.groupBy { it.words.single() }) {
            if (pins.map { it.label }.distinct().size > 1)
                problem("sense-differs", null, "senses: ${lexicon.describe(id)} is pinned to different senses: " + pins.joinToString { "${it.label} in ${it.page}" })
        }
        // A line's pin (#888) names one word on that line and a sense it has, as a chapter's does, and changes
        // what a use of it there shows: one that repeats the stories' pin, or the sense a repair gives it, is noise.
        for (pin in tools.linePins) {
            val where = "senses on 「${pin.line}」"
            val id = pin.words.singleOrNull()
            val found = tools.pinnedSenses(pin.asSense)
            val glosses = { id: Long -> lexicon.senseGlosses(id).withIndex().joinToString(" ") { (i, g) -> "${i + 1}. ${g.joinToString("; ")}" } }
            when {
                pin.page in tools.warmUps -> problem("line-warm-up", pin.page, "$where: a warm-up pins its senses for the chapter, not a line")
                !pin.placed -> problem("line-unplaced", pin.page, "$where: can't find the line in the chapter as the reader reads it")
                pin.words.isEmpty() -> problem("line-unwritten", pin.page, "$where: no word on the line is written ${pin.text}${pin.use?.let { " as use $it" }.orEmpty()}")
                id == null -> problem("line-ambiguous", pin.page, "$where: ${pin.text} is more than one word on the line: ${pin.words.joinToString { lexicon.describe(it) }}")
                pin.gloss != null && found.isEmpty() ->
                    problem("line-no-gloss", pin.page, "$where: ${lexicon.describe(id)} has no gloss ${pin.asSense.label}; pin one of a sense's glosses, with its notes or without them: ${glosses(id)}")
                pin.gloss != null && found.size > 1 ->
                    problem("line-gloss-ambiguous", pin.page, "$where: ${lexicon.describe(id)} has the gloss ${pin.asSense.label} in senses ${found.joinToString(" and ")}; pin the sense's number")
                pin.gloss == null && found.isEmpty() ->
                    problem("line-no-sense", pin.page, "$where: ${lexicon.describe(id)} has no sense ${pin.number} (it has ${lexicon.senseCount(id)}, counting from 1)")
                pin.en != null -> Unit // English of its own, which no use shows without the pin (#2118).
                else -> {
                    // What each use shows without the line's pin: a repair's sense, else the stories' pin, else the first sense.
                    val needless = pin.uses.values.all { was ->
                        val shown = was.sense?.let { StorySenses.Use(it, was.gloss) } ?: tools.cardPins[id] ?: StorySenses.Use(0, null)
                        found.single() - 1 == shown.sense && (pin.gloss == null || pin.gloss == shown.gloss)
                    }
                    val why = if (pin.uses.values.first().sense != null) "a token repair gives it" else if (id in tools.cardPins) "the stories pin" else "its first sense"
                    if (needless)
                        problem("line-needless", pin.page, "$where: ${pin.text} already shows ${if (pin.gloss != null) pin.asSense.label else "sense ${pin.number}"} there ($why); drop the line's pin")
                }
            }
        }
    }

    private fun lessonPageProblems() {
        val unmet = StorySource.unmet(tools.root)
        for (t in catalog.grammar) {
            pageProblems(t.page)
            for (id in t.points.filter { grammarPoint(it) == null }) problem("lesson-no-point", t.page.id, "no grammar point $id")
            if (tools.introductions[t.id].isNullOrEmpty()) problem("lesson-unused", t.page.id, "no chapter uses it")
            lesson(t)?.let { problem("lesson-layout", t.page.id, it) }
            // A lesson's lines are plain sentences: a name before one is for a lesson about who says it (#2139).
            for (line in paragraphs(t.page.body).filter { !t.speaker && Speech.of(it).speaker != null })
                problem("lesson-speaker", t.page.id, "its line $line names a speaker; write it plain, or set \"speaker\": true where who says it is the point (polite or casual)")
            for (run in tools.runs.getValue(Lessons.runsId(t))) {
                for (w in run.filter { it.kind == WordKind.WORD && it.wordId == null }) problem("lesson-note-no-entry", t.page.id, "${w.lemma} in its notes isn't in the dictionary")
                misread(t, run, unmet[t.page.id]?.cells.orEmpty())?.let { problem("lesson-misread", t.page.id, it) }
            }
        }
        // A line a page leaves out of its lines from the stories has to be one of them.
        val unskipped = TopicLines.of(catalog) { tools.text.getValue(it) }
        for ((id, lines) in tools.skipLines) {
            val sentences = unskipped[id].orEmpty().map { l -> tools.text.getValue(l.chapter)[l.p].slice(l.words).joinToString("") { it.surface } }
            for (line in lines.filter { line -> sentences.none { Lessons.sameLine(line, it) } }) {
                problem("lesson-skip-line", "grammar/$id", "skip_lines: no chapter line using it is $line")
            }
        }
    }

    private fun noteProblems() {
        // A chapter's notes and a grammar popup (its note and example, #1693) show their Japanese with furigana
        // or romaji, so it has to be words the dictionary has, with a reading over every kanji.
        for ((_, c) in catalog.chapters) {
            japaneseProblems(c.story.id, "its notes", tools.runs[Lessons.notesId(c.story)].orEmpty())
            // No reading written after a word, either: the app shows that, and 母 (はは) would read はは as particles.
            for (note in c.story.notes) for (reading in Lessons.writtenReadings(note.text)) {
                problem("note-reading", c.story.id, "($reading) in its notes is a reading the app shows itself: leave it out")
            }
        }
        for (point in grammarPoints()) {
            val id = Lessons.pointId(point)
            japaneseProblems(id, "the ${point.pattern} popup", tools.pointRuns.getValue(id))
        }
    }

    /** Words in [runs], the Japanese in [where] on [page], that the dictionary doesn't have or that have a kanji with no reading. */
    private fun japaneseProblems(page: String, where: String, runs: List<List<ReadingWord>>) {
        for (w in runs.flatten()) {
            if (w.kind == WordKind.WORD && w.wordId == null) problem("note-no-entry", page, "${w.lemma} in $where isn't in the dictionary")
            if (w.ruby.any { r -> r.ruby.isNullOrBlank() && r.base.any(Kanjis::isKanji) }) problem("note-no-reading", page, "${w.surface} in $where has no reading")
        }
    }

    private fun spellingProblems() {
        // The app's English is American, the stories' glosses too (#395).
        for ((page, words) in StorySource.britishSpellings(tools.root)) problem("spelling", page, "British spelling in its English: ${words.joinToString()} (the app's English is American)")
    }

    private fun nameProblems() {
        // Every name in the stories says what it is in the word pane: the cast by their `about`, the rest
        // in names.json. Numbers in digits say nothing more than themselves.
        val named = HashMap<String, String>()
        for ((page, paragraphs) in tools.text + tools.runs) for (w in paragraphs.flatten()) {
            if (w.kind == WordKind.NAME && !w.surface.all(Char::isDigit)) named.putIfAbsent(w.surface, page)
        }
        for ((name, page) in named) if (catalog.nameGloss(name) == null) problem("name-unglossed", page, "$name is a name with no line saying what it is: add it to tools/stories/names.json")
        for (name in catalog.names.keys - named.keys) problem("name-unused", null, "names.json: no story has the name $name")
    }

    private fun castProblems(cast: Set<String>) {
        // Each of the cast has a voice to read their lines in, the same wherever they're met.
        for ((_, c) in catalog.chapters) for (m in c.meets) {
            if (m.voice == null) problem("cast-no-voice", c.story.id, "${m.name}: give them a \"voice\" (woman, man or child)")
        }
        for ((name, met) in catalog.chapters.flatMap { it.second.meets }.groupBy { it.name }) {
            if (met.mapNotNull { it.voice }.distinct().size > 1) problem("cast-voice-differs", null, "$name has a different voice where they're met again")
        }
        for (name in catalog.voices.cast.keys - cast) problem("cast-unknown-voice", null, "voices.json: $name isn't in any story's cast")
        // Only the premise shown over a story's first chapter can stand in for meeting someone there.
        for ((s, c) in catalog.chapters) for (m in c.meets.filter { it.premise }) {
            if (s.premise == null || c.number != 1) problem("cast-premise", c.story.id, "${m.name} is marked \"premise\", but only a story's first chapter, under its \"premise\", can meet someone that way")
        }
        for (s in catalog.series) if ((s.premise == null) != (s.premiseShort == null)) problem("cast-premise", s.id, "give it both \"premise\" and \"premise_short\", or neither")
        for (s in catalog.series) s.continues?.let { if (it !in s.after) problem("cast-continues", s.id, "\"continues\" names $it, which isn't in its \"after\"") }
        for (s in catalog.series) if (s.continuesLine != null && s.continues == null) problem("cast-continues", s.id, "\"continues_line\" is said only where \"continues\" is set")
    }

    /** Fills [steps] too. [cast] is everyone the stories introduce. */
    private fun walkProblems(cast: Set<String>) {
        // Each story read in order, after the ones it follows, opens one chapter at a time.
        // The stories it follows are checked on their own turn.
        val starter = catalog.series.firstOrNull { !it.prologue }?.chapters?.take(STARTER).orEmpty().map { it.story.id }.toSet()
        for (series in catalog.series) {
            tools.before(series) { problem("walk-after", series.id, "no story or chapter $it") }
            val walked = tools.walk(series)
            val met = HashSet<String>()
            pace(series, walked)
            gaps(series, walked)
            for ((i, step) in walked.withIndex()) {
                val c = step.chapter
                met += c.meets.map { it.name }
                if (!step.own) continue
                val gap = step.gap
                val id = c.story.id
                steps[id] = step
                val early = Speech.voices(c.story.body).filterNotNull().filter { it in cast && it !in met }.distinct()
                if (early.isNotEmpty()) problem("walk-speaks-early", id, "${early.joinToString()} ${if (early.size == 1) "speaks" else "speak"} before they're introduced")
                // Chapters grow as the words do; a short one now and then is fine, but not half the length of what came before.
                val recent = walked.subList(maxOf(0, i - 5), i).map { it.needs.running }.sorted()
                if (recent.isNotEmpty() && step.needs.running * 2 < recent[recent.size / 2])
                    problem("walk-short", id, "${step.needs.running} words, under half the ${recent[recent.size / 2]} of the chapters before it")
                // A warm-up's words aren't learned there, so they're not held to an allowance.
                if (gap.words.size > gap.allowance && !series.prologue) problem("walk-allowance", id, "${gap.words.size} new words, ${gap.allowance} allowed")
                // One lesson at most before a chapter (#534): it brings in one topic its story hasn't used by then.
                if (step.topics.size > 1) problem("walk-topics", id, "brings in ${step.topics.size} grammar topics (${step.topics.joinToString()}), one at most: use one of them in an earlier chapter, or reword")
                for (t in step.topics.mapNotNull(catalog::topic).filter { it.gated && step.common < StoryPath.GATE })
                    problem("walk-gate", id, "brings in ${t.id}, which opens at ${StoryPath.GATE} of the most common N5 words; its story has met ${step.common} by then")
                // A lesson-free chapter between two that bring in a topic (#513 rule 1), past the starter.
                val previous = walked.getOrNull(i - 1)
                if (step.topics.isNotEmpty() && previous != null && previous.topics.isNotEmpty() && !(id in starter && previous.chapter.story.id in starter))
                    problem("walk-topics-adjacent", id, "brings in ${step.topics.joinToString()} right after ${previous.chapter.story.id} brings in ${previous.topics.joinToString()}: keep a chapter with no new grammar between them")
                if (c.plot.isBlank()) problem("walk-plot", id, "no plot line")
                // A word topic's own example, shown before reading, uses only words you have by then.
                catalog.topic(c.topic)?.takeIf { it.id in step.topics }?.example?.let { (jp, _) ->
                    val unknown = StoryPath.words(tools.pinEntries(reader.read(jp, emptyMap(), c.story.names))).filter { it.wordId !in step.words }
                    if (unknown.isNotEmpty()) problem("walk-example-words", id, "${c.topic} example has new words ${unknown.map { it.lemma }}")
                }
                // Any other lesson opens with this chapter's lead line: short, and a sentence with its own English.
                for (t in step.topics.filter { it != c.topic && catalog.topic(it)?.ownLead != true }) leadProblem(id, t)?.let { (text, fails) -> if (fails) problem("walk-lead", id, text) else warnings += Problem("walk-lead", id, text) }
                // A lesson's lines above More, its lead too, use only words and grammar met before this chapter (#2139):
                // the lesson opens before it, so a word the chapter uses earlier on is still new there.
                val before = walked.getOrNull(i - 1)?.words.orEmpty()
                for (t in step.topics.mapNotNull(catalog::topic).filter { it.id != c.topic && it.id !in NEW_IN_LEAD }) {
                    for ((jp, words) in topLines(id, t)) {
                        val known = walked.getOrNull(i - 1)?.grammar.orEmpty()
                        val new = unmetWords(words, before).map { it.lemma } + words.flatMap { it.grammar }.map { it.point.id }
                            .filter { it !in t.points && it !in known }.mapNotNull { catalog.topicOf(it)?.title }.distinct()
                        if (new.isNotEmpty()) problem("walk-lead-words", id, "${t.id} lesson opens before it with $jp, which uses ${new.joinToString()}, not met by then: " +
                            if (t.ownLead) "use words and grammar met before this chapter" else "set \"own_lead\" with a line in words and grammar met by then")
                    }
                }
            }
        }
    }

    private fun namedLeadProblems() {
        // A chapter's named lead is one of its lines using that topic.
        for ((id, leads) in tools.leads) for ((topic, line) in leads) {
            val lead = tools.needs[id]?.leads?.get(topic)
            if (lead == null || !Lessons.sameLine(line, sentence(id, lead))) problem("named-lead", id, "leads: $line isn't a line of it that uses $topic")
        }
    }

    private fun prologueProblems() {
        // The kana prologue: warm-ups for learners new to kana. Chapter n uses only the kana of the course's
        // first n sets, has no cast or grammar, and nothing follows it, so the path stands without it.
        val prologue = catalog.series.filter { it.prologue }.map { it.id }.toSet()
        for (series in catalog.series) {
            if (series.prologue) {
                if (series.after.isNotEmpty()) problem("prologue-follows", series.id, "a prologue follows no story")
                for (c in series.chapters) prologueChapterProblems(c).forEach { problem("prologue-chapter", c.story.id, it) }
            } else {
                val follows = series.after.filter { id -> id in prologue || catalog.series.any { s -> s.prologue && s.chapters.any { it.story.id == id } } }
                if (follows.isNotEmpty()) problem("prologue-followed", series.id, "follows the kana prologue (${follows.joinToString()}); the stories must stand without it")
            }
        }

        // The kana the stories start from are the prologue's, one set a warm-up.
        catalog.series.filter { it.prologue }.forEach { s ->
            if (s.chapters.size != KanaCourse.PROLOGUE_SETS) problem("prologue-sets", s.id, "${s.chapters.size} warm-ups, but the stories start from KanaCourse.PROLOGUE_SETS = ${KanaCourse.PROLOGUE_SETS} sets")
        }
    }

    private fun kanaPaceProblems() {
        // A kana a learner hasn't reached in practice has romaji over it, so a chapter adds only a few
        // that no chapter before it used: at most MAX_NEW_KANA, or its own limit in KANA_EXCEPTIONS.
        for (series in catalog.series) {
            for ((id, new) in tools.newKana(series)) {
                val most = KANA_EXCEPTIONS[id] ?: MAX_NEW_KANA
                if (new.size > most)
                    problem("kana-pace", id, "introduces ${new.size} new kana (${new.joinToString(" ")}), $most at most: reword, or use some in an earlier chapter")
            }
        }
    }

    /**
     * The library's rules (#684), each library story read from its `from` (its walk, [StoryTools.walk]):
     * it starts from a foundation or core chapter, and no story follows one; an early-tier story
     * ([StoryTools.startsEarly]) brings in no lesson; everyone who speaks in it is met in it, so it stands
     * alone, someone met before it as a cameo (`"cameo": true` in `meets`), and only there, unless it's set in
     * the foundation's scenes with its cast (`"setting": "foundation"`). Each chapter
     * fits its allowance at its `from` already ([walkProblems]); one with little to spare is a warning
     * ([LOW_HEADROOM]), since a learner who comes in by level and lacks a word it assumes counts that word
     * as new.
     */
    private fun libraryProblems(cast: Set<String>) {
        val kindOf = catalog.chapters.associate { (s, c) -> c.story.id to s.kind } + catalog.series.associate { it.id to it.kind }
        for (s in catalog.series) {
            if (s.kind == StoryKind.LIBRARY) {
                val from = s.from
                val kind = from?.let(kindOf::get)
                if (from != null && kind != StoryKind.FOUNDATION && kind != StoryKind.CORE)
                    problem("library-from", s.id, "starts from $from, ${kind?.let { "a ${it.id} chapter" } ?: "which is no chapter"}: a library story starts from a foundation or core chapter")
            } else {
                for (id in s.after.filter { kindOf[it] == StoryKind.LIBRARY }) problem("library-followed", s.id, "follows $id, a library story's: a library story stands alone, so no story follows it")
            }
            for (c in s.chapters) for (m in c.meets.filter { it.cameo && s.kind != StoryKind.LIBRARY })
                problem("library-cameo-outside", c.story.id, "${m.name} is a cameo, but only a library story has cameos")
        }
        for (s in catalog.series.filter { it.kind == StoryKind.LIBRARY }) {
            val walked = tools.walk(s)
            val before = walked.filter { !it.own }.flatMap { step -> step.chapter.meets.map { it.name } }.toSet()
            val early = tools.startsEarly(s)
            val here = HashSet<String>()
            // Its chapters with little to spare.
            val tight = ArrayList<String>()
            for (step in walked.filter { it.own }) {
                val c = step.chapter
                val id = c.story.id
                if (early && step.topics.isNotEmpty())
                    problem("library-early-lesson", id, "brings in ${step.topics.joinToString()}, but an early-tier story brings in no lesson: use grammar met by ${s.from}, or start it from foundation-end")
                for (m in c.meets) {
                    if (m.cameo && m.name !in before) problem("library-cameo-unmet", id, "${m.name} is a cameo, but isn't met before ${s.from}: take out \"cameo\"")
                    if (!m.cameo && m.name in before && m.name !in here) problem("library-cameo-unmarked", id, "${m.name} is met before ${s.from}: mark them \"cameo\": true, so a reader who knows them isn't told they met them")
                }
                here += c.meets.map { it.name }
                // Anyone met on the foundation speaks here only once this story meets them again; speaking before
                // anyone meets them is walkProblems' to say.
                val unmet = Speech.voices(c.story.body).filterNotNull().filter { it in cast && it in before && it !in here }.distinct()
                if (unmet.isNotEmpty() && s.id !in tools.foundationSet) problem(
                    "library-speaks-unmet",
                    id,
                    "${unmet.joinToString()} ${if (unmet.size == 1) "speaks, but isn't" else "speak, but aren't"} met in this story: " +
                        "add ${if (unmet.size == 1) "them" else "each"} to its \"meets\" with \"cameo\": true, so it stands alone",
                )
                val gap = step.gap
                if (gap.allowance - gap.words.size < lowHeadroom(gap.allowance)) tight += "${c.number} (${gap.words.size} of ${gap.allowance})"
            }
            // A learner missing a word the story assumes counts it as new (#684), so a chapter should have room for a few.
            if (tight.isNotEmpty()) warnings += Problem(
                "library-headroom",
                s.id,
                "little room under the allowance at ${s.from}, so a learner who lacks a word it assumes may not fit: " +
                    "new words in chapter${if (tight.size == 1) "" else "s"} ${tight.joinToString()} (see core/build/reports/library.md)",
            )
        }
    }

    /**
     * The library report (core/build/reports/library.md): each library story's start, what it assumes, its
     * room under the allowance a chapter at its `from`, and whether a learner who's read nothing opens it
     * from their reading level alone: every chapter fits the allowance with the words they're missing
     * counted as new, and they know every lesson it assumes.
     */
    fun libraryMarkdown(): String = buildString {
        val named = tools.points.entries.associate { (name, at) -> at to name }
        val levels = (5 downTo 1).toList()
        val jlpt = HashMap<Long, Int>()
        fun level(id: Long) = jlpt.getOrPut(id) { lexicon.entry(id)?.jlpt ?: 0 }
        appendLine("# The library")
        appendLine()
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories`. Each library story read from its `from`: the words and lessons it assumes (used, not brought in), and each chapter's new words there against its allowance (3% of its words, at least ${StoryPath.MIN_NEW}). A learner missing a word it assumes counts that word as new too, so room to spare lets learners who come in by their level fit. \"Opens at\" is a learner who has read nothing: every chapter fits with the words their level doesn't fill in counted as new, and their level covers every lesson it assumes. A guide; only the allowance at `from` is checked.")
        for (s in catalog.series.filter { it.kind == StoryKind.LIBRARY }) {
            val a = tools.assumes.getValue(s.id)
            val own = tools.walk(s).filter { it.own }
            val from = s.from ?: "nothing"
            appendLine()
            appendLine("## ${s.title} (`${s.id}`)")
            appendLine()
            appendLine("- From `$from`${named[from]?.let { " ($it)" }.orEmpty()}${if (tools.earlyTier(s)) ", early tier" else ""}; ${s.level ?: "no level"}${s.genres.takeIf { it.isNotEmpty() }?.let { "; ${it.joinToString()}" }.orEmpty()}.")
            appendLine("- Assumes ${a.words.size} words and ${a.topics.size} lessons${a.topics.takeIf { it.isNotEmpty() }?.let { ": ${it.joinToString()}" }.orEmpty()}.")
            val direct = levels.map { lv ->
                val words = HashSet<Long>()
                val grammar = catalog.grammar.filter { ReadLevel.knowsGrammar(lv, it.points) }.map { it.id }.toSet()
                val news = own.map { step ->
                    val n = StoryPath.newWords(step.needs.words) { it in words || ReadLevel.stabilityDays(lv, level(it)) != null }.size
                    words += step.needs.words.mapNotNull { it.wordId }
                    n
                }
                val lessons = a.topics.filter { it !in grammar && catalog.topic(it) != null }
                Triple(lv, news, lessons)
            }
            val opens = direct.filter { (_, news, lessons) -> lessons.isEmpty() && news.indices.all { news[it] <= own[it].gap.allowance } }.map { it.first }
            val n5 = direct.first()
            val over = n5.second.withIndex().count { (i, n) -> n > own[i].gap.allowance }
            val why = listOfNotNull(
                "${if (over == 1) "1 chapter is" else "$over chapters are"} over the allowance".takeIf { over > 0 },
                "it needs ${if (n5.third.size == 1) "a lesson" else "${n5.third.size} lessons"} N5 doesn't cover (${n5.third.joinToString()})".takeIf { n5.third.isNotEmpty() },
            )
            appendLine("- Opens at: ${if (opens.isEmpty()) "no reading level" else opens.joinToString(", ") { "N$it" }}${if (5 in opens) "" else "; at N5 ${why.joinToString(", and ")}"}.")
            appendLine()
            appendLine("| Chapter | Words | Allowed | New at `from` | To spare | New at N5 |")
            appendLine("| --- | --- | --- | --- | --- | --- |")
            for ((i, step) in own.withIndex()) {
                val gap = step.gap
                appendLine("| ${step.chapter.number}. ${step.chapter.story.title} | ${step.needs.running} | ${gap.allowance} | ${gap.words.size} | ${gap.allowance - gap.words.size} | ${n5.second[i]} |")
            }
        }
    }

    /**
     * The zero-to-N5 plan's rules (#1350), along the foundation and core in path order up to the foundation's end,
     * library stories left out, read by a learner with no reading level, each chapter's lessons as [StoryPath.gap]
     * gives them, a word topic its chapter names too: every N5 topic opens by `n5_by`; no N4-or-harder topic
     * opens before the story `n4_from`, except those in `n4_early`; one lesson a chapter at most, and a lesson-free
     * chapter between two that bring one in (the starter excepted); and, a warning only, no chapter longer than
     * `ramp` allows. What `known` lists is a warning naming its issue, and a problem once it passes.
     */
    /**
     * Splitting a long chapter at a scene break (#1747): the first part keeps the chapter's id, so saved progress keeps
     * it, and each later part names it in `split_from`. What's derived from the text (new words, lessons, kana,
     * allowances, who's met) the other rules check already; these catch what a split leaves to do by hand.
     */
    private fun splitProblems() {
        // A foundation chapter a beginner reads for most of a day is a warning, to split at a scene break.
        for ((id, m) in minutes) if (m > ChapterTime.LONG_MINUTES)
            warnings += Problem("chapter-long", id, "about %.1f minutes at a beginner's pace (1.2 s a character, 10 s a page at text size 1.0, the lesson before it at 170 English words a minute), over %.0f: split it at a scene break (:core:splitPlan -Pchapter=$id)".format(m, ChapterTime.LONG_MINUTES))

        // Each later part follows the chapter it was split from in its story, the parts in a row.
        val storyOf = catalog.series.flatMap { s -> s.chapters.map { it.story.id to s } }.toMap()
        val parts = tools.splitFrom.entries.groupBy({ it.value }, { it.key })
        for ((part, whole) in tools.splitFrom) {
            val story = storyOf[part] ?: continue
            if (whole !in storyOf) { problem("split-from", part, "split_from: no chapter $whole"); continue }
            if (storyOf[whole] != story) { problem("split-from", part, "split_from: $whole is in ${storyOf[whole]!!.id}, not ${story.id}; a part stays in its chapter's story"); continue }
            if (whole in tools.splitFrom) problem("split-from", part, "split_from: $whole is itself a later part; name the chapter it was split from, ${tools.splitFrom[whole]}")
        }
        for ((whole, later) in parts) {
            val story = storyOf[whole]?.takeIf { s -> later.all { storyOf[it] == s } } ?: continue
            val ids = story.chapters.map { it.story.id }
            val at = ids.indexOf(whole)
            val run = ids.subList(at + 1, minOf(ids.size, at + 1 + later.size))
            if (run.toSet() != later.toSet())
                problem("split-from", whole, "its parts ${later.joinToString()} come right after it in ${story.id}'s chapters, in reading order; ${story.id} has ${run.joinToString().ifEmpty { "nothing" }} there")
        }

        // What named the whole chapter named where it ended: its last part now, or a story starts or ends too early.
        val last = parts.mapNotNull { (whole, later) ->
            val ids = storyOf[whole]?.chapters?.map { it.story.id } ?: return@mapNotNull null
            whole to (later.maxByOrNull { ids.indexOf(it) } ?: return@mapNotNull null)
        }.toMap()
        fun named(ref: String?, where: String, page: String?) {
            val end = last[ref ?: return] ?: return
            problem("split-ref", page, "$where names $ref, which was split: name its last part, $end, where $ref used to end")
        }
        for (s in catalog.series) {
            named(s.from, "from", s.id)
            // A library story's `from` is its `after` too.
            for (a in s.after) if (a != s.from) named(a, "after", s.id)
        }
        for ((name, at) in StorySource.points(tools.root)) named(at, "stories.json's checkpoint $name", null)
        tools.plan?.let { plan ->
            named(plan.n5By, "plan.json's n5_by", null)
            named(plan.n4From, "plan.json's n4_from", null)
        }

        // A chapter's readings hold only in it, so the part that lost a pin reads the word the reader's way.
        for ((whole, later) in parts) {
            val group = listOf(whole) + later
            val chapters = group.mapNotNull { id -> catalog.chapters.firstOrNull { it.second.story.id == id }?.second?.story }
            for (pinned in chapters) for ((text, reading) in pinned.readings) for (other in chapters) {
                if (other === pinned || text in other.readings) continue
                val misread = tools.text.getValue(other.id).flatten().firstOrNull { it.surface == text && it.reading != reading } ?: continue
                problem("split-reading", other.id, "reads $text as ${misread.reading}; ${pinned.id} pins it ${reading}: pin it here too (\"readings\": {\"$text\": \"$reading\"}) if it means the same")
            }
        }

        // Someone a chapter meets is in it: a part that kept the `meets` of someone who's only in a later part
        // would show them as a new face too early.
        for ((whole, later) in parts) for (id in listOf(whole) + later) {
            val c = catalog.chapters.firstOrNull { it.second.story.id == id }?.second ?: continue
            for (m in c.meets) if (!m.premise && m.name !in c.story.body)
                problem("split-meets", id, "meets ${m.name}, who isn't in it: move the meeting to the part where they first appear")
        }
    }

    private fun planProblems(plan: StoryPlan) {
        val main = tools.pathChapters.filter { it.first.kind != StoryKind.LIBRARY }
        val endAt = tools.foundationEnd?.let { end -> main.indexOfFirst { it.second.story.id == end } } ?: -1
        val path = if (endAt >= 0) main.take(endAt + 1) else main
        val place = path.withIndex().associate { (i, sc) -> sc.second.story.id to i }
        fun chapterOf(ref: String): Int? = (tools.points[ref] ?: catalog.series.firstOrNull { it.id == ref }?.chapters?.lastOrNull()?.story?.id ?: ref).let(place::get)

        // Each chapter's lessons, read in order.
        val words = HashSet<Long>()
        val grammar = HashSet<String>()
        val common = tools.common.toHashSet()
        val lessons = path.map { (_, c) ->
            val n = tools.needs.getValue(c.story.id)
            val gap = StoryPath.gap(n, { it in words }, grammar, catalog, StoryPath.gateOpen(words.count { it in common }))
            val topics = (gap.topics + listOfNotNull(c.topic?.takeUnless { catalog.topic(it)?.points?.let(grammar::containsAll) == true })).distinct()
            words += n.words.mapNotNull { it.wordId }
            grammar += n.grammar + n.teaches + topics.flatMap { catalog.topic(it)?.points.orEmpty() }
            topics
        }
        val opens = HashMap<String, Int>()
        for ((i, topics) in lessons.withIndex()) for (t in topics) opens.putIfAbsent(t, i)
        fun id(i: Int) = path[i].second.story.id
        fun levelOf(t: GrammarTopic) = t.points.firstOrNull()?.let(::grammarPoint)?.level ?: 5

        // A failure plan.json lists under known is a warning naming its issue; one that passes now must come off.
        val found = HashSet<Pair<String, String>>()
        fun planProblem(rule: String, key: String, page: String?, text: String) {
            found += rule to key
            val issue = plan.known[rule]?.get(key)
            if (issue == null) problem(rule, page, text) else warnings += Problem(rule, page, "$text (known, $issue)")
        }

        plan.n5By?.let { by ->
            val at = chapterOf(by)
            if (at == null) problem("plan-file", null, "plan.json: n5_by names $by, which is no checkpoint, story or chapter on the path")
            else for (t in catalog.grammar.filter { levelOf(it) == 5 }) {
                val o = opens[t.id]
                if (o == null) planProblem("plan-n5-late", t.id, "grammar/${t.id}", "${t.title} (${t.id}) never opens on the path, but plan.json has every N5 topic open by $by (${id(at)}). Use it in a chapter by then, or change plan.json on purpose")
                else if (o > at) planProblem("plan-n5-late", t.id, id(o), "${t.title} (${t.id}) opens here, after $by (${id(at)}), where plan.json has every N5 topic open. Use it in an earlier chapter, or change plan.json on purpose")
            }
        }
        plan.n4From?.let { from ->
            val at = catalog.series.firstOrNull { it.id == from }?.chapters?.firstOrNull()?.story?.id?.let(place::get)
            if (at == null) problem("plan-file", null, "plan.json: n4_from names $from, which is no story on the path")
            else for (t in catalog.grammar.filter { levelOf(it) <= 4 && it.id !in plan.n4Early }) {
                val o = opens[t.id] ?: continue
                if (o < at) planProblem("plan-n4-early", t.id, id(o), "${t.title} (${t.id}, N${levelOf(t)}) opens here, before $from, where plan.json starts N4 topics (only ${plan.n4Early.sorted().joinToString().ifEmpty { "none" }} may come sooner). Reword it out, or change plan.json on purpose")
            }
        }
        for (t in plan.n4Early.filter { catalog.topic(it) == null }) problem("plan-file", null, "plan.json: n4_early names $t, which is no grammar topic")

        // One lesson at a time, as each story's walk already has it, but in the order the path reads them.
        val starter = catalog.series.firstOrNull { !it.prologue }?.chapters?.take(STARTER).orEmpty().map { it.story.id }.toSet()
        for ((i, topics) in lessons.withIndex()) {
            if (topics.size > 1) planProblem("plan-lessons", id(i), id(i), "brings in ${topics.size} lessons (${topics.joinToString()}) read in path order, one at most")
            val previous = lessons.getOrNull(i - 1)
            if (topics.isNotEmpty() && !previous.isNullOrEmpty() && !(id(i) in starter && id(i - 1) in starter))
                planProblem("plan-lessons", id(i), id(i), "brings in ${topics.joinToString()} right after ${id(i - 1)} brings in ${previous.joinToString()}, read in path order: keep a lesson-free chapter between them")
        }

        // Length grows as the words do, without a spike: a shape to watch, so only a warning.
        plan.ramp?.let { r ->
            val lines = path.map { it.second.story.translations.size }
            for (i in path.indices) {
                val (s, c) = path[i]
                if (r.skipLast && c == s.chapters.last()) continue
                val recent = lines.subList(maxOf(0, i - r.window), i).sorted()
                if (recent.isEmpty()) continue
                val median = maxOf(recent[recent.size / 2], r.floor)
                if (lines[i] > r.most * median) {
                    found += "plan-ramp" to id(i)
                    warnings += Problem("plan-ramp", id(i), "${lines[i]} lines, over ${r.most} times the $median of the ${recent.size} chapters before it on the path: trim or split it, or change plan.json's ramp on purpose")
                }
            }
        }

        for ((rule, keys) in plan.known) for ((key, issue) in keys) if (rule to key !in found)
            problem("plan-known", null, "plan.json: known lists $key under $rule ($issue), which passes now: take it out")
    }

    /** The chapters the solver can't reach ([stuck]). */
    private fun solverProblems(): List<String> {
        // Every chapter is reached from knowing nothing, without the prologue, which only Neither learners see.
        val path = tools.pathChapters
        val all = path.map { tools.needs.getValue(it.second.story.id) }
        val order = StoryPath.solve(all, catalog, tools.commonKeys).toSet()
        val stuck = all.indices.filter { it !in order }.map { path[it].second.story.id }
        if (stuck.isNotEmpty()) problem("solver", null, "the solver can't reach ${stuck.joinToString()}")
        return stuck
    }

    /**
     * The chapters in the order the app leads you through them: the stories
     * in path order, each library story right after the chapter it starts from,
     * since it opens there. Warm-ups are left out: their words aren't learned.
     */
    private fun pathOrder(): List<Pair<PathSeries, Chapter>> {
        val main = tools.pathChapters.filter { it.first.kind != StoryKind.LIBRARY }
        val at = main.withIndex().associate { (i, sc) -> sc.second.story.id to i }
        val sides = tools.pathChapters.filter { it.first.kind == StoryKind.LIBRARY }
            .groupBy { (s, _) -> tools.before(s).maxOfOrNull { at[it.story.id] ?: -1 } ?: -1 }
        return sides[-1].orEmpty() + main.flatMapIndexed { i, sc -> listOf(sc) + sides[i].orEmpty() }
    }

    /**
     * Each setup's learner reading [pathOrder] from where their path starts
     * ([StoryPath.start]): no level (Neither, after the warm-ups, or Both,
     * which open chapters alike) and each reading level, which fills in its words and grammar. Every
     * word of a chapter read is learned, as in the app: finishing a chapter starts each of its words
     * as a learning card, and a word counts as known once its card has left New, with no review
     * needed. A chapter that isn't open by then
     * is a problem naming what it's missing and where else the path has it.
     */
    private fun pathOrderProblems(): List<Pair<String, List<Problem>>> {
        val order = pathOrder()
        val listed = catalog.series.filter { !it.prologue }
        val place = order.withIndex().associate { (i, sc) -> sc.second.story.id to i }
        // The chapters that use each word, in path order.
        val uses = HashMap<Long, MutableList<String>>()
        for ((_, c) in order) for (w in tools.needs.getValue(c.story.id).words) w.wordId?.let { uses.getOrPut(it, ::ArrayList) += c.story.id }
        val jlpt = uses.keys.associateWith { lexicon.entry(it)?.jlpt ?: 0 }
        // Neither and Both open chapters alike: the warm-ups teach no words or grammar, and kana never lock a chapter.
        val setups = listOf("no level" to ReadLevel.NONE) + (5 downTo 1).map { "N$it" to it }
        return setups.map { (setup, level) ->
            val words = jlpt.filterValues { ReadLevel.stabilityDays(level, it) != null }.keys.toHashSet()
            val grammar = catalog.grammar.filter { ReadLevel.knowsGrammar(level, it.points) }.flatMap { it.points }.toHashSet()
            // What you knew before reading, as the app's start counts it; levels come only with both kana read.
            val start = StoryPath.start(listed.map { s -> s.chapters.map { tools.needs.getValue(it.story.id) } }, { it in words }, grammar, library = { listed[it].kind == StoryKind.LIBRARY }) { _, _ -> false }
            val atLevel = listed.withIndex().flatMap { (i, s) -> s.chapters.withIndex().filter { (j, _) -> start.before(i, j) }.map { it.value.story.id } }.toSet()
            val problems = ArrayList<Problem>()
            val common = tools.common.toHashSet()
            for ((_, c) in order) {
                val id = c.story.id
                // Chapters already at your level can be skipped; reading them would teach nothing new.
                if (id in atLevel) continue
                val n = tools.needs.getValue(id)
                val gap = StoryPath.gap(n, { it in words }, grammar, catalog, StoryPath.gateOpen(words.count { it in common }))
                if (!gap.ready) problems += Problem("path-order", id, buildList {
                    if (gap.words.size > gap.allowance) add("${gap.words.size} new words, ${gap.allowance} allowed: " + gap.words.joinToString { w ->
                        val other = w.wordId?.let { uses.getValue(it).firstOrNull { o -> o != id } }
                        w.lemma + when {
                            w.wordId == null -> " (no entry)"
                            other == null -> " (in no other chapter)"
                            place.getValue(other) < place.getValue(id) -> " (first in $other)"
                            else -> " (next in $other)"
                        }
                    })
                    if (gap.grammarLocked) add("grammar not met: " + gap.topics.joinToString { t ->
                        val first = tools.introductions[t].orEmpty().minByOrNull { place[it] ?: Int.MAX_VALUE }
                        t + (first?.let { " (first in $it)" } ?: " (no chapter uses it)")
                    })
                }.joinToString("; "))
                words += n.words.mapNotNull { it.wordId }
                grammar += n.grammar + n.teaches + gap.topics.flatMap { catalog.topic(it)?.points.orEmpty() }
            }
            setup to problems
        }
    }

    /**
     * Words in a lesson's lines, forms table and notes (folded under More too)
     * that a reader may not have met when it opens. A lesson opens before
     * whichever chapter first uses its topic, so it may use only the words
     * met by then on every story's walk that brings the topic in
     * ([StoryCatalog.introductions]): the words known after each such chapter
     * on its own walk ([steps]), that chapter's own included, in common; for
     * a library story, the words known at its `from` ([lessonWords]). A
     * level only adds words. A forms cell or a run of Japanese in a note
     * listed in the topic's `unmet`, with its `unmet_why`, may use new words:
     * it's shown for its form (一本, a sound change; 行った, an irregular
     * past), in plain ink. Example lines are always held to it.
     */
    private fun lessonWordProblems(): List<Problem> {
        val unmet = StorySource.unmet(tools.root)
        return buildList {
            for (t in catalog.grammar) {
                val at = tools.introductions[t.id].orEmpty().filter { it in steps }
                if (at.isEmpty()) continue
                val known = at.map(::lessonWords).reduce { a, b -> a intersect b }
                // What the rule allowed before library stories counted only the spine (#684), for PENDING_LESSONS.
                val oldKnown = at.map { steps.getValue(it).words }.reduce { a, b -> a intersect b }
                val opens = at.map { id -> libraryOf[id]?.let { "${it.from} (where ${it.id}, which brings it in, starts)" } ?: id }
                    .let { if (it.size == 1) it.single() else "${it.joinToString()} (the words all of them have met)" }
                val page = t.page.id
                val blocks = Lessons.blocks(t)
                val forms = blocks.filterIsInstance<LessonBlock.Forms>().flatMap { b -> b.rows.flatMap { it.cells } }
                val notes = blocks.filterIsInstance<LessonBlock.Note>().flatMap { it.pieces }.filterIsInstance<LessonPiece.Japanese>()
                val runs = tools.runs.getValue(Lessons.runsId(t))
                // What may be exempt: forms cells and note runs, shown in plain ink. Example lines never are.
                val exemptible = forms.map { Triple(it.text, "", runs[it.run]) } + notes.map { Triple(it.text, " in a note", runs[it.run]) }
                val shown = tools.text.getValue(page).map { p -> Triple(p.joinToString("") { it.surface }, "", p) } + exemptible
                val allowed = unmet[page]?.cells.orEmpty().toSet()
                if (allowed.isNotEmpty() && unmet[page]?.why.isNullOrBlank()) add(Problem("lesson-words-why", page, "unmet: say why in \"unmet_why\""))
                val used = HashSet<String>()
                var pending = false
                for ((i, shownRun) in shown.withIndex()) {
                    val (text, where, words) = shownRun
                    val new = unmetWords(words, known)
                    if (new.isEmpty()) continue
                    if (i >= shown.size - exemptible.size && text in allowed) used += text
                    else (if (t.id in PENDING_LESSONS && new.all { it.wordId in oldKnown }) warnings.also { pending = true } else this)
                        .add(Problem("lesson-words", page, "$text$where uses " + withFirstChapters(new) +
                            ", not met by $opens, which it opens before: use words a reader has by then"))
                }
                for (text in allowed - used) add(Problem("lesson-words-unused", page, "unmet: $text isn't a forms cell or note run with words a reader hasn't met; take it out"))
                if (t.id in PENDING_LESSONS && !pending) warnings += Problem("lesson-words-pending", page, "keeps the library's lesson-words rule now: take it off PENDING_LESSONS")
            }
        }
    }

    /**
     * Words in a foundation grammar popup's note or example that a reader may not have met when it can first open
     * (#1690): the popup opens from a word that uses its point, so by the first foundation chapter in path order
     * with one, it may use only the words of the foundation up to and including that chapter. A run of its note
     * listed in [POPUP_FORMS] may use new words, as it's there for its form; the example never may.
     */
    private fun popupWordProblems(): List<Problem> = buildList {
        val known = HashSet<Long>()
        val checked = HashSet<String>()
        for ((s, c) in tools.pathChapters) {
            if (s.kind != StoryKind.FOUNDATION) continue
            val id = c.story.id
            val needs = tools.needs.getValue(id)
            known += needs.words.mapNotNull { it.wordId }
            for (point in needs.grammar.mapNotNull(::grammarPoint).sortedBy { it.id }) {
                if (!checked.add(point.id)) continue
                val page = Lessons.pointId(point)
                val forms = POPUP_FORMS[point.id].orEmpty()
                val used = HashSet<String>()
                val text = Lessons.pointRuns(point)
                for ((i, words) in tools.pointRuns.getValue(page).withIndex()) {
                    val new = unmetWords(words, known)
                    if (new.isEmpty()) continue
                    // The example is the run after the note's.
                    val example = i == text.lastIndex
                    if (!example && text[i] in forms) used += text[i]
                    else add(Problem("popup-words", page, "${text[i]} in the ${point.pattern} popup's ${if (example) "example" else "note"} uses " + withFirstChapters(new) +
                        ", not met by $id, where it can first open: use words a reader has by then"))
                }
                for (form in forms - used) add(Problem("popup-words-unused", page, "POPUP_FORMS: $form isn't in the ${point.pattern} popup's note with words a reader hasn't met; take it out"))
            }
        }
    }

    /** The words to learn in [words] that aren't among those [known]. */
    private fun unmetWords(words: List<ReadingWord>, known: Set<Long>): List<ReadingWord> =
        StoryPath.words(listOf(words)).filter { it.wordId != null && it.wordId !in known }

    private fun withFirstChapters(words: List<ReadingWord>) =
        words.joinToString { w -> w.lemma + (firstMet[w.wordId]?.let { " (first in $it)" } ?: " (in no chapter)") }

    /**
     * The words a lesson opening before chapter [id] may use: those met by then on its story's walk, or for a
     * library story, met on the spine up to its `from` alone, so a new library story can't break a lesson
     * an older one brings in (#684).
     */
    private fun lessonWords(id: String): Set<Long> =
        libraryOf[id]?.let { s -> tools.walk(s).lastOrNull { !it.own }?.words.orEmpty() } ?: steps.getValue(id).words

    /**
     * Lead lines that use a point their lesson leaves to "More" (#575): a lesson opens before whichever
     * chapter first uses its topic, led by that chapter's line ([StepNeeds.leads]), so every point a lead
     * line of a chapter that can bring the topic in uses ([StoryCatalog.introductions], as [lessonPointProblems]
     * reads them, since #1640; side stories' too since #705) shows above More, in an example or a run of Japanese in the summary, notes or forms
     * ([upTop]). The part above More doesn't put anything off to it or to later, either.
     *
     * It sees a point appear up top, not that the English explains it: a word with the point and no word
     * on what it means passes, so a reviewer still reads the top part for the meaning a lead line needs.
     */
    private fun leadPointProblems(): List<Problem> = buildList {
        val warmUps = catalog.series.filter { it.prologue }.flatMap { s -> s.chapters.map { it.story.id } }.toSet()
        val leads = HashMap<String, LinkedHashMap<String, MutableList<String>>>()
        for ((_, c) in catalog.chapters) {
            val id = c.story.id
            if (id in warmUps) continue
            val text = tools.text.getValue(id)
            for ((topicId, line) in tools.needs.getValue(id).leads) {
                val topic = catalog.topic(topicId) ?: continue
                // Only a chapter that can bring the topic in opens its lesson (#1640): The string's 静かな never leads
                // だ / です, which every walk meets in Arrival 1.
                if (id !in tools.introductions[topicId].orEmpty()) continue
                val used = line.words.flatMap { i -> text[line.p][i].grammar.map { it.point.id } }.filter { it in topic.points }.distinct()
                for (point in used) leads.getOrPut(topicId, ::LinkedHashMap).getOrPut(point, ::ArrayList) += id
            }
        }
        for (t in catalog.grammar) {
            val shown = upTop(t)
            for ((point, chapters) in leads[t.id].orEmpty().filterKeys { it !in shown }) {
                val example = chapters.first().let { "$it, ${sentence(it, tools.needs.getValue(it).leads.getValue(t.id))}" }
                add(Problem("lead-point", t.page.id, "lead lines use $point in ${chapters.size} chapter${if (chapters.size == 1) "" else "s"} ($example), but nothing above More shows it: add a line with it, or a word with it in the summary or a note (a lone kana or a ～ ending isn't read), or name another lead in \"leads\""))
            }
            val put = Lessons.blocks(t).filter { !it.more }.flatMap { b ->
                when (b) {
                    is LessonBlock.Summary -> b.pieces
                    is LessonBlock.Note -> b.pieces
                    else -> emptyList()
                }
            }.filterIsInstance<LessonPiece.English>().joinToString("") { it.text }
            if (PUT_OFF.containsMatchIn(put)) add(Problem("lead-point-put-off", t.page.id, "the part above More puts something off (\"${PUT_OFF.find(put)!!.value}\"); a lead line can use any point, so explain it up top"))
        }
    }

    /**
     * Grammar a lesson shows above More that a reader hasn't met when it opens (#1590): every point in its lines, and
     * in the Japanese of its summary, notes and forms, is its own topic's, or one whose topic is met on every walk
     * that brings the lesson in, before that chapter (for a library story, on the spine up to its `from`). What's
     * under More may look ahead (～ました in the ～た lesson). A point in no topic is always fine.
     */
    private fun lessonPointProblems(): List<Problem> = buildList {
        val topicOf = HashMap<String, GrammarTopic>()
        for (t in catalog.grammar) for (p in t.points) topicOf.putIfAbsent(p, t)
        val metBefore = HashMap<String, Set<String>>()
        for (series in catalog.series) {
            val walked = tools.walk(series)
            for ((i, step) in walked.withIndex()) if (step.own) metBefore[step.chapter.story.id] = walked.getOrNull(i - 1)?.grammar.orEmpty()
        }
        fun met(id: String) = libraryOf[id]?.let { s -> tools.walk(s).lastOrNull { !it.own }?.grammar.orEmpty() } ?: metBefore.getValue(id)
        for (t in catalog.grammar) {
            val at = tools.introductions[t.id].orEmpty().filter { it in steps }
            if (at.isEmpty()) continue
            val known = at.map(::met).reduce { a, b -> a intersect b } + t.points
            val text = tools.text.getValue(t.page.id)
            val runs = tools.runs.getValue(Lessons.runsId(t))
            val shown = Lessons.blocks(t).filter { !it.more }.flatMap { b ->
                when (b) {
                    is LessonBlock.Line -> listOf("its line" to text[b.p])
                    is LessonBlock.Summary -> b.pieces.filterIsInstance<LessonPiece.Japanese>().map { "its summary" to runs[it.run] }
                    is LessonBlock.Note -> b.pieces.filterIsInstance<LessonPiece.Japanese>().map { "a note" to runs[it.run] }
                    is LessonBlock.Forms -> b.rows.flatMap { r -> r.cells.map { "its forms" to runs[it.run] } }
                }
            }
            for ((where, words) in shown) {
                val unmet = words.flatMap { w -> w.grammar.map { it.point.id } }.distinct().filter { it in topicOf && it !in known }
                if (unmet.isEmpty()) continue
                val jp = words.joinToString("") { it.surface }
                add(Problem("lesson-points", t.page.id, "$jp in $where, above More, uses " + unmet.joinToString { "$it (the ${topicOf.getValue(it).title} lesson)" } +
                    ", not met by ${at.joinToString()}, which it opens before: put it under More, or use grammar a reader has by then"))
            }
        }
    }

    /** Grammar tags in the stories and grammar popups that their text can't support ([GrammarTags]). */
    private fun tagProblems(): List<Problem> = buildList {
        for ((page, p) in storyAndPopupText()) for (m in GrammarTags.find(p)) add(Problem(m.rule, page, m.text))
    }

    /** Senses the word pane shows, in the stories and grammar popups, that what follows the word doesn't fit ([PaneSenses]). */
    private fun senseProblems(): List<Problem> = buildList {
        for ((page, p) in storyAndPopupText()) for (m in PaneSenses.find(p)) add(Problem(m.rule, page, m.text))
    }

    /** Every chapter's paragraphs, then every grammar popup's runs ([StoryTools.pointRuns]), each with its page. */
    private fun storyAndPopupText(): Sequence<Pair<String, List<ReadingWord>>> =
        (catalog.chapters.asSequence().map { it.second.story.id }.map { it to tools.text.getValue(it) } +
            tools.pointRuns.asSequence().map { it.key to it.value })
            .flatMap { (page, paragraphs) -> paragraphs.map { page to it } }

    /** The grammar points [topic]'s page shows above More: in its examples, and in the Japanese of its summary, notes and forms, as read. */
    private fun upTop(topic: GrammarTopic): Set<String> {
        val text = tools.text.getValue(topic.page.id)
        val runs = tools.runs.getValue(Lessons.runsId(topic))
        return Lessons.blocks(topic).filter { !it.more }.flatMap { b ->
            when (b) {
                is LessonBlock.Line -> listOf(text[b.p])
                is LessonBlock.Summary -> b.pieces.filterIsInstance<LessonPiece.Japanese>().map { runs[it.run] }
                is LessonBlock.Note -> b.pieces.filterIsInstance<LessonPiece.Japanese>().map { runs[it.run] }
                is LessonBlock.Forms -> b.rows.flatMap { r -> r.cells.map { runs[it.run] } }
            }
        }.flatten().flatMap { w -> w.grammar.map { it.point.id } }.toSet()
    }

    /**
     * What's wrong with chapter [id]'s lead line for [topic] ([StepNeeds.leads]), which its lesson opens with when
     * it comes before this chapter, with whether it fails the check: none, more than [LEAD_WORDS] counted words,
     * or no English of its own. Over [TopicLines.SHORT] is only a warning.
     */
    /**
     * The example lines above More of [topic]'s lesson as it opens before chapter [id], with their words but
     * for any wholly the topic's own (思う in ～と思う; not 塗る in 塗りにくい): the chapter's lead line in place
     * of its first unless it's `own_lead`, then the rest of the lesson's own.
     */
    private fun topLines(id: String, topic: GrammarTopic): List<Pair<String, List<ReadingWord>>> {
        fun line(p: List<ReadingWord>, at: Iterable<Int>) = at.map { it to p[it] }.filterNot { (k, w) ->
                w.grammar.any { u -> u.point.id in topic.points && (k > u.first || u.from == 0) && (k < u.last || u.to == null) }
            }.map { it.second }
        val text = tools.text.getValue(topic.page.id)
        val own = Lessons.blocks(topic).filterIsInstance<LessonBlock.Line>().filter { !it.more && (topic.ownLead || it.p > 0) }
            .map { b -> text[b.p].joinToString("") { it.surface } to line(text[b.p], text[b.p].indices) }
        val lead = tools.needs.getValue(id).leads[topic.id]?.takeIf { !topic.ownLead }
            ?.let { l -> sentence(id, l) to line(tools.text.getValue(id)[l.p], l.words) }
        return listOfNotNull(lead) + own
    }

    private fun leadProblem(id: String, topic: String): Pair<String, Boolean>? {
        val line = tools.needs.getValue(id).leads[topic] ?: return "no line of it uses $topic to open its lesson with" to true
        val n = StoryPath.counted(tools.text.getValue(id), line)
        val jp = sentence(id, line)
        val english = translation(id, line)
        return when {
            english.isNullOrBlank() -> "$topic lesson's line $jp has no English of its own" to true
            n > LEAD_WORDS -> "$topic lesson opens with $jp, $n words, $LEAD_WORDS at most: name a shorter one in \"leads\", or add one" to true
            n > TopicLines.SHORT -> "$topic lesson opens with $jp, $n words: a shorter line reads better" to false
            else -> null
        }
    }

    private fun sentence(id: String, line: LeadLine) = tools.sentence(id, line)

    private fun translation(id: String, line: LeadLine) = tools.translation(id, line)

    /**
     * #513's rule 3 on [series]'s walk, as a warning: at most [PACE_TOPICS] new topics per 100 new words over
     * any [PACE_CHAPTERS] chapters in a row, past the walk's first [PACE_FREE] topics. Each run is [series]'s
     * when its last chapter is and one of its chapters brings in a topic, so a run the stories share is told once.
     */
    private fun pace(series: PathSeries, walked: List<StoryTools.Step>) {
        if (series.prologue) return
        var seen = 0
        val counted = walked.map { step -> step.topics.count { seen++ >= PACE_FREE } }
        var worst: Triple<Int, Int, Int>? = null
        var over = 0
        for (end in PACE_CHAPTERS - 1 until walked.size) {
            val run = (end - PACE_CHAPTERS + 1)..end
            // A run is the story's when it ends in one of its chapters and it brings in a lesson there.
            if (!walked[end].own || run.none { walked[it].own && walked[it].topics.isNotEmpty() }) continue
            val topics = run.sumOf { counted[it] }
            val words = run.sumOf { walked[it].gap.newWords }
            if (topics * 100 <= PACE_TOPICS * words) continue
            over++
            val w = worst
            if (w == null || topics.toDouble() / maxOf(words, 1) > w.second.toDouble() / maxOf(w.third, 1)) worst = Triple(end, topics, words)
        }
        val (end, topics, words) = worst ?: return
        val from = walked[end - PACE_CHAPTERS + 1].chapter.story.id
        val rate = if (words == 0) "no new words" else "%.1f per 100 new words".format(topics * 100.0 / words)
        warnings += Problem("grammar-pace", series.id, "grammar pace: $over run${if (over == 1) "" else "s"} of $PACE_CHAPTERS chapters over $PACE_TOPICS topics per 100 new words; the most, $from to ${walked[end].chapter.story.id}: $topics topics, $words new words ($rate)")
    }

    /**
     * A topic's use along a story's walk: where it came in ([lesson], when [series] brings it in, with its
     * sentences in the [SOON] chapters after), and its longest run of chapters with no use that a use in one
     * of [series]'s own chapters closes ([gap], from [from] to [to], which may be in a story before it), and
     * the run still open at the walk's end ([open]).
     */
    data class GapRow(
        val topic: String,
        val lesson: String?,
        val soon: Int?,
        val gap: Int,
        val from: String?,
        val to: String?,
        val open: Int,
    )

    /**
     * Guidance, not a rule (grammar pace rule 4 in tools/stories/AGENTS.md): each topic's longest run of chapters on [series]'s walk with no
     * use of it, past the chapter that brings it in, so a story can bring a point back on purpose. A run over
     * [GAP_WARN] chapters that a use in one of [series]'s chapters closes is a warning; every row goes in
     * [gapReport]. Uses are sentences ([topicUses]); the walk counts every chapter, library stories listed in it too.
     */
    private fun gaps(series: PathSeries, walked: List<StoryTools.Step>) {
        // A library story's walk skips the chapters it doesn't start from.
        if (series.prologue || walked.none { it.own }) return
        val rows = ArrayList<GapRow>()
        for (t in catalog.grammar) {
            val start = walked.indexOfFirst { t.id in it.topics || it.grammar.containsAll(t.points) }
            if (start < 0) continue
            fun uses(i: Int) = topicUses[walked[i].chapter.story.id]?.get(t.id) ?: 0
            val lesson = walked[start].takeIf { it.own && t.id in it.topics }?.chapter?.story?.id
            val soon = lesson?.let { (start + 1..minOf(start + SOON, walked.size - 1)).sumOf(::uses) }
            var best: Triple<Int, Int, Int>? = null
            var last = start
            for (i in start + 1 until walked.size) {
                if (uses(i) == 0) continue
                val run = i - last - 1
                if (run > 0 && walked[i].own && run > (best?.first ?: 0)) best = Triple(run, last + 1, i - 1)
                last = i
            }
            val open = walked.size - 1 - last
            if (lesson == null && best == null && open == 0) continue
            val (gap, from, to) = best ?: Triple(0, -1, -1)
            rows += GapRow(t.id, lesson, soon, gap, walked.getOrNull(from)?.chapter?.story?.id, walked.getOrNull(to)?.chapter?.story?.id, open)
            if (gap > GAP_WARN) warnings += Problem("grammar-gap", series.id, "grammar gap: ${t.id} unused for $gap chapters, ${walked[from].chapter.story.id} to ${walked[to].chapter.story.id}; bring it back where it reads naturally")
        }
        gapReport[series.id] = rows
    }

    /** The gap report ([gaps]) as Markdown, a table a story. */
    fun gapMarkdown(): String = buildString {
        appendLine("# Grammar gaps")
        appendLine()
        appendLine("Written by `./gradlew -PcoreOnly=true :core:stories`. Guidance, not a rule: each topic's longest run of chapters with no use on each story's walk, closed by a use in that story (the run itself can start in a story before it), and the sentences using it in the $SOON chapters after the chapter that brings it in. Over $GAP_WARN chapters is a warning.")
        for ((id, rows) in gapReport) {
            if (rows.isEmpty()) continue
            appendLine()
            appendLine("## $id")
            appendLine()
            appendLine("| Topic | Brought in | Uses in the next $SOON | Longest gap | From | To | Unused at the end |")
            appendLine("| --- | --- | --- | --- | --- | --- | --- |")
            for (r in rows) appendLine("| ${r.topic} | ${r.lesson ?: ""} | ${r.soon ?: ""} | ${r.gap} | ${r.from ?: ""} | ${r.to ?: ""} | ${r.open} |")
        }
    }

    /**
     * What's wrong with a prologue chapter: a cast, a grammar topic or
     * grammar of any kind, or a kana the course hasn't taught by its set
     * (chapter n has the first n sets).
     */
    private fun prologueChapterProblems(c: Chapter): List<String> = buildList {
        if (c.meets.isNotEmpty()) add("a prologue chapter has no cast")
        if (c.topic != null) add("a prologue chapter teaches no grammar topic")
        val grammar = tools.needs.getValue(c.story.id).grammar
        if (grammar.isNotEmpty()) add("a prologue chapter uses no grammar: ${grammar.sorted()}")
        val sets = KanaCourse.sets.filter { it.script == Script.HIRAGANA }
        if (c.number > sets.size) {
            add("the kana course has no set ${c.number}")
            return@buildList
        }
        val taught = sets.take(c.number).flatMap { it.kana }.toSet()
        val untaught = KanaCourse.segments(c.story.body).filter { s -> s.any { it.isLetter() } && s !in taught }.distinct()
        if (untaught.isNotEmpty()) add("uses ${untaught.joinToString(" ")}, not taught by warm-up ${c.number} (it has ${sets[c.number - 1].kana.joinToString(" ")} and the rows before)")
    }

    /**
     * What's wrong with [topic]'s page as a lesson (the lesson guide in
     * tools/stories/AGENTS.md), or null: a first line from a chapter that
     * brings it in (shown from the Grammar list before it's met), a short summary, at most three examples and two notes
     * before "More", English before "More" in proportion to that chapter,
     * and a short forms table.
     */
    private fun lesson(topic: GrammarTopic): String? {
        val teaching = tools.introductions[topic.id].orEmpty()
        val chapter = teaching.firstOrNull() ?: return null
        val budget = lessonBudget(tools.needs.getValue(chapter).running)
        val shown = topic.page.notes.filter { !it.more }
        val words = shown.sumOf { countWords(it.text) }
        val first = topic.example?.first
        return when {
            first != null && !topic.ownLead && teaching.none { c -> sentences(c).any { Lessons.sameLine(first, it) } } ->
                "its first line, $first, isn't a line of $chapter, where it's first met; open with one of that chapter's own sentences"
            countWords(topic.summary) > SUMMARY_WORDS -> "its summary is ${countWords(topic.summary)} words; keep it to $SUMMARY_WORDS"
            topic.moreAt > 3 -> "${topic.moreAt} examples before More; keep three at most and fold the rest"
            shown.size > 2 -> "${shown.size} notes before More; keep two at most and fold the rest"
            words > budget -> "$words words of notes before More, $budget for a chapter of its length; fold the rest"
            (topic.forms?.rows?.size ?: 0) > 6 -> "${topic.forms!!.rows.size} rows of forms; keep six at most"
            else -> null
        }
    }

    /** Chapter [id]'s sentences, as it's read. */
    private fun sentences(id: String): List<String> = tools.text.getValue(id).flatMap { words ->
        sentenceRanges(words).map { r -> r.joinToString("") { words[it].surface } }
    }

    /**
     * Why a short run of Japanese in [topic]'s notes would mislead whoever taps
     * it, or null: a piece of a word in kana read as a word no story uses
     * (たい as 対, versus; かも as 鴨, a duck), or bare grammar read as another
     * lesson's (られる as the passive). Lone kana and ～ endings are shown as
     * written ([Lessons.fragment]). A run in the topic's [unmet] is a word in
     * its own right that the stories don't use yet (そっち in a table of
     * pointing words), so only its grammar is checked.
     */
    private fun misread(topic: GrammarTopic, run: List<ReadingWord>, unmet: Collection<String>): String? {
        val text = run.filter { it.kind != WordKind.PUNCTUATION }.joinToString("") { it.surface }
        if (text.length > SHORT_RUN) return null
        val word = run.firstOrNull { it.kind == WordKind.WORD && it.wordId != null && it.wordId !in storyWords }?.takeIf { Kana.isKana(text) && text !in unmet }
        val point = run.flatMap { it.grammar }.firstOrNull { it.point.id !in topic.points }?.point
            ?.takeIf { run.none { it.kind == WordKind.WORD || it.kind == WordKind.NAME } }
        val read = word?.let { "the word ${lexicon.describe(it.wordId).substringBefore(' ')}" } ?: point?.let { "${it.pattern}, ${it.meaning}" } ?: return null
        return "$text in its notes reads as $read: write it as ～$text, or as a whole word"
    }

    /** A new word as a writer wants it: 歌 (うた, N5). */
    private fun word(w: StepWord) = w.wordId?.let(lexicon::entry)?.let { e ->
        val level = if (e.jlpt == 0) "not JLPT" else "N${e.jlpt}"
        if (Kana.isKana(w.lemma)) "${w.lemma} ($level)" else "${w.lemma} (${e.kana}, $level)"
    } ?: "${w.lemma} (no entry)"

    /** What a writer needs to know about chapter or grammar page [id]: its new words and grammar, and anything wrong with it. */
    fun chapter(id: String): String = buildString {
        val step = steps[id]
        val page = catalog.chapters.firstOrNull { it.second.story.id == id }?.second?.story ?: catalog.grammar.firstOrNull { it.page.id == id }?.page
            ?: return "No chapter or grammar page $id. Chapters are story/slug (new-housemate/through-the-wall), grammar pages grammar/id."
        appendLine("$id: ${page.title}")
        if (step != null) {
            val gap = step.gap
            appendLine("  ${step.needs.running} words, ${gap.words.size} new of ${gap.allowance} allowed${if (gap.words.isEmpty()) "" else ": " + gap.words.joinToString(", ", transform = ::word)}")
            appendLine("  Grammar: ${step.needs.grammar.sorted().joinToString(" ")}")
            if (step.topics.isNotEmpty()) appendLine("  Brings in: ${step.topics.joinToString(" ")}${if (step.topics.size > 1) " (one at most)" else ""}")
            if (id in stuck) appendLine("  The solver can't reach it.")
        }
        val own = problems.filter { it.page == id }
        appendLine(if (own.isEmpty()) "  No problems." else "  Problems:")
        for (p in own) appendLine("    ${p.text}")
        // Off the lists, the reader goes by its tokenizer and how common each entry is, which can miss
        // what the story means (弦 as つる, a bowstring, in a story about guitars).
        val off = tools.text.getValue(id).flatten().filter { it.kind == WordKind.WORD && it.surface.any(Kanjis::isKanji) && it.wordId?.let(lexicon::entry)?.jlpt == 0 }
            .distinctBy { it.wordId }
        if (off.isNotEmpty()) appendLine("  Off the JLPT lists, so check they're read as meant: ${off.joinToString(", ") { "${it.lemma} (${lexicon.entry(it.wordId!!)!!.kana})" }}")
        readings[id]?.let { r ->
            appendLine("  Readings to check (pin one in \"readings\" if it's wrong):")
            for (line in r) appendLine("    $line")
        }
    }

    /** build/reports/story-path.txt: each story's chapters with their new words, and everything wrong. */
    fun report(): String = buildString {
        for (series in catalog.series) {
            for (c in series.chapters) {
                val step = steps[c.story.id] ?: continue
                val gap = step.gap
                appendLine("${c.story.id} ${c.story.title}  words ${gap.words.size}/${gap.allowance}, total ${step.words.size}${step.topics.takeIf { it.isNotEmpty() }?.let { "; teaches ${it.joinToString()}" }.orEmpty()}")
                appendLine("    grammar ${step.needs.grammar.sorted()}")
                for (w in gap.words) appendLine("    ${w.lemma} ${w.wordId} ${lexicon.describe(w.wordId)}")
            }
            appendLine()
        }
        // Words met in only one chapter get no reinforcement from reading; aim to bring them back.
        val chaptersWith = HashMap<Long, Int>()
        for (n in tools.needs.values) for (id in n.words.mapNotNull { it.wordId }.distinct()) chaptersWith.merge(id, 1, Int::plus)
        val once = chaptersWith.filterValues { it == 1 }.keys
        appendLine("Words in one chapter only (${once.size} of ${chaptersWith.size}): ${once.joinToString(" ") { lexicon.describe(it).substringBefore('/') }}")
        if (readings.isNotEmpty()) {
            appendLine()
            appendLine("Readings to check:")
            for ((id, r) in readings) for (line in r) appendLine("$id: $line")
        }
        appendLine()
        appendLine("Problems:")
        for (p in problems.distinct()) appendLine(p.toString())
    }

    companion object {
        /** Story kinds whose chapters need no description or image brief yet (#2186); drop one to require them there. */
        val ART_EXEMPT = listOf(StoryKind.CORE, StoryKind.LIBRARY)

        private val JAPANESE = Regex("[\\p{IsHiragana}\\p{IsKatakana}\\p{IsHan}]")

        /** A brief opens with its season, as the style guide's scene block does ("Early summer, …"). */
        private val BRIEF_SEASON = Regex("^\\s*(early |late |mid-?)?(spring|summer|autumn|winter)\\b", RegexOption.IGNORE_CASE)

        /** The most characters (code points) of a chapter's description, from "Descriptions and image briefs". */
        const val DESCRIPTION_MAX = 90

        private const val NUMERALS = "0123456789０１２３４５６７８９一二三四五六七八九十百千万何"

        /** The most kana a chapter introduces, hiragana and katakana together. */
        const val MAX_NEW_KANA = 4

        /** Chapters allowed more than [MAX_NEW_KANA], each pinned at what it has so it can't grow (#1161). */
        private val KANA_EXCEPTIONS = mapOf(
            // アレックス alone is five of them: Alex's name labels his first texts here (#2104), and romaji
            // over the kana not practised yet carries it.
            "arrival/narita" to 9,
        )

        /**
         * Fewer new words to spare than this under a library chapter's [allowance] at its `from` is a warning:
         * a third of it, at least one.
         */
        fun lowHeadroom(allowance: Int) = maxOf(1, allowance / 3)

        /**
         * Topics whose lessons were written before the library's rules (#684) and use words of the story that
         * brings them in, which its `from` doesn't cover: a warning for now, not a problem, until the Lesson
         * Planner rewrites their lines. Each comes off once it keeps the rule. Add nothing here.
         */
        private val PENDING_LESSONS = emptySet<String>()

        /**
         * Japanese in grammar popups' notes that may use words a reader hasn't met, by point id, as a lesson's
         * `unmet` may: it names an ending or shows how a form is built, before a reader has many words (#242, #1691).
         */
        private val POPUP_FORMS = mapOf(
            // How each form is made, with the everyday and irregular verbs.
            "ta" to setOf("食べる", "食べた", "買った", "すいた", "来る", "する", "来た", "した", "うまい", "うまかった", "いい", "よかった"),
            "nai" to setOf("食べる", "いる", "食べない", "する", "しない"),
            "tai" to setOf("いる"),
            "masu" to setOf("する", "します"),
            "ku-adverb" to setOf("よく"),
            "chuu" to setOf("ちゅう", "じゅう", "日本中"),
            // Endings and other spellings named on their own, which read as words.
            "te-kudasai" to setOf("ください"),
            "yori" to setOf("より…"),
            "kata" to setOf("かた"),
            "ga-but" to setOf("けど"),
            "volitional" to setOf("おう", "よう"),
            "potential" to setOf("られる", "れる"),
        )

        /** The first chapters of the first story, the starter: they may bring in a topic each, back to back. */
        private const val STARTER = 3

        /** The most counted words a lesson's lead line may have. */
        const val LEAD_WORDS = 20

        /**
         * Lessons whose lines may use a word met only in their chapter, as no line in words met by then
         * shows the point: だ opens before the first chapter, when nothing is known; before ～た and ～たい
         * the few verbs met give no natural line.
         */
        val NEW_IN_LEAD = setOf("da", "ta", "tai")

        /** #513's rule 3: at most this many new topics per 100 new words over [PACE_CHAPTERS] chapters, past the first [PACE_FREE]. */
        private const val PACE_TOPICS = 10
        private val QUOTE = Regex("「[^」]*」")

        /** The stories stage lines may be in (#2194): the N5 foundation and the kana warm-ups. */
        val STAGE_KINDS = setOf(StoryKind.FOUNDATION, StoryKind.PROLOGUE)

        /** The longest a stage line may be, in characters (code points). */
        const val STAGE_CHARS = 80

        /** The most stage lines a chapter may have, for now: Lesson Planner may change it (#2195). */
        const val STAGE_LINES = 3

        /** Lines in a row, from this many speakers, past which hidden names leave who's who unclear. */
        private const val HIDDEN_RUN = 3

        private const val PACE_CHAPTERS = 10
        private const val PACE_FREE = 11

        /** A topic unused for more chapters than this in a row is a warning ([gaps]); its first uses are counted over [SOON]. */
        private const val GAP_WARN = 8
        private const val SOON = 2

        /** A run of Japanese in a lesson's notes this short is checked for what it reads as. */
        private const val SHORT_RUN = 3

        /** English above a lesson's More that puts a point off to it, or to later (#575). */
        private val PUT_OFF = Regex("\\b(under|in) More\\b|\\bcomes? later\\b")

        /** The most a topic's summary may be, in words. */
        const val SUMMARY_WORDS = 35

        /**
         * The most words of notes a lesson shows before "More": short for the
         * first chapters, which are a dozen words long, and up to 90 once
         * chapters reach 120 words.
         */
        fun lessonBudget(chapterWords: Int) = minOf(90, 30 + chapterWords / 2)

        /** Words of English, counting a run of Japanese as one. */
        fun countWords(text: String) = text.split(' ').count { it.any(Char::isLetterOrDigit) }

        /** Reads a chapter named by id or by its file (tools/stories/series/new-housemate/through-the-wall.json). */
        fun pageId(arg: String): String = File(arg).path.replace('\\', '/').substringAfter("tools/stories/series/").removeSuffix(".json")
    }
}

/** A chapter's new words for a reader who has read only the chapters before it on a list, against its allowance. */
data class MainLineMargin(val id: String, val count: Int, val allowance: Int, val words: List<String>) {
    val fits get() = count <= allowance
}

/**
 * Each of [chapters] (id and needs, in reading order) read by someone who knows nothing but what the ones before
 * it taught: its new words against its allowance, counted as [StoryPath.readsInOrder] counts them. Only words
 * are compared; the path-order check covers grammar.
 */
fun mainLineMargins(chapters: List<Pair<String, StepNeeds>>): List<MainLineMargin> =
    StoryPath.gapsInOrder(chapters.map { it.second }, { false }, emptySet()).toList().mapIndexed { i, g ->
        MainLineMargin(chapters[i].first, g.words.size, g.allowance, g.words.map { it.lemma })
    }
