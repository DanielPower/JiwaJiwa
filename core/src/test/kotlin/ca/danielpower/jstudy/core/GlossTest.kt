package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GlossTest {
    @Test
    fun `a brief meaning drops bracketed notes`() {
        assertEquals("to come; to approach; to arrive", Gloss.brief(listOf("to come (spatially or temporally)", "to approach", "to arrive")))
    }

    @Test
    fun `a brief meaning keeps at most three glosses`() {
        assertEquals(
            "but; however; though",
            Gloss.brief(listOf("but", "however", "though", "nevertheless", "still", "yet", "even so", "also", "as well")),
        )
    }

    @Test
    fun `a brief meaning stops at a semicolon before 40 characters`() {
        assertEquals(
            "to understand; to comprehend; to grasp",
            Gloss.brief(listOf("to understand", "to comprehend", "to grasp", "to see", "to get", "to follow")),
        )
        assertEquals(
            "to look after; to take care of",
            Gloss.brief(listOf("to look after", "to take care of", "to attend to")),
        )
        assertEquals(
            "please remember me; please treat me well",
            Gloss.brief(listOf("please remember me", "please treat me well", "please take care of me")),
        )
    }

    @Test
    fun `a brief meaning keeps a long first gloss when it's the sense's only one`() {
        // お土産, 初詣: a long first gloss stays whole when there's no shorter one to give way to (#609).
        val long = "first shrine visit of the New Year"
        assertEquals(long, Gloss.brief(listOf(long)))
    }

    @Test
    fun `glosses that are the same without their notes show once`() {
        assertEquals("to go; to move", Gloss.brief(listOf("to go (somewhere)", "to go (by train)", "to move")))
    }

    @Test
    fun `a gloss that is all brackets stays`() {
        assertEquals("(something); thing", Gloss.brief(listOf("(something)", "thing")))
        assertEquals("dog", Gloss.plain("dog (Canis (lupus) familiaris)"))
    }

    @Test
    fun `a question keeps the notes that tell close words apart`() {
        assertEquals("to be (of animate objects); to exist", Gloss.brief(listOf("to be (of animate objects)", "to exist"), keepNotes = true))
        assertEquals("to be; to exist", Gloss.brief(listOf("to be (of animate objects)", "to exist")))
        assertEquals(
            "to open (a door, etc.)",
            Gloss.brief(listOf("to open (a door, etc.)", "to unwrap (e.g. parcel, package)", "to unlock"), keepNotes = true),
        )
    }

    @Test
    fun `a brief meaning keeps a note that makes it negative`() {
        // あまり, 全然, なかなか (#882): without the note, "much" says the opposite.
        assertEquals("(not) very; (not) much", Gloss.brief(listOf("(not) very", "(not) much")))
        assertEquals("(not) at all; (not) a bit", Gloss.brief(listOf("(not) at all", "(not) a bit", "(not) in the least", "(not) in the slightest")))
        assertEquals("(not even) a bit of", Gloss.plain("(not even) a bit of"))
        assertEquals("(never) again", Gloss.plain("(never) again"))
        assertEquals("not in the least (with neg. verb)", Gloss.plain("not in the least (with neg. verb)"))
        assertEquals("(not) either (in a negative sentence)", Gloss.plain("(not) either (in a negative sentence)"))
        assertEquals("(with neg) by no means", Gloss.plain("(with neg) by no means"))
    }

    @Test
    fun `other notes about negatives still go`() {
        assertEquals("whether", Gloss.plain("whether (or not)"))
        assertEquals("to consume", Gloss.plain("to consume (with negative feelings)"))
        assertEquals("light", Gloss.plain("light (i.e. not heavy)"))
        // A kept note inside one that goes, goes with it.
        assertEquals("go", Gloss.plain("go (but (not) far)"))
    }

    @Test
    fun `no glosses is an empty meaning`() {
        assertEquals("", Gloss.brief(emptyList()))
    }

    @Test
    fun `a long first gloss gives way to the sense's shortest`() {
        // ライブハウス (#609): the first is a description, the second a meaning.
        assertEquals("live music club", Gloss.brief(listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")))
        assertEquals("open", Gloss.brief(listOf("open (car, collar, tournament, etc.)")))
        // A short first gloss leads as before: ちゃんと, 見る.
        assertEquals("perfectly; properly; exactly", Gloss.brief(listOf("perfectly", "properly", "exactly", "orderly")))
        assertEquals("to see; to look; to watch", Gloss.brief(listOf("to see", "to look", "to watch", "to view")))
    }

    @Test
    fun `a question keeps a first gloss that only its notes make long`() {
        // #1567's table, as the dictionary has each word's first sense: the question fell back to the
        // sense's shortest gloss, often another word's (来る asked "to arrive", 着く's).
        val questions = mapOf(
            listOf("to come (spatially or temporally)", "to approach", "to arrive") to "to come (spatially or temporally)",
            listOf("to get on (train, plane, bus, ship, etc.)", "to get in", "to board", "to take", "to embark") to
                "to get on (train, plane, bus, ship, etc.)",
            listOf("to fall (of rain, snow, ash, etc.)", "to come down") to "to fall (of rain, snow, ash, etc.)",
            listOf("to wear (from the shoulders down)", "to put on") to "to wear (from the shoulders down)",
            listOf("to go out (e.g. on an excursion or outing)", "to leave", "to depart", "to start", "to set out") to
                "to go out (e.g. on an excursion or outing)",
            listOf("early evening (usu. from 3pm to 6pm)", "dusk") to "early evening (usu. from 3pm to 6pm)",
            listOf("test (of ability, knowledge, etc.)", "exam", "examination", "quiz") to "test (of ability, knowledge, etc.); exam",
            listOf("cat (esp. the domestic cat, Felis catus)", "feline") to "cat (esp. the domestic cat, Felis catus)",
            listOf("illness (usu. excluding minor ailments, e.g. common cold)", "disease", "sickness") to
                "illness (usu. excluding minor ailments, e.g. common cold)",
            listOf("to take off (clothes, shoes, etc.)", "to undress") to "to take off (clothes, shoes, etc.)",
            listOf("I'm off (and will be back later)", "see you later") to "I'm off (and will be back later)",
        )
        for ((glosses, question) in questions) assertEquals(question, Gloss.brief(glosses, keepNotes = true))
    }

    @Test
    fun `a question drops notes that would bury its gloss`() {
        // 幼稚園: the note alone is twice a card's question.
        val kindergarten = listOf("kindergarten (in Japan, non-compulsory education from age 3 until primary school)", "preschool")
        assertEquals("kindergarten; preschool", Gloss.brief(kindergarten, keepNotes = true))
    }

    @Test
    fun `a question still gives way to a short gloss after a description`() {
        val livehouse = listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")
        assertEquals("live music club", Gloss.brief(livehouse, keepNotes = true))
        // Measured without its notes, a long gloss is still a description.
        val described = listOf("place where people gather to sing together (karaoke)", "karaoke box")
        assertEquals("karaoke box", Gloss.brief(described, keepNotes = true))
    }

    @Test
    fun `a gloss pin names a gloss as the dictionary writes it, or without its notes`() {
        val abiru = listOf("to dash over oneself (e.g. water)", "to take (e.g. shower)", "to bask in (e.g. the sun)")
        assertEquals(1, Gloss.pinned(abiru, "to take (e.g. shower)"))
        assertEquals(1, Gloss.pinned(abiru, "to take"))
        assertEquals(0, Gloss.pinned(abiru, "to dash over oneself (e.g. water)"))
        // Reworded, it's no gloss of the dictionary's.
        assertNull(Gloss.pinned(abiru, "to take (a shower)"))
        assertNull(Gloss.pinned(abiru, "to take a shower"))
    }
}
