package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.StoryText

/**
 * The bundled pages split into words as the story tools read them (core [StoryText]),
 * read a story's file at a time by [read] and kept for the chapters you open. Only the
 * pages asked for are parsed ([StoryText.Pages], #1913).
 */
class StoryTexts(private val read: (file: String) -> String) {
    private val files = HashMap<String, StoryText.Pages>()

    /** The paragraphs of words for [id]: a page, or a grammar page's runs. */
    operator fun get(id: String): List<List<ReadingWord>> {
        val file = StoryText.file(id)
        val pages = synchronized(files) { files.getOrPut(file) { StoryText.Pages(read(file)) } }
        return pages[id].orEmpty()
    }

    /**
     * A lookup of paragraphs that keeps nothing here, for one pass over the chapters
     * read, which would otherwise hold them all (about 10 MB for years of reading,
     * #406). A file is read when first asked for, and goes with the lookup.
     */
    fun once(): (String) -> List<List<ReadingWord>> {
        val opened = HashMap<String, StoryText.Pages>()
        return { id ->
            val file = StoryText.file(id)
            val pages = synchronized(files) { files[file] } ?: opened.getOrPut(file) { StoryText.Pages(read(file)) }
            pages[id].orEmpty()
        }
    }

    /** The story files kept. */
    internal val kept: Set<String> get() = synchronized(files) { files.keys.toSet() }
}
