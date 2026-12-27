package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

/** One title or description, with the variants the source can supply for that field. */
internal data class TranslationField(
    val text: String,
    val language: String?,
    val original: String? = null,
    val originalLanguage: String? = null,
    val availableLanguages: List<String> = emptyList(),
)

internal data class TranslationInput(val text: String, val source: String, val target: String)

/** Applied after resolving the source override and the app language with [contentLanguageFor]. */
internal data class TranslationPolicy(val enabled: Boolean, val target: String, val kept: List<String>) {
    fun input(field: TranslationField): TranslationInput? {
        if (!enabled || !target.isKnownLanguage() || isRead(target, field.availableLanguages.filter { it.isKnownLanguage() })) return null
        val preferred = kept + target
        if (isReadKnown(field.language, preferred)) return null
        if (!field.original.isNullOrBlank() && isReadKnown(field.originalLanguage, preferred)) return null
        return candidate(field.original, field.originalLanguage) ?: candidate(field.text, field.language)
    }

    private fun isReadKnown(tag: String?, kept: List<String>): Boolean = tag?.isKnownLanguage() == true && isRead(tag, kept)

    private fun candidate(text: String?, language: String?): TranslationInput? {
        if (text.isNullOrBlank() || language == null || !language.isKnownLanguage()) return null
        return TranslationInput(text, language, target)
    }

    private fun String.isKnownLanguage(): Boolean {
        val primary = substringBefore('-').substringBefore('_').lowercase()
        return languageTag.matches(this) && primary !in unspecifiedLanguages
    }
}

private val languageTag = Regex("[a-zA-Z]{2,3}([-_][a-zA-Z0-9]{2,8})*")
private val unspecifiedLanguages = setOf("und", "zxx", "mul", "mis", "app")
