package io.gitlab.marcosfariasdev.tyba.sharedui.core

import platform.Foundation.ISOLanguageCodes
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.canonicalLanguageIdentifierFromString
import platform.Foundation.localizedStringForLocaleIdentifier
import platform.Foundation.numberWithDouble
import platform.Foundation.numberWithLongLong

private val DIRECTIVE = Regex("""%(?:(%)|(0\d+)?(d)|\.(\d+)f)""")

// why: Foundation's own format takes C varargs, which Kotlin cannot pass an array to; these are the directives the app's patterns use
actual fun localized(pattern: String, vararg args: Any?): String {
    val left = args.iterator()
    val text = DIRECTIVE.replace(pattern) { m ->
        val (percent, padding, integer, decimals) = m.destructured
        when {
            percent.isNotEmpty() -> "%"
            integer.isNotEmpty() -> number(NSNumber.numberWithLongLong((left.next() as Number).toLong()), decimals = 0, digits = padding.toIntOrNull() ?: 1)
            else -> number(NSNumber.numberWithDouble((left.next() as Number).toDouble()), decimals.toInt(), digits = 1)
        }
    }
    require(!left.hasNext()) { "a directive this platform does not know in: $pattern" }
    return text
}

private fun number(value: NSNumber, decimals: Int, digits: Int): String {
    val formatter = NSNumberFormatter()
    formatter.locale = appNsLocale()
    formatter.numberStyle = NSNumberFormatterDecimalStyle
    formatter.usesGroupingSeparator = false
    formatter.minimumIntegerDigits = digits.toULong()
    formatter.minimumFractionDigits = decimals.toULong()
    formatter.maximumFractionDigits = decimals.toULong()
    return formatter.stringFromNumber(value) ?: value.toString()
}

// why: Foundation also lists the three-letter codes, which are not ISO 639-1
actual fun isoLanguageCodes(): List<String> = NSLocale.ISOLanguageCodes.filterIsInstance<String>().filter { it.length == 2 }

actual fun currentLanguageCode(tag: String): String = NSLocale.canonicalLanguageIdentifierFromString(tag).substringBefore('-').substringBefore('_')

actual fun nativeNameOf(tag: String): String = nameOf(tag, NSLocale(tag)).replaceFirstChar { it.titlecase() }

actual fun deviceLanguageNameOf(tag: String): String = nameOf(tag, appNsLocale())

private fun nameOf(tag: String, locale: NSLocale): String = locale.localizedStringForLocaleIdentifier(tag)
