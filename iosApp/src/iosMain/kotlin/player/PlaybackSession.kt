package io.gitlab.marcosfariasdev.tyba.ios.player

import io.gitlab.marcosfariasdev.tyba.ios.onEvery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.hasPicture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mayName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.PlayingTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionMediaServicesWereResetNotification
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.Foundation.NSNotification
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyIsLiveStream
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommand
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandEvent
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState

private const val MILLIS = 1000.0

/** What the lock screen says in place of a title that the content gate masks. */
private const val APP_NAME = "Tyba"
private const val POSITION_STEP_MILLIS = 5000

private class WindowControls(private val controller: PlayerController, private val wake: () -> Unit) : FloatingControls {
    override fun setPlaying(playing: Boolean) {
        if (playing) wake()
        controller.setPlaying(playing)
    }

    override fun seekBy(millis: Long) {
        wake()
        controller.seekBy(millis)
    }
}

/**
 * What iOS and the player tell each other while [controller] plays: calls and headphones, the lock screen's controls, the screen that must stay on.
 * [gatekeeper] says whether the lock screen may name what plays (docs/ui.md, "SFW toggle"). [titles] is what it writes over the title.
 * [woken] runs before playback goes on in an app that iOS may have suspended.
 */
internal class PlaybackSession(
    private val controller: PlayerController,
    private val platform: IosPlayerPlatform,
    private val scope: CoroutineScope,
    private val gatekeeper: ContentGatekeeper,
    private val titles: Flow<PlayingTitle?>,
    private val woken: () -> Unit,
) {
    private var interrupted = false

    fun start(prefs: PrefStore, device: DeviceState) {
        onEvery(AVAudioSessionInterruptionNotification, ::interruption)
        onEvery(AVAudioSessionRouteChangeNotification) {
            // why: unplugged headphones must not send the sound to the speaker
            if (it.number(AVAudioSessionRouteChangeReasonKey) == AVAudioSessionRouteChangeReasonOldDeviceUnavailable) controller.setPlaying(false)
        }
        onEvery(AVAudioSessionMediaServicesWereResetNotification) { platform.reopenSound() }
        lockScreenCommands()
        scope.launch(Dispatchers.Main) {
            combine(controller.nowPlaying, controller.engine.state, gatekeeper.contentGate(), titles.onStart { emit(null) }) { now, state, gate, title -> now?.let { info(it, state, title, gate.mayName(it)) } to state }
                .distinctUntilChangedBy { (info, state) -> info?.let { it - MPNowPlayingInfoPropertyElapsedPlaybackTime to state.positionMillis / POSITION_STEP_MILLIS } }
                .collect { (info, _) -> MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info }
        }
        val window = FloatingWindow(platform, WindowControls(controller, ::wakeOffScreen))
        platform.window = window
        scope.launch(Dispatchers.Main) {
            // why: whether an item has a picture is known only once it is loaded, and until then the window waits for it
            combine(controller.nowPlaying, controller.engine.state) { now, state -> (now != null && !now.audioOnly && (now.streams == null || hasPicture(now))) to state }
                .collect { (shows, state) -> window.follow(shows, state) }
        }
        scope.launch(Dispatchers.Main) {
            controller.awake(prefs, device).collect { UIApplication.sharedApplication.idleTimerDisabled = it == Awake.SCREEN }
        }
    }

    private fun interruption(notification: NSNotification) {
        if (notification.number(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan) {
            interrupted = controller.engine.state.value.playing
            controller.setPlaying(false)
            return
        }
        wakeOffScreen()
        // why: iOS stopped the sound unit, and mpv does not notice
        platform.reopenSound()
        val options = notification.number(AVAudioSessionInterruptionOptionKey) ?: 0uL
        if (interrupted && (options and AVAudioSessionInterruptionOptionShouldResume) != 0uL) controller.setPlaying(true)
        interrupted = false
    }

    // why: iOS wakes a suspended app for these with no return to the screen; an app that plays was not suspended, unless it waits for data. With the
    // picture-in-picture window open, iOS calls an app that is off the screen inactive
    private fun wakeOffScreen() {
        val hidden = UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive
        val state = controller.engine.state.value
        if (hidden && (!state.playing || state.buffering)) woken()
    }

    private fun lockScreenCommands() = with(MPRemoteCommandCenter.sharedCommandCenter()) {
        playCommand.runs { controller.setPlaying(true) }
        pauseCommand.runs { controller.setPlaying(false) }
        togglePlayPauseCommand.runs { controller.togglePlay() }
        nextTrackCommand.runs { controller.perform(PlayerAction.Next) }
        previousTrackCommand.runs { controller.perform(PlayerAction.Previous) }
        changePlaybackPositionCommand.runs { event -> (event as? MPChangePlaybackPositionCommandEvent)?.let { controller.seekTo((it.positionTime * MILLIS).toLong()) } }
    }

    private fun MPRemoteCommand.runs(action: (MPRemoteCommandEvent?) -> Unit) {
        addTargetWithHandler { event ->
            wakeOffScreen()
            action(event)
            MPRemoteCommandHandlerStatusSuccess
        }
    }

    private fun info(now: NowPlaying, state: EngineState, title: PlayingTitle?, named: Boolean): Map<Any?, Any> = buildMap {
        // why: the title of the item before arrives once more after the next one started
        val shown = title?.takeIf { it.sent == now.item.title }?.shown ?: now.item.title
        put(MPMediaItemPropertyTitle, if (named) shown else APP_NAME)
        if (named) now.item.creatorName?.let { put(MPMediaItemPropertyArtist, it) }
        state.durationMillis?.let { put(MPMediaItemPropertyPlaybackDuration, it / MILLIS) }
        put(MPNowPlayingInfoPropertyElapsedPlaybackTime, state.positionMillis / MILLIS)
        put(MPNowPlayingInfoPropertyIsLiveStream, now.live)
        put(MPNowPlayingInfoPropertyPlaybackRate, if (state.playing) state.speed.toDouble() else 0.0)
    }
}

// why: Kotlin hands over an NSNumber as itself or as one of its own number types; both read the same as text
private fun NSNotification.number(key: String?): ULong? = userInfo?.get(key)?.toString()?.toULongOrNull()
