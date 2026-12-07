package ca.danielpower.jstudy.core

/**
 * Whether a chapter stays open whatever its gap says, and why (#534, #706, #1183): the rule [ChapterEntry.opened]
 * and [ChapterEntry.keptOpen] are worked out by, kept here so they can't drift apart.
 */
object ChapterOpening {
    /** A chapter's [opened] and [keptOpen], as [ChapterEntry] has them. */
    data class Of(val opened: Boolean, val keptOpen: Boolean)

    /**
     * A chapter you've [read], [leftHere] part way (the reader's place) or whose lesson you've read before it
     * ([lessonRead]) is opened. One opened, or in a library story open whole ([storyOpen]), stays open whatever its
     * [gap] says, unless it's read, a warm-up ([prologue]) or open by its gap anyway; opening whole by words still
     * leaves a gated topic waiting for its count, but one you opened yourself doesn't.
     */
    fun of(read: Boolean, leftHere: Boolean, lessonRead: Boolean, gap: StepGap, storyOpen: Boolean, prologue: Boolean): Of {
        val opened = opened(read, leftHere, lessonRead)
        val kept = !read && !prologue && !gap.ready && (opened || storyOpen && gap.gated.isEmpty())
        return Of(opened, kept)
    }

    /** [Of.opened] alone, for [storyOpen], which a story's chapters need before their own [of]. */
    fun opened(read: Boolean, leftHere: Boolean, lessonRead: Boolean) = read || leftHere || lessonRead

    /**
     * Whether a story of [kind] opens whole: a library story once you've started it (a chapter [opened], as
     * [SeriesEntry.started]), or once its unread chapters, some locked on their own ([unreadGaps]), would each fit
     * as you reach them ([readsInOrder], asked only then) (#706).
     */
    fun storyOpen(kind: StoryKind, opened: List<Boolean>, unreadGaps: List<StepGap>, readsInOrder: () -> Boolean): Boolean =
        kind == StoryKind.LIBRARY && (opened.any { it } || unreadGaps.any { !it.ready } && readsInOrder())
}
