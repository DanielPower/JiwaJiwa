package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The day back after two or more missed days (#2001): reading comes first. Before the day's first chapter, Home, the
 * Review tab and the sitting itself check only the kana that chapter uses, and nothing new comes from any way in, a
 * warm-up opened from the Read tab included (#1987). After it, the rest.
 */
@RunWith(RobolectricTestRunner::class)
class DayBackKanaTest {
    private val day = 86_400_000L
    private val first = 20_000 * day + 15 * 3_600_000L

    /** Plain hiragana as far as the w row: 46 kana, each checked daily after the day they're met. */
    private val hiragana = KanaCourse.sets.flatMap { it.kana }.filter { KanaCourse.unit(it)!!.script == Script.HIRAGANA }.take(46)

    private fun practise(repo: Repository, kana: List<String>, at: Long) {
        val on = repo.clock().dayOf(at)
        for (k in kana) repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = on, lastDay = on, lastMillis = 900), at, on, true, 900)
    }

    @Test
    fun `back after two and after five missed days, every screen checks only the chapter's kana before it, then the rest`() {
        for (missed in listOf(2, 5)) {
            val fixture = RepositoryFixture()
            val repo = fixture.repo
            repo.setKanaKnown(KanaKnown.NONE)
            practise(repo, hiragana, first)
            val now = first + (missed + 1) * day
            // Alpha 1, Home's chapter, reads 猫 犬 見る: ね こ い ぬ み る.
            val chapter = setOf("ね", "こ", "い", "ぬ", "み", "る")
            val home = repo.dashboard(now).kana!!
            assertEquals("Home after $missed missed days", chapter.size, home.check)
            assertEquals(0, home.new + home.held + home.awayHeld)
            val tab = repo.summary(now).kana!!
            assertEquals("the Review tab after $missed missed days", chapter.size, tab.check)
            assertEquals(0, tab.new + tab.held)
            // The sitting asks what both said, and "Learn 5 more" brings nothing either.
            assertEquals(chapter.size, repo.kanaSession(now).checkRemaining)
            assertEquals(0, repo.kanaSession(now, more = true).newSet.size)
            // Once the chapter's read, the rest come, still nothing new until the break's kana are back (#1247).
            repo.finishChapter(fixture.saved("alpha/one"), now - 60_000, emptySet(), emptySet())
            val after = repo.dashboard(now).kana!!
            assertEquals(hiragana.size, after.check)
            assertEquals(0, after.new)
            assertEquals(hiragana.size, repo.summary(now).kana!!.check)
        }
    }

    @Test
    fun `once the day back's ten are checked, Home leads with the chapter and its other kana come after it`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        repo.setKanaKnown(KanaKnown.NONE)
        practise(repo, hiragana, first)
        val now = first + 4 * day
        // Ten checked this morning, as a chapter with more than ten kana has its first sitting (#2034).
        val chapter = setOf("ね", "こ", "い", "ぬ", "み", "る")
        val checked = hiragana.filter { it !in chapter }.take(8) + chapter.take(2)
        for (k in checked) repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = repo.clock().dayOf(first), lastDay = repo.clock().dayOf(now), lastMillis = 900), now - 60_000, repo.clock().dayOf(now), true, 900)
        // Not a second kana check before the reading its done page promised.
        val home = repo.dashboard(now)
        assertEquals(0, home.kana?.check ?: 0)
        assertTrue("Home leads with ${home.next}", home.next is NextUp.Read)
        assertEquals(0, repo.summary(now).kana?.check ?: 0)
        assertEquals(0, repo.kanaSession(now).checkRemaining)
        // Read, the chapter's other four come with the rest.
        repo.finishChapter(fixture.saved("alpha/one"), now - 30_000, emptySet(), emptySet())
        assertEquals(hiragana.size - checked.size, repo.dashboard(now).kana!!.check)
    }

    @Test
    fun `read, with little of the day's time left, Home's kana offer fits it and the rest carry over`() {
        // #2072: at 16.2 minutes of 20, Home offered 30 kana checks, about 7 minutes, and the day ended at 24.4.
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        repo.setKanaKnown(KanaKnown.NONE)
        practise(repo, hiragana, first)
        val now = first + 6 * day
        repo.finishChapter(fixture.saved("alpha/one"), now - 60_000, emptySet(), emptySet())
        // A day's time that leaves two or three minutes after the reading.
        repo.saveSettings(repo.settings().copy(dayMinutes = kotlin.math.ceil(repo.pace(now).minutesToday).toInt() + 2))
        val left = repo.pace(now).secondsLeft!!
        assertTrue("$left s left", left in 120.0..180.0)
        val kana = repo.dashboard(now).kana!!
        val takes = repo.sittingPace(now).seconds(kana, 0)
        assertTrue("${kana.check} checks and ${kana.awayHeld} held take $takes s of $left", takes <= left)
        assertTrue(kana.check in 1 until hiragana.size)
        assertEquals(0, kana.new + kana.held + kana.awayHeld)
        // The sitting asks what Home said, and brings nothing new.
        val session = repo.kanaSession(now)
        assertEquals(kana.check, session.checkRemaining)
        assertEquals(0, session.newSet.size)
        // The rest carry over: tomorrow is an ordinary day, and they're due with it.
        val today = repo.clock().dayOf(now)
        val asked = repo.kanaAsked(now).due(today, now)
        val met = repo.clock().dayOf(first)
        for (k in asked) repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = met, lastDay = today, lastMillis = 900), now, today, true, 900)
        val tomorrow = repo.kanaState().due(today + 1, now + day)
        assertTrue(hiragana.filter { it !in asked }.all { it in tomorrow })
    }

    @Test
    fun `an ordinary day still checks every kana due and brings the next set`() {
        val repo = RepositoryFixture().repo
        repo.setKanaKnown(KanaKnown.NONE)
        practise(repo, hiragana, first)
        val kana = repo.dashboard(first + day).kana!!
        assertEquals(hiragana.size, kana.check)
        assertTrue(kana.new + kana.held > 0)
    }

    @Test
    fun `a warm-up opened from the Read tab on the day back goes straight to its lines`() {
        val fixture = RepositoryFixture(extras = true)
        val repo = fixture.repo
        repo.setKanaKnown(KanaKnown.NONE)
        practise(repo, KanaCourse.sets.first().kana, first)
        val warmUp = fixture.saved("warm/two")
        // The next day its k row comes with it, as ever.
        assertNotNull(repo.warmUpKana(warmUp, first + day))
        // Back after two missed days, before any reading: no row, from the Read tab or Home.
        val back = first + 3 * day
        assertNull(repo.warmUpKana(warmUp, back))
        assertEquals(0, repo.dashboard(back).warmUpRow)
    }
}
