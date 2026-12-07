package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SenseNotesTest {
    private val ore = listOf(listOf("I", "me"))
    private val boku = listOf(listOf("I", "me"), listOf("you"), listOf("manservant"))
    private val kimi = listOf(listOf("you", "buddy", "pal"), listOf("monarch", "ruler"))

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
    fun `お名前's note reads before the meaning`() {
        val s = StoryGloss(listOf(listOf("name")), note = SenseNotes.byWord[2853328])
        assertEquals("(someone else's) name", s.brief())
        assertEquals(listOf("(someone else's) name"), s.paneGlosses(0))
        assertEquals("name", s.shownNote?.shown)
    }

    @Test
    fun `each note leads with its sense's glosses in the dictionary`() {
        // Skipped without the built dictionary, as StoryPathTest is.
        val root = File("..").canonicalFile
        assumeTrue(File(root, "app/src/main/assets/databases/dictionary.db").exists())
        StoryTools.open(root).use { tools ->
            for ((id, note) in SenseNotes.byWord) {
                val glosses = tools.lexicon.senseGlosses(id).getOrNull(note.sense).orEmpty()
                assertEquals(note.glosses, glosses.take(note.glosses.size), "word $id sense ${note.sense + 1}: $glosses")
            }
        }
    }
}
