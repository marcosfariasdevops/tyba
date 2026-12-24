package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_CHOICE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TEXT
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TOGGLE
import io.ktor.http.Url
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

public open class ExtensionRejected(message: String, cause: Throwable? = null) : Exception(message, cause)

private val ID = Regex("[a-z0-9][a-z0-9.-]{0,63}")

internal fun semver(v: String): Triple<Int, Int, Int> {
    val parts = v.split('.').map { it.toIntOrNull() ?: -1 }
    if (parts.size != 3 || parts.any { it < 0 }) throw ExtensionRejected("bad version: $v")
    return Triple(parts[0], parts[1], parts[2])
}

internal operator fun Triple<Int, Int, Int>.compareTo(o: Triple<Int, Int, Int>): Int = compareValuesBy(this, o, { it.first }, { it.second }, { it.third })

public fun isNewerVersion(candidate: String, installed: String): Boolean = try {
    semver(candidate) > semver(installed)
} catch (_: ExtensionRejected) {
    false
}

private fun requireApi(id: String, minApi: String, api: String) {
    val need = semver(minApi)
    val have = semver(api)
    if (need.first < have.first) throw ExtensionRejected("$id targets API $minApi; update the extension (this app speaks $api)")
    if (need.first > have.first) throw ExtensionRejected("$id targets API $minApi; update the app (this app speaks $api)")
    if (need > have) throw ExtensionRejected("$id needs API $minApi; update the app (have $api)")
}

// why: report API incompatibility before decoding fields this app may not understand.
internal fun requireApiOf(manifestJson: String, api: String = API_VERSION) {
    val obj = runCatching { lenientJson.parseToJsonElement(manifestJson).jsonObject }.getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    val minApi = (obj["minApi"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: "extension"
    if (minApi != null) requireApi(id, minApi, api)
    if (obj["audience"] == null || obj["audience"] is JsonNull) throw ExtensionRejected("$id declares no audience; update the extension")
}

public fun requireLoadable(m: Manifest, api: String = API_VERSION) {
    if (!ID.matches(m.id)) throw ExtensionRejected("bad id: ${m.id}")
    semver(m.version)
    requireApi(m.id, m.minApi, api)
    if (m.domains.isEmpty() && !m.userDomains) throw ExtensionRejected("${m.id} lists no domains")
    m.domains.forEach(::requireDomain)
    if (Capability.SEGMENTS in m.capabilities && m.segmentSources.isEmpty()) throw ExtensionRejected("${m.id} lists no segmentSources")
    // why: a shared id space lets a result stand in for another source's, and segmentSources hands over what plays, so neither may name what is the app's own
    (listOfNotNull(m.idSpace) + m.segmentSources).firstOrNull(::namesBuiltIn)?.let { throw ExtensionRejected("${m.id} names a built-in source: $it") }
    m.webViewUrl?.let { raw ->
        if (Capability.WEBVIEW !in m.capabilities) {
            throw ExtensionRejected("${m.id} sets webViewUrl without webview capability")
        }
        val url = runCatching { Url(raw) }.getOrNull()
        if (url == null || url.protocol.name !in setOf("http", "https") || url.host.isBlank() || url.user != null || url.password != null) {
            throw ExtensionRejected("${m.id}: bad webViewUrl")
        }
        if (m.domains.isNotEmpty() && !hostAllowed(url.host, m.domains)) {
            throw ExtensionRejected("${m.id}: webViewUrl host not in manifest domains")
        }
    }
    m.sources.forEach { s ->
        if (!SOURCE_ID.matches(s.id)) throw ExtensionRejected("${m.id}: bad source id: ${s.id}")
        if (s.name.isBlank()) throw ExtensionRejected("${m.id}: source ${s.id} has no name")
        if (!m.capabilities.containsAll(s.capabilities)) throw ExtensionRejected("${m.id}: source ${s.id} declares capabilities the extension does not")
    }
    if (m.sources.map { it.id }.toSet().size != m.sources.size) throw ExtensionRejected("${m.id}: duplicate source id")
    m.settings.forEach { if (!SETTING_KEY.matches(it.key)) throw ExtensionRejected("${m.id}: bad setting key: ${it.key}") }
    if (m.settings.map { it.key }.toSet().size != m.settings.size) throw ExtensionRejected("${m.id}: duplicate setting key")
    m.settings.forEach { s ->
        if (s.type == SETTING_SERVER && !m.userDomains) throw ExtensionRejected("${m.id}: server ${s.key} needs userDomains")
        if (s.type == SETTING_SERVER && s.default != null) throw ExtensionRejected("${m.id}: server ${s.key} cannot have a default")
        if (s.type == SETTING_SECRET && s.default != null) throw ExtensionRejected("${m.id}: secret ${s.key} cannot have a default")
        if (s.type in TITLED && s.title.isNullOrBlank()) throw ExtensionRejected("${m.id}: setting ${s.key} needs a title")
        if (s.type == SETTING_CHOICE && s.options.isEmpty()) throw ExtensionRejected("${m.id}: choice ${s.key} lists no options")
        if (s.type == SETTING_CHOICE && s.default != null && s.options.none { it.value == s.default }) throw ExtensionRejected("${m.id}: choice ${s.key} default is not an option")
    }
    m.strings.keys.forEach { if (!LANGUAGE_TAG.matches(it)) throw ExtensionRejected("${m.id}: bad language tag in strings: $it") }
}

private val TITLED = setOf(SETTING_CHOICE, SETTING_TOGGLE, SETTING_SERVER, SETTING_TEXT, SETTING_SECRET)

private val SOURCE_ID = Regex("[a-z][a-z0-9-]{0,31}")

/** The capabilities of source [sourceId]: its own set, or the manifest's when it has none, is unknown or [sourceId] is null. */
public fun Manifest.capabilitiesOf(sourceId: String?): Set<Capability> = sources.firstOrNull { it.id == sourceId }?.capabilities?.takeIf { it.isNotEmpty() } ?: capabilities

/** The comment orders of source [sourceId] (API 1.21.0): its own list, or the manifest's; the default first, unknown ids dropped. Empty: no switch. */
public fun Manifest.commentSortsOf(sourceId: String?): List<CommentSort> = (sources.firstOrNull { it.id == sourceId }?.commentSorts ?: commentSorts).mapNotNull(CommentSort::of).distinct()

public fun Manifest.defaultSource(): String? = sources.firstOrNull()?.id

private val SETTING_KEY = Regex("[a-z][a-zA-Z0-9]{0,31}")
private val LANGUAGE_TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")
