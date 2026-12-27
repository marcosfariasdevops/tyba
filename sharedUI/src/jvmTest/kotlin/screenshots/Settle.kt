package io.gitlab.marcosfariasdev.tyba.sharedui.screenshots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Waits until the screen [what] stops changing, for at most [limit]; [beforeFrame] runs on the UI thread before each look. */
// why: thumbnails load on IO threads and then cross-fade on the real clock, and a frame still waiting for an image looks settled, so a
// screen is taken only after a floor of real time and then once eight frames in a row are the same.
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.settle(what: String, limit: Duration, beforeFrame: () -> Unit) {
    var last = 0
    var same = 0
    val start = TimeSource.Monotonic.markNow()
    while ((same < 8 || start.elapsedNow() < 1.seconds) && start.elapsedNow() < limit) {
        Thread.sleep(100)
        runOnUiThread(beforeFrame)
        mainClock.advanceTimeBy(300)
        waitForIdle()
        val img = onAllNodes(isRoot()).onFirst().captureToImage()
        val pixels = IntArray(img.width * img.height).also { img.readPixels(it) }
        val sig = pixels.contentHashCode()
        if (sig == last) same++ else same = 0
        last = sig
    }
    check(same >= 8) { "the screen $what never stopped changing" }
}
