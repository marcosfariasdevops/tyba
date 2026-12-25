@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds

private const val SHOT_AT = 3000L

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
                    launch { proveScreenshot(platform) }
                }
            }
        }
    }
}

/** Says how light the brightest part of the frame is, since a black one proves nothing, and where the screenshot went. */
private suspend fun proveScreenshot(platform: IosPlayerPlatform, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    val picture = withContext(ioDispatcher) { platform.picture() }
    val light = picture?.bgra?.withIndex()?.maxOf { (at, value) -> if (at % 4 == 3) 0 else value.toUByte().toInt() }
    println("shot: ${picture?.width}x${picture?.height} light=$light")
    println("shot: saved=${platform.screenshots.save()}")
}
