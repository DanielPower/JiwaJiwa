package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryTest {
    private fun story(
        id: String,
        order: Int,
        genres: List<String> = listOf("everyday"),
        early: Boolean = false,
        set: Boolean = false,
        started: Boolean = false,
        finished: Boolean = false,
        nothingNew: Boolean = false,
        words: Int = 3,
        lastRead: Long = 0,
    ) = LibraryStory(id, genres, early, set, started, finished, nothingNew, if (nothingNew) 0 else words, order, lastRead)

    private fun ids(stories: List<LibraryStory>) = stories.map { it.id }

    @Test
    fun `before the foundation's end the early tier leads, then stories set in it with something new, then the rest`() {
        val stories = listOf(
            story("side", 1, set = true, nothingNew = true),
            story("sora", 2, set = true),
            story("curry", 3, early = true),
            story("inn", 4, early = true),
            story("grandma", 5),
        )
        assertEquals(listOf("inn", "curry", "sora", "grandma", "side"), ids(Library.rank(stories, emptySet(), pastFoundation = false)))
    }

    @Test
    fun `past the foundation every story written for the library leads, early tier or not`() {
        val stories = listOf(story("sora", 1, set = true), story("curry", 2, early = true), story("grandma", 3), story("side", 4, set = true, nothingNew = true))
        assertEquals(listOf("grandma", "curry", "sora", "side"), ids(Library.rank(stories, emptySet(), pastFoundation = true)))
    }

    @Test
    fun `stories you're reading come first, the latest first, and finished ones last`() {
        val stories = listOf(
            story("done", 1, finished = true, lastRead = 5),
            story("old", 2, started = true, lastRead = 10),
            story("new", 3),
            story("recent", 4, started = true, lastRead = 20),
            story("done-later", 5, finished = true, lastRead = 30),
        )
        assertEquals(listOf("recent", "old", "new", "done-later", "done"), ids(Library.rank(stories, emptySet(), pastFoundation = true)))
    }

    @Test
    fun `a liked genre comes first on its shelf, but never lifts a short read over the stories written for the library`() {
        val stories = listOf(
            story("mystery", 1, genres = listOf("mystery")),
            story("food", 2, genres = listOf("everyday", "food")),
            story("food-side", 3, genres = listOf("food"), set = true, nothingNew = true),
        )
        assertEquals(listOf("food", "mystery", "food-side"), ids(Library.rank(stories, setOf("food"), pastFoundation = true)))
        // Liking only ranks: every story is still there.
        assertEquals(3, Library.rank(stories, setOf("travel"), pastFoundation = true).size)
    }

    @Test
    fun `something new comes before nothing new, then fewer new words, then the newest`() {
        val stories = listOf(story("easy", 1, nothingNew = true), story("many", 2, words = 6), story("few", 3, words = 2), story("few-newer", 4, words = 2))
        assertEquals(listOf("few-newer", "few", "many", "easy"), ids(Library.rank(stories, emptySet(), pastFoundation = true)))
    }

    @Test
    fun `Home names only unstarted stories written for the library, and before the foundation's end only the early tier`() {
        val stories = listOf(
            story("curry", 1, early = true), story("grandma", 2), story("sora", 3, set = true),
            story("reading", 4, early = true, started = true), story("done", 5, early = true, finished = true),
        )
        val before = Library.rank(stories, emptySet(), pastFoundation = false)
        assertEquals(listOf("curry"), ids(Library.offers(before, pastFoundation = false)))
        val past = Library.rank(stories, emptySet(), pastFoundation = true)
        assertEquals(listOf("grandma", "curry"), ids(Library.offers(past, pastFoundation = true)))
    }

    @Test
    fun `liked genres are saved as comma-separated ids and read back, blanks dropped`() {
        assertEquals(setOf("food", "travel"), Library.parseLiked(Library.formatLiked(listOf("food", "travel"))))
        assertEquals(emptySet(), Library.parseLiked(null))
        assertEquals(emptySet(), Library.parseLiked(""))
        assertEquals(setOf("food"), Library.parseLiked("food,,"))
    }
}
