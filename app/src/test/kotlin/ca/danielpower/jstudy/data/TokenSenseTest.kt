package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Gloss
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.StorySenses
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A use of a word that means another sense than the stories pin (#835): もう in もう一回 is "more", though the
 * stories pin "already". Its pane leads with "more", and a chapter's end page lists もう as the chapter first
 * used it. A plain もう keeps the pin. The repair's gloss goes with its sense (#861): 友達ができた is
 * "to make (a friend)", not its sense's "to come into existence; to form".
 */
class TokenSenseTest {
    private val already = Sense(emptyList(), listOf("already", "yet", "by now", "now", "(not) any more", "(not) any longer"), null)
    private val soon = Sense(emptyList(), listOf("soon", "shortly", "before long", "presently"), null)
    private val more = Sense(emptyList(), listOf("further", "more", "again", "another", "the other"), null)
    private val mou = Word(1012480, null, "もう", true, null, 5, listOf(already, soon, more), storySenseIndex = 0)
    /** The pane's "already" sense, with the note its card has (#1631). */
    private val alreadyNoted = listOf("already; yet; by now (also: more, as in once more)", "now", "(not) any more", "(not) any longer")

    private fun use(sense: Int?, gloss: String? = null) = ReadingWord("もう", "もう", "もう", WordKind.WORD, mou.id, emptyList(), listOf(Ruby("もう", null)), sense = sense, gloss = gloss)
    private val ikkai = ReadingWord("一回", "一回", "いっかい", WordKind.WORD, 1160850, emptyList(), listOf(Ruby("一回", "いっかい")))

    // できる, pinned "to be able to do" as the stories mostly mean it; 友達ができた means sense 3's "to make (a friend)" (#861).
    private val able = Sense(emptyList(), listOf("to be able to do", "to be possible", "to be permitted (to do)"), null)
    private val good = Sense(emptyList(), listOf("to be good at", "to do well", "to be proficient (in)", "to be capable"), null)
    private val form = Sense(emptyList(), listOf("to come into existence", "to form", "to appear", "to come up (of a matter)", "to be born", "to make (a friend)", "to get (a girlfriend, free time, etc.)"), null)
    private val dekiru = Word(1340450, "出来る", "できる", true, null, 5, listOf(able, good, form), storySenseIndex = 0)
    private val tomodachi = ReadingWord("友達", "友達", "ともだち", WordKind.WORD, 1667940, emptyList(), listOf(Ruby("友達", "ともだち")))
    private fun dekita(friend: Boolean) = ReadingWord(
        "できた", "できる", "できた", WordKind.WORD, dekiru.id, listOf("past"), listOf(Ruby("できた", null)),
        sense = if (friend) 2 else null, gloss = if (friend) "to make (a friend)" else null,
    )

    private fun reading(vararg paragraphs: List<ReadingWord>) = StoryReading(
        story = SavedStory(1, "ch1", "Again", "もう一回"),
        paragraphs = paragraphs.toList(),
        words = mapOf(mou.id to mou, dekiru.id to dekiru),
        statuses = emptyMap(),
    )

    /** The word as a chapter's end page lists it, from its first use's sense and gloss. */
    private fun Word.atFirstUse(use: StorySenses.Use?) = meaning(use?.sense, use?.gloss)

    @Test
    fun `もう一回's pane leads with "more", unnumbered`() {
        val r = reading(listOf(use(2), ikkai))
        assertEquals(listOf(null to more.glosses, 0 to alreadyNoted, 1 to soon.glosses), r.paneSenses(mou, use(2)))
    }

    @Test
    fun `a plain もう's pane keeps the pin`() {
        val r = reading(listOf(use(null)))
        assertEquals(listOf(0 to alreadyNoted, 1 to soon.glosses, 2 to more.glosses), r.paneSenses(mou, use(null)))
        assertEquals(listOf(0 to alreadyNoted, 1 to soon.glosses, 2 to more.glosses), r.paneSenses(mou))
    }

    @Test
    fun `the end page lists もう in the sense the chapter first used it`() {
        assertEquals("further; more; again", mou.atFirstUse(reading(listOf(use(2), ikkai), listOf(use(null))).senses[mou.id]).briefGloss())
        // A plain もう's carries its card's note, naming the "more" the path meets first (#1631).
        assertEquals("already; yet; by now (also: more, as in once more)", mou.atFirstUse(reading(listOf(use(null)), listOf(use(2), ikkai)).senses[mou.id]).briefGloss())
    }

    @Test
    fun `もう一回 shows "more", the gloss its repair names, on the end page and first in the pane`() {
        val r = reading(listOf(use(2, "more"), ikkai), listOf(use(null)))
        assertEquals("more", mou.atFirstUse(r.senses[mou.id]).briefGloss())
        assertEquals("more", mou.atFirstUse(r.senses[mou.id]).briefGloss(keepNotes = true))
        assertEquals(listOf(null to listOf("more", "further", "again", "another", "the other"), 0 to alreadyNoted, 1 to soon.glosses), r.paneSenses(mou, use(2, "more")))
    }

    @Test
    fun `友達ができた shows "to make (a friend)" on the end page, in the pane and on its card`() {
        val r = reading(listOf(tomodachi, dekita(friend = true)), listOf(dekita(friend = false)))
        // The end page: the chapter's first できる is 友達ができた.
        assertEquals("to make (a friend)", dekiru.atFirstUse(r.senses[dekiru.id]).briefGloss())
        // The pane leads with that sense, its gloss first, unnumbered.
        val lead = listOf("to make (a friend)", "to come into existence", "to form", "to appear", "to come up (of a matter)", "to be born", "to get (a girlfriend, free time, etc.)")
        assertEquals(listOf(null to lead, 0 to able.glosses, 1 to good.glosses), r.paneSenses(dekiru, dekita(friend = true)))
        // The card, where 友達ができた is the word's first use on the path and no chapter pins it: the story tools write
        // its sense and gloss to senses.json and glosses.json (StorySenses.forCards), and the card and word page read them.
        val card = dekiru.copy(storySenseIndex = 2, storyGloss = "to make (a friend)")
        assertEquals("to make (a friend)", card.briefGloss())
        assertEquals("to make (a friend)", card.briefGloss(keepNotes = true))
        assertEquals(lead, card.pageGlosses(2))
    }

    // 足, which The cat's lines pin to "paw" (#1025).
    private val foot = Sense(emptyList(), listOf("foot", "paw", "arm (of an octopus, squid, etc.)"), null)
    private val leg = Sense(emptyList(), listOf("leg"), null)
    private val gait = Sense(emptyList(), listOf("gait"), null)
    private val ashi = Word(1404630, "足", "あし", false, null, 5, listOf(foot, leg, gait))
    private fun ashiUse(sense: Int?, gloss: String?, linePin: Boolean) =
        ReadingWord("足", "足", "あし", WordKind.WORD, ashi.id, emptyList(), listOf(Ruby("足", "あし")), sense = sense, gloss = gloss, linePin = linePin)

    @Test
    fun `a line's pin to one gloss shows only that gloss in the pane, and the card and word page keep the sense`() {
        val r = reading().copy(words = mapOf(ashi.id to ashi))
        // 足's first sense is "foot; paw" in the pane (SenseNotes, #2033), its octopus arm left out.
        assertEquals(listOf(null to listOf("paw"), 0 to listOf("foot; paw"), 1 to leg.glosses), r.paneSenses(ashi, ashiUse(0, "paw", linePin = true)))
        // A repair's gloss (not a line's) still leads its whole sense.
        assertEquals(listOf(0 to listOf("paw", "foot", "arm (of an octopus, squid, etc.)"), 1 to leg.glosses, 2 to gait.glosses), r.paneSenses(ashi, ashiUse(0, "paw", linePin = false)))
        // A line's pin to a sense's number, with no gloss of its own: the whole sense.
        assertEquals(listOf(null to leg.glosses, 0 to listOf("foot; paw"), 2 to gait.glosses), r.paneSenses(ashi, ashiUse(1, null, linePin = true)))
        // A pin past the first two senses: its sense right under the Here line, numbered (できた "to be finished").
        val finished = Sense(emptyList(), listOf("to be finished", "to be completed", "to be done", "to be ready"), null)
        val dekiru5 = dekiru.copy(senses = listOf(able, good, form, form, finished))
        val use = dekita(friend = false).copy(sense = 4, gloss = "to be finished", linePin = true)
        assertEquals(listOf(null to listOf("to be finished"), 4 to finished.glosses, 0 to able.glosses), r.paneSenses(dekiru5, use))
        // The word page and the card: the dictionary's sense whole, as no line pin reaches them.
        assertEquals(foot.glosses, ashi.pageGlosses(0))
        // With no chapter pin the card takes SenseNotes' "foot; paw"; in the app the stories pin it "foot".
        assertEquals("foot; paw", ashi.briefGloss())
    }

    @Test
    fun `a line's English of its own for a whole form leads the pane, as the car key's 走ってきた, came running`() {
        // The てくる lesson's line (#2118): the pane reads "Here: came running" over 走る's senses, its card "to run".
        val run = Sense(emptyList(), listOf("to run"), null)
        val drive = Sense(emptyList(), listOf("to run (of a vehicle)", "to drive", "to travel", "to move", "to sail"), null)
        val hashiru = Word(1402540, "走る", "はしる", false, null, 5, listOf(run, drive), storySenseIndex = 0)
        val use = ReadingWord(
            "走ってきた", "走る", "はしってきた", WordKind.WORD, hashiru.id, listOf("toward now", "past"), listOf(Ruby("走", "はし"), Ruby("ってきた", null)),
            sense = 0, linePin = true, own = "came running",
        )
        val r = StoryReading(story = SavedStory(1, "ch1", "The car key", "マルが、すぐに走ってきた。"), paragraphs = listOf(listOf(use)), words = mapOf(hashiru.id to hashiru), statuses = emptyMap())
        assertEquals(listOf(null to listOf("came running"), 0 to run.glosses, 1 to drive.glosses), r.paneSenses(hashiru, use))
        assertEquals("to run", hashiru.briefGloss())
        // The end page lists 走る by its first use's sense and gloss, never the line's English.
        assertEquals("to run", hashiru.atFirstUse(r.senses[hashiru.id]).briefGloss())
    }

    @Test
    fun `a word with no repaired use is shown as before`() {
        val r = reading(listOf(dekita(friend = false)), listOf(tomodachi, dekita(friend = true)))
        assertEquals(null, r.senses[dekiru.id])
        assertEquals(Gloss.brief(able.glosses), dekiru.atFirstUse(r.senses[dekiru.id]).briefGloss())
        assertEquals(listOf(0 to able.glosses, 1 to good.glosses, 2 to form.glosses), r.paneSenses(dekiru, dekita(friend = false)))
        assertEquals(form.glosses, dekiru.pageGlosses(2))
    }

    @Test
    fun `a gloss pin gives way to the use's own sense`() {
        val pinned = mou.copy(storyGloss = "already")
        assertEquals("further; more; again", pinned.meaning(2).briefGloss())
        assertEquals("already", pinned.meaning(0).briefGloss())
        assertEquals("already", pinned.meaning(null).briefGloss())
    }
}
