@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds

private const val HIDE_AFTER = 20

/**
 * Plays the clip at [url] with a picture-in-picture window, and prints every second whether that is open and how many frames went to it and to
 * the app's own picture, for the script to leave the app and come back. Only a debug build has a way here (`TybaApp.swift`).
 */
internal fun floatingProofScreen(platform: IosPlayerPlatform, url: String): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build plays an address it is given" }
    val window = FloatingWindow(platform, EngineControls(platform.engine))
    platform.window = window
    return ComposeUIViewController {
        var shown by remember { mutableStateOf(true) }
        if (shown) platform.VideoSurface(Modifier.fillMaxSize())
        LaunchedEffect(url) {
            platform.engine.load(MediaSource(url, StreamKind.PROGRESSIVE, title = "proof"))
            platform.engine.play()
            launch { platform.engine.state.collect { window.follow(shows = true, it) } }
            var away = 0
            var inline = false
            while (true) {
                delay(1.seconds)
                val state = platform.engine.state.value
                if (!inline && state.positionMillis >= 3000 && platform.drawn >= 30) {
                    inline = true
                    platform.port.floating(true)
                    delay(10.seconds)
                    println("inline: shown window=${platform.floating?.drawn}")
                    delay(30.seconds)
                    platform.port.floating(false)
                    println("inline: over")
                    delay(3.seconds)
                }
                val app = UIApplication.sharedApplication.applicationState
                // why: a locked app takes the player off its screen, and the window must go on
                away = if (app == UIApplicationState.UIApplicationStateActive) 0 else away + 1
                shown = away < HIDE_AFTER
                println("floating: position=${state.positionMillis} open=${window.open} window=${platform.floating?.drawn} app=${platform.drawn} playing=${state.playing} error=${state.error} left=${window.openedByLeaving} placed=${platform.floating?.view?.window != null} state=$app")
            }
        }
    }
}

private class EngineControls(private val engine: PlayerEngine) : FloatingControls {
    override fun setPlaying(playing: Boolean) = if (playing) engine.play() else engine.pause()

    override fun seekBy(millis: Long) = engine.seekTo(engine.state.value.positionMillis + millis)
}
