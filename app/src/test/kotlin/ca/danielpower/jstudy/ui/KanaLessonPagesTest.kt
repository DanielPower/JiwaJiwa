package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The lesson pages' own kana and words against the course they come before (#1689): each page shows only its day's
 * set, and each word reads with kana met by then. The course decides the order ([KanaCourse.sets]); the pages name
 * kana of their own, so a reorder there that leaves a page behind fails here.
 */
class KanaLessonPagesTest {
    private fun setOf(lesson: KanaLesson) = KanaCourse.sets.first { it.lesson == lesson }

    /** Every kana in [word] is in a set no later than [lesson]'s, each script's sets in the course's order. */
    private fun readsBy(word: String, lesson: KanaLesson) {
        val at = KanaCourse.sets.indexOf(setOf(lesson))
        for (kana in KanaCourse.segments(word)) {
            val set = KanaCourse.sets.indexOfFirst { kana in it.kana }
            assertTrue("$word: $kana isn't in the course", set >= 0)
            assertTrue("$word: $kana comes after $lesson's set", set <= at)
            assertEquals("$word: $kana is in the other script", setOf(lesson).script, KanaCourse.sets[set].script)
        }
    }

    @Test
    fun `the voiced kana's page shows its day's row, the first that takes the mark`() {
        val (plain, voiced) = KanaLessonPages.dakuten
        assertTrue(voiced in setOf(KanaLesson.DAKUTEN).kana)
        assertEquals(plain, KanaCourse.base(voiced))
    }

    @Test
    fun `the p row's page shows exactly its set`() {
        assertEquals(setOf(KanaLesson.HANDAKUTEN).kana, KanaLessonPages.handakuten.map { it.second })
        for ((plain, marked) in KanaLessonPages.handakuten) assertEquals(plain, KanaCourse.base(marked))
    }

    @Test
    fun `small ya's page shows kana and words from its day's set`() {
        assertTrue(setOf(KanaLesson.SMALL_YA).kana.containsAll(KanaLessonPages.smallYa))
        for (word in KanaLessonPages.smallYaWords) readsBy(word.text, KanaLesson.SMALL_YA)
    }

    @Test
    fun `small tsu's and the long vowel's words read with kana met by then`() {
        for (word in KanaLessonPages.smallTsuWords) readsBy(word.text, KanaLesson.SMALL_TSU)
        for (word in KanaLessonPages.longVowelWords) readsBy(word.text, KanaLesson.LONG_VOWEL)
    }

    @Test
    fun `the katakana page's pairs are hiragana met before katakana starts`() {
        assertTrue(KanaCourse.plainHiragana.containsAll(KanaLessonPages.katakanaPairs))
    }
}
