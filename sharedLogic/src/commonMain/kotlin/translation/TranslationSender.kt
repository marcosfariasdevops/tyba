package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationUsageDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus

/** Why nothing was translated. */
public enum class TranslationFailure {
    /** The device spent its requests of the day. */
    LIMIT,

    /** The provider gave no usable answer, or is not there. */
    NO_ANSWER,

    /** This device, the provider in use, could not translate it. */
    DEVICE,

    /** This device has no files for the language, or nobody knows which one it is. */
    NOT_DOWNLOADED,
}

/** [text] as [provider] translated it, with the name of the [model] that did. */
internal class TranslationResult(val text: String, val model: String, val provider: StoredProvider) {
    /** Names what made the text in [entry], which holds everything else. */
    fun sign(entry: TranslationHistory): TranslationHistory = entry.copy(
        provider = provider.name,
        providerId = provider.id,
        model = model,
        credentialAlias = provider.keyName.takeIf { provider.keySaved },
        credentialVersion = provider.keyVersion.toString().takeIf { provider.keySaved && provider.keyName != null },
    )
}

internal sealed interface TranslationAnswer {
    class Translated(val result: TranslationResult) : TranslationAnswer

    /** [provider] is the one that was in use for the request, which may be another by now. [lasts] says that the next text would go no better. */
    class Failed(val reason: TranslationFailure, val provider: StoredProvider?, val lasts: Boolean = true) : TranslationAnswer
}

/** Sends text to the provider in use, within the requests of the day, and notes how it went. What this [device] translates is no request: it has no limit, no usage and no health. */
internal class TranslationSender(
    private val prefs: PrefStore,
    private val engine: TranslationEngine,
    private val usage: TranslationUsageDao,
    private val device: DeviceTranslation,
    private val clock: () -> Long,
) {
    private val mutableRestarts = MutableStateFlow(0)

    /** Changes when the wait of automatic requests after a failure is over before its time. */
    val restarts: StateFlow<Int> = mutableRestarts.asStateFlow()

    fun restart() = mutableRestarts.update { it + 1 }

    /** The provider in use, this device included while it holds a model. */
    suspend fun inUse(): StoredProvider? = prefs.translationProviderInUse { device.holdingsNow() != null }

    /** Translates [request] with the provider in use; without the person's permission or its key it is not asked. */
    suspend fun attempt(request: TranslationRequest): TranslationAnswer {
        val provider = inUse()
        return when {
            request.text.isBlank() || request.source.isBlank() || request.target.isBlank() -> TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, provider)
            provider?.onDevice == true -> translateHere(request, provider)
            else -> attempt(request.prompt)
        }
    }

    private suspend fun translateHere(request: TranslationRequest, provider: StoredProvider): TranslationAnswer = when (val answer = device.translate(request.text, request.source, request.target)) {
        is DeviceAnswer.Given -> TranslationAnswer.Translated(TranslationResult(answer.text, provider.modelName, provider))
        DeviceAnswer.NotHere -> TranslationAnswer.Failed(TranslationFailure.NOT_DOWNLOADED, provider, lasts = false)
        DeviceAnswer.NotLoaded -> TranslationAnswer.Failed(TranslationFailure.DEVICE, provider)
        DeviceAnswer.NotTranslated -> TranslationAnswer.Failed(TranslationFailure.DEVICE, provider, lasts = false)
    }

    /** [attempt] of any other [prompt], which counts like a translation. This device answers none. */
    suspend fun attempt(prompt: ModelPrompt): TranslationAnswer {
        val to = destination() ?: return TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, inUse())
        val answer = send(prompt, to) ?: return TranslationAnswer.Failed(TranslationFailure.LIMIT, to.provider)
        note(to.provider, answer)
        val given = (answer as? ProviderAnswer.Given)?.value ?: return TranslationAnswer.Failed(TranslationFailure.NO_ANSWER, to.provider)
        val model = given.model?.takeIf { it != to.provider.model } ?: to.provider.modelName
        return TranslationAnswer.Translated(TranslationResult(given.text, model, to.provider))
    }

    /** Sends [prompt] and counts it; null when the requests of the day are spent. */
    suspend fun send(prompt: ModelPrompt, to: Destination): ProviderAnswer<ModelText>? {
        // why: what is not sent does not count
        if (engine.hidden(to.provider)) return ProviderAnswer.Refused(ProviderProblem.ADDRESS_HIDDEN)
        return if (reserve(to.provider)) engine.complete(prompt, to) else null
    }

    /** Keeps how a request to [asked] went as its health, unless it was deleted or has another address, model or key since. */
    suspend fun note(asked: StoredProvider, answer: ProviderAnswer<*>) = prefs.atOnce {
        val now = prefs.translationProviders().firstOrNull { it.id == asked.id }
        if (now == null || !now.answersFor(asked)) return@atOnce
        val problem = (answer as? ProviderAnswer.Refused)?.problem
        val before = prefs.translationHealth(asked.id)
        val since = before?.sinceMillis?.takeIf { problem != null && before.problem != null } ?: clock()
        prefs.setTranslationHealth(asked.id, ProviderHealth(problem, since))
    }

    // why: one transaction, so a key is never read beside the address of before its change
    private suspend fun destination(): Destination? = prefs.atOnce {
        val provider = prefs.translationProviderInUse { false }?.takeIf { it.ready } ?: return@atOnce null
        if (!provider.keySaved) return@atOnce Destination(provider, null)
        // why: a key that does not open now must not turn into a request without one
        prefs.prefValue(translationKeyPref(provider.id)).takeIf { it.isNotEmpty() }?.let { Destination(provider, it) }
    }

    private suspend fun reserve(provider: StoredProvider): Boolean = prefs.atOnce {
        if (!prefs.reserveTranslation()) return@atOnce false
        val today = dayOf(clock())
        usage.count(today.toString(), provider.id, provider.name, provider.modelName)
        usage.deleteBefore(today.minus(KEPT_DAYS, DateTimeUnit.DAY).toString())
        true
    }
}

/** How many days the history of translations and the count of requests go back. */
internal const val KEPT_DAYS = 90
