package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguagesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.Source

/** The files a person picked: whether they are still read, and what was wrong with one of them. */
data class DeviceImport(val running: Boolean = false, val problem: ModelProblem? = null)

/** [arrived] is how far the last download of each language got, which one that failed does not say. */
data class DeviceTranslationState(val languages: DeviceLanguagesState, val picked: DeviceImport, val arrived: Map<String, ModelDownload.Running>)

/** Settings › Artificial intelligence › This device: the languages it translates from, their downloads and the files a person brings. */
class DeviceTranslationViewModel(private val languages: DeviceLanguages) : ViewModel() {
    private val picked = MutableStateFlow(DeviceImport())
    private val arrived = MutableStateFlow(emptyMap<String, ModelDownload.Running>())

    /** Whether this device can translate at all, so whether anything offers it. */
    val available: StateFlow<Boolean> = languages.available.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Null until the files were looked at. */
    val state: StateFlow<DeviceTranslationState?> = combine(languages.state().onEach(::follow), picked, arrived, ::DeviceTranslationState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun follow(now: DeviceLanguagesState) = arrived.update { before ->
        before + now.languages.mapNotNull { language -> (language.download as? ModelDownload.Running)?.let { language.code to it } }
    }

    fun download(language: String, overMetered: Boolean) = onTarget {
        picked.update { now -> now.copy(problem = null) }
        languages.download(language, it, overMetered)
    }

    fun cancel(language: String) = onTarget { languages.cancel(language, it) }

    fun remove(language: String) = onTarget { viewModelScope.launch { languages.remove(language, it) } }

    fun removeUnused() = onTarget { viewModelScope.launch { languages.removeUnused(it) } }

    private inline fun onTarget(act: (target: String) -> Unit) {
        state.value?.languages?.target?.let(act)
    }

    /** Takes in the [files] a person picked, one after the other; null is one that is too large to be of the models. */
    fun import(files: List<suspend () -> Source?>) {
        if (files.isEmpty() || picked.value.running) return
        picked.value = DeviceImport(running = true)
        viewModelScope.launch {
            val problems = files.mapNotNull { open ->
                // why: a file may be gone since it was picked, or its cloud folder out of reach
                val file = runCatchingExceptions { open() }.getOrElse { return@mapNotNull ModelProblem.STOPPED } ?: return@mapNotNull ModelProblem.MISMATCH
                (languages.import(file) as? ModelImport.Failed)?.problem
            }
            picked.value = DeviceImport(problem = problems.firstOrNull())
        }
    }
}
