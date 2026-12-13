package ca.danielpower.jstudy.ui

import android.content.Context
import android.media.AudioManager
import ca.danielpower.jstudy.audio.SpokenLine
import ca.danielpower.jstudy.core.AfterSitting
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLooks
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.SittingCue
import ca.danielpower.jstudy.core.SittingPlan
import ca.danielpower.jstudy.core.Voices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Kana practice for [AppViewModel], which owns it and keeps the functions screens call: a sitting of
 * practice and a warm-up's row (#662).
 */
internal class KanaPractice(private val host: FlowHost) {
    private val repo get() = host.repo
    private val _screen get() = host.screen
    private val _speech get() = host.speech
    private val viewModelScope get() = host.scope
    private val voice get() = host.voice
    private val voiceEngine get() = host.voiceEngine
    private val reader get() = host.reader
    private fun launchIo(block: suspend () -> Unit) = host.launchIo(block)
    private fun now() = host.now()
    private fun showHome() = host.showHome()
    private fun showReviewTab() = host.showReviewTab()
    private fun beginReview() = host.beginReview()
    private val sitting get() = host.sitting

    // Kana practice: the sitting, whether word cards follow it, and the tab it was started from.
    private var kanaSession: KanaSession? = null
    /** "Can't listen now" was tapped this sitting: no more questions by sound until it ends. */
    private var kanaNoSound = false
    // The new set's lesson or intro, held until the checks before it are done.
    private var kanaIntro: KanaStep? = null

    private var kanaThenCards = false
    // A kana warm-up's chapter, opened once its row's practice is done.
    internal var kanaThenStory: Long? = null
    private var kanaFromReviewTab = false
    // What the sitting holds for later: a set held for its checks (#842, #927), or one of today's sets with the next to go on to (#1146).
    private var plan = SittingPlan()
    // Kana checked and learned earlier in the sitting, before it went on to another set, for the done page's counts.
    private var kanaCheckedBefore = 0
    private var kanaLearnedBefore = 0
    // The word cards' answers this sitting goes on to, at the fewest, counted as it starts so the cue covers them (#1118).
    private var cardsAfter = 0
    // The study day a new set's intro was closed on: Start studying leaves that set out then, so it still reaches the cards.
    private var kanaSetPutOff: Long? = null

    /** After a restore or reset: the sitting came from the old progress. */
    fun forget() {
        kanaSession = null
        kanaThenCards = false
        kanaThenStory = null
        kanaFromReviewTab = false
    }

    /** Start studying, on the Review tab: any kana due first, then the word cards. */
    fun startStudy() = launchIo {
        val now = now()
        val kana = repo.kanaCounts(now)
        // A new set closed at its intro today waits for Home's card, unless there's nothing else to do.
        val putOff = kanaSetPutOff == repo.clock().dayOf(now)
        // Past the day's time the cards keep for tomorrow (#1412): the put-off set is all there is to do, and a way
        // into the cards all the same is keeping on, as every other one is, so it never ends before its first card.
        val ends = repo.pace(now).sittingEnds
        when {
            kana != null && kana.check > 0 -> beginKana(thenCards = true, withSet = !putOff)
            kana != null && kana.new > 0 && (!putOff || ends || repo.cardsDue(now) == 0) -> beginKana(thenCards = true)
            else -> {
                if (ends) repo.keepReviewing(now)
                beginReview()
            }
        }
    }

    /** Kana practice from Home's Next card, going on to the cards ([thenCards]) when the card says so. */
    fun startKana(thenCards: Boolean) = launchIo { beginKana(thenCards) }

    /** "5 new kana" at the end of kana practice: the next set, now. */
    fun moreKana() = launchIo { beginKana(thenCards = kanaThenCards, more = true) }

    /**
     * A sitting of kana practice. A kana warm-up passes its row ([warmUp]: the kana to bring in, and the
     * lesson before them, if any), and its chapter opens when the sitting's done. [goingOn]: the same
     * sitting going on to the next of today's sets ([KanaState.todaysSets]).
     */
    fun beginKana(thenCards: Boolean, more: Boolean = false, withSet: Boolean = true, warmUp: Pair<List<String>, KanaLesson?>? = null, goingOn: Boolean = false) {
        val at = now()
        if (!more) {
            kanaFromReviewTab = _screen.value is Screen.ReviewTab
            kanaCheckedBefore = 0
            kanaLearnedBefore = 0
            sitting.start()
            // Not past the day's time, where the sitting ends at the kana (#1412).
            cardsAfter = if (thenCards && !repo.pace(at).sittingEnds) repo.session(at).asksLeft(at) else 0
        }
        if (warmUp == null) kanaThenStory = null
        kanaThenCards = thenCards
        startKanaSitting()
        val s = repo.kanaSession(at, more, withSet, warmUp?.first)
        kanaSession = s
        // Nothing's answered yet, so this is the progress the session starts from, as practice asks it (the day back, #2072).
        val state = repo.kanaAsked(at)
        plan = state.sittingPlan(repo.clock().dayOf(at), at, more, withSet, warmUp = warmUp != null, goingOn = goingOn, opensSet = s.newSet.isNotEmpty())
        kanaIntro = null
        if (s.newSet.isEmpty()) return askKana()
        val texts = s.newSet.map { it.text }
        val intro = KanaStep.Intro(
            s.newSet,
            repo.kanaExamples(texts),
            state.setNumber(texts.first()),
            state.introLine(texts.first(), repo.clock().dayOf(at)),
            KanaLooks.notesFor(texts),
            likes = likes(state, texts),
        )
        val lesson = if (warmUp != null) warmUp.second else state.nextLesson(repo.clock().dayOf(at))
        kanaIntro = if (lesson == null) intro else KanaStep.Lesson(lesson, intro, state.katakanaCarryLine(), state.katakanaRowsLine())
        askKana()
    }

    private fun startKanaSitting() {
        kanaNoSound = false
        // Until the phone's speech engine says, assume it has a Japanese voice; it's started here, for the sounds.
        val phone = voiceEngine?.state?.value
        repo.hasJapaneseVoice = phone == null || !phone.ready || !phone.missing
        if (voiceEngine == null) viewModelScope.launch { voice.state }
    }

    /**
     * [lesson]'s page as it was before its set, for reading again: the set's
     * kana for the vowels' and borrowed sounds' examples and lookalikes, but
     * no sitting and no progress touched.
     */
    fun reread(lesson: KanaLesson): KanaStep.Lesson {
        val texts = KanaCourse.sets.first { it.lesson == lesson }.kana
        val intro = KanaStep.Intro(
            texts.mapNotNull(KanaCourse::unit),
            if (lesson == KanaLesson.VOWELS || lesson == KanaLesson.BORROWED) repo.kanaExamples(texts) else emptyMap(),
            0,
            "",
            KanaLooks.notesFor(texts),
        )
        val state = repo.kanaState()
        return KanaStep.Lesson(lesson, intro, state.katakanaCarryLine(), state.katakanaRowsLine())
    }

    private fun likes(state: KanaState, texts: List<String>): Map<String, String> =
        texts.mapNotNull { t -> state.likeLine(t)?.let { t to it } }.toMap()

    /** On from a set's lesson to its intro; gone on from, the lesson has been seen and won't show again (#1118). */
    fun kanaLessonDone() = launchIo {
        val s = _screen.value as? Screen.Kana ?: return@launchIo
        val step = s.step as? KanaStep.Lesson ?: return@launchIo
        repo.kanaLessonSeen(step.lesson)
        _screen.value = s.copy(step = step.intro)
    }

    /** On from a new set's intro; with [know], "I know these": each is asked once, and quick and right is clear. */
    fun practiseKana(know: Boolean = false) = launchIo {
        if (know) kanaSession?.checkKnown()
        askKana()
    }

    private fun askKana() {
        val s = kanaSession ?: return showHome()
        val q = s.next(canHear()) ?: return kanaDone()
        val fresh = s.newSet.any { it.text == q.unit.text }
        // The session asks due checks first; the new set's pages come just before its first kana,
        // or before a missed check's retry, as the gap after the miss.
        kanaIntro?.takeIf { fresh || q.opensSet }?.let { intro ->
            kanaIntro = null
            _screen.value = Screen.Kana(intro, newLeft(s), s.checkRemaining, kanaProgress(s))
            return
        }
        _screen.value = Screen.Kana(KanaStep.Ask(q, now(), fresh), newLeft(s), s.checkRemaining, kanaProgress(s))
        // Asked by sound, the sound plays as the question opens.
        if (q.listen) sayKana(q.unit.text)
    }

    /** Whether a kana can be asked by sound: not with the media volume at 0, or after "Can't listen now". */
    private fun canHear(): Boolean {
        val audio = host.app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return !kanaNoSound && audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    /** "Can't listen now": the open sound question becomes the same kana by sight, with no miss, and the rest of the sitting too. */
    fun cantListen() = launchIo {
        val ask = (_screen.value as? Screen.Kana)?.step as? KanaStep.Ask ?: return@launchIo
        if (ask.result != null || !ask.question.listen) return@launchIo
        kanaNoSound = true
        askKana()
    }

    /** The header's "8 new": this session's, and those of today's sets the sitting goes on to. */
    private fun newLeft(s: KanaSession) = s.newRemaining + plan.heldNew

    /** The sitting's cue: this session's answers left, a held set's still to come, and the cards after. */
    private fun kanaProgress(s: KanaSession): SittingCue {
        return sitting.at(s.asksLeft + plan.heldAsks + cardsAfter)
    }

    /** Answer the open kana question with [choice]: timed from when it opened, and saved straight away. */
    fun answerKana(choice: String) = launchIo {
        val state = _screen.value as? Screen.Kana ?: return@launchIo
        val ask = state.step as? KanaStep.Ask ?: return@launchIo
        val at = now()
        if (kanaTap(ask.shownAt, ask.answeredAt, at) != KanaTap.ANSWER) return@launchIo
        val s = kanaSession ?: return@launchIo
        val millis = at - ask.shownAt
        val result = s.answer(ask.question, choice, millis, at)
        sitting.answer()
        repo.saveKana(result, at, millis)
        if (ask.fresh) repo.kanaSetStarted(at)
        _screen.value = Screen.Kana(ask.copy(picked = choice, result = result, answeredAt = at), newLeft(s), s.checkRemaining, kanaProgress(s))
        // Right or wrong, the right answer's sound: after a miss, it's the one to hear.
        sayKanaAnswer(ask.question)
    }

    /** On from an answered question: a right one goes by itself, a wrong one on a tap, and either on a tap anywhere. */
    fun nextKana() = launchIo {
        val ask = (_screen.value as? Screen.Kana)?.step as? KanaStep.Ask ?: return@launchIo
        val sound = voice.state.value
        val wrong = ask.result?.correct == false
        if (kanaTap(ask.shownAt, ask.answeredAt, now(), wrong, sound.playing && sound.key == KANA_KEY) == KanaTap.GO_ON) askKana()
    }

    private fun kanaDone() {
        val s = kanaSession ?: return showHome()
        // A warm-up goes straight on to its lines, which are the row's first read.
        kanaThenStory?.let { id ->
            kanaThenStory = null
            kanaSession = null
            return repo.onePath { reader.showStory(id) }
        }
        val at = now()
        // As practice asks it: on the day back, a set the day's time left won't take doesn't open (#2072).
        val state = repo.kanaAsked(at)
        val clock = repo.clock()
        val today = clock.dayOf(at)
        val counts = state.counts(today, at, clock.startOf(today + 1))
        val brought = s.newSet.map { it.text }.toSet()
        val practised = s.practised
        val done = when (val next = state.afterSitting(plan, today, at, practised)) {
            AfterSitting.GoOn -> {
                kanaCheckedBefore += practised.count { it !in brought }
                kanaLearnedBefore += practised.count { it in brought }
                return beginKana(thenCards = kanaThenCards, more = true, goingOn = true)
            }
            is AfterSitting.Done -> next
        }
        val before = kanaCheckedBefore
        val learnedBefore = kanaLearnedBefore
        kanaCheckedBefore = 0
        kanaLearnedBefore = 0
        _screen.value = Screen.Kana(
            KanaStep.Done(
                learned = learnedBefore + practised.count { it in brought },
                checked = before + practised.count { it !in brought },
                chart = KanaChart(state, today),
                laterAt = counts.laterAt,
                more = done.more,
                // Not once the kana take the day's time: the cards' sitting would end at once, and they keep for tomorrow (#1412).
                cardsNext = repo.pace(at).takeIf { kanaThenCards && !it.sittingEnds }?.sittingCards ?: 0,
                offer = done.offer,
            ),
        )
    }

    /** After kana practice started from Start studying: on to the word cards. */
    fun kanaThenReview() = launchIo {
        kanaSession = null
        host.beginReview(goingOn = true)
    }

    /** Leave kana practice: what's answered is saved already. */
    fun closeKana() = launchIo {
        val step = (_screen.value as? Screen.Kana)?.step
        if (step is KanaStep.Intro || step is KanaStep.Lesson) kanaSetPutOff = repo.clock().dayOf(now())
        kanaSession = null
        kanaThenStory = null
        if (kanaFromReviewTab) showReviewTab() else showHome()
    }

    /** A kana's sound: its recording, else the phone's voice. */
    fun sayKana(text: String) {
        viewModelScope.launch {
            val clip = withContext(Dispatchers.IO) { repo.kanaClip(text) }
            val rate = _speech.value.rate
            if (clip == null) {
                voice.say(text, rate) { voices -> Voices.narrator(voices, null) }
            } else {
                voice.play(KANA_KEY, 0, rate, single = true) { voices -> listOf(SpokenLine(text, Voices.narrator(voices, null), clip)) }
            }
        }
    }

    /** Kana one after the other, as a lesson's か → が row says both. */
    fun sayKanas(texts: List<String>) {
        viewModelScope.launch {
            val clips = withContext(Dispatchers.IO) { texts.map { repo.kanaClip(it) } }
            voice.play(KANA_KEY, 0, _speech.value.rate) { voices -> texts.mapIndexed { i, text -> SpokenLine(text, Voices.narrator(voices, null), clips[i]) } }
        }
    }

    /** Waits, up to [max] ms, while a kana's recording is still playing, so the next question's sound doesn't cut it off. */
    suspend fun awaitKanaSound(max: Long) {
        withTimeoutOrNull(max) { voice.state.first { !(it.playing && it.key == KANA_KEY) } }
    }

    /** The sound of a right answer: the kana's, or for a mark, the word it's in. */
    private fun sayKanaAnswer(question: KanaQuestion) {
        if (question.unit.mark) viewModelScope.launch { voice.say(question.prompt, _speech.value.rate) { Voices.narrator(it, null) } } else sayKana(question.unit.text)
    }

    private companion object {
        /** What's played for a kana's sound. */
        const val KANA_KEY = -2L
    }
}
