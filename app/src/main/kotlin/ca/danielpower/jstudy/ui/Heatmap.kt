package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.Streak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil

private val SHAPE = RoundedCornerShape(2.dp)
private val CELL_HEIGHT = 28.dp
private val CELL_MIN_WIDTH = 13.dp
// Wide enough to fill a phone's row, short of a stretched tile on a tablet.
private val CELL_MAX_WIDTH = 48.dp
private val GAP = 4.dp
// Between a heading and the calendar, as the Review tab spaces its sections.
private val HEADING_GAP = 10.dp

/**
 * Word card answers each study day, as a calendar: a row a week, Monday to Sunday as Home's streak, the latest
 * [CALENDAR_WEEKS] of them (#1807). A day with only reading or kana shows lightest, so the map agrees with the streak
 * and Stats (#1250). Tap a day to see its count: the one nearest the tap. A [heading] goes with the calendar, so at a
 * page's foot the two wait below it together, never the heading alone over a blank gap.
 */
@Composable
fun StudyHeatmap(answersPerDay: Map<Long, Int>, readDays: Set<Long>, kanaDays: Set<Long>, today: Long, heading: @Composable () -> Unit = {}) {
    var selected by remember(today) { mutableStateOf<Long?>(null) }
    val max = answersPerDay.values.maxOrNull() ?: 0
    val first = remember(answersPerDay, readDays, kanaDays) {
        (answersPerDay.filterValues { it > 0 }.keys + readDays + kanaDays).minOrNull()
    }
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val full = MaterialTheme.colorScheme.primary

    fun color(count: Int, other: Boolean): Color {
        if (count <= 0 || max == 0) return if (other) full.copy(alpha = 1 / 4f) else empty
        // Four steps, relative to the busiest day shown.
        val level = ceil(4.0 * count / max).toInt().coerceIn(1, 4)
        return full.copy(alpha = level / 4f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val window = heatmapWindow(first, today)
            val weeks = window.weeks
            val firstDay = window.firstDay
            val days = (today - firstDay).toInt() + 1
            val studied = (firstDay..today).count { (answersPerDay[it] ?: 0) > 0 || it in readDays || it in kanaDays }
            val summary = studyDaysSummary(studied, weeks)
            // The row filled, so the calendar never sits in a corner of it (#1807).
            val width = ((maxWidth - GAP * 6) / 7).coerceIn(CELL_MIN_WIDTH, CELL_MAX_WIDTH)
            val chart = Modifier.chart(summary) { at, _ ->
                val day = firstDay + nearestCalendarDay(
                    at.x, at.y, (width + GAP).toPx(), (CELL_HEIGHT + GAP).toPx(), GAP.toPx(), weeks,
                    (first ?: today) - firstDay, days - 1,
                )
                selected = if (selected == day) null else day
            }
            // At a page's foot the calendar is cut between rows, never through one, so it starts above the fold with
            // what fits and the rest waits below under "More below": waiting whole left a quarter of the Review tab
            // blank over that line (#2050; #1732's half rows are still never shown). The heading, the days' initials
            // and the first row go together, so the heading is never left alone over a gap.
            val top = remember { FoldGroup() }
            Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                Box(Modifier.fillMaxWidth().wholeAtFold(top).padding(bottom = HEADING_GAP - GAP)) { heading() }
                Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    // The days' initials, which a screen reader isn't given: the chart says what it shows.
                    Row(Modifier.wholeAtFold(top).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(GAP)) {
                        for (column in 0 until 7) {
                            Text(
                                DayOfWeek.MONDAY.plus(column.toLong()).getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.width(width),
                            )
                        }
                    }
                    Column(chart, verticalArrangement = Arrangement.spacedBy(GAP)) {
                        for (week in 0 until weeks) {
                            Row(Modifier.wholeAtFold(top.takeIf { week == 0 }), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                                for (column in 0 until 7) {
                                    val day = firstDay + week * 7L + column
                                    if (day > today || (first != null && day < first)) {
                                        Spacer(Modifier.size(width, CELL_HEIGHT))
                                    } else {
                                        Cell(
                                            color = color(answersPerDay[day] ?: 0, day in readDays || day in kanaDays),
                                            outlined = day == selected || (selected == null && day == today),
                                            width = width,
                                            height = CELL_HEIGHT,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.wholeAtFold(), verticalAlignment = Alignment.CenterVertically) {
            val day = selected ?: today
            val count = answersPerDay[day] ?: 0
            val date = if (day == today) {
                "today"
            } else {
                "on " + LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
            }
            Text(
                studyDayLine(count, day in readDays, day in kanaDays, date),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // The key to the colours, which a screen reader isn't given.
            Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                for (level in 0..4) {
                    Cell(if (level == 0) empty else full.copy(alpha = level / 4f), outlined = false, width = 10.dp, height = 10.dp)
                    Spacer(Modifier.width(2.dp))
                }
                Spacer(Modifier.width(2.dp))
                Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Cell(color: Color, outlined: Boolean, width: Dp, height: Dp) {
    var modifier = Modifier.size(width, height).background(color, SHAPE)
    if (outlined) modifier = modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, SHAPE)
    Spacer(modifier)
}

/**
 * The line under the study days for one day. It counts answers, not cards, as one card is answered many times (#1227),
 * and only word answers. Reading and kana get no count: a chapter keeps only the last time it was read.
 */
internal fun studyDayLine(answers: Int, read: Boolean, kana: Boolean, date: String): String {
    val parts = listOfNotNull(
        (if (answers == 1) "1 answer" else "$answers answers").takeIf { answers > 0 },
        "some kana".takeIf { kana },
        "some reading".takeIf { read },
    )
    if (parts.isEmpty()) return "Nothing studied $date"
    val all = if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    return "${all.replaceFirstChar { it.uppercase() }} $date"
}

/** What a screen reader says for the study days: how many of the [weeks] shown have a mark. */
internal fun studyDaysSummary(studied: Int, weeks: Int): String {
    val span = if (weeks == 1) "the last week" else "the last $weeks weeks"
    val days = when (studied) {
        0 -> "no study days"
        1 -> "1 study day"
        else -> "$studied study days"
    }
    return "Chart: $days in $span"
}

/** The weeks the study days calendar draws: [weeks] rows from the Monday [firstDay], the last of them this week. */
internal data class HeatmapWindow(val firstDay: Long, val weeks: Int)

/**
 * Most weeks drawn, a row each. Past them the calendar keeps to the latest, so it never turns into a block of
 * unlabelled columns (#1807); Stats has the longer view.
 */
internal const val CALENDAR_WEEKS = 6

/**
 * From the week of the first study day, [first], to this week, so a new learner isn't given months of empty squares,
 * and at most the latest [CALENDAR_WEEKS]. Weeks start on Monday, as Home's streak does ([Streak.weekOf]).
 */
internal fun heatmapWindow(first: Long?, today: Long): HeatmapWindow {
    val thisWeek = Streak.weekOf(today)
    val span = if (first == null) 1 else ((thisWeek - Streak.weekOf(first)) / 7).toInt() + 1
    val weeks = span.coerceIn(1, CALENDAR_WEEKS)
    return HeatmapWindow(thisWeek - 7L * (weeks - 1), weeks)
}

/**
 * The index from the first Monday of the day nearest ([x], [y]) in a calendar of [weeks] rows of seven, [xPitch]
 * apart across and [yPitch] down, with [gap] between them: never before the first study day, [from], or after today,
 * [to].
 */
internal fun nearestCalendarDay(x: Float, y: Float, xPitch: Float, yPitch: Float, gap: Float, weeks: Int, from: Long, to: Int): Int {
    val day = nearestCell(y, yPitch, gap, weeks) * 7 + nearestCell(x, xPitch, gap, 7)
    return day.coerceIn(from.toInt().coerceAtMost(to), to)
}
