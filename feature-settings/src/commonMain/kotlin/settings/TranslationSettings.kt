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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_activity
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_add_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_external
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_stored
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_translation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_languages_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_section
import org.jetbrains.compose.resources.stringResource

/** The view models of the AI pages, each made when a page first asks for it. */
internal class TranslationModels(
    val provider: @Composable () -> TranslationProviderViewModel,
    val history: @Composable () -> TranslationHistoryViewModel,
    val hub: @Composable () -> TranslationHubViewModel,
)

internal val LocalTranslationModels = staticCompositionLocalOf<TranslationModels> { error("Missing translation settings") }

internal enum class AiPage { OPTIONS, PROVIDER, HISTORY, USAGE, PRIVACY, LANGUAGES }

/** Content & languages › Titles and descriptions: the row that opens the AI page. */
@Composable
internal fun TranslationLink(model: SettingsModel, open: () -> Unit) {
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    NavRow(Setting.aiEntry, stringResource(if (enabled.value) CoreRes.string.ai_section else SettingsRes.string.ai_panel_off), open)
}

/** Content & languages › Artificial intelligence, a page of its own. */
@Composable
internal fun AiSection(model: SettingsModel) {
    val vm = LocalTranslationModels.current.hub()
    val open = LocalOpenPage.current
    val show = { next: AiPage -> open.value = InPlace.AI + next.name }
    val state by vm.state.collectAsStateWithLifecycle()
    val provider = state.inUse
    val nav = LocalShell.current.nav
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    val focus = LocalSettingFocus.current
    // why: a search hit on a row of one of the pages in place opens that page
    DisposableEffect(focus.target, enabled.value) {
        val holder = when (focus.target) {
            Setting.aiTitles, Setting.aiDescriptions -> AiPage.OPTIONS.takeIf { enabled.value }
            Setting.aiDailyLimit, Setting.aiMaxLength -> AiPage.USAGE
            else -> null
        }
        if (holder != null && open.value == null) open.value = InPlace.AI + holder.name + InPlace.AI_HIT
        onDispose {}
    }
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
            NavRow(Setting.aiWhat, stringResource(SettingsRes.string.ai_panel_first)) { show(AiPage.OPTIONS) }
            NavRow(Setting.aiLanguages, stringResource(CoreRes.string.ai_languages_hint)) { show(AiPage.LANGUAGES) }
        }
        SectionHeader(stringResource(CoreRes.string.ai_provider), GroupInset)
        SettingsGroup {
            val name = provider?.name ?: stringResource(SettingsRes.string.ai_panel_add)
            NavRow(Setting.aiProvider, "$name\n${provider?.modelName ?: stringResource(SettingsRes.string.ai_panel_add_hint)}") { show(AiPage.PROVIDER) }
        }
    } else {
        SourceFirstNote()
    }
    SectionHeader(stringResource(SettingsRes.string.ai_panel_activity), GroupInset)
    SettingsGroup {
        NavRow(Setting.aiHistory, null) { nav.openTranslationHistory() }
        NavRow(Setting.aiUsage, usageLabel(model)) { show(AiPage.USAGE) }
        val route = when (provider?.external) {
            true -> SettingsRes.string.ai_panel_external
            false -> SettingsRes.string.ai_panel_local
            null -> SettingsRes.string.ai_panel_stored
        }
        NavRow(Setting.aiPrivacy, stringResource(route)) { show(AiPage.PRIVACY) }
    }
}
