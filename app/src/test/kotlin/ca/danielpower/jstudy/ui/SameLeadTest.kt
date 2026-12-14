package ca.danielpower.jstudy.ui

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.cardCount
import ca.danielpower.jstudy.core.kanaThenCards
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.PageTime
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.StopReason
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * A chapter's finish page and Home, one tap later, lead with the same thing (#1528, #1529, #1541): reviews, the same
 * chapter, or Good for today with the same chapter for tomorrow. It finishes a chapter through the real view model,
 * reads the finish page's main button, goes Home and reads the card there, tapping it to see where it leads. It
 * holds no rule of its own about which lead is right, so either screen changing its mind alone fails here. At the
 * day's stop with reviews due they lead both too (#1852): the stop ends new chapters, not the day.
 */
@RunWith(RobolectricTestRunner::class)
class SameLeadTest {
    @get:Rule val compose = composeRuleWithActivity()

    private lateinit var fixture: RepositoryFixture
    private lateinit var vm: AppViewModel
    private val viewModels = ViewModelStore()
    // The screen last composed: the view model sets its screen on an IO thread, so the UI can lag it by a frame.
    private var composed: Screen? = null
    private val day = 86_400_000L

    @Test
    fun `short of the day's new words, with room for Next`() {
        start()
        // Alpha 1 brings in 3 words and Alpha 2 adds 3.
        assertSameLead("3 of 20 new words, Next adds 3", finishing = "alpha/one") { assertEquals(3 to 20, it.newToday to it.limit) }
    }

    @Test
    fun `short of the day's new words, where Next would pass them`() {
        start(newPerDay = 5)
        assertSameLead("3 of 5 new words, Next adds 3", finishing = "alpha/one") { assertEquals(3 to 5, it.newToday to it.limit) }
    }

    @Test
    fun `exactly at the day's new words`() {
        start(newPerDay = 3)
        assertSameLead("3 of 3 new words, Next adds 3", finishing = "alpha/one") { assertEquals(3 to 3, it.newToday to it.limit) }
    }

    @Test
    fun `past the day's new words`() {
        start(newPerDay = 2)
        assertSameLead("3 of 2 new words, Next adds 3", finishing = "alpha/one") { assertEquals(3 to 2, it.newToday to it.limit) }
    }

    @Test
    fun `after the day's stop, where Next now fits`() {
        start(RepositoryFixture(easy = true), newPerDay = 4)
        read("alpha/one")
        // Alpha 2 adds 3 to 3 of about 4: Home says Good for today, with Easy 1 the easy read on its "or" line.
        assertTrue(fixture.repo.dashboard(System.currentTimeMillis()).next is NextUp.Done)
        read("easy/1")
        // Easy 3 adds nothing and would fit, but once the stop has come it holds on both screens until tomorrow (#1620).
        assertSameLead("held at 3 of 4 new words, Next adds 0", finishing = "easy/2") { assertTrue("not held: $it", it.today(0).let { s -> s.stopped && !s.passes }) }
    }

    @Test
    fun `with a backlog of reviews`() {
        start(dayMinutes = 1)
        // Yesterday's words are due, and one of them (見る) isn't in today's chapter, so reading doesn't clear it.
        read("alpha/one", System.currentTimeMillis() - day)
        assertSameLead("a review backlog", finishing = "alpha/two") { assertTrue("no backlog: $it", it.backlog) }
    }

    @Test
    fun `at the day's stop with reviews due and time left, both lead with the reviews`() {
        start(newPerDay = 5)
        read("alpha/one", System.currentTimeMillis() - day)
        // The new-word stop ends new chapters, not the day (#1852): the finish page says so and leads with the reviews,
        // sized in minutes, as Home's card does.
        assertSameLead("at the stop with a few reviews due", finishing = "alpha/two") {
            assertTrue("not the stop with a few reviews due: $it", it.newToday + 3 > it.limit && it.reviewsDue > 0 && !it.backlog && !it.sittingEnds)
            compose.onNodeWithText("Your reviews are next.", substring = true).assertExists()
            assertTrue("the reviews aren't sized in minutes: ${texts(END_MAIN)}", texts(END_MAIN).first().matches(Regex("Review · .+ · About \\d+ minutes?")))
            compose.onNodeWithText(GOOD_FOR_TODAY).assertDoesNotExist()
        }
    }

    @Test
    fun `at the day's stop with nothing due, both say Good for today`() {
        start(newPerDay = 5)
        read("alpha/one")
        assertSameLead("at the stop, nothing due", finishing = "alpha/two") {
            assertTrue("not the stop with nothing due: $it", it.newToday + 3 > it.limit && it.reviewsDue == 0)
        }
    }

    @Test
    fun `after a full day of reviews`() {
        start(dayMinutes = 1)
        // Yesterday's words come due today and are each missed twice, then got: at Home's rates a day of reviews past
        // the day's one minute (#1611, #1655).
        val now = System.currentTimeMillis()
        read("alpha/one", now - day)
        val cards = { fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id") }
        val due = cards().filter { it.dueAt <= now }.map { it.id }.toSet()
        for (ok in listOf(false, false, true)) for (card in cards().filter { it.id in due }) fixture.repo.answer(card, ok, now)
        val (finishPage, home) = leads(finishing = "alpha/two") {
            assertTrue("the reviews didn't take the day, or some are due: $it", it.reviewsTookDay && it.reviewsDue == 0 && !it.today(3).passes)
        }
        // Both stop for the day, though Next adds no more than the day's new words allow.
        assertEquals("$GOOD_FOR_TODAY, Beta: Until tomorrow", finishPage)
        assertEquals(finishPage, home)
    }

    @Test
    fun `after a full day, with an easy read open, neither screen asks about time left (#1882)`() {
        start(RepositoryFixture(easy = true), dayMinutes = 1)
        val now = System.currentTimeMillis()
        read("alpha/one", now - day)
        val cards = { fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id") }
        val due = cards().filter { it.dueAt <= now }.map { it.id }.toSet()
        for (ok in listOf(false, false, true)) for (card in cards().filter { it.id in due }) fixture.repo.answer(card, ok, now)
        val (finishPage, home) = leads(finishing = "alpha/two") {
            assertTrue("the day's time isn't used: $it", it.reviewsTookDay && it.reviewsDue == 0)
            // The finish page's stop has no easy read to offer either: there's no time left to fill.
            compose.onNodeWithText("Reading what you know helps it stick.").assertDoesNotExist()
        }
        assertEquals("$GOOD_FOR_TODAY, Beta: Until tomorrow", finishPage)
        assertEquals(finishPage, home)
        // JWJ Student's Dec 21: "A full day's study." over "Time left? Day Off has no new words." on Home. The easy read
        // stays, as a plain "or" line with no question.
        compose.onNodeWithText("A full day's study", substring = true).assertExists()
        compose.onNodeWithText("Time left?", substring = true).assertDoesNotExist()
        compose.onNodeWithText("· no new words", substring = true).assertExists()
        // Tomorrow's chapter is a tap away, folded under one quieter line so the stop reads as done (#2068).
        compose.onNodeWithText("or read Beta: Until now").assertDoesNotExist()
        compose.onNodeWithTag(HOME_MORE_OPTIONS).performClick()
        compose.onNodeWithText("or read Beta: Until now").assertExists()
    }

    // Under Good for today the finish page has one outlined button, the easy read or Next, and Home's card leads its
    // lines with the one that opens the same chapter (#1946, #1967).

    @Test
    fun `at the new-word stop with an easy read, Home's line opens the finish page's button (#1967)`() {
        start(RepositoryFixture(easy = true), newPerDay = 4)
        assertSameStopWay("at the new-word stop, an easy read open", finishing = "alpha/one") {
            assertTrue("not the new-word stop with time left: $it", it.today(3).let { s -> s.stopped && s.reason == StopReason.NEW_WORDS && s.easyRead })
        }
    }

    @Test
    fun `at the new-word stop with no easy read, Home's line opens the finish page's button (#1967)`() {
        start(newPerDay = 5)
        read("alpha/one")
        assertSameStopWay("at the new-word stop, no easy read", finishing = "alpha/two", leads = "Beta: Until") {
            assertTrue("not the new-word stop with nothing due: $it", it.today(3).reason == StopReason.NEW_WORDS && it.reviewsDue == 0)
        }
    }

    @Test
    fun `past the day's time with a short easy read in another story, it leads Next on both screens (#1967)`() {
        start(RepositoryFixture(easy = true), dayMinutes = 1)
        useUpTheDay()
        // Next is Beta with its new words; Easy 1 adds none, so past the day's time it leads, Next the quieter choice.
        assertSameStopWay("past the day's time, a short easy read in another story", finishing = "alpha/two", leads = "Easy: Easy 1") {
            assertTrue("the day's time isn't used: $it", it.reviewsTookDay && it.reviewsDue == 0)
        }
        // Next is still there under it, a quiet link, folded on Home under one line (#2068).
        compose.onNodeWithText("Beta: Until now", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(HOME_MORE_OPTIONS).performClick()
        compose.onNodeWithText("Beta: Until now", substring = true).assertExists()
    }

    @Test
    fun `past the day's time with a short easy read in the same story, it leads on both screens (#1967)`() {
        start(RepositoryFixture(easy = true), dayMinutes = 1)
        useUpTheDay()
        // Easy 1 is read; the story's next, Easy 2, brings no new words and is both Next and the easy read.
        read("easy/1")
        assertSameStopWay("past the day's time, a short easy read in the same story", finishing = "easy/2", leads = "Easy: Easy 3") {
            assertTrue("the day's time isn't used: $it", it.reviewsTookDay && it.reviewsDue == 0)
        }
    }

    @Test
    fun `before the day's time with a short easy read open, Next keeps leading (#1967)`() {
        start(RepositoryFixture(easy = true), dayMinutes = 50, newPerDay = 3)
        // At the new-word stop with time left the easy read is the button, as before; Next is the quiet link.
        assertSameStopWay("short of the day's time, a short easy read open", finishing = "alpha/one", leads = "Easy: Easy 1") {
            assertTrue("the day's time is used: $it", !it.reviewsTookDay)
        }
    }

    /** Yesterday's words read and answered today, so the day's one minute is used (#1611, #1655). */
    private fun useUpTheDay() {
        val now = System.currentTimeMillis()
        read("alpha/one", now - day)
        val cards = { fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id") }
        val due = cards().filter { it.dueAt <= now }.map { it.id }.toSet()
        for (ok in listOf(false, false, true)) for (card in cards().filter { it.id in due }) fixture.repo.answer(card, ok, now)
    }

    @Test
    fun `past the day's time with no easy read and reviews kept, Home's line opens the finish page's button (#1967)`() {
        start(dayMinutes = 1)
        read("alpha/one", System.currentTimeMillis() - day)
        fixture.repo.addReadTime(PageTime("alpha/two", 150, 2 * 60_000L), System.currentTimeMillis())
        assertSameStopWay("past the day's time, reviews kept", finishing = "alpha/two", leads = "Beta: Until") {
            assertTrue("not past the day's time with reviews due: $it", it.sittingEnds && it.reviewsDue > 0)
        }
    }

    @Test
    fun `past the day's time with only easy reads open, Home, the finish page, the Read tab and the Review tab all stop (#1928)`() {
        start(RepositoryFixture(easy = true), dayMinutes = 1)
        // Every chapter with new words read yesterday, so only Easy's are open; nothing due today, and two minutes of
        // reading today take the day's one minute. Home's fallback to any open chapter makes Easy 2 the chapter you're
        // on, so this drives stopBefore's first branch; the easy-read-only one is DayStopTest's.
        val now = System.currentTimeMillis()
        for (id in listOf("alpha/one", "alpha/two", "beta/one", "beta/two", "beta/three")) read(id, now - day)
        tomorrowsCards()
        fixture.repo.addReadTime(PageTime("easy/1", 150, 2 * 60_000L), now)
        val (finishPage, home) = leads(finishing = "easy/1") {
            assertTrue("the day's time isn't used, or reviews are due: $it", it.reviewsTookDay && it.reviewsDue == 0)
        }
        assertEquals("$GOOD_FOR_TODAY, Easy: Easy 2 tomorrow", finishPage)
        assertEquals(finishPage, home)
        // The Read tab's nudge and meter read the same stop (#1741), not a chapter with nothing new leading.
        vm.openStories()
        await<Screen.Stories>()
        val stories = composed as Screen.Stories
        assertTrue("the Read tab has no stop: ${stories.stop}", stories.stop?.stopped == true)
        compose.onNodeWithText("A full day's study", substring = true).assertExists()
        // It calls Easy 2 short as Home's Good for today does, by one rule (Repository.isShortRead, #1929).
        val done = fixture.repo.dashboard(System.currentTimeMillis()).next as NextUp.Done
        assertEquals("Home's short read vs the Read tab's", done.shortRead != null, "easy/2" in stories.shortReads)
        // The Review tab's way on is Home, not the easy read Home leaves for tomorrow (#1851).
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertEquals(listOf("Home"), texts(REVIEW_TAB_DONE_MAIN))
    }

    @Test
    fun `a review sitting that leaves Home a chapter for today says Done for now and reads on to it (#1883)`() {
        start()
        read("alpha/one")
        // One of today's words is a review due now, the rest tomorrow, so Home leads with it once the chapter is read (#1714).
        // One card: the sitting is one answer long.
        val now = System.currentTimeMillis()
        val clock = fixture.repo.clock()
        val tomorrow = clock.startOf(clock.dayOf(now) + 1)
        val cards = fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id")
        fixture.store.transaction { db ->
            for ((i, c) in cards.withIndex()) {
                fixture.store.updateCard(db, c.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = if (i == 0) now - 60_000 else tomorrow))
            }
        }
        // Away and back, so Home is built afresh from the chapter read and the cards due.
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        vm.goHome()
        await<Screen.Home>()
        assertEquals(REVIEWS, homeLead())
        await<Screen.Review>()
        vm.reveal()
        await<Screen.Review> { it.revealed }
        // Past the tap guard's gap after the answer shows.
        Thread.sleep(350)
        vm.answer(true)
        await<Screen.Done>()
        // JWJ Student's Dec 14 at 13:00: this said "Done for today" while Home led with the next chapter.
        compose.onNodeWithText("Done for now").assertExists()
        compose.onNodeWithText("Done for today").assertDoesNotExist()
        val reads = texts(DONE_MAIN)
        assertEquals(listOf("Read Alpha: Two"), reads)
        vm.goHome()
        await<Screen.Home>()
        assertEquals(reads.single(), homeLead())
    }

    @Test
    fun `past the day's time with reviews due, both stop, and every way into reviews is Keep reviewing and gives cards`() {
        start(dayMinutes = 1)
        // Yesterday's words are due, and 見る isn't in today's chapter, so some stay due once it's read: two minutes of
        // reading take the day's one minute, so a sitting would end before its first card (#1412).
        read("alpha/one", System.currentTimeMillis() - day)
        fixture.repo.addReadTime(PageTime("alpha/two", 150, 2 * 60_000L), System.currentTimeMillis())
        var keep: String? = null
        var cards = 0
        assertSameLead("past the day's time, reviews due", finishing = "alpha/two") {
            assertTrue("not past the day's time with reviews due: $it", it.sittingEnds && it.reviewsDue > 0)
            keep = it.keepReviewingLabel
            cards = it.sittingCards
            // The finish page offers them as Keep reviewing.
            compose.onNodeWithText(keep!!).assertExists()
        }
        // The Review tab agrees the day is done (#1761): the cards keep for tomorrow, in the count every screen gives,
        // Keep reviewing is the quieter outlined choice, and the tab's badge doesn't count them as owed.
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertEquals("Keep reviewing · ${if (cards == 1) "1 card" else "$cards cards"}", keep)
        compose.onNodeWithText("Done for today").assertExists()
        compose.onNodeWithText("${if (cards == 1) "1 card keeps" else "$cards cards keep"} for tomorrow.").assertExists()
        compose.onNodeWithTag(REVIEW_TAB_MAIN).assertDoesNotExist()
        assertEquals(0, vm.due.value.cards)
        // The Review tab's button says so too, and gives cards, not Good for today at once.
        compose.onNodeWithText(keep!!).performClick()
        compose.waitUntil(5_000) { vm.screen.value !is Screen.ReviewTab }
        assertTrue("Keep reviewing on the Review tab gave ${vm.screen.value}", vm.screen.value is Screen.Review)
        assertTrue(fixture.repo.pace(System.currentTimeMillis()).keepReviewing)
    }

    @Test
    fun `every screen counts the reviews as the sitting takes them, the words just read too (#1762)`() {
        start()
        // Yesterday's words are due; one is missed now, so it waits in its learning step, ahead of its time.
        val now = System.currentTimeMillis()
        read("alpha/one", now - day)
        val due = fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").filter { it.dueAt <= now }
        fixture.repo.answer(due.first(), false, now)
        val pace = fixture.repo.pace(now)
        assertTrue("no card due with one ahead: $pace", pace.reviewsDue > 0 && pace.reviewsAhead > 0)
        // The Read tab's nudge, the badge, the kana card's "Now N cards" and the Review tab all give the sitting's count.
        assertEquals(pace.reviewsDue + pace.reviewsAhead, pace.sittingCards)
        assertEquals(pace.sittingCards, fixture.repo.sittingCardsNow(now))
        assertEquals("${pace.sittingCards} reviews waiting", backlogNudge(pace, overdue = true).first)
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        compose.onNodeWithText("${pace.sittingCards} cards").assertExists()
        assertEquals(pace.sittingCards, vm.due.value.cards)
    }

    @Test
    fun `while the story on your path waits on words`() {
        start(RepositoryFixture(waitsOnWords = true, teacher = true))
        read("alpha/one")
        read("alpha/two")
        // Zeta 2 waits on one more word, so both go to Theta, which teaches it (#1428).
        assertSameLead("the path waiting on words", finishing = "zeta/one") {
            assertNotNull("nothing waits on words", fixture.repo.dashboard(System.currentTimeMillis()).pathWaits)
        }
    }

    @Test
    fun `before the day's first chapter the Review tab leads with Home's chapter, and once one is read with the reviews (#1944)`() {
        start()
        // Yesterday's words are due this morning, and nothing is read today: Home leads with reading (#1412).
        read("alpha/one", System.currentTimeMillis() - day)
        val due = fixture.repo.pace(System.currentTimeMillis()).sittingCards
        assertTrue("no reviews due this morning", due > 0)
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        // The badge still counts them, but quietly: they wait for the chapter.
        assertEquals(TabBadge(due, waits = true), vm.due.value)
        assertEquals("$due cards due after today's reading", vm.due.value.said)
        val main = texts(REVIEW_TAB_MAIN)
        assertEquals(listOf("Read Alpha: Two"), main)
        compose.onNodeWithText(readsFirstLine(kanaButtonShows = false)).assertExists()
        assertEquals(listOf(reviewsAnywayLabel(due)), texts(REVIEW_TAB_REVIEWS))
        compose.onNodeWithText("Start studying").assertDoesNotExist()
        // It's the chapter Home's card opens.
        vm.goHome()
        await<Screen.Home>()
        assertEquals(main.single(), homeLead())
        // The reviews stay one tap away on the tab.
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        compose.onNodeWithTag(REVIEW_TAB_REVIEWS).performClick()
        await<Screen.Review>()

        // Once a chapter is read today, Home leads with the reviews (#1714), and so do the tab and its badge.
        vm.goHome()
        await<Screen.Home>()
        read("alpha/two")
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertEquals(listOf("Start studying"), texts(REVIEW_TAB_MAIN))
        compose.onNodeWithTag(REVIEW_TAB_REVIEWS).assertDoesNotExist()
        compose.onNodeWithText(readsFirstLine(kanaButtonShows = false)).assertDoesNotExist()
        assertTrue("the badge still waits: ${vm.due.value}", vm.due.value.cards > 0 && !vm.due.value.waits)
        vm.goHome()
        await<Screen.Home>()
        assertEquals(REVIEWS, homeLead())
    }

    @Test
    fun `Home and its Review badge take one pick, worked out once (#1973)`() {
        start()
        // Yesterday's words are due this morning and nothing is read today, so Home leads with reading and the badge waits.
        read("alpha/one", System.currentTimeMillis() - day)
        for (readToday in listOf(false, true)) {
            if (readToday) read("alpha/two")
            vm.openReviewTab()
            await<Screen.ReviewTab>()
            val before = fixture.repo.homePicksMade
            vm.goHome()
            await<Screen.Home>()
            // Home's card and the badge read one pick: working it out again for the badge cost the cold start (#567).
            assertEquals("Home's pick worked out more than once", before + 1, fixture.repo.homePicksMade)
            val d = (composed as Screen.Home).dashboard
            val reads = (d.next as? NextUp.Read)?.chapter?.item?.takeIf { d.pace.readFirst && d.pace.sittingCards > 0 }
            assertEquals("the badge and Home's card disagree (read today: $readToday)", reads != null, vm.due.value.waits)
            assertEquals(!readToday, vm.due.value.waits)
        }
    }

    @Test
    fun `with kana leading, Home's card, the Review tab and its badge count the same cards in the same words (#1996)`() {
        start()
        // A hiragana reader with yesterday's katakana to check today, so kana lead Home's card and the Review tab.
        fixture.repo.setKanaKnown(KanaKnown.HIRAGANA)
        val now = System.currentTimeMillis()
        val yesterday = fixture.repo.clock().dayOf(now) - 1
        for (k in "ア イ ウ エ オ".split(' ')) {
            fixture.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = yesterday, lastDay = yesterday), now - day, yesterday, true, 900)
        }
        // Yesterday's words due now, and today's chapter's words coming due in the next few minutes: the sitting takes both.
        read("alpha/one", now - day)
        read("alpha/two")
        // The Review tab first: Home is already showing, so waiting for it wouldn't wait for the new state.
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        val pace = (composed as Screen.ReviewTab).pace
        assertTrue("no cards ahead, so nothing to tell the counts apart", pace.reviewsAhead > 0)
        val cards = pace.sittingCards
        val said = kanaThenCards(cards)
        // Its Today and Start studying, and its badge, give the sitting's count in the same words.
        assertEquals(listOf(cardCount(cards)), texts(REVIEW_TAB_TODAY))
        assertTrue("the Review tab says ${texts(REVIEW_TAB_MAIN)}, not \"$said\"", said in texts(REVIEW_TAB_MAIN))
        assertEquals(cards, vm.due.value.cards)
        vm.goHome()
        await<Screen.Home>()
        val d = (composed as Screen.Home).dashboard
        assertTrue("no kana due, so no kana card", (d.kana?.due ?: 0) > 0)
        assertEquals(cards, d.pace.sittingCards)
        // Home's card heads the sitting with the same; it had counted only the cards due now.
        val home = texts(HOME_CARD).map { it.replace('\u00a0', ' ') }
        assertTrue("Home's card says $home, not \"$said\"", said in home)
    }

    @Test
    fun `with Practice kana showing before the day's reading, the Review tab says kana and reading come first (W2)`() {
        start()
        fixture.repo.setKanaKnown(KanaKnown.HIRAGANA)
        val now = System.currentTimeMillis()
        val yesterday = fixture.repo.clock().dayOf(now) - 1
        for (k in "ア イ ウ エ オ".split(' ')) {
            fixture.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = yesterday, lastDay = yesterday), now - day, yesterday, true, 900)
        }
        // Yesterday's words are due this morning and nothing is read today, so the cards wait for the chapter.
        read("alpha/one", now - day)
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        compose.onNodeWithText("Practice kana").assertExists()
        compose.onNodeWithText(readsFirstLine(kanaButtonShows = true)).assertExists()
        compose.onNodeWithText(readsFirstLine(kanaButtonShows = false)).assertDoesNotExist()
    }

    // ------------------------------------------------------------------ the two screens

    @Test
    fun `with today's cards done, the Review tab goes on to Home's chapter, and studying ahead is the quiet sized choice`() {
        start()
        read("alpha/one", System.currentTimeMillis() - day)
        tomorrowsCards()
        // Home leads with Alpha 2, and the Review tab's main button reads on to it, not into tomorrow's cards (#1851).
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        compose.onNodeWithTag(REVIEW_TAB_MAIN).assertDoesNotExist()
        assertEquals(listOf("Read Alpha: Two"), texts(REVIEW_TAB_DONE_MAIN))
        assertEquals(listOf("Study ahead · 3 of tomorrow's cards"), texts(STUDY_AHEAD))
        compose.onNodeWithText("Optional. Brings tomorrow's reviews forward.").assertExists()
        compose.onNodeWithTag(REVIEW_TAB_DONE_MAIN).performClick()
        await<Screen.StoryReader>()
        assertEquals("Alpha: Two", name((vm.screen.value as Screen.StoryReader).reading.story.id))
        // Studying ahead still pulls tomorrow's cards in, as Study more always has.
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        compose.onNodeWithTag(STUDY_AHEAD).performClick()
        await<Screen.Review>()
    }

    @Test
    fun `at the day's stop with today's cards done, the Review tab's main button goes Home`() {
        start(newPerDay = 3)
        read("alpha/one")
        tomorrowsCards()
        assertTrue(fixture.repo.dashboard(System.currentTimeMillis()).next is NextUp.Done)
        vm.openReviewTab()
        await<Screen.ReviewTab>()
        assertEquals(listOf("Home"), texts(REVIEW_TAB_DONE_MAIN))
        compose.onNodeWithTag(REVIEW_TAB_DONE_MAIN).performClick()
        await<Screen.Home>()
    }

    /** Every word card a review due tomorrow, so none is due today and studying ahead has some to pull in. */
    private fun tomorrowsCards() {
        val clock = fixture.repo.clock()
        val tomorrow = clock.startOf(clock.dayOf(System.currentTimeMillis()) + 1)
        val cards = fixture.store.cards("direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id")
        fixture.store.transaction { db ->
            for (c in cards) fixture.store.updateCard(db, c.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = tomorrow))
        }
    }

    /**
     * Finishes [finishing] and fails unless the finish page and Home lead with the same thing. [check] makes sure the
     * learner is in the [state] the case names, from the pace the finish page shows.
     */
    private fun assertSameLead(state: String, finishing: String, check: (Pace) -> Unit) {
        val (finishPage, home) = leads(finishing, check)
        assertEquals("$state: the finish page leads with \"$finishPage\", Home with \"$home\"", finishPage, home)
    }

    /**
     * Finishes [finishing] and fails unless the finish page's outlined button under Good for today and the line on Home's
     * Good for today that leads with it open the same chapter (#1967). [check] runs on the finish page.
     */
    private fun assertSameStopWay(state: String, finishing: String, leads: String? = null, check: (Pace) -> Unit) {
        val end = finish(finishing)
        check(end.pace!!)
        assertEquals("$state: the finish page doesn't lead with Good for today", listOf(GOOD_FOR_TODAY), texts(END_MAIN))
        val button = texts(END_STOP_BUTTON).map { it.replace('\u00a0', ' ') }.distinct().joinToString(" ")
        val go = end.next ?: end.rest
        val easy = end.next?.easyRead
        val short = end.next?.shortRead
        val finishPage = when (button) {
            easy?.label -> "Read ${name(easy.storyId)}"
            short?.label -> "Read ${name(short.storyId)}"
            go?.label -> "Read ${name(go.storyId)}"
            else -> "".also { fail("$state: the finish page's button under Good for today is one this test doesn't know: \"$button\"") }
        }
        vm.goHome()
        await<Screen.Home>()
        // The chapter the line names: "Time left? The story Easy 1 has no new words.", "or read the story “Easy\u00a01” · no new words" or "or read
        // Beta: Until now". Read, not tapped: some of the fixture's chapters open a lesson its assets don't have.
        val node = compose.onNodeWithTag(HOME_STOP_WAY).fetchSemanticsNode()
        assertTrue("$state: Home's line can't be tapped", SemanticsActions.OnClick in node.config)
        val said = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }.replace('\u00a0', ' ')
        val named = Regex("^Time left\\? (?:The story )?(.+) has no new words\\.$|^or read (?:the story )?(.+?)(?: · no new words| now)$").find(said)?.groupValues
            ?: return fail("$state: Home's line under Good for today is one this test doesn't know: \"$said\"")
        val home = "Read " + named[1].ifEmpty { named[2] }
        assertEquals("$state: the finish page's button opens \"$finishPage\", Home's leading line \"$home\"", finishPage, home)
        // The chapter that leads, where the case says which (#1967).
        if (leads != null) assertEquals("$state: the chapter that leads", "Read $leads", home)
    }

    /** Finishes [finishing] through the view model, and gives the finish page once its summary shows. */
    private fun finish(finishing: String): Screen.StoryReader {
        val id = fixture.saved(finishing).id
        // Past the limit, opening it asks first.
        vm.openStory(id, anyway = true)
        await<Screen.StoryReader> { it.reading.story.id == id }
        vm.finishStory()
        // The summary waits on the main looper for the stamp to be seen.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            (composed as? Screen.StoryReader)?.impact != null
        }
        compose.waitForIdle()
        return composed as Screen.StoryReader
    }

    /** Finishes [finishing], and gives what the finish page leads with and then Home. [check] runs on the finish page. */
    private fun leads(finishing: String, check: (Pace) -> Unit): Pair<String, String> {
        val end = finish(finishing)
        check(end.pace!!)
        val finishPage = finishLead(end)
        vm.goHome()
        await<Screen.Home>()
        return finishPage to homeLead()
    }

    /** What the finish page's main button leads with. */
    private fun finishLead(end: Screen.StoryReader): String {
        val button = texts(END_MAIN).joinToString(" ")
        val next = (end.next ?: end.rest)?.let { name(it.storyId) }
        return when {
            button.startsWith("Review · ") -> REVIEWS
            button == GOOD_FOR_TODAY -> "$GOOD_FOR_TODAY, $next tomorrow"
            button == (end.next ?: end.rest)?.label -> "Read $next"
            else -> "".also { fail("The finish page's main button is one this test doesn't know: \"$button\"") }
        }
    }

    /** What Home's card leads with: the stop says so and has nothing to tap, and any other card shows where it goes. */
    private fun homeLead(): String {
        val card = compose.onNodeWithTag(HOME_CARD).fetchSemanticsNode()
        if (SemanticsActions.OnClick !in card.config) {
            val said = texts(HOME_CARD)
            assertTrue("Home's card can't be tapped, and isn't the day's stop: $said", GOOD_FOR_TODAY.uppercase() in said)
            return "$GOOD_FOR_TODAY, " + said.single { it.endsWith(" tomorrow") && " keep" !in it }
        }
        compose.onNodeWithTag(HOME_CARD).performClick()
        compose.waitUntil(5_000) { vm.screen.value !is Screen.Home }
        return when (val screen = vm.screen.value) {
            is Screen.Review -> REVIEWS
            is Screen.StoryReader -> "Read ${name(screen.reading.story.id)}"
            else -> "".also { fail("Home's card went somewhere this test doesn't know: $screen") }
        }
    }

    private fun texts(tag: String): List<String> =
        compose.onAllNodes(hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    /** A chapter as Home names it: "Alpha: Two". */
    private fun name(storyId: Long) = storyChapter(fixture.entry(fixture.repo.story(storyId)!!.pathId!!))

    // ------------------------------------------------------------------ the learner

    /** The app after setup, over [stories], with the day's new words and the review nudge as given. */
    private fun start(stories: RepositoryFixture? = null, newPerDay: Int = 20, dayMinutes: Int = 50) {
        fixture = stories ?: RepositoryFixture()
        // The view model takes the app's repository from Repository.get: hand it the fixture's.
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        }
        vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    val screen by vm.screen.collectOnMain()
                    App(vm, screen)
                    SideEffect { composed = screen }
                }
            }
        }
        await<Screen.Setup>()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        await<Screen.Home>()
        fixture.repo.saveSettings(fixture.repo.settings().copy(newPerDay = newPerDay, dayMinutes = dayMinutes))
    }

    private fun read(pathId: String, at: Long = System.currentTimeMillis()) {
        fixture.repo.finishChapter(fixture.saved(pathId), at, emptySet(), emptySet())
    }

    private inline fun <reified T : Screen> await(crossinline also: (T) -> Boolean = { true }) {
        try {
            compose.waitUntil(5_000) { vm.screen.value.let { s -> (s as? T)?.let(also) == true && composed === s } }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Waited for a ${T::class.simpleName}, still on ${vm.screen.value}", e)
        }
        compose.waitForIdle()
    }

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private companion object {
        const val REVIEWS = "Reviews"
    }
}
