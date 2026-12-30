package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_no_limit
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_bad_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_blocked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_external
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_history_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_history_on
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_history_today
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_mode_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_mode_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_mode_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_no_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_nowhere
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_permission
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_read
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_read_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_silent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_state
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_unable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentLanguageFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedInteger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.providerHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** The modes of titles and descriptions, from nothing to everything. */
internal val AI_MODES: List<Pair<String, StringResource>> = listOf("off" to SettingsRes.string.ai_panel_off, "manual" to SettingsRes.string.ai_panel_manual, "auto" to SettingsRes.string.ai_panel_auto)

/** [sentence] with the modes of titles and descriptions in it. */
@Composable
internal fun modesLabel(prefs: PrefStore, sentence: StringResource): String {
    val titles = rememberPref(prefs, AiTitlesPref)
    val descriptions = rememberPref(prefs, AiDescriptionsPref)
    return stringResource(sentence, modeWord(titles.value), modeWord(descriptions.value))
}

@Composable
private fun modeWord(mode: String): String = stringResource(
    when (mode) {
        "auto" -> SettingsRes.string.ai_panel_mode_auto
        "manual" -> SettingsRes.string.ai_panel_mode_manual
        else -> SettingsRes.string.ai_panel_mode_off
    },
)

/** The language AI translates to; null where texts in other languages stay in the original. */
@Composable
internal fun rememberTargetLanguage(prefs: PrefStore): String? {
    val other = rememberPref(prefs, OtherLanguagesPref)
    val legacy = rememberPref(prefs, TitlesLanguagePref)
    val rule = otherLanguagesRule(other.value, legacy.value)
    return if (rule == ORIGINAL_TEXT) null else languageName(contentLanguageFor(rule, Locale.current.toLanguageTag()))
}

@Composable
internal fun languagesLabel(prefs: PrefStore): String {
    val kept = rememberPref(prefs, KeptLanguagesPref)
    val read = keptLanguagesFor(kept.value, Locale.current.toLanguageTag()).joinToString { languageName(it) }
    val target = rememberTargetLanguage(prefs)
    return if (target == null) stringResource(SettingsRes.string.ai_panel_read_original, read) else stringResource(SettingsRes.string.ai_panel_read, read, target)
}

/** The model of [provider] and how it stands, or the model alone while it was never asked; of this device, what it translates to. */
@Composable
internal fun providerLabel(provider: SavedProvider): String {
    provider.device?.let { device ->
        val standing = if (device.files == DeviceFiles.READY) languageName(device.target) else providerStanding(provider).text
        return stringResource(SettingsRes.string.ai_panel_state, provider.modelName, standing)
    }
    val health = provider.health
    val state = when {
        provider.key?.saved == false -> SettingsRes.string.ai_panel_no_key

        !provider.ready -> SettingsRes.string.ai_panel_permission

        health == null -> return provider.modelName

        else -> when (health.problem) {
            null -> SettingsRes.string.ai_panel_connected
            ProviderProblem.KEY_REJECTED -> SettingsRes.string.ai_panel_bad_key
            ProviderProblem.UNREACHABLE -> SettingsRes.string.ai_panel_silent
            else -> SettingsRes.string.ai_panel_unable
        }
    }
    return stringResource(SettingsRes.string.ai_panel_state, provider.modelName, stringResource(state))
}

@Composable
internal fun historyLabel(history: HistorySummary): String {
    val last = history.lastAtMillis
    if (history.count == 0 || last == null) return stringResource(SettingsRes.string.ai_panel_history_none)
    val day = dayOf(last)
    if (day == dayOf(Clock.System.now().toEpochMilliseconds())) return pluralStringResource(SettingsRes.plurals.ai_panel_history_today, history.count, history.count)
    return pluralStringResource(SettingsRes.plurals.ai_panel_history_on, history.count, history.count, localizedDate(day, TextLength.MEDIUM))
}

internal fun dayOf(millis: Long) = localDateOf(millis, systemTimeZone())

@Composable
internal fun usageLabel(prefs: PrefStore, state: TranslationHubState): String {
    val limit = rememberPref(prefs, AiDailyLimitPref)
    return if (state.inUse?.device != null) stringResource(SettingsRes.string.ai_device_no_limit) else stringResource(SettingsRes.string.ai_panel_count, localizedInteger(state.today), wholeNumber(limit.value))
}

internal fun wholeNumber(stored: String): String = stored.toIntOrNull()?.let(::localizedInteger) ?: stored

/** Where the text of [provider] goes now, and, on a wide window, how much text is saved. */
@Composable
internal fun privacyLabel(provider: SavedProvider?, savedBytes: Long): String {
    val route = when {
        provider == null -> stringResource(SettingsRes.string.ai_panel_nowhere)
        provider.device != null -> stringResource(SettingsRes.string.ai_device_route)
        !provider.external -> stringResource(SettingsRes.string.ai_panel_local)
        else -> stringResource(if (provider.allowedAtMillis == null) SettingsRes.string.ai_panel_blocked else SettingsRes.string.ai_panel_external, provider.host)
    }
    return if (savedBytes == 0L || LocalCompactWindow.current) route else stringResource(SettingsRes.string.ai_panel_saved, route, textSize(savedBytes))
}

/** Where an outside service is; its name where the address has no host. */
internal val SavedProvider.host: String get() = providerHost(baseUrl) ?: name

internal fun textSize(bytes: Long): String = if (bytes >= MB) localized("%.1f MB", bytes / MB.toDouble()) else localized("%.0f KB", (bytes / KB).coerceAtLeast(1.0))

private const val MB = 1_000_000L
private const val KB = 1_000.0
