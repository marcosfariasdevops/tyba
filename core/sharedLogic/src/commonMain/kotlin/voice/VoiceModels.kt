package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import kotlinx.coroutines.flow.StateFlow
import okio.Path
import okio.Source

/** A model that writes down speech in any of its [languages], one at a time; they come and go together. [name] is that of its file. */
public data class VoiceModel(public val name: String, public val languages: Set<String>)

/** Where the unpacked files of a model are, for the engine to load. */
public data class VoiceModelPaths(
    /** What writes the words down. */
    public val speech: Path,
    /** What tells a voice from silence, which every model shares. */
    public val activity: Path,
)

/**
 * The models of voice typing on this device (docs/voice-typing.md). A file gets here only by [download] or [import], and only when its size and
 * SHA-256 are those this version of the app expects.
 */
public interface VoiceModels {
    /** Every model there is; a language is in one of them. */
    public val models: List<VoiceModel>

    /** The size on this device of each file that is here and ready, by [ModelFile.name]. */
    public val installed: StateFlow<Map<String, Long>>

    /** The downloads that run and those that failed; one that ended well, or whose files came another way, is no longer in it. */
    public val downloads: StateFlow<Map<VoiceModel, ModelDownload>>

    /** The model for the language of [tag], whatever its region or script; null when there is none. */
    public fun model(tag: String): VoiceModel?

    /** The files [model], one of the [models], needs, here or not; those not in [installed] are what [download] fetches. */
    public fun files(model: VoiceModel): List<ModelFile>

    /** Where the files of [model] are; null while one is missing. */
    public fun paths(model: VoiceModel): VoiceModelPaths?

    /**
     * Starts to fetch what [model] lacks, and goes on while the app runs, whatever screen asked; does nothing while it already runs. Models are
     * fetched one after the other. On a metered connection, from the start or from halfway, it fails with [ModelProblem.METERED] unless [overMetered].
     */
    public fun download(model: VoiceModel, overMetered: Boolean = false)

    /** Ends the download of [model], or forgets that it failed, and deletes the file it was at unless another download goes on from it. The files that arrived whole stay. */
    public fun cancel(model: VoiceModel)

    /** Takes in a file the person picked, packed as it is published, and closes [input]. The content says which file it is, not its name. */
    public suspend fun import(input: Source): ModelImport

    /** Deletes the file of [model], and the one all models share with the last model; ends the download of it. */
    public suspend fun remove(model: VoiceModel)

    /** Deletes every file and ends every download. */
    public suspend fun removeAll()
}
