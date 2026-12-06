package ca.danielpower.jstudy.data

import android.util.Log
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StoryCatalog
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.StoryText

/**
 * The bundled chapters' text: the index the app starts from has none of it (#710), so a story's
 * file (stories/text/arrival.json, [StoryPath.split]) is read by [read] when one of its chapters is
 * wanted, and kept. A file that isn't there or can't be read leaves the chapter as [catalog] has it:
 * its words still come from read/, without speakers, English or notes.
 */
class ChapterTexts(private val catalog: () -> StoryCatalog, private val read: (file: String) -> String?) {
    private val files = HashMap<String, Map<String, PathStory>>()

    /** Chapter [id] with its text, or null when it isn't a chapter. */
    operator fun get(id: String): PathStory? {
        val chapter = catalog().chapter(id)?.second?.story ?: return null
        val file = StoryText.file(id)
        val texts = synchronized(files) { files[file] } ?: load(file).also { synchronized(files) { files[file] = it } }
        return texts[id] ?: chapter
    }

    private fun load(file: String): Map<String, PathStory> =
        runCatching { read(file)?.let { StoryPath.parseText(it, catalog()) } }
            .onFailure { Log.w("ChapterTexts", "Couldn't read stories/text/$file", it) }
            .getOrNull().orEmpty()
}
