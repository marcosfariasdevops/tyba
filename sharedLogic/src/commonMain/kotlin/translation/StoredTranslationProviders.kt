package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationUsageDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlin.time.TimeSource
import kotlin.uuid.Uuid

/** [TranslationProviders] over the settings: the list and the health are plain, and each key is sealed. */
internal class StoredTranslationProviders(
    private val prefs: PrefStore,
    private val sender: TranslationSender,
    private val engine: TranslationEngine,
    private val usage: TranslationUsageDao,
    private val device: Flow<OnDevice?>,
    private val clock: () -> Long,
) : TranslationProviders {
    // why: all rows in one read, so a provider is never listed beside the choice or the health of before
    override val saved: Flow<List<SavedProvider>> = combine(prefs.secrets.observeAll(), device) { rows, here -> rows.savedTranslationProviders(here) }.distinctUntilChanged()

    override suspend fun save(draft: ProviderDraft): ProviderSave = store(draft.key?.secret != null) { put(draft.trimmed()) }

    // why: one transaction, so a text never goes to the new provider at the times of the one before
    override suspend fun choose(id: String?, fields: Collection<TranslatedField>, automatic: Boolean?) = prefs.atOnce {
        if (id == null) return@atOnce fields.forEach { prefs.set(it.mode, AI_MODE_OFF) }
        if (id != DEVICE_PROVIDER && find(id) == null) return@atOnce
        prefs.setTranslator(id, fields)
        fields.forEach { field ->
            val asItShows = automatic ?: field.startsAutomatic.takeIf { prefs.prefValue(field.mode) == AI_MODE_OFF } ?: return@forEach
            prefs.set(field.mode, if (asItShows) AI_MODE_AUTO else AI_MODE_MANUAL)
        }
    }

    override suspend fun delete(id: String) = prefs.atOnce {
        prefs.setTranslationProviders(prefs.translationProviders().filterNot { it.id == id })
        prefs.set(translationKeyPref(id), "")
        prefs.setTranslationHealth(id, null)
        val its = TranslatedField.entries.filter { prefs.translatorId(it) == id }
        if (its.isNotEmpty()) prefs.setTranslator("", its)
    }

    override suspend fun replaceKey(id: String, secret: String): ProviderSave = store(typed = true) {
        val now = find(id) ?: return@store ProviderSave.Refused(DraftProblem.GONE)
        put(now.saved().draft().copy(key = KeyDraft(now.keyName.orEmpty(), secret.trim())))
    }

    override suspend fun removeKey(id: String) = prefs.atOnce {
        val now = find(id)?.takeIf { it.keySaved } ?: return@atOnce
        prefs.set(translationKeyPref(id), "")
        replace(now.copy(keySaved = false))
        forgetProblem(id)
    }

    override suspend fun allow(id: String, allowed: Boolean) = prefs.atOnce {
        val now = find(id)?.takeIf { it.external } ?: return@atOnce
        replace(now.copy(allowedAtMillis = if (allowed) now.allowedAtMillis ?: clock() else null))
    }

    // why: a device without a store keeps secrets in plain text, which a key of an outside service must not be
    override suspend fun keyStoreProblem(): SecretFailure? = if (prefs.secrets.store == null) SecretFailure.STORE_FAILED else prefs.secrets.refusal(translationKeyPref("check").key)

    override fun test(draft: ProviderDraft): Flow<ProviderTest> = flow {
        val asked = draft.trimmed()
        when (val start = start(asked)) {
            is Start.Not -> emit(ProviderTest.Invalid(start.problem))

            is Start.Ready -> {
                val last = ask(start.to) ?: return@flow emit(ProviderTest.LimitReached)
                if (start.known) {
                    sender.note(start.to.provider, if (last is ProviderTest.Failed) ProviderAnswer.Refused(last.problem) else ProviderAnswer.Given(Unit))
                    if (last is ProviderTest.Connected) sender.restart()
                }
                emit(last)
            }
        }
    }

    override suspend fun retry(id: String): ProviderHealth? {
        val now = find(id) ?: return null
        test(now.saved().draft()).last()
        return prefs.translationHealth(id)
    }

    private sealed interface Start {
        /** [known] is whether the outcome tells of a saved provider: the draft keeps its address, model and key. */
        class Ready(val to: Destination, val known: Boolean) : Start

        class Not(val problem: DraftProblem) : Start
    }

    // why: one transaction, so the saved key goes with the address it was read beside
    private suspend fun start(draft: ProviderDraft): Start = prefs.atOnce {
        val before = draft.id?.let { find(it) ?: return@atOnce Start.Not(DraftProblem.GONE) }
        draft.problem(before, saving = false)?.let { return@atOnce Start.Not(it) }
        val provider = draft.stored(before).copy(id = before?.id ?: draftUsageId(draft.baseUrl), name = draft.name.ifEmpty { providerHost(draft.baseUrl).orEmpty() })
        val known = before != null && before.baseUrl == draft.baseUrl && before.model == draft.model && draft.key?.secret == null && (draft.key != null) == (before.keyName != null)
        val typed = draft.key?.secret
        when {
            draft.key == null || typed != null -> Start.Ready(Destination(provider, typed), known)

            else -> when (val read = prefs.secrets.read(translationKeyPref(provider.id).key)) {
                is SecretRead.Value -> Start.Ready(Destination(provider, read.text), known)
                SecretRead.Withheld -> Start.Not(DraftProblem.KEY_NOT_STORED)
                SecretRead.Lost, SecretRead.Unset -> Start.Not(DraftProblem.KEY_NEEDED)
            }
        }
    }

    /** The last step of a test of [to], after the ones before it are out; null when the requests of the day are spent. */
    private suspend fun FlowCollector<ProviderTest>.ask(to: Destination): ProviderTest? {
        emit(ProviderTest.AskingModels)
        val listed = TimeSource.Monotonic.markNow()
        val list = engine.models(to)
        val listMillis = listed.elapsedNow().inWholeMilliseconds
        val model = to.provider.model
        if (list is ProviderAnswer.Refused && (model.isEmpty() || list.problem == ProviderProblem.UNREACHABLE || list.problem == ProviderProblem.ADDRESS_HIDDEN)) return ProviderTest.Failed(list.problem)
        val models = (list as? ProviderAnswer.Given)?.value.orEmpty()
        if (model.isEmpty()) return ProviderTest.Connected(models, null, listMillis)
        emit(ProviderTest.AskingModel(model))
        val asked = TimeSource.Monotonic.markNow()
        return when (val answer = sender.send(TranslationRequest(TEST_TEXT, "en", "fr").prompt, to) ?: return null) {
            is ProviderAnswer.Given -> ProviderTest.Connected(models, model, asked.elapsedNow().inWholeMilliseconds)
            is ProviderAnswer.Refused -> ProviderTest.Failed(answer.problem, models)
        }
    }

    /** [work] in one transaction, which leaves nothing behind when the device does not take the key. */
    private suspend fun store(typed: Boolean, work: suspend () -> ProviderSave): ProviderSave {
        // why: a keyring may ask the person to unlock it, and every other write would wait for them inside the transaction; what it says now is said again there
        if (typed) keyStoreProblem()
        return try {
            prefs.atOnce(work)
        } catch (_: SecretVaultException) {
            ProviderSave.Refused(DraftProblem.KEY_NOT_STORED)
        }
    }

    private suspend fun put(draft: ProviderDraft): ProviderSave {
        val before = draft.id?.let { find(it) ?: return ProviderSave.Refused(DraftProblem.GONE) }
        val typed = draft.key?.secret
        val problem = draft.problem(before, saving = true) ?: DraftProblem.KEY_NOT_STORED.takeIf { typed != null && prefs.secrets.store == null }
        if (problem != null) return ProviderSave.Refused(problem)
        val next = draft.stored(before)
        if (typed != null) {
            prefs.set(translationKeyPref(next.id), typed)
        } else if (!next.keySaved) {
            prefs.set(translationKeyPref(next.id), "")
        }
        if (before == null) add(next) else replace(next)
        when {
            before == null -> usage.move(draftUsageId(next.baseUrl), next.id, next.name)
            !sameServer(before.baseUrl, next.baseUrl) -> prefs.setTranslationHealth(next.id, null)
            typed != null || next.copy(name = before.name, allowedAtMillis = before.allowedAtMillis) != before -> forgetProblem(next.id)
        }
        return ProviderSave.Saved(next.id)
    }

    private suspend fun add(provider: StoredProvider) {
        val all = prefs.translationProviders()
        prefs.setTranslationProviders(all + provider)
        if (all.isEmpty() && TranslatedField.entries.all { sender.translator(it) == null }) prefs.setTranslator(provider.id, TranslatedField.entries)
    }

    private suspend fun find(id: String): StoredProvider? = prefs.translationProviders().firstOrNull { it.id == id }

    private suspend fun replace(provider: StoredProvider) = prefs.setTranslationProviders(prefs.translationProviders().map { if (it.id == provider.id) provider else it })

    /** Why the provider failed says nothing about it with another address, model or key. */
    private suspend fun forgetProblem(id: String) {
        if (prefs.translationHealth(id)?.problem != null) prefs.setTranslationHealth(id, null)
    }
}

/** The draft as it is kept in the place of [before]. */
private fun ProviderDraft.stored(before: StoredProvider?): StoredProvider = StoredProvider(
    id = before?.id ?: Uuid.random().toString(),
    name = name,
    baseUrl = baseUrl,
    model = model,
    modelName = modelName,
    external = external,
    keyName = key?.alias,
    keyVersion = (before?.keyVersion ?: 0) + if (key?.secret != null) 1 else 0,
    keySaved = key != null,
    allowedAtMillis = before?.allowedAtMillis?.takeIf { external && providerHost(before.baseUrl) == providerHost(baseUrl) },
)

/** What the tests of a new draft count under until it is saved; no id of a saved provider has a colon. */
private fun draftUsageId(baseUrl: String): String = "draft:" + providerHost(baseUrl)

private const val TEST_TEXT = "Hello"
