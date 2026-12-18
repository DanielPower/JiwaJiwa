package ca.danielpower.jstudy.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.FeedbackContext
import ca.danielpower.jstudy.core.chapterHeading
import ca.danielpower.jstudy.core.ChapterArt
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.inSentence
import ca.danielpower.jstudy.core.topicLabel
import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.afterLesson
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.lessonsThen
import ca.danielpower.jstudy.core.lockReason
import ca.danielpower.jstudy.core.romajiPieces
import ca.danielpower.jstudy.core.WordsWait
import ca.danielpower.jstudy.core.waitsLine
import ca.danielpower.jstudy.core.wordsWaitedFor
import ca.danielpower.jstudy.core.KanaFirst
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.Recent
import ca.danielpower.jstudy.core.RubyBox
import ca.danielpower.jstudy.core.RubyFit
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.WordFit
import ca.danielpower.jstudy.core.box
import ca.danielpower.jstudy.core.drawsRuby
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.Streak
import ca.danielpower.jstudy.core.StopButton
import ca.danielpower.jstudy.core.StopReason
import ca.danielpower.jstudy.core.FULL_DAY_STUDY
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordDay
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.reviewCards
import ca.danielpower.jstudy.core.aboutMinutes
import ca.danielpower.jstudy.core.kanaThenCards
import ca.danielpower.jstudy.core.overLimitCount
import ca.danielpower.jstudy.core.newWordCount
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.Dashboard
import ca.danielpower.jstudy.data.RecentItem
import ca.danielpower.jstudy.data.WarmUpsDone
import ca.danielpower.jstudy.data.Returning
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.core.SeriesEntry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayNameStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import ca.danielpower.jstudy.core.startReason
import ca.danielpower.jstudy.core.warmUpKana

/**
 * Home: what to do next, then how far you've come. The next step is one
 * card with a quieter second option under it; below it the week's streak,
 * the words graph, and the words and grammar met this week. The sections
 * spread out to fill the screen, within limits, before it has to scroll.
 */
@Composable
fun HomeScreen(d: Dashboard, vm: AppViewModel) {
    // At least a screen tall, so the sections can spread out to fill it; past that it scrolls.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = FillSpacing(min = 18.dp, max = 36.dp),
        ) {
            HomeHeader(d.today, vm::openSettings) { ReportButton(vm) { FeedbackContext(screen = "Home") } }
            NextCard(d, vm)
            StreakWeek(d.activeDays, d.streak, d.today)
            WordsSection(d.words, d.waiting, d.afterWarmUps?.let { firstStory(it.chapter) }, studied = d.activeDays.isNotEmpty(), kana = d.kanaSoFar)
            // The version keeps close to Recent rather than taking a gap of its own.
            Column {
                RecentSection(d, vm)
                VersionLine()
            }
        }
    }
}

/** The installed build's version, small at the foot of Home. */
@Composable
private fun VersionLine() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName } ?: return
    Text(
        "v$version",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    )
}

/**
 * Even gaps between items that grow to fill the column, from [min] up to
 * [max]. The column asks for [min] gaps, so when that doesn't fit the screen
 * it scrolls; past [max] the leftover space goes to the bottom.
 */
private class FillSpacing(private val min: Dp, private val max: Dp) : Arrangement.Vertical {
    override val spacing = min

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        val free = totalSize - sizes.sum()
        val gap = if (sizes.size < 2) 0 else (free / (sizes.size - 1)).coerceIn(min.roundToPx(), max.roundToPx())
        var y = 0
        sizes.forEachIndexed { i, size ->
            outPositions[i] = y
            y += size + gap
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun HomeHeader(today: Long, onSettings: () -> Unit, report: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The seal grows with its character, so large text isn't cut off by it.
        val seal = with(LocalDensity.current) { maxOf(36.dp, 22.sp.toDp() * 1.35f) }
        Box(
            // Decoration: unnamed, a screen reader would land on it and say "学" (#1154).
            Modifier.size(seal).background(MaterialTheme.colorScheme.primary, WashiShape).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text("学", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        // The date sits at the far end, or under the name when large text leaves no room beside it.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Jiwa Jiwa",
                fontFamily = Gothic,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 12.dp),
            )
            Text(
                homeDate(LocalDate.ofEpochDay(today), LocalConfiguration.current.locales[0]),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        // Settings are rarely needed, so they're a gear here rather than a tab; "Report a problem" is beside it (#2098).
        Row(Modifier.padding(start = 4.dp)) {
            report()
            WashiIconButton(WashiIcons.Settings, "Settings", onSettings)
        }
    }
}

// ------------------------------------------------------------------ next step

/** What the next-step card says, and what tapping it and its second line do. */
internal class NextContent(
    val tag: String,
    val tagColor: Color,
    val title: String,
    val sub: String,
    /** Null for a card with nothing to do, which shows a 済 stamp instead of an arrow. */
    val onClick: (() -> Unit)?,
    val alt: String? = null,
    val onAlt: () -> Unit = {},
    /** How far through a chapter you left part way, from 0 to 1, shown as a bar along the card's foot. */
    val progress: Float? = null,
    /** What TalkBack says tapping the card does, when "Double tap to activate" wouldn't say enough. */
    val clickLabel: String? = null,
    /** Kana to put romaji over in [title], for a title that names Japanese. */
    val unreadKana: Set<String> = emptySet(),
    /** Who the story is about, under the card's lines, when it offers the story's first chapter (#1286). */
    val premise: String? = null,
    /** The easy read the line under the card names, at the day's stop (#1634), over [alt]; [onTimeLeft] opens it. */
    val timeLeft: String? = null,
    /** Whether [timeLeft] names a one-chapter story, said as "The story “Day Off”" ([timeLeftLine]). */
    val timeLeftStory: Boolean = false,
    val onTimeLeft: () -> Unit = {},
    /**
     * Under Good for today once the day's time is used with cards left ([doneKeepLine], #1802): reviewing more, the
     * quieter way on, as every way into reviews then is Keep reviewing; [onKeep] starts it.
     */
    val keep: String? = null,
    val onKeep: () -> Unit = {},
    /** Past the day's time, a short easy read as a plain "or" line over [keep] ([shortReadLine], #1882); [onShortRead] opens it. */
    val shortRead: String? = null,
    val onShortRead: () -> Unit = {},
    /** Under Good for today, the line that opens what the finish page's button does ([doneWay], #1967). */
    val doneWay: DoneOr? = null,
    /** The chapter's picture, at the card's left at text size 1.0, where it offers a chapter to read (#2187). */
    val art: String? = null,
    /** The chapter's scene, under the card's lines where there's no [premise]; at text size 1.0 only (#2187). */
    val description: String? = null,
)

/** This card with [chapter]'s picture and scene (#2187, docs/art "Home's next-step card"). */
internal fun NextContent.withScene(chapter: Chapter) = NextContent(
    tag, tagColor, title, sub, onClick, alt, onAlt,
    progress = progress, clickLabel = clickLabel, unreadKana = unreadKana, premise = premise, timeLeft = timeLeft, timeLeftStory = timeLeftStory, onTimeLeft = onTimeLeft,
    keep = keep, onKeep = onKeep, shortRead = shortRead, onShortRead = onShortRead, doneWay = doneWay,
    art = ChapterArt.chapter(chapter), description = chapter.description.ifEmpty { null },
)

/**
 * The kana practice leading the card, if any: while kana are due, practising them comes first, with the
 * reviews or story on the "or" line. Not before a warm-up that opens with its own practice ([warmUpPractice]):
 * that sitting asks the checks due first, then its row, so the card names both in that order instead
 * ([checksThenWarmUp], #1171). A warm-up whose row is practised already, or one left part way, opens straight
 * on its lines, so checks due lead as before a chapter (#842), though new kana alone don't. Once the day's
 * warm-ups are done, an evening's check leads (#1147).
 */
internal fun kanaLeading(next: NextUp<ChapterEntry>, kana: KanaCounts?, warmUpsDone: Boolean, warmUpPractice: Boolean): KanaCounts? {
    val due = kana?.takeIf { it.due > 0 } ?: return null
    val warmUp = (next as? NextUp.Read)?.chapter?.item?.warmUp == true && !warmUpsDone
    return when {
        !warmUp -> due
        warmUpPractice -> null
        else -> due.takeIf { it.check > 0 }
    }
}

private fun kanaLeading(d: Dashboard): KanaCounts? = kanaLeading(d.next, d.kana, d.warmUpsDone != null, d.warmUpRow > 0)

/**
 * The card's title for a warm-up whose sitting asks [kana]'s checks before its row: "Kana check, then Warm-up 4",
 * one step in the order it runs, so yesterday's kana are checked before the new ones (#1171). Null otherwise.
 */
internal fun checksThenWarmUp(e: ChapterEntry, kana: KanaCounts?, warmUpPractice: Boolean): String? =
    "Kana check, then ${shortName(e)}".takeIf { e.warmUp && warmUpPractice && (kana?.check ?: 0) > 0 }

/**
 * Under [checksThenWarmUp]'s title: the kana its sitting asks and how long they take, as on the other kana
 * cards (#1226): "15 kana, 5 new · About 4 minutes". The new ones are the warm-up's own [row], which
 * is all the sitting brings in. It takes the story's line's place, so the card is no taller at large text.
 */
internal fun checksThenWarmUpLine(kana: KanaCounts, row: Int, pace: SittingPace = SittingPace.DEFAULT): String =
    // The title says "Kana check", so the checks aren't "to check" again, as on the plain card (W3); the row's new kana aren't in that title.
    kanaTimeLine(kana.copy(new = row, held = 0, sets = 1, awayHeld = 0, awaySets = 0), pace, titled = true, newNamed = false)

/** The kana a sitting asks, then about how long it takes with any [cards] after them, at your own [pace]. */
private fun kanaTimeLine(kana: KanaCounts, pace: SittingPace, cards: Int = 0, due: CardsDue = CardsDue(), titled: Boolean = false, newNamed: Boolean = titled): String {
    return listOfNotNull(kanaCardCount(kana, titled, newNamed), heldMinutes(Suggest.sittingMinutes(kana, cards, pace, due))).joinToString(" · ")
}

/** About how long a sitting takes, held whole as every count with its unit is ([heldCounts]): never "About" with "1 minute" under it (#1813). */
private fun heldMinutes(minutes: Int) = heldCounts(aboutMinutes(minutes))

/**
 * Under the review card's title: about how long the [next] reviews take (#1547), the sitting's answers at your own
 * pace, as the kana card counts them ([SittingPace.minutes]), beside the count they time. Why the card leads, or the
 * reviews past today's limit ([Pace.reviewsOverLimit]), which the time leaves out, go on a line of their own under it:
 * after them on one line, "That's today's new words · About 3 minutes" read as the new words' time, and "22 more past
 * today's limit · About 7 minutes" as the 22's (newcomer pass 2).
 */
internal fun reviewCardLine(next: NextUp.Review<*>, pace: Pace, sittingPace: SittingPace, due: CardsDue): String {
    val later = pace.reviewsOverLimit
    val time = reviewTime(next.due, sittingPace, due)
    val why = when {
        // Past the day's time the title counts the cards ([Pace.keepReviewingLabel]): the line gives the reason alone (#1412).
        pace.keepReviewingLabel != null -> FULL_DAY_STUDY
        !next.backlog -> reviewsLine(pace, next.nextWouldPass, next.reason)
        else -> null
    }
    if (why != null) return "$time\n$why"
    // The cards the sitting takes, the words just read coming due too, as the "or review" line counts them (#1681, #1706).
    // Catching up means something waited past yesterday, so "today" would disagree with the title (UX's days 29-42 pass, W4).
    val count = if (next.catchUp) (if (pace.reviewsLabel.startsWith("1 ")) "${pace.reviewsLabel}, from earlier" else "${pace.reviewsLabel}, some from earlier") else "${pace.reviewsLabel.removeSuffix(" due")} today"
    if (later > 0) return "$count · $time\n${overLimitCount(later)}"
    if (next.catchUp) return "$count · $time"
    return "${pace.reviewsLabel} today · $time"
}

/** About how long [due] reviews take at your own pace, every answer counted, held whole ([heldMinutes]). */
private fun reviewTime(due: Int, sittingPace: SittingPace, cards: CardsDue) = heldMinutes(sittingPace.minutes(null, due, cards))

/**
 * The "or" line's reviews under a chapter that leads: "review 25 due · About 6 minutes", the time as the review card
 * gives it ([reviewCardLine]), so a learner with no kana card in the morning still sees how long they take (#1659), and
 * the count as it does ([reviewCards], #1681).
 * Kana are never in it: while any are due, the kana card leads instead.
 */
internal fun orReviewLine(due: Int, sittingPace: SittingPace, cards: CardsDue, pace: Pace? = null): String? {
    // Past the day's time choosing reviews is keeping on, as every way into them says (#1412).
    val keep = pace?.keepReviewingLabel
    return when {
        due == 0 -> null
        keep != null -> keep.replaceFirstChar { it.lowercase() }
        else -> "review ${reviewCards(due, cards.ahead?.words ?: 0)} · ${reviewTime(due, sittingPace, cards)}"
    }
}

/**
 * Home's card once the day's warm-ups are done (#1147): "Good for today", with a 済 and no button, the next
 * warm-up tomorrow, why today's enough ([warmUpStopLine]), and "or one more warm-up" for anyone who wants it,
 * until today's new kana reach twice the day's allowance (#1198); nothing waits.
 */
internal fun warmUpsDoneContent(done: WarmUpsDone, kana: KanaCounts?, pine: Color, open: () -> Unit): NextContent = NextContent(
    GOOD_FOR_TODAY,
    pine,
    "${storyChapter(done.next)} tomorrow",
    listOfNotNull(
        warmUpStopLine(done.newKana, done.offer.kind),
        // After a break nothing new has come yet, so there are no new kana to check tomorrow (#1247).
        kanaCheckLine(kana)?.let { "$it." } ?: "Today's kana come back tomorrow for a quick check.".takeIf { !done.offer.waits },
    ).joinToString("\n"),
    null,
    stopWayOn(done)?.replaceFirstChar { it.lowercase() },
    open,
)

/**
 * The day's kana stop's quieter way on (#1147): one more warm-up while it's offered (#1198), or past the last
 * warm-up the chapter after them, now (#1597), as a warm-up's end page and the Review tab offer it too.
 */
internal fun stopWayOn(done: WarmUpsDone): String? =
    if (done.next.warmUp) ONE_MORE_WARM_UP.takeIf { done.offer.made } else "Read ${storyChapter(done.next)} now"

/** Home's card while kana lead (#842): one sitting, the kana then [cards] review cards, and a chapter to [read] instead. */
internal class KanaCard(val tag: String, val title: String, val sub: String, val cards: Int, val read: ChapterEntry?, val alt: String?)

/**
 * Home's card while [kana] lead (#842): one sitting with one time, the kana and then the reviews the tap
 * runs ("Kana, then 34 word cards" over "40 kana to check · About 11 minutes", at your own [pace], #927), the kana counted ([kanaCardCount], #1198). The
 * time counts every answer the words take ([due]: a word started yesterday comes back at each learning step, #1114). The
 * "or" line names the chapter to read first instead, with its story ("or read Arrival 9 first"). Once the day's
 * warm-ups are [done], the next one isn't something to read first (#1225): the line is the stop card's "or one
 * more warm-up", with the same caution past the day's allowance and the same ceiling ([KanaOffer], #1198).
 */
internal fun kanaCard(
    kana: KanaCounts,
    first: KanaFirst<ChapterEntry>,
    pace: SittingPace = SittingPace.DEFAULT,
    due: CardsDue = CardsDue(),
    done: WarmUpsDone? = null,
    /** The welcome back's line about the reviews that waited ([Suggest.welcomeBackLine]). */
    welcomeLine: String? = null,
): KanaCard {
    val cards = first.cards
    val read = when (val then = first.then) {
        is NextUp.Read -> then.chapter
        is NextUp.Review -> then.offers
        is NextUp.Done -> then.orRead
        else -> null
    }
    // At the day's stop the chapter it holds back isn't offered to read first: Home had just said it's for tomorrow (#1863).
    // An easy read, which the stop doesn't hold back, still is.
    val stopped = when (val then = first.then) {
        is NextUp.Done -> then.orRead.item == then.tomorrow.item
        is NextUp.Review -> then.reason != null && then.orRead == null
        else -> false
    }
    val verb = if ((first.then as? NextUp.Read)?.kind == ReadKind.CONTINUE) "finish" else "read"
    // A pile of checks isn't quick, and "to check" under a title that says so is said twice (UX's days 15-28 pass, W1).
    // The title says "Kana check, then 3 new" when new kana follow, so the line counts the checks alone (W3).
    val bigCheck = cards == 0 && kana.check > 0 && (kana.new > 0 || kana.thenNew > 0 || kana.check > QUICK_CHECK_MAX)
    return KanaCard(
        when {
            first.welcomeBack -> WELCOME_BACK
            cards > 0 -> "Today's practice"
            else -> "Kana practice"
        },
        when {
            cards > 0 -> kanaThenCards(cards)
            // One new set and no checks: name it, so a hiragana reader isn't left asking which kana (#1327).
            kana.check == 0 && kana.thenNew == 0 -> kana.setName ?: "Kana"
            // Checks alone, named as the time line names them: "A quick kana check at 12:00 PM" (#1863).
            kana.new == 0 && kana.thenNew == 0 -> if (kana.check > QUICK_CHECK_MAX) KANA_CHECK else QUICK_KANA_CHECK
            // Checks, then new kana: "Kana" alone says nothing a newcomer can act on (UX's days 29-42 pass, W3).
            else -> "$KANA_CHECK, then ${kana.new + kana.thenNew} new"
        },
        listOfNotNull(
            // Timed on the cards due: the ones ahead are timed from [due] ([SittingPace.seconds]).
            kanaTimeLine(kana, pace, first.reviews, due, titled = bigCheck),
            done?.offer?.line,
            // Back after a break, the kana then the chapter, and the reviews that waited after it (#1721).
            welcomeLine.takeIf { first.welcomeBack && cards == 0 && first.then is NextUp.Read },
        ).joinToString("\n"),
        cards,
        read?.item?.takeUnless { stopped },
        if (done != null) stopWayOn(done)?.replaceFirstChar { it.lowercase() }
        else read?.item?.takeUnless { stopped }?.let { "$verb ${sentenceName(it)} first" },
    )
}

/** Home's kana card when it's only checks (#1863). */
internal const val QUICK_KANA_CHECK = "Quick kana check"

/** The same card's title once the checks aren't a few: "Kana check · 58 kana · About 6 minutes". */
internal const val KANA_CHECK = "Kana check"

/** The most checks that still make a "Quick kana check". */
internal const val QUICK_CHECK_MAX = 16

/**
 * The kana a sitting asks, beside its time on Home's card (#1198) and on the Review tab: "217 kana to check",
 * "5 new kana", "40 kana to check, then 5 new", so a big day of checks after a big day of new kana isn't a surprise.
 * The first count says "kana", as under "Kana, then 17 word cards" a bare number reads as words (#1219). Null with
 * none, as for a quick check later. A no-break space keeps a later count with its "new" where large text wraps.
 */
internal fun kanaCardCount(kana: KanaCounts, titled: Boolean = false, newNamed: Boolean = titled): String? = listOfNotNull(
    // Under the "Kana check" title the checks are said once: "58 kana" (W1).
    kana.check.takeIf { it > 0 }?.let { if (titled) "$it kana" else "$it kana to check" },
    // Titled, the title names the new kana ("Kana check, then 3 new"), so the line doesn't (W3).
    kana.new.takeIf { it > 0 && !newNamed }?.let { if (kana.check > 0) "$it\u00A0new" else "$it new kana" },
    // Sets are only held back behind checks, so "kana" has been said: today's slow pool's, or a break's (#2088).
    kana.thenNew.takeIf { it > 0 && !newNamed }?.let { "then $it\u00A0new" },
    // The day back's new kana the day's time won't take: none today, all of them tomorrow, said where they'd be named (#2134).
    NEW_KANA_TOMORROW.takeIf { kana.newTomorrow && kana.check > 0 },
).joinToString(", ").ifEmpty { null }

/** In place of the day back's new kana when they don't fit the day's time (#2134), as the sitting's done page says. */
internal const val NEW_KANA_TOMORROW = "new kana tomorrow"

/** A chapter with its story, for a line that names it out of context: "Arrival: Narita", or a one-chapter story's title ([chapterName], #1923). */
internal fun storyChapter(e: ChapterEntry) = ca.danielpower.jstudy.core.chapterName(e)

/**
 * A chapter named in a sentence: a one-chapter story is "the story “Day Off”", as "or read Day Off" read as an
 * instruction to take a day off (UX's days 43-56 pass, W2), and quoted so a title starting with "The" or ending
 * in "?" reads right too. A chapter of a longer story is already named as one.
 */
internal fun sentenceName(e: ChapterEntry) = if (isOneStory(e)) "the story ${quoted(storyChapter(e))}" else storyChapter(e)

internal fun quoted(title: String): String {
    // A short title is held whole inside its quotes at any text size: "“The / Wait”" read as two things.
    val held = if (title.length <= HELD_TITLE) title.replace(' ', '\u00a0').replace("-", "-\u2060") else title
    return "“$held”"
}

/** The longest title [quoted] holds: it still fits a line of the end page's button at text size 2.0 on a 320 dp phone. */
private const val HELD_TITLE = 12

/** Whether [e] is a whole story by itself, so its name is just the story's title (a warm-up's is "Warm-up 3"). */
internal fun isOneStory(e: ChapterEntry) = e.series.single && !e.warmUp

/** The chapter [d]'s card suggests, when its "or" line can name a new library story ([BranchMention.fits]). */
internal fun branchCard(d: Dashboard): ChapterEntry? =
    (d.next as? NextUp.Read)?.chapter?.item?.takeIf { BranchMention.fits(d.next, kanaLeading(d) != null) }

/**
 * The library story [d]'s card names on its "or" line, recording that it has ([BranchMention]): only when the
 * card can carry the line, so nothing Home doesn't show is ever recorded as named (#937).
 */
internal fun homeBranch(repo: Repository, d: Dashboard): SeriesEntry? {
    val card = branchCard(d) ?: return null
    return repo.mentionBranch(openLibrary(repo.storyPath(), repo.likedGenres(), repo.readerPlace()), card.series.id, d.today)
}

/**
 * The card with the library story [branch] named on its "or" line, with its [genre] ("New story: The Bakery
 * on the Hill · Food"), in place of what was there, opening its first open chapter.
 */
internal fun NextContent.naming(branch: SeriesEntry?, genre: String? = null, open: (Long) -> Unit): NextContent {
    val chapter = branch?.next ?: return this
    val name = listOfNotNull(branch.series.title, genre).joinToString(" · ")
    return NextContent(tag, tagColor, title, sub, onClick, "New story: $name", { open(chapter.story.id) }, progress = progress, clickLabel = clickLabel, unreadKana = unreadKana, premise = premise)
}

/** The next-step card, for tests: SameLeadTest reads what it leads with (#1541). */
internal const val HOME_CARD = "home-card"

/** The line under Good for today that opens what the finish page's button does ([doneWay]), for tests (#1967). */
internal const val HOME_STOP_WAY = "home-stop-way"

@Composable
private fun NextCard(d: Dashboard, vm: AppViewModel) {
    val story = d.warmUpsDone?.let { w -> warmUpsDoneContent(w, d.kana, MaterialTheme.washi.pine) { vm.openStory(w.next.story.id) } }
        ?: nextContent(d.next, d, vm).naming(d.branch, d.branchGenre) { vm.openStory(it) }
    val kana = kanaLeading(d)
    val base = if (kana == null) story else {
        val card = kanaCard(kana, Suggest.kanaFirst(d.next, d.daysAway, d.pace), d.sittingPace, d.cardsDue, d.warmUpsDone, Suggest.welcomeBackLine(d.pace))
        NextContent(
            card.tag,
            // Ochre, the colour of what you're still learning, like the learning count.
            MaterialTheme.colorScheme.tertiary,
            card.title,
            card.sub,
            // One sitting: the kana, then the cards the title names (#842).
            { vm.startKana(thenCards = card.cards > 0) },
            card.alt,
            { card.read?.let { vm.openStory(it.story.id) } },
        )
    }
    val back = d.returning?.takeIf { base.onClick != null }
    val c = back?.let(::keptLine)?.let { base.withLine(it) } ?: base
    val reread = back?.let { rereadChapter(it, offered(d.next)) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Over the card, so the story it offers reads as the way on, not as leaving the path behind (#946).
        d.pathWaits?.let { w -> WaitsLine(w) { vm.showWaiting(w.chapter) } }
        // Once, after the chapter that finished the foundation, then it gives way (#1486).
        d.foundationDone?.let { done ->
            FoundationDoneLine(done)
            LaunchedEffect(Unit) { vm.foundationNoteShown() }
        }
        val seal = MaterialTheme.colorScheme.primary
        Row(
            Modifier
                .testTag(HOME_CARD)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
                .let { if (c.onClick != null) it.clickable(onClickLabel = c.clickLabel, role = Role.Button, onClick = c.onClick) else it }
                .drawBehind {
                    c.progress?.let { done ->
                        val bar = 3.dp.toPx()
                        val inset = 1.dp.toPx()
                        drawRect(seal, Offset(inset, size.height - inset - bar), Size((size.width - 2 * inset) * done, bar))
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // A 72 dp square of the chapter's picture at text size 1.0, where its file has shipped (#2187).
            val pictured = c.art != null && artShown()
            if (pictured) ArtTile(c.art, HOME_ART, HOME_ART, Modifier.align(Alignment.Top))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // "of 15" stays together when large text wraps the tag.
                val tag = c.tag.uppercase().replace("PAGE ", "PAGE\u00a0").replace(" OF ", " OF\u00a0")
                HeldLine(tag) { shown, _ ->
                    Text(
                        shown,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = c.tagColor,
                    )
                }
                CardTitle(c.title, c.unreadKana)
                if (c.sub.isNotEmpty()) {
                    // A warm-up's kana (あ い う え お) in a Japanese voice (#1793).
                    HeldLine(c.sub, Modifier.saidJapanese(c.sub)) { shown, held -> Text(shown, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = held) }
                }
                // One slot under the lines: a story's premise, else at 1.0 the chapter's scene; at large text only the
                // premise, so the card stays today's height (docs/art).
                (c.premise ?: c.description?.takeIf { pictured })?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp).testTag(HOME_SCENE))
                }
            }
            if (c.onClick != null) {
                Box(
                    Modifier.size(44.dp).background(MaterialTheme.colorScheme.onSurface, WashiShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(WashiIcons.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(22.dp))
                }
            } else {
                DoneStamp()
            }
        }
        // Under Good for today one way on shows, the one the finish page gives a button; the rest fold under one
        // quieter line, so the stop reads as done (#2035, #2068).
        val choices = doneChoices(listOfNotNull(
            DoneOr.TIME_LEFT.takeIf { c.timeLeft != null },
            DoneOr.SHORT_READ.takeIf { c.shortRead != null },
            DoneOr.KEEP.takeIf { c.keep != null },
            DoneOr.ALT.takeIf { c.alt != null },
        ), c.doneWay)
        var open by rememberSaveable { mutableStateOf(false) }
        // Back after a break with no chapter offered, the chapter read last is a quiet way into the story again (#1248, #1999).
        Column {
            // At the day's stop the easy read comes first, then the next chapter, never locked (#1634, #1661).
            // The line that opens what the finish page's button does is tagged for tests (#1967).
            fun way(line: DoneOr) = if (c.doneWay == line) Modifier.testTag(HOME_STOP_WAY) else Modifier
            // The way shown leads a size up while others are folded under it (#1946); they're quieter once opened.
            val lead = doneOrLead(choices.shown, 1 + choices.folded.size)
            @Composable
            fun Choice(line: DoneOr, weight: OrWeight) = when (line) {
                DoneOr.TIME_LEFT -> TimeLeftLine(c.timeLeft!!, c.timeLeftStory, c.onTimeLeft, way(line))
                DoneOr.SHORT_READ -> OrLine(c.shortRead!!, weight, way(line), c.onShortRead)
                DoneOr.KEEP -> OrLine(c.keep!!, weight, onClick = c.onKeep)
                DoneOr.ALT -> OrLine(c.alt!!, weight, way(line), c.onAlt)
            }
            choices.shown?.let { Choice(it, if (lead == it) OrWeight.LEAD else OrWeight.PLAIN) }
            if (choices.folded.isNotEmpty()) {
                MoreOptionsLine(open) { open = !open }
                if (open) choices.folded.forEach { Choice(it, OrWeight.QUIET) }
            }
            reread?.let { e -> OrLine(rereadLine(e), if (lead == null) OrWeight.PLAIN else OrWeight.QUIET) { vm.openStory(e.story.id) } }
        }
        // Under whatever on the card names the reviews past today's limit, why they fell (#1951), while it's in sight.
        val inSight = listOfNotNull(choices.shown) + if (open) choices.folded else emptyList()
        val lines = inSight.map { mapOf(DoneOr.TIME_LEFT to c.timeLeft, DoneOr.SHORT_READ to c.shortRead, DoneOr.KEEP to c.keep, DoneOr.ALT to c.alt)[it] }
        if ((lines + c.sub).any { it?.contains("past today's limit") == true }) {
            ReadCreditNote(d.pace.readCreditLine, vm::readCreditNoteSeen, align = TextAlign.Start)
        }
    }
}

/**
 * The card on the day you come back after a break, under its own line: "Nothing lost: 7 chapters read, 17 words
 * started", so what you'd done before, not a streak of 0, is what the day opens on (#1249). Null with nothing yet.
 */
internal fun keptLine(r: Returning): String? {
    val kept = listOfNotNull(
        r.chapters.takeIf { it > 0 }?.let { if (it == 1) "1 chapter read" else "$it chapters read" },
        r.words.takeIf { it > 0 }?.let { if (it == 1) "1 word started" else "$it words started" },
    )
    return if (kept.isEmpty()) null else "Nothing lost: " + kept.joinToString(", ") + "."
}

/** The chapter [next] offers to read, on the card or its "or" line. */
internal fun offered(next: NextUp<ChapterEntry>): ChapterEntry? = when (next) {
    is NextUp.Read -> next.chapter.item
    is NextUp.Review -> next.offers?.item
    is NextUp.Done -> next.orRead.item
    else -> null
}

/**
 * The chapter read last, to read again on the day you come back (#1248), only when the card offers no chapter of its
 * own: beside "read Through the wall first", "read The washing machine again" was a second way on of equal weight, and
 * a re-read is an odd thing to put to someone just back (#1999). The chapter that carries on comes first.
 */
internal fun rereadChapter(r: Returning, offered: ChapterEntry?): ChapterEntry? =
    r.last?.takeIf { offered == null }

/** The quiet line offering [e] again, "read Arrival 7 again"; the card offers no chapter beside it ([rereadChapter]). */
internal fun rereadLine(e: ChapterEntry) = "read ${sentenceName(e)} again"

/**
 * The chapter's card on the first day back after a break (#1721): headed "Welcome back" in place of "Next", or ahead of
 * what it says the chapter is ("Welcome back · grammar lesson"), with [line] saying the reviews that waited come after.
 */
internal fun NextContent.welcomedBack(line: String?): NextContent {
    val heading = when {
        tag == "Next" || tag == "Start here" -> WELCOME_BACK
        tag.startsWith("Next · ") -> WELCOME_BACK + tag.removePrefix("Next")
        else -> "$WELCOME_BACK · $tag"
    }
    val welcomed = NextContent(
        heading, tagColor, title, sub, onClick, alt, onAlt,
        progress = progress, clickLabel = clickLabel, unreadKana = unreadKana, premise = premise, timeLeft = timeLeft, timeLeftStory = timeLeftStory, onTimeLeft = onTimeLeft,
        keep = keep, onKeep = onKeep, shortRead = shortRead, onShortRead = onShortRead, doneWay = doneWay, art = art, description = description,
    )
    return line?.let { welcomed.withLine(it) } ?: welcomed
}

internal const val WELCOME_BACK = "Welcome back"

/** Home's card's picture: a 72 dp square, cropped from the middle of the frame. */
internal val HOME_ART = 72.dp

/** The premise or scene under Home's card's lines, for tests. */
internal const val HOME_SCENE = "home-scene"

/** This card with [line] under its own. */
internal fun NextContent.withLine(line: String) = NextContent(
    tag, tagColor, title, listOf(sub, line).filter { it.isNotEmpty() }.joinToString("\n"), onClick, alt, onAlt,
    progress = progress, clickLabel = clickLabel, unreadKana = unreadKana, premise = premise, timeLeft = timeLeft, timeLeftStory = timeLeftStory, onTimeLeft = onTimeLeft,
    keep = keep, onKeep = onKeep, shortRead = shortRead, onShortRead = onShortRead, doneWay = doneWay, art = art, description = description,
)

/** The lines under Good for today: "Time left?", the short easy read, Keep reviewing, the next chapter. */
internal enum class DoneOr { TIME_LEFT, SHORT_READ, KEEP, ALT }

/** How an "or" line is drawn: as ever, the one under Good for today that leads, or one of the others there. */
internal enum class OrWeight { PLAIN, LEAD, QUIET }

/**
 * The line under Good for today that opens what the finish page's outlined button does at the same stop
 * ([NextUp.Done.button], from [DayStop.stopButton], #1967): the easy read, asked as "Time left?" (#1634); else Next,
 * which is the "or read … now" line, or the short easy read when that's tomorrow's chapter itself (#1882). Never
 * Keep reviewing, which the finish page keeps a quiet link.
 */
internal fun doneWay(done: NextUp.Done<ChapterEntry>): DoneOr? = when (done.button) {
    StopButton.EASY_READ -> DoneOr.TIME_LEFT.takeIf { done.easyRead != null }
    StopButton.SHORT_READ -> DoneOr.SHORT_READ.takeIf { done.shortRead != null }
    StopButton.NEXT -> if (doneReadOn(done) != null) DoneOr.ALT else DoneOr.SHORT_READ.takeIf { done.shortRead != null }
}

/**
 * What Good for today shows under it (#2035, #2068): one way on, [shown], and the rest [folded] under one quieter line,
 * a tap away, so the day's stop reads as done rather than as three or four things to choose from.
 */
internal data class DoneChoices(val shown: DoneOr?, val folded: List<DoneOr>)

/**
 * Of the lines [present] under the card, in the order they're drawn, the one shown is [way], the line that opens what
 * the finish page's button does ([doneWay], from [DayStop.stopButton]), so the two screens offer the same one way on
 * (#1967) and no second rule picks it; with no such line, the first. The others fold.
 */
internal fun doneChoices(present: List<DoneOr>, way: DoneOr?): DoneChoices {
    val shown = way?.takeIf { it in present } ?: present.firstOrNull()
    return DoneChoices(shown, present.filter { it != shown })
}

/** [doneChoices] for Good for today's lines as Home builds them ([doneLineUnder]). */
internal fun doneChoices(done: NextUp.Done<ChapterEntry>, pace: Pace? = null): DoneChoices = doneChoices(
    listOfNotNull(
        DoneOr.TIME_LEFT.takeIf { done.easyRead != null },
        DoneOr.SHORT_READ.takeIf { done.shortRead != null },
        DoneOr.KEEP.takeIf { pace?.let(::doneKeepLine) != null },
        DoneOr.ALT.takeIf { doneReadOn(done) != null },
    ),
    doneWay(done),
)

/** The quieter line the other ways on fold under at the day's stop ([doneChoices]), for tests. */
internal const val HOME_MORE_OPTIONS = "home-more-options"

internal const val MORE_OPTIONS = "More options"

/** The quieter line the other ways on fold under ([doneChoices]): "More options ▾", opening them in place. */
@Composable
internal fun MoreOptionsLine(open: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .testTag(HOME_MORE_OPTIONS)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            // The mark is drawn; TalkBack says the state instead.
            .clearAndSetSemantics { text = AnnotatedString(MORE_OPTIONS); stateDescription = if (open) "Expanded" else "Collapsed"; role = Role.Button; onClick { onToggle(); true } },
    ) {
        Text(MORE_OPTIONS + if (open) " ▴" else " ▾", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Which "or" line under Good for today leads, a size up (#1946): the one that opens the finish page's button ([way]),
 * where there are two or more ([lines]). Null with one or none, or under "Time left?" (#1634), which already sets the
 * easy read apart.
 */
internal fun doneOrLead(way: DoneOr?, lines: Int): DoneOr? = way?.takeIf { it != DoneOr.TIME_LEFT && lines >= 2 }

/** The quiet "or …" line under the next-step card, its link indigo; under Good for today one leads, a size up, and the others' links aren't bold ([weight]). */
@Composable
internal fun OrLine(alt: String, weight: OrWeight = OrWeight.PLAIN, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val link = SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = if (weight == OrWeight.QUIET) FontWeight.Normal else FontWeight.Bold)
    HeldLine("or $alt", modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 4.dp)) { line, held ->
        Text(
            buildAnnotatedString {
                append(line)
                addStyle(link, "or ".length, line.length)
            },
            style = if (weight == OrWeight.LEAD) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = held,
        )
    }
}

/**
 * The line under Good for today when there's an easy read (#1634): "Time left? The story “The Wait” has no new
 * words.", the chapter [name] its link, after "The story" when it's a one-chapter story ([story]). The whole line takes the tap, as the "or" line does.
 */
@Composable
internal fun TimeLeftLine(name: String, story: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val link = SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
    // At large text a chapter's number stays with its story's name, while TalkBack reads the line as written.
    val shown = if (largeText()) heldLine(name) else heldDots(name)
    val line = timeLeftLine(shown, story)
    val drawn = if (story) quoted(shown).removeSurrounding("“", "”") else shown
    val start = line.indexOf(drawn)
    Box(modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 4.dp)) {
        Box(Modifier.clearAndSetSemantics { text = AnnotatedString(timeLeftLine(name, story)) }) {
            Text(
                buildAnnotatedString {
                    append(line)
                    addStyle(link, start, start + drawn.length)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun timeLeftLine(name: String, story: Boolean) = "Time left? ${if (story) "The story ${quoted(name)}" else name} has no new words."

/** Past the day's time, the short easy read under Good for today, with no question (#1882): "read the story “Day Off” · no new words". */
internal fun shortReadLine(c: Candidate<ChapterEntry>) = "read ${sentenceName(c.item)} · no new words"

/**
 * The next-step card's title. A lesson's names its grammar in Japanese ("だ / です, then Ch. 1"), so it gets romaji
 * over the kana in [unread] as the lesson's own header does (#1113), a word at a time so it still wraps. TalkBack
 * hears the title as written, not its romaji, with its Japanese in a Japanese voice and no ～ read out, as a
 * grammar link says it (#1793).
 */
@Composable
internal fun CardTitle(title: String, unread: Set<String>) {
    val style = MaterialTheme.typography.titleMedium
    Box(Modifier.saidJapanese(title)) {
        if (romajiPieces(title, unread) == null) {
            // Its Japanese is held whole too: at large text ～ている broke before its る (#1685).
            HeldLine(title, hold = { wholeNames(heldLine(it)) }) { shown, _ -> Text(shown, style = style) }
        } else {
            RomajiText(AnnotatedString(if (largeText()) heldLine(title) else heldDots(title)), unread, style, said = title)
        }
    }
}

/**
 * The quiet line over Home's card while the story on your path waits on new words (#946): "The White Car
 * waits for 1 more word: keep reading, or learn it now. Which word ›", the count its lock sheet gives.
 * Tapping it opens that sheet, with the words to tap and where to meet them. Ink, its link indigo, as the
 * "or" line's; not a second card, since the card below is what to do.
 */
/** "N5 stories done: 190 chapters, 40 lessons and 1,050 words from the N5 stories. Next, …", a quiet line over Home's card (#1486). */
@Composable
internal fun FoundationDoneLine(done: FoundationDone) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)) { append(done.title) }
            append(": ${done.counted}. ${done.nextLine}")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
    )
}

@Composable
internal fun WaitsLine(wait: WordsWait, onClick: () -> Unit) {
    val title = wait.story.series.title
    val line = waitsLine(wait)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)) { append(title) }
            append(line.removePrefix(title))
            append(". ")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)) { append(if (wait.words == 1) "Which\u00a0word\u00a0›" else "Which\u00a0words\u00a0›") }
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Show which words", role = Role.Button, onClick = onClick)
            // Read as a sentence, without the arrow.
            .semantics { contentDescription = "$line." }
            .padding(horizontal = 2.dp, vertical = 4.dp),
    )
}

/**
 * Home's date in English, "Fri, Dec 4", ordered as the device's region writes it ("Fri 4 Dec" in the UK),
 * since the rest of the app is English and a Japanese date would be a beginner's first unread kanji (#300).
 */
internal fun homeDate(day: LocalDate, locale: Locale): String {
    val english = Locale("en", locale.country)
    return day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(english, "EEEMMMd"), english))
}

/**
 * The Continue card's tag: the page you left on, out of the chapter's [pages]
 * of text when known. A chapter of one page has no page to give, since
 * "page 1 of 1" reads as not started yet.
 */
internal fun continueTag(resumePage: Int, pages: Int): String = when {
    // A page saved at another text size means nothing now (-1, #955).
    resumePage < 0 -> "Continue"
    pages == 1 -> "Continue"
    pages > 1 -> "Continue · page ${resumePage + 1} of $pages"
    else -> "Continue · page ${resumePage + 1}"
}

@Composable
private fun nextContent(next: NextUp<ChapterEntry>, d: Dashboard, vm: AppViewModel): NextContent {
    // The tag takes the colour of what comes next: reading vermilion, a grammar
    // lesson indigo, reviews verdigris, and pine once there's nothing to do.
    val colors = MaterialTheme.colorScheme
    val verdigris = MaterialTheme.washi.verdigris
    val pine = MaterialTheme.washi.pine
    return when (next) {
        is NextUp.Read -> {
            val c = next.chapter
            val e = c.item
            val open: () -> Unit = { vm.openStory(e.story.id) }
            // Another story's chapter in place of the reviews: the main line under a library story, or the library story set aside (#952).
            val other = next.orRead?.item
            val reviewAlt = orReviewLine(next.orReview, d.sittingPace, d.cardsDue, d.pace)
            // With today's share done, the reviews past today's limit are the quieter way on in its place (#1896).
            val pastLimit = orPastLimitLine(d.pace).takeIf { next.orRead == null && reviewAlt == null }
            val alt = next.orRead?.let(::orReadLine) ?: reviewAlt ?: pastLimit
            val altClick: () -> Unit = when {
                other != null -> ({ vm.openStory(other.story.id) })
                pastLimit != null -> vm::reviewPastLimit
                else -> vm::startReview
            }
            val checksFirst = checksThenWarmUp(e, d.kana, d.warmUpRow > 0)
            // A story's first chapter, never read: who it's about (#1286).
            val premise = e.series.premiseShort?.takeIf { e.chapter.number == 1 }
            if (checksFirst != null && next.kind != ReadKind.CONTINUE) {
                // Ochre, as kana practice leading the card is: the checks come first.
                return NextContent("Today's practice", colors.tertiary, checksFirst, checksThenWarmUpLine(d.kana!!, d.warmUpRow, d.sittingPace), open, alt, altClick)
            }
            val content = when (next.kind) {
                ReadKind.START -> NextContent(
                    "Start here",
                    colors.primary,
                    chapterName(e),
                    startReason(d.start, d.startAfter, invite = true, pathAtLevel = d.pathAtLevel) ?: seriesLine(e, c),
                    open,
                    alt,
                    altClick,
                    premise = premise,
                )
                ReadKind.CONTINUE -> NextContent(
                    continueTag(c.resumePage, c.pages),
                    colors.primary,
                    "Finish ${chapterName(e)}",
                    // Its words only join reviews once the 読了 stamp is in, so say so rather than leave it to be found out.
                    when (c.newWords) {
                        0 -> seriesLine(e, c)
                        1 -> "Then its new word joins your reviews"
                        else -> "Then its ${c.newWords} new words join your reviews"
                    },
                    open,
                    alt,
                    altClick,
                    progress = if (c.pages > 1) (c.resumePage + 1f) / c.pages else null,
                )
                ReadKind.LESSON -> NextContent(
                    "Next · grammar lesson",
                    colors.secondary,
                    lessonsThen(e.lessons.map(::topicLabel), afterLesson(e)),
                    seriesLine(e, c),
                    open,
                    alt,
                    altClick,
                    unreadKana = d.unreadKana,
                    premise = premise,
                )
                ReadKind.NEXT -> NextContent("Next", colors.primary, chapterName(e), seriesLine(e, c), open, alt, altClick, premise = premise)
                // Added behind where you'd read to (#374): new, not a step back.
                // A story you'd finished that carries on: "New chapters · Sora's First Term continues".
                // One moved into a story you'd passed stays marked until read, so isn't "just" added (#570).
                ReadKind.ADDED -> NextContent(
                    if (e.continues > 1) "New chapters" else "New chapter",
                    colors.primary,
                    chapterName(e),
                    when {
                        e.continues > 0 -> "${e.series.title} continues"
                        e.movedIn -> addedTo(e)
                        else -> "Just added to ${e.series.title}"
                    } +
                        if (c.teachesGrammar) ", with a grammar lesson" else if (e.nothingNew) " · Easy read" else "",
                    open,
                    alt,
                    altClick,
                )
                ReadKind.NOTHING_NEW -> NextContent(
                    "Next · Easy read",
                    colors.onSurfaceVariant,
                    chapterName(e),
                    // Never a word count under "Easy read": side by side they read as this chapter's (#374).
                    listOfNotNull(
                        if (e.movedIn) addedTo(e) else e.series.title.takeIf { !e.series.single },
                        // Only when the day's allowance is the reason: with no open next chapter (locked, end of the path) there's nothing to say (#1399).
                        // Past the limit with one open, the stop's card leads instead and this is its "or" line (#1528).
                        "a break from new words today".takeIf { d.pace.atLimit },
                    ).joinToString(" · ").replaceFirstChar { it.uppercase() },
                    open,
                    alt,
                    altClick,
                )
            }
            // A chapter to read has its picture and scene (#2187): not one left part way, whose card is its progress.
            val pictured = if (next.kind == ReadKind.CONTINUE) content else content.withScene(e.chapter)
            // Back after a break, the chapter still comes first, and the reviews that waited after it (#1721).
            if (next.welcomeBack) pictured.welcomedBack(Suggest.welcomeBackLine(d.pace)) else pictured
        }
        is NextUp.Review -> if (next.backlog) {
            NextContent(
                // Falling behind is only for reviews that waited more than a day; an ordinary day's are just next (#1715).
                when {
                    next.welcomeBack -> WELCOME_BACK
                    next.catchUp -> "Reviews waiting"
                    else -> "Next"
                },
                verdigris,
                when {
                    // Past the day's time, keeping on, as every way into reviews then says (#1412).
                    d.pace.keepReviewingLabel != null -> d.pace.keepReviewingLabel!!
                    next.welcomeBack -> "Start with your reviews"
                    next.catchUp -> "Catch up on reviews"
                    else -> REVIEW_TODAYS_WORDS
                },
                reviewCardLine(next, d.pace, d.sittingPace, d.cardsDue),
                vm::startReview,
                next.orRead?.let(::orKeepReadingLine),
                { next.orRead?.let { vm.openStory(it.item.story.id) } },
            )
        } else {
            // Short of the limit, only the next chapter would pass it, so the card doesn't call today's new words a full day (#1472).
            // At the day's stop, a chapter with nothing new is the "or" line (#1528).
            NextContent(
                reviewsTag(d.pace, next.nextWouldPass, next.reason),
                verdigris,
                // What the sitting takes, the words just read coming due too, so 6 due isn't 9 cards once it opens (#1681).
                // Past the day's time, keeping on (#1412).
                d.pace.keepReviewingLabel ?: "Review ${d.pace.reviewsLabel}",
                reviewCardLine(next, d.pace, d.sittingPace, d.cardsDue),
                vm::startReview,
                reviewsOrLine(next),
                {
                    // The card has given the stop's reason, so reading on doesn't ask again, as Good for today's link doesn't (#1626).
                    next.orRead?.let { vm.openStory(it.item.story.id) } ?: next.readOn?.let { vm.openStory(it.item.story.id, anyway = true) }
                },
            )
        }
        // The day's stop, as the end page's Good for today said (#1528): tomorrow's chapter, and an easy read if wanted.
        is NextUp.Done -> NextContent(
            GOOD_FOR_TODAY,
            pine,
            doneTomorrow(next),
            doneSub(next, d.pace, kanaCheckLine(d.kana)),
            null,
            doneReadOn(next)?.let(::orReadNowLine),
            // The card has just given the stop's reason, so reading on doesn't ask again, as the end page's Next doesn't (#1626).
            { doneReadOn(next)?.let { vm.openStory(it.item.story.id, anyway = true) } },
            timeLeft = next.easyRead?.let { storyChapter(it.item) },
            timeLeftStory = next.easyRead?.let { isOneStory(it.item) } == true,
            onTimeLeft = { vm.openStory(next.orRead.item.story.id) },
            shortRead = next.shortRead?.let(::shortReadLine),
            onShortRead = { vm.openStory(next.orRead.item.story.id) },
            keep = doneKeepLine(d.pace),
            // Choosing it is keeping on, so the sitting doesn't end before its first card (#1412); with none due, it's the
            // reviews past today's limit (#1896).
            onKeep = if (d.pace.reviewsDue > 0) vm::startReview else vm::reviewPastLimit,
            doneWay = doneWay(next),
        )
        // Nothing open, and a story waits on its next chapter: say why, and open its lock sheet (#800).
        is NextUp.Waiting -> {
            val e = next.chapter
            // Waiting on words with nothing else open, there's no story to read first: its sheet lists them to learn (#946).
            val words = wordsWaitedFor(e)
            NextContent(
                "Waiting",
                colors.onSurfaceVariant,
                if (e.series.single) e.series.title else "${e.series.title} · ${e.tag}",
                // What to do, then why: a waiting story opens once other reading teaches what it's missing.
                if (words != null) waitingCardLine(words)
                else "Read another story first: " + lockReason(e).replaceFirstChar { it.lowercase() },
                { vm.showWaiting(e) },
                clickLabel = if (words != null) "Show which words" else "Show why",
            )
        }
        NextUp.AllRead -> d.readAgain?.let { again ->
            val e = again.entry
            NextContent(
                "Read again",
                colors.primary,
                chapterName(e),
                listOfNotNull(
                    e.series.title.takeIf { !e.series.single },
                    when (again.due) {
                        0 -> null
                        1 -> "1 word to review"
                        else -> "${again.due} words to review"
                    },
                ).joinToString(" · "),
                { vm.openStory(e.story.id) },
            )
        } ?: NextContent("All read", pine, "You've read every story", "More stories are on the way", null)
    }
}

/** Home's Waiting card under a story that waits on [words] more words, with nothing else to read: "Waits for 1 more word · tap to see which". */
internal fun waitingCardLine(words: Int) = "Waits for ${if (words == 1) "1 more word" else "$words more words"} · tap to see which"

/** The "or" line under reviews at the day's stop (#1528): "read the story “The Wait” · Easy read", as the end page's quiet link names it. */
internal fun easyReadLine(c: Candidate<ChapterEntry>) = orReadVerb(c) + sentenceName(c.item) + " · Easy read"

/**
 * The "or" line under the reviews card at the day's stop: the easy read ([easyReadLine]), else the chapter you're on,
 * "read Summer to Snow 11 now", as Good for today offers it, so the stop never locks the next chapter (#1661, #1700).
 */
internal fun reviewsOrLine(next: NextUp.Review<ChapterEntry>): String? =
    next.orRead?.let(::easyReadLine) ?: next.readOn?.let(::orReadNowLine)

/** The "or" line naming another story's chapter (#952): "finish The Umbrella Thief 1" if you left it part way, else "read Spring Again 13". */
internal fun orReadLine(c: Candidate<ChapterEntry>) = orReadVerb(c) + sentenceName(c.item)

private fun orReadVerb(c: Candidate<ChapterEntry>) = if (Suggest.unfinished(c) != null) "finish " else "read "

/**
 * The "or" line under reviews that lead the card: "keep reading Arrival 9", or "start The Letter 1" for a story
 * you haven't begun, with none of it read or left part way (#1485).
 */
internal fun orKeepReadingLine(c: Candidate<ChapterEntry>) =
    (if (c.storyRead || Suggest.unfinished(c) != null) "keep reading " else "start ") + sentenceName(c.item)

private fun addedTo(e: ChapterEntry) = "Added to ${e.series.title}"

/** "The interview" (its story is on the line under it), "Warm-up 4 · …", or a one-chapter story's title. Never its number, which an added chapter would move (#1923). */
private fun chapterName(e: ChapterEntry) = if (e.series.single && !e.warmUp) e.series.title else chapterHeading(e)

/** The done card's title: tomorrow's chapter with its story, as the "or read ..." lines name it (#1401). */
internal fun doneTomorrow(done: NextUp.Done<ChapterEntry>): String = "${sentenceName(done.tomorrow.item)} tomorrow".replaceFirstChar { it.uppercase() }

/** "The interview", "Warm-up 4", or a one-chapter story's title. */
internal fun shortName(e: ChapterEntry) = when {
    e.warmUp -> "Warm-up ${e.chapter.number}"
    e.series.single -> e.series.title
    else -> e.tag
}

/** The story it's in and what's new in it: "The Share House · 4 new words", or a warm-up's kana. */
private fun seriesLine(e: ChapterEntry, c: Candidate<ChapterEntry>) =
    if (e.warmUp) "${e.series.title} · ${warmUpKana(e).joinToString(" ")}, then a short read"
    else newWordsLine(e.series.title.takeIf { !e.series.single }, c.newWords, c.teachesGrammar)

/**
 * "Arrival · 4 new words". With none, "Easy read" (#1131), but a chapter with a
 * grammar [lesson] has something to learn, so there it's "no new words" (#656).
 */
internal fun newWordsLine(series: String?, newWords: Int, lesson: Boolean): String = listOfNotNull(
    series,
    when (newWords) {
        0 -> if (lesson) "no new words" else "Easy read"
        else -> newWordCount(newWords)
    },
).joinToString(" · ")

/** A 済 ("done") seal, grained like the reader's 読了, where the card's arrow would be. */
@Composable
private fun DoneStamp() {
    val seal = MaterialTheme.colorScheme.primary
    Text(
        "済",
        modifier = Modifier.stampGrain().border(2.dp, seal, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 1.dp).doneSeal(),
        fontFamily = Gothic,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        color = seal,
    )
}

// ------------------------------------------------------------------ streak

/**
 * A week, Monday first, with each day you reviewed or finished a chapter
 * filled in, and the streak so far. Arrows step back to earlier weeks, as
 * far as the first study day. Under it, a rest day the streak kept through,
 * or a new streak to start ([Streak.note]).
 */
@Composable
internal fun StreakWeek(days: Set<Long>, streak: Int, today: Long) {
    val thisWeek = Streak.weekOf(today)
    // Days before the first study day are before the app, not misses (#1330).
    val first = days.minOrNull() ?: today
    val firstWeek = Streak.weekOf(first)
    var week by rememberSaveable(today) { mutableLongStateOf(thisWeek) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The week and its arrows sit centred in the label row, so the week needs no line of its own.
        MiddleOrBelow(
            start = { SectionLabel("Streak") },
            middle = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeekArrow(WashiIcons.Back, "Previous week", enabled = week > firstWeek) { week -= 7 }
                    Text(weekRange(week), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WeekArrow(WashiIcons.Next, "Next week", enabled = week < thisWeek) { week += 7 }
                }
            },
            end = {
                // Never "0 days": with no streak, the line under the week offers a new one instead (#1943).
                if (streak > 0) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("$streak") }
                            append(if (streak == 1) " day" else " days")
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (i in 0..6) {
                val day = week + i
                val before = day < first
                DayDot(
                    DAY_LETTERS[i],
                    if (before) null else dayLabel(day, today, done = day in days),
                    done = day in days,
                    isToday = day == today,
                    future = day > today || before,
                )
            }
        }
        Streak.note(days, today)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * [start] and [end] at the two edges with [middle] centred on the whole width
 * between them. Where it would run into either, as with large text, [middle]
 * takes a line of its own below.
 */
@Composable
private fun MiddleOrBelow(start: @Composable () -> Unit, middle: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout({
        Box { start() }
        Box { middle() }
        Box { end() }
    }, Modifier.fillMaxWidth()) { measurables, constraints ->
        val (s, m, e) = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val left = (width - m.width) / 2
        val beside = left >= s.width && left + m.width <= width - e.width
        val top = if (beside) maxOf(s.height, m.height, e.height) else maxOf(s.height, e.height)
        layout(width, if (beside) top else top + m.height) {
            s.placeRelative(0, (top - s.height) / 2)
            e.placeRelative(width - e.width, (top - e.height) / 2)
            m.placeRelative(left, if (beside) (top - m.height) / 2 else top)
        }
    }
}

/** A small arrow for stepping between weeks, dimmed when there's no week to step to. */
@Composable
private fun WeekArrow(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else 0.3f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(18.dp))
    }
}

private const val DAY_LETTERS = "MTWTFSS"

/** What a screen reader says for a day of the streak week: "Saturday, today, done". */
internal fun dayLabel(day: Long, today: Long, done: Boolean): String {
    val name = LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(DayNameStyle.FULL, Locale.ENGLISH)
    return when {
        day > today -> "$name, still to come"
        day == today -> if (done) "$name, today, done" else "$name, today, not done yet"
        else -> if (done) "$name, done" else "$name, not done"
    }
}

@Composable
private fun DayDot(letter: Char, label: String?, done: Boolean, isToday: Boolean, future: Boolean) {
    val seal = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.emptyDayRing(future)
    Column(
        // One stop a day: its tick and letter would otherwise be read apart, as "check mark" and "capital M".
        // A day before the first study day says nothing (#1330).
        Modifier.clearAndSetSemantics { if (label != null) contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // Grows with the tick in it, as far as seven still fit across.
        val side = with(LocalDensity.current) { 26.sp.toDp() }.coerceIn(26.dp, 40.dp)
        val dot = Modifier.size(side)
        Box(
            when {
                done -> dot.background(seal, CircleShape)
                // Today stays open until something's done; it doesn't break the streak yet.
                isToday -> dot.dashedOutline(seal, side / 2)
                future -> dot.dashedOutline(line, side / 2, dash = 2f)
                else -> dot.border(1.5.dp, line, CircleShape)
            },
            contentAlignment = Alignment.Center,
        ) {
            if (done) Text("✓", fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
        }
        Text(
            letter.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The ring of a day with nothing done. In dark theme it's the day letters' ink, faded no further than
 * the 3:1 a mark needs, as the divider colour all but vanished there (#1575). Light keeps the divider
 * colour, and fainter still for a day [future]; in dark the dashes alone mark those.
 */
internal fun ColorScheme.emptyDayRing(future: Boolean): Color = when {
    surface.luminance() < 0.5f ->
        onSurfaceVariant.copy(alpha = legibleAlpha(onSurfaceVariant, 0.3f, CUE_CONTRAST, readingSurfaces()))
    future -> outlineVariant.copy(alpha = outlineVariant.alpha * 0.5f)
    else -> outlineVariant
}

/** "Oct 13 – 19", or "Sep 29 – Oct 5" across months. */
private fun weekRange(monday: Long): String {
    val start = LocalDate.ofEpochDay(monday)
    val end = start.plusDays(6)
    val first = start.format(DateTimeFormatter.ofPattern("MMM d"))
    val last = end.format(DateTimeFormatter.ofPattern(if (end.month == start.month) "d" else "MMM d"))
    return "$first – $last"
}

/** A dashed outline with rounded corners of [radius]; [dash] is the dash length in dp. */
private fun Modifier.dashedOutline(color: Color, radius: Dp, dash: Float = 4f): Modifier = drawBehind {
    val width = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(width / 2, width / 2),
        size = size.copy(width = size.width - width, height = size.height - width),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.dp.toPx(), 3.dp.toPx()))),
    )
}

// ------------------------------------------------------------------ words graph

/**
 * Home's line before any word shows; [afterWarmUps] names the chapter to read, as the warm-ups add no words.
 * Someone who has [studied] with only their level's words so far (a story with nothing new) has read a story
 * already, so it says what brings words in (#1187).
 */
internal fun noWordsLine(afterWarmUps: String?, levelOnly: Boolean = false): String =
    if (afterWarmUps == null && levelOnly) "Words you learn or review will show here."
    else "Your words will show here once you've read ${afterWarmUps ?: "your first story"}."

/**
 * The chapter after the warm-ups as the Words box names it: "your first story, Arrival", as a newcomer doesn't know
 * what Arrival is (#1863); a later chapter by its number, "Arrival 3".
 */
internal fun firstStory(e: ChapterEntry): String =
    if (e.series.single || e.chapter.number == 1) "your first story, ${e.series.title}" else storyChapter(e)

/** Under "15 kana so far", before any word: the kana are the progress until a story brings words in (#1447). */
internal fun kanaWordsLine(afterWarmUps: String?): String = "Words start with ${afterWarmUps ?: "your first story"}."

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun WordsSection(words: List<WordDay>, waiting: String?, afterWarmUps: String?, studied: Boolean, kana: Int) {
    var all by rememberSaveable { mutableStateOf(false) }
    // Level-filled and imported words aren't in the counts until you meet them, so this line keeps the level you picked from looking ignored.
    @Composable
    fun Waiting() {
        if (waiting != null) {
            Text(
                waiting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val last = words.lastOrNull()
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Words", Modifier.weight(1f))
            // Only once there's a graph to range over: over "15 kana so far" it was a switch that changed nothing.
            if (last != null && last.seen > 0) RangeToggle(all) { all = it }
        }
        if ((last == null || last.seen == 0) && kana > 0) {
            // In ink, as the totals are once words come: a kana has no colour of its own (#1447).
            Column(
                Modifier.fillMaxWidth().dashedOutline(MaterialTheme.colorScheme.outlineVariant, 4.dp).padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)) { append("$kana") }
                        append(" kana so far")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    lineHeight = 24.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    kanaWordsLine(afterWarmUps),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Waiting()
            return@Column
        }
        if (last == null || last.seen == 0) {
            Text(
                noWordsLine(afterWarmUps, levelOnly = studied && waiting != null),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().dashedOutline(MaterialTheme.colorScheme.outlineVariant, 4.dp).padding(20.dp),
            )
            Waiting()
            return@Column
        }
        val shown = if (all) words else words.takeLast(GRAPH_DAYS)
        WordsChart(shown)
        // This week's gains, against the end of the day a week ago.
        val weekAgo = words.getOrNull(words.size - 8) ?: WordDay(0, 0, 0, 0)
        val totals: @Composable (Modifier) -> Unit = { modifier ->
            Total(last.seen, "seen", last.seen - weekAgo.seen, MaterialTheme.colorScheme.tertiary, modifier)
            Total(last.known, "known", last.known - weekAgo.known, MaterialTheme.washi.verdigris, modifier)
            Total(last.mastered, "mastered", last.mastered - weekAgo.mastered, MaterialTheme.washi.pine, modifier)
        }
        // At large text each total is as wide as its words, and one that doesn't fit takes the next line.
        if (largeText()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            totals(Modifier.padding(horizontal = 6.dp))
        } else Row(Modifier.fillMaxWidth()) {
            totals(Modifier.weight(1f))
        }
        // What the three mean, as nothing else says (#1854), each in its total's colour.
        val stageColors = listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.washi.verdigris, MaterialTheme.washi.pine)
        Text(
            buildAnnotatedString {
                WORD_STAGES.forEachIndexed { i, (stage, means) ->
                    if (i > 0) append(" ")
                    withStyle(SpanStyle(color = stageColors[i], fontWeight = FontWeight.Bold)) { append(stage) }
                    append(": $means")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Waiting()
    }
}

/**
 * Home's legend under the words totals (#1854), from mastery's thresholds ([ca.danielpower.jstudy.core.MasteryRules]): a word is seen once
 * started (by a story, or for a level or import's word, its first answer), known at 40 (a stability of 7 days, where its furigana starts to hide) and mastered at 70 (30 days, where
 * it's gone). At 90% target retention the stability is how long you'd likely remember it.
 */
internal val WORD_STAGES = listOf(
    "Seen" to "met in a story or a review.",
    "Known" to "you'd remember it for a week; its furigana starts to fade.",
    "Mastered" to "for a month; its furigana is gone.",
)

private const val GRAPH_DAYS = 30

@Composable
internal fun RangeToggle(all: Boolean, onChange: (Boolean) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(Modifier.selectableGroup().border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, WashiShape)) {
        for ((label, value) in listOf("30 days" to false, "All" to true)) {
            val on = all == value
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (on) MaterialTheme.colorScheme.surface else ink,
                modifier = Modifier
                    .background(if (on) ink else Color.Transparent, WashiShape)
                    .selectable(selected = on, role = Role.RadioButton) { onChange(value) }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/** The words graph's gains are over the last seven days, not the Mon–Sun week of the streak above (#1452). */
internal const val GAIN_PERIOD = " in 7 days"

@Composable
private fun Total(value: Int, label: String, gain: Int, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // One text, so with large text the label moves under its number whole rather than breaking.
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)) { append("$value") }
                append(" $label")
            },
            style = MaterialTheme.typography.labelMedium,
            lineHeight = 24.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (gain != 0) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(if (gain > 0) "+$gain" else "$gain") }
                    append(GAIN_PERIOD)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Words seen, known and mastered over time as nested bands: every mastered
 * word is known, and every known word seen, so each band sits inside the
 * one before. Colours follow the furigana stages, as mastery does elsewhere.
 * Dragging across it shows the day under your finger and its three counts.
 */
@Composable
private fun WordsChart(history: List<WordDay>) {
    // On the first day there's one point, so it's drawn twice, as a level band across the graph.
    val days = if (history.size == 1) history + history else history
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val bands = listOf(
        MaterialTheme.colorScheme.tertiary to { d: WordDay -> d.seen },
        MaterialTheme.washi.verdigris to { d: WordDay -> d.known },
        MaterialTheme.washi.pine to { d: WordDay -> d.mastered },
    )
    val top = niceCeiling(days.maxOf { it.seen })
    val ink = MaterialTheme.colorScheme.onSurface
    val tipBackground = MaterialTheme.colorScheme.surfaceContainerLow
    val tipStyle = TextStyle(fontSize = 11.sp, color = ink)
    // Where a finger is on the graph, while it's dragging across.
    var touch by remember(history) { mutableStateOf<Float?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val drag = Modifier.pointerInput(history) {
            detectHorizontalDragGestures(
                onDragStart = { touch = it.x },
                onDragEnd = { touch = null },
                onDragCancel = { touch = null },
            ) { change, _ ->
                change.consume()
                touch = change.position.x
            }
        }
        Canvas(Modifier.fillMaxWidth().height(140.dp).then(drag)) {
            val labelWidth = measurer.measure("$top", axis).size.width + 6.dp.toPx()
            val left = labelWidth
            val width = size.width - left
            val height = size.height - 6.dp.toPx()
            val y0 = 3.dp.toPx()
            fun x(i: Int) = left + width * i / (days.size - 1)
            fun y(v: Int) = y0 + height * (1 - v / top.toFloat())
            for (v in listOf(0, top / 2, top)) {
                drawLine(grid, Offset(left, y(v)), Offset(size.width, y(v)), 1.dp.toPx())
                val text = measurer.measure("$v", axis)
                drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y(v) - text.size.height / 2))
            }
            for ((color, value) in bands) {
                val line = Path().apply {
                    days.forEachIndexed { i, d -> if (i == 0) moveTo(x(i), y(value(d))) else lineTo(x(i), y(value(d))) }
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(x(days.size - 1), y(0))
                    lineTo(x(0), y(0))
                    close()
                }
                drawPath(area, color.copy(alpha = 0.3f))
                drawPath(line, color, style = Stroke(1.5.dp.toPx()))
            }
            val at = touch?.let { tx -> ((tx - left) / width * (days.size - 1)).roundToInt().coerceIn(0, days.size - 1) }
            if (at == null) {
                drawCircle(bands[0].first, 3.dp.toPx(), Offset(x(days.size - 1), y(days.last().seen)))
            } else {
                val day = days[at]
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                drawLine(ink, Offset(x(at), y0), Offset(x(at), y(0)), 1.dp.toPx(), pathEffect = dash)
                for ((color, value) in bands) drawCircle(color, 3.dp.toPx(), Offset(x(at), y(value(day))))
                // The day and its counts in a box beside the line, on whichever side has room.
                val lines = listOf(
                    measurer.measure(LocalDate.ofEpochDay(day.day).format(DateTimeFormatter.ofPattern("MMM d")), tipStyle.copy(fontWeight = FontWeight.Bold)),
                ) + bands.zip(listOf("seen", "known", "mastered")).map { (band, label) ->
                    measurer.measure("${band.second(day)} $label", tipStyle.copy(color = band.first))
                }
                val pad = 6.dp.toPx()
                val boxWidth = lines.maxOf { it.size.width } + 2 * pad
                val boxHeight = lines.sumOf { it.size.height } + 2 * pad
                val gapX = 8.dp.toPx()
                val boxLeft = if (x(at) + gapX + boxWidth <= size.width) x(at) + gapX else x(at) - gapX - boxWidth
                drawRoundRect(tipBackground, Offset(boxLeft, y0), Size(boxWidth, boxHeight), CornerRadius(3.dp.toPx()))
                drawRoundRect(grid, Offset(boxLeft, y0), Size(boxWidth, boxHeight), CornerRadius(3.dp.toPx()), style = Stroke(1.dp.toPx()))
                var lineTop = y0 + pad
                for (text in lines) {
                    drawText(text, topLeft = Offset(boxLeft + pad, lineTop))
                    lineTop += text.size.height
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            val format = DateTimeFormatter.ofPattern("MMM d")
            Text(LocalDate.ofEpochDay(days.first().day).format(format), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (history.size > 1) Text(LocalDate.ofEpochDay(days.last().day).format(format), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The finish page's own phrase: "are in" read as if the new words were in the review (#1641). */
private const val TODAYS_NEW_WORDS = "That's today's new words"

/** Home's reviews card on an ordinary day, once a chapter is read: plain, as nothing has slipped (#1715). */
internal const val REVIEW_TODAYS_WORDS = "Review today's words"

/**
 * The heading over Home's reviews card at the day's stop: the new words, or when the day's time is what stopped it,
 * where the reviews come, as its line says why (#1663). Not "Nearly done": after reading, the sitting is mostly the
 * words just read, each asked more than once, and was 21 answers (#1681).
 */
internal fun reviewsTag(pace: Pace, nextWouldPass: Boolean, reason: StopReason?) =
    if (fullDay(pace, reason)) "To end the day" else "${newWordCount(pace.newToday)} today"

/**
 * The line under Home's reviews card when they lead for want of a chapter within today's new words (#1472), or
 * at the stop today's reviews brought, with a few cards due again (#1611). At the day's stop it names the stop's
 * [reason], the one the finish page gives (#1649); with no chapter to stop before, the reviews or the new words.
 */
internal fun reviewsLine(pace: Pace, nextWouldPass: Boolean, reason: StopReason?) = when {
    // Not "a few back for another look": after reading they're mostly words just met (#1681).
    fullDay(pace, reason) -> FULL_DAY_STUDY
    pace.atLimit || !nextWouldPass -> TODAYS_NEW_WORDS
    else -> "The next chapter would take you past today's new words"
}

/**
 * Whether [reviewsLine] gives the day's time as the reason, which heads the card "To end the day" ([reviewsTag]): the
 * card's stop [reason], else with no chapter to stop before the day's own ([Pace.today]), so Home never works it out
 * apart from every other screen (#1927). At the limit it had said "That's today's new words" there.
 */
private fun fullDay(pace: Pace, reason: StopReason?) = (reason ?: pace.today(0).reason) == StopReason.REVIEWS

/**
 * Good for today's lines. A day that its time filled gives that reason, then any [kanaCheck] time (#1698). So does
 * the new-word stop, as the kana stop's does (#1639), with an easy read or without (#1731); only with an easy read,
 * no check and some new words started today is it why the day's done ([doneLine]). The reason is the finish page's, from the same [Pace.today]
 * the card was built from ([DayStop.reason], #1649). Each is a sentence, closed with a full stop (#1764).
 */
internal fun doneSub(done: NextUp.Done<ChapterEntry>, pace: Pace, kanaCheck: String?): String {
    val stop = pace.today(done.tomorrow.newWords).reason
    val check = kanaCheck?.let { "$it." }
    // The day's time stopping it has its own line (#1611), which a check still to come goes under, not over (#1698).
    if (stop == StopReason.REVIEWS) {
        if (check == null) return doneLine(pace, stop)
        // What keeps for tomorrow, or comes back today, stays beside the reason, the reviews past today's limit too
        // (#1412, #1717, #1888): it's [doneLine] whenever there's something to say of what's left.
        val why = if (pace.leftLine == null) "$FULL_DAY_STUDY." else doneLine(pace, stop)
        return "$why\n$check"
    }
    // With none started today, only a chapter bigger than the whole limit stops the day, and "0 new words" isn't why: the
    // line says it as the finish page and the over-limit sheet do.
    if (done.orRead.easy && kanaCheck == null && pace.newToday > 0) return doneLine(pace, stop)
    // Once the day's time is used too, the cards left keep for tomorrow, and the card says so beside the reason, as at
    // the time's own stop (#1802): "19 new words is enough for one day." alone left 4 cards unaccounted for.
    val kept = pace.leftLine?.takeIf { pace.sittingEnds }?.let { " $it." } ?: ""
    val reason = "${pace.stopTitle(StopReason.NEW_WORDS)}.$kept"
    return listOfNotNull(reason, check).joinToString("\n")
}

/**
 * Under Good for today: why the day's done, the new words or the day's time that filled it ([reason], #1611, #1649),
 * and every review done, or once the day's time is used what keeps for tomorrow, as a sitting ending then says (#1412),
 * else the learning cards that come back later today (#1717).
 */
internal fun doneLine(pace: Pace, reason: StopReason?): String {
    val why = if (reason == StopReason.REVIEWS) FULL_DAY_STUDY else newWordCount(pace.newToday)
    // In cards, as the sitting's end counts what keeps ([Pace.reviewsLeft]); short of the day's time, learning cards come
    // back later today, not tomorrow (#1717).
    return pace.leftLine?.let { "$why. $it." } ?: "$why, every review done."
}

/**
 * The lines under Good for today, as Home draws them: the easy read ([timeLeftLine], #1634), then tomorrow's chapter
 * itself, "or read Kenta's Village 6 now", as the warm-ups' stop offers it (#1597, #1611, #1639, #1661).
 */
internal fun doneLineUnder(done: NextUp.Done<ChapterEntry>, pace: Pace? = null): String? =
    listOfNotNull(
        done.easyRead?.let { timeLeftLine(storyChapter(it.item), isOneStory(it.item)) },
        done.shortRead?.let { "or ${shortReadLine(it)}" },
        pace?.let(::doneKeepLine)?.let { "or $it" },
        doneReadOn(done)?.let { "or ${orReadNowLine(it)}" },
    ).joinToString("\n").ifEmpty { null }

/**
 * Good for today's way into the cards left once the day's time is used ([Pace.sittingEnds], #1802): "keep reviewing ·
 * 58 cards", as every way into reviews then says ([Pace.keepReviewingLabel]). The card has just said they keep for
 * tomorrow ([doneLine]), so it's the quieter choice, under any easy read and over reading on. A learner who stopped by
 * the clock otherwise had only the next chapter to tap, with new words, after a full day. Null with none due.
 */
internal fun doneKeepLine(pace: Pace): String? =
    pace.keepReviewingLabel?.takeIf { pace.reviewsDue > 0 }?.replaceFirstChar { it.lowercase() } ?: orPastLimitLine(pace)

/**
 * The reviews past today's limit once today's share is done ([Pace.pastLimitLabel], #1896), as Home's quiet "or" line:
 * "keep reviewing · 24 past today's limit · About 3 minutes", the Review tab's and finish page's offer. Null with none.
 */
internal fun orPastLimitLine(pace: Pace): String? = pace.wayOn().pastLimit?.replaceFirstChar { it.lowercase() }

/**
 * The chapter Good for today offers to read now: tomorrow's, as the finish page's Next is a quiet link under its easy
 * read (#1647), so Home's stop always opens the next chapter too (#1661); an easy read that is tomorrow's is that link.
 */
internal fun doneReadOn(done: NextUp.Done<ChapterEntry>): Candidate<ChapterEntry>? {
    val easy = done.easyRead ?: done.shortRead
    return done.tomorrow.takeUnless { easy != null && it.item == easy.item }
}

private fun orReadNowLine(c: Candidate<ChapterEntry>) = orReadVerb(c) + sentenceName(c.item) + " now"

/**
 * The next round number at or above [n]: 1, 2, 3, 4, 5, 6 or 8 times a power of ten, and even, so its half is whole.
 * Not just 1, 2 or 5: 204 words drew on a scale of 500, flat along the graph's foot (newcomer pass 4).
 */
internal fun niceCeiling(n: Int): Int {
    if (n <= 2) return 2
    val magnitude = 10.0.pow(ceil(log10(n.toDouble())) - 1)
    val step = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).first { it * magnitude >= n } * magnitude
    return ceil(step).toInt().let { if (it % 2 == 0) it else it + 1 }
}

// ------------------------------------------------------------------ recent

/** The last week's new words (vermilion, as new words are everywhere) and grammar (indigo) together. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentSection(d: Dashboard, vm: AppViewModel) {
    val seal = MaterialTheme.colorScheme.primary
    val indigo = MaterialTheme.colorScheme.secondary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Recent", Modifier.weight(1f))
            if (d.recent.isNotEmpty()) {
                KeySwatch(seal, "words")
                Spacer(Modifier.width(10.dp))
                KeySwatch(indigo, "grammar")
            }
        }
        if (d.recent.isEmpty() && d.recentKana.isNotEmpty()) {
            RecentKana(d.recentKana) { vm.openDictionary(kana = true) }
        } else if (d.recent.isEmpty()) {
            Text(
                "Nothing new yet. Words and grammar you meet in stories show up here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Two lines at most, then +N, which opens the row in place to show the rest of the week.
            var expanded by rememberSaveable { mutableStateOf(false) }
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val measurer = rememberTextMeasurer()
                val chipText = MaterialTheme.typography.bodyMedium.copy(fontFamily = Gothic)
                val density = LocalDensity.current
                var items = d.recent
                val shown = if (expanded) {
                    d.recent.size
                } else {
                    with(density) {
                        // A chip is its text plus padding and border; a dp spare each so rounding never wraps a third line.
                        val chrome = (2 * 8 + 2 + 1).dp.toPx()
                        fun width(text: String) = measurer.measure(text, chipText).size.width + chrome
                        val ruby = chipRuby(chipText)
                        // With romaji a grammar chip is drawn a piece at a time, each as wide as the wider of its two.
                        fun pieceWidth(pieces: List<RubyPiece>) = chrome + pieces.sumOf { p ->
                            maxOf(
                                measurer.measure(p.base, chipText).size.width,
                                p.ruby?.takeIf { p.romaji }?.let { measurer.measure(it, ruby).size.width } ?: 0,
                            )
                        }
                        // A word's, as WordPieces sets it.
                        fun wordWidth(word: RecentItem.NewWord) = chrome + chipFit(
                            word.pieces.map { it.box(measurer.measure(it.base, chipText).size.width, measurer.measure(it.ruby ?: " ", ruby).size.width, word.furigana) },
                            chipText.fontSize.toPx(),
                            CHIP_PADDING.toPx(),
                        ).width
                        fun chipWidth(item: RecentItem): Float = when (item) {
                            is RecentItem.NewWord -> wordWidth(item)
                            is RecentItem.NewGrammar -> {
                                val pieces = romajiPieces(item.label, d.unreadKana)
                                if (pieces == null) width(item.label) else pieceWidth(pieces)
                            }
                        }
                        // Grammar keeps to one row, so the words just met always have room (#1398); the rest wait behind +N.
                        val grammar = d.recent.filterIsInstance<RecentItem.NewGrammar>()
                        val grammarKept = maxOf(
                            1,
                            Recent.fitting(grammar.map(::chipWidth), constraints.maxWidth.toFloat(), 6.dp.toPx(), lines = 1) { 0f },
                        )
                        val dropped = grammar.drop(grammarKept).toSet()
                        items = d.recent.filter { it !in dropped } + d.recent.filter { it in dropped }
                        Recent.fitting(
                            items.map(::chipWidth),
                            maxWidth = constraints.maxWidth.toFloat(),
                            gap = 6.dp.toPx(),
                            lines = RECENT_LINES,
                        ) { hidden -> width("+$hidden") }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Once any chip has romaji, the rest keep its line empty, so they share a height and baseline.
                    val reserve = items.take(shown).any {
                        when (it) {
                            is RecentItem.NewWord -> it.pieces.any { p -> p.drawsRuby(it.furigana) }
                            is RecentItem.NewGrammar -> romajiPieces(it.label, d.unreadKana) != null
                        }
                    }
                    for (item in items.take(shown)) when (item) {
                        is RecentItem.NewWord -> Chip(item.title, "Word", seal, seal.copy(alpha = 0.4f), reserve = reserve, word = item) { vm.openWord(item.word.id) }
                        is RecentItem.NewGrammar -> Chip(
                            // Held to whole words; with romaji it's set a word at a time already, from the title as written.
                            item.topic.title.let { if (romajiPieces(it, d.unreadKana) == null) wholeWords(it) else it },
                            "Grammar",
                            indigo,
                            indigo.copy(alpha = 0.45f),
                            indigo.copy(alpha = 0.08f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow),
                            unread = d.unreadKana,
                            reserve = reserve,
                            spoken = WordSpeech.grammarName(item.topic.title, inSentence(item.topic.titleEn)),
                        ) { vm.openGrammar(item.pageId) }
                    }
                    // Muted, like "Show less": what it hides may be words or grammar.
                    if (shown < items.size) Chip("+${items.size - shown}", null, muted, MaterialTheme.colorScheme.outlineVariant, reserve = reserve) { expanded = true }
                    if (expanded) Chip("Show less", null, muted, MaterialTheme.colorScheme.outlineVariant, reserve = reserve) { expanded = false }
                }
            }
        }
    }
}

/**
 * Before any word, the week's kana as chips in plain ink, newest first (#1447): vermilion is for words and indigo
 * for grammar. Two lines at most, then +N. The whole row is one button to the kana chart: a chip a kana was
 * fifteen stops that all went there, each too small to tap (#1574).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentKana(kana: List<String>, onOpen: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val border = MaterialTheme.colorScheme.outlineVariant
    val said = "${kana.size} kana this week, open the Kana chart"
    Box(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = said
                role = Role.Button
                onClick { onOpen(); true }
            }
            .minimumInteractiveComponentSize(),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val chipText = MaterialTheme.typography.bodyMedium.copy(fontFamily = Gothic)
            val shown = with(LocalDensity.current) {
                val chrome = (2 * 8 + 2 + 1).dp.toPx()
                fun width(text: String) = measurer.measure(text, chipText).size.width + chrome
                Recent.fitting(kana.map(::width), constraints.maxWidth.toFloat(), 6.dp.toPx(), RECENT_LINES) { hidden -> width("+$hidden") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in kana.take(shown)) Chip(k, null, ink, border, onClick = null)
                if (shown < kana.size) Chip("+${kana.size - shown}", null, muted, border, onClick = null)
            }
        }
    }
}

/** What a recent item's chip says. */
private val RecentItem.label
    get() = when (this) {
        is RecentItem.NewWord -> title
        is RecentItem.NewGrammar -> topic.title
    }

private const val RECENT_LINES = 2
private val CHIP_RUBY = 10.sp
private val CHIP_PADDING = 8.dp

@Composable
private fun KeySwatch(color: Color, label: String) {
    Box(Modifier.size(8.dp).background(color, RoundedCornerShape(2.dp)))
    Spacer(Modifier.width(4.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** [kind] is what a screen reader is told a recent item is, as its colour shows. Romaji sits over its kana in [unread]. */
@Composable
internal fun Chip(
    text: String,
    kind: String?,
    color: Color,
    border: Color,
    background: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    fontFamily: FontFamily = Gothic,
    unread: Set<String> = emptySet(),
    reserve: Boolean = false,
    /** A word: drawn as its [RecentItem.NewWord.pieces], furigana over its kanji and romaji over its unpractised kana (#1290). */
    word: RecentItem.NewWord? = null,
    /** A grammar topic's pattern with its English as a screen reader says it (#1381). The chip shows the pattern alone (#2099). */
    spoken: AnnotatedString? = null,
    modifier: Modifier = Modifier,
    /** Null for a chip that's only part of a bigger button. */
    onClick: (() -> Unit)?,
) {
    val style = MaterialTheme.typography.bodyMedium
    Column(
        modifier
            .background(background, WashiShape)
            .border(1.dp, border, WashiShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(if (kind != null) Modifier.semantics { stateDescription = kind } else Modifier)
            .then(if (spoken != null) Modifier.clearAndSetSemantics { this.text = spoken; stateDescription = kind.orEmpty() } else Modifier)
            .padding(horizontal = CHIP_PADDING, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (word != null) {
            WordPieces(word, style.copy(fontFamily = fontFamily, color = color), reserve)
        } else if (romajiPieces(text, unread) == null) {
            // As tall as the romaji over a neighbour's kana; nothing to say.
            if (reserve) Text(" ", style = style, fontSize = CHIP_RUBY, lineHeight = RUBY_LINE, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            Text(text, style = style, fontFamily = fontFamily, color = color)
        } else {
            // Said as written, not a kana at a time.
            RomajiText(AnnotatedString(text), unread, style.copy(fontFamily = fontFamily, color = color))
        }
    }
}

/**
 * A recent word as the reader draws one: its readings over its pieces, placed by [chipFit], so a wide one runs over
 * the kana beside it rather than split the word (#1545). A word too long for the chip, at large text, wraps between
 * pieces. Furigana is quieter than romaji and, once the word's mastered, only takes its room when [reserve] says a
 * neighbour's reading does. A screen reader says the reading while it shows.
 */
@Composable
private fun WordPieces(word: RecentItem.NewWord, style: TextStyle, reserve: Boolean) {
    val color = style.color.takeOrElse { LocalContentColor.current }
    val spoken = word.pieces.joinToString("") { if (word.furigana && !it.romaji) it.ruby ?: it.base else it.base }.replace("(する)", "する")
    val drawn = word.pieces.any { it.drawsRuby(word.furigana) }
    Layout({
        for (piece in word.pieces) {
            Text(
                text = piece.ruby?.takeIf { piece.drawsRuby(word.furigana) } ?: " ",
                style = chipRuby(style),
                maxLines = 1,
                softWrap = false,
                // Romaji is read, not glanced at like furigana, so it's full strength, as in the reader.
                color = if (piece.romaji) color else color.softened(RUBY_FADE),
            )
            Text(piece.base, style = style, color = color, softWrap = false)
        }
    }, Modifier.japaneseSpeech(spoken)) { measurables, constraints ->
        val placed = measurables.map { it.measure(Constraints()) }
        val rubies = placed.filterIndexed { k, _ -> k % 2 == 0 }
        val bases = placed.filterIndexed { k, _ -> k % 2 == 1 }
        val boxes = word.pieces.mapIndexed { n, piece -> piece.box(bases[n].width, rubies[n].width, word.furigana) }
        val em = style.fontSize.toPx()
        val pad = CHIP_PADDING.toPx()
        val lines = chipLines(boxes, em, pad, constraints.maxWidth)
        val fits = lines.map { chipFit(boxes.slice(it), em, pad) }
        val width = constraints.constrainWidth(fits.maxOfOrNull { it.width } ?: 0)
        val rubyHeight = if (drawn || reserve) rubies.maxOfOrNull { it.height } ?: 0 else 0
        val lineHeight = rubyHeight + (bases.maxOfOrNull { it.height } ?: 0)
        layout(width, constraints.constrainHeight(lineHeight * lines.size)) {
            lines.forEachIndexed { row, line ->
                val fit = fits[row]
                var x = (width - fit.width) / 2
                line.forEachIndexed { k, n ->
                    val place = fit.places[k]
                    val baseX = x + place.baseAt.roundToInt()
                    // The reading centred on its text, which may overhang the kana or the chip's padding beside it.
                    if (rubyHeight > 0) rubies[n].placeRelative(baseX + (bases[n].width - rubies[n].width) / 2 + place.shift.roundToInt(), row * lineHeight)
                    bases[n].placeRelative(baseX, row * lineHeight + rubyHeight)
                    x += fit.widths[k]
                }
            }
        }
    }
}

private fun chipRuby(style: TextStyle) = style.copy(fontSize = CHIP_RUBY, lineHeight = RUBY_LINE)

/**
 * A chip's line of a word placed as a lesson places Japanese among English ([RubyFit.amongEnglish]), its text [em]
 * wide a character: the chip's padding, [pad] wide either side, is room its end readings may run into.
 */
private fun chipFit(pieces: List<RubyBox>, em: Float, pad: Float): WordFit =
    RubyFit.amongEnglish(listOf(pieces), em, before = pad, after = pad).single()

/** The pieces on each line of a word [maxWidth] wide: as many as fit, one at least. */
private fun chipLines(pieces: List<RubyBox>, em: Float, pad: Float, maxWidth: Int): List<IntRange> {
    val lines = ArrayList<IntRange>()
    var from = 0
    for (i in 1 until pieces.size) {
        if (chipFit(pieces.subList(from, i + 1), em, pad).width > maxWidth) {
            lines += from until i
            from = i
        }
    }
    lines += from until pieces.size
    return lines
}
