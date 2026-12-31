package io.gitlab.marcosfariasdev.tyba.voice

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidMicrophoneTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    private fun allow() = shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

    private fun microphone(present: Boolean) = shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_MICROPHONE, present)

    @After fun forgetTheSound() = ShadowAudioRecord.clearSource()

    @Test fun withoutThePermissionItIsNotOpened() {
        microphone(true)
        assertFailsWith<MicrophoneNotAllowedException> { openAndroidMicrophone(app) }
    }

    @Test fun aDeviceWithoutAMicrophoneSaysSo() {
        allow()
        microphone(false)
        assertFailsWith<NoMicrophoneException> { openAndroidMicrophone(app) }
    }

    @Test fun itReadsOneChannelAtTheVoiceRateAndLetsGo() {
        allow()
        microphone(true)
        lateinit var record: AudioRecord
        ShadowAudioRecord.setSourceProvider { opened ->
            record = opened
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInFloatArray(audioData: FloatArray, offsetInFloats: Int, sizeInFloats: Int, isBlocking: Boolean): Int {
                    audioData[offsetInFloats] = 0.25f
                    return 1
                }
            }
        }
        val microphone = openAndroidMicrophone(app)
        assertContentEquals(floatArrayOf(0.25f), microphone.read())
        assertEquals(16_000, record.sampleRate)
        assertEquals(1, record.channelCount)
        microphone.close()
        assertEquals(AudioRecord.STATE_UNINITIALIZED, record.state)
    }
}
