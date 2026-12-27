package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_activity
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_add_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_entry
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_external
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_languages
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_languages_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_limited
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_provider
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_usage
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_what
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiLengthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiUsagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_saved_text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_source_first
import org.jetbrains.compose.resources.stringResource

internal val LocalTranslationSettings = staticCompositionLocalOf<@Composable () -> TranslationSettingsViewModel> { error("Missing translation settings") }

internal enum class AiPage { HOME, OPTIONS, PROVIDER, HISTORY, USAGE, PRIVACY, LANGUAGES }

private fun aiPageOf(target: String?): AiPage? = when (target) {
    Setting.aiUse.id, Setting.aiSourceFirst.id -> AiPage.HOME
    Setting.aiTitles.id, Setting.aiDescriptions.id -> AiPage.OPTIONS
    Setting.aiDailyLimit.id, Setting.aiLength.id -> AiPage.USAGE
    Setting.aiSavedText.id -> AiPage.PRIVACY
    else -> null
}

@Composable
internal fun TranslationLink(model: SettingsModel) {
    val open = LocalOpenPage.current
    val focus = LocalSettingFocus.current
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    // why: a search hit on an AI row opens the AI page that holds it
    DisposableEffect(focus.target) {
        val page = aiPageOf(focus.target)
        if (page != null && open.value == null) open.value = InPlace.AI + page.name
        onDispose {}
    }
    NavRow(stringResource(SettingsRes.string.ai_panel_entry), stringResource(if (enabled.value) SettingsRes.string.ai_panel_title else SettingsRes.string.ai_panel_off)) {
        open.value = InPlace.AI + AiPage.HOME.name
    }
}

@Composable
internal fun TranslationSettings(model: SettingsModel, page: String, exit: () -> Unit) {
    val vm = LocalTranslationSettings.current()
    val open = LocalOpenPage.current
    val show = { next: AiPage -> open.value = InPlace.AI + next.name }
    val back = { show(AiPage.HOME) }
    when (AiPage.entries.find { it.name == page.removePrefix(InPlace.AI) }) {
        AiPage.HISTORY -> TranslationHistoryScreen(vm, back)

        AiPage.PROVIDER -> TranslationProviderScreen(vm, back)

        AiPage.OPTIONS -> SubPage(stringResource(SettingsRes.string.ai_panel_what), back) { TranslationModes(model) }

        AiPage.LANGUAGES -> SubPage(stringResource(SettingsRes.string.ai_panel_languages), back) { TitlesLanguageSection(model, SettingsSection.TITLES) }

        AiPage.USAGE -> SubPage(stringResource(SettingsRes.string.ai_panel_usage), back) { TranslationLimits(model) }

        AiPage.PRIVACY -> SubPage(stringResource(SettingsRes.string.ai_panel_privacy), back) {
            SettingsGroup { SettingRow(Setting.aiSavedText) }
        }

        AiPage.HOME, null -> SubPage(stringResource(SettingsRes.string.ai_panel_title), exit) { TranslationHome(model, vm, show) }
    }
}

@Composable
private fun TranslationHome(model: SettingsModel, vm: TranslationSettingsViewModel, show: (AiPage) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val endpoint = state.configuration?.endpoint
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    Surface(
        modifier = Modifier.padding(horizontal = GroupInset),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (enabled.value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        SwitchRow(Setting.aiUse, enabled.value, onChange = enabled::set)
    }
    if (enabled.value) {
        SectionHeader(stringResource(SettingsRes.string.ai_panel_translation), GroupInset)
        SettingsGroup {
            NavRow(stringResource(SettingsRes.string.ai_panel_what), stringResource(CoreRes.string.ai_source_first)) { show(AiPage.OPTIONS) }
            NavRow(stringResource(SettingsRes.string.ai_panel_languages), stringResource(SettingsRes.string.ai_panel_languages_hint)) { show(AiPage.LANGUAGES) }
        }
        SectionHeader(stringResource(SettingsRes.string.ai_panel_provider), GroupInset)
        SettingsGroup {
            NavRow(endpoint?.name?.takeIf { it.isNotBlank() } ?: stringResource(SettingsRes.string.ai_panel_add), endpoint?.model ?: stringResource(SettingsRes.string.ai_panel_add_hint)) { show(AiPage.PROVIDER) }
        }
    } else {
        SettingsGroup { SettingRow(Setting.aiSourceFirst) }
    }
    SectionHeader(stringResource(SettingsRes.string.ai_panel_activity), GroupInset)
    SettingsGroup {
        NavRow(stringResource(SettingsRes.string.ai_history_title), null) { show(AiPage.HISTORY) }
        NavRow(stringResource(SettingsRes.string.ai_panel_usage), usageLabel(model)) { show(AiPage.USAGE) }
        val route = when (endpoint?.allowExternal) {
            true -> SettingsRes.string.ai_panel_external
            false -> SettingsRes.string.ai_panel_local
            null -> CoreRes.string.ai_saved_text
        }
        NavRow(stringResource(SettingsRes.string.ai_panel_privacy), stringResource(route)) { show(AiPage.PRIVACY) }
    }
}

@Composable
private fun TranslationModes(model: SettingsModel) {
    val titles = rememberPref(model.prefs, AiTitlesPref)
    val descriptions = rememberPref(model.prefs, AiDescriptionsPref)
    val modes = listOf("auto" to stringResource(SettingsRes.string.ai_panel_auto), "manual" to stringResource(SettingsRes.string.ai_panel_manual), "off" to stringResource(SettingsRes.string.ai_panel_off))
    SettingsGroup {
        SettingRow(Setting.aiSourceFirst)
        ChoiceRow(Setting.aiTitles, modes, titles.value, onPick = titles::set)
        ChoiceRow(Setting.aiDescriptions, modes, descriptions.value, onPick = descriptions::set)
    }
}

@Composable
private fun usageLabel(model: SettingsModel): String {
    val used = rememberPref(model.prefs, AiUsagePref)
    val limit = rememberPref(model.prefs, AiDailyLimitPref)
    return stringResource(SettingsRes.string.ai_panel_count, translationCount(used.value), limit.value)
}

@Composable
private fun TranslationLimits(model: SettingsModel) {
    val daily = rememberPref(model.prefs, AiDailyLimitPref)
    val length = rememberPref(model.prefs, AiLengthPref)
    SettingsGroup {
        SettingRow(usageLabel(model), stringResource(SettingsRes.string.ai_panel_limited))
        ChoiceRow(Setting.aiDailyLimit, listOf("10", "50", "100", "200", "500", "1000").map { it to it }, daily.value, onPick = daily::set)
        ChoiceRow(Setting.aiLength, listOf("500", "1000", "2000", "4000", "8000").map { it to it }, length.value, onPick = length::set)
    }
}
