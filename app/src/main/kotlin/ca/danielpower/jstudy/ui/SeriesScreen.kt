package ca.danielpower.jstudy.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.ChapterArt
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.drawsRuby
import ca.danielpower.jstudy.data.CastNames
import ca.danielpower.jstudy.data.LinePreview
import ca.danielpower.jstudy.core.startReason
import ca.danielpower.jstudy.core.warmUpKana
import ca.danielpower.jstudy.core.lockReason
import ca.danielpower.jstudy.core.topicLabel

// ------------------------------------------------------------------ a story's chapters

/**
 * A story with more than one chapter: what it's about, who you've met, and
 * its chapters, scrolled to the next one to read. A locked chapter opens a
 * sheet saying what it's missing.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(state: Screen.Series, vm: AppViewModel) {
    val entry = state.entry
    // Its first chapters, when they're already at your level, fold away; a story that's all at your level shows whole.
    val folded = entry.chapters.filter { it.atLevel }.takeIf { it.size < entry.chapters.size }.orEmpty()
    val chapters = entry.chapters.drop(folded.size)
    var foldOpen by rememberSaveable { mutableStateOf(false) }
    val start = (entry.next ?: chapters.firstOrNull { !it.read })?.let { chapters.indexOf(it) }?.takeIf { it >= 0 }
    val list = rememberLazyListState()
    // Only as far down as it takes to show the next chapter, at the bottom: the header and the chapter
    // just read stay above it while they fit. Once, so turning the phone keeps where you'd scrolled to.
    var placed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (placed) return@LaunchedEffect
        placed = true
        val target = chapterItem(start ?: return@LaunchedEffect, folded.size, foldOpen)
        list.scrollToItem(target)
        val info = list.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return@LaunchedEffect
        list.scrollBy(-(info.viewportEndOffset - info.afterContentPadding - row.offset - row.size).toFloat())
    }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        item {
            // A story all at your level has no count, so it doesn't look unread.
            SeriesHeader(
                entry.series.title,
                entry.series.blurb,
                state.cast?.chips().orEmpty(),
                entry.moreCast,
                (if (entry.series.prologue) "Warm-ups" else "Chapters").let { if (entry.atLevel) it else "$it · ${chapters.count { it.read }} of ${chapters.size} read" },
                vm::storyBackPressed,
                cover = ChapterArt.cover(entry.series.id),
            )
        }
        if (folded.isNotEmpty()) {
            item(key = "at-level") {
                Row(
                    Modifier.fillMaxWidth().clip(WashiShape)
                        .clickable(role = Role.Button) { foldOpen = !foldOpen }
                        .semantics { stateDescription = if (foldOpen) "Expanded" else "Collapsed" }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SectionLabel("Already at your level · ${folded.size}")
                        Text(startReason(PathStart(0, folded.size))!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(
                        if (foldOpen) WashiIcons.Up else WashiIcons.Down,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (foldOpen) {
                items(folded, key = { it.story.id }) { chapter ->
                    ChapterRow(chapter, entry.chapters, next = false, why = false, line = state.lines[chapter.chapter.story.id], onClick = { vm.openStory(chapter.story.id) })
                }
            }
        }
        // Only the first locked chapter says why: the rest would mostly repeat it.
        val firstLocked = chapters.firstOrNull { !it.ready && !it.read }
        items(chapters, key = { it.story.id }) { chapter ->
            ChapterRow(
                chapter,
                entry.chapters,
                next = chapter === entry.next,
                why = chapter === firstLocked,
                line = state.lines[chapter.chapter.story.id],
                onClick = { if (chapter.ready || chapter.read) vm.openStory(chapter.story.id) else vm.showLock(chapter.chapter.story.id) },
            )
        }
    }
    val lockFolds = rememberLockFolds(state.lock)
    state.lock?.let { lock ->
        ModalBottomSheet(onDismissRequest = vm::closeLock, modifier = Modifier.statusBarsPadding(), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
            LockSheet(lock, vm, lockFolds)
        }
    }
}

/** The list item [chapter] (of those not folded away) is on, after the header and the fold's row and rows. */
internal fun chapterItem(chapter: Int, folded: Int, foldOpen: Boolean) =
    1 + (if (folded == 0) 0 else 1 + if (foldOpen) folded else 0) + chapter

/** A name on a chip: its pieces with the reading each one draws over it, if any, and what a screen reader says. */
internal data class CastName(val pieces: List<List<RubyPiece>>, val said: String)

/** Each name as the reader would draw it over a line: furigana over its kanji, romaji over the kana not practised (#1450). */
internal fun CastNames.chips(): List<CastName> = names.map { words ->
    val drawn = words.indices.map { i ->
        val shows = reading.showsRuby(words[i])
        reading.pieces(words, i).map { if (it.drawsRuby(shows)) it else it.copy(ruby = null) }
    }
    CastName(drawn, drawn.flatten().joinToString("") { if (it.romaji) it.base else it.ruby ?: it.base })
}

/**
 * A story page's header, kept short so the chapters start high on a phone (#869): Back beside the
 * title, then what it's about, then the people met on one line that slides sideways (wrapping
 * at large text, where sliding is hard to use). It scrolls away with the list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesHeader(title: String, blurb: String, cast: List<CastName>, moreCast: Boolean, chaptersLabel: String, onBack: () -> Unit, cover: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            WashiIconButton(WashiIcons.Back, "Back", onBack)
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        }
        // The cover, a 2:1 crop across the page, at text size 1.0 only: at large text the header's already long (#2187).
        // No file, no banner: the blurb follows the title as before.
        if (artShipped(cover)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                ArtTile(cover, maxWidth, maxWidth / 2)
            }
        }
        if (blurb.isNotEmpty()) {
            Text(blurb, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (cast.isNotEmpty()) {
            // Room over every name once any has a reading, so the chips stay one height.
            val reserve = cast.any { name -> name.pieces.any { word -> word.any { it.ruby != null } } }
            val chips: @Composable () -> Unit = {
                for (name in cast) CastChip(name, reserve)
                if (moreCast) CastChip(MORE_CAST, reserve, dashed = true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionLabel("People so far")
                if (largeText()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurface)
        SectionLabel(chaptersLabel)
    }
}

private val MORE_CAST = CastName(listOf(listOf(RubyPiece("？", null))), "？")

@Composable
private fun CastChip(name: CastName, reserve: Boolean, dashed: Boolean = false) {
    val color = if (dashed) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current
    val style = MaterialTheme.typography.labelLarge.copy(fontFamily = Gothic, color = color)
    // A pill on one line; with a reading's line over the name, still not a circle at large text.
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .background(if (dashed) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow, shape)
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .japaneseSpeech(name.said),
    ) {
        name.pieces.forEachIndexed { i, word ->
            // Two words' romaji never touch and read as one (kimura san).
            if (i > 0 && word.any { it.romaji }) Spacer(Modifier.width(4.dp))
            for (piece in word) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (reserve) Text(
                        piece.ruby ?: " ",
                        fontSize = CAST_RUBY,
                        lineHeight = RUBY_LINE,
                        fontFamily = Gothic,
                        maxLines = 1,
                        softWrap = false,
                        // Romaji is read, not glanced at like furigana, so it's full strength, as in the reader.
                        color = if (piece.romaji) color else color.softened(RUBY_FADE),
                    )
                    Text(piece.base, style = style, softWrap = false)
                }
            }
        }
    }
}

private val CAST_RUBY = 10.sp

/** A chapter row's picture: a 48 dp square. */
internal val ROW_ART = 48.dp

/** The current row's scene, for tests. */
internal const val ROW_SCENE = "row-scene"

/** A chapter row's "what's new" short enough to trail it even on a narrow phone: "Easy read", "3 new". */
private const val SHORT_NEWS = 12

/** What's new that fits beside the title on a wider phone in two lines at most, as "3 new · ～たら (if, when)" does. */
private const val LONG_NEWS = 28

/** A read chapter's tick, read as "Read" rather than "check mark". */
@Composable
internal fun ReadTick() {
    Text("✓", color = MaterialTheme.washi.pine, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { contentDescription = "Read" })
}

/** A locked chapter's lock. It's only [said] where the row gives a reason: otherwise its line already says "Locked". */
@Composable
internal fun RowLock(said: Boolean) {
    Icon(WashiIcons.Lock, contentDescription = if (said) "Locked" else null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One chapter: its number and title, its first line or that it's locked (and [why]), and a check, what's new, or a lock. */
@Composable
private fun ChapterRow(entry: ChapterEntry, story: List<ChapterEntry>, next: Boolean, why: Boolean, line: LinePreview?, onClick: () -> Unit) {
    val locked = !entry.ready && !entry.read
    // What's new in an open chapter. It trails the row; large text, or a long label on a narrow phone, puts it under the title's lines instead.
    val news = if (entry.read || entry.atLevel || locked) null else {
        val words = entry.gap.words.size
        whatsNew(
            if (entry.warmUp) warmUpKana(entry).joinToString(" ")
            else listOfNotNull(if (words > 0) "$words new" else null, entry.newTopic?.let(::topicLabel)).joinToString(" · ").ifEmpty { "Easy read" },
            entry.newTopic,
            grammar = MaterialTheme.colorScheme.secondary,
        )
    }
    // A long one goes under on any phone: beside the title, "3 new · ～なきゃ / ～なくてもいい (have to, don't have to)"
    // wrapped to three lines in its 150 dp and squeezed the chapter's first line.
    // The row you're on stacks it too, so its description has the column's width: beside trailing news it wrapped to
    // five lines (#2187).
    val described = next && !locked && entry.chapter.description.isNotEmpty()
    val stacked = largeText() || described || (news?.length ?: 0) > (if (tightRows()) SHORT_NEWS else LONG_NEWS)
    // A chapter waiting for an earlier one always says which (#800); other locks say why on the first only.
    val reason = if (locked && (why || entry.waitsFor != 0)) lockReason(entry, story) else null
    val art = LocalArt.current
    val storyArt = artShown() && remember(story, art) { story.any { art.has(ChapterArt.chapter(it.chapter)) } }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(WashiShape)
                .background(if (next) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent)
                .clickable(role = Role.Button, onClick = onClick)
                // Read once as a whole, "Chapter 4, Welcome home. Locked. Read chapter 2 first.", not the lock icon again.
                .then(
                    if (!locked) Modifier
                    else Modifier.clearAndSetSemantics {
                        contentDescription = listOfNotNull("${if (entry.warmUp) "Warm-up" else "Chapter"} ${entry.chapter.number}, ${sentence(entry.chapter.story.title)}", "Locked.", reason?.let(::sentence)).joinToString(" ")
                        role = Role.Button
                        onClick(label = "Show why") { onClick(); true }
                    },
                )
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                entry.chapter.number.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(24.dp),
            )
            // Its picture, a 48 dp square at text size 1.0, once the story has any: a locked chapter's is a blank tile,
            // as its picture would give away what's coming, and so is one whose own hasn't shipped, so the titles stay
            // in one column. A story with none has no tiles at all (#2187).
            if (storyArt) ArtTile(ChapterArt.chapter(entry.chapter), ROW_ART, ROW_ART, blank = locked || !artShipped(ChapterArt.chapter(entry.chapter)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.chapter.story.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current,
                )
                if (locked) {
                    Text(reason?.let { wholeWords(heldDots(it)) } ?: "Locked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FirstLine(entry, line, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (stacked && news != null) Text(news, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                // The row you're on says what the chapter's about, whole: never cut off at any size (#2187).
                if (described) {
                    Text(
                        entry.chapter.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 2.dp).testTag(ROW_SCENE),
                    )
                }
            }
            when {
                entry.read -> ReadTick()
                // Already at your level: nothing to call for, read or not.
                entry.atLevel -> {}
                locked -> RowLock(said = why)
                news != null && !stacked -> Text(
                    news,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    // A long topic wraps rather than squeezing the chapter's title.
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
        }
        if (!next) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
