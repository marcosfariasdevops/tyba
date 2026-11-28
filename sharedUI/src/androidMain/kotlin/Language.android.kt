package io.gitlab.marcosfariasdev.tyba.sharedui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> = Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

// why: the system's locale, read once before appLocale replaces the JVM default with the app's language
@Suppress("ConstantLocale")
private val systemLocale: Locale = Locale.getDefault()

// why: Tyba ships APKs, not app bundles, so no language split is ever missing at run time
@Suppress("AppBundleLocaleChanges")
@Composable
@ReadOnlyComposable
internal actual fun appLocale(tag: String?): ProvidedValue<*> {
    val locale = tag?.let(Locale::forLanguageTag) ?: systemLocale
    Locale.setDefault(locale)
    val config = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
    return LocalConfiguration provides config
}
