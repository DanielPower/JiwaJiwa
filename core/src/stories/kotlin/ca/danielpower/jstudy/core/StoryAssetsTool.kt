package ca.danielpower.jstudy.core

import java.io.File

/**
 * Writes the stories the app bundles (its assets' stories/) for the
 * repository at the first argument into the directory at the second: the
 * path (path.json, an index without the chapters' text, which is in text/ a
 * story a file: [StoryPath.split]), each chapter's words and grammar (needs.bin, [NeedsFile]), and every
 * chapter and grammar page as read (read/, with the Japanese in grammar
 * pages' notes, each page's speakers, and each chapter's first paragraph again in
 * _first.json for the chapter lists' previews), where each grammar topic is used (lines.json), and the
 * sense the stories teach for words whose first sense isn't it (senses.json),
 * the gloss they pin where that sense's brief would mislead, or a verb pair's card English (glosses.json),
 * the reading they give words whose entry heads them with another (readings.json),
 * the nouns each chapter uses as a verb with する (verbs.json, [SuruVerbs]),
 * the kana each chapter introduces, for its preview (kana.json), and the
 * most common N5 words, by id, whose count opens gated grammar (common.json),
 * and what each library story assumes (assumes.json; the app finds the same from needs.bin, reading
 * a story's chapters in order, so it doesn't parse it: #706).
 */
fun main(args: Array<String>) {
    val out = File(args[1])
    out.deleteRecursively()
    File(out, "read").mkdirs()
    File(out, "text").mkdirs()
    StoryTools.open(File(args[0])).use { tools ->
        val (index, texts) = StoryPath.split(tools.pathJson)
        File(out, "path.json").writeText(index)
        for ((file, text) in texts) File(out, "text/$file").writeText(text)
        File(out, "needs.bin").writeBytes(StoryPath.writeNeeds(tools.needs))
        val firsts = StoryText.firstLines(tools.catalog.chapters.map { it.second.story.id }, tools.text, tools.labels)
        for ((file, text) in StoryText.write(tools.text + tools.runs + tools.labels + firsts)) File(out, "read/$file").writeText(text)
        File(out, "lines.json").writeText(TopicLines.write(tools.lines))
        File(out, "senses.json").writeText(StorySenses.write(tools.senses))
        File(out, "glosses.json").writeText(StorySenses.writeGlosses(tools.glosses))
        File(out, "readings.json").writeText(StoryReadings.write(tools.readings))
        File(out, "verbs.json").writeText(SuruVerbs.write(tools.suruVerbs))
        File(out, "kana.json").writeText(StoryKana.write(tools.kana))
        File(out, "common.json").writeText(tools.common.joinToString(",", "[", "]\n"))
        File(out, "assumes.json").writeText(tools.assumesJson())
    }
}
