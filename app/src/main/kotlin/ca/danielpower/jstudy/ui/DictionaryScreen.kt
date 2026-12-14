package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import ca.danielpower.jstudy.data.StoryReading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.chapterName
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.GrammarOpens
import ca.danielpower.jstudy.core.Kanjis
import ca.danielpower.jstudy.core.StudyClock
import ca.danielpower.jstudy.data.GrammarRow
import ca.danielpower.jstudy.data.StoryUse
import ca.danielpower.jstudy.data.levelLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import ca.danielpower.jstudy.core.inSentence

// ------------------------------------------------------------------ word list

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DictionaryScreen(state: Screen.Dictionary, vm: AppViewModel, listState: LazyListState) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Show new results from the top, but keep the place when coming back from a word.
    var shownRows by remember { mutableStateOf(state.rows) }
    var shownQuery by remember { mutableStateOf(state.query) }
    // At large text with the keyboard up, the filters (the list's first item) would
    // fill the room the results need, so new results start below them (#954), but
    // only when typing: a filter tap stays on the filters so its chip doesn't vanish (#974).
    val skipFilters = largeText() && WindowInsets.isImeVisible
    LaunchedEffect(state.rows) {
        if (state.rows !== shownRows) listState.scrollToItem(if (skipFilters && state.query != shownQuery && state.rows.isNotEmpty()) 1 else 0)
        shownRows = state.rows
        shownQuery = state.query
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Dictionary",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
        )
        FlowRow(Modifier.padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WashiChip(selected = state.grammar == null && state.kana == null, onClick = { vm.showGrammar(false) }, label = "Words")
            WashiChip(selected = state.grammar != null, onClick = { vm.showGrammar(true) }, label = "Grammar")
            WashiChip(selected = state.kana != null, onClick = { vm.showKana(true) }, label = "Kana")
        }
        val grammar = state.grammar
        val kana = state.kana
        if (kana != null) {
            KanaChartView(
                kana,
                vm::sayKana,
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                // What the colours mean, while there are any to tell apart.
                legend = !kana.state.done,
                onLesson = vm::openKanaLesson,
            )
        } else if (grammar != null) {
            GrammarList(grammar, vm)
        } else {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::search,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Kana, kanji, romaji or English") },
                leadingIcon = { Icon(WashiIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                singleLine = true,
                trailingIcon = {
                    if (state.query.isNotEmpty()) WashiIconButton(WashiIcons.Close, "Clear", { vm.search("") })
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            )
            // The filters, kanji and count are the list's first item, so at large
            // text they scroll away and leave the results room above the keyboard.
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                item {
                    Column {
                        // The chips wrap rather than run off the edge at large text.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // 0 is "Other": words off the JLPT lists, shown once searched for or started.
                            for (level in listOf(5, 4, 3, 2, 1, 0)) {
                                WashiChip(
                                    selected = level in state.levels,
                                    onClick = { vm.toggleLevel(level) },
                                    label = levelLabel(level),
                                    combines = true,
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (filter in StatusFilter.entries) {
                                WashiChip(
                                    selected = state.status == filter,
                                    onClick = { vm.setStatusFilter(filter) },
                                    label = filter.label,
                                )
                            }
                        }
                        val kanji = Kanjis.inText(state.query)
                        if (kanji.isNotEmpty()) {
                            // Searching with kanji: their own pages, ahead of the words.
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Kanji", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                for (k in kanji) {
                                    Box(
                                        Modifier.defaultMinSize(40.dp, 40.dp).border(1.dp, MaterialTheme.colorScheme.outline, WashiShape).clickable(role = Role.Button) {
                                            keyboard?.hide()
                                            vm.openKanji(k)
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(k, fontFamily = Gothic, fontSize = 22.sp, lineHeight = if (largeText()) 1.4.em else 26.sp)
                                    }
                                }
                            }
                        }
                        // The rows' bars and numbers are mastery, as a card's back names it; without a heading the
                        // numbers were unexplained (newcomer pass 4).
                        Row(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
                            Text(
                                if (state.rows.size == 1) "1 word" else "${state.rows.size} words",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.rows.any { it.showsMastery }) Text(
                                "Mastery",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
                    }
                }
                items(state.rows, key = { it.entry.id }) { row ->
                    DictionaryRowItem(row) {
                        keyboard?.hide()
                        vm.openWord(row.entry.id)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 24.dp))
                }
            }
        }
    }
}

/**
 * Every grammar topic: the ones you've met, newest first, each with where
 * it's taught, then the rest greyed. A topic you've met opens its page.
 */
@Composable
private fun ColumnScope.GrammarList(rows: List<GrammarRow>, vm: AppViewModel) {
    val met = rows.count { it.seen }
    LazyColumn(Modifier.weight(1f)) {
        item {
            SectionLabel("Met · $met of ${rows.size}", Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp))
        }
        items(rows, key = { it.topic.id }) { row ->
            if (!row.seen && rows.indexOf(row) == met) {
                SectionLabel("Not yet", Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp))
            }
            val where = row.taughtIn?.let(::chapterName)
            GrammarListRow(
                row.topic.title, row.topic.titleEn, row.seen,
                taught = if (row.seen) row.fromLevel ?: where else null,
                opens = if (row.seen) null else GrammarOpens.line(row.opensIn?.let { GrammarOpens.Where(chapterName(it)) }),
                tight = tightRows(),
                onOpen = { vm.openGrammar(row.pageId) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}

/**
 * A met topic opens its page. One not met yet is no button, and says where its lesson opens (#893); a screen
 * reader gets the same sentence.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GrammarListRow(title: String, titleEn: String, seen: Boolean, taught: String?, opens: String?, tight: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (seen) Modifier.clickable(role = Role.Button, onClick = onOpen)
                else Modifier.semantics(mergeDescendants = true) { contentDescription = GrammarOpens.spoken(patternName(title), inSentence(titleEn), opens.orEmpty()) },
            )
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val stacked = stackGrammarRow(title, tight)
        val pattern: @Composable (Modifier) -> Unit = { modifier ->
            Text(
                patternName(title),
                fontFamily = Gothic,
                fontWeight = if (seen) FontWeight.Bold else FontWeight.Normal,
                fontSize = 18.sp,
                color = if (seen) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier,
            )
        }
        val about: @Composable (Modifier) -> Unit = { modifier ->
            Text(
                heldDots(listOfNotNull(taught, inSentence(titleEn)).joinToString(" · ")),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier,
            )
        }
        // Beside each other, a long English squeezes the pattern to a character a line at large text or on a narrow phone.
        if (stacked || opens != null) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            pattern(Modifier)
            about(Modifier)
            if (opens != null) Text(opens, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // A note too long to sit beside the pattern drops under it, from the left, rather than squeezing it (#1214).
            pattern(Modifier.align(Alignment.CenterVertically).padding(end = 12.dp))
            about(Modifier.align(Alignment.CenterVertically))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DictionaryRowItem(row: DictionaryRow, onClick: () -> Unit) {
    val e = row.entry
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val reading: @Composable (Modifier) -> Unit = { modifier ->
                if (e.secondary != null) {
                    Text(
                        e.secondary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (tightRows()) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = modifier,
                    )
                }
            }
            // Where space is short, a reading that doesn't fit beside its word goes under it.
            if (tightRows()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(e.display, style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Bottom))
                reading(Modifier.align(Alignment.Bottom))
            } else Row(verticalAlignment = Alignment.Bottom) {
                Text(e.display, style = MaterialTheme.typography.titleLarge)
                if (e.secondary != null) Spacer(Modifier.width(8.dp))
                reading(Modifier)
            }
            val (lead, also) = row.glosses
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(
                buildAnnotatedString {
                    append(lead)
                    if (also != null) withStyle(SpanStyle(color = muted)) { append(heldDots(" · also $also")) }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (tightRows()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (LocalShowLevels.current) Text(levelLabel(e.jlpt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val status = row.status
            when {
                status?.suspended == true -> Text("Suspended", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                row.showsMastery -> MasteryMeter(status!!.mastery, Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ word page

@Composable
fun WordScreen(state: Screen.WordPage, vm: AppViewModel) {
    val detail = state.detail
    val word = detail.word
    val recognition = detail.cards.firstOrNull { it.direction == Direction.RECOGNITION }
    val production = detail.cards.firstOrNull { it.direction == Direction.PRODUCTION }
    val started = recognition != null && recognition.state != CardState.NEW
    var confirmReset by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WashiIconButton(WashiIcons.Back, "Back", vm::closeWord)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    // The word and its speaker take all the room the level leaves: a long reading needs it.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.weight(1f, fill = false)) { WordFace(word, showFurigana = true, romaji = state.face) }
                        SayButton(Modifier.padding(start = 8.dp, bottom = 14.dp), "Say ${word.kana}") { vm.sayWord(word.kana) }
                    }
                    LevelSeal(levelLabel(word.jlpt), Modifier.padding(start = 12.dp, bottom = 12.dp))
                }
                state.romaji?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                val others = detail.forms.filter { it != word.display && it != word.kana }
                if (others.isNotEmpty()) {
                    Text(
                        "Also written " + others.joinToString("、"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Meanings")
                word.senses.forEachIndexed { i, sense ->
                    val pos = detail.partsOfSpeech.getOrNull(i).orEmpty()
                    // Repeat the part of speech only when it changes.
                    if (pos.isNotEmpty() && pos != detail.partsOfSpeech.getOrNull(i - 1)) {
                        Text(
                            pos,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (i == 0) 0.dp else 6.dp),
                        )
                    }
                    MeaningLine(if (word.senses.size > 1) numeral(i) else null, word.pageGlosses(i).joinToString("; "), sense.info)
                }
            }

            if (detail.kanji.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel("Kanji")
                    KanjiLinks(detail.kanji, vm::openKanji)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("Progress")
                val large = largeText()
                val circle: @Composable () -> Unit = {
                    if (started && !detail.suspended) {
                        Box(
                            Modifier.size(64.dp * LocalDensity.current.fontScale.coerceIn(1f, 2f)).border(2.dp, masteryColor(detail.mastery), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${detail.mastery}", fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 26.sp)
                                Text("mastery", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                val lines: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        when {
                            detail.suspended -> Text("Suspended", style = MaterialTheme.typography.bodyLarge)
                            recognition == null || recognition.state == CardState.NEW ->
                                Text("Not started", style = MaterialTheme.typography.bodyLarge)
                            else -> {
                                CardLine("Japanese → English", recognition, state.clock)
                                production?.let { CardLine("English → Japanese", it, state.clock) }
                            }
                        }
                    }
                }
                // Large text needs the circle's width for the lines, so they go under it.
                if (large) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    circle()
                    lines(Modifier.fillMaxWidth())
                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    circle()
                    lines(Modifier.weight(1f))
                }
                if (detail.history.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((_, entry) in detail.history.take(10)) AnswerMark(entry.correct)
                    }
                }
                // Why the number fell, while it's still under where it stood before the Wrong (#2075).
                if (started && !detail.suspended) detail.setback?.let {
                    Text(
                        it.line(state.clock.dayOf(System.currentTimeMillis())),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (detail.stories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SectionLabel("In your stories")
                    for (use in detail.stories) StoryUseRow(use, detail.reading, onOpen = { vm.openStoryAt(use) }, onPlay = { vm.playStoryUse(use) })
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Actions")
                // Only from a lock sheet's word chips: starting it is how that chapter opens (#938).
                if (state.fromLock && !started && !detail.suspended) {
                    PrimaryButton(onClick = vm::learnWord, modifier = Modifier.fillMaxWidth()) { Text("Learn this word") }
                    Text(
                        "Starts the word, so the chapter that waits on it can open. Back returns to what it still needs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    TextButton(onClick = { vm.setSuspended(!detail.suspended) }) {
                        Text(if (detail.suspended) "Unsuspend" else "Suspend", color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (detail.cards.isNotEmpty() || detail.mastery > 0) {
                        TextButton(onClick = { confirmReset = true }) {
                            Text("Reset progress", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Text(
                    "Suspended words never come up for review, and count as known in stories. Reset forgets the " +
                        "word's progress and history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (detail.history.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel("History")
                    val format = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                    for ((direction, entry) in detail.history.take(50)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Instant.ofEpochMilli(entry.at).atZone(ZoneId.systemDefault()).format(format),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (direction == Direction.RECOGNITION) "JP→EN" else "EN→JP",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clearAndSetSemantics {
                                    text = AnnotatedString(if (direction == Direction.RECOGNITION) "Japanese to English" else "English to Japanese")
                                },
                            )
                            Spacer(Modifier.width(12.dp))
                            AnswerMark(entry.correct, size = 22.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset ${word.display}?") },
            text = { Text("This forgets its mastery, schedule and review history.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    vm.resetWord()
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) }
            },
        )
    }
}

/**
 * A sentence with the word from a chapter you've read: the chapter, the
 * sentence with the word marked, and its English. Tapping it opens the
 * chapter there; the speaker plays it.
 */
@Composable
private fun StoryUseRow(use: StoryUse, reading: StoryReading?, onOpen: () -> Unit, onPlay: () -> Unit) {
    val nameColor = speakerColor()
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                chapterName(use.series, use.chapter),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (reading == null) {
                Text(use.words.joinToString("") { it.surface }, style = MaterialTheme.typography.bodyLarge)
            } else {
                // Drawn as the reader draws it for you: furigana by what you know, romaji over kana not practised.
                val size = STORY_LINE_SIZE * japaneseCap(LocalDensity.current.fontScale)
                val rubySize = (size * RUBY_RATIO).sp
                KinsokuFlow(
                    Modifier.readAsOne(spokenLine(use.speaker, use.words), emptyList(), {}),
                    quoteSize = if (use.speaker != null) size.sp else TextUnit.Unspecified,
                ) {
                    use.speaker?.let { name ->
                        val style = TextStyle(fontSize = (size * NAME_RATIO).sp, fontFamily = Gothic)
                        val padding = Modifier.padding(end = (size * NAME_GAP).dp)
                        if (use.label != null) SpeakerLabel(use.label, reading, style, rubySize, Gothic, nameColor, padding)
                        else Text(name, style = style, color = nameColor, modifier = padding)
                    }
                    use.words.forEachIndexed { i, word ->
                        Box(Modifier.flowText(word.surface)) {
                            StoryWord(
                                word = word,
                                next = use.words.getOrNull(i + 1),
                                previous = use.words.getOrNull(i - 1),
                                heard = null,
                                reading = reading,
                                selected = false,
                                lit = i in use.marked,
                                washed = false,
                                spoken = false,
                                onTap = onOpen,
                                onHold = {},
                                size = size.sp,
                                rubySize = rubySize,
                                family = Gothic,
                            )
                        }
                    }
                }
            }
            use.translation?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (use.parts.isNotEmpty()) SayButton(Modifier.padding(start = 8.dp), "Play this line", onPlay)
    }
}

/** A right answer as a pine circle, a wrong one as a crimson cross, in the grade buttons' colours. */
@Composable
private fun AnswerMark(correct: Boolean, size: Dp = 26.dp) {
    val color = if (correct) MaterialTheme.washi.pine else MaterialTheme.colorScheme.error
    // The circle grows with the text in it.
    val circle = size * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Box(Modifier.size(circle).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            if (correct) "○" else "×",
            fontFamily = Gothic,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.5f).sp,
            lineHeight = (size.value * 0.55f).sp,
            color = color,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardLine(label: String, card: Card, clock: StudyClock) {
    val due = when (card.state) {
        CardState.NEW -> "not started"
        CardState.LEARNING, CardState.RELEARNING -> "learning"
        CardState.REVIEW -> dueText(card.dueAt, clock)
    }
    // The date goes under the direction when they don't fit side by side.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp).saidPlainly(label))
        Text(due, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun dueText(dueAt: Long, clock: StudyClock): String {
    val days = clock.dayOf(dueAt) - clock.dayOf(System.currentTimeMillis())
    return when {
        days <= 0 -> "due today"
        days == 1L -> "due tomorrow"
        days < 60 -> "due in $days days"
        else -> "due " + LocalDate.ofEpochDay(clock.dayOf(dueAt)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
}
