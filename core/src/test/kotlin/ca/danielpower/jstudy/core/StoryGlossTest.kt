package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Every screen's meaning for a word comes from [StoryGloss] (#808), so each family of screens
 * shows the sense a chapter pins and the gloss it pins: 運転 is "driving", not "operation".
 */
class StoryGlossTest {
    // 運転, sense 2 pinned (index 1).
    private val unten = listOf(
        listOf("operation (of a machine)", "running", "working"),
        listOf("driving (a vehicle)"),
        listOf("use (of capital, funds, etc.)", "management", "investment"),
    )

    // 浴びる, its first sense's first gloss pinned with its notes; then one pinned past the first gloss.
    private val abiru = listOf(
        listOf("to dash over oneself (e.g. water)", "to take (e.g. shower)", "to bask in (e.g. the sun)"),
        listOf("to suffer (e.g. an attack)", "to be showered with"),
    )

    @Test
    fun `cards and the end page show the pinned sense's brief`() {
        assertEquals("driving", StoryGloss(unten, pinnedSense = 1).brief())
        assertEquals("driving (a vehicle)", StoryGloss(unten, pinnedSense = 1).brief(keepNotes = true))
        assertEquals("operation; running; working", StoryGloss(unten).brief())
    }

    @Test
    fun `cards and the end page show a pinned gloss as pinned, both ways`() {
        val pinned = StoryGloss(abiru, pinnedSense = 0, pin = "to take (e.g. shower)")
        assertEquals("to take (e.g. shower)", pinned.brief())
        assertEquals("to take (e.g. shower)", pinned.brief(keepNotes = true))
    }

    @Test
    fun `the word's page and the pane lead the pinned sense with its pinned gloss`() {
        val pinned = StoryGloss(abiru, pinnedSense = 0, pin = "to take")
        assertEquals(listOf("to take (e.g. shower)", "to dash over oneself (e.g. water)", "to bask in (e.g. the sun)"), pinned.glosses(0))
        assertEquals(abiru[1], pinned.glosses(1))
        assertEquals(abiru[0], StoryGloss(abiru).glosses(0))
    }

    @Test
    fun `a pair's card English shows on cards, while the page and the pane keep the dictionary's senses`() {
        // 起こす, sense 2: "to wake; to wake up", which 起きる answers too (#544).
        val okosu = listOf(listOf("to raise", "to raise up"), listOf("to wake", "to wake up", "to waken"))
        val card = StoryGloss(okosu, pinnedSense = 1, pin = "to wake (someone) up")
        assertEquals("to wake (someone) up", card.brief(keepNotes = true))
        assertEquals("to wake (someone) up", card.brief())
        assertEquals(okosu[1], card.glosses(1))
        assertEquals(okosu[1], card.paneGlosses(1))
    }

    @Test
    fun `the pane leads with the story's sense, unnumbered, and keeps the page's numbers`() {
        assertEquals(listOf(null to 1, 0 to 0, 2 to 2), StoryGloss(unten, pinnedSense = 1).pane())
        assertEquals(listOf(0 to 0, 1 to 1, 2 to 2), StoryGloss(unten).pane())
        assertEquals(listOf(null to 1, 0 to 0), StoryGloss(unten, pinnedSense = 1).pane(limit = 2))
        assertEquals(listOf(null to 0), StoryGloss(listOf(listOf("to eat"))).pane())
    }

    // 足: a line's pin to "paw" (Lost Property Office, The cat; #1025).
    private val ashi = listOf(listOf("foot", "paw", "arm (of an octopus, squid, etc.)"), listOf("leg"), listOf("gait"))

    @Test
    fun `a line pinned to one gloss shows that gloss alone as Here, then the senses whole`() {
        val paw = StoryGloss(ashi, pinnedSense = 0, pin = "paw")
        assertEquals(listOf(null to listOf("paw"), 0 to ashi[0], 1 to ashi[1]), paw.paneLines(alone = true))
        assertEquals(listOf(StoryGloss.PaneMark.Here, StoryGloss.PaneMark.Number(0), StoryGloss.PaneMark.Number(1)),
            paw.paneLines(alone = true).let { lines -> lines.map { (n, _) -> StoryGloss.paneMark(n, lines.size) } })
        // A sense past the first: its sense follows the Here line, numbered, then the rest (#1025 review).
        assertEquals(listOf(null to listOf("to be showered with"), 1 to abiru[1], 0 to abiru[0]),
            StoryGloss(abiru, pinnedSense = 1, pin = "to be showered with").paneLines(alone = true))
        val dekiru = listOf(listOf("to be able to do"), listOf("to be good at"), listOf("to come into existence"), listOf("to be made", "to be formed"), listOf("to be finished", "to be ready"))
        val ready = StoryGloss(dekiru, pinnedSense = 4, pin = "to be ready").paneLines(alone = true)
        assertEquals(listOf(null to listOf("to be ready"), 4 to dekiru[4], 0 to dekiru[0]), ready)
        assertEquals(listOf(StoryGloss.PaneMark.Here, StoryGloss.PaneMark.Number(4), StoryGloss.PaneMark.Number(0)),
            ready.mapIndexed { n, (i, _) -> StoryGloss.paneMark(i, ready.size, first = n == 0) })
        // A word with one sense: the gloss alone, then its sense whole and unnumbered, with no second Here.
        val one = StoryGloss(listOf(listOf("foot", "paw")), pinnedSense = 0, pin = "paw").paneLines(alone = true)
        assertEquals(listOf(null to listOf("paw"), null to listOf("foot", "paw")), one)
        assertEquals(listOf(StoryGloss.PaneMark.Here, StoryGloss.PaneMark.None), one.mapIndexed { n, (i, _) -> StoryGloss.paneMark(i, one.size, first = n == 0) })
        // The word's page and the card keep the whole sense, the pinned gloss first.
        assertEquals(listOf("paw", "foot", "arm (of an octopus, squid, etc.)"), paw.glosses(0))
        assertEquals("paw", paw.brief())
    }

    @Test
    fun `a sense pin with no gloss of its own, or a chapter's or a repair's pin, shows its sense whole`() {
        // A line's pin to a sense's number: nothing pinned within it, so the whole sense, as before.
        assertEquals(listOf(null to unten[1], 0 to unten[0], 2 to unten[2]), StoryGloss(unten, pinnedSense = 1).paneLines(alone = true))
        assertEquals(listOf(0 to ashi[0], 1 to ashi[1], 2 to ashi[2]), StoryGloss(ashi, pinnedSense = 0).paneLines(alone = true))
        // Not a line's own: the pinned gloss leads its whole sense.
        assertEquals(listOf(0 to listOf("paw", "foot", "arm (of an octopus, squid, etc.)"), 1 to ashi[1], 2 to ashi[2]),
            StoryGloss(ashi, pinnedSense = 0, pin = "paw").paneLines())
    }

    @Test
    fun `a Dictionary or kanji page row leads with the story's sense once a chapter you've read has the word`() {
        val first = "operation (of a machine); running; working"
        assertEquals("driving (a vehicle)" to first, StoryGloss(unten, pinnedSense = 1).row(met = true))
        assertEquals(first to null, StoryGloss(unten, pinnedSense = 1).row(met = false))
        assertEquals(first to null, StoryGloss(unten).row(met = true))
        // A gloss pinned past the first leads its sense, with no "also" for the same sense.
        assertEquals(
            "to take (e.g. shower); to dash over oneself (e.g. water); to bask in (e.g. the sun)" to null,
            StoryGloss(abiru, pinnedSense = 0, pin = "to take (e.g. shower)").row(met = true),
        )
    }

    @Test
    fun `a kana lesson's example word, not met yet, says its core meaning, not a pin`() {
        assertEquals("operation (of a machine)", StoryGloss(unten, pinnedSense = 1).unmet())
        assertEquals("to dash over oneself (e.g. water)", StoryGloss(abiru, pinnedSense = 0, pin = "to take").unmet())
    }

    @Test
    fun `a pin past the senses falls back to the first, and a word with no senses shows nothing`() {
        assertEquals(0, StoryGloss(unten, pinnedSense = 7).sense)
        assertEquals("", StoryGloss(emptyList()).brief())
        assertNull(StoryGloss(emptyList()).unmet())
        assertEquals(emptyList(), StoryGloss(emptyList()).pane())
    }

    /** 狐 and 寿司, as the dictionary has them (#1785). */
    private val fox = listOf(listOf("fox (esp. the red fox, Vulpes vulpes)"), listOf("fox (i.e. a sly person)"))
    private val sushi = listOf(listOf("sushi", "range of dishes made with vinegared rice combined with fish, vegetables, egg, etc."))

    @Test
    fun `cards, the pane and Dictionary rows show no Latin name or long definition, and the word's page keeps them`() {
        val gloss = StoryGloss(fox)
        assertEquals("fox", gloss.brief())
        assertEquals("fox", gloss.brief(keepNotes = true))
        assertEquals(listOf(0 to listOf("fox"), 1 to listOf("fox (i.e. a sly person)")), gloss.paneLines())
        assertEquals("fox" to null, gloss.row(met = false))
        assertEquals("fox", gloss.unmet())
        assertEquals(listOf("fox (esp. the red fox, Vulpes vulpes)"), gloss.glosses(0))
        val rice = StoryGloss(sushi)
        assertEquals("sushi", rice.brief(keepNotes = true))
        assertEquals(listOf("sushi"), rice.paneGlosses(0))
        assertEquals("sushi" to null, rice.row(met = true))
        assertEquals(sushi[0], rice.glosses(0))
    }

    @Test
    fun `a pin keeps matching the dictionary's gloss, and shows without its Latin name`() {
        val pinned = StoryGloss(fox, pinnedSense = 0, pin = "fox (esp. the red fox, Vulpes vulpes)")
        assertEquals("fox", pinned.brief(keepNotes = true))
        assertEquals(listOf("fox"), pinned.paneLines(alone = true).first().second)
        assertEquals("fox", StoryGloss(fox, pinnedSense = 0, pin = "fox").brief())
    }
}
