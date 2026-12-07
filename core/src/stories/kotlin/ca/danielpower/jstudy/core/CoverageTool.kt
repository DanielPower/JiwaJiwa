package ca.danielpower.jstudy.core

import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream

/**
 * Writes the stories' vocabulary coverage for the repository at the first argument as one CSV row (with its
 * header) to the file at the second, and prints it as a table: the coverage chart's history.csv gets a row a
 * run on main (#1046, .github/workflows/coverage.yml). Counted as the app counts (the method of #441): a word
 * is met when a chapter's needs list its entry, a grammar point when a chapter uses it or brings in or teaches its topic.
 * The kana prologue is left out, as its words aren't learned there.
 */
fun main(args: Array<String>) {
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    StoryTools.open(File(args[0])).use { tools ->
        val coverage = Coverage.of(tools)
        val out = File(args[1])
        out.parentFile.mkdirs()
        out.writeText(coverage.csv())
        print(coverage.table())
        println("Wrote ${out.relativeTo(File(args[0]))}")
    }
}

/**
 * Words and grammar met, by JLPT level, for each [Coverage.SPLITS] of the stories, with the totals they're out of.
 * [met] is keyed by split, then by measure (`n5`, `common_n5`, `non_jlpt`, `common_non_jlpt`, `grammar_n5`, ...).
 */
class Coverage(val totals: Map<String, Int>, val met: Map<String, Map<String, Int>>) {
    /** The header and the one row, the totals first, then each split's counts. */
    fun csv(): String {
        val cols = totals.keys.map { "total_$it" } + SPLITS.flatMap { (s, _) -> MEASURES.map { "${s}_$it" } }
        val vals = totals.values + SPLITS.flatMap { (s, _) -> MEASURES.map { met.getValue(s).getValue(it) } }
        return cols.joinToString(",") + "\n" + vals.joinToString(",") + "\n"
    }

    fun table(): String = buildString {
        appendLine("| | " + SPLITS.joinToString(" | ") { it.second } + " | Out of |")
        appendLine("| --- |" + " --- |".repeat(SPLITS.size + 1))
        for (m in MEASURES) appendLine("| $m | " + SPLITS.joinToString(" | ") { met.getValue(it.first).getValue(m).toString() } + " | ${totals[m] ?: ""} |")
    }

    companion object {
        /** Where words are met: each kind of story alone, the main line (foundation then core), and every story. */
        val SPLITS = listOf(
            "foundation" to "Foundation",
            "core" to "Core",
            "library" to "Library",
            "main" to "Foundation + core",
            "all" to "All",
        )

        private val LEVELS = 5 downTo 1

        /** Every count a split has, in the CSV's order. */
        val MEASURES: List<String> =
            LEVELS.map { "n$it" } + "non_jlpt" + LEVELS.map { "common_n$it" } + "common_non_jlpt" + LEVELS.map { "grammar_n$it" }

        /** How far down the frequency list a word is common: Jiten's top 3,000, the cut behind the N5 gate's 522. */
        const val COMMON = 3000

        fun of(tools: StoryTools): Coverage {
            val words = tools.lexicon.coverageWords()
            val points = grammarPoints()
            val totals = linkedMapOf<String, Int>()
            for (l in LEVELS) totals["n$l"] = words.count { it.jlpt == l }
            for (l in LEVELS) totals["common_n$l"] = words.count { it.jlpt == l && it.common }
            totals["common_non_jlpt"] = words.count { it.jlpt == 0 && it.common }
            for (l in LEVELS) totals["grammar_n$l"] = points.count { it.level == l }
            val byId = words.associateBy { it.id }
            val level = points.associate { it.id to it.level }
            fun chapters(vararg kinds: StoryKind) =
                tools.pathChapters.filter { it.first.kind in kinds }.map { tools.needs.getValue(it.second.story.id) }
            val split = mapOf(
                "foundation" to chapters(StoryKind.FOUNDATION),
                "core" to chapters(StoryKind.CORE),
                "library" to chapters(StoryKind.LIBRARY),
                "main" to chapters(StoryKind.FOUNDATION, StoryKind.CORE),
                "all" to tools.pathChapters.map { tools.needs.getValue(it.second.story.id) },
            )
            val met = split.mapValues { (_, needs) ->
                val used = needs.flatMap { n -> n.words.mapNotNull { it.wordId } }.toSet().mapNotNull(byId::get)
                // A lesson teaches its whole topic, so a point counts once a chapter brings in its topic too.
                val grammar = needs.flatMap { n -> n.grammar + n.teaches + n.brings.flatMap { tools.catalog.topic(it)?.points.orEmpty() } }.toSet()
                val counts = linkedMapOf<String, Int>()
                for (l in LEVELS) counts["n$l"] = used.count { it.jlpt == l }
                counts["non_jlpt"] = used.count { it.jlpt == 0 }
                for (l in LEVELS) counts["common_n$l"] = used.count { it.jlpt == l && it.common }
                counts["common_non_jlpt"] = used.count { it.jlpt == 0 && it.common }
                for (l in LEVELS) counts["grammar_n$l"] = grammar.count { level[it] == l }
                counts
            }
            return Coverage(totals, met)
        }
    }
}
