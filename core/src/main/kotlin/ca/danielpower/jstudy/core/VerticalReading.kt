package ca.danielpower.jstudy.core

/**
 * When the reader offers vertical text, past the kana (#2194, Daniel): only once the N5 foundation is behind you
 * ([foundationDone], the library's own checkpoint: every foundation chapter read, at your level or passed over), or
 * your reading level is past N5. A phone is too narrow for the foundation's English stage lines inside vertical pages,
 * and labelled dialogue reads better across. Before then a saved choice of vertical waits, kept, and comes back.
 * Once open it stays open: the app saves it.
 */
object VerticalReading {
    /** What the reader's settings say under the Direction row while it waits. */
    const val LOCKED_LINE = "Vertical reading opens after the N5 stories"

    /** The same, short: at large text, and what a screen reader says on the Vertical option. */
    const val LOCKED_SHORT = "Opens after the N5 stories"

    /** Whether it's open at [readLevel], [foundationDone] asked only where the level doesn't settle it. */
    fun opens(readLevel: Int, foundationDone: () -> Boolean): Boolean = readLevel in 1..4 || foundationDone()
}
