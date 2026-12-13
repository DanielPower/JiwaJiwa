package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun `a pin past the senses falls back to the first, and a word with no senses shows nothing`() {
        assertEquals(0, StoryGloss(unten, pinnedSense = 7).sense)
        assertEquals("", StoryGloss(emptyList()).brief())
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

    /** いつも, as the dictionary has it: sense 2's info says it goes with a negative verb. */
    private val itsumo = listOf(listOf("always", "all the time", "at all times"), listOf("never"), listOf("usual", "regular", "habitual", "customary"))
    private val itsumoInfo = listOf(null, "with neg. verb", null)

    @Test
    fun `the pane says after a sense's glosses when its dictionary info says it goes with a negative`() {
        val gloss = StoryGloss(itsumo, note = SenseNotes.Note(0, listOf("always"), null), infos = itsumoInfo)
        assertEquals(
            listOf(0 to listOf("always", "all the time", "at all times"), 1 to listOf("never (with a negative verb)"), 2 to listOf("usual", "regular", "habitual", "customary")),
            gloss.paneLines(),
        )
        // The card and the word's page are as before: the page shows the info on its own line.
        assertEquals("always", gloss.brief())
        assertEquals(listOf("never"), gloss.glosses(1))
        // In plain words, whichever spelling the dictionary uses: a verb, else a sentence.
        assertEquals(listOf("by no means (with a negative sentence)"), StoryGloss(listOf(listOf("by no means")), infos = listOf("colloquial; in a negative sentence")).paneGlosses(0))
        assertEquals(listOf("I wish that", "I hope that (with a negative sentence)"), StoryGloss(listOf(listOf("I wish that", "I hope that")), infos = listOf("with a negative")).paneGlosses(0))
        assertEquals(listOf("rarely (with a negative verb)"), StoryGloss(listOf(listOf("rarely")), infos = listOf("with negative verb")).paneGlosses(0))
        // Not where every gloss already says it's negative: 全然, もはや, 一切 and a gloss with the dictionary's note in it.
        assertEquals(listOf("(not) at all", "(not) in the slightest"), StoryGloss(listOf(listOf("(not) at all", "(not) in the slightest")), infos = listOf("with neg. sentence")).paneGlosses(0))
        assertEquals(listOf("no longer", "not any more"), StoryGloss(listOf(listOf("no longer", "not any more")), infos = listOf("with negative verb")).paneGlosses(0))
        assertEquals(listOf("absolutely (not)", "(none) whatsoever"), StoryGloss(listOf(listOf("absolutely (not)", "(none) whatsoever")), infos = listOf("with neg. verb")).paneGlosses(0))
        assertEquals(listOf("not in the least (with neg. verb)"), StoryGloss(listOf(listOf("not in the least (with neg. verb)")), infos = listOf("with neg. verb")).paneGlosses(0))
        // A sense with one gloss that isn't negative still gets it: 遂に's "in the end; after all; never (happened)".
        assertEquals(listOf("in the end", "never (happened) (with a negative verb)"), StoryGloss(listOf(listOf("in the end", "never (happened)")), infos = listOf("with neg. verb")).paneGlosses(0))
        assertEquals(listOf("usually"), StoryGloss(listOf(listOf("usually")), infos = listOf("colloquial")).paneGlosses(0))
    }

    @Test
    fun `a plain wording that replaces its glosses leaves a description out of the pane`() {
        // ライブハウス (#1959): the dictionary's description led the pane, though the card said "live music club".
        val livehouse = StoryGloss(listOf(listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")), note = SenseNotes.byWord[1138290L])
        assertEquals(listOf(null to listOf("live music club")), livehouse.paneLines())
        assertEquals("live music club", livehouse.brief())
    }

    @Test
    fun `the pane drops a gloss that only brackets a word of the wording before it`() {
        // 上手 (#1970): "good (at)" said again what the note's "good at" says; 隣's "next (to)" after "next to" likewise.
        val jouzu = StoryGloss(listOf(listOf("skillful", "skilled", "proficient", "good (at)", "adept", "clever"), listOf("flattery")), note = SenseNotes.byWord[1353320L])
        assertEquals(listOf("good at", "skillful", "skilled", "proficient", "adept", "clever"), jouzu.paneGlosses(0))
        val tonari = StoryGloss(listOf(listOf("next (to)", "adjoining", "adjacent")), note = SenseNotes.Note(0, listOf("next (to)"), null, "next to"))
        assertEquals(listOf("next to", "adjoining", "adjacent"), tonari.paneGlosses(0))
        // さあ: "come (on)" goes, as it says "come on" again; "come now" and "come along" share only "come" with it and stay.
        val come = StoryGloss(listOf(listOf("come (on)", "come now", "come along")), note = SenseNotes.Note(0, listOf("come (on)"), null, "come on"))
        assertEquals(listOf("come on", "come now", "come along"), come.paneGlosses(0))
    }
}
