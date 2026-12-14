package ca.danielpower.jstudy.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.FeedbackContext
import ca.danielpower.jstudy.core.FeedbackWord
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import kotlinx.coroutines.launch

const val REPORT_PROBLEM = "Report a problem"

/**
 * "Report a problem" (#2098): a flag that opens a prefilled GitHub issue in the browser, with where you were ([about],
 * read at the tap, so it's the page and word showing then; [leadsInto] the chapter a lesson opens before, by story id).
 * The app holds no token and sends nothing itself. In quiet ink, as it's a side action beside the gear and Undo.
 * A bare flag reads like "mark for later", so holding it names it (#2130).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReportButton(vm: AppViewModel, leadsInto: Long? = null, about: () -> FeedbackContext) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // A double tap would open the page twice.
    var lastTap by remember { mutableStateOf<Long?>(null) }
    // An icon button's size and shape, with the long press it doesn't have. A toast names it: Material's tooltip, and
    // any popup, reads a library string the JVM tests can't load.
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClickLabel = "Show the name", onLongClick = { Toast.makeText(context, REPORT_PROBLEM, Toast.LENGTH_SHORT).show() }) {
                val now = SystemClock.elapsedRealtime()
                if (lastTap.let { it == null || now - it >= 1_000 }) {
                    lastTap = now
                    val asked = about()
                    scope.launch {
                        val url = vm.feedbackUrl(asked, leadsInto)
                        // A phone with no browser has nowhere to send it; nothing else to do then.
                        runCatching { context.startActivity(inBrowser(context, url)) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(WashiIcons.Flag, contentDescription = REPORT_PROBLEM, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

/**
 * [url] for the default browser by name, so an app that claims GitHub's links can't take it (#2130): the GitHub app
 * opens its own new-issue screen, without what the URL fills in. With no browser found, whatever opens links.
 */
private fun inBrowser(context: Context, url: String): Intent {
    // Any site no app claims: what opens it is a browser. Where none is the default the answer is Android's chooser.
    val anySite = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE)
    val packages = context.packageManager
    val browsers = packages.queryIntentActivities(anySite, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
    val default = packages.resolveActivity(anySite, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    return Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .setPackage(default?.takeIf { it in browsers } ?: browsers.firstOrNull())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/**
 * What the reader reports: the chapter (or the lesson), the page showing as the reader numbers it ([page], from 0, of
 * [pages] counting the stamp's), and the line the open word or sentence is in, with the word when it's a word
 * ([wordOpen]), else the page's first line ([first]). The Finish page and the end page have no page or line, and a
 * lesson, which has no pages, says what's [onScreen].
 */
internal fun readerFeedback(
    state: Screen.StoryReader,
    page: Int?,
    pages: Int?,
    open: Pair<Int, Int>?,
    wordOpen: Boolean,
    first: Pair<Int, Int>?,
    onScreen: List<String> = emptyList(),
): FeedbackContext {
    val reading = state.reading
    val lesson = reading.lesson
    // A lesson is reported as itself, not as the chapter it leads into.
    val entry = state.chapter?.takeIf { lesson == null }
    // The page's numbers, none on the Finish page, which holds the stamp and no text.
    val numbers = if (page != null && pages != null) pageNumbers(page, pages) else null
    val finishPage = lesson == null && state.impact == null && page != null && numbers == null
    val at = if (state.impact != null || finishPage) null else open ?: first
    val p = at?.first?.takeIf { it < reading.paragraphs.size }
    val word = open?.takeIf { wordOpen }?.let { reading.word(it.first, it.second) }
    return FeedbackContext(
        screen = when {
            state.impact != null -> "Chapter end page"
            lesson != null -> "Lesson"
            finishPage -> "Finish page"
            else -> "Reader"
        },
        story = entry?.series?.title,
        chapter = entry?.chapter?.number,
        chapterTitle = reading.story.title.takeIf { lesson == null },
        chapterId = reading.story.pathId.takeIf { lesson == null },
        page = numbers?.first?.takeIf { state.impact == null },
        pages = numbers?.second?.takeIf { state.impact == null },
        line = p?.plus(1),
        speaker = p?.let { reading.speakers.getOrNull(it) },
        lineText = p?.let { reading.paragraphs[it].joinToString("") { w -> w.surface } },
        word = word?.let { feedbackWord(reading, it) },
        lesson = lesson?.let { "${it.title} (${it.titleEn}) · ${it.id}" },
        onScreen = onScreen.takeIf { lesson != null && state.impact == null }.orEmpty(),
    )
}

private fun feedbackWord(reading: StoryReading, word: ca.danielpower.jstudy.core.ReadingWord): FeedbackWord {
    val entry = reading.shownEntry(word)
    val sense = if (word.kind == WordKind.NAME) reading.names[word.surface]
    else entry?.let { reading.paneSenses(it, word).firstOrNull()?.second?.joinToString("; ") }
    return FeedbackWord(
        surface = word.surface,
        form = word.lemma.takeIf { it.isNotEmpty() && it != word.surface },
        reading = entry?.kana ?: word.reading.takeIf { it.isNotEmpty() },
        sense = sense,
        id = entry?.id ?: word.wordId,
    )
}

/** What a review card reports: its word as the card heads it, its reading, which way it asks and its meaning. */
internal fun cardFeedback(state: Screen.Review): FeedbackContext {
    val c = state.current
    val way = if (c.card.direction == ca.danielpower.jstudy.core.Direction.PRODUCTION) "English → Japanese" else "Japanese → English"
    val head = c.written ?: c.word.display
    val card = listOfNotNull("$head 【${c.kana ?: c.word.kana}】", way, cardGloss(c.word), if (state.revealed) "answer showing" else "question showing", "card ${c.card.id}, JMdict ${c.word.id}")
    return FeedbackContext(screen = "Review card", card = card.joinToString(" · "))
}
