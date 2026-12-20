package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.ChapterArt
import androidx.lifecycle.SavedStateHandle
import ca.danielpower.jstudy.audio.SpokenLine
import ca.danielpower.jstudy.core.chapterHeading
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.metBefore
import ca.danielpower.jstudy.data.CastNames
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NarrationLine
import ca.danielpower.jstudy.core.PageTime
import ca.danielpower.jstudy.core.PageTimer
import ca.danielpower.jstudy.core.TimedPage
import ca.danielpower.jstudy.core.PhoneVoice
import ca.danielpower.jstudy.core.Recording
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.Voices
import ca.danielpower.jstudy.core.nextHeld
import ca.danielpower.jstudy.core.progressStories
import ca.danielpower.jstudy.core.topicLabel
import ca.danielpower.jstudy.data.finished
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.SpeechSettings
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.StoryUse
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The reader for [AppViewModel], which owns it and keeps the functions screens call (#662): opening a
 * chapter or a grammar page, reopening one after Android stopped the app, finishing it and its end page,
 * and reading it aloud.
 */
internal class ReaderFlow(private val host: FlowHost, private val saved: SavedStateHandle) {
    private val repo get() = host.repo
    private val _screen get() = host.screen
    private val _limit get() = host.limit
    private val _speech get() = host.speech
    private val viewModelScope get() = host.scope
    private val clips get() = host.clips
    private val voice get() = host.voice
    private val voiceEngine get() = host.voiceEngine
    private val kana get() = host.kana
    private fun launchIo(block: suspend () -> Unit) = host.launchIo(block)
    private fun now() = host.now()
    private fun refreshBadge() = host.refreshBadge()
    private fun showStories() = host.showStories()

    // Where Back goes from a grammar page: the screen it was opened from.
    internal var beforeGrammar: Screen? = null
    // The page the open story is on, and the reader's place there ([StoryPager]), set from the main thread.
    @Volatile internal var readerPage = 0
        private set
    @Volatile private var readerPlaceAt: Pair<Int, Int>? = null
    // Whether the open story's end has been reached.
    private var readingFinished = false
    // For the open path story: your mastery when it opened, and the words you
    // looked up, which reading doesn't credit.
    private var masteryAtOpen: Map<Long, Int> = emptyMap()
    // Tapped on the main thread, read when the story ends.
    private val lookedUpWords: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    // Home or the Review tab, when the open chapter was started there: Back goes back to it, not to the story's list.
    internal var chapterFrom: Screen? = null

    // Times the reader's pages for the day's time (#1694), on the main thread; what it ends is saved in order.
    private val pages = PageTimer()
    private val timedPages = ArrayDeque<PageTime>()

    // The chapter open when Android stopped the app in the background, and its page's first word (#462). Saved
    // state outlives that but not closing the app, so a launch from the icon still starts on Home.
    private val reopen = saved.get<Long>(READER)?.let { Reopen(it, saved.get<Long>(READER_THEN)) }
    private val reopenAt = saved.get<IntArray>(READER_AT)?.let { it[0] to it[1] }

    init {
        viewModelScope.launch {
            _screen.collect { screen ->
                val reopens = (screen as? Screen.StoryReader)?.reopens
                if (reopens != saved.get<Long>(READER)?.let { Reopen(it, saved.get<Long>(READER_THEN)) }) {
                    saved[READER] = reopens?.id
                    saved[READER_THEN] = reopens?.then
                    saved.remove<IntArray>(READER_AT)
                }
            }
        }
    }

    /** At launch: the chapter open when Android stopped the app, on its page again. False when there's none to open. */
    fun resume(): Boolean {
        val reopen = reopen
        if (reopen == null || repo.story(reopen.id) == null) return false
        refreshBadge()
        val then = reopen.then?.let { repo.story(it) }?.let { afterLesson(it, repo.story(reopen.id)?.let(repo::topicOfPage)) }
        showStory(reopen.id, then = then, resume = reopenAt)
        return true
    }

    fun setReaderStyle(style: ReaderStyle) {
        _screen.update { if (it is Screen.StoryReader) it.copy(style = style) else it }
        launchIo { repo.setReaderStyle(style) }
    }

    /** The reader as it's left for another screen, to come back to the same place. */
    fun left(reader: Screen.StoryReader): Screen.StoryReader = reader.copy(startPage = readerPage, startAt = null, resumeAt = readerPlaceAt)

    /** A grammar page showed what ～ means: the next one folds it. The page in view keeps it open. */
    fun tildeNoteShown() {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (state.tildeSeen) return
        launchIo { repo.markTildeNoteSeen() }
    }

    /** The end page showed the Library line: later links skip it. */
    fun libraryIntroShown() {
        launchIo { repo.markLibraryIntroSeen() }
    }

    /** The reader's settings menu opened: vertical text is no longer new. */
    fun readerMenuOpened() {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (!state.verticalNew) return
        _screen.update { if (it is Screen.StoryReader) it.copy(verticalNew = false) else it }
        launchIo { repo.markVerticalSeen() }
    }

    /** Each story's next chapter when it has nothing new to learn, best first ([Repository.nothingNew]). */
    private fun nothingNew(path: List<SeriesEntry>): List<ChapterEntry> = repo.nothingNew(path)

    /**
     * Open a story. A chapter's new grammar's page comes first, then the
     * chapter; its new words you learn by reading.
     * Past today's limit, a chapter that adds more asks first, unless [anyway].
     */
    fun openStory(id: Long, anyway: Boolean = false) = launchIo {
        // From a chapter (its end page's Next), it keeps where the first was opened from.
        when (val from = _screen.value) {
            is Screen.StoryReader -> {}
            is Screen.Home, is Screen.ReviewTab -> chapterFrom = from
            else -> chapterFrom = null
        }
        beginStory(id, anyway)
    }

    // Opening a chapter asks several things of the story path, so it's worked out once for them.
    // What's open in the library is noted first, so the stories the chapter's end opens are the ones called new (#904).
    fun beginStory(id: Long, anyway: Boolean = false) = repo.onePath {
        repo.libraryOpened(repo.storyPath(), now())
        // Vertical text opens once the N5 stories are behind you, noted here for anyone already past them (#2194).
        repo.noteVerticalOpen(repo.storyPath())
        startChapter(id, anyway)
    }

    private fun startChapter(id: Long, anyway: Boolean) {
        _limit.value = null
        val story = repo.story(id) ?: return showStories()
        val learn = repo.stepToLearn(story)
        val adding = learn?.newWords ?: 0
        // The over-limit sheet asks first when the day's stop comes before the chapter, for the stop's reason ([DayStop.sheet]).
        val stop = repo.pace(now()).today(adding)
        val sheet = stop.sheet
        if (!anyway && sheet != null) {
            val chapter = repo.chapterEntry(story)
            _limit.value = LimitPrompt(
                id, chapter?.series?.takeIf { it.single }?.title ?: story.title, chapter?.takeIf { !it.series.single }?.tag,
                sheet, stop.sheetLead(easyRead = nothingNew(repo.storyPath()).isNotEmpty()),
            )
            return
        }
        continueChapter(story, learn)
    }

    /**
     * On towards reading [story]: a kana warm-up's row of kana, then its new grammar's page, then the story.
     * Kana you haven't reached in practice have romaji over them there (#1147).
     */
    fun continueChapter(story: SavedStory, learn: StepToLearn?) {
        repo.warmUpKana(story, now())?.let { kana ->
            this.kana.kanaThenStory = story.id
            return this.kana.beginKana(thenCards = false, warmUp = kana)
        }
        val page = learn?.topic?.let { repo.grammarPageId(it) } ?: return showStory(story.id)
        beforeGrammar = null
        showStory(page, then = afterLesson(story, learn.topic))
    }

    /**
     * Where the button at the end of [lesson]'s page before [story] goes, and what it says: on to the next lesson
     * the chapter takes first ("Next: the だ / です (is) lesson"), else into the chapter.
     */
    private fun afterLesson(story: SavedStory, lesson: GrammarTopic?): NextStep {
        val next = repo.lessonsBefore(story).firstOrNull { it.id != lesson?.id }
        return NextStep(story.id, next?.let { "Next: the ${topicLabel(it)} lesson" } ?: readLabel(story))
    }

    /** The button at the end of a grammar page before [story]. */
    private fun readLabel(story: SavedStory): String {
        val chapter = repo.chapterEntry(story)
        return "Read " + if (chapter != null && !chapter.series.single) chapterHeading(chapter) else chapter?.series?.title ?: story.title
    }

    /** The button at the end of a grammar page before a chapter: the grammar counts as seen, and the chapter opens. */
    fun readAfterLesson() = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        val then = state.then ?: return@launchIo
        repo.topicOfPage(state.reading.story)?.let { repo.learnGrammar(it, now(), then.storyId) }
        // A chapter open because nothing else would open it takes every lesson it's missing first, in turn (#800).
        val story = repo.story(then.storyId) ?: return@launchIo
        val next = repo.lessonsBefore(story).firstOrNull()
        val page = next?.let(repo::grammarPageId)
        if (page != null) showStory(page, then = afterLesson(story, next)) else showStory(then.storyId)
    }

    /**
     * A grammar topic's page, from the Grammar list or a grammar point in a
     * story; Back returns there, to the same page of the story. From one
     * grammar page to another, Back skips the first.
     */
    fun openGrammar(pageId: Long) = launchIo {
        val screen = _screen.value
        if (screen !is Screen.StoryReader || screen.reading.lesson == null) {
            beforeGrammar = if (screen is Screen.StoryReader) left(screen) else screen
        }
        showStory(pageId)
    }

    /**
     * The page the open story has settled on, of [pages] counting the finish stamp's, and the reader's place
     * [at] it: a word, or [ON_STAMP]. For an unfinished chapter the word is kept, so Home can come back to it.
     */
    fun readerAt(page: Int, pages: Int, at: Pair<Int, Int>?, chars: Int = 0) {
        (_screen.value as? Screen.StoryReader)?.takeIf { it.reading.lesson == null }?.let { state ->
            val story = state.reading.story
            // The finish stamp's page and the end page aren't reading.
            val reading = page < pages - 1 && state.impact == null
            timed(this.pages.show(TimedPage("${story.id}:$page", story.pathId, chars, timed = reading), now()))
        }
        readerPage = page
        readerPlaceAt = at
        // The stamp's page isn't a place to come back to: the last page of text, seen just before it, is.
        val word = at?.takeIf { it != ON_STAMP } ?: return
        val state = _screen.value as? Screen.StoryReader ?: return
        if (state.reading.lesson == null && state.reopens != null) saved[READER_AT] = intArrayOf(word.first, word.second)
        if (state.reading.lesson != null || state.impact != null || state.reading.story.readAt != null) return
        val place = ReaderPlace(state.reading.story.id, page, pages - 1, word)
        viewModelScope.launch(Dispatchers.IO) { repo.saveReaderPlace(place) }
    }

    /** The app went behind another, or the screen off: the page's visit ends (#1694). */
    fun readerPaused() = timed(pages.pause(now()))

    /** Back in front: the page in view is timed again. */
    fun readerResumed() = pages.resume(now())

    /** The reader is gone from the screen: nothing is timed until a page shows again. */
    fun readerLeft() = timed(pages.close(now()))

    /** Keeps [page]'s time, in order, off the main thread. */
    private fun timed(page: PageTime?) {
        if (page == null || page.millis <= 0) return
        synchronized(timedPages) { timedPages.addLast(page) }
        launchIo { saveTimed() }
    }

    /** Saves the pages timed so far, each once: before a chapter's finish, so its last page counts towards the stop. */
    private fun saveTimed() {
        val at = now()
        while (true) {
            val page = synchronized(timedPages) { timedPages.removeFirstOrNull() } ?: return
            repo.addReadTime(page, at)
        }
    }

    /** Open a story, or a grammar page; a grammar page leaves the story it was opened from as it was. */
    fun showStory(id: Long, then: NextStep? = null, startAt: Pair<Int, Int>? = null, resume: Pair<Int, Int>? = null) {
        // Readings of cards overdue since a rollover come back, as Home brings them back (#2021), if Home hasn't since.
        repo.holdLapsed(now())
        val reading = repo.readStory(id, before = then?.storyId) ?: return showStories()
        reading.kanaNotes?.let(repo::saveKanaNotes)
        // A lesson is timed as one page from here; a chapter's pages once the pager shows one (#1694).
        val lesson = reading.lesson?.let { TimedPage("${reading.story.id}:lesson", chapter = null, chars = null) }
        timed(if (lesson != null) pages.show(lesson, now()) else pages.close(now()))
        val style = repo.readerStyle()
        var startPage = 0
        var resumeAt: Pair<Int, Int>? = null
        readerPlaceAt = null
        if (reading.lesson == null) {
            readingFinished = false
            masteryAtOpen = repo.masteries(reading.words.keys)
            lookedUpWords.clear()
            // Back on the page with the word you'd got to, however the pages are laid out now.
            // A place saved before words were kept has only its page.
            // A chapter reopened after Android stopped the app has its own place, read or not.
            val place = repo.readerPlace()?.takeIf { it.storyId == id && resume == null }
            resumeAt = resume ?: place?.at
            startPage = place?.takeIf { it.at == null }?.page ?: 0
            readerPage = startPage
        }
        val chapter = repo.chapterEntry(reading.story)
        _screen.value = Screen.StoryReader(
            reading, style, chapter = chapter, next = chapter?.let(::nextStep), then = then, startPage = startPage, startAt = startAt,
            resumeAt = resumeAt, verticalNew = repo.verticalNew(),
            tapIntro = if (reading.lesson == null && startAt == null && repo.showsTapIntro(reading.story)) firstWord(reading) else null,
            tildeSeen = reading.lesson != null && repo.tildeNoteSeen(),
        )
        getClips(reading)
    }

    // ------------------------------------------------------------ recordings

    /** Downloads [reading]'s recordings that aren't on the phone yet; a chapter's are a few hundred KB. */
    private fun getClips(reading: StoryReading) {
        clips.fetch(reading.clips.filterNotNull().filter { !it.bundled && clips.local(it) == null })
    }

    /** The next chapter's recordings, fetched as one ends so it plays offline too. */
    private fun prefetchClips(next: NextStep?) {
        next?.let { repo.readStory(it.storyId) }?.let { clips.fetch(it.clips) }
    }

    /**
     * After [chapter]: the chapter Home's card offers ([Repository.endNext]), so the two never disagree (#828). It's
     * its story's next chapter you haven't read unless Home sends you elsewhere, as past a grammar lock or a story
     * with nothing new. Past today's limit it's still the path's next, with Home's nothing-new pick under it (#994).
     */
    private fun nextStep(chapter: ChapterEntry): NextStep? = repo.onePath {
        val end = repo.endNext(now())
        val next = end.chapter ?: return@onePath null
        // It's the next in order whatever the daily limit (#282); past it, the label says how many new words it adds.
        val pace = repo.pace(now())
        fun adds(c: ChapterEntry) = if (repo.isWarmUp(c.story)) 0 else c.gap.newWords
        val label = when {
            next.series.id == chapter.series.id -> "Next: ${chapterHeading(next)}"
            next.series.kind == StoryKind.LIBRARY -> libraryNextLabel(next.series.title, pathDone = progressStories(repo.storyPath()).let { m -> m.isNotEmpty() && m.all { it.finished } })
            else -> "Next story: ${next.series.title}"
        }
        // Each story is offered once (#1293): Next wins, then a story the chapter opened, then the nothing-new pick.
        val branch = repo.branchesOpenedBy(chapter).firstOrNull { it.series.id != next.series.id }
        val nothingNew = end.nothingNew?.takeIf { offersOnce(next.series.id, branch?.series?.id, it.series.id) }?.let {
            NextStep(it.story.id, "or read ${sentenceName(it)} · Easy read")
        }
        val easyRead = end.easyRead?.let { NextStep(it.story.id, easyReadButton(it)) }
        // Home's short easy read, before the once-only filter: past the day's time it takes the button (#1967).
        val shortRead = end.nothingNew?.let { NextStep(it.story.id, easyReadButton(it)) }
        val step = NextStep(next.story.id, pace.today(adds(next)).withNew(label), newWords = adds(next), nothingNew = nothingNew, warmUpsDone = end.warmUpsDone, easyRead = easyRead, shortRead = shortRead,
            continues = if (end.overLimit) null else repo.continuesLine(chapter, next))
        // A story that branches off here, as a quiet second way on (#295); Next stays the main one.
        // A library story isn't Next (#904): the end page points to its page in the library instead.
        step.copy(
            // What Next leads to, in the pane over the finish page; never a locked chapter's (docs/art, principle 5).
            preview = next.chapter.description.takeIf { it.isNotEmpty() && (next.ready || next.read) }
                ?.let { ChapterPreview(chapterHeading(next), it, ChapterArt.chapter(next.chapter)) },
            branch = branch?.let {
                if (it.series.kind == StoryKind.LIBRARY) NextStep(it.next!!.story.id, it.series.title, libraryStory = it.series.id, libraryIntro = !repo.libraryIntroSeen())
                else NextStep(it.next!!.story.id, "New story open: ${it.series.title}")
            },
        )
    }

    /**
     * The finish stamp at the end of the text marks the story read, timed from when it was opened. It's saved
     * straight away, so leaving while the stamp lands still finishes it; the summary follows once the stamp's been seen.
     */
    fun finishStory() {
        val summaryAt = now() + stampShown(host.app)
        launchIo { finish(summaryAt) }
    }

    private fun finish(summaryAt: Long) {
        val state = _screen.value as? Screen.StoryReader ?: return
        if (readingFinished) return
        readingFinished = true
        val at = now()
        // The last page's time is in before the day's time is worked out for the end page (#1694).
        timed(pages.close(at))
        saveTimed()
        val story = state.reading.story
        val lookedUp = lookedUpWords.toSet()
        val started = repo.finishChapter(story, at, lookedUp, state.forgotten)
        // The words read and started change what's due.
        refreshBadge()
        val after = repo.masteries(state.reading.words.keys)
        fun crossed(line: Int) = after.filter { (id, m) -> (masteryAtOpen[id] ?: 0) < line && m >= line }.keys
        val words = state.reading.words
        val impact = ReadImpact(
            seen = started.mapNotNull { words[it] },
            known = crossed(MasteryRules.HIDE_AT).mapNotNull { words[it] },
            mastered = crossed(MasteryRules.OFF_AT).mapNotNull { words[it] },
            // Worked out from what's saved, so leaving the chapter and coming back keeps it.
            topic = state.reading.teaches?.takeIf { story.readAt == null && repo.seenGrammar().containsAll(it.points) },
            lookedUp = state.reading.paragraphs.flatten().filter { it.counts }.mapNotNull { it.wordId }.distinct()
                .filter { it in lookedUp && it !in started }.mapNotNull { words[it] },
        )
        val pace = repo.pace(at)
        val minutes = repo.reviewMinutes(pace, at)
        // One path for all three, worked out after finishing, so the gate's count has this chapter's words.
        var foundation: FoundationDone? = null
        // The chapter read again now it's finished, and Next from it, worked out while the stamp lands and set with
        // the summary in one update, so the end page's first frame has the Next it keeps (#1505).
        var reread: Pair<StoryReading, ChapterEntry?>? = null
        var faces: CastNames? = null
        val (steps, metBefore, firstWords) = repo.onePath {
            // The library stories this chapter opened are noted as opened now, for the library's "New" (#904).
            repo.libraryOpened(repo.storyPath(), at)
            // The chapter that finishes the N5 stories opens vertical text (#2194), before it's read again below.
            repo.noteVerticalOpen(repo.storyPath())
            reread = repo.readStory(story.id, before = state.then?.storyId)?.let { it to repo.chapterEntry(it.story) }
            val next = (reread?.second ?: state.chapter)?.let(::nextStep)
            // With no next chapter, something with nothing new to read.
            val rest = if (next != null) null else repo.quickRead(nothingNew(repo.storyPath()).filter { it.story.id != story.id }, repo.pace(at))?.let {
                NextStep(it.story.id, "Next: ${storyChapter(it)} · Easy read")
            }
            // The line says of Next's story what Home's line says of its card (#1428).
            val path = repo.storyPath()
            val offered = next?.storyId?.let { id -> path.firstNotNullOfOrNull { s -> s.chapters.firstOrNull { it.story.id == id } } }?.series?.id
            val held = state.chapter?.let { c -> path.firstOrNull { it.series.id == c.series.id } }?.let { nextHeld(it, path, offered) }
            // A cameo in a library story is met again there so it stands alone; someone who knows them isn't told so.
            val metBefore = metBefore(repo.storyPath(), story.pathId)
            // Read after finishing, as the story page reads them.
            faces = (reread?.second ?: state.chapter)?.chapter?.meets?.takeIf { it.isNotEmpty() }?.let(repo::castNames)
            val finished = state.chapter?.let { c -> Finished.of(repo.storyPath(), c.chapter.story.id, firstRead = !c.read) }
            // Warm-ups teach no words, so the first chapter with words is the first card-making read (#1328).
            val firstWords = state.chapter?.read == false && repo.storyPath().flatMap { it.chapters }.none { it.read && it.story.id != story.id && !repo.isWarmUp(it.story) }
            val totals = finished?.let { state.chapter?.series?.let(repo::totals) }
            // The foundation's end is said here and once on Home after (#1486).
            foundation = if (finished == Finished.FOUNDATION) repo.foundationDone(path).also { repo.markFoundationDone() } else null
            Triple(Triple(next, rest, Triple(held, finished, totals)), metBefore, firstWords)
        }
        val (next, rest, heldFinished) = steps
        val (held, finished, totals) = heldFinished
        viewModelScope.launch {
            delay(summaryAt - now())
            launchIo {
                // Unless you've left it by now.
                fun left(s: Screen) = s !is Screen.StoryReader || s.reading.story.id != story.id || s.impact != null
                _screen.update { s ->
                    if (left(s)) return@update s
                    val summed = (s as Screen.StoryReader).copy(impact = impact.copy(firstWords = firstWords && impact.seen.isNotEmpty() && impact.known.isEmpty() && impact.mastered.isEmpty(), knowNote = firstWords && impact.seen.isNotEmpty()), pace = pace, reviewMinutes = minutes, rest = rest, held = held, finished = finished, totals = totals, foundation = foundation, metBefore = metBefore, faces = faces)
                    reread?.let { (reading, chapter) -> summed.copy(reading = reading, chapter = chapter, next = next) } ?: summed
                }
                prefetchClips((_screen.value as? Screen.StoryReader)?.next)
            }
        }
    }

    /** "Read it again" on a story's end page: it opens again on its first page. */
    fun readAgain() = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        showStory(state.reading.story.id)
    }

    /** "I know this" on a word the finished story started, or its Undo: it stops counting against today's new words. */
    fun toggleKnewNew(wordId: Long) = launchIo {
        val state = _screen.value as? Screen.StoryReader ?: return@launchIo
        if (state.impact == null) return@launchIo
        val at = now()
        val knew = wordId in state.knewNew
        if (knew) repo.unknowStartedWord(wordId, at) else repo.knowStartedWord(wordId, at)
        val pace = repo.pace(at)
        val minutes = repo.reviewMinutes(pace, at)
        _screen.update {
            if (it !is Screen.StoryReader) it
            else it.copy(knewNew = if (knew) it.knewNew - wordId else it.knewNew + wordId, pace = pace, reviewMinutes = minutes)
        }
    }

    /** "I forgot this" on a word in the open story, or its Undo. */
    fun toggleForgot(wordId: Long) {
        _screen.update {
            if (it !is Screen.StoryReader) it
            else it.copy(forgotten = if (wordId in it.forgotten) it.forgotten - wordId else it.forgotten + wordId)
        }
    }

    /** A word tapped in the open story: you looked it up, so reading it doesn't count as recalling it. */
    fun lookedUp(wordId: Long) {
        lookedUpWords += wordId
    }

    /** A word in a story tapped by you, not opened on its own: warm-up 1 stops opening one for you (#843). */
    fun wordTapped() = launchIo { repo.wordTapped() }

    /** The text's first word to tap, by paragraph and index. */
    private fun firstWord(reading: StoryReading): Pair<Int, Int>? = reading.paragraphs.withIndex().firstNotNullOfOrNull { (p, words) ->
        words.indexOfFirst { it.tappable() }.takeIf { it >= 0 }?.let { p to it }
    }

    // ------------------------------------------------------------ reading aloud

    /** The open story read aloud from line [from] of its narration, or only that line when [single] (on [through] a later one). */
    fun play(from: Int, single: Boolean = false, through: Int? = null) {
        val state = _screen.value as? Screen.StoryReader ?: return
        val reading = state.reading
        voice.play(reading.story.id, from, _speech.value.rate, single, through, spokenLines(reading.narration, reading.speakers, reading.clips))
    }

    /** Only the open story's sentence at lines [lines] of its narration, as the sentence card's play button does. */
    fun playLine(lines: IntRange) = play(lines.first, single = true, through = lines.last)

    /** A sentence on a word's page, from its recording, or the phone's voice for its speaker. */
    fun playStoryUse(use: StoryUse) {
        if (use.parts.isEmpty()) return
        val lines = use.parts.map { it.line }
        voice.play(null, 0, _speech.value.rate, single = true, through = lines.lastIndex, lines = spokenLines(lines, lines.map { it.speaker }, use.parts.map { it.clip }))
    }

    /**
     * [lines] to read aloud: from their recordings, or where a line has none,
     * the phone's voices, each of the cast in their own and the rest in the phone's first.
     */
    private fun spokenLines(lines: List<NarrationLine>, speakers: List<String?>, clips: List<Recording?>): (List<PhoneVoice>) -> List<SpokenLine> {
        val cast = repo.castVoices()
        return { voices ->
            val narrator = Voices.narrator(voices, null)
            val named = cast.map { it.first }.toSet()
            // A quote attributed in narration has a speaker no paragraph is labelled with.
            val others = (speakers + lines.map { it.speaker }).filterNotNull().distinct().filter { it !in named }.map { it to Voices.forLabel(it) }
            val voiceOf = Voices.assign(voices, narrator.name, cast + others)
            lines.mapIndexed { i, line -> SpokenLine(line.text, line.speaker?.let(voiceOf::get) ?: narrator, clips.getOrNull(i)) }
        }
    }

    /** A grammar page's line [n] from your stories, on its own: its recording, or its speaker's phone voice. */
    fun playStoryLine(n: Int) {
        val state = _screen.value as? Screen.StoryReader ?: return
        val line = state.reading.fromStories.getOrNull(n) ?: return
        val lines = line.parts.map { it.line }
        // Not the page's own narration, so the reader marks no line of it as playing.
        voice.play(STORY_LINE_KEY, 0, _speech.value.rate, lines = spokenLines(lines, lines.map { it.speaker }, line.parts.map { it.clip }))
    }

    fun pausePlayback() = voice.pause()

    /** Leaving the reader stops it reading. */
    fun stopPlayback() {
        voiceEngine?.stop()
    }

    /** A new page, while not reading: the next play starts from it, not where reading last stopped. */
    fun forgetPlaybackPlace() {
        voiceEngine?.forgetPlace()
    }

    fun setSpeechRate(rate: Float) {
        setSpeech(_speech.value.copy(rate = rate))
        // Carries on at the new speed from the line it's on.
        val state = voice.state.value
        if (state.playing) state.line?.let(::play)
    }

    private fun setSpeech(settings: SpeechSettings) {
        _speech.value = settings
        launchIo { repo.setSpeechSettings(settings) }
    }

    private companion object {
        const val READER = "reader"
        const val READER_AT = "reader_at"
        const val READER_THEN = "reader_then"

        /** What's read when a grammar page plays a line from your stories: no story's id. */
        const val STORY_LINE_KEY = -1L
    }
}

/**
 * Whether the end page's nothing-new link to the story [nothingNew] is still worth showing: not when Next
 * ([next]) or the story the chapter opened ([branch]) is that story already (#1293). Series ids.
 */
internal fun offersOnce(next: String, branch: String?, nothingNew: String): Boolean = nothingNew != next && nothingNew != branch
