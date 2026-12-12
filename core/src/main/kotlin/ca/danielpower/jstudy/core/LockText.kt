package ca.danielpower.jstudy.core

/**
 * What's open in a folded story, as its card says it, in one line: what's new in the chapter open next,
 * numbered when that isn't the first.
 */
fun branchStatus(entry: SeriesEntry): String {
    val next = entry.next
    if (entry.readCount == entry.chapters.size) return "Read again"
    if (next == null) return stillLocked(entry)
    val chapter = if (next.chapter.number > 1) "${next.tag} · " else ""
    return chapter + if (easyRead(entry, next) != null) "Easy read" else newLabel(next)
}

/** Why a story with nothing open waits, in the row's words: the gate's count, else what its first unread chapter needs. */
fun stillLocked(entry: SeriesEntry): String =
    gateHeld(entry.chapters) ?: entry.first?.takeIf { !it.ready }?.let { lockReason(it, entry.chapters) } ?: "More opens up as you learn"

/**
 * Why the path starts past what's already at your level, in a sentence, or
 * null when it starts at the very beginning: "Chapters 1–7 use only words
 * you know". [before] names the one story folded whole, when there's one.
 * With [invite], it adds that they're a quick read, since skipping them skips
 * meeting the cast.
 */
fun startReason(start: PathStart, before: String? = null, invite: Boolean = false, pathAtLevel: Boolean = false): String? {
    // Starting in the library (Home's card only): there's no story whose start you'd be skipping, so no invitation (#707).
    if (pathAtLevel) return "You already know every word on the path."
    val why = when {
        start.chapter == 1 -> "Chapter 1 uses only words you know."
        start.chapter > 1 -> "Chapters 1–${start.chapter} use only words you know."
        start.story == 1 && before != null -> "You already know every word in $before."
        start.story > 0 -> "You already know every word in the stories before it."
        else -> return null
    }
    val quick = if (start.chapter == 1 || (start.chapter == 0 && start.story == 1 && before != null)) "It's" else "They're"
    return if (invite) "$why $quick a quick read if you want the story from the start." else why.removeSuffix(".")
}

/**
 * "Ch. 4 · Easy read" for a story whose open chapters
 * have nothing new, starting at [next]; just "Easy read" with one
 * chapter. Null when something open in it is new.
 */
fun easyRead(entry: SeriesEntry, next: ChapterEntry?): String? {
    if (next?.nothingNew != true) return null
    if (entry.chapters.any { it.ready && !it.read && !it.atLevel && !it.nothingNew }) return null
    return if (entry.series.single) "Easy read" else "${next.tag} · Easy read"
}

/** The row of kana a warm-up teaches, before its lines: あ い う え お for the first. */
fun warmUpKana(entry: ChapterEntry): List<String> =
    if (entry.warmUp) KanaCourse.warmUpSet(entry.chapter.number)?.kana.orEmpty() else emptyList()

/** What's new in a chapter: "3 new words" and its grammar topic, or "Easy read" when nothing is. A warm-up's is its kana. */
fun newLabel(entry: ChapterEntry): String {
    if (entry.warmUp) return "New kana: " + warmUpKana(entry).joinToString(" ")
    val words = entry.gap.words.size
    if (words == 0 && entry.newTopic == null) return "Easy read"
    return listOfNotNull(
        words.takeIf { it > 0 }?.let { if (it == 1) "1 new word" else "$it new words" },
        entry.newTopic?.let(::topicLabel),
    ).joinToString(" · ")
}

/**
 * Which of [PathProgress]'s [stories] you're in: the one Home suggests ([next], by id), branch or not,
 * while it's counted and unfinished; else the one you're [reading] (left part way, else read last), so
 * Home offering a library chapter or reviews doesn't move you to another path story (#875); else the
 * first unfinished one, main line before [offMain] (#516); or -1 once all are read.
 */
fun nowIn(stories: List<SeriesEntry>, next: String?, offMain: Set<String>, reading: String? = null): Int {
    val unfinished = stories.indices.filter { stories[it].readCount < stories[it].chapters.size }
    return unfinished.firstOrNull { stories[it].series.id == next }
        ?: unfinished.firstOrNull { stories[it].series.id == reading }
        ?: Suggest.mainLineFirst(unfinished) { stories[it].series.id in offMain }.firstOrNull()
        ?: -1
}

/**
 * The stories [PathProgress] counts: the path (the foundation, and the core series once it's written),
 * without the library or chapters already at your level, so they don't count as unread. Library stories
 * are read by choice, so one skipped isn't falling behind (#711). The kana warm-ups count while you're on them, before any
 * chapter of the stories is read, and for good once you've read one, so the totals only go up (#1325); a learner who
 * skips them to the stories has them off the path (#224).
 */
fun progressStories(path: List<SeriesEntry>): List<SeriesEntry> {
    val onStories = path.any { e -> !e.series.prologue && e.chapters.any { it.read } }
    return path.filter { it.series.kind != StoryKind.LIBRARY && !it.atLevel && !(it.series.prologue && onStories && it.readCount == 0) }
        .map { it.copy(chapters = it.chapters.filter { c -> !c.atLevel }) }
}

/**
 * What would open a chapter, in a few words: the lessons it waits on ([StepGap.waits]: one of two is
 * enough, "Needs the ～たら or ～なきゃ lesson first"; past [NAMED_TOPICS], just how many), or the common words a gated one opens at, else how
 * few new words it opens at. Words the unread chapters before it in its [story] will teach ([taughtEarlier])
 * aren't counted against it. It only says the chapter opens after them when reading them would, as the
 * lock sheet does ([lockWords]).
 */
fun lockReason(entry: ChapterEntry, story: List<ChapterEntry> = emptyList()): String {
    // A story's chapters come in order: until the one before it is read, nothing else about it matters (#800).
    if (entry.waitsFor != 0) return "Read chapter ${entry.waitsFor} first"
    val gap = entry.gap
    val earlier = taughtEarlier(entry, story)
    if (gap.grammarLocked) {
        // Both have to be met, so a row that needs words too says so, as its sheet does (#1130).
        val words = wordsLeft(gap, earlier)?.let { " and ${moreWords(it)}" }
        return when (val w = gap.waits(entry.missingTopics.map { topicLabel(it.first) })) {
            Waits.Gate -> "Opens at ${StoryPath.GATE} common words · ${entry.common} so far"
            is Waits.One -> "Waits on the ${w.topic} lesson" + words.orEmpty()
            is Waits.Either -> "Needs the ${w.a} or ${w.b} lesson" + (words ?: " first")
            is Waits.Some -> "Needs ${w.needed} of ${w.of} lessons" + (words ?: " first")
            null -> "Needs grammar you haven't met yet" + words.orEmpty()
        }
    }
    if (earlier == null) return wordsToOpen(gap.words.size, gap.allowance)
    val left = gap.words.size - earlier.words
    return when {
        left > gap.allowance || earlier.opens -> wordsToOpen(left, gap.allowance, after = earlier.to)
        earlier.allOpen -> "Opens after the chapters before it"
        // Few enough words would be left, but those chapters can't all be opened by reading.
        else -> wordsToOpen(gap.words.size, gap.allowance)
    }
}

/**
 * "12 new words · learn 4 to open": a chapter with more new words than it opens at ([allowance]),
 * with how many to learn first, so the learner needn't work it out. Without one to learn, just the count.
 * [after] is the chapter the count assumes you've read up to, whose reading may be all it takes.
 */
internal fun wordsToOpen(words: Int, allowance: Int, after: Int? = null): String {
    val count = if (words == 1) "1 new word" else "$words new words"
    val learn = wordsToLearn(words, allowance)
    return when {
        after == null -> if (learn > 0) "$count · learn $learn to open" else count
        learn > 0 -> "$count after Ch. $after · learn $learn to open"
        else -> "Opens after Ch. $after"
    }
}

/**
 * How many more words [entry] waits for when new words alone lock it: the number its row ([lockReason]) and
 * lock sheet ([lockWords]) say, so Home's line agrees with them (#946). Null when it's open, waits on grammar
 * or an earlier chapter, or reading the chapters before it is all it takes.
 */
fun wordsWaitedFor(entry: ChapterEntry, story: List<ChapterEntry> = emptyList()): Int? {
    if (entry.ready || entry.waitsFor != 0 || entry.gap.grammarLocked) return null
    return wordsLeft(entry.gap, taughtEarlier(entry, story))
}

/**
 * How many more of [gap]'s new words to learn before it opens, whatever else it waits on, given what the
 * chapters before it teach ([earlier]): what [lockWords] counts. Null when none, or reading those is all it takes.
 */
internal fun wordsLeft(gap: StepGap, earlier: TaughtEarlier?): Int? {
    val words = when {
        earlier == null -> gap.words.size
        gap.words.size - earlier.words > gap.allowance || earlier.opens -> gap.words.size - earlier.words
        earlier.allOpen -> return null
        else -> gap.words.size
    }
    return wordsToLearn(words, gap.allowance).takeIf { it > 0 }
}

/**
 * Where Home goes while [entry], the next chapter of the story on your path, waits on new words alone
 * ([pathWaitsOnWords], asked with nothing offered), as it goes to a lesson's chapter for a grammar lock (#534): the open chapter of [path] that teaches the most of them, the first its lock sheet lists
 * ([wordSources]), among those Home would offer ([open]) as their story's next (#1428). Null when none teaches any.
 */
fun wordsTeacher(entry: ChapterEntry, path: List<SeriesEntry>, open: (ChapterEntry) -> Boolean = { it.ready }): ChapterEntry? {
    if (entry.ready || entry.gap.grammarLocked) return null
    return wordSources(entry, path, max = Int.MAX_VALUE).map { it.first }
        .firstOrNull { c -> open(c) && c.series.id != entry.series.id && path.firstOrNull { it.series.id == c.series.id }?.first === c }
}

/**
 * The path story you're on, waiting on [words] more of [chapter]'s new words before it opens ([pathWaitsOnWords]).
 * [read] is the story to read for some of them when the one offered alongside teaches none, its lock sheet's first
 * ([wordSources]); [untaught] when no story you can read now teaches any (#1428).
 */
data class WordsWait(val story: SeriesEntry, val chapter: ChapterEntry, val words: Int, val read: String? = null, val untaught: Boolean = false)

/**
 * [story] waiting on [words] more of [chapter]'s, with what to say of [path]'s other stories: nothing more when
 * [offered] (a story id, what Home or the end page offers instead) teaches some of them, else the one that does.
 */
fun wordsWait(story: SeriesEntry, chapter: ChapterEntry, words: Int, path: List<SeriesEntry>, offered: String?): WordsWait {
    // Another story's: its own earlier chapters, when they teach some, are what it waits for first ([wordsWaitedFor]).
    val sources = wordSources(chapter, path, max = Int.MAX_VALUE).filter { it.first.series.id != story.series.id }
    return when {
        sources.isEmpty() -> WordsWait(story, chapter, words, untaught = true)
        sources.any { it.first.series.id == offered } -> WordsWait(story, chapter, words)
        else -> WordsWait(story, chapter, words, read = sources.first().first.series.title)
    }
}

/**
 * The story on your path ([nowIn], as the Read tab's path bar names it with nothing offered) when its next
 * chapter waits on new words alone, so Home has to offer another story (#946). Null when Home's card offers
 * a chapter of it ([offered], a story id), or it's open or waits on something else.
 */
fun pathWaitsOnWords(path: List<SeriesEntry>, offMain: Set<String>, reading: String?, offered: String? = null): WordsWait? {
    val main = progressStories(path)
    val id = main.getOrNull(nowIn(main, null, offMain, reading))?.series?.id ?: return null
    if (id == offered) return null
    val story = path.firstOrNull { it.series.id == id } ?: return null
    val chapter = story.first?.takeIf { !it.warmUp } ?: return null
    return wordsWaitedFor(chapter, story.chapters)?.let { wordsWait(story, chapter, it, path, offered) }
}

/**
 * Home's line over the card it offers instead (#946): "The White Car waits for 1 more word: keep reading, or
 * learn it now" while that story teaches some of them. Not "read the story below": it may not teach enough. Its
 * lock sheet says which. When it teaches none, the line names the story that does, or says none open now does (#1428).
 */
fun waitsLine(wait: WordsWait): String = "${wait.story.series.title} waits for ${moreWords(wait.words)}${whatToDo(wait)}"

/** Why [chapter], a story's next, isn't open ([nextHeld]): a [line] to say, and how many more [words] it waits for, when words alone hold it. */
data class NextHeld(val line: String, val chapter: ChapterEntry, val words: Int? = null)

/**
 * Why [story]'s next chapter isn't open, for the end page of the chapter before it, whose Next then goes to another
 * story (#1425): the gate's count ([gateHeld]), else Home's line for a story waiting on words ([waitsLine], #946),
 * saying of the [offered] story what Home says ([wordsWait], #1428), else the chapter's row on its story's page
 * ([lockReason]). Null while it's open, or once the story's read.
 */
fun nextHeld(story: SeriesEntry, path: List<SeriesEntry>, offered: String?): NextHeld? {
    val chapter = story.first?.takeIf { !it.ready && !it.warmUp } ?: return null
    gateHeld(story.chapters)?.let { return NextHeld(it, chapter) }
    wordsWaitedFor(chapter, story.chapters)?.let { return NextHeld(waitsLine(wordsWait(story, chapter, it, path, offered)), chapter, it) }
    return NextHeld("${story.series.title}, ${chapter.tag}: ${lockReason(chapter, story.chapters).replaceFirstChar { it.lowercase() }}", chapter)
}

/** A locked story's row under Locked for now, when it's the one on your path ([pathWaitsOnWords]), saying what to do, as Home's line does. */
fun waitsRow(wait: WordsWait): String = "Waits for ${moreWords(wait.words)}${whatToDo(wait)}"

/**
 * Reading on meets new words, and the lock sheet has "Learn this word" (#942); but only reading a story that has
 * some (#1428), so with none open the line says so, and with another story offered it names the one that has.
 */
private fun whatToDo(wait: WordsWait): String {
    val them = if (wait.words == 1) "it" else "them"
    return when {
        wait.untaught -> " that no story you can read now teaches: learn $them now"
        wait.read != null -> ": read ${wait.read}, or learn $them now"
        else -> ": keep reading, or learn $them now"
    }
}

private fun moreWords(n: Int) = if (n == 1) "1 more word" else "$n more words"

private fun moreOfIts(n: Int) = if (n == 1) "1 more of its words" else "$n more of its words"

/** How many new words you'd have to learn for a chapter with [words] to open at [allowance]: the one number its row and sheet both say. */
internal fun wordsToLearn(words: Int, allowance: Int): Int = (words - allowance).coerceAtLeast(0)

private fun learnMore(n: Int) = if (n == 1) "Learn 1 more word" else "Learn $n more words"

/**
 * The lock sheet's count of a chapter's new [words], saying how many of them the chapters before it teach and
 * what's left to learn, with the same number its row ([lockReason]) gives ([wordsToLearn]).
 */
fun lockWords(words: Int, allowance: Int, earlier: TaughtEarlier?, grammarToo: Boolean = false): String {
    // One number to act on: how many to learn, not also how many it has (#1026). With grammar locking it too, the
    // grammar line has already said it, beside the lessons, so it isn't said twice or as if it were enough (#1130).
    fun plain() = if (grammarToo) "Any of its new words below will do." else "${learnMore(wordsToLearn(words, allowance))} and it opens. Any of the words below will do."
    if (earlier == null) return plain()
    val one = earlier.chapters.size == 1
    val teach = if (one) "Chapter ${earlier.to} teaches" else "Chapters ${chapterNumbers(earlier.chapters)} teach"
    val of = if (earlier.words == words) "all of this chapter's new words" else "${earlier.words} of this chapter's new words"
    val need = wordsToLearn(words - earlier.words, allowance)
    return when {
        need > 0 && grammarToo -> "$teach $of."
        need > 0 -> "$teach $of. After you've read ${if (one) "it" else "them"}, ${learnMore(need).replaceFirstChar { it.lowercase() }} and this chapter opens."
        earlier.opens -> "$teach $of. Read ${if (one) "it" else "them"} and this chapter opens."
        earlier.allOpen -> "$teach $of. Read the chapters before it and this chapter opens."
        // Those chapters can't all be opened by reading, so the row counts every word (as lockReason does).
        else -> plain()
    }
}

/** Rising chapter [numbers], runs joined by a dash: "1–3", "1 and 3", "1–2, 4 and 6". */
internal fun chapterNumbers(numbers: List<Int>): String {
    val runs = mutableListOf<IntRange>()
    for (n in numbers) {
        val last = runs.lastOrNull()
        if (last != null && n == last.last + 1) runs[runs.lastIndex] = last.first..n else runs.add(n..n)
    }
    val names = runs.map { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
    return if (names.size == 1) names.single() else names.dropLast(1).joinToString(", ") + " and " + names.last()
}

/**
 * What a lock sheet says of the grammar that locks [entry] ([LockInfo.grammar]): a gated topic first, with
 * how many common words you've started ([commonOf]: so far, of how many), then the rest, saying how many
 * of them it takes ([StepGap.waits]). Its rows ([lockRow]) say where to meet each.
 */
fun lockGrammar(
    entry: ChapterEntry,
    topics: List<LockTopic>,
    commonOf: Pair<Int, Int>?,
    own: GrammarTopic? = null,
    earlier: TaughtEarlier? = null,
): List<String> = buildList {
    // It needs its lessons and few enough new words both (StepGap.ready), so the words go in the same sentence (#1130).
    val words = wordsLeft(entry.gap, earlier)
    val learned = words?.let { " and learned ${moreOfIts(it)}" }.orEmpty()
    // Where nothing promises it opens (a gated topic), the words are still named, once.
    val alsoWords = words?.let { " You'll also need to learn ${moreOfIts(it)}." }.orEmpty()
    val gatedLines = topics.count { it.gated }
    for (t in topics.filter { it.gated }) {
        val (so, of) = commonOf ?: (entry.common to null)
        val most = if (of != null) "$of most common beginner words" else "most common beginner words"
        add(
            // Only those words move the count, so not every new word does (#633).
            "It uses ${topicLabel(t.topic)}, which opens once you've started ${StoryPath.GATE} of the $most. You're at $so. " +
                "Only new words from that list count, along with words from your level or an import.",
        )
    }
    val names = topics.filter { !it.gated }.map { topicLabel(it.topic) }
    if (names.isEmpty()) {
        if (gatedLines > 0 && alsoWords.isNotEmpty()) add(removeAt(lastIndex) + alsoWords)
        return@buildList
    }
    val gap = entry.gap.let { it.copy(topics = it.topics - it.gated.toSet(), gated = emptyList()) }
    val w = gap.waits(names)
    // With a gated topic missing too, meeting the others isn't enough on its own, so no line promises it (#598).
    val gatedToo = entry.gap.gated.isNotEmpty()
    fun atLeast(needed: Int) = "Meet at least ${count(needed)} of them in ${if (needed == 1) "another chapter" else "other chapters"} first.$alsoWords"
    // "It opens once you've met two of them in other chapters and learned 12 more of its words. The last one's lesson comes with it."
    fun opens(met: String, lesson: String) = "It opens once you've $met$learned. $lesson"
    // Too many to name: how many, and what to do. The rows that can be tapped now follow (#573).
    if (names.size > NAMED_TOPICS && w is Waits.Some) {
        val open = topics.count { !it.gated && it.open != null }
        val start = "It uses ${count(gap.topics.size)} grammar points you haven't met yet."
        add(
            (
                when {
                    gatedToo -> "$start ${atLeast(w.needed)}"
                    words != null -> "$start ${opens("met ${count(w.needed)} of them", "The last one's lesson comes with it.")}"
                    else -> "$start Once you've met ${count(w.needed)} of them, this chapter opens with the last one's lesson."
                }
            ) + when (open) {
                0 -> ""
                1 -> " One chapter you can read now brings in one of them:"
                else -> " Chapters you can read now bring in some of them:"
            },
        )
        return@buildList
    }
    val line = when (w) {
        is Waits.One -> "It uses ${w.topic}, which you haven't met yet." + when {
            words == null -> ""
            gatedToo -> alsoWords
            else -> " " + opens("met it in another chapter", "").trimEnd()
        }
        is Waits.Either -> "It uses two things you haven't met: ${w.a} and ${w.b}. " + when {
            gatedToo -> atLeast(1)
            words != null -> opens("met either one in another chapter", "The other's lesson comes with it.")
            else -> "Meet either one in another chapter first, and this chapter opens with the other's lesson."
        }
        is Waits.Some -> {
            // The topic it brings in itself, when it's one of them, goes last: its lesson comes with this chapter.
            val all = if (names.size == w.of) names else names + (own?.let(::topicLabel) ?: "one more")
            val needed = count(w.needed)
            val then = when {
                gatedToo -> atLeast(w.needed)
                names.size == w.of && words != null -> opens("met $needed of them in other chapters", "The last one's lesson comes with it.")
                names.size == w.of -> "Meet $needed of them in other chapters first, and this chapter opens with the last one's lesson."
                // A topic about words, like counting, is only taught by the chapter that names it.
                own?.points?.all { grammarPoint(it)?.inText == false } == true ->
                    if (words != null) opens("met the first $needed in other chapters", "This chapter teaches you the last.")
                    else "Meet the first $needed in other chapters, and this one teaches you the last."
                words != null -> opens("met any $needed of them in other chapters", "This chapter teaches you the last.")
                else -> "Meet any $needed of them in other chapters, and this one teaches you the last."
            }
            "It uses ${count(w.of)} things you haven't met: ${StoryPath.andList(all)}. $then"
        }
        else -> null
    }
    line?.let(::add)
}

/**
 * What a gated chapter's lock sheet says before the chapters that would raise its count ([LockInfo.commonSources]),
 * or that none you can read now would. It never names one that wouldn't (#633).
 */
fun commonSourcesLine(sources: Int): String =
    if (sources == 0) "No chapter you can read now has common words you haven't started."
    else "${if (sources == 1) "A chapter" else "Chapters"} you can read now with common words you haven't started:"

/**
 * Why a story's next chapter isn't open, when the gate on N4 grammar ([StoryPath.GATE]) is all that holds it:
 * "Ch. 2 opens at 400 common words · 143 so far". Null otherwise, as other locks say more on the story's page.
 */
fun gateHeld(chapters: List<ChapterEntry>): String? {
    val held = chapters.firstOrNull { !it.read && !it.atLevel } ?: return null
    val gap = held.gap
    if (held.ready || gap.gated.isEmpty()) return null
    // Only when the count is all it waits on, so "opens at 400" is true.
    if (!gap.copy(topics = gap.topics - gap.gated.toSet(), gated = emptyList()).ready) return null
    val opens = if (held.series.single) "Opens" else "${held.tag} opens"
    return "$opens at ${StoryPath.GATE} common words · ${held.common} so far"
}

/**
 * The most topics a lock names. A chapter can wait on many (a side story's waited on 19 before #705); past
 * this its lock sheet says how many instead of naming them all (#573).
 */
internal const val NAMED_TOPICS = 3

/**
 * A lock sheet's topic rows ([lockRow]), not gated, split into the ones it shows and the ones it folds.
 * Up to [NAMED_TOPICS] it shows them all, as #534 wrote it. Past that it shows only rows you can act on
 * now, a chapter open that brings the topic in, the first [NAMED_TOPICS] of them on the path, and folds the rest.
 */
fun lockTopicRows(topics: List<LockTopic>): Pair<List<LockTopic>, List<LockTopic>> {
    val rows = topics.filter { !it.gated }
    if (rows.size <= NAMED_TOPICS) return rows to emptyList()
    val shown = rows.filter { it.open != null }.sortedBy { it.openAt }.take(NAMED_TOPICS)
    return shown to rows.filter { it !in shown }
}

/** A number in a sentence: "two", "three", up to ten, then digits. */
private fun count(n: Int) = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten").getOrNull(n) ?: "$n"

/** A lock sheet's row for a topic: "～たら (if, when) · The Band: If we win", or "～なきゃ (have to, don't have to) · comes later in The Band". */
fun lockRow(t: LockTopic): String {
    val open = t.open
    return topicLabel(t.topic) + " · " + when {
        open != null -> chapterName(open)
        t.later != null -> "comes later in ${t.later}"
        else -> "comes later"
    }
}

/**
 * The chapters a lock sheet offers under "Pick them up faster": none unless it's listing the new words
 * they're about, so never for grammar alone, nor while the words are folded (#576).
 */
fun lockSources(lock: LockInfo, wordsOpen: Boolean): List<Pair<ChapterEntry, Int>> =
    if (wordsOpen && lock.entry.gap.words.size > lock.entry.gap.allowance) lock.sources else emptyList()

/** A grammar topic's English title inside a sentence: "past", but "I think, said" keeps its I. */
fun inSentence(title: String) =
    if (title.startsWith("I ") || title.startsWith("I,")) title else title.replaceFirstChar { it.lowercase() }

/** A grammar topic with its English, as a list names it: "～た (past)". */
fun topicLabel(topic: GrammarTopic) = "${topic.title} ${englishBeside(topic.titleEn)}"

/** A topic's English as it sits beside its pattern, lower case in brackets: "(is)", "(object)", as the Read rows have it (#1327). */
fun englishBeside(titleEn: String) = "(${inSentence(unbracketed(titleEn))})"

/**
 * A topic's English without brackets of its own, to go inside a label's (#1130): "～までに (by a time)", not
 * "(by (a time))". A placeholder ("a time") just loses them; a note ("formal") follows a comma, or a space after a "?".
 */
internal fun unbracketed(english: String): String =
    Regex("""\s*\(([^()]*)\)""").replace(english) { m ->
        val inner = m.groupValues[1]
        val before = english.substring(0, m.range.first).trimEnd()
        when {
            before.isEmpty() -> inner
            Regex("""^(a|an|the) """, RegexOption.IGNORE_CASE).containsMatchIn(inner) || before.last() in "?!…." -> " $inner"
            else -> ", $inner"
        }
    }

/**
 * A chapter as a line names it out of its story's list, Home's "Yuki's Song: Front row tomorrow", a lock sheet's
 * row: a one-chapter story's title, "Warm-up 4", or its story and title. By title, not number (#1923): a chapter
 * added earlier in the story (an easy read back-filled) moved "Yuki's Song 11", announced the day before, to 15.
 * One titled as its story keeps its number, "The Letter 1", as "The Letter: The letter" reads as a typo (#1533).
 */
fun chapterName(series: PathSeries, chapter: Chapter): String = when {
    series.prologue -> "Warm-up ${chapter.number}"
    series.single -> series.title
    titledAsStory(series, chapter) -> "${series.title} ${chapter.number}"
    // A title naming its narrator has a colon already ("Kenta: Every last flyer"), so a dot keeps the two apart.
    else -> series.title + (if (':' in chapter.story.title) " · " else ": ") + chapter.story.title
}

fun chapterName(entry: ChapterEntry) = chapterName(entry.series, entry.chapter)

/** A chapter's name beside its story, where the story's already said: its title, "Warm-up 4", or "Ch. 1" when titled as its story ([chapterName]). */
fun chapterOwnName(series: PathSeries, chapter: Chapter): String = when {
    series.prologue -> "Warm-up ${chapter.number}"
    titledAsStory(series, chapter) -> "Ch. ${chapter.number}"
    else -> chapter.story.title
}

/** A chapter headed alone, as Home's card and the end page's Next head it: "Front row", "Warm-up 4 · Aiueo", or "Ch. 1 · The letter". */
fun chapterHeading(entry: ChapterEntry): String = entry.tag.let { if (it == entry.chapter.story.title) it else "$it · ${entry.chapter.story.title}" }

private fun titledAsStory(series: PathSeries, chapter: Chapter) = chapter.story.title.equals(series.title, ignoreCase = true)
