package ca.danielpower.jstudy.data

import android.content.Context
import ca.danielpower.jstudy.core.CastMember
import ca.danielpower.jstudy.core.CastVoice
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.Furigana
import ca.danielpower.jstudy.core.GrammarFirst
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaNotes
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.core.Narration
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.ReadingsMet
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.Recordings
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.SpeakerLabels
import ca.danielpower.jstudy.core.stagesBefore
import ca.danielpower.jstudy.core.Speech
import ca.danielpower.jstudy.core.StepNeeds
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryRef
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.StoryText
import ca.danielpower.jstudy.core.TopicLines
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.kanaLine
import ca.danielpower.jstudy.core.romajiLine
import ca.danielpower.jstudy.core.sentenceRanges

/**
 * Reading a chapter or a grammar page into words: its paragraphs, speakers, notes and kana notes, a
 * lesson's lead line and "From your stories", each line's clip, a list's first lines, and the reader's
 * saved place. [Repository] owns one and hands its callers through unchanged (#664); it shares the
 * progress store, the catalog, the dictionary and the story path ([StoryPathStore]) with it.
 */
internal class ChapterReader(
    private val appContext: Context,
    private val store: ProgressStore,
    private val catalogOf: () -> StoryCatalog,
    private val needsOf: () -> Map<String, StepNeeds>,
    private val dictionaryOf: () -> Dictionary,
    private val paths: StoryPathStore,
    /** A text file in the app's assets ([Repository.assetText]). */
    private val assetText: (String) -> String,
    private val kanaState: () -> KanaState,
    private val verticalAllowed: (KanaState) -> Boolean,
    private val verticalOpen: () -> Boolean = { true },
    private val readerStyle: () -> ReaderStyle,
    /** How the stories first write each word ([Repository.storySpelling]), which a card heads it with before it's met. */
    private val storySpelling: (Long) -> String? = { null },
) {
    private val catalog: StoryCatalog get() = catalogOf()
    private val needs: Map<String, StepNeeds> get() = needsOf()
    private val dictionary: Dictionary get() = dictionaryOf()

    /** The stories' cast with their voices, in the order the stories meet them, so each keeps theirs as stories are added. */
    fun castVoices(): List<Pair<String, CastVoice>> = catalog.cast.mapNotNull { m -> m.voice?.let { m.name to it } }

    /** Saved chapter or grammar page [id], with its text from the bundled stories. */
    fun story(id: Long): SavedStory? = store.row(id)?.let(::withText)

    /**
     * A chapter or a grammar page, read into words. A grammar page opened before chapter [before] (a saved
     * story id) leads with that chapter's line for its topic in place of its own first ([leadLine]).
     */
    fun readStory(id: Long, before: Long? = null): StoryReading? {
        val page = story(id) ?: return null
        val topic = topicOfPage(page)
        // Before a chapter, only that chapter's row is needed: the page has no "From your stories" then.
        val saved = when {
            topic == null -> emptyMap()
            before != null -> store.row(before)?.let { mapOf(it.pathId to it) }.orEmpty()
            else -> paths.savedPath()
        }
        val lead = topic?.let { leadLine(it, before, saved) }
        // The lead line, with its English and clip (and its speaker, where that's the point), stands in for the page's first.
        val story = if (lead == null) page else page.copy(translations = listOf(lead.line.english.orEmpty()) + page.translations.drop(1))
        val paragraphs = paragraphs(page).let { if (lead == null) it else listOf(lead.line.words) + it.drop(1) }
        val runs = topic?.let { text(Lessons.runsId(it)) }.orEmpty()
        // Not before a chapter, where the page has none; never the line it leads with.
        val fromStories = if (before != null) emptyList() else topic?.let { storyLines(it, lead, saved) }.orEmpty()
        val extra = runs + fromStories.map { it.words }
        // The note and example of each grammar point a word here can open in the pane (#1693): read at build time,
        // all in one small file read once, so opening a chapter only looks up a few more words.
        val pointRuns = (paragraphs + extra).asSequence().flatten().flatMap { it.grammar }.map { it.point }.distinctBy { it.id }
            .associate { it.id to text(Lessons.pointId(it)) }.filterValues { it.isNotEmpty() }
        // With the entries words learned as another are read as (#1362), whose meanings the pane shows.
        val ids = HashSet<Long>()
        for (p in paragraphs + extra + pointRuns.values.flatten()) for (w in p) {
            w.wordId?.let(ids::add)
            w.entry?.let(ids::add)
        }
        val statuses = store.wordStatuses()
        val kana = kanaState()
        val warmUp = paths.isWarmUp(story)
        val words = dictionary.words(ids).let { if (warmUp) warmUpWords(story, paragraphs, it) else it }
        val notes = notes(story, paragraphs, kana)
        val knewBefore = paths.grammarKnewBefore()
        return StoryReading(
            story = story,
            paragraphs = paragraphs,
            speakers = Speech.speakers(story.body).let { if (lead == null) it else listOf(lead.line.speaker) + it.drop(1) },
            labels = labels(page.pathId, page.body).let { if (lead == null) it else listOf(lead.line.label) + it.drop(1) },
            words = words,
            statuses = statuses,
            lesson = topic,
            notes = notes.first,
            kanaNotes = notes.second,
            noteRuns = chapterOf(story)?.let { text(Lessons.notesId(it)) }.orEmpty(),
            pointRuns = pointRuns,
            lessons = lessons(),
            extra = extra,
            fromStories = fromStories,
            teaches = if (story.readAt != null) null else shownIn(story, knewBefore),
            warmUp = warmUp,
            // A warm-up is the first read of kana met minutes before, so it keeps romaji over every one.
            unreadKana = if (warmUp) KanaCourse.units.map { it.text }.toSet() else kana.unread,
            unclearKana = kana.unclear,
            verticalAllowed = verticalAllowed(kana),
            // Worked out only where the row shows: the path isn't needed before then.
            verticalOpen = !verticalAllowed(kana) || verticalOpen(),
            stages = if (lead == null) chapterOf(story)?.stages?.let(::stagesBefore).orEmpty() else emptyMap(),
            names = (paragraphs + extra).flatten().filter { it.kind == WordKind.NAME }.map { it.surface }.distinct()
                .mapNotNull { name -> catalog.nameGloss(name)?.let { name to it } }.toMap(),
            metReadings = store.metReadings(ids),
            cards = cardHeadings(statuses.keys.intersect(ids), words),
            grammarReadable = knewBefore + paths.grammarReadEnough(),
            speakerLabels = chapterOf(story)?.speakerLabels ?: SpeakerLabels.SHOWN,
            sceneStarts = chapterOf(story)?.sceneStarts.orEmpty(),
            quoted = Speech.quoted(story.body).let { if (lead == null) it else listOf(lead.line.quoted) + it.drop(1) },
        ).let { r ->
            // The lead line's paragraph is the first, so its parts are the first lines of the narration.
            r.copy(clips = clips(story, r.narration).mapIndexed { i, clip -> if (lead != null && r.narration[i].p == 0) lead.line.parts.getOrNull(i)?.clip else clip })
        }
    }

    /** The grammar topic chapter [story] shows as new on a first reading ([GrammarFirst.shownIn]). */
    private fun shownIn(story: StoryRef, knewBefore: Set<String>): GrammarTopic? {
        val first = paths.grammarFirst()
        val uses = needs[story.pathId] ?: return null
        val topics = uses.grammar.mapNotNull { catalog.topicOf(it)?.id }.distinct() + listOfNotNull(catalog.chapter(story.pathId)?.second?.topic)
        val read = store.pathRows(topics.mapNotNull { first[it] }.toSet()).filterValues { it.readAt != null }.keys
        return catalog.teaches(story.pathId, emptySet(), knewBefore, GrammarFirst.shownIn(first, story.pathId, topics, read))
    }

    /** A line a lesson leads with: where it's from, and the line as "From your stories" shows one. */
    private class Lead(val chapter: String, val p: Int, val words: IntRange, val line: StoryLine)

    /**
     * The line [topic]'s lesson leads with in place of its page's first (#534): before chapter [before],
     * that chapter's ([StepNeeds.leads]); opened any other time, the line from the chapter you met it in
     * ([GrammarFirst]). Null for the page's own: from the Grammar list before you've met it, for a
     * topic met by your level, or for a word topic, which no line uses.
     */
    private fun leadLine(topic: GrammarTopic, before: Long?, saved: Map<String, StoryRow>): Lead? {
        val chapter = if (before != null) saved.values.firstOrNull()?.pathId else paths.grammarFirst()[topic.id]
        val at = chapter?.let { needs[it]?.leads?.get(topic.id) } ?: return null
        // A plain sentence, its English too, as the lesson's own lines are, unless who says it is the point (#2139).
        return storyLine(saved, chapter, at.p, at.words)?.let { line ->
            Lead(chapter, at.p, at.words, if (topic.speaker) line else line.copy(
                speaker = null, label = null, words = Lessons.unquoted(line.words), english = line.english?.let(Lessons::unquotedEnglish),
            ))
        }
    }

    /** Kana's recordings, which come with the app, by file name. */
    val bundledClips: Set<String> by lazy { appContext.assets.list(Recordings.DIR).orEmpty().toSet() }

    /**
     * Each of [lines]' recording, when it has a voice to be recorded in: in
     * its story's narrator's voice, and each of the cast's own, played at its
     * voice's gain. It's downloaded when wanted, and a line not recorded yet
     * is read by the phone.
     */
    fun clips(story: StoryRef, lines: List<NarrationLine>): List<Recording?> {
        val narrator = catalog.chapter(story.pathId)?.first?.narrator
        val voices = catalog.voices
        return Recordings.clips(lines, voices, catalog.cast.associateBy { it.name }, narrator).map { clip ->
            clip?.let { (key, voice) -> Recording(Recordings.file(key), voices.gains[voice]?.toFloat() ?: 0f) }
        }
    }

    /** The bundled chapter [story] was saved from, with its text, if it's one. */
    private fun chapterOf(story: StoryRef): PathStory? = chapterTexts[story.pathId]

    /** The bundled chapters' text, read a story at a time as they're wanted (#710). */
    private val chapterTexts = ChapterTexts({ catalog }) { file ->
        try {
            assetText("stories/text/$file")
        } catch (_: java.io.FileNotFoundException) {
            null
        }
    }

    /** The bundled chapter or grammar page [id], with its text. */
    private fun bundled(id: String): PathStory? = catalog.topicOfPage(id)?.page ?: chapterTexts[id]

    /** [row] with the text of the bundled chapter or grammar page it was saved for; null for one the app no longer has. */
    fun withText(row: StoryRow): SavedStory? =
        bundled(row.pathId)?.let { SavedStory(row.id, row.pathId, it.title, it.body, it.translations, row.readAt) }

    /** A warm-up's [words], each with the sense its lines use where the chapter pins one ([StorySenses.inWarmUp]). */
    private fun warmUpWords(story: StoryRef, paragraphs: List<List<ReadingWord>>, words: Map<Long, Word>): Map<Long, Word> {
        val pins = StorySenses.inWarmUp(chapterOf(story)?.senses.orEmpty(), paragraphs)
        return words.mapValues { (id, word) -> pins[id]?.let { word.copy(storySenseIndex = it, storyGloss = null) } ?: word }
    }

    /**
     * A chapter's notes, each shown from the end of the paragraph before it; two after one paragraph share its marker.
     * Then its kana notes ([KanaNotes]), after the paragraph each kana first comes in, with the `kana_notes`
     * value to save for them, or null when it's already right. A read: [saveKanaNotes] writes it when the chapter opens.
     */
    private fun notes(story: StoryRef, paragraphs: List<List<ReadingWord>>, kana: KanaState): Pair<Map<Int, List<List<LessonPiece>>>, KanaNotesSave?> {
        val chapter = chapterOf(story) ?: return emptyMap<Int, List<List<LessonPiece>>>() to null
        val own = chapter.notes.zip(Lessons.notes(chapter)).groupBy({ it.first.before - 1 }, { it.second })
        val saved = store.getValue(SavedKeys.KANA_NOTES)
        // Unset before kana notes came in: the chapters already read had their chance to show them.
        val shown = saved?.let(KanaNotes::parse) ?: run {
            val read = store.pathRows().values.filter { it.readAt != null }.sortedBy { it.readAt }
                .asSequence().mapNotNull { s -> chapterOf(s)?.let { s to it } }
            val text = texts.once()
            // A sequence: the pass stops as soon as it can, and only the chapters it reaches are parsed.
            KanaNotes.shownBefore(read.map { (s, c) -> Triple(c.id, text(s.pathId), c.notes.map { n -> n.text }) }, kana.unclear)
        }
        val picked = KanaNotes.pick(paragraphs, kana.unclear, shown, chapter.id, chapter.notes.map { it.text }, paths.grammarFirst())
        val toSave = if (saved == null || picked.any { it.note.id !in shown }) {
            KanaNotesSave(from = saved, to = KanaNotes.format(shown + picked.associate { it.note.id to chapter.id }))
        } else null
        val added = picked.filter { it.text != null }.groupBy({ it.p }, { listOf<LessonPiece>(LessonPiece.English(it.text!!)) })
        return (own.keys + added.keys).associateWith { own[it].orEmpty() + added[it].orEmpty() } to toSave
    }

    /** Saves the kana notes [StoryReading.kanaNotes] says an opened chapter showed, so later chapters don't repeat them. */
    fun saveKanaNotes(save: KanaNotesSave) {
        // Only if the value is still the one the reading was worked out from, so a restore in between isn't overwritten.
        store.writing { if (store.getValue(SavedKeys.KANA_NOTES) == save.from) store.setValues(mapOf(SavedKeys.KANA_NOTES to save.to)) }
    }

    private val texts = StoryTexts { file -> assetText("stories/read/$file") }

    /**
     * The words of [paragraphs] the reader drew with furigana (or romaji) over their kanji at least once, as
     * [StoryReading.showsFurigana] does, from the same cards and readings met: a credit that takes one across known
     * holds its reading ([Furigana.aided], [Reviewer.readCredit], #1881). Worked out at the finish, before it moves any
     * card, from the cards as they are then: a review answered while the chapter was open can differ from what it drew.
     */
    fun aidedWords(paragraphs: List<List<ReadingWord>>): Set<Long> {
        val words = paragraphs.flatten()
        val ids = words.mapNotNullTo(HashSet()) { it.wordId }
        if (ids.isEmpty()) return emptySet()
        words.forEach { w -> w.entry?.let(ids::add) }
        val statuses = store.wordStatuses()
        val entries = dictionary.words(ids)
        val furigana = entries.mapValues { (_, w) -> w.furigana?.map { Ruby(it.base, it.ruby) }.orEmpty() }.filterValues { it.isNotEmpty() }
        val readings = ReadingsMet(store.metReadings(ids), furigana, cardHeadings(statuses.keys.intersect(ids), entries), fadedWords(statuses))
        return Furigana.aided(words) { w ->
            val status = statuses[w.wordId]
            Furigana.shows(w, status?.mastery ?: 0, status == null, readings, status?.readingHeld ?: false)
        }
    }

    /**
     * Each of [ids] as its review card heads it ([Word.shownAsMet]: わかる in kana, 早い though a chapter writes 速い), so a
     * story keeps the furigana over kanji no card has shown ([ReadingsMet], #2021, #2031).
     */
    private fun cardHeadings(ids: Set<Long>, words: Map<Long, Word>): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        val met = store.metWords(ids)
        return ids.mapNotNull { id -> words[id]?.let { id to it.shownAsMet(MetWord.asked(met[id], storySpelling(id))).display } }.toMap()
    }

    /** [story]'s paragraphs of words. */
    fun paragraphs(story: StoryRef): List<List<ReadingWord>> = text(story.pathId)

    /** Page [pathId]'s speakers in its [body] as words, a paragraph each ([Speech.labels]). */
    fun labels(pathId: String, body: String): List<List<ReadingWord>?> = Speech.labels(body, text(Speech.labelsId(pathId)))

    /** The paragraphs of words the story tools read for [id]: a page, or a grammar page's runs. */
    fun text(id: String): List<List<ReadingWord>> = texts[id]

    /** Where each grammar topic is used in the chapters, worked out by the story tools (core [TopicLines]). */
    private val topicLines by lazy {
        TopicLines.parse(assetText("stories/lines.json"))
    }

    /**
     * A few lines using [topic] in the chapters you've read, the chapter read last first, as core
     * [TopicLines.pick] picks them, [leaving] out the line its lesson leads with.
     */
    private fun storyLines(topic: GrammarTopic, leaving: Lead?, saved: Map<String, StoryRow>): List<StoryLine> {
        val readAt = saved.mapNotNull { (id, story) -> story.readAt?.let { id to it } }.toMap()
        val lines = topicLines[topic.id].orEmpty().filterNot { leaving != null && it.chapter == leaving.chapter && it.p == leaving.p && it.words == leaving.words }
        return TopicLines.pick(lines, readAt, topic.points.size).mapNotNull { storyLine(saved, it.chapter, it.p, it.words) }
    }

    /**
     * Words [range] of paragraph [p] of chapter [chapterId], one sentence, as a lesson shows it: its grammar
     * spans counted from its first word, its speaker, English and clip. Null when the chapter isn't in [saved].
     */
    private fun storyLine(saved: Map<String, StoryRow>, chapterId: String, p: Int, range: IntRange): StoryLine? {
        val row = saved[chapterId] ?: return null
        val chapter = catalog.chapter(chapterId) ?: return null
        val story = withText(row) ?: return null
        val paragraphs = paragraphs(story)
        val words = paragraphs.getOrNull(p) ?: return null
        val speakers = Speech.speakers(story.body)
        val quoted = Speech.quoted(story.body)
        // More than one where a quote is attributed inside it.
        val narration = Narration.lines(paragraphs, speakers, quoted).filter { it.p == p && it.words.first >= range.first && it.words.last <= range.last }
        if (narration.isEmpty()) return null
        val parts = narration.zip(clips(story, narration)).map { (line, clip) -> SpokenPart(line, clip) }
        val sentence = paragraphs.take(p).sumOf { sentenceRanges(it).size } + sentenceRanges(words).indexOf(range)
        val start = range.first
        val end = range.last - start
        return StoryLine(
            chapter = chapter.let { (series, c) -> "${series.title} ${c.number} · ${c.story.title}" },
            speaker = speakers.getOrNull(p),
            label = labels(story.pathId, story.body).getOrNull(p),
            words = range.map { i ->
                val w = words[i]
                w.copy(grammar = w.grammar.map { it.copy(first = (it.first - start).coerceIn(0, end), last = (it.last - start).coerceIn(0, end)) })
            },
            english = story.translations.getOrNull(sentence),
            text = narration.joinToString("") { it.text },
            clip = parts.first().clip,
            quoted = quoted.getOrNull(p),
            parts = parts,
        )
    }

    /** Each grammar point's topic page, saved when the path was. */
    private fun lessons(): Map<String, Long> {
        val saved = store.pathRows()
        return catalog.grammar.flatMap { t -> saved[t.page.id]?.id?.let { id -> t.points.map { it to id } }.orEmpty() }.toMap()
    }

    /** The grammar topic whose page [story] is, if it's one. */
    fun topicOfPage(story: StoryRef): GrammarTopic? = catalog.topicOfPage(story.pathId)

    /** Whether [story] is a kana warm-up. */
    /**
     * The readings finishing chapter [story] meets: each word's kanji as written there, so its furigana
     * can fade with the word (#200). None for a grammar page or a warm-up, whose words aren't learned there.
     */
    fun readingsIn(story: StoryRef): Set<MetReading> =
        if (catalog.chapter(story.pathId) == null || paths.isWarmUp(story)) emptySet() else ReadingsMet.meetIn(paragraphs(story).flatten())

    /**
     * Every spelling finishing chapter [story] meets its words in ([MetWord.spellingsIn], #1141), for kanji pages.
     * None for a grammar page or a warm-up, as [readingsIn].
     */
    fun spellingsIn(story: StoryRef): Map<Long, List<MetWord>> =
        if (catalog.chapter(story.pathId) == null || paths.isWarmUp(story)) emptyMap() else MetWord.spellingsIn(paragraphs(story), ::ownSpelling)

    /** The spelling the dictionary shows word [id] in, which a line pin met in another kanji spelling is kept against ([MetWord.meeting], #1583). */
    fun ownSpelling(id: Long): String? = dictionaryOf().word(id)?.display

    /**
     * Whether chapter [story] is the first kana warm-up and you've never tapped a word: its
     * first word's pane then opens on its own, to show what a tap does (#843).
     */
    fun showsTapIntro(story: StoryRef): Boolean {
        val (series, chapter) = catalog.chapter(story.pathId) ?: return false
        return series.prologue && chapter.number == 1 && store.getValue(SavedKeys.WORD_TAPPED) == null
    }

    /** You've tapped a word in a story yourself, so no pane opens on its own again. */
    fun wordTapped() {
        if (store.getValue(SavedKeys.WORD_TAPPED) == null) store.setValues(mapOf(SavedKeys.WORD_TAPPED to "1"))
    }

    /** Whether chapter [id]'s text has any of [kana]: read only for the chapters asked about, which have nothing else new. */
    fun hasKana(id: String, kana: Collection<String>): Boolean = chapterTexts[id]?.body?.let { body -> kana.any { it in body } } == true

    /**
     * The first lines of [chapters] as a list previews them, by chapter id: in
     * kana where the reader would show furigana (core [kanaLine], #858), with
     * romaji under every one while any hiragana is still to be practised (core
     * [romajiLine], [previewsShowRomaji], #1949), and said by their reading, as
     * the reader says its words.
     * Read from the one small file the build keeps every chapter's first
     * paragraph in ([StoryText.firstLines]).
     */
    fun firstLines(chapters: List<ChapterEntry>): Map<String, LinePreview> {
        val lines = chapters.associate { c ->
            val id = StoryText.firstId(c.chapter.story.id)
            c.chapter.story.id to (text(id).firstOrNull().orEmpty() to labels(id, c.chapter.story.first).firstOrNull())
        }
        val unread = kanaState().unread
        val ids = lines.values.flatMap { (words, label) -> words + label.orEmpty() }.mapNotNullTo(HashSet()) { it.wordId }
        // The reader's own furigana rule, over these lines' words.
        val reading = lineReading(ids)
        return lines.mapValues { (_, line) ->
            val (words, label) = line
            val said = (label.orEmpty() + words).joinToString("") { it.said() }
            LinePreview(kanaLine(words, reading::showsFurigana, label), romajiLine(words, unread, label), said)
        }.filterValues { it.said.isNotEmpty() }
    }

    /** [cast]'s names as words ([CastNames]), each as the chapter that introduces them reads it ([StoryText.castId]). */
    fun castNames(cast: List<CastMember>): CastNames {
        val names = cast.map { member ->
            catalog.chapters.firstNotNullOfOrNull { (_, c) ->
                c.meets.indexOf(member).takeIf { it >= 0 }?.let { text(StoryText.castId(c.story.id)).getOrNull(it) }
            }?.takeIf { it.isNotEmpty() } ?: Speech.plainLabel(member.name)
        }
        return CastNames(names, lineReading(names.flatten().mapNotNull { it.wordId }))
    }

    /**
     * A reading with no text, only what decides how the reader draws a word for you: its furigana
     * ([StoryReading.showsFurigana]) and romaji over the kana not practised. For lines shown outside a
     * chapter: a list's first lines, a word page's "In your stories".
     */
    fun lineReading(ids: Collection<Long>): StoryReading {
        val kana = kanaState()
        return StoryReading(
            story = SavedStory(0, "", "", ""),
            paragraphs = emptyList(),
            words = dictionary.words(ids),
            statuses = store.wordStatuses(),
            metReadings = store.metReadings(ids),
            grammarReadable = paths.grammarKnewBefore() + paths.grammarReadEnough(),
            unreadKana = kana.unread,
            unclearKana = kana.unclear,
        )
    }

    fun readerPlace(): ReaderPlace? {
        val parts = store.getValue(SavedKeys.READER_PLACE)?.split(':') ?: return null
        if (parts.size < 3) return null
        // One saved before the first word was (with the reader style in its place) has only its page.
        val p = parts.getOrNull(3)?.toIntOrNull()
        val i = parts.getOrNull(4)?.toIntOrNull()
        return ReaderPlace(
            parts[0].toLongOrNull() ?: return null,
            parts[1].toIntOrNull() ?: return null,
            parts[2].toIntOrNull() ?: return null,
            if (p != null && i != null) p to i else null,
        )
    }

    fun saveReaderPlace(place: ReaderPlace) {
        val at = place.at?.let { (p, i) -> ":$p:$i" } ?: ""
        store.setValues(mapOf(SavedKeys.READER_PLACE to "${place.storyId}:${place.page}:${place.pages}$at", SavedKeys.READER_LAYOUT to readerLayout()))
    }

    /** What decides how a chapter divides into pages: the reader's size, font and direction, and the system's text scale (pages are counted at it, so a saved count only holds at the same one, #955). */
    fun readerLayout(): String = readerStyle().let { "${it.size}/${it.font.name}/${it.vertical}/${appContext.resources.configuration.fontScale}" }

    /** Whether the saved reader place was counted under the layout in use now; one saved before layouts were kept can't say, so it doesn't. */
    fun pagesStillFit(): Boolean = store.getValue(SavedKeys.READER_LAYOUT) == readerLayout()

    fun clearReaderPlace() = store.deleteValue(SavedKeys.READER_PLACE)
}

/** The words of [statuses] whose own reading has faded ([Furigana.faded]), for a use read as one of them ([ReadingsMet]). */
internal fun fadedWords(statuses: Map<Long, WordStatus>): Set<Long> =
    statuses.filterValues { Furigana.faded(it.mastery, it.readingHeld) }.keys
