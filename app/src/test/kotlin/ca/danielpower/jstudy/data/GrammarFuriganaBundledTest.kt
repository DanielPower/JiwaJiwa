package ca.danielpower.jstudy.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.GrammarReadings
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.WordKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The bundled stories' grammar tokens with a reading, 時 (とき) in その時 and 後 (あと) in 雨の後 (#1215): their
 * furigana follows their kanji's word. Hidden for an N4 entrant (後 a level word, ～とき a level point), shown for a
 * reader who knows neither, kept after the ～とき lesson alone until ten chapters using 時 since it (#1240).
 * Skipped where the dictionary isn't built.
 */
@RunWith(RobolectricTestRunner::class)
class GrammarFuriganaBundledTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val points = setOf("toki", "ato-de")
    private val built = File("../core/build/generated/storyAssets")

    @Before
    fun built() {
        assumeTrue("dictionary not built", File("../app/src/main/assets/databases/dictionary.db").exists())
        assumeTrue("stories not built", built.exists())
    }

    private fun repo(kana: KanaKnown, level: Int?): Repository {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        File("../app/src/main/assets/databases/dictionary.db").copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        val repo = Repository(context, { name -> if (name.startsWith("stories/")) File(built, name.removePrefix("stories/")).inputStream() else context.assets.open(name) })
        repo.setKanaKnown(kana)
        level?.let { repo.setReadLevel(it, now) }
        return repo
    }

    private fun isToken(w: ReadingWord) = w.kind == WordKind.GRAMMAR && w.ruby.any { it.ruby != null } && w.grammar.any { it.point.id in points }

    /** Each chapter's 時 and 後 tokens, in path order, with whether the reader shows their furigana. */
    private fun tokens(repo: Repository, only: Set<String>? = null): List<Triple<String, String, Boolean>> {
        val chapters = repo.storyPath().flatMap { it.chapters }.map { it.chapter.story.id }
        val rows = repo.store.pathRows()
        return chapters
            .filter { only == null || it in only }
            .flatMap { id ->
                val reading = repo.readStory(rows.getValue(id).id)!!
                reading.paragraphs.flatten().filter(::isToken).map { Triple(id, it.surface, reading.showsFurigana(it)) }
            }
    }

    @Test
    fun `an N4 entrant reads 時 and 後 without furigana`() {
        val found = tokens(repo(KanaKnown.BOTH, 4))
        assertTrue(found.any { it.second == "時" } && found.any { it.second == "後" })
        assertEquals(emptyList<Triple<String, String, Boolean>>(), found.filter { it.third })
    }

    @Test
    fun `a reader who hasn't met the grammar keeps their furigana`() {
        for (kana in listOf(KanaKnown.BOTH, KanaKnown.NONE)) {
            val found = tokens(repo(kana, null))
            assertTrue(found.isNotEmpty())
            assertEquals("$kana", emptyList<Triple<String, String, Boolean>>(), found.filterNot { it.third })
        }
    }

    @Test
    fun `a beginner who learns the とき lesson still reads 時 with furigana`() {
        val repo = repo(KanaKnown.BOTH, null)
        val withToki = tokens(repo).filter { it.second == "時" }.map { it.first }.distinct()
        val first = withToki.first()
        val rows = repo.store.pathRows()
        val chapter = repo.story(rows.getValue(first).id)!!
        val topic = repo.topicOfPage(repo.story(rows.getValue("grammar/toki").id)!!)!!
        repo.learnGrammar(topic, now, chapter.id)
        repo.finishChapter(chapter, now, emptySet(), emptySet())
        // The lesson teaches ～とき, not that 時 reads とき, and 時 (とき) is never a word in the stories.
        val after = tokens(repo, withToki.toSet()).filter { it.second == "時" }
        assertTrue(after.isNotEmpty())
        assertTrue(after.all { it.third })
    }

    @Test
    fun `a beginner reads 時 bare after ten chapters using it since the lesson, not nine`() {
        val repo = repo(KanaKnown.BOTH, null)
        val withToki = tokens(repo).filter { it.second == "時" }.map { it.first }.distinct()
        val rows = repo.store.pathRows()
        fun finish(id: String) = repo.finishChapter(repo.story(rows.getValue(id).id)!!, now, emptySet(), emptySet())
        fun shows(id: String) = tokens(repo, setOf(id)).filter { it.second == "時" }.also { assertTrue(it.isNotEmpty()) }.all { it.third }
        // Read before the lesson, a chapter doesn't count: counting starts at the lesson.
        finish(withToki[0])
        val topic = repo.topicOfPage(repo.story(rows.getValue("grammar/toki").id)!!)!!
        repo.learnGrammar(topic, now, rows.getValue(withToki[1]).id)
        withToki.subList(1, 10).forEach(::finish)
        // Nine chapters, and reading one of them again doesn't make ten.
        finish(withToki[1])
        assertTrue(shows(withToki[10]))
        finish(withToki[10])
        assertFalse(shows(withToki[11]))
        assertFalse(shows(withToki[0]))
    }

    @Test
    fun `a level reader's 時 stays bare whatever they read`() {
        val repo = repo(KanaKnown.BOTH, 4)
        val withToki = tokens(repo).filter { it.second == "時" }.map { it.first }.distinct()
        val rows = repo.store.pathRows()
        withToki.take(3).forEach { repo.finishChapter(repo.story(rows.getValue(it).id)!!, now, emptySet(), emptySet()) }
        assertTrue(tokens(repo, withToki.toSet()).none { it.third })
    }

    @Test
    fun `each grammar token's word is the dictionary entry with that kanji and reading`() {
        val db = SQLiteDatabase.openDatabase(File("../app/src/main/assets/databases/dictionary.db").path, null, SQLiteDatabase.OPEN_READONLY)
        db.use {
            for ((key, id) in GrammarReadings.ids) {
                val (kanji, reading) = key.split(':')
                val furigana = it.rawQuery("SELECT furigana FROM word WHERE id = ?", arrayOf(id.toString())).use { c -> if (c.moveToFirst()) c.getString(0) else null }
                assertTrue("$key: $furigana", furigana != null && furigana.split(';').first() == "$kanji|$reading")
            }
        }
    }
}
