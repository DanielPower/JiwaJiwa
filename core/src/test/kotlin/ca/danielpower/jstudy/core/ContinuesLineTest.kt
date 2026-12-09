package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** When a finish page says the story carries on in the next one (#1356). */
class ContinuesLineTest {
    private fun story(id: String, title: String, after: List<String> = emptyList(), kind: StoryKind = StoryKind.FOUNDATION, prologue: Boolean = false) =
        PathSeries(id, title, "", after, (1..2).map { Chapter(PathStory("$id/$it", "C $it", "", emptyList()), it, null, emptyList()) }, kind = kind, prologue = prologue)

    private val house = story("house", "The Share House")
    private val summer = story("summer", "Summer to Snow", listOf("house"))
    private val library = story("umbrella", "The Umbrella", listOf("house"), StoryKind.LIBRARY)
    private val branch = story("side", "Side", listOf("house/1"))
    private val catalog = StoryCatalog(listOf(house, summer, library, branch), emptyList())

    private fun line(from: PathSeries, number: Int, to: PathSeries) = catalog.continuesLine(from, from.chapters[number - 1], to)

    @Test
    fun `the last chapter of a story says it carries on in the main-line story that follows`() {
        assertEquals("The story carries on in Summer to Snow.", line(house, 2, summer))
    }

    @Test
    fun `a chapter in the middle of a story says nothing`() {
        assertNull(line(house, 1, summer))
    }

    @Test
    fun `a library story or a branch is not a continuation`() {
        assertNull(line(house, 2, library))
        assertNull(line(house, 2, branch))
    }

    @Test
    fun `a story that does not follow this one, or the same story, says nothing`() {
        assertNull(line(summer, 2, house))
        assertNull(line(house, 2, house))
    }

    @Test
    fun `a kana warm-up is not a continuation`() {
        val warmUp = story("warm", "Warm-ups", prologue = true)
        val next = story("arrival", "Arrival", listOf("warm"))
        assertNull(StoryCatalog(listOf(warmUp, next), emptyList()).continuesLine(warmUp, warmUp.chapters[1], next))
    }
}
