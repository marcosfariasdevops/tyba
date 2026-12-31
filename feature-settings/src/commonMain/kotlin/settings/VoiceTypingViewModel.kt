package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.Source

/** The files a person picked: whether they are still read, what was wrong with one of them, and what they still lack. */
data class VoiceImport(val running: Boolean = false, val problem: ModelProblem? = null, val gap: VoiceGap? = null)

/** The languages that are [here], those that can be [missing], with their [downloads], and the files a person [picked]. */
data class VoiceTypingState(val here: List<VoiceLanguages>, val missing: List<VoiceLanguages>, val downloads: Map<VoiceModel, ModelDownload>, val picked: VoiceImport)

/** Settings › Artificial intelligence › Voice typing: the languages it writes down, their downloads and the files a person brings. */
class VoiceTypingViewModel(private val voice: VoiceTyping) : ViewModel() {
    private val picked = MutableStateFlow(VoiceImport())

    /** Whether this device can write down speech; null until that is known. */
    val available: StateFlow<Boolean?> = voice.available.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until the files were looked at. */
    val state: StateFlow<VoiceTypingState?> = combine(voice.installed, voice.missing, voice.downloads, picked, ::VoiceTypingState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val metered: StateFlow<Boolean> get() = voice.metered

    /** The file every language needs besides its own. */
    val detector: String get() = voice.detector

    fun download(model: VoiceModel, overMetered: Boolean) {
        picked.value = VoiceImport(running = picked.value.running)
        voice.download(model, overMetered)
    }

    fun cancel(model: VoiceModel) = voice.cancel(model)

    fun remove(model: VoiceModel) {
        viewModelScope.launch { voice.remove(model) }
    }

    /** Takes in the [files] a person picked, one after the other; null is one that is too large to be of the models. */
    fun import(files: List<suspend () -> Source?>) {
        if (files.isEmpty() || picked.value.running) return
        picked.value = VoiceImport(running = true)
        viewModelScope.launch {
            val problems = files.mapNotNull { open ->
                // why: a file may be gone since it was picked, or its cloud folder out of reach
                val file = runCatchingExceptions { open() }.getOrElse { return@mapNotNull ModelProblem.STOPPED } ?: return@mapNotNull ModelProblem.MISMATCH
                (voice.import(file) as? ModelImport.Failed)?.problem
            }
            picked.value = VoiceImport(problem = problems.firstOrNull(), gap = voice.gap())
        }
    }
}
