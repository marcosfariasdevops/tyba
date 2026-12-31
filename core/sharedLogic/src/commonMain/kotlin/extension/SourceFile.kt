package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import okio.Path

/** An item that a built-in source saves as one file by itself, where an extension's item comes from a web address. */
public interface SourceFile {
    public val detail: Detail?

    /** The extension of its name, without the dot. */
    public val extension: String
    public val size: Long

    /** False when who published it forbids that a copy stays: it can be opened, not downloaded. */
    public val mayBeKept: Boolean

    /**
     * Writes it into [into], which may hold its start from an earlier call, and tells how many bytes are there. A cancellation or a failure
     * leaves what was written for the next call.
     */
    public suspend fun save(into: Path, onProgress: (done: Long) -> Unit)
}
