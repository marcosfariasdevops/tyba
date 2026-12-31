package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_activity
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_choose
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_choose_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_consent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_consent_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_entry_modes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_kept
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_needs
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_original_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_pick
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_until
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_where
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_where_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_list
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_fields
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_on
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HoldLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The view models of the AI pages, each made when a page first asks for it. */
internal class TranslationModels(
    val provider: @Composable () -> TranslationProviderViewModel,
    val hub: @Composable () -> TranslationHubViewModel,
    val voice: @Composable () -> VoiceTypingViewModel,
    val device: @Composable () -> DeviceTranslationViewModel,
)

internal val LocalTranslationModels = staticCompositionLocalOf<TranslationModels> { error("Missing translation settings") }

/** The pages AI opens in place; [FIRST_PROVIDER] is [PROVIDER] on the form of the first one, of the kind the person picked, and [FIRST_DEVICE] is [DEVICE] as the first one. */
internal enum class AiPage { OPTIONS, SOURCES, PROVIDER, FIRST_PROVIDER, DEVICE, FIRST_DEVICE, USAGE, PRIVACY, LANGUAGES, VOICE }

/** Content & languages › Titles and descriptions: what AI does with them, on the row that opens its category. */
@Composable
internal fun TranslationLink(model: SettingsModel, open: () -> Unit) {
    val state by LocalTranslationModels.current.hub().state.collectAsStateWithLifecycle()
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    val hint = when {
        !enabled.value -> stringResource(SettingsRes.string.ai_panel_off)
        state?.providers?.isEmpty() == true -> stringResource(SettingsRes.string.ai_panel_needs)
        else -> stringResource(SettingsRes.string.ai_panel_entry_modes, modesLabel(model.prefs, state?.providers))
    }
    NavRow(Setting.aiEntry, hint, open)
}

/** Settings › Artificial intelligence (docs/ui.md): what translates, then what writes down speech, which needs none of it. */
@Composable
internal fun AiSection(model: SettingsModel) {
    TranslationSection(model)
    VoiceSection(model)
}

/** Opens the page of voice typing, whether AI is on or not; nothing where this device cannot write down speech. */
@Composable
private fun VoiceSection(model: SettingsModel) {
    val available by LocalTranslationModels.current.voice().available.collectAsStateWithLifecycle()
    HoldLanding(available == null)
    if (available != true) return
    val on = rememberPref(model.prefs, VoiceTypingPref)
    val show = rememberOpenPage()
    SectionHeader(stringResource(SettingsRes.string.voice_fields), inset = GroupInset)
    SettingsGroup { NavRow(Setting.voiceTyping, stringResource(if (on.value) SettingsRes.string.voice_on else CoreRes.string.common_off)) { show(AiPage.VOICE) } }
}

/** The switch, and under it what AI does while it is off, where to start while there is no provider, or its pages. */
@Composable
private fun TranslationSection(model: SettingsModel) {
    val state by LocalTranslationModels.current.hub().state.collectAsStateWithLifecycle()
    val enabled = rememberPref(model.prefs, AiEnabledPref)
    OpenHitPage(options = enabled.value && state?.providers?.isNotEmpty() == true)
    UseAi(enabled)
    HoldLanding(state == null)
    val loaded = state ?: return
    when {
        !enabled.value -> {
            AiExplained()
            KeptHistory(loaded.history)
        }

        loaded.providers.isEmpty() -> {
            FirstProvider()
            SectionHeader(stringResource(SettingsRes.string.ai_panel_until), inset = GroupInset)
            TranslationRows(model, loaded.providers)
            KeptHistory(loaded.history)
        }

        else -> {
            SectionHeader(stringResource(SettingsRes.string.ai_panel_translation), inset = GroupInset)
            TranslationRows(model, loaded.providers)
            SectionHeader(stringResource(SettingsRes.string.ai_provider_list), inset = GroupInset)
            SettingsGroup { ProviderRows(loaded.translating) }
            SectionHeader(stringResource(SettingsRes.string.ai_panel_activity), inset = GroupInset)
            ActivityRows(model, loaded)
        }
    }
}

/** Opens the page in place that holds the row a search hit names; with [options], also the one that says who translates what. */
@Composable
private fun OpenHitPage(options: Boolean) {
    val open = LocalOpenPage.current
    val focus = LocalSettingFocus.current
    DisposableEffect(focus.target, options) {
        val holder = when (focus.target) {
            Setting.aiTitles, Setting.aiDescriptions, Setting.aiComments, Setting.aiSubtitles -> AiPage.OPTIONS.takeIf { options }
            Setting.aiDailyLimit, Setting.aiMaxLength, Setting.aiMetered -> AiPage.USAGE
            else -> null
        }
        if (holder != null && open.value == null) open.value = InPlace.AI + holder.name + InPlace.AI_HIT
        onDispose {}
    }
}

/** What shows [page] in place of the category's page. */
@Composable
private fun rememberOpenPage(): (AiPage) -> Unit {
    val open = LocalOpenPage.current
    return remember(open) { { page -> open.value = InPlace.AI + page.name } }
}

@Composable
private fun UseAi(enabled: PrefState<Boolean>) = Surface(
    modifier = Modifier.padding(horizontal = GroupInset),
    shape = MaterialTheme.shapes.extraLarge,
    color = if (enabled.value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    SwitchRow(Setting.aiUse, enabled.value, onChange = enabled::set)
}

@Composable
private fun AiExplained() = Column(Modifier.padding(horizontal = GroupInset + Spacing.sm, vertical = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
    Explained(Icons.Outlined.Check, SettingsRes.string.ai_panel_first, SettingsRes.string.ai_panel_first_hint)
    Explained(Icons.Outlined.Dns, SettingsRes.string.ai_panel_choose, SettingsRes.string.ai_panel_choose_hint)
    Explained(Icons.Outlined.Lock, SettingsRes.string.ai_panel_consent, SettingsRes.string.ai_panel_consent_hint)
    Explained(Icons.Outlined.SwapHoriz, SettingsRes.string.ai_panel_original, SettingsRes.string.ai_panel_original_hint)
}

@Composable
private fun Explained(icon: ImageVector, title: StringResource, text: StringResource) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The history of a time when AI was on or had a provider, which stays until the person clears it. */
@Composable
private fun KeptHistory(history: HistorySummary) {
    if (history.count == 0) return
    SectionHeader(stringResource(SettingsRes.string.ai_panel_kept), inset = GroupInset)
    SettingsGroup { HistoryRow(historyLabel(history)) }
}

@Composable
internal fun HistoryRow(hint: String) {
    val nav = LocalShell.current.nav
    NavRow(Setting.aiHistory, hint) { nav.openTranslationHistory() }
}

@Composable
private fun FirstProvider() {
    val show = rememberOpenPage()
    val form: ProviderListActions = LocalTranslationModels.current.provider()
    Column(Modifier.padding(start = GroupInset, end = GroupInset, top = Spacing.xl, bottom = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(SettingsRes.string.ai_panel_where), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(SettingsRes.string.ai_panel_where_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    ProviderKinds({ show(AiPage.FIRST_DEVICE) }) { external ->
        form.add(external)
        show(AiPage.FIRST_PROVIDER)
    }
}

/** What is translated and to which language; the first waits for a provider while there is none of the [providers]. */
@Composable
private fun TranslationRows(model: SettingsModel, providers: List<SavedProvider>) {
    val show = rememberOpenPage()
    SettingsGroup {
        val modes = if (providers.isEmpty()) stringResource(SettingsRes.string.ai_panel_needs) else modesLabel(model.prefs, providers)
        SettingRow(Setting.aiWhat, modes, onClick = { show(AiPage.OPTIONS) }, enabled = providers.isNotEmpty()) { OpensIcon() }
        NavRow(Setting.aiLanguages, languagesLabel(model.prefs)) { show(AiPage.LANGUAGES) }
    }
}

/** Each provider that is [translating] with how it stands; all of them lead to the page of the providers. */
@Composable
private fun ProviderRows(translating: List<SavedProvider>) {
    val show = rememberOpenPage()
    val open = { show(AiPage.PROVIDER) }
    if (translating.isEmpty()) return NavRow(Setting.aiProvider, stringResource(SettingsRes.string.ai_panel_pick), open)
    translating.forEachIndexed { i, provider ->
        key(provider.id) {
            val name = translatorName(provider.id, provider.name)
            val icon = @Composable { ProviderIcon(provider) }
            // why: a search hit on the setting lands on one row
            if (i == 0) SettingRow(Setting.aiProvider, providerLabel(provider), onClick = open, leading = icon, title = name) { OpensIcon() } else NavRow(name, providerLabel(provider), icon, open)
        }
    }
}

@Composable
private fun ActivityRows(model: SettingsModel, state: TranslationHubState) {
    val show = rememberOpenPage()
    SettingsGroup {
        HistoryRow(historyLabel(state.history))
        NavRow(Setting.aiUsage, usageLabel(model.prefs, state)) { show(AiPage.USAGE) }
        NavRow(Setting.aiPrivacy, privacyLabel(state.asked, state.history.savedBytes)) { show(AiPage.PRIVACY) }
    }
}

/** What tells an outside service, a server of the person's own and this device apart. */
@Composable
internal fun ProviderIcon(provider: SavedProvider) = ProviderIcon(
    when {
        provider.device != null -> Icons.Outlined.PhoneAndroid
        provider.external -> Icons.Outlined.Cloud
        else -> Icons.Outlined.Dns
    },
)

@Composable
internal fun ProviderIcon(icon: ImageVector) = Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
