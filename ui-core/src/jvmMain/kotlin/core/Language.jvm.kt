package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

private val systemLocale: Locale = Locale.getDefault()
private val appLocaleLocal = staticCompositionLocalOf { systemLocale.toLanguageTag() }

@Composable
actual fun appLocale(tag: String?): ProvidedValue<*> {
    val locale = tag?.let(Locale::forLanguageTag) ?: systemLocale
    Locale.setDefault(locale)
    return appLocaleLocal provides locale.toLanguageTag()
}

internal actual fun currentLanguageTag(): String = Locale.getDefault().toLanguageTag()
