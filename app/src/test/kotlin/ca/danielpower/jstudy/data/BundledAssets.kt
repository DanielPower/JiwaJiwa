package ca.danielpower.jstudy.data

import java.io.File
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue

/**
 * The built dictionary and stories (:core:storyAssets) that the bundled-stories tests read. Without them those tests
 * skip, as on a machine that hasn't built them, unless the build runs with -Pbundled=required (Check pull request and
 * release), which builds the stories first and makes a missing one a failure, so the tests can't pass unrun.
 */
object BundledAssets {
    val dictionary = File("../app/src/main/assets/databases/dictionary.db")
    val stories = File("../core/build/generated/storyAssets")

    /** Skips the test when the dictionary or the stories aren't built, or fails it when they're required. */
    fun assume() {
        val missing = listOfNotNull(
            "dictionary not built".takeUnless { dictionary.exists() },
            "stories not built".takeUnless { File(stories, "needs.bin").exists() },
        )
        if (missing.isEmpty()) return
        if (System.getProperty("jstudy.bundled") == "required") fail("-Pbundled=required, but the ${missing.joinToString(" and ")}")
        assumeTrue(missing.joinToString(), false)
    }
}
