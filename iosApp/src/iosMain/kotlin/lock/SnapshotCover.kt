package io.gitlab.marcosfariasdev.tyba.ios.lock

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIWindowScene
import platform.UIKit.systemBackgroundColor
import kotlin.time.Duration.Companion.milliseconds

private val REDRAW = 150.milliseconds

/** A plain surface over the window while the app is away: iOS keeps a picture of an app that leaves the screen and shows it in the app switcher. */
@OptIn(ExperimentalForeignApi::class)
internal class SnapshotCover(private val scope: CoroutineScope) {
    private var cover: UIView? = null
    private var lifting: Job? = null

    fun show() {
        val window = UIApplication.sharedApplication.connectedScenes.firstNotNullOfOrNull { it as? UIWindowScene }?.keyWindow ?: return
        remove()
        cover = UIView(window.bounds).apply {
            backgroundColor = UIColor.systemBackgroundColor
            autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        }.also(window::addSubview)
    }

    /** Takes the cover off once the screen under it had time to draw again, since the app may have locked while it was away. */
    fun lift() {
        lifting = scope.launch {
            delay(REDRAW)
            remove()
        }
    }

    private fun remove() {
        lifting?.cancel()
        cover?.removeFromSuperview()
        cover = null
    }
}
