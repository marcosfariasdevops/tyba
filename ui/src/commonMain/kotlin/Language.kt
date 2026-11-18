package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.translate
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: the language belongs to the device, and backups skip device.* keys
internal const val LANGUAGE_SETTING = "device.language"

// why: native names, so someone stuck in a language they cannot read still finds their own
internal val Languages = listOf("en" to "English", "pt-BR" to "Português (Brasil)", "zh-CN" to "简体中文")

// why: the new language rebuilds the whole tree, navigation included, so the app reopens the page the language was picked on
internal var reopenLanguageSettings: Boolean = false

// why: every ISO 3166 country, named in the app's language and sorted by that name
internal expect fun regionNames(): List<Pair<String, String>>

internal class ExtensionTexts(private val manifests: Map<String, Manifest>, private val tag: String) {
    fun of(source: String, text: String): String = manifests[source]?.translate(text, tag) ?: text
    fun anySource(text: String): String? = manifests.values.firstNotNullOfOrNull { it.translate(text, tag) }
}

internal val LocalExtensionTexts = compositionLocalOf { ExtensionTexts(emptyMap(), "en") }

internal expect object LocalAppLocale {
    @Composable infix fun provides(tag: String?): ProvidedValue<*>
}

@Composable
internal fun AppLanguage(library: Library, content: @Composable () -> Unit) {
    val tag by remember { library.db.settings().observe(LANGUAGE_SETTING) }.collectAsState(null)
    val manifests by remember(library) {
        library.db.extensions().observeInstalled().map { list -> list.mapNotNull { e -> runCatching { e.id to e.parsedManifest() }.getOrNull() }.toMap() }
    }.collectAsState(emptyMap())
    CompositionLocalProvider(LocalAppLocale provides tag) {
        // why: Compose resources read the locale once per composition, so a new language needs a fresh tree
        key(tag) {
            val texts = remember(manifests) { ExtensionTexts(manifests, tag ?: Locale.current.toLanguageTag()) }
            CompositionLocalProvider(LocalExtensionTexts provides texts) { content() }
        }
    }
}

@Composable
internal fun LanguageSettings(library: Library, shown: SettingsSection?) {
    val tag by remember { library.db.settings().observe(LANGUAGE_SETTING) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    Section(SettingsSection.LANGUAGE, shown) {
        ChoiceRow(
            stringResource(Res.string.lang_title), stringResource(Res.string.lang_hint),
            listOf<Pair<String?, String>>(null to stringResource(Res.string.lang_system)) + Languages, tag,
        ) { picked ->
            reopenLanguageSettings = picked != tag
            scope.launch { if (picked == null) library.db.settings().delete(LANGUAGE_SETTING) else library.db.settings().put(Setting(LANGUAGE_SETTING, picked)) }
        }
    }
}
