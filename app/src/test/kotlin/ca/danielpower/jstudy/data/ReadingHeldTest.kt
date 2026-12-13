package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.ui.readingHidden
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Past known a story hides a word's reading, unless a card answered Right with the reading shown took it there:
 * then the card tests it bare first (#1117). Reading alone hides it at 40 (#1142). An English → Japanese Right
 * tests it too, and a hold lets go after [Reviewer.HOLD_MILLIS] whatever the cards say (#1415). Since #1820 the
 * answer that holds it brings a bare test within 3 days.
 */
@RunWith(RobolectricTestRunner::class)
class ReadingHeldTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val cat = 101L

    private fun card(): Card = store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()

    private fun production(): Card {
        store.transaction { db -> store.insertNewCard(db, cat, Direction.PRODUCTION, now / 1000, dueAt = now) }
        return store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.PRODUCTION.value.toString()), "id").single()
    }

    private fun mastery() = store.wordStatuses().getValue(cat).mastery

    private fun held() = store.wordStatuses().getValue(cat).readingHeld

    private fun catInStory(): Pair<StoryReading, ReadingWord> {
        val reading = repo.readStory(fixture.saved("alpha/one").id)!!
        return reading to reading.paragraphs.flatten().first { it.wordId == cat }
    }

    private fun storyShowsCat(): Boolean = catInStory().let { (reading, word) -> reading.showsFurigana(word) }

    /** Alpha 1 read, then 猫 a review card at [stability], last answered [daysAgo] days before [now] and due then. */
    private fun reviewCard(stability: Double, daysAgo: Int) {
        repo.finishChapter(fixture.saved("alpha/one"), now - daysAgo * day, emptySet(), emptySet())
        store.writableDatabase.execSQL("UPDATE card SET state = 2, step = NULL, stability = $stability, difficulty = 5.0, last_review_at = ${now - daysAgo * day}, due_at = $now WHERE word_id = $cat AND direction = 0")
        store.writableDatabase.execSQL("INSERT OR REPLACE INTO word_progress (word_id, mastery, production_unlocked) VALUES ($cat, ${MasteryRules.fromStability(stability)}, 0)")
        assertTrue(mastery() == MasteryRules.fromStability(stability))
    }

    /** A Right with the reading shown that takes 猫 from under known to known or past, as on #1117's day 5. */
    private fun shownRightAcross() {
        reviewCard(5.0, daysAgo = 5)
        assertTrue(mastery() < MasteryRules.HIDE_AT)
        repo.answer(card(), correct = true, now = now)
        assertTrue(mastery() >= MasteryRules.HIDE_AT)
    }

    @Test
    fun `a learner who only reads loses the reading at known, after the backstop`() {
        var at = now
        repo.finishChapter(fixture.saved("alpha/one"), at, emptySet(), emptySet())
        var reads = 0
        while (mastery() < MasteryRules.HIDE_AT) {
            assertTrue(storyShowsCat())
            at = maxOf(at + day, card().dueAt)
            repo.finishChapter(fixture.saved("alpha/one"), at, emptySet(), emptySet())
            assertTrue("still under known after $reads reads", ++reads < 30)
        }
        // Read on its due day with its furigana over it, the word crossed known by a read credited as a review, which
        // holds its reading for a bare test as any Right with the reading shown does (#1142, #1881). Never reviewed,
        // the backstop lets it go.
        assertTrue(held())
        repo.dashboard(at + Reviewer.HOLD_MILLIS)
        assertFalse(held())
        assertFalse(storyShowsCat())
        assertTrue(catInStory().let { (reading, word) -> reading.readingHidden(word) })
    }

    @Test
    fun `a right with the reading shown that takes a word past known keeps it in the next story`() {
        shownRightAcross()
        assertTrue(held())
        assertTrue(storyShowsCat())
        assertFalse(catInStory().let { (reading, word) -> reading.readingHidden(word) })
    }

    @Test
    fun `a bare right then lets the story hide it, and undoing it holds it again`() {
        shownRightAcross()
        val (_, undo) = repo.answer(card(), correct = true, now = now + 10 * day, bare = true)
        assertFalse(held())
        assertFalse(storyShowsCat())

        repo.undo(undo)
        assertTrue(held())
        assertTrue(storyShowsCat())
    }

    @Test
    fun `undoing the right that held it takes the hold back`() {
        reviewCard(5.0, daysAgo = 5)
        val (_, undo) = repo.answer(card(), correct = true, now = now)
        assertTrue(held())
        repo.undo(undo)
        assertFalse(held())
    }

    @Test
    fun `a bare wrong holds the reading until a bare right, as #1117 decided`() {
        reviewCard(60.0, daysAgo = 1)
        assertFalse(held())
        assertFalse(storyShowsCat())
        repo.answer(card(), correct = false, now = now, bare = true)
        assertTrue(held())
        assertTrue(storyShowsCat())
        // A Right with the reading shown doesn't free it; a bare one does.
        repo.answer(card(), correct = true, now = now + 60_000)
        assertTrue(held())
        repo.answer(card(), correct = true, now = now + 120_000, bare = true)
        assertFalse(held())
    }

    @Test
    fun `after a bare wrong, reading the word back across known lets the story hide it again`() {
        // Just known (43), so the miss takes it under (29; #2048 takes a third off, not all of it).
        reviewCard(10.0, daysAgo = 1)
        repo.answer(card(), correct = false, now = now, bare = true)
        assertTrue(held())
        // Relearning ends with an answer; reads only count once it's a review card again.
        var at = now
        while (card().state != CardState.REVIEW) {
            at = maxOf(at + 60_000, card().dueAt)
            repo.answer(card(), correct = true, now = at)
        }
        assertTrue(held())
        assertTrue(mastery() < MasteryRules.HIDE_AT)
        var reads = 0
        while (mastery() < MasteryRules.HIDE_AT) {
            assertTrue(held())
            at = maxOf(at + day, card().dueAt)
            repo.finishChapter(fixture.saved("alpha/one"), at, emptySet(), emptySet())
            assertTrue("still under known after $reads reads", ++reads < 40)
        }
        // A held card isn't credited as a review (#1881), so those were reads, and the one across known let it go.
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `an overdue card brings the reading back in stories until a bare right`() {
        // #2021: 痛い, mastered, a whole study day overdue, was bare in Spring Next Door 3 though the learner couldn't read it.
        reviewCard(60.0, daysAgo = 40)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now - 3 * day} WHERE word_id = $cat AND direction = 0")
        assertFalse(storyShowsCat())
        repo.dashboard(now)
        assertTrue(held())
        assertTrue(storyShowsCat())
        // A Right with the reading shown keeps it; a bare one lets it go.
        repo.answer(card(), correct = true, now = now)
        assertTrue(held())
        assertTrue(storyShowsCat())
        repo.answer(card(), correct = true, now = card().dueAt + 3_600_000L, bare = true)
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `a card due yesterday or a suspended one doesn't bring the reading back`() {
        reviewCard(60.0, daysAgo = 40)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now - day} WHERE word_id = $cat AND direction = 0")
        repo.dashboard(now)
        assertFalse(held())
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now - 3 * day}, suspended = 1 WHERE word_id = $cat AND direction = 0")
        repo.dashboard(now)
        assertFalse(held())
    }

    @Test
    fun `an overdue reading comes back without Home, as opening a chapter brings it back`() {
        reviewCard(60.0, daysAgo = 40)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now - 3 * day} WHERE word_id = $cat AND direction = 0")
        repo.holdLapsed(now)
        assertTrue(storyShowsCat())
    }

    @Test
    fun `a wrong with the reading shown brings it back too`() {
        reviewCard(60.0, daysAgo = 1)
        assertFalse(storyShowsCat())
        repo.answer(card(), correct = false, now = now)
        assertTrue(storyShowsCat())
    }

    @Test
    fun `a right with the reading shown past known changes nothing`() {
        reviewCard(60.0, daysAgo = 1)
        repo.answer(card(), correct = true, now = now)
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `a word you say you know isn't held`() {
        shownRightAcross()
        repo.knowStartedWord(cat, now + day)
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `an imported word isn't held`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        store.writableDatabase.execSQL("UPDATE card SET reading_held = 1 WHERE word_id = $cat")
        repo.importMastery(mapOf(cat to 50), now + day)
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `a word the reading level fills in isn't held`() {
        repo.setReadLevel(5, now)
        assertFalse(held())
        assertTrue(mastery() >= MasteryRules.HIDE_AT)
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `an english to japanese right lets the story hide it, and undoing it holds it again`() {
        // #1415: the English → Japanese card unlocks at 40 and comes the next day, a whole interval before the
        // Japanese → English card's bare test, so with only that to free it no reading faded in three weeks.
        shownRightAcross()
        val (_, undo) = repo.answer(production(), correct = true, now = now + day)
        assertFalse(held())
        assertNull(card().heldAt)
        assertFalse(storyShowsCat())

        repo.undo(undo)
        assertTrue(held())
        assertTrue(storyShowsCat())
    }

    @Test
    fun `an english to japanese right answers the japanese to english card too, outside the answer counts, and undo takes it all back`() {
        // #1820: both cards climbed their own ladders, so a word known both ways came up about twice as often.
        reviewCard(10.0, daysAgo = 2)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now + 8 * day} WHERE word_id = $cat AND direction = 0")
        val before = card()
        val masteryBefore = mastery()
        val production = production()
        val answers = store.answersPerDay(0).values.sum()
        val (right, undo) = repo.answer(production, correct = true, now = now)
        // A new card whose word a story started goes straight to review, from half the other card's stability.
        assertEquals(CardState.REVIEW, right.card.state)
        assertEquals(5.0, right.card.stability!!, 1e-9)
        assertTrue(card().stability!! > 10.0)
        assertTrue(card().dueAt > before.dueAt)
        assertTrue(mastery() > masteryBefore)
        assertEquals(mastery(), right.progress.mastery)
        assertEquals("only the English → Japanese answer is counted", answers + 1, store.answersPerDay(0).values.sum())

        repo.undo(undo)
        assertEquals(before, card())
        assertEquals(masteryBefore, mastery())
        assertEquals(answers, store.answersPerDay(0).values.sum())
        assertEquals(0, store.count("SELECT COUNT(*) FROM review_log WHERE kind = ${ca.danielpower.jstudy.core.LogKind.PRODUCED.value}"))
        assertEquals(CardState.NEW, store.cards("id = ${production.id}", emptyArray(), "id").single().state)
    }

    @Test
    fun `an english to japanese wrong keeps it held`() {
        shownRightAcross()
        repo.answer(production(), correct = false, now = now + day)
        assertTrue(held())
        assertTrue(storyShowsCat())
    }

    @Test
    fun `an english to japanese wrong leaves the reading hidden and brings the japanese to english card due tomorrow`() {
        // #1751: a miss there doesn't prove the word can't be read, so recognition is tested again at the next rollover.
        reviewCard(60.0, daysAgo = 1)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now + 30 * day} WHERE word_id = $cat AND direction = 0")
        val before = mastery()
        val tomorrow = repo.endOfToday(now)
        val (_, undo) = repo.answer(production(), correct = false, now = now)
        assertEquals(before, mastery())
        assertFalse(held())
        assertFalse(storyShowsCat())
        assertEquals(tomorrow, card().dueAt)
        // Undo puts its old day back; a second miss that day moves nothing more.
        repo.undo(undo)
        assertEquals(now + 30 * day, card().dueAt)
        repo.answer(production(), correct = false, now = now)
        repo.answer(store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.PRODUCTION.value.toString()), "id").first(), correct = false, now = now + 60_000)
        assertEquals(tomorrow, card().dueAt)

        // Missed there the next morning, the reading comes back as with any miss.
        repo.answer(card(), correct = false, now = tomorrow + 5 * 3_600_000L, bare = true)
        // Mastered, it stays known after the miss (#2048), so the miss holds the reading.
        assertTrue(mastery() >= MasteryRules.HIDE_AT)
        assertTrue(held())
        assertTrue(storyShowsCat())
    }

    @Test
    fun `after study more, an english to japanese wrong never brings the retest into today's queue`() {
        reviewCard(60.0, daysAgo = 1)
        store.writableDatabase.execSQL("UPDATE card SET due_at = ${now + 30 * day} WHERE word_id = $cat AND direction = 0")
        val production = production()
        repo.studyMore(now)
        val due = repo.cardsDue(now)
        repo.answer(production, correct = false, now = now)
        // The English → Japanese card itself waits for its learning step; the Japanese → English card isn't due today.
        assertTrue(store.card(production.id)!!.dueAt > now)
        assertEquals(due - 1, repo.cardsDue(now))
        assertTrue(card().dueAt >= repo.endOfToday(now) + day)
    }

    @Test
    fun `a hold lets go 4 days after it was set, once home shows`() {
        shownRightAcross()
        repo.dashboard(now + Reviewer.HOLD_MILLIS - 60_000)
        assertTrue(held())
        assertTrue(storyShowsCat())
        repo.dashboard(now + Reviewer.HOLD_MILLIS)
        assertFalse(held())
        assertFalse(storyShowsCat())
    }

    @Test
    fun `a held word's card comes due for its bare test within 3 days, and the backstop still frees it if skipped`() {
        shownRightAcross()
        assertTrue(card().dueAt <= repo.clock().startOf(repo.clock().dayOf(now) + Reviewer.HOLD_TEST_DAYS))
        // Its bare test left unanswered, the backstop lets it go all the same (#1820).
        repo.dashboard(now + Reviewer.HOLD_MILLIS)
        assertFalse(held())
    }

    @Test
    fun `a bare wrong holds it from the miss, not from the first hold`() {
        shownRightAcross()
        val miss = now + 5 * day
        repo.answer(card(), correct = false, now = miss, bare = true)
        assertTrue(held())
        repo.dashboard(now + Reviewer.HOLD_MILLIS)
        assertTrue(held())
        repo.dashboard(miss + Reviewer.HOLD_MILLIS)
        assertFalse(held())
    }
}
