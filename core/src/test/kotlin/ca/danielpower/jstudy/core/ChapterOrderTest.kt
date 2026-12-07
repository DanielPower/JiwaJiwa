package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A story's chapters come in order whatever you know (#800): a learner who reads only what Next and Home
 * offer, a day at a time, reads every story's chapters in order. Walks the bundled stories, so it needs
 * the dictionary built and is skipped where it isn't.
 */
class ChapterOrderTest {
    /** What a learner has read, in order, and the lesson each chapter opened with. */
    private class Walk(val read: List<Chapter>, val lessons: Map<String, String>, val atLevel: Set<String>, val unstuck: Set<String>)

    /**
     * Reads as Home and a chapter's Next offer (core [Suggest]), [DAYS] study days of up to [LIMIT] new
     * words each, past which only a chapter with nothing new; knowing [known] words and [met] grammar at
     * the start. Once a chapter of [forget] is read, its words are unknown again until a chapter teaches them,
     * as for a learner whose stories changed under them. Without [withLibrary] the library stories aren't read.
     * An approximation of the app's Repository: no
     * reviews, no kana, no library ranking.
     */
    private fun walk(tools: StoryTools, known: Set<Long>, met: Set<String>, forget: Map<String, Set<Long>> = emptyMap(), withLibrary: Boolean = true): Walk {
        val catalog = tools.catalog
        val series = catalog.series.filter { !it.prologue && (withLibrary || it.kind != StoryKind.LIBRARY) }
        val stories = series.map { it.chapters }
        val needs = { c: Chapter -> tools.needs.getValue(c.story.id) }
        val library = series.indices.filter { series[it].kind == StoryKind.LIBRARY }.toSet()
        val start = StoryPath.start(stories.map { s -> s.map(needs) }, known::contains, met, library::contains) { _, _ -> false }
        val atLevel = series.flatMapIndexed { s, story -> story.chapters.filterIndexed { c, _ -> start.before(s, c) }.map { it.story.id } }.toSet()
        val words = HashSet(known)
        val grammar = HashSet(met)
        val read = LinkedHashSet<String>()
        val order = ArrayList<Chapter>()
        val lessons = HashMap<String, String>()
        val unstuck = HashSet<String>()
        val common = tools.common.toHashSet()
        val seriesOf = series.flatMap { s -> s.chapters.map { it.story.id to s } }.toMap()
        var last: Chapter? = null
        repeat(DAYS) {
            var newToday = 0
            while (true) {
                val gateOpen = words.count { it in common } >= StoryPath.GATE
                val gaps = series.flatMap { it.chapters }.associate { it.story.id to StoryPath.gap(needs(it), words::contains, grammar, catalog, gateOpen) }
                fun gap(c: Chapter) = gaps.getValue(c.story.id)
                fun done(c: Chapter) = c.story.id in read || c.story.id in atLevel
                // A library story opens whole once you could read it all in order (#706), or once started.
                val whole = series.filter { s ->
                    s.kind == StoryKind.LIBRARY && s.chapters.filter { !done(it) }.let { left ->
                        s.chapters.any { it.story.id in read } ||
                            left.any { !gap(it).ready } && StoryPath.readsInOrder(left.map(needs), words::contains, grammar, catalog, gateOpen)
                    }
                }.mapTo(HashSet()) { it.id }
                // As the app's ChapterEntry.ready: in order (inOrder), then its gap, or its library story open whole,
                // or, when nothing you can reach would open it, open anyway (neverOpen).
                fun first(c: Chapter) = seriesOf.getValue(c.story.id).chapters.first { !done(it) } == c
                fun fits(c: Chapter) = gap(c).ready || seriesOf.getValue(c.story.id).id in whole && gap(c).gated.isEmpty()
                val stuck = neverOpen(stories.map { s -> s.filter { !done(it) } }, ::gap, ::fits, common, words.count { it in common })
                fun open(c: Chapter) = c.story.id !in read && first(c) && (fits(c) || c in stuck)
                fun waits(c: Chapter) = !open(c) && c.story.id !in read && gap(c).grammarLocked
                val all = series.flatMap { it.chapters }
                // As the app's Repository.lessonFor: the lock sheet's chapter, open and so its story's first unread.
                fun via(c: Chapter): Chapter? = gap(c).locking(null).toSet().let { t -> all.firstOrNull { open(it) && gap(it).lesson in t } }
                val here = last?.let { seriesOf.getValue(it.story.id) }
                val current = here?.let { Suggest.after(it.chapters, ::open, ::done, ::waits, ::via) }
                    ?: Suggest.current(
                        stories, start, ::open, { it.story.id in read }, here?.let(series::indexOf), null,
                        new = { gap(it).words.isNotEmpty() || gap(it).topics.isNotEmpty() },
                        branch = { catalog.isBranch(series[it]) }, waits = ::waits, via = ::via,
                    )
                // Nothing new: any story's first unread chapter, when it's open with nothing to learn.
                val easy = stories.firstNotNullOfOrNull { s -> s.firstOrNull { !done(it) }?.takeIf { open(it) && gap(it).words.isEmpty() && gap(it).topics.isEmpty() } }
                fun candidate(c: Chapter) = Candidate(c, gap(c).newWords, gap(c).lesson != null)
                val next = Suggest.next(Pace(newToday, LIMIT, 0, 0), 0, current?.let(::candidate), easy?.let(::candidate), order.isNotEmpty())
                val c = (next as? NextUp.Read)?.chapter?.item ?: break
                val g = gap(c)
                // Stuck, it takes every lesson it's missing first; kept open, one.
                val taken = if (c in stuck) g.topics.filter { it !in g.gated }
                else listOfNotNull(if (g.ready) g.lesson else g.keptOpenLesson(needs(c).brings.singleOrNull()))
                taken.firstOrNull()?.let { lessons[c.story.id] = it }
                taken.forEach { t -> grammar += catalog.topic(t)?.points ?: listOf(t) }
                if (c in stuck) unstuck += c.story.id
                grammar += needs(c).grammar + needs(c).teaches
                newToday += g.newWords
                needs(c).words.mapNotNullTo(words) { it.wordId }
                forget[c.story.id]?.let(words::removeAll)
                read += c.story.id
                order += c
                last = c
            }
        }
        return Walk(order, lessons, atLevel, unstuck)
    }

    /** Each story's chapters [walk] read out of order: one read while an earlier one, not at your level, was unread. */
    private fun outOfOrder(tools: StoryTools, walk: Walk): List<String> {
        val read = HashSet<String>()
        val out = ArrayList<String>()
        for (c in walk.read) {
            val series = tools.catalog.chapter(c.story.id)!!.first
            val skipped = series.chapters.takeWhile { it != c }.filter { it.story.id !in read && it.story.id !in walk.atLevel }
            if (skipped.isNotEmpty()) out += "${series.id}: ${c.number} read before ${skipped.joinToString { it.number.toString() }}"
            read += c.story.id
        }
        return out
    }

    private fun withTools(block: (StoryTools) -> Unit) {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        StoryTools.open(root).use(block)
    }

    @Test
    fun `a learner starting from nothing reads every story's chapters in order through Next`() = withTools { tools ->
        val walk = walk(tools, emptySet(), emptySet())
        assertEquals(emptyList(), outOfOrder(tools, walk))
        // Nothing is stuck for a learner who reads what the stories teach.
        assertEquals(emptySet(), walk.unstuck)
        // Far enough to mean something: the whole foundation.
        val foundation = tools.catalog.series.filter { it.kind == StoryKind.FOUNDATION }.flatMap { it.chapters }.map { it.story.id }
        val left = foundation - walk.read.map { it.story.id }.toSet()
        assertTrue(left.isEmpty(), "foundation chapters never offered: $left")
        // The lessons open at the first chapter in order that uses them (#800).
        assertEquals("te-kuru", walk.lessons["kentas-village/what-to-bring"])
        assertEquals("to-if", walk.lessons["kentas-village/when-summer-comes"])
    }

    @Test
    fun `an N5 learner reads every story's chapters in order through Next`() = withTools { tools ->
        val known = tools.lexicon.levelWords(5).toSet()
        val met = tools.catalog.grammar.filter { ReadLevel.knowsGrammar(5, it.points) }.flatMap { it.points }.toSet()
        val walk = walk(tools, known, met)
        assertEquals(emptyList(), outOfOrder(tools, walk))
        assertTrue(walk.read.size > 100, "an N5 learner reads on: ${walk.read.size} chapters")
        assertEquals(emptySet(), walk.unstuck)
    }

    @Test
    fun `a learner whose words don't match the walk still reads in order`() = withTools { tools ->
        // #800's learner learned the stories before these on older builds, so Kenta's Village 2 and 4 and The White
        // Car 6 were locked by words their walk had met. Here, reading the chapter before each loses enough of the
        // words only it uses in its story to lock it, until another story teaches them again.
        val locked = listOf("kentas-village/what-to-bring", "kentas-village/the-gate", "white-car/her-first-drive")
        val forget = locked.associate { id ->
            val (series, chapter) = tools.catalog.chapter(id)!!
            val own = series.chapters.filter { it != chapter }.flatMap { c -> tools.needs.getValue(c.story.id).words.mapNotNull { it.wordId } }.toSet()
            val needs = tools.needs.getValue(id)
            series.chapters[chapter.number - 2].story.id to needs.words.mapNotNull { it.wordId }.filter { it !in own }.take(needs.allowance + 1).toSet()
        }
        val walk = walk(tools, emptySet(), emptySet(), forget)
        val read = walk.read.map { it.story.id }
        assertTrue("kentas-village/the-five-oclock-news" in read && "white-car/the-corner" in read, "the walk reaches them")
        assertEquals(emptyList(), outOfOrder(tools, walk))
    }

    @Test
    fun `a chapter only its own story's later chapters could open still opens, and its story finishes`() = withTools { tools ->
        // A rewrite gives the chapter more new words than it allows, used nowhere but later in its own story: nothing
        // else you read would teach them, and the chapters after it wait for it. It opens anyway, lessons first.
        // Words each chapter uses that no other story does: forgetting enough of them, after reading the chapter
        // before, leaves it nothing to learn them from but its own later chapters. Two such chapters, in two stories.
        // Library stories are left out of this test, in the words and in the walk, so a library story that reuses
        // a core word can't re-teach what the walk forgot or take a chapter's words out of "only its own story's".
        fun only(series: PathSeries, c: Chapter): Set<Long> {
            val elsewhere = tools.catalog.series.filter { it != series && it.kind != StoryKind.LIBRARY }.flatMap { it.chapters }
                .flatMapTo(HashSet()) { o -> tools.needs.getValue(o.story.id).words.mapNotNull { it.wordId } }
            val needs = tools.needs.getValue(c.story.id)
            return needs.words.mapNotNull { it.wordId }.filter { it !in elsewhere }.distinct().take(needs.allowance + 1).toSet()
        }
        val picks = tools.catalog.series.filter { it.kind == StoryKind.FOUNDATION || it.kind == StoryKind.CORE }.mapNotNull { series ->
            series.chapters.drop(1).firstNotNullOfOrNull { c ->
                only(series, c).takeIf { it.size > tools.needs.getValue(c.story.id).allowance }?.let { Triple(series, c, it) }
            }
        }.take(2)
        assertEquals(2, picks.size, "two foundation or core chapters with enough words that no other foundation or core story uses")
        val stuck = picks.map { it.second.story.id }
        val forget = picks.associate { (series, c, words) -> series.chapters[c.number - 2].story.id to words }
        val walk = walk(tools, emptySet(), emptySet(), forget, withLibrary = false)
        assertEquals(stuck.toSet(), walk.unstuck)
        assertEquals(emptyList(), outOfOrder(tools, walk))
        val read = walk.read.map { it.story.id }.toSet()
        for (id in stuck) {
            val series = tools.catalog.chapter(id)!!.first
            assertTrue(series.chapters.all { it.story.id in read }, "${series.id} finishes")
        }
    }

    companion object {
        const val DAYS = 400
        const val LIMIT = 20
    }
}
