package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> =
    Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

internal actual object LocalAppLocale {
    private val system: Locale = Locale.getDefault()
    private val local = staticCompositionLocalOf { system.toLanguageTag() }

    @Composable actual infix fun provides(tag: String?): ProvidedValue<*> {
        val locale = tag?.let(Locale::forLanguageTag) ?: system
        Locale.setDefault(locale)
        return local provides locale.toLanguageTag()
    }
}
