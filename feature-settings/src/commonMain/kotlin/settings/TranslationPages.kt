package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_no_limit
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_no_limit_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_allowed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_another
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_blocked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_characters
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_clear_ask
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_clear_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_clear_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_clear_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_days
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_device
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first_original
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_first_target
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_follow
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_history_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_history_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_idle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_limited
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_limits
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_longest
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_metered_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_metered_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_metered_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_network
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_never
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_only_asked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_own_choice
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_requests
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_same
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_same_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_sent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_sources
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_sources_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_telegram
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_text_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_text_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_today
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedInteger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_DEFAULT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_MANUAL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sourceAiPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListFilterField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberInstalledExtensions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_usage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_telegram
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The pages the AI category opens in place. */
@Composable
internal fun TranslationPage(model: SettingsModel, page: String, back: () -> Unit) {
    val models = LocalTranslationModels.current
    val focus = LocalSettingFocus.current
    val open = LocalOpenPage.current
    // why: a page opened from the one a search hit opened leads back to it, and from there to the results
    val hit = if (page.endsWith(InPlace.AI_HIT)) InPlace.AI_HIT else ""
    val leave = {
        back()
        if (hit.isNotEmpty()) focus.toResults()
    }
    val onDevice = { open.value = InPlace.AI + AiPage.DEVICE.name + hit }
    when (AiPage.entries.first { it.name == page.removePrefix(InPlace.AI).removeSuffix(InPlace.AI_HIT) }) {
        AiPage.PROVIDER -> TranslationProviderScreen(models.provider(), leave, onDevice)
        AiPage.FIRST_PROVIDER -> TranslationProviderScreen(models.provider(), leave, onDevice, first = true)
        AiPage.DEVICE -> DeviceTranslationScreen(models.device()) { open.value = InPlace.AI + AiPage.PROVIDER.name + hit }
        AiPage.FIRST_DEVICE -> DeviceTranslationScreen(models.device(), leave)
        AiPage.OPTIONS -> SubPage(stringResource(CoreRes.string.ai_what), leave) { TranslationOptions(model) { open.value = InPlace.AI + AiPage.SOURCES.name + hit } }
        AiPage.SOURCES -> SubPage(stringResource(SettingsRes.string.ai_panel_sources), { open.value = InPlace.AI + AiPage.OPTIONS.name + hit }) { SourceChoices(model) }
        AiPage.LANGUAGES -> SubPage(stringResource(CoreRes.string.ai_languages), leave) { TitlesLanguageSection(model, SettingsSection.TITLES) }
        AiPage.USAGE -> SubPage(stringResource(CoreRes.string.ai_usage), leave) { TranslationLimits(model, rememberHubState()) }
        AiPage.PRIVACY -> SubPage(stringResource(CoreRes.string.ai_privacy), leave) { TranslationPrivacy(models.hub()) }
    }
}

@Composable
private fun rememberHubState(): TranslationHubState {
    val state by LocalTranslationModels.current.hub().state.collectAsStateWithLifecycle()
    return state ?: TranslationHubState()
}

/** What to translate: the modes of titles and descriptions, then the sources with a choice of their own. */
@Composable
private fun TranslationOptions(model: SettingsModel, onSources: () -> Unit) {
    val target = rememberTargetLanguage(model.prefs)
    SettingsGroup {
        SettingRow(
            stringResource(SettingsRes.string.ai_panel_first),
            if (target == null) stringResource(SettingsRes.string.ai_panel_first_original) else stringResource(SettingsRes.string.ai_panel_first_target, target),
            leading = { Icon(Icons.Outlined.Check, null) },
        )
    }
    BoxWithConstraints {
        val wide = maxWidth >= WIDE
        SettingsGroup {
            ModeRow(Setting.aiTitles, model.prefs, wide)
            ModeRow(Setting.aiDescriptions, model.prefs, wide)
        }
    }
    val sources = rememberSourceModes(model).orEmpty()
    if (sources.isEmpty() && !model.hasTelegram) return
    val (own, following) = sources.partition { it.mode.value != AI_FOR_SOURCE_DEFAULT }
    SectionHeader(stringResource(SettingsRes.string.ai_panel_own_choice), GroupInset)
    SettingsGroup {
        own.forEach { key(it.id) { SourceModeRow(it, SettingsRes.string.ai_panel_same) } }
        if (model.hasTelegram) SettingRow(stringResource(CoreRes.string.settings_section_telegram), stringResource(SettingsRes.string.ai_panel_telegram), enabled = false)
        if (sources.isNotEmpty()) NavRow(stringResource(SettingsRes.string.ai_panel_another), pluralStringResource(SettingsRes.plurals.ai_panel_follow, following.size, following.size), onSources)
    }
}

/** A mode as one segmented choice: at the end of the row when it is [wide], else under it. */
@Composable
private fun ModeRow(setting: Setting, prefs: PrefStore, wide: Boolean) {
    val mode = rememberPref(prefs, setting.prefOf<String>())
    if (wide) {
        SettingRow(setting) { ModeButtons(mode, Modifier.width(MODES_WIDTH)) }
    } else {
        SettingRow(setting, supporting = { ModeButtons(mode, Modifier.fillMaxWidth().padding(top = Spacing.sm)) })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModeButtons(mode: PrefState<String>, modifier: Modifier) = Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    AI_MODES.forEachIndexed { i, (value, label) ->
        ToggleButton(
            mode.value == value,
            { mode.set(value) },
            Modifier.weight(1f).semantics { role = Role.RadioButton },
            shapes = when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                AI_MODES.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            },
            colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            contentPadding = PaddingValues(Spacing.sm),
        ) { Text(stringResource(label), textAlign = TextAlign.Center) }
    }
}

/** What AI does with the text of the extension [id]. */
private class SourceMode(val id: String, val name: String, val mode: PrefState<String>)

/** Each installed extension by name; null until they are read. */
@Composable
private fun rememberSourceModes(model: SettingsModel): List<SourceMode>? = rememberInstalledExtensions(model)
    ?.sortedBy { it.name.lowercase() }
    ?.map { key(it.id) { SourceMode(it.id, it.name, rememberPref(model.prefs, sourceAiPref(it.id))) } }

/** The choice of one source; [same] names the one that follows the app. */
@Composable
private fun SourceModeRow(source: SourceMode, same: StringResource) = ChoiceRow(
    source.name,
    hint = null,
    options = listOf(
        AI_FOR_SOURCE_DEFAULT to stringResource(same),
        AI_FOR_SOURCE_MANUAL to stringResource(SettingsRes.string.ai_panel_only_asked),
        AI_FOR_SOURCE_NEVER to stringResource(SettingsRes.string.ai_panel_never),
    ),
    selected = source.mode.value,
    onPick = source.mode::set,
)

/** Every source with its choice, and a filter over them. */
@Composable
private fun SourceChoices(model: SettingsModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val sources = rememberSourceModes(model).orEmpty()
    SettingsGroup {
        ListFilterField(query, { query = it }, stringResource(SettingsRes.string.ai_panel_sources_search), Modifier.testTag("ai-sources-filter"))
        sources.filter { it.name.contains(query.trim(), ignoreCase = true) }.forEach { key(it.id) { SourceModeRow(it, SettingsRes.string.ai_panel_same_all) } }
    }
}

/** Usage and limits: the requests of today, what limits them, and those of the last 30 days. */
@Composable
private fun TranslationLimits(model: SettingsModel, state: TranslationHubState) {
    if (state.inUse?.device == null || state.today > 0) UsageToday(model.prefs, state.today)
    if (state.inUse?.device != null) {
        Box(Modifier.padding(horizontal = GroupInset, vertical = Spacing.sm)) { ProviderNotice(Icons.Outlined.PhoneAndroid, stringResource(SettingsRes.string.ai_device_no_limit), stringResource(SettingsRes.string.ai_device_no_limit_text)) }
    }
    SectionHeader(stringResource(SettingsRes.string.ai_panel_limits), GroupInset)
    SettingsGroup {
        ChoiceRow(Setting.aiDailyLimit, model.prefs, DAILY_LIMITS.map { it to wholeNumber(it) })
        ChoiceRow(Setting.aiMaxLength, model.prefs, LENGTHS.map { it to stringResource(SettingsRes.string.ai_panel_characters, wholeNumber(it)) }) { stringResource(SettingsRes.string.ai_panel_longest, wholeNumber(it)) }
        ChoiceRow(
            Setting.aiMetered,
            model.prefs,
            listOf("auto" to SettingsRes.string.ai_panel_metered_auto, "manual" to SettingsRes.string.ai_panel_metered_manual, "off" to SettingsRes.string.ai_panel_metered_off).map { (value, label) -> value to stringResource(label) },
        )
    }
    if (state.usage.isEmpty()) return
    SectionHeader(stringResource(SettingsRes.string.ai_panel_days), GroupInset)
    SettingsGroup {
        state.usage.forEach { SettingRow(it.provider, pluralStringResource(SettingsRes.plurals.ai_panel_requests, it.requests, localizedInteger(it.requests), state.modelName(it))) }
    }
}

/** The model of [usage] as its provider names it, while that is saved with this model. */
private fun TranslationHubState.modelName(usage: ProviderUsage): String = providers.firstOrNull { it.id == usage.providerId && it.model == usage.model }?.modelName ?: usage.model

@Composable
private fun UsageToday(prefs: PrefStore, today: Int) {
    val limit = rememberPref(prefs, AiDailyLimitPref)
    SettingsGroup {
        Column(Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.lg).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(localizedInteger(today), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(SettingsRes.string.ai_panel_today, wholeNumber(limit.value)), Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // why: the numbers over it say the same to a screen reader
            LinearProgressIndicator({ limit.value.toIntOrNull()?.takeIf { it > 0 }?.let { (today.toFloat() / it).coerceAtMost(1f) } ?: 0f }, Modifier.fillMaxWidth().clearAndSetSemantics {})
            Text(stringResource(SettingsRes.string.ai_panel_limited), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Privacy and saved text: who gets the text, with the consent of each outside service, and what this device keeps. */
@Composable
private fun TranslationPrivacy(vm: TranslationHubViewModel) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    val state = loaded ?: return
    if (state.providers.isNotEmpty()) {
        SectionHeader(stringResource(SettingsRes.string.ai_panel_route), GroupInset)
        SettingsGroup { state.providers.forEach { key(it.id) { RouteRow(it) { allowed -> vm.allow(it.id, allowed) } } } }
    }
    Text(stringResource(SettingsRes.string.ai_panel_sent), Modifier.padding(horizontal = TileInset, vertical = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SectionHeader(stringResource(SettingsRes.string.ai_panel_device), GroupInset)
    SettingsGroup {
        val count = state.history.count
        HistoryRow(if (count == 0) stringResource(SettingsRes.string.ai_panel_history_none) else pluralStringResource(SettingsRes.plurals.ai_panel_history_count, count, count))
        val bytes = state.history.savedBytes
        SettingRow(stringResource(SettingsRes.string.ai_panel_text), if (bytes == 0L) stringResource(SettingsRes.string.ai_panel_text_none) else stringResource(SettingsRes.string.ai_panel_text_hint, textSize(bytes)))
        ClearSavedText(enabled = bytes > 0, vm::clearSavedText)
    }
}

/** Where the text of one [provider] goes; an outside service has the switch of its consent, which asks before it gives it. */
@Composable
private fun RouteRow(provider: SavedProvider, onAllow: (Boolean) -> Unit) {
    val icon = @Composable { ProviderIcon(provider) }
    if (provider.device != null) return SettingRow(translatorName(provider.id, provider.name), stringResource(SettingsRes.string.ai_device_route), leading = icon)
    if (!provider.external) return SettingRow(provider.name, stringResource(SettingsRes.string.ai_panel_network), leading = icon)
    var asking by remember { mutableStateOf(false) }
    val since = provider.allowedAtMillis
    val hint = if (since == null) {
        stringResource(SettingsRes.string.ai_panel_blocked, provider.host)
    } else {
        val allowed = stringResource(SettingsRes.string.ai_panel_allowed, localizedDate(dayOf(since), TextLength.MEDIUM))
        if (provider.inUse) allowed else stringResource(SettingsRes.string.ai_panel_idle, allowed)
    }
    SwitchRow(provider.name, hint, checked = since != null, leading = icon) { if (it) asking = true else onAllow(false) }
    if (asking) {
        ConsentDialog(
            provider.host,
            onAllow = {
                asking = false
                onAllow(true)
            },
            onRefuse = { asking = false },
            onDismiss = { asking = false },
        )
    }
}

@Composable
private fun ClearSavedText(enabled: Boolean, onClear: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(SettingsRes.string.ai_panel_clear),
        stringResource(SettingsRes.string.ai_panel_clear_hint),
        onClick = { asking = true },
        enabled = enabled,
        // why: a disabled row takes Material's own colour
        titleColor = if (enabled) MaterialTheme.colorScheme.error else Color.Unspecified,
    )
    if (asking) {
        ConfirmDialog(
            stringResource(SettingsRes.string.ai_panel_clear_ask),
            stringResource(SettingsRes.string.ai_panel_clear_do),
            onConfirm = onClear,
            onDismiss = { asking = false },
            text = stringResource(SettingsRes.string.ai_panel_clear_body),
            destructive = true,
        )
    }
}

private val DAILY_LIMITS = listOf("10", "50", "100", "200", "500", "1000")
private val LENGTHS = listOf("500", "1000", "2000", "4000", "8000")

/** From this width on the modes stand beside their title. */
private val WIDE = 560.dp
private val MODES_WIDTH = 340.dp
