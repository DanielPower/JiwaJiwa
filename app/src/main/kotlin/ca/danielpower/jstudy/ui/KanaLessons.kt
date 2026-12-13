package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLesson

/** A kana and the space before its sound: "し shi". */
private val KANA_SOUND = Regex("([ぁ-ヺ]) (?=[a-z])")

/**
 * A page on what's new in a set, before its intro: the vowels before the
 * first row, ゛ before the first voiced row, and so on. It shows once:
 * gone on from, it's seen (#1118); closed
 * before that, it shows again. The vowels', っ's, ー's and the borrowed
 * sounds' pages are also their set's intro, so they go straight on to
 * practice (#1669, #1689). Each shows only the sounds its own day brings in (#1689).
 *
 * With [onBack] it's the same page reopened from the kana chart, to read
 * again (#1127): Back in place of Continue or practice, and nothing saved.
 */
@Composable
fun KanaLessonPage(step: KanaStep.Lesson, vm: AppViewModel, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize()) {
        if (onBack == null) {
            NewKanaBar(step.intro.set, vm::closeKana)
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                WashiIconButton(WashiIcons.Back, "Back", onBack)
                Text("Kana lesson", style = MaterialTheme.typography.titleMedium)
            }
        }
        val scroll = rememberScrollState()
        // Its kana rows are whole or wait below the foot, as on a set's intro.
        FoldColumn(scroll, Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(4.dp)) {
            when (step.lesson) {
                KanaLesson.VOWELS -> Vowels(step, vm)
                KanaLesson.DAKUTEN -> Dakuten(vm)
                KanaLesson.HANDAKUTEN -> Handakuten(vm)
                KanaLesson.SMALL_YA -> SmallYa(vm)
                KanaLesson.SMALL_TSU -> SmallTsu(vm)
                KanaLesson.KATAKANA -> Katakana(step.carryLine, step.rowsLine, vm)
                KanaLesson.LONG_VOWEL -> LongVowel(vm)
                KanaLesson.BORROWED -> Borrowed(step, vm)
            }
            // Each page that ends in "I know these" says what it does; from text size 1.6 the footer can't, so it's here.
            if (onBack == null && step.goesToPractice) KnowTheseNote()
        }
        MoreBelow(scroll)
        if (onBack != null) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp)) {
                SecondaryButton(onClick = onBack, modifier = Modifier.weight(1f).heightIn(min = 58.dp)) {
                    Text("Back", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (step.goesToPractice) {
            PracticeButtons(vm)
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp)) {
                PrimaryButton(onClick = vm::kanaLessonDone, modifier = Modifier.weight(1f).heightIn(min = 58.dp)) {
                    Text("Continue", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A lesson's heading, and its name in the kana chart's list of them. */
internal val KanaLesson.title: String
    get() = when (this) {
        KanaLesson.VOWELS -> "Five vowels"
        KanaLesson.DAKUTEN -> "Voiced kana"
        KanaLesson.HANDAKUTEN -> "From h to p"
        KanaLesson.SMALL_YA -> "Small ゃ ゅ ょ"
        KanaLesson.SMALL_TSU -> "Small っ"
        KanaLesson.KATAKANA -> "Katakana"
        KanaLesson.LONG_VOWEL -> "The long vowel ー"
        KanaLesson.BORROWED -> "Borrowed sounds"
    }

// ------------------------------------------------------------------ lessons

@Composable
private fun Vowels(step: KanaStep.Lesson, vm: AppViewModel) {
    Title(KanaLesson.VOWELS.title)
    Para("Japanese has just five vowels, and each one always sounds the same. Tap one to hear it.", bottom = 4.dp)
    for ((kana, like) in listOf(
        "あ" to "as in “father”",
        "い" to "as in “ski”",
        "う" to "as in “food”, lips relaxed",
        "え" to "as in “get”",
        "お" to "as in “go”, but short (おお is two of them: a long o)",
    )) {
        val example = step.intro.examples[kana]?.let { exampleLine(kana, it) }
        KanaRow(kana, KanaCourse.unit(kana)!!.romaji, listOfNotNull(like, example), onSay = { vm.sayKana(kana) })
    }
    // The set's intro is skipped, so its lookalike (お and あ) is told apart here.
    if (step.intro.looks.isNotEmpty()) LookAlike(step.intro.looks, vm::sayKana)
    Heading("Every other kana adds a consonant")
    Para("か is k + a, き is k + i, and so on. So the kana chart is a grid: a column for each vowel, a row for each consonant. You’ll learn it a row a day, or two short ones.")
    SoundChart()
    Para("In red, the few that bend the pattern: し is shi, ち chi, つ tsu, ふ fu, and を is o. ん, the last kana, is just n.", top = 8.dp, small = true)
}

@Composable
private fun Dakuten(vm: AppViewModel) {
    Title(KanaLesson.DAKUTEN.title)
    Para("Two small strokes, ゛, called dakuten, voice a kana’s consonant: your mouth does the same thing, but your throat buzzes. Feel it with a finger on your throat as you say “k”, then “g”.")
    // Only the k row: the other rows come on later days, so naming their sounds here muddled what today's were (#1689).
    val (plain, voiced) = KanaLessonPages.dakuten
    PairRow(plain, voiced, "k → g", "ka → ga", vm)
    Para("The whole row changes the same way: か き く け こ become が ぎ ぐ げ ご.", top = 8.dp)
    Para("Three more rows take ゛. They come later, each on a day of its own.", top = 8.dp, small = true)
}

@Composable
private fun Handakuten(vm: AppViewModel) {
    Title(KanaLesson.HANDAKUTEN.title)
    Para("A small circle, ゜, called handakuten, goes only on the は row, and turns h into p.")
    for ((plain, marked) in KanaLessonPages.handakuten) {
        PairRow(plain, marked, "${KanaCourse.unit(plain)!!.romaji} → ${KanaCourse.unit(marked)!!.romaji}", null, vm)
    }
    Para("ふ is fu, but ぷ is pu, just as ぶ is bu.", top = 8.dp, small = true)
    Para("Long ago, は was said “pa”, which is why ゛ turns h into b.", small = true)
}

@Composable
private fun SmallYa(vm: AppViewModel) {
    Title(KanaLesson.SMALL_YA.title)
    Para("Written small after a kana that ends in i, ゃ ゅ ょ blend with it into one quick sound: き + ゃ is kya, not ki-ya.")
    for (kana in KanaLessonPages.smallYa) KanaRow(kana, KanaCourse.unit(kana)!!.romaji, listOf("き + small ${kana.substring(1)}"), onSay = { vm.sayKana(kana) })
    // The words and the rest use only き and し's, the day's two rows (#1689).
    Para("The size matters:", top = 8.dp)
    Words(KanaLessonPages.smallYaWords, vm)
    Para("し loses the y: しゃ is sha, しゅ shu, しょ sho.", top = 12.dp)
    Para("Every kana that ends in i takes them. The rest come later, two rows at a time.", top = 8.dp, small = true)
}

@Composable
private fun SmallTsu(vm: AppViewModel) {
    Title(KanaLesson.SMALL_TSU.title)
    Para("A small っ doubles the consonant after it: you pause for a beat, then say it. It has no sound of its own.")
    Para("Hear the difference:", top = 8.dp)
    Words(KanaLessonPages.smallTsuWords, vm)
}

@Composable
private fun Katakana(carryLine: String, rowsLine: String, vm: AppViewModel) {
    Title(KanaLesson.KATAKANA.title)
    Para("Katakana spells the same sounds as hiragana, in sharper shapes. You’ll see it in borrowed words, like コーヒー, “coffee” (ー makes the sound long), and foreign names, like アレックス.")
    if (carryLine.isNotEmpty()) Para(carryLine, top = 8.dp)
    Heading("Some look like their hiragana")
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in KanaLessonPages.katakanaPairs.chunked(3)) {
            Row(Modifier.wholeAtFold(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (hiragana in row) {
                    val katakana = Kana.toKatakana(hiragana)
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .clip(WashiShape)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
                            .clickable(role = Role.Button) { vm.sayKana(katakana) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(WordSpeech.marked(tightKana("$hiragana$katakana")), fontFamily = Gothic, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = 2.sp)
                        Text(KanaCourse.unit(hiragana)!!.romaji, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    Para(rowsLine, top = 12.dp)
}

@Composable
private fun LongVowel(vm: AppViewModel) {
    Title(KanaLesson.LONG_VOWEL.title)
    Para("In katakana, a dash holds the vowel before it for an extra beat: ラーメン is raamen. Hiragana writes the same thing with a vowel, as in おかあさん.")
    Words(KanaLessonPages.longVowelWords, vm, top = 8.dp)
}

@Composable
private fun Borrowed(step: KanaStep.Lesson, vm: AppViewModel) {
    Title(KanaLesson.BORROWED.title)
    Para("Japanese took in a few sounds from other languages, and katakana spells them with a small ァ ィ ェ or ォ: フ + small ァ is fa, フ + small ィ is fi. ヴ, ウ with dakuten, is v. Tap one to hear it.", bottom = 4.dp)
    // Only the day's set (#1689): the page is its intro too, so it lists what's learned today and no more.
    for (unit in step.intro.units) {
        val kana = unit.text
        val lines = listOfNotNull(KanaCourse.built(kana), step.intro.examples[kana]?.let { exampleLine(kana, it) })
        KanaRow(kana, unit.romaji, lines, onSay = { vm.sayKana(kana) })
    }
    if (step.intro.looks.isNotEmpty()) LookAlike(step.intro.looks, vm::sayKana)
    Para("More borrowed sounds come later.", top = 8.dp, small = true)
}

// ------------------------------------------------------------------ parts

@Composable
private fun Title(text: String) {
    Text(WordSpeech.marked(text), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Heading(text: String) {
    Text(WordSpeech.marked(text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp).wholeAtFold().semantics { heading() })
}

/** A paragraph; [small] for an aside, muted. */
@Composable
private fun Para(text: String, top: Dp = 0.dp, bottom: Dp = 0.dp, small: Boolean = false) {
    // Japanese words stay whole at any size (a narrow phone split コーヒー); at large text a kana keeps its sound on its line too.
    val whole = keepSmallKana(wholeWords(text))
    MarkedText(
        if (largeText()) whole.replace(KANA_SOUND, "$1\u00a0") else whole,
        if (small) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
        if (small) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        Modifier.padding(top = top, bottom = bottom).saidPlainly(text),
    )
}

/** A kana and the same kana with its mark, "か → が": tap it to hear both, one after the other. */
@Composable
private fun PairRow(plain: String, marked: String, label: String, line: String?, vm: AppViewModel) {
    val say = { vm.sayKanas(listOf(plain, marked)) }
    Row(
        Modifier.fillMaxWidth().wholeAtFold().clip(WashiShape).clickable(role = Role.Button, onClick = say).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val pairWidth = with(LocalDensity.current) { maxOf(112.dp, 34.sp.toDp() * 2 + 18.sp.toDp() + 12.dp) }
        Row(
            Modifier.width(pairWidth),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Text(WordSpeech.marked(tightKana(plain)), fontFamily = Gothic, fontSize = 34.sp, lineHeight = 50.sp)
            Text("→", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics { text = AnnotatedString("to") })
            Text(WordSpeech.marked(tightKana(marked)), fontFamily = Gothic, fontSize = 34.sp, lineHeight = 50.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.saidPlainly(label))
            if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.saidPlainly(line))
        }
        // By their sounds: a label can't be marked as Japanese, and an English voice skips kana (ka, ga).
        SayButton(label = "Say ${KanaCourse.unit(plain)?.romaji ?: plain}, ${KanaCourse.unit(marked)?.romaji ?: marked}", onClick = say)
    }
}

internal data class Word(val text: String, val romaji: String, val meaning: String)

/**
 * The kana the lesson pages show as their day's and the words they read, in one place so `KanaLessonPagesTest` holds
 * them to the course ([KanaCourse.sets]): a page shows only what its own day brings in (#1689), and its words read with
 * kana met by then. A change to the course's order (#1374's katakana rows, #1959's combinations) that leaves a page
 * naming another day's kana fails there, not on a learner's screen.
 */
internal object KanaLessonPages {
    /** ゛'s page: the k row only, the first voiced set. */
    val dakuten = "か" to "が"

    /** ゜'s page: the whole は row, its set. */
    val handakuten = listOf("は" to "ぱ", "ひ" to "ぴ", "ふ" to "ぷ", "へ" to "ぺ", "ほ" to "ぽ")

    /** Small ゃ ゅ ょ's page: き's, from the first set of combinations. */
    val smallYa = listOf("きゃ", "きゅ", "きょ")
    val smallYaWords = listOf(Word("きょう", "kyou", "today"), Word("きよう", "kiyou", "good with your hands"))

    val smallTsuWords = listOf(Word("おと", "oto", "sound"), Word("おっと", "otto", "husband"))

    /** The katakana page's pairs that look like their hiragana: hiragana met before katakana starts. */
    val katakanaPairs = listOf("か", "き", "へ", "り", "も", "や")

    /** It comes with the m row (#1374): its words use only the rows taught before it. */
    val longVowelWords = listOf(Word("ラーメン", "raamen", "ramen"), Word("カレー", "karee", "curry"), Word("ケーキ", "keeki", "cake"))
}

/** Words to hear side by side, in the phone's voice, as a word card says them. */
@Composable
private fun Words(words: List<Word>, vm: AppViewModel, top: Dp = 4.dp) {
    Column(
        Modifier
            .padding(top = top)
            .wholeAtFold()
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape)
            .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
    ) {
        // The words take the widest one's room, so their romaji line up: ラーメン pushed its own over (newcomer pass 3).
        val style = LocalTextStyle.current.merge(TextStyle(fontFamily = Gothic, fontSize = 22.sp, lineHeight = 30.sp))
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val widest = remember(words, style, density) {
            with(density) { words.maxOf { measurer.measure(WordSpeech.marked(tightKana(it.text)), style, softWrap = false).size.width }.toDp() }
        }
        words.forEachIndexed { i, word ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { vm.sayKana(word.text) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Still wraps if a narrow phone at large text can't give it that much, rather than clipping.
                Text(WordSpeech.marked(tightKana(word.text)), style = style, modifier = Modifier.width(widest))
                Column(Modifier.weight(1f)) {
                    Text(word.romaji, style = MaterialTheme.typography.titleSmall)
                    Text(word.meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SayButton(label = "Say ${word.romaji}") { vm.sayKana(word.text) }
            }
        }
    }
}

/**
 * The chart's sounds, a row for each consonant and a column for each
 * vowel, the vowels bold and the few that bend the pattern red.
 */
private val SOUNDS = listOf(
    "" to listOf("a", "i", "u", "e", "o"),
    "k" to listOf("ka", "ki", "ku", "ke", "ko"),
    "s" to listOf("sa", "!shi", "su", "se", "so"),
    "t" to listOf("ta", "!chi", "!tsu", "te", "to"),
    "n" to listOf("na", "ni", "nu", "ne", "no"),
    "h" to listOf("ha", "hi", "!fu", "he", "ho"),
    "m" to listOf("ma", "mi", "mu", "me", "mo"),
    "y" to listOf("ya", "", "yu", "", "yo"),
    "r" to listOf("ra", "ri", "ru", "re", "ro"),
    "w" to listOf("wa", "", "", "", "!o"),
    "" to listOf("n", "", "", "", ""),
)

/** A row of the sound chart as it's said: "k row: ka, ki, ku, ke, ko". The vowels and ん have no consonant. */
private fun soundRowSaid(consonant: String, cells: List<String>): String {
    val sounds = cells.filter { it.isNotEmpty() }.map { it.removePrefix("!") }
    val name = when {
        consonant.isNotEmpty() -> "$consonant row"
        sounds.size > 1 -> "Vowels"
        else -> "On its own"
    }
    return "$name: ${sounds.joinToString(", ")}"
}

@Composable
internal fun SoundChart() {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 4.dp)) {
        SOUNDS.forEachIndexed { i, (consonant, cells) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
            // A row is one stop: a stop a cell puts Practice some sixty swipes away (#1574).
            val said = soundRowSaid(consonant, cells)
            Row(Modifier.heightIn(min = 24.dp).clearAndSetSemantics { text = AnnotatedString(said) }, verticalAlignment = Alignment.CenterVertically) {
                Text(consonant, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.width(with(LocalDensity.current) { maxOf(28.dp, 13.sp.toDp() * 2) }))
                for (cell in cells) {
                    val odd = cell.startsWith("!")
                    Text(
                        tightKana(cell.removePrefix("!")),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 15.sp,
                        fontWeight = if (odd || i == 0) FontWeight.Bold else null,
                        color = if (odd) colors.primary else Color.Unspecified,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
