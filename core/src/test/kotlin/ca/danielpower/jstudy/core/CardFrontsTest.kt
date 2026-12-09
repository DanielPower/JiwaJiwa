package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** An English → Japanese card is asked by its English alone, so two cards that ask the same can't be told apart. */
class CardFrontsTest {
    @Test
    fun `no two foundation cards ask the same English`() {
        val tools = BundledStories.tools()
        val words = tools.catalog.chapters
            .filter { it.first.kind == StoryKind.FOUNDATION }
            .flatMap { tools.text.getValue(it.second.story.id).flatten() }
            .filter { it.counts }
            .mapNotNull { w -> w.wordId?.let { it to w.lemma } }
            .distinctBy { it.first }
        val shared = words.groupBy { tools.cardQuestion(it.first) }
            .filterValues { it.size > 1 }
            .map { (front, cards) -> "$front: " + cards.joinToString { "${it.second} ${it.first}" } }
        assertEquals("", shared.joinToString("\n"), "foundation cards sharing an English front (see SenseNotes)")
    }
}
