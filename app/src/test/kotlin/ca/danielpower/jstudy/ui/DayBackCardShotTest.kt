package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.data.Repository
import java.io.File
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home on the day back with 45 word reviews due and room for one of the day's two kana sets (#2134): drawn on a phone in
 * the light theme and saved to app/build/day-back, with the card's text checked to say the new kana come tomorrow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DayBackCardShotTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `Home's card says the day back's new kana come tomorrow when only one of its sets would fit`() {
        val (fixture, now) = DayBackSetTest().back(due = 45, dayMinutes = null, setKana = 5)
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        val d = fixture.repo.dashboard(now)
        var view: View? = null
        compose.setContent {
            view = LocalView.current
            JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(360.dp, 640.dp)) { HomeScreen(d, vm) } } }
        }
        compose.onNodeWithTag(HOME_CARD).assertExists()
        compose.onNodeWithText(NEW_KANA_TOMORROW, substring = true).assertExists()
        compose.waitForIdle()
        val density = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        runCatching {
            val shot = Bitmap.createBitmap((density * 360).roundToInt(), (density * 640).roundToInt(), Bitmap.Config.ARGB_8888)
            view!!.draw(Canvas(shot))
            File("build/day-back/home-45-due.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("no screenshot: $it") }
    }
}
