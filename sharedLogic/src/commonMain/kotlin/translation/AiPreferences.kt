package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.isSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Consent stays on this device. Turning it off preserves provider settings and saved translations. */
public val AiEnabledPref: Pref<Boolean> = boolPref("device.translation.enabled", PrefScope.DEVICE, false)

/** A kind of text is translated as it shows. */
public const val AI_MODE_AUTO: String = "auto"

/** Only what the person asks for is translated. */
public const val AI_MODE_MANUAL: String = "manual"

/** Nobody translates it. */
public const val AI_MODE_OFF: String = "off"

/** When titles are translated ([TranslatedField.mode]). */
public val AiTitlesPref: Pref<String> = stringPref("device.translation.titles", PrefScope.DEVICE, AI_MODE_AUTO)

/** When descriptions are translated ([TranslatedField.mode]). */
public val AiDescriptionsPref: Pref<String> = stringPref("device.translation.descriptions", PrefScope.DEVICE, AI_MODE_MANUAL)

/** When comments are translated ([TranslatedField.mode]). */
public val AiCommentsPref: Pref<String> = stringPref("device.translation.comments", PrefScope.DEVICE, AI_MODE_OFF)

/** When subtitles are translated ([TranslatedField.mode]). */
public val AiSubtitlesPref: Pref<String> = stringPref("device.translation.subtitles", PrefScope.DEVICE, AI_MODE_OFF)

public val AiDailyLimitPref: Pref<String> = stringPref("device.translation.limit", PrefScope.DEVICE, "200")

/** The longest text that is translated on its own, in characters; a longer one waits for the person to ask. */
public val AiLengthPref: Pref<String> = stringPref("device.translation.length", PrefScope.DEVICE, "2000")

/** What automatic translation does on a metered connection, in the words of [AiTitlesPref]: "auto" as on any other, "manual" only what the person asks for, "off" nothing. */
public val AiMeteredPref: Pref<String> = stringPref("device.translation.metered", PrefScope.DEVICE, "manual")
public val AiUsagePref: Pref<String> = stringPref("device.translation.usage", PrefScope.DEVICE)

/** The saved providers as JSON, without a key in it ([TranslationProviders]). */
internal val TranslationProvidersPref: Pref<String> = stringPref("device.translation.providers", PrefScope.DEVICE)

/**
 * The one provider that translated everything before each kind of text had its own ([TranslatedField.provider]). While it holds an id, that is the provider of every kind; the
 * first choice made since moves it to each of them ([setTranslator]) and empties it. Nothing writes an id here any more.
 */
internal val TranslationInUsePref: Pref<String> = stringPref("device.translation.inUse", PrefScope.DEVICE)

/** The key of the provider [id], a secret setting. */
internal fun translationKeyPref(id: String): Pref<String> = stringPref("device.translation.key.$id", PrefScope.DEVICE).also { require(isSecretKey(it.key)) { "A key under this id would not be sealed" } }

/** How the last requests to the provider [id] went ([ProviderHealth]), as JSON. */
internal fun translationHealthPref(id: String): Pref<String> = stringPref("device.translation.health.$id", PrefScope.DEVICE)

/** Follow the app-wide mode of each field. */
public const val AI_FOR_SOURCE_DEFAULT: String = ""

/** Translate only what the person asks for. */
public const val AI_FOR_SOURCE_MANUAL: String = "manual"

/** Send nothing of this source to a model. */
public const val AI_FOR_SOURCE_NEVER: String = "off"

/** What AI does with the text of one extension: [AI_FOR_SOURCE_DEFAULT], [AI_FOR_SOURCE_MANUAL] or [AI_FOR_SOURCE_NEVER]. */
public fun sourceAiPref(extensionId: String): Pref<String> = stringPref("device.translation.source.$extensionId", PrefScope.DEVICE, AI_FOR_SOURCE_DEFAULT)

/** The day of [millis] where the device is. */
internal fun dayOf(millis: Long): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(systemTimeZone()).date

private fun localDay(): String = dayOf(Clock.System.now().toEpochMilliseconds()).toString()

public fun translationCount(value: String, day: String = localDay()): Int = value.removePrefix("$day/").takeIf { value.startsWith("$day/") }?.toIntOrNull() ?: 0

/** Reserve before dispatch, including failed attempts. Cache hits never reach the provider. */
internal suspend fun PrefStore.reserveTranslation(day: String = localDay()): Boolean = atOnce {
    val limit = prefValue(AiDailyLimitPref).toIntOrNull() ?: return@atOnce false
    val count = translationCount(prefValue(AiUsagePref), day)
    if (count >= limit) return@atOnce false
    set(AiUsagePref, "$day/${count + 1}")
    true
}
