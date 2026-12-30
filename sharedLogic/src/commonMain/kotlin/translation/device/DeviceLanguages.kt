package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.languageCode
import kotlinx.coroutines.flow.Flow
import okio.Source

/** The id this device goes by among the providers; every other provider has a random one. */
public const val DEVICE_PROVIDER: String = "device"

/** What the models are called, as a history names what made a translation. */
internal const val MODEL_NAME = "TinyTranslate"

/** Whether this device has what it takes to translate into one language. */
public enum class DeviceFiles {
    /** From one language at least. */
    READY,

    /** Not yet, and a download is on its way. */
    COMING,

    MISSING,
}

/** How this device stands as a provider: the language it translates to, as a tag, and whether it has the [files] for that. */
public data class OnDevice(public val target: String, public val files: DeviceFiles)

/** A language this device can translate from. */
public data class DeviceLanguage(
    /** The code its files go by. */
    public val code: String,
    /** What a download has to bring before it can be translated from; 0 once it can. */
    public val missingBytes: Long,
    /** The room its own files take on this device. */
    public val bytes: Long,
    /** What a download of its own files alone brings, as that of any language after the first does. */
    public val ownBytes: Long,
    /** The download that brings what is missing, or how the last one failed. */
    public val download: ModelDownload? = null,
) {
    public val ready: Boolean get() = missingBytes == 0L
}

/** What this device can translate into [target], and what it lacks for more. */
public data class DeviceLanguagesState(
    /** The language texts are translated to, as a tag. */
    public val target: String,
    /** Every language there are models to translate from, in no order; empty where none write [target]. */
    public val languages: List<DeviceLanguage>,
    /** The room of the files that all of the ready [languages] share. */
    public val sharedBytes: Long = 0,
    /** The room of the files that nothing here uses: those of another target, or of a download the person ended. */
    public val unusedBytes: Long = 0,
    /** Whether a download now would use a metered connection, which the person has to allow. */
    public val metered: Boolean = false,
) {
    /** The language of [tag], whatever its region or script; null when it is not one of the [languages]. */
    public operator fun get(tag: String): DeviceLanguage? = languageCode(tag).let { code -> languages.firstOrNull { it.code == code } }
}

/**
 * This device as a provider of translation (docs/library.md#this-device): the languages it has the models for, over [DeviceModels]. It is among the
 * providers from its first download until the last file is gone, and nothing it translates leaves it. A target is a language tag, and a language the
 * code of a [DeviceLanguage].
 */
public interface DeviceLanguages {
    /** Whether this version of the app can translate on this device at all; where it cannot, nothing should offer it. */
    public val available: Flow<Boolean>

    /** How the languages stand for [target], or for the language texts are translated to now. */
    public fun state(target: String? = null): Flow<DeviceLanguagesState>

    /**
     * Fetches what translating from [language] into [target] lacks, and has this device translate every kind of text where no provider is chosen for any. On a metered connection it needs
     * [overMetered], unless the person lets translation use one as any other.
     */
    public fun download(language: String, target: String, overMetered: Boolean = false)

    /** Ends the download for [language] into [target], or forgets that it failed. */
    public fun cancel(language: String, target: String)

    /** Deletes the files of [language], and with the last language that could be translated all the others. */
    public suspend fun remove(language: String, target: String)

    /** Deletes the files that translating into [target] does not use. */
    public suspend fun removeUnused(target: String)

    /** Takes in a file the person picked, and has this device translate where no provider does, as [download]. It closes [file]. */
    public suspend fun import(file: Source): ModelImport
}
