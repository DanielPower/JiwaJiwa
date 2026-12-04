package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KanaTest {
    @Test
    fun `converts hepburn and kunrei romaji`() {
        val cases = mapOf(
            "taberu" to "たべる",
            "shinbun" to "しんぶん",
            "sinbun" to "しんぶん",
            "kitte" to "きって",
            "gakkou" to "がっこう",
            "kyou" to "きょう",
            "chotto" to "ちょっと",
            "tsukue" to "つくえ",
            "konnichiha" to "こんにちは",
            "kon'ya" to "こんや",
            "onna" to "おんな",
            "ja" to "じゃ",
            "jitensha" to "じてんしゃ",
            "matcha" to "まっちゃ",
            "fuyu" to "ふゆ",
            "ko-hi-" to "こーひー",
            "hon" to "ほん",
            "wo" to "を",
        )
        for ((romaji, kana) in cases) assertEquals(kana, Kana.romajiToHiragana(romaji), romaji)
    }

    @Test
    fun `rejects non-romaji`() {
        assertNull(Kana.romajiToHiragana("食べる"))
        assertNull(Kana.romajiToHiragana("qq"))
        assertNull(Kana.romajiToHiragana("to eat"))
    }

    @Test
    fun `search variants cover both kana scripts`() {
        assertEquals(listOf("ko-hi-", "こーひー", "コーヒー"), Kana.searchVariants("ko-hi-"))
        assertEquals(listOf("コーヒー", "こーひー"), Kana.searchVariants("コーヒー"))
        assertTrue("eat" in Kana.searchVariants("eat"))
        assertEquals(listOf("食べる"), Kana.searchVariants("食べる"))
    }

    @Test
    fun `a search ending as a particle is said also finds it as it's written`() {
        assertEquals(listOf("konbanwa", "こんばんわ", "コンバンワ", "こんばんは"), Kana.searchVariants("konbanwa"))
        assertTrue("こんにちは" in Kana.searchVariants("konnichiwa"))
        assertTrue("どこへ" in Kana.searchVariants("dokoe"))
        assertTrue("ほんを" in Kana.searchVariants("hon'o"))
        // The way it's written still works. A kana alone stays as it is: は alone would match most words.
        assertEquals(listOf("konbanha", "こんばんは", "コンバンハ"), Kana.searchVariants("konbanha"))
        assertEquals(listOf("wa", "わ", "ワ"), Kana.searchVariants("wa"))
        assertEquals(listOf("e", "え", "エ"), Kana.searchVariants("e"))
    }

    @Test
    fun `romaji typed without its long vowels finds the words with them`() {
        val tokyo = Kana.longVowels("tokyo")!!
        assertEquals("%と%きょ%", tokyo.like)
        for (form in listOf("とうきょう", "ときょう", "とおきょ", "とうきょうと")) assertTrue(tokyo.regex.containsMatchIn(form), form)
        assertTrue(tokyo.regex.matches("とうきょう"))
        assertFalse(tokyo.regex.containsMatchIn("とけいきょ"))
        assertEquals("%お%は%よ%", Kana.longVowels("ohayo")!!.like)
        assertTrue(Kana.longVowels("ohayo")!!.regex.matches("おはよう"))
        assertTrue(Kana.longVowels("sense")!!.regex.matches("せんせい"))
        assertNull(Kana.longVowels("sensei"))
        assertTrue(Kana.longVowels("sensee")!!.regex.matches("せんせい"))
        assertEquals("%せんせ_%", Kana.longVowels("sensee")!!.like)
        // A long vowel at the end needs no pattern of its own: にんじゃ starts what it finds.
        assertNull(Kana.longVowels("ninja")!!.like)
        assertTrue(Kana.longVowels("arigato")!!.regex.matches("ありがとう"))
    }

    @Test
    fun `katakana's long mark and long a, i and e are found too`() {
        // Forms are matched as hiragana, so コーヒー is こーひー.
        val kohi = Kana.longVowels("kohi")!!
        assertEquals("%こ%ひ%", kohi.like)
        assertEquals("%コ%ヒ%", kohi.katakanaLike)
        assertTrue(kohi.regex.matches("こーひー"))
        assertTrue(Kana.longVowels("keki")!!.regex.matches("けーき"))
        assertTrue(Kana.longVowels("okasan")!!.regex.matches("おかあさん"))
        assertTrue(Kana.longVowels("okasan")!!.regex.matches("おかさん"))
        assertTrue(Kana.longVowels("ojisan")!!.regex.matches("おじいさん"))
        assertTrue(Kana.longVowels("onesan")!!.regex.matches("おねえさん"))
        assertTrue(Kana.longVowels("onesan")!!.regex.matches("おねいさん"))
        // Borrowed sounds stay whole and take a long vowel after them: パーティー, ファーム.
        assertTrue(Kana.longVowels("pathi")!!.regex.matches("ぱーてぃー"))
        assertTrue(Kana.longVowels("famu")!!.regex.matches("ふぁーむ"))
        // A long vowel already typed isn't lengthened again; only お could still be long.
        assertEquals("お[うおー]?かあさん", Kana.longVowels("okaasan")!!.regex.pattern)
        assertEquals("お[うおー]?ね[えい]さん", Kana.longVowels("oneesan")!!.regex.pattern)
    }

    @Test
    fun `long vowels are only tried where one could be`() {
        // Already typed long, or before ん.
        assertNull(Kana.longVowels("toukyou"))
        assertNull(Kana.longVowels("hon"))
        // A kana alone stays as it is, and English isn't romaji.
        assertNull(Kana.longVowels("to"))
        assertNull(Kana.longVowels("to eat"))
    }
}
