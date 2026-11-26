package io.gitlab.marcosfariasdev.tyba.sharedui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> =
    Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

private val systemLocale: Locale = Locale.getDefault()

@Composable
internal actual fun appLocale(tag: String?): ProvidedValue<*> {
    val locale = tag?.let(Locale::forLanguageTag) ?: systemLocale
    Locale.setDefault(locale)
    val config = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
    return LocalConfiguration provides config
}
