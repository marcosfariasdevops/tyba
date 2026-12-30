package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_kind
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_add_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_down_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_down_silent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_down_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_edit
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_intro
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_intro_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_list
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_outside
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_outside_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_own
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_own_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_retry
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_use
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.providerHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageBack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.translatorName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device
import org.jetbrains.compose.resources.stringResource

/** Settings › Artificial intelligence › Provider: the saved providers, or the form of the one that is open; [onDevice] opens the page of this device. The form of the [first] one goes [back] when it is left with none saved. */
@Composable
internal fun TranslationProviderScreen(vm: TranslationProviderViewModel, back: () -> Unit, onDevice: () -> Unit, first: Boolean = false) {
    val state by vm.state.collectAsStateWithLifecycle()
    val list: ProviderListActions = vm
    val leave by rememberUpdatedState(back)
    val actions: ProviderFormActions = remember(vm, first) {
        if (!first) return@remember vm
        object : ProviderFormActions by vm {
            override fun close() {
                vm.close()
                // why: the page that opened this form offers the same kinds as the empty list
                if (vm.state.value.saved.isEmpty()) leave()
            }
        }
    }
    val form = state.form
    val scroll = LocalPageScroll.current
    // why: the list and the form share the page's scroll, and each starts at its top
    LaunchedEffect(form == null) { scroll?.scrollTo(0) }
    if (form == null) ProviderList(state, list, back, onDevice) else ProviderFormPage(state, form, actions)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ProviderList(state: TranslationProviderState, actions: ProviderListActions, back: () -> Unit, onDevice: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<SavedProvider?>(null) }
    BackHandler { back() }
    Column {
        PageBack(back, stringResource(SettingsRes.string.ai_provider_list))
        if (state.loaded) {
            Column(Modifier.padding(horizontal = GroupInset), Arrangement.spacedBy(Spacing.lg)) {
                state.inUse?.let { Unavailable(it, state.retrying, actions) }
                Text(
                    stringResource(if (state.saved.isEmpty()) SettingsRes.string.ai_provider_intro_empty else SettingsRes.string.ai_provider_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.saved.isNotEmpty()) {
                    SavedProviders(state.saved, { if (it.device == null) actions.edit(it.id) else onDevice() }) { if (it.external && it.allowedAtMillis == null) asking = it else actions.use(it.id) }
                    AddButton { adding = true }
                }
            }
            // why: with none saved there is nothing to list, so the kinds are the page
            if (state.saved.isEmpty()) ProviderKinds(onDevice, actions::add)
        }
    }
    if (adding) {
        // why: with this device among them, its page is a tap on its tile
        val device = onDevice.takeIf { state.saved.none { it.device != null } }
        AddProviderDialog(
            { adding = false },
            device?.let {
                {
                    adding = false
                    it()
                }
            },
        ) { external ->
            adding = false
            actions.add(external)
        }
    }
    asking?.let { provider ->
        ConsentDialog(
            providerHost(provider.baseUrl).orEmpty(),
            onAllow = {
                asking = null
                actions.allowAndUse(provider.id)
            },
            onRefuse = { asking = null },
            onDismiss = { asking = null },
        )
    }
}

/** What shows over the list while the provider in use gives no translation. */
@Composable
private fun Unavailable(provider: SavedProvider, retrying: Boolean, actions: ProviderListActions) {
    val problem = provider.health?.problem ?: return
    ProviderNotice(
        Icons.Default.Warning,
        stringResource(if (problem == ProviderProblem.UNREACHABLE) SettingsRes.string.ai_provider_down_silent else SettingsRes.string.ai_provider_down_other, provider.name),
        stringResource(SettingsRes.string.ai_provider_down_text),
        NoticeTone.ERROR,
        busy = retrying,
    ) {
        NoticeAction(stringResource(SettingsRes.string.ai_provider_retry), enabled = !retrying, onClick = actions::retry)
        NoticeAction(stringResource(SettingsRes.string.ai_provider_edit)) { actions.edit(provider.id) }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) = BoxWithConstraints {
    val wide = paneSizeClass(maxWidth).atLeastMedium
    FilledTonalButton(onClick, if (wide) Modifier else Modifier.fillMaxWidth(), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(SettingsRes.string.ai_provider_add))
    }
}

/** One tile for each provider: its radio puts it in use, and the rest of the tile opens its form. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SavedProviders(saved: List<SavedProvider>, onOpen: (SavedProvider) -> Unit, onUse: (SavedProvider) -> Unit) = Column(Modifier.selectableGroup(), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
    val scheme = MaterialTheme.colorScheme
    saved.forEachIndexed { index, provider ->
        key(provider.id) {
            val name = translatorName(provider.id, provider.name)
            val use = stringResource(SettingsRes.string.ai_provider_use, name)
            val ink = if (provider.inUse) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            SegmentedListItem(
                { onOpen(provider) },
                segmentShapes(index, saved.size),
                Modifier.fillMaxWidth().testTag("ai-provider-${provider.id}"),
                leadingContent = { RadioButton(provider.inUse, { if (!provider.inUse) onUse(provider) }, Modifier.semantics { contentDescription = use }) },
                trailingContent = { OpensIcon() },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(providerSummary(provider), color = ink)
                        StandingLine(provider, ink)
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
                colors = ListItemDefaults.segmentedColors(
                    containerColor = if (provider.inUse) scheme.secondaryContainer else scheme.surfaceContainer,
                    contentColor = if (provider.inUse) scheme.onSecondaryContainer else scheme.onSurface,
                    trailingContentColor = ink,
                ),
            ) { Text(name, fontWeight = FontWeight.Medium) }
        }
    }
}

// why: Material gives a list of one its small corners, as if it had neighbours
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun segmentShapes(index: Int, count: Int) = if (count == 1) ListItemDefaults.shapes(shape = MaterialTheme.shapes.large) else ListItemDefaults.segmentedShapes(index, count)

/** Where the provider runs, its model and the name of its key; of this device, its model and what it translates to. */
private fun providerSummary(provider: SavedProvider): String {
    val device = provider.device
    val parts = if (device != null) listOf(provider.modelName, languageName(device.target)) else listOf(providerHost(provider.baseUrl).takeIf { !provider.external }, provider.modelName, provider.key?.alias)
    return parts.filterNotNull().joinToString(" · ")
}

@Composable
private fun StandingLine(provider: SavedProvider, ink: Color) {
    val standing = providerStanding(provider)
    val color = if (standing.wrong && !provider.inUse) MaterialTheme.colorScheme.error else ink
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(standing.icon, null, Modifier.size(StandingIcon), tint = color)
        Text(standing.text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

private val StandingIcon = 16.dp

@Composable
private fun AddProviderDialog(onDismiss: () -> Unit, onDevice: (() -> Unit)?, onPick: (external: Boolean) -> Unit) = AdaptiveDialog(onDismiss, fullSheet = true, tag = "ai-provider-add") { padding ->
    Column(padding.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.md)) {
        Text(stringResource(SettingsRes.string.ai_provider_add), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        // why: a group keeps the inset of a page, which the dialog's own padding already gives
        Box(Modifier.outset(GroupInset)) { ProviderKinds(onDevice, onPick) }
        Text(stringResource(SettingsRes.string.ai_provider_add_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The kinds of provider: this device where it can translate and [onDevice] opens its page, then the two that open the form of a new one. */
@Composable
internal fun ProviderKinds(onDevice: (() -> Unit)?, onPick: (external: Boolean) -> Unit) = SettingsGroup {
    val available by LocalTranslationModels.current.device().available.collectAsStateWithLifecycle()
    if (available && onDevice != null) NavRow(stringResource(CoreRes.string.ai_device), stringResource(SettingsRes.string.ai_device_kind), { ProviderIcon(Icons.Outlined.PhoneAndroid) }, onDevice)
    NavRow(stringResource(SettingsRes.string.ai_provider_own), stringResource(SettingsRes.string.ai_provider_own_hint), { ProviderIcon(Icons.Outlined.Dns) }, { onPick(false) })
    NavRow(stringResource(SettingsRes.string.ai_provider_outside), stringResource(SettingsRes.string.ai_provider_outside_hint), { ProviderIcon(Icons.Outlined.Cloud) }, { onPick(true) })
}

/** Lets the content reach [inset] past the padding around it on both sides. */
private fun Modifier.outset(inset: Dp): Modifier = layout { measurable, constraints ->
    val extra = inset.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
