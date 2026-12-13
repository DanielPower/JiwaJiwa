package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * One entry can be spelled two ways that mean different senses (速い "fast" and 早い "early" are one JMdict entry,
 * #1583), and a card keeps the spelling it was first met in. The stories pin such a spelling's sense line by line,
 * so a card first met in it must ask that sense, not the card pin meant for the entry's own spelling.
 */
class MetSenseTest {
    private val tools by lazy { BundledStories.tools() }

    @Test
    fun `a card first met in either spelling of a split entry asks that spelling's sense`() {
        val chapters = tools.catalog.chapters.filter { !it.first.prologue }.map { it.second.story.id to tools.text.getValue(it.second.story.id) }
        val display = HashMap<Long, String?>()
        fun own(id: Long) = display.getOrPut(id) { tools.lexicon.display(id) }
        // Each other kanji spelling whose lines pin a sense the entry's cards don't ask, with the senses they pin.
        val split = HashMap<Long, MutableMap<String, MutableSet<Int>>>()
        for ((_, text) in chapters) for (w in text.flatten()) {
            val id = w.wordId ?: continue
            val sense = w.sense ?: continue
            if (!w.linePin || w.kind != WordKind.WORD || sense == tools.cardSense(id)) continue
            if (MetWord.otherSpelling(w.lemma, own(id) ?: continue)) split.getOrPut(id) { HashMap() }.getOrPut(w.lemma) { HashSet() }.add(sense)
        }
        val wrong = chapters.flatMap { (page, text) ->
            MetWord.firstIn(text, ::own).filterKeys { it in split }.mapNotNull { (id, met) ->
                val means = split.getValue(id)[met.spelling] ?: setOf(tools.cardSense(id))
                val asks = tools.metSense(id, met)
                if (asks in means) null else "$page: ${met.spelling} ($id) first met here asks sense ${asks + 1}, not ${means.joinToString(" or ") { "${it + 1}" }}"
            }
        }
        assertEquals("", wrong.joinToString("\n"), "cards that would ask another spelling's sense (pin each line of the spelling)")
        // 早い's entry is one: 速い always means "fast".
        assertEquals<Set<Int>?>(setOf(0), split[1404975L]?.get("速い"))
    }
    @Test
    fun `できる first met as 友達、できた？ shows "to make (a friend)" there, and its card still asks "can"`() {
        // The fireworks photo's 「友達、できた？」 is the path's first できる (#2010); a repair gives that line its sense,
        // and the card keeps the stories' pin, as もう first met in もう一回 stays "already", though the entry is
        // shown 出来る and the stories write it in kana.
        val text = tools.text.getValue("fireworks-photo/fireworks-photo")
        val dekiru = text.flatten().first { it.lemma == "できる" }
        assertEquals("to make (a friend)", dekiru.gloss)
        val id = dekiru.wordId!!
        val met = MetWord.firstIn(text) { tools.lexicon.display(it) }.getValue(id)
        assertEquals(0, tools.cardSense(id))
        assertEquals(0, tools.metSense(id, met))
    }
}
