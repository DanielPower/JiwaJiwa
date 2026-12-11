package ca.danielpower.jstudy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.ceil

private val CELL = 13.dp
private val GAP = 3.dp
private val SHAPE = RoundedCornerShape(2.dp)

/**
 * Word card answers each study day, one column per week ending with this week,
 * Sunday at the top. A day with only reading or kana shows lightest, so the
 * map agrees with the streak and Stats (#1250). Tap a day to see its count: the one nearest the
 * tap, as the squares are too small to aim at.
 */
@Composable
fun StudyHeatmap(answersPerDay: Map<Long, Int>, readDays: Set<Long>, kanaDays: Set<Long>, today: Long) {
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
            val fit = ((maxWidth + GAP) / (CELL + GAP)).toInt().coerceIn(1, 53)
            val window = heatmapWindow(first, today, fit)
            val weeks = window.weeks
            val firstDay = window.firstDay
            val days = (today - firstDay).toInt() + 1
            val studied = (firstDay..today).count { (answersPerDay[it] ?: 0) > 0 || it in readDays || it in kanaDays }
            val chart = Modifier.fillMaxWidth().chart(studyDaysSummary(studied, window.shownWeeks)) { at, _ ->
                val day = firstDay + nearestDay(at.x, at.y, (CELL + GAP).toPx(), GAP.toPx(), days)
                selected = if (selected == day) null else day
            }
            // Whole or not at all at a page's foot: at large text the Review tab's fold cut it to a row or two (#1732).
            Row(chart.wholeAtFold(), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                for (week in 0 until weeks) {
                    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                        for (row in 0 until 7) {
                            val day = firstDay + week * 7L + row
                            if (day > today || (first != null && day < first)) {
                                Spacer(Modifier.size(CELL))
                            } else {
                                Cell(
                                    color = color(answersPerDay[day] ?: 0, day in readDays || day in kanaDays),
                                    outlined = day == selected || (selected == null && day == today),
                                    size = CELL,
                                )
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
                    Cell(if (level == 0) empty else full.copy(alpha = level / 4f), outlined = false, size = 10.dp)
                    Spacer(Modifier.width(2.dp))
                }
                Spacer(Modifier.width(2.dp))
                Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Cell(color: Color, outlined: Boolean, size: Dp) {
    var modifier = Modifier.size(size).background(color, SHAPE)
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

/** The weeks the study days grid draws: [weeks] columns from the Sunday [firstDay], [shownWeeks] of them up to this week and any others still to come. */
internal data class HeatmapWindow(val firstDay: Long, val weeks: Int, val shownWeeks: Int)

/** Fewest weeks drawn while there's less history than that. */
internal const val MIN_HEATMAP_WEEKS = 8

/**
 * Starts at the week of the first study day, [first], until there are [MIN_HEATMAP_WEEKS] to show, so a new
 * learner isn't given months of empty squares; after that the latest [fit] weeks, ending with this one (#1330).
 */
internal fun heatmapWindow(first: Long?, today: Long, fit: Int): HeatmapWindow {
    // Sunday = 0, so a day's row is its day of week.
    fun sunday(day: Long) = day - LocalDate.ofEpochDay(day).dayOfWeek.value % 7
    val thisWeek = sunday(today)
    val span = if (first == null) 1 else ((thisWeek - sunday(first)) / 7).toInt() + 1
    val weeks = maxOf(span, MIN_HEATMAP_WEEKS).coerceAtMost(fit)
    val shown = span.coerceAtMost(weeks)
    return HeatmapWindow(if (shown == span) thisWeek - 7L * (span - 1) else thisWeek - 7L * (weeks - 1), weeks, shown)
}
