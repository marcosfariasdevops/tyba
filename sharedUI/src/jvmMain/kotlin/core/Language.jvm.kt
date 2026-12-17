package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> = Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

private val systemLocale: Locale = Locale.getDefault()
private val appLocaleLocal = staticCompositionLocalOf { systemLocale.toLanguageTag() }

@Composable
internal actual fun appLocale(tag: String?): ProvidedValue<*> {
    val locale = tag?.let(Locale::forLanguageTag) ?: systemLocale
    Locale.setDefault(locale)
    return appLocaleLocal provides locale.toLanguageTag()
}
