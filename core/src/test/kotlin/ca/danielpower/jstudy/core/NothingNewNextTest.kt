package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class NothingNewNextTest {
    /**
     * A story whose chapters are each read ("r"), open with nothing new ("o"), open with a new word ("n"), locked ("l"),
     * already at your level ("f"), or that and just added to it ("a"); "b" is open and added, "x" locked and added;
     * "y" locked and "z" open, added behind you and already pointed out ([ChapterEntry.addedBehind]).
     * Put in order as the app does ([inOrder]).
     */
    private fun story(chapters: String): SeriesEntry {
        val path = PathSeries("s", "S", "", emptyList(), chapters.indices.map { Chapter(PathStory("s/${it + 1}", "S ${it + 1}", "", emptyList()), it + 1, null, emptyList()) })
        return SeriesEntry(path, inOrder(path.chapters.mapIndexed { i, c ->
            val gap = when (chapters[i]) {
                'n' -> StepGap(listOf(StepWord(1, "語")), emptyList(), 3)
                'l', 'x', 'y' -> StepGap(listOf(StepWord(1, "語")), emptyList(), 0)
                else -> StepGap(emptyList(), emptyList(), 3)
            }
            ChapterEntry(path, c, StoryRow(i.toLong(), c.story.id, readAt = if (chapters[i] == 'r') 1L else null), gap, null, atLevel = chapters[i] in "fa", added = chapters[i] in "abx", addedBehind = chapters[i] in "yz")
        }))
    }

    @Test
    fun `a story with nothing new offers its next chapter`() {
        assertEquals(1, story("oo").nothingNewNext?.chapter?.number)
        assertEquals(3, story("rro").nothingNewNext?.chapter?.number)
    }

    @Test
    fun `nothing new never skips ahead in a story`() {
        // Chapter 2 has nothing new, but chapter 1 comes first: unstarted, locked, or with a new word.
        assertNull(story("lo").nothingNewNext)
        assertNull(story("no").nothingNewNext)
        assertNull(story("rlo").nothingNewNext)
        assertNull(story("rr").nothingNewNext)
    }

    @Test
    fun `a chapter added to a story you'd finished is its next, even at your level`() {
        // Sora's First Term carries on, and you know every word of it: pointed out once, "Sora's First Term continues · easy read" (#430).
        val sora = story("raff")
        assertEquals(2, sora.next?.chapter?.number)
        assertEquals(true, sora.next?.nothingNew)
        // Once pointed out, it folds back with the rest.
        assertNull(story("rfff").next)
    }

    @Test
    fun `a story's next chapter is its first unread, and a locked one makes it wait`() {
        assertEquals(2, story("rno").next?.chapter?.number)
        // #800: Kenta's Village 2 locked by its words after 1 was read; 3 was offered.
        assertNull(story("rln").next)
        assertNull(story("rlo").next)
        // Chapters already at your level are passed; the first after them waits the same way.
        assertEquals(3, story("ffn").next?.chapter?.number)
        assertNull(story("ffln").next)
    }

    @Test
    fun `a chapter after an unread one waits for it, and says which`() {
        val s = story("rnoo")
        assertEquals(listOf(0, 0, 2, 2), s.chapters.map { it.waitsFor })
        assertEquals(listOf(true, true, false, false), s.chapters.map { it.ready || it.read })
        assertEquals("Read chapter 2 first", lockReason(s.chapters[2]))
        // Restored out of order: 1 and 3 read, 2 locked. 4 waits for 2; 3 can be read again.
        val restored = story("rlro")
        assertEquals(2, restored.chapters[3].waitsFor)
        assertNull(restored.next)
        assertEquals(2, restored.first?.chapter?.number)
        // At your level, they don't count.
        assertEquals(listOf(0, 0, 0, 3), story("ffno").chapters.map { it.waitsFor })
    }

    @Test
    fun `a chapter added behind you never holds up the story`() {
        // Added behind chapter 3, which you'd read: open, it leads; locked, the story carries on past it.
        assertEquals(2, story("rbro").next?.chapter?.number)
        assertEquals(4, story("rxro").next?.chapter?.number)
        // Still so once pointed out, when it's no longer marked added: open or locked, chapter 4 doesn't wait.
        assertEquals(4, story("ryro").next?.chapter?.number)
        assertEquals(0, story("rzro").chapters[3].waitsFor)
        assertEquals(listOf(0, 0, 0, 0), story("rxro").chapters.map { it.waitsFor })
        // Added at the end, after you'd finished, it's simply the next: the one after it waits.
        assertEquals(2, story("rxb").chapters[2].waitsFor)
    }
}
