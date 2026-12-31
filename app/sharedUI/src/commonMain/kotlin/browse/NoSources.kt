package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_install_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_sources_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_sources_title
import org.jetbrains.compose.resources.stringResource

/** Browse with no extension installed (docs/ui.md): the official repo's extensions, or another repo. */
@Composable
internal fun NoSources() {
    val nav = LocalShell.current.nav
    EmptyState(
        Icons.Default.Explore,
        stringResource(Res.string.empty_sources_title),
        stringResource(Res.string.empty_sources_body),
        EmptyAction(stringResource(Res.string.empty_install_extensions), Icons.Default.Extension) { nav.openSettings(SettingsSection.AVAILABLE) },
        EmptyAction(stringResource(Res.string.empty_add_repo)) { nav.openSettings(SettingsSection.REPOS) },
    )
}
