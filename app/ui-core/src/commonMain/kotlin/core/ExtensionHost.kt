package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_manual_origin
import org.jetbrains.compose.resources.stringResource

fun host(url: String) = url.substringAfter("://").substringBefore('/')

@Composable
fun origin(ext: InstalledExtension): String = if (ext.isLocal) stringResource(CoreRes.string.ext_manual_origin) else host(ext.repoUrl)
