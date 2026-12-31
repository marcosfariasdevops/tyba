package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_animations_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_animations_on
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_animations_system
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_double
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_hc_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_intensity_light
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_intensity_medium
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_intensity_strong
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_mac_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_os_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_os_on
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_os_on_any
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_os_open
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_scope_app
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_scope_whole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Animations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.correctionMatrix
import io.gitlab.marcosfariasdev.tyba.sharedui.core.isMacOs
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberOpenSystemColorCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemColorCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wholeAppOffered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_cc
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_cc_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

@Composable
private fun animationLabels() = listOf(
    Animations.SYSTEM to stringResource(SettingsRes.string.a11y_animations_system),
    Animations.ON to stringResource(SettingsRes.string.a11y_animations_on),
    Animations.OFF to stringResource(SettingsRes.string.a11y_animations_off),
)

/** Appearance & accessibility › Language and accessibility: the app's language, motion, colour correction and, on the desktop, the way to the keyboard shortcuts ([onSection]). */
@Composable
fun AccessibilitySettings(model: SettingsModel, shown: SettingsSection?, onSection: (SettingsSection) -> Unit = {}) {
    val contrast = rememberPref(model.prefs, HighContrastPref)
    val os = systemColorCorrection(model.ioDispatcher)
    val openSystem = rememberOpenSystemColorCorrection()
    Section(SettingsSection.ACCESSIBILITY, shown) {
        AppLanguageRow(model)
        ChoiceRow(Setting.a11yAnimations, model.prefs, animationLabels())
        ColorCorrectionRows(model, os, isMacOs(), contrast.value, openSystem)
        if (LocalDesktop.current) SectionPageRow(model, SettingsSection.SHORTCUTS, onSection)
    }
}

private fun OsCorrectionType.asCorrection(): CorrectionType = when (this) {
    OsCorrectionType.PROTANOPIA -> CorrectionType.PROTANOPIA
    OsCorrectionType.DEUTERANOPIA -> CorrectionType.DEUTERANOPIA
    OsCorrectionType.TRITANOPIA -> CorrectionType.TRITANOPIA
}

@Composable
fun ColorCorrectionRows(model: SettingsModel, os: OsCorrection, mac: Boolean, highContrast: Boolean, openSystem: () -> Boolean) {
    val type = rememberPref(model.prefs, ColorCorrectionPref)
    val intensity = rememberPref(model.prefs, ColorCorrectionIntensityPref)
    var picking by remember { mutableStateOf(false) }
    Box(Modifier.testTag("cc-type")) {
        SettingRow(Setting.a11yCcCc, correctionLabel(type.value), onClick = { picking = true }) { OpensIcon() }
    }
    if (picking) {
        CorrectionDialog(type.value, intensity.value, { picking = false }) {
            picking = false
            type.set(it)
        }
    }
    if (type.value != CorrectionType.OFF) {
        Box(Modifier.testTag("cc-intensity")) {
            ChoiceRow(
                Setting.a11yCcIntensity,
                model.prefs,
                listOf(
                    CorrectionIntensity.LIGHT to stringResource(SettingsRes.string.a11y_cc_intensity_light),
                    CorrectionIntensity.MEDIUM to stringResource(SettingsRes.string.a11y_cc_intensity_medium),
                    CorrectionIntensity.STRONG to stringResource(SettingsRes.string.a11y_cc_intensity_strong),
                ),
            )
        }
    }
    if (os.wholeAppOffered()) {
        Box(Modifier.testTag("cc-scope")) {
            ChoiceRow(
                Setting.a11yCcScope,
                model.prefs,
                listOf(
                    CorrectionScope.APP_COLORS to stringResource(SettingsRes.string.a11y_cc_scope_app),
                    CorrectionScope.WHOLE_APP to stringResource(SettingsRes.string.a11y_cc_scope_whole),
                ),
            )
        }
    }
    if (mac && os != OsCorrection.Loading) Box(Modifier.testTag("cc-mac-note")) { SettingNote(stringResource(SettingsRes.string.a11y_cc_mac_note)) }
    if (os is OsCorrection.Known) {
        val on = os.type?.let { stringResource(SettingsRes.string.a11y_cc_os_on, correctionLabel(it.asCorrection())) } ?: stringResource(SettingsRes.string.a11y_cc_os_on_any)
        Box(Modifier.testTag("cc-os")) {
            SettingRow(if (os.on) on else stringResource(SettingsRes.string.a11y_cc_os_off)) {
                OutlinedButton({ val _ = openSystem() }) { Text(stringResource(SettingsRes.string.a11y_cc_os_open)) }
            }
        }
        if (os.on && type.value != CorrectionType.OFF) Box(Modifier.testTag("cc-double")) { SettingNote(stringResource(SettingsRes.string.a11y_cc_double)) }
    }
    if (highContrast && type.value != CorrectionType.OFF) Box(Modifier.testTag("cc-hc-note")) { SettingNote(stringResource(SettingsRes.string.a11y_cc_hc_note)) }
}

@Composable
private fun CorrectionDialog(selected: CorrectionType, intensity: CorrectionIntensity, onDismiss: () -> Unit, onPick: (CorrectionType) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreRes.string.a11y_cc_cc), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(CoreRes.string.a11y_cc_cc_hint), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    CorrectionType.entries.forEach { t ->
                        Row(
                            Modifier.testTag("cc-option-${t.name}").fillMaxWidth().clip(MaterialTheme.shapes.small)
                                .selectable(t == selected, role = Role.RadioButton) { onPick(t) }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(t == selected, null)
                            if (t != CorrectionType.OFF) {
                                val matrix = remember(t, intensity) { correctionMatrix(t, intensity) }
                                ColorPlate(t, matrix, Modifier.padding(start = Spacing.md).size(96.dp))
                            }
                            Text(correctionLabel(t), Modifier.padding(start = Spacing.lg), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
