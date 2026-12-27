package io.gitlab.marcosfariasdev.tyba.sharedui

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.v2.runComposeUiTest as runV2ComposeUiTest

// why: the window is the device's screen, so its size is Robolectric's qualifiers; mdpi keeps one pixel per dp, as the desktop test window has
@OptIn(ExperimentalTestApi::class)
internal actual fun runPlatformComposeUiTest(width: Int, height: Int, block: suspend ComposeUiTest.() -> Unit) {
    RuntimeEnvironment.setQualifiers("w${width}dp-h${height}dp-mdpi")
    // why: androidApp's manifest supports right to left and a library's test has none; without it a popup or a dialog, a window of its own, stays left to right
    RuntimeEnvironment.getApplication().applicationInfo.run { flags = flags or ApplicationInfo.FLAG_SUPPORTS_RTL }
    runV2ComposeUiTest(block = block)
}

/** The application of a screen test: each one starts with an image loader that loads on the calling thread. */
// why: Coil's singleton outlives a test, and its default loads on Dispatchers.IO, from where the tests' unconfined Main resumes off the main thread, which zoomimage refuses; a test that needs another loader sets it over this one
class ScreenTestApplication(private val loads: CoroutineDispatcher = Dispatchers.Unconfined) : Application() {
    @OptIn(DelicateCoilApi::class)
    override fun onCreate() {
        super.onCreate()
        SingletonImageLoader.setUnsafe { context -> ImageLoader.Builder(context).coroutineContext(loads).build() }
    }
}

// why: native graphics draw and measure text and shapes as a device does, and captureToImage needs them
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = ScreenTestApplication::class)
actual abstract class UiTest actual constructor()

// why: at 411 dp a dialog with a text field asks for a layout again after each one here, so the test never idles (#1523); whether a phone does so too is open (#1529)
internal actual val textDialogWidth: Int = 1300
