package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.IOException
import okio.Source
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The files a person picks for the models of this device. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceTranslationViewModelTest : UiTest() {
    private val models = FakeDeviceModels()

    private fun file(name: String): suspend () -> Source? = { Buffer().writeUtf8(name) }

    @Test fun pickedFilesAreTakenInOneByOneAndAWrongOneIsNamed() = runTest {
        val graph = testGraph()
        graph.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { FakeDeviceTranslator() }
                },
            ),
        )
        graph.prefs.set(OtherLanguagesPref, "pt-BR")
        val vm = DeviceTranslationViewModel(graph.get())
        val shown = launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

        suspend fun settled() = vm.state.first { it != null && !it.picked.running }!!
        val slow = CompletableDeferred<Source?>()
        vm.import(listOf { slow.await() })
        assertTrue(vm.state.first { it != null }!!.picked.running)
        // one pick at a time
        vm.import(listOf(file("core.ttpack.gz")))
        slow.complete(null)
        assertEquals(ModelProblem.MISMATCH, settled().picked.problem)
        assertEquals(emptyMap(), models.installed.value)
        val files = models.files(ModelPair("en", "pt")).map { it.name }
        vm.import(files.map(::file) + file("a holiday photo"))
        assertEquals(ModelProblem.MISMATCH, vm.state.first { it != null && it.languages["en"]?.ready == true && !it.picked.running }!!.picked.problem)
        vm.import(files.map(::file))
        assertEquals(DeviceImport(), vm.state.first { it != null && it.picked == DeviceImport() }!!.picked)
        // one that cannot be read, such as one deleted since it was picked, leaves the others be
        models.removeAll()
        vm.import(listOf<suspend () -> Source?> { throw IOException("gone") } + files.map(::file))
        assertEquals(ModelProblem.STOPPED, vm.state.first { it != null && it.languages["en"]?.ready == true && !it.picked.running }!!.picked.problem)
        shown.cancel()
        graph.stop()
    }
}
