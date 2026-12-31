package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_high_contrast_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_dark
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_light
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_system
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSystemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.themeColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The narrowest a card gets before the four of them take two rows. */
private val CARD_MIN = 120.dp

/** A theme to pick: its preview's [scheme] on [surface], and the [setting] a search hit on it lands on, when it has one of its own. */
private class ThemeOption(val tag: String, val label: String, val scheme: ColorScheme, val surface: Color, val selected: Boolean, val setting: Setting? = null, val onPick: () -> Unit)

/** Appearance & accessibility › Theme: a preview of each mode and of high contrast, in the colours it gives the app, to pick one from. */
@Composable
fun ThemePicker(model: SettingsModel) {
    val mode = rememberPref(model.prefs, ThemeModePref)
    val contrast = rememberPref(model.prefs, HighContrastPref)
    val palette = rememberPref(model.prefs, ThemePalettePref).value
    val system = LocalSystemTheme.current
    // why: high contrast overrides the correction, so another theme's preview takes it as if high contrast were off
    val sight = LocalAccessibility.current.copy(highContrast = false)
    val schemes = remember(palette, system, sight) {
        ThemeMode.entries.associateWith { m -> themeColors(palette, m, system).let { sight.matrix?.let(it::corrected) ?: it } }
    }
    val options = ThemeMode.entries.map { m ->
        val scheme = schemes.getValue(m)
        // why: System shows as light or as dark, so a grey sets its preview apart from the one it would repeat
        val surface = if (m == ThemeMode.SYSTEM) scheme.surfaceContainerHighest else scheme.surface
        ThemeOption(m.name, stringResource(m.label), scheme, surface, !contrast.value && mode.value == m) {
            mode.set(m)
            contrast.set(false)
        }
    } + ThemeOption("HIGH_CONTRAST", stringResource(Setting.a11yHighContrast.title), TybaHighContrast, TybaHighContrast.surface, contrast.value, Setting.a11yHighContrast) { contrast.set(true) }
    val name = stringResource(Setting.appearanceMode.title)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).landsOn(Setting.appearanceMode)) {
        val perRow = if (maxWidth < CARD_MIN * options.size + Spacing.lg * (options.size - 1)) options.size / 2 else options.size
        Column(Modifier.selectableGroup().semantics { contentDescription = name }.testTag("theme-mode"), Arrangement.spacedBy(Spacing.lg)) {
            options.chunked(perRow).forEach { row ->
                // why: a name that takes two lines at a large text size makes its whole row taller
                Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(Spacing.lg)) { row.forEach { ThemeCard(it, Modifier.weight(1f).fillMaxHeight()) } }
            }
        }
    }
    Text(
        stringResource(SettingsRes.string.appearance_high_contrast_note),
        Modifier.padding(horizontal = GroupInset, vertical = Spacing.xs),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val ThemeMode.label: StringResource
    get() = when (this) {
        ThemeMode.SYSTEM -> SettingsRes.string.appearance_mode_system
        ThemeMode.LIGHT -> SettingsRes.string.appearance_mode_light
        ThemeMode.DARK -> SettingsRes.string.appearance_mode_dark
    }

@Composable
private fun ThemeCard(option: ThemeOption, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Column(
        // why: the two containers are too close to tell the picked card by its colour alone, so it has an outline too
        modifier.clip(shape).then(option.setting?.let { Modifier.landsOn(it) } ?: Modifier)
            .background(if (option.selected) colors.secondaryContainer else colors.surfaceContainer)
            .then(if (option.selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .selectable(option.selected, role = Role.RadioButton, onClick = option.onPick)
            .testTag("theme-${option.tag}").padding(Spacing.md),
        Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(option.surface).padding(Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
            Box(Modifier.size(56.dp, 12.dp).background(option.scheme.primary, CircleShape))
            Box(Modifier.size(96.dp, 8.dp).background(option.scheme.outline, CircleShape))
            Spacer(Modifier.height(Spacing.md))
        }
        Text(
            option.label,
            Modifier.fillMaxWidth(),
            color = if (option.selected) colors.onSecondaryContainer else colors.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
