@file:JvmName("LanguagePlatform")

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import java.util.Locale

actual fun regionNames(): List<Pair<String, String>> = Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().displayCountry }.sortedBy { it.second }
