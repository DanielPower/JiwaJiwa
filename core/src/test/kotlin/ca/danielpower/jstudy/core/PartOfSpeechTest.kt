package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PartOfSpeechTest {
    @Test
    fun `common tags get short English labels`() {
        assertEquals("noun", PartOfSpeech.plain("n", "noun (common) (futsuumeishi)"))
        assertEquals("na-adjective", PartOfSpeech.plain("adj-na", "adjectival nouns or quasi-adjectives (keiyodoshi)"))
        assertEquals("interjection", PartOfSpeech.plain("int", "interjection (kandoushi)"))
    }

    @Test
    fun `other tags lose bracketed romaji but keep other brackets`() {
        assertEquals("adverb taking the 'to' particle", PartOfSpeech.plain("adv-to", "adverb taking the 'to' particle"))
        assertEquals("honorific or respectful language", PartOfSpeech.plain("hon", "honorific or respectful (sonkeigo) language"))
        assertEquals("Godan verb with 'ru' ending (irregular verb)", PartOfSpeech.plain("v5r-i", "Godan verb with 'ru' ending (irregular verb)"))
    }

    @Test
    fun `a tag with no description shows its code`() {
        assertEquals("zz", PartOfSpeech.plain("zz", null))
    }
}
