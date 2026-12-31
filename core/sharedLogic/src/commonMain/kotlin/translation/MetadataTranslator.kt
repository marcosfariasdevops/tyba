package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

/**
 * A kind of text that may be translated, in the order the screens list them; [id] is what history stores. For each the person chooses who translates it
 * ([TranslationProviders.choose]) and when: [mode] is [AI_MODE_AUTO], [AI_MODE_MANUAL] or, where nobody does, [AI_MODE_OFF]. A new kind is one more entry here, with its words in
 * the screens; its [mode] starts as [AI_MODE_OFF], so nobody translates it before the person says so.
 */
public enum class TranslatedField(public val id: String, public val mode: Pref<String>) {
    TITLE("title", AiTitlesPref),
    DESCRIPTION("description", AiDescriptionsPref),
    COMMENT("comment", AiCommentsPref),
    SUBTITLE("subtitle", AiSubtitlesPref),
    ;

    /** The id of the provider chosen for it; empty for none. It stays while [mode] is [AI_MODE_OFF]. */
    internal val provider: Pref<String> = stringPref("${mode.key}.provider", PrefScope.DEVICE)

    /** Whether it is translated as it shows where the person said who translates it and not when. */
    public val startsAutomatic: Boolean get() = mode.default == AI_MODE_AUTO
}

/** One [field] of one work; items and series with the same id stay apart by [kind], and what a work has many of, its comments, by the id of each ([part]). */
public data class FieldKey(val source: String, val workId: String, val kind: TextVariantKind, val field: TranslatedField, val part: String? = null)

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

/**
 * What the source gave for a field, and the [title] its work goes by in history, with the [work] itself. [assumed] is the language a text without a stated one is taken to be in: a
 * comment's is that of what it comments on, or the one the person named for this work.
 */
public data class FieldText(
    val text: String,
    val language: String?,
    val original: String? = null,
    val originalLanguage: String? = null,
    val availableLanguages: List<String> = emptyList(),
    val title: String = text,
    val work: WorkInfo? = null,
    val assumed: String? = null,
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

/** What this device lacks to translate a field it is chosen for. */
public enum class DeviceNeed {
    /** The language of the text, which its source does not say: the person has to. */
    LANGUAGE,

    /** The files of the language, which are not on this device. */
    FILES,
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
    /** What to ask the person for before it can be translated, which goes to [MetadataTranslator.translate]; null when nothing lacks. */
    val need: DeviceNeed? = null,
) {
    /** The translation to show, or null while the source's own text shows. */
    val shown: String? get() = entry?.result?.takeIf { (status == FieldStatus.DONE || status == FieldStatus.RUNNING) && !original }
}
