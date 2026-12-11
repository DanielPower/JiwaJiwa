package ca.danielpower.jstudy.core

import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream

/**
 * Plans splitting a long chapter at a scene break (#1747): for each place it could break, what each part would be
 * (minutes at a beginner's pace, as the long-chapter warning counts them, with the lesson a part brings in, running words, new words against the
 * allowance, the lesson it brings in) and which of the story check's rules a part would fail, read on its story's
 * walk as the check reads it. It reads the chapter as it's written now, so a word swap or a pin moved between parts
 * isn't seen until it's made: check the split itself with `:core:stories`.
 */
class SplitPlan(private val tools: StoryTools, val id: String) {
    private val catalog = tools.catalog
    private val series = catalog.series.firstOrNull { s -> s.chapters.any { it.story.id == id } } ?: error("no chapter $id")
    private val walk = tools.walk(series)
    private val at = walk.indexOfFirst { it.chapter.story.id == id }
    private val chapter = walk[at].chapter
    private val paragraphs = tools.text.getValue(id)
    private val speakers = Speech.speakers(chapter.story.body)

    /** One part of a split: paragraphs [from] until [to], and what reading it on the walk would ask. */
    data class Part(
        val from: Int,
        val to: Int,
        val minutes: Double,
        val running: Int,
        val newWords: List<String>,
        val allowance: Int,
        val topics: List<String>,
        /** The story check's rules it would fail, each with why. */
        val fails: List<String>,
    ) {
        val fits get() = fails.isEmpty() && minutes <= ChapterTime.LONG_MINUTES
    }

    /** The chapter split before each of [breaks] (paragraph indices, each part's first), read in order on the walk. */
    fun parts(breaks: List<Int>): List<Part> {
        val bounds = listOf(0) + breaks.sorted().distinct().filter { it in 1 until paragraphs.size } + paragraphs.size
        val words = HashSet(walk.getOrNull(at - 1)?.words.orEmpty())
        val grammar = HashSet(walk.getOrNull(at - 1)?.grammar.orEmpty())
        val running = walk.subList(0, at).map { it.needs.running }.toMutableList()
        var previousTopics = walk.getOrNull(at - 1)?.topics.orEmpty()
        return bounds.zipWithNext().mapIndexed { k, (from, to) ->
            val text = paragraphs.subList(from, to)
            val needs = StoryPath.needs(chapter.story, text)
            val gap = StoryPath.gap(needs, { it in words }, grammar, catalog)
            // A word topic (counting, これ / それ) comes before the chapter, so with its first part.
            val topics = (gap.topics + listOfNotNull(chapter.topic?.takeIf { k == 0 && catalog.topic(it)?.points?.let(grammar::containsAll) != true })).distinct()
            val fails = buildList {
                if (gap.words.size > gap.allowance) add("walk-allowance: ${gap.words.size} new words, ${gap.allowance} allowed")
                if (topics.size > 1) add("walk-topics: brings in ${topics.joinToString()}")
                if (topics.isNotEmpty() && previousTopics.isNotEmpty()) add("walk-topics-adjacent: brings in ${topics.joinToString()} right after ${previousTopics.joinToString()}")
                val recent = running.takeLast(5).sorted()
                if (recent.isNotEmpty() && needs.running * 2 < recent[recent.size / 2]) add("walk-short: ${needs.running} words, under half the ${recent[recent.size / 2]} before it")
                for (t in topics.mapNotNull(catalog::topic)) {
                    // Its lesson's notes before More are held to the chapter that first brings it in.
                    if (tools.introductions[t.id]?.firstOrNull() != id) continue
                    val notes = t.page.notes.filter { !it.more }.sumOf { StoryCheck.countWords(it.text) }
                    val budget = StoryCheck.lessonBudget(needs.running)
                    if (notes > budget) add("lesson budget: ${t.id}'s notes are $notes words, $budget for a part this long")
                }
            }
            for (w in needs.words) w.wordId?.let(words::add)
            grammar += needs.grammar + needs.teaches + topics.flatMap { catalog.topic(it)?.points.orEmpty() }
            running += needs.running
            previousTopics = topics
            Part(from, to, tools.minutes(id, topics, from, to), needs.running, gap.words.map { it.lemma }, gap.allowance, topics, fails)
        }
    }

    /** Paragraph [p]'s last sentence, or its first when [first], cut to [most] characters, to say where a break falls. */
    fun ending(p: Int, most: Int = 24, first: Boolean = false): String {
        val words = paragraphs[p]
        val ranges = sentenceRanges(words)
        val text = (if (first) ranges.firstOrNull() else ranges.lastOrNull())?.joinToString("") { words[it].surface } ?: return ""
        val cut = when {
            text.length <= most -> text
            first -> text.take(most) + "…"
            else -> "…" + text.takeLast(most)
        }
        return speakers.getOrNull(p)?.let { "$it|" }.orEmpty() + cut
    }

    /** The plan as text: the chapter whole, then [breaks] if given, else every place it could break in two. */
    fun report(breaks: List<Int>?): String = buildString {
        val whole = parts(emptyList()).single()
        appendLine("$id, \"${chapter.story.title}\": ${describe(whole)}; ${paragraphs.size} paragraphs")
        appendLine("Minutes at a beginner's pace (1.2 s a character, 10 s a page at text size 1.0, the lesson before it at 170 English words a minute); over %.0f is a warning.".format(ChapterTime.LONG_MINUTES))
        appendLine("A break at n starts a part with paragraph n (counting from 0). ✓ marks a split whose parts all pass and are each %.0f minutes or under.".format(ChapterTime.LONG_MINUTES))
        appendLine()
        if (breaks != null) {
            for (part in parts(breaks)) {
                appendLine("${if (part.fits) "✓" else " "} paragraphs ${part.from} to ${part.to - 1}: ${describe(part)}")
                appendLine("    from 「${ending(part.from, first = true)}」 to 「${ending(part.to - 1)}」")
                for (f in part.fails) appendLine("    fails $f")
            }
            return@buildString
        }
        appendLine("Each break: where, then each part's minutes, running words and new words of those allowed, and what fails (-Pat=n for a part's details).")
        for (b in 1 until paragraphs.size) {
            val split = parts(listOf(b))
            val fails = split.withIndex().flatMap { (k, p) -> p.fails.map { "part ${k + 1} ${it.substringBefore(':')}" } }
            val sides = split.joinToString(" | ") { p ->
                "%4.1f min %3dw %d/%d".format(p.minutes, p.running, p.newWords.size, p.allowance) + p.topics.joinToString("") { " +$it" }
            }
            appendLine("${if (split.all { it.fits }) "✓" else " "} %3d %s · after 「${ending(b - 1)}」".format(b, sides) + if (fails.isEmpty()) "" else " · fails ${fails.joinToString()}")
        }
    }

    private fun describe(p: Part) = "%.1f min · %d running words · %d of %d new words allowed%s".format(
        p.minutes, p.running, p.newWords.size, p.allowance,
        if (p.topics.isEmpty()) "" else " · brings in ${p.topics.joinToString()}",
    )
}

/** Prints [SplitPlan]'s report: the repository, the chapter's id (or its file), and optionally the breaks, as `5,12`. */
fun main(args: Array<String>) {
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    val chapter = args.getOrNull(1)?.takeIf { it.isNotBlank() } ?: error("name a chapter: -Pchapter=yukis-song/the-box")
    val breaks = args.getOrNull(2)?.takeIf { it.isNotBlank() }?.split(',')?.map { it.trim().toInt() }
    StoryTools.open(File(args[0])).use { tools -> print(SplitPlan(tools, StoryCheck.pageId(chapter)).report(breaks)) }
}
