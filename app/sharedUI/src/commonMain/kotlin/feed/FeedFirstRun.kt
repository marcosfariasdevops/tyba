package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_follows_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_follows_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_import_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_install_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_search_explore
import org.jetbrains.compose.resources.stringResource

/** The Feed with nothing followed (docs/ui.md): with no source to follow from it offers extensions, else a search in Browse; either way the import of subscriptions. */
@Composable
internal fun FeedFirstRun(hasSources: Boolean) {
    val nav = LocalShell.current.nav
    val import = EmptyAction(stringResource(Res.string.empty_import_subscriptions)) { nav.openSettings(SettingsSection.TRANSFER) }
    if (hasSources) {
        EmptyState(
            Icons.Outlined.Subscriptions,
            stringResource(Res.string.empty_feed_no_follows_title),
            stringResource(Res.string.empty_feed_no_follows_body),
            EmptyAction(stringResource(Res.string.empty_search_explore), Icons.Default.Search, nav::showSearch),
            import,
        )
    } else {
        EmptyState(
            Icons.Outlined.Subscriptions,
            stringResource(Res.string.empty_feed_no_sources_title),
            stringResource(Res.string.empty_feed_no_sources_body),
            EmptyAction(stringResource(Res.string.empty_install_extensions), Icons.Default.Extension) { nav.openSettings(SettingsSection.AVAILABLE) },
            import,
        )
    }
}
