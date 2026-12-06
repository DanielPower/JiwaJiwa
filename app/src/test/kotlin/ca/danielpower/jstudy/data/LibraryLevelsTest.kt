package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The reading levels whose learner setup asks what they like to read: those with the library's door open already (#684, #776). */
@RunWith(RobolectricTestRunner::class)
class LibraryLevelsTest {
    @Test
    fun `a level that reads a library story's words opens its door, as Read would show it`() {
        // The shelf's stories use only Alpha 1's N5 words, so every level reads them.
        assertEquals((1..5).toSet(), RepositoryFixture(shelf = true).repo.libraryLevels())
    }

    @Test
    fun `with no library story, no level is asked at setup`() {
        assertEquals(emptySet<Int>(), RepositoryFixture().repo.libraryLevels())
    }
}
