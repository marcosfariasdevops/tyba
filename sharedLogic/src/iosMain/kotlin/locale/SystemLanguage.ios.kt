package io.gitlab.marcosfariasdev.tyba.sharedlogic.locale

import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages

public actual fun deviceLanguage(): String = deviceLanguageTag().substringBefore('-')

// why: currentLocale narrows the language to those the app is translated to; the preferred languages are the device's own
public actual fun deviceLanguageTag(): String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
