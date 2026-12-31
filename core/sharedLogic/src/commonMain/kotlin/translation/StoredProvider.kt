package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.localDestination
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.MODEL_NAME
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A provider as [TranslationProvidersPref] keeps it. Its key is a secret setting of its own ([translationKeyPref]): [keySaved] is false once the person removed it, and
 * [keyName] is null while the provider asks for none. [keyVersion] counts on through both.
 */
@Serializable
internal data class StoredProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val model: String,
    val modelName: String = model,
    val external: Boolean = false,
    val keyName: String? = null,
    val keyVersion: Int = 0,
    val keySaved: Boolean = false,
    val allowedAtMillis: Long? = null,
) {
    /** Whether it is this device, which no list holds ([DeviceProvider]). */
    val onDevice: Boolean get() = id == DEVICE_PROVIDER

    val ready: Boolean get() = saved().ready

    /** Whether what [asked], this provider at another time, answered tells of this one: the address, the model and the key are the same. */
    fun answersFor(asked: StoredProvider): Boolean = baseUrl == asked.baseUrl && model == asked.model && keyVersion == asked.keyVersion && keySaved == asked.keySaved

    fun saved(translates: Set<TranslatedField> = emptySet(), health: ProviderHealth? = null): SavedProvider = SavedProvider(id, name, baseUrl, model, modelName, external, keyName?.let { ProviderKey(it, keyVersion, keySaved) }, allowedAtMillis, translates, health)
}

private val json = Json { ignoreUnknownKeys = true }

/** This device as a provider. It is among them while it holds a model, so nothing of it is stored but what it is chosen for. The history keeps this name; the screens have it in the app's language. */
internal val DeviceProvider: StoredProvider = StoredProvider(DEVICE_PROVIDER, name = "This device", baseUrl = "", model = MODEL_NAME)

/** Every saved provider, in the order they were added. */
internal suspend fun PrefStore.translationProviders(): List<StoredProvider> = providersOf(prefValue(TranslationProvidersPref))

internal suspend fun PrefStore.setTranslationProviders(all: List<StoredProvider>) = set(TranslationProvidersPref, if (all.isEmpty()) "" else json.encodeToString(all))

/** The provider chosen for [field], also one that is not [ready][StoredProvider.ready]. [device], whether this device is among them, is asked only when it is the one. */
internal suspend fun PrefStore.translatorOf(field: TranslatedField, device: () -> Boolean): StoredProvider? = providerOf(translatorId(field), device) { translationProviders() }

/** The id of the provider chosen for [field], whether it is saved or not; empty for none. */
internal suspend fun PrefStore.translatorId(field: TranslatedField): String = prefValue(TranslationInUsePref).ifEmpty { prefValue(field.provider) }

/** What a provider gets where nobody translates anything. The rest is far more text, and may still be on for a provider that is gone, so it waits for the person to pick. */
internal val firstFields: List<TranslatedField> = listOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION)

/** Has the provider [id] translate [fields]. What one provider translated in [TranslationInUsePref] goes to each kind of text first, so those that are not of [fields] keep it. Runs in a transaction. */
internal suspend fun PrefStore.setTranslator(id: String, fields: Collection<TranslatedField>) {
    val before = prefValue(TranslationInUsePref)
    if (before.isNotEmpty()) {
        (TranslatedField.entries - fields.toSet()).forEach { set(it.provider, before) }
        set(TranslationInUsePref, "")
    }
    fields.forEach { set(it.provider, id) }
}

internal suspend fun PrefStore.translationHealth(id: String): ProviderHealth? = healthOf(prefValue(translationHealthPref(id)))

internal suspend fun PrefStore.setTranslationHealth(id: String, health: ProviderHealth?) = set(translationHealthPref(id), health?.let { json.encodeToString(it) }.orEmpty())

/** [translatorOf] of rows held in memory. */
internal fun Map<String, String>.translatorOf(field: TranslatedField, device: () -> Boolean): StoredProvider? = providerOf(translatorId(field), device) { providersOf(read(TranslationProvidersPref)) }

internal fun Map<String, String>.translatorId(field: TranslatedField): String = read(TranslationInUsePref).ifEmpty { read(field.provider) }

/** The server that is asked what is no translation ([AiAssistant.provider]). */
internal suspend fun PrefStore.assistingProvider(): StoredProvider? = assisting({ prefValue(it.mode) }) { field -> translatorOf(field) { false } }

/** [assistingProvider] of rows held in memory. */
internal fun Map<String, String>.assistingProvider(): StoredProvider? = assisting({ read(it.mode) }) { field -> translatorOf(field) { false } }

private inline fun assisting(mode: (TranslatedField) -> String, server: (TranslatedField) -> StoredProvider?): StoredProvider? {
    // why: one the person took from a kind of text that is off now may still be the only one there is
    val (off, on) = TranslatedField.entries.partition { mode(it) == AI_MODE_OFF }
    return (on + off).firstNotNullOfOrNull { server(it) }
}

private inline fun providerOf(id: String, device: () -> Boolean, all: () -> List<StoredProvider>): StoredProvider? = if (id == DEVICE_PROVIDER) DeviceProvider.takeIf { device() } else all().firstOrNull { it.id == id }

/** Every provider, this [device] first while it is one. */
internal fun Map<String, String>.savedTranslationProviders(device: OnDevice?): List<SavedProvider> {
    val chosen = TranslatedField.entries.filter { read(it.mode) != AI_MODE_OFF }.groupBy { translatorId(it) }
    val assisting = assistingProvider()?.id

    fun fieldsOf(id: String) = chosen[id].orEmpty().toSet()
    return listOfNotNull(device?.let { DeviceProvider.saved(fieldsOf(DEVICE_PROVIDER)).copy(device = it) }) +
        providersOf(read(TranslationProvidersPref)).map { it.saved(fieldsOf(it.id), healthOf(read(translationHealthPref(it.id)))).copy(assists = it.id == assisting) }
}

private fun providersOf(value: String): List<StoredProvider> = if (value.isEmpty()) emptyList() else runCatchingExceptions { json.decodeFromString<List<StoredProvider>>(value) }.getOrDefault(emptyList())

private fun healthOf(value: String): ProviderHealth? = if (value.isEmpty()) null else runCatchingExceptions { json.decodeFromString<ProviderHealth>(value) }.getOrNull()

/** The draft without the spaces that come with a pasted text; an own server has no use for the rest of an outside service. */
internal fun ProviderDraft.trimmed(): ProviderDraft = copy(
    name = name.trim(),
    baseUrl = baseUrl.trim(),
    model = model.trim(),
    modelName = modelName.trim().ifEmpty { model.trim() },
    key = key?.let { KeyDraft(it.alias.trim(), it.secret?.trim()) },
)

/** What keeps this [trimmed] draft of [before] from being saved or, when not [saving], from being tested, which needs neither a name nor a model. */
internal fun ProviderDraft.problem(before: StoredProvider?, saving: Boolean): DraftProblem? = when {
    saving && name.isEmpty() -> DraftProblem.NAME_MISSING
    else -> addressProblem() ?: DraftProblem.MODEL_MISSING.takeIf { saving && model.isEmpty() } ?: key?.problem(before?.takeIf { it.keySaved && sameServer(it.baseUrl, baseUrl) } != null, saving)
}

private fun ProviderDraft.addressProblem(): DraftProblem? {
    val host = if (baseUrl.any { it in "?#@" || it.isWhitespace() }) null else providerHost(baseUrl)
    return when {
        host == null -> DraftProblem.ADDRESS_INVALID
        !external && !localDestination(host) -> DraftProblem.ADDRESS_NOT_LOCAL
        (external || key != null) && !baseUrl.startsWith(HTTPS) -> DraftProblem.ADDRESS_NOT_SECURE
        else -> null
    }
}

/** [kept] is whether the saved key may be used at the draft's address. */
private fun KeyDraft.problem(kept: Boolean, saving: Boolean): DraftProblem? = when {
    saving && alias.isEmpty() -> DraftProblem.KEY_NAME_MISSING
    secret == null -> DraftProblem.KEY_NEEDED.takeUnless { kept }
    secret.isEmpty() || secret == alias || secret.any { it !in '!'..'~' } -> DraftProblem.KEY_INVALID
    else -> null
}

/** Whether two addresses are one server: the same scheme, host and port. A key given to one is never sent to another. */
public fun sameServer(one: String, other: String): Boolean = serverOf(one).let { it != null && it == serverOf(other) }

private fun serverOf(baseUrl: String): String? {
    val host = providerHost(baseUrl) ?: return null
    val secure = baseUrl.startsWith(HTTPS)
    val port = parseUri(baseUrl)?.port?.takeIf { it != -1 } ?: if (secure) HTTPS_PORT else HTTP_PORT
    return "$secure $host $port"
}

private const val HTTPS = "https://"
private const val HTTPS_PORT = 443
private const val HTTP_PORT = 80
