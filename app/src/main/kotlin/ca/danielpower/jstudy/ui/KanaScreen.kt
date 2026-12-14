package ca.danielpower.jstudy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.cardCount
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLookNote
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaUnit
import ca.danielpower.jstudy.core.Romaji
import ca.danielpower.jstudy.core.Script
import ca.danielpower.jstudy.data.KanaExample
import kotlinx.coroutines.delay

/** Kana practice: a new set's lesson and intro, the questions, and the chart at the end. */
@Composable
fun KanaScreen(state: Screen.Kana, vm: AppViewModel) {
    when (val step = state.step) {
        is KanaStep.Lesson -> KanaLessonPage(step, vm)
        is KanaStep.Intro -> KanaIntro(step, vm)
        is KanaStep.Ask -> KanaAsk(state, step, vm)
        is KanaStep.Done -> KanaDone(step, vm)
    }
}

// ------------------------------------------------------------------ intro

@Composable
private fun KanaIntro(step: KanaStep.Intro, vm: AppViewModel) {
    Column(Modifier.fillMaxSize()) {
        NewKanaBar(step.set, vm::closeKana)
        val scroll = rememberScrollState()
        KanaIntroList(step, vm::sayKana, Modifier.weight(1f), scroll, knowNote = true)
        MoreBelow(scroll)
        PracticeButtons(vm)
    }
}

/** A new set's line, a row for each of its kana, and its lookalikes. */
@Composable
internal fun KanaIntroList(
    step: KanaStep.Intro,
    onSay: (String) -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    lines: FoldLines = remember { FoldLines() },
    /** Whether a set's own buttons follow it, so at the largest text "I know these" is explained at the list's foot. */
    knowNote: Boolean = false,
) {
    // At large text the rows run past Practice: one cut at the foot waits below it whole (#1732's rule).
    FoldColumn(scroll, modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(4.dp), lines) {
        if (step.line.isNotEmpty()) {
            MarkedText(
                step.line,
                MaterialTheme.typography.bodyLarge,
                MaterialTheme.colorScheme.onSurfaceVariant,
                Modifier.padding(bottom = 8.dp),
            )
        }
        for (unit in step.units) IntroRow(unit, step.examples[unit.text], step.likes[unit.text]) { onSay(unit.text) }
        if (step.looks.isNotEmpty()) LookAlike(step.looks, onSay)
        if (knowNote) KnowTheseNote()
    }
}

/** "I know these" and Practice, under a new set's intro, or the vowels' lesson that stands in for it. */
@Composable
internal fun PracticeButtons(vm: AppViewModel) {
    val padding = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp)
    // Quiet, like a grammar lesson's: a quick check of each, once. Beside Practice its line sits under it, small, so it
    // reads as the button's; at the largest text, where the footer can't spare the room, the line is in the list instead
    // ([KnowTheseNote], newcomer pass 2, W3).
    val quiet: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.Start) {
            TextButton(onClick = { vm.practiseKana(know = true) }) {
                Text("I know these", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!stackPracticeButtons()) Text(
                KNOW_THESE_LINE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 170.dp).padding(start = 12.dp),
            )
        }
    }
    val practice: @Composable (Modifier) -> Unit = { modifier ->
        PrimaryButton(onClick = { vm.practiseKana() }, modifier = modifier.heightIn(min = 58.dp)) {
            Text("Practice", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
    // Side by side, the largest text leaves "Practice" too little room, so it takes a row of its own. At 1.3 they still
    // fit beside each other, and the row under the lesson saves the room of a second button for another kana row (#1835).
    if (stackPracticeButtons()) Column(padding, horizontalAlignment = Alignment.CenterHorizontally) {
        practice(Modifier.fillMaxWidth())
        quiet()
    } else Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        quiet()
        practice(Modifier.weight(1f))
    }
}

/** What "I know these" does: each kana is asked once, and a slow or missed answer goes back to ordinary practice (`KanaSession.checkKnown`). */
internal const val KNOW_THESE_LINE = "One quick check each. Slow or missed ones get practice."

/** [KNOW_THESE_LINE] in the list, for the text sizes where the footer is too full to hold it: "I know these" leads, as it's about that button. */
@Composable
internal fun KnowTheseNote() {
    if (!stackPracticeButtons()) return
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("I know these") }
            append(": ")
            append(KNOW_THESE_LINE.replaceFirstChar { it.lowercase() })
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Whether Practice and "I know these" take a row each: from text size 1.6, where side by side squeezes "Practice" (#1835). */
@Composable
internal fun stackPracticeButtons(): Boolean = LocalDensity.current.fontScale >= 1.6f

/** The close button and "New kana · set 2", over a set's lesson and its intro. No total: 47 sets on day one reads as a mountain. */
@Composable
internal fun NewKanaBar(set: Int, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        WashiIconButton(WashiIcons.Close, "Close", onClose)
        HeldLine("New kana · set $set") { shown, _ -> Text(shown, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun IntroRow(unit: KanaUnit, example: KanaExample?, like: String?, onSay: () -> Unit) {
    val word = example?.let { exampleLine(unit.text, it) }
    // How a voiced or combined kana is built on one met already: "フ with ゛ · fu → bu".
    // A katakana next to the hiragana you know for it: ア · a, said like あ.
    val lines = listOfNotNull(KanaCourse.built(unit.text), like, unit.note ?: word)
    KanaRow(unit.text, soundLabel(unit), lines, onSay.takeIf { !unit.mark })
}

/** "in あお (ao), “blue”": a word with [text] in, with its romaji. */
internal fun exampleLine(text: String, e: KanaExample): String =
    KanaCourse.exampleLine(text, e.word, e.reading, e.meaning)

/**
 * A kana large, its [label] and [lines] beside it, and a speaker if it has a sound: tap anywhere on it to hear it.
 * At large text the lines go under the kana instead, across the whole width, as beside it an example word broke in two (#1573).
 */
@Composable
internal fun KanaRow(text: String, label: String, lines: List<String>, onSay: (() -> Unit)?) {
    val stacked = largeText()
    // Stacked, a row is already tall, so it keeps less around it and a lesson shows another row a screen (#1835).
    val row = Modifier.fillMaxWidth().clip(WashiShape).clickable(enabled = onSay != null, role = Role.Button.takeIf { onSay != null }) { onSay?.invoke() }.padding(vertical = if (stacked) 4.dp else 8.dp)
    val head: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // A combined kana (しゃ) is two glyphs wide, too wide for this column at 44sp.
            val width = with(LocalDensity.current) { maxOf(76.dp, 34.sp.toDp() * 2 + 4.dp) }
            Text(WordSpeech.marked(tightKana(text)), fontFamily = Gothic, fontSize = if (text.length > 1) 34.sp else 44.sp, lineHeight = 50.sp, modifier = Modifier.width(width), textAlign = TextAlign.Center)
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.saidPlainly(label))
                if (!stacked) KanaRowLines(lines)
            }
            if (onSay != null) SayButton(label = "Say $label", onClick = onSay)
        }
    }
    // Whole or not yet at a scrolling page's foot, never a kana cut in half over Practice.
    if (stacked) Column(row.wholeAtFold()) {
        head(Modifier.fillMaxWidth())
        KanaRowLines(lines)
    } else head(row.wholeAtFold())
}

@Composable
private fun KanaRowLines(lines: List<String>) {
    // An arrow stays with both its sounds, and a Japanese word stays whole.
    for (line in lines) MarkedText(wholeWords(heldDots(line.replace(" → ", "\u00a0→\u00a0"))), MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.saidPlainly(line))
}

/**
 * The set's worst lookalikes beside the kana they're taken for, met before or
 * in this set, each with what tells them apart. Tap a kana to hear it.
 */
@Composable
internal fun LookAlike(notes: List<KanaLookNote>, onSay: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(top = 8.dp)
            .wholeAtFold()
            .fillMaxWidth()
            .border(1.dp, colors.outlineVariant, WashiShape)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel("Look alike")
        for (note in notes) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row {
                    for (text in listOf(note.kana) + note.like) {
                        Column(
                            Modifier.width(with(LocalDensity.current) { maxOf(48.dp, 34.sp.toDp() + 4.dp) }).clip(WashiShape).clickable(role = Role.Button) { onSay(text) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(WordSpeech.marked(tightKana(text)), fontFamily = Gothic, fontSize = 34.sp, lineHeight = 42.sp)
                            Text(KanaCourse.unit(text)?.romaji.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
                Text(WordSpeech.marked(note.tell), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
        // A katakana and its own hiragana (カ and か) never do, as a wrong answer never sounds the same (#1375).
        val footer = when {
            notes.none { it.sameSound } -> "They come up as wrong answers for each other."
            notes.any { !it.sameSound } -> "The ones that sound different come up as wrong answers for each other."
            else -> null
        }
        if (footer != null) Text(footer, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

/**
 * [text] with each ゛ and ゜ named in it drawn the size they are on a kana, and in
 * ink: as characters they're a faint speck in the corner of their box (#299).
 */
@Composable
internal fun MarkedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    // Its Japanese is marked, so TalkBack says the kana in a Japanese voice and the English around them in the phone's own.
    val marked = buildAnnotatedString {
        for ((i, c) in text.withIndex()) {
            val gap = aloneSpacing(text, i)
            when {
                c == '゛' -> appendInlineContent(DAKUTEN, "゛")
                c == '゜' -> appendInlineContent(HANDAKUTEN, "゜")
                gap != null -> withStyle(SpanStyle(letterSpacing = gap)) { append(c) }
                else -> append(c)
            }
        }
    }
    if ('゛' !in text && '゜' !in text) return Text(WordSpeech.marked(marked), style = style, color = color, modifier = modifier)
    val ink = MaterialTheme.colorScheme.onSurface
    val box = Placeholder(1.1.em, 1.1.em, PlaceholderVerticalAlign.TextCenter)
    val content = mapOf(
        DAKUTEN to InlineTextContent(box) { MarkGlyph(ink, round = false) },
        HANDAKUTEN to InlineTextContent(box) { MarkGlyph(ink, round = true) },
    )
    Text(WordSpeech.marked(marked), style = style, color = color, modifier = modifier, inlineContent = content)
}

private const val DAKUTEN = "dakuten"
private const val HANDAKUTEN = "handakuten"

/**
 * ゛ (two strokes) or ゜ (a ring) alone, as bare marks in ink, a little above the middle of the
 * line as they sit on a kana, so they don't read as a quote mark beside the text (#360).
 * No box around them: as one it read as a missing character (#1319).
 */
@Composable
private fun MarkGlyph(ink: Color, round: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val stroke = h * 0.11f
        if (round) {
            drawCircle(ink, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.2f), style = Stroke(stroke * 0.8f))
        } else {
            for (x in listOf(0.36f, 0.58f)) {
                drawLine(ink, Offset(w * x, h * 0.02f), Offset(w * (x + 0.08f), h * 0.36f), stroke, StrokeCap.Round)
            }
        }
    }
}

/** A kana's sound as taught; a mark says what it does. */
private fun soundLabel(unit: KanaUnit) = when (unit.text) {
    "っ", "ッ" -> "doubles the next sound"
    "ー" -> "makes a vowel long"
    else -> unit.romaji
}

// ------------------------------------------------------------------ questions

@Composable
private fun KanaAsk(state: Screen.Kana, step: KanaStep.Ask, vm: AppViewModel) {
    val q = step.question
    val result = step.result
    // A right answer moves on by itself once its sound has had time to play out; a wrong one waits for a tap.
    LaunchedEffect(step) {
        if (result?.correct == true) {
            delay(if (q.unit.mark) MARK_PAUSE else RIGHT_PAUSE)
            vm.awaitKanaSound(SOUND_WAIT)
            vm.nextKana()
        }
    }
    KanaQuestionPage(state, step, vm::closeKana, vm::answerKana, vm::nextKana, vm::sayKana, vm::cantListen)
}

/** The question card, its four answers under it, and once answered, how it went. */
@Composable
internal fun KanaQuestionPage(
    state: Screen.Kana,
    step: KanaStep.Ask,
    onClose: () -> Unit,
    onAnswer: (String) -> Unit,
    onGoOn: () -> Unit,
    onSay: (String) -> Unit,
    onCantListen: () -> Unit,
    // The kana's font. A test has no font resources, so it passes the default.
    glyphs: FontFamily = Gothic,
) {
    val q = step.question
    val result = step.result
    val wrong = result != null && !result.correct
    // Once answered, a tap anywhere goes on, the answers included: that's where the thumb is.
    // Only a gesture: a clickable here would read the whole page as one disabled node, the question
    // last (#672). For TalkBack the answers and a missed question's card go on.
    val tapToGoOn = if (result == null) Modifier else Modifier.pointerInput(onGoOn) { detectTapGestures { onGoOn() } }
    // A traversal group, so the card's place ahead of the rest holds for this page.
    Column(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.then(tapToGoOn)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            WashiIconButton(WashiIcons.Close, "Close", onClose)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
                // A count of 0 is left out, but never both: a header with nothing in it reads as a glitch (#1327).
                val counts = listOfNotNull(
                    state.newLeft.takeIf { it > 0 }?.let { "$it new" to MaterialTheme.colorScheme.primary },
                    state.checkLeft.takeIf { it > 0 }?.let { "$it to check" to MaterialTheme.colorScheme.tertiary },
                ).ifEmpty { listOf("0 left" to MaterialTheme.colorScheme.onSurfaceVariant) }
                for ((text, color) in counts) Text(text, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            // Balances the close button, so the counts sit in the middle.
            Spacer(Modifier.size(48.dp))
        }
        SittingBar(state.progress, Modifier.padding(horizontal = 20.dp))

        val cardShape = MaterialTheme.shapes.large
        val colors = MaterialTheme.colorScheme
        val said = inJapanese(kanaCardSays(q, step.picked.takeIf { wrong }, answered = result != null))
        Column(
            Modifier
                // TalkBack reads the card first, and again whenever what it says changes: the next
                // question, or how an answer went.
                .semantics(mergeDescendants = true) {
                    isTraversalGroup = true
                    traversalIndex = -1f
                    liveRegion = LiveRegionMode.Polite
                    text = said
                    if (wrong) {
                        role = Role.Button
                        onClick("Go on") { onGoOn(); true }
                    }
                }
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .clip(cardShape)
                .background(colors.surfaceContainerLow)
                .border(1.dp, colors.outlineVariant, cardShape),
        ) {
            // Indigo when you answer with a sound, vermilion when you answer with a kana, as on the word cards.
            Text(
                if (q.listen) "Sound → kana" else if (q.unit.mark) "Word → sound" else "Kana → sound",
                style = MaterialTheme.typography.labelLarge,
                color = if (q.listen) colors.onPrimary else colors.onSecondary,
                modifier = Modifier.fillMaxWidth().background(if (q.listen) colors.primary else colors.secondary).padding(horizontal = 24.dp, vertical = 8.dp).clearAndSetSemantics {},
            )
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val density = LocalDensity.current
                val type = MaterialTheme.typography
                val bodyWidth = maxWidth - 48.dp
                val hintHeight = with(density) { type.labelMedium.lineHeight.toDp() } + 12.dp
                // On a short phone at large text a miss's kana and their sounds need the hint's room, and a tap
                // anywhere goes on without it (#1570).
                val hint = wrong && maxHeight - hintHeight - CARD_PAD * 2 >= feedbackCaption() + 48.dp
                Column(Modifier.fillMaxSize()) {
                    CardBody(q, Modifier.weight(1f)) { room ->
                        if (wrong) {
                            Feedback(q, step, onSay, glyphs, room, bodyWidth)
                        } else if (q.listen) {
                            ListenPrompt(room, onSay = { onSay(q.unit.text) }, onCantListen)
                        } else {
                            val below = if (q.unit.mark) with(density) { type.bodyMedium.lineHeight.toDp() } + 8.dp else 0.dp
                            val glyph = if (q.unit.mark) fittedGlyph(q.prompt, glyphs, 56.dp, 64.dp, room - below) else fittedGlyph(q.prompt, glyphs, 112.dp, 124.dp, room)
                            Text(
                                tightKana(q.prompt),
                                fontFamily = glyphs,
                                fontSize = with(density) { glyph.size.toSp() },
                                lineHeight = with(density) { glyph.line.toSp() },
                                modifier = Modifier.testTag("kana-prompt").clearAndSetSemantics {},
                            )
                            if (q.unit.mark) {
                                Spacer(Modifier.height(8.dp))
                                Text("How is it said?", style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                            }
                        }
                    }
                    if (hint) {
                        Text(
                            "Tap to go on",
                            style = type.labelMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clearAndSetSemantics {},
                        )
                    }
                }
            }
        }

        Options(q, step, onAnswer, onGoOn, glyphs, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp))
    }
}

/** [said] with its kana marked as Japanese, so a screen reader can say them in a Japanese voice. */
private fun inJapanese(said: String) = WordSpeech.marked(said)

/**
 * What TalkBack reads for the question card: the question, or once answered, what was right,
 * with your pick after a miss ([wrongPick], the answer you tapped).
 */
internal fun kanaCardSays(q: KanaQuestion, wrongPick: String?, answered: Boolean): String {
    if (!answered) {
        return when {
            q.listen -> "Sound to kana. Pick the kana you hear"
            q.unit.mark -> "Word to sound. ${q.prompt}. How is it said?"
            else -> "Kana to sound. ${q.prompt}"
        }
    }
    val right = if (q.unit.mark) "${q.prompt} is ${q.answer}" else "${q.unit.text} is ${q.unit.romaji}"
    if (wrongPick == null) return "Right. $right"
    if (q.unit.mark) return "Wrong. $right. ${q.unit.text} ${soundLabel(q.unit)}. You picked $wrongPick"
    // The pick as it was on its button, then what that stands for.
    val unit = q.optionUnits.getOrNull(q.options.indexOf(wrongPick))?.let { KanaCourse.unit(it) }
    val other = unit?.let { if (q.listen) it.romaji else it.text }
    return "Wrong. $right. You picked " + listOfNotNull(wrongPick, other).joinToString(", ")
}

/** A wrong answer: the right kana beside the one you picked, each with its sound, fitted to [room] by [width]. */
@Composable
private fun Feedback(q: KanaQuestion, step: KanaStep.Ask, onSay: (String) -> Unit, glyphs: FontFamily, room: Dp, width: Dp) {
    val picked = step.result?.picked?.let { KanaCourse.unit(it) }
    val density = LocalDensity.current
    val type = MaterialTheme.typography
    if (q.unit.mark) {
        // The card says all of this.
        val below = with(density) { type.headlineSmall.lineHeight.toDp() + type.bodyMedium.lineHeight.toDp() * 2 } + 12.dp
        val glyph = fittedGlyph(q.prompt, glyphs, 48.dp, 56.dp, room - below)
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(WordSpeech.marked(tightKana(q.prompt)), fontFamily = glyphs, fontSize = with(density) { glyph.size.toSp() }, lineHeight = with(density) { glyph.line.toSp() })
            Text(q.answer, style = type.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.washi.pine)
            Text(soundLabel(q.unit).replaceFirstChar { it.uppercase() } + ".", style = type.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }
    // One size for both, so the two compare: as tall as the card leaves under their sounds, and as wide as half the
    // card leaves for the longer of them (ファ beside フォ).
    val longer = if (picked != null && picked.text.length > q.unit.text.length) picked.text else q.unit.text
    val glyph = fittedGlyph(longer, glyphs, 72.dp, 82.dp, room - feedbackCaption(), (width - FEEDBACK_GAP) / 2)
    Row(horizontalArrangement = Arrangement.spacedBy(FEEDBACK_GAP), verticalAlignment = Alignment.Top) {
        FeedbackKana(q.unit, "○", MaterialTheme.washi.pine, glyphs, glyph, Modifier.weight(1f, fill = false)) { onSay(q.unit.text) }
        if (picked != null) FeedbackKana(picked, "×", MaterialTheme.colorScheme.error, glyphs, glyph, Modifier.weight(1f, fill = false)) { onSay(picked.text) }
    }
}

private val FEEDBACK_GAP = 28.dp

/** The height of a miss's sound line under its kana: the romaji, or the speaker beside it if that's taller. */
@Composable
private fun feedbackCaption(): Dp {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    // As drawn: ○ is taller than the line it's on.
    val drawn = remember(style, density) { with(density) { measurer.measure("○ a", style).size.height.toDp() } }
    return maxOf(drawn, 36.dp)
}

/** A kana and its sound, marked ○ for the right one or × for your pick, so colour isn't the only cue. */
@Composable
private fun FeedbackKana(unit: KanaUnit, mark: String, color: Color, glyphs: FontFamily, glyph: Glyph, modifier: Modifier, onSay: () -> Unit) {
    val density = LocalDensity.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // The card says both kana; the speaker says whose it is.
        Text(
            tightKana(unit.text),
            fontFamily = glyphs,
            fontSize = with(density) { glyph.size.toSp() },
            lineHeight = with(density) { glyph.line.toSp() },
            modifier = Modifier.testTag("kana-feedback").clearAndSetSemantics {},
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$mark ${unit.romaji}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics {})
            SayButton(label = "Say ${unit.romaji}", onClick = onSay)
        }
    }
}

/**
 * A sound question's speaker, its line and "Can't listen now". Where they don't fit under each other (a short phone
 * at large text), the speaker goes beside "Can't listen now" and the line, which TalkBack has from the card, goes,
 * so a learner who can't listen never has to guess (#1570).
 */
@Composable
private fun ListenPrompt(room: Dp, onSay: () -> Unit, onCantListen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val density = LocalDensity.current
    val button = maxOf(48.dp, with(density) { type.labelLarge.lineHeight.toDp() } + 20.dp)
    val full = 96.dp + 24.dp + with(density) { type.bodyMedium.lineHeight.toDp() } + button
    val speaker: @Composable (Dp) -> Unit = { size ->
        Box(Modifier.size(size).clip(WashiShape).clickable(role = Role.Button, onClick = onSay), contentAlignment = Alignment.Center) {
            Icon(WashiIcons.Sound, contentDescription = "Play it again", tint = colors.primary, modifier = Modifier.size(size * 2 / 3))
        }
    }
    // Muted on the bus: the same kana by sight instead, with no miss.
    val cantListen: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(onClick = onCantListen, modifier = modifier) {
            Text("Can't listen now", style = type.labelLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    if (room >= full) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            speaker(96.dp)
            Text("Pick the kana you hear", style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
            cantListen(Modifier)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            speaker(room.coerceIn(48.dp, 96.dp))
            cantListen(Modifier.weight(1f, fill = false))
        }
    }
}

/**
 * The card's body: centred in the room the card has, and scrolling rather than clipping if it can't fit. Each
 * [question] starts at the top, whatever the last one was scrolled to.
 */
@Composable
private fun CardBody(question: KanaQuestion, modifier: Modifier, content: @Composable ColumnScope.(room: Dp) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = CARD_PAD)) {
        val room = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(remember(question) { ScrollState(0) }).heightIn(min = room),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) { content(room) }
    }
}

private val CARD_PAD = 8.dp

/** A display kana's size and line height. */
internal data class Glyph(val size: Dp, val line: Dp) {
    operator fun times(scale: Float) = Glyph(size * scale, line * scale)
}

/**
 * [text] at [most] on a [line] line, shrunk to fit [room] and [width] as the font really draws it, which can be taller
 * than its line.
 */
@Composable
private fun fittedGlyph(text: String, glyphs: FontFamily, most: Dp, line: Dp, room: Dp, width: Dp = Dp.Infinity): Glyph {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val drawn = remember(text, glyphs, most, line, density) {
        val laid = measurer.measure(
            tightKana(text),
            TextStyle(fontFamily = glyphs, fontSize = with(density) { most.toSp() }, lineHeight = with(density) { line.toSp() }),
            softWrap = false,
        )
        with(density) { DpSize(laid.size.width.toDp(), laid.size.height.toDp()) }
    }
    val glyph = fitGlyph(room, most, line, drawn.height)
    // Too wide (ファ beside フォ on a narrow card): narrower still.
    return if (width == Dp.Infinity || drawn.width * (glyph.size / most) <= width) glyph else glyph * (width / (drawn.width * (glyph.size / most)))
}

/**
 * A display kana [most] big on a [line] line, shrunk to fit [room] rather than clipped, and never under [least].
 * It's sized in dp, not sp: it's far bigger than any text already, and growing it with the phone's text size only
 * pushed it off the card (#1570).
 */
internal fun fitGlyph(room: Dp, most: Dp, line: Dp, drawn: Dp = line, least: Dp = 24.dp): Glyph {
    // [drawn] is its height at [most], which a font can make a touch past its line.
    val scale = ((room - 4.dp) / maxOf(line, drawn)).coerceIn(minOf(1f, least / most), 1f)
    return Glyph(most * scale, line * scale)
}

/**
 * The four answers, two by two. Once answered, the right one has a heavy ink outline and ○ Right, and a wrong pick a
 * light one and × Wrong. Not filled pine and crimson: those are the word cards' Right and Wrong grade buttons, and a
 * tap here only goes on (#1855).
 */
@Composable
private fun Options(q: KanaQuestion, step: KanaStep.Ask, onAnswer: (String) -> Unit, onGoOn: () -> Unit, glyphs: FontFamily, modifier: Modifier) {
    val answered = step.result != null
    // One height for all four, with room under the answer for "Right" or "Wrong" at any text size.
    val height = with(LocalDensity.current) { maxOf(72.dp, ((if (q.listen) 34.sp else 22.sp).toDp() + 13.sp.toDp()) * 1.5f + 4.dp) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in q.options.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (option in row) {
                    val right = option == q.answer
                    val colors = MaterialTheme.colorScheme
                    val (container, content) = when {
                        answered && (right || option == step.picked) -> colors.surface to colors.onSurface
                        else -> colors.surfaceContainerLow to colors.onSurface.copy(alpha = if (answered) 0.4f else 1f)
                    }
                    val (edge, edgeColor) = when {
                        answered && right -> 3.dp to colors.onSurface
                        answered && option == step.picked -> 1.5.dp to colors.onSurface.copy(alpha = 0.6f)
                        answered -> 1.dp to colors.outline.copy(alpha = 0.4f)
                        else -> 1.dp to colors.outline
                    }
                    // Marked as well as coloured, so colour isn't the only cue, and said for TalkBack.
                    val (mark, state) = when {
                        answered && right -> "○" to "Right"
                        answered && option == step.picked -> "×" to "Wrong"
                        else -> null to null
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(height)
                            .clip(WashiShape)
                            .background(container)
                            .border(edge, edgeColor, WashiShape)
                            // After a right answer the card says "Right" itself, and the state of the button
                            // just tapped would say it again (#1574). After a miss both buttons say which they are.
                            .semantics { if (state != null && step.result?.correct != true) stateDescription = state }
                            .clickable(role = Role.Button, onClickLabel = if (answered) "Go on" else null) {
                                if (answered) onGoOn() else onAnswer(option)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (mark != null) {
                                    Text(mark, fontFamily = glyphs, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = content, modifier = Modifier.clearAndSetSemantics {})
                                }
                                Text(
                                    WordSpeech.marked(tightKana(option)),
                                    fontFamily = if (q.listen) glyphs else null,
                                    fontSize = if (q.listen) 34.sp else 22.sp,
                                    lineHeight = if (q.listen) 40.sp else 28.sp,
                                    fontWeight = if (q.listen) null else FontWeight.Bold,
                                    color = content,
                                )
                                // Asked by sound, the right kana's sound in writing too, for anyone who couldn't hear it.
                                if (answered && right && q.listen) Text(WordSpeech.marked(tightKana(q.prompt)), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = content)
                            }
                            // In words as well, as on the word cards' grade buttons: ○ alone reads as a letter O to many.
                            if (state != null) Text(state, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = content, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            }
        }
    }
}

// How long a right answer stays up, its sound playing, before the next question: at least RIGHT_PAUSE,
// long enough to see it with the sound off (MARK_PAUSE for a mark's word, which the phone's voice is slower to say), then on until its
// recording ends, but no more than SOUND_WAIT longer.
private const val RIGHT_PAUSE = 1000L
private const val MARK_PAUSE = 1200L
private const val SOUND_WAIT = 2500L

internal enum class KanaTap { ANSWER, GO_ON, NONE }

/**
 * What a tap at [at] does on a question shown at [shownAt] and answered at [answeredAt]: answers it,
 * goes on, or nothing within TAP_GAP of either, so a quick double tap neither answers and goes on
 * nor goes on and answers the next question. After a [wrong] answer it waits longer, MISS_GAP and
 * while the right kana's sound is [playing] (up to MISS_WAIT), so a reflex tap can't skip the correction.
 */
internal fun kanaTap(shownAt: Long, answeredAt: Long?, at: Long, wrong: Boolean = false, playing: Boolean = false): KanaTap {
    if (answeredAt == null) return if (at - shownAt < TAP_GAP) KanaTap.NONE else KanaTap.ANSWER
    val since = at - answeredAt
    val waiting = if (wrong) since < MISS_GAP || (playing && since < MISS_WAIT) else since < TAP_GAP
    return if (waiting) KanaTap.NONE else KanaTap.GO_ON
}

private const val TAP_GAP = 400L
private const val MISS_GAP = 1000L
private const val MISS_WAIT = 2500L

// ------------------------------------------------------------------ done

@Composable
private fun KanaDone(step: KanaStep.Done, vm: AppViewModel) = KanaDonePage(
    step,
    onSay = vm::sayKana,
    onClose = vm::closeKana,
    onMain = if (step.cardsNext > 0) vm::kanaThenReview else vm::closeKana,
    onMore = vm::moreKana,
)

/**
 * The end of a kana sitting. It leads with that it's done and what it did, then today's new kana; the whole
 * chart, its tabs and legend are one tap away under a fold (#1414), opening on today's script.
 */
@Composable
internal fun KanaDonePage(step: KanaStep.Done, onSay: (String) -> Unit, onClose: () -> Unit, onMain: () -> Unit, onMore: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        // A screen reader has Close, then the buttons, then the page: the chart is a stop a kana, and they'd be
        // behind them all (#1154). The chart can't just go last, as it scrolls with the words above it.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics {
                isTraversalGroup = true
                traversalIndex = -2f
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WashiIconButton(WashiIcons.Close, "Close", onClose)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Kana practice done", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            kanaDoneLine(step)?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // The one milestone the checks don't show: there are no more new kana (#2108).
            kanaCourseLine(step)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            // Today's new kana up here, where they're seen without scrolling: katakana comes in the stories'
            // order, so their rows are often far down the chart (#1434).
            val newRows = step.chart.state.newTodayRows(step.chart.today)
            if (newRows.isNotEmpty()) NewToday(newRows, step.chart, onSay)
            var chart by rememberSaveable { mutableStateOf(false) }
            FoldRow("Kana chart", chart) { chart = !chart }
            if (chart) KanaChartView(
                step.chart,
                onSay,
                legend = true,
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 8.dp).semantics {
                isTraversalGroup = true
                traversalIndex = -1f
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // One next step and at most one quiet link (#927): the cards the sitting goes on to, else Done.
            // Leaving before the cards is the close button's job.
            PrimaryButton(onClick = onMain, modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)) {
                Text(kanaDoneMain(step.cardsNext), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            // Past the day's allowance, what more costs, or that more come tomorrow in the link's place (#1198).
            step.offer?.line?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            kanaDoneMore(step.more)?.let { more -> MoreKanaLink(more, Modifier.padding(top = 4.dp), onMore) }
        }
    }
}

/** What the sitting did, under the done page's heading: "5 new kana, 12 checked." and what comes later. */
internal fun kanaDoneLine(step: KanaStep.Done): String? = listOfNotNull(
    listOfNotNull(
        step.learned.takeIf { it > 0 }?.let { if (it == 1) "1 new kana" else "$it new kana" },
        step.checked.takeIf { it > 0 }?.let { "$it checked" },
    ).joinToString(", ").takeIf { it.isNotEmpty() }?.let { "$it." },
    kanaCheckLine(step.laterAt)?.let { "$it." },
    KanaCounts.CLEAR_HINT.takeIf { step.chart.state.toLearn.none { step.chart.state.stage(it) == KanaStage.CLEAR } },
).joinToString(" ").takeIf { it.isNotEmpty() }

/** Said under the done page's counts the day the last new kana comes in ([KanaState.lastNewKanaOn]). */
internal fun kanaCourseLine(step: KanaStep.Done): String? =
    "That's every new kana. From now on, checks just keep them fresh.".takeIf { step.chart.state.lastNewKanaOn(step.chart.today) }

/** The script a chart opens on, the done page's and the Dictionary's alike ([KanaState.chartScript], #1990). */
internal fun kanaChartScript(chart: KanaChart): Script = chart.state.chartScript(chart.today)

/** Today's new kana, a chart row each, as the chart draws them. */
@Composable
private fun NewToday(rows: List<List<String>>, chart: KanaChart, onSay: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel("New today", Modifier.padding(bottom = 2.dp))
        for (row in rows) {
            // The heading has said they're new today, so each is just its kana and sound (#1574).
            ChartGrid(listOf(row), chart, onSay, columns = KanaCourse.chartColumns(row.first()), saysStage = false)
        }
    }
}

/**
 * "Learn 5 more kana" as a quiet text link (#1173): the day's new kana are met, so it mustn't read as the thing
 * to do next, as a button's bold label did. Still 48 dp tall to touch.
 */
@Composable
private fun MoreKanaLink(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textDecoration = TextDecoration.Underline,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(WashiShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** The done page's button: on to the [cards] the sitting goes on to, else Done. */
internal fun kanaDoneMain(cards: Int): String = when (cards) {
    0 -> "Done"
    else -> "Now ${cardCount(cards)}"
}

/** The words of the done page's link to the next set, which is extra: today's came in the sitting already. */
internal fun kanaDoneMore(more: Int): String? = more.takeIf { it > 0 }?.let { "Learn $it more kana" }

// ------------------------------------------------------------------ chart

/** The basic kana by row of the chart, a vowel to a column; null leaves a gap. */
private val BASIC_ROWS = listOf(
    "あいうえお", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの",
    "はひふへほ", "まみむめも", "や ゆ よ", "らりるれろ", "わ   を", "ん    ",
).map { row -> row.map { c -> c.toString().takeIf { c != ' ' } } }

private val VOICED_ROWS = listOf("がぎぐげご", "ざじずぜぞ", "だぢづでど", "ばびぶべぼ", "ぱぴぷぺぽ")
    .map { row -> row.map { it.toString() } }

private val COMBINED_ROWS = "きしちにひみりぎじびぴ".map { c -> "ゃゅょ".map { small -> "$c$small" } }

/**
 * Every kana with its sound, hiragana or katakana, drawn by where you are
 * ([KanaTileLook]). Tap one to hear it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KanaChartView(
    chart: KanaChart,
    onSay: (String) -> Unit,
    modifier: Modifier = Modifier,
    legend: Boolean = false,
    /** Reopens a lesson; with it, the script's lessons are listed under a fold. */
    onLesson: ((KanaLesson) -> Unit)? = null,
) {
    val state = chart.state
    // Every chart opens on today's script, with no way to pass another, so the Dictionary's and the done page's can't drift (#1990).
    var script by rememberSaveable { mutableStateOf(kanaChartScript(chart)) }
    fun spell(text: String) = if (script == Script.KATAKANA) Kana.toKatakana(text) else text
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val scripts: @Composable () -> Unit = {
            WashiChip(selected = script == Script.HIRAGANA, onClick = { script = Script.HIRAGANA }, label = "Hiragana")
            WashiChip(selected = script == Script.KATAKANA, onClick = { script = Script.KATAKANA }, label = "Katakana")
        }
        val hint: @Composable () -> Unit = {
            Text("Tap to hear", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // At large text the hint goes under the two scripts, rather than into what's left beside them.
        if (largeText()) {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { scripts() }
            hint()
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { scripts() }
            Spacer(Modifier.weight(1f))
            hint()
        }
        if (onLesson != null) ChartLessons(script, onLesson)
        val learning = state.toLearn.filter { KanaCourse.unit(it)?.script == script }
        if (learning.isNotEmpty()) {
            val name = if (script == Script.HIRAGANA) "Hiragana" else "Katakana"
            SectionLabel("$name · ${KanaCounts.progress(learning.count { state.stage(it) == KanaStage.LEARNING }, learning.count { state.stage(it) == KanaStage.CLEAR })}")
        }
        // Above the grid, where it's seen without scrolling: the tints mean nothing without it.
        if (legend) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                for (look in KanaTileLook.entries) LegendItem(look)
            }
        }
        ChartGrid(BASIC_ROWS.map { row -> row.map { it?.let(::spell) } }, chart, onSay)
        SectionLabel("Voiced ゛ ゜", Modifier.padding(top = 6.dp))
        ChartGrid(VOICED_ROWS.map { row -> row.map(::spell) }, chart, onSay)
        SectionLabel("Combined", Modifier.padding(top = 6.dp))
        ChartGrid(COMBINED_ROWS.map { row -> row.map(::spell) }, chart, onSay, columns = 3)
        // The marks, and katakana's spellings for borrowed sounds.
        val others = KanaCourse.units.filter { u ->
            u.script == script && (u.mark || (script == Script.KATAKANA && u.text.length == 2 && u.text[1] !in "ャュョ") || u.text == "ヴ")
        }
        if (others.isNotEmpty()) {
            SectionLabel(if (script == Script.KATAKANA) "Marks and borrowed sounds" else "Marks", Modifier.padding(top = 6.dp))
            // Two kana a tile (ファ) take three to a row, as the combinations do, so they stay on one line at large text (#2071).
            val (pairs, singles) = others.map { it.text }.partition { it.length == 2 }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (singles.isNotEmpty()) ChartGrid(singles.chunked(5), chart, onSay)
                if (pairs.isNotEmpty()) ChartGrid(pairs.chunked(3), chart, onSay, columns = 3)
            }
        }
    }
}

/**
 * [script]'s lessons, to read again: one quiet row, closed until tapped so
 * the chart stays in view. All of them, seen or not, as the chart shows
 * every kana: which were seen isn't known for sittings before #1118, and
 * someone who read kana already never saw any.
 */
@Composable
private fun ChartLessons(script: Script, onLesson: (KanaLesson) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        val name = if (script == Script.HIRAGANA) "Hiragana lessons" else "Katakana lessons"
        FoldRow(name, open) { open = !open }
        if (open) {
            for (lesson in KanaCourse.sets.filter { it.script == script }.mapNotNull { it.lesson }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(WashiShape)
                        .clickable(onClickLabel = "Read the lesson", role = Role.Button) { onLesson(lesson) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val mark = when (lesson) {
                        KanaLesson.DAKUTEN -> " ゛"
                        KanaLesson.HANDAKUTEN -> " ゜"
                        else -> ""
                    }
                    // The marks are named, as a screen reader may skip a lone ゛ or ー.
                    val said = when (lesson) {
                        KanaLesson.DAKUTEN -> "Voiced kana, dakuten"
                        KanaLesson.HANDAKUTEN -> "From h to p, handakuten"
                        KanaLesson.LONG_VOWEL -> "The long vowel dash"
                        else -> lesson.title
                    }
                    Text(
                        lesson.title + mark,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.semantics { contentDescription = said },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartGrid(rows: List<List<String?>>, chart: KanaChart, onSay: (String) -> Unit, columns: Int = 5, saysStage: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (n in 0 until columns) {
                    val unit = row.getOrNull(n)?.let { KanaCourse.unit(it) }
                    Box(Modifier.weight(1f)) { if (unit != null) ChartCell(unit, chart, onSay, saysStage) }
                }
            }
        }
    }
}

/**
 * A chart tile's state, which TalkBack says as [said] (#1670). Each is told
 * apart by its edge and a mark as well as its colour: not started is an empty
 * dashed outline, learning (ochre) and new today (vermilion) are filled, and
 * clear (pine, finished) is filled with a ✓. The legend draws the same tiles.
 */
internal enum class KanaTileLook(val said: String) {
    NEW_TODAY("new today"), LEARNING("learning"), CLEAR("clear"), NOT_STARTED("not started");

    companion object {
        fun of(stage: KanaStage, newToday: Boolean): KanaTileLook = when {
            newToday -> NEW_TODAY
            stage == KanaStage.LEARNING -> LEARNING
            stage == KanaStage.NEW -> NOT_STARTED
            else -> CLEAR
        }
    }
}

/** The colour of [look]'s edge and fill, from the colour roles: vermilion new, ochre learning, pine finished. */
@Composable
private fun KanaTileLook.hue(): Color = when (this) {
    KanaTileLook.NEW_TODAY -> MaterialTheme.colorScheme.primary
    KanaTileLook.LEARNING -> MaterialTheme.colorScheme.tertiary
    KanaTileLook.CLEAR -> MaterialTheme.washi.pine
    KanaTileLook.NOT_STARTED -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** [look]'s tile: a tint and a solid edge, or for not started a dashed one and no fill. */
@Composable
private fun Modifier.kanaTile(look: KanaTileLook): Modifier {
    val hue = look.hue()
    return if (look == KanaTileLook.NOT_STARTED) {
        val edge = hue.copy(alpha = 0.6f)
        clip(WashiShape).drawBehind {
            val width = 1.dp.toPx()
            drawRoundRect(
                edge,
                topLeft = Offset(width / 2, width / 2),
                size = Size(size.width - width, size.height - width),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        }
    } else {
        clip(WashiShape).background(hue.copy(alpha = if (look == KanaTileLook.CLEAR) 0.13f else 0.16f)).border(1.dp, hue.copy(alpha = 0.6f), WashiShape)
    }
}

/** Clear's ✓, in a tile's top corner, out of the kana's way. */
@Composable
private fun ClearMark(modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Icon(WashiIcons.Check, null, modifier.size(size), tint = MaterialTheme.washi.pine)
}

@Composable
private fun ChartCell(unit: KanaUnit, chart: KanaChart, onSay: (String) -> Unit, saysStage: Boolean) {
    val colors = MaterialTheme.colorScheme
    val look = KanaTileLook.of(chart.state.stage(unit.text), chart.state.isNewToday(unit.text, chart.today))
    // Not started is muted rather than faded, so its small romaji stays readable.
    val ink = when (look) {
        KanaTileLook.NEW_TODAY -> colors.primary
        KanaTileLook.NOT_STARTED -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .kanaTile(look)
            .semantics { if (saysStage) stateDescription = look.said }
            .clickable(enabled = !unit.mark, role = Role.Button.takeIf { !unit.mark }) { onSay(unit.text) },
    ) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.Center).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(WordSpeech.marked(tightKana(unit.text)), fontFamily = Gothic, fontSize = 24.sp, lineHeight = 28.sp, color = ink)
            Text(
                if (unit.mark) "" else unit.romaji,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (look == KanaTileLook.CLEAR) ClearMark(Modifier.align(Alignment.TopEnd).padding(3.dp))
    }
}

/** A small tile drawn as the chart's are, and its name; the name alone is read, as the tile only shows it. */
@Composable
private fun LegendItem(look: KanaTileLook) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(18.dp).kanaTile(look), contentAlignment = Alignment.Center) {
            if (look == KanaTileLook.CLEAR) ClearMark(size = 12.dp)
        }
        Text(look.said, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
