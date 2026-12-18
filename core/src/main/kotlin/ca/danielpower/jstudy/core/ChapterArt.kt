package ca.danielpower.jstudy.core

/**
 * Where a chapter's thumbnail and a story's cover live in the app's assets (#2187, docs/art/thumbnail-placement.md's
 * "Storage"). No file names its image: the path comes from the id, so moving a chapter between stories keeps its
 * picture, as it keeps saved progress. A file that isn't there yet is never an error; its slot stays empty.
 */
object ChapterArt {
    /** A chapter's thumbnail, 480 × 320 WebP: its own, or the earlier chapter's it shares ([Chapter.imageShared]). */
    fun chapter(c: Chapter): String = chapter(c.story.id, c.imageShared)

    /** [chapter] by the chapter's [id], and the id it shares an image with, if any. */
    fun chapter(id: String, shared: String = ""): String = "$CHAPTER_DIR/${shared.ifEmpty { id }}.webp"

    /** A story's cover, 960 × 640 WebP. */
    fun cover(storyId: String): String = "$STORY_DIR/$storyId.webp"

    const val CHAPTER_DIR = "art/chapter"
    const val STORY_DIR = "art/story"
}
