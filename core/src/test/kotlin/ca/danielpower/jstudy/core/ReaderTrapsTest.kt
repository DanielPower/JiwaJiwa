package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Everyday Japanese the tokenizer once misread, read with the real
 * dictionary, so a story can say it without a pin or a reword. Needs the
 * dictionary built (python3 tools/dictionary/build_dictionary.py), so it's
 * skipped where it isn't.
 */
class ReaderTrapsTest {
    /** In [text], the word written [surface] has dictionary form [lemma] and reading [reading], and is the entry read [kana]. */
    private data class Case(val text: String, val surface: String, val lemma: String, val reading: String, val kana: String?, val grammar: String? = null)

    private val cases = listOf(
        Case("何時に起きた？", "何時", "何時", "なんじ", "なんじ"),
        // 本 after 何 is said ぼん, as after 三 (#1211), and stays the counter 本.
        Case("細い糸が何本も上に出ている。", "本", "本", "ぼん", "ほん"),
        Case("細い糸が何本も上に出ている。", "何", "何", "なん", "なん"),
        // Any counter after 何 takes the sound it has after 三 (CounterSounds, #1213).
        Case("ビールを何杯飲んだ？", "杯", "杯", "ばい", "はい"),
        Case("猫が何匹いる？", "匹", "匹", "びき", "ひき"),
        Case("部屋は何階？", "階", "階", "がい", "かい"),
        Case("何回も見た。", "回", "回", "かい", "かい"),
        // ははは is one laugh, not three topic markers (#1211).
        Case("「ははは。それでいいよ。」", "ははは", "ははは", "ははは", "ハハハ"),
        // An hour is the number and 時, the number said as it is before 時.
        Case("朝の九時。", "九", "九", "く", "きゅう"),
        Case("朝の九時。", "時", "時", "じ", "じ"),
        Case("夜の四時。", "四", "四", "よ", "し"),
        Case("十一時だよ。", "一", "一", "いち", "いち"),
        Case("マンガを描いた。", "描いた", "描く", "かいた", "えがく"),
        // 描く's everyday reading reaches its ～方 too (#1422).
        Case("プロの線の描き方を見た。", "描き方", "描く", "かきかた", "えがく"),
        Case("弦が切れた。", "弦", "弦", "げん", "げん"),
        Case("ギターを弾きたい。", "弾きたい", "弾く", "ひきたい", "ひく"),
        Case("ギターを弾きました。", "弾きました", "弾く", "ひきました", "ひく"),
        Case("ギターが弾けない。", "弾けない", "弾く", "ひけない", "ひく", "potential"),
        Case("ギターが弾ける人。", "弾ける", "弾く", "ひける", "ひく", "potential"),
        Case("明日は休めない。", "休めない", "休む", "やすめない", "やすむ", "potential"),
        Case("歌が聞けた。", "聞けた", "聞く", "きけた", "きく", "potential"),
        Case("絵が描けた。", "描けた", "描く", "かけた", "えがく", "potential"),
        Case("明日、来られますか？", "来られます", "来る", "こられます", "くる", "potential"),
        // 来る's potential (or passive) and causative, in kanji or kana, are 来る read こ (#873), not 来す, こす or こる.
        Case("明日、来られる？", "来られる", "来る", "こられる", "くる", "potential"),
        Case("明日、こられる？", "こられる", "くる", "こられる", "くる", "potential"),
        Case("こられない。", "こられない", "くる", "こられない", "くる", "potential"),
        Case("弟を来させる。", "来させる", "来る", "こさせる", "くる", "causative"),
        Case("弟をこさせる。", "こさせる", "くる", "こさせる", "くる", "causative"),
        Case("弟を来させた。", "来させた", "来る", "こさせた", "くる", "causative"),
        Case("弟を来させて、待った。", "来させて", "来る", "こさせて", "くる", "causative"),
        Case("弟を来させない。", "来させない", "来る", "こさせない", "くる", "causative"),
        Case("弟を来させます。", "来させます", "来る", "こさせます", "くる", "causative"),
        Case("弟は、こさせられる。", "こさせられる", "くる", "こさせられる", "くる", "causative"),
        Case("弟は、こさせられる。", "こさせられる", "くる", "こさせられる", "くる", "passive"),
        Case("母に来させられた。", "来させられた", "来る", "こさせられた", "くる", "causative"),
        Case("母に来させられた。", "来させられた", "来る", "こさせられた", "くる", "passive"),
        // But ここさ is ここ and the particle さ, and 子させ is 子 and する's させ.
        Case("ここさ、いいよね。", "ここ", "ここ", "ここ", "ここ"),
        Case("子させた。", "させた", "する", "させた", "する", "causative"),
        Case("勝ったら、ラーメンだ！", "勝ったら", "勝つ", "かったら", "かつ"),
        // おる after て is the humble いる, a word of its own (#1159), which the 敬語 lesson teaches.
        Case("支配人を、しております。", "おります", "おる", "おります", "おる", "keigo"),
        Case("支配人を、しております。", "して", "する", "して", "する"),
        // But a plain ～ておる speaks up to no one: it stays the verb's ～ている.
        Case("ここに住んでおる。", "住んでおる", "住む", "すんでおる", "すむ", "te-iru"),
        Case("ありがとうって言った。", "ありがとう", "ありがとう", "ありがとう", "ありがとう"),
        Case("よし、行こう！", "よし", "よし", "よし", "よし"),
        Case("いつか、行きたい。", "いつか", "いつか", "いつか", "いつか"),
        Case("すごい！いい！", "いい", "いい", "いい", "いい"),
        Case("はい！いいですよ！", "いいです", "いい", "いいです", "いい"),
        // いい before じゃん or じゃない is "good" too, after ！ or … as much as anywhere.
        Case("カナダ！いいじゃん！", "いいじゃん", "いい", "いいじゃん", "いい", "jan"),
        Case("夏の雪…いいじゃん！", "いいじゃん", "いい", "いいじゃん", "いい", "jan"),
        Case("ユキの言葉！いいじゃん！", "いいじゃん", "いい", "いいじゃん", "いい", "jan"),
        Case("いいじゃない！", "いい", "いい", "いい", "いい"),
        Case("それはよくないよ。", "よくない", "いい", "よくない", "よい", "nai"),
        Case("いいじゃありませんか。", "いい", "いい", "いい", "いい"),
        // だけじゃない and だけじゃありません: だけ and the negative of だ, plain or polite.
        // で between a noun and また is the particle, not だ's ～て (#1590).
        Case("帰って、部屋でまたベースを弾いた。", "で", "で", "で", null, "de"),
        Case("ゲームだけじゃない。", "じゃない", "じゃ", "じゃない", null, "janai"),
        Case("ゲームだけじゃありません。", "じゃありません", "じゃ", "じゃありません", null, "janai"),
        Case("ゲームだけじゃありません。", "だけ", "だけ", "だけ", null, "dake"),
        // じゃ and では after から or だけ before ない or ある are the negative of だ too, a comma between or not (#912);
        // before anything else, だけでは stays as it was, not "isn't".
        Case("好きだからじゃありません。", "じゃありません", "じゃ", "じゃありません", null, "janai"),
        Case("強いからじゃないです。", "じゃないです", "じゃ", "じゃないです", null, "janai"),
        Case("ほかの人からじゃなくて。", "じゃなく", "じゃ", "じゃなく", null, "janai"),
        Case("好きだからではない。", "ではない", "で", "ではない", null, "janai"),
        Case("好きだからではない。", "から", "から", "から", null, "kara-because"),
        Case("先生のためだけでは、ありませんよ。", "だけ", "だけ", "だけ", null, "dake"),
        Case("先生のためだけでは、ありませんよ。", "では", "で", "では", null, "janai"),
        Case("先生のためだけでは、ありませんよ。", "ありません", "ある", "ありません", "ある", "janai"),
        Case("お金だけじゃ、ない。", "じゃ", "じゃ", "じゃ", null, "janai"),
        Case("話だけでは、届かない。", "だけで", "だけ", "だけで", null, "dake"),
        Case("バンドでは、ないです。", "ないです", "ない", "ないです", "ない", "janai"),
        Case("会社に行ってたんだって。", "ん", "ん", "ん", null, "n-desu"),
        // One tap, the whole of ～かもしれない.
        Case("雨かもしれません。", "かもしれません", "かも", "かもしれません", null, "kamoshirenai"),
        Case("駅まで送りに行く。", "送り", "送る", "おくり", "おくる", "ni-iku"),
        Case("祭りに行く。", "祭り", "祭り", "まつり", "まつり"),
        Case("もう、終わり？", "終わり", "終わり", "おわり", "おわり"),
        Case("あの方は先生です。", "方", "方", "かた", "かた"),
        Case("もしもし、ハル？", "もしもし", "もしもし", "もしもし", "もしもし"),
        // そうですね is a word, "that's right", but not the ～そう of looks like.
        Case("そうですね。いいですよ。", "そうですね", "そうですね", "そうですね", "そうですね"),
        Case("おいしそうですね。", "ね", "ね", "ね", null, "ne"),
        // ～方 is the verb and "how to", whether the tokenizer knows the noun (使い方) or not (行き方).
        Case("炊飯器の使い方がわからない。", "使い方", "使う", "つかいかた", "つかう", "kata"),
        Case("カレーの作り方を教えて。", "作り方", "作る", "つくりかた", "つくる", "kata"),
        Case("駅への行き方。", "行き方", "行く", "いきかた", "いく", "kata"),
        Case("「洗い方は、上から。」", "洗い方", "洗う", "あらいかた", "あらう", "kata"),
        Case("これが作り方です。", "です", "です", "です", null, "desu"),
        // Nouns ending in 方 that aren't a stem and ～方 stay words.
        Case("夕方に帰る。", "夕方", "夕方", "ゆうがた", "ゆうがた"),
        Case("仕方がない。", "仕方", "仕方", "しかた", "しかた"),
        Case("日本に来た。", "日本", "日本", "にほん", "にほん"),
        // 一日 is the 1st after a month, and "one day" anywhere else; both are words, though いちにち is its pieces read in turn.
        Case("九月一日、日曜日。", "一日", "一日", "ついたち", "ついたち"),
        Case("十月一日に走る。", "一日", "一日", "ついたち", "ついたち"),
        Case("今日は一日、家にいた。", "一日", "一日", "いちにち", "いちにち"),
        Case("一日に一回走る。", "一日", "一日", "いちにち", "いちにち"),
        // Half past is the hour and 半, not the tokenizer's 時半; 半 after a counter is a word, not a suffix.
        Case("五時半に起きた。", "半", "半", "はん", "はん"),
        Case("五時半に起きた。", "時", "時", "じ", "じ"),
        Case("一時間半。", "半", "半", "はん", "はん"),
        Case("お大事に。", "お大事に", "お大事に", "おだいじに", "おだいじに"),
        // ごろ after a time is grammar, in kana or kanji.
        Case("七時ごろ起きた。", "ごろ", "ごろ", "ごろ", null, "goro"),
        Case("五時頃に走る。", "頃", "頃", "ごろ", null, "goro"),
        // ころ in kana is the word 頃, as in kanji.
        Case("子供のころ、速かった。", "ころ", "ころ", "ころ", "ころ"),
        Case("子供の頃、速かった。", "頃", "頃", "ころ", "ころ"),
        // ～中 is the noun and the point, whether the tokenizer knows the whole (仕事中, 一日中) or not (練習中).
        Case("練習中だよ。", "中", "中", "ちゅう", null, "chuu"),
        Case("仕事中に電話した。", "仕事", "仕事", "しごと", "しごと"),
        Case("仕事中に電話した。", "中", "中", "ちゅう", null, "chuu"),
        Case("一日中雨だった。", "一日", "一日", "いちにち", "いちにち"),
        Case("一日中雨だった。", "中", "中", "じゅう", null, "chuu"),
        Case("一日中走った。", "中", "中", "じゅう", null, "chuu"),
        Case("一年中暑い。", "中", "中", "じゅう", null, "chuu"),
        // Words that end in 中 but aren't a noun and ～中 stay words.
        Case("途中で止まった。", "途中", "途中", "とちゅう", "とちゅう"),
        Case("背中が痛い。", "背中", "背中", "せなか", "せなか"),
        Case("毎日、聞いてる。", "毎日", "毎日", "まいにち", "まいにち"),
        Case("「です、ます」は大事。", "ます", "ます", "ます", null, "masu"),
        Case("ご、ごめん。", "ご", "ご", "ご", null),
        // は and ね before a pause are the two particles, not the verb はねる; a real はねる stays a verb.
        Case("あの家はね、いい家だよ。", "は", "は", "は", null, "wa"),
        Case("あの家はね、いい家だよ。", "ね", "ね", "ね", null, "ne"),
        Case("私はね、行く。", "ね", "ね", "ね", null, "ne"),
        Case("これはね…", "ね", "ね", "ね", null, "ne"),
        Case("あの家はね", "ね", "ね", "ね", null, "ne"),
        Case("私がね、行く。", "ね", "ね", "ね", null, "ne"),
        Case("私もね、行く。", "ね", "ね", "ね", null, "ne"),
        Case("ここでね、待つ。", "ね", "ね", "ね", null, "ne"),
        Case("ここにね、いる。", "ね", "ね", "ね", null, "ne"),
        Case("君とね、行く。", "ね", "ね", "ね", null, "ne"),
        Case("水がはねた。", "はねた", "はねる", "はねた", "はねる"),
        Case("水がはねて、落ちた。", "はねて", "はねる", "はねて", "はねる"),
        Case("水がはねる。", "はねる", "はねる", "はねる", "はねる"),
        // も after a word and before もう is the particle, not a stutter.
        Case("手も、もう大丈夫だ。", "も", "も", "も", null, "mo"),
        Case("スマホを見た。", "スマホ", "スマホ", "すまほ", "スマホ"),
        Case("スマホで、写真を撮った。", "スマホ", "スマホ", "すまほ", "スマホ"),
        Case("スマホで、写真を撮った。", "で", "で", "で", null, "de"),
        // 何 said なん is still the word 何 (なに).
        Case("これは何ですか？", "何", "何", "なん", "なに"),
        Case("何の仕事？", "何", "何", "なん", "なに"),
        Case("何を食べる？", "何", "何", "なに", "なに"),
        Case("アレックス、ゲーム好き？", "好き", "好き", "すき", "すき"),
        Case("行ったことはない。", "ことは", "こと", "ことは", null, "ta-koto-ga-aru"),
        Case("大きすぎ！", "すぎ", "すぎる", "すぎ", null, "sugiru"),
        Case("練習しすぎ。", "すぎ", "すぎる", "すぎ", null, "sugiru"),
        // A stem the tokenizer takes for a noun (急ぎ) before すぎ, which it takes for a name.
        Case("急ぎすぎです。", "急ぎ", "急ぐ", "いそぎ", "いそぐ", "sugiru"),
        Case("急ぎすぎ。", "すぎ", "すぎる", "すぎ", null, "sugiru"),
        Case("部屋に入っちゃだめだよ。", "ちゃ", "ちゃ", "ちゃ", null, "te-wa-ikenai"),
        // The polite ～ちゃう and ～じゃう, which the tokenizer sometimes cuts into ちゃ, い and ます (#917), are ～てしまう like the plain ones.
        Case("宿題を忘れちゃいました。", "忘れちゃいました", "忘れる", "わすれちゃいました", "わすれる", "te-shimau"),
        Case("忘れちゃいます。", "忘れちゃいます", "忘れる", "わすれちゃいます", "わすれる", "te-shimau"),
        Case("忘れちゃいません。", "忘れちゃいません", "忘れる", "わすれちゃいません", "わすれる", "te-shimau"),
        Case("本を読んじゃいました。", "読んじゃいました", "読む", "よんじゃいました", "よむ", "te-shimau"),
        Case("読んじゃいます。", "読んじゃいます", "読む", "よんじゃいます", "よむ", "te-shimau"),
        Case("読んじゃいません。", "読んじゃいません", "読む", "よんじゃいません", "よむ", "te-shimau"),
        Case("帰っちゃいました。", "帰っちゃいました", "帰る", "かえっちゃいました", "かえる", "te-shimau"),
        Case("忘れてしまいました。", "忘れてしまいました", "忘れる", "わすれてしまいました", "わすれる", "te-shimau"),
        Case("忘れてしまいます。", "忘れてしまいます", "忘れる", "わすれてしまいます", "わすれる", "te-shimau"),
        Case("忘れてしまいません。", "忘れてしまいません", "忘れる", "わすれてしまいません", "わすれる", "te-shimau"),
        Case("静かに歩いた。", "に", "に", "に", null, "ku-adverb"),
        Case("楽しそうに歌った。", "に", "に", "に", null, "ku-adverb"),
        Case("ソラの笑う声。", "の", "の", "の", null, "no"),
        Case("店が変わったって聞いた。", "変わった", "変わる", "かわった", "かわる", "ta"),
        Case("店が変わったって聞いた。", "って", "って", "って", null, "tte"),
        Case("天気がよさそう。", "よさそう", "いい", "よさそう", "よい", "sou-looks"),
        // The そう of hearsay after a plain form is grammar, not the word そう; 来たそう is 来る's past, not 来たす.
        Case("去年から来るそうだよ。", "そうだ", "そう", "そうだ", null, "sou-hearsay"),
        Case("雨だそうだ。", "そうだ", "そう", "そうだ", null, "sou-hearsay"),
        Case("来たそうだ。", "来た", "来る", "きた", "くる"),
        Case("来たそうだ。", "そうだ", "そう", "そうだ", null, "sou-hearsay"),
        // But not the そう of looks like, after a stem or a word like 元気, nor the word そう, nor 来たす itself.
        Case("雨が降りそうだ。", "降りそうだ", "降りる", "おりそうだ", "おりる", "sou-looks"),
        Case("おいしそうだね。", "おいしそうだ", "おいしい", "おいしそうだ", "おいしい", "sou-looks"),
        Case("元気そうだね。", "元気", "元気", "げんき", "げんき"),
        Case("元気そうだね。", "だ", "だ", "だ", null, "sou-looks"),
        Case("そうだね。", "そう", "そう", "そう", "そう"),
        Case("そうか。", "そう", "そう", "そう", "そう"),
        Case("そう思う。", "そう", "そう", "そう", "そう"),
        Case("支障を来たす。", "来たす", "来たす", "きたす", "きたす"),
        // 物 that no point explains is the word "thing", not grammar.
        Case("中の物を聞く。", "物", "物", "もの", "もの"),
        Case("誰かの大事な物だ。", "物", "物", "もの", "もの"),
        Case("食べ物が好きだ。", "食べ物", "食べ物", "たべもの", "たべもの"),
        Case("ビール、飲んじゃう。", "飲んじゃう", "飲む", "のんじゃう", "のむ", "te-shimau"),
        // えっと is "um", alone or before a comma, not えっ and the quoting と.
        Case("えっと…", "えっと", "えっと", "えっと", "えっと"),
        Case("えっと、コーヒー、飲む？", "えっと", "えっと", "えっと", "えっと"),
        // だし after a noun, ending the clause, is だ and the listing し, not 出汁, soup stock.
        Case("ここは部屋の近くだし。", "し", "し", "し", null, "shi"),
        Case("ここは部屋の近くだし。", "近く", "近く", "ちかく", "ちかく"),
        // やろう straight after a noun is やる's "let's", not the listing や and ろう, wax.
        Case("夜、ここでゲームやろう！", "やろう", "やる", "やろう", "やる", "volitional"),
        // ～ないで ending a request is ～ないで, whatever comes after it.
        Case("押さないで。横に引くの。", "押さないで", "押す", "おさないで", "おす", "naide"),
        // The New Year greeting is one phrase, said short among friends: not 開ける, "open", and おめでとう.
        Case("あけましておめでとう！", "あけましておめでとう", "あけましておめでとう", "あけましておめでとう", "あけましておめでとうございます"),
        Case("あけましておめでとうございます。", "あけましておめでとうございます", "あけましておめでとうございます", "あけましておめでとうございます", "あけましておめでとうございます"),
        Case("木村さん|「いつ、結婚するの？」", "いつ", "いつ", "いつ", "いつ"),
        // いただきます on its own before a meal is the greeting, not a polite form of いただく.
        Case("みんなで、「いただきます！」", "いただきます", "いただきます", "いただきます", "いただきます"),
        Case("これ、いただきます。", "いただきます", "いただく", "いただきます", "いただく", "masu"),
        // かしこまりました is the set phrase "certainly", not a polite form of かしこまる.
        Case("かしこまりました。", "かしこまりました", "かしこまりました", "かしこまりました", "かしこまりました"),
        // So is the apology 申し訳ございません: ござる has no point of its own.
        Case("申し訳ございません。", "申し訳ございません", "申し訳ございません", "もうしわけございません", "もうしわけございません"),
        // の下で is "under", した and the で of where, not もと and だ.
        Case("机の下で、寝た。", "下", "下", "した", "した"),
        Case("机の下で、寝た。", "で", "で", "で", null, "de"),
        // すいてる after お腹 is すく, hungry, not 吸う.
        Case("お腹すいてるかな。", "すいてる", "すく", "すいてる", "すく", "te-iru"),
        Case("お腹がすいてる？", "すいてる", "すく", "すいてる", "すく", "te-iru"),
        // ～なきゃだめなんだって: ～なきゃ, then だめ, not an unknown ゃだめなんだって.
        Case("家にいなきゃだめなんだって。", "いなきゃ", "いる", "いなきゃ", "いる", "nakereba"),
        Case("家にいなきゃだめなんだって。", "だめ", "だめ", "だめ", "だめ"),
        // 本当は is 本当 and は, not one word the dictionary doesn't have.
        // Learned as 本当に (#1362), so that's its dictionary form.
        Case("本当は、行きたい。", "本当", "本当に", "ほんとう", "ほんとう"),
        Case("本当は、行きたい。", "は", "は", "は", null, "wa"),
        // 木の下 is 木, の and 下, "under the tree", not このした.
        Case("木の下に座った。", "木", "木", "き", "き"),
        Case("木の下に座った。", "下", "下", "した", "した"),
        // And the で after it is where, not だ.
        Case("木の下で、待った。", "下", "下", "した", "した"),
        Case("木の下で、待った。", "で", "で", "で", null, "de"),
        // A table's lone あの is "that", not the "um" of a pause.
        Case("あの", "あの", "あの", "あの", "あの"),
        // And so is あの before an adjective, even after a comma.
        Case("また、あの黒いかばん。", "あの", "あの", "あの", "あの"),
        Case("あの大きな店。", "あの", "あの", "あの", "あの"),
        // But before a pause it's the filler, "um".
        Case("あの、すみません。", "あの", "あの", "あの", null, "filler"),
        Case("あの、大きいね。", "あの", "あの", "あの", null, "filler"),
        Case("あ、あの…それは。", "あの", "あの", "あの", null, "filler"),
        Case("あの？", "あの", "あの", "あの", null, "filler"),
        // カレー before a comma is the food, not a name.
        Case("ここのカレー、うまいよ。", "カレー", "カレー", "かれー", "カレー"),
        Case("…カレー、食べたい。", "カレー", "カレー", "かれー", "カレー"),
        // A noun the tokenizer knows only in kanji, written in kana, is that noun, not と, しょ and かん.
        Case("『としょかん』です。", "としょかん", "としょかん", "としょかん", "としょかん"),
        // A small kana from じゃ or ～ましょう doesn't make a run a noun: these stay as they were.
        Case("そうじゃない。", "じゃない", "じゃ", "じゃない", null, "janai"),
        Case("としょかんにいきましょう。", "いきましょう", "いく", "いきましょう", "いく", "mashou"),
        // A color before の that stands for a thing is the noun, not the stem of 茶色い.
        Case("茶色のと、黄色いのがあった。", "茶色", "茶色", "ちゃいろ", "ちゃいろ"),
        Case("茶色のがいい。", "茶色", "茶色", "ちゃいろ", "ちゃいろ"),
        // 黄色い服 after 「 is 黄色い and 服, not 黄色 and い服, an old spelling of 衣服.
        Case("「黄色い服は、着たことがない。」", "黄色い", "黄色い", "きいろい", "きいろい"),
        Case("「赤い服を着た。」", "服", "服", "ふく", "ふく"),
        // But only where the noun and い is an adjective: 犬い isn't, so 犬 stays.
        Case("「犬い服。」", "犬", "犬", "いぬ", "いぬ"),
        // 物 after an adjective or verb is the word "thing", even with だ after it when the sentence goes on.
        Case("「つまらない物だけど。」", "物", "物", "もの", "もの"),
        Case("欲しい物がある。", "欲しい", "欲しい", "ほしい", "ほしい"),
        Case("欲しい物がある。", "物", "物", "もの", "もの"),
        Case("買ったものを見せた。", "もの", "もの", "もの", "もの"),
        // ～てほしい is one tap on the verb, and ほしい after a thing stays the word 欲しい.
        Case("みんなに来てほしい。", "来てほしい", "来る", "きてほしい", "くる", "te-hoshii"),
        Case("何もしてほしくない。", "してほしくない", "する", "してほしくない", "する", "te-hoshii"),
        Case("ケーキがほしい。", "ほしい", "ほしい", "ほしい", "ほしい"),
        // オープンマイク, which JMdict lacks, is our own entry, one word and not オープン and マイク (#725).
        Case("明日、オープンマイクがある。", "オープンマイク", "オープンマイク", "おーぷんまいく", "オープンマイク"),
        Case("オープンマイクで歌った。", "オープンマイク", "オープンマイク", "おーぷんまいく", "オープンマイク"),
        Case("オープンマイク？", "オープンマイク", "オープンマイク", "おーぷんまいく", "オープンマイク"),
        // Set phrases the dictionary has whole, which the tokenizer splits (#649).
        Case("お願いします。", "お願いします", "お願いします", "おねがいします", "おねがいします"),
        Case("おねがいします。", "おねがいします", "おねがいします", "おねがいします", "おねがいします"),
        Case("これ、お願いします。", "お願いします", "お願いします", "おねがいします", "おねがいします"),
        Case("よろしくお願いします。", "よろしくお願いします", "よろしく", "よろしくおねがいします", "よろしくおねがいします"),
        Case("一緒に行こう。", "一緒に", "一緒に", "いっしょに", "いっしょに"),
        Case("いっしょに行こう。", "いっしょに", "いっしょに", "いっしょに", "いっしょに"),
        Case("すぐに来て。", "すぐに", "すぐ", "すぐに", "すぐに"),
        // 一人で is "alone", but one person and で before 十分, "one is enough".
        Case("一人で行った。", "一人で", "一人", "ひとりで", "ひとりで"),
        Case("ひとりで行った。", "ひとりで", "ひとり", "ひとりで", "ひとりで"),
        Case("一人で十分。", "一人", "一人", "ひとり", "ひとり"),
        // 十分 is still "enough" where it isn't a time (#1096), and 自分, 半分 and 気分 are words of their own.
        Case("一人で十分。", "十分", "十分", "じゅうぶん", "じゅうぶん"),
        Case("十分だ。", "十分", "十分", "じゅうぶん", "じゅうぶん"),
        Case("もう十分だ。", "十分", "十分", "じゅうぶん", "じゅうぶん"),
        Case("十分では足りない。", "十分", "十分", "じゅうぶん", "じゅうぶん"),
        Case("十分な時間がある。", "十分", "十分", "じゅうぶん", "じゅうぶん"),
        Case("自分の部屋。", "自分", "自分", "じぶん", "じぶん"),
        Case("半分くらい。", "半分", "半分", "はんぶん", "はんぶん"),
        Case("気分がいい。", "気分", "気分", "きぶん", "きぶん"),
        // A number and 分 are minutes, 分 the word ふん however it's said; 分の before a number is the fraction.
        Case("四時五十分の、一番のバスだ。", "分", "分", "ぷん", "ふん"),
        Case("四時五十分の、一番のバスだ。", "の", "の", "の", null, "no"),
        Case("毎朝の十五分だけだ。", "分", "分", "ふん", "ふん"),
        Case("一分待って。", "一", "一", "いっ", "いち"),
        Case("三分の一を食べた。", "分の", "分の", "ぶんの", "ぶんの"),
        Case("一人で十分。", "で", "で", "で", null, "de"),
        // でも after a noun softens a suggestion (お茶でも, tea or something), but 家でも is "at home too".
        Case("お茶でも飲みませんか。", "でも", "でも", "でも", null, "demo"),
        Case("ラーメンでも食べに行こう。", "でも", "でも", "でも", null, "demo"),
        Case("家でも、飲む。", "で", "で", "で", null, "de"),
        // After a number, 一人で is part of the count (十一人で, eleven people), and 二十 isn't はたち, twenty years old.
        Case("十一人で行った。", "一", "一", "いち", "いち"),
        Case("十一人で行った。", "人", "人", "にん", "にん"),
        Case("十一人で行った。", "で", "で", "で", null, "de"),
        Case("二十一人で来た。", "十", "十", "じゅう", "じゅう"),
        // で after a count is the particle, before a comma too, not だ's ～て.
        Case("二人で、電車を見た。", "で", "で", "で", null, "de"),
        Case("三人で決めよう。", "で", "で", "で", null, "de"),
        Case("三日で、終わる。", "で", "で", "で", null, "de"),
        // です after a particle is "is", not part of the particle.
        Case("誰にですか？", "に", "に", "に", null, "ni"),
        Case("誰にですか？", "です", "です", "です", null, "desu"),
        // 誰か is "someone", but 誰かな is 誰 and かな, "I wonder who", and 誰か分からない is 誰 and the か of a question, "I
        // don't know who". Before 分かる it's still "someone" (誰か分かる人, someone who knows).
        Case("誰か来た。", "誰か", "誰か", "だれか", "だれか"),
        Case("だれか来た。", "だれか", "だれか", "だれか", "だれか"),
        Case("誰かな。", "誰", "誰", "だれ", "だれ"),
        Case("誰か分からない。", "誰", "誰", "だれ", "だれ"),
        Case("誰か分からない。", "か", "か", "か", null, "ka"),
        Case("誰かわからない。", "誰", "誰", "だれ", "だれ"),
        Case("誰か分かる人いる？", "誰か", "誰か", "だれか", "だれか"),
        // Words the dictionary has whole that the tokenizer splits into pieces you know (#855). 何か and どこか are
        // "something" and "somewhere", but not before かな ("I wonder what"), before 分からない ("I don't know what"),
        // nor ending a statement (これは何か。, "what is it?"); and 何か月 and 何か所 count months and places.
        Case("何か、飲む？", "何か", "何か", "なにか", "なにか"),
        Case("何か食べる？", "何か", "何か", "なにか", "なにか"),
        Case("他に何か？", "何か", "何か", "なにか", "なにか"),
        Case("何か知ってる？", "何か", "何か", "なにか", "なにか"),
        Case("歌ったら、何か違う。", "何か", "何か", "なにか", "なにか"),
        Case("なにかを入れた。", "なにか", "なにか", "なにか", "なにか"),
        Case("何かな。", "何", "何", "なに", "なに"),
        Case("何かな。", "かな", "か", "かな", null, "kana"),
        Case("何か分からない。", "何", "何", "なに", "なに"),
        Case("これは何か。", "何", "何", "なに", "なに"),
        Case("何か月？", "何", "何", "なん", "なん"),
        Case("何か所ある？", "何", "何", "なん", "なん"),
        Case("どこかで、鳥の声がする。", "どこか", "どこか", "どこか", "どこか"),
        Case("どこか行こう。", "どこか", "どこか", "どこか", "どこか"),
        Case("米は、どこかな。", "どこ", "どこ", "どこ", "どこ"),
        Case("どこか分からない。", "どこ", "どこ", "どこ", "どこ"),
        // 今まで is "until now", but after a から in its clause the まで pairs with it: 朝から今まで, from morning until now.
        Case("今まで、ありがとう。", "今まで", "今まで", "いままで", "いままで"),
        Case("今までの話。", "今まで", "今まで", "いままで", "いままで"),
        Case("朝から今まで待った。", "今", "今", "いま", "いま"),
        Case("今から、作ります。", "今から", "今から", "いまから", "いまから"),
        // 急に and 確かに are "suddenly" and "certainly", but before なる it's 急 or 確か becoming so.
        Case("前の車が、急に止まった。", "急に", "急に", "きゅうに", "きゅうに"),
        Case("道が急になった。", "急", "急", "きゅう", "きゅう"),
        Case("確かに、そうだね。", "確かに", "確かに", "たしかに", "たしかに"),
        Case("確かになった。", "確か", "確か", "たしか", "たしか"),
        // たまに is "now and then", not 玉, a ball, and に.
        Case("たまに行く。", "たまに", "たまに", "たまに", "たまに"),
        // 何でも is "anything", whether the tokenizer gives でも or で and も.
        Case("ここは、何でもある。", "何でも", "何でも", "なんでも", "なんでも"),
        Case("何でもいい。", "何でも", "何でも", "なんでも", "なんでも"),
        Case("何でもない。", "何でも", "何でも", "なんでも", "なんでも"),
        Case("なにか食べる？", "なにか", "なにか", "なにか", "なにか"),
        // 早く on its own is the adverb "early, soon", learned as 早い (#1566); before ない or なる it's 早い's form.
        Case("早く起きた。", "早く", "早い", "はやく", "はやく"),
        Case("早くして！", "早く", "早い", "はやく", "はやく"),
        Case("早くない。", "早くない", "早い", "はやくない", "はやい", "nai"),
        Case("早くなった。", "早く", "早い", "はやく", "はやい", "naru"),
        // よかったら opening a sentence is "if you like"; after a noun it's 良い and ～たら.
        Case("良かったら、来て。", "良かったら", "良かったら", "よかったら", "よかったら"),
        Case("よかったら、来て。", "よかったら", "よかったら", "よかったら", "よかったら"),
        Case("もし良かったら、来て。", "良かったら", "良かったら", "よかったら", "よかったら"),
        Case("もしよかったら、来て。", "よかったら", "よかったら", "よかったら", "よかったら"),
        Case("もしもよかったら、どうぞ。", "よかったら", "よかったら", "よかったら", "よかったら"),
        Case("天気が良かったら、行く。", "良かったら", "いい", "よかったら", "よい", "tara"),
        Case("男の人が来た。", "男の人", "男の人", "おとこのひと", "おとこのひと"),
        Case("女の人が来た。", "女の人", "女の人", "おんなのひと", "おんなのひと"),
        // たち after a noun is ～達, "more than one", a word, not a name's suffix.
        Case("男の人たちが来た。", "男の人", "男の人", "おとこのひと", "おとこのひと"),
        Case("男の人たちが来た。", "たち", "達", "たち", "たち"),
        Case("女の人たちと話した。", "たち", "達", "たち", "たち"),
        Case("学生たちが来た。", "たち", "達", "たち", "たち"),
        Case("あの人たちは誰？", "人たち", "人たち", "ひとたち", "ひとたち"),
        // 間 after の is あいだ, "between, during", not ま.
        Case("二人の間に座った。", "間", "間", "あいだ", "あいだ"),
        Case("夏休みの間、ずっと寝てた。", "間", "間", "あいだ", "あいだ"),
        // 方 after の is ほう, "direction", unless it compares (～のほうが, ～たほうがいい).
        Case("駅の方に歩いた。", "方", "方", "ほう", "ほう"),
        Case("山の方を見た。", "方", "方", "ほう", "ほう"),
        // And after an adjective, "the bigger one".
        Case("大きい方を取った。", "方", "方", "ほう", "ほう"),
        Case("こっちの方がいい。", "方が", "方", "ほうが", null, "hou-ga"),
        Case("行った方がいい。", "方が", "方", "ほうが", null, "hou-ga-ii"),
        // どうやって is "how", and the 行く after it is the verb, not ～ていく.
        Case("どうやって行くの？", "どうやって", "どうやって", "どうやって", "どうやって"),
        Case("どうやって行くの？", "行く", "行く", "いく", "いく"),
        // And どうやって来た is どうやって and 来る, not どう and やって来る, "come along".
        Case("どうやって来たの？", "どうやって", "どうやって", "どうやって", "どうやって"),
        Case("どうやって来たの？", "来た", "来る", "きた", "くる", "ta"),
        Case("どうやってきたの？", "きた", "くる", "きた", "くる", "ta"),
        // いってきます in kana is the greeting, a word, not 行く and ～てくる.
        Case("いってきます！", "いってきます", "いってきます", "いってきます", "いってきます"),
        // 山の上 is the hill and the top of it, not a surname.
        Case("山の上の、小さい村だよ。", "山", "山", "やま", "やま"),
        Case("山の上の、小さい村だよ。", "上", "上", "うえ", "うえ"),
        // A phrase the dictionary has whole is one word conjugated across its particle (#809), but only that phrase.
        Case("父は年を取った。", "年を取った", "年を取る", "としをとった", "としをとる", "ta"),
        Case("年を取って、弱くなった。", "年を取って", "年を取る", "としをとって", "としをとる", "te"),
        Case("あの人は口が悪かった。", "口が悪かった", "口が悪い", "くちがわるかった", "くちがわるい", "ta"),
        // 力を抜く is "to relax", not 力 and 抜く's "to pull out".
        Case("力を抜いて、水の上に寝た。", "力を抜いて", "力を抜く", "ちからをぬいて", "ちからをぬく", "te"),
        Case("体の力を抜けば、人は浮きます。", "力を抜けば", "力を抜く", "ちからをぬけば", "ちからをぬく", "ba"),
        Case("草を抜いた。", "抜いた", "抜く", "ぬいた", "ぬく", "ta"),
        Case("力を出した。", "力", "力", "ちから", "ちから"),
        Case("年を数える。", "年", "年", "とし", "とし"),
        Case("年を数える。", "数える", "数える", "かぞえる", "かぞえる"),
        // 気になる, "to bother", in every form (#988); 気に入る, 元気になる, 本気になる and やる気になる stay as they were.
        Case("でも、気になるんだよ。", "気になる", "気になる", "きになる", "きになる"),
        Case("気になって、寝られない。", "気になって", "気になる", "きになって", "きになる", "te"),
        Case("あの音が気になった。", "気になった", "気になる", "きになった", "きになる", "ta"),
        Case("全然、気にならない。", "気にならない", "気になる", "きにならない", "きになる", "nai"),
        Case("ちょっと気になります。", "気になります", "気になる", "きになります", "きになる", "masu"),
        Case("この店、気に入った。", "気に入った", "気に入る", "きにいった", "きにいる", "ta"),
        Case("元気になった。", "元気", "元気", "げんき", "げんき"),
        Case("元気になった。", "なった", "なる", "なった", "なる", "naru"),
        Case("本気になった。", "本気", "本気", "ほんき", "ほんき"),
        Case("やる気になった。", "やる気", "やる気", "やるき", "やるき"),
        // And 気をつける, "to take care", so 気 alone isn't "spirit" where it means that.
        Case("『気をつけて』って。", "気をつけて", "気をつける", "きをつけて", "きをつける", "te"),
        Case("車に気を付けた。", "気を付けた", "気を付ける", "きをつけた", "きをつける", "ta"),
        Case("電気をつけた。", "電気", "電気", "でんき", "でんき"),
        // こと after 同じ, その or どんな, an adjective or の is the word 事, "thing"; after a verb it's still grammar.
        Case("同じことを言った。", "こと", "こと", "こと", "こと"),
        Case("そのこと、知ってる。", "こと", "こと", "こと", "こと"),
        Case("どんなことが好き？", "こと", "こと", "こと", "こと"),
        Case("大事なことだ。", "こと", "こと", "こと", "こと"),
        Case("いいことがあった。", "こと", "こと", "こと", "こと"),
        Case("楽しいことをしよう。", "こと", "こと", "こと", "こと"),
        Case("猫のことが好き。", "こと", "こと", "こと", "こと"),
        Case("泳ぐことができる。", "ことが", "こと", "ことが", null, "koto-ga-dekiru"),
        Case("見たことがある。", "ことが", "こと", "ことが", null, "ta-koto-ga-aru"),
        Case("行かないことにした。", "ことに", "こと", "ことに", null, "koto-ni-suru"),
        // With no pattern after it, こと after a verb is ～こと, "doing", as の is (#912).
        Case("行くことが好き。", "こと", "こと", "こと", null, "koto-nominal"),
        Case("私の夢は、歌うこと。", "こと", "こと", "こと", null, "koto-nominal"),
        Case("歌うことです。", "です", "です", "です", null, "desu"),
        Case("言ったことを、忘れた。", "こと", "こと", "こと", null, "koto-nominal"),
        // 足りる in every form, polite negative too, not the older 足る (#912).
        Case("お金が足りません。", "足りません", "足りる", "たりません", "たりる", "masu"),
        Case("全然、足りませんね。", "足りません", "足りる", "たりません", "たりる", "masu"),
        Case("お金が足りない。", "足りない", "足りる", "たりない", "たりる", "nai"),
        Case("足りました。", "足りました", "足りる", "たりました", "たりる", "masu"),
        // 人たち is a word of the dictionary's (人達), as 私たち and 僕たち are; 自分たち isn't, so it's 自分 and ～達 (#912).
        Case("町の人たちが来た。", "人たち", "人たち", "ひとたち", "ひとたち"),
        Case("私たちの家。", "私たち", "私たち", "わたしたち", "わたしたち"),
        Case("自分たちで、直す。", "自分", "自分", "じぶん", "じぶん"),
        Case("自分たちで、直す。", "たち", "達", "たち", "たち"),
        // 万 after a number or before a counter is ten thousand, and so is a 万 a note names on its own, the whole of
        // its run (#968); 時 named on its own is the hour, but とき in a sentence. 万一 stays "if by any chance".
        Case("万", "万", "万", "まん", "まん"),
        Case("時", "時", "時", "じ", "じ"),
        Case("十三万円。", "万", "万", "まん", "まん"),
        Case("万円。", "万", "万", "まん", "まん"),
        Case("何万もいる。", "万", "万", "まん", "まん"),
        Case("時は、時間の時じゃない。", "時", "時", "とき", "とき"),
        Case("その時、雨が降った。", "時", "時", "とき", null),
        Case("時々、行く。", "時々", "時々", "ときどき", "ときどき"),
        Case("万一、雨なら。", "万一", "万一", "まんいち", "まんいち"),
        // 一番下 and 一番上 are 一番 and the nouns した and うえ, not the suffixes か (read as a name) and じょう, nor the
        // entry 一番上; 一番上手 and 一番下手 keep 上手 and 下手.
        Case("階段の一番下の木。", "下", "下", "した", "した"),
        Case("一番下だよ。", "下", "下", "した", "した"),
        Case("一番上の箱。", "一番", "一番", "いちばん", "いちばん"),
        Case("一番上の箱。", "上", "上", "うえ", "うえ"),
        Case("一番上手だ。", "上手", "上手", "じょうず", "じょうず"),
        Case("一番下手だ。", "下手", "下手", "へた", "へた"),
        // ひいおじいちゃん and ひいおばあちゃん are one word each, our own entries (JMdict has only the さん forms), not
        // 引く's ひい and the grandparent; おじいちゃん alone is still おじいちゃん.
        Case("ひいおじいちゃんの店。", "ひいおじいちゃん", "ひいおじいちゃん", "ひいおじいちゃん", "ひいおじいちゃん"),
        Case("ひいおばあちゃんが来た。", "ひいおばあちゃん", "ひいおばあちゃん", "ひいおばあちゃん", "ひいおばあちゃん"),
        Case("ひいおじいさんの店。", "ひいおじいさん", "ひいおじいさん", "ひいおじいさん", "ひいおじいさん"),
        Case("おじいちゃんの店。", "おじいちゃん", "おじいちゃん", "おじいちゃん", "おじいちゃん"),
        // 並べて, 始めて and 締めて before ね or から are the verb's ～て, as 食べてね is, not the adverbs なべて, はじめて and
        // しめて (#523). 初めて is still "for the first time".
        Case("全部、並べてね。", "並べて", "並べる", "ならべて", "ならべる", "te"),
        Case("全部、並べてね。", "ね", "ね", "ね", null, "ne"),
        Case("お皿を並べてから、座った。", "並べて", "並べる", "ならべて", "ならべる", "te-kara"),
        Case("昼から始めてね。", "始めて", "始める", "はじめて", "はじめる", "te"),
        Case("始めてから、もう三年だ。", "始めて", "始める", "はじめて", "はじめる", "te-kara"),
        Case("ベルトを締めてね。", "締めて", "締める", "しめて", "しめる", "te"),
        Case("初めてね。", "初めて", "初めて", "はじめて", "はじめて"),
        // 重ねて and 努めて in kanji are the tokenizer's verb before ね already; only かさねて and つとめて in kana are adverbs.
        Case("お皿を重ねてね。", "重ねて", "重ねる", "かさねて", "かさねる", "te"),
        // 所 after an adjective, a na-adjective's な or この is ところ, "a place", and いい before it is "good" (#1089):
        // the tokenizer read どこでもいい所 as 言う's stem and the suffix 所 しょ, which the reader took for a name.
        Case("どこでもいい所。", "所", "所", "ところ", "ところ"),
        Case("どこでもいい所に行きたい。", "いい", "いい", "いい", "いい"),
        Case("何でもいい所だ。", "所", "所", "ところ", "ところ"),
        Case("静かな所だ。", "所", "所", "ところ", "ところ"),
        Case("広い所に住みたい。", "所", "所", "ところ", "ところ"),
        Case("高い所が好き。", "所", "所", "ところ", "ところ"),
        Case("この所、忙しい。", "所", "所", "ところ", "ところ"),
        // An adjective and the -ness さ are the noun the dictionary has for them (#1068), as 便利さ already was.
        Case("高さは？", "高さ", "高さ", "たかさ", "たかさ"),
        Case("寒さが好き。", "寒さ", "寒さ", "さむさ", "さむさ"),
        Case("大きさが違う。", "大きさ", "大きさ", "おおきさ", "おおきさ"),
        Case("便利さがわかった。", "便利さ", "便利さ", "べんりさ", "べんりさ"),
        // But さそう is still "looks": not 良さ and 無さ.
        Case("天気がよさそう。", "よさそう", "いい", "よさそう", "よい", "sou-looks"),
        Case("時間がなさそう。", "なさそう", "ない", "なさそう", "ない", "sou-looks"),
    )

    /**
     * ある is the verb, "to be, to have", wherever something makes it a predicate, and 或る, "a certain", only
     * naming a noun with nothing before it that would (#1013). Both are read ある, so it's the entry that tells.
     */
    @Test
    fun `a word of 敬語 is the point whole, so a new おります isn't split into its stem and the rest`() {
        BundledStories.tools().let { tools ->
            for ((text, surface) in listOf("支配人を、しております。" to "おります", "平田と申します。" to "申します")) {
                val use = tools.reader.words(text).first { it.surface == surface }.grammar.single { it.point.id == "keigo" }
                assertEquals(0, use.from, "$text: $surface")
                assertEquals(null, use.to, "$text: $surface")
            }
        }
    }

    @Test
    fun `ある with a subject, a place or no noun after it is the verb, and 或る only naming a noun`() {
        val verb = 1296400L
        val certain = 1586840L
        BundledStories.tools().let { tools ->
            fun id(text: String) = tools.reader.words(text).first { it.surface == "ある" }.wordId
            val verbs = listOf(
                "駅にある自転車。", "駅の横にある自転車を見た。", "理由があるはずだ。", "きっと、理由があるはずだ。",
                "あるはずだ。", "理由は、あるはずだ。", "でも、あるはずだ。", "ここにあるのは本だ。", "あることはある。",
                "あるようだ。", "駅にあることを知った。", "お金があるから、大丈夫。", "時間があるので、行く。",
                "あるから、大丈夫。", "ある。", "うん、ある。", "自転車も、ある。", "お金もある人。", "お金がある時、払う。",
            )
            val certains = listOf("ある日、雨が降った。", "ある人が来た。", "ある時、雨が降った。", "ある所に、猫がいた。", "ある日の朝。", "彼はある日、来た。", "私は、ある日、彼に会った。", "駅で、ある人に会った。")
            val wanted = verbs.associateWith { verb } + certains.associateWith { certain }
            assertEquals(wanted, wanted.mapValues { (text, _) -> id(text) })
        }
    }

    /**
     * 間 after a word that describes it, after の or after a count's もの is あいだ, "a while, between", and この間
     * and その間 are このあいだ and そのあいだ (#1013); 間に合う, あっという間, 寝る間 and the words with 間 in them
     * keep their own.
     */
    @Test
    fun `間 for a stretch of time is あいだ, and words with 間 in them keep their reading`() {
        BundledStories.tools().let { tools ->
            fun read(text: String, surface: String) = tools.reader.words(text).first { it.surface == surface }.let { "${it.reading} ${it.wordId}" }
            val aida = "あいだ 1215230"
            val wanted = mapOf(
                ("長い間、待った。" to "間") to aida,
                ("長い間待った。" to "間") to aida,
                ("短い間。" to "間") to aida,
                ("待っている間に、寝た。" to "間") to aida,
                ("いない間に。" to "間") to aida,
                ("何年もの間、住んだ。" to "間") to aida,
                ("三時間もの間。" to "間") to aida,
                ("二人の間に座った。" to "間") to aida,
                ("この間、会った。" to "この間") to "このあいだ 1004690",
                ("その間に寝た。" to "その間") to "そのあいだ 2712120",
                ("寝る間もない。" to "間") to "ま 1215240",
                ("あっと言う間。" to "間") to "ま 1215240",
                ("あっという間に終わった。" to "あっという間に") to "あっというまに 1000390",
                ("間に合った。" to "間に合った") to "まにあった 1215260",
                ("時間がない。" to "時間") to "じかん 1315920",
                ("人間だ。" to "人間") to "にんげん 1366770",
                ("間違いだ。" to "間違い") to "まちがい 1215320",
                ("その間違い。" to "間違い") to "まちがい 1215320",
                ("一週間、休んだ。" to "一週間") to "いっしゅうかん 1163270",
            )
            assertEquals(wanted, wanted.mapValues { (k, _) -> read(k.first, k.second) })
            // 何年も is still 何, 年 and も.
            assertEquals(listOf("何", "年", "も", "の", "間"), tools.reader.words("何年もの間。").map { it.surface }.take(5))
        }
    }

    @Test
    fun `もの ending a sentence with だ or です is ～ものだ, not the word 物`() {
        BundledStories.tools().let { tools ->
            for (text in listOf("早く寝るものだ。", "子供は早く寝るものです。", "早く寝るものだよ。", "大事なものだ。")) {
                val w = tools.reader.words(text).first { it.surface == "もの" }
                assertTrue(w.kind != WordKind.WORD, "$text: もの read as the word ${w.lemma}")
            }
        }
    }

    @Test
    fun `そう with nothing before it is "so", after a plain form it's what you heard, and after a stem it's "looks like"`() {
        BundledStories.tools().let { tools ->
            fun points(text: String) = tools.reader.words(text).flatMap { w -> w.grammar.map { it.point.id } }.filter { it.startsWith("sou-") }.toSet()
            val wanted = listOf("…そう。", "いつもそう。", "そう。").associateWith { emptySet<String>() } +
                listOf("高いそうです。", "高いそうだ。", "来るそうです。").associateWith { setOf("sou-hearsay") } +
                listOf("高そうです。", "元気そうです。", "おいしそうですね。", "雨が降りそうだ。").associateWith { setOf("sou-looks") }
            assertEquals(wanted, wanted.mapValues { (text, _) -> points(text) })
        }
    }

    @Test
    fun `もう before one more of something or a little is "more", and "already" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun mou(text: String) = tools.reader.words(text).first { it.surface.startsWith("もう") }
            fun meaning(text: String): String {
                val w = mou(text)
                return tools.lexicon.senseGlosses(w.wordId ?: return "no entry for ${w.surface}")[w.sense ?: 0].joinToString("; ")
            }
            val more = listOf("もう一回！", "もう一つ食べた。", "もう1つください。", "もう一人いた。", "もう二人来た。", "…もう三本！", "もうちょっとだ。", "もう一日、休もう。")
            val already = listOf("もう食べた。", "もう、いいよ。", "もう九時だよ。", "もう三日。", "もう八十か。", "僕は、もう一人じゃない。")
            val wanted = more.associateWith { "further; more; again; another; the other" } + already.associateWith { "already; yet; by now; now; (not) any more; (not) any longer" }
            assertEquals(wanted, wanted.mapValues { (text, _) -> meaning(text) })
            // A "more" use shows that gloss alone, as a chapter's gloss pin would (#861); the rest show none of their own.
            assertEquals(more.associateWith { "more" } + already.associateWith { null }, wanted.mapValues { (text, _) -> mou(text).gloss })
            // It stays もう, a word of its own: the sense changes, not the word.
            for (text in more.filter { "ちょっと" !in it }) assertEquals("もう", mou(text).surface, text)
            // もう少し is one word in the dictionary, "a bit more".
            assertEquals("a bit more; a bit longer", meaning("もう少し待って。"))
            assertEquals(null, mou("もう少し待って。").sense)
        }
    }

    @Test
    fun `ちょっと before 待って is "just a minute", and "a little" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun chotto(text: String) = tools.reader.words(text).first { it.surface == "ちょっと" }
            val wait = listOf("ちょっと待ってください！", "ちょっと待って！", "マル、ちょっと待って！", "ちょっと、待って…", "ちょっと、待ってね。", "ちょっと待ってて。")
            // Narration that waited a little keeps "a little".
            val other = listOf("ちょっと待った。", "ちょっと待ちます。", "ちょっと高い。", "ちょっと来てくれる？", "ちょっと見てください！", "もうちょっとだ。")
            // The pane shows the repair's gloss alone, as a line's pin would; the rest keep the card's own sense.
            val wanted = wait.associateWith { 1 to "just a minute" } + other.associateWith { null to null }
            assertEquals(wanted, wanted.mapValues { (text, _) -> chotto(text).let { it.sense to it.gloss } })
        }
    }

    @Test
    fun `一人 after もう or before だけ is "one person", and "alone" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun hitori(text: String) = tools.reader.words(text).first { it.surface.startsWith("一人") }
            val counted = listOf("もう一人。", "そして、ソラの後ろに、もう一人。", "でも、もう一人は、四月に、カナダに行きます。", "僕は、一人だけだった…", "店の人は、一人だけだった。")
            // 一人で and 一人じゃない are alone, as are もう一人じゃない, もう一人で and a sentence ending もう一人だ, and a bare 一人 keeps the card's sense.
            val other = listOf("一人で行った。", "僕は、もう一人じゃない。", "もう一人で行ける。", "僕は、もう一人だ。", "今は、一人じゃない。", "僕は一人だ。", "一人の夜じゃない。")
            val wanted = counted.associateWith { 0 to "one person" } + other.associateWith { null to null }
            assertEquals(wanted, wanted.mapValues { (text, _) -> hitori(text).let { it.sense to it.gloss } })
        }
    }

    @Test
    fun `全然 before 違う is "completely", and "(not) at all" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun zenzen(text: String) = tools.reader.words(text).first { it.surface == "全然" }
            val differs = listOf("全然違う。", "全然、違う。", "服は全然違う。", "全然違います。", "全然違った。", "全然違うよ！")
            val other = listOf("全然わからない。", "全然、来ない。", "全然いい。")
            val wanted = differs.associateWith { 1 to "completely" } + other.associateWith { null to null }
            assertEquals(wanted, wanted.mapValues { (text, _) -> zenzen(text).let { it.sense to it.gloss } })
        }
    }

    @Test
    fun `時間 after a number or 何 is "hour", and "time" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun jikan(text: String) = tools.reader.words(text).first { it.surface == "時間" }
            val hours = listOf("今日は、三時間くらい練習した。", "日本のほうが、十三時間早い。", "一時間くらい、話した。", "何時間も待った。", "3時間かかった。", "九時の、一時間前！")
            val other = listOf("時間がない。", "時間があるので、行く。", "もう時間だ。", "練習の時間だよ。")
            val wanted = hours.associateWith { 1 to "hour" } + other.associateWith { null to null }
            assertEquals(wanted, wanted.mapValues { (text, _) -> jikan(text).let { it.sense to it.gloss } })
        }
    }

    @Test
    fun `what follows すごく, 大きい, 小さい, 一番 and 最後 gives the sense they mean`() {
        BundledStories.tools().let { tools ->
            /** The gloss [word]'s use in [text] shows, or "pinned" where no repair gives one, so the stories' pin holds. */
            fun meaning(text: String, word: String): String {
                val w = tools.reader.words(text, names = setOf("ユキ")).first { it.surface.startsWith(word) || it.lemma == word }
                return w.gloss ?: "pinned"
            }
            val wanted = mapOf(
                // An adjective's く form as an adverb takes the adverb sense its entry has (#1603); other forms keep theirs.
                ("外は、すごく暑い。" to "すごく") to "awfully",
                ("ドラムは、すごく、うるさい。" to "すごく") to "awfully",
                ("ユキ|「はい。すごく。」" to "すごく") to "awfully",
                ("雨が、すごく降っている。" to "すごく") to "awfully",
                ("すごく楽しみです。" to "すごく") to "awfully",
                ("すごくなった。" to "すごく") to "pinned",
                ("すごくない。" to "すごく") to "pinned",
                ("汗が、すごい。" to "すごい") to "pinned",
                ("大きく、なった。" to "大きく") to "pinned",
                // 大きい and 小さい said of a voice or a sound are loud or quiet; 大きな has no such sense.
                ("大きい声で笑った。" to "大きい") to "loud",
                ("声は大きいけど。" to "大きい") to "loud",
                ("私の声より、大きい。" to "大きい") to "loud",
                ("雨の音が、すごく大きい。" to "大きい") to "loud",
                ("音、大きくしていい？" to "大きく") to "loud",
                ("小さい声で言った。" to "小さい") to "soft (e.g. voice)",
                ("声が、すごく小さい。" to "小さい") to "soft (e.g. voice)",
                ("テレビの音を小さくして、電話に出た。" to "小さく") to "low (e.g. sound)",
                ("大きな音が、小さく聞こえた。" to "小さく") to "low (e.g. sound)",
                ("大きい家だ。" to "大きい") to "pinned",
                ("音楽が、大きい。" to "大きい") to "pinned",
                ("大きな声で聞いた。" to "大きな") to "pinned",
                // 一番 before what it's the most of is "most"; on its own it's first place.
                ("一番暑い日みたい。" to "一番") to "most",
                ("描くのが、一番好きだった。" to "一番") to "most",
                ("一番前に、ソラがいる。" to "一番") to "most",
                ("ソラが、一番疲れている。" to "一番") to "most",
                ("一番、楽しかった日。" to "一番") to "most",
                ("この生徒を、一番よく怒ったね。" to "一番") to "most",
                ("お風呂は、廊下の一番向こうにある。" to "一番") to "most",
                ("一番大事なページだ。" to "一番") to "most",
                ("それが、一番心配。" to "一番") to "most",
                ("一番最初の写真。" to "一番") to "most",
                ("一番大きな拍手。" to "一番") to "most",
                ("このバンド、一番だから！" to "一番") to "pinned",
                ("俺、一番に来る！" to "一番") to "pinned",
                ("一番じゃなかった。" to "一番") to "pinned",
                ("一番になる！" to "一番") to "pinned",
                ("一番は、あのバンドだった。" to "一番") to "pinned",
                // 最後 is the end, but the last before の or said of something with no の before it.
                ("最後まで描いた。" to "最後") to "end",
                ("最後に、もう一回。" to "最後") to "end",
                ("ゲームの最後で、キャラが空に飛ぶ。" to "最後") to "end",
                ("今年の最後だから、買い物するの。" to "最後") to "end",
                ("今年の、最後。" to "最後") to "end",
                ("最後の日だ。" to "最後") to "pinned",
                ("今日は最後だね。" to "最後") to "pinned",
                ("最後じゃないです。" to "最後") to "pinned",
                ("今日で最後ですね。" to "最後") to "pinned",
                ("仕事、明日で最後。" to "最後") to "pinned",
                ("このロボットが、最後かもしれない。" to "最後") to "pinned",
            )
            assertEquals(wanted, wanted.mapValues { (k, _) -> meaning(k.first, k.second) })
        }
    }

    @Test
    fun `やった！ on its own is "hooray", and the verb after anything but a name`() {
        BundledStories.tools().let { tools ->
            fun yatta(text: String) = tools.reader.words(text, names = setOf("ダイチ", "ユキ")).filter { it.surface == "やった" }.map { it.lemma to it.kind }
            val cry = "やった" to WordKind.WORD
            val did = "やる" to WordKind.WORD
            assertEquals(listOf(cry), yatta("ダイチ|「やった！」"))
            assertEquals(listOf(cry, cry), yatta("ソラ|「やった！ユキさん、やった！」"))
            assertEquals(listOf(cry), yatta("「…あ、朝？終わった？やった！」"))
            assertEquals(listOf(did), yatta("宿題、やった！"))
            assertEquals(listOf(did), yatta("ゲームをやった。"))
            assertEquals(listOf(did), yatta("やった。"))
            val hooray = tools.reader.words("ダイチ|「やった！」", names = setOf("ダイチ")).first { it.surface == "やった" }
            assertEquals("hooray", tools.lexicon.senseGlosses(hooray.wordId!!)[0][0])
        }
    }

    @Test
    fun `a repair's gloss is one of its sense's glosses, with its notes or without, and it shows`() {
        BundledStories.tools().let { tools ->
            val dekita = tools.reader.words("友達ができた。").first { it.lemma == "出来る" || it.lemma == "できる" }
            val senses = tools.lexicon.senseGlosses(dekita.wordId!!)
            val friend = senses.indexOfFirst { "to make (a friend)" in it }
            // Named by the gloss it shows (#861): 友達ができた is "to make (a friend)", not its sense's first glosses.
            val made = tools.reader.sense(dekita, "to make (a friend)", null)
            assertEquals(friend to "to make (a friend)", made.sense to made.gloss)
            // Or named by one gloss and shown by another of the same sense, without its notes.
            val other = tools.reader.sense(dekita, "to come into existence", "to make")
            assertEquals(friend to "to make", other.sense to other.gloss)
            // Reworded, or from another sense, it stops the build and lists the glosses to choose from.
            for (shown in listOf("to make friends", senses[0][0])) {
                val e = assertFailsWith<IllegalStateException> { tools.reader.sense(dekita, "to make (a friend)", shown) }
                assertTrue("isn't a gloss of its sense ${friend + 1}" in e.message!!, e.message)
                assertTrue("to make (a friend)" in e.message!!, e.message)
            }
            assertFailsWith<IllegalStateException> { tools.reader.sense(dekita, "to make a friend", null) }
        }
    }

    @Test
    fun `できる is made of a friend or a thing, done as できている, and "can" elsewhere`() {
        BundledStories.tools().let { tools ->
            fun meaning(text: String): String {
                val w = tools.reader.words(text).first { it.lemma == "できる" }
                return w.gloss ?: tools.lexicon.senseGlosses(w.wordId ?: return "no entry")[w.sense ?: 0].first()
            }
            val wanted = listOf("友達、できたよ。", "うん、友達、できたよ！", "友達は、ちゃんとできた。").associateWith { "to make (a friend)" } +
                listOf("彼女は、できた？", "やっと、お金ができた。").associateWith { "to get (a girlfriend, free time, etc.)" } +
                listOf("まだ、できていないの。", "まだ、できてない。", "もう、できてる。").associateWith { "to be finished" } +
                listOf("お菓子も、もうできた。", "最後の言葉、できた。", "ツアーの動画、できました。").associateWith { "to be made" } +
                listOf("ご飯ができた。", "ご飯、できたら呼ぶね。", "お風呂、できたよ！", "お風呂、できてるよ。").associateWith { "to be ready" } +
                listOf("次は、できるよ。", "僕も、できた！", "料理ができる。", "みんなができた。", "日本語ができた。", "ピアノができた。", "宿題ができた？", "この箱は、木でできている。").associateWith { "to be able to do" }
            assertEquals(wanted, wanted.mapValues { (text, _) -> meaning(text) })
        }
    }

    @Test
    fun `someone's 字 is their handwriting, and other 字 a character`() {
        BundledStories.tools().let { tools ->
            fun meaning(text: String): String {
                val w = tools.reader.words(text, names = setOf("ソラ")).first { it.lemma == "字" }
                return w.gloss ?: tools.lexicon.senseGlosses(w.wordId ?: return "no entry")[w.sense ?: 0].first()
            }
            val wanted = listOf("僕の字だ。", "ソラの字で！", "木村さんの字だ。", "生徒の字だ。", "彼の字だ。", "母の字だ。", "子供の字だ。").associateWith { "handwriting" } +
                listOf("メニューの字が、読みにくい。", "大阪の字の前で止まった。", "古い字だ。", "日本の字は難しい。").associateWith { "character (esp. kanji)" }
            assertEquals(wanted, wanted.mapValues { (text, _) -> meaning(text) })
        }
    }

    @Test
    fun `a じゃ and い after a noun are not the polite ちゃいます`() {
        BundledStories.tools().let { tools ->
            for (text in listOf("今日は先生じゃいます。", "犬じゃいません。", "ここにいちゃだめ。", "見ちゃいけません。")) {
                val shimau = tools.reader.words(text).filter { w -> w.grammar.any { it.point.id == "te-shimau" } }
                assertEquals(emptyList(), shimau.map { it.surface }, text)
            }
        }
    }

    @Test
    fun `the reader reads everyday Japanese it once got wrong`() {
        BundledStories.tools().let { tools ->
            val wrong = ArrayList<String>()
            for (c in cases) {
                val words = tools.reader.words(c.text)
                val w = words.firstOrNull { it.surface == c.surface } ?: fail("${c.text}: no word ${c.surface} in ${words.map { it.surface }}")
                // The entry it's read as, which for a word learned as another (一緒, learned as 一緒に; #1362) is its own.
                val kana = (w.entry ?: w.wordId)?.let { tools.lexicon.entry(it)?.kana }
                val got = "${w.lemma}/${w.reading}/$kana"
                if (got != "${c.lemma}/${c.reading}/${c.kana}") wrong += "${c.text} ${c.surface}: $got, wanted ${c.lemma}/${c.reading}/${c.kana}"
                if (c.grammar != null && w.grammar.none { it.point.id == c.grammar }) wrong += "${c.text} ${c.surface}: no ${c.grammar} in ${w.grammar.map { it.point.id }}"
                if (c.kana == null && w.kind == WordKind.WORD) wrong += "${c.text} ${c.surface}: counted as a word"
                if (c.kana != null && w.kind != WordKind.WORD) wrong += "${c.text} ${c.surface}: read as ${w.kind}, not a word"
                if (w.kind == WordKind.GRAMMAR) assertTrue(w.grammar.isNotEmpty(), "${c.text} ${c.surface}: no grammar point explains it")
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `a number and 年 are read a piece at a time, and 二十歳 and 二十日 stay words of their own`() {
        // Each number + 年 the stories use, and 二十年, whose only entry is the archaic はたとせ (#1017). 二十日 is はつか
        // for the 20th and for twenty days alike (JMdict's two senses of one entry); SpelledAlikeTest has which sense each shows.
        val cases = listOf(
            "二十年、走った。" to "二/に 十/じゅう 年/ねん",
            "二十年前のことだ。" to "二/に 十/じゅう 年/ねん",
            "二十年も待った。" to "二/に 十/じゅう 年/ねん",
            "この道を、もう三十年、走ってます。" to "三/さん 十/じゅう 年/ねん",
            "十年、毎朝このバスです。" to "十/じゅう 年/ねん",
            "警察で四十年、働いていた。" to "四/よん 十/じゅう 年/ねん",
            "六十年前の物でしょ？" to "六/ろく 十/じゅう 年/ねん",
            "もう、何年も前だ。" to "何/なん 年/ねん",
            "あと一年、待ってくれ。" to "一/いち 年/ねん",
            "五年くらいで。" to "五/ご 年/ねん",
            "百年。" to "百/ひゃく 年/ねん",
            "二十歳になった。" to "二十歳/はたち",
            "十月二十日に走る。" to "十月/じゅうがつ 二十日/はつか",
            "二十日までに、お願いします。" to "二十日/はつか",
            "大会まで、あと二十日ぐらいだ。" to "二十日/はつか",
            "二十日もかかった。" to "二十日/はつか",
        )
        BundledStories.tools().let { tools ->
            val wrong = cases.mapNotNull { (text, want) ->
                val got = tools.reader.words(text).filter { w -> w.surface.any { it in "一二三四五六七八九十百千何年" } }
                    .joinToString(" ") { "${it.surface}/${it.reading}" }
                if (got == want) null else "$text: $got, wanted $want"
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `a number and 分 are minutes, the number said as it is before 分, and 分の before a number is the fraction`() {
        // Minutes are read a piece at a time, as an hour is (#1096): 分 is the word "minute" (ふん), read ふん or
        // ぷん, and the number before it takes its sound there. Before の, too: only before a number is 分の the fraction.
        val cases = listOf(
            "四時五十分の、一番のバスだ。" to "四/よ 時/じ 五/ご 十/じゅっ 分/ふん:ぷん 一番/いちばん",
            "四時五十分。" to "四/よ 時/じ 五/ご 十/じゅっ 分/ふん:ぷん",
            "毎朝の十五分だけだ。" to "十/じゅう 五/ご 分/ふん:ふん",
            "一時間十分くらいだった。" to "一/いち 時間/じかん 十/じゅっ 分/ふん:ぷん",
            "四時十分に出る。" to "四/よ 時/じ 十/じゅっ 分/ふん:ぷん",
            "十分ぐらい待った。" to "十/じゅっ 分/ふん:ぷん",
            "あと十分で着く。" to "十/じゅっ 分/ふん:ぷん",
            "十分かかる。" to "十/じゅっ 分/ふん:ぷん",
            "十分で終わる。" to "十/じゅっ 分/ふん:ぷん",
            "一分待って。" to "一/いっ 分/ふん:ぷん",
            "二分。" to "二/に 分/ふん:ふん",
            "三分、待った。" to "三/さん 分/ふん:ぷん",
            "四分。" to "四/よん 分/ふん:ぷん",
            "五分の電車。" to "五/ご 分/ふん:ふん",
            "六分。" to "六/ろっ 分/ふん:ぷん",
            "七分。" to "七/なな 分/ふん:ふん",
            "八分かかる。" to "八/はっ 分/ふん:ぷん",
            "九時九分。" to "九/く 時/じ 九/きゅう 分/ふん:ふん",
            "二十一分。" to "二/に 十/じゅう 一/いっ 分/ふん:ぷん",
            "四十分。" to "四/よん 十/じゅっ 分/ふん:ぷん",
            "二十分の道。" to "二/に 十/じゅっ 分/ふん:ぷん",
            "何分？" to "何/なん 分/ふん:ぷん",
            "何分かかる？" to "何/なん 分/ふん:ぷん",
            "三分の一を食べた。" to "三/さん 分の/ぶんの:ぶんの 一/いち",
            "四分の三。" to "四/よん 分の/ぶんの:ぶんの 三/さん",
            "何分の一？" to "何/なん 分の/ぶんの:ぶんの 一/いち",
            "二分の一。" to "二/に 分の/ぶんの:ぶんの 一/いち",
        )
        BundledStories.tools().let { tools ->
            val wrong = cases.mapNotNull { (text, want) ->
                val got = tools.reader.words(text).filter { w -> w.surface.any { it in "一二三四五六七八九十百何時間分" } }
                    .joinToString(" ") { w -> if (w.surface.startsWith("分")) "${w.surface}/${w.wordId?.let { tools.lexicon.entry(it)?.kana }}:${w.reading}" else "${w.surface}/${w.reading}" }
                if (got == want) null else "$text: $got, wanted $want"
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `every number before a counter takes the sound they have together, and a pair that's a word of its own is read whole`() {
        // Each number before each counter whose sound changes (CounterSounds, #1258): 一, 六, 八, 十 and 百 double
        // (十階 じゅっかい, 十杯 じゅっぱい), and 三 and 千 voice (三杯 さんばい, 三匹 さんびき). 点 doubles only 一, 八 and
        // 十. Pairs the dictionary has as words (一本, 三本, 六本, 十本, 一回, 十回, 三階) stay words of their own; the
        // rest are the number and the counter's own entry, so the counter is learned once.
        val numbers = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十", "百", "千", "何", "二十")
        val cases = listOf(
            "本" to "一本/いっぽん 二/に·本/ほん 三本/さんぼん 四/よん·本/ほん 五/ご·本/ほん 六本/ろっぽん 七/なな·本/ほん 八/はっ·本/ぽん 九/きゅう·本/ほん 十本/じっぽん 百/ひゃっ·本/ぽん 千/せん·本/ぼん 何/なん·本/ぼん 二/に·十/じゅっ·本/ぽん",
            "杯" to "一杯/いっぱい 二/に·杯/はい 三/さん·杯/ばい 四/よん·杯/はい 五/ご·杯/はい 六/ろっ·杯/ぱい 七/なな·杯/はい 八/はっ·杯/ぱい 九/きゅう·杯/はい 十/じゅっ·杯/ぱい 百/ひゃっ·杯/ぱい 千/せん·杯/ばい 何/なん·杯/ばい 二/に·十/じゅっ·杯/ぱい",
            "匹" to "一匹/いっぴき 二/に·匹/ひき 三/さん·匹/びき 四/よん·匹/ひき 五/ご·匹/ひき 六/ろっ·匹/ぴき 七/なな·匹/ひき 八/はっ·匹/ぴき 九/きゅう·匹/ひき 十/じゅっ·匹/ぴき 百/ひゃっ·匹/ぴき 千/せん·匹/びき 何/なん·匹/びき 二/に·十/じゅっ·匹/ぴき",
            "回" to "一回/いっかい 二/に·回/かい 三/さん·回/かい 四/よん·回/かい 五/ご·回/かい 六/ろっ·回/かい 七/なな·回/かい 八/はっ·回/かい 九/きゅう·回/かい 十回/じっかい 百/ひゃっ·回/かい 千/せん·回/かい 何/なん·回/かい 二/に·十/じゅっ·回/かい",
            "階" to "一階/いっかい 二/に·階/かい 三階/さんがい 四/よん·階/かい 五/ご·階/かい 六/ろっ·階/かい 七/なな·階/かい 八/はっ·階/かい 九/きゅう·階/かい 十/じゅっ·階/かい 百/ひゃっ·階/かい 千/せん·階/かい 何/なん·階/がい 二/に·十/じゅっ·階/かい",
            "個" to "一個/いっこ 二/に·個/こ 三/さん·個/こ 四/よん·個/こ 五/ご·個/こ 六/ろっ·個/こ 七/なな·個/こ 八/はっ·個/こ 九/きゅう·個/こ 十/じゅっ·個/こ 百/ひゃっ·個/こ 千/せん·個/こ 何/なん·個/こ 二/に·十/じゅっ·個/こ",
            "曲" to "一曲/いっきょく 二/に·曲/きょく 三/さん·曲/きょく 四/よん·曲/きょく 五/ご·曲/きょく 六/ろっ·曲/きょく 七/なな·曲/きょく 八/はっ·曲/きょく 九/きゅう·曲/きょく 十/じゅっ·曲/きょく 百/ひゃっ·曲/きょく 千/せん·曲/きょく 何/なん·曲/きょく 二/に·十/じゅっ·曲/きょく",
            "点" to "一点/いってん 二/に·点/てん 三/さん·点/てん 四/よん·点/てん 五/ご·点/てん 六/ろく·点/てん 七/なな·点/てん 八/はっ·点/てん 九/きゅう·点/てん 十/じゅっ·点/てん 百/ひゃく·点/てん 千/せん·点/てん 何/なん·点/てん 二/に·十/じゅっ·点/てん",
        )
        BundledStories.tools().let { tools ->
            val wrong = cases.flatMap { (counter, want) ->
                val words = numbers.map { n -> tools.reader.words("もう${n}${counter}だった。").filter { w -> w.surface.any { it in "一二三四五六七八九十百千何$counter" } } }
                val got = words.joinToString(" ") { ws -> ws.joinToString("·") { "${it.surface}/${it.reading}" } }
                val own = CounterSounds.of("二", counter)!!.second
                val entries = words.flatten().filter { it.surface == counter && tools.lexicon.entry(it.wordId ?: -1)?.kana != own }
                    .map { "$counter read ${it.reading} is ${tools.lexicon.describe(it.wordId)}" }
                listOfNotNull("$counter: $got, wanted $want".takeIf { got != want }) + entries
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `さ ending a phrase is the particle after a noun as after anything else, and names and さん keep theirs`() {
        BundledStories.tools().let { tools ->
            fun read(text: String, surface: String) =
                tools.reader.words(text, names = setOf("サヤカ", "ツバサ")).filter { it.surface == surface }
                    .joinToString(" ") { "${it.kind} ${it.grammar.map { g -> g.point.id }}" }
            val particle = "GRAMMAR [sa]"
            // After a noun the tokenizer files さ as 寒さ's "-ness" (#1064); after a pronoun, a particle or a plain form, it never did.
            val wanted = listOf(
                "猫さ、かわいいよ。", "昨日さ、雨だった。", "大丈夫さ。", "大丈夫さ、心配しないで。", "それでさ、行ったの。", "これさ、絶対、本だよ。",
                "俺もさ、行く。", "本ってさ、重い。", "あのさ、これ何？", "行くさ。", "サヤカさんさ、来るの？",
            ).associateWith { particle }
            assertEquals(wanted, wanted.mapValues { (text, _) -> read(text, "さ") })
            // さん and a name ending in サ stay as they were.
            assertEquals("NAME []", read("サヤカさん、おはよう。", "さん"))
            assertEquals("NAME []", read("ツバサ、おはよう。", "ツバサ"))
            assertEquals("NAME []", read("ツバサさ、来る？", "ツバサ"))
            assertEquals(particle, read("ツバサさ、来る？", "さ"))
            // 寒さ's さ after a na-adjective stays: この静かさ、, その大切さ。, 便利さが.
            assertTrue(read("便利さがわかった。", "さ") != particle)
            assertTrue(read("この静かさ、いいね。", "さ") != particle)
            assertTrue(read("その大切さ。", "さ") != particle)
        }
    }

    @Test
    fun `the -ness さ is a word, never a name`() {
        BundledStories.tools().let { tools ->
            fun read(text: String, surface: String) =
                tools.reader.words(text).first { it.surface == surface }.let { "${it.kind} ${it.wordId}" }
            // Where the dictionary has no word for the whole (静かさ, 大切さ, 楽しさ), さ is the suffix "-ness", not 差 (#1068).
            val ness = "WORD ${tools.lexicon.find("さ", "さ", WordClass.SUFFIX)!!.wordId}"
            assertEquals(listOf("-ness"), tools.lexicon.senseGlosses(ness.substringAfter(' ').toLong()).first())
            assertEquals(ness, read("この静かさ、いいね。", "さ"))
            assertEquals(ness, read("静かさが好き。", "さ"))
            assertEquals(ness, read("その大切さ。", "さ"))
            assertEquals(ness, read("楽しさがわかった。", "さ"))
            assertEquals("WORD ${tools.lexicon.find("楽しい", "たのしい")!!.wordId}", read("楽しさがわかった。", "楽し"))
            // 号 in 六号 stays the name names.json says it is.
            assertEquals("NAME", read("六号だから、ロクゴウか。", "号").substringBefore(' '))
        }
    }

    @Test
    fun `a name's suffix is the suffix after a name and named on its own, and words ending in one keep their own entries`() {
        BundledStories.tools().let { tools ->
            fun entry(text: String) = tools.lexicon.find(text, null)!!.wordId
            fun read(text: String, surface: String, names: Set<String> = emptySet()) =
                tools.reader.words(text, names = names).first { it.surface == surface }.let { "${it.kind} ${it.wordId}" }
            val chan = "NAME 1007660"
            val san = "NAME 1005340"
            val kun = "NAME 1247260"
            val sama = "NAME 1545790"
            // After a name, as the stories write them.
            assertEquals(chan, read("ナナミちゃん、おはよう。", "ちゃん", setOf("ナナミ")))
            assertEquals(chan, read("ケンタちゃんって、呼ばないで。", "ちゃん", setOf("ケンタ")))
            assertEquals(san, read("ユキさんは、まだ会社だ。", "さん", setOf("ユキ")))
            assertEquals(kun, read("ケンタくん、おはよう。", "くん", setOf("ケンタ")))
            assertEquals(sama, read("木村様、どうぞ。", "様"))
            // Named on its own, as a note does (ちゃん is a friendly さん): not 父 "dad", 三, よう or 訓 (#1023).
            assertEquals(chan, read("ちゃん", "ちゃん"))
            assertEquals(chan, read("「ちゃん」", "ちゃん"))
            assertEquals(san, read("さん", "さん"))
            assertEquals(kun, read("くん", "くん"))
            assertEquals(sama, read("さま", "さま"))
            assertEquals(sama, read("様", "様"))
            // Words that end in one keep their own entries.
            for (word in listOf("おばあちゃん", "おじいちゃん", "お兄ちゃん", "お姉ちゃん", "お母さん", "お父さん")) {
                assertEquals("WORD ${entry(word)}", read("$word、おはよう。", word), word)
            }
        }
    }

    @Test
    fun `only the kana names a story lists are forced, not every kana word names json glosses`() {
        BundledStories.tools().let { tools ->
            val names = tools.catalog.chapters.first().second.story.names
            fun kind(text: String, surface: String) = tools.reader.words(text, names = names).first { it.surface == surface }.kind
            assertEquals(WordKind.NAME, kind("マルと散歩に行った。", "マル"), "マル is the dog")
            // バン and タイ are in names.json as a sound and a country, but a van and a sea bream are words.
            assertEquals(WordKind.WORD, kind("白いバンで行った。", "バン"), "バン is a van here")
            assertEquals(WordKind.WORD, kind("魚は、タイだった。", "タイ"), "タイ is a sea bream here")
        }
    }

    @Test
    fun `a cast name is a name in its own story and the stories after it, and a word in any other`() {
        BundledStories.tools().let { tools ->
            fun names(chapter: String) = tools.catalog.chapter(chapter)!!.second.story.names
            fun kind(text: String, surface: String, chapter: String) =
                tools.reader.words(text, names = names(chapter)).first { it.surface == surface }.kind
            // Sora's grandmother and Wataru's are おばあさん and おばあちゃん in their own stories (#1094).
            assertEquals(WordKind.NAME, kind("おばあさん、ありがとう！", "おばあさん", "summer-in-hokkaido/home"))
            assertEquals(WordKind.NAME, kind("おばあちゃんは、もうすぐ八十だ。", "おばあちゃん", "grandmas-eightieth/grandmas-piano"))
            // Anywhere else they're the words "old woman" and "grandma".
            assertEquals(WordKind.WORD, kind("店の人は、小さいおばあさんだった。", "おばあさん", "handle-with-care/closing-time"))
            assertEquals(WordKind.WORD, kind("中から、おばあさんが出てきた。", "おばあさん", "local-trains-south/the-last-train-south"))
            assertEquals(WordKind.WORD, kind("おばあちゃんの家に行くんです。", "おばあちゃん", "crossing-guard/the-little-seat"))
            // The foundation's cast are names in every story read after they're met, ユキ in a library story too.
            assertEquals(WordKind.NAME, kind("ユキは、まだ会社だ。", "ユキ", "night-school/two-first-days"))
            // A pet a story lists is a name everywhere, and so is a sound the tokenizer files as a name.
            assertEquals(WordKind.NAME, kind("プリンと散歩に行った。", "プリン", "night-school/two-first-days"))
            assertEquals(WordKind.NAME, kind("オマケは、灰色の猫だ。", "オマケ", "crossing-guard/the-little-seat"))
            assertEquals(WordKind.NAME, kind("ドン！と音がした。", "ドン", "night-school/two-first-days"))
        }
    }

    @Test
    fun `a kana name the tokenizer splits is one name`() {
        BundledStories.tools().let { tools ->
            val names = setOf("ナナミ")
            for (text in listOf("ナナミは、驚いた。", "名前は、ナナミちゃん。", "ナナミの箱だ。")) {
                val words = tools.reader.words(text, names = names)
                assertEquals(WordKind.NAME, words.firstOrNull { it.surface == "ナナミ" }?.kind, "$text: ${words.map { it.surface }}")
            }
        }
    }

    @Test
    fun `a kana name that starts with a shorter one stays whole`() {
        BundledStories.tools().let { tools ->
            val names = setOf("ナナ", "ナナゴウ")
            for (text in listOf("来月、ナナゴウができるの。", "ナナゴウさん。", "ナナゴウに、教えてほしいの。")) {
                val words = tools.reader.words(text, names = names)
                assertEquals(WordKind.NAME, words.firstOrNull { it.surface == "ナナゴウ" }?.kind, "$text: ${words.map { it.surface }}")
            }
            // Straight before more katakana, it's still the longer name, then the word after it (#1036).
            val words = tools.reader.words("ナナゴウカフェに行った。", names = names)
            assertEquals(listOf("ナナゴウ" to WordKind.NAME, "カフェ" to WordKind.WORD), words.take(2).map { it.surface to it.kind })
        }
    }

    @Test
    fun `a kana name straight before more katakana is the name, then the word after it`() {
        BundledStories.tools().let { tools ->
            // Every kana name of the cast, before a katakana word, and drawn out by ー or cut short by ッ.
            val names = tools.catalog.chapters.flatMap { it.second.story.names }.filter { n -> n.all { it in 'ァ'..'ヺ' || it == 'ー' } }.toSet() + "ナナミ"
            val wrong = names.flatMap { name ->
                listOf("カフェ", "ノート", "ケーキ").mapNotNull { after ->
                    val words = tools.reader.words("${name}${after}に行った。", names = names)
                    val got = words.take(2).map { it.surface to it.kind }
                    if (got == listOf(name to WordKind.NAME, after to WordKind.WORD)) null else "$name$after: ${words.map { "${it.surface}/${it.kind}" }}"
                } + listOf("ー", "ッ").mapNotNull { mark ->
                    // Unless it's a word of its own: セラー (a cellar), マナー (manners), モチッ (chewy).
                    val alone = tools.reader.words("$name$mark！").first()
                    if (alone.surface == "$name$mark" && alone.kind == WordKind.WORD) return@mapNotNull null
                    val first = tools.reader.words("$name$mark！", names = names).first()
                    if (first.surface == "$name$mark" && first.kind == WordKind.NAME) null else "$name$mark: ${first.surface}/${first.kind}"
                }
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `a word that only starts like a kana name stays the word`() {
        BundledStories.tools().let { tools ->
            val names = setOf("マイ", "セラ", "マナ", "ユキ", "ソラ", "リン", "ミカ", "マル", "ショウ", "ケンタ")
            // ケンタッキー too: the ッ that draws ケンタ out is only taken in when no longer word starts there.
            // It's read whole, as the place the tokenizer files it as, the same as with no cast names at all.
            val wrong = listOf("マイク", "マイカー", "セラー", "マナー", "ユキダルマ", "ソラマメ", "リンゴ", "ミカン", "マルチ", "ショウガ", "ケンタッキー").mapNotNull { word ->
                val first = tools.reader.words("${word}に行った。", names = names).first()
                val alone = tools.reader.words("${word}に行った。").first()
                val want = if (word == "ケンタッキー") WordKind.NAME else WordKind.WORD
                if (first.surface == word && first.kind == want && first.wordId == alone.wordId) null else "$word: ${first.surface}/${first.kind}"
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `あれ is "that one" unless it's asked on its own`() {
        BundledStories.tools().let { tools ->
            fun entry(text: String) = tools.reader.words(text).first { it.surface == "あれ" }.wordId
            val that = entry("あれは、ビール。")
            assertEquals(that, entry("あれ、ビール？"))
            assertEquals(that, entry("あれ"))
            assertEquals(that, entry("昔から、ずっとあれ。"))
            assertTrue(entry("あれ？") != that, "あれ？ should be \"huh?\"")
            assertEquals(entry("あれ？"), entry("…あれ？軽いね。"))
        }
    }

    /**
     * おやすみ is お休み, whose first sense is "holiday; day off"; the
     * stories teach its "good night" (#363). Every おやすみ in them, and the
     * greetings on their own, must be N5 and taught as "good night".
     */
    @Test
    fun `おやすみ and おやすみなさい are N5 and say good night, not day off`() {
        val root = File("..")
        val db = StoryTools.dictionary(root)
        assumeTrue(db.exists(), "dictionary not built")
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { sql ->
            BundledStories.tools().let { tools ->
                fun taught(id: Long): String = sql.prepareStatement("SELECT gloss FROM sense WHERE word_id = ? AND ord = ?").use { q ->
                    q.setLong(1, id)
                    q.setInt(2, tools.senses[id] ?: 0)
                    q.executeQuery().use { if (it.next()) it.getString(1) else "" }
                }
                val said = tools.text.flatMap { (page, paragraphs) ->
                    paragraphs.flatten().filter { it.surface.startsWith("おやすみ") }.map { page to it }
                } + listOf("おやすみ。", "おやすみなさい。", "…おやすみ、リン。").map { text ->
                    text to tools.reader.words(text).first { it.surface.startsWith("おやすみ") }
                }
                assertTrue(said.size > 3, "the stories say おやすみ")
                for ((where, w) in said) {
                    val id = w.wordId ?: fail("$where: ${w.surface} has no entry")
                    assertEquals(5, tools.lexicon.entry(id)?.jlpt, "$where: ${w.surface} is ${tools.lexicon.describe(id)}")
                    assertTrue("good night" in taught(id), "$where: ${w.surface} is taught as ${taught(id)}")
                }
            }
        }
    }

    @Test
    fun `the recorded voice says 何 the way the reader reads it`() {
        BundledStories.tools().let { tools ->
            fun said(text: String) = Narration.lines(listOf(tools.reader.words(text)), listOf(null)).single().text
            assertEquals("これはなんですか？", said("これは何ですか？"))
            assertEquals("なにを食べる？", said("何を食べる？"))
        }
    }
}
