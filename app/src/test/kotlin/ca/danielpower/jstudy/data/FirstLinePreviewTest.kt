package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A chapter list's first lines follow the reader's furigana rule, in kana where it would show furigana (#858). */
@RunWith(RobolectricTestRunner::class)
class FirstLinePreviewTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun lines() = repo.firstLines(repo.storyPath().flatMap { it.chapters })

    @Test
    fun `a learner who hasn't met a line's kanji sees it in kana`() {
        repo.setKanaKnown(KanaKnown.BOTH)
        // 猫犬見る。, every word new: the reader would show furigana over each.
        assertEquals(LinePreview("ねこいぬみる。", null, "ねこいぬみる。"), lines()["alpha/one"])
    }

    @Test
    fun `a line whose kanji the reader shows bare stays as written`() {
        repo.setKanaKnown(KanaKnown.BOTH)
        // Every word known from the N5 level: the reader shows them with no furigana, and so does the list.
        repo.setReadLevel(5, now)
        assertNull(lines()["alpha/one"]?.kana)
        // Still said by its reading, as the reader says its words, kanji or not.
        assertEquals("ねこいぬみる。", lines()["alpha/one"]?.said)
    }

    @Test
    fun `kana you haven't practised still get romaji under the kana line`() {
        repo.setKanaKnown(KanaKnown.NONE)
        assertEquals(LinePreview("ねこいぬみる。", "neko inu miru.", "ねこいぬみる。"), lines()["alpha/one"])
    }
}
