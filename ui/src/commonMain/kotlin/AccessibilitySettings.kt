package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Animations
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.animations
import io.gitlab.marcosfariasdev.tyba.core.library.highContrast
import io.gitlab.marcosfariasdev.tyba.core.library.setAnimations
import io.gitlab.marcosfariasdev.tyba.core.library.setHighContrast
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
private fun animationLabels() = listOf(
    Animations.SYSTEM to stringResource(Res.string.a11y_animations_system),
    Animations.ON to stringResource(Res.string.a11y_animations_on),
    Animations.OFF to stringResource(Res.string.a11y_animations_off),
)

@Composable
internal fun AccessibilitySettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    val contrast by remember { library.highContrast() }.collectAsState(false)
    val animations by remember { library.animations() }.collectAsState(Animations.SYSTEM)
    Section(SettingsSection.ACCESSIBILITY, shown) {
        SwitchRow(stringResource(Res.string.a11y_high_contrast), stringResource(Res.string.a11y_high_contrast_hint), contrast) {
            scope.launch { library.setHighContrast(it) }
        }
        ChoiceRow(stringResource(Res.string.a11y_animations), stringResource(Res.string.a11y_animations_hint), animationLabels(), animations) {
            scope.launch { library.setAnimations(it) }
        }
    }
}
