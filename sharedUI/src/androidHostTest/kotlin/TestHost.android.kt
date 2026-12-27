package io.gitlab.marcosfariasdev.tyba.sharedui

import android.content.pm.ApplicationInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

// why: native graphics draw and measure text and shapes as a device does, and captureToImage needs them
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
actual abstract class UiTest actual constructor()

// why: at 411 dp a dialog with a text field asks for a layout again after each one here, so the test never idles (#1523); whether a phone does so too is open (#1529)
internal actual val textDialogWidth: Int = 1300
