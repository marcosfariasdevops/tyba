package io.gitlab.marcosfariasdev.tyba.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

internal actual fun regionNames(): List<Pair<String, String>> =
    Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }

internal actual object LocalAppLocale {
    private val system: Locale = Locale.getDefault()

    @Composable actual infix fun provides(tag: String?): ProvidedValue<*> {
        val locale = tag?.let(Locale::forLanguageTag) ?: system
        Locale.setDefault(locale)
        val config = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
        return LocalConfiguration provides config
    }
}
