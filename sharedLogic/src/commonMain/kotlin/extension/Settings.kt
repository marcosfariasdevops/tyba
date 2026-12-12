package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SECRET
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue

// why: the pace suits this device's network, so it is a device.* key that backups and sync skip; the extension's own settings travel
public fun rateLimitKey(extensionId: String): String = "device.ext.$extensionId.rateLimit"
public fun extensionSettingKey(extensionId: String, key: String): String = "ext.$extensionId.setting.$key"

public fun extensionSecretKey(extensionId: String, key: String): String = "${DEVICE_PREFIX}ext.$extensionId.secret.$key"

private val SECRET_KEY = Regex("device\\.ext\\.[a-z0-9][a-z0-9.-]{0,63}\\.secret\\.[a-z][a-zA-Z0-9]{0,31}")

/** Whether [key] is an extension's `secret` setting key (ADR 0003); these belong to the Secrets backup section. */
public fun isExtensionSecretKey(key: String): Boolean = SECRET_KEY.matches(key)

public fun rateLimitPref(extensionId: String): Pref<RateLimit> = Pref(rateLimitKey(extensionId), PrefScope.DEVICE, RateLimit.Auto, RateLimit::encode) { RateLimit.parse(it) }

// why: a secret must not sync or reach a plain backup, so it is a device.* key that only the encrypted Secrets section carries (ADRs 0008, 0003)
public fun extensionSecretPref(extensionId: String, key: String): Pref<String?> = optionalStringPref(extensionSecretKey(extensionId, key), PrefScope.DEVICE)

public fun extensionSettingPref(extensionId: String, key: String): Pref<String?> = optionalStringPref(extensionSettingKey(extensionId, key), PrefScope.SYNCED)

/** Whether the player shows [extensionId]'s comments below the video (on by default). */
public fun commentsPref(extensionId: String): Pref<Boolean> = boolPref("ext.$extensionId.comments", PrefScope.SYNCED, true)

public suspend fun Library.rateLimitOf(extensionId: String): RateLimit = prefValue(rateLimitPref(extensionId))

public suspend fun Library.extensionSettings(m: Manifest): Map<String, String> = m.settings.mapNotNull { s -> db.settings().get(if (s.type == SETTING_SECRET) extensionSecretKey(m.id, s.key) else extensionSettingKey(m.id, s.key))?.let { s.key to it } }.toMap()

/** Whether [manifest] declares a `server` setting whose key is missing or blank in [settings]. */
public fun hasUnsetServerSetting(manifest: Manifest, settings: Map<String, String>): Boolean = manifest.settings.any { it.type == SETTING_SERVER && settings[extensionSettingKey(manifest.id, it.key)].isNullOrBlank() }

/** Extracts the extension id from an extension setting or secret key, or null for any other preference key. */
internal fun extensionIdFromSettingKey(key: String): String? = when {
    key.startsWith("ext.") && ".setting." in key -> key.removePrefix("ext.").substringBefore(".setting.").ifEmpty { null }
    key.startsWith("${DEVICE_PREFIX}ext.") && ".secret." in key -> key.removePrefix("${DEVICE_PREFIX}ext.").substringBefore(".secret.").ifEmpty { null }
    else -> null
}
