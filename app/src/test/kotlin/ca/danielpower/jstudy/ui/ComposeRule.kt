package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf

/**
 * A compose rule for Robolectric tests of what a screen reader is given:
 * `@get:Rule val compose = composeRuleWithActivity()`. The app's unit tests
 * don't merge its manifest and resources (that would need the built
 * dictionary), so the activity the rule starts is registered here, and the
 * app's fonts don't load: draw with FontFamily.Default.
 */
fun composeRuleWithActivity(): ComposeContentTestRule = ActivityComposeRule(createComposeRule())

private class ActivityComposeRule(private val rule: ComposeContentTestRule) : ComposeContentTestRule by rule {
    override fun apply(base: Statement, description: Description): Statement {
        val inner = rule.apply(base, description)
        return object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                inner.evaluate()
            }
        }
    }
}
