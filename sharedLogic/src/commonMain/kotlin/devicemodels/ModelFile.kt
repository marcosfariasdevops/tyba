package io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels

/** A file of the models as it is published: packed, of [bytes] bytes, with the lowercase hexadecimal [sha256]. */
public data class ModelFile(public val name: String, public val bytes: Long, public val sha256: String)

/** Why files of the models are not on this device. */
public enum class ModelProblem {
    /** The connection is metered and the person did not allow it. */
    METERED,

    /** The file did not arrive whole: no address gave it, the connection broke off, or the picked file could not be read. A download goes on from there the next time. */
    STOPPED,

    /** What arrived is not the file this version of the app expects. It was deleted. */
    MISMATCH,

    /** This device could not keep the file, for want of room for example. */
    STORAGE,
}

/** How a download stands. */
public sealed interface ModelDownload {
    /** [totalBytes] counts only the files that were missing. One that waits for another one is at 0. */
    public data class Running(public val doneBytes: Long, public val totalBytes: Long) : ModelDownload

    /** It ended. The files that arrived whole stay, and the next download goes on with the others. */
    public data class Failed(public val problem: ModelProblem) : ModelDownload
}

/** What became of a file the person picked. */
public sealed interface ModelImport {
    /** It is [file], and on this device now. */
    public data class Done(public val file: ModelFile) : ModelImport

    public data class Failed(public val problem: ModelProblem) : ModelImport
}
