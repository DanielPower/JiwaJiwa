package ca.danielpower.jstudy.ui

import android.content.Context
import android.media.AudioManager
import ca.danielpower.jstudy.audio.SpokenLine
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLooks
import ca.danielpower.jstudy.core.KanaPreview
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaRules
import ca.danielpower.jstudy.core.KanaSession
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.PreviewKana
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.SittingCue
import ca.danielpower.jstudy.core.StepToLearn
import ca.danielpower.jstudy.core.Voices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Kana practice for [AppViewModel], which owns it and keeps the functions screens call: a sitting of
 * practice, a chapter's kana preview and a warm-up's row (#662).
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

    /** Lessons still to show after the one open, before a preview's kana (#299). */
    private var kanaLessonsAfter: List<KanaLesson> = emptyList()
    private var kanaThenCards = false
    // A kana warm-up's chapter, opened once its row's practice is done.
    internal var kanaThenStory: Long? = null
    private var kanaFromReviewTab = false
    // Today's set waited for the sitting's checks (#842): it goes on to it once they're done (#927).
    private var kanaSetHeld = false
    // Kana checked and learned earlier in the sitting, before it went on to another set, for the done page's counts.
    private var kanaCheckedBefore = 0
    private var kanaLearnedBefore = 0
    // The word cards' answers this sitting goes on to, at the fewest, counted as it starts so the cue covers them (#1118).
    private var cardsAfter = 0
    // This sitting brought in one of today's sets: it goes on to the next of them, if the day has room (#1146).
    private var kanaTodaysSet = false
    // The answers of today's sets still to come in the sitting, at the fewest: held for the checks, or after the open one.
    private var heldAsks = 0
    // The study day a new set's intro was closed on: Start studying leaves that set out then, so it still reaches the cards.
    private var kanaSetPutOff: Long? = null
    // The chapter a kana preview is before, with its step to learn: it opens once the preview's done or skipped.
    private var kanaPreviewFor: Pair<SavedStory, StepToLearn?>? = null

    /** After a restore or reset: the sitting came from the old progress. */
    fun forget() {
        kanaSession = null
        kanaThenCards = false
        kanaThenStory = null
        kanaFromReviewTab = false
        kanaPreviewFor = null
    }

    /** Start studying, on the Review tab: any kana due first, then the word cards. */
    fun startStudy() = launchIo {
        val now = now()
        val kana = repo.kanaCounts(now)
        // A new set closed at its intro today waits for Home's card, unless there's nothing else to do.
        val putOff = kanaSetPutOff == repo.clock().dayOf(now)
        when {
            kana == null -> beginReview()
            kana.check > 0 -> beginKana(thenCards = true, withSet = !putOff)
            kana.new > 0 && (!putOff || repo.cardsDue(now) == 0) -> beginKana(thenCards = true)
            else -> beginReview()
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
            cardsAfter = if (thenCards) repo.session(at).asksLeft(at) else 0
        }
        if (warmUp == null) kanaThenStory = null
        kanaThenCards = thenCards
        startKanaSitting()
        val s = repo.kanaSession(at, more, withSet, warmUp?.first)
        kanaSession = s
        val today = repo.clock().dayOf(at)
        val before = repo.kanaState()
        kanaSetHeld = withSet && !more && warmUp == null && before.setHeld(today, at)
        kanaTodaysSet = warmUp == null && s.newSet.isNotEmpty() && (goingOn || (withSet && !more))
        // Today's sets as the sitting starts include the one it opens on, whose answers the session counts.
        val after = when {
            kanaSetHeld -> before.todaysSets(today)
            kanaTodaysSet -> before.todaysSets(today).drop(1)
            else -> emptyList()
        }
        heldAsks = after.sumOf { before.newIn(it).size } * KanaRules.FIRST_RIGHTS
        kanaIntro = null
        kanaLessonsAfter = emptyList()
        if (s.newSet.isEmpty()) return askKana()
        val state = repo.kanaState()
        val texts = s.newSet.map { it.text }
        val intro = KanaStep.Intro(
            s.newSet,
            repo.kanaExamples(texts),
            state.setNumber(texts.first()),
            state.introLine(texts.first()),
            KanaLooks.notesFor(texts),
            likes = likes(state, texts),
        )
        val lesson = if (warmUp != null) warmUp.second else state.nextLesson()
        kanaIntro = if (lesson == null) intro else KanaStep.Lesson(lesson, intro, if (lesson == KanaLesson.BORROWED) repo.kanaExamples(BORROWED_ROWS) else emptyMap())
        askKana()
    }

    private fun startKanaSitting() {
        kanaPreviewFor = null
        kanaNoSound = false
        // Until the phone's speech engine says, assume it has a Japanese voice; it's started here, for the sounds.
        val phone = voiceEngine?.state?.value
        repo.hasJapaneseVoice = phone == null || !phone.ready || !phone.missing
        if (voiceEngine == null) viewModelScope.launch { voice.state }
    }

    /** Before [story]: [kana] it uses that you haven't practised, each in its word, with a quick check of each. */
    fun beginKanaPreview(story: SavedStory, learn: StepToLearn?, kana: List<PreviewKana>) {
        startKanaSitting()
        kanaPreviewFor = story to learn
        sitting.start()
        cardsAfter = 0
        heldAsks = 0
        kanaThenCards = false
        kanaFromReviewTab = false
        val s = repo.kanaPreviewSession(now(), kana)
        kanaSession = s
        val examples = repo.previewExamples(story, kana)
        // Kana listed ahead for a word in a later chapter go under their own line, naming the word once.
        val (here, later) = KanaPreview.groups(kana)
        val comingUp = later.map { g -> examples[g.first().kana].let { e -> KanaPreview.laterLine(g.first(), e?.meaning.orEmpty(), e?.of, e?.from) } to g.map { it.kana } }
        val line = if (here.isEmpty()) PREVIEW_LATER_LINE else PREVIEW_LINE
        val state = repo.kanaState()
        val texts = s.newSet.map { it.text }
        val intro = KanaStep.Intro(s.newSet, examples, 0, line, emptyList(), preview = true, comingUp = comingUp, likes = likes(state, texts))
        // The first ゛ or katakana gets its lesson first, as a set's would (#299).
        val lessons = state.previewLessons(texts)
        kanaIntro = lessons.firstOrNull()?.let { KanaStep.Lesson(it, intro, emptyMap()) } ?: intro
        kanaLessonsAfter = lessons.drop(1)
        askKana()
    }

    /**
     * [lesson]'s page as it was before its set, for reading again: the set's
     * kana for the vowels' examples and lookalikes, but no sitting and no
     * progress touched.
     */
    fun reread(lesson: KanaLesson): KanaStep.Lesson {
        val texts = KanaCourse.sets.first { it.lesson == lesson }.kana
        val intro = KanaStep.Intro(
            texts.mapNotNull(KanaCourse::unit),
            if (lesson == KanaLesson.VOWELS) repo.kanaExamples(texts) else emptyMap(),
            0,
            "",
            KanaLooks.notesFor(texts),
        )
        return KanaStep.Lesson(lesson, intro, if (lesson == KanaLesson.BORROWED) repo.kanaExamples(BORROWED_ROWS) else emptyMap())
    }

    private fun likes(state: KanaState, texts: List<String>): Map<String, String> =
        texts.mapNotNull { t -> state.likeLine(t)?.let { t to it } }.toMap()

    /** The preview's done or skipped: on to its chapter, its grammar page first. */
    private fun endKanaPreview(): Boolean {
        val (story, learn) = kanaPreviewFor ?: return false
        kanaPreviewFor = null
        kanaSession = null
        reader.continueChapter(story, learn, preview = false)
        return true
    }

    /** On from a set's lesson to its intro; gone on from, the lesson has been seen and won't show again (#1118). */
    fun kanaLessonDone() = launchIo {
        val s = _screen.value as? Screen.Kana ?: return@launchIo
        val step = s.step as? KanaStep.Lesson ?: return@launchIo
        repo.kanaLessonSeen(step.lesson)
        val next = kanaLessonsAfter.firstOrNull()
        kanaLessonsAfter = kanaLessonsAfter.drop(1)
        _screen.value = s.copy(step = next?.let { step.copy(lesson = it) } ?: step.intro)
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
            _screen.value = Screen.Kana(intro, s.newRemaining, s.checkRemaining, kanaProgress(s))
            return
        }
        _screen.value = Screen.Kana(KanaStep.Ask(q, now(), fresh), s.newRemaining, s.checkRemaining, kanaProgress(s))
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

    /** The sitting's cue: this session's answers left, a held set's still to come, and the cards after. */
    private fun kanaProgress(s: KanaSession): SittingCue {
        return sitting.at(s.asksLeft + heldAsks + cardsAfter)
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
        // A preview's kana aren't the day's set, which still comes in by itself.
        if (ask.fresh && kanaPreviewFor == null) repo.kanaSetStarted(at)
        _screen.value = Screen.Kana(ask.copy(picked = choice, result = result, answeredAt = at), s.newRemaining, s.checkRemaining, kanaProgress(s))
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
        if (endKanaPreview()) return
        val s = kanaSession ?: return showHome()
        // A warm-up goes straight on to its lines, which are the row's first read.
        kanaThenStory?.let { id ->
            kanaThenStory = null
            kanaSession = null
            return repo.onePath { reader.showStory(id) }
        }
        val at = now()
        val state = repo.kanaState()
        val clock = repo.clock()
        val today = clock.dayOf(at)
        val counts = state.counts(today, at, clock.startOf(today + 1))
        val brought = s.newSet.map { it.text }.toSet()
        val practised = s.practised
        // The checks are done, so the set they held opens: on to it in the same sitting, as Home's card promised (#927).
        // Or a set's done and the day has room for the next, a short row (や after ま, #1146): on to it too.
        if ((kanaSetHeld || kanaTodaysSet) && state.setOpens(today, at) && !state.nextSet().isNullOrEmpty()) {
            kanaSetHeld = false
            kanaCheckedBefore += practised.count { it !in brought }
            kanaLearnedBefore += practised.count { it in brought }
            return beginKana(thenCards = kanaThenCards, more = true, goingOn = true)
        }
        kanaSetHeld = false
        kanaTodaysSet = false
        val before = kanaCheckedBefore
        val learnedBefore = kanaLearnedBefore
        kanaCheckedBefore = 0
        kanaLearnedBefore = 0
        _screen.value = Screen.Kana(
            KanaStep.Done(
                learned = learnedBefore + practised.count { it in brought },
                checked = before + practised.count { it !in brought },
                chart = KanaChart(state, today),
                later = counts.later,
                more = state.nextSet()?.size ?: 0,
                cardsNext = if (kanaThenCards) repo.cardsDue(at) else 0,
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
        if (endKanaPreview()) return@launchIo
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
