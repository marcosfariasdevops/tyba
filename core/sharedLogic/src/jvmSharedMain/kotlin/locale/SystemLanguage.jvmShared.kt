@file:JvmName("SystemLanguagePlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.locale

import java.util.Locale

public actual fun deviceLanguage(): String = Locale.getDefault().language

public actual fun deviceLanguageTag(): String = Locale.getDefault().toLanguageTag()
