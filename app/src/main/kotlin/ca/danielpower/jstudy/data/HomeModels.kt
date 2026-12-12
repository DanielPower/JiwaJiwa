package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Kana
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.LearnedAs
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.Library
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.Recent
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.core.WordDay
import ca.danielpower.jstudy.core.WordsWait
import ca.danielpower.jstudy.core.pathWaitsOnWords
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.PathStart
import ca.danielpower.jstudy.core.StoryPath
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.SeriesEntry

data class Summary(
    val newCards: Int,
    val learning: Int,
    val reviews: Int,
    /**
     * Learning cards not due yet that a sitting started now takes too, mostly the words just read; not in [learning].
     * Every one, in the next few minutes or later today, as the sitting holds them all (#1705).
     */
    val learningAhead: StudySession.ComingDue = StudySession.ComingDue(0, 0),
    val streak: Int,
    /** Whether today already counts towards the streak: a review answered, a chapter finished or kana practised. */
    val activeToday: Boolean,
    val daysAhead: Int,
    val reviewedToday: Int,
    val correctToday: Int,
    val today: Long,
    /** Word card answers per study day over the last year. */
    val answersPerDay: Map<Long, Int>,
    /** Study days a chapter was finished on. */
    val readDays: Set<Long>,
    /** Study days with kana practice. */
    val kanaDays: Set<Long> = emptySet(),
    /** Cards each of the next week's days opens with, tomorrow first: reviews and new English → Japanese cards (#752). */
    val comingUp: List<Int>,
    /** Whether any word has been started, so there's ever been anything to review. */
    val started: Boolean = true,
    /** Kana practice, while any kana isn't clear; null once they all are. */
    val kana: KanaCounts? = null,
    /** Once all are clear, how many kana you learned here (none if you read them all already). */
    val kanaLearned: Int = 0,
    /** Whether the last of them came clear today. */
    val kanaClearToday: Boolean = false,
    /** A chapter you opened and left before finishing: its new words join reviews when you do. */
    val unfinished: Candidate<ChapterEntry>? = null,
    /** For a learner with kana warm-ups, the chapter after them; null without. */
    val afterWarmUps: AfterWarmUps? = null,
    /** Before the first word, the warm-up to read next, once any has been read (#1229). */
    val nextWarmUp: ChapterEntry? = null,
    /** Set when Home says [nextWarmUp] is for tomorrow, as [Dashboard.warmUpsDone]: the tab doesn't push it. */
    val warmUpsDone: WarmUpsDone? = null,
    /** Before the first word, while warm-ups remain: Home's pick, as [Dashboard.next], so the tab points the same way (#1779). */
    val homeNext: NextUp<ChapterEntry>? = null,
    /** As [Dashboard.warmUpRow], for [homeNext]. */
    val warmUpRow: Int = 0,
    /** With nothing left to review today, what one more "Study more" would bring in (#1851); null otherwise. */
    val studyAhead: StudyAheadOffer? = null,
) {
    /** Whether any kana was answered today. */
    val kanaToday: Boolean get() = today in kanaDays

    /** With nothing due and nothing answered today, there's been nothing to be done with yet (#1188). */
    val nothingDueYet get() = reviewedToday == 0 && !kanaToday
    val anythingDue get() = newCards + learning + reviews > 0
}

/** What "Study more" would bring in now: [cards] in all, English → Japanese cards among them when [production] (#606, #1851). */
data class StudyAheadOffer(val cards: Int, val production: Boolean)

/** The warm-ups' stop as Home's card has it ([done], with the [kana] counts its lines read), for the Read tab (#1777). */
data class KanaDayStop(val done: WarmUpsDone, val kana: KanaCounts?)

/** The first [chapter] after the kana warm-ups: the first to add words, as warm-ups add none (#1112). */
data class AfterWarmUps(val chapter: ChapterEntry, val warmUpsRead: Boolean) {
    // The chapter by id alone: it's in the path already.
    override fun toString() = "AfterWarmUps(${chapter.story.pathId}, warmUpsRead=$warmUpsRead)"
}

/** Everything Home shows: what to do next, and how far you've come. */
data class Dashboard(
    val today: Long,
    val next: NextUp<ChapterEntry>,
    val pace: Pace,
    /** Study days with a review answered, a chapter finished or kana practised. */
    val activeDays: Set<Long>,
    val streak: Int,
    /** Words seen, known and mastered at the end of each day, up to today. */
    val words: List<WordDay>,
    /** "Plus 667 from your N5 level": level-filled and imported words [words] leaves out until you meet them ([WordHistory.met]); null with none. */
    val waiting: String? = null,
    /** As [Summary.afterWarmUps]. */
    val afterWarmUps: AfterWarmUps? = null,
    /** Words started and grammar learned in the week up to the last day anything was ([Recent.from]), newest first ([Recent.pick]). */
    val recent: List<RecentItem>,
    /**
     * Before any word is started, every kana practised so far ([KanaState.met]), for the Words box's "15 kana so
     * far", and the week's of them for Recent's chips (#1447); 0 and empty once words show.
     */
    val kanaSoFar: Int = 0,
    val recentKana: List<String> = emptyList(),
    /** Reviews due past today's review limit, which wait for the days after. */
    val reviewsLater: Int = 0,
    /** Once every chapter's read and nothing is due, one to read again. */
    val readAgain: ReadAgain? = null,
    /** Kana practice, while any kana isn't clear. */
    val kana: KanaCounts? = null,
    /** How long your sittings take, for the kana card's time ([SittingPace.measure]). */
    val sittingPace: SittingPace = SittingPace.DEFAULT,
    /** The cards a sitting would open with now, by learning step, for how many answers they take (#1114). */
    val cardsDue: CardsDue = CardsDue(),
    /** Days since you last studied before today ([Suggest.daysAway]). */
    val daysAway: Int = 0,
    /** Where the path starts, past what's already at your level. */
    val start: PathStart = PathStart(0, 0),
    /** The title of the story before [start], when it's the one story folded whole. */
    val startAfter: String? = null,
    /** Every foundation and core story is at your level, so you start in the library ([StoryPath.start]). */
    val pathAtLevel: Boolean = false,
    /** A library story for the card's "or" line this study day ([BranchMention], [Library.offers]). */
    val branch: SeriesEntry? = null,
    /** [branch]'s primary genre, as the line names it ("New story: The Bakery on the Hill · Food"). */
    val branchGenre: String? = null,
    /** The story on your path, when its next chapter waits on new words and Home offers another ([pathWaitsOnWords], #946). */
    val pathWaits: WordsWait? = null,
    /** Once, after a chapter finished the foundation: the N5 stories done and what comes next (#1486). */
    val foundationDone: FoundationDone? = null,
    /** The kana not practised yet, for romaji over the lesson card's title and Recent's chips (#1113, #1174); empty with neither. */
    val unreadKana: Set<String> = emptySet(),
    /** Set when today's warm-ups are done ([Suggest.warmUpsDone]): the card says "Good for today" instead (#1147). */
    val warmUpsDone: WarmUpsDone? = null,
    /**
     * The new kana in the row of the warm-up [next] offers, when opening it runs kana practice first, any checks
     * due then that row (#1171); 0 when it doesn't.
     */
    val warmUpRow: Int = 0,
    /** Set on the day you come back after a break ([Suggest.AWAY_DAYS]): what you'd done before it, and where to pick up. */
    val returning: Returning? = null,
)

/**
 * Back after a break (#1248, #1249): the [chapters] (not warm-ups) and [words] you'd read and started, which are all
 * still yours, and the [last] chapter you read, to read again as a way back into the story.
 */
data class Returning(val chapters: Int, val words: Int, val last: ChapterEntry?) {
    override fun toString() = "Returning($chapters, $words, ${last?.story?.pathId})"
}

/** Today's warm-ups are done (#1147): the one that could come [next], and how many new kana today brought in (#1175). */
data class WarmUpsDone(val next: ChapterEntry, val newKana: Int, val offer: KanaOffer = KanaOffer(newKana, KanaOffer.Kind.OPEN))

/** A chapter you've read to read again, and how many of its words reading it would review. */
data class ReadAgain(val entry: ChapterEntry, val due: Int)

/** A word or grammar topic on Home's Recent row. */
sealed interface RecentItem {
    /**
     * [title] is what heads the word, drawn as [pieces]: its furigana over the kanji (shown only when [furigana]) and
     * romaji over the kana not practised yet, as the reader draws a word (#1290).
     */
    data class NewWord(val word: Word, val title: String, val pieces: List<RubyPiece> = listOf(RubyPiece(title, null)), val furigana: Boolean = false) : RecentItem
    data class NewGrammar(val topic: GrammarTopic, val pageId: Long) : RecentItem
}

/**
 * A grammar topic for the Dictionary tab's Grammar list: whether you've met it, where, and its page. Met, [taughtIn]
 * is a chapter you've read, or null with [fromLevel] ("From your N5 level", [GrammarFromLevel]) when your level met it.
 */
data class GrammarRow(
    val topic: GrammarTopic,
    val seen: Boolean,
    val taughtIn: ChapterEntry?,
    val pageId: Long,
    val opensIn: ChapterEntry? = null,
    val fromLevel: String? = null,
)

/** Numbers for the stats screen. */
data class Stats(
    val today: Long,
    /** Cards waiting on each of the next 30 days: today's queue now, then as each day would open (#752). */
    val forecast: List<Int>,
    /** Answers and right answers on each of the last 30 days, oldest first. */
    val answers: List<Pair<Int, Int>>,
    /** Right and total answers on cards in review, over the last 30 days and ever. */
    val recall30: Pair<Int, Int>,
    val recallAll: Pair<Int, Int>,
    /** N5 to N1, or none until a reading level is picked. */
    val levels: List<LevelStats>,
    val wordsStarted: Int,
    val totalAnswers: Int,
    val studyDays: Int,
)

/** Words of one JLPT level by how far along they are. Each count includes the ones after it. */
data class LevelStats(val label: String, val total: Int, val started: Int, val known: Int, val mastered: Int)

/**
 * N5 to N1: of each level's [counts] words, how many of your [statuses] have started, are known and are mastered.
 * Words never reviewed ([NotReviewed]: あ is N5) and words learned as another ([LearnedAs]: 一緒 is 一緒に's) are
 * left out of both, as the N5 gate leaves them out (#1116, #1362).
 */
internal fun levelStats(levelOf: Map<Long, Int>, counts: Map<Int, Int>, statuses: Map<Long, WordStatus>): List<LevelStats> =
    (5 downTo 1).map { level ->
        val mine = statuses.filter { (id, st) -> levelOf[id] == level && !NotReviewed.has(id) && !LearnedAs.has(id) && st.state != CardState.NEW && !st.suspended }.values
        LevelStats(
            label = "N$level",
            total = (counts[level] ?: 0) - (NotReviewed.IDS + LearnedAs.WORDS.keys).count { levelOf[it] == level },
            started = mine.size,
            known = mine.count { it.mastery >= MasteryRules.HIDE_AT },
            mastered = mine.count { it.mastery >= MasteryRules.OFF_AT },
        )
    }
