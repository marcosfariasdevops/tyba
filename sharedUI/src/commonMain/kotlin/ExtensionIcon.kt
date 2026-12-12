package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.pngDataUriBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import kotlinx.coroutines.flow.map

/** An extension's manifest icon, or its letter avatar when it has none or the image fails to decode. [name] is the accessible label when [label] is true. */
@Composable
internal fun ExtensionIcon(name: String, icon: ByteArray?, size: Dp = Sizes.avatar, label: Boolean = false, description: String = name) {
    var failed by remember(icon) { mutableStateOf(false) }
    val mod = if (label) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics {}
    if (icon == null || failed) {
        androidx.compose.foundation.layout.Box(mod) { Avatar(name, null, size) }
    } else {
        AsyncImage(icon, null, mod.size(size).clip(if (size < 32.dp) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small).mediaCorrection(), contentScale = ContentScale.Fit, onError = { failed = true })
    }
}

/** Icon bytes of every installed extension that has a valid one, by extension id (= item source). */
@Composable
internal fun rememberExtensionIcons(library: Library): Map<String, ByteArray> = rememberRetained("extensionIcons", library, emptyMap()) {
    library.installedExtensions().map { list -> list.mapNotNull { e -> e.iconBytes()?.let { e.id to it } }.toMap() }
}.value

/** The installed extensions, null until first loaded; kept by the tab (#433), so a screen that comes back has them in its first frame. */
@Composable
internal fun rememberInstalled(library: Library): List<InstalledExtension>? = rememberRetained("installed", library, null) { library.installedExtensions() }.value

/** Every Browse entry of the installed extensions; null until loaded. */
@Composable
internal fun rememberBrowseSources(library: Library): List<BrowseSource>? {
    val max = rememberPref(library, MaxContentRatingPref).value
    val sfw = rememberPref(library, SfwModePref).value
    val all = rememberRetained("browseSources", library, null) { library.installedExtensions().map { list -> list.flatMap { it.browseSources() } } }.value
    return remember(all, max, sfw) { all?.filter { !it.adult || adultSourcesShown(max, sfw) } }
}

/** Icon bytes by source key: each source's, and the extension's own under its plain id (items listed without a source id). */
@Composable
internal fun rememberSourceIcons(library: Library): Map<String, ByteArray> {
    val ext = rememberExtensionIcons(library)
    val sources = rememberBrowseSources(library).orEmpty()
    return remember(ext, sources) { ext + sources.mapNotNull { s -> pngDataUriBytes(s.icon)?.let { s.key to it } } }
}
