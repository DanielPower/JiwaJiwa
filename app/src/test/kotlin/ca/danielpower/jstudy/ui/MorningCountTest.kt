package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.ceil

/**
 * Home's morning count is what the sitting asks (#1800). English → Japanese cards fill what today's new words leave of
 * the day's limit, and reading comes first (#1412), so the day's first chapter takes its words before they do: counted
 * without it, Home promised cards the sitting after the chapter never asked. Every screen counts the same cards (#1762).
 */
@RunWith(RobolectricTestRunner::class)
class MorningCountTest {
    private val day = 86_400_000L
    private val minute = 60_000L
    private val yesterday = 20_000 * day + 9 * 3_600_000L
    private val morning = yesterday + day

    @Test
    fun `before the day's first chapter, every screen counts the English to Japanese cards its words leave room for`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        val store = fixture.store
        // About 4 new words a day, and Alpha 2 brings in 3 (本 水 山) once Alpha 1 is read.
        repo.saveSettings(repo.settings().copy(newPerDay = 4))
        repo.finishChapter(fixture.saved("alpha/one"), yesterday, emptySet(), emptySet())
        val clock = repo.clock()
        store.transaction { db ->
            // Alpha 1's words are known, next due in a few days, so reading Alpha 2 reviews none of them, with their
            // English → Japanese cards unlocked and waiting: three, where today's limit after Alpha 2 leaves room for one.
            for (card in store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id")) {
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 8.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(morning) + 4), lastReviewAt = yesterday))
            }
            for (w in 101L..103L) store.insertNewCard(db, w, Direction.PRODUCTION, 0, dueAt = clock.startOf(clock.dayOf(morning)))
            // And four reviews due today, of words Alpha 2 doesn't use.
            for (w in 107L..110L) {
                val id = store.insertNewCard(db, w, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(morning)), lastReviewAt = yesterday - 3 * day))
            }
        }

        // The morning: Alpha 2 leads, as reading comes first, with the reviews on its "or" line.
        val home = repo.dashboard(morning)
        val next = home.next
        assertTrue("Home leads with $next", next is NextUp.Read && next.chapter.item.chapter.story.id == "alpha/two")
        next as NextUp.Read
        val counted = 4 + 1
        assertEquals(counted, next.orReview)
        assertEquals(counted, home.pace.reviewsDue)
        assertEquals(counted, home.pace.sittingCards)
        assertEquals(counted, home.cardsDue.words)
        // The Review tab: its Today and badge, and the sitting a tap there starts before reading.
        assertEquals(counted, repo.sittingCardsNow(morning))
        repo.summary(morning).let { assertEquals(counted, it.newCards + it.learning + it.reviews) }
        assertEquals(counted, repo.session(morning).cardsLeft)
        // The welcome back counts the same.
        assertEquals("About $counted reviews come after, later today.", Suggest.welcomeBackLine(home.pace))
        // The "or" line's minutes, the pile's and the day's time ([ca.danielpower.jstudy.core.Pace.dueMinutes]) are the same cards' too.
        val minutes = home.sittingPace.minutes(null, counted, home.cardsDue)
        assertEquals("review $counted due · About $minutes minutes", orReviewLine(next.orReview, home.sittingPace, home.cardsDue, home.pace))
        assertEquals(minutes, ceil(home.pace.dueMinutes!!).toInt())

        // Alpha 2 read, the sitting Home then leads with asks those five, and the three words it just started.
        repo.finishChapter(fixture.saved("alpha/two"), morning + 10 * minute, emptySet(), emptySet())
        val after = morning + 11 * minute
        assertTrue(repo.dashboard(after).next is NextUp.Review)
        val sitting = repo.session(after)
        assertEquals(counted, sitting.reviewRemaining + sitting.newRemaining)
        assertEquals(1, sitting.newRemaining)
        assertEquals(3, sitting.learningRemaining)
    }

    @Test
    fun `reviews past the day's limit are counted apart, and the welcome back names them (#1826)`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        val store = fixture.store
        // A limit of 3 reviews a day, and 5 due: 3 in today's share, 2 past it.
        repo.saveSettings(repo.settings().copy(reviewCap = 3))
        val clock = repo.clock()
        store.transaction { db ->
            for (w in 107L..111L) {
                val id = store.insertNewCard(db, w, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(morning)), lastReviewAt = yesterday - 3 * day))
            }
        }
        val home = repo.dashboard(morning)
        assertEquals(3, home.pace.sittingCards)
        assertEquals(2, home.pace.reviewsOverLimit)
        assertEquals(2, home.reviewsLater)
        assertEquals("About 3 reviews come after, and 2 more in the next few days.", Suggest.welcomeBackLine(home.pace))
    }
}
