package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SenseNotesTest {
    private val ore = listOf(listOf("I", "me"))
    private val boku = listOf(listOf("I", "me"), listOf("you"), listOf("manservant"))
    private val kimi = listOf(listOf("you", "buddy", "pal"), listOf("monarch", "ruler"))

    @Test
    fun `ちゃんと's plain wording applies with its chapter pin in place, on the card and in the pane`() {
        // The pin is the sense's number, not its gloss "properly", which would move that gloss first and the note
        // would no longer match the sense's glosses (#2033).
        val s = BundledStories.tools().cardGloss(1007720)
        assertEquals("properly", s.brief())
        assertEquals(listOf("properly"), s.paneGlosses(1))
    }

    @Test
    fun `a pronoun's card says who says it, both ways`() {
        val s = StoryGloss(ore, note = SenseNotes.byWord[1576870])
        assertEquals("I; me (male, casual)", s.brief())
        assertEquals("I; me (male, casual)", s.brief(keepNotes = true))
        // The note's own glosses stand in for the sense's: 君 is "you (…)", not "you; buddy; pal".
        assertEquals("you (to an equal or junior)", StoryGloss(kimi, note = SenseNotes.byWord[1247250]).brief())
    }

    @Test
    fun `the note is only on the pronoun sense`() {
        val note = SenseNotes.byWord[1521400]
        assertEquals("I; me (male, gentle)", StoryGloss(boku, note = note).brief())
        // 僕 to a young boy is "you", as the dictionary has it.
        assertEquals("you", StoryGloss(boku, pinnedSense = 1, note = note).brief())
        assertEquals(listOf("you"), StoryGloss(boku, note = note).paneGlosses(1))
    }

    @Test
    fun `the pane puts the note after the glosses it leads with, and the word's page leaves it out`() {
        val s = StoryGloss(kimi, note = SenseNotes.byWord[1247250])
        assertEquals(listOf("you (to an equal or junior)", "buddy", "pal"), s.paneGlosses(0))
        assertEquals(kimi[0], s.glosses(0))
        assertEquals(listOf("I; me (male, casual)"), StoryGloss(ore, note = SenseNotes.byWord[1576870]).paneGlosses(0))
        // お前ら's "you (plural)" is shown "you all".
        assertEquals(listOf("you all (rough, or between close friends)"), StoryGloss(listOf(listOf("you (plural)")), note = SenseNotes.byWord[2831677]).paneGlosses(0))
    }

    @Test
    fun `a plain wording keeps the sense's other glosses in the pane, and nothing twice`() {
        // 帰る's card is "to go home"; its pane still has "to return", without saying "to go home" again.
        val kaeru = listOf(listOf("to return", "to come home", "to go home", "to go back"))
        val note = SenseNotes.Note(0, listOf("to return"), null, "to go home")
        assertEquals("to go home", StoryGloss(kaeru, note = note).brief(keepNotes = true))
        assertEquals(listOf("to go home", "to return", "to come home", "to go back"), StoryGloss(kaeru, note = note).paneGlosses(0))
        // A note's own words aren't repeated either: 暇 "free (not busy)".
        val hima = listOf(listOf("free", "not busy", "unoccupied"))
        val free = SenseNotes.Note(0, listOf("free"), "not busy")
        assertEquals(listOf("free (not busy)", "unoccupied"), StoryGloss(hima, note = free).paneGlosses(0))
        // "a walk" says "walk" already, as "the" would (散歩する, #1983).
        val sanpo = listOf(listOf("walk", "stroll"))
        assertEquals(listOf("a walk", "stroll"), StoryGloss(sanpo, note = SenseNotes.byWord[1303620]).paneGlosses(0))
    }

    @Test
    fun `a few and a little aren't taken for few and little`() {
        // Some, not hardly any: a note that says "a few; a little" keeps "few" and "little" after it (#1983).
        val sukoshi = listOf(listOf("a few", "a little", "few", "little", "some"))
        val note = SenseNotes.Note(0, listOf("a few", "a little"), null)
        assertEquals(listOf("a few; a little", "few", "little", "some"), StoryGloss(sukoshi, note = note).paneGlosses(0))
    }

    @Test
    fun `お客さん and 佳作 read as the stories use them`() {
        val okyaku = listOf(listOf("guest", "visitor"), listOf("customer", "client", "shopper", "spectator", "audience", "tourist", "sightseer", "passenger"))
        val customer = StoryGloss(okyaku, pinnedSense = 1, note = SenseNotes.byWord[1001760])
        assertEquals("customer; audience", customer.brief(keepNotes = true))
        assertEquals(listOf("customer; audience"), customer.paneGlosses(1))
        val kasaku = listOf(listOf("fine (piece of) work", "excellent work"), listOf("work that receives an honorable mention"))
        val mention = StoryGloss(kasaku, pinnedSense = 1, note = SenseNotes.byWord[1189760])
        assertEquals("honorable mention", mention.brief(keepNotes = true))
        assertEquals(listOf("honorable mention"), mention.paneGlosses(1))
    }

    @Test
    fun `a gloss pin still wins`() {
        val pinned = StoryGloss(kimi, pin = "pal", note = SenseNotes.byWord[1247250])
        assertEquals("pal", pinned.brief())
        assertEquals(null, pinned.shownNote)
    }

    @Test
    fun `a card's back gets the note on its own`() {
        val note = StoryGloss(ore, note = SenseNotes.byWord[1576870]).shownNote
        assertEquals("I; me", note?.shown)
        assertEquals("male, casual", note?.note)
        assertEquals(null, StoryGloss(boku, pinnedSense = 1, note = SenseNotes.byWord[1521400]).shownNote)
    }

    @Test
    fun `a 敬語 verb's card says which way it goes, and 申す's pane leaves out the sense that's いたす's`() {
        val mousu = listOf(listOf("to say", "to be called"), listOf("to do"))
        val s = StoryGloss(mousu, note = SenseNotes.byWord[1363090])
        assertEquals("to say; to be called (lowers you)", s.brief())
        assertEquals(listOf(null to listOf("to say; to be called (lowers you)")), s.paneLines())
        // 伺う's card names both senses the stories use.
        val ukagau = listOf(listOf("to call on someone"), listOf("to ask", "to inquire"), listOf("to hear", "to be told"))
        assertEquals("to ask; to hear (lowers you)", StoryGloss(ukagau, pinnedSense = 2, note = SenseNotes.byWord[1305700]).brief())
    }

    @Test
    fun `息子 and 叔父さん keep to the sense the stories use in the pane, and a line pin still reaches the others`() {
        val musuko = listOf(listOf("son"), listOf("penis"))
        assertEquals(listOf(null to listOf("son (usually my own)")), StoryGloss(musuko, note = SenseNotes.byWord[1404390]).paneLines())
        val ojisan = listOf(listOf("uncle"), listOf("old man", "mister"), listOf("manybar goatfish (Parupeneus multifasciatus)"))
        val note = SenseNotes.byWord[2261490]
        assertEquals(listOf(null to listOf("uncle")), StoryGloss(ojisan, note = note).paneLines())
        // Local Trains South's Kai calls a stranger おじさん, pinned to "old man; mister" (#2078).
        val stranger = StoryGloss(ojisan, pinnedSense = 1, note = note)
        assertEquals("old man; mister", stranger.brief())
        assertEquals(listOf("old man", "mister"), stranger.paneLines().first().second)
    }

    @Test
    fun `玄関 is an entryway, and 直す's plain wording leads its other senses`() {
        val genkan = listOf(listOf("entrance", "front door", "entryway", "entranceway", "entry hall", "vestibule", "porch", "foyer", "mud room"))
        assertEquals(listOf(null to listOf("entryway")), StoryGloss(genkan, note = SenseNotes.byWord[1263400]).paneLines())
        val naosu = listOf(
            listOf("to repair", "to mend", "to fix", "to correct (a mistake, bad habit, etc.)", "to put right", "to restore", "to straighten (e.g. a tie)", "to tidy up (one's hair, make-up, etc.)", "to revive (one's spirits)"),
            listOf("to change", "to alter", "to convert", "to translate"),
            listOf("to put back", "to put away"),
            listOf("to cure", "to heal"),
        )
        val s = StoryGloss(naosu, note = SenseNotes.byWord[1599390])
        assertEquals("to fix", s.brief())
        assertEquals(listOf(listOf("to fix"), listOf("to change", "to alter", "to convert", "to translate"), listOf("to put back", "to put away")), s.paneLines().map { it.second })
    }

    @Test
    fun `お名前's note reads before the meaning`() {
        val s = StoryGloss(listOf(listOf("name")), note = SenseNotes.byWord[2853328])
        assertEquals("(someone else's) name", s.brief())
        assertEquals(listOf("(someone else's) name"), s.paneGlosses(0))
        assertEquals("name", s.shownNote?.shown)
    }

    @Test
    fun `the two pleases say which is polite, and a line that means a wish says only that`() {
        val onegai = listOf(listOf("request", "favor (to ask)", "wish"), listOf("please"))
        val note = SenseNotes.byWord[2036870]
        assertEquals("please (polite)", StoryGloss(listOf(listOf("please")), note = SenseNotes.byWord[1001720]).brief(keepNotes = true))
        assertEquals("please (casual)", StoryGloss(onegai, pinnedSense = 1, note = note).brief(keepNotes = true))
        val wish = StoryGloss(onegai, pinnedSense = 0, pin = "wish", note = note)
        assertEquals("wish", wish.brief())
        assertEquals(null, wish.shownNote)
        assertEquals(null to listOf("wish"), wish.paneLines(alone = true).first())
    }

    @Test
    fun `the ます lesson's お願いする means asking a favor, not a casual please`() {
        val word = BundledStories.tools().runs.getValue("grammar/masu/runs").flatten().single { it.lemma == "お願いする" }
        assertEquals(0, word.sense)
        assertEquals("to ask (a favor)", word.gloss)
        // The pane shows it as the meaning here, over the dictionary's noun senses.
        val onegai = listOf(listOf("request", "favor (to ask)", "wish"), listOf("please"))
        val gloss = StoryGloss(onegai, pinnedSense = word.sense, pin = word.gloss, note = SenseNotes.byWord[2036870])
        assertEquals(null to listOf("to ask (a favor)"), gloss.paneLines(alone = word.linePin).first())
    }

    @Test
    fun `休み's card says it's a day off`() {
        val yasumi = listOf(listOf("rest", "recess", "respite"), listOf("vacation", "holiday", "absence", "suspension"))
        val s = StoryGloss(yasumi, pinnedSense = 1, note = SenseNotes.byWord[1227500])
        assertEquals("day off; holiday; break (from work or school)", s.brief(keepNotes = true))
        assertEquals("day off; holiday; break", s.shownNote?.shown)
        assertEquals(listOf("day off; holiday; break (from work or school)", "suspension"), s.paneGlosses(1))
    }

    @Test
    fun `the card audit's pairs ask apart`() {
        // Skipped without the built dictionary, as StoryPathTest is. Each front as an English → Japanese card asks it (#1566).
        BundledStories.tools().let { tools ->
            val fronts = mapOf(
                1497610L to "father (usually my own)", // 父
                1002590L to "dad (anyone's)", // お父さん
                1582920L to "this (before a noun)", // この
                1006830L to "that (near you, before a noun)", // その
                1611020L to "why (casual)", // なんで
                1483185L to "that way; over there (casual)", // あっち
                1006780L to "that direction (polite; near you)", // そちら
                1343460L to "hot (weather)", // 暑い
                1295510L to "thin (long and slim)", // 細い
                1160820L to "one (counting things)", // 一つ
            )
            for ((id, front) in fronts) assertEquals(front, tools.cardQuestion(id), "word $id")
        }
    }

    @Test
    fun `a family word's card says whose relative it is, apart from its polite partner`() {
        // Skipped without the built dictionary, as StoryPathTest is (#1738).
        BundledStories.tools().let { tools ->
            val fronts = mapOf(
                1404390L to "son (usually my own)", // 息子
                1404400L to "son (someone else's)", // 息子さん
                1531190L to "daughter (usually my own)", // 娘
                1531200L to "daughter (someone else's)", // 娘さん
                1294330L to "wife (usually my own)", // 妻
                1179330L to "wife (usually someone else's)", // 奥さん
                1396860L to "grandmother (usually my own)", // 祖母
                1002330L to "grandmother (also: old woman)", // おばあさん
                1002320L to "grandfather (also: old man)", // おじいさん
                2009460L to "granny; grandma", // おばあちゃん
                2009465L to "gran (more casual)", // ばあちゃん
            )
            for ((id, front) in fronts) assertEquals(front, tools.cardQuestion(id), "word $id")
        }
    }

    @Test
    fun `cards ask what the line that teaches them means, and name the other use`() {
        // Skipped without the built dictionary, as StoryPathTest is (#1631, #1625, #1600).
        BundledStories.tools().let { tools ->
            val cards = mapOf(
                1012480L to ("already; yet; by now (also: more, as in once more)" to "already; yet; by now"), // もう
                1227560L to ("to rest (also: to take a day off)" to "to rest"), // 休む
                1206050L to ("to remember (also: to memorize)" to "to remember"), // 覚える
                1410800L to ("thank you (said before eating)" to "thank you"), // いただきます
                1277450L to ("liked; to like (as in: I like X)" to "liked; to like"), // 好き (#1600)
            )
            for ((id, card) in cards) {
                assertEquals(card.first, tools.cardQuestion(id), "word $id's question")
                assertEquals(card.second, tools.cardGloss(id).shownNote?.shown, "word $id's back")
            }
            // 眠い's card is pinned to "sleepy" in The Share House 1, without the dictionary's "somnolent" (#1600).
            assertEquals("sleepy", tools.cardQuestion(1529330L))
        }
    }

    @Test
    fun `the warm-ups' words read in plain English, with no Latin names or definitions`() {
        // Skipped without the built dictionary, as StoryPathTest is (#1775).
        BundledStories.tools().let { tools ->
            val words = mapOf(
                1380890L to ("watermelon" to listOf("watermelon")), // 西瓜
                1467640L to ("cat" to listOf("cat")), // 猫
                1258330L to ("dog" to listOf("dog")), // 犬
                1595650L to ("sushi" to listOf("sushi")), // 寿司
                1486650L to ("delicious" to listOf("delicious", "tasty")), // おいしい
            )
            for ((id, shown) in words) {
                val gloss = tools.cardGloss(id)
                assertEquals(shown.first, tools.cardQuestion(id), "word $id's question")
                assertEquals(shown.first, gloss.brief(), "word $id's back")
                assertEquals(shown.second, gloss.paneGlosses(0), "word $id's pane")
            }
        }
    }

    @Test
    fun `a voice that comes out reads so where a line pins it, and the card asks its own sense`() {
        val deru = listOf(
            listOf("to leave", "to exit", "to go out", "to come out", "to get out"),
        ) + List(11) { listOf("other $it") } + listOf(listOf("to be produced"))
        val notes = SenseNotes.otherSenses.getValue(1338240)
        val card = StoryGloss(deru, note = SenseNotes.byWord[1338240], others = notes)
        assertEquals("to come out; to leave", card.brief())
        assertEquals(0, card.shownNote?.sense)
        val voice = StoryGloss(deru, pinnedSense = 12, note = SenseNotes.byWord[1338240], others = notes)
        assertEquals("to come out (a voice)", voice.brief())
        assertEquals(listOf("to come out (a voice)"), voice.paneGlosses(12))
    }

    @Test
    fun `beginner words keep to the sense the stories use in the pane`() {
        // The Student's read (#2118): スーパー's "telop", 暖かい's "having enough money", だんだん's "stairs", 右's "the
        // above (in vertical writing)" and ううん's "oof", whose 2 led as "Here:" so its numbers skipped it; and the
        // foundation's other N5 words whose pane showed an archaic, slang or specialist sense.
        BundledStories.tools().let { tools ->
            val alone = mapOf(
                1066710L to "supermarket", // スーパー
                1586420L to "warm; mild; (pleasantly) hot", // 暖かい
                1597350L to "gradually; by degrees; little by little; more and more; increasingly", // 段々
                1171010L to "right (the side); right-hand side", // 右
                1290800L to "left (the side); left-hand side", // 左
                2002400L to "no (casual)", // ううん
                1499320L to "room; chamber", // 部屋
                1521400L to "I; me (male, gentle)", // 僕
                1000320L to "over there; there; that place; yonder; you-know-where", // あそこ
                1258330L to "dog", // 犬
                1537370L to "vegetable", // 野菜
                1249900L to "older brother (usually my own)", // 兄
                1581930L to "younger brother; little brother; kid brother", // 弟
            )
            for ((id, line) in alone) {
                assertEquals(listOf(null to line), tools.cardGloss(id).paneLines().map { (n, g) -> n to g.joinToString("; ") }, "word $id")
            }
            for (id in listOf(1321900L, 1175140L, 1576900L, 1093450L, 1483740L, 1593710L, 1295510L, 1500940L, 1188760L, 1538160L, 1006970L)) {
                assertEquals(1, tools.cardGloss(id).paneLines().size, "word $id: ${tools.cardGloss(id).paneLines()}")
            }
        }
    }

    @Test
    fun `音 keeps to sound, but for the lines that mean a musical note`() {
        BundledStories.tools().let { tools ->
            // Three lines mean a musical note (#2118): each pins it, which the pane leads with.
            for (chapter in listOf("yukis-song/just-in-time", "yukis-song/the-song", "handle-with-care/the-piano")) {
                val uses = tools.text.getValue(chapter).flatten().filter { it.surface == "音" && it.linePin }
                assertEquals(listOf(1), uses.map { it.sense }.distinct(), chapter)
            }
            val note = StoryGloss(tools.lexicon.senseGlosses(1576900), pinnedSense = 1, note = SenseNotes.byWord[1576900])
            assertEquals(listOf("(musical) note"), note.paneLines().first().second)
            assertEquals(listOf(null to listOf("sound; noise")), tools.cardGloss(1576900).paneLines().map { (n, g) -> n to listOf(g.joinToString("; ")) })
        }
    }

    @Test
    fun `a line can give a form English of its own, as the car key's 走ってきた, came running`() {
        BundledStories.tools().let { tools ->
            val word = tools.text.getValue("kentas-village/what-to-bring").flatten().single { it.surface == "走ってきた" }
            assertEquals(0, word.sense)
            assertEquals("came running", word.own)
            assertEquals(null, word.gloss)
            assertEquals(true, word.linePin)
            val gloss = StoryGloss(tools.lexicon.senseGlosses(word.wordId!!), pinnedSense = word.sense, pin = word.own)
            assertEquals(null to listOf("came running"), gloss.paneLines(alone = word.linePin).first())
            // Its card and the chapter's end page keep "to run": the end page lists a word by its first use's sense
            // and gloss, which the line's English isn't.
            assertEquals("to run", tools.cardGloss(word.wordId!!).brief())
            val first = StorySenses.firstUses(tools.text.getValue("kentas-village/what-to-bring")).getValue(word.wordId!!)
            assertEquals(StorySenses.Use(0, null), first)
            assertEquals("to run", StoryGloss(tools.lexicon.senseGlosses(word.wordId!!), pinnedSense = first.sense, pin = first.gloss).brief())
        }
    }

    @Test
    fun `each note leads with its sense's glosses in the dictionary`() {
        // Skipped without the built dictionary, as StoryPathTest is.
        BundledStories.tools().let { tools ->
            for ((id, note) in SenseNotes.byWord.toList() + SenseNotes.otherSenses.flatMap { (id, notes) -> notes.map { id to it } }) {
                val glosses = tools.lexicon.senseGlosses(id).getOrNull(note.sense).orEmpty()
                assertEquals(note.glosses, glosses.take(note.glosses.size), "word $id sense ${note.sense + 1}: $glosses")
            }
        }
    }
}
