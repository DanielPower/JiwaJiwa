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
    fun `verbs use the lessons' terms`() {
        assertEquals("る verb", PartOfSpeech.plain("v1", "Ichidan verb"))
        assertEquals("う verb", PartOfSpeech.plain("v5k", "Godan verb with 'ku' ending"))
        assertEquals("う verb (irregular)", PartOfSpeech.plain("v5r-i", "Godan verb with 'ru' ending (irregular verb)"))
        assertEquals("する verb", PartOfSpeech.plain("vs-i", "suru verb - included"))
        assertEquals("irregular verb", PartOfSpeech.plain("vk", "Kuru verb - special class"))
        assertEquals("transitive verb", PartOfSpeech.plain("vt", "transitive verb"))
        assertEquals("noun that can take の", PartOfSpeech.plain("adj-no", "nouns which may take the genitive case particle 'no'"))
    }

    @Test
    fun `other tags lose bracketed romaji but keep other brackets`() {
        assertEquals("adverb taking the 'to' particle", PartOfSpeech.plain("adv-to", "adverb taking the 'to' particle"))
        assertEquals("honorific or respectful language", PartOfSpeech.plain("hon", "honorific or respectful (sonkeigo) language"))
        assertEquals("irregular nu verb", PartOfSpeech.plain("vn", "irregular nu verb"))
        assertEquals("archaic form (two words)", PartOfSpeech.plain("zz", "archaic form (two words) (zzzz)"))
    }

    @Test
    fun `a tag with no description shows its code`() {
        assertEquals("zz", PartOfSpeech.plain("zz", null))
    }
}
