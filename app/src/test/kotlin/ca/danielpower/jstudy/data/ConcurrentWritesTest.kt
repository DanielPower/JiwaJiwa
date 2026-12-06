package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.StudySettings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Progress written from several threads at once (#665): taps no longer wait for work the app does
 * beside them, such as an update's level catch-up, so the store keeps writes to one at a time.
 */
@RunWith(RobolectricTestRunner::class)
class ConcurrentWritesTest {
    private var fixture = RepositoryFixture()
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun recognition(wordId: Long) =
        fixture.store.cards("word_id = ? AND direction = ?", arrayOf(wordId.toString(), Direction.RECOGNITION.value.toString()), "id")

    @Test
    fun `a write waits for the one under way while reading the path does not`() {
        val repo = fixture.repo
        val one = fixture.saved("alpha/one")
        repo.storyPath()
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = thread { fixture.store.writing { holding.countDown(); release.await() } }
        assertTrue(holding.await(5, TimeUnit.SECONDS))

        val finished = AtomicBoolean(false)
        val failure = AtomicReference<Throwable>()
        val finisher = thread {
            runCatching { repo.finishChapter(one, now, emptySet(), emptySet()) }.onFailure(failure::set)
            finished.set(true)
        }
        // The path and Home are worked out meanwhile, without waiting for the write under way.
        assertFalse(fixture.entry("alpha/one").read)
        repo.dashboard(now)
        Thread.sleep(200)
        assertFalse(finished.get())
        assertNull(fixture.store.story(one.id)!!.readAt)

        release.countDown()
        finisher.join(5_000)
        holder.join(5_000)
        failure.get()?.let { throw it }
        assertTrue(finished.get())
        assertEquals(now, fixture.store.story(one.id)!!.readAt)
        assertTrue(fixture.entry("alpha/one").read)
    }

    @Test
    fun `the level catch-up doesn't open the store while a restore has it closed`() {
        val repo = fixture.repo
        val store = fixture.store
        repo.setReadLevel(5, now)
        store.setValues(mapOf("level_fill" to "5:an older dictionary"))
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val opened = AtomicReference<Int>()
        // As a restore does: the writer lock held, the database closed while its file is replaced.
        val restore = thread {
            store.writing {
                store.close()
                opened.set(store.opened)
                holding.countDown()
                release.await()
            }
        }
        assertTrue(holding.await(5, TimeUnit.SECONDS))
        val failure = AtomicReference<Throwable>()
        val catchUp = thread { runCatching { repo.catchUpReadLevel(now) }.onFailure(failure::set) }
        Thread.sleep(200)
        assertEquals(opened.get(), store.opened)

        release.countDown()
        catchUp.join(5_000)
        restore.join(5_000)
        failure.get()?.let { throw it }
        assertTrue(store.opened > opened.get())
        assertTrue(store.getValue("level_fill") != "5:an older dictionary")
    }

    @Test
    fun `finishing a chapter, the level catch-up, a path rebuild and saving settings at once keep every change`() {
        val settings = StudySettings(newPerDay = 7, reviewNudge = 30)
        val style = ReaderStyle(font = ReaderFont.entries.last())
        repeat(ROUNDS) { round ->
            if (round > 0) {
                fixture.store.close()
                fixture = RepositoryFixture()
            }
            val repo = fixture.repo
            val store = fixture.store
            // An N5 reader whose level gained 花 (109) in an update, about to finish Beta 1, which has it.
            repo.setReadLevel(5, now)
            val fillKey = store.getValue("level_fill")
            val covered = store.getValue("level_words")!!.split(',').filter { it != "109" }
            store.setValues(mapOf("level_words" to covered.joinToString(","), "level_fill" to "5:an older dictionary"))
            repo.reset(109)
            val beta = fixture.saved("beta/one")

            val start = CountDownLatch(1)
            val failure = AtomicReference<Throwable>()
            val threads = listOf<() -> Unit>(
                { repo.finishChapter(beta, now, emptySet(), emptySet()) },
                { repo.catchUpReadLevel(now) },
                { repo.storyPath(); repo.dashboard(now) },
                { repo.saveSettings(settings); repo.setReaderStyle(style) },
            ).map { work -> thread { start.await(); runCatching(work).onFailure { failure.compareAndSet(null, it) } } }
            start.countDown()
            threads.forEach { it.join(10_000) }
            failure.get()?.let { throw it }

            assertEquals(now, store.story(beta.id)!!.readAt)
            assertTrue(fixture.entry("beta/one").read)
            // 花 is started once, whichever came first: by the chapter or by the catch-up.
            for (id in listOf(107L, 108L, 109L)) {
                val cards = recognition(id)
                assertEquals("round $round, word $id", 1, cards.size)
                assertTrue("round $round, word $id", cards.single().state != CardState.NEW)
            }
            assertEquals(fillKey, store.getValue("level_fill"))
            assertTrue(store.getValue("level_words")!!.split(',').contains("109"))
            assertEquals(settings, repo.settings())
            assertEquals(style.font, repo.readerStyle().font)
        }
    }

    private companion object {
        const val ROUNDS = 10
    }
}
