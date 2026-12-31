@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.Microphone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneFailedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.RecordingException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceResampler
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.coroutines.channels.Channel
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothHFP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.inputAvailable
import platform.AVFAudio.setActive
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.authorizationStatusForMediaType

// why: a tenth of a second, the shortest piece iOS promises
private const val PIECES_PER_SECOND = 10

/** Opens the microphone iOS picks. [playing] says whether the player has the sound session open too, which must outlive the recording then. */
internal fun openIosMicrophone(playing: () -> Boolean): Microphone {
    // why: without the permission iOS records silence and reports no error
    if (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeAudio) != AVAuthorizationStatusAuthorized) throw MicrophoneNotAllowedException()
    val session = RecordingSession(playing)
    return try {
        session.take()
        IosMicrophone(session)
    } catch (e: RecordingException) {
        session.giveBack()
        throw e
    }
}

/** The app's one sound session, set to record for a while and then put back as it was. */
private class RecordingSession(private val playing: () -> Boolean) {
    private val session = AVAudioSession.sharedInstance()
    private val category = session.category
    private val mode = session.mode
    private val options = session.categoryOptions

    fun take() {
        // why: a video or another app's music goes on, through the speaker, which iOS otherwise swaps for the earpiece while it records
        val shared = AVAudioSessionCategoryOptionMixWithOthers or AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetoothHFP
        val ready = session.setCategory(AVAudioSessionCategoryPlayAndRecord, AVAudioSessionModeDefault, shared, null) && session.setActive(true, null)
        if (!session.inputAvailable) throw NoMicrophoneException()
        if (!ready) throw MicrophoneFailedException("iOS did not give the app its microphone")
    }

    fun giveBack() {
        // why: ending the session would stop the player's sound with it
        if (!playing()) session.setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
        session.setCategory(category, mode, options, null)
    }
}

private class IosMicrophone(private val session: RecordingSession) : Microphone {
    private val engine = AVAudioEngine()
    private val input = engine.inputNode
    private val format = input.outputFormatForBus(0u)
    private val heard = Channel<FloatArray>(Channel.UNLIMITED)
    private val resampler: VoiceResampler

    init {
        val rate = format.sampleRate.toInt()
        // why: a tap on a format without a rate or a channel raises an Objective-C exception, which ends the app
        if (rate <= 0 || format.channelCount == 0u) throw MicrophoneFailedException("The microphone has no format")
        resampler = VoiceResampler(rate)
        input.installTapOnBus(0u, (rate / PIECES_PER_SECOND).toUInt(), format) { buffer, _ -> buffer?.let { heard.trySend(it.mono()) } }
        engine.prepare()
        if (!engine.startAndReturnError(null)) {
            input.removeTapOnBus(0u)
            throw MicrophoneFailedException("The microphone did not start")
        }
    }

    override fun read(): FloatArray {
        // why: a call, or a microphone that was plugged in or out, stops the engine
        if (!engine.running) throw MicrophoneFailedException("iOS stopped the microphone")
        val pieces = generateSequence { heard.tryReceive().getOrNull() }.toList()
        return resampler.take(pieces.fold(FloatArray(0), FloatArray::plus))
    }

    override fun close() {
        input.removeTapOnBus(0u)
        engine.stop()
        session.giveBack()
    }
}

private fun AVAudioPCMBuffer.mono(): FloatArray {
    val channels = floatChannelData ?: return FloatArray(0)
    val count = format.channelCount.toInt()
    val step = stride.toInt()
    return FloatArray(frameLength.toInt()) { frame ->
        var sum = 0f
        for (channel in 0 until count) sum += channels[channel]?.get(frame * step) ?: 0f
        sum / count
    }
}
