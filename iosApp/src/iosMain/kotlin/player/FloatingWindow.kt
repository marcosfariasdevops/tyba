@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import io.gitlab.marcosfariasdev.tyba.ios.onEvery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.floatingSize
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVKit.AVPictureInPictureController
import platform.AVKit.AVPictureInPictureControllerContentSource
import platform.AVKit.AVPictureInPictureControllerDelegateProtocol
import platform.AVKit.AVPictureInPictureSampleBufferPlaybackDelegateProtocol
import platform.AVKit.create
import platform.AVKit.invalidatePlaybackState
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRange
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.CMVideoDimensions
import platform.CoreMedia.kCMTimeNegativeInfinity
import platform.CoreMedia.kCMTimePositiveInfinity
import platform.Foundation.NSError
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.darwin.NSObject

private const val MILLIS = 1000

/** What the window's buttons do. */
internal interface FloatingControls {
    fun setPlaying(playing: Boolean)
    fun seekBy(millis: Long)
}

/**
 * iOS's picture-in-picture window with the video of [platform]. It opens from the player's button, and by itself when the app leaves the
 * screen while a video plays. Closing it pauses; its button back to the app does not. Everything here runs on the main thread.
 */
internal class FloatingWindow(private val platform: IosPlayerPlatform, private val controls: FloatingControls) :
    NSObject(),
    AVPictureInPictureControllerDelegateProtocol,
    AVPictureInPictureSampleBufferPlaybackDelegateProtocol {
    private var window: AVPictureInPictureController? = null
    private var state = EngineState()
    private var keepsPlaying = false
    private var byButton = false

    /** Whether iOS opened the window because the app left the screen, and not the player's button. */
    var openedByLeaving = false
        private set
    private var closesOnceOpen = false

    init {
        // why: a window that iOS opened by itself stays open when the app returns, and one is closed only once the app is active
        onEvery(UIApplicationDidBecomeActiveNotification) {
            say("active left=$openedByLeaving open=$open")
            if (openedByLeaving) close()
        }
    }

    val open: Boolean get() = window?.pictureInPictureActive == true

    /** Takes what the player does; [shows] is false when nothing is open in it, or only sound. */
    fun follow(shows: Boolean, state: EngineState) {
        val before = this.state
        this.state = state
        val screen = platform.floating ?: return
        val video = shows && state.rendered && state.stats.height != null
        if (video) screen.fit(floatingSize(state.stats.width, state.stats.height))
        screen.follow(state.positionMillis, if (state.playing) state.speed.toDouble() else 0.0)
        // why: iOS counts a player that may open the window as one that shows video, so there is none until there is something to show
        if (video && window == null && AVPictureInPictureController.isPictureInPictureSupported()) window = make(screen)
        val window = window ?: return
        window.canStartPictureInPictureAutomaticallyFromInline = video && state.playing
        if (!shows) close()
        if (paused(before) != paused(state) || before.durationMillis != state.durationMillis || before.live != state.live) window.invalidatePlaybackState()
    }

    private fun make(screen: FloatingScreen) = AVPictureInPictureController(contentSource = AVPictureInPictureControllerContentSource.create(screen.view.display, this)).also { it.delegate = this }

    /** The player's button: opens the window, or brings its picture back. */
    fun toggle() {
        if (open) return close()
        val window = window?.takeIf { it.pictureInPicturePossible } ?: return
        byButton = true
        window.startPictureInPicture()
    }

    private fun close() {
        keepsPlaying = true
        // why: iOS closes no window that is still opening
        if (open) window?.stopPictureInPicture() else closesOnceOpen = true
    }

    private fun paused(state: EngineState) = !(state.playWhenReady ?: state.playing)

    override fun pictureInPictureControllerWillStartPictureInPicture(pictureInPictureController: AVPictureInPictureController) {
        say("willStart")
        keepsPlaying = false
        closesOnceOpen = false
        openedByLeaving = !byButton
        byButton = false
        platform.port.floating(true)
    }

    override fun pictureInPictureControllerDidStartPictureInPicture(pictureInPictureController: AVPictureInPictureController) {
        // why: a second press while the window opened marked it again
        byButton = false
        if (closesOnceOpen) close()
    }

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, failedToStartPictureInPictureWithError: NSError) {
        byButton = false
        println("floating video: ${failedToStartPictureInPictureWithError.domain} ${failedToStartPictureInPictureWithError.code}")
        platform.port.floating(false)
    }

    override fun pictureInPictureController(
        pictureInPictureController: AVPictureInPictureController,
        restoreUserInterfaceForPictureInPictureStopWithCompletionHandler: (Boolean) -> Unit,
    ) {
        say("restore")
        keepsPlaying = true
        restoreUserInterfaceForPictureInPictureStopWithCompletionHandler(true)
    }

    override fun pictureInPictureControllerDidStopPictureInPicture(pictureInPictureController: AVPictureInPictureController) {
        say("didStop keeps=$keepsPlaying")
        openedByLeaving = false
        platform.port.floating(false)
        if (!keepsPlaying) controls.setPlaying(false)
    }

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, setPlaying: Boolean) {
        say("setPlaying $setPlaying")
        controls.setPlaying(setPlaying)
    }

    private fun say(what: String) = println("pip: $what state=${UIApplication.sharedApplication.applicationState}")

    override fun pictureInPictureControllerIsPlaybackPaused(pictureInPictureController: AVPictureInPictureController): Boolean = paused(state)

    // why: a range without an end is how iOS knows a live stream, which has no skipping
    override fun pictureInPictureControllerTimeRangeForPlayback(pictureInPictureController: AVPictureInPictureController): CValue<CMTimeRange> {
        val duration = state.durationMillis.takeUnless { state.live }
        return if (duration == null) CMTimeRangeMake(kCMTimeNegativeInfinity.readValue(), kCMTimePositiveInfinity.readValue()) else CMTimeRangeMake(CMTimeMake(0, MILLIS), CMTimeMake(duration, MILLIS))
    }

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, didTransitionToRenderSize: CValue<CMVideoDimensions>) = Unit

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, skipByInterval: CValue<CMTime>, completionHandler: () -> Unit) {
        controls.seekBy((CMTimeGetSeconds(skipByInterval) * MILLIS).toLong())
        completionHandler()
    }
}
