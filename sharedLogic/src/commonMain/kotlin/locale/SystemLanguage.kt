package io.gitlab.marcosfariasdev.tyba.sharedlogic.locale

/** The language code of the device's default locale ("en", "pt"), what a source's tracks are matched against. */
public expect fun deviceLanguage(): String

/** The full language tag of the device's default locale ("en-US", "pt-BR"). */
public expect fun deviceLanguageTag(): String
