package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.SheetLead
import ca.danielpower.jstudy.core.lockWords
import ca.danielpower.jstudy.core.lockGrammar
import ca.danielpower.jstudy.core.commonSourcesLine
import ca.danielpower.jstudy.core.lockTopicRows
import ca.danielpower.jstudy.core.lockRow
import ca.danielpower.jstudy.core.lockSources
import ca.danielpower.jstudy.core.chapterName

/**
 * A lock sheet's folds and scroll, kept by the screen under it: the sheet's window has a saved-state registry of
 * its own, so state remembered inside it is lost when a word opened from it covers the screen (#973). [words]
 * is null until you open or close the word fold, which starts open unless the lessons fold.
 */
@Stable
internal class LockFolds(later: MutableState<Boolean>, words: MutableState<Boolean?>, val scroll: ScrollState) {
    var later by later
    var words by words
}

/** [LockFolds] for [lock]'s chapter, saveable, so they last while its screen's visit does. */
@Composable
internal fun rememberLockFolds(lock: LockInfo?): LockFolds {
    val chapter = lock?.entry?.chapter?.story?.id
    val later = rememberSaveable(chapter) { mutableStateOf(false) }
    val words = rememberSaveable(chapter) { mutableStateOf<Boolean?>(null) }
    val scroll = rememberSaveable(chapter, saver = ScrollState.Saver) { ScrollState(0) }
    return remember(later, words, scroll) { LockFolds(later, words, scroll) }
}

/** What a locked chapter is missing, and the open chapters that have the most of it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockSheet(lock: LockInfo, vm: AppViewModel, folds: LockFolds) {
    val entry = lock.entry
    val gap = entry.gap
    Column(
        Modifier.fillMaxWidth().verticalScroll(folds.scroll).padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(if (entry.series.single) "Locked" else "Chapter ${entry.chapter.number} · locked")
        Text(entry.chapter.story.title, style = MaterialTheme.typography.titleLarge)
        // Waiting for an earlier chapter (#800): only that, since its words and lessons change once that's read.
        lock.first?.let { first ->
            Text("Read chapter ${first.chapter.number} first. The story's chapters come in order.", style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(WashiShape)
                    .clickable(role = Role.Button) { if (first.ready) { vm.closeLock(); vm.openStory(first.story.id) } else vm.showLock(first.chapter.story.id) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeldLine("Ch. ${first.chapter.number} · ${first.chapter.story.title}", Modifier.weight(1f)) { shown, held -> Text(shown, style = MaterialTheme.typography.bodyLarge, modifier = held) }
                Text("›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            return@Column
        }
        for (line in lockGrammar(entry, lock.grammar, lock.commonOf, lock.own, lock.earlier)) Text(line, style = MaterialTheme.typography.bodyMedium)
        // A row a topic, to the nearest open chapter that brings it in, lesson first. No row for a gated one.
        // Past a few, only those you can tap now, with the rest folded ([lockTopicRows]).
        val (shownRows, foldedRows) = lockTopicRows(lock.grammar)
        val laterOpen = folds.later
        val rows = if (laterOpen) shownRows + foldedRows else shownRows
        if (rows.isNotEmpty()) Column {
            for (t in rows) {
                val open = t.open
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WashiShape)
                        .then(if (open == null) Modifier else Modifier.clickable(role = Role.Button) { vm.closeLock(); vm.openStory(open.story.id) })
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeldLine(lockRow(t), Modifier.weight(1f)) { shown, held -> Text(shown, style = MaterialTheme.typography.bodyLarge, modifier = held) }
                    if (open != null) Text("›", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (foldedRows.isNotEmpty()) {
            val label = if (shownRows.isEmpty()) "Lessons it waits on" else "Other lessons"
            FoldRow("$label · ${foldedRows.size}", laterOpen) { folds.later = !laterOpen }
        }
        // Gated: the chapters that would raise its count, as only the common words do (#633).
        if (lock.commonOf != null) {
            Text(commonSourcesLine(lock.commonSources.size), style = MaterialTheme.typography.bodyMedium)
            if (lock.commonSources.isNotEmpty()) Column {
                for ((source, count) in lock.commonSources) SourceRow(source, count, vm)
            }
        }
        // With many lessons to go, its words are a long list it won't open on anyway: fold them too.
        val wordsOpen = folds.words ?: foldedRows.isEmpty()
        if (gap.words.size > gap.allowance) {
            Text(
                lockWords(gap.words.size, gap.allowance, lock.earlier, grammarToo = gap.grammarLocked),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (foldedRows.isNotEmpty()) FoldRow("Its new words · ${lock.words.size}", wordsOpen) { folds.words = !wordsOpen }
            if (wordsOpen) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Words not met yet, so a kanji one has its reading beside it, as on a chapter's end page.
                for ((id, word, reading, meaning) in lock.words) {
                    Row(
                        Modifier
                            .minimumInteractiveComponentSize()
                            .clip(WashiShape)
                            // Opens the word's page; Back returns to this sheet ([AppViewModel.openWord]).
                            .clickable(role = Role.Button) { vm.openWord(id, fromLock = true) }
                            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(word, reading, meaning).joinToString(", ") }
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, WashiShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // The chip's description has both, so they aren't read again (#1153).
                        Text(word, fontFamily = Gothic, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics {})
                        if (reading != null) {
                            Text(reading, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            }
        }
        val sources = lockSources(lock, wordsOpen)
        if (sources.isNotEmpty()) {
            SectionLabel("Pick them up faster", Modifier.padding(top = 8.dp))
            for ((source, count) in sources) SourceRow(source, count, vm)
        }
    }
}

/** A lock sheet's row for an open chapter with [count] of the words it's about: tapping it opens the chapter. */
@Composable
private fun SourceRow(source: ChapterEntry, count: Int, vm: AppViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(WashiShape)
            .clickable(role = Role.Button) {
                vm.closeLock()
                vm.openStory(source.story.id)
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chapterName(source), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(if (count == 1) "1 of them" else "$count of them", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** A chapter that would take you past today's limit: something with nothing new first, or read it anyway. */
@Composable
fun LimitSheet(prompt: LimitPrompt, vm: AppViewModel) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel(listOfNotNull(prompt.chapter, "A lot for one day").joinToString(" · "))
        Text(prompt.title, style = MaterialTheme.typography.titleLarge)
        Text(
            prompt.line,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // A suggestion, not a lock: the alternative leads, and reading anyway is one tap.
        PrimaryButton(onClick = { vm.limitLead(prompt) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(limitLeadLabel(prompt.lead))
        }
        SecondaryButton(onClick = { vm.openStory(prompt.storyId, anyway = true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Read it anyway")
        }
    }
}

/** The over-limit sheet's main button ([DayStop.sheetLead]): with nothing to review, the day's stop, never "Review instead" (#1626). */
fun limitLeadLabel(lead: SheetLead): String = when (lead) {
    SheetLead.EASY_READ -> "Pick an easy read"
    SheetLead.REVIEWS -> "Review instead"
    SheetLead.GOOD_FOR_TODAY -> "Good for today"
}
