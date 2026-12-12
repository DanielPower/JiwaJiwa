package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WarmUpStopLineTest {
    @Test
    fun saysHowManyNewKanaTodayBrought() {
        assertEquals("15 new kana is enough for one day. They'll stick better after a night's sleep.", warmUpStopLine(15))
        assertEquals("10 new kana is enough for one day. They'll stick better after a night's sleep.", warmUpStopLine(10))
    }

    @Test
    fun pastTheAllowanceSaysWhatOneMoreCostsAndPastTwiceThatMoreComeTomorrow() {
        assertEquals(
            "15 new kana is enough for one day. They'll stick better after a night's sleep. Each new kana adds checks over the next few days.",
            warmUpStopLine(15, KanaOffer.Kind.CAUTION),
        )
        assertEquals(
            "30 new kana is enough for one day. They'll stick better after a night's sleep. More come tomorrow.",
            warmUpStopLine(30, KanaOffer.Kind.STOPPED),
        )
    }

    @Test
    fun theEndPageDoesNotSayTwiceThatChecksComeOverTheNextFewDays() {
        assertEquals(
            "Kana practice checks them again over the next few days, until they're clear: you read them at a glance. The words come back in the stories, to learn there.",
            warmUpKanaNote(KanaOffer.Kind.OPEN),
        )
        assertEquals("The words come back in the stories, to learn there.", warmUpKanaNote(KanaOffer.Kind.CAUTION))
    }

    @Test
    fun saysNothingWhenTodayBroughtNoNewKana() = assertNull(warmUpStopLine(0))

    @Test
    fun afterABreakSaysWhyNothingNewComesEvenWithNoNewKanaToday() = assertEquals(
        "After a break, today starts with the kana you've met already. New kana come once most of them are right.",
        warmUpStopLine(0, KanaOffer.Kind.AWAY),
    )
}
