package ca.danielpower.jstudy.ui

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
 */
@Composable
fun ReportButton(vm: AppViewModel, leadsInto: Long? = null, about: () -> FeedbackContext) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // A double tap would open the page twice.
    var lastTap by remember { mutableStateOf<Long?>(null) }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
        WashiIconButton(WashiIcons.Flag, REPORT_PROBLEM, {
            val now = SystemClock.elapsedRealtime()
            if (lastTap.let { it == null || now - it >= 1_000 }) {
                lastTap = now
                val asked = about()
                scope.launch {
                    val url = vm.feedbackUrl(asked, leadsInto)
                    // A phone with no browser has nowhere to send it; nothing else to do then.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        })
    }
}

/**
 * What the reader reports: the chapter (or the lesson), the page showing ([page] of [pages], from 0), and the line the
 * open word or sentence is in, with the word when it's a word ([wordOpen]), else the page's first line ([first]).
 */
internal fun readerFeedback(
    state: Screen.StoryReader,
    page: Int?,
    pages: Int?,
    open: Pair<Int, Int>?,
    wordOpen: Boolean,
    first: Pair<Int, Int>?,
): FeedbackContext {
    val reading = state.reading
    val lesson = reading.lesson
    // A lesson is reported as itself, not as the chapter it leads into.
    val entry = state.chapter?.takeIf { lesson == null }
    val at = open ?: first
    val p = at?.first?.takeIf { it < reading.paragraphs.size }
    val word = open?.takeIf { wordOpen }?.let { reading.word(it.first, it.second) }
    return FeedbackContext(
        screen = when {
            state.impact != null -> "Chapter end page"
            lesson != null -> "Lesson"
            else -> "Reader"
        },
        story = entry?.series?.title,
        chapter = entry?.chapter?.number,
        chapterTitle = reading.story.title.takeIf { lesson == null },
        chapterId = reading.story.pathId.takeIf { lesson == null },
        page = page?.plus(1)?.takeIf { state.impact == null },
        pages = pages?.takeIf { state.impact == null },
        line = p?.plus(1),
        speaker = p?.let { reading.speakers.getOrNull(it) },
        lineText = p?.let { reading.paragraphs[it].joinToString("") { w -> w.surface } },
        word = word?.let { feedbackWord(reading, it) },
        lesson = lesson?.let { "${it.title} (${it.titleEn}) · ${it.id}" },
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
