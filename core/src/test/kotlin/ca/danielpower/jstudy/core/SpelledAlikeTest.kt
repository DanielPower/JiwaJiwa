package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Words spelled alike that the tokenizer tells apart by their form, not their
 * sense (#969): the plain 空く is always すく to it, 空き and 空い always あ;
 * 甘かった is うまかった, every other form of 甘い あまい. The reader reads them
 * by the sense. Needs the dictionary built, so it's skipped where it isn't.
 */
class SpelledAlikeTest {
    private fun read(text: String, surface: String, readings: Map<String, String> = emptyMap()): String {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools ->
            val w = tools.reader.words(text, readings).first { it.surface == surface }
            "${w.reading} ${w.wordId}"
        }
    }

    /** What the pane and the end page show for [surface] in [text]: the sense's index and gloss a repair gives it, if any. */
    private fun meaning(text: String, surface: String): String {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools ->
            val w = tools.reader.words(text, emptyMap()).first { it.surface == surface }
            "${w.sense} ${w.gloss}"
        }
    }

    private val vacant = "1586270"
    private val hungry = "1586265"
    private val sweet = "1213400"
    private val tasty = "1310460"

    @Test
    fun `空く is あく, to become free, in any form`() {
        assertEquals("あく $vacant", read("家の部屋が一つ、空く。", "空く"))
        assertEquals("あきます $vacant", read("僕が行ったら、部屋が一つ空きます。", "空きます"))
        assertEquals("あいたら $vacant", read("あの部屋が空いたら、ここは", "空いたら"))
        assertEquals("あいた $vacant", read("風呂、空いたよ。", "空いた"))
        assertEquals("あいている $vacant", read("でも、椅子が一つ、空いている。", "空いている"))
    }

    @Test
    fun `空く read あく means to be vacant, not 開く's to open, which shares its entry`() {
        assertEquals("3 to be vacant", meaning("家の部屋が一つ、空く。", "空く"))
        assertEquals("3 to be vacant", meaning("僕が行ったら、部屋が一つ空きます。", "空きます"))
        assertEquals("3 to be vacant", meaning("風呂、空いたよ。", "空いた"))
        assertEquals("null null", meaning("ドアが、ゆっくり開いた。", "開いた"))
        assertEquals("null null", meaning("お腹が空いた。", "空いた"))
    }

    @Test
    fun `空く of a stomach is すく, to be hungry, in any form`() {
        assertEquals("すく $hungry", read("お腹が空く。", "空く"))
        assertEquals("すいた $hungry", read("お腹が空いた。", "空いた"))
        assertEquals("すいた $hungry", read("お腹空いた！", "空いた"))
        assertEquals("すきました $hungry", read("腹が空きました。", "空きました"))
    }

    @Test
    fun `甘い is あまい, sweet, in any form`() {
        assertEquals("あまかった $sweet", read("ソラも、チョコを一つ食べた。甘かった。", "甘かった"))
        assertEquals("あまい $sweet", read("ちょっと、甘い。", "甘い"))
        assertEquals("あまくない $sweet", read("ナオのカレーは、甘くない。", "甘くない"))
        assertEquals("あまくて $sweet", read("お菓子は、甘くて、おいしい。", "甘くて"))
    }

    @Test
    fun `甘い written for うまい keeps its reading where a chapter pins it`() {
        assertEquals("うまかった $tasty", read("甘かった。", "甘かった", mapOf("甘い" to "うまい")))
        assertEquals("うまい $tasty", read("甘い！", "甘い", mapOf("甘い" to "うまい")))
        // うまい in kana stays うまい.
        assertEquals("うまかった $tasty", read("うまかった。", "うまかった"))
    }
}
