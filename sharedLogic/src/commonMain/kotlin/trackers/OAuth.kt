package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.parseQueryString

/** Fixed redirects (ADR 0005): both services want the exact URI registered. */
public object TrackerRedirects {
    public const val DESKTOP: String = "http://localhost:47615/callback"
    public const val ANILIST_ANDROID: String = "tyba://anilist-auth"
    public const val MAL_ANDROID: String = "tyba://mal-auth"
    public const val LOOPBACK_PORT: Int = 47615
}

private const val VERIFIER_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
private val random = secureRandom()

/** A PKCE verifier (43-128 chars of [A-Za-z0-9-._~], from SecureRandom); MAL takes it as the plain challenge. */
internal fun pkceVerifier(): String = buildString { repeat(64) { append(VERIFIER_ALPHABET[random.nextInt(VERIFIER_ALPHABET.length)]) } }

/** AniList's implicit grant page for [clientId]; its redirect is the one registered for the client. */
internal fun aniListAuthorizeUrl(clientId: String, state: String): String = URLBuilder("https://anilist.co/api/v2/oauth/authorize").apply {
    parameters.append("client_id", clientId)
    parameters.append("response_type", "token")
    parameters.append("state", state)
}.buildString()

/** The `state` in an AniList redirect's fragment; null when absent. */
internal fun aniListStateFrom(redirectUrl: String): String? = parseQueryString(Url(redirectUrl).fragment)["state"]

/** MyAnimeList's authorization code page with PKCE plain, where the challenge is [verifier] itself. */
internal fun malAuthorizeUrl(clientId: String, redirect: String, verifier: String, state: String): String = URLBuilder("https://myanimelist.net/v1/oauth2/authorize").apply {
    parameters.append("response_type", "code")
    parameters.append("client_id", clientId)
    parameters.append("redirect_uri", redirect)
    parameters.append("code_challenge", verifier)
    parameters.append("code_challenge_method", "plain")
    parameters.append("state", state)
}.buildString()

/** The token in an AniList redirect: the fragment's access_token and expires_in (seconds); null when absent. */
internal fun aniListTokenFrom(redirectUrl: String): Pair<String, Long>? {
    val fragment = Url(redirectUrl).fragment
    if (fragment.isEmpty()) return null
    val params = parseQueryString(fragment)
    val token = params["access_token"]?.takeIf { it.isNotBlank() } ?: return null
    return token to (params["expires_in"]?.toLongOrNull() ?: 0L)
}

/** The code in a MAL redirect when its state matches [state]; null otherwise (a mismatched state is refused). */
internal fun malCodeFrom(redirectUrl: String, state: String): String? {
    val params = Url(redirectUrl).parameters
    if (params["state"] != state) return null
    return params["code"]?.takeIf { it.isNotBlank() }
}
