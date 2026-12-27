package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlin.time.TimeSource

/**
 * [TranslationProviders] over the one provider of [TranslationProvider], which is always the one in use. To save it for an outside service is to allow it, a test asks the
 * saved provider whatever the draft says, and no health is kept. A removed key leaves a provider that asks for none.
 */
internal class SingleTranslationProviders(private val prefs: PrefStore, private val provider: TranslationProvider) : TranslationProviders {
    override val saved: Flow<List<SavedProvider>> = prefs.pref(TranslationAccountPref).distinctUntilChanged().map { listOfNotNull(provider.configuration()?.saved()) }

    override suspend fun save(draft: ProviderDraft): ProviderSave {
        val key = draft.key
        if (key != null && key.secret == null) return ProviderSave.Refused(DraftProblem.KEY_NEEDED)
        return configure(TranslationEndpoint(draft.baseUrl.trim(), draft.model.trim(), draft.external, draft.name.trim()), key?.alias?.trim(), key?.secret)
    }

    override suspend fun use(id: String) = Unit

    override suspend fun delete(id: String) = provider.disable()

    override suspend fun replaceKey(id: String, secret: String): ProviderSave {
        val now = provider.configuration() ?: return ProviderSave.Refused(DraftProblem.GONE)
        return configure(now.endpoint, now.alias ?: return ProviderSave.Refused(DraftProblem.KEY_NAME_MISSING), secret)
    }

    override suspend fun removeKey(id: String) {
        provider.configuration()?.let { configure(it.endpoint, alias = null, secret = null) }
    }

    override suspend fun allow(id: String, allowed: Boolean) = Unit

    override suspend fun keyStoreProblem(): SecretFailure? = if (prefs.secrets.store == null) SecretFailure.STORE_FAILED else prefs.secrets.refusal(TranslationAccountPref.key)

    override fun test(draft: ProviderDraft): Flow<ProviderTest> = flow {
        emit(ProviderTest.AskingModel(draft.model))
        val started = TimeSource.Monotonic.markNow()
        val answer = if (provider.overLimit(TEST_TEXT.length)) null else provider.attempt(TranslationRequest(TEST_TEXT, "en", "fr"))
        emit(
            when {
                answer is TranslationAnswer.Translated -> ProviderTest.Connected(emptyList(), draft.model, started.elapsedNow().inWholeMilliseconds)
                answer == null || (answer as? TranslationAnswer.Failed)?.reason == TranslationFailure.LIMIT -> ProviderTest.LimitReached
                else -> ProviderTest.Failed(ProviderProblem.BAD_ANSWER)
            },
        )
    }

    override suspend fun retry(id: String): ProviderHealth? = null

    private suspend fun configure(endpoint: TranslationEndpoint, alias: String?, secret: String?): ProviderSave = try {
        provider.configure(endpoint, alias, secret)
        ProviderSave.Saved(SINGLE_PROVIDER)
    } catch (_: IllegalArgumentException) {
        ProviderSave.Refused(if (secret == null) DraftProblem.ADDRESS_INVALID else DraftProblem.KEY_INVALID)
    } catch (_: SecretVaultException) {
        ProviderSave.Refused(DraftProblem.KEY_NOT_STORED)
    } catch (e: CancellationException) {
        throw e
    } catch (_: IllegalStateException) {
        ProviderSave.Refused(DraftProblem.KEY_NOT_STORED)
    }
}

private fun TranslationConfiguration.saved(): SavedProvider = SavedProvider(
    id = id,
    name = endpoint.label,
    baseUrl = endpoint.baseUrl,
    model = endpoint.model,
    external = endpoint.allowExternal,
    key = alias?.let { ProviderKey(it, credentialVersion?.toIntOrNull() ?: 1) },
    allowedAtMillis = if (endpoint.allowExternal) 0 else null,
    inUse = true,
)

private const val TEST_TEXT = "Hello"
