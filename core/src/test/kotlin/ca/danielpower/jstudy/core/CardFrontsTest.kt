package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.sql.DriverManager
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
     * Two cards nearly ask the same when one's question leads with a gloss the other's has too,
     * notes aside, and neither has a note to tell them apart (#1580: 細い "thin; narrow" and
     * 狭い "narrow"). A note is the dictionary's, a [SenseNotes] one or a pin's.
     */
    @Test
    fun `no foundation card leads with a gloss another asks, unless a note tells them apart`() {
        val fronts = words.map { (id, lemma) -> Triple(id, lemma, tools.cardQuestion(id)) }
        val near = fronts.flatMapIndexed { i, a -> fronts.drop(i + 1).map { b -> a to b } }.filter { (a, b) ->
            val (ga, gb) = listOf(a, b).map { f -> f.third.split("; ").map(Gloss::plain) }
            (ga.first() in gb || gb.first() in ga) && listOf(a, b).none { Gloss.plain(it.third) != it.third }
        }.filter { (a, b) -> setOf(a.first, b.first) !in alike }
            .map { (a, b) -> "${a.second} ${a.first} \"${a.third}\" / ${b.second} ${b.first} \"${b.third}\"" }
        assertEquals("", near.joinToString("\n"), "foundation cards whose questions overlap, with no note (see SenseNotes)")
    }

    /** Pairs judged fine as they are (#1566): the other glosses, or the grammar, tell them apart. */
    private val alike: Set<Set<Long>> = setOf(
        setOf(1407460L, 1415870L), // 多い / たくさん: an adjective and an adverb
        setOf(1293990L, 1342540L), // 最初 / 初め: both right in most lines
        setOf(1343100L, 1355850L), // 所 / 場所: both right for "place" (#2033)
        setOf(1330290L, 1044070L), // 授業 / クラス
        // #1580: the second leads with a clear meaning of its own.
        setOf(1577100L, 1009330L), // 何 / どんな
        setOf(1404975L, 2015610L), // 早い / もうすぐ
    )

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

    /** Whether [text], or a bracketed note in it, gives a Latin name ([Gloss.latinName]): "cat (Felis catus)". */
    private fun latin(text: String): Boolean =
        Gloss.latinName(text) || Regex("""\(([^()]*(?:\([^()]*\)[^()]*)*)\)""").findAll(text).any { Gloss.latinName(it.groupValues[1]) }

    /** A card names a cat, not Felis catus (#1785): both sides, for every word any chapter has, warm-ups and library too. */
    @Test
    fun `no story word's card shows a Latin name`() {
        val ids = tools.catalog.chapters.flatMap { tools.text.getValue(it.second.story.id).flatten() }.mapNotNull { it.wordId }.toSortedSet()
        val named = ids.flatMap { id ->
            val gloss = tools.cardGloss(id)
            listOf(gloss.brief(keepNotes = true), gloss.brief()).filter(::latin).map { "$id: $it" }
        }.distinct()
        assertEquals("", named.joinToString("\n"), "card sides with a Latin name (see Gloss.tidy)")
    }

    /** Any word can have a card (a reading level, an import), so none in the dictionary asks with a Latin name in a note. */
    @Test
    fun `no card question in the dictionary has a Latin name in its notes`() {
        tools
        val db = StoryTools.dictionary(File(".."))
        val named = mutableListOf<String>()
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { sql ->
            sql.createStatement().executeQuery("SELECT word_id, gloss FROM sense WHERE ord = 0").use { r ->
                while (r.next()) {
                    val glosses = Json.parseToJsonElement(r.getString(2)).jsonArray.map { it.jsonPrimitive.content }
                    val question = StoryGloss(listOf(glosses)).brief(keepNotes = true)
                    // A gloss that is a Latin name and nothing else stays: a sense is never left empty.
                    if (question != Gloss.withoutLatin(question)) named += "${r.getLong(1)}: $question"
                }
            }
        }
        assertEquals("", named.joinToString("\n"), "card questions with a Latin name in a note (see Gloss.tidy)")
    }
}
