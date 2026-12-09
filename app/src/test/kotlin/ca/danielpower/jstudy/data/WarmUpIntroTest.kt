package ca.danielpower.jstudy.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Warm-up 1 shows what a tap does, and warm-ups give each sentence's English under it (#843). */
@RunWith(RobolectricTestRunner::class)
class WarmUpIntroTest {
    private val fixture = RepositoryFixture(extras = true, library = true)
    private val repo = fixture.repo

    @Test
    fun `only warm-up 1 opens a word on its own, until you tap one yourself`() {
        assertTrue(repo.showsTapIntro(fixture.saved("warm/one")))
        assertFalse("warm-up 2", repo.showsTapIntro(fixture.saved("warm/two")))
        assertFalse("Alpha 1", repo.showsTapIntro(fixture.saved("alpha/one")))
        // Reading it, or finishing it, isn't tapping.
        repo.finishChapter(fixture.saved("warm/one"), 0L, emptySet(), emptySet())
        assertTrue(repo.showsTapIntro(fixture.saved("warm/one")))

        repo.wordTapped()
        assertFalse(repo.showsTapIntro(fixture.saved("warm/one")))
        repo.wordTapped()
        assertEquals("1", fixture.store.getValue(Repository.WORD_TAPPED))
    }

    @Test
    fun `having tapped a word comes back with a backup, and goes with erasing everything`() {
        repo.wordTapped()
        val bytes = ByteArrayOutputStream().also { repo.exportBackup(it, 0L) }.toByteArray()
        repo.resetAll()
        assertTrue("erased", repo.showsTapIntro(fixture.saved("warm/one")))
        repo.importBackup(ByteArrayInputStream(bytes))
        assertFalse("restored", repo.showsTapIntro(fixture.saved("warm/one")))
    }

    @Test
    fun `only warm-ups have their English under each sentence, never a story from Arrival on or the library`() {
        val warm = repo.readStory(fixture.saved("warm/one").id)!!
        assertTrue(warm.glossed)
        // Warm-up 1 is ユキ saying 猫。, its English the chapter's title.
        assertEquals(listOf("Vowels"), warm.sentencesOf(0).map { it.translation })
        assertTrue(repo.readStory(fixture.saved("warm/two").id)!!.glossed)
        for (id in listOf("alpha/one", "beta/one", "gamma/one")) {
            assertFalse(id, repo.readStory(fixture.saved(id).id)!!.glossed)
        }
        // Nor a grammar page.
        assertFalse(repo.readStory(fixture.saved("grammar/made").id)!!.glossed)
    }

    @Test
    fun `the first English to Japanese card's line is pending until it's seen, once`() {
        assertTrue(repo.productionIntroPending())
        repo.productionIntroSeen()
        assertFalse(repo.productionIntroPending())
        repo.productionIntroSeen()
        assertEquals("1", fixture.store.getValue(SavedKeys.PRODUCTION_INTRO))
    }
}
