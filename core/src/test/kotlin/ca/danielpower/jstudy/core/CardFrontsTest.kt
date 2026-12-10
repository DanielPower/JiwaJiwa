package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** An English → Japanese card is asked by its English alone, so two cards that ask the same can't be told apart. */
class CardFrontsTest {
    private val tools by lazy { BundledStories.tools() }

    /** Each foundation word's id, with the spelling it's first written in. */
    private val words by lazy {
        tools.catalog.chapters
            .filter { it.first.kind == StoryKind.FOUNDATION }
            .flatMap { tools.text.getValue(it.second.story.id).flatten() }
            .filter { it.counts }
            .mapNotNull { w -> w.wordId?.let { it to w.lemma } }
            .distinctBy { it.first }
    }

    @Test
    fun `no two foundation cards ask the same English`() {
        val shared = words.groupBy { tools.cardQuestion(it.first) }
            .filterValues { it.size > 1 }
            .map { (front, cards) -> "$front: " + cards.joinToString { "${it.second} ${it.first}" } }
        assertEquals("", shared.joinToString("\n"), "foundation cards sharing an English front (see SenseNotes)")
    }

    /**
     * A card asks by its sense's first gloss, as the stories teach it, unless a chapter pins another or
     * the first is a description (#1567: 来る asked "to arrive", 着く's meaning, as its first had a long note).
     */
    @Test
    fun `every card question leads with its sense's first gloss`() {
        val ids = tools.catalog.chapters.filter { !it.first.prologue }
            .flatMap { tools.text.getValue(it.second.story.id).flatten() }
            .filter { it.counts }.mapNotNull { it.wordId }.toSortedSet()
        val stray = ids.mapNotNull { id ->
            val card = tools.cardGloss(id)
            val sense = card.sense ?: return@mapNotNull null
            if (card.pin != null || card.shownNote != null) return@mapNotNull null
            val first = card.senses[sense].first().trim()
            val question = card.brief(keepNotes = true)
            val leads = question.startsWith(first) || question.startsWith(Gloss.plain(first))
            if (leads || Gloss.plain(first).length > Gloss.LONG_CHARS) null else "$id: $question, not $first"
        }
        assertEquals("", stray.joinToString("\n"), "card questions that skip their sense's first gloss")
    }

    /** A Japanese → English card shows the word alone once its furigana fades (#1546: 家 is いえ and うち). */
    @Test
    fun `foundation cards written with the same kanji each have a note`() {
        val bare = words.filter { (_, lemma) -> lemma.any(Kanjis::isKanji) }
            .groupBy({ it.second }, { it.first })
            .filterValues { ids -> ids.size > 1 && ids.none { tools.cardQuestion(it).startsWith("counter for") } }
            .filterValues { ids -> ids.any { it !in SenseNotes.byWord } }
        assertEquals(emptyMap(), bare, "foundation cards written alike, with nothing to tell them apart (see SenseNotes)")
    }
}
