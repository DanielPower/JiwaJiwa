package ca.danielpower.jstudy.data

import android.database.sqlite.SQLiteDatabase
import ca.danielpower.jstudy.core.MetWord
import ca.danielpower.jstudy.ui.kanjiWordGloss
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Everywhere a learner sees one of their own words, it's headed and meant as they first met it, as its card is
 * (#1076): Home's Recent, the Dictionary's rows (its list, filters and search), the word's page and a kanji
 * page's own words. ご飯 is the dictionary's 御飯 written as the stories write it; 空く is 開く's entry in
 * another spelling and sense. A word with no meeting kept shows as before.
 */
@RunWith(RobolectricTestRunner::class)
class MetEverywhereTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun meet() {
        // Two entries the fixture's ten words don't have, headed as JMdict heads them.
        SQLiteDatabase.openDatabase(fixture.context.getDatabasePath(Dictionary.NAME).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            fun word(id: Long, kanji: String, kana: String, furigana: String, vararg senses: List<String>) {
                db.execSQL("INSERT INTO word VALUES (?, ?, ?, 0, ?, 5, ?, ?)", arrayOf<Any>(id, kanji, kana, furigana, id, id))
                db.execSQL("INSERT INTO form VALUES (?, 0, ?, 0)", arrayOf<Any>(id, kanji))
                db.execSQL("INSERT INTO form VALUES (?, 1, ?, 1)", arrayOf<Any>(id, kana))
                senses.forEachIndexed { i, glosses ->
                    db.execSQL("INSERT INTO sense VALUES (?, ?, '[\"v\"]', '[]', ?, NULL)", arrayOf<Any>(id, i, JSONArray(glosses).toString()))
                }
            }
            word(GOHAN, "御飯", "ごはん", "御|ご;飯|はん", listOf("cooked rice"), listOf("meal"))
            word(AKU, "開く", "あく", "開|あ;く", listOf("to open (e.g. doors)"), listOf("to be empty"), listOf("to be vacant", "to be available"))
            word(HIRAKU, "開く", "ひらく", "開|ひら;く", listOf("to open"))
            word(WAKARU, "分かる", "わかる", "分|わ;かる", listOf("to understand"))
            for (literal in listOf("飯", "開", "空", "猫", "分")) {
                db.execSQL("INSERT INTO kanji VALUES (?, '[\"x\"]', '[]', '[]', 1, NULL, 5, NULL, NULL)", arrayOf<Any>(literal))
            }
        }
        for (id in listOf(GOHAN, AKU, CAT)) repo.startWord(id, now)
        // As a chapter keeps them: The Interview 1's 空く with its repair's "to be vacant", and a ご飯. 猫 has none,
        // as a card from before meetings were kept.
        repo.store.transaction { db -> repo.store.meetWords(db, mapOf(GOHAN to MetWord("ご飯"), AKU to MetWord("空く", 2, "to be vacant"))) }
    }

    @Test
    fun `the meetings are read for a list in one go, leaving out words not met`() {
        assertEquals(setOf(GOHAN, AKU), repo.metWords().keys)
        assertEquals(mapOf(GOHAN to MetWord("ご飯")), repo.metWords(listOf(GOHAN, CAT)))
        assertEquals(emptyMap<Long, MetWord>(), repo.metWords(emptyList()))
    }

    @Test
    fun `Home's Recent heads each word as it was met`() {
        val titles = repo.dashboard(now).recent.filterIsInstance<RecentItem.NewWord>().associate { it.word.id to it.title }
        assertEquals(mapOf(GOHAN to "ご飯", AKU to "空く", CAT to "猫"), titles)
    }

    @Test
    fun `the Dictionary's rows head and mean each word as it was met`() {
        val rows = repo.dictionary.asMet(repo.dictionary.entries(listOf(GOHAN, AKU, CAT)), repo.metWords()).associateBy { it.id }
        val gohan = rows.getValue(GOHAN)
        assertEquals("ご飯" to "ごはん", gohan.display to gohan.secondary)
        assertEquals("cooked rice" to null, gohan.meanings.row(met = true))
        val aku = rows.getValue(AKU)
        assertEquals("空く" to "あく", aku.display to aku.secondary)
        // The sense met leads, the dictionary's first after it, as a pinned sense's row does (#363).
        assertEquals("to be vacant; to be available" to "to open (e.g. doors)", aku.meanings.row(met = true))
        // No meeting kept: as before.
        val cat = rows.getValue(CAT)
        assertEquals(Triple("猫", "ねこ", "cat" to null), Triple(cat.display, cat.secondary, cat.meanings.row(met = true)))
    }

    @Test
    fun `a word's page is headed as it was met, the dictionary's spelling under Also written`() {
        val gohan = repo.wordDetail(GOHAN)!!
        assertEquals("ご飯", gohan.word.display)
        assertEquals(listOf(FuriganaSegment("ご", null), FuriganaSegment("飯", "はん")), gohan.word.furigana)
        assertEquals(listOf("御飯", "ごはん"), gohan.forms)
        assertEquals(listOf("飯"), gohan.kanji.map { it.literal })
        // Every sense in the dictionary's order, the meaning met first on the card.
        val aku = repo.wordDetail(AKU)!!
        assertEquals("空く", aku.word.display)
        assertEquals(listOf(listOf("to open (e.g. doors)"), listOf("to be empty"), listOf("to be vacant", "to be available")), aku.word.senses.indices.map(aku.word::pageGlosses))
        assertEquals("to be vacant", aku.word.briefGloss())
        assertEquals("猫", repo.wordDetail(CAT)!!.word.display)
    }

    @Test
    fun `a word met in kana is headed in kana on its page, as on its card, and keeps its kanji`() {
        // As Arrival 7 writes 分かる: わかる.
        repo.store.writableDatabase.execSQL("UPDATE card SET met_spelling = 'ねこ' WHERE word_id = $CAT")
        val cat = repo.wordDetail(CAT)!!
        assertEquals("ねこ", cat.word.display)
        assertEquals(listOf("猫"), cat.forms.filter { it != cat.word.display })
        assertEquals(listOf("猫"), cat.kanji.map { it.literal })
        val row = repo.dictionary.asMet(repo.dictionary.entries(listOf(CAT)), repo.metWords()).single()
        assertEquals("ねこ" to "猫", row.display to row.secondary)
    }

    @Test
    fun `a kanji page heads your words as met where that spelling has the kanji`() {
        assertEquals(listOf("ご飯"), repo.kanjiDetail("飯")!!.yourWords.map { it.entry.display })
    }

    @Test
    fun `a word met as 空く is on 空's page in the sense met, and not on 開's`() {
        val sora = repo.kanjiDetail("空")!!
        val row = sora.yourWords.single()
        assertEquals(Triple(AKU, "空く", "あく"), Triple(row.entry.id, row.entry.display, row.entry.secondary))
        assertEquals("to be vacant; to be available", kanjiWordGloss(row.entry, row))
        assertEquals(setOf("あ"), sora.readingsMet)
        // Never met with 開 (#1110): not yours there, no reading of 開 counted, and not a word to learn either.
        val hiraku = repo.kanjiDetail("開")!!
        assertEquals(emptyList<Long>(), hiraku.yourWords.map { it.entry.id })
        assertEquals(emptySet<String>(), hiraku.readingsMet)
        assertEquals(listOf(HIRAKU), hiraku.moreWords.map { it.id })
    }

    @Test
    fun `a word met as 開く is on 開's page`() {
        repo.store.writableDatabase.execSQL("UPDATE card SET met_spelling = '開く', met_sense = NULL, met_gloss = NULL WHERE word_id = $AKU")
        assertEquals(listOf("開く"), repo.kanjiDetail("開")!!.yourWords.map { it.entry.display })
        assertEquals(emptyList<String>(), repo.kanjiDetail("空")!!.yourWords.map { it.entry.display })
    }

    @Test
    fun `空く and 開く both met are each under their own kanji`() {
        repo.startWord(HIRAKU, now)
        repo.store.transaction { db -> repo.store.meetWords(db, mapOf(HIRAKU to MetWord("開く"))) }
        assertEquals(listOf(AKU to "空く"), repo.kanjiDetail("空")!!.yourWords.map { it.entry.id to it.entry.display })
        assertEquals(listOf(HIRAKU to "開く"), repo.kanjiDetail("開")!!.yourWords.map { it.entry.id to it.entry.display })
        assertEquals(setOf("ひら"), repo.kanjiDetail("開")!!.readingsMet)
    }

    @Test
    fun `a word met in kana is under no kanji, and one with no meeting kept goes by the dictionary`() {
        // 猫 has no meeting kept (marked known, imported or filled by level): there, as before.
        assertEquals(listOf("猫"), repo.kanjiDetail("猫")!!.yourWords.map { it.entry.display })
        repo.store.writableDatabase.execSQL("UPDATE card SET met_spelling = 'ねこ' WHERE word_id = $CAT")
        val neko = repo.kanjiDetail("猫")!!
        assertEquals(emptyList<String>(), neko.yourWords.map { it.entry.display })
        assertEquals(emptyList<Long>(), neko.moreWords.map { it.id })
    }

    /** A chapter finished on [at] meeting [word] in each of [spellings], as [Repository.finishChapter] keeps them. */
    private fun meet(word: Long, at: Long, vararg spellings: MetWord) = repo.store.transaction { db ->
        repo.store.meetWords(db, mapOf(word to spellings.first()))
        repo.store.meetSpellings(db, mapOf(word to spellings.toList()), at)
    }

    @Test
    fun `a word met in kana and later in kanji is on that kanji's page in its kanji, its card still in kana`() {
        // Arrival writes わかる; a later chapter 分かる (#1141).
        repo.startWord(WAKARU, now)
        meet(WAKARU, now, MetWord("わかる"))
        assertEquals(emptyList<Long>(), repo.kanjiDetail("分")!!.yourWords.map { it.entry.id })
        meet(WAKARU, now + day, MetWord("分かる"))
        val bun = repo.kanjiDetail("分")!!
        val row = bun.yourWords.single()
        assertEquals(Triple(WAKARU, "分かる", "わかる"), Triple(row.entry.id, row.entry.display, row.entry.secondary))
        assertEquals(setOf("わ"), bun.readingsMet)
        assertEquals(emptyList<Long>(), bun.moreWords.map { it.id })
        // The card keeps the first meeting, and so do the word's page and the Dictionary's row.
        assertEquals(MetWord("わかる"), repo.metWord(WAKARU))
        assertEquals("わかる", repo.wordDetail(WAKARU)!!.word.display)
        assertEquals("わかる", repo.dictionary.asMet(repo.dictionary.entries(listOf(WAKARU)), repo.metWords()).single().display)
    }

    @Test
    fun `空く and later 開く, one entry, are on 空's and 開's pages, each in its own spelling and sense`() {
        meet(AKU, now, MetWord("空く", 2, "to be vacant"))
        meet(AKU, now + day, MetWord("開く"))
        val sora = repo.kanjiDetail("空")!!.yourWords.single()
        assertEquals("空く" to "to be vacant; to be available", sora.entry.display to kanjiWordGloss(sora.entry, sora))
        val hiraku = repo.kanjiDetail("開")!!
        val row = hiraku.yourWords.single()
        assertEquals(Triple(AKU, "開く", "to open (e.g. doors)"), Triple(row.entry.id, row.entry.display, kanjiWordGloss(row.entry, row)))
        assertEquals(setOf("あ"), hiraku.readingsMet)
        assertEquals(listOf(HIRAKU), hiraku.moreWords.map { it.id })
        // The card is still 空く "to be vacant".
        assertEquals(MetWord("空く", 2, "to be vacant"), repo.metWord(AKU))
        assertEquals("空く", repo.wordDetail(AKU)!!.word.display)
    }

    @Test
    fun `a word met only in kana, however often, is on no kanji page`() {
        repo.startWord(WAKARU, now)
        meet(WAKARU, now, MetWord("わかる"))
        meet(WAKARU, now + day, MetWord("わかる"))
        assertEquals(listOf(MetWord("わかる")), repo.store.spellingsMet(listOf(WAKARU)).getValue(WAKARU))
        val bun = repo.kanjiDetail("分")!!
        assertEquals(emptyList<Long>(), bun.yourWords.map { it.entry.id })
        assertEquals(emptySet<String>(), bun.readingsMet)
    }

    @Test
    fun `a kanji page opened before Home has filled the spellings met fills them first`() {
        // Just after the update to version 19, as a restored older backup is.
        repo.store.setValues(mapOf(SavedKeys.BACKFILL_SPELLINGS to "1"))
        assertEquals(emptyMap<Long, List<MetWord>>(), repo.store.spellingsMet())
        assertEquals(listOf("ご飯"), repo.kanjiDetail("飯")!!.yourWords.map { it.entry.display })
        assertEquals(listOf(MetWord("ご飯")), repo.store.spellingsMet().getValue(GOHAN))
        assertEquals(null, repo.store.getValue(SavedKeys.BACKFILL_SPELLINGS))
    }

    private companion object {
        const val GOHAN = 9_001L
        const val AKU = 9_002L
        const val HIRAKU = 9_003L
        const val WAKARU = 9_004L
        const val CAT = 101L
    }
}
