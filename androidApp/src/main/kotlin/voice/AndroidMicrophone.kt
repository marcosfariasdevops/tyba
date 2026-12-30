package io.gitlab.marcosfariasdev.tyba.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.Microphone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneFailedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VOICE_SAMPLE_RATE

/** What can be plugged into a device that has no microphone of its own. */
private val PLUGGED_IN = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
)

private fun hasMicrophone(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE) ||
    context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_INPUTS).any { it.type in PLUGGED_IN }

/** Opens the microphone Android picks for speech. Android itself converts to the rate and the format the recording needs. */
internal fun openAndroidMicrophone(context: Context): Microphone {
    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) throw MicrophoneNotAllowedException()
    if (!hasMicrophone(context)) throw NoMicrophoneException()
    val format = AudioFormat.Builder()
        .setSampleRate(VOICE_SAMPLE_RATE)
        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
        .build()
    val record = try {
        AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(format)
            // why: room for a second of sound, so a busy moment loses none
            .setBufferSizeInBytes(VOICE_SAMPLE_RATE * Float.SIZE_BYTES)
            .build()
    } catch (e: UnsupportedOperationException) {
        throw MicrophoneFailedException("The microphone did not open", e)
    }
    return RecordMicrophone(record).apply { start() }
}

private class RecordMicrophone(private val record: AudioRecord) : Microphone {
    private val buffer = FloatArray(VOICE_SAMPLE_RATE)

    fun start() {
        val failure = try {
            record.startRecording()
            null
        } catch (e: IllegalStateException) {
            e
        }
        // why: Android reports a microphone that another app holds only by not recording
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            close()
            throw MicrophoneFailedException("The microphone did not start", failure)
        }
    }

    override fun read(): FloatArray {
        val read = record.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
        if (read < 0) throw MicrophoneFailedException("The microphone stopped (AudioRecord error $read)")
        return buffer.copyOf(read)
    }

    // why: release stops it too
    override fun close() = record.release()
}
