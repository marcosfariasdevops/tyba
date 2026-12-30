package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory

/** The text of a work that a model may translate; [id] is what history stores. */
public enum class TranslatedField(internal val id: String) { TITLE("title"), DESCRIPTION("description") }

/** One [field] of one work; items and series with the same id stay apart by [kind]. */
public data class FieldKey(val source: String, val workId: String, val kind: TextVariantKind, val field: TranslatedField)

/** What the kind says in history. */
internal val TextVariantKind.stored: String get() = name.lowercase()

/**
 * What history keeps of a work, so its row shows a cover, opens the work and follows the content gate. An episode or a chapter names its [entry], which tells it apart from a
 * video of its own. A field left null is not known where the text was asked for.
 */
public data class WorkInfo(
    val type: ContentType?,
    val cover: String? = null,
    val url: String? = null,
    val rating: ContentRating? = null,
    val entry: EntryRef? = null,
    val creatorId: String? = null,
    val creatorName: String? = null,
)

/** What the source gave for a field, and the [title] its work goes by in history, with the [work] itself. */
public data class FieldText(
    val text: String,
    val language: String?,
    val original: String? = null,
    val originalLanguage: String? = null,
    val availableLanguages: List<String> = emptyList(),
    val title: String = text,
    val work: WorkInfo? = null,
)

public enum class FieldStatus {
    /** The person can ask for it. */
    OFFERED,
    RUNNING,
    DONE,
    FAILED,

    /** The person turned AI off for its source. */
    OFF,
}

/** How the translation of one field stands. Without one there is nothing to translate, and the screen offers nothing. */
public data class FieldTranslation(
    val status: FieldStatus,
    /** The text given to the model, as its creator wrote it where the source knows that. */
    val text: String,
    val language: String,
    val target: String,
    /** The saved translation; it stays while the text is translated again. */
    val entry: TranslationHistory? = null,
    /** Why the last try gave nothing. */
    val failure: TranslationFailure? = null,
    /** The person went back to the original; the translation stays saved. */
    val original: Boolean = false,
) {
    /** The translation to show, or null while the source's own text shows. */
    val shown: String? get() = entry?.result?.takeIf { (status == FieldStatus.DONE || status == FieldStatus.RUNNING) && !original }
}
