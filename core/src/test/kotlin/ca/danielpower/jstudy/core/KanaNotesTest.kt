package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class KanaNotesTest {
    private fun word(surface: String, reading: String = surface, particles: List<Int> = emptyList()) =
        ReadingWord(surface, surface, reading, WordKind.WORD, null, emptyList(), listOf(Ruby(surface, null)), particles = particles)

    private val topic = word("は", particles = listOf(0))
    private val chapter = listOf(
        listOf(word("日本", "にほん"), word("だ")),
        listOf(word("私"), topic, word("行っ", "いっ"), word("た")),
        listOf(word("はい"), word("ちょっと")),
    )
    private val learning = KanaState(KanaKnown.NONE, emptyMap()).unclear

    @Test
    fun `each note shows where its kana first comes`() {
        val notes = KanaNotes.pick(chapter, learning, emptyMap(), "a/one")
        assertEquals(
            listOf(
                KanaNoteAt(KanaNote.WA, 1, "は is ha; as a particle it's said wa."),
                KanaNoteAt(KanaNote.SMALL_TSU, 1, "A small っ doubles the next sound: 行った is itta."),
                KanaNoteAt(KanaNote.CHI, 2, "In the た row, ち is said chi."),
            ),
            notes,
        )
    }

    @Test
    fun `a later chapter doesn't repeat a note, but the chapter that showed it keeps it`() {
        val shown = KanaNotes.parse(KanaNotes.format(mapOf("wa" to "a/one", "small-tsu" to "a/one", "chi" to "a/one")))
        assertTrue(KanaNotes.pick(chapter, learning, shown, "a/two").isEmpty())
        assertEquals(3, KanaNotes.pick(chapter, learning, shown, "a/one").size)
    }

    @Test
    fun `someone who reads hiragana, or has the kana clear, sees none`() {
        val hiragana = KanaState(KanaKnown.HIRAGANA, emptyMap())
        assertTrue(KanaNotes.pick(chapter, hiragana.unclear, emptyMap(), "a/one").isEmpty())
        assertTrue(KanaNotes.pick(chapter, learning - setOf("は", "っ", "ち"), emptyMap(), "a/one").isEmpty())
    }

    @Test
    fun `は that isn't a particle gets no note`() {
        assertTrue(KanaNotes.pick(listOf(listOf(word("はい"))), learning, emptyMap(), "a/one").isEmpty())
    }

    @Test
    fun `a chapter's own note on small っ stands in for it and still counts as shown`() {
        val own = listOf("A small っ doubles the sound after it: あっち is said acchi.")
        val small = KanaNotes.pick(chapter, learning, emptyMap(), "a/one", own).single { it.note == KanaNote.SMALL_TSU }
        assertNull(small.text)
    }

    @Test
    fun `chapters read before the notes came in count as having shown them`() {
        val shown = KanaNotes.shownBefore(sequenceOf(Triple("a/zero", listOf(listOf(word("あっち"))), emptyList()), Triple("a/one", chapter, emptyList())), learning)
        assertEquals(mapOf("small-tsu" to "a/zero", "chi" to "a/zero", "wa" to "a/one"), shown)
        assertTrue(KanaNotes.pick(chapter, learning, shown, "a/two").isEmpty())
    }

    @Test
    fun `を and katakana get their own wording`() {
        val notes = KanaNotes.pick(listOf(listOf(word("シャツ", "しゃつ"), word("を"))), learning, emptyMap(), "a/one")
        assertEquals(
            listOf("In the サ row, シ is said shi.", "In the タ row, ツ is said tsu.", "を is said o, like お. It's only used as a particle."),
            notes.map { it.text },
        )
    }

    private fun chapter(id: String, vararg words: ReadingWord, notes: List<String> = emptyList()) = Triple(id, listOf(words.toList()), notes)

    /** The pass with no early stop: every chapter picked from. */
    private fun fullPass(read: List<Triple<String, List<List<ReadingWord>>, List<String>>>, learning: Set<String>) =
        read.fold(emptyMap<String, String>()) { shown, (id, paragraphs, notes) -> shown + KanaNotes.pick(paragraphs, learning, shown, id, notes).associate { it.note.id to id } }

    /** [read]'s notes as saved, with the ids of the chapters the pass took. */
    private fun pass(read: List<Triple<String, List<List<ReadingWord>>, List<String>>>, learning: Set<String>): Pair<String, List<String>> {
        val taken = mutableListOf<String>()
        val shown = KanaNotes.shownBefore(read.asSequence().onEach { taken += it.first }, learning)
        return KanaNotes.format(shown) to taken
    }

    // Every note, over a few chapters, then more that could only repeat them.
    private val history = listOf(
        chapter("a/one", word("私"), topic, word("シャツ")),
        chapter("a/two", word("はい")),
        chapter("a/three", word("ちょっと"), word("つ"), notes = listOf("A small っ doubles the sound after it.")),
        chapter("a/four", word("駅"), word("へ", particles = listOf(0)), word("を")),
        chapter("a/five", word("して"), topic, word("あっち")),
        chapter("a/six", word("つち"), word("を")),
    )

    @Test
    fun `the pass stops once every note has shown, and saves what reading every chapter would`() {
        val (saved, taken) = pass(history, learning)
        assertEquals(KanaNotes.format(fullPass(history, learning)), saved)
        assertEquals(KanaNote.entries.size, KanaNotes.parse(saved).size)
        assertEquals(listOf("a/one", "a/two", "a/three", "a/four"), taken)
    }

    @Test
    fun `with a note still to come, the pass reads every chapter and saves the same`() {
        val some = history.take(3)
        val (saved, taken) = pass(some, learning)
        assertEquals(KanaNotes.format(fullPass(some, learning)), saved)
        assertEquals(setOf("wa", "shi", "tsu", "chi", "small-tsu"), KanaNotes.parse(saved).keys)
        assertEquals(some.map { it.first }, taken)
    }

    @Test
    fun `only notes for kana still being learned are waited for`() {
        val katakana = KanaState(KanaKnown.HIRAGANA, emptyMap()).unclear
        val (saved, taken) = pass(history, katakana)
        assertEquals(KanaNotes.format(fullPass(history, katakana)), saved)
        assertEquals(history.map { it.first }, taken)
        assertEquals("" to emptyList<String>(), pass(history, KanaState(KanaKnown.BOTH, emptyMap()).unclear))
    }
}
