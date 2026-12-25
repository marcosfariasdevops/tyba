package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.local_source_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_rss
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrent_source_name
import org.jetbrains.compose.resources.stringResource

@Composable
fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String = sourceName(source, extensions, stringResource(CoreRes.string.source_rss), missing, stringResource(CoreRes.string.local_source_name), stringResource(CoreRes.string.torrent_source_name))
