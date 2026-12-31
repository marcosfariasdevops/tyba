package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TranslationPolicyTest {
    private val policy = TranslationPolicy(enabled = true, target = "pt-BR", kept = listOf("en-US"))
    private val field = TranslationField("Bonjour", "fr", "こんにちは", "ja")

    @Test
    fun prefersTheOriginalForTranslation() {
        assertEquals(TranslationInput("こんにちは", "ja", "pt-BR"), policy.input(field))
        assertEquals(TranslationInput("Bonjour", "fr", "pt-BR"), policy.input(TranslationField("Bonjour", "fr")))
        assertEquals(TranslationInput("Bonjour", "fr", "pt-BR"), policy.input(field.copy(original = " ", originalLanguage = "en")))
    }

    @Test
    fun skipsTextTheSourceAlreadyOffersOrTheUserReads() {
        assertNull(policy.input(field.copy(language = "PT_pt")))
        assertNull(policy.input(field.copy(originalLanguage = "pt")))
        assertNull(policy.input(field.copy(language = "en")))
        assertNull(policy.input(field.copy(originalLanguage = "EN-gb")))
        assertNull(policy.input(field.copy(availableLanguages = listOf("de", "pt-PT"))))
    }

    @Test
    fun ignoresMalformedAvailableLanguageTagsWhenCheckingPreferences() {
        assertEquals(
            TranslationInput("こんにちは", "ja", "pt-BR"),
            policy.input(field.copy(availableLanguages = listOf("pt--PT"))),
        )
    }

    @Test
    fun ignoresMalformedOriginalLanguageTagsWhenCheckingPreferences() {
        assertEquals(
            TranslationInput("Bonjour", "fr", "pt-BR"),
            policy.input(field.copy(originalLanguage = "en--US")),
        )
    }

    @Test
    fun ignoresMalformedDisplayedLanguageTagsWhenCheckingPreferences() {
        assertEquals(
            TranslationInput("こんにちは", "ja", "pt-BR"),
            policy.input(field.copy(language = "pt--PT")),
        )
    }

    @Test
    fun requiresOptInAndKnownLanguages() {
        assertNull(policy.copy(enabled = false).input(field))
        for (target in listOf(ORIGINAL_TEXT, "", "und", "unknown", "123")) assertNull(policy.copy(target = target).input(field))
        for (language in listOf("123", "unknown", "fr--CA", "zxx")) assertNull(policy.input(TranslationField("Bonjour", language)))
        assertNull(policy.input(TranslationField(" ", "fr")))
        assertNull(policy.input(TranslationField(" ", null)))
    }

    @Test
    fun textWhoseLanguageNobodySaysCanStillBeTranslated() {
        for (language in listOf(null, " ", "und")) assertEquals(TranslationInput("Bonjour", "und", "pt-BR"), policy.input(TranslationField("Bonjour", language)))
        assertEquals(TranslationInput("こんにちは", "und", "pt-BR"), policy.input(TranslationField("Bonjour", null, "こんにちは")))
        assertNull(policy.input(TranslationField("Bonjour", null, "こんにちは", "en")))
        assertNull(policy.input(TranslationField("Bonjour", null, availableLanguages = listOf("pt"))))
        assertNull(policy.copy(enabled = false).input(TranslationField("Bonjour", null)))
    }
}
