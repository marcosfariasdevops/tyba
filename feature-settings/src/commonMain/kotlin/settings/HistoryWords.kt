package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_comment
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_comment_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_comment_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_description_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_subtitle_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_delete_title_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_description
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_description_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_subtitle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_subtitle_translation
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_history_title_translation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import org.jetbrains.compose.resources.StringResource

/** What the history calls a kind of text: one of it, its translation, and what becomes of it once the entry is deleted. */
internal class HistoryWords(val name: StringResource, val translation: StringResource, val deletion: StringResource)

/** The kind of text of this entry; null for one that a newer version of the app translated. */
internal val TranslationHistory.kind: TranslatedField? get() = TranslatedField.entries.firstOrNull { it.id == field }

internal val TranslationHistory.isTitle: Boolean get() = kind == TranslatedField.TITLE

internal val TranslationHistory.words: HistoryWords
    get() = when (kind) {
        TranslatedField.TITLE -> HistoryWords(SettingsRes.string.ai_history_title, SettingsRes.string.ai_history_title_translation, SettingsRes.string.ai_history_delete_title_body)
        TranslatedField.DESCRIPTION, null -> HistoryWords(SettingsRes.string.ai_history_description, SettingsRes.string.ai_history_description_translation, SettingsRes.string.ai_history_delete_description_body)
        TranslatedField.COMMENT -> HistoryWords(SettingsRes.string.ai_history_comment, SettingsRes.string.ai_history_comment_translation, SettingsRes.string.ai_history_delete_comment_body)
        TranslatedField.SUBTITLE -> HistoryWords(SettingsRes.string.ai_history_subtitle, SettingsRes.string.ai_history_subtitle_translation, SettingsRes.string.ai_history_delete_subtitle_body)
    }
