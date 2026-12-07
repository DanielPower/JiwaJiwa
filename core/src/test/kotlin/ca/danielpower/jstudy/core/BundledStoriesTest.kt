package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertSame

class BundledStoriesTest {
    /** A fresh open per test cost about 1.5 s each and grew with the stories; the tests share one. */
    @Test
    fun `the bundled stories' tools are opened once for the whole test run`() {
        assertSame(BundledStories.tools(), BundledStories.tools())
    }
}
