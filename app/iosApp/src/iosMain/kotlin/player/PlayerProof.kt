@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val SETTLE = 2.seconds
private val LOOK = 15.seconds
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

/**
 * Plays the sound at [url], turns Skip silence and Normalize volume on once it runs, and prints every second what [proofScreen] does and also
 * whether and how long after its load it ended, its length, and the filters libmpv was given. Only a debug build has a way here.
 */
internal fun filtersProofScreen(platform: IosPlayerPlatform, url: String): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build plays an address it is given" }
    return ComposeUIViewController {
        LaunchedEffect(url) {
            val engine = platform.engine
            // why: a runner may have no sound output, and libmpv would then give up a file that is sound alone
            platform.port.set("audio-fallback-to-null", "yes")
            engine.load(MediaSource(url, StreamKind.PROGRESSIVE, title = "proof"))
            engine.play()
            val start = TimeSource.Monotonic.markNow()
            var chosen = false
            while (true) {
                delay(1.seconds)
                val state = engine.state.value
                // why: not before, since the app sets both to the stored settings as it starts
                if (state.started && !chosen) {
                    chosen = true
                    engine.setSkipSilence(true)
                    engine.setNormalizeVolume(true)
                }
                println(
                    "proof: position=${state.positionMillis} playing=${state.playing} drawn=${platform.drawn} error=${state.error} ended=${state.ended} " +
                        "elapsed=${start.elapsedNow().inWholeMilliseconds} duration=${state.durationMillis} af=${platform.port.get("af")}",
                )
            }
        }
    }
}

/**
 * Plays the short clip at [url] to its last picture, which stays, and turns on the colour correction for media after [LOOK]. It says when the
 * picture is there as it was made, and when it is corrected and by which matrix, so that the script can compare the two.
 */
internal fun colourProofScreen(platform: IosPlayerPlatform, url: String): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build plays an address it is given" }
    val corrected = Accessibility(correction = CorrectionType.DEUTERANOPIA, correctionIntensity = CorrectionIntensity.STRONG, wholeApp = true)
    return ComposeUIViewController {
        var accessibility by remember { mutableStateOf(Accessibility()) }
        CompositionLocalProvider(LocalAccessibility provides accessibility) { platform.VideoSurface(Modifier.fillMaxSize()) }
        LaunchedEffect(url) {
            platform.engine.load(MediaSource(url, StreamKind.PROGRESSIVE, title = "proof"))
            platform.engine.play()
            platform.engine.state.first { it.ended && it.rendered }
            delay(SETTLE)
            println("look: plain")
            delay(LOOK)
            accessibility = corrected
            delay(SETTLE)
            println("look: corrected ${corrected.mediaMatrix?.joinToString(",")}")
        }
    }
}

/** Asks for the frames of two times in different parts of the clip, and of one after its end. */
private suspend fun proveFrames(frames: FrameGrabber<ImageBitmap>) {
    val (first, second, none) = listOf(FIRST_FRAME, SECOND_FRAME, NO_FRAME).map { frames.grab(it)?.run { width to toPixelMap().buffer.toList() } }
    val colours = first?.second?.distinct()?.size ?: 0
    println("frames: width=${first?.first} colours=$colours different=${second != null && first != second} outside=${none?.first}")
}
