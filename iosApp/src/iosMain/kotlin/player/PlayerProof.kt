@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds

private const val SHOT_AT = 3000L
private const val FIRST_FRAME = 12_000L
private const val SECOND_FRAME = 17_000L
private const val NO_FRAME = 3_600_000L

/**
 * Plays [url] on the whole screen and prints where it is every second, for the simulator job of `ios.yml`. Only a debug build has a way
 * here (`TybaApp.swift`), and another one refuses it.
 */
internal fun proofScreen(platform: IosPlayerPlatform, url: String): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build plays an address it is given" }
    return ComposeUIViewController {
        platform.VideoSurface(Modifier.fillMaxSize())
        LaunchedEffect(url) {
            var shot = false
            platform.engine.load(MediaSource(url, StreamKind.PROGRESSIVE, title = "proof"))
            platform.engine.play()
            while (true) {
                delay(1.seconds)
                val state = platform.engine.state.value
                println("proof: position=${state.positionMillis} playing=${state.playing} drawn=${platform.drawn} error=${state.error}")
                if (!shot && state.positionMillis >= SHOT_AT) {
                    shot = true
                    launch {
                        println("shot: saved=${platform.screenshots.save()}")
                        proveFrames(platform.frames)
                    }
                }
            }
        }
    }
}

/** Asks for the frames of two times in different parts of the clip, and of one after its end. */
private suspend fun proveFrames(frames: FrameGrabber<ImageBitmap>) {
    val (first, second, none) = listOf(FIRST_FRAME, SECOND_FRAME, NO_FRAME).map { frames.grab(it)?.run { width to toPixelMap().buffer.toList() } }
    val colours = first?.second?.distinct()?.size ?: 0
    println("frames: width=${first?.first} colours=$colours different=${second != null && first != second} outside=${none?.first}")
}
