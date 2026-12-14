package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BareSpeechTest {
    @Test
    fun `an English quote or the narrator saying something reads as speech`() {
        for (english in listOf(
            "\"Landed!\" I write back.",
            "\"Sure, sure!\"",
            "Then she turns. “Wait!”",
            "I ask a woman too.",
            "So I text Yuki that I'm here.",
            "I write back that I'm lost.",
            "Sorry, she says.",
        )) assertTrue(BareSpeech.reads(english), english)
    }

    @Test
    fun `thoughts, past reports and narration don't`() {
        for (english in listOf(
            "I think it's this way.",
            "I wonder if it's cold in Canada.",
            "Yuki said she was tired.",
            "She says she doesn't want anything, but she looked a little happy.",
            "We ask what's inside, then give it back.",
            "Okada-san tells me whatever I ask.",
            "Will they call before the autumn issue comes out?",
            "His name was Genki, which means \"lively.\"",
        )) assertFalse(BareSpeech.reads(english), english)
    }
}
