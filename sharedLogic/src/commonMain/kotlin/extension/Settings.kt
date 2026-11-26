package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest

// why: the pace suits this device's network, so it is a device.* key that backups and sync skip; the extension's own settings travel
public fun rateLimitKey(extensionId: String): String = "device.ext.$extensionId.rateLimit"
public fun extensionSettingKey(extensionId: String, key: String): String = "ext.$extensionId.setting.$key"

public fun rateLimitPref(extensionId: String): Pref<RateLimit> =
    Pref(rateLimitKey(extensionId), PrefScope.DEVICE, RateLimit.Auto, RateLimit::encode) { RateLimit.parse(it) }

public fun extensionSettingPref(extensionId: String, key: String): Pref<String?> = optionalStringPref(extensionSettingKey(extensionId, key), PrefScope.SYNCED)

/** Whether the player shows [extensionId]'s comments below the video (on by default). */
public fun commentsPref(extensionId: String): Pref<Boolean> = boolPref("ext.$extensionId.comments", PrefScope.SYNCED, true)

public suspend fun Library.rateLimitOf(extensionId: String): RateLimit = prefValue(rateLimitPref(extensionId))

public suspend fun Library.extensionSettings(m: Manifest): Map<String, String> =
    m.settings.mapNotNull { s -> db.settings().get(extensionSettingKey(m.id, s.key))?.let { s.key to it } }.toMap()

