package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
        openedAt: Long? = null,
        ahead: Boolean = false,
    ) = LibraryStory(id, genres, early, set, started, finished, nothingNew, if (nothingNew) 0 else words, order, lastRead, openedAt, ahead)

    private val day = 24 * 60 * 60 * 1000L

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
    fun `a story whose from you've reached comes before one written for later on the path, after the genres you like`() {
        // A learner at The List, liking Everyday (#1072): Night School starts from the end of The Interview, 14 chapters
        // on, but its first chapter already fits. It used to take For you's fifth place from The First Bus on the newest-first tie.
        val now = 100 * day
        val stories = listOf(
            story("umbrella", 1, genres = listOf("mystery", "everyday"), words = 1, openedAt = now),
            story("inn", 2, genres = listOf("everyday", "travel"), words = 2, openedAt = now),
            story("haru", 3, words = 3, openedAt = now),
            story("curry", 4, genres = listOf("food"), words = 1, openedAt = now),
            story("boxes", 5, genres = listOf("mystery", "everyday"), words = 2, openedAt = now),
            story("guard", 6, genres = listOf("mystery", "everyday"), words = 4, openedAt = now),
            story("bus", 7, words = 4, openedAt = now),
            story("night", 8, words = 4, openedAt = now, ahead = true),
        )
        assertEquals(
            // Night School, still ahead, doesn't rank as just opened, so it comes after those that do (#1109).
            listOf("umbrella", "boxes", "inn", "haru", "bus", "guard", "curry", "night"),
            ids(Library.rank(stories, setOf("everyday"), pastFoundation = true, now = now)),
        )
        // A genre you like still comes first, and a story you're reading keeps its place.
        val liked = listOf(stories[2], stories[7].copy(genres = listOf("food")))
        assertEquals(listOf("night", "haru"), ids(Library.rank(liked, setOf("food"), pastFoundation = true)))
        assertEquals("night", Library.rank(stories.map { if (it.id == "night") it.copy(started = true) else it }, setOf("everyday"), pastFoundation = true, now = now).first().id)
        // Home's "or New story" goes by the same order.
        assertEquals(listOf("umbrella", "boxes", "inn", "haru", "bus"), ids(Library.offers(Library.rank(stories, setOf("everyday"), pastFoundation = true), pastFoundation = true)).take(5))
    }

    @Test
    fun `a story written for later gets no New, and doesn't rank by it, until you reach its from`() {
        // Day 7 of a learner not yet through The Interview (#1109): Night School had just opened, and New put it first.
        val now = 100 * day
        val stories = listOf(story("bus", 1, words = 4), story("night", 2, words = 4, openedAt = now, ahead = true))
        assertEquals(listOf("bus", "night"), ids(Library.rank(stories, emptySet(), pastFoundation = true, now = now)))
        assertFalse(Library.isNew(now, now, ahead = true))
        // Once it's reached, it's marked and leads like any story that just opened.
        val reached = listOf(stories[0], stories[1].copy(ahead = false))
        assertEquals(listOf("night", "bus"), ids(Library.rank(reached, emptySet(), pastFoundation = true, now = now)))
        assertTrue(Library.isNew(now, now, ahead = false))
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

    private fun option(id: String, order: Int, reading: Boolean = false, started: Boolean = false, library: Boolean = true, genres: List<String> = emptyList(), running: Int = 300, from: Int? = null) =
        NothingNewOption(id, reading, started, library, genres, running, order, from)

    @Test
    fun `nothing new leads the library with the story written for where you are, then earlier ones, then those ahead`() {
        // Past the foundation, the first beginner chapters had led for being the shortest (#1828).
        val options = listOf(
            option("beer", 0, running = 60, from = 14),
            option("credits", 1, running = 400, from = 180),
            option("food-late", 2, genres = listOf("food"), running = 900, from = 180),
            option("band", 3, running = 200, from = 120),
            option("ahead", 4, running = 50),
            option("reading", 5, reading = true, started = true, running = 900, from = 2),
            option("kentas-village", 6, library = false, running = 900),
        )
        assertEquals(
            listOf("reading", "kentas-village", "food-late", "credits", "band", "beer", "ahead"),
            Library.nothingNew(options, setOf("food")).map { it.id },
        )
        // From one point, the shortest still leads when no genre is liked.
        assertEquals(listOf("credits", "food-late"), Library.nothingNew(options, emptySet()).map { it.id }.filter { it == "credits" || it == "food-late" })
    }

    @Test
    fun `the single easy read is the first that fits what's left of the day, else the shortest`() {
        // In nothingNew's order: a long one from where you are, then shorter ones from earlier.
        val ranked = listOf("long" to 1500.0, "medium" to 400.0, "short" to 90.0)
        val seconds = { c: Pair<String, Double> -> c.second }
        val running = { c: Pair<String, Double> -> c.second.toInt() }
        assertEquals("long", Library.quickRead(ranked, 1800.0, seconds, running)?.first)
        assertEquals("medium", Library.quickRead(ranked, 600.0, seconds, running)?.first)
        // None fits: the shortest, as the old order gave.
        assertEquals("short", Library.quickRead(ranked, 60.0, seconds, running)?.first)
        assertEquals(null, Library.quickRead(emptyList<Pair<String, Double>>(), 600.0, seconds, running))
    }

    @Test
    fun `the time an easy read may take is what's left of the day, never under five minutes`() {
        val pace = Pace(newToday = 0, limit = 20, reviewsDue = 0, dayMinutes = 20)
        assertEquals(20 * 60.0, Library.quickReadBudget(pace))
        assertEquals(12 * 60.0, Library.quickReadBudget(pace.copy(minutesToday = 8.0)))
        // Nearly used, or used: still a short read.
        assertEquals(5 * 60.0, Library.quickReadBudget(pace.copy(minutesToday = 17.0)))
        assertEquals(5 * 60.0, Library.quickReadBudget(pace.copy(minutesToday = 31.0)))
        // The guide off: still a short read, never the order alone (a 25-minute chapter had led).
        assertEquals(5 * 60.0, Library.quickReadBudget(pace.copy(dayMinutes = 0)))
        assertEquals(5 * 60.0, Library.quickReadBudget(pace.copy(dayMinutes = 0, minutesToday = 40.0)))
        val ranked = listOf("long" to 1500.0, "short" to 200.0)
        assertEquals("short", Library.quickRead(ranked, Library.quickReadBudget(pace.copy(dayMinutes = 0)), { it.second }, { it.second.toInt() })?.first)
    }

    @Test
    fun `for a beginner the nearest from is an early one, so a story still ahead never jumps it`() {
        val options = listOf(option("the-wait", 0, running = 300, from = 20), option("rush-hour", 1, running = 200, from = 14), option("later", 2, running = 50))
        assertEquals(listOf("the-wait", "rush-hour", "later"), Library.nothingNew(options, emptySet()).map { it.id })
    }

    @Test
    fun `nothing new puts the story you're reading first, then others started, then liked genres, then the shortest`() {
        val options = listOf(
            option("short", 0, running = 100),
            option("food", 1, genres = listOf("food"), running = 900),
            option("started", 2, started = true, running = 900),
            option("reading", 3, reading = true, started = true, running = 900),
            option("long", 4, running = 500),
        )
        assertEquals(listOf("reading", "started", "food", "short", "long"), Library.nothingNew(options, setOf("food")).map { it.id })
        // With no genre liked, the shortest leads the rest.
        assertEquals(listOf("reading", "started", "short", "long", "food"), Library.nothingNew(options, emptySet()).map { it.id })
    }

    @Test
    fun `nothing new takes the main line's unstarted stories in path order, before the library, whatever their length`() {
        val options = listOf(
            option("share-house", 0, library = false, running = 900),
            option("short-library", 1, running = 50),
            option("kentas-village", 2, library = false, running = 100),
            option("reading", 3, reading = true, started = true, running = 900),
        )
        assertEquals(listOf("reading", "share-house", "kentas-village", "short-library"), Library.nothingNew(options, emptySet()).map { it.id })
    }

    @Test
    fun `nothing new keeps story order between chapters alike`() {
        val options = listOf(option("b", 1), option("a", 0))
        assertEquals(listOf("a", "b"), Library.nothingNew(options, emptySet()).map { it.id })
    }

    @Test
    fun `liked genres are saved as comma-separated ids and read back, blanks dropped`() {
        assertEquals(setOf("food", "travel"), Library.parseLiked(Library.formatLiked(listOf("food", "travel"))))
        assertEquals(emptySet(), Library.parseLiked(null))
        assertEquals(emptySet(), Library.parseLiked(""))
        assertEquals(setOf("food"), Library.parseLiked("food,,"))
    }

    @Test
    fun `a story that just opened ranks right after the ones you're reading, the latest opened first`() {
        val now = 100 * day
        val stories = listOf(
            story("reading", 1, early = true, started = true, lastRead = 5),
            story("inn", 2, early = true),
            story("sora", 3, set = true, openedAt = now - day),
            story("side", 4, set = true, nothingNew = true, openedAt = now - 2 * day),
        )
        assertEquals(listOf("reading", "sora", "side", "inn"), ids(Library.rank(stories, emptySet(), pastFoundation = false, now = now)))
    }

    @Test
    fun `stories that opened together rank by the genres you like, as the rest do`() {
        val now = 100 * day
        // Reaching the end of the core opens many library stories in one go (#1057).
        val stories = listOf(
            story("curry", 1, genres = listOf("food"), openedAt = now),
            story("fox", 2, genres = listOf("fantasy"), openedAt = now),
            story("islands", 3, genres = listOf("travel", "food"), openedAt = now),
            story("swimming", 4, genres = listOf("everyday"), openedAt = now),
            story("bus", 5, genres = listOf("everyday"), openedAt = now - day),
        )
        assertEquals(listOf("swimming", "islands", "fox", "curry", "bus"), ids(Library.rank(stories, setOf("everyday"), pastFoundation = true, now = now)))
        assertEquals(listOf("islands", "curry", "swimming", "fox", "bus"), ids(Library.rank(stories, setOf("food"), pastFoundation = true, now = now)))
    }

    @Test
    fun `after three days a story that opened ranks as any other, and without a clock nothing is lifted`() {
        val now = 100 * day
        val stories = listOf(story("inn", 1, early = true), story("sora", 2, set = true, openedAt = now - 3 * day))
        assertEquals(listOf("inn", "sora"), ids(Library.rank(stories, emptySet(), pastFoundation = false, now = now)))
        assertEquals(listOf("inn", "sora"), ids(Library.rank(stories.map { it.copy(openedAt = now) }, emptySet(), pastFoundation = false)))
    }

    @Test
    fun `just opened lasts three days from the opening, and an unknown or baseline opening never counts`() {
        val now = 100 * day
        assertEquals(true, Library.justOpened(now, now))
        assertEquals(true, Library.justOpened(now - 3 * day + 1, now))
        assertEquals(false, Library.justOpened(now - 3 * day, now))
        assertEquals(false, Library.justOpened(null, now))
        assertEquals(false, Library.justOpened(0, now))
        assertEquals(false, Library.justOpened(now + day, now))
    }

    @Test
    fun `a short read is a library story set in the foundation's scenes, of at most three chapters (#1128)`() {
        fun series(chapters: Int, kind: StoryKind = StoryKind.LIBRARY, set: Boolean = true) = PathSeries(
            "s", "S", "", emptyList(),
            (1..chapters).map { Chapter(PathStory("s/$it", "S $it", "", emptyList()), it, null, emptyList()) },
            kind = kind, setInFoundation = set,
        )
        assertTrue(Library.shortRead(series(1)))
        assertTrue(Library.shortRead(series(3)))
        assertFalse(Library.shortRead(series(4)))
        // A serial written for the library is never one, however short; nor is a path story.
        assertFalse(Library.shortRead(series(2, set = false)))
        assertFalse(Library.shortRead(series(1, kind = StoryKind.CORE, set = false)))
    }
}
