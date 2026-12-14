package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> = Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

// why: Tyba ships APKs, not app bundles, so no language split is ever missing at run time
@Suppress("AppBundleLocaleChanges")
@Composable
@ReadOnlyComposable
internal actual fun appLocale(tag: String?): ProvidedValue<*> {
    // why: the Activity's own configuration follows the device language, which Locale.setDefault does not change
    val system = LocalConfiguration.current.locales[0]
    val locale = tag?.let(Locale::forLanguageTag) ?: system
    Locale.setDefault(locale)
    val config = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
    return LocalConfiguration provides config
}
