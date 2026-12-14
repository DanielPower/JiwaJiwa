package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.KEEP_REVIEWING
import ca.danielpower.jstudy.core.cardCount
import ca.danielpower.jstudy.core.cardsLeft
import ca.danielpower.jstudy.core.kanaThenCards
import ca.danielpower.jstudy.core.CardCount
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FuriganaMode
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.WayOn
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.StudyAheadOffer
import ca.danielpower.jstudy.data.Summary
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.levelLabel
import ca.danielpower.jstudy.data.WarmUpsDone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.delay

/** The key Read's or a story page's saveable state is kept under in [App]: one per visit ([Screen.Stories.visit]), none for other screens. */
internal fun readKey(screen: Screen): String? = when (screen) {
    is Screen.Stories -> "stories:${screen.visit}"
    is Screen.Series -> "series:${screen.visit}"
    else -> null
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel, screen: Screen) {
    // Kept here so the list keeps its place while a word is open.
    val dictionaryList = rememberLazyListState()
    // Read and a story's page keep their scroll, folds and lock sheet while a word opened from them is showing,
    // for as long as that visit lasts (#973).
    val readState = rememberSaveableStateHolder()
    val readKey = readKey(screen)
    val lastReadKey = remember { arrayOfNulls<String>(1) }
    LaunchedEffect(readKey) {
        if (readKey == null || readKey == lastReadKey[0]) return@LaunchedEffect
        lastReadKey[0]?.let(readState::removeState)
        lastReadKey[0] = readKey
    }
    // The kana chart keeps its script, scroll and lesson list while a lesson from it is showing (#1127).
    val dictionaryState = rememberSaveableStateHolder()
    val inDictionary = screen is Screen.Dictionary || screen is Screen.KanaReread
    LaunchedEffect(inDictionary) { if (!inDictionary) dictionaryState.removeState("dictionary") }
    val theme by vm.theme.collectAsStateWithLifecycle()
    val tab = when (screen) {
        is Screen.Home -> Tab.HOME
        is Screen.Dictionary -> Tab.DICTIONARY
        is Screen.Stories, is Screen.Series -> Tab.STORIES
        is Screen.ReviewTab -> Tab.REVIEW
        else -> null
    }
    // The bar steps aside while typing, so the keyboard doesn't squeeze the screen.
    val navTab = tab?.takeIf { !WindowInsets.isImeVisible }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            val insets = if (navTab != null) {
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            } else {
                WindowInsets.safeDrawing
            }
            Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(insets)) {
                when (screen) {
                    Screen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    is Screen.Home -> HomeScreen(screen.dashboard, vm)
                    is Screen.ReviewTab -> ReviewTabScreen(screen.summary, screen.pace, screen.readOn, screen.readsFirst, vm)
                    is Screen.Review -> ReviewScreen(
                        screen,
                        ReviewActions(vm::reveal, vm::toggleFurigana, vm::answer, vm::sayWord, vm::openWord, vm::closeReview, vm::undoLast) { ReportButton(vm) { cardFeedback(screen) } },
                    )
                    is Screen.Waiting -> WaitingScreen(screen, vm)
                    is Screen.Done -> DoneScreen(
                        screen.summary, screen.moreProduction, screen.firstKnown, vm::studyMore, vm::goHome, screen.carriedOver,
                        readOn = screen.readOn, onRead = { screen.readOn?.let { vm.openStory(it.story.id) } }, left = screen.left,
                        wayOn = screen.wayOn, onPastLimit = vm::reviewPastLimit, creditLine = screen.creditLine, onCreditSeen = vm::readCreditNoteSeen,
                    )
                    is Screen.DayEnd -> DayEndScreen(screen, vm::keepReviewing, vm::goHome, if (screen.canUndo) vm::undoLast else null, vm::readCreditNoteSeen)
                    is Screen.Settings -> SettingsScreen(
                        screen,
                        theme,
                        vm::saveSettings,
                        vm::openImport,
                        vm::setTheme,
                        vm,
                    )
                    is Screen.Setup -> SetupScreen(screen, vm)
                    is Screen.Kana -> KanaScreen(screen, vm)
                    is Screen.KanaReread -> KanaLessonPage(screen.step, vm, onBack = vm::goBack)
                    is Screen.StatsPage -> StatsScreen(screen, vm)
                    is Screen.Dictionary -> dictionaryState.SaveableStateProvider("dictionary") { DictionaryScreen(screen, vm, dictionaryList) }
                    is Screen.WordPage -> WordScreen(screen, vm)
                    is Screen.KanjiPage -> KanjiScreen(screen, vm)
                    is Screen.RenshuuImport -> RenshuuImportScreen(screen.step, vm)
                    is Screen.Stories -> readState.SaveableStateProvider(readKey!!) { StoriesScreen(screen, vm) }
                    is Screen.Series -> readState.SaveableStateProvider(readKey!!) { SeriesScreen(screen, vm) }
                    is Screen.StoryReader -> StoryReaderScreen(screen, vm)
                }
            }
            if (navTab != null) {
                val due by vm.due.collectAsStateWithLifecycle()
                WashiNavBar(navTab, badges = mapOf(Tab.REVIEW to due)) {
                    when (it) {
                        Tab.HOME -> vm.goHome()
                        Tab.STORIES -> vm.openStories()
                        Tab.REVIEW -> vm.openReviewTab()
                        Tab.DICTIONARY -> vm.openDictionary()
                    }
                }
            }
        }
    }
    val limit by vm.limit.collectAsStateWithLifecycle()
    limit?.let { prompt ->
        ModalBottomSheet(
            onDismissRequest = vm::closeLimit,
            modifier = Modifier.statusBarsPadding(),
            // Whole at once: half open, large text left its second button below the screen's edge.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            LimitSheet(prompt, vm)
        }
    }
}

// ------------------------------------------------------------------ review tab

/** Today's cards, study days, and the way into a review session. */
@Composable
private fun ReviewTabScreen(summary: Summary, pace: Pace, readOn: ChapterEntry?, readsFirst: ChapterEntry?, vm: AppViewModel) {
    // What the sitting takes, the words just read coming due too: the one count Home, the finish page and Read's nudge
    // give too (#1696, #1762).
    val dueNow = summary.newCards + summary.learning + summary.reviews
    val due = pace.sittingCards
    val ahead = (due - dueNow).coerceAtLeast(0)
    // Past the day's time the cards keep for tomorrow, as Home and the sitting's end say: the day reads as done, and
    // Keep reviewing is the quieter way on (#1412, #1720, #1761).
    val keepReviewing = pace.keepReviewingLabel
    val carriedOver = keepReviewing != null
    val kanaDue = summary.kana?.due ?: 0
    val answered = summary.reviewedToday.takeIf { it > 0 }?.let { "$it answered so far, ${100 * summary.correctToday / it}% right" }
    // Before any word's been started there's nothing to review yet, rather than nothing left.
    val beforeFirst = summary.beforeFirstWord
    // Then, with kana waiting, they're the one thing to do: the word side steps back (#603).
    val kanaFirst = summary.kanaBeforeWords
    val stop = summary.reviewTabStop
    // Home leads with a warm-up, which brings its own kana: so does the button, in place of practice (#1779).
    val warmUp = summary.warmUpLead
    // With nothing left to review, a chapter left part way whose new words are waiting on it.
    val waiting = summary.unfinished?.takeIf { due == 0 && kanaDue == 0 && summary.started && it.newWords > 0 }
    // The button stays pinned at the foot and the rest scrolls, so a small screen never squeezes it.
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp)) {
        val scroll = rememberScrollState()
        FoldColumn(scroll, Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
            Text("Review", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.wholeAtFold())

            // While any kana isn't clear, and on the day the last one comes clear.
            if (summary.kana != null || summary.kanaClearToday) KanaSection(summary, vm)

            if (beforeFirst) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The day's state heads the tab, as Done for now does later, under the same 済 at the stop (#1857);
                    // when word reviews start is its explanation, and heads only when it is the day's state.
                    val heading = beforeFirstHeading(summary)
                    if (stop != null) DoneSeal(modifier = Modifier.wholeAtFold())
                    heading?.let { BeforeFirstHeadline(it, Modifier.wholeAtFold()) }
                    val starts = reviewsStartLine(summary)
                    if (starts != heading) {
                        Text(starts, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.wholeAtFold())
                    }
                    Text(
                        "The words you meet in it come back here, just before you'd forget them.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.wholeAtFold(),
                    )
                }
                // Home says that's enough for today, so this does too: the reason, and its quieter way on, together.
                stop?.let { WarmUpStop(it) { vm.openStory(it.next.story.id) } }
            } else if (due == 0 && kanaDue > 0) {
                Text("No cards due", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.wholeAtFold())
            } else if (due == 0 || carriedOver) {
                // Nothing due, or past the day's time: the same 済 as Home's Done card, once something's been done today.
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (carriedOver || !summary.nothingDueYet) DoneSeal(modifier = Modifier.wholeAtFold())
                    Text(reviewDoneTitle(summary, carriedOver, readsOn = readOn != null), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.wholeAtFold())
                    for (line in reviewTabDoneLines(summary, pace, answered, waiting)) {
                        Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.wholeAtFold())
                    }
                    ReadCreditNote(pace.readCreditLine, vm::readCreditNoteSeen, Modifier.wholeAtFold())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel("Today", Modifier.wholeAtFold())
                    Text(
                        cardCount(due),
                        fontFamily = Gothic,
                        fontWeight = FontWeight.Bold,
                        fontSize = 44.sp,
                        lineHeight = 48.sp,
                        modifier = Modifier.wholeAtFold().testTag(REVIEW_TAB_TODAY),
                    )
                    // "38 due now, plus 3 coming due in the next few minutes.", as the sitting's header says it.
                    StudySession.comingDueLine(due, summary.learningAhead)?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.wholeAtFold())
                    }
                    // Home leads with the day's first chapter, so the tab does too, and says why the cards wait (#1944).
                    if (readsFirst != null) {
                        Text(readsFirstLine(kanaButtonShows = warmUp == null && kanaDue > 0), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.wholeAtFold())
                    }
                    answered?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.wholeAtFold()) }
                }

                // Whole at the fold, rules and all: a short phone at large text cut it under the numbers,
                // showing an "8" with no "Learning" under it. One kind alone is the count above again, so it's left out (#1945).
                val split = CardCount.breakdown(summary.newCards, summary.learning + ahead, summary.reviews)
                if (split.isNotEmpty()) Column(Modifier.wholeAtFold()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.SpaceBetween) {
                        // Equal thirds cut "Learning" in two at large text; there each is as wide as its word.
                        val large = largeText()
                        val third = if (large) Modifier else Modifier.weight(1f)
                        split.forEachIndexed { i, (kind, n) ->
                            if (i > 0) VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val label = when (kind) {
                                CardCount.NEW -> "New"
                                CardCount.LEARNING -> "Learning"
                                CardCount.DUE -> "Due"
                            }
                            Count(label, n, countColor(kind), third.padding(start = if (large || i == 0) 0.dp else 16.dp))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            if (summary.studyDaysShown) {
                // The heading waits below the foot with its calendar: alone, it sat over a blank gap (newcomer pass 3).
                StudyHeatmap(summary.answersPerDay, summary.readDays, summary.kanaDays, summary.today) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Study days", Modifier.weight(1f))
                        StatsLink(vm::openStats)
                    }
                }
            }

            // With no word started there's nothing on the way either, whatever the kana say (#1400).
            if (summary.comingUpShown) ComingUp(summary.comingUp, summary.today)
        }

        // In the gap over the button, 22 dp at ordinary text size.
        MoreBelow(scroll)
        if (warmUp != null) {
            PrimaryButton(onClick = { vm.openStory(warmUp.chapter.item.story.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_MAIN)) {
                Text(warmUpButton(warmUp, summary.kana, summary.warmUpRow), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        } else if (kanaDue > 0 && readsFirst != null) {
            // Before the day's first chapter Home's kana card stops at the kana, the chapter next (#1412): so does this,
            // and the cards are the quieter choice (#1944).
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(onClick = { vm.startKana(thenCards = false) }, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_MAIN)) {
                    Text(kanaButton(kanaBeforeWords = true), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                ReviewsFirstAnyway(due, vm::startReview)
            }
        } else if (kanaDue > 0) {
            // Kana first, then the cards, so a beginner always has the one thing to press.
            PrimaryButton(onClick = vm::startStudy, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_MAIN)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(kanaButton(kanaFirst), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    // Past the day's time the cards keep for tomorrow: the kana sitting ends at the kana (#1412).
                    if (due > 0 && keepReviewing == null) Text(kanaThenCards(due), fontSize = 12.sp)
                }
            }
        } else if (beforeFirst && stop == null) {
            val unfinished = summary.unfinished
            // The next warm-up, or with them all read the chapter the line names.
            val next = summary.nextWarmUp ?: summary.afterWarmUps?.takeIf { it.warmUpsRead }?.chapter
            PrimaryButton(
                onClick = {
                    val story = unfinished?.item?.story ?: next?.story
                    if (story != null) vm.openStory(story.id) else vm.openStories()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
            ) {
                Text(beforeFirstButton(unfinished?.let { shortName(it.item) }, next?.let(::sentenceName)), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        } else if (beforeFirst) {
            // No button: nothing's left to push today.
        } else if (due > 0 && keepReviewing != null) {
            // Past the day's time keeping on is the quieter choice, as on Home and the sitting's end (#1412, #1703, #1761),
            // and choosing it carries on, so the sitting doesn't end before its first card.
            SecondaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                HeldLine(keepReviewing) { shown, _ -> Text(shown, fontSize = 16.sp) }
            }
        } else if (due > 0 && readsFirst != null) {
            // Home leads with the day's first chapter (#1412), so the tab's main button reads it, the cards the quieter
            // choice: two screens each looking like the next step had pulled a newcomer two ways (#1944).
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val finishes = summary.unfinished?.item == readsFirst
                PrimaryButton(onClick = { vm.openStory(readsFirst.story.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_MAIN)) {
                    Text(
                        reviewTabDoneButton(readsFirst.takeIf { finishes }?.let(::shortName), readsFirst.takeIf { !finishes }?.let(::sentenceName)),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                ReviewsFirstAnyway(due, vm::startReview)
            }
        } else if (due > 0) {
            PrimaryButton(onClick = vm::startReview, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_MAIN)) {
                Text("Start studying", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            // Done with today's cards, so the tab reads as done: its main button goes on to the chapter still on offer
            // today, else Home, and studying ahead is the quiet, optional choice, saying how many cards it pulls in (#1851).
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val main = waiting?.item ?: readOn
                PrimaryButton(
                    onClick = { if (main != null) vm.openStory(main.story.id) else vm.goHome() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(REVIEW_TAB_DONE_MAIN),
                ) {
                    Text(reviewTabDoneButton(waiting?.item?.let(::shortName), readOn?.let(::sentenceName)), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                WayOnButton(reviewTabWayOn(pace, summary), summary, summary.studyAhead, vm::reviewPastLimit, vm::studyMore)
            }
        }
    }
}

/**
 * The Review tab's and a done screen's optional way on, as [Pace.wayOn] chose it ([reviewTabWayOn]): the reviews past
 * today's limit, or Study ahead with [offer], or nothing (#1896, #1926).
 */
@Composable
private fun WayOnButton(way: WayOn, summary: Summary, offer: StudyAheadOffer?, onPastLimit: () -> Unit, onStudyAhead: () -> Unit) {
    when (way) {
        is WayOn.PastLimit -> PastLimit(way.label, onPastLimit)
        WayOn.StudyAhead -> offer?.let { StudyAhead(it, summary.daysAhead, onStudyAhead) }
        WayOn.None -> Unit
    }
}

/** The reviews as the quieter choice while they wait for the day's first chapter (#1944): outlined, under it. */
@Composable
private fun ReviewsFirstAnyway(cards: Int, onClick: () -> Unit) {
    SecondaryButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(REVIEW_TAB_REVIEWS)) {
        Text(reviewsAnywayLabel(cards), fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

/** The outlined button into the cards while they wait for reading ([ReviewsFirstAnyway]): "Review 31 cards now". */
internal fun reviewsAnywayLabel(cards: Int) = "Review ${cardCount(cards)} now"

/** Under the Review tab's count while its cards wait for the day's first chapter (#1944). */
internal fun readsFirstLine(kanaButtonShows: Boolean) =
    if (kanaButtonShows) "Kana and reading come first today. These cards are best after reading." else "Reading comes first today. These cards are best after reading."

/** The Review tab's outlined button into the cards while they wait for reading, for tests (#1944). */
internal const val REVIEW_TAB_REVIEWS = "review-tab-reviews"

/** The way on the Review tab and a sitting's done screen offer once today's cards are done ([Pace.wayOn], #1926). */
internal fun reviewTabWayOn(pace: Pace, summary: Summary): WayOn = pace.wayOn(summary.studyAhead?.cards ?: 0)

/** The Review tab's filled button into kana or cards, for tests: past the day's time it isn't there for cards (#1761). */
internal const val REVIEW_TAB_MAIN = "review-tab-main"

/** The Review tab's count of today's cards, "25 cards", for tests (#1996). */
internal const val REVIEW_TAB_TODAY = "review-tab-today"

/** A sitting's done screen's filled button, Home or the chapter Home offers, for tests (#1883). */
internal const val DONE_MAIN = "done-main"

/** The Review tab's filled button once today's cards are done, for tests (#1851). */
internal const val REVIEW_TAB_DONE_MAIN = "review-tab-done-main"

/** The Review tab's outlined Study ahead button, and the done screen's, for tests (#1851). */
internal const val STUDY_AHEAD = "study-ahead"

/**
 * The Review tab's main button once today's cards are done (#1851): finish the chapter left part way ([unfinished]),
 * else read the chapter still on offer today ([readOn]), else back Home.
 */
internal fun reviewTabDoneButton(unfinished: String?, readOn: String?): String = when {
    unfinished != null -> "Finish $unfinished"
    readOn != null -> "Read $readOn"
    else -> "Home"
}

/** The line under Keep reviewing past today's limit ([PastLimit], #1896). */
internal const val PAST_LIMIT_LINE = "Optional. They're due today, held back by your review limit."

/**
 * Keep reviewing past today's limit, the quieter choice once today's share is done and some wait past the limit, in
 * place of Study ahead, on the Review tab and the done screen (#1896): an outlined button with their count and time,
 * "Keep reviewing · 24 past today's limit · About 3 minutes" ([Pace.pastLimitLabel]), over a line saying it's optional.
 */
@Composable
private fun PastLimit(label: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(PAST_LIMIT)) {
            HeldLine(label) { shown, _ -> Text(shown, fontSize = 16.sp, textAlign = TextAlign.Center) }
        }
        Text(
            PAST_LIMIT_LINE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().saidPlainly(PAST_LIMIT_LINE),
        )
    }
}

/** The Review tab's and done screen's Keep reviewing past today's limit, for tests (#1896). */
internal const val PAST_LIMIT = "past-limit"

/**
 * Studying ahead, the quieter choice once today's cards are done, on the Review tab and the done screen (#1851): an
 * outlined button sized in cards, "Study ahead · 22 of tomorrow's cards", over a line saying it's optional.
 */
@Composable
private fun StudyAhead(offer: StudyAheadOffer, daysAhead: Int, onStudyMore: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(onClick = onStudyMore, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag(STUDY_AHEAD)) {
            Text(studyAheadLabel(offer.cards, daysAhead), fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        val line = studyAheadLine(offer.production, daysAhead)
        Text(
            line,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().saidPlainly(line),
        )
    }
}

/**
 * Under "Good for today · Warm-up 4 tomorrow", as Home's card and a warm-up's end page put it (#1147, #1229): why, and
 * "One more warm-up" while it's still offered (#1198).
 */
@Composable
private fun WarmUpStop(done: WarmUpsDone, open: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        warmUpStopLine(done.newKana, done.offer.kind)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.wholeAtFold())
        }
        stopWayOn(done)?.let { label ->
            TextButton(onClick = open, modifier = Modifier.wholeAtFold()) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The warm-up Home's card leads with before the first word, which the Review tab's button opens too (#1779). Null when
 * Home leads with kana practice instead ([kanaLeading]), at the day's stop, or past the warm-ups.
 */
internal val Summary.warmUpLead: NextUp.Read<ChapterEntry>?
    get() {
        val next = homeNext as? NextUp.Read ?: return null
        if (!beforeFirstWord || warmUpsDone != null || !next.chapter.item.warmUp) return null
        return next.takeIf { kanaLeading(next, kana, false, warmUpRow > 0) == null }
    }

/** The button into [next], named as Home's card names it: "Read Warm-up 1", "Kana check, then Warm-up 4". */
internal fun warmUpButton(next: NextUp.Read<ChapterEntry>, kana: KanaCounts?, row: Int): String {
    val e = next.chapter.item
    if (next.kind == ReadKind.CONTINUE) return "Finish ${shortName(e)}"
    return checksThenWarmUp(e, kana, row > 0) ?: beforeFirstButton(null, sentenceName(e))
}

// The warm-up's name stays on one line where large text wraps.
internal fun warmUpTomorrow(done: WarmUpsDone): String = "$GOOD_FOR_TODAY · ${storyChapter(done.next).replace(' ', '\u00A0')} tomorrow"

/**
 * The Review tab's headline before the first word, a heading for TalkBack. Its lines are balanced, so a wrap breaks
 * after the "·" and never leaves "tomorrow" alone on the second line; a word is never split.
 */
@Composable
internal fun BeforeFirstHeadline(text: String, modifier: Modifier = Modifier, onLines: (List<String>) -> Unit = {}) {
    HeldLine(text, modifier, properties = { heading() }) { shown, held ->
        Text(
            shown, style = MaterialTheme.typography.headlineSmall.copy(lineBreak = LineBreak.Heading), fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = held,
            onTextLayout = { r -> onLines(List(r.lineCount) { shown.substring(r.getLineStart(it), r.getLineEnd(it)).trim() }) },
        )
    }
}

/** The link to Stats: 48 dp tall to touch, while the row stays the height of its text. */
@Composable
internal fun StatsLink(onClick: () -> Unit) {
    Box(Modifier.reachTo(48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            "Stats ›",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).saidPlainly("Stats ›"),
        )
    }
}

/**
 * At least [height] tall, taking only its content's height in the layout: the
 * rest reaches evenly above and below, into the space around it.
 */
private fun Modifier.reachTo(height: Dp): Modifier = layout { measurable, constraints ->
    val natural = measurable.minIntrinsicHeight(constraints.maxWidth)
    val tall = maxOf(natural, height.roundToPx())
    val placeable = measurable.measure(constraints.copy(minHeight = tall, maxHeight = tall))
    layout(placeable.width, natural) { placeable.place(0, (natural - tall) / 2) }
}

/** The Review tab's warm-ups stop: today's are done, with no kana due or chapter left part way, which keep the button. */
internal val Summary.reviewTabStop: WarmUpsDone?
    get() = warmUpsDone?.takeIf { beforeFirstWord && (kana?.due ?: 0) == 0 && unfinished == null }

/** When word reviews start, before the first word: "Word reviews start after Arrival 1". */
internal fun reviewsStartLine(summary: Summary): String =
    beforeFirstLine(summary.unfinished?.let { shortName(it.item) }, summary.learnsKana, summary.afterWarmUps?.let { storyChapter(it.chapter) })

/**
 * The Review tab's heading before the first word, one rule with the days after (#1857): the day's state, as "Done for
 * now" or the day's cards head it later. At the warm-ups' stop it's "Good for today · Warm-up 4 tomorrow", with when
 * word reviews start under it; with kana waiting, the Kana section above is the day's state, so null; else when word
 * reviews start is all there is to say.
 */
internal fun beforeFirstHeading(summary: Summary): String? {
    summary.reviewTabStop?.let { return warmUpTomorrow(it) }
    return if (summary.kanaBeforeWords) null else reviewsStartLine(summary)
}

/** Before any word's been started there are no word reviews to speak of yet. */
internal val Summary.beforeFirstWord: Boolean get() = !anythingDue && !started

/** Kana are waiting and no word has been started, so kana are all there is to study. */
internal val Summary.kanaBeforeWords: Boolean get() = beforeFirstWord && (kana?.due ?: 0) > 0

/** Whether you learn kana here, so you may have had kana reviews: "reviews" alone would deny them (#1197). */
internal val Summary.learnsKana: Boolean get() = kana != null || kanaLearned > 0

/** The forecast needs a started word; with none there's nothing on the way, whatever the kana say (#1400). */
internal val Summary.comingUpShown: Boolean get() = started

/** The study days and their Stats link, left out until a second day has a mark: one square alone looks broken (#1400). */
internal val Summary.studyDaysShown: Boolean
    get() = (answersPerDay.filterValues { it > 0 }.keys + readDays + kanaDays).size >= 2

/**
 * The Review tab's line before any word's been started; [unfinished] names a chapter left part way, and
 * [afterWarmUps] the chapter to read after the kana warm-ups, which add no words (#1112).
 */
internal fun beforeFirstLine(unfinished: String?, learnsKana: Boolean, afterWarmUps: String? = null): String {
    if (unfinished != null) return "Finish $unfinished to start reviewing its words"
    // Kana reviews may be under way already; it's the word reviews that haven't started.
    return "${if (learnsKana) "Word reviews" else "Reviews"} start after ${afterWarmUps ?: "your first story"}"
}

/** The button under it; [next] names the next warm-up once one's been read, or with all read the chapter after them. */
internal fun beforeFirstButton(unfinished: String?, next: String?): String =
    unfinished?.let { "Finish $it" } ?: "Read ${next ?: "your first story"}"

/**
 * The Kana section's line on the Review tab: today's counts, in the order a sitting asks them and in Home's
 * words ([kanaCardCount]: "24 kana to check, 5 new"). A set held back until the checks are done says so,
 * "40 kana to check, then 5 new", so it isn't missing (#927).
 */
internal fun kanaTodayLine(kana: KanaCounts): String =
    kanaCardCount(kana) ?: kanaCheckLine(kana) ?: "Nothing to practice today"

/** The button that runs the waiting kana, and any cards after them. */
internal fun kanaButton(kanaBeforeWords: Boolean): String = if (kanaBeforeWords) "Practice kana" else "Start studying"

/** Kana practice while you learn them: what's due, and how many are clear. The button below runs it. */
@Composable
private fun KanaSection(summary: Summary, vm: AppViewModel) {
    val kana = summary.kana
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.wholeAtFold(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Kana", Modifier.weight(1f))
            Text(
                "Chart ›",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                modifier = Modifier.clickable(role = Role.Button) { vm.openDictionary(kana = true) }.saidPlainly("Chart ›").padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (kana == null) {
            // The day the last kana came clear.
            Row(Modifier.wholeAtFold(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(44.dp).stampGrain().border(2.dp, colors.primary, RoundedCornerShape(4.dp)).doneSeal(), contentAlignment = Alignment.Center) {
                    Text("済", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = colors.primary)
                }
                Text("All ${summary.kanaLearned} kana clear", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            return@Column
        }
        val today: @Composable (Modifier) -> Unit = { modifier ->
            Text(kanaTodayLine(kana), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = modifier)
        }
        val progress: @Composable () -> Unit = {
            // Its counts in the bar's colours, so the line is the bar's legend (#1945).
            val learning = colors.tertiary
            val clear = MaterialTheme.washi.pine
            HeldLine(KanaCounts.progress(kana.learning, kana.clear), Modifier.wholeAtFold()) { shown, held ->
                Text(kanaProgressKey(shown, learning, clear), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = held)
            }
        }
        // Squeezed beside the progress, "40 kana to check, then 5 new" would break inside its words.
        if (tightRows()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                today(Modifier.wholeAtFold())
                progress()
            }
        } else {
            // A gap, so "A quick kana check at 12:03 PM" never runs into "19 learning".
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                today(Modifier.weight(1f).wholeAtFold())
                progress()
            }
        }
        // Clear in pine, as the chart's clear tiles are, learning in ochre, the rest not started.
        Row(Modifier.fillMaxWidth().height(4.dp).background(colors.surfaceVariant)) {
            val total = kana.total.coerceAtLeast(1).toFloat()
            if (kana.clear > 0) Box(Modifier.weight(kana.clear / total).fillMaxHeight().background(MaterialTheme.washi.pine))
            if (kana.learning > 0) Box(Modifier.weight(kana.learning / total).fillMaxHeight().background(colors.tertiary))
            val rest = kana.total - kana.clear - kana.learning
            if (rest > 0) Spacer(Modifier.weight(rest / total))
        }
    }
}

/**
 * "17 learning · 35 clear" ([KanaCounts.progress], as shown: its spaces may be held) with each count and its word in
 * the colour the bar under it draws them, [learning] and [clear], so the line says what the colours mean (#1945).
 */
internal fun kanaProgressKey(shown: String, learning: Color, clear: Color): AnnotatedString = buildAnnotatedString {
    append(shown)
    for ((word, color) in listOf("learning" to learning, "clear" to clear)) {
        Regex("\\d+[ \\u00a0]$word").find(shown)?.let { addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1) }
    }
}

/** A 済 seal is said as "Done" (#1863): a beginner can't read the kanji, and the screen's words say what's done. */
internal fun Modifier.doneSeal(): Modifier = clearAndSetSemantics { contentDescription = "Done" }

/** A large 済 ("done") seal, grained like the reader's 読了. */
@Composable
internal fun DoneSeal(size: Dp = 88.dp, kanji: TextUnit = 52.sp, modifier: Modifier = Modifier, line: TextUnit = TextUnit.Unspecified) {
    val seal = MaterialTheme.colorScheme.primary
    Box(
        modifier.size(size).stampGrain().border(3.dp, seal, RoundedCornerShape(6.dp)).doneSeal(),
        contentAlignment = Alignment.Center,
    ) {
        Text("済", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = kanji, lineHeight = line, color = seal)
    }
}

@Composable
private fun countColor(kind: CardCount): Color = when (kind) {
    CardCount.NEW -> MaterialTheme.colorScheme.primary
    CardCount.LEARNING -> MaterialTheme.colorScheme.tertiary
    CardCount.DUE -> MaterialTheme.washi.verdigris
}

@Composable
private fun Count(label: String, value: Int, color: Color, modifier: Modifier) {
    Column(modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$value", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = color)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ review

/** A review sitting's header, its one count of the cards left ([cardsLeft]), for tests (#1995). */
internal const val REVIEW_HEADER = "review-header"

/** What a review card's controls do. */
internal class ReviewActions(
    val reveal: () -> Unit,
    val toggleFurigana: () -> Unit,
    val answer: (Boolean) -> Unit,
    val say: (String) -> Unit,
    val openWord: (Long) -> Unit,
    val close: () -> Unit,
    val undo: () -> Unit,
    /** "Report a problem" in the top bar, given the view model (#2098); none in a test that has no view model. */
    val report: (@Composable () -> Unit)? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewScreen(state: Screen.Review, actions: ReviewActions) {
    val word = state.current.word
    // Headed as the stories write it (ついに, not 遂に); the full entry keeps the dictionary's spelling.
    val face = state.current.written?.let { word.copy(kanji = null, kana = it, furigana = null, usuallyKana = false) } ?: word
    val production = state.current.card.direction == Direction.PRODUCTION
    val revealed = state.revealed
    val noRipple = remember { MutableInteractionSource() }
    // The answer side says the word. A short one has room for the speaker beside it.
    // A (する) takes about two characters' room, so 運転(する) has its speaker under it, as a longer word does.
    val speakerBeside = revealed && face.display.length + (if (state.current.asVerb) 2 else 0) <= 3
    // The card's word, not the entry's main form: あっち, not あちら (#1252).
    val say = { actions.say(face.kana) }
    val sayLabel = "Say ${face.kana}"

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WashiIconButton(WashiIcons.Close, "Close", actions.close)
            // Beside Close, well away from Undo, where a flag read as "mark for later" (#2130).
            actions.report?.invoke()
            // One count, the cards left, as Home and the Review tab counted them: "5 learning · 21 due" over "4 of about
            // 33" was three numbers that didn't add up (#1995). The line under it still fills as you answer.
            Text(
                cardsLeft(state.counts.new + state.counts.learning + state.counts.review),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag(REVIEW_HEADER),
            )
            WashiIconButton(WashiIcons.Undo, "Undo", actions.undo, enabled = state.canUndo)
        }
        SittingBar(state.progress, Modifier.padding(horizontal = 20.dp), count = false)
        // At the start, why there are more answers than cards, as well as at the first card back (#1863). The first
        // card ever says how to answer it here instead. One line at a time, as two pushed the card sideways at 2.0: the
        // steps line first, the coming-due line on the card after it ([AppViewModel]).
        val hint = if (state.comesBackHint) "New words come back once more before they're done for today."
        else if (state.reviewIntro) if (revealed) REVIEW_INTRO_BACK else REVIEW_INTRO_FRONT
        else StudySession.STEPS_LINE.takeIf { state.stepsAhead } ?: state.comingDue
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
        }

        // The grade buttons go beside the card on a phone on its side, so the card keeps the height for the word (#461).
        val config = LocalConfiguration.current
        val buttonsBeside = config.screenWidthDp > config.screenHeightDp && config.screenHeightDp < 480
        val buttons: @Composable (Modifier, Modifier) -> Unit = { each, showAnswer ->
            // At least 72dp, taller when the phone's text size needs it, so "Wrong" and "Right" always show (#378).
            if (state.revealed) {
                GradeButton(right = false, onClick = { actions.answer(false) }, modifier = each) {
                    GradeLabel("×", "Wrong")
                }
                GradeButton(right = true, onClick = { actions.answer(true) }, modifier = each) {
                    GradeLabel("○", "Right")
                }
            } else {
                SecondaryButton(onClick = actions.reveal, modifier = showAnswer) {
                    Text("Show answer", fontSize = 18.sp, textAlign = TextAlign.Center)
                }
            }
        }

        // At large text the card gives up the air around the question, so it and the answer both fit (#1571).
        val large = largeText()
        val cardShape = MaterialTheme.shapes.large
        Row(Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 20.dp, end = if (buttonsBeside) 0.dp else 20.dp, top = 12.dp, bottom = if (buttonsBeside) 20.dp else 12.dp)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                    // Only until the answer shows: a clickable card is read as one lump, its word after the rest.
                    .then(
                        if (revealed) Modifier
                        else Modifier.clickable(interactionSource = noRipple, indication = null, onClickLabel = "Show answer", onClick = actions.reveal),
                    ),
            ) {
                CardTopper(if (production) "English → Japanese" else "Japanese → English", production)
                // The side you're asked about: the word, or for English → Japanese its meaning.
                val question: @Composable (Dp) -> Unit = { minHeight ->
                    // A node of its own for each card, so the next one takes focus even where this one still has it (Undo).
                    key(state.current.card.id) {
                        if (production) {
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = minHeight).then(if (revealed) Modifier else Modifier.asked(state.current.card.id, actions.reveal)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CardMeaning(word, large = true)
                                    // The first one ever, once (#1329): what these cards ask.
                                    if (state.productionIntro && !revealed) Text(
                                        "Now the other way: recall the Japanese, then check.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
                                    )
                                }
                            }
                        } else {
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = minHeight),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    // The same room on the left as the speaker takes on the right, so the word stays where the front had it.
                                    if (speakerBeside) Spacer(Modifier.width(SpeakerRoom))
                                    val tappable = face.showsKanji && state.current.furigana != FuriganaMode.OFF
                                    if (revealed) {
                                        AnswerWord(state.current.card.id) { WordFace(face, showFurigana = true, asVerb = state.current.asVerb, romaji = state.current.face, onCard = true) }
                                    } else {
                                        Box(
                                            modifier = if (!tappable) Modifier.asked(state.current.card.id, actions.reveal) else Modifier.takesFocus(state.current.card.id).clickable(
                                                interactionSource = noRipple,
                                                indication = null,
                                                onClickLabel = if (state.furiganaVisible) "Hide reading" else "Show reading",
                                                role = Role.Button,
                                                onClick = actions.toggleFurigana,
                                            ),
                                        ) {
                                            WordFace(face, showFurigana = state.furiganaVisible, asVerb = state.current.asVerb, otherSpelling = false, romaji = state.current.face, onCard = true)
                                        }
                                    }
                                    if (speakerBeside) SayButton(Modifier.padding(start = 8.dp, bottom = 14.dp), sayLabel, say)
                                }
                                CardRomaji(state.current, revealed)
                                // A newcomer doesn't know to say the meaning, then tap; only the first days, and not over the first card's own line.
                                if (!revealed && state.askMeaning && !state.reviewIntro) Text(
                                    ASK_MEANING_LINE,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                if (!revealed && face.showsKanji && state.current.furigana == FuriganaMode.HIDDEN) {
                                    Text(
                                        "Tap the word for its reading",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                // A card of its own starts at the top, wherever the last one was scrolled to.
                // Saved, so turning the phone doesn't lose the place.
                val scroll = rememberSaveable(state.current.card.id, saver = ScrollState.Saver) { ScrollState(0) }
                val answer: @Composable ColumnScope.() -> Unit = {
                    ScrolledIntoView(state.current.card.id) {
                        if (production) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                                if (speakerBeside) Spacer(Modifier.width(SpeakerRoom))
                                AnswerWord(state.current.card.id) { WordFace(face, showFurigana = true, asVerb = state.current.asVerb, romaji = state.current.face, onCard = true) }
                                if (speakerBeside) SayButton(Modifier.padding(start = 8.dp, bottom = 14.dp), sayLabel, say)
                            }
                            CardRomaji(state.current, revealed = true)
                        } else {
                            CardMeaning(word, large = false)
                        }
                    }
                    // Mastery 0 says nothing yet; the bar shows once the word has some.
                    if (state.current.mastery > 0) Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Mastery", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MasteryBar(state.current.mastery, Modifier.weight(1f), masteryColor(state.current.mastery))
                        Text("${state.current.mastery} of 100", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    // Why the number fell, the day a Wrong took it down (#2075): it waits there until the word's back up.
                    state.missedLine?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                    // The word's page; Back comes back to this card.
                    TextButton(onClick = { actions.openWord(word.id) }, modifier = Modifier.align(Alignment.End)) {
                        Text("Full entry →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.saidPlainly("Full entry →"))
                    }
                }
                val rule = MaterialTheme.colorScheme.onSurface

                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val tall = maxHeight
                    if (maxWidth > maxHeight * 2) {
                        // A phone on its side leaves too little height for the answer under the word, so it goes beside it (#461).
                        Row(
                            Modifier.scrollWithFade(scroll, slack = 12.dp).heightIn(min = tall).padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Each side is read through before the next, or the meaning, sitting higher, comes before the word (#673).
                            Box(Modifier.weight(1f).semantics { isTraversalGroup = true }) { question(0.dp) }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .semantics { isTraversalGroup = true }
                                    .padding(start = 24.dp)
                                    .drawBehind { if (revealed) drawLine(rule, Offset.Zero, Offset(0f, size.height), 1.dp.toPx()) }
                                    .padding(start = 24.dp),
                            ) {
                                if (revealed) answer()
                            }
                            Column(Modifier.align(Alignment.Top).padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                                LevelSeal(levelLabel(word.jlpt), tilted = true)
                                if (revealed && !speakerBeside) SayButton(Modifier.padding(top = 8.dp), sayLabel, say)
                            }
                        }
                    } else {
                        Column(Modifier.scrollWithFade(scroll, slack = 24.dp).padding(24.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (revealed && !speakerBeside) SayButton(label = sayLabel, onClick = say)
                                Spacer(Modifier.weight(1f))
                                LevelSeal(levelLabel(word.jlpt), tilted = true)
                            }
                            question(if (large) 0.dp else if (production) 160.dp else 200.dp)
                            if (revealed) {
                                HorizontalDivider(Modifier.padding(vertical = if (large) 12.dp else 20.dp), color = rule)
                                answer()
                            }
                        }
                    }
                }
            }

            if (buttonsBeside) {
                Column(
                    Modifier.width(168.dp).fillMaxHeight().padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
                ) {
                    // Show answer fills the column, so the tap that flips the card isn't over Right.
                    buttons(Modifier.fillMaxWidth().heightIn(min = 72.dp), Modifier.fillMaxWidth().weight(1f))
                }
            }
        }

        if (!buttonsBeside) Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            buttons(Modifier.weight(1f).heightIn(min = 72.dp), Modifier.weight(1f).heightIn(min = 72.dp))
        }
    }
}

/**
 * Faint, under a Japanese → English front in the first study days (W4). It names the button, as tapping the word
 * toggles its reading. No-break spaces keep "Then tap Show answer." whole, so a wrap at large text leaves no word alone.
 */
internal const val ASK_MEANING_LINE = "What does it mean? Then\u00A0tap\u00A0Show\u00A0answer."

/** The first card ever's line under the header (#1863). */
internal const val REVIEW_INTRO_FRONT = "Think of the meaning, then tap Show answer."

/** The same card's line once the answer shows. */
internal const val REVIEW_INTRO_BACK = "Say honestly whether you knew it."

/**
 * The word on the answer side, which takes focus as the answer shows. Show answer gives way to Wrong
 * where it was, and a screen reader would be left to land there or at the top, with the answer unread
 * (#673). The focus is asked for here, beside its node, since the card's contents are composed later
 * than the screen (BoxWithConstraints).
 */
@Composable
private fun AnswerWord(cardId: Long, content: @Composable () -> Unit) {
    Box(Modifier.takesFocus(cardId)) { content() }
}

/**
 * The answer's first part (the meaning, or for English → Japanese the word), which the card scrolls to as
 * it appears when it's past the card's foot, as at large text or on a short phone: the reading above
 * would pass for the answer, with nothing to say there's more (#1571). It scrolls no further than that
 * takes, so as much of the question as fits stays in view. Once a card: after that the place is the learner's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScrolledIntoView(cardId: Long, content: @Composable ColumnScope.() -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scrolled by rememberSaveable(cardId) { mutableStateOf(false) }
    // Room under it for the fade over a card with more below.
    val under = with(LocalDensity.current) { 28.dp.toPx() }
    val measured = size != IntSize.Zero
    LaunchedEffect(cardId, measured) {
        if (measured && !scrolled) {
            requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + under))
            scrolled = true
        }
    }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester).onSizeChanged { size = it }, content = content)
}

/**
 * The question on a card's front, which takes focus as the card comes up, so it's read first and not
 * Close (#1151). It stands apart from the card around it, so it keeps the card's double tap.
 */
@Composable
private fun Modifier.asked(cardId: Long, reveal: () -> Unit): Modifier =
    takesFocus(cardId).semantics { onClick("Show answer") { reveal(); true } }

/**
 * Whether a grade tap at [at] counts, on a card whose answer showed at [revealedAt]: not before the
 * answer shows, nor within FLIP_GAP of it, since Show answer sits where Right comes up and a double
 * tap would otherwise grade the card without a decision.
 */
internal fun gradeTapCounts(revealedAt: Long?, at: Long): Boolean = revealedAt != null && at - revealedAt >= FLIP_GAP

private const val FLIP_GAP = 300L

/**
 * The word's reading in romaji, for kana you're still learning, on the answer. The front never has it:
 * there, romaji goes over only the kana not practised yet ([ReviewCard.face], #1172), and the line keeps
 * its room so the word doesn't move when the answer shows.
 */
@Composable
private fun CardRomaji(card: ReviewCard, revealed: Boolean) {
    // Where the row over the word is already all romaji, the line says the kana reading instead (#1326).
    val romaji = card.answerReading ?: return
    Text(
        romaji,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            .then(if (revealed) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
    )
}

@Composable
private fun GradeLabel(mark: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // For the eyes only: a screen reader would say "multiplication sign" before "Wrong".
        Text(mark, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, modifier = Modifier.clearAndSetSemantics {})
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** The band across the top of a review card: indigo when you answer in English, vermilion when you answer in Japanese. */
@Composable
private fun CardTopper(label: String, production: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = if (production) colors.onPrimary else colors.onSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (production) colors.primary else colors.secondary)
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .saidPlainly(label),
    )
}

/**
 * A card's word, with furigana; [asVerb] adds a quieter (する) after a noun you've met as a verb ([WordSuffix.SURU], #808).
 * A word usually written in kana says "sometimes written 何処" under it, unless [otherSpelling] is off: a card's front leaves it
 * out, as in week one it read as one more thing to learn (#1116), but keeps its room so the word doesn't move on reveal.
 * [romaji] is the word cut for romaji over the kana not practised yet ([ReviewCard.face]), drawn in place of its spelling.
 * [onCard], a review card's, the word and its furigana don't grow with the phone's text size: they're the biggest thing
 * there already, and the answer needs the room (#1571, as lessons cap their Japanese, #1100).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordFace(word: Word, showFurigana: Boolean, asVerb: Boolean = false, otherSpelling: Boolean = true, romaji: List<Pair<FuriganaSegment, String?>>? = null, onCard: Boolean = false) {
    val suffix = WordSuffix.SURU.takeIf { asVerb }
    // The (する) is left out: it's smaller, and the word keeps its size.
    val length = word.display.length
    val size = when {
        length <= 4 -> 60.sp
        length <= 6 -> 48.sp
        length <= 8 -> 38.sp
        else -> 30.sp
    }
    val segments = word.furigana
    val density = LocalDensity.current
    val headword = if (onCard && density.fontScale > 1f) Density(density.density, 1f) else density
    if (word.showsKanji && segments != null) {
        CompositionLocalProvider(LocalDensity provides headword) {
            FuriganaText(romaji?.map { it.first } ?: segments, showFurigana, fontSize = size, suffix = suffix, romaji = romaji?.map { it.second })
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalDensity provides headword) {
                if (romaji != null) {
                    // Its unpractised kana with romaji over them, in the reading row a kanji word has.
                    FuriganaText(romaji.map { it.first }, showFurigana, fontSize = size, suffix = suffix, romaji = romaji.map { it.second })
                } else {
                    // Keep the same height as a word with a reading row.
                    val ruby = size * RUBY_SCALE
                    Text(" ", fontSize = ruby, lineHeight = ruby * 1.15f, modifier = Modifier.clearAndSetSemantics {})
                    // Flowed, so a (する) that doesn't fit goes under the word, not inside it.
                    FlowRow(Modifier.japaneseSpeech(word.kana + suffix?.spoken.orEmpty()), horizontalArrangement = Arrangement.Center) {
                        Text(word.kana, fontSize = size, lineHeight = size * 1.2f, fontFamily = Gothic, fontWeight = FontWeight.Bold, softWrap = false, modifier = Modifier.alignByBaseline())
                        if (suffix != null) SuffixText(suffix, size, Modifier.alignByBaseline())
                    }
                }
            }
            if (word.usuallyKana && word.kanji != null) {
                // Usually written in kana, but the kanji spelling turns up too.
                Text(
                    wholeNames("sometimes written ${word.kanji}"), // the kanji never split over two lines at large text
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                        .then(if (otherSpelling) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}),
                )
            }
        }
    }
}

/** Numbers for numbered meanings, in digits a beginner can read. */
internal fun numeral(i: Int) = "${i + 1}"

/**
 * A card's meaning: only the sense the stories teach (else the first), so the card stays about one thing,
 * and only its first few glosses (#608); the word's page has the rest. As an English → Japanese [question]
 * it keeps its notes, which tell close words apart; beside the Japanese it drops them. A gloss a chapter
 * pins shows as pinned, either way (#768).
 */
internal fun cardGloss(word: Word, question: Boolean = false): String? =
    word.briefGloss(keepNotes = question).ifEmpty { null }

/** The meaning on a card: [large] as an English → Japanese card's question, else under the word on its back. */
@Composable
private fun CardMeaning(word: Word, large: Boolean) {
    val gloss = cardGloss(word, question = large) ?: return
    if (large) {
        Text(gloss, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    } else {
        // A pronoun's note (#882) goes on the quiet line under the meaning, so "I; me" leads.
        val note = word.meanings.shownNote
        if (note != null) MeaningLine(null, note.shown, note.note) else MeaningLine(null, gloss)
    }
}

@Composable
internal fun MeaningLine(numeral: String?, text: String, info: String? = null, compact: Boolean = false, label: String? = null) {
    // Compact for the story reader's pane, where space is short.
    val size = if (compact) 16.sp else 19.sp
    Row {
        if (numeral != null) {
            Text(
                numeral,
                fontFamily = Gothic,
                fontWeight = FontWeight.Bold,
                fontSize = size,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Room for two digits however large they are: a verb like する has over ten senses.
                modifier = Modifier.width(with(LocalDensity.current) { maxOf(if (compact) 24.dp else 30.dp, size.toDp() * 1.5f) }),
            )
        }
        Column(Modifier.weight(1f)) {
            // A label ("Here:") goes before the text, in the numerals' bold, quieter ink.
            val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
            val shown = if (label == null) AnnotatedString(text) else buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = labelColor)) { append(label) }
                append(" ")
                append(text)
            }
            Text(shown, fontSize = size, lineHeight = if (compact) 21.sp else 26.sp)
            if (info != null) {
                Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ------------------------------------------------------------------ waiting and done

@Composable
private fun WaitingScreen(state: Screen.Waiting, vm: AppViewModel) {
    LaunchedEffect(state.dueAt) {
        delay((state.dueAt - System.currentTimeMillis()).coerceAtLeast(0) + 500)
        vm.refresh()
    }
    WaitContent(state.dueAt, state.counts.learning, vm::goHome, if (state.canUndo) vm::undoLast else null, waitTally(state.summary))
}

/**
 * [onUndo]: the last answer can still be taken back, as on the card (#1295: a slip on the last card lands here).
 * [tally]: the day so far ([waitTally]).
 */
@Composable
internal fun WaitContent(dueAt: Long, waiting: Int, onDone: () -> Unit, onUndo: (() -> Unit)? = null, tally: List<String> = emptyList()) {
    // The title counts down while you stay, and a line under it fills to the card, so staying is plainly the way to it (#1950).
    // Saved, so a rotation doesn't refill the line from empty while the title goes on counting.
    val start = rememberSaveable(dueAt) { System.currentTimeMillis() }
    val now by produceState(start, dueAt) {
        while (value < dueAt) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    val title = waitTitle(dueAt - now)
    val filled = if (dueAt <= start) 1f else ((now - start).toFloat() / (dueAt - start)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize()) {
        if (onUndo != null) {
            // Where the card's Undo was, so the same tap finds it.
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                WashiIconButton(WashiIcons.Undo, "Undo", onUndo)
            }
        }
        WaitBody(title, filled, waiting, tally, onDone, Modifier.weight(1f))
    }
}

@Composable
private fun WaitBody(title: String, filled: Float, waiting: Int, tally: List<String>, onDone: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        // The wait running down; the title says it in words, so TalkBack skips it.
        Box(Modifier.widthIn(max = 240.dp).fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.surfaceVariant).clearAndSetSemantics {}) {
            Box(Modifier.fillMaxWidth(filled).fillMaxHeight().background(MaterialTheme.colorScheme.onSurfaceVariant))
        }
        Text(
            waitLine(waiting),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        for (line in tally) Text(line, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        // What staying brings is said above; what leaving does goes with the button that leaves.
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PrimaryButton(onClick = onDone, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 56.dp)) { Text("Done for now", fontSize = 18.sp) }
            Text(waitLeaveLine(waiting), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/**
 * What the wait screen shows when only cards still in their learning steps are left (#878):
 * how long until the first comes back, rounded up so it never says 0.
 */
internal fun waitTitle(millisLeft: Long): String {
    val minutes = (millisLeft / 60_000 + 1).coerceAtLeast(1)
    return when {
        minutes == 1L -> "Next card in about 1 minute"
        minutes < 60 -> "Next card in about $minutes minutes"
        else -> {
            val hours = (minutes + 30) / 60
            if (hours == 1L) "Next card in about 1 hour" else "Next card in about $hours hours"
        }
    }
}

/** Says what staying brings: the cards this sitting has left come back then, here (#1950). */
internal fun waitLine(waiting: Int): String =
    if (waiting == 1) "1 card from this sitting comes back for another look then. Everything else is done for now."
    else "$waiting cards from this sitting come back for another look then. Everything else is done for now."

/** Under "Done for now", what leaving does: a learning card comes due on its own and is counted in your reviews then (#1359). */
internal fun waitLeaveLine(waiting: Int): String =
    if (waiting == 1) "If you leave, it'll be waiting in Review." else "If you leave, they'll be waiting in Review."

/** What the done screen says of the day, on the wait screen too, as you may leave from there (#1452). */
internal fun waitTally(summary: Summary): List<String> = listOfNotNull(
    kanaCheckLine(summary.kana),
    if (summary.reviewedToday > 0) doneAnswersLine(summary.reviewedToday, summary.correctToday) else null,
)

/** The speaker beside a card's word, with its gap: 8dp, then the 36dp button. */
private val SpeakerRoom = 44.dp

/**
 * "Done for today", or "Done for now" while the kana brought in today still have their quick check to
 * come (#301): the day isn't over, and [kanaCheckLine] says when.
 */
internal fun doneTitle(kana: KanaCounts?): String = if ((kana?.later ?: 0) > 0) "Done for now" else "Done for today"

/**
 * [doneTitle], but "Nothing due yet" on a day with nothing answered: there's nothing to have finished (#1188). "Done
 * for now" while Home still has a chapter for today ([readsOn], #1883): the cards are done, the day isn't.
 */
internal fun reviewDoneTitle(summary: Summary, carriedOver: Boolean = false, readsOn: Boolean = false): String = when {
    // Past the day's time a chapter's been read and the day is full, answered or not (#1761).
    summary.nothingDueYet && !carriedOver -> "Nothing due yet"
    // Learning cards still to come back today, as one a sitting left for later does (#1291, #1717): the day isn't done,
    // as with a kana check to come. Past the day's time they keep for tomorrow ([carriedOver], #1720).
    summary.learningAhead.total > 0 && !carriedOver -> "Done for now"
    readsOn && !carriedOver -> "Done for now"
    else -> doneTitle(summary.kana)
}

/**
 * The Review tab's line under its done title: what's left, as Home's Good for today and a sitting's done screen say it
 * ([Pace.leftLine], #1887): past the day's time every card left keeping for tomorrow, "28 cards keep for tomorrow." (#1761);
 * short of it, the learning cards that come back later today (#1717); and any reviews past today's limit (#1889).
 */
internal fun reviewTabLeftLine(pace: Pace): String? = pace.leftLine?.let { "$it." }

/**
 * The lines under the Review tab's done title: learning cards due later today, which come back here then (#1717), or
 * past the day's time every card left keeping for tomorrow, counted as Home's Good for today counts them (#1720,
 * #1761); today's [answered] tally; and a chapter left part way ([waiting]), whose words come here once it's finished,
 * as Home says too. The next kana check is the Kana section's, with its time (#1856), unless that section is giving a count (kana due now).
 */
internal fun reviewTabDoneLines(summary: Summary, pace: Pace, answered: String?, waiting: Candidate<ChapterEntry>?): List<String> = listOfNotNull(
    reviewTabLeftLine(pace),
    answered,
    waiting?.let { "Finish ${shortName(it.item)} to add its " + if (it.newWords == 1) "new word" else "${it.newWords} new words" },
    // The Kana row gives the checks due now, so the later check's time is only here (past the day's time).
    summary.kana?.takeIf { kanaCardCount(it) != null }?.let { kanaCheckLine(it) },
)

/** "A quick kana check at 1:10 PM", in the phone's time format, while one is still to come today. */
internal fun kanaCheckLine(kana: KanaCounts?): String? = kanaCheckLine(kana?.laterAt)

/** [kanaCheckLine] for a check due at [at]: the one way every screen gives the next check (#1776). */
internal fun kanaCheckLine(at: Long?): String? = at?.let {
    "A quick kana check at " + Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
}

/**
 * The Study ahead button, sized by the [cards] it pulls in (#1851): "Study ahead · 22 of tomorrow's cards", or once
 * you're [daysAhead] already, the next day's, "Study ahead · 18 more cards".
 */
internal fun studyAheadLabel(cards: Int, daysAhead: Int): String =
    "Study ahead · " + when {
        daysAhead > 0 -> if (cards == 1) "1 more card" else "$cards more cards"
        else -> "$cards of tomorrow's cards"
    }

/**
 * The line under it: it's optional, what it does, naming English → Japanese cards only when it would bring some in
 * (#606), and how far ahead you are (#1851).
 */
internal fun studyAheadLine(production: Boolean, daysAhead: Int): String = buildString {
    append("Optional. Brings ")
    append(if (daysAhead > 0) "later reviews" else "tomorrow's reviews")
    append(" forward")
    append(if (production) ", with any English → Japanese cards waiting." else ".")
    if (daysAhead == 1) append(" You're 1 day ahead.")
    if (daysAhead > 1) append(" You're $daysAhead days ahead.")
}

/** "1 answer today, 100% right", under the done screen's title. */
internal fun doneAnswersLine(answers: Int, correct: Int): String =
    "${if (answers == 1) "1 answer" else "$answers answers"} today, ${100 * correct / answers}% right"

@Composable
internal fun DoneScreen(
    summary: Summary,
    moreProduction: Boolean,
    firstKnown: String?,
    onStudyMore: () -> Unit,
    onHome: () -> Unit,
    carriedOver: Boolean = false,
    readOn: ChapterEntry? = null,
    onRead: () -> Unit = {},
    /** What's left ([Pace.leftLine]), closed with a full stop. */
    left: String? = null,
    /** Keep reviewing past today's limit or Study ahead ([Pace.wayOn], #1896, #1926). */
    wayOn: WayOn,
    onPastLimit: () -> Unit = {},
    /** Why the reviews past today's limit fell ([Pace.readCreditLine], #1951), with what to do once it's drawn. */
    creditLine: String? = null,
    onCreditSeen: () -> Unit = {},
) {
    Column(
        // Scrolls where large text doesn't fit.
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!summary.nothingDueYet) {
            Box(
                Modifier.size(88.dp).border(3.dp, MaterialTheme.colorScheme.primary, WashiShape).doneSeal(),
                contentAlignment = Alignment.Center,
            ) {
                Text("済", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 52.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(reviewDoneTitle(summary, carriedOver, readsOn = readOn != null), style = MaterialTheme.typography.headlineMedium)
        // Right under the title, as it's the news on the one day it shows (#1637).
        firstKnown?.let { line ->
            Text(
                wholeNames(line),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.washi.verdigris,
                textAlign = TextAlign.Center,
                // Read as written, without the joiners that hold its words together.
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(line) },
            )
        }
        kanaCheckLine(summary.kana)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
        // What's left, a card this sitting left for later among it, in the Review tab's and Home's words ([Pace.leftLine], #1725, #1887).
        left?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        ReadCreditNote(creditLine, onCreditSeen)
        if (summary.reviewedToday > 0) {
            Text(
                doneAnswersLine(summary.reviewedToday, summary.correctToday),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (readOn != null) {
            // Home still has a chapter for today, so the way on is to read it, as Home's card and the Review tab say (#1883).
            PrimaryButton(onClick = onRead, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(DONE_MAIN)) {
                Text(reviewTabDoneButton(null, sentenceName(readOn)), fontSize = 18.sp, textAlign = TextAlign.Center)
            }
        } else {
            // The screen says to stop, so leaving is the main button and carrying on the quieter one (#606).
            PrimaryButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(DONE_MAIN)) { Text("Home", fontSize = 18.sp) }
        }
        // Sized and optional, as on the Review tab (#1851); with nothing to pull in, not offered.
        // The reviews past today's limit come before any of tomorrow's (#1896).
        WayOnButton(wayOn, summary, summary.studyAhead?.copy(production = moreProduction), onPastLimit, onStudyMore)
        if (readOn != null) {
            TextButton(onClick = onHome) { Text("Home", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/**
 * A sitting ended at the day's time (#1412): Good for today under the 済, the reason and what keeps for tomorrow, the
 * day's tally, then Home and, quieter, Keep reviewing, as the finish page offers its stop (#1531). The buttons stay at
 * the foot and the rest scrolls above them, so at large text they're on the first screen as a finish page's main button
 * is (#1495). The card's Undo stays at the top right while the answer that crossed the day's time can be taken back (#1295).
 */
@Composable
internal fun DayEndScreen(state: Screen.DayEnd, onKeepReviewing: () -> Unit, onHome: () -> Unit, onUndo: (() -> Unit)? = null, onCreditSeen: () -> Unit = {}) {
    val large = LocalDensity.current.fontScale >= 1.3f
    Column(Modifier.fillMaxSize()) {
        if (onUndo != null) {
            // Where the card's Undo was, so the same tap finds it.
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                WashiIconButton(WashiIcons.Undo, "Undo", onUndo)
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Smaller at large text, so the reason isn't pushed off the first screen.
            val seal = if (large) 56.dp else 88.dp
            Box(
                Modifier.size(seal).border(3.dp, MaterialTheme.colorScheme.primary, WashiShape).doneSeal(),
                contentAlignment = Alignment.Center,
            ) {
                Text("済", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = if (large) 26.sp else 52.sp, color = MaterialTheme.colorScheme.primary)
            }
            // It takes the place of the card that was focused, so TalkBack moves here, not to where Right was (#1151).
            Text(GOOD_FOR_TODAY, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.takesFocus().semantics { heading() })
            state.firstKnown?.let { line ->
                Text(
                    wholeNames(line),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.washi.verdigris,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(line) },
                )
            }
            Text(state.line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            ReadCreditNote(state.creditLine, onCreditSeen)
            for (line in waitTally(state.summary)) Text(line, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrimaryButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Home", fontSize = 18.sp) }
            if (state.left > 0) {
                SecondaryButton(onClick = onKeepReviewing, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(KEEP_REVIEWING, fontSize = 18.sp) }
            }
        }
    }
}

/** What a screen reader says for Coming up's bars: "Tuesday 12, Wednesday 0, …", from tomorrow (#1154). */
internal fun comingUpSaid(days: List<Int>, today: Long): String = days.withIndex().joinToString(", ") { (i, n) ->
    "${LocalDate.ofEpochDay(today + 1 + i).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)} $n"
}

/**
 * Cards each of the next seven days opens with, new ones too (#752), as bars under their weekdays.
 * Headed as word reviews, since kana checks aren't counted (#1197).
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ComingUp(days: List<Int>, today: Long) {
    val verdigris = MaterialTheme.washi.verdigris
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val max = days.maxOrNull()?.coerceAtLeast(1) ?: 1
    // Whole or not at all at the Review tab's foot: its bars were cut in half there, with no days under them, the
    // heading alone over them (newcomer pass 3).
    Column(Modifier.wholeAtFold(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The totals go under the heading when large text leaves no room beside it.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel("Word reviews coming\u00A0up", Modifier.align(Alignment.CenterVertically).padding(end = 8.dp).wholeAtFold())
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = verdigris, fontWeight = FontWeight.Bold)) { append("${days.firstOrNull() ?: 0}") }
                    append(heldDots(" tomorrow · ${days.sum()} in 7 days"))
                },
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                modifier = Modifier.align(Alignment.CenterVertically).wholeAtFold(),
            )
        }
        val said = comingUpSaid(days, today)
        Column(Modifier.clearAndSetSemantics { contentDescription = said }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (n in days) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        // A hairline for an empty day, so it still shows where it is.
                        val bar = if (n == 0) Modifier.height(2.dp) else Modifier.fillMaxHeight(n / max.toFloat())
                        Box(bar.fillMaxWidth().background(if (n == 0) MaterialTheme.colorScheme.outlineVariant else verdigris, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().wholeAtFold(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                days.indices.forEach { i ->
                    Text(
                        LocalDate.ofEpochDay(today + 1 + i).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH),
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
