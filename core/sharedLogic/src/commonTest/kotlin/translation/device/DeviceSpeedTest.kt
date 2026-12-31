package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.deviceGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** docs/library.md#this-device: how long this device takes for the subtitles of an episode, tested before they are left to it. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceSpeedTest {
    private val models = FakeDeviceModels()
    private val here = FakeDeviceTranslator()
    private val time = TestTimeSource()

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun anEpisodeTakesTheLoadOnceAndTheRestAtThePaceOfTheOthers() = runTest {
        here.reply = { text, _ ->
            time += if (here.texts.size == 1) 2.seconds else 20.milliseconds
            text
        }
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, models, here)
        val speed = MeasuredDeviceSpeed(graph.prefs, graph.get(), backgroundScope, time)
        assertEquals(DeviceSpeedState(), speed.state.first())
        speed.test()
        val tested = speed.state.first { it.episode != null && !it.runs }
        assertEquals(2.seconds + 20.milliseconds * 359, tested.episode)
        assertEquals(false, tested.failed)
        assertEquals("en" to "pt-BR", here.loaded.single().first.let { it.source to it.target })
        // the next start of the app has it
        assertEquals(tested.episode, MeasuredDeviceSpeed(graph.prefs, graph.get(), backgroundScope, time).state.first { it.episode != null }.episode)
        assertEquals(emptyList(), graph.db.translationHistory().page(limit = 10, offset = 0))
        graph.end()
    }

    @Test fun oneTestRunsAtATime() = runTest {
        val held = CompletableDeferred<Unit>()
        here.reply = { text, _ ->
            held.await()
            text
        }
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, models, here)
        val speed = MeasuredDeviceSpeed(graph.prefs, graph.get(), backgroundScope, time)
        speed.test()
        assertTrue(speed.state.first { it.runs }.runs)
        speed.test()
        held.complete(Unit)
        speed.state.first { it.episode != null && !it.runs }
        assertEquals(here.texts.distinct().size, here.texts.size)
        graph.end()
    }

    @Test fun withoutEnglishTheModelsThatAreHereAreTested() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, models, here, ModelPair("ja", "pt"))
        MeasuredDeviceSpeed(graph.prefs, graph.get(), backgroundScope, time).run {
            test()
            state.first { it.episode != null }
        }
        assertEquals("ja", here.loaded.single().first.source)
        graph.end()
    }

    @Test fun aLineThatCannotBeMadeIsAFailure() = runTest {
        here.reply = { _, _ -> null }
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, models, here)
        val speed = MeasuredDeviceSpeed(graph.prefs, graph.get(), backgroundScope, time)
        speed.test()
        assertNull(speed.state.first { it.failed }.episode)
        here.reply = { text, _ -> text }
        speed.test()
        assertEquals(false, speed.state.first { it.episode != null && !it.runs }.failed)
        graph.end()
    }
}
