package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ExtensionOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.origin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_from_origin
import org.jetbrains.compose.resources.stringResource

/** The origin's name when it has one: a blank name (or no origin) shows nothing. */
internal fun ExtensionOrigin?.shownName(): String? = this?.name?.takeIf { it.isNotBlank() }

/** The origin's link when it is a web address; anything else (`javascript:`, `file:`) is shown unlinked. */
internal fun ExtensionOrigin?.webUrl(): String? = this?.url?.takeIf { isWebUrl(it) }

/** "From <name>" on an extension's page, a link when the origin has a web url. */
@Composable
internal fun OriginBadge(origin: ExtensionOrigin?, modifier: Modifier = Modifier) {
    val name = origin.shownName() ?: return
    val url = origin.webUrl()
    val text = stringResource(Res.string.ext_from_origin, name)
    if (url == null) {
        Text(text, modifier.testTag("extension-origin"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val uri = LocalUriHandler.current
        Row(modifier.testTag("extension-origin").clickable(role = Role.Button) { uri.openWeb(url) }, verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The repo browser hint: version and repo host, then "· From <name>" when the entry names an origin. */
internal fun availableHint(meta: String, from: String?): String = if (from == null) meta else "$meta · $from"
