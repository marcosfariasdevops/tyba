package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_source_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_rss
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String = sourceName(source, extensions, stringResource(Res.string.source_rss), missing, stringResource(Res.string.local_source_name))
