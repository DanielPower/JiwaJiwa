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

    private fun bare(word: ReadingWord, barePassed: Boolean, mastery: Int = 50) =
        Furigana.shows(word, mastery, isNew = false, readings = ReadingsMet(emptySet(), dictionary), barePassed = barePassed)

    @Test
    fun `a word past known keeps its furigana until a card has tested it bare`() {
        assertTrue(bare(kuruPlain, barePassed = false))
        assertTrue(bare(atoDe, barePassed = false, mastery = 80))
        assertFalse(bare(kuruPlain, barePassed = true))
        assertFalse(bare(atoDe, barePassed = true, mastery = 80))
    }

    @Test
    fun `passing bare doesn't hide furigana below known or over a reading not met`() {
        assertTrue(bare(kuruPlain, barePassed = true, mastery = 39))
        assertTrue(bare(konai, barePassed = true))
    }

    @Test
    fun `a word written in kana has no reading to wait for`() {
        val kana = ReadingWord("くる", "来る", "くる", WordKind.WORD, kuru, emptyList(), listOf(Ruby("くる", null)))
        assertEquals(bare(kana, barePassed = true), bare(kana, barePassed = false))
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
}
