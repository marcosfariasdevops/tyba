package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_all_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_all_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_all_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_each
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_names
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_nobody
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_nobody_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_when
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_who
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_choose_who_when
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_test
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_test_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_tested
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_tested_minutes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_testing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_untested
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_manual
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_panel_state
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_MODE_AUTO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_MODE_OFF
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeedState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OptionTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentShapes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** The words for a [TranslatedField]: its row on What to translate, whose title is the kind of text wherever it is named. */
internal val TranslatedField.setting: Setting
    get() = when (this) {
        TranslatedField.TITLE -> Setting.aiTitles
        TranslatedField.DESCRIPTION -> Setting.aiDescriptions
        TranslatedField.COMMENT -> Setting.aiComments
        TranslatedField.SUBTITLE -> Setting.aiSubtitles
    }

/** Who translates [field]; null for nobody. */
internal fun List<SavedProvider>.translatorOf(field: TranslatedField): SavedProvider? = firstOrNull { field in it.translates }

/** What to translate: one choice for every kind of text at once, and one for each. */
@Composable
internal fun TranslationChoices(prefs: PrefStore, vm: TranslationHubViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<TranslatedField?>(null) }
    var everything by rememberSaveable { mutableStateOf(false) }
    val now = state ?: return
    val providers = now.providers
    SettingsGroup { NavRow(stringResource(SettingsRes.string.ai_choose_all), stringResource(SettingsRes.string.ai_choose_all_hint)) { everything = true } }
    SectionHeader(stringResource(SettingsRes.string.ai_choose_each), GroupInset)
    SettingsGroup {
        TranslatedField.entries.forEach { field -> key(field) { NavRow(field.setting, choiceLabel(prefs, field, providers.translatorOf(field))) { open = field } } }
    }
    open?.let { field -> KindDialog(prefs, now, field, vm.actionsFor(listOf(field))) { open = null } }
    if (everything) {
        EverythingDialog(stringResource(SettingsRes.string.ai_choose_all), prefs, providers, { everything = false }) {
            everything = false
            vm.actionsFor(TranslatedField.entries).choose(it)
        }
    }
}

/** Who translates [field] and when, over the screen that asks, such as the player for its subtitles. */
@Composable
fun KindOfTextScreen(field: TranslatedField, onDismiss: () -> Unit, vm: TranslationHubViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    state?.let { KindDialog(koinInject(), it, field, vm.actionsFor(listOf(field)), onDismiss) }
}

/**
 * Who translates and when, on a page outside Settings: a row that says it of the [providers], null while they are read, and opens the one choice for every kind of text, which also
 * turns AI on. [onChoose] gets the provider's id, whether texts are translated as they show, and whether the person let text go to it just now.
 */
@Composable
fun TranslatorRow(prefs: PrefStore, providers: List<SavedProvider>?, modifier: Modifier = Modifier, onChoose: (id: String?, automatic: Boolean, allow: Boolean) -> Unit) {
    val enabled = rememberPref(prefs, AiEnabledPref)
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(SettingsRes.string.ai_choose_who_when)
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        NavRow(title, providers?.let { if (enabled.value) whoAndWhen(prefs, it) else stringResource(SettingsRes.string.ai_panel_off) }) { open = true }
    }
    if (open && providers != null) {
        EverythingDialog(title, prefs, providers, { open = false }) {
            open = false
            enabled.set(true)
            onChoose(it.provider?.id, it.automatic, it.allowed)
        }
    }
}

/** What the person picked: who translates, null for nobody, and when. [allowed] says that they let text go to this outside service just now. */
private class Choice(val provider: SavedProvider?, val automatic: Boolean, val allowed: Boolean = false)

/** What a dialog asks for: a choice for its kinds of text, and a test of this device. */
private class ChoiceActions(val choose: (Choice) -> Unit, val test: () -> Unit)

private fun TranslationHubViewModel.actionsFor(fields: Collection<TranslatedField>) = ChoiceActions({ choose(it.provider?.id, fields, it.automatic, allow = it.allowed) }, ::testDevice)

/** Who translates [field] and when, or that nobody does. */
@Composable
private fun choiceLabel(prefs: PrefStore, field: TranslatedField, provider: SavedProvider?): String {
    val mode = rememberPref(prefs, field.mode)
    if (provider == null) return stringResource(SettingsRes.string.ai_panel_off)
    return stringResource(SettingsRes.string.ai_panel_state, translatorName(provider.id, provider.name), whenLabel(mode.value == AI_MODE_AUTO))
}

@Composable
private fun whenLabel(automatic: Boolean): String = stringResource(if (automatic) SettingsRes.string.ai_panel_auto else SettingsRes.string.ai_panel_manual)

/** Who translates one kind of text and when; a press takes effect at once. */
@Composable
private fun KindDialog(prefs: PrefStore, state: TranslationHubState, field: TranslatedField, actions: ChoiceActions, onDismiss: () -> Unit) {
    val providers = state.providers
    val speed = state.speed
    val mode = rememberPref(prefs, field.mode)
    // why: while nobody translates, the stored mode says only that, and the person may still go back to what it was
    var automatic by rememberSaveable { mutableStateOf(if (mode.value == AI_MODE_OFF) field.startsAutomatic else mode.value == AI_MODE_AUTO) }
    val chosen = providers.translatorOf(field)
    ChoiceDialog(stringResource(field.setting.title), onDismiss) {
        val here = when (field) {
            TranslatedField.TITLE -> stringResource(SettingsRes.string.ai_choose_names)
            TranslatedField.SUBTITLE -> speedHint(speed)
            TranslatedField.DESCRIPTION, TranslatedField.COMMENT -> stringResource(SettingsRes.string.ai_device_route)
        }
        ProviderChoices(providers, chosen, here, nobody = true) { provider, allowed -> actions.choose(Choice(provider, automatic, allowed)) }
        WhenChoice(automatic, enabled = chosen != null) {
            automatic = it
            actions.choose(Choice(chosen, it))
        }
        if (field == TranslatedField.SUBTITLE && speed.episode == null && providers.any { it.device?.files == DeviceFiles.READY }) TestDevice(speed.runs, actions.test)
    }
}

/** What to expect of this device for subtitles, which take it longer than any other text: what a test of it said. */
@Composable
private fun speedHint(speed: DeviceSpeedState): String {
    val episode = speed.episode
    return when {
        speed.runs -> stringResource(SettingsRes.string.ai_device_testing)
        speed.failed -> stringResource(SettingsRes.string.ai_device_test_failed)
        episode == null -> stringResource(SettingsRes.string.ai_device_untested)
        episode < MINUTES_FROM -> stringResource(SettingsRes.string.ai_device_tested, roundedSeconds(episode))
        else -> stringResource(SettingsRes.string.ai_device_tested_minutes, episode.toDouble(DurationUnit.MINUTES).roundToInt())
    }
}

/** From here on a time is said in minutes. */
private val MINUTES_FROM = 90.seconds

// why: the time changes with what else the device does, so more than a few seconds are said in fives
private fun roundedSeconds(time: Duration): Int = time.toDouble(DurationUnit.SECONDS).let { if (it < 10) it.roundToInt().coerceAtLeast(1) else (it / 5).roundToInt() * 5 }

@Composable
private fun TestDevice(runs: Boolean, onTest: () -> Unit) {
    val label = stringResource(if (runs) SettingsRes.string.ai_device_testing else SettingsRes.string.ai_device_test)
    FilledTonalButton(onTest, Modifier.fillMaxWidth().padding(top = Spacing.lg).testTag("ai-test-device").semantics { liveRegion = LiveRegionMode.Polite }, enabled = !runs) {
        if (runs) CircularProgressIndicator(Modifier.size(ButtonDefaults.IconSize), strokeWidth = 2.dp) else Icon(Icons.Default.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
        Text(label, Modifier.padding(start = ButtonDefaults.IconSpacing))
    }
}

/** One choice for every kind of text, which starts from the first kind that has a provider and takes effect with its button. */
@Composable
private fun EverythingDialog(title: String, prefs: PrefStore, providers: List<SavedProvider>, onDismiss: () -> Unit, onApply: (Choice) -> Unit) {
    val first = TranslatedField.entries.firstOrNull { providers.translatorOf(it) != null }
    val mode = rememberPref(prefs, (first ?: TranslatedField.entries.first()).mode)
    // why: one whose permission was taken back asks for it again before more goes to it
    var picked by rememberSaveable { mutableStateOf(first?.let { providers.translatorOf(it) }?.takeUnless { it.waits }?.id) }
    var allowed by rememberSaveable { mutableStateOf(false) }
    var automatic by rememberSaveable { mutableStateOf(mode.value == AI_MODE_AUTO) }
    val provider = providers.firstOrNull { it.id == picked }
    ChoiceDialog(title, onDismiss) {
        ProviderChoices(providers, provider, stringResource(SettingsRes.string.ai_device_route), nobody = false) { pick, consent ->
            picked = pick?.id
            allowed = consent
        }
        WhenChoice(automatic, enabled = true) { automatic = it }
        Text(stringResource(SettingsRes.string.ai_choose_all_note), Modifier.padding(vertical = Spacing.lg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ provider?.let { onApply(Choice(it, automatic, allowed)) } }, Modifier.fillMaxWidth(), enabled = provider != null) { Text(stringResource(SettingsRes.string.ai_choose_all_do)) }
    }
}

/** Whether it is an outside service that text may not go to yet. */
private val SavedProvider.waits: Boolean get() = external && allowedAtMillis == null

@Composable
private fun ChoiceDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = AdaptiveDialog(onDismiss, fullSheet = true, tag = "ai-choose") { padding ->
    Column(padding.verticalScroll(rememberScrollState())) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/**
 * The [providers] to choose from, [device] being what to expect of this one, and with [nobody] the way to have none. An outside service without the person's permission
 * asks for it first, and [onPick] says whether it was given.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProviderChoices(providers: List<SavedProvider>, chosen: SavedProvider?, device: String, nobody: Boolean, onPick: (SavedProvider?, allowed: Boolean) -> Unit) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val count = providers.size + if (nobody) 1 else 0
    SectionHeader(stringResource(SettingsRes.string.ai_choose_who), inset = 0.dp)
    Column(Modifier.selectableGroup().padding(top = Spacing.xs), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        providers.forEachIndexed { i, provider ->
            key(provider.id) {
                OptionTile(translatorName(provider.id, provider.name), choiceHint(provider, device), provider.id == chosen?.id, segmentShapes(i, count), "ai-choose-${provider.id}") {
                    if (provider.waits) asking = provider.id else onPick(provider, false)
                }
            }
        }
        if (nobody) OptionTile(stringResource(SettingsRes.string.ai_choose_nobody), stringResource(SettingsRes.string.ai_choose_nobody_hint), chosen == null, segmentShapes(count - 1, count), "ai-choose-nobody") { onPick(null, false) }
    }
    providers.firstOrNull { it.id == asking }?.let { provider ->
        val close = { asking = null }
        ConsentDialog(
            provider.host,
            onAllow = {
                close()
                onPick(provider, true)
            },
            onRefuse = close,
            onDismiss = close,
        )
    }
}

/** What keeps [provider] from translating, else what to expect of it: [device] of this one, where a server is, and that a service is an outside one. */
@Composable
private fun choiceHint(provider: SavedProvider, device: String): String {
    val standing = providerStanding(provider)
    return when {
        standing.wrong || provider.external -> standing.text
        provider.device == null -> providerSummary(provider)
        provider.device?.files == DeviceFiles.READY -> device
        else -> standing.text
    }
}

/** Whether a text is translated as it shows or on demand, as one connected choice. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WhenChoice(automatic: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    SectionHeader(stringResource(SettingsRes.string.ai_choose_when), inset = 0.dp)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOf(true, false).forEach { value ->
            ToggleButton(
                automatic == value,
                { onChange(value) },
                Modifier.weight(1f).semantics { role = Role.RadioButton },
                enabled = enabled,
                shapes = if (value) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                contentPadding = PaddingValues(Spacing.sm),
            ) { Text(whenLabel(value), textAlign = TextAlign.Center) }
        }
    }
}
