package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.GrammarFirst
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The story path the repository builds from the stories and your progress, and what locks a chapter (#661). */
@RunWith(RobolectricTestRunner::class)
class StoryPathLocksTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun grammarFirst() = GrammarFirst.parse(store.getValue("grammar_first"))

    @Test
    fun `the path lists every story and chapter in order, each saved once`() {
        val path = repo.storyPath()
        assertEquals(listOf("alpha", "beta"), path.map { it.series.id })
        assertEquals(listOf("alpha/one", "alpha/two"), path[0].chapters.map { it.chapter.story.id })
        assertEquals(listOf("beta/one", "beta/two", "beta/three"), path[1].chapters.map { it.chapter.story.id })
        // The chapters and grammar pages, saved on first use; asking again saves nothing more.
        assertEquals(8, store.pathRows().size)
        repo.storyPath()
        assertEquals(8, store.pathRows().size)
        assertTrue(path.flatMap { it.chapters }.none { it.atLevel || it.read })
    }

    @Test
    fun `a chapter with too many new words is locked until another teaches them`() {
        val two = fixture.entry("alpha/two")
        assertFalse(two.ready)
        assertFalse(two.gap.grammarLocked)
        val lock = repo.lockInfo("alpha/two")!!
        assertEquals(5, lock.words.size)
        // Each chip can open its word's page, and has a meaning to say beside the word (#886).
        assertTrue(lock.words.all { it.id > 0 && it.title.isNotEmpty() && it.meaning.isNotEmpty() })
        assertTrue(lock.grammar.isEmpty())
        // Alpha 1 is open and has two of them.
        assertEquals(listOf("alpha/one" to 2), lock.sources.map { (c, n) -> c.chapter.story.id to n })
    }

    @Test
    fun `learning the words a lock sheet lists starts them and opens the chapter`() {
        val lock = repo.lockInfo("alpha/two")!!
        assertEquals(5, lock.words.size)
        repo.startWord(lock.words.first().id, now)
        val after = repo.lockInfo("alpha/two")!!
        assertEquals(4, after.words.size)
        assertTrue(lock.words.first().id !in after.words.map { it.id })
        assertTrue(repo.wordDetail(lock.words.first().id)!!.cards.any { it.state != CardState.NEW })
        // Starting it again changes nothing, and a word that isn't in the dictionary is ignored.
        repo.startWord(lock.words.first().id, now)
        repo.startWord(-1L, now)
        assertEquals(4, repo.lockInfo("alpha/two")!!.words.size)
        for (w in after.words) repo.startWord(w.id, now)
        assertTrue(fixture.entry("alpha/two").gap.ready)
    }

    @Test
    fun `a chapter you left part way stays open`() {
        val two = fixture.saved("alpha/two")
        repo.saveReaderPlace(ReaderPlace(two.id, 2, 4, null))

        val entry = fixture.entry("alpha/two")
        assertTrue(entry.keptOpen)
        assertFalse(entry.gap.ready)
        // Kept open, but a story's chapters come in order: it waits for Alpha 1 all the same (#800).
        assertEquals(1, entry.waitsFor)
        assertFalse(entry.ready)
    }

    @Test
    fun `a chapter that brings in a topic is open, with its lesson first`() {
        val one = fixture.entry("beta/one")
        assertTrue(one.ready)
        assertEquals("made", one.gap.lesson)
        assertEquals("made", one.newTopic?.id)
    }

    @Test
    fun `a chapter missing a topic another brings in is locked, and the lock names that chapter`() {
        val three = fixture.entry("beta/three")
        assertFalse(three.ready)
        assertTrue(three.gap.grammarLocked)

        val lock = repo.lockInfo("beta/three")!!
        assertEquals(listOf("made"), lock.grammar.map { it.topic.id })
        val made = lock.grammar.single()
        assertFalse(made.gated)
        assertEquals("beta/one", made.open?.chapter?.story?.id)
        // Its own topic comes with it as its lesson; it doesn't lock it.
        assertEquals("dake", lock.own?.id)
    }

    @Test
    fun `a chapter with a gated topic waits on the common words`() {
        val two = fixture.entry("beta/two")
        assertFalse(two.ready)
        assertEquals(listOf("shika"), two.gap.gated)

        val lock = repo.lockInfo("beta/two")!!
        // It uses まで too, but まで alone wouldn't lock it (it could be its lesson), so only the gate is named.
        assertEquals(listOf("shika"), lock.grammar.map { it.topic.id })
        assertTrue(lock.grammar.single().gated)
        assertNull(lock.grammar.single().open)
        assertEquals(0 to RepositoryFixture.COMMON.size, lock.commonOf)

        // Starting common words moves the count, though far from the gate.
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals(3 to RepositoryFixture.COMMON.size, repo.lockInfo("beta/two")!!.commonOf)
        assertFalse(fixture.entry("beta/two").ready)
    }

    @Test
    fun `once enough common words are started the gate opens and the chapter waits only on its other topic`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val reviewer = Reviewer(Fsrs(), repo.clock())
        store.transaction { db ->
            for (id in RepositoryFixture.COMMON.drop(3)) {
                val card = store.card(store.insertNewCard(db, id, Direction.RECOGNITION, 0))!!
                val known = reviewer.markKnownFor(card, WordProgress(id), 15, 1, now)
                store.updateCard(db, known.card)
                store.saveProgress(db, known.progress)
            }
        }

        val two = fixture.entry("beta/two")
        assertTrue(two.gap.gated.isEmpty())
        assertFalse(two.ready)
        // Now まで locks it, and Beta 1 brings that in.
        val lock = repo.lockInfo("beta/two")!!
        assertNull(lock.commonOf)
        assertEquals(listOf("made"), lock.grammar.map { it.topic.id })
        assertEquals("beta/one", lock.grammar.single().open?.chapter?.story?.id)

        repo.learnGrammar(fixture.topic("made"), now, before = fixture.saved("beta/one").id)
        // Beta 2 waits for Beta 1 too, as a story's chapters come in order (#800).
        assertEquals(1, fixture.entry("beta/two").waitsFor)
        repo.finishChapter(fixture.saved("beta/one"), now + 1, emptySet(), emptySet())
        val opened = fixture.entry("beta/two")
        assertTrue(opened.ready)
        assertEquals("shika", opened.gap.lesson)
    }

    @Test
    fun `reading a topic's lesson opens the chapters it held and records where it was met`() {
        val one = fixture.saved("beta/one")
        repo.learnGrammar(fixture.topic("made"), now, before = one.id)

        assertTrue("made" in repo.seenGrammar())
        assertEquals(mapOf("made" to "beta/one"), grammarFirst())
        // Beta 3 now misses only だけ, which it brings in itself, but waits for Beta 1 and 2 to be read (#800).
        val three = fixture.entry("beta/three")
        assertTrue(three.gap.ready)
        assertEquals("dake", three.gap.lesson)
        assertEquals(1, three.waitsFor)
        assertFalse(three.ready)
        // Beta 1, whose lesson you've read, stays open with nothing left to learn there but its words.
        assertTrue(fixture.entry("beta/one").ready)
    }

    @Test
    fun `finishing another chapter that uses the topic first moves where it was met`() {
        repo.learnGrammar(fixture.topic("made"), now, before = fixture.saved("beta/one").id)
        repo.finishChapter(fixture.saved("beta/three"), now, emptySet(), emptySet())
        assertEquals("beta/three", grammarFirst()["made"])
    }

    @Test
    fun `finishing the chapter the lesson came before keeps where it was met`() {
        val one = fixture.saved("beta/one")
        repo.learnGrammar(fixture.topic("made"), now, before = one.id)
        repo.finishChapter(one, now, emptySet(), emptySet())
        assertEquals("beta/one", grammarFirst()["made"])
        assertTrue(fixture.entry("beta/one").read)
    }

    @Test
    fun `a first unread chapter nothing you can reach would open opens anyway`() {
        // Alpha 1 read without its words (restored, say): Alpha 2 needs 猫 犬 本 水 山. Beta teaches 猫 at most, so
        // nothing reachable brings it within three new words, and its story would wait for good (#800).
        store.markStoryRead(fixture.saved("alpha/one").id, now)
        val two = fixture.entry("alpha/two")
        assertFalse(two.gap.ready)
        assertTrue(two.unstuck)
        assertTrue(two.ready)
        assertEquals("alpha/two", repo.storyPath().first { it.series.id == "alpha" }.next?.chapter?.story?.id)
    }

    @Test
    fun `with every other story read, a foundation chapter over its word allowance opens and Home offers it`() {
        // #867: the foundation's next chapter has more new words than its allowance (4 against 3 for that learner),
        // and no chapter left to read teaches them. Here every other story is read without starting its words, so
        // Alpha 2 has 5. Nothing could open it, so it opens anyway, and Home offers it rather than only "Read again".
        val fixture = RepositoryFixture(library = true)
        for (id in listOf("alpha/one", "beta/one", "beta/two", "beta/three", "gamma/one", "gamma/two")) {
            fixture.store.markStoryRead(fixture.saved(id).id, now)
        }
        val two = fixture.entry("alpha/two")
        assertFalse(two.gap.ready)
        assertTrue(two.unstuck)
        assertTrue(two.ready)
        val home = fixture.repo.dashboard(now + day)
        assertEquals("alpha/two", ((home.next as NextUp.Read).chapter.item).chapter.story.id)
        assertNull(home.readAgain)
        // The Read tab's Next on your path offers it too.
        assertEquals("alpha/two", fixture.repo.storyPath().first { it.series.id == "alpha" }.next?.chapter?.story?.id)
    }

    @Test
    fun `with every other story read, a stuck chapter that brings in a topic is offered on Home lessons first`() {
        // #867's chapter opened with its own lesson (～んだ / ～の？, then Ch. 1). Here Beta 3, the last unread chapter,
        // brings in だけ and misses まで, which no chapter left to read brings in: Home offers its lessons, then it.
        val fixture = RepositoryFixture(library = true)
        for (id in listOf("alpha/one", "alpha/two", "beta/one", "beta/two", "gamma/one", "gamma/two")) {
            fixture.store.markStoryRead(fixture.saved(id).id, now)
        }
        assertTrue(fixture.entry("beta/three").unstuck)
        val home = fixture.repo.dashboard(now + day).next as NextUp.Read
        assertEquals("beta/three", home.chapter.item.chapter.story.id)
        assertEquals(ReadKind.LESSON, home.kind)
        assertEquals(listOf("dake", "made"), fixture.repo.lessonsBefore(fixture.saved("beta/three")).map { it.id })
    }

    @Test
    fun `a chapter added behind you never holds up its story, even once pointed out`() {
        repo.storyPath()
        // Beta 2 was added after you'd read Beta 1 and 3: it's not on the record of chapters you'd passed.
        store.setValues(mapOf("chapters_listed" to "alpha/one,alpha/two,beta/one,beta/three"))
        store.markStoryRead(fixture.saved("beta/one").id, now)
        store.markStoryRead(fixture.saved("beta/three").id, now)
        val two = fixture.entry("beta/two")
        assertFalse(two.gap.ready)
        assertTrue(two.addedBehind)
        assertTrue(two.passed)
        assertNull(repo.storyPath().first { it.series.id == "beta" }.first)
        // Pointed out, it joins the record, and it's still passed.
        store.setValues(mapOf("chapters_listed" to "alpha/one,alpha/two,beta/one,beta/two,beta/three", "chapters_passed" to "beta/two"))
        assertTrue(fixture.entry("beta/two").passed)
        // Skipped, not added (on the record all along), the story waits on it: in order, it's next.
        store.setValues(mapOf("chapters_passed" to ""))
        assertFalse(fixture.entry("beta/two").passed)
        assertEquals("beta/two", repo.storyPath().first { it.series.id == "beta" }.first?.chapter?.story?.id)
    }

    @Test
    fun `a chapter opened because it was stuck takes each lesson it misses in turn, its own first`() {
        // Beta 1 and 2 read without their lessons: Beta 3 misses まで and だけ, and nothing else brings in まで.
        store.markStoryRead(fixture.saved("beta/one").id, now)
        store.markStoryRead(fixture.saved("beta/two").id, now)
        val three = fixture.saved("beta/three")
        assertTrue(fixture.entry("beta/three").unstuck)
        assertEquals(listOf("dake", "made"), repo.lessonsBefore(three).map { it.id })
        // Each lesson's button goes on to the next, until none are left and it opens the chapter.
        repo.learnGrammar(fixture.topic("dake"), now, three.id)
        assertEquals(listOf("made"), repo.lessonsBefore(three).map { it.id })
        repo.learnGrammar(fixture.topic("made"), now, three.id)
        assertEquals(emptyList<String>(), repo.lessonsBefore(three).map { it.id })
    }
}
