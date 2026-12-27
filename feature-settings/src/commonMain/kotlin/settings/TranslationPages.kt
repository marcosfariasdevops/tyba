package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_limited
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_stored
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_stored_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiUsagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_usage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import org.jetbrains.compose.resources.stringResource

/** The pages the AI page opens in place. */
@Composable
internal fun TranslationPage(model: SettingsModel, page: String, back: () -> Unit) {
    val models = LocalTranslationModels.current
    val focus = LocalSettingFocus.current
    val leave = {
        back()
        if (page.endsWith(InPlace.AI_HIT)) focus.toResults()
    }
    when (AiPage.entries.first { it.name == page.removePrefix(InPlace.AI).removeSuffix(InPlace.AI_HIT) }) {
        AiPage.HISTORY -> TranslationHistoryScreen(models.history(), back)

        AiPage.PROVIDER -> TranslationProviderScreen(models.provider(), leave)

        AiPage.OPTIONS -> SubPage(stringResource(CoreRes.string.ai_what), leave) { TranslationModes(model) }

        AiPage.LANGUAGES -> SubPage(stringResource(CoreRes.string.ai_languages), leave) { TitlesLanguageSection(model, SettingsSection.TITLES) }

        AiPage.USAGE -> SubPage(stringResource(CoreRes.string.ai_usage), leave) { TranslationLimits(model) }

        AiPage.PRIVACY -> SubPage(stringResource(CoreRes.string.ai_privacy), leave) {
            SettingsGroup { SettingRow(stringResource(SettingsRes.string.ai_panel_stored), stringResource(SettingsRes.string.ai_panel_stored_hint)) }
        }
    }
}

@Composable
internal fun SourceFirstNote() = SettingsGroup { SettingRow(stringResource(SettingsRes.string.ai_panel_first), stringResource(SettingsRes.string.ai_panel_first_hint)) }

@Composable
private fun TranslationModes(model: SettingsModel) {
    val modes = listOf("auto" to stringResource(SettingsRes.string.ai_panel_auto), "manual" to stringResource(SettingsRes.string.ai_panel_manual), "off" to stringResource(SettingsRes.string.ai_panel_off))
    SettingsGroup {
        SettingRow(stringResource(SettingsRes.string.ai_panel_first), stringResource(SettingsRes.string.ai_panel_first_hint))
        ChoiceRow(Setting.aiTitles, model.prefs, modes)
        ChoiceRow(Setting.aiDescriptions, model.prefs, modes)
    }
}

@Composable
internal fun usageLabel(model: SettingsModel): String {
    val used = rememberPref(model.prefs, AiUsagePref)
    val limit = rememberPref(model.prefs, AiDailyLimitPref)
    return stringResource(SettingsRes.string.ai_panel_count, translationCount(used.value), limit.value)
}

@Composable
private fun TranslationLimits(model: SettingsModel) {
    SettingsGroup {
        SettingRow(usageLabel(model), stringResource(SettingsRes.string.ai_panel_limited))
        ChoiceRow(Setting.aiDailyLimit, model.prefs, listOf("10", "50", "100", "200", "500", "1000").map { it to it })
        ChoiceRow(Setting.aiMaxLength, model.prefs, listOf("500", "1000", "2000", "4000", "8000").map { it to it })
    }
}
