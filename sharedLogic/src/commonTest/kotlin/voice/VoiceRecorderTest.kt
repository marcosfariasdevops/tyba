package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class VoiceRecorderTest {
    private fun TestScope.recorder(open: () -> Microphone) = MicrophoneRecorder(StandardTestDispatcher(testScheduler), open)

    @Test fun itGivesWhatTheMicrophoneHearsInOrder() = runTest {
        val microphone = FakeMicrophone(floatArrayOf(0.1f, 0.2f), FloatArray(0), floatArrayOf(-0.3f))
        assertEquals(listOf(listOf(0.1f, 0.2f), listOf(-0.3f)), recorder { microphone }.record().take(2).toList().map { it.toList() })
        assertTrue(microphone.closed)
    }

    @Test fun everySampleIsWithinFullScale() = runTest {
        val heard = recorder { FakeMicrophone(floatArrayOf(1.2f, -7f, 0.5f)) }.record().first()
        assertEquals(listOf(1f, -1f, 0.5f), heard.toList())
    }

    @Test fun eachCollectionOpensTheMicrophoneAgain() = runTest {
        var opened = 0
        val sound = recorder { FakeMicrophone(floatArrayOf(0f)).also { opened++ } }.record()
        assertEquals(0, opened)
        sound.first()
        sound.first()
        assertEquals(2, opened)
    }

    @Test fun cancellingLetsGoOfTheMicrophone() = runTest {
        val microphone = FakeMicrophone(floatArrayOf(0f))
        val recording = launch { recorder { microphone }.record().collect { awaitCancellation() } }
        runCurrent()
        assertFalse(microphone.closed)
        recording.cancel()
        recording.join()
        assertTrue(microphone.closed)
    }

    @Test fun aSlowCollectorLosesNothingAndHoldsUpNoRead() = runTest {
        val sounds = Array(200) { floatArrayOf(it / 200f) }
        val microphone = FakeMicrophone(*sounds, lost = true)
        val heard = mutableListOf<Float>()
        val recording = launch {
            assertFailsWith<MicrophoneFailedException> {
                recorder { microphone }.record().collect {
                    heard += it.toList()
                    delay(1.minutes)
                }
            }
        }
        testScheduler.advanceTimeBy(1.minutes)
        assertTrue(microphone.closed, "it read to the end while the collector had the first piece")
        recording.join()
        assertEquals(sounds.flatMap { it.toList() }, heard)
    }

    @Test fun whyItDidNotOpenReachesTheCollector() = runTest {
        assertFailsWith<MicrophoneNotAllowedException> { recorder { throw MicrophoneNotAllowedException() }.record().collect() }
        assertFailsWith<NoMicrophoneException> { recorder { throw NoMicrophoneException() }.record().collect() }
    }

    @Test fun aMicrophoneThatIsLostFailsAndCloses() = runTest {
        val microphone = FakeMicrophone(floatArrayOf(0f), lost = true)
        assertFailsWith<MicrophoneFailedException> { recorder { microphone }.record().collect() }
        assertTrue(microphone.closed)
    }

    @Test fun aMicrophoneThatStopsGivingSoundFailsInSeconds() = runTest {
        val microphone = FakeMicrophone(floatArrayOf(0f))
        assertFailsWith<MicrophoneFailedException> { recorder { microphone }.record().collect() }
        assertTrue(microphone.closed)
        assertTrue(currentTime in 4_000..6_000, "after $currentTime ms")
    }
}
