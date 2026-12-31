package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguagesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What most sources write in, the first offered to translate from; the next ones are for a person whose texts are translated to it. */
private val TranslatedFrom = listOf("en", "ja", "es")

/** The language dictation has where it has none for the app's, as in [VoiceTyping.press]. */
private const val DICTATION_FALLBACK = "en"

/** Translation [from] one language into the target of [languages]. */
internal data class TranslationOffer(val languages: DeviceLanguagesState, val from: DeviceLanguage)

/** Dictation in the languages of [model], which lacks [missingBytes]. */
internal data class DictationOffer(val model: VoiceModel, val missingBytes: Long, val download: ModelDownload?) {
    val ready: Boolean get() = missingBytes == 0L
}

/** What this device can do by itself; null is what it cannot. */
internal data class OnDeviceState(val translation: TranslationOffer?, val dictation: DictationOffer?) {
    val downloading: Boolean get() = translation?.from?.download is ModelDownload.Running || dictation?.download is ModelDownload.Running
    val ready: Boolean get() = translation?.from?.ready != false && dictation?.ready != false
}

/** The introduction's step for what runs on this device (docs/ui.md): the models of translation and dictation, whose downloads go on in the app's own scope after the page is gone. */
internal class OnDeviceViewModel(
    private val languages: DeviceLanguages,
    private val providers: TranslationProviders,
    private val models: VoiceModels,
    private val voice: VoiceTyping,
    private val prefs: PrefStore,
    // why: what follows a download has to happen after the page is gone too
    private val background: CoroutineScope,
) : ViewModel() {
    private val translation: Flow<TranslationOffer?> = combine(languages.available, languages.state()) { can, now ->
        if (can) TranslatedFrom.firstNotNullOfOrNull { now[it] }?.let { TranslationOffer(now, it) } else null
    }

    private val dictation: Flow<DictationOffer?> = combine(voice.available, models.installed, models.downloads) { can, installed, downloads ->
        val model = (models.model(deviceLanguageTag()) ?: models.model(DICTATION_FALLBACK)).takeIf { can }
        model?.let { DictationOffer(it, models.files(it).filter { file -> file.name !in installed }.sumOf { file -> file.bytes }, downloads[it]) }
    }

    /** Null until the device and its files were looked at. */
    val state: StateFlow<OnDeviceState?> = combine(translation, dictation, ::OnDeviceState).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether there is anything to offer, so whether the introduction has the step; it counts as there until that is known. */
    val offered: StateFlow<Boolean> = state.filterNotNull().map { it.translation != null || it.dictation != null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Whether a download of dictation would use a metered connection; that of translation has [DeviceLanguagesState.metered]. */
    val metered: StateFlow<Boolean> get() = voice.metered

    /**
     * Fetches what [offer] lacks; [overMetered] says that the person allowed the connection. Once it is here AI is turned on, which translation is part of, unless that would send text
     * to a server the person chose before: then it stays off, and the card leads to who translates.
     */
    fun translate(offer: TranslationOffer, overMetered: Boolean): Job = background.launch {
        val target = offer.languages.target
        // why: before the files are here, since titles would be translated as they show and the page says only on demand; a choice the person made before stays
        if (providers.saved.first().none { it.inUse }) providers.choose(DEVICE_PROVIDER, listOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION), automatic = false)
        languages.download(offer.from.code, target, overMetered)
        val ended = languages.state(target).mapNotNull { it[offer.from.code] }.first { it.ready || it.download !is ModelDownload.Running }
        val onlyHere = providers.saved.first().none { it.device == null && (it.inUse || it.assists) }
        if (ended.ready && onlyHere) prefs.set(AiEnabledPref, true)
    }

    fun cancel(offer: TranslationOffer) = languages.cancel(offer.from.code, offer.languages.target)

    /** Has the provider [id] translate every kind of text, as it shows when [automatic], and turns AI on; [allow] first lets text go to it. */
    fun choose(id: String?, automatic: Boolean, allow: Boolean): Job = background.launch {
        if (allow && id != null) providers.allow(id, true)
        providers.choose(id, TranslatedField.entries, automatic)
        // why: last, so nothing goes to the provider of before
        prefs.set(AiEnabledPref, true)
    }

    /** Fetches what [offer] lacks, and once it is here shows the microphone in text fields, should it be off; [overMetered] says that the person allowed the connection. */
    fun dictate(offer: DictationOffer, overMetered: Boolean): Job = background.launch {
        models.download(offer.model, overMetered)
        models.downloads.first { it[offer.model] !is ModelDownload.Running }
        if (models.paths(offer.model) != null) prefs.set(VoiceTypingPref, true)
    }

    fun cancel(offer: DictationOffer) = models.cancel(offer.model)
}
