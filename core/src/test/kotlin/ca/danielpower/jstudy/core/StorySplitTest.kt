package ca.danielpower.jstudy.core

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The app's index of the stories and their text files (#710) hold what path.json does. */
class StorySplitTest {
    private val full = StorySource.pathJson(File(".."))
    private val whole = StoryPath.parse(full)
    private val split = StoryPath.split(full)
    private val index = StoryPath.parse(split.first)

    @Test
    fun `the index has every story and topic, and no chapter's text but its first paragraph`() {
        assertEquals(whole.series.map { it.id }, index.series.map { it.id })
        assertEquals(whole.grammar, index.grammar)
        assertEquals(whole.voices, index.voices)
        assertEquals(whole.names, index.names)
        for ((a, b) in whole.chapters.zip(index.chapters)) {
            assertEquals(a.second.copy(story = b.second.story, plot = "", image = "", imageShared = ""), b.second)
            assertEquals(a.second.story.first, b.second.story.first)
            assertTrue(a.second.story.first.isNotEmpty(), a.second.story.id)
            assertEquals("", b.second.story.body)
        }
        val chapters = Json.parseToJsonElement(split.first).jsonObject.getValue("series").jsonArray
            .flatMap { it.jsonObject.getValue("chapters").jsonArray }.map { it.jsonObject }
        assertTrue(chapters.none { "body" in it || "translations" in it || "notes" in it })
    }

    @Test
    fun `each chapter's story file gives it back whole`() {
        val texts = split.second.values.map { StoryPath.parseText(it, index) }.fold(emptyMap<String, PathStory>()) { a, b -> a + b }
        for ((_, chapter) in whole.chapters) {
            assertEquals(chapter.story, texts[chapter.story.id])
            assertTrue(chapter.story.id in StoryPath.parseText(split.second.getValue(StoryText.file(chapter.story.id)), index))
        }
        assertEquals(whole.chapters.size, texts.size)
    }

    @Test
    fun `the index is a small part of the whole`() {
        assertTrue(split.first.length * 3 < full.length, "index ${split.first.length} of ${full.length}")
    }
}
