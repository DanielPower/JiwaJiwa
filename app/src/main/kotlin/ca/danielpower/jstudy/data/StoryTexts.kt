package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.StoryText

/**
 * The bundled pages split into words as the story tools read them (core [StoryText]),
 * parsed a story's file at a time by [read] and kept for the chapters you open.
 */
class StoryTexts(private val read: (file: String) -> String) {
    private val files = HashMap<String, Map<String, List<List<ReadingWord>>>>()

    /** The paragraphs of words for [id]: a page, or a grammar page's runs. */
    operator fun get(id: String): List<List<ReadingWord>> {
        val file = StoryText.file(id)
        val pages = synchronized(files) { files.getOrPut(file) { StoryText.parse(read(file)) } }
        return pages[id].orEmpty()
    }

    /**
     * Each of [ids]' paragraphs without keeping them: a pass over every chapter read
     * would otherwise hold them all (about 10 MB for years of reading, #406).
     */
    fun once(ids: List<String>): List<List<List<ReadingWord>>> {
        val parsed = HashMap<String, Map<String, List<List<ReadingWord>>>>()
        return ids.map { id ->
            val file = StoryText.file(id)
            val pages = synchronized(files) { files[file] } ?: parsed.getOrPut(file) { StoryText.parse(read(file)) }
            pages[id].orEmpty()
        }
    }

    /** The story files kept. */
    internal val kept: Set<String> get() = synchronized(files) { files.keys.toSet() }
}
