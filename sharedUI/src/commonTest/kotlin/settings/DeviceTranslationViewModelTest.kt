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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.Buffer
import okio.IOException
import okio.Source
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The files a person picks for the models of this device. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeviceTranslationViewModelTest : UiTest() {
    private val models = FakeDeviceModels()

    // why: on Android the main looper runs nothing while the test waits
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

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

        // why: the state follows a pick a moment later, so each step waits for an outcome that the one before did not have
        suspend fun ends(problem: ModelProblem?) = vm.state.first { it?.picked == DeviceImport(problem = problem) }
        val slow = CompletableDeferred<Source?>()
        vm.import(listOf { slow.await() })
        vm.state.first { it?.picked?.running == true }
        // one pick at a time
        vm.import(listOf(file("core.ttpack.gz")))
        slow.complete(null)
        ends(ModelProblem.MISMATCH)
        assertEquals(emptyMap(), models.installed.value)
        val files = models.files(ModelPair("en", "pt")).map { it.name }
        vm.import(files.map(::file))
        ends(null)
        vm.state.first { it?.languages?.get("en")?.ready == true }
        models.removeAll()
        vm.import(files.map(::file) + file("a holiday photo"))
        ends(ModelProblem.MISMATCH)
        assertEquals(files.toSet(), models.installed.value.keys)
        // one that cannot be read, such as one deleted since it was picked, leaves the others be
        models.removeAll()
        vm.import(listOf<suspend () -> Source?> { throw IOException("gone") } + files.map(::file))
        ends(ModelProblem.STOPPED)
        assertEquals(files.toSet(), models.installed.value.keys)
        shown.cancel()
        graph.stop()
    }
}
