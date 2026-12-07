package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingsTest {
    private val kuru = 1547720L
    private val ato = 1010000L

    private fun kuruAs(surface: String, kanji: String, okurigana: String, conjugation: List<String>) =
        ReadingWord(surface, "来る", kanji + okurigana, WordKind.WORD, kuru, conjugation, listOf(Ruby("来", kanji), Ruby(okurigana, null)))

    private val kuruPlain = kuruAs("来る", "く", "る", emptyList())
    private val konai = kuruAs("来ない", "こ", "ない", listOf("negative"))
    private val kita = kuruAs("来た", "き", "た", listOf("past"))
    private val kite = kuruAs("来て", "き", "て", listOf("te-form"))
    private val atoDe = ReadingWord("後", "後", "あと", WordKind.WORD, ato, emptyList(), listOf(Ruby("後", "あと")))

    private val dictionary = mapOf(
        kuru to listOf(Ruby("来", "く"), Ruby("る", null)),
        ato to listOf(Ruby("後", "あと")),
    )

    private fun shows(word: ReadingWord, met: Set<MetReading> = emptySet(), mastery: Int = 50) =
        Furigana.shows(word, mastery, isNew = false, readings = ReadingsMet(met, dictionary))

    @Test
    fun `a known word's dictionary reading hides its furigana`() {
        assertFalse(shows(kuruPlain))
        assertFalse(shows(atoDe))
    }

    @Test
    fun `a known word keeps furigana over a reading you haven't met`() {
        assertTrue(shows(konai))
        assertTrue(shows(kita))
        assertTrue(shows(kite))
    }

    @Test
    fun `a reading hides once a story has met it`() {
        val met = ReadingsMet.meetIn(listOf(konai, kita))
        assertFalse(shows(konai, met))
        assertFalse(shows(kita, met))
        // き is き in both, so 来て reads as 来た did.
        assertFalse(shows(kite, met))
    }

    @Test
    fun `meeting one word's reading doesn't meet another's`() {
        val met = setOf(MetReading(ato, "来:こ"))
        assertTrue(shows(konai, met))
    }

    @Test
    fun `below known a word shows furigana whatever its reading`() {
        assertTrue(shows(kuruPlain, mastery = 39))
        assertTrue(shows(atoDe, mastery = 39))
    }

    @Test
    fun `a new word and a name always show furigana`() {
        val met = ReadingsMet(ReadingsMet.meetIn(listOf(konai)), dictionary)
        assertTrue(Furigana.shows(konai, 80, isNew = true, readings = met))
        val name = ReadingWord("田中", "田中", "たなか", WordKind.NAME, null, emptyList(), listOf(Ruby("田中", "たなか")))
        assertTrue(Furigana.shows(name, 0, isNew = false, readings = met))
    }

    private fun bare(word: ReadingWord, held: Boolean, mastery: Int = 50) =
        Furigana.shows(word, mastery, isNew = false, readings = ReadingsMet(emptySet(), dictionary), held = held)

    @Test
    fun `a word past known keeps its furigana while its card holds it for a bare test`() {
        assertTrue(bare(kuruPlain, held = true))
        assertTrue(bare(atoDe, held = true, mastery = 80))
        assertFalse(bare(kuruPlain, held = false))
        assertFalse(bare(atoDe, held = false, mastery = 80))
    }

    @Test
    fun `no hold doesn't hide furigana below known or over a reading not met`() {
        assertTrue(bare(kuruPlain, held = false, mastery = 39))
        assertTrue(bare(konai, held = false))
    }

    @Test
    fun `a word written in kana has no reading to wait for`() {
        val kana = ReadingWord("くる", "来る", "くる", WordKind.WORD, kuru, emptyList(), listOf(Ruby("くる", null)))
        assertEquals(bare(kana, held = true), bare(kana, held = false))
    }

    @Test
    fun `a word with no dictionary furigana or another spelling counts as met`() {
        val readings = ReadingsMet(emptySet(), mapOf(kuru to listOf(Ruby("くる", null))))
        assertTrue(readings.has(konai))
        assertTrue(ReadingsMet().has(konai))
    }

    @Test
    fun `furigana pieces next to each other make one reading`() {
        assertEquals("日本:にほん", KanjiReading.of(listOf(Ruby("日", "に"), Ruby("本", "ほん"))))
        assertEquals("日本:にほん", KanjiReading.of(listOf(Ruby("日本", "にほん"))))
        assertEquals("食:た|物:もの", KanjiReading.of(listOf(Ruby("食", "た"), Ruby("べ", null), Ruby("物", "もの"))))
        assertNull(KanjiReading.of(listOf(Ruby("ついに", null))))
    }

    @Test
    fun `a chapter meets only its words' readings, not names or grammar`() {
        val name = ReadingWord("田中", "田中", "たなか", WordKind.NAME, 5L, emptyList(), listOf(Ruby("田中", "たなか")))
        assertEquals(setOf(MetReading(kuru, "来:こ")), ReadingsMet.meetIn(listOf(konai, name)))
    }

    private fun grammarToken(surface: String, reading: String, point: String) =
        ReadingWord(surface, surface, reading, WordKind.GRAMMAR, null, emptyList(), listOf(Ruby(surface, reading)), grammar = listOf(GrammarUse(grammarPoint(point)!!, 0, 0)))

    private val toki = grammarToken("時", "とき", "toki")
    private val atoGrammar = grammarToken("後", "あと", "ato-de")

    private fun grammarShows(word: ReadingWord, mastery: Int = 0, held: Boolean = false, readable: Set<String> = emptySet()) =
        Furigana.shows(word, mastery, isNew = false, readings = ReadingsMet(emptySet(), dictionary), held = held, readablePoints = readable)

    @Test
    fun `a grammar token's kanji are read as their own word`() {
        assertEquals(1315840L, GrammarReadings.wordOf(toki))
        assertEquals(1269320L, GrammarReadings.wordOf(atoGrammar))
        assertNull(GrammarReadings.wordOf(atoDe))
        assertNull(GrammarReadings.wordOf(grammarToken("時", "じ", "toki")))
    }

    @Test
    fun `a grammar token's reading hides with its word's, at known and not while a card holds it`() {
        assertTrue(grammarShows(atoGrammar, mastery = 30))
        assertFalse(grammarShows(atoGrammar, mastery = 50))
        assertTrue(grammarShows(atoGrammar, mastery = 50, held = true))
    }

    @Test
    fun `knowing the point by a lesson doesn't hide 時's reading`() {
        // Only your level's grammar counts for 時: a lesson teaches ～とき, not that 時 reads とき.
        assertTrue(grammarShows(toki))
    }

    @Test
    fun `時 hides its reading when your level knew ～とき, as no story teaches it as a word`() {
        assertFalse(grammarShows(toki, readable = setOf("toki")))
        // Not 後, which stories do teach as a word: it goes by its word alone.
        assertTrue(grammarShows(atoGrammar, readable = setOf("ato-de")))
    }

    @Test
    fun `grammar no point explains keeps its reading`() {
        val bare = ReadingWord("時", "時", "とき", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("時", "とき")))
        assertTrue(grammarShows(bare, readable = setOf("toki")))
    }

    @Test
    fun `a chapter counts towards the points it uses 時 in, not 後`() {
        assertEquals(setOf("toki"), GrammarReadings.readIn(listOf(listOf(toki, atoGrammar, atoDe))))
        assertEquals(emptySet(), GrammarReadings.readIn(listOf(listOf(atoGrammar))))
    }

    @Test
    fun `時 is readable after ten chapters, not nine`() {
        assertEquals(emptySet(), GrammarReadings.readEnough(mapOf("toki" to 9)))
        assertEquals(setOf("toki"), GrammarReadings.readEnough(mapOf("toki" to 10, "chuu" to 2)))
    }
}
