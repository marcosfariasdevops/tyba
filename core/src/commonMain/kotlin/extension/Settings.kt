package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest

// why: the pace suits this device's network, so it is a device.* key that backups and sync skip; the extension's own settings travel
public fun rateLimitKey(extensionId: String): String = "device.ext.$extensionId.rateLimit"
public fun extensionSettingKey(extensionId: String, key: String): String = "ext.$extensionId.setting.$key"

public suspend fun Library.rateLimitOf(extensionId: String): RateLimit = RateLimit.parse(db.settings().get(rateLimitKey(extensionId)))

public suspend fun Library.setRateLimit(extensionId: String, limit: RateLimit) {
    if (limit == RateLimit.Auto) db.settings().delete(rateLimitKey(extensionId))
    else db.settings().put(Setting(rateLimitKey(extensionId), limit.encode()))
}

public suspend fun Library.extensionSettings(m: Manifest): Map<String, String> =
    m.settings.mapNotNull { s -> db.settings().get(extensionSettingKey(m.id, s.key))?.let { s.key to it } }.toMap()

public suspend fun Library.setExtensionSetting(extensionId: String, key: String, value: String?) {
    val k = extensionSettingKey(extensionId, key)
    if (value == null) db.settings().delete(k) else db.settings().put(Setting(k, value))
}
