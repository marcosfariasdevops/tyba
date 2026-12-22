package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_scope_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_scope_synced
import org.jetbrains.compose.resources.stringResource

/** Says whether what it stands beside stays on this device or syncs (docs/ui.md). */
@Composable
fun ScopeLabel(scope: PrefScope, modifier: Modifier = Modifier) = Text(
    stringResource(
        when (scope) {
            PrefScope.DEVICE -> CoreRes.string.settings_scope_device
            PrefScope.SYNCED -> CoreRes.string.settings_scope_synced
        },
    ),
    modifier,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The [ScopeLabel] of [section] as a line over its rows, where they have no header to carry it: a page of its own, or the only section of a category. */
@Composable
fun SectionScopeLine(section: SettingsSection) {
    Setting.scopeOf(section)?.let { ScopeLabel(it, Modifier.padding(horizontal = GroupInset + Spacing.gutter, vertical = Spacing.xs)) }
}
