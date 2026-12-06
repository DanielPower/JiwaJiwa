package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Opening a chapter reads (#666): the `kana_notes` value is written when the reader saves it, not by [Repository.readStory]. */
@RunWith(RobolectricTestRunner::class)
class KanaNotesSavedTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo

    @Test
    fun `opening a chapter writes nothing`() {
        val id = fixture.saved("alpha/one").id
        val before = fixture.dump()
        repo.readStory(id)
        repo.readStory(id)
        assertEquals(before, fixture.dump())
        assertNull(fixture.store.getValue("kana_notes"))
    }

    @Test
    fun `a learner from before kana notes gets the value filled in once the chapter is saved`() {
        val id = fixture.saved("alpha/one").id
        val reading = repo.readStory(id)!!
        assertNotNull(reading.kanaNotes)
        repo.saveKanaNotes(reading.kanaNotes!!)
        assertNotNull(fixture.store.getValue("kana_notes"))
        // Saved, so there's nothing more to write.
        assertNull(repo.readStory(id)!!.kanaNotes)
    }
}
