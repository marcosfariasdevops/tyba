package io.gitlab.marcosfariasdev.tyba.sharedui.core

import platform.Foundation.localizedStringForLanguageCode

actual fun displayLanguage(tag: String): String = (appNsLocale().localizedStringForLanguageCode(currentLanguageCode(tag)) ?: tag).replaceFirstChar { it.uppercase() }
