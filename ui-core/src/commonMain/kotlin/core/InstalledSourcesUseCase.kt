package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.pngDataUriBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * What lists, pickers and settings show about the installed extensions (docs/ui.md): the extensions ([installed], null until loaded), the
 * Browse entries the age limit lets through ([browseSources], null until loaded), the app's own sources among them, and the icons by extension
 * id and by source key.
 */
@Immutable
class InstalledSources(
    val installed: List<InstalledExtension>? = null,
    val browseSources: List<BrowseSource>? = null,
    /** Icon bytes of each extension that has a valid one, by extension id (= item source). */
    val extensionIcons: Map<String, ByteArray> = emptyMap(),
    /** Icon bytes by source key: each source's, and the extension's own under its plain id (items listed without a source id). */
    val sourceIcons: Map<String, ByteArray> = emptyMap(),
    /** Every source there is, also those the age limit or SFW mode hides. */
    val everySource: List<BrowseSource> = emptyList(),
) {
    /** Each extension's name by id. */
    val names: Map<String, String> get() = installed.orEmpty().associate { it.id to it.name }
}

/** [installed]'s icons by extension id, for those with a valid one. */
fun extensionIcons(installed: List<InstalledExtension>): Map<String, ByteArray> = installed.mapNotNull { e -> e.iconBytes()?.let { e.id to it } }.toMap()

/** The Browse entries of [all] that the age limit [max] and SFW mode [sfw] let through: an adult source shows only when adult content does. */
fun browseSources(all: List<BrowseSource>, max: ContentRating, sfw: Boolean): List<BrowseSource> = all.filter { !it.adult || adultSourcesShown(max, sfw) }

/** Icon bytes by source key: [extensionIcons] under each extension id, and each of [sources]' own icon under its key. */
fun sourceIcons(extensionIcons: Map<String, ByteArray>, sources: List<BrowseSource>): Map<String, ByteArray> = extensionIcons + sources.mapNotNull { s -> pngDataUriBytes(s.icon)?.let { s.key to it } }

/** [InstalledSources] of [installed] and the app's own [builtIn] ones under the age limit [max] and SFW mode [sfw]. */
fun installedSources(installed: List<InstalledExtension>, builtIn: List<BrowseSource>, max: ContentRating, sfw: Boolean): InstalledSources {
    val icons = extensionIcons(installed)
    val all = installed.flatMap { it.browseSources() } + builtIn
    val sources = browseSources(all, max, sfw)
    return InstalledSources(installed, sources, icons, sourceIcons(icons, sources), all)
}

/** The installed extensions with their Browse entries and icons and the app's own sources, kept current as they come and go and as the age limit changes. */
class InstalledSourcesUseCase(private val extensions: ExtensionRepository, private val prefs: PrefStore, private val builtIns: BuiltInSourceRegistry) {
    fun sources(): Flow<InstalledSources> = combine(extensions.installed(), builtIns.sources, prefs.pref(MaxContentRatingPref), prefs.pref(SfwModePref), ::installedSources)
}
