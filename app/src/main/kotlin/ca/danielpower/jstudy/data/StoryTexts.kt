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
     * A lookup of paragraphs that keeps nothing here, for one pass over the chapters
     * read, which would otherwise hold them all (about 10 MB for years of reading,
     * #406). A file is parsed when first asked for, and goes with the lookup.
     */
    fun once(): (String) -> List<List<ReadingWord>> {
        val parsed = HashMap<String, Map<String, List<List<ReadingWord>>>>()
        return { id ->
            val file = StoryText.file(id)
            val pages = synchronized(files) { files[file] } ?: parsed.getOrPut(file) { StoryText.parse(read(file)) }
            pages[id].orEmpty()
        }
    }

    /** The story files kept. */
    internal val kept: Set<String> get() = synchronized(files) { files.keys.toSet() }
}
