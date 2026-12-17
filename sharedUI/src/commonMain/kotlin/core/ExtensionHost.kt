package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_origin
import org.jetbrains.compose.resources.stringResource

internal fun host(url: String) = url.substringAfter("://").substringBefore('/')

@Composable
internal fun origin(ext: InstalledExtension): String = if (ext.isLocal) stringResource(Res.string.ext_manual_origin) else host(ext.repoUrl)
