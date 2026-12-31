package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.v2.runDesktopComposeUiTest as runV2DesktopComposeUiTest

@OptIn(ExperimentalTestApi::class)
internal actual fun runPlatformComposeUiTest(width: Int, height: Int, block: suspend ComposeUiTest.() -> Unit) = runV2DesktopComposeUiTest(width, height, block = block)

actual abstract class UiTest actual constructor()

internal actual val textDialogWidth: Int = 411

/** [runComposeUiTest] for a test that drives the desktop window itself ([DesktopComposeUiTest]). */
@OptIn(ExperimentalTestApi::class)
internal fun runDesktopComposeUiTest(width: Int = 1024, height: Int = 768, main: CoroutineDispatcher = Dispatchers.Unconfined, block: suspend DesktopComposeUiTest.() -> Unit) = withScreenTestMain(main) { runV2DesktopComposeUiTest(width, height, block = block) }
