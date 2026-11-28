package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_CHOICE
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TOGGLE

public open class ExtensionRejected(message: String, cause: Throwable? = null) : Exception(message, cause)

private val ID = Regex("[a-z0-9][a-z0-9.-]{0,63}")

internal fun semver(v: String): Triple<Int, Int, Int> {
    val parts = v.split('.').map { it.toIntOrNull() }
    if (parts.size != 3 || parts.any { it == null || it < 0 }) throw ExtensionRejected("bad version: $v")
    return Triple(parts[0]!!, parts[1]!!, parts[2]!!)
}

internal operator fun Triple<Int, Int, Int>.compareTo(o: Triple<Int, Int, Int>): Int = compareValuesBy(this, o, { it.first }, { it.second }, { it.third })

public fun isNewerVersion(candidate: String, installed: String): Boolean = try {
    semver(candidate) > semver(installed)
} catch (_: ExtensionRejected) {
    false
}

public fun requireLoadable(m: Manifest, api: String = API_VERSION) {
    if (!ID.matches(m.id)) throw ExtensionRejected("bad id: ${m.id}")
    semver(m.version)
    val need = semver(m.minApi)
    val have = semver(api)
    if (need.first != have.first) throw ExtensionRejected("${m.id} targets API ${m.minApi}; this app speaks $api")
    if (need > have) throw ExtensionRejected("${m.id} needs API ${m.minApi}; update the app (have $api)")
    if (m.domains.isEmpty() && !m.userDomains) throw ExtensionRejected("${m.id} lists no domains")
    m.domains.forEach(::requireDomain)
    if (Capability.SEGMENTS in m.capabilities && m.segmentSources.isEmpty()) throw ExtensionRejected("${m.id} lists no segmentSources")
    if (Capability.CHAT in m.capabilities && semver(m.minApi) < semver("1.9.0")) throw ExtensionRejected("${m.id} declares chat but targets API ${m.minApi}; chat needs 1.9.0")
    if (Capability.TIMED_COMMENTS in m.capabilities && semver(m.minApi) < semver("1.14.0")) throw ExtensionRejected("${m.id} declares timed-comments but targets API ${m.minApi}; timed-comments needs 1.14.0")
    if ((m.commentSorts.isNotEmpty() || m.sources.any { !it.commentSorts.isNullOrEmpty() }) && semver(m.minApi) < semver("1.21.0")) throw ExtensionRejected("${m.id} lists commentSorts but targets API ${m.minApi}; commentSorts needs 1.21.0")
    m.sources.forEach { s ->
        if (!SOURCE_ID.matches(s.id)) throw ExtensionRejected("${m.id}: bad source id: ${s.id}")
        if (s.name.isBlank()) throw ExtensionRejected("${m.id}: source ${s.id} has no name")
        if (!m.capabilities.containsAll(s.capabilities)) throw ExtensionRejected("${m.id}: source ${s.id} declares capabilities the extension does not")
    }
    if (m.sources.map { it.id }.toSet().size != m.sources.size) throw ExtensionRejected("${m.id}: duplicate source id")
    m.settings.forEach { if (!SETTING_KEY.matches(it.key)) throw ExtensionRejected("${m.id}: bad setting key: ${it.key}") }
    if (m.settings.map { it.key }.toSet().size != m.settings.size) throw ExtensionRejected("${m.id}: duplicate setting key")
    m.settings.forEach { s ->
        if (s.type in setOf(SETTING_CHOICE, SETTING_TOGGLE) && s.title.isNullOrBlank()) throw ExtensionRejected("${m.id}: setting ${s.key} needs a title")
        if (s.type == SETTING_CHOICE && s.options.isEmpty()) throw ExtensionRejected("${m.id}: choice ${s.key} lists no options")
        if (s.type == SETTING_CHOICE && s.default != null && s.options.none { it.value == s.default }) throw ExtensionRejected("${m.id}: choice ${s.key} default is not an option")
    }
    m.strings.keys.forEach { if (!LANGUAGE_TAG.matches(it)) throw ExtensionRejected("${m.id}: bad language tag in strings: $it") }
}

private val SOURCE_ID = Regex("[a-z][a-z0-9-]{0,31}")

/** The capabilities of source [sourceId]: its own set, or the manifest's when it has none, is unknown or [sourceId] is null. */
public fun Manifest.capabilitiesOf(sourceId: String?): Set<Capability> = sources.firstOrNull { it.id == sourceId }?.capabilities?.takeIf { it.isNotEmpty() } ?: capabilities

/** The comment orders of source [sourceId] (API 1.21.0): its own list, or the manifest's; the default first, unknown ids dropped. Empty: no switch. */
public fun Manifest.commentSortsOf(sourceId: String?): List<CommentSort> = (sources.firstOrNull { it.id == sourceId }?.commentSorts ?: commentSorts).mapNotNull(CommentSort::of).distinct()

public fun Manifest.defaultSource(): String? = sources.firstOrNull()?.id

private val SETTING_KEY = Regex("[a-z][a-zA-Z0-9]{0,31}")
private val LANGUAGE_TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")
