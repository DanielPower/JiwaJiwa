package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VerbPairsTest {
    @Test
    fun `a pair is two verbs, each null or the English its cards show for a sense`() {
        val pairs = VerbPairs.parse("""{"pairs": [{"起こす": {"sense": 2, "en": "to wake (someone) up"}, "起きる": null}]}""")
        val (okosu, okiru) = pairs.single()
        assertEquals(VerbPairs.Card(2, "to wake (someone) up"), okosu.card)
        assertEquals("起きる", okiru.written)
        assertNull(okiru.card)
    }

    @Test
    fun `a verb can give its reading where two words are written alike`() {
        val v = VerbPairs.verb("開く (あく)", null)
        assertEquals("開く", v.written)
        assertEquals("あく", v.reading)
        assertNull(VerbPairs.verb("開ける", null).reading)
    }

    @Test
    fun `a pair of one verb, or a card without its sense, is refused`() {
        assertFailsWith<IllegalArgumentException> { VerbPairs.parse("""{"pairs": [{"起こす": null}]}""") }
        assertFailsWith<IllegalArgumentException> { VerbPairs.parse("""{"pairs": [{"起こす": {"en": "to wake (someone) up"}, "起きる": null}]}""") }
    }

    @Test
    fun `cards sharing a meaning are alike, notes and all`() {
        assertTrue(VerbPairs.alike("to wake; to wake up; to waken", "to wake up; to be awake"))
        assertTrue(VerbPairs.alike("to start; to begin", "to begin; to start"))
    }

    @Test
    fun `notes that don't say which verb it is don't tell two cards apart`() {
        assertTrue(VerbPairs.alike("to open (e.g. doors)", "to open (e.g. business, etc.)"))
        assertTrue(VerbPairs.alike("to stop; to turn off", "to stop (moving); to come to a stop"))
    }

    @Test
    fun `a note naming the object or the subject tells them apart`() {
        assertFalse(VerbPairs.alike("to open (something)", "to open; to be open"))
        assertFalse(VerbPairs.alike("to close (a door, window, etc.)", "to close; to be closed"))
        assertFalse(VerbPairs.alike("to start (something)", "to begin (of an event)"))
        assertFalse(VerbPairs.alike("to wake (someone) up", "to wake up; to be awake"))
        assertFalse(VerbPairs.alike("to hide (something); to conceal", "to hide (oneself)"))
        assertFalse(VerbPairs.alike("to put in; to let in", "to enter; to go in"))
    }
}
