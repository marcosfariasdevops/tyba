package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeSpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.Buffer
import okio.IOException
import okio.Source
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/voice-typing.md: the files a person brings to the page of voice typing. */
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceTypingViewModelTest {
    private val models = FakeVoiceModels()

    private fun withViewModel(test: suspend (VoiceTypingViewModel) -> Unit) {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        try {
            runTest(main) {
                val graph = testGraph(dispatcher = main)
                val vm = VoiceTypingViewModel(VoiceTyping(models, FakeSpeechRecognizer(), FakeVoiceRecorder(), null, graph.prefs, graph.device, backgroundScope, main))
                test(vm)
                vm.viewModelScope.cancel()
                graph.stop()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun VoiceTypingViewModel.picked() = state.filterNotNull().first { !it.picked.running }.picked

    private fun file(name: String): suspend () -> Source? = { Buffer().writeUtf8(name) }

    @Test fun bothFilesOfALanguageMakeItWork() = withViewModel { vm ->
        vm.import(listOf(file("ja.tzf.gz")))
        assertEquals(VoiceImport(gap = VoiceGap.DETECTOR), vm.picked())
        vm.import(listOf(file(vm.detector)))
        assertEquals(VoiceImport(), vm.picked())
        assertEquals(listOf("ja"), vm.state.filterNotNull().first().here.map { it.model.name })
    }

    @Test fun theFirstProblemOfTheFilesIsSaid() = withViewModel { vm ->
        vm.import(listOf(file(vm.detector), { null }, { throw IOException("gone") }))
        assertEquals(VoiceImport(problem = ModelProblem.MISMATCH, gap = VoiceGap.LANGUAGE), vm.picked())
        vm.import(listOf { throw IOException("gone") })
        assertEquals(ModelProblem.STOPPED, vm.picked().problem)
        vm.import(emptyList())
        assertEquals(ModelProblem.STOPPED, vm.picked().problem)
        vm.download(models.models.first(), overMetered = false)
        assertEquals(null, vm.picked().problem)
    }
}
