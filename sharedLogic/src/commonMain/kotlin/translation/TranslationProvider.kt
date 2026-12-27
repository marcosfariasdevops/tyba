package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.localDestination
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.parseUri
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.strictHttpsUrlOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
public data class TranslationEndpoint(public val baseUrl: String, public val model: String, public val allowExternal: Boolean = false, public val name: String = "")

@Serializable
public data class TranslationConfiguration(public val endpoint: TranslationEndpoint, public val alias: String?, public val credentialVersion: String?, public val id: String = SINGLE_PROVIDER)

/** [text] to translate; a [list] is a JSON array of texts, answered with an array of the same length. */
public class TranslationRequest(public val text: String, public val source: String, public val target: String, internal val list: Boolean = false)

public class TranslationResult(public val text: String, public val model: String, public val provider: TranslationConfiguration)

/** Why nothing was translated. */
public enum class TranslationFailure {
    /** The device spent its requests of the day. */
    LIMIT,

    /** The text is longer than one request may be. */
    TOO_LONG,

    /** The provider gave no usable answer, or is not there. */
    NO_ANSWER,
}

internal sealed interface TranslationAnswer {
    class Translated(val result: TranslationResult) : TranslationAnswer

    class Failed(val reason: TranslationFailure) : TranslationAnswer
}

internal interface TranslationEngine {
    suspend fun translate(request: TranslationRequest, provider: TranslationConfiguration, token: String?): TranslationResult?
}

// why: the endpoint and token must change atomically, so rotating a key cannot send the old key to a new host.
// [keys] is how many the provider had, also while it has none
@Serializable
private class Account(val provider: TranslationConfiguration, val token: String?, val keys: Int = 0)

/** The id of the provider while there is one ([SavedProvider.id]). */
internal const val SINGLE_PROVIDER = "provider"

internal val TranslationAccountPref = stringPref("device.translation.account", PrefScope.DEVICE)

/** A single device-local provider. Only explicit configuration enables translation. */
public class TranslationProvider internal constructor(private val prefs: PrefStore, private val engine: TranslationEngine) {
    public suspend fun configure(endpoint: TranslationEndpoint, alias: String? = null, token: String? = null) {
        require(endpoint.valid())
        require((alias == null && token == null) || (!alias.isNullOrBlank() && !token.isNullOrBlank() && alias != token))
        if (token != null) {
            require(token.all { it in '!'..'~' })
            require(endpoint.baseUrl.startsWith("https://"))
            check(prefs.secrets.store != null)
        }
        val keys = (account()?.keys ?: 0) + if (token == null) 0 else 1
        val config = TranslationConfiguration(endpoint, alias, token?.let { keys.toString() })
        prefs.set(TranslationAccountPref, Json.encodeToString(Account(config, token, keys)))
    }

    public suspend fun disable() {
        prefs.set(TranslationAccountPref, "")
    }

    public suspend fun configuration(): TranslationConfiguration? = account()?.provider

    /** Whether a request of [length] characters would be held back by today's budget or the length limit. */
    public suspend fun overLimit(length: Int): Boolean = length > longestRequest() ||
        translationCount(prefs.prefValue(AiUsagePref)) >= (prefs.prefValue(AiDailyLimitPref).toIntOrNull() ?: 0)

    public suspend fun translate(request: TranslationRequest): TranslationResult? = (attempt(request) as? TranslationAnswer.Translated)?.result

    /** [translate], with the reason when there is no translation. */
    internal suspend fun attempt(request: TranslationRequest): TranslationAnswer {
        val none = TranslationAnswer.Failed(TranslationFailure.NO_ANSWER)
        if (request.text.isBlank() || request.source.isBlank() || request.target.isBlank()) return none
        val account = account() ?: return none
        if (request.text.length > longestRequest()) return TranslationAnswer.Failed(TranslationFailure.TOO_LONG)
        if (!prefs.reserveTranslation(request.text.length)) return TranslationAnswer.Failed(TranslationFailure.LIMIT)
        return engine.translate(request, account.provider, account.token)?.let(TranslationAnswer::Translated) ?: none
    }

    /** The characters one request may hold. */
    internal suspend fun longestRequest(): Int = prefs.prefValue(AiLengthPref).toIntOrNull() ?: 0

    private suspend fun account(): Account? = runCatchingExceptions {
        val saved = prefs.prefValue(TranslationAccountPref)
        if (saved.isEmpty()) return null
        val account = Json.decodeFromString<Account>(saved)
        account.takeIf { it.provider.endpoint.valid() && (it.token == null || prefs.secrets.store != null) }
    }.getOrNull()
}

private fun TranslationEndpoint.valid(): Boolean {
    if (model.isBlank() || baseUrl.any { it in "?#@" || it.isWhitespace() }) return false
    val secure = baseUrl.startsWith("https://")
    if (!secure && !baseUrl.startsWith("http://")) return false
    val normalized = strictHttpsUrlOrNull("https://" + baseUrl.substringAfter("://")) ?: return false
    val host = parseUri(normalized)?.host ?: return false
    if (allowExternal) return secure
    return localDestination(host)
}

/** The provider's name for people, or its address while it has none. */
internal val TranslationEndpoint.label: String get() = name.ifBlank { baseUrl }
