package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.DayStop
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.Headword
import ca.danielpower.jstudy.core.KEEP_REVIEWING
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.NextHeld
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.ReviewsAs
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.StopButton
import ca.danielpower.jstudy.core.StopLead
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.core.aboutMinutes
import ca.danielpower.jstudy.core.englishBeside
import ca.danielpower.jstudy.core.newWordCount
import ca.danielpower.jstudy.core.warmUpKana
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.finished
import ca.danielpower.jstudy.data.library
import ca.danielpower.jstudy.data.libraryStory

// ------------------------------------------------------------------ end page

/** Once the story's finished: what you learned from it, and what to read next. */
@Composable
internal fun StoryEnd(state: Screen.StoryReader, vm: AppViewModel) {
    // The main button stays on screen (#1425): while it's below the bottom of the scrolling page, a copy of it is
    // pinned under the page, which then ends above it, so it covers nothing. A page that fits shows it once, in place.
    var footBottom by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var mainBottom by remember { mutableFloatStateOf(0f) }
    var pinned by remember { mutableStateOf(false) }
    fun recheck() {
        pinned = mainBottom > footBottom
    }
    // Where the page's own reason line is, against the page's view: the pinned button repeats the reason only while this is out of it (#1834).
    var pageTop by remember { mutableFloatStateOf(0f) }
    var reasonTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var reasonBottom by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    val reasonProbe = Modifier.onGloballyPositioned { reasonTop = it.positionInWindow().y; reasonBottom = reasonTop + it.size.height }
    val reasonInView = reasonTop >= pageTop && reasonBottom <= footBottom
    val nextStep = state.next
    val pace = state.pace
    // Next is the next chapter in order, whatever the limit (#282): once read, its label counts the new words
    // when they'd go past it, so it opens without asking. With no next chapter, something with nothing new.
    // Where the reviews go ([DayStop.reviews]) is the day's stop's to say, below.
    val go = nextStep ?: state.rest
    // The line over Next, the day's soft stop and what leads all come from one Pace state ([Pace.today]), the one Home's
    // card reads too: once Next would pass the limit "Good for today" leads and Next is one tap under it (#1487, #1529),
    // today's warm-ups done stop it the same way (#1147), and reviews due are offered under it (#1528).
    val day = endDay(state)
    // Reviews leading at the words' stop say the day goes on with them, not that it's done (#1852).
    val limitLine = day?.endPageLine
    val review = pace?.takeIf { day?.reviews != ReviewsAs.NONE }
    val reviewFirst = day?.reviews == ReviewsAs.MAIN
    val open = go?.let { g -> { vm.openStory(g.storyId, anyway = pace != null) } }
    val hasMain = reviewFirst || go != null
    // What the page says over its buttons about why the day stops: the limit's line, the warm-ups' (#1147).
    // Pinned beside the button only its first sentence, the reason itself, so the page keeps room at large text.
    val stopReasons = listOfNotNull(limitLine, go?.warmUpsDone?.let { warmUpStopLine(it.newKana, it.offer.kind) }).take(1).map(::firstSentence)
    // At the stop the easy read, if there is one, takes the button under Good for today and says why it's fine (#1634),
    // else Next does; Home's Good for today leads with the line that opens the same, from the same rule (#1967).
    // Past the day's time Home's short easy read, the one the quiet link names, leads Next instead.
    val stopButton = day?.stopButton(easyReadOpen = nextStep?.easyRead != null, shortReadOpen = nextStep?.shortRead != null)
    val easy = nextStep?.easyRead?.takeIf { stopButton == StopButton.EASY_READ }
    val shortRead = nextStep?.shortRead?.takeIf { stopButton == StopButton.SHORT_READ }
    // The page's one main button: reviews when they lead, else Home once the day's warm-ups or new words are done, else Next.
    @Composable fun Primary() {
        when (day?.lead) {
            StopLead.REVIEWS -> EndReview(review!!, vm, main = true, minutes = state.reviewMinutes)
            StopLead.GOOD_FOR_TODAY -> PrimaryButton(onClick = vm::goHome, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(GOOD_FOR_TODAY) }
            else -> if (go != null && open != null) PrimaryButton(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                ButtonLine(go.label)
            }
        }
    }
    // The page fades at its foot while there's more below it: the links under the main button are down there (#1833).
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { footBottom = it.boundsInWindow().bottom; pageTop = it.boundsInWindow().top; recheck() }
                // The fade stops under the main button where that's in view, so it's never washed out (as a lesson's is, #1832).
                .testTag(END_PAGE).scrollWithFade(scroll, fade = 40.dp, keepClear = { if (pinned) null else mainBottom - pageTop }).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val chapter = state.chapter
            // Read as it takes the stamp's place, or the stamping says nothing (#1151).
            val foundation = state.foundation
            // The foundation's end leads the page in place of the story's: below the word list it went unseen (#1530).
            if (foundation != null) FoundationDoneHeading(foundation, Modifier.takesFocus(after = END_SETTLE_MS))
            else Column(Modifier.takesFocus(after = END_SETTLE_MS).semantics { heading() }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // A warm-up is named as Home names it, so it isn't taken for the stories' own Chapter 1.
                // The story's last chapter says the story is finished, not just the chapter (#951).
                // A finished story heads the page by its name; the reader's top bar already gives the chapter's title (UX's days 29-42 pass, W6).
                if (chapter != null && state.finished != null) {
                    Text(endLabel(chapter.series.title), style = MaterialTheme.typography.headlineSmall)
                } else {
                    if (chapter != null && !chapter.series.single) SectionLabel("${if (chapter.warmUp) "Warm-up" else "Chapter"} ${chapter.chapter.number} done")
                    Text(if (chapter != null && !chapter.series.single) chapter.chapter.story.title else "The end", style = MaterialTheme.typography.headlineSmall)
                }
                if (state.finished != null) state.totals?.line()?.let { line ->
                    HeldLine(line) { shown, _ -> Text(shown, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            state.impact?.topic?.let { topic ->
                SectionLabel("Grammar", Modifier.padding(top = 8.dp))
                EndGrammar(topic.title, topic.titleEn, state.reading.unreadKana)
            }
            if (state.reading.warmUp && chapter != null) {
                // A warm-up's words aren't learned there, so it says what it did teach: its row of kana.
                SectionLabel("Your kana", Modifier.padding(top = 8.dp))
                // Finishing them all shows every kana, a row each as the chart lays them out, so it matches "Your first 25 kana" above.
                val rows = if (state.finished != null) chapter.series.chapters.mapNotNull { KanaCourse.warmUpSet(it.number)?.kana } else listOf(warmUpKana(chapter))
                for (row in rows) Text(WordSpeech.marked(row.joinToString("  ")), fontFamily = Gothic, fontSize = 26.sp, color = MaterialTheme.colorScheme.tertiary)
                Text(
                    warmUpKanaNote((state.next ?: state.rest)?.warmUpsDone?.offer?.kind),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                state.impact?.let { WordImpact(it, state.reading.knownWords, state.reading.allWordsKnown, state.reading.spellings, state.reading.senses, state.knewNew, state.pace, state.reading.unclearKana, vm::openWord, vm::toggleKnewNew) }
            }
            // Only people new to you: someone met again in a library story, whom you know already, isn't (#684),
            // nor is someone the story's premise introduced before its first line (#1286).
            val meets = chapter?.chapter?.meets.orEmpty().withIndex().filter { (_, it) -> it.name !in state.metBefore && !it.premise }
            if (meets.isNotEmpty()) {
                SectionLabel(if (meets.size == 1) "New face" else "New faces", Modifier.padding(top = 8.dp))
                for ((i, person) in meets) {
                    // Read as the story page's "People so far" reads it, which has a reading even for someone who never speaks.
                    val faces = state.faces
                    if (faces != null) NewFace(faces.names[i], faces.reading, person.about)
                    else NewFace(state.reading.label(person.name), state.reading, person.about)
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // The New list shows the meter when there is one.
            pace?.takeIf { it.atLimit && state.impact?.seen.isNullOrEmpty() }?.let { TodayCount(it) }
            // The main button in place, watched so a copy is pinned at the foot while this one is below it.
            @Composable fun Main() = Box(
                Modifier.testTag(END_MAIN).onGloballyPositioned {
                    mainBottom = it.positionInWindow().y + it.size.height
                    recheck()
                },
            ) { Primary() }
            // The path's last story read: what's left is the library, which Next now goes to (#951).
            if (state.finished == Finished.PATH) Text(PATH_DONE, style = MaterialTheme.typography.bodyLarge)
            // What Next goes on to after the foundation (#1486); the mark itself heads the page.
            foundation?.let { Text(it.nextLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            // The story's next chapter is locked, so Next goes elsewhere: say why, with the way to its lock sheet (#633, #1425).
            state.held?.let { held -> NextHeldLine(held) { vm.showWaiting(held.chapter) } }
            // Past today's limit Next is still the path's next, so say why its label counts new words (#994).
            limitLine?.let { Text(it, reasonProbe, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            // The warm-ups' stop gives its reason over the buttons, as the limit's does (#1147).
            go?.warmUpsDone?.let { done ->
                warmUpStopLine(done.newKana, done.offer.kind)?.let { Text(it, if (limitLine == null) reasonProbe else Modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            // The story goes on in the next one (#1356): a quiet line over Next, only when Next is that story.
            @Composable fun Continues() {
                if (go === nextStep && go?.warmUpsDone == null) go?.continues?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            // The main button is drawn here only, whatever leads (#1678): what follows is the other ways on. Reviews
            // that lead go over the line about Next, which is then under them.
            if (!reviewFirst) Continues()
            if (hasMain) Main()
            // Reviews lead after a chapter that started words: say why now, not later (#1863).
            val fresh = endFreshLine(state)
            if (fresh != null) {
                Text(fresh, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            if (reviewFirst) Continues()
            if (go != null && open != null) {
                val done = go.warmUpsDone
                if (done != null) {
                    // Past the last warm-up Next is the stories, still a button under what leads, never a lock (#1597).
                    if (!done.next.warmUp) {
                        SecondaryButton(onClick = open, modifier = Modifier.fillMaxWidth()) { ButtonLine(go.label) }
                    // Past twice the day's allowance the next warm-up isn't offered (#1198); the Read tab still has it.
                    } else if (done.offer.made) {
                        TextButton(onClick = open, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(ONE_MORE_WARM_UP, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else if (reviewFirst) {
                    SecondaryButton(onClick = open, modifier = Modifier.fillMaxWidth()) { ButtonLine(go.label) }
                } else if (stopButton != null) {
                    // Today's new words are in (#1487): Home leads, and Next is still there, never locked.
                    if (shortRead != null) {
                        // Past the day's time the short read takes the button and Next is the quiet link under it (#1967).
                        SecondaryButton(onClick = { vm.openStory(shortRead.storyId) }, modifier = Modifier.fillMaxWidth().testTag(END_STOP_BUTTON)) {
                            ButtonLine(shortRead.label)
                        }
                        EndLink(go.label, Modifier.align(Alignment.CenterHorizontally), open)
                    } else if (easy == null) {
                        SecondaryButton(onClick = open, modifier = Modifier.fillMaxWidth().testTag(END_STOP_BUTTON)) { ButtonLine(go.label) }
                    } else {
                        // The why goes under its button, close, as the Review tab's "Optional. …" lines do: over it, the
                        // fold could cut between them and the page seemed to end on a line with no button (#1947).
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SecondaryButton(onClick = { vm.openStory(easy.storyId) }, modifier = Modifier.fillMaxWidth().testTag(END_STOP_BUTTON)) {
                                ButtonLine(easy.label)
                            }
                            Text(EASY_READ_WHY, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                        // The next chapter is never locked: where it isn't the easy read, it's a quiet link under it.
                        if (easy.storyId != go.storyId) EndLink(go.label, Modifier.align(Alignment.CenterHorizontally), open)
                    }
                }
            }
            // At the stop reviews are a quiet link: a second outlined button beside Next made the end a menu (#1531).
            // Past the day's time they're Keep reviewing, which a sitting started then would offer at once (#1412).
            if (review != null && !reviewFirst) {
                if (day?.keepReviewing == true) EndLink(keepLabel(review), Modifier.align(Alignment.CenterHorizontally), vm::keepReviewing)
                else if (day?.reviews == ReviewsAs.LINK) EndLink(reviewLabel(review), Modifier.align(Alignment.CenterHorizontally), vm::startReview)
                else EndReview(review, vm, main = false)
            }
            // With today's share done, the reviews past today's limit, a quiet link as reviews at the stop are (#1896).
            endPastLimit(pace, review != null)?.let {
                EndLink(it, Modifier.align(Alignment.CenterHorizontally), vm::reviewPastLimit)
                ReadCreditNote(pace?.readCreditLine, vm::readCreditNoteSeen)
            }
            // Home's pick past the limit, something with nothing new, and any new story this one opened. With the
            // easy read on its button, that's the one offer of it.
            val opened = nextStep?.branch?.takeIf { it.storyId != easy?.storyId && it.storyId != shortRead?.storyId }
            for ((link, isOpened) in listOfNotNull(nextStep?.nothingNew.takeIf { easy == null && shortRead == null }?.to(false), opened?.to(true))) {
                val library = link.libraryStory
                if (library != null) {
                    LibraryOpenedLink(link.label, Modifier.align(Alignment.CenterHorizontally)) { vm.openLibraryStory(library) }
                    // The page that both stops the day and finishes the foundation keeps to the one line: it has
                    // said the Library is there already. The intro waits for the next time (#1531).
                    if (link.libraryIntro && !(day?.lead == StopLead.GOOD_FOR_TODAY && foundation != null)) {
                        Text(LIBRARY_INTRO_LINE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        LaunchedEffect(Unit) { vm.libraryIntroShown() }
                    }
                    continue
                }
                // A main-line story this one opened is a choice beside Next, not the next step, so it's quieter than
                // Next's link: in the same ink, "New story open: The Band" under "Next story: Kenta's First Job" left a
                // newcomer guessing which to read, as the Read tab's "Also open" now says (#2055).
                EndLink(link.label, Modifier.align(Alignment.CenterHorizontally), onClick = { vm.openStory(link.storyId) }, quiet = isOpened)
            }
            TextButton(onClick = vm::readAgain, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                // Quiet, as the links over it are: in ink it outweighed "One more warm-up" and the easy read.
                Text("Read it again", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (pinned && hasMain) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Out of TalkBack's way: it reads the page in order and reaches the button in place.
                Column(
                    Modifier.clearAndSetSemantics { testTag = END_PINNED }.focusProperties { canFocus = false }.padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // "Good for today" with the reason it gives scrolled out of sight reads as an order, so the reason goes with it,
                    // unless the page's own is in view (#1834).
                    // Not on the page that finishes the foundation: its mark must stay on the first screen (#1530), and the room is its.
                    if (day?.lead == StopLead.GOOD_FOR_TODAY && state.foundation == null && !reasonInView) for (reason in stopReasons) {
                        Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Primary()
                }
            }
        }
    }
}

/**
 * The head of the end page that finishes the foundation (#1486), said that once: a 済 seal, "N5 stories done" in
 * the pine of things finished, and what you read to get there. The seal sits beside the title, at large text a
 * little smaller: above it, it pushed the line under the title past the fold when Review leads in two lines (#1747).
 * It's a mark, so it doesn't grow with the text.
 */
@Composable
internal fun FoundationDoneHeading(done: FoundationDone, modifier: Modifier = Modifier) {
    val large = largeText()
    val size = if (large) 48.dp else 64.dp
    val kanji = with(LocalDensity.current) { (size * 0.6f).toSp() }
    // A line no taller than the seal, so the kanji sits in its middle.
    @Composable fun Seal() = DoneSeal(size, kanji, Modifier.rotate(-6f), line = 1.2.em)
    @Composable fun Title(modifier: Modifier = Modifier) = Text(
        done.title,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.washi.pine,
    )
    Column(modifier.testTag(END_FOUNDATION), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (large) 12.dp else 16.dp)) {
            Seal()
            Title(Modifier.weight(1f))
        }
        Text(done.line, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The topic the chapter brought in, its English under its title: beside a long one ("～てくれる / ～てあげる /
 * ～てもらう") it was left a letter's width and ran down the page, pushing Next off it (#1471). The title wraps
 * between its forms where it's wider than the screen.
 */
@Composable
internal fun EndGrammar(title: String, titleEn: String, unreadKana: Set<String>) {
    Column(Modifier.readAsTitle(title, titleEn)) {
        RomajiText(
            AnnotatedString(title),
            unreadKana,
            TextStyle(fontSize = 20.sp, lineHeight = 1.4.em, fontFamily = Gothic, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary),
        )
        Text(englishBeside(titleEn), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Someone the chapter introduced: their name, with the furigana or romaji a speaker's label would have for you
 * ([SpeakerLabel], #1636), and who they are, side by side. At large text who they are goes under the name at full
 * width: beside it, it was left a column a word or two wide that ran down the page (#1550).
 */
@Composable
internal fun NewFace(name: List<ReadingWord>, reading: StoryReading, about: String) {
    @Composable fun Name() = SpeakerLabel(
        name,
        reading,
        TextStyle(fontSize = 18.sp, fontFamily = Gothic, fontWeight = FontWeight.Bold),
        rubySize = 11.sp,
        family = Gothic,
        color = MaterialTheme.colorScheme.onSurface,
        // The page's margin can't hold a reading's overhang at large text.
        hangs = false,
    )
    @Composable fun About() = Text(about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (largeText()) {
        Column {
            Name()
            About()
        }
    } else {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Name()
            About()
        }
    }
}

/** [text] up to its first full stop: "15 new kana is enough for one day. They'll stick better…" is "15 new kana is enough for one day." */
internal fun firstSentence(text: String): String {
    val end = text.indexOf(". ")
    return if (end < 0) text else text.substring(0, end + 1)
}

/** The pinned copy of the end page's main button, for tests: TalkBack doesn't see it. */
internal const val END_PINNED = "end-pinned"

/** The end page's main button in place, and the page that scrolls it, for tests: IntroPathBundledTest measures where they fall (#1495). */
internal const val END_MAIN = "end-main"

/** The outlined button under Good for today ([DayStop.stopButton]): the easy read or Next, for tests (#1967). */
internal const val END_STOP_BUTTON = "end-stop-button"
internal const val END_PAGE = "end-page"

/** The day's new-word meter in the end page's New list, for a test of the space around it (#1765). */
internal const val END_METER = "end-meter"

/** The foundation-done mark heading its end page, for tests: it must be on the first screen (#1530). */
internal const val END_FOUNDATION = "end-foundation"

/** Over the easy read's button at the day's stop (#1634). */
internal const val EASY_READ_WHY = "Reading what you know helps it stick."

/** Under the end page's Review when it leads after a chapter that started words (#1863). */
internal const val REVIEW_FRESH = "The words you just read, while they're fresh."

/** The end page's day ([Pace.today]): its stop, what leads and how reviews are offered. */
internal fun endDay(state: Screen.StoryReader): DayStop? {
    val go = state.next ?: state.rest
    return state.pace?.today(state.next?.newWords ?: 0, hasNext = go != null, warmUps = go?.warmUpsDone != null)
}

/** The line under the end page's Review when reviews lead ([reviewFreshLine]), counting only the words that became cards. */
internal fun endFreshLine(state: Screen.StoryReader): String? =
    if (endDay(state)?.reviews == ReviewsAs.MAIN) state.pace?.let { reviewFreshLine(startedNew(state.impact, state.knewNew), it) } else null

/** The words [impact] started that are cards: those tapped "I know this" ([knewNew]) aren't, so no sitting has them. */
internal fun startedNew(impact: ReadImpact?, knewNew: Set<Long>): Int = impact?.seen?.count { it.id !in knewNew } ?: 0

/** The same, when the sitting takes other cards too: older reviews, or words from an earlier chapter still in their steps. */
internal const val REVIEW_INCLUDING = "Including the words you just read."

/**
 * The line under Review after a chapter that started [seen] words: [REVIEW_FRESH] only when the sitting's cards
 * ([Pace.sittingCards]) are no more than those words, so every card in it is one just read; else [REVIEW_INCLUDING].
 */
internal fun reviewFreshLine(seen: Int, pace: Pace): String? = when {
    seen == 0 -> null
    pace.sittingCards <= seen -> REVIEW_FRESH
    else -> REVIEW_INCLUDING
}

/**
 * The finish page's count of the day's new words, one label: under "New vocabulary" it read as a second count beside
 * the chapter's "Your words · New 3" (UX's days 43-56 pass, W3).
 */
@Composable
private fun TodayCount(pace: Pace) = SectionLabel(todayCountLine(pace))

internal fun todayCountLine(pace: Pace) = "Today: ${if (pace.newToday == 0) "no new words" else newWordCount(pace.newToday)}"

/**
 * The easy read's button at the day's stop (#1634): "Read the short story “Rush Hour” · no new words" for a story of one
 * chapter, so a newcomer knows what Rush Hour is (#1863) and its title isn't read as an instruction; a chapter of a
 * longer one is "Read Spring Again 3 · no new words".
 */
internal fun easyReadButton(e: ChapterEntry) = "Read ${if (isOneStory(e)) "the short story ${quoted(storyChapter(e))}" else storyChapter(e)}$NO_NEW_WORDS"

private const val NO_NEW_WORDS = " · no new words"

/** "Review · 6 due", or "Review · 9 cards" with the words just read coming due too, as Home's card counts them (#1681). */
private fun reviewLabel(review: Pace?) = "Review · ${review?.reviewsLabel}"

/** The reviews button that leads: sized in minutes as Home's card is, "Review · 8 cards · About 3 minutes" (#1852). */
internal fun leadReviewLabel(review: Pace?, minutes: Int?) =
    reviewLabel(review) + (minutes?.let { " · ${aboutMinutes(it)}" } ?: "")

/** The end page's reviews past the day's time ([DayStop.keepReviewing], #1412). */
private fun keepLabel(review: Pace) = review.keepReviewingLabel ?: KEEP_REVIEWING

/** A button's label on the end page, never cut: it takes the lines it needs ([endButtonLines] at large text). */
@Composable
internal fun ButtonLine(label: String, onTextLayout: (TextLayoutResult) -> Unit = {}) {
    HeldLine(label, hold = ::endButtonLines) { shown, _ ->
        // Balanced, so a wrap doesn't leave one word of a title on a line of its own.
        Text(shown, textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading), onTextLayout = onTextLayout)
    }
}

/**
 * [label] as a button sets it at large text. An easy read's "no new words" takes its own line, so none starts
 * with "·", and a short story's title starts one, so it's whole wherever it fits a line.
 */
internal fun endButtonLines(label: String): String {
    if (!label.endsWith(NO_NEW_WORDS)) return heldLine(label)
    return label.removeSuffix(NO_NEW_WORDS).replace(" “", "\n“") + "\n" + NO_NEW_WORDS.removePrefix(" · ")
}

/** A quiet way on under the end page's buttons: text alone, underlined in ink, or with [quiet] in the quieter ink. */
@Composable
private fun EndLink(label: String, modifier: Modifier = Modifier, onClick: () -> Unit, quiet: Boolean = false) {
    TextButton(onClick = onClick, modifier = modifier) {
        HeldLine(label) { shown, _ ->
            Text(shown, style = MaterialTheme.typography.labelLarge, color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, textDecoration = TextDecoration.Underline, textAlign = TextAlign.Center)
        }
    }
}

/** The end page's reviews button, the main one when a backlog leads. */
@Composable
private fun EndReview(review: Pace?, vm: AppViewModel, main: Boolean, minutes: Int? = null) {
    val label = if (main) leadReviewLabel(review, minutes) else reviewLabel(review)
    if (main) PrimaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { ButtonLine(label) }
    else SecondaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth()) { ButtonLine(label) }
}

/**
 * The end page's line when its story's next chapter is locked (#1425): what it waits on ([NextHeld.line]), its story
 * named in ink as Home's line names it, and a link to the chapter's lock sheet, "Which word ›" when it waits on
 * words, as Home's says (#946), else "Why ›". The whole line is one button.
 */
@Composable
internal fun NextHeldLine(held: NextHeld, onClick: () -> Unit) {
    val title = held.chapter.series.title
    val line = sentence(held.line)
    val link = when (held.words) {
        null -> "Why"
        1 -> "Which word"
        else -> "Which words"
    }
    Text(
        buildAnnotatedString {
            if (line.startsWith(title)) {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)) { append(title) }
                append(heldDots(line.removePrefix(title)))
            } else append(heldDots(line))
            append(" ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)) { append(link.replace(' ', '\u00a0') + "\u00a0›") }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .clickable(onClickLabel = if (held.words != null) "Show which words" else "Show why", role = Role.Button, onClick = onClick)
            // Read as a sentence, without the arrow.
            .semantics { contentDescription = line }
            .padding(vertical = 4.dp),
    )
}

/**
 * Next's label when Home's pick is a library story: named as the Read tab heads it, "Next on your path", so the two
 * don't call one story two things (#1425), and "Next to read" once the path's read, as the Read tab says then (#958).
 */
internal fun libraryNextLabel(title: String, pathDone: Boolean) = "${if (pathDone) "Next to read" else "Next on your path"}: $title"

/**
 * The end page's "Now open in your Library: Sora's First Term" (#904), the story's name in link ink: a library
 * story isn't Next, so this points to its page. The whole line is one button, so TalkBack reads it as one and
 * a double tap opens it.
 */
@Composable
internal fun LibraryOpenedLink(title: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val text = buildAnnotatedString {
        append("Now open in your Library: ")
        withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
            append(title)
        }
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(WashiShape)
            .clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Said once, under the first "Now open in your Library" link (#1358). */
internal const val LIBRARY_INTRO_LINE = "The Library holds more stories, opening as you learn. They're optional: your main story carries on either way."

/** The end page's main button once the day's warm-ups are done, as Home's card says (#1147), or its new words (#1487). */
internal const val GOOD_FOR_TODAY = "Good for today"

/**
 * Why the day's warm-ups are a good place to stop (#1175), with the [newKana] today really brought; nothing if none.
 * Past the day's allowance, not just at it, one more warm-up adds checks, and past twice it isn't offered: more come
 * tomorrow ([offer], [KanaState.stopOffer][ca.danielpower.jstudy.core.KanaState.stopOffer], #1198, #1228).
 */
internal fun warmUpStopLine(newKana: Int, offer: KanaOffer.Kind = KanaOffer.Kind.OPEN): String? {
    // After a break nothing new comes until the kana met already are back, however few today brought (#1247).
    KanaOffer(0, offer).takeIf { it.waits }?.let { return it.line }
    if (newKana <= 0) return null
    val stop = "$newKana new kana is enough for one day. They'll stick better after a night's sleep."
    return when (offer) {
        // The day's stop never says REACHED (KanaState.stopOffer).
        KanaOffer.Kind.OPEN, KanaOffer.Kind.REACHED -> stop
        KanaOffer.Kind.CAUTION -> "$stop Each new kana adds checks over the next few days."
        KanaOffer.Kind.STOPPED -> "$stop More come tomorrow."
        KanaOffer.Kind.AWAY, KanaOffer.Kind.BACK, KanaOffer.Kind.LATER -> null
    }
}

/**
 * What a warm-up's end page says under its kana. Not that practice checks them again when the stop line below
 * already says each new kana adds checks over the next few days ([offer], #1228).
 */
internal fun warmUpKanaNote(offer: KanaOffer.Kind? = null): String {
    val words = "The words come back in the stories, to learn there."
    return if (offer == KanaOffer.Kind.CAUTION) words else "Kana practice checks them again over the next few days, until they're clear: you read them at a glance. $words"
}

/** The quieter way on past it: the next warm-up, now. */
internal const val ONE_MORE_WARM_UP = "One more warm-up"

/** How long TalkBack takes to give up on the stamp it was on, once the end page has taken its place. */
internal const val END_SETTLE_MS = 500L

/** The end page's heading when a chapter finished its story: "Finished: Saving the House" (#951, UX's days 29-42 pass, W6). */
internal fun endLabel(story: String) = "Finished: $story"

/** The end page's line once every story on the path is read (#951). */
internal const val PATH_DONE = "That's every story on the path. From here, read what you like from the Library."

/** The first chapter's line under its new words: they're now cards, so the first reviews don't come as a surprise (#1328). */
internal fun cardsLine(count: Int) =
    if (count == 1) "This word comes back as a card in Review."
    else "These $count words come back as cards in Review."

/**
 * The end page's line when reading changed none of your words: every word was one you've met, so say how many.
 * "Already know" only when they're known (mastery 40+); words met a day ago aren't, and the pane says "met" too (#1399).
 */
internal fun knownWordsLine(count: Int, allKnown: Boolean = true) =
    (if (allKnown) "You read this one with words you already know" else "Every word in this one is one you've met") +
        (if (count > 1) ", all $count of them." else ".")

/**
 * What reading a path story did for your words: each word newly seen, or
 * moved up to known or mastered. A new word you say you already know is
 * listed as known too, and stops counting against today's new words.
 * Last, quieter, the words you looked up, which reading didn't count.
 */
@Composable
private fun WordImpact(impact: ReadImpact, knownWords: Int, allKnown: Boolean, spellings: Map<Long, String>, senses: Map<Long, StorySenses.Use>, knewNew: Set<Long>, pace: Pace?, unclearKana: Set<String>, onWord: (Long) -> Unit, onKnewNew: (Long) -> Unit) {
    // The day's meter is its own block above the list: between "New 3" and its words, under a heading of its own, it
    // read as a second list, "Seen → known" under it (#1765, newcomer pass 3).
    if (impact.seen.isNotEmpty() && pace != null) Box(Modifier.padding(top = 8.dp, bottom = 12.dp).testTag(END_METER)) { TodayCount(pace) }
    SectionLabel("Your words", Modifier.padding(top = 8.dp))
    val known = impact.seen.filter { it.id in knewNew } + impact.known
    val groups = listOf(
        // New words are vermilion, as in the text; the moves up take their new stage's colour.
        Triple("New", impact.seen, MaterialTheme.colorScheme.primary),
        Triple("Seen → known", known, masteryColor(MasteryRules.HIDE_AT)),
        Triple("Known → mastered", impact.mastered, masteryColor(MasteryRules.OFF_AT)),
    ).filter { it.second.isNotEmpty() }
    if (groups.isEmpty()) {
        // Nothing moved, which in a chapter with nothing new means you read all of it yourself: say that instead.
        Text(
            knownWordsLine(knownWords, allKnown),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    val lookedUp = listOf(Triple("Looked up", impact.lookedUp, MaterialTheme.colorScheme.onSurfaceVariant)).filter { it.second.isNotEmpty() }
    for ((label, words, color) in groups + lookedUp) {
        val isNew = words === impact.seen
        Column {
            val count = if (isNew) words.count { it.id !in knewNew } else words.size
            // The label and its count are one stop, "2 new words" (#1574).
            val said = wordGroupSaid(label, count, isNew)
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clearAndSetSemantics { text = AnnotatedString(said) }, verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
                Text(count.toString(), style = MaterialTheme.typography.titleMedium)
            }
            words.forEachIndexed { i, word ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ImpactWord(
                    // In the sense the chapter first used it, with its gloss (もう in もう一回, "more"), where a repair sets one.
                    word = senses[word.id].let { word.meaning(it?.sense, it?.gloss) },
                    written = spellings[word.id],
                    unclearKana = unclearKana,
                    onClick = { onWord(word.id) },
                    knew = if (isNew) word.id in knewNew else null,
                    onKnew = { onKnewNew(word.id) },
                )
            }
        }
    }
    val cards = startedNew(impact, knewNew)
    if (impact.firstWords && cards > 0) {
        Text(cardsLine(cards), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
    // The first page with "I know this" says what it does: the word skips its first steps, not its reviews (#1863).
    if (impact.knowNote) {
        Text(KNOW_THIS_LINE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = if (impact.firstWords && cards > 0) 0.dp else 8.dp))
    }
}

/**
 * What "I know this" does (#1863): the word starts as known (mastery 40, [ca.danielpower.jstudy.core.Reviewer.markKnown]),
 * first due on a day within a week, so it skips its first reviews, not all of them.
 */
internal const val KNOW_THIS_LINE = "\u201CI know this\u201D skips a word's first reviews: it comes back within a week."

/**
 * One word in the end page's lists: its spelling as the story [written] it
 * (ついに, not the dictionary's 遂に), its kana if that's in kanji, the
 * romaji of the kana shown while one is in [unclearKana] (as in the word pane), and the
 * meaning the stories teach. Tap for its dictionary page. A new word ([knew] not null)
 * also has "I know this", or "✓ Known" and Undo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImpactWord(word: Word, written: String?, unclearKana: Set<String>, onClick: () -> Unit, knew: Boolean? = null, onKnew: () -> Unit = {}) {
    val faded = if (knew == true) 0.55f else 1f
    val title = Headword.of(written, word.display).title
    // The kana on screen: the story's own spelling when that's kana (あっち, not the dictionary's あちら),
    // and a する verb on its noun's entry read with the する (きんちょうする).
    val kana = Headword.reading(title, word.display, word.kana)
    val reading = kana.takeIf { !Kana.isKana(title) }
    val romaji = Romaji.whole(kana, unclearKana)
    val titleStyle = LocalTextStyle.current.merge(TextStyle(fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 18.sp))
    val small = MaterialTheme.typography.labelMedium
    // The widest of the word, its kana and its romaji, each whole: where it doesn't fit beside the buttons they go
    // under, or ラーメン is drawn as ラーメ / ン (#1685). Judged the same before and after "I know this", so a tap never
    // moves the button to another line: at large text by the wider "✓ Known" and Undo, else by "I know this" itself,
    // and "✓ Known" goes under the word where it doesn't fit beside it too (#1707).
    val measurer = rememberTextMeasurer()
    fun measured(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false).size.width
    val widest = listOfNotNull(title to titleStyle, reading?.let { it to small }, romaji?.let { it to small })
        .maxOf { (text, style) -> measured(wholeNames(text), style) }
    val knownText = measured("✓ Known", small)
    val undoText = measured("Undo", MaterialTheme.typography.labelLarge)
    val askText = measured("I know this", MaterialTheme.typography.labelLarge)
    val large = largeText()
    BoxWithConstraints(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 3.dp)) {
        val (ask, known) = with(LocalDensity.current) {
            fun button(text: Int) = maxOf(ButtonDefaults.MinWidth.roundToPx(), text + 2 * TEXT_BUTTON_SIDE.roundToPx())
            button(askText) to knownText + 8.dp.roundToPx() + button(undoText)
        }
        val room = constraints.maxWidth - with(LocalDensity.current) { 8.dp.roundToPx() } - widest
        val under = knew != null && (if (large) known else ask) > room
        val markUnder = knew == true && !under && known > room
        // A meaning that won't fit on the line beside the word goes under it, up to two lines, rather than being
        // cut short (#302) or squeezed into a narrow column beside it (#378).
        @Composable fun Words(modifier: Modifier) = FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The word speaks for the row, once (#1791): the kana and romaji under it would say it twice more.
            val said = impactWordSaid(kana, word.briefGloss().takeIf { knew != true }, known = knew == true)
            Box(Modifier.alignByBaseline().clearAndSetSemantics { text = said; testTag = impactTag(title) }) {
                HeldLine(title, hold = ::wholeNames) { shown, modifier ->
                    Text(shown, style = titleStyle, color = LocalContentColor.current.copy(alpha = faded), modifier = modifier)
                }
            }
            if (reading != null) Box(Modifier.alignByBaseline().clearAndSetSemantics { testTag = impactTag(reading) }) {
                HeldLine(reading, hold = ::wholeNames) { shown, modifier ->
                    Text(shown, style = small, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faded), modifier = modifier)
                }
            }
            if (romaji != null) Text(romaji, style = small, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = faded), modifier = Modifier.alignByBaseline().clearAndSetSemantics {})
            // A known word's meaning goes.
            if (knew != true) {
                Text(
                    // One meaning to remember, not the whole sense (#608); the word's page has the rest.
                    word.briefGloss(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alignByBaseline().clearAndSetSemantics {},
                )
            }
            if (markUnder) KnownMark(Modifier.fillMaxWidth())
        }
        if (under) {
            Column(horizontalAlignment = Alignment.End) {
                Words(Modifier.fillMaxWidth())
                KnewButtons(knew == true, title, onKnew)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Words(Modifier.weight(1f))
                if (knew != null) KnewButtons(knew, title, onKnew, mark = !markUnder)
            }
        }
    }
}

/** A text button's padding at each side, as [ButtonDefaults.TextButtonContentPadding] has it. */
private val TEXT_BUTTON_SIDE = 12.dp

@Composable
private fun KnownMark(modifier: Modifier = Modifier) =
    // Said with the word, as [impactWordSaid] has it, not as "check mark Known".
    Text("✓ Known", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.clearAndSetSemantics {})

/** "I know this" on a new word, or once it's tapped "✓ Known" (unless the row shows that elsewhere, no [mark]) and Undo. */
@Composable
private fun KnewButtons(knew: Boolean, title: String, onKnew: () -> Unit, mark: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (knew && mark) KnownMark()
        // A tap here only changes the button's own words, so its state says what happened too (#1151).
        // Set from what's saved, not the tap, or it would say "not marked" while the mark is being saved.
        var wasKnown by remember { mutableStateOf(false) }
        SideEffect { if (knew) wasKnown = true }
        TextButton(
            onClick = onKnew,
            modifier = Modifier.semantics { knewSaid(knew, wasKnown)?.let { stateDescription = it } },
        ) {
            // Said with its word, as every row's button is otherwise alike (#1574).
            val said = knewButtonSaid(knew, title)
            Text(if (knew) "Undo" else "I know this", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.clearAndSetSemantics { text = said })
        }
    }
}

/**
 * An end page word's row as TalkBack says it (#1791): the word once, by its [kana] in a Japanese
 * voice as the reader's pane says it, then its [gloss] in English, or "known" once marked known.
 * Not its kanji, its kana again and its romaji: "日本, にほん, nihon, Japan".
 */
internal fun impactWordSaid(kana: String, gloss: String?, known: Boolean): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(localeList = WordSpeech.JAPANESE)) { append(kana.replace("(する)", "する")) }
    if (gloss != null) {
        append(", ")
        append(WordSpeech.marked(gloss))
    }
    if (known) append(", known")
}

/** Finds an end page word, or its kana, by the text on screen, which TalkBack no longer reads as written. */
internal fun impactTag(written: String) = "impact:$written"

/** A group's label and count in "Your words" as one: "2 new words", "Seen to known, 1 word". */
internal fun wordGroupSaid(label: String, count: Int, isNew: Boolean): String {
    val words = if (count == 1) "word" else "words"
    return if (isNew) "$count new $words" else "${spokenSymbols(label)}, $count $words"
}

/** A new word's button as it's said, naming [title]: "I know 日本", or once tapped "Undo, I know 日本". */
internal fun knewButtonSaid(knew: Boolean, title: String): AnnotatedString = buildAnnotatedString {
    append(if (knew) "Undo, I know " else "I know ")
    withStyle(SpanStyle(localeList = WordSpeech.JAPANESE)) { append(title.replace("(する)", "する")) }
}

/** What "I know this" or its Undo says it did; nothing on a word you haven't marked. */
internal fun knewSaid(knew: Boolean, wasKnown: Boolean): String? = when {
    knew -> "Marked as known"
    wasKnown -> "Not marked as known"
    else -> null
}

/** [text] ending as a sentence: a full stop unless it already ends in punctuation ("Which way?"). */
internal fun sentence(text: String) = if (text.lastOrNull()?.let { it in ".?!…。？！" } == true) text else "$text."

/**
 * The finish page's quiet link to the reviews past today's limit ([Pace.wayOn], #1896, #1926), with no other way into
 * reviews on the page ([reviewing]). It never offers Study ahead.
 */
internal fun endPastLimit(pace: Pace?, reviewing: Boolean): String? = pace?.wayOn()?.pastLimit?.takeIf { !reviewing }

/** The finish page's preview of Next, for tests. */
internal const val END_PREVIEW = "end-preview"

/**
 * What the finish page's pane previews (#2187, docs/art "The finish page"): Next's chapter, "Tomorrow" at the day's
 * stop, where Good for today leads. Nothing when Next is held (its line already says what it waits on), at the path's
 * end or on the page that finishes the foundation, which has its own heading.
 */
internal fun endPreview(state: Screen.StoryReader): Pair<String, ChapterPreview>? {
    if (state.held != null || state.foundation != null || state.finished == Finished.PATH) return null
    val preview = state.next?.preview ?: return null
    return (if (endDay(state)?.lead == StopLead.GOOD_FOR_TODAY) "Tomorrow" else "Next") to preview
}

/**
 * The preview itself: the chapter's picture at text size 1.0, with [label], its title and its scene beside it; at
 * large text no picture, and the three under each other, full width. Not a button: the page's Next is the one way on.
 * One node for TalkBack, "Next chapter: …", read after the page's own heading and summary though it's drawn above.
 */
@Composable
internal fun EndPreview(label: String, preview: ChapterPreview, modifier: Modifier = Modifier) {
    val said = "${if (label == "Next") "Next chapter" else "Tomorrow"}: ${preview.title}. ${preview.description}"
    val text = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(preview.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(preview.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (artShown()) 24.dp else 16.dp, vertical = 8.dp)
            .testTag(END_PREVIEW)
            .clearAndSetSemantics {
                contentDescription = said
                traversalIndex = 1f
            },
    ) {
        if (artShipped(preview.art)) ArtBeside(preview.art) { text() } else text()
    }
}

