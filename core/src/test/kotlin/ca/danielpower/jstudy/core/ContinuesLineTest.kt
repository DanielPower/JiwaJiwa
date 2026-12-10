package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** When a finish page says the story carries on in the next one (#1356). */
class ContinuesLineTest {
    private fun story(id: String, title: String, after: List<String> = emptyList(), continues: String? = null, kind: StoryKind = StoryKind.FOUNDATION, continuesLine: String? = null) =
        PathSeries(id, title, "", after, (1..2).map { Chapter(PathStory("$id/$it", "C $it", "", emptyList()), it, null, emptyList()) }, kind = kind, continues = continues, continuesLine = continuesLine)

    private val house = story("house", "The Share House")
    private val summer = story("summer", "Summer to Snow", listOf("house"), continues = "house")
    // Follows the house too, but with a new cast: no "continues", so no line.
    private val newStory = story("newcomer", "New Housemate", listOf("house"))
    private val library = story("umbrella", "The Umbrella", listOf("house"), kind = StoryKind.LIBRARY)
    private val catalog = StoryCatalog(listOf(house, summer, newStory, library), emptyList())

    private fun line(from: PathSeries, number: Int, to: PathSeries) = catalog.continuesLine(from, from.chapters[number - 1], to)

    @Test
    fun `the last chapter of a story says it carries on in the story that continues it`() {
        assertEquals("The story carries on in Summer to Snow.", line(house, 2, summer))
    }

    @Test
    fun `a story with a line of its own says that in place of carries on`() {
        val next = story("next", "Next Year", listOf("summer"), continues = "summer", continuesLine = "That's the year. Next Year starts in spring.")
        val catalog = StoryCatalog(listOf(house, summer, next), emptyList())
        assertEquals("That's the year. Next Year starts in spring.", catalog.continuesLine(summer, summer.chapters[1], next))
        assertNull(catalog.continuesLine(summer, summer.chapters[0], next))
    }

    @Test
    fun `a chapter in the middle of a story says nothing`() {
        assertNull(line(house, 1, summer))
    }

    @Test
    fun `a story that follows without continues says nothing, library included`() {
        assertNull(line(house, 2, newStory))
        assertNull(line(house, 2, library))
    }

    @Test
    fun `a story that continues another says nothing after some other story`() {
        assertNull(line(newStory, 2, summer))
        assertNull(line(summer, 2, house))
    }
}
