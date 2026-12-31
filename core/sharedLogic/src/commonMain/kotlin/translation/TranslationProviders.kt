package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.strictHttpsUrlOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * What is known of a provider's key; the key itself never leaves `sharedLogic`. History keeps [alias] and [version] with each translation.
 * [version] counts the keys this provider has had and never goes back, also after one was removed or while the provider asked for none. [saved] is false once the person
 * removed the key ([TranslationProviders.removeKey]): the provider translates nothing until it gets another one, or is saved as one that asks for none.
 */
public data class ProviderKey(public val alias: String, public val version: Int, public val saved: Boolean = true)

/** Why a provider gave no translation, or no answer to a test. */
public enum class ProviderProblem {
    /** Nothing answers at the address: no host, no connection, or no answer in time. */
    UNREACHABLE,

    /** The address answers and refuses the key, or asks for one (HTTP 401 and 403). */
    KEY_REJECTED,

    /** The provider does not have the model. */
    MODEL_NOT_FOUND,

    /** The provider refuses for now: too many requests, no credit left, or a fault of its own. */
    REFUSED,

    /** What came back is not an answer this app can read. */
    BAD_ANSWER,

    /** The provider is on the person's network, which is not asked while a proxy or a tunnel hides this device's address. */
    ADDRESS_HIDDEN,
}

/**
 * How the last requests to a provider went, tests included: [problem] is null while it answers. [sinceMillis] is when it last answered, or the first failure in a row, so
 * "No answer since 14:32" does not move with each try. Being out of the daily limit says nothing about a provider and changes nothing here.
 */
@Serializable
public data class ProviderHealth(public val problem: ProviderProblem?, public val sinceMillis: Long)

/** One provider saved on this device. */
public data class SavedProvider(
    /** Never reused, so history and usage still tell two providers of one name apart. */
    public val id: String,
    /** The name the person gave it, else its address. */
    public val name: String,
    /** The address of the API with its version path, such as `http://127.0.0.1:11434/v1`. */
    public val baseUrl: String,
    /** The model as the provider knows it, such as `qwen/qwen3-8b`. */
    public val model: String,
    /** The model's name for people, else [model]. */
    public val modelName: String = model,
    /** An outside service, reached over HTTPS; false for a server on the person's own network. */
    public val external: Boolean = false,
    /** Null for a provider that asks for none, also one that had a key before. */
    public val key: ProviderKey? = null,
    /** When the person allowed text to go to this outside service; null while they have not, or took it back. Always null when not [external]. */
    public val allowedAtMillis: Long? = null,
    /** The kinds of text it translates; each kind has one provider at most, and one that is off none. */
    public val translates: Set<TranslatedField> = emptySet(),
    /** Null until it was asked for the first time. */
    public val health: ProviderHealth? = null,
    /** How this device stands, when it is the provider ([DeviceLanguages]); null for a server. */
    public val device: OnDevice? = null,
    /** Whether it is the server that is asked what is no translation ([AiAssistant]), which may be one that translates nothing now. */
    public val assists: Boolean = false,
) {
    /** Whether it translates anything. */
    public val inUse: Boolean get() = translates.isNotEmpty()

    /** Whether text may go to it now: an outside service needs the person's permission, and a provider whose key was removed needs another. */
    public val ready: Boolean get() = (!external || allowedAtMillis != null) && key?.saved != false

    /** The provider as the form starts with it. One whose key was removed names it still, so it is not saved as one that asks for none unless the person says so. */
    public fun draft(): ProviderDraft = ProviderDraft(id, name, baseUrl, model, modelName, external, key?.let { KeyDraft(it.alias) })
}

/** The key in a form: its name, and the [secret] the person typed; null keeps the saved one, which can only be replaced. */
public data class KeyDraft(public val alias: String, public val secret: String? = null) {
    // why: a secret must not reach a log or a test report through the state that holds the form
    override fun toString(): String = "KeyDraft(alias=$alias, secret=${if (secret == null) "saved" else "typed"})"
}

/** What the form of a provider holds. [id] is null for a new one, and [key] for one that asks for none. [model] may be blank for a test, not to save. */
public data class ProviderDraft(
    public val id: String? = null,
    public val name: String = "",
    public val baseUrl: String = "",
    public val model: String = "",
    public val modelName: String = model,
    public val external: Boolean = false,
    public val key: KeyDraft? = null,
)

/** What keeps a draft from being saved or tested, for the field it is about. */
public enum class DraftProblem {
    NAME_MISSING,

    /** Not an address this app can use: another scheme, a login, a query or a space in it. */
    ADDRESS_INVALID,

    /** A server of one's own must be on this device or on a private network. */
    ADDRESS_NOT_LOCAL,

    /** An outside service, and any provider with a key, must be reached over HTTPS. */
    ADDRESS_NOT_SECURE,

    MODEL_MISSING,
    KEY_NAME_MISSING,

    /** Blank, the same as its name, or with characters no key has. */
    KEY_INVALID,

    /** The address goes to another host or port, or its key was removed: the saved key is not sent there, so the person has to give one again. */
    KEY_NEEDED,

    /** The device's secret store did not take the key ([TranslationProviders.keyStoreProblem]). Nothing was saved. */
    KEY_NOT_STORED,

    /** The provider was deleted in the meantime. */
    GONE,
}

public sealed interface ProviderSave {
    public data class Saved(public val id: String) : ProviderSave

    public data class Refused(public val problem: DraftProblem) : ProviderSave
}

/** One entry of a provider's list of models; [name] is [id] where the provider sends no other. */
public data class ProviderModel(public val id: String, public val name: String = id)

/** How far a test of a draft is; the last one is [Connected], [Failed], [LimitReached] or [Invalid]. */
public sealed interface ProviderTest {
    /** Asking for the list of models, which sends no text. */
    public data object AskingModels : ProviderTest

    /** Asking [model] for one short sentence of this app's own. */
    public data class AskingModel(public val model: String) : ProviderTest

    /** It works. [model] answered in [millis]; null when the draft names none yet and only the list was asked for. [models] is empty where the provider lists none. */
    public data class Connected(public val models: List<ProviderModel>, public val model: String?, public val millis: Long) : ProviderTest

    /** [models] is what the list gave before the model failed. */
    public data class Failed(public val problem: ProviderProblem, public val models: List<ProviderModel> = emptyList()) : ProviderTest

    /** The device spent its requests of the day, which a test counts toward. */
    public data object LimitReached : ProviderTest

    /** The draft cannot be tested; nothing was sent. */
    public data class Invalid(public val problem: DraftProblem) : ProviderTest
}

/**
 * The providers of machine translation saved on this device, with the one that translates each kind of text (docs/library.md#translation-providers). They are never synced or backed up.
 * This device itself is one of them while it holds a model ([SavedProvider.device]); it is [chosen][choose] like the others, and [DeviceLanguages] has the rest.
 *
 * Each key is a secret setting of its own ([translationKeyPref]) and everything else is plain, so a provider without a key works on a device with no secret store. A
 * change of an address and its key is one transaction: no request can pair a key with the host of another provider, or with an address the person has not given it to.
 * No function here throws for what a person can cause; it says so in its result.
 */
public interface TranslationProviders {
    /** Every saved provider in the order they were added, after this device. It follows each change made here, and the health that translating leaves. */
    public val saved: Flow<List<SavedProvider>>

    /**
     * Adds the provider of [draft], or changes the one with its id. The first one translates every kind of text; another one nothing until it is chosen. A typed key of a provider that had one is its next
     * version. Leaving the key out ([ProviderDraft.key] null) makes it a provider that asks for none: a saved key is deleted, [SavedProvider.key] is null, and only the count
     * of its keys stays, for the next one. Consent stays while the host does, and is asked again for another host.
     */
    public suspend fun save(draft: ProviderDraft): ProviderSave

    /**
     * Has the provider [id] translate [fields] in the place of who did, or nobody for null. [automatic] says whether as they show or only when asked; null leaves that as it is, or
     * as it starts where nobody translated them. The other kinds of text keep theirs, and an [id] that is not saved changes nothing. Nothing is translated until the provider is
     * [ready][SavedProvider.ready].
     */
    public suspend fun choose(id: String?, fields: Collection<TranslatedField> = TranslatedField.entries, automatic: Boolean? = null)

    /** Forgets [id] with its key, its health and its consent. What it translated stays. What it was chosen for nobody translates after it: text never goes to another provider by itself. */
    public suspend fun delete(id: String)

    /** Gives [id] the key [secret] under the name its key has, as the next version. */
    public suspend fun replaceKey(id: String, secret: String): ProviderSave

    /** Deletes the key of [id] from this device. Its name and version stay ([ProviderKey.saved] is false), for history and for the next key, and nothing is translated without one. */
    public suspend fun removeKey(id: String)

    /** Allows text to go to the outside service [id] from now on, or takes that back. */
    public suspend fun allow(id: String, allowed: Boolean)

    /** Asks the device's secret store anew: null when it can keep a key now, else why not ("Check again"). */
    public suspend fun keyStoreProblem(): SecretFailure?

    /**
     * Tests [draft] as it is, saved or not, and says how far it is; to stop collecting stops the request. It first asks for the models (`GET /models`), then, if the draft
     * names one, for a short sentence, which counts toward the daily limit. A provider that lists no models still passes when its model answers. The person asked for it, so
     * an outside service needs no consent for it: none of their text is sent. A draft of a saved provider that keeps its key and host is tested with that key; when it
     * also keeps its address and model, the outcome is the provider's new health.
     */
    public fun test(draft: ProviderDraft): Flow<ProviderTest>

    /** Tests the saved provider [id] again and, when it answers, ends the wait of automatic translations after a failure ("Try again"). Returns what its health is then. */
    public suspend fun retry(id: String): ProviderHealth?
}

/** The host of an API's address for a person to read ("Send text to openrouter.ai?"), or null while [baseUrl] is not one. */
public fun providerHost(baseUrl: String): String? {
    if (!baseUrl.startsWith("https://") && !baseUrl.startsWith("http://")) return null
    return strictHttpsUrlOrNull("https://" + baseUrl.substringAfter("://"))?.let(::parseUri)?.host
}
