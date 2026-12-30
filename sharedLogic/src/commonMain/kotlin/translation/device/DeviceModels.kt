package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import kotlinx.coroutines.flow.StateFlow
import okio.Path
import okio.Source

/** A translation from one language to another, both among [DeviceModels.languages]; [DeviceModels.pair] finds the one of two language tags. */
public data class ModelPair(public val source: String, public val target: String)

/** Where the unpacked files of a pair are, for the engine to load. */
public data class ModelPaths(
    public val core: Path,
    /** The language translated from, and what only reading it needs. */
    public val source: Path,
    public val input: Path,
    /** The language translated to, and what only writing it needs. */
    public val target: Path,
    public val output: Path,
)

/**
 * The models of on-device translation on this device (docs/library.md). Each language has a file of its own, one to translate from it and one
 * to translate to it, and all of them share the core. A file gets here only by [download] or [import], and only when its size and SHA-256 are
 * those this version of the app expects.
 */
public interface DeviceModels {
    /** The languages there are models for, by the code of their files. */
    public val languages: Set<String>

    /** The size on this device of each file that is here and ready, by [ModelFile.name]. */
    public val installed: StateFlow<Map<String, Long>>

    /** The downloads that run and those that failed; one that ended well, or whose files came another way, is no longer in it. */
    public val downloads: StateFlow<Map<ModelPair, ModelDownload>>

    /** The pair that translates the language of [sourceTag] to that of [targetTag], whatever their region or script; null without a model for one of them, or when they are one language. */
    public fun pair(sourceTag: String, targetTag: String): ModelPair?

    /** The files [pair], of two of the [languages], needs, here or not; those not in [installed] are what [download] fetches. */
    public fun files(pair: ModelPair): List<ModelFile>

    /** Where the files of [pair] are; null while one is missing. */
    public fun paths(pair: ModelPair): ModelPaths?

    /**
     * Starts to fetch what [pair] lacks, and goes on while the app runs, whatever screen asked; does nothing while it already runs. Pairs are
     * fetched one after the other. On a metered connection, from the start or from halfway, it fails with [ModelProblem.METERED] unless [overMetered].
     */
    public fun download(pair: ModelPair, overMetered: Boolean = false)

    /** Ends the download of [pair], or forgets that it failed, and deletes what arrived of the file it was at; one that was not running leaves it to another download of that file. The files that arrived whole stay. */
    public fun cancel(pair: ModelPair)

    /** Takes in a file the person picked, packed as it is published, and closes [input]. The content says which file it is, not its name. */
    public suspend fun import(input: Source): ModelImport

    /** Deletes the files of [language], and the core with the last language; ends the downloads that need them. */
    public suspend fun remove(language: String)

    /** Deletes every file and ends every download. */
    public suspend fun removeAll()
}
