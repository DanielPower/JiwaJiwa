package ca.danielpower.jstudy.core

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue

/**
 * One [StoryTools] over the bundled stories for the whole test JVM. A full open parses the catalog and reads every
 * chapter, about 1.5 s each time, so the tests that only read the bundled stories share this one. It's null without
 * the dictionary built, and closed when the JVM exits. Tests with their own fixture stories open their own.
 */
object BundledStories {
    private val shared: StoryTools? by lazy {
        val root = File("..")
        if (!StoryTools.dictionary(root).exists()) return@lazy null
        StoryTools.open(root).also { tools -> Runtime.getRuntime().addShutdownHook(Thread { tools.close() }) }
    }

    /** The shared tools, or skips the test when the dictionary isn't built. */
    fun tools(): StoryTools {
        assumeTrue(shared != null, "dictionary not built")
        return shared!!
    }
}
