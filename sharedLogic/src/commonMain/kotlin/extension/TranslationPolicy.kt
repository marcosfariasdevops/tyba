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
        if (!enabled || !target.isKnownLanguage() || isRead(target, field.availableLanguages)) return null
        val preferred = kept + target
        if (isRead(field.language, preferred) || isRead(field.originalLanguage, preferred)) return null
        return candidate(field.original, field.originalLanguage) ?: candidate(field.text, field.language)
    }

    private fun candidate(text: String?, language: String?): TranslationInput? {
        if (text.isNullOrBlank() || language == null || !language.isKnownLanguage()) return null
        return TranslationInput(text, language, target)
    }

    private fun String.isKnownLanguage(): Boolean {
        val primary = trim().substringBefore('-').substringBefore('_').lowercase()
        return primary.isNotEmpty() && primary != ORIGINAL_TEXT && primary != "und"
    }
}
