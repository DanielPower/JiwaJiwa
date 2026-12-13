package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.Romaji

/**
 * First run, a page at a time: the welcome and kana, your level, reading direction, what you like to read. The
 * daily reminder is at the foot of the last page, so a beginner's setup is one page: their kana, then Start (#1862).
 */
@Composable
fun SetupScreen(state: Screen.Setup, vm: AppViewModel) {
    val pages = state.pages
    val index = pages.indexOf(state.page)
    // Until the kana are answered the pages to come aren't known, so it's Next (held), never Start, and no reminder yet.
    val last = index == pages.lastIndex && state.canGoOn

    Column(Modifier.fillMaxSize()) {
        // Each page starts at its top, not where the last one was left.
        val scroll = key(state.page) { rememberScrollState() }
        // At large text a page runs under Back and Next: its examples are whole there or wait below (#1732's rule).
        FoldColumn(scroll, Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
            state.stepLabel?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (state.page) {
                SetupPage.KANA -> KanaPage(state, vm)
                SetupPage.LEVEL -> LevelPage(state, vm)
                SetupPage.DIRECTION -> DirectionPage(state, vm)
                SetupPage.GENRES -> GenresPage(state, vm)
            }
            if (last) ReminderSection(state, vm)
        }
        MoreBelow(scroll)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (index > 0) {
                SecondaryButton(onClick = vm::setupBack, modifier = Modifier.weight(1f).heightIn(min = 58.dp)) {
                    Text("Back", fontSize = 18.sp)
                }
            }
            PrimaryButton(
                onClick = if (last) vm::finishSetup else vm::setupNext,
                enabled = state.canGoOn,
                modifier = Modifier.weight(1f).heightIn(min = 58.dp),
            ) {
                // The genres page, optional, is always last, so Start never waits for a pick there.
                Text(if (last) "Start" else "Next", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    // Read as each page comes: focus would otherwise stay on Next, which on the last page is Start (#1151).
    Text(text, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp, modifier = Modifier.takesFocus().semantics { heading() })
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Help(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** A script or level with an example: the Japanese large on the left, what it is on the right. */
@Composable
private fun Example(japanese: String, name: String, description: String) {
    // Room for two characters, however large they're set.
    val japaneseWidth = with(LocalDensity.current) { maxOf(76.dp, 26.sp.toDp() * 2 + 8.dp) }
    val label: @Composable (Modifier) -> Unit = { modifier ->
        Text(japanese, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = modifier)
    }
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Help(description)
        }
    }
    // Large text leaves the words a sliver beside the label, breaking "Intermediate" mid-word, so they stack.
    if (largeText()) Column(Modifier.padding(vertical = 4.dp).wholeAtFold()) {
        label(Modifier)
        words(Modifier)
    } else Row(Modifier.wholeAtFold(), verticalAlignment = Alignment.CenterVertically) {
        label(Modifier.width(japaneseWidth))
        words(Modifier.weight(1f))
    }
}

/** A heading within a page, under its title: the kana under the welcome, the reminder at the foot. */
@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, fontFamily = Gothic, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, modifier = modifier.semantics { heading() })
}

@Composable
private fun ColumnScope.KanaPage(state: Screen.Setup, vm: AppViewModel) {
    // At large text, or on a short phone (360 × 640 dp), the explanation fills the screen and Next
    // waits on the answer, so the question comes first there: a beginner sees what Next is waiting
    // for, and the plan their pick brings right under it.
    val questionFirst = largeText() || LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    // The welcome was a page of its own, a tap that asked nothing (#1862). Where the question comes
    // first it's one sentence, so the plan under the answer stays on the first screen.
    Title("Welcome")
    Body(
        if (questionFirst) "Jiwa Jiwa teaches Japanese through stories written for learners."
        else "Jiwa Jiwa teaches Japanese through stories written for learners. Each one brings a few new words " +
            "and some grammar, and the words you meet come back as flashcards, just before you'd forget them.",
    )
    Heading("Kana", Modifier.padding(top = 8.dp))
    if (questionFirst) KanaQuestion(state, vm)
    Help(
        "Japanese is written with two sets of sound letters, hiragana and katakana, plus kanji: characters " +
            "borrowed from Chinese, each with a meaning and often more than one reading. Stories use all three " +
            "from the start, with each kanji's reading written above it until you know the word.",
        // Under the question on a short phone it meets the fold, which would cut it mid-line. At large text
        // it's taller than the room left, and held whole it left a blank screen over "More below", so it's cut.
        if (largeText()) Modifier else Modifier.wholeAtFold(),
    )
    Example("あい", "Hiragana", "Endings, small words, most of a sentence.")
    Example("アイ", "Katakana", "Names and words from other languages.")
    if (!questionFirst) KanaQuestion(state, vm)
}

/** Under this height, the Kana page's question and its answer's plan don't fit under the explanation. */
private const val SHORT_SCREEN_DP = 700

@Composable
private fun ColumnScope.KanaQuestion(state: Screen.Setup, vm: AppViewModel) {
    SectionLabel("Which can you already read?", Modifier.padding(top = 8.dp))
    KanaKnownChips(state.kana) { known -> vm.editSetup { it.copy(kana = known) } }
    // What the pick does, right under it wherever the question is, as on the Level page (#1575).
    state.kana?.plan?.let {
        Help(it.line)
        RomajiExample(it.example)
    }
}

/** Both, Hiragana only, Neither; in setup, none until one is tapped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KanaKnownChips(selected: KanaKnown?, hide: KanaKnown? = null, onSelect: (KanaKnown) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (known in KanaKnown.entries.filter { it != hide }) WashiChip(selected = selected == known, onClick = { onSelect(known) }, label = known.label)
    }
}

/** [text] with its romaji over it while new, then plain once practised. Romaji takes its word's colour, as in stories. */
@Composable
internal fun RomajiExample(text: String) {
    val word = Romaji.split(text)
    val large = largeText()
    val before: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row { for ((kana, sound) in word) RomajiGlyph(kana, sound) }
            Help("new kana")
        }
    }
    val after: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row { for ((kana, _) in word) RomajiGlyph(kana, null) }
            Help("once practiced")
        }
    }
    // One stop: read a piece at a time it's a dozen swipes of loose kana and sounds (#1574).
    val said = buildAnnotatedString {
        withStyle(SpanStyle(localeList = WordSpeech.JAPANESE)) { append(text) }
        append(", with romaji over the kana you don't know yet")
    }
    Box(Modifier.padding(top = 4.dp).wholeAtFold().clearAndSetSemantics { this.text = said }) {
        // Large text leaves no room side by side, so the arrow points down from one to the other.
        if (large) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            before()
            // The same arrow turned: the story fonts are cut down to characters already used.
            Text("→", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(90f))
            after()
        } else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            before()
            Text("→", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 26.dp))
            after()
        }
    }
}

@Composable
private fun RomajiGlyph(kana: String, sound: String?) {
    // Wide enough for the kana, and for "tsu" over it.
    val width = with(LocalDensity.current) { maxOf(34.dp, 12.sp.toDp() * 2.2f, 28.sp.toDp() + 2.dp) }
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(sound ?: " ", fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
        Text(kana, fontSize = 28.sp, lineHeight = 34.sp, fontFamily = Mincho)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.LevelPage(state: Screen.Setup, vm: AppViewModel) {
    Title("Your level")
    Help(
        "Words are grouped by the levels of the JLPT, the Japanese-Language Proficiency Test. " +
            "N5 is the first level and N1 the last.",
    )

    // The choice and what it does come first, so a tap's effect isn't below the Back and Next bar (#1185).
    SectionLabel("Which level can you already read?", Modifier.padding(top = 8.dp))
    var picked by remember { mutableStateOf(false) }
    val effect = remember { BringIntoViewRequester() }
    ReadLevelChips(state.readLevel) { level ->
        picked = true
        vm.editSetup { it.copy(readLevel = level) }
    }
    Column(Modifier.bringIntoViewRequester(effect), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.readLevel == ReadLevel.NONE) {
            Help("You start from the first story, and every word is new.")
        } else {
            ReadLevelSummary(state.readLevel, state.levelCounts)
            Help("They come back for review now and then, spread out. Stories start where you are.")
        }
    }
    // At large text it can still be further down than the screen, so a pick scrolls to it.
    LaunchedEffect(state.readLevel, picked) {
        if (!picked) return@LaunchedEffect
        withFrameNanos {}
        effect.bringIntoView()
    }

    SectionLabel("What the levels mean", Modifier.padding(top = 8.dp))
    Example("None", LEVEL_NAMES.getValue(ReadLevel.NONE), LEVEL_BLURBS.getValue(ReadLevel.NONE))
    for (level in 5 downTo 1) Example("N$level", LEVEL_NAMES.getValue(level), LEVEL_BLURBS.getValue(level))
}

/** What each level's name means to a learner, shown on setup's level page and read out when its chip is picked. */
internal val LEVEL_NAMES = mapOf(ReadLevel.NONE to "Just starting", 5 to "Beginner", 4 to "Elementary", 3 to "Intermediate", 2 to "Upper intermediate", 1 to "Advanced")
internal val LEVEL_BLURBS = mapOf(
    ReadLevel.NONE to "New to Japanese, or still learning kana. Start from the first story.",
    5 to "You read hiragana and katakana and know everyday basics, like 水 (water), 行く (to go) and ～ます sentences.",
    4 to "You follow simple daily talk and short texts, with grammar like ～たら and ～ても.",
    3 to "Ordinary conversation and simple reading.",
    2 to "Articles and shows on familiar topics, with the odd lookup.",
    1 to "Nearly anything, from novels to the news.",
)

/** None, then N5 to N1. Picking a level says its name and what it means, once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadLevelChips(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WashiChip(selected = selected == ReadLevel.NONE, onClick = { onSelect(ReadLevel.NONE) }, label = "None", stateDescription = "Selected. ${LEVEL_NAMES.getValue(ReadLevel.NONE)}. ${LEVEL_BLURBS.getValue(ReadLevel.NONE)}".takeIf { selected == ReadLevel.NONE })
        for (level in 5 downTo 1) {
            WashiChip(selected = selected == level, onClick = { onSelect(level) }, label = "N$level", stateDescription = "Selected. ${LEVEL_NAMES.getValue(level)}. ${LEVEL_BLURBS.getValue(level)}".takeIf { selected == level })
        }
    }
}

/** What each level's words start as, for someone who reads at [readLevel]: hardest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadLevelSummary(readLevel: Int, levelCounts: Map<Int, Int>) {
    Column {
        for (level in readLevel..5) {
            val days = ReadLevel.stabilityDays(readLevel, level) ?: continue
            val mastery = MasteryRules.fromStability(days.toDouble())
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(heldDots("N$level · ${levelCounts[level] ?: 0} words"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 12.dp))
                Help(if (mastery >= MasteryRules.OFF_AT) "Mastered, no furigana" else "Known, furigana on tap")
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ColumnScope.DirectionPage(state: Screen.Setup, vm: AppViewModel) {
    Title("Reading direction")
    Text(
        buildAnnotatedString {
            append("Japanese can be written two ways. ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Vertical") }
            append(
                " writing, 縦書き (tategaki), runs top to bottom, with columns from right to left. Novels, manga " +
                    "and newspapers are set this way, and books open from what feels like the back.",
            )
        },
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Horizontal") }
            append(" writing, 横書き (yokogaki), runs left to right like English. It's common on phones, websites and in textbooks.")
        },
        style = MaterialTheme.typography.bodyLarge,
    )
    DirectionChoices(state.vertical) { vertical -> vm.editSetup { it.copy(vertical = vertical) } }
    Help(
        "Both are ordinary Japanese, so pick whichever is easier to start with. Vertical is good practice " +
            "for real books. You can switch any time from the reader's settings.",
    )
}

/** The two directions to pick from, each with its sample. */
@Composable
internal fun DirectionChoices(vertical: Boolean, onSelect: (Boolean) -> Unit) {
    val options: @Composable (Modifier) -> Unit = { modifier ->
        DirectionOption(
            selected = !vertical,
            onClick = { onSelect(false) },
            label = "Horizontal",
            description = "Left to right",
            modifier = modifier,
        ) { HorizontalSample() }
        DirectionOption(
            selected = vertical,
            onClick = { onSelect(true) },
            label = "Vertical",
            description = "Columns right to left",
            modifier = modifier,
        ) { VerticalSample() }
    }
    // Side by side the samples have no room for large characters, so they stack.
    if (largeText()) Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options(Modifier.fillMaxWidth())
    } else Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        options(Modifier.weight(1f))
    }
}

/** A tappable card holding a small page set one way, with its name under it. */
@Composable
private fun DirectionOption(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    sample: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val card = RoundedCornerShape(14.dp)
    val page = RoundedCornerShape(6.dp)
    // Tall enough for a few lines or columns of the sample at any text size.
    val sampleHeight = with(LocalDensity.current) { maxOf(220.dp, SampleSize.toDp() * 9) }
    Column(
        modifier = modifier
            .clip(card)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .border(if (selected) 2.5.dp else 1.5.dp, if (selected) colors.primary else colors.outlineVariant, card)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(sampleHeight)
                .clip(page)
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant, page)
                .padding(10.dp)
                // A picture of the layout: a screen reader would spell it out a character at a time.
                .clearAndSetSemantics {},
            content = sample,
        )
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(
            description,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The sample sentence, a character (or a kanji with its reading) at a time. */
private val Sample = listOf(
    "ユ" to null, "キ" to null, "は" to null, "駅" to "えき", "で" to null, "電" to "でん", "車" to "しゃ",
    "を" to null, "待" to "ま", "っ" to null, "て" to null, "い" to null, "た" to null, "。" to null,
    "雨" to "あめ", "が" to null, "少" to "すこ", "し" to null, "降" to "ふ", "っ" to null, "て" to null,
    "い" to null, "る" to null, "。" to null,
)

private val SampleSize = 20.sp

/**
 * Fills lines of [perLine] characters; a full stop may hang past the end rather than start a line, so
 * callers leave a character's room for it.
 */
private fun sampleLines(perLine: Int): List<List<Pair<String, String?>>> {
    val lines = mutableListOf<MutableList<Pair<String, String?>>>()
    for (cell in Sample) {
        val line = lines.lastOrNull()
        if (line == null || (line.size >= perLine && cell.first != "。")) lines += mutableListOf(cell) else line += cell
    }
    return lines
}

@Composable
private fun HorizontalSample() {
    val em = with(LocalDensity.current) { SampleSize.toDp() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(verticalArrangement = Arrangement.spacedBy(em * 0.3f)) {
            for (line in sampleLines((this@BoxWithConstraints.maxWidth / em).toInt().minus(1).coerceAtLeast(1))) {
                Row {
                    for ((base, ruby) in line) {
                        Column(Modifier.width(em), horizontalAlignment = Alignment.CenterHorizontally) {
                            SampleGlyph(ruby ?: "", SampleSize * 0.5f, Modifier.size(em, em * 0.5f), ruby = true)
                            SampleGlyph(base, SampleSize, Modifier.size(em))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalSample() {
    val em = with(LocalDensity.current) { SampleSize.toDp() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Columns run right to left, so the first is drawn at the end of the row.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(em * 0.3f, Alignment.End)) {
            for (column in sampleLines((this@BoxWithConstraints.maxHeight / em).toInt().minus(1).coerceAtLeast(1)).asReversed()) {
                Column {
                    for ((base, ruby) in column) {
                        Row {
                            // The vertical form of the full stop sits top right, as in a book.
                            SampleGlyph(if (base == "。") "︒" else base, SampleSize, Modifier.size(em))
                            Column(Modifier.width(em * 0.5f)) {
                                for (kana in ruby.orEmpty()) SampleGlyph(kana.toString(), SampleSize * 0.5f, Modifier.size(em * 0.5f), ruby = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One character centred in its square, in the reader's serif; readings in the gothic, as in the reader. */
@Composable
private fun SampleGlyph(text: String, size: TextUnit, modifier: Modifier, ruby: Boolean = false) {
    Box(modifier, contentAlignment = Alignment.Center) {
        // At its own size, centred on the square: a glyph's line box is taller and a little wider than
        // the square, and squeezing it in cut off its foot and right edge (#300).
        Text(
            text,
            modifier = Modifier.wrapContentSize(unbounded = true),
            fontSize = size,
            fontFamily = if (ruby) Gothic else Mincho,
            color = if (ruby) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
    }
}

/** The library door's question, asked here when your level opens the library already (#684). Optional: nothing is ticked to begin with. */
@Composable
private fun ColumnScope.GenresPage(state: Screen.Setup, vm: AppViewModel) {
    Title(GENRES_QUESTION)
    Help(GENRES_HELP)
    GenreChecklist(state.genres, state.liked) { liked -> vm.editSetup { it.copy(liked = liked) } }
    Help("Your level opens some of them already. This is optional: skip it and no kind comes first. You can change it any time on the Read tab, under Library.")
}

/** The daily reminder, optional, at the foot of setup's last page: a page of its own was one more tap to Start (#1862). */
@Composable
private fun ReminderSection(state: Screen.Setup, vm: AppViewModel) {
    Heading("Daily reminder", Modifier.padding(top = 12.dp))
    val pickReminder = rememberReminderPicker { minute -> vm.editSetup { it.copy(reminderMinute = minute) } }
    val reminder = state.reminderMinute
    Body(
        if (reminder == null) {
            "Optional. A little every day works better than a lot now and then. Get a notification when kana or " +
                "cards are waiting, at a time you choose."
        } else {
            "Every day at ${reminderTime(reminder, phoneIs24Hour())}, if kana or cards are waiting."
        },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryButton(onClick = { pickReminder(reminder) }) {
            Text(if (reminder == null) "Choose a time" else "Change time")
        }
        if (reminder != null) {
            SecondaryButton(onClick = { vm.editSetup { it.copy(reminderMinute = null) } }) { Text("No reminder") }
        }
    }
    // Only those who read both were asked their level.
    val level = if (SetupPage.LEVEL in state.pages) ", your level" else ""
    Help("You can change the kana you know$level and the reminder later in Settings.")
}

/** How [KanaKnown] reads on its chips. */
internal val KanaKnown.label: String
    get() = when (this) {
        KanaKnown.BOTH -> "Both"
        KanaKnown.HIRAGANA -> "Hiragana only"
        KanaKnown.NONE -> "Neither"
    }
