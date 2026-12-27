package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Consent stays on this device. Turning it off preserves provider settings and saved translations. */
public val AiEnabledPref: Pref<Boolean> = boolPref("device.translation.enabled", PrefScope.DEVICE, false)

public val AiTitlesPref: Pref<String> = stringPref("device.translation.titles", PrefScope.DEVICE, "auto")
public val AiDescriptionsPref: Pref<String> = stringPref("device.translation.descriptions", PrefScope.DEVICE, "manual")

public val AiDailyLimitPref: Pref<String> = stringPref("device.translation.limit", PrefScope.DEVICE, "200")
public val AiLengthPref: Pref<String> = stringPref("device.translation.length", PrefScope.DEVICE, "2000")
public val AiUsagePref: Pref<String> = stringPref("device.translation.usage", PrefScope.DEVICE)

private fun localDay(): String = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()

public fun translationCount(value: String, day: String = localDay()): Int = value.removePrefix("$day/").takeIf { value.startsWith("$day/") }?.toIntOrNull() ?: 0

/** Reserve before dispatch, including failed attempts. Cache hits never reach the provider. */
internal suspend fun PrefStore.reserveTranslation(length: Int, day: String = localDay()): Boolean = atOnce {
    val limit = prefValue(AiDailyLimitPref).toIntOrNull() ?: return@atOnce false
    val longest = prefValue(AiLengthPref).toIntOrNull() ?: return@atOnce false
    val count = translationCount(prefValue(AiUsagePref), day)
    if (length > longest || count >= limit) return@atOnce false
    set(AiUsagePref, "$day/${count + 1}")
    true
}
