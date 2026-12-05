package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun `a brief meaning always keeps the first gloss, however long`() {
        val long = "to be in a state of being slightly surprised"
        assertEquals(long, Gloss.brief(listOf(long, "to wonder")))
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
    fun `no glosses is an empty meaning`() {
        assertEquals("", Gloss.brief(emptyList()))
    }
}
